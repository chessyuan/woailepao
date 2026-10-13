package com.woailepao.app.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.woailepao.app.domain.engine.RoutePlaybackEngine
import com.woailepao.app.domain.engine.SimulationPersistence
import com.woailepao.app.domain.model.GeoPoint
import com.woailepao.app.domain.model.RouteDefinition
import com.woailepao.app.domain.model.SimulationConfig
import com.woailepao.app.domain.model.SimulationFrame
import com.woailepao.app.domain.model.SimulationMode
import com.woailepao.app.domain.model.SimulationStatus
import com.woailepao.app.domain.preset.PresetRoutes
import com.woailepao.app.location.SystemLocationAdapter
import com.woailepao.app.location.SystemLocationStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class ExecutionState(val label: String) {
    UNINITIALIZED("未初始化"),
    PREPARING("准备中"),
    READY("已就绪"),
    RUNNING("测试执行中"),
    PAUSED("已暂停"),
    FINISHED("已完成"),
    FAILED("执行异常"),
    STOPPED("已停止")
}

data class LocationInjectionRecord(
    val lastInjectedPoint: GeoPoint?,
    val lastInjectedTimestampMs: Long,
    val totalInjectedCount: Long,
    val isMockSuccessful: Boolean,
    val errorMessage: String? = null
)

data class SimulationRunningState(
    val executionState: ExecutionState,
    val currentRoute: RouteDefinition,
    val currentConfig: SimulationConfig,
    val currentFrame: SimulationFrame,
    val elapsedMilliseconds: Long,
    val locationStatus: SystemLocationStatus,
    val lastInjection: LocationInjectionRecord? = null,
    val isServiceActive: Boolean = false,
    val errorMessage: String? = null
) {
    val elapsedSeconds: Long get() = elapsedMilliseconds / 1000L
}

sealed class ControllerCommand {
    data class Start(
        val context: Context,
        val enqueuedCancelEpoch: Long,
        val ack: CompletableDeferred<Unit>? = null
    ) : ControllerCommand()

    data class Pause(val context: Context, val ack: CompletableDeferred<Unit>? = null) : ControllerCommand()

    data class Resume(
        val context: Context,
        val enqueuedCancelEpoch: Long,
        val ack: CompletableDeferred<Unit>? = null
    ) : ControllerCommand()

    data class Stop(val context: Context, val ack: CompletableDeferred<Unit>? = null) : ControllerCommand()
    data class Reset(val context: Context, val ack: CompletableDeferred<Unit>? = null) : ControllerCommand()
    data class SetRoute(
        val route: RouteDefinition,
        val context: Context,
        val ack: CompletableDeferred<Unit>? = null
    ) : ControllerCommand()

    data class UpdateSpeed(val speedKmh: Double, val ack: CompletableDeferred<Unit>? = null) : ControllerCommand()
    data class UpdateMode(val mode: SimulationMode, val ack: CompletableDeferred<Unit>? = null) : ControllerCommand()
    data class ToggleJitter(val enabled: Boolean, val ack: CompletableDeferred<Unit>? = null) : ControllerCommand()
    data class RestoreSnapshot(val context: Context, val ack: CompletableDeferred<Boolean>) : ControllerCommand()

    data class Tick(
        val generationId: Long,
        val context: Context,
        val ack: CompletableDeferred<Unit>? = null
    ) : ControllerCommand()

    data class ServiceForegroundActive(
        val generationId: Long,
        val ack: CompletableDeferred<Unit>? = null
    ) : ControllerCommand()

    data class ServiceStartFailed(
        val generationId: Long,
        val errorMsg: String,
        val ack: CompletableDeferred<Unit>? = null
    ) : ControllerCommand()

    data class ServiceHandshakeTimeout(
        val generationId: Long,
        val ack: CompletableDeferred<Unit>? = null
    ) : ControllerCommand()

    data class ServiceKilled(
        val generationId: Long,
        val ack: CompletableDeferred<Unit>? = null
    ) : ControllerCommand()

    data class Barrier(val ack: CompletableDeferred<Unit>) : ControllerCommand()
}

/**
 * 全局唯一可信模拟控制器 (Single Source of Truth)。
 *
 * P3.4 最终架构保证：
 * 1. 全局单一 Actor 所有权：所有用户操作、配置更新、服务握手回调、服务销毁通知以及定时 Tick 步进，
 *    100% 通过单一协程消费的 commandChannel 顺序执行，不存在跨协程并发修改 engine / locationAdapter / _state。
 * 2. 非阻塞握手状态机与代次隔离 (generationId)：每次服务启动分配严格递增的 generationId。
 *    Actor 在 PREPARING 期间绝不挂起阻塞通道，Stop/Reset 可随时立即打断；过期代次的成功、失败或销毁回调一律丢弃。
 * 3. 入队取消纪元 (cancelEpoch)：若 Start/Resume 入队后、尚未被消费前即收到 Stop，通过原子纪元比对确定性取消旧启动。
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SimulationController private constructor(context: Context) {

    companion object {
        @Volatile
        private var instance: SimulationController? = null

        fun getInstance(context: Context): SimulationController {
            return instance ?: synchronized(this) {
                instance ?: SimulationController(context.applicationContext).also { instance = it }
            }
        }

        internal fun resetInstanceForTest(context: Context): SimulationController {
            return synchronized(this) {
                instance?.shutdownForTest()
                SimulationController(context.applicationContext).also { instance = it }
            }
        }
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val commandChannel = Channel<ControllerCommand>(Channel.UNLIMITED)

    val engine = RoutePlaybackEngine(
        initialRoute = PresetRoutes.STADIUM_400M,
        initialConfig = SimulationConfig(speedKmh = 12.0, mode = SimulationMode.LOOP)
    )

    val locationAdapter = SystemLocationAdapter()

    private val _state = MutableStateFlow(
        SimulationRunningState(
            executionState = ExecutionState.READY,
            currentRoute = engine.route,
            currentConfig = engine.config,
            currentFrame = engine.getCurrentFrame(),
            elapsedMilliseconds = 0L,
            locationStatus = locationAdapter.currentStatus
        )
    )
    val state: StateFlow<SimulationRunningState> = _state.asStateFlow()

    private var tickJob: Job? = null
    private var handshakeTimeoutJob: Job? = null
    private var lastAdvanceRealtimeMs = 0L
    private var injectedCounter = 0L

    private var generationCounter = 0L

    @Volatile
    var activeGenerationId: Long = 0L
        private set

    private val cancelEpoch = AtomicLong(0L)

    private var pendingStartIsResume: Boolean = false
    private var pendingStartContext: Context? = null
    private val pendingStartAcks = mutableListOf<CompletableDeferred<Unit>>()

    internal var handshakeTimeoutMs: Long = 5000L

    internal var serviceStarter: (Context, Intent) -> Unit = { ctx, intent ->
        ctx.startForegroundService(intent)
    }

    init {
        scope.launch {
            for (cmd in commandChannel) {
                try {
                    when (cmd) {
                        is ControllerCommand.Start -> {
                            startInternal(cmd.context, cmd.enqueuedCancelEpoch, cmd.ack)
                        }
                        is ControllerCommand.Pause -> {
                            pauseInternal(cmd.context)
                            cmd.ack?.complete(Unit)
                        }
                        is ControllerCommand.Resume -> {
                            resumeInternal(cmd.context, cmd.enqueuedCancelEpoch, cmd.ack)
                        }
                        is ControllerCommand.Stop -> {
                            stopInternal(cmd.context)
                            cmd.ack?.complete(Unit)
                        }
                        is ControllerCommand.Reset -> {
                            resetInternal(cmd.context)
                            cmd.ack?.complete(Unit)
                        }
                        is ControllerCommand.SetRoute -> {
                            setRouteInternal(cmd.route, cmd.context)
                            cmd.ack?.complete(Unit)
                        }
                        is ControllerCommand.UpdateSpeed -> {
                            updateSpeedInternal(cmd.speedKmh)
                            cmd.ack?.complete(Unit)
                        }
                        is ControllerCommand.UpdateMode -> {
                            updateModeInternal(cmd.mode)
                            cmd.ack?.complete(Unit)
                        }
                        is ControllerCommand.ToggleJitter -> {
                            toggleJitterInternal(cmd.enabled)
                            cmd.ack?.complete(Unit)
                        }
                        is ControllerCommand.RestoreSnapshot -> {
                            val res = restoreSnapshotInternal(cmd.context)
                            cmd.ack.complete(res)
                        }
                        is ControllerCommand.Tick -> {
                            handleTickInternal(cmd.generationId, cmd.context)
                            cmd.ack?.complete(Unit)
                        }
                        is ControllerCommand.ServiceForegroundActive -> {
                            handleServiceForegroundActiveInternal(cmd.generationId)
                            cmd.ack?.complete(Unit)
                        }
                        is ControllerCommand.ServiceStartFailed -> {
                            handleServiceStartFailedInternal(cmd.generationId, cmd.errorMsg)
                            cmd.ack?.complete(Unit)
                        }
                        is ControllerCommand.ServiceHandshakeTimeout -> {
                            handleServiceHandshakeTimeoutInternal(cmd.generationId)
                            cmd.ack?.complete(Unit)
                        }
                        is ControllerCommand.ServiceKilled -> {
                            handleServiceKilledInternal(cmd.generationId)
                            cmd.ack?.complete(Unit)
                        }
                        is ControllerCommand.Barrier -> {
                            if (commandChannel.isEmpty) {
                                cmd.ack.complete(Unit)
                            } else {
                                commandChannel.trySend(cmd)
                            }
                        }
                    }
                } catch (t: Throwable) {
                    completePendingStartAcks()
                    when (cmd) {
                        is ControllerCommand.Start -> cmd.ack?.completeExceptionally(t)
                        is ControllerCommand.Pause -> cmd.ack?.completeExceptionally(t)
                        is ControllerCommand.Resume -> cmd.ack?.completeExceptionally(t)
                        is ControllerCommand.Stop -> cmd.ack?.completeExceptionally(t)
                        is ControllerCommand.Reset -> cmd.ack?.completeExceptionally(t)
                        is ControllerCommand.SetRoute -> cmd.ack?.completeExceptionally(t)
                        is ControllerCommand.UpdateSpeed -> cmd.ack?.completeExceptionally(t)
                        is ControllerCommand.UpdateMode -> cmd.ack?.completeExceptionally(t)
                        is ControllerCommand.ToggleJitter -> cmd.ack?.completeExceptionally(t)
                        is ControllerCommand.RestoreSnapshot -> cmd.ack.complete(false)
                        is ControllerCommand.Tick -> cmd.ack?.completeExceptionally(t)
                        is ControllerCommand.ServiceForegroundActive -> cmd.ack?.completeExceptionally(t)
                        is ControllerCommand.ServiceStartFailed -> cmd.ack?.completeExceptionally(t)
                        is ControllerCommand.ServiceHandshakeTimeout -> cmd.ack?.completeExceptionally(t)
                        is ControllerCommand.ServiceKilled -> cmd.ack?.completeExceptionally(t)
                        is ControllerCommand.Barrier -> cmd.ack.completeExceptionally(t)
                    }
                }
            }
        }
    }

    private fun enqueueCommand(cmd: ControllerCommand) {
        commandChannel.trySend(cmd)
    }

    private suspend fun sendCommand(cmd: ControllerCommand) {
        commandChannel.send(cmd)
    }

    private fun completePendingStartAcks() {
        val copy = pendingStartAcks.toList()
        pendingStartAcks.clear()
        copy.forEach { it.complete(Unit) }
    }

    fun checkPermissions(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isSystemLocationEnabled(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    // ==========================================
    // 异步外部接口（UI/Service 调用，FIFO 保证，消除 runBlocking）
    // ==========================================

    fun start(context: Context) {
        val epoch = cancelEpoch.get()
        enqueueCommand(ControllerCommand.Start(context, epoch))
    }

    fun pause(context: Context) {
        enqueueCommand(ControllerCommand.Pause(context))
    }

    fun resume(context: Context) {
        val epoch = cancelEpoch.get()
        enqueueCommand(ControllerCommand.Resume(context, epoch))
    }

    fun stop(context: Context) {
        cancelEpoch.incrementAndGet()
        enqueueCommand(ControllerCommand.Stop(context))
    }

    fun reset(context: Context) {
        cancelEpoch.incrementAndGet()
        enqueueCommand(ControllerCommand.Reset(context))
    }

    fun setRoute(route: RouteDefinition, context: Context) {
        cancelEpoch.incrementAndGet()
        enqueueCommand(ControllerCommand.SetRoute(route, context))
    }

    fun updateSpeed(speedKmh: Double) {
        enqueueCommand(ControllerCommand.UpdateSpeed(speedKmh))
    }

    fun updateMode(mode: SimulationMode) {
        enqueueCommand(ControllerCommand.UpdateMode(mode))
    }

    fun toggleJitter(enabled: Boolean) {
        enqueueCommand(ControllerCommand.ToggleJitter(enabled))
    }

    // ==========================================
    // 挂起方法（供测试与协程直接串行调用）
    // ==========================================

    suspend fun startDirect(context: Context) {
        val epoch = cancelEpoch.get()
        val ack = CompletableDeferred<Unit>()
        sendCommand(ControllerCommand.Start(context, epoch, ack))
        ack.await()
    }

    suspend fun pauseDirect(context: Context) {
        val ack = CompletableDeferred<Unit>()
        sendCommand(ControllerCommand.Pause(context, ack))
        ack.await()
    }

    suspend fun resumeDirect(context: Context) {
        val epoch = cancelEpoch.get()
        val ack = CompletableDeferred<Unit>()
        sendCommand(ControllerCommand.Resume(context, epoch, ack))
        ack.await()
    }

    suspend fun stopDirect(context: Context) {
        cancelEpoch.incrementAndGet()
        val ack = CompletableDeferred<Unit>()
        sendCommand(ControllerCommand.Stop(context, ack))
        ack.await()
    }

    suspend fun resetDirect(context: Context) {
        cancelEpoch.incrementAndGet()
        val ack = CompletableDeferred<Unit>()
        sendCommand(ControllerCommand.Reset(context, ack))
        ack.await()
    }

    suspend fun setRouteDirect(route: RouteDefinition, context: Context) {
        cancelEpoch.incrementAndGet()
        val ack = CompletableDeferred<Unit>()
        sendCommand(ControllerCommand.SetRoute(route, context, ack))
        ack.await()
    }

    suspend fun restoreSavedSnapshot(context: Context): Boolean {
        val ack = CompletableDeferred<Boolean>()
        sendCommand(ControllerCommand.RestoreSnapshot(context, ack))
        return ack.await()
    }

    suspend fun updateSpeedDirect(speedKmh: Double) {
        val ack = CompletableDeferred<Unit>()
        sendCommand(ControllerCommand.UpdateSpeed(speedKmh, ack))
        ack.await()
    }

    suspend fun updateModeDirect(mode: SimulationMode) {
        val ack = CompletableDeferred<Unit>()
        sendCommand(ControllerCommand.UpdateMode(mode, ack))
        ack.await()
    }

    suspend fun toggleJitterDirect(enabled: Boolean) {
        val ack = CompletableDeferred<Unit>()
        sendCommand(ControllerCommand.ToggleJitter(enabled, ack))
        ack.await()
    }

    suspend fun tickDirect(generationId: Long = activeGenerationId, context: Context = appContext) {
        val ack = CompletableDeferred<Unit>()
        sendCommand(ControllerCommand.Tick(generationId, context, ack))
        ack.await()
    }

    /**
     * 确定性排空当前通道内所有已入队指令（包括级联产生的握手消息），无需使用固定 delay。
     */
    suspend fun awaitIdle() {
        val ack = CompletableDeferred<Unit>()
        commandChannel.send(ControllerCommand.Barrier(ack))
        ack.await()
    }

    // ==========================================
    // 内部状态机实现（仅在唯一 Actor 协程内顺序执行）
    // ==========================================

    private fun startInternal(
        context: Context,
        enqueuedCancelEpoch: Long,
        ack: CompletableDeferred<Unit>?
    ) {
        // 若该 Start 在队列等待期间已被后续 Stop/Reset 取消，直接放弃启动
        if (enqueuedCancelEpoch != cancelEpoch.get()) {
            ack?.complete(Unit)
            return
        }

        val currentState = _state.value.executionState
        // 限制重复启动（RUNNING 立即幂等完成，PREPARING 挂载等待句柄）
        if (currentState == ExecutionState.RUNNING) {
            ack?.complete(Unit)
            return
        }
        if (currentState == ExecutionState.PREPARING) {
            if (ack != null) pendingStartAcks.add(ack)
            return
        }

        // 若处于 PAUSED 状态，开始操作语义等价于恢复执行
        if (currentState == ExecutionState.PAUSED) {
            resumeInternal(context, enqueuedCancelEpoch, ack)
            return
        }

        // 全新会话启动：清零历史运行时间、位置帧计数与旧错误信息
        _state.update {
            it.copy(
                elapsedMilliseconds = 0L,
                lastInjection = null,
                errorMessage = null
            )
        }
        injectedCounter = 0L

        // 1. 严格前置权限校验
        if (!checkPermissions(context)) {
            _state.update {
                it.copy(
                    executionState = ExecutionState.FAILED,
                    isServiceActive = false,
                    errorMessage = "未授予系统精确定位权限 (ACCESS_FINE_LOCATION)"
                )
            }
            ack?.complete(Unit)
            return
        }

        // 2. 严格系统定位总开关校验
        if (!isSystemLocationEnabled(context)) {
            _state.update {
                it.copy(
                    executionState = ExecutionState.FAILED,
                    isServiceActive = false,
                    errorMessage = "系统位置信息总开关已关闭，请在系统设置中开启定位"
                )
            }
            ack?.complete(Unit)
            return
        }

        // 3. 切换至准备中状态
        _state.update {
            it.copy(
                executionState = ExecutionState.PREPARING,
                isServiceActive = false,
                errorMessage = null
            )
        }

        // 4. 注册系统测试位置提供者
        val providerResult = locationAdapter.startTestProvider(context)
        if (providerResult.isFailure) {
            val err = providerResult.exceptionOrNull()
            _state.update {
                it.copy(
                    executionState = ExecutionState.FAILED,
                    isServiceActive = false,
                    locationStatus = locationAdapter.currentStatus,
                    errorMessage = err?.message ?: "注册测试定位提供者失败"
                )
            }
            ack?.complete(Unit)
            return
        }

        // 5. 分配唯一启动代次并请求启动系统前台服务（非阻塞等待握手回调）
        val genId = ++generationCounter
        activeGenerationId = genId
        pendingStartIsResume = false
        pendingStartContext = context
        if (ack != null) pendingStartAcks.add(ack)

        scheduleHandshakeTimeout(genId)

        try {
            val intent = Intent(context, MockLocationService::class.java).apply {
                action = MockLocationService.ACTION_START
                putExtra(MockLocationService.EXTRA_GENERATION_ID, genId)
            }
            serviceStarter(context, intent)
        } catch (e: Exception) {
            handshakeTimeoutJob?.cancel()
            handshakeTimeoutJob = null
            activeGenerationId = ++generationCounter
            locationAdapter.stopTestProvider(context)
            _state.update {
                it.copy(
                    executionState = ExecutionState.FAILED,
                    isServiceActive = false,
                    locationStatus = locationAdapter.currentStatus,
                    errorMessage = "启动前台定位服务失败: ${e.message}"
                )
            }
            completePendingStartAcks()
        }
    }

    private fun pauseInternal(context: Context) {
        if (engine.status == SimulationStatus.RUNNING && _state.value.executionState == ExecutionState.RUNNING) {
            engine.pause()
            tickJob?.cancel()
            tickJob = null

            _state.update {
                it.copy(
                    executionState = ExecutionState.PAUSED,
                    currentFrame = engine.getCurrentFrame()
                )
            }

            MockLocationService.updateNotificationContent(
                context,
                title = "我爱乐跑：已暂停",
                content = "保持测试定位环境就绪 · 单击继续"
            )

            SimulationPersistence.saveSnapshot(
                context,
                engine.createSnapshot(_state.value.elapsedMilliseconds, System.currentTimeMillis())
            )
        }
    }

    private fun resumeInternal(
        context: Context,
        enqueuedCancelEpoch: Long,
        ack: CompletableDeferred<Unit>?
    ) {
        if (enqueuedCancelEpoch != cancelEpoch.get()) {
            ack?.complete(Unit)
            return
        }

        if (_state.value.executionState != ExecutionState.PAUSED) {
            ack?.complete(Unit)
            return
        }

        if (!checkPermissions(context) || !isSystemLocationEnabled(context)) {
            _state.update {
                it.copy(
                    executionState = ExecutionState.FAILED,
                    isServiceActive = false,
                    errorMessage = "恢复失败：定位权限被收回或系统定位已关闭"
                )
            }
            ack?.complete(Unit)
            return
        }

        // 若前台服务仍处于活跃状态，直接恢复引擎与步进定时器
        if (_state.value.isServiceActive && activeGenerationId > 0L) {
            engine.resume()
            lastAdvanceRealtimeMs = SystemClock.elapsedRealtime()
            val frame = engine.getCurrentFrame()
            _state.update {
                it.copy(
                    executionState = ExecutionState.RUNNING,
                    currentFrame = frame,
                    isServiceActive = true,
                    errorMessage = null
                )
            }
            updateRunningNotification(context, frame, isMockSuccessful = true)
            startTickTimer(context, activeGenerationId)
            ack?.complete(Unit)
            return
        }

        // 若服务未激活（如快照恢复或冷启动恢复），进入 PREPARING 走完整握手流程
        _state.update {
            it.copy(
                executionState = ExecutionState.PREPARING,
                isServiceActive = false,
                errorMessage = null
            )
        }

        val providerResult = locationAdapter.startTestProvider(context)
        if (providerResult.isFailure) {
            _state.update {
                it.copy(
                    executionState = ExecutionState.FAILED,
                    isServiceActive = false,
                    locationStatus = locationAdapter.currentStatus,
                    errorMessage = providerResult.exceptionOrNull()?.message ?: "重新注册测试定位提供者失败"
                )
            }
            ack?.complete(Unit)
            return
        }

        val genId = ++generationCounter
        activeGenerationId = genId
        pendingStartIsResume = true
        pendingStartContext = context
        if (ack != null) pendingStartAcks.add(ack)

        scheduleHandshakeTimeout(genId)

        try {
            val intent = Intent(context, MockLocationService::class.java).apply {
                action = MockLocationService.ACTION_START
                putExtra(MockLocationService.EXTRA_GENERATION_ID, genId)
            }
            serviceStarter(context, intent)
        } catch (e: Exception) {
            handshakeTimeoutJob?.cancel()
            handshakeTimeoutJob = null
            activeGenerationId = ++generationCounter
            locationAdapter.stopTestProvider(context)
            _state.update {
                it.copy(
                    executionState = ExecutionState.FAILED,
                    isServiceActive = false,
                    locationStatus = locationAdapter.currentStatus,
                    errorMessage = "恢复前台服务失败: ${e.message}"
                )
            }
            completePendingStartAcks()
        }
    }

    private fun scheduleHandshakeTimeout(generationId: Long) {
        handshakeTimeoutJob?.cancel()
        val timeout = handshakeTimeoutMs
        handshakeTimeoutJob = scope.launch {
            delay(timeout)
            sendCommand(ControllerCommand.ServiceHandshakeTimeout(generationId))
        }
    }

    private fun handleServiceForegroundActiveInternal(generationId: Long) {
        // 严格校验代次与 PREPARING 状态：旧代次或已停止/失败后的迟到回调一律丢弃
        if (generationId <= 0L || generationId != activeGenerationId) {
            return
        }
        if (_state.value.executionState != ExecutionState.PREPARING) {
            return
        }

        handshakeTimeoutJob?.cancel()
        handshakeTimeoutJob = null

        val ctx = pendingStartContext ?: appContext
        if (pendingStartIsResume) {
            engine.resume()
        } else {
            engine.start()
        }
        lastAdvanceRealtimeMs = SystemClock.elapsedRealtime()
        val frame = engine.getCurrentFrame()

        _state.update {
            it.copy(
                executionState = ExecutionState.RUNNING,
                locationStatus = locationAdapter.currentStatus,
                currentFrame = frame,
                isServiceActive = true,
                errorMessage = null
            )
        }

        updateRunningNotification(ctx, frame, isMockSuccessful = true)
        startTickTimer(ctx, generationId)
        completePendingStartAcks()
    }

    private fun handleServiceStartFailedInternal(generationId: Long, errorMsg: String) {
        if (generationId <= 0L || generationId != activeGenerationId) {
            return
        }
        val currentState = _state.value.executionState
        if (currentState != ExecutionState.PREPARING &&
            currentState != ExecutionState.RUNNING &&
            currentState != ExecutionState.PAUSED
        ) {
            return
        }

        handshakeTimeoutJob?.cancel()
        handshakeTimeoutJob = null
        tickJob?.cancel()
        tickJob = null
        activeGenerationId = ++generationCounter

        val ctx = pendingStartContext ?: appContext
        engine.stop()
        locationAdapter.stopTestProvider(ctx)
        stopServiceInternal(ctx)
        MockLocationService.cancelNotification(ctx)

        _state.update {
            it.copy(
                executionState = ExecutionState.FAILED,
                isServiceActive = false,
                locationStatus = locationAdapter.currentStatus,
                errorMessage = errorMsg
            )
        }
        completePendingStartAcks()
    }

    private fun handleServiceHandshakeTimeoutInternal(generationId: Long) {
        if (generationId <= 0L || generationId != activeGenerationId) {
            return
        }
        if (_state.value.executionState != ExecutionState.PREPARING) {
            return
        }

        handshakeTimeoutJob?.cancel()
        handshakeTimeoutJob = null
        tickJob?.cancel()
        tickJob = null
        activeGenerationId = ++generationCounter

        val ctx = pendingStartContext ?: appContext
        engine.stop()
        locationAdapter.stopTestProvider(ctx)
        stopServiceInternal(ctx)
        MockLocationService.cancelNotification(ctx)

        val timeoutLabel = if (handshakeTimeoutMs >= 1000L) "${handshakeTimeoutMs / 1000}秒" else "${handshakeTimeoutMs}毫秒"
        val actionLabel = if (pendingStartIsResume) "恢复" else "启动"
        _state.update {
            it.copy(
                executionState = ExecutionState.FAILED,
                isServiceActive = false,
                locationStatus = locationAdapter.currentStatus,
                errorMessage = "前台服务${actionLabel}超时(${timeoutLabel})，未收到系统前台激活确认"
            )
        }
        completePendingStartAcks()
    }

    private fun stopInternal(context: Context) {
        handshakeTimeoutJob?.cancel()
        handshakeTimeoutJob = null
        tickJob?.cancel()
        tickJob = null
        activeGenerationId = ++generationCounter

        if (_state.value.executionState == ExecutionState.STOPPED && !_state.value.isServiceActive) {
            completePendingStartAcks()
            return
        }

        engine.stop()
        locationAdapter.stopTestProvider(context)
        stopServiceInternal(context)
        MockLocationService.cancelNotification(context)

        _state.update {
            it.copy(
                executionState = ExecutionState.STOPPED,
                locationStatus = locationAdapter.currentStatus,
                currentFrame = engine.getCurrentFrame(),
                isServiceActive = false
            )
        }

        SimulationPersistence.clearSnapshot(context)
        completePendingStartAcks()
    }

    private fun resetInternal(context: Context) {
        stopInternal(context)
        engine.reset()
        injectedCounter = 0L
        lastAdvanceRealtimeMs = 0L
        _state.update {
            it.copy(
                executionState = ExecutionState.READY,
                currentFrame = engine.getCurrentFrame(),
                elapsedMilliseconds = 0L,
                lastInjection = null,
                isServiceActive = false,
                errorMessage = null
            )
        }
        SimulationPersistence.clearSnapshot(context)
    }

    private fun setRouteInternal(route: RouteDefinition, context: Context) {
        stopInternal(context)
        engine.setRoute(route)
        injectedCounter = 0L
        lastAdvanceRealtimeMs = 0L
        _state.update {
            it.copy(
                executionState = ExecutionState.READY,
                currentRoute = route,
                currentFrame = engine.getCurrentFrame(),
                elapsedMilliseconds = 0L,
                lastInjection = null,
                isServiceActive = false,
                errorMessage = null
            )
        }
    }

    private fun updateSpeedInternal(speedKmh: Double) {
        val newConfig = engine.config.copy(speedKmh = speedKmh)
        engine.updateConfig(newConfig)
        _state.update { it.copy(currentConfig = newConfig) }
    }

    private fun updateModeInternal(mode: SimulationMode) {
        val newConfig = engine.config.copy(mode = mode)
        engine.updateConfig(newConfig)
        _state.update {
            it.copy(
                currentConfig = newConfig,
                currentFrame = engine.getCurrentFrame()
            )
        }
    }

    private fun toggleJitterInternal(enabled: Boolean) {
        val newConfig = engine.config.copy(naturalJitter = enabled)
        engine.updateConfig(newConfig)
        _state.update { it.copy(currentConfig = newConfig) }
    }

    private fun restoreSnapshotInternal(context: Context): Boolean {
        val snapshot = SimulationPersistence.loadSnapshot(context) ?: return false
        val matchedRoute = PresetRoutes.ALL.find { it.id == snapshot.routeId } ?: engine.route
        engine.setRoute(matchedRoute)
        engine.restoreFromSnapshot(snapshot)

        _state.update {
            it.copy(
                executionState = ExecutionState.PAUSED,
                currentRoute = matchedRoute,
                currentConfig = engine.config,
                currentFrame = engine.getCurrentFrame(),
                elapsedMilliseconds = snapshot.elapsedMilliseconds.coerceAtLeast(0L),
                isServiceActive = false,
                errorMessage = null
            )
        }
        return true
    }

    private fun startTickTimer(context: Context, generationId: Long) {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (isActive && activeGenerationId == generationId) {
                val interval = engine.config.updateIntervalMs.coerceAtLeast(50L)
                delay(interval)
                if (!isActive || activeGenerationId != generationId) break
                sendCommand(ControllerCommand.Tick(generationId, context))
            }
        }
    }

    private fun handleTickInternal(generationId: Long, context: Context) {
        // 严格代次与状态校验：非当前活跃 RUNNING 会话的 Tick 一律丢弃
        if (generationId <= 0L || generationId != activeGenerationId) {
            return
        }
        if (_state.value.executionState != ExecutionState.RUNNING || engine.status != SimulationStatus.RUNNING) {
            return
        }

        val interval = engine.config.updateIntervalMs
        val nowRealtime = SystemClock.elapsedRealtime()
        val delta = if (lastAdvanceRealtimeMs > 0L) {
            (nowRealtime - lastAdvanceRealtimeMs).coerceAtLeast(1L)
        } else {
            interval
        }
        lastAdvanceRealtimeMs = nowRealtime

        val frame = engine.advance(delta, System.currentTimeMillis())

        val injectSuccess = locationAdapter.injectLocation(context, frame)
        if (injectSuccess) {
            injectedCounter++
        }

        val injectionRecord = LocationInjectionRecord(
            lastInjectedPoint = if (injectSuccess) frame.point else null,
            lastInjectedTimestampMs = System.currentTimeMillis(),
            totalInjectedCount = injectedCounter,
            isMockSuccessful = injectSuccess,
            errorMessage = if (!injectSuccess) locationAdapter.currentStatus.message else null
        )

        _state.update {
            it.copy(
                currentFrame = frame,
                elapsedMilliseconds = it.elapsedMilliseconds + delta,
                locationStatus = locationAdapter.currentStatus,
                lastInjection = injectionRecord
            )
        }

        updateRunningNotification(context, frame, injectSuccess)

        if (frame.isFinished) {
            handlePlaybackFinished(context)
        }
    }

    private fun updateRunningNotification(
        context: Context,
        frame: SimulationFrame,
        isMockSuccessful: Boolean
    ) {
        val distKm = String.format(Locale.ROOT, "%.2f", frame.traveledDistanceMeters / 1000.0)
        val speedKmh = String.format(Locale.ROOT, "%.1f", frame.speedMps * 3.6)
        val paceMin = if (frame.speedMps > 0.1f) {
            val paceSeconds = (1000.0 / frame.speedMps).toInt()
            "${paceSeconds / 60}'${String.format(Locale.ROOT, "%02d", paceSeconds % 60)}''"
        } else {
            "--'--''"
        }

        if (isMockSuccessful) {
            MockLocationService.updateNotificationContent(
                context,
                title = "我爱乐跑：${engine.route.name} ($distKm km)",
                content = "速度: $speedKmh km/h (配速 $paceMin/km) · 圈数: ${frame.completedLoops}"
            )
        } else {
            MockLocationService.updateNotificationContent(
                context,
                title = "我爱乐跑：定位注入受阻",
                content = "警告：系统未采纳位置帧 · 请检查开发者选项绑定"
            )
        }
    }

    private fun handlePlaybackFinished(context: Context) {
        handshakeTimeoutJob?.cancel()
        handshakeTimeoutJob = null
        tickJob?.cancel()
        tickJob = null
        activeGenerationId = ++generationCounter

        locationAdapter.stopTestProvider(context)
        stopServiceInternal(context)

        _state.update {
            it.copy(
                executionState = ExecutionState.FINISHED,
                isServiceActive = false,
                locationStatus = locationAdapter.currentStatus
            )
        }

        SimulationPersistence.clearSnapshot(context)

        // 前台服务结束后不得重新发布带暂停/停止动作的常驻通知。
        // 完成摘要由保留 FINISHED 状态的应用界面负责展示。
        MockLocationService.cancelNotification(context)
    }

    private fun stopServiceInternal(context: Context) {
        try {
            val intent = Intent(context, MockLocationService::class.java)
            context.stopService(intent)
        } catch (_: Exception) {}
    }

    fun onServiceForegroundActive(generationId: Long = activeGenerationId) {
        enqueueCommand(ControllerCommand.ServiceForegroundActive(generationId))
    }

    fun onServiceStartFailed(errorMsg: String, generationId: Long = activeGenerationId) {
        enqueueCommand(ControllerCommand.ServiceStartFailed(generationId, errorMsg))
    }

    private fun handleServiceKilledInternal(generationId: Long) {
        // 严格过滤过期代次的销毁回调，防止旧 Service 销毁中断新启动的会话
        if (generationId <= 0L || generationId != activeGenerationId) {
            return
        }

        handshakeTimeoutJob?.cancel()
        handshakeTimeoutJob = null
        tickJob?.cancel()
        tickJob = null
        activeGenerationId = ++generationCounter

        val ctx = pendingStartContext ?: appContext
        locationAdapter.stopTestProvider(ctx)

        val currentState = _state.value.executionState
        if (currentState == ExecutionState.RUNNING ||
            currentState == ExecutionState.PAUSED ||
            currentState == ExecutionState.PREPARING
        ) {
            engine.stop()
            MockLocationService.cancelNotification(ctx)
            _state.update {
                it.copy(
                    executionState = ExecutionState.FAILED,
                    isServiceActive = false,
                    locationStatus = locationAdapter.currentStatus,
                    errorMessage = "前台定位服务已被系统异常销毁"
                )
            }
        } else {
            _state.update {
                it.copy(
                    isServiceActive = false,
                    locationStatus = locationAdapter.currentStatus
                )
            }
        }
        completePendingStartAcks()
    }

    suspend fun onServiceKilledDirect(generationId: Long = activeGenerationId) {
        val ack = CompletableDeferred<Unit>()
        sendCommand(ControllerCommand.ServiceKilled(generationId, ack))
        ack.await()
    }

    fun onServiceKilled(generationId: Long = activeGenerationId) {
        enqueueCommand(ControllerCommand.ServiceKilled(generationId))
    }

    internal fun shutdownForTest() {
        handshakeTimeoutJob?.cancel()
        tickJob?.cancel()
        commandChannel.close()
    }
}

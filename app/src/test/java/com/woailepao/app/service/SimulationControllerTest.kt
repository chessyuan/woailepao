package com.woailepao.app.service

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import androidx.test.core.app.ApplicationProvider
import com.woailepao.app.domain.model.SimulationMode
import com.woailepao.app.domain.preset.PresetRoutes
import com.woailepao.app.location.SystemLocationState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLocationManager
import org.robolectric.shadows.ShadowNotificationManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SimulationControllerTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var controller: SimulationController
    private lateinit var shadowLocationManager: ShadowLocationManager
    private lateinit var shadowNotificationManager: ShadowNotificationManager

    @Before
    fun setup() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            shadowLocationManager = shadowOf(lm)
            shadowLocationManager.setLocationEnabled(true)

            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            shadowNotificationManager = shadowOf(nm)

            controller = SimulationController.resetInstanceForTest(context)
            controller.handshakeTimeoutMs = 5000L
            controller.serviceStarter = { ctx, intent ->
                val genId = intent.getLongExtra(MockLocationService.EXTRA_GENERATION_ID, -1L)
                SimulationController.getInstance(ctx).onServiceForegroundActive(genId)
            }
            controller.resetDirect(context)
            controller.setRouteDirect(PresetRoutes.STADIUM_400M, context)
            // 控制器是进程单例：清理前一测试遗留的目标距离，
            // 避免完成边界测试影响其它用例。
            controller.engine.updateConfig(controller.engine.config.copy(targetDistanceMeters = null))
        }
    }

    @Test
    fun testInitialStateIsReady() {
        val state = controller.state.value
        assertEquals(ExecutionState.READY, state.executionState)
        assertEquals(0L, state.elapsedMilliseconds)
        assertFalse(state.isServiceActive)
        assertNotNull(state.currentRoute)
    }

    @Test
    fun testStartWithoutPermissionFailsWithExplicitError() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)

            controller.startDirect(context)

            val state = controller.state.value
            assertEquals(ExecutionState.FAILED, state.executionState)
            assertFalse(state.isServiceActive)
            assertTrue(state.errorMessage?.contains("未授予系统精确定位权限") == true)
        }
    }

    @Test
    fun testStartWithLocationDisabledFailsWithExplicitError() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(false)

            controller.startDirect(context)

            val state = controller.state.value
            assertEquals(ExecutionState.FAILED, state.executionState)
            assertFalse(state.isServiceActive)
            assertTrue(state.errorMessage?.contains("系统位置信息总开关已关闭") == true)
        }
    }

    @Test
    fun testDoubleStartIsIdempotent() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            var launchCount = 0
            controller.serviceStarter = { ctx, intent ->
                launchCount++
                val genId = intent.getLongExtra(MockLocationService.EXTRA_GENERATION_ID, -1L)
                SimulationController.getInstance(ctx).onServiceForegroundActive(genId)
            }

            controller.startDirect(context)
            assertEquals(ExecutionState.RUNNING, controller.state.value.executionState)
            assertEquals(1, launchCount)

            // 二次启动，必须严格幂等忽略，不重复拉起前台服务
            controller.startDirect(context)
            assertEquals(ExecutionState.RUNNING, controller.state.value.executionState)
            assertTrue(controller.state.value.isServiceActive)
            assertEquals(1, launchCount)

            controller.stopDirect(context)
        }
    }

    @Test
    fun testStopIsIdempotent() {
        runBlocking {
            controller.stopDirect(context)
            assertEquals(ExecutionState.STOPPED, controller.state.value.executionState)

            // 多次停止无任何副作用
            controller.stopDirect(context)
            controller.stopDirect(context)
            assertEquals(ExecutionState.STOPPED, controller.state.value.executionState)
            assertFalse(controller.state.value.isServiceActive)
        }
    }

    @Test
    fun testNotificationActionsPauseResumeStop() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            controller.startDirect(context)
            assertEquals(ExecutionState.RUNNING, controller.state.value.executionState)

            val serviceController = Robolectric.buildService(MockLocationService::class.java).create()
            val service = serviceController.get()

            // 1. 仅通过 Service Intent 模拟通知栏触发 ACTION_PAUSE（禁止在测试里手工调 pauseDirect）
            val intentPause = Intent(context, MockLocationService::class.java).apply {
                action = MockLocationService.ACTION_PAUSE
            }
            service.onStartCommand(intentPause, 0, 1)
            controller.awaitIdle()
            assertEquals(ExecutionState.PAUSED, controller.state.value.executionState)
            val pausedNotif = shadowNotificationManager.getNotification(MockLocationService.NOTIFICATION_ID)
            assertNotNull(pausedNotif)
            assertEquals("继续", pausedNotif.actions[0].title.toString())
            assertEquals("停止", pausedNotif.actions[1].title.toString())

            // 2. 仅通过 Service Intent 模拟通知栏触发 ACTION_RESUME
            val intentResume = Intent(context, MockLocationService::class.java).apply {
                action = MockLocationService.ACTION_RESUME
            }
            service.onStartCommand(intentResume, 0, 2)
            controller.awaitIdle()
            assertEquals(ExecutionState.RUNNING, controller.state.value.executionState)
            val runningNotif = shadowNotificationManager.getNotification(MockLocationService.NOTIFICATION_ID)
            assertNotNull(runningNotif)
            assertEquals("暂停", runningNotif.actions[0].title.toString())
            assertEquals("停止", runningNotif.actions[1].title.toString())

            // 3. 仅通过 Service Intent 模拟通知栏触发 ACTION_STOP
            val intentStop = Intent(context, MockLocationService::class.java).apply {
                action = MockLocationService.ACTION_STOP
            }
            service.onStartCommand(intentStop, 0, 3)
            controller.awaitIdle()
            assertEquals(ExecutionState.STOPPED, controller.state.value.executionState)
            assertFalse(controller.state.value.isServiceActive)
            assertEquals(SystemLocationState.STOPPED, controller.locationAdapter.currentStatus.state)
            assertNull(shadowNotificationManager.getNotification(MockLocationService.NOTIFICATION_ID))

            serviceController.destroy()
        }
    }

    @Test
    fun testServiceDestroyCleansUpZombieRunningState() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            controller.startDirect(context)
            assertEquals(ExecutionState.RUNNING, controller.state.value.executionState)
            val activeGen = controller.activeGenerationId

            // 服务被系统意外强制销毁（携带当前活跃代次）
            controller.onServiceKilledDirect(activeGen)

            val stateAfterKill = controller.state.value
            assertEquals(ExecutionState.FAILED, stateAfterKill.executionState)
            assertFalse(stateAfterKill.isServiceActive)
            assertEquals(SystemLocationState.STOPPED, controller.locationAdapter.currentStatus.state)
            assertTrue(stateAfterKill.errorMessage?.contains("已被系统异常销毁") == true)
            assertNull(shadowNotificationManager.getNotification(MockLocationService.NOTIFICATION_ID))
        }
    }

    @Test
    fun testSnapshotPersistenceAndRecoveryCycle() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            controller.updateSpeedDirect(16.0)
            controller.updateModeDirect(SimulationMode.SHUTTLE)
            controller.startDirect(context)
            controller.tickDirect()

            controller.pauseDirect(context)
            assertEquals(ExecutionState.PAUSED, controller.state.value.executionState)

            val elapsedBefore = controller.state.value.elapsedMilliseconds
            assertTrue(elapsedBefore > 0L)

            // 模拟进程冷启动：重置内存引擎状态（保留磁盘快照文件）
            controller.engine.reset()

            // 从落盘快照安全恢复至 PAUSED
            val restored = controller.restoreSavedSnapshot(context)
            assertTrue(restored)

            val restoredState = controller.state.value
            assertEquals(ExecutionState.PAUSED, restoredState.executionState)
            assertEquals(16.0, restoredState.currentConfig.speedKmh, 0.01)
            assertEquals(SimulationMode.SHUTTLE, restoredState.currentConfig.mode)
            assertEquals(elapsedBefore, restoredState.elapsedMilliseconds)
            assertFalse(restoredState.isServiceActive)

            // 恢复快照后用户点击继续，必须重新走完整握手并进入 RUNNING
            controller.resumeDirect(context)
            assertEquals(ExecutionState.RUNNING, controller.state.value.executionState)
            assertTrue(controller.state.value.isServiceActive)

            controller.stopDirect(context)
        }
    }

    @Test
    fun testServiceStartThrowsFailsImmediatelyAndRollsBack() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            controller.serviceStarter = { _, _ ->
                throw RuntimeException("ForegroundServiceStartNotAllowedException")
            }

            controller.startDirect(context)

            val state = controller.state.value
            assertEquals(ExecutionState.FAILED, state.executionState)
            assertFalse(state.isServiceActive)
            assertTrue(state.errorMessage?.contains("ForegroundServiceStartNotAllowedException") == true)
            assertEquals(SystemLocationState.STOPPED, controller.locationAdapter.currentStatus.state)
            assertNull(shadowNotificationManager.getNotification(MockLocationService.NOTIFICATION_ID))
        }
    }

    @Test
    fun testServiceStartTimeoutFailsAndTeardown() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            // 模拟服务启动无响应（未调用 onServiceForegroundActive）
            controller.serviceStarter = { _, _ -> /* no-op */ }
            controller.handshakeTimeoutMs = 60L

            controller.startDirect(context)

            val state = controller.state.value
            assertEquals(ExecutionState.FAILED, state.executionState)
            assertFalse(state.isServiceActive)
            assertTrue(state.errorMessage?.contains("超时") == true)
            assertEquals(SystemLocationState.STOPPED, controller.locationAdapter.currentStatus.state)
            assertNull(shadowNotificationManager.getNotification(MockLocationService.NOTIFICATION_ID))
        }
    }

    @Test
    fun testServiceHandshakeFailureReportsExplicitError() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            // 模拟服务启动抛出异常并携带代次通知 controller.onServiceStartFailed
            controller.serviceStarter = { ctx, intent ->
                val genId = intent.getLongExtra(MockLocationService.EXTRA_GENERATION_ID, -1L)
                SimulationController.getInstance(ctx).onServiceStartFailed("前台服务通知缺少权限", genId)
            }

            controller.startDirect(context)

            val state = controller.state.value
            assertEquals(ExecutionState.FAILED, state.executionState)
            assertFalse(state.isServiceActive)
            assertTrue(state.errorMessage?.contains("前台服务通知缺少权限") == true)
            assertEquals(SystemLocationState.STOPPED, controller.locationAdapter.currentStatus.state)
            assertNull(shadowNotificationManager.getNotification(MockLocationService.NOTIFICATION_ID))
        }
    }

    @Test
    fun testRapidConsecutiveClicksExecuteInFifoOrder() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            // 连续快速调用 start -> stop -> start，不使用固定 delay，通过 awaitIdle 确定性排空
            controller.start(context)
            controller.stop(context)
            controller.start(context)
            controller.awaitIdle()

            // 最终状态必须为最后一次 start 后的 RUNNING
            assertEquals(ExecutionState.RUNNING, controller.state.value.executionState)
            assertTrue(controller.state.value.isServiceActive)

            controller.stopDirect(context)
            assertEquals(ExecutionState.STOPPED, controller.state.value.executionState)
        }
    }

    @Test
    fun testPauseResumeStopInFifoOrder() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            controller.startDirect(context)
            assertEquals(ExecutionState.RUNNING, controller.state.value.executionState)

            // 连续快速调用 pause -> resume -> stop
            controller.pause(context)
            controller.resume(context)
            controller.stop(context)
            controller.awaitIdle()

            // 最终状态必须为严格顺序终止的 STOPPED
            assertEquals(ExecutionState.STOPPED, controller.state.value.executionState)
            assertFalse(controller.state.value.isServiceActive)
        }
    }

    @Test
    fun testStopWhilePreparingCancelsHandshakeImmediately() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            // 设置长超时且不立即回调握手，验证 PREPARING 期间 Stop 立即中断而不阻塞
            controller.serviceStarter = { _, _ -> /* no-op */ }
            controller.handshakeTimeoutMs = 10000L

            controller.start(context)
            controller.awaitIdle()
            assertEquals(ExecutionState.PREPARING, controller.state.value.executionState)

            controller.stopDirect(context)
            assertEquals(ExecutionState.STOPPED, controller.state.value.executionState)
            assertFalse(controller.state.value.isServiceActive)
            assertEquals(SystemLocationState.STOPPED, controller.locationAdapter.currentStatus.state)
        }
    }

    @Test
    fun testLateServiceForegroundActiveFromStaleGenerationIsIgnored() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            var capturedGenId = -1L
            controller.serviceStarter = { _, intent ->
                capturedGenId = intent.getLongExtra(MockLocationService.EXTRA_GENERATION_ID, -1L)
            }
            controller.handshakeTimeoutMs = 10000L

            controller.start(context)
            controller.awaitIdle()
            assertEquals(ExecutionState.PREPARING, controller.state.value.executionState)
            assertTrue(capturedGenId > 0L)

            // 用户在握手完成前停止
            controller.stopDirect(context)
            assertEquals(ExecutionState.STOPPED, controller.state.value.executionState)
            assertFalse(controller.state.value.isServiceActive)

            // 旧服务的迟到成功回调到达，绝对不能把 STOPPED 改回 RUNNING 或设置 isServiceActive=true
            controller.onServiceForegroundActive(capturedGenId)
            controller.awaitIdle()

            assertEquals(ExecutionState.STOPPED, controller.state.value.executionState)
            assertFalse(controller.state.value.isServiceActive)
            assertEquals(SystemLocationState.STOPPED, controller.locationAdapter.currentStatus.state)
        }
    }

    @Test
    fun testLateFailureAndKilledCallbacksFromStaleGenerationDoNotCorruptNewSession() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            val launchedGens = mutableListOf<Long>()
            controller.serviceStarter = { ctx, intent ->
                val genId = intent.getLongExtra(MockLocationService.EXTRA_GENERATION_ID, -1L)
                launchedGens.add(genId)
                // 仅第二次启动立即确认就绪
                if (launchedGens.size == 2) {
                    SimulationController.getInstance(ctx).onServiceForegroundActive(genId)
                }
            }
            controller.handshakeTimeoutMs = 10000L

            // 第一次启动进入 PREPARING，随后立即停止并开启第二次会话
            controller.start(context)
            controller.awaitIdle()
            val staleGen = launchedGens.first()

            controller.stopDirect(context)
            controller.startDirect(context)

            val activeGen = launchedGens.last()
            assertNotEquals(staleGen, activeGen)
            assertEquals(ExecutionState.RUNNING, controller.state.value.executionState)
            assertTrue(controller.state.value.isServiceActive)

            // 此时旧服务 (staleGen) 的失败回调与 onDestroy 回调迟到触发
            controller.onServiceStartFailed("旧服务延迟失败", staleGen)
            controller.onServiceKilled(staleGen)
            controller.awaitIdle()

            // 新会话必须完好无损，绝不被旧代次回调中断
            assertEquals(ExecutionState.RUNNING, controller.state.value.executionState)
            assertTrue(controller.state.value.isServiceActive)
            assertEquals(SystemLocationState.ACTIVE, controller.locationAdapter.currentStatus.state)

            controller.stopDirect(context)
        }
    }

    @Test
    fun testStopEnqueuedBeforeStartIsConsumedPreventsServiceLaunch() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            var launchCount = 0
            controller.serviceStarter = { ctx, intent ->
                launchCount++
                val genId = intent.getLongExtra(MockLocationService.EXTRA_GENERATION_ID, -1L)
                SimulationController.getInstance(ctx).onServiceForegroundActive(genId)
            }

            // 同步连续入队 start 与 stop（stop 在入队瞬间递增 cancelEpoch）
            controller.start(context)
            controller.stop(context)
            controller.awaitIdle()

            assertEquals(ExecutionState.STOPPED, controller.state.value.executionState)
            assertFalse(controller.state.value.isServiceActive)
            assertEquals(0, launchCount)
            assertEquals(SystemLocationState.STOPPED, controller.locationAdapter.currentStatus.state)
        }
    }

    @Test
    fun testStopAndRestartRaceWithOutOfOrderHandshakeCallbacks() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            val launchedGens = mutableListOf<Long>()
            controller.serviceStarter = { _, intent ->
                launchedGens.add(intent.getLongExtra(MockLocationService.EXTRA_GENERATION_ID, -1L))
            }
            controller.handshakeTimeoutMs = 10000L

            controller.start(context)
            controller.awaitIdle()
            val gen1 = launchedGens[0]
            assertEquals(ExecutionState.PREPARING, controller.state.value.executionState)

            controller.stop(context)
            controller.start(context)
            controller.awaitIdle()
            val gen2 = launchedGens[1]
            assertNotEquals(gen1, gen2)
            assertEquals(ExecutionState.PREPARING, controller.state.value.executionState)

            // gen1 的握手先到，必须被忽略，保持 gen2 的 PREPARING
            controller.onServiceForegroundActive(gen1)
            controller.awaitIdle()
            assertEquals(ExecutionState.PREPARING, controller.state.value.executionState)
            assertFalse(controller.state.value.isServiceActive)

            // gen2 的握手到达，正式进入 RUNNING
            controller.onServiceForegroundActive(gen2)
            controller.awaitIdle()
            assertEquals(ExecutionState.RUNNING, controller.state.value.executionState)
            assertTrue(controller.state.value.isServiceActive)

            controller.stopDirect(context)
        }
    }

    @Test
    fun testStopReleasesProviderCancelsNotificationAndBlocksFurtherTicks() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            controller.startDirect(context)
            val genId = controller.activeGenerationId
            controller.tickDirect(genId, context)

            assertEquals(ExecutionState.RUNNING, controller.state.value.executionState)
            assertEquals(1L, controller.state.value.lastInjection?.totalInjectedCount)
            assertNotNull(shadowNotificationManager.getNotification(MockLocationService.NOTIFICATION_ID))

            // 停止运行（STOPPED 保留当次已跑里程供查看，但禁止后续 Tick 继续推进）
            controller.stopDirect(context)
            val distanceAtStop = controller.state.value.currentFrame.traveledDistanceMeters
            assertTrue(distanceAtStop > 0.0)
            assertEquals(ExecutionState.STOPPED, controller.state.value.executionState)
            assertEquals(SystemLocationState.STOPPED, controller.locationAdapter.currentStatus.state)
            assertNull(shadowNotificationManager.getNotification(MockLocationService.NOTIFICATION_ID))

            // 停止后若仍有旧代次 Tick 到达，绝不推进引擎、不注入位置、不重新弹出通知
            controller.tickDirect(genId, context)
            assertEquals(1L, controller.state.value.lastInjection?.totalInjectedCount)
            assertEquals(distanceAtStop, controller.state.value.currentFrame.traveledDistanceMeters, 1e-9)
            assertEquals(SystemLocationState.STOPPED, controller.locationAdapter.currentStatus.state)
            assertNull(shadowNotificationManager.getNotification(MockLocationService.NOTIFICATION_ID))
        }
    }

    @Test
    fun testSingleActorSerializesTickAndLiveConfigMutations() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            controller.startDirect(context)
            val genId = controller.activeGenerationId

            // 在运行中交错发送 Tick、改速、切模式、开关抖动与切换路线
            controller.tickDirect(genId, context)
            controller.updateSpeed(18.0)
            controller.updateMode(SimulationMode.SHUTTLE)
            controller.toggleJitter(true)
            controller.tickDirect(genId, context)
            controller.awaitIdle()

            assertEquals(ExecutionState.RUNNING, controller.state.value.executionState)
            assertEquals(18.0, controller.state.value.currentConfig.speedKmh, 0.01)
            assertEquals(SimulationMode.SHUTTLE, controller.state.value.currentConfig.mode)
            assertTrue(controller.state.value.currentConfig.naturalJitter)
            assertEquals(2L, controller.state.value.lastInjection?.totalInjectedCount)

            // 运行中切换路线：必须自动停止当前模拟并重置为新路线的 READY 状态
            controller.setRoute(PresetRoutes.CAMPUS_LAKE_2500M, context)
            controller.awaitIdle()

            assertEquals(ExecutionState.READY, controller.state.value.executionState)
            assertFalse(controller.state.value.isServiceActive)
            assertEquals(PresetRoutes.CAMPUS_LAKE_2500M.id, controller.state.value.currentRoute.id)
            assertEquals(SystemLocationState.STOPPED, controller.locationAdapter.currentStatus.state)
        }
    }

    @Test
    fun testNaturalCompletionMustNotLeaveOngoingNotification() {
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app).grantPermissions(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            shadowLocationManager.setLocationEnabled(true)

            // 首个系统 Tick 就能自然完成，专门覆盖非“点击停止”的收尾路径。
            controller.engine.updateConfig(
                controller.engine.config.copy(
                    mode = SimulationMode.SINGLE,
                    targetDistanceMeters = 0.001
                )
            )
            controller.startDirect(context)
            val genId = controller.activeGenerationId
            controller.tickDirect(genId, context)

            assertEquals(ExecutionState.FINISHED, controller.state.value.executionState)
            assertEquals(SystemLocationState.STOPPED, controller.locationAdapter.currentStatus.state)
            assertFalse(controller.state.value.isServiceActive)
            assertNull(shadowNotificationManager.getNotification(MockLocationService.NOTIFICATION_ID))
        }
    }
}

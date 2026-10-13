package com.woailepao.app.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.woailepao.app.domain.model.SimulationFrame

enum class SystemLocationState(val label: String) {
    UNINITIALIZED("未就绪"),
    MISSING_PERMISSION("缺失定位权限"),
    NOT_SELECTED_IN_DEV_OPTIONS("未在开发者选项中设为模拟位置应用"),
    ACTIVE("系统 TestProvider 广播中"),
    STOPPED("已停止并清理"),
    ERROR("注册异常")
}

data class SystemLocationStatus(
    val state: SystemLocationState,
    val message: String,
    val lastInjectedTimeMs: Long? = null,
    val providerName: String = LocationManager.GPS_PROVIDER
)

/**
 * Android 原生标准 TestProvider 适配器。
 * 纯粹使用官方 LocationManager 测试位置接口，绝不引入 Root、Xposed、LSPosed 或 Native 注入。
 */
class SystemLocationAdapter(
    val providerName: String = LocationManager.GPS_PROVIDER
) {
    var currentStatus: SystemLocationStatus = SystemLocationStatus(
        state = SystemLocationState.UNINITIALIZED,
        message = "尚未启动系统测试位置"
    )
        private set

    private var isProviderAdded = false

    fun checkLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    @Suppress("WrongConstant", "DEPRECATION")
    fun startTestProvider(context: Context): Result<Unit> {
        if (!checkLocationPermission(context)) {
            currentStatus = SystemLocationStatus(
                state = SystemLocationState.MISSING_PERMISSION,
                message = "系统未授予 ACCESS_FINE_LOCATION 权限，无法配置测试定位"
            )
            return Result.failure(SecurityException(currentStatus.message))
        }

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: run {
                currentStatus = SystemLocationStatus(
                    state = SystemLocationState.ERROR,
                    message = "无法获取系统 LocationManager 服务"
                )
                return Result.failure(IllegalStateException(currentStatus.message))
            }

        try {
            // 若之前残留则先尝试移除
            if (isProviderAdded) {
                try {
                    locationManager.removeTestProvider(providerName)
                } catch (_: Exception) {}
                isProviderAdded = false
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                locationManager.addTestProvider(
                    providerName,
                    false, // requiresNetwork
                    true,  // requiresSatellite
                    false, // requiresCell
                    false, // hasMonetaryCost
                    true,  // supportsAltitude
                    true,  // supportsSpeed
                    true,  // supportsBearing
                    ProviderProperties.POWER_USAGE_LOW,
                    ProviderProperties.ACCURACY_FINE
                )
            } else {
                locationManager.addTestProvider(
                    providerName,
                    false,
                    true,
                    false,
                    false,
                    true,
                    true,
                    true,
                    1, // POWER_LOW
                    1  // ACCURACY_FINE
                )
            }
            locationManager.setTestProviderEnabled(providerName, true)
            isProviderAdded = true

            currentStatus = SystemLocationStatus(
                state = SystemLocationState.ACTIVE,
                message = "已成功向系统注册 $providerName 测试位置提供者"
            )
            return Result.success(Unit)
        } catch (e: SecurityException) {
            isProviderAdded = false
            currentStatus = SystemLocationStatus(
                state = SystemLocationState.NOT_SELECTED_IN_DEV_OPTIONS,
                message = "系统安全拦截：请在系统「开发者选项」中将「我爱乐跑」选为「模拟位置信息应用」"
            )
            return Result.failure(e)
        } catch (e: Exception) {
            isProviderAdded = false
            currentStatus = SystemLocationStatus(
                state = SystemLocationState.ERROR,
                message = "注册测试定位提供者失败: ${e.message}"
            )
            return Result.failure(e)
        }
    }

    fun injectLocation(context: Context, frame: SimulationFrame): Boolean {
        if (!isProviderAdded) return false

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false

        try {
            val location = Location(providerName).apply {
                latitude = frame.point.latitude
                longitude = frame.point.longitude
                altitude = frame.point.altitude
                bearing = frame.bearingDeg
                speed = frame.speedMps
                accuracy = 2.5f // 真实 GPS 优质精度 (米)
                time = frame.timestampMs
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()

                bearingAccuracyDegrees = 1.0f
                speedAccuracyMetersPerSecond = 0.2f
                verticalAccuracyMeters = 2.0f
            }

            locationManager.setTestProviderLocation(providerName, location)
            currentStatus = currentStatus.copy(
                state = SystemLocationState.ACTIVE,
                lastInjectedTimeMs = System.currentTimeMillis()
            )
            return true
        } catch (e: Exception) {
            currentStatus = currentStatus.copy(
                state = SystemLocationState.ERROR,
                message = "注入测试位置异常: ${e.message}"
            )
            return false
        }
    }

    fun stopTestProvider(context: Context) {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (locationManager != null && isProviderAdded) {
            try {
                locationManager.setTestProviderEnabled(providerName, false)
            } catch (_: Exception) {}
            try {
                locationManager.removeTestProvider(providerName)
            } catch (_: Exception) {}
        }
        isProviderAdded = false
        currentStatus = SystemLocationStatus(
            state = SystemLocationState.STOPPED,
            message = "测试位置提供者已关闭并清理资源"
        )
    }
}

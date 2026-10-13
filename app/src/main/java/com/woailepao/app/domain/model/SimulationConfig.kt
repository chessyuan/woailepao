package com.woailepao.app.domain.model

/**
 * 模拟参数配置。
 */
data class SimulationConfig(
    /** 目标行进速度 (km/h)，例如跑步常见 10.0 ~ 14.0 km/h */
    val speedKmh: Double = 12.0,
    /** 回放模式 */
    val mode: SimulationMode = SimulationMode.LOOP,
    /** 定位帧更新周期（毫秒），默认 1000ms (1Hz) */
    val updateIntervalMs: Long = 1000L,
    /** 是否开启自然微扰（模拟真实跑步由于 GPS 精度、手臂摆动的细微横向抖动） */
    val naturalJitter: Boolean = false,
    /** 微扰幅度（米），默认 0.3 米 */
    val jitterRangeMeters: Double = 0.3,
    /** 目标总距离（米），若设置则累计跑到该距离时自动结束，null 表示不限 */
    val targetDistanceMeters: Double? = null
) {
    val speedMps: Double get() = speedKmh / 3.6

    init {
        require(speedKmh.isFinite() && speedKmh > 0.0) { "Speed must be finite and positive, got $speedKmh" }
        require(updateIntervalMs >= 100L) { "Update interval must be at least 100ms, got $updateIntervalMs" }
        require(jitterRangeMeters.isFinite() && jitterRangeMeters >= 0.0) { "Jitter range must be finite and non-negative" }
        require(targetDistanceMeters == null || (targetDistanceMeters.isFinite() && targetDistanceMeters > 0.0)) {
            "Target distance must be finite and positive"
        }
    }
}

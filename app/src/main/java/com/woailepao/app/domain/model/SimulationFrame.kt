package com.woailepao.app.domain.model

/**
 * 模拟状态帧。
 */
data class SimulationFrame(
    val point: GeoPoint,
    val bearingDeg: Float,
    val speedMps: Float,
    val traveledDistanceMeters: Double,
    val legIndex: Int,
    val legProgress: Double,
    val completedLoops: Long,
    val isFinished: Boolean,
    val timestampMs: Long
)

package com.woailepao.app.domain.model

/**
 * WGS-84 地理坐标点。
 * 纯 Kotlin 领域数据对象，无 Android 框架依赖。
 */
data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double = 0.0
) {
    init {
        require(latitude in -90.0..90.0) { "Latitude must be between -90 and 90, got $latitude" }
        require(longitude in -180.0..180.0) { "Longitude must be between -180 and 180, got $longitude" }
    }
}

package com.woailepao.app.domain.geo

import com.woailepao.app.domain.model.GeoPoint
import java.util.Random
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 地理几何算法工具类。
 * 纯数学实现，完全脱离 Android 框架。
 *
 * 算法精度说明与大地测量模型边界：
 * 1. 距离算法采用标准球面 Haversine 公式，设定地球平均球面半径 R = 6,371,008.8 米。
 * 2. 属于「球面近似模型 (Spherical Approximation)」，而非基于 WGS-84 椭球体（如 Vincenty 或 Karney 算法）的高阶大地测量线解算。
 * 3. 理论精度：在常规纬度（0°~60°）范围内，球面模型与严格 WGS-84 椭球真实距离相对误差约为 0.3% ~ 0.5%（数百米至数公里尺度下误差一般在分米至米级）。
 * 4. 适用范围：完全满足跑步模拟、操场打卡轨迹回放、步频插值等米级应用场景；明确不能作为厘米级测绘或高精度工程放样依据。
 */
object GeoMath {
    /** WGS-84 平均地球半径（米） */
    const val EARTH_RADIUS_METERS: Double = 6_371_008.8

    /**
     * 计算两点间大圆球面距离（Haversine 公式），单位：米。
     */
    fun distanceMeters(p1: GeoPoint, p2: GeoPoint): Double {
        return distanceMeters(p1.latitude, p1.longitude, p2.latitude, p2.longitude)
    }

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        if (lat1 == lat2 && lon1 == lon2) return 0.0

        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val deltaPhi = Math.toRadians(lat2 - lat1)
        val deltaLambda = Math.toRadians(lon2 - lon1)

        val sinHalfPhi = sin(deltaPhi / 2.0)
        val sinHalfLambda = sin(deltaLambda / 2.0)

        val a = sinHalfPhi * sinHalfPhi + cos(phi1) * cos(phi2) * sinHalfLambda * sinHalfLambda
        val clampedA = a.coerceIn(0.0, 1.0)
        val c = 2.0 * atan2(sqrt(clampedA), sqrt(1.0 - clampedA))

        return EARTH_RADIUS_METERS * c
    }

    /**
     * 计算从起点到终点的初始方位角（正北为 0°，顺时针增大至 360°）。
     */
    fun bearingDegrees(p1: GeoPoint, p2: GeoPoint): Double {
        return bearingDegrees(p1.latitude, p1.longitude, p2.latitude, p2.longitude)
    }

    fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        if (lat1 == lat2 && lon1 == lon2) return 0.0

        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val deltaLambda = Math.toRadians(lon2 - lon1)

        val y = sin(deltaLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(deltaLambda)

        val degrees = Math.toDegrees(atan2(y, x))
        return (degrees + 360.0) % 360.0
    }

    /**
     * 沿两点间线段进行线性插值，ratio 取值 0.0 ~ 1.0。
     */
    fun interpolate(p1: GeoPoint, p2: GeoPoint, ratio: Double): GeoPoint {
        val r = ratio.coerceIn(0.0, 1.0)
        val lat = p1.latitude + (p2.latitude - p1.latitude) * r
        val lon = p1.longitude + (p2.longitude - p1.longitude) * r
        val alt = p1.altitude + (p2.altitude - p1.altitude) * r
        return GeoPoint(lat, lon, alt)
    }

    /**
     * 给定基准点及米级东向/北向偏移量，计算新坐标。
     */
    fun offsetMeters(point: GeoPoint, eastMeters: Double, northMeters: Double): GeoPoint {
        val latRad = Math.toRadians(point.latitude)
        val deltaLatDeg = Math.toDegrees(northMeters / EARTH_RADIUS_METERS)
        val cosLat = cos(latRad)
        val safeCos = if (abs(cosLat) < 1e-9) 1e-9 else cosLat
        val deltaLonDeg = Math.toDegrees(eastMeters / (EARTH_RADIUS_METERS * safeCos))
        return GeoPoint(point.latitude + deltaLatDeg, point.longitude + deltaLonDeg, point.altitude)
    }

    /**
     * 产生受控的自然微扰点。
     */
    fun applyJitter(
        point: GeoPoint,
        bearingDeg: Double,
        jitterMeters: Double,
        random: Random = Random()
    ): GeoPoint {
        if (jitterMeters <= 0.0) return point

        // 垂直于行进方向的横向偏移（模拟人体左右摆臂脚步偏移）
        val lateralAngleRad = Math.toRadians(bearingDeg + 90.0)
        val offsetDist = (random.nextDouble() * 2.0 - 1.0) * jitterMeters
        val east = offsetDist * sin(lateralAngleRad)
        val north = offsetDist * cos(lateralAngleRad)
        return offsetMeters(point, east, north)
    }
}

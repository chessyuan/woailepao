package com.woailepao.app.domain.preset

import com.woailepao.app.domain.geo.GeoMath
import com.woailepao.app.domain.model.GeoPoint
import com.woailepao.app.domain.model.RouteDefinition
import kotlin.math.cos
import kotlin.math.sin

/**
 * 内置预设几何路线库。
 * 提供标准几何田径场、抽象几何环线与折返线，供离线开发、UI预览与高可靠性测试。
 *
 * 明确说明：所有预设路线均为纯数学与几何合成数据，绝非特定校园或道路的实地测绘数据。
 */
object PresetRoutes {

    /**
     * 预设 1：合成 400m 标准田径场（几何模型）。
     * 椭圆跑道模型：两条约 85m 直道与两段半圆弯道，真实几何周长约为 400 米。
     */
    val STADIUM_400M: RouteDefinition by lazy {
        val centerLat = 39.990200
        val centerLon = 116.310500
        val straightHalfLen = 42.5 // 直道半长 (总长约 85m)
        val curveRadius = 36.5     // 弯道半径

        val points = mutableListOf<GeoPoint>()
        val basePoint = GeoPoint(centerLat, centerLon)

        // 东侧弯道（从南到北，角度 -90° 到 +90°）
        for (deg in -90..90 step 15) {
            val rad = Math.toRadians(deg.toDouble())
            val east = straightHalfLen + curveRadius * cos(rad)
            val north = curveRadius * sin(rad)
            points.add(GeoMath.offsetMeters(basePoint, east, north))
        }

        // 北侧直道（从东向西）
        for (step in 1..4) {
            val ratio = step / 5.0
            val east = straightHalfLen - (straightHalfLen * 2.0 * ratio)
            val north = curveRadius
            points.add(GeoMath.offsetMeters(basePoint, east, north))
        }

        // 西侧弯道（从北到南，角度 90° 到 270°）
        for (deg in 90..270 step 15) {
            val rad = Math.toRadians(deg.toDouble())
            val east = -straightHalfLen + curveRadius * cos(rad)
            val north = curveRadius * sin(rad)
            points.add(GeoMath.offsetMeters(basePoint, east, north))
        }

        // 南侧直道（从西向东回到起点）
        for (step in 1..4) {
            val ratio = step / 5.0
            val east = -straightHalfLen + (straightHalfLen * 2.0 * ratio)
            val north = -curveRadius
            points.add(GeoMath.offsetMeters(basePoint, east, north))
        }

        // 闭合至首点
        points.add(points.first())

        RouteDefinition(
            id = "preset_stadium_400m",
            name = "合成 400m 标准田径场（几何模型）",
            points = points,
            description = "基于双 85m 直道与双 36.5m 半径弯道构建的标准椭圆闭环几何轨迹，总长约 400 米，用于循圈测试，非实地测绘。"
        )
    }

    /**
     * 预设 2：合成 3.0km 几何环线（抽象坐标）。
     */
    val CAMPUS_LAKE_2500M: RouteDefinition by lazy {
        val base = GeoPoint(39.991000, 116.312000)
        val offsets = listOf(
            Pair(0.0, 0.0),
            Pair(200.0, 150.0),
            Pair(450.0, 320.0),
            Pair(700.0, 380.0),
            Pair(920.0, 240.0),
            Pair(1050.0, 20.0),
            Pair(980.0, -220.0),
            Pair(750.0, -420.0),
            Pair(500.0, -560.0),
            Pair(240.0, -450.0),
            Pair(80.0, -220.0),
            Pair(0.0, 0.0) // 闭环
        )
        val points = offsets.map { (east, north) ->
            GeoMath.offsetMeters(base, east, north)
        }
        RouteDefinition(
            id = "preset_campus_lake_2500m",
            name = "合成 3.0km 几何环线（抽象坐标）",
            points = points,
            description = "由本地离散抽象坐标生成的平滑几何多边形闭环，总长约 2.96 km，用于环线回放测试，非真实校园实测道路。"
        )
    }

    /**
     * 预设 3：合成 2.9km 几何折返线（抽象坐标）。
     */
    val ROAD_SHUTTLE_3000M: RouteDefinition by lazy {
        val base = GeoPoint(39.988000, 116.308000)
        val offsets = listOf(
            Pair(0.0, 0.0),
            Pair(250.0, 300.0),
            Pair(600.0, 750.0),
            Pair(1000.0, 1200.0),
            Pair(1450.0, 1680.0),
            Pair(1900.0, 2150.0)
        )
        val points = offsets.map { (east, north) ->
            GeoMath.offsetMeters(base, east, north)
        }
        RouteDefinition(
            id = "preset_road_shuttle_3000m",
            name = "合成 2.9km 几何折返线（抽象坐标）",
            points = points,
            description = "由本地抽象坐标生成的折返折线，单程约 2.87 km，用于往复折返测试，非真实道路。"
        )
    }

    val ALL: List<RouteDefinition> by lazy {
        listOf(STADIUM_400M, CAMPUS_LAKE_2500M, ROAD_SHUTTLE_3000M)
    }
}

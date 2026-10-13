package com.woailepao.app.domain.model

import com.woailepao.app.domain.geo.GeoMath

/**
 * 路线定义领域模型。
 */
data class RouteDefinition(
    val id: String,
    val name: String,
    val points: List<GeoPoint>,
    val description: String = ""
) {
    init {
        require(points.size >= 2) { "Route must contain at least 2 points, but got ${points.size}" }
        require(points.zipWithNext().any { (from, to) -> GeoMath.distanceMeters(from, to) > 0.001 }) {
            "Route must have a non-zero length"
        }
    }

    /** 各线段距离（米），长度为 points.size - 1 */
    val segmentDistances: List<Double> by lazy {
        val list = ArrayList<Double>(points.size - 1)
        for (i in 0 until points.size - 1) {
            list.add(GeoMath.distanceMeters(points[i], points[i + 1]))
        }
        list
    }

    /** 路线单程总距离（米） */
    val totalDistanceMeters: Double by lazy {
        segmentDistances.sum()
    }

    /** 各顶点的累积里程（米），长度与 points.size 相同，首项为 0.0 */
    val cumulativeDistances: List<Double> by lazy {
        val list = ArrayList<Double>(points.size)
        var sum = 0.0
        list.add(0.0)
        for (dist in segmentDistances) {
            sum += dist
            list.add(sum)
        }
        list
    }
}

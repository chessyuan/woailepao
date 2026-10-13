package com.woailepao.app.domain.engine

import com.woailepao.app.domain.geo.GeoMath
import com.woailepao.app.domain.model.GeoPoint
import com.woailepao.app.domain.model.RouteDefinition
import com.woailepao.app.domain.model.SimulationConfig
import com.woailepao.app.domain.model.SimulationFrame
import com.woailepao.app.domain.model.SimulationMode
import com.woailepao.app.domain.model.SimulationStatus
import java.util.Random

/**
 * 轨迹回放状态机进程快照。
 * 用于支持后台服务重启、进程重建与生命周期状态无损恢复。
 */
data class SimulationSnapshot(
    val routeId: String,
    val speedKmh: Double,
    val mode: SimulationMode,
    val naturalJitter: Boolean,
    val jitterRangeMeters: Double,
    val targetDistanceMeters: Double?,
    val status: SimulationStatus,
    val currentLegIndex: Int,
    val legOffsetMeters: Double,
    val isReversing: Boolean,
    val totalTraveledMeters: Double,
    val completedLoops: Long,
    val elapsedMilliseconds: Long,
    val timestampMs: Long
)

/**
 * 轨迹回放状态机。
 * 纯 Kotlin 实现，完全无 Android 依赖，可独立进行高精度单元测试。
 */
class RoutePlaybackEngine(
    initialRoute: RouteDefinition,
    initialConfig: SimulationConfig = SimulationConfig(),
    private val random: Random = Random(42L)
) {
    companion object {
        private const val DISTANCE_EPSILON_METERS = 1e-6
    }

    var route: RouteDefinition = initialRoute
        private set

    var config: SimulationConfig = initialConfig
        private set

    var status: SimulationStatus = SimulationStatus.IDLE
        private set

    var currentLegIndex: Int = 0
        private set

    var legOffsetMeters: Double = 0.0
        private set

    var isReversing: Boolean = false
        private set

    var totalTraveledMeters: Double = 0.0
        private set

    var completedLoops: Long = 0L
        private set

    private var currentFrame: SimulationFrame

    init {
        currentFrame = createFrame(System.currentTimeMillis())
    }

    fun start() {
        if (status == SimulationStatus.IDLE || status == SimulationStatus.STOPPED || status == SimulationStatus.FINISHED) {
            if (status == SimulationStatus.STOPPED || status == SimulationStatus.FINISHED) {
                reset()
            }
            status = SimulationStatus.RUNNING
            currentFrame = createFrame(System.currentTimeMillis())
        } else if (status == SimulationStatus.PAUSED) {
            status = SimulationStatus.RUNNING
            currentFrame = createFrame(System.currentTimeMillis())
        }
    }

    fun pause() {
        if (status == SimulationStatus.RUNNING) {
            status = SimulationStatus.PAUSED
            currentFrame = createFrame(System.currentTimeMillis())
        }
    }

    fun resume() {
        if (status == SimulationStatus.PAUSED) {
            status = SimulationStatus.RUNNING
            currentFrame = createFrame(System.currentTimeMillis())
        }
    }

    fun stop() {
        status = SimulationStatus.STOPPED
        currentFrame = createFrame(System.currentTimeMillis())
    }

    fun reset() {
        status = SimulationStatus.IDLE
        currentLegIndex = 0
        legOffsetMeters = 0.0
        isReversing = false
        totalTraveledMeters = 0.0
        completedLoops = 0L
        currentFrame = createFrame(System.currentTimeMillis())
    }

    fun updateConfig(newConfig: SimulationConfig) {
        if (config.mode == SimulationMode.SHUTTLE && newConfig.mode != SimulationMode.SHUTTLE && isReversing) {
            val segmentLen = route.segmentDistances[currentLegIndex]
            legOffsetMeters = (segmentLen - legOffsetMeters).coerceAtLeast(0.0)
            isReversing = false
        }
        config = newConfig
        currentFrame = createFrame(System.currentTimeMillis())
    }

    fun setRoute(newRoute: RouteDefinition) {
        route = newRoute
        reset()
    }

    /**
     * 生成当前状态的可持久化快照。
     */
    fun createSnapshot(elapsedMilliseconds: Long = 0L, currentTimeMs: Long = System.currentTimeMillis()): SimulationSnapshot {
        return SimulationSnapshot(
            routeId = route.id,
            speedKmh = config.speedKmh,
            mode = config.mode,
            naturalJitter = config.naturalJitter,
            jitterRangeMeters = config.jitterRangeMeters,
            targetDistanceMeters = config.targetDistanceMeters,
            status = status,
            currentLegIndex = currentLegIndex,
            legOffsetMeters = legOffsetMeters,
            isReversing = isReversing,
            totalTraveledMeters = totalTraveledMeters,
            completedLoops = completedLoops,
            elapsedMilliseconds = elapsedMilliseconds,
            timestampMs = currentTimeMs
        )
    }

    /**
     * 从快照中无损恢复状态。
     */
    fun restoreFromSnapshot(snapshot: SimulationSnapshot) {
        require(snapshot.routeId == route.id) {
            "Snapshot routeId (${snapshot.routeId}) does not match engine routeId (${route.id})"
        }
        config = SimulationConfig(
            speedKmh = snapshot.speedKmh,
            mode = snapshot.mode,
            naturalJitter = snapshot.naturalJitter,
            jitterRangeMeters = snapshot.jitterRangeMeters,
            targetDistanceMeters = snapshot.targetDistanceMeters
        )
        status = snapshot.status
        currentLegIndex = snapshot.currentLegIndex.coerceIn(0, route.points.size - 2)
        legOffsetMeters = snapshot.legOffsetMeters
        isReversing = snapshot.isReversing
        totalTraveledMeters = snapshot.totalTraveledMeters
        completedLoops = snapshot.completedLoops
        currentFrame = createFrame(snapshot.timestampMs)
    }

    /**
     * 单调时间增量驱动步进。
     */
    fun advance(deltaMillis: Long, currentTimeMs: Long = System.currentTimeMillis()): SimulationFrame {
        if (status != SimulationStatus.RUNNING || deltaMillis <= 0L) {
            currentFrame = createFrame(currentTimeMs)
            return currentFrame
        }

        var remainingStepMeters = config.speedMps * (deltaMillis / 1000.0)

        config.targetDistanceMeters?.let { target ->
            val distanceUntilTarget = target - totalTraveledMeters
            if (distanceUntilTarget <= DISTANCE_EPSILON_METERS) {
                status = SimulationStatus.FINISHED
                currentFrame = createFrame(currentTimeMs, finished = true)
                return currentFrame
            }
            if (remainingStepMeters > distanceUntilTarget) {
                remainingStepMeters = distanceUntilTarget
            }
        }

        val points = route.points
        val legDistances = route.segmentDistances
        val numSegments = legDistances.size
        val totalDistance = route.totalDistanceMeters

        if (totalDistance <= 0.0) {
            status = SimulationStatus.FINISHED
            currentFrame = createFrame(currentTimeMs, finished = true)
            return currentFrame
        }

        // ==========================================
        // 大时间步长 O(1) 快速跳圈优化 (Loop & Shuttle)
        // ==========================================
        if (config.mode == SimulationMode.LOOP) {
            val currentPosInLoop = (route.cumulativeDistances[currentLegIndex] + legOffsetMeters).coerceAtLeast(0.0)
            val distToEndOfLoop = (totalDistance - currentPosInLoop).coerceAtLeast(0.0)

            if (remainingStepMeters >= distToEndOfLoop - DISTANCE_EPSILON_METERS) {
                remainingStepMeters = (remainingStepMeters - distToEndOfLoop).coerceAtLeast(0.0)
                totalTraveledMeters += distToEndOfLoop
                completedLoops++
                currentLegIndex = 0
                legOffsetMeters = 0.0

                if (remainingStepMeters >= totalDistance) {
                    val wholeLoops = (remainingStepMeters / totalDistance).toLong()
                    completedLoops += wholeLoops
                    val wholeDist = wholeLoops * totalDistance
                    totalTraveledMeters += wholeDist
                    remainingStepMeters -= wholeDist
                }

                config.targetDistanceMeters?.let { target ->
                    if (totalTraveledMeters >= target - DISTANCE_EPSILON_METERS) {
                        status = SimulationStatus.FINISHED
                        remainingStepMeters = 0.0
                    }
                }
            }
        } else if (config.mode == SimulationMode.SHUTTLE) {
            val distToCurrentTripEnd = if (!isReversing) {
                val currentDist = route.cumulativeDistances[currentLegIndex] + legOffsetMeters
                (totalDistance - currentDist).coerceAtLeast(0.0)
            } else {
                val distFromOrigin = route.cumulativeDistances[currentLegIndex + 1] - legOffsetMeters
                distFromOrigin.coerceAtLeast(0.0)
            }

            if (remainingStepMeters >= distToCurrentTripEnd - DISTANCE_EPSILON_METERS) {
                remainingStepMeters = (remainingStepMeters - distToCurrentTripEnd).coerceAtLeast(0.0)
                totalTraveledMeters += distToCurrentTripEnd
                completedLoops++
                isReversing = !isReversing
                currentLegIndex = if (isReversing) numSegments - 1 else 0
                legOffsetMeters = 0.0

                val roundTripDist = totalDistance * 2.0
                if (remainingStepMeters >= roundTripDist) {
                    val wholeRoundTrips = (remainingStepMeters / roundTripDist).toLong()
                    completedLoops += (wholeRoundTrips * 2)
                    val wholeDist = wholeRoundTrips * roundTripDist
                    totalTraveledMeters += wholeDist
                    remainingStepMeters -= wholeDist
                }

                if (remainingStepMeters >= totalDistance - DISTANCE_EPSILON_METERS) {
                    remainingStepMeters = (remainingStepMeters - totalDistance).coerceAtLeast(0.0)
                    totalTraveledMeters += totalDistance
                    completedLoops++
                    isReversing = !isReversing
                    currentLegIndex = if (isReversing) numSegments - 1 else 0
                    legOffsetMeters = 0.0
                }

                config.targetDistanceMeters?.let { target ->
                    if (totalTraveledMeters >= target - DISTANCE_EPSILON_METERS) {
                        status = SimulationStatus.FINISHED
                        remainingStepMeters = 0.0
                    }
                }
            }
        } else if (config.mode == SimulationMode.SINGLE) {
            val currentDist = route.cumulativeDistances[currentLegIndex] + legOffsetMeters
            val distToEnd = (totalDistance - currentDist).coerceAtLeast(0.0)
            if (remainingStepMeters >= distToEnd - DISTANCE_EPSILON_METERS) {
                totalTraveledMeters += distToEnd
                remainingStepMeters = 0.0
                currentLegIndex = numSegments - 1
                legOffsetMeters = legDistances[numSegments - 1]
                status = SimulationStatus.FINISHED
                currentFrame = createFrame(currentTimeMs, finished = true)
                return currentFrame
            }
        }

        // ==========================================
        // 段内高精度微步连续插值推进
        // ==========================================
        while (remainingStepMeters > DISTANCE_EPSILON_METERS && status == SimulationStatus.RUNNING) {
            val segmentLen = legDistances[currentLegIndex]

            if (segmentLen <= 0.001) {
                advanceToNextLeg(numSegments)
                continue
            }

            val remainingInSegment = segmentLen - legOffsetMeters

            if (remainingStepMeters < remainingInSegment - DISTANCE_EPSILON_METERS) {
                legOffsetMeters += remainingStepMeters
                totalTraveledMeters += remainingStepMeters
                remainingStepMeters = 0.0
            } else {
                totalTraveledMeters += remainingInSegment
                remainingStepMeters = (remainingStepMeters - remainingInSegment).coerceAtLeast(0.0)
                legOffsetMeters = 0.0
                advanceToNextLeg(numSegments)
            }

            config.targetDistanceMeters?.let { target ->
                if (totalTraveledMeters >= target - DISTANCE_EPSILON_METERS) {
                    status = SimulationStatus.FINISHED
                    remainingStepMeters = 0.0
                }
            }
        }

        currentFrame = createFrame(currentTimeMs, finished = (status == SimulationStatus.FINISHED))
        return currentFrame
    }

    private fun advanceToNextLeg(numSegments: Int) {
        if (!isReversing) {
            if (currentLegIndex < numSegments - 1) {
                currentLegIndex++
            } else {
                when (config.mode) {
                    SimulationMode.SINGLE -> {
                        legOffsetMeters = route.segmentDistances[currentLegIndex]
                        status = SimulationStatus.FINISHED
                    }
                    SimulationMode.LOOP -> {
                        completedLoops++
                        currentLegIndex = 0
                    }
                    SimulationMode.SHUTTLE -> {
                        completedLoops++
                        isReversing = true
                        currentLegIndex = numSegments - 1
                    }
                }
            }
        } else {
            if (currentLegIndex > 0) {
                currentLegIndex--
            } else {
                completedLoops++
                isReversing = false
                currentLegIndex = 0
            }
        }
    }

    fun getCurrentFrame(): SimulationFrame = currentFrame

    private fun createFrame(timestampMs: Long, finished: Boolean = (status == SimulationStatus.FINISHED)): SimulationFrame {
        val points = route.points
        val legDistances = route.segmentDistances
        val numSegments = legDistances.size

        val safeLegIndex = currentLegIndex.coerceIn(0, numSegments - 1)
        val segmentLen = legDistances[safeLegIndex]

        val startPoint: GeoPoint
        val endPoint: GeoPoint

        if (!isReversing) {
            startPoint = points[safeLegIndex]
            endPoint = points[safeLegIndex + 1]
        } else {
            startPoint = points[safeLegIndex + 1]
            endPoint = points[safeLegIndex]
        }

        val ratio = if (segmentLen > 0.001) {
            (legOffsetMeters / segmentLen).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

        val rawPoint = GeoMath.interpolate(startPoint, endPoint, ratio)
        val bearing = GeoMath.bearingDegrees(startPoint, endPoint).toFloat()

        val finalPoint = if (config.naturalJitter && status == SimulationStatus.RUNNING) {
            GeoMath.applyJitter(rawPoint, bearing.toDouble(), config.jitterRangeMeters, random)
        } else {
            rawPoint
        }

        val speed = if (status == SimulationStatus.RUNNING) config.speedMps.toFloat() else 0f

        return SimulationFrame(
            point = finalPoint,
            bearingDeg = bearing,
            speedMps = speed,
            traveledDistanceMeters = totalTraveledMeters,
            legIndex = safeLegIndex,
            legProgress = ratio,
            completedLoops = completedLoops,
            isFinished = finished,
            timestampMs = timestampMs
        )
    }
}

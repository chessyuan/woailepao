package com.woailepao.app.domain.engine

import com.woailepao.app.domain.geo.GeoMath
import com.woailepao.app.domain.model.GeoPoint
import com.woailepao.app.domain.model.RouteDefinition
import com.woailepao.app.domain.model.SimulationConfig
import com.woailepao.app.domain.model.SimulationMode
import com.woailepao.app.domain.model.SimulationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePlaybackEngineTest {

    @Test
    fun testDistanceAccuracy() {
        val p1 = GeoPoint(0.0, 0.0)
        val p2 = GeoPoint(0.0, 1.0)
        val dist = GeoMath.distanceMeters(p1, p2)
        assertEquals(111195.0, dist, 200.0)
    }

    @Test
    fun testBearingAccuracy() {
        val origin = GeoPoint(0.0, 0.0)
        val north = GeoPoint(1.0, 0.0)
        val east = GeoPoint(0.0, 1.0)
        val south = GeoPoint(-1.0, 0.0)
        val west = GeoPoint(0.0, -1.0)

        assertEquals(0.0, GeoMath.bearingDegrees(origin, north), 0.1)
        assertEquals(90.0, GeoMath.bearingDegrees(origin, east), 0.1)
        assertEquals(180.0, GeoMath.bearingDegrees(origin, south), 0.1)
        assertEquals(270.0, GeoMath.bearingDegrees(origin, west), 0.1)
    }

    @Test
    fun testInterpolation() {
        val p1 = GeoPoint(10.0, 20.0, 5.0)
        val p2 = GeoPoint(20.0, 40.0, 15.0)

        val mid = GeoMath.interpolate(p1, p2, 0.5)
        assertEquals(15.0, mid.latitude, 0.0001)
        assertEquals(30.0, mid.longitude, 0.0001)
        assertEquals(10.0, mid.altitude, 0.0001)

        val start = GeoMath.interpolate(p1, p2, 0.0)
        assertEquals(10.0, start.latitude, 0.0001)
        assertEquals(20.0, start.longitude, 0.0001)

        val end = GeoMath.interpolate(p1, p2, 1.0)
        assertEquals(20.0, end.latitude, 0.0001)
        assertEquals(40.0, end.longitude, 0.0001)
    }

    @Test
    fun testSingleSegmentProgression() {
        val p1 = GeoPoint(39.900000, 116.300000)
        val p2 = GeoMath.offsetMeters(p1, 0.0, 1000.0)
        val route = RouteDefinition("test_route", "测试直线", listOf(p1, p2))

        assertEquals(1000.0, route.totalDistanceMeters, 1.0)

        val config = SimulationConfig(speedKmh = 36.0, mode = SimulationMode.SINGLE)
        val engine = RoutePlaybackEngine(route, config)

        engine.start()
        assertEquals(SimulationStatus.RUNNING, engine.status)

        val frame1 = engine.advance(10_000L)
        assertEquals(100.0, frame1.traveledDistanceMeters, 0.5)
        assertEquals(0.1, frame1.legProgress, 0.005)
        assertFalse(frame1.isFinished)

        val frame2 = engine.advance(40_000L)
        assertEquals(500.0, frame2.traveledDistanceMeters, 0.5)
        assertEquals(0.5, frame2.legProgress, 0.005)
        assertFalse(frame2.isFinished)
    }

    @Test
    fun testSingleModeFinishesAtEnd() {
        val p1 = GeoPoint(39.900000, 116.300000)
        val p2 = GeoMath.offsetMeters(p1, 0.0, 200.0)
        val route = RouteDefinition("test_finish", "单程终点测试", listOf(p1, p2))

        val config = SimulationConfig(speedKmh = 36.0, mode = SimulationMode.SINGLE)
        val engine = RoutePlaybackEngine(route, config)

        engine.start()
        val finalFrame = engine.advance(30_000L)

        assertTrue(finalFrame.isFinished)
        assertEquals(SimulationStatus.FINISHED, engine.status)
        assertEquals(200.0, finalFrame.traveledDistanceMeters, 0.5)
        assertEquals(p2.latitude, finalFrame.point.latitude, 0.0001)
        assertEquals(p2.longitude, finalFrame.point.longitude, 0.0001)
    }

    @Test
    fun testLoopModeWrapsToStart() {
        val p1 = GeoPoint(39.900000, 116.300000)
        val p2 = GeoMath.offsetMeters(p1, 100.0, 0.0)
        val p3 = GeoMath.offsetMeters(p1, 100.0, 100.0)
        val route = RouteDefinition("test_loop", "环线测试", listOf(p1, p2, p3, p1))

        val config = SimulationConfig(speedKmh = 36.0, mode = SimulationMode.LOOP)
        val engine = RoutePlaybackEngine(route, config)

        engine.start()

        val loopDistance = route.totalDistanceMeters
        val timeNeeded = ((loopDistance * 1.5) / 10.0 * 1000).toLong()

        val frame = engine.advance(timeNeeded)

        assertFalse(frame.isFinished)
        assertEquals(1L, engine.completedLoops)
        assertEquals(loopDistance * 1.5, frame.traveledDistanceMeters, 1.0)
    }

    @Test
    fun testShuttleModeReversesDirection() {
        val p1 = GeoPoint(39.900000, 116.300000)
        val p2 = GeoMath.offsetMeters(p1, 0.0, 100.0)
        val route = RouteDefinition("test_shuttle", "折返测试", listOf(p1, p2))

        val config = SimulationConfig(speedKmh = 36.0, mode = SimulationMode.SHUTTLE)
        val engine = RoutePlaybackEngine(route, config)

        engine.start()

        val frame = engine.advance(15_000L)

        assertTrue(engine.isReversing)
        assertEquals(1L, engine.completedLoops)
        assertEquals(150.0, frame.traveledDistanceMeters, 0.5)

        val expectedMid = GeoMath.offsetMeters(p1, 0.0, 50.0)
        assertEquals(expectedMid.latitude, frame.point.latitude, 0.0001)
        assertEquals(expectedMid.longitude, frame.point.longitude, 0.0001)
    }

    @Test
    fun testPauseResumeStopReset() {
        val p1 = GeoPoint(39.900000, 116.300000)
        val p2 = GeoMath.offsetMeters(p1, 0.0, 500.0)
        val route = RouteDefinition("test_control", "控制测试", listOf(p1, p2))

        val config = SimulationConfig(speedKmh = 36.0, mode = SimulationMode.SINGLE)
        val engine = RoutePlaybackEngine(route, config)

        assertEquals(SimulationStatus.IDLE, engine.status)

        engine.start()
        assertEquals(SimulationStatus.RUNNING, engine.status)

        engine.advance(5000L)
        assertEquals(50.0, engine.totalTraveledMeters, 0.1)

        engine.pause()
        assertEquals(SimulationStatus.PAUSED, engine.status)
        engine.advance(5000L)
        assertEquals(50.0, engine.totalTraveledMeters, 0.1)

        engine.resume()
        assertEquals(SimulationStatus.RUNNING, engine.status)
        engine.advance(5000L)
        assertEquals(100.0, engine.totalTraveledMeters, 0.1)

        engine.stop()
        assertEquals(SimulationStatus.STOPPED, engine.status)

        engine.reset()
        assertEquals(SimulationStatus.IDLE, engine.status)
        assertEquals(0.0, engine.totalTraveledMeters, 0.0)
        assertEquals(0, engine.currentLegIndex)
    }

    @Test
    fun testTargetDistanceTermination() {
        val p1 = GeoPoint(39.900000, 116.300000)
        val p2 = GeoMath.offsetMeters(p1, 0.0, 1000.0)
        val route = RouteDefinition("test_target", "目标距离测试", listOf(p1, p2))

        val config = SimulationConfig(
            speedKmh = 36.0,
            mode = SimulationMode.LOOP,
            targetDistanceMeters = 300.0
        )
        val engine = RoutePlaybackEngine(route, config)

        engine.start()
        val frame = engine.advance(60_000L)

        assertTrue(frame.isFinished)
        assertEquals(SimulationStatus.FINISHED, engine.status)
        assertEquals(300.0, frame.traveledDistanceMeters, 0.001)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testRouteRequiresAtLeastTwoPoints() {
        RouteDefinition("invalid", "点不足", listOf(GeoPoint(0.0, 0.0)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun testGeoPointOutOfBounds() {
        GeoPoint(95.0, 0.0)
    }

    @Test
    fun testSingleTargetStopsAtActualIntermediatePoint() {
        val start = GeoPoint(39.9, 116.3)
        val end = GeoMath.offsetMeters(start, 0.0, 1_000.0)
        val route = RouteDefinition("target_single", "单程限距", listOf(start, end))
        val engine = RoutePlaybackEngine(route, SimulationConfig(
            speedKmh = 36.0, mode = SimulationMode.SINGLE, targetDistanceMeters = 300.0
        ))
        engine.start()
        val frame = engine.advance(60_000L)
        val expected = GeoMath.offsetMeters(start, 0.0, 300.0)
        assertEquals(300.0, frame.traveledDistanceMeters, 0.01)
        assertEquals(expected.latitude, frame.point.latitude, 0.00001)
        assertTrue(frame.isFinished)
        assertTrue(GeoMath.distanceMeters(frame.point, end) > 600.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun testAllZeroLengthSegmentsRejected() {
        val origin = GeoPoint(0.0, 0.0)
        RouteDefinition("zero", "退化路线", listOf(origin, origin, origin))
    }

    @Test(expected = IllegalArgumentException::class)
    fun testInfiniteSpeedRejected() {
        SimulationConfig(speedKmh = Double.POSITIVE_INFINITY)
    }

    @Test
    fun testStartAfterStopBeginsFromBeginning() {
        val origin = GeoPoint(39.9, 116.3)
        val end = GeoMath.offsetMeters(origin, 0.0, 500.0)
        val engine = RoutePlaybackEngine(
            RouteDefinition("restart", "重新运行", listOf(origin, end)),
            SimulationConfig(speedKmh = 36.0, mode = SimulationMode.SINGLE)
        )
        engine.start()
        engine.advance(5_000L)
        engine.stop()
        assertEquals(50.0, engine.totalTraveledMeters, 0.1)
        engine.start()
        assertEquals(0.0, engine.totalTraveledMeters, 0.0)
        assertEquals(SimulationStatus.RUNNING, engine.status)
    }

    @Test(timeout = 2000)
    fun testSuperLargeTimeDeltaLoopModeFastSkip() {
        val p1 = GeoPoint(39.9, 116.3)
        val p2 = GeoMath.offsetMeters(p1, 100.0, 0.0)
        val p3 = GeoMath.offsetMeters(p1, 100.0, 100.0)
        val route = RouteDefinition("loop_fast_skip", "循环大步长测试", listOf(p1, p2, p3, p1))
        val loopDist = route.totalDistanceMeters

        val engine = RoutePlaybackEngine(route, SimulationConfig(speedKmh = 36.0, mode = SimulationMode.LOOP))
        engine.start()

        val deltaMillis = 36_000_000L
        val expectedDistance = 10.0 * (deltaMillis / 1000.0)
        val expectedLoops = (expectedDistance / loopDist).toLong()

        val frame = engine.advance(deltaMillis)

        assertEquals(expectedDistance, frame.traveledDistanceMeters, 1.0)
        assertEquals(expectedLoops, frame.completedLoops)
        assertFalse(frame.isFinished)
    }

    @Test(timeout = 2000)
    fun testSuperLargeTimeDeltaShuttleModeFastSkip() {
        val p1 = GeoPoint(39.9, 116.3)
        val p2 = GeoMath.offsetMeters(p1, 0.0, 500.0)
        val route = RouteDefinition("shuttle_fast_skip", "折返大步长测试", listOf(p1, p2))

        val engine = RoutePlaybackEngine(route, SimulationConfig(speedKmh = 36.0, mode = SimulationMode.SHUTTLE))
        engine.start()

        val deltaMillis = 1_000_000L
        val frame = engine.advance(deltaMillis)

        assertEquals(10_000.0, frame.traveledDistanceMeters, 0.5)
        assertEquals(20L, frame.completedLoops)
        assertFalse(engine.isReversing)
        assertEquals(0, engine.currentLegIndex)
        assertEquals(0.0, engine.legOffsetMeters, 0.01)
    }

    @Test
    fun testDegenerateSegmentsToleratedGracefully() {
        val p1 = GeoPoint(39.9, 116.3)
        val p2 = GeoMath.offsetMeters(p1, 0.0, 100.0)
        val p2Duplicate = GeoPoint(p2.latitude, p2.longitude)
        val p3 = GeoMath.offsetMeters(p2, 0.0, 100.0)

        val route = RouteDefinition("degenerate_test", "含退化零长度段路线", listOf(p1, p2, p2Duplicate, p3))
        assertEquals(200.0, route.totalDistanceMeters, 0.5)

        val engine = RoutePlaybackEngine(route, SimulationConfig(speedKmh = 36.0, mode = SimulationMode.SINGLE))
        engine.start()

        val frame = engine.advance(15_000L)
        assertEquals(150.0, frame.traveledDistanceMeters, 0.5)
        assertFalse(frame.isFinished)

        val finalFrame = engine.advance(10_000L)
        assertTrue(finalFrame.isFinished)
        assertEquals(200.0, finalFrame.traveledDistanceMeters, 0.5)
    }

    @Test
    fun testRuntimeModeSwitching() {
        val p1 = GeoPoint(39.9, 116.3)
        val p2 = GeoMath.offsetMeters(p1, 0.0, 100.0)
        val route = RouteDefinition("mode_switch", "模式热切换测试", listOf(p1, p2))

        val engine = RoutePlaybackEngine(route, SimulationConfig(speedKmh = 36.0, mode = SimulationMode.SINGLE))
        engine.start()

        engine.advance(5_000L)
        assertEquals(50.0, engine.totalTraveledMeters, 0.1)

        engine.updateConfig(engine.config.copy(mode = SimulationMode.LOOP))
        val loopFrame = engine.advance(10_000L)
        assertEquals(150.0, loopFrame.traveledDistanceMeters, 0.1)
        assertEquals(1L, loopFrame.completedLoops)
        assertFalse(loopFrame.isFinished)

        engine.updateConfig(engine.config.copy(mode = SimulationMode.SHUTTLE))
        val shuttleFrame = engine.advance(10_000L)
        assertEquals(250.0, shuttleFrame.traveledDistanceMeters, 0.1)
        assertTrue(engine.isReversing)
    }

    @Test
    fun testStateSnapshotAndRestoration() {
        val p1 = GeoPoint(39.9, 116.3)
        val p2 = GeoMath.offsetMeters(p1, 0.0, 200.0)
        val p3 = GeoMath.offsetMeters(p1, 200.0, 200.0)
        val route = RouteDefinition("snapshot_test", "快照恢复测试", listOf(p1, p2, p3))

        val engine1 = RoutePlaybackEngine(route, SimulationConfig(speedKmh = 36.0, mode = SimulationMode.LOOP))
        engine1.start()
        engine1.advance(25_000L)

        val snapshot = engine1.createSnapshot(elapsedMilliseconds = 25_000L, currentTimeMs = 123456789L)

        val engine2 = RoutePlaybackEngine(route, SimulationConfig())
        engine2.restoreFromSnapshot(snapshot)

        assertEquals(engine1.status, engine2.status)
        assertEquals(engine1.totalTraveledMeters, engine2.totalTraveledMeters, 0.001)
        assertEquals(engine1.completedLoops, engine2.completedLoops)
        assertEquals(engine1.currentLegIndex, engine2.currentLegIndex)
        assertEquals(engine1.legOffsetMeters, engine2.legOffsetMeters, 0.001)
        assertEquals(engine1.isReversing, engine2.isReversing)

        val frame1 = engine1.advance(5_000L, currentTimeMs = 123461789L)
        val frame2 = engine2.advance(5_000L, currentTimeMs = 123461789L)

        assertEquals(frame1.traveledDistanceMeters, frame2.traveledDistanceMeters, 0.001)
        assertEquals(frame1.point.latitude, frame2.point.latitude, 0.000001)
        assertEquals(frame1.point.longitude, frame2.point.longitude, 0.000001)
        assertEquals(frame1.bearingDeg, frame2.bearingDeg, 0.01f)
    }

    @Test
    fun testExactWholeLoopBoundaryTargetDistance() {
        val p1 = GeoPoint(39.9, 116.3)
        val p2 = GeoMath.offsetMeters(p1, 100.0, 0.0)
        val route = RouteDefinition("exact_loop_target", "整圈边界限距", listOf(p1, p2, p1))
        val loopLen = route.totalDistanceMeters // 200m

        // 目标距离为 400m（恰好整整 2 圈）
        val config = SimulationConfig(speedKmh = 36.0, mode = SimulationMode.LOOP, targetDistanceMeters = loopLen * 2.0)
        val engine = RoutePlaybackEngine(route, config)
        engine.start()

        // 申请 60 秒 (600m，必超)
        val frame = engine.advance(60_000L)

        assertTrue(frame.isFinished)
        assertEquals(SimulationStatus.FINISHED, engine.status)
        assertEquals(loopLen * 2.0, frame.traveledDistanceMeters, 0.001)
        assertEquals(2L, frame.completedLoops)
    }

    @Test
    fun testShuttleToLoopModeSwitchPreservesPosition() {
        val p1 = GeoPoint(39.9, 116.3)
        val p2 = GeoMath.offsetMeters(p1, 0.0, 100.0)
        val route = RouteDefinition("shuttle_switch", "折返切循环", listOf(p1, p2))

        val engine = RoutePlaybackEngine(route, SimulationConfig(speedKmh = 36.0, mode = SimulationMode.SHUTTLE))
        engine.start()

        // 前进 15 秒 (150m): 去程 100m, 折返逆向 50m (物理位置处于中点)
        val frameBefore = engine.advance(15_000L)
        assertTrue(engine.isReversing)
        val midExpected = GeoMath.offsetMeters(p1, 0.0, 50.0)
        assertEquals(midExpected.latitude, frameBefore.point.latitude, 0.0001)

        // 切换为 LOOP 模式
        engine.updateConfig(engine.config.copy(mode = SimulationMode.LOOP))
        assertFalse(engine.isReversing)

        // 切换后位置依然在中点
        val frameAfter = engine.getCurrentFrame()
        assertEquals(midExpected.latitude, frameAfter.point.latitude, 0.0001)

        // 再前进 5 秒 (50m)，顺向到达终点并绕回起点完成 1 圈
        val frameFinal = engine.advance(5_000L)
        assertEquals(200.0, frameFinal.traveledDistanceMeters, 0.01)
        assertEquals(2L, frameFinal.completedLoops)
    }
}

package com.woailepao.app.domain.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.woailepao.app.domain.model.SimulationMode
import com.woailepao.app.domain.model.SimulationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SimulationPersistenceTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun testSaveLoadClearSnapshot() {
        val snapshot = SimulationSnapshot(
            routeId = "test_route_123",
            speedKmh = 14.5,
            mode = SimulationMode.SHUTTLE,
            naturalJitter = true,
            jitterRangeMeters = 0.45,
            targetDistanceMeters = 2500.0,
            status = SimulationStatus.PAUSED,
            currentLegIndex = 3,
            legOffsetMeters = 88.5,
            isReversing = true,
            totalTraveledMeters = 1250.0,
            completedLoops = 4L,
            elapsedMilliseconds = 150_000L,
            timestampMs = 1700000000000L
        )

        // 保存快照
        val saveResult = SimulationPersistence.saveSnapshot(context, snapshot)
        assertTrue(saveResult)

        // 读取快照
        val loaded = SimulationPersistence.loadSnapshot(context)
        assertNotNull(loaded)
        assertEquals("test_route_123", loaded?.routeId)
        assertEquals(14.5, loaded?.speedKmh ?: 0.0, 0.001)
        assertEquals(SimulationMode.SHUTTLE, loaded?.mode)
        assertTrue(loaded?.naturalJitter ?: false)
        assertEquals(0.45, loaded?.jitterRangeMeters ?: 0.0, 0.001)
        assertEquals(2500.0, loaded?.targetDistanceMeters ?: 0.0, 0.001)
        assertEquals(SimulationStatus.PAUSED, loaded?.status)
        assertEquals(3, loaded?.currentLegIndex)
        assertEquals(88.5, loaded?.legOffsetMeters ?: 0.0, 0.001)
        assertTrue(loaded?.isReversing ?: false)
        assertEquals(1250.0, loaded?.totalTraveledMeters ?: 0.0, 0.001)
        assertEquals(4L, loaded?.completedLoops)
        assertEquals(150_000L, loaded?.elapsedMilliseconds)
        assertEquals(1700000000000L, loaded?.timestampMs)

        // 清理快照
        val clearResult = SimulationPersistence.clearSnapshot(context)
        assertTrue(clearResult)
        assertNull(SimulationPersistence.loadSnapshot(context))
    }
}

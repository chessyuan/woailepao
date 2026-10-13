package com.woailepao.app.domain.engine

import android.content.Context
import com.woailepao.app.domain.model.SimulationMode
import com.woailepao.app.domain.model.SimulationStatus
import org.json.JSONObject
import java.io.File

/**
 * 模拟状态快照本地文件持久化工具。
 * 真实保存至应用内部私有存储目录 (filesDir/simulation_snapshot.json)，供应用进程恢复与冷启动重载。
 */
object SimulationPersistence {
    private const val FILE_NAME = "simulation_snapshot.json"

    fun saveSnapshot(context: Context, snapshot: SimulationSnapshot): Boolean {
        return try {
            val json = JSONObject().apply {
                put("routeId", snapshot.routeId)
                put("speedKmh", snapshot.speedKmh)
                put("mode", snapshot.mode.name)
                put("naturalJitter", snapshot.naturalJitter)
                put("jitterRangeMeters", snapshot.jitterRangeMeters)
                if (snapshot.targetDistanceMeters != null) {
                    put("targetDistanceMeters", snapshot.targetDistanceMeters)
                } else {
                    put("targetDistanceMeters", JSONObject.NULL)
                }
                put("status", snapshot.status.name)
                put("currentLegIndex", snapshot.currentLegIndex)
                put("legOffsetMeters", snapshot.legOffsetMeters)
                put("isReversing", snapshot.isReversing)
                put("totalTraveledMeters", snapshot.totalTraveledMeters)
                put("completedLoops", snapshot.completedLoops)
                put("elapsedMilliseconds", snapshot.elapsedMilliseconds)
                put("timestampMs", snapshot.timestampMs)
            }
            val file = File(context.filesDir, FILE_NAME)
            file.writeText(json.toString())
            true
        } catch (_: Exception) {
            false
        }
    }

    fun loadSnapshot(context: Context): SimulationSnapshot? {
        return try {
            val file = File(context.filesDir, FILE_NAME)
            if (!file.exists()) return null
            val text = file.readText()
            val json = JSONObject(text)
            SimulationSnapshot(
                routeId = json.getString("routeId"),
                speedKmh = json.getDouble("speedKmh"),
                mode = SimulationMode.valueOf(json.getString("mode")),
                naturalJitter = json.getBoolean("naturalJitter"),
                jitterRangeMeters = json.getDouble("jitterRangeMeters"),
                targetDistanceMeters = if (json.isNull("targetDistanceMeters")) null else json.getDouble("targetDistanceMeters"),
                status = SimulationStatus.valueOf(json.getString("status")),
                currentLegIndex = json.getInt("currentLegIndex"),
                legOffsetMeters = json.getDouble("legOffsetMeters"),
                isReversing = json.getBoolean("isReversing"),
                totalTraveledMeters = json.getDouble("totalTraveledMeters"),
                completedLoops = json.getLong("completedLoops"),
                elapsedMilliseconds = if (json.has("elapsedMilliseconds")) json.getLong("elapsedMilliseconds") else 0L,
                timestampMs = json.getLong("timestampMs")
            )
        } catch (_: Exception) {
            null
        }
    }

    fun clearSnapshot(context: Context): Boolean {
        return try {
            val file = File(context.filesDir, FILE_NAME)
            if (file.exists()) {
                file.delete()
            } else {
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}

package com.woailepao.app.ui

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.woailepao.app.domain.engine.RoutePlaybackEngine
import com.woailepao.app.domain.model.SimulationMode
import com.woailepao.app.domain.preset.PresetRoutes
import com.woailepao.app.location.SystemLocationState
import com.woailepao.app.location.SystemLocationStatus
import com.woailepao.app.service.ExecutionState
import com.woailepao.app.service.LocationInjectionRecord
import com.woailepao.app.service.SimulationRunningState
import com.woailepao.app.ui.screens.HistoryScreen
import com.woailepao.app.ui.screens.HomeScreen
import com.woailepao.app.ui.screens.RoutesScreen
import com.woailepao.app.ui.screens.SettingsScreen
import com.woailepao.app.ui.theme.WoAiLePaoTheme
import com.woailepao.app.ui.viewmodel.MainUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ComposeScreenshotCaptureTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val outputDir = File("../reports/screenshots").let { if (it.parentFile?.exists() == true) it else File("build/reports/compose-screenshots") }

    private fun getMockUiState(): MainUiState {
        val engine = RoutePlaybackEngine(PresetRoutes.STADIUM_400M)
        engine.start()
        val frame = engine.advance(375_000L) // 推进 1.25 km (3 圈)
        val runningState = SimulationRunningState(
            executionState = ExecutionState.RUNNING,
            currentRoute = PresetRoutes.STADIUM_400M,
            currentConfig = engine.config.copy(speedKmh = 12.0, mode = SimulationMode.LOOP),
            currentFrame = frame,
            elapsedMilliseconds = 375_000L,
            locationStatus = SystemLocationStatus(
                SystemLocationState.ACTIVE,
                "正在向系统注入 gps 测试位置"
            ),
            lastInjection = LocationInjectionRecord(
                lastInjectedPoint = frame.point,
                lastInjectedTimestampMs = System.currentTimeMillis(),
                totalInjectedCount = 375L,
                isMockSuccessful = true
            ),
            isServiceActive = true
        )
        return MainUiState(
            runningState = runningState,
            hasLocationPermission = true,
            hasNotificationPermission = true
        )
    }

    private fun saveBitmap(fileName: String) {
        outputDir.mkdirs()
        val file = File(outputDir, fileName)
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        println("Captured Compose native screenshot: ${file.absolutePath} (${bitmap.width}x${bitmap.height})")
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-420dpi")
    fun captureHome412dpLight() {
        composeTestRule.setContent {
            WoAiLePaoTheme(darkTheme = false, dynamicColor = false) {
                HomeScreen(
                    uiState = getMockUiState(),
                    onStart = {}, onPause = {}, onResume = {}, onStop = {}, onReset = {},
                    onSpeedChange = {}, onModeChange = {}, onToggleJitter = {}
                )
            }
        }
        saveBitmap("compose_home_412dp_light.png")
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-420dpi")
    fun captureHome412dpDark() {
        composeTestRule.setContent {
            WoAiLePaoTheme(darkTheme = true, dynamicColor = false) {
                HomeScreen(
                    uiState = getMockUiState(),
                    onStart = {}, onPause = {}, onResume = {}, onStop = {}, onReset = {},
                    onSpeedChange = {}, onModeChange = {}, onToggleJitter = {}
                )
            }
        }
        saveBitmap("compose_home_412dp_dark.png")
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun captureHome360dpLight() {
        composeTestRule.setContent {
            WoAiLePaoTheme(darkTheme = false, dynamicColor = false) {
                HomeScreen(
                    uiState = getMockUiState(),
                    onStart = {}, onPause = {}, onResume = {}, onStop = {}, onReset = {},
                    onSpeedChange = {}, onModeChange = {}, onToggleJitter = {}
                )
            }
        }
        saveBitmap("compose_home_360dp_light.png")
    }

    @Test
    @Config(qualifiers = "w600dp-h960dp-mdpi")
    fun captureHomeTabletLight() {
        composeTestRule.setContent {
            WoAiLePaoTheme(darkTheme = false, dynamicColor = false) {
                HomeScreen(
                    uiState = getMockUiState(),
                    onStart = {}, onPause = {}, onResume = {}, onStop = {}, onReset = {},
                    onSpeedChange = {}, onModeChange = {}, onToggleJitter = {}
                )
            }
        }
        saveBitmap("compose_home_tablet_light.png")
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-420dpi")
    fun captureHome200PercentFont() {
        composeTestRule.setContent {
            val currentDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = currentDensity.density, fontScale = 2.0f)
            ) {
                WoAiLePaoTheme(darkTheme = false, dynamicColor = false) {
                    HomeScreen(
                        uiState = getMockUiState(),
                        onStart = {}, onPause = {}, onResume = {}, onStop = {}, onReset = {},
                        onSpeedChange = {}, onModeChange = {}, onToggleJitter = {}
                    )
                }
            }
        }
        saveBitmap("compose_home_200percent_font.png")
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-420dpi")
    fun captureRoutes412dpLight() {
        composeTestRule.setContent {
            WoAiLePaoTheme(darkTheme = false, dynamicColor = false) {
                RoutesScreen(
                    uiState = getMockUiState(),
                    onSelectRoute = {}
                )
            }
        }
        saveBitmap("compose_routes_412dp_light.png")
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-420dpi")
    fun captureHistory412dpLight() {
        composeTestRule.setContent {
            WoAiLePaoTheme(darkTheme = false, dynamicColor = false) {
                HistoryScreen(
                    uiState = getMockUiState()
                )
            }
        }
        saveBitmap("compose_history_412dp_light.png")
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-420dpi")
    fun captureSettings412dpLight() {
        composeTestRule.setContent {
            WoAiLePaoTheme(darkTheme = false, dynamicColor = false) {
                SettingsScreen(
                    uiState = getMockUiState(),
                    onOpenDeveloperOptions = {}
                )
            }
        }
        saveBitmap("compose_settings_412dp_light.png")
    }
}

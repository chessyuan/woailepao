package com.woailepao.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.woailepao.app.ui.components.AppIcons
import com.woailepao.app.ui.screens.HistoryScreen
import com.woailepao.app.ui.screens.HomeScreen
import com.woailepao.app.ui.screens.RoutesScreen
import com.woailepao.app.ui.screens.SettingsScreen
import com.woailepao.app.ui.theme.WoAiLePaoTheme
import com.woailepao.app.ui.viewmodel.MainViewModel

data class NavItem(
    val title: String,
    val icon: ImageVector,
    val index: Int
)

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        viewModel.checkSystemPermissions()
        val fineLocationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        if (!fineLocationGranted) {
            Toast.makeText(this, "需授予精确定位权限才能向系统注册测试位置", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            WoAiLePaoTheme {
                MainAppScaffold(
                    viewModel = viewModel,
                    onOpenDeveloperOptions = { openDeveloperOptions() },
                    onRequestPermission = { requestRequiredPermissions() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.checkSystemPermissions()
    }

    private fun requestRequiredPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    private fun openDeveloperOptions() {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            startActivity(intent)
        } catch (_: Exception) {
            try {
                val intent = Intent(Settings.ACTION_SETTINGS)
                startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(this, "无法自动打开系统设置: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
fun MainAppScaffold(
    viewModel: MainViewModel,
    onOpenDeveloperOptions: () -> Unit = {},
    onRequestPermission: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()

    val navItems = listOf(
        NavItem("首页", AppIcons.Home, 0),
        NavItem("路线", AppIcons.Route, 1),
        NavItem("记录", AppIcons.History, 2),
        NavItem("设置", AppIcons.Settings, 3)
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                navItems.forEach { item ->
                    NavigationBarItem(
                        selected = uiState.selectedTab == item.index,
                        onClick = { viewModel.setTab(item.index) },
                        icon = { Icon(item.icon, contentDescription = item.title) },
                        label = { Text(item.title) }
                    )
                }
            }
        }
    ) { innerPadding ->
        val modifier = Modifier.padding(innerPadding)
        when (uiState.selectedTab) {
            0 -> HomeScreen(
                uiState = uiState,
                modifier = modifier,
                onStart = { viewModel.start() },
                onPause = { viewModel.pause() },
                onResume = { viewModel.resume() },
                onStop = { viewModel.stop() },
                onReset = { viewModel.reset() },
                onSpeedChange = { viewModel.updateSpeed(it) },
                onModeChange = { viewModel.updateMode(it) },
                onToggleJitter = { viewModel.toggleJitter(it) },
                onOpenDeveloperOptions = onOpenDeveloperOptions,
                onRequestPermission = onRequestPermission
            )
            1 -> RoutesScreen(
                uiState = uiState,
                modifier = modifier,
                onSelectRoute = { viewModel.selectRoute(it) }
            )
            2 -> HistoryScreen(
                uiState = uiState,
                modifier = modifier
            )
            3 -> SettingsScreen(
                uiState = uiState,
                modifier = modifier,
                onOpenDeveloperOptions = onOpenDeveloperOptions,
                onRestoreSnapshot = { viewModel.restoreSnapshot() }
            )
        }
    }
}

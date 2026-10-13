package com.woailepao.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.woailepao.app.domain.model.SimulationMode
import com.woailepao.app.service.ExecutionState
import com.woailepao.app.ui.components.OneUiHeader
import com.woailepao.app.ui.components.RouteCanvasView
import com.woailepao.app.ui.components.StatusBadge
import com.woailepao.app.ui.viewmodel.MainUiState
import java.util.Locale

@Composable
fun HomeScreen(
    uiState: MainUiState,
    modifier: Modifier = Modifier,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onReset: () -> Unit,
    onSpeedChange: (Double) -> Unit,
    onModeChange: (SimulationMode) -> Unit,
    onToggleJitter: (Boolean) -> Unit,
    onOpenDeveloperOptions: () -> Unit = {},
    onRequestPermission: () -> Unit = {}
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
    ) {
        OneUiHeader(
            title = "我爱乐跑",
            subtitle = "路线模拟与定位测试"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 路线预览画布卡片
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.currentRoute.name,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "单程 ${String.format(Locale.ROOT, "%.2f", uiState.currentRoute.totalDistanceMeters / 1000.0)} km · ${uiState.currentRoute.points.size} 节点",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(state = uiState.executionState)
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    RouteCanvasView(
                        route = uiState.currentRoute,
                        currentPoint = uiState.currentFrame.point,
                        bearingDeg = uiState.currentFrame.bearingDeg,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 运行指标与主控制 (2x2 响应式仪表盘)
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "运动指标",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricItem(
                                label = "累计里程",
                                value = String.format(Locale.ROOT, "%.2f", uiState.currentFrame.traveledDistanceMeters / 1000.0),
                                unit = "km",
                                modifier = Modifier.weight(1f)
                            )
                            val speedKmh = uiState.currentFrame.speedMps * 3.6
                            val paceStr = calculatePaceString(uiState.currentFrame.speedMps)
                            MetricItem(
                                label = "当前速度 (配速 $paceStr)",
                                value = String.format(Locale.ROOT, "%.1f", speedKmh),
                                unit = "km/h",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricItem(
                                label = "运行用时",
                                value = formatDuration(uiState.elapsedSeconds),
                                unit = "",
                                modifier = Modifier.weight(1f)
                            )
                            MetricItem(
                                label = "完成圈数",
                                value = "${uiState.currentFrame.completedLoops}",
                                unit = "圈",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // 统一语义色彩的主操作按钮组
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (uiState.executionState) {
                            ExecutionState.READY, ExecutionState.STOPPED, ExecutionState.UNINITIALIZED -> {
                                Button(
                                    onClick = onStart,
                                    modifier = Modifier.weight(1f).height(50.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Text("开始测试", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            ExecutionState.PREPARING -> {
                                Button(
                                    onClick = {},
                                    enabled = false,
                                    modifier = Modifier.weight(1f).height(50.dp),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Text("正在启动...", fontSize = 16.sp)
                                }
                            }
                            ExecutionState.RUNNING -> {
                                Button(
                                    onClick = onPause,
                                    modifier = Modifier.weight(1f).height(50.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.tertiary,
                                        contentColor = MaterialTheme.colorScheme.onTertiary
                                    )
                                ) {
                                    Text("暂停", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = onStop,
                                    modifier = Modifier.weight(1f).height(50.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    )
                                ) {
                                    Text("停止", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            ExecutionState.PAUSED -> {
                                Button(
                                    onClick = onResume,
                                    modifier = Modifier.weight(1f).height(50.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Text("继续", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = onStop,
                                    modifier = Modifier.weight(1f).height(50.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    )
                                ) {
                                    Text("停止", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            ExecutionState.FINISHED -> {
                                Button(
                                    onClick = onReset,
                                    modifier = Modifier.weight(1f).height(50.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Text("完成并重置", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            ExecutionState.FAILED -> {
                                Button(
                                    onClick = onStart,
                                    modifier = Modifier.weight(1f).height(50.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    )
                                ) {
                                    Text("重试", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (uiState.executionState != ExecutionState.READY && uiState.executionState != ExecutionState.UNINITIALIZED) {
                            OutlinedButton(
                                onClick = onReset,
                                modifier = Modifier.height(50.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text("重置")
                            }
                        }
                    }
                }
            }

            // 参数设置面板
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "运动参数",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    val speedKmh = uiState.config.speedKmh
                    val paceMinPerKm = 60.0 / speedKmh
                    val paceM = paceMinPerKm.toInt()
                    val paceS = ((paceMinPerKm - paceM) * 60).toInt()
                    val paceDisplay = "${paceM}'${String.format(Locale.ROOT, "%02d", paceS)}''"

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "设定速度", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "${String.format(Locale.ROOT, "%.1f", speedKmh)} km/h ($paceDisplay/km)",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Slider(
                        value = uiState.config.speedKmh.toFloat(),
                        onValueChange = { onSpeedChange(it.toDouble()) },
                        valueRange = 4.0f..25.0f,
                        steps = 20,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(text = "回放模式", style = MaterialTheme.typography.bodyLarge)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SimulationMode.entries.forEach { mode ->
                            FilterChip(
                                selected = uiState.config.mode == mode,
                                onClick = { onModeChange(mode) },
                                label = { Text(mode.displayName) },
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "自然路径微扰 (Jitter)", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "模拟真实人体摆动与米级自然抖动",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.config.naturalJitter,
                            onCheckedChange = onToggleJitter
                        )
                    }
                }
            }

            // 系统定位测试状态摘要卡片（简洁直观，无冗长工程堆叠）
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(
                    containerColor = when (uiState.executionState) {
                        ExecutionState.FAILED -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                        ExecutionState.RUNNING -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "系统定位状态",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    if (uiState.errorMessage != null) {
                        Text(
                            text = uiState.errorMessage ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!uiState.hasLocationPermission) {
                                OutlinedButton(
                                    onClick = onRequestPermission,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("申请定位权限")
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenDeveloperOptions,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("前往开发者选项")
                            }
                        }
                    } else if (uiState.executionState == ExecutionState.PREPARING) {
                        Text(
                            text = "准备中：正在校验系统定位权限并与前台定位服务建立握手...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (uiState.executionState == ExecutionState.RUNNING) {
                        val count = uiState.lastInjection?.totalInjectedCount ?: 0L
                        Text(
                            text = if (uiState.lastInjection?.isMockSuccessful == true) {
                                "正在向系统持续提供定位信号 (已注入 $count 帧)"
                            } else {
                                "正在尝试向系统注册位置..."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (uiState.executionState == ExecutionState.PAUSED) {
                        Text(
                            text = "已暂停：当前里程与用时已冻结，点击「继续」重新握手并恢复定位广播",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    } else if (uiState.executionState == ExecutionState.FINISHED) {
                        Text(
                            text = "已完成：已到达目标设定里程，测试资源与系统 TestProvider 已完全释放",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text(
                            text = "已就绪：点击「开始测试」将通过原生 TestProvider 注入轨迹数据",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun calculatePaceString(speedMps: Float): String {
    if (speedMps <= 0.1f) return "--'--''"
    val paceSeconds = (1000.0 / speedMps).toInt()
    val m = paceSeconds / 60
    val s = paceSeconds % 60
    return "${m}'${String.format(Locale.ROOT, "%02d", s)}''"
}

@Composable
private fun MetricItem(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (unit.isNotEmpty()) {
                Text(
                    text = " $unit",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
    }
}

private fun formatDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) {
        String.format(Locale.ROOT, "%02d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", m, s)
    }
}

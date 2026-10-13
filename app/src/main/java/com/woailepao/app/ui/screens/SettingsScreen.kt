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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.woailepao.app.ui.components.OneUiHeader
import com.woailepao.app.ui.viewmodel.MainUiState

@Composable
fun SettingsScreen(
    uiState: MainUiState,
    modifier: Modifier = Modifier,
    onOpenDeveloperOptions: () -> Unit = {},
    onRestoreSnapshot: () -> Unit = {}
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
    ) {
        OneUiHeader(
            title = "系统与设置",
            subtitle = "权限管理、开发者选项与合规声明"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 系统开发者选项配置指引
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "系统 Mock Location 配置指引",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "1. 打开手机「系统设置」→「关于手机」→ 连续点击「版本号」7次开启开发者选项。\n" +
                                "2. 进入「开发者选项」→ 找到「选择模拟位置信息应用」。\n" +
                                "3. 在列表中选中「我爱乐跑」。\n" +
                                "4. 返回本应用后，启动模拟即可向系统发布测试经纬度。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 22.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = onOpenDeveloperOptions,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("打开系统「开发者选项」")
                    }
                }
            }

            // 系统定位测试深度诊断卡片
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "定位与服务诊断详情",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "精确定位权限", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = if (uiState.hasLocationPermission) "已授予" else "未授予",
                            color = if (uiState.hasLocationPermission) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "通知权限 (Android 13+)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = if (uiState.hasNotificationPermission) "已就绪" else "未授予",
                            color = if (uiState.hasNotificationPermission) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "系统 TestProvider 状态", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = uiState.locationStatus.state.label,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))

                    val injectedCount = uiState.lastInjection?.totalInjectedCount ?: 0L
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "累计注入位置帧", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "$injectedCount 帧",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            // Samsung One UI 电池优化建议
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "三星 One UI 后台防杀建议",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "为防止在长时间长跑测试中息屏被系统后台休眠策略终止服务：\n" +
                                "• 请前往「设置」→「应用程序」→「我爱乐跑」→「电池」，选择「无限制 (Unrestricted)」。\n" +
                                "• 在最近任务列表中长按本应用图标选择「保持打开 (锁定应用)」。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 22.sp
                    )
                }
            }

            // 运行快照与进程恢复
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "模拟快照与进度恢复",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "若应用在测试过程中被系统回收或意外退出，可从应用内部私有存储 (Context.filesDir) 的 JSON 状态快照中恢复断点进度。本应用已设置 allowBackup=false 禁用云备份，停止或重置时会自动清除快照；恢复后处于「已暂停」状态，需用户确认后点击「继续」重新握手启动。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 22.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = onRestoreSnapshot,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("从本地快照恢复中断进度")
                    }
                }
            }

            // 定位技术边界与合规声明
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "定位技术与合规边界",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "1. 本工具仅使用 Android 标准 LocationManager API 进行定位接口开发与兼容性测试。\n" +
                                "2. 系统接受模拟位置 ≠ 目标 App 显示定位 ≠ 第三方服务器采纳跑步成绩。\n" +
                                "3. 严禁用于伪造真实运动成绩、替跑或规避学校体育考核。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 22.sp
                    )
                }
            }

            // 开源致谢与许可证
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "开源参考与致谢",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "本项目在算法架构与交互设计过程中研究并参考了以下优秀开源成果：\n" +
                                "• Acooldog/fuckschoolrun (GPL-3.0) — 步频速度与动态扰动模型\n" +
                                "• zhai110/MockLocations (GPL-3.0) — 前台定位服务与权限管理\n" +
                                "• Malpl3naInk/MockLocation (GPL-3.0) — Compose 界面架构\n" +
                                "• wangwangrr/TrailRun — 校园跑多段状态机与折返设计思路",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 22.sp
                    )
                }
            }

            // 关于与版本
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "关于我爱乐跑",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "版本：v1.0.0-beta.rc3 (Build 7, API 36/37)\n技术栈：Kotlin 2.4.20 + Jetpack Compose + Material 3\n设计风格：Samsung One UI 7/8 Fluid Design",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 22.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

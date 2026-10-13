package com.woailepao.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.woailepao.app.domain.geo.GeoMath
import com.woailepao.app.domain.model.GeoPoint
import com.woailepao.app.domain.model.RouteDefinition
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * 原生本地轨迹画布预览视图。
 * 完全不依赖在线商业地图 SDK Key，通过高精度投影在 Compose Canvas 上绘制实时轨迹。
 *
 * One UI 7/8 深度优化：
 * 1. 结构化分离：图例文本置于画布下方独立布局条中，彻底杜绝 200% 大字号下文字膨胀遮挡轨迹线。
 * 2. 闭环起终点专属同心标记，避免终点红标完全覆盖起点绿标。
 * 3. 严格留出四向安全内边距，确保各种长宽比路线均完全在视口内绘制。
 */
@Composable
fun RouteCanvasView(
    route: RouteDefinition,
    currentPoint: GeoPoint?,
    bearingDeg: Float?,
    modifier: Modifier = Modifier
) {
    val points = route.points
    val trackBgColor = MaterialTheme.colorScheme.surfaceVariant
    val trackLineColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
    val runnerColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.08f)
    val accentGreen = Color(0xFF34A853)
    val accentRed = Color(0xFFEA4335)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(14.dp)
    ) {
        // 独立纯净的画布视口区域
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                val width = size.width
                val height = size.height

                if (points.size < 2 || width <= 0f || height <= 0f) return@Canvas

                var minLat = Double.MAX_VALUE
                var maxLat = -Double.MAX_VALUE
                var minLon = Double.MAX_VALUE
                var maxLon = -Double.MAX_VALUE

                for (p in points) {
                    if (p.latitude < minLat) minLat = p.latitude
                    if (p.latitude > maxLat) maxLat = p.latitude
                    if (p.longitude < minLon) minLon = p.longitude
                    if (p.longitude > maxLon) maxLon = p.longitude
                }

                val midLatRad = Math.toRadians((minLat + maxLat) / 2.0)
                val lonFactor = cos(midLatRad).coerceAtLeast(0.1)

                val latSpan = (maxLat - minLat).coerceAtLeast(0.0001)
                val lonSpan = ((maxLon - minLon) * lonFactor).coerceAtLeast(0.0001)

                val padding = 20.dp.toPx()
                val availableW = (width - padding * 2).coerceAtLeast(10f)
                val availableH = (height - padding * 2).coerceAtLeast(10f)

                val scale = minOf(availableW.toDouble() / lonSpan, availableH.toDouble() / latSpan)

                val offsetX = (width.toDouble() - lonSpan * scale) / 2.0
                val offsetY = (height.toDouble() - latSpan * scale) / 2.0

                fun project(p: GeoPoint): Offset {
                    val x = (offsetX + (p.longitude - minLon) * lonFactor * scale).toFloat()
                    val y = (height.toDouble() - (offsetY + (p.latitude - minLat) * scale)).toFloat()
                    return Offset(x, y)
                }

                // 绘制背景微弱参考网格线
                val gridStep = 4
                for (i in 1..gridStep) {
                    val lineY = (height * i / (gridStep + 1))
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, lineY),
                        end = Offset(width, lineY),
                        strokeWidth = 1f
                    )
                }

                // 绘制轨迹全线（底层粗描边）
                val path = Path()
                val firstPt = project(points.first())
                path.moveTo(firstPt.x, firstPt.y)
                for (i in 1 until points.size) {
                    val pt = project(points[i])
                    path.lineTo(pt.x, pt.y)
                }

                drawPath(
                    path = path,
                    color = trackBgColor,
                    style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                drawPath(
                    path = path,
                    color = trackLineColor,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                val isClosedLoop = GeoMath.distanceMeters(points.first(), points.last()) <= 5.0
                val lastPt = project(points.last())

                if (isClosedLoop) {
                    // 闭环路线：绘制专属「起/终闭环」双层同心标记
                    drawCircle(
                        color = accentGreen,
                        radius = 8.dp.toPx(),
                        center = firstPt
                    )
                    drawCircle(
                        color = runnerColor,
                        radius = 4.5.dp.toPx(),
                        center = firstPt
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 2.dp.toPx(),
                        center = firstPt
                    )
                } else {
                    // 非闭环单程/折返线：分别绘制起点与终点标记
                    drawCircle(
                        color = accentGreen,
                        radius = 7.dp.toPx(),
                        center = firstPt
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 3.dp.toPx(),
                        center = firstPt
                    )

                    drawCircle(
                        color = accentRed,
                        radius = 7.dp.toPx(),
                        center = lastPt
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 3.dp.toPx(),
                        center = lastPt
                    )
                }

                // 绘制当前跑动点
                currentPoint?.let { cp ->
                    val runnerOffset = project(cp)

                    // 外部脉冲半透明光晕
                    drawCircle(
                        color = runnerColor.copy(alpha = 0.25f),
                        radius = 16.dp.toPx(),
                        center = runnerOffset
                    )

                    // 中心跑者点
                    drawCircle(
                        color = runnerColor,
                        radius = 8.dp.toPx(),
                        center = runnerOffset
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 3.5.dp.toPx(),
                        center = runnerOffset
                    )

                    // 朝向箭头
                    bearingDeg?.let { bearing ->
                        val angleRad = Math.toRadians((bearing - 90.0))
                        val arrowLen = 14.dp.toPx()
                        val arrowHead = Offset(
                            runnerOffset.x + (arrowLen * cos(angleRad)).toFloat(),
                            runnerOffset.y + (arrowLen * sin(angleRad)).toFloat()
                        )
                        drawLine(
                            color = runnerColor,
                            start = runnerOffset,
                            end = arrowHead,
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 自适应纵向图例：200%/300% 大字号不会让两段文字相互挤压。
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "几何示意 · 非真实底图",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${route.name} · ${String.format(Locale.ROOT, "%.2f", route.totalDistanceMeters / 1000.0)} km",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

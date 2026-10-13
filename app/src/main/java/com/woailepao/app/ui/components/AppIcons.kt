package com.woailepao.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 现代轻量化矢量图标库。
 * 内联标准 SVG 路径，避免对庞大未缓存的 material-icons-extended 产生外部网络依赖。
 */
object AppIcons {
    val Home: ImageVector by lazy {
        ImageVector.Builder(
            name = "Home",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(10f, 20f)
                verticalLineTo(14f)
                horizontalLineTo(14f)
                verticalLineTo(20f)
                horizontalLineTo(19f)
                verticalLineTo(12f)
                horizontalLineTo(22f)
                lineTo(12f, 3f)
                lineTo(2f, 12f)
                horizontalLineTo(5f)
                verticalLineTo(20f)
                close()
            }
        }.build()
    }

    val Route: ImageVector by lazy {
        ImageVector.Builder(
            name = "Route",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2f)
                curveTo(8.13f, 2f, 5f, 5.13f, 5f, 9f)
                curveTo(5f, 14.25f, 12f, 22f, 12f, 22f)
                curveTo(12f, 22f, 19f, 14.25f, 19f, 9f)
                curveTo(19f, 5.13f, 15.87f, 2f, 12f, 2f)
                close()
                moveTo(12f, 11.5f)
                curveTo(10.62f, 11.5f, 9.5f, 10.38f, 9.5f, 9f)
                curveTo(9.5f, 7.62f, 10.62f, 6.5f, 12f, 6.5f)
                curveTo(13.38f, 6.5f, 14.5f, 7.62f, 14.5f, 9f)
                curveTo(14.5f, 10.38f, 13.38f, 11.5f, 12f, 11.5f)
                close()
            }
        }.build()
    }

    val History: ImageVector by lazy {
        ImageVector.Builder(
            name = "History",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(13f, 3f)
                curveTo(8.03f, 3f, 4f, 7.03f, 4f, 12f)
                horizontalLineTo(1f)
                lineTo(4.89f, 15.89f)
                lineTo(5f, 16f)
                lineTo(9f, 12f)
                horizontalLineTo(6f)
                curveTo(6f, 8.13f, 9.13f, 5f, 13f, 5f)
                curveTo(16.87f, 5f, 20f, 8.13f, 20f, 12f)
                curveTo(20f, 15.87f, 16.87f, 19f, 13f, 19f)
                curveTo(11.07f, 19f, 9.32f, 18.21f, 8.06f, 16.94f)
                lineTo(6.64f, 18.36f)
                curveTo(8.27f, 20f, 10.51f, 21f, 13f, 21f)
                curveTo(17.97f, 21f, 22f, 16.97f, 22f, 12f)
                curveTo(22f, 7.03f, 17.97f, 3f, 13f, 3f)
                close()
                moveTo(12f, 8f)
                verticalLineTo(13f)
                lineTo(16.2f, 15.5f)
                lineTo(17f, 14.2f)
                lineTo(13.5f, 12.1f)
                verticalLineTo(8f)
                horizontalLineTo(12f)
                close()
            }
        }.build()
    }

    val Settings: ImageVector by lazy {
        ImageVector.Builder(
            name = "Settings",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19.14f, 12.94f)
                curveTo(19.18f, 12.63f, 19.2f, 12.32f, 19.2f, 12f)
                curveTo(19.2f, 11.68f, 19.18f, 11.37f, 19.14f, 11.06f)
                lineTo(21.41f, 9.29f)
                curveTo(21.62f, 9.13f, 21.68f, 8.84f, 21.54f, 8.6f)
                lineTo(19.4f, 4.9f)
                curveTo(19.26f, 4.66f, 18.98f, 4.56f, 18.73f, 4.66f)
                lineTo(16.06f, 5.74f)
                curveTo(15.5f, 5.31f, 14.9f, 4.96f, 14.24f, 4.69f)
                lineTo(13.84f, 1.84f)
                curveTo(13.8f, 1.57f, 13.57f, 1.38f, 13.3f, 1.38f)
                horizontalLineTo(8.7f)
                curveTo(8.43f, 1.38f, 8.2f, 1.57f, 8.16f, 1.84f)
                lineTo(7.76f, 4.69f)
                curveTo(7.1f, 4.96f, 6.5f, 5.31f, 5.94f, 5.74f)
                lineTo(3.27f, 4.66f)
                curveTo(3.02f, 4.56f, 2.74f, 4.66f, 2.6f, 4.9f)
                lineTo(0.46f, 8.6f)
                curveTo(0.32f, 8.84f, 0.38f, 9.13f, 0.59f, 9.29f)
                lineTo(2.86f, 11.06f)
                curveTo(2.82f, 11.37f, 2.8f, 11.68f, 2.8f, 12f)
                curveTo(2.8f, 12.32f, 2.82f, 12.63f, 2.86f, 12.94f)
                lineTo(0.59f, 14.71f)
                curveTo(0.38f, 14.87f, 0.32f, 15.16f, 0.46f, 15.4f)
                lineTo(2.6f, 19.1f)
                curveTo(2.74f, 19.34f, 3.02f, 19.44f, 3.27f, 19.34f)
                lineTo(5.94f, 18.26f)
                curveTo(6.5f, 18.69f, 7.1f, 19.04f, 7.76f, 19.31f)
                lineTo(8.16f, 22.16f)
                curveTo(8.2f, 22.43f, 8.43f, 22.62f, 8.7f, 22.62f)
                horizontalLineTo(13.3f)
                curveTo(13.57f, 22.62f, 13.8f, 22.43f, 13.84f, 22.16f)
                lineTo(14.24f, 19.31f)
                curveTo(14.9f, 19.04f, 15.5f, 18.69f, 16.06f, 18.26f)
                lineTo(18.73f, 19.34f)
                curveTo(18.98f, 19.44f, 19.26f, 19.34f, 19.4f, 19.1f)
                lineTo(21.54f, 15.4f)
                curveTo(21.68f, 15.16f, 21.62f, 14.87f, 21.41f, 14.71f)
                lineTo(19.14f, 12.94f)
                close()
                moveTo(12f, 15.5f)
                curveTo(10.07f, 15.5f, 8.5f, 13.93f, 8.5f, 12f)
                curveTo(8.5f, 10.07f, 10.07f, 8.5f, 12f, 8.5f)
                curveTo(13.93f, 8.5f, 15.5f, 10.07f, 15.5f, 12f)
                curveTo(15.5f, 13.93f, 13.93f, 15.5f, 12f, 15.5f)
                close()
            }
        }.build()
    }
}

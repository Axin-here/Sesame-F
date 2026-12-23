package io.github.daqinshihuang.sesame.ui.miuix

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 「打开支付宝」入口图标：圆角方框 + 框内向上的箭头（底部留口给箭头）。
 *
 * <p>Material 的 OpenInNew 是斜向出框的箭头，和设计稿不一致；
 * miuix 自带的同名符号图标要额外引入 miuix-icons-symbol 依赖，这里直接画一个，
 * 只用到项目已有的 compose-ui，不新增依赖。
 */
internal val OpenInAppIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "OpenInApp",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // 方框：从底部留口处起笔，绕过三边回到另一侧
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(14.5f, 18f)
            lineTo(17.5f, 18f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 20f, y1 = 15.5f)
            lineTo(20f, 6.5f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 17.5f, y1 = 4f)
            lineTo(6.5f, 4f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 4f, y1 = 6.5f)
            lineTo(4f, 15.5f)
            arcTo(2.5f, 2.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 6.5f, y1 = 18f)
            lineTo(9.5f, 18f)
        }
        // 箭头：实心上箭头 + 竖杆
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 7f)
            lineTo(16.5f, 11.5f)
            lineTo(13.25f, 11.5f)
            lineTo(13.25f, 18f)
            lineTo(10.75f, 18f)
            lineTo(10.75f, 11.5f)
            lineTo(7.5f, 11.5f)
            close()
        }
    }.build()
}

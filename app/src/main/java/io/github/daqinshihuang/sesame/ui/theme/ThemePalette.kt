package io.github.daqinshihuang.sesame.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 声明式主题运行时调色板：由主题 tokens + 模式（浅/深）解析而来。
 * 字段语义与插画主题/通用主题组件对应，颜色全部来自主题，不引用 Miuix 配色。
 */
data class ThemePalette(
    val cardTop: Color,
    val cardBottom: Color,
    val cardBorder: Color,
    val innerCard: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val titleOnBackdrop: Color,
    val pillBackground: Color,
    val pillText: Color,
    val green: Color,
    val orange: Color,
    val blue: Color,
    val purple: Color,
    val selectedGreen: Color,
    val chartGrid: Color,
    val chartAxis: Color,
    val dialogLight: Color = Color(0xFFF3FAFF),
    val dialogDark: Color = Color(0xFF123049),
    val background: Color = Color(0xFFEAF6FF),
    val surface: Color = Color(0xFFFFFFFF),
    val onSurface: Color = Color(0xFF1B4B68),
    val onSurfaceMuted: Color = Color(0xFF5E8199),
    val outline: Color = Color(0x331E5A7A),
    val error: Color = Color(0xFFB3261E)
)

val IllustratedLightPalette = ThemePalette(
    cardTop = Color(0xE6FFFFFF),
    cardBottom = Color(0xBFDDF1FF),
    cardBorder = Color(0xE6FFFFFF),
    innerCard = Color(0x80FFFFFF),
    divider = Color(0x331E5A7A),
    textPrimary = Color(0xFF1B4B68),
    textSecondary = Color(0xFF3A6A86),
    textMuted = Color(0xFF5E8199),
    titleOnBackdrop = Color.White,
    pillBackground = Color(0xD9FFFFFF),
    pillText = Color(0xFF1B4B68),
    green = Color(0xFF2F9E5B),
    orange = Color(0xFFED7B3B),
    blue = Color(0xFF2D8FD0),
    purple = Color(0xFF7B61D9),
    selectedGreen = Color(0xFF2EBD80),
    chartGrid = Color(0x33204F6B),
    chartAxis = Color(0x66204F6B),
    dialogLight = Color(0xFFF3FAFF),
    dialogDark = Color(0xFF123049),
    background = Color(0xFFEAF6FF),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B4B68),
    onSurfaceMuted = Color(0xFF5E8199),
    outline = Color(0x331E5A7A)
)

val IllustratedDarkPalette = ThemePalette(
    cardTop = Color(0xD9163853),
    cardBottom = Color(0xC20A2236),
    cardBorder = Color(0x33FFFFFF),
    innerCard = Color(0x1FFFFFFF),
    divider = Color(0x33FFFFFF),
    textPrimary = Color(0xFFF1F8FF),
    textSecondary = Color(0xFFD3E4F2),
    textMuted = Color(0xFFA9C4D8),
    titleOnBackdrop = Color.White,
    pillBackground = Color(0x992E5673),
    pillText = Color(0xFFEAF5FF),
    green = Color(0xFF8CE8B0),
    orange = Color(0xFFFFB38A),
    blue = Color(0xFF8DD0FF),
    purple = Color(0xFFC4B2FF),
    selectedGreen = Color(0xFF2EBD80),
    chartGrid = Color(0x33FFFFFF),
    chartAxis = Color(0x66FFFFFF),
    dialogLight = Color(0xFFF3FAFF),
    dialogDark = Color(0xFF123049),
    background = Color(0xFF0D1B2A),
    surface = Color(0xFF163853),
    onSurface = Color(0xFFF1F8FF),
    onSurfaceMuted = Color(0xFFA9C4D8),
    outline = Color(0x33FFFFFF)
)

fun defaultThemePalette(dark: Boolean): ThemePalette =
    if (dark) IllustratedDarkPalette else IllustratedLightPalette

/** 用主题 tokens 的 colors 覆盖默认调色板（未提供的键用默认值） */
fun resolveThemePalette(tokens: ThemeTokens, dark: Boolean): ThemePalette {
    val base = defaultThemePalette(dark)
    val map = tokens.colors(dark)
    if (map.isEmpty()) return base
    fun c(key: String, def: Color): Color = map[key] ?: def
    return ThemePalette(
        cardTop = c("cardTop", base.cardTop),
        cardBottom = c("cardBottom", base.cardBottom),
        cardBorder = c("cardBorder", base.cardBorder),
        innerCard = c("innerCard", base.innerCard),
        divider = c("divider", base.divider),
        textPrimary = c("textPrimary", base.textPrimary),
        textSecondary = c("textSecondary", base.textSecondary),
        textMuted = c("textMuted", base.textMuted),
        titleOnBackdrop = c("titleOnBackdrop", base.titleOnBackdrop),
        pillBackground = c("pillBackground", base.pillBackground),
        pillText = c("pillText", base.pillText),
        green = c("green", base.green),
        orange = c("orange", base.orange),
        blue = c("blue", base.blue),
        purple = c("purple", base.purple),
        selectedGreen = c("selectedGreen", base.selectedGreen),
        chartGrid = c("chartGrid", base.chartGrid),
        chartAxis = c("chartAxis", base.chartAxis),
        dialogLight = c("dialogLight", base.dialogLight),
        dialogDark = c("dialogDark", base.dialogDark),
        background = c("background", base.background),
        surface = c("surface", base.surface),
        onSurface = c("onSurface", base.onSurface),
        onSurfaceMuted = c("onSurfaceMuted", base.onSurfaceMuted),
        outline = c("outline", base.outline),
        error = c("error", base.error)
    )
}

/** 当前声明式页面的调色板/设计 token（由页面渲染器提供） */
val LocalThemePalette = compositionLocalOf { IllustratedLightPalette }
val LocalThemeTokens = compositionLocalOf { ThemeTokens() }

/** 主题自己的玻璃卡片容器（纯 Compose 实现，颜色/圆角/阴影全部来自主题 token） */
@Composable
fun ThemeCard(
    modifier: Modifier = Modifier,
    corner: Dp? = null,
    padding: Dp = 14.dp,
    color: Color? = null,
    borderColor: Color? = null,
    radiusOverride: Dp? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalThemePalette.current
    val tokens = LocalThemeTokens.current
    val radius = radiusOverride ?: corner ?: tokens.cardRadiusDp.dp
    val shape = RoundedCornerShape(radius)
    Box(
        modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = shape,
                clip = false,
                ambientColor = tokens.cardShadow,
                spotColor = tokens.cardShadow
            )
            .clip(shape)
            .then(
                if (color != null) Modifier.background(color)
                else Modifier.background(Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom)))
            )
            .border(1.dp, borderColor ?: palette.cardBorder, shape)
            .padding(padding)
    ) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

/** 把主题颜色 token 名或 #RRGGBB/#AARRGGBB 解析成颜色；未知 token 返回 fallback */
fun resolveThemeColor(value: String?, palette: ThemePalette, fallback: Color): Color {
    if (value.isNullOrBlank()) return fallback
    if (value.startsWith("#")) {
        return try {
            ThemeParser.parseThemeColor(value, "color")
        } catch (t: Throwable) {
            fallback
        }
    }
    return when (value) {
        "cardTop" -> palette.cardTop
        "cardBottom" -> palette.cardBottom
        "cardBorder" -> palette.cardBorder
        "innerCard" -> palette.innerCard
        "divider" -> palette.divider
        "textPrimary" -> palette.textPrimary
        "textSecondary" -> palette.textSecondary
        "textMuted" -> palette.textMuted
        "titleOnBackdrop" -> palette.titleOnBackdrop
        "pillBackground" -> palette.pillBackground
        "pillText" -> palette.pillText
        "green" -> palette.green
        "orange" -> palette.orange
        "blue" -> palette.blue
        "purple" -> palette.purple
        "selectedGreen" -> palette.selectedGreen
        "chartGrid" -> palette.chartGrid
        "chartAxis" -> palette.chartAxis
        "dialogLight" -> palette.dialogLight
        "dialogDark" -> palette.dialogDark
        "background" -> palette.background
        "surface" -> palette.surface
        "onSurface" -> palette.onSurface
        "onSurfaceMuted" -> palette.onSurfaceMuted
        "outline" -> palette.outline
        "error" -> palette.error
        else -> fallback
    }
}

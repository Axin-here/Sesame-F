package io.github.daqinshihuang.sesame.ui.miuix

import android.os.Bundle
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.daqinshihuang.sesame.ui.homeTheme.HomeBlock
import io.github.daqinshihuang.sesame.ui.homeTheme.HomeThemeCatalog
import io.github.daqinshihuang.sesame.ui.homeTheme.HomeThemeColors
import io.github.daqinshihuang.sesame.ui.homeTheme.HomeThemeSpec
import io.github.daqinshihuang.sesame.ui.homeTheme.HomeThemeStore
import io.github.daqinshihuang.sesame.ui.homeTheme.isHomeThemeDark
import io.github.daqinshihuang.sesame.ui.homeTheme.rememberHomeThemeBackdrop
import io.github.daqinshihuang.sesame.util.ToastUtil
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 首页主题选择：内置主题全部随包编译，切换只改一份 SharedPreferences，即时生效。
 *
 * <p>预览不落位图，直接用同一套配色与区块顺序缩略渲染，所以既不会占包体，也不会出现过期截图。
 */
class MiuixHomeThemeActivity : MiuixBaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setAppContent {
            HomeThemeScreen(this)
        }
    }
}

@Composable
private fun HomeThemeScreen(activity: MiuixHomeThemeActivity) {
    val context = activity
    var currentId by remember { mutableStateOf(HomeThemeStore.currentId(context)) }
    // 预览跟随当前生效的深浅档（应用内「跟随系统/深色模式」而不是只看系统）
    val dark = isHomeThemeDark()

    Scaffold(
        topBar = {
            LogTopBar(title = "首页主题", onBack = { activity.finish() })
        },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "只作用于首页。玻璃材质由「液态玻璃」单独控制，两者互不影响；切换即时生效，不用重启。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            SmallTitle(text = "内置主题")
            ThemeOptionRow(
                title = "经典（默认）",
                subtitle = "保持现有首页，不套主题",
                colors = null,
                spec = null,
                dark = dark,
                selected = currentId == HomeThemeCatalog.DEFAULT_ID,
                onSelect = {
                    HomeThemeStore.setCurrentId(context, HomeThemeCatalog.DEFAULT_ID)
                    currentId = HomeThemeCatalog.DEFAULT_ID
                    ToastUtil.show(context, "已切换为经典首页")
                }
            )
            HomeThemeCatalog.themes.forEach { spec ->
                ThemeOptionRow(
                    title = spec.name,
                    subtitle = "${spec.author} · 快捷 ${spec.shortcutColumns} 列",
                    colors = spec.colors(dark),
                    spec = spec,
                    dark = dark,
                    selected = currentId == spec.id,
                    onSelect = {
                        HomeThemeStore.setCurrentId(context, spec.id)
                        currentId = spec.id
                        ToastUtil.show(context, "已切换为「${spec.name}」")
                    }
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "主题自带浅色与深色两套配色，跟随「跟随系统设置 / 深色模式」开关切换；背景图随包内置，不产生额外下载。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

@Composable
private fun ThemeOptionRow(
    title: String,
    subtitle: String,
    colors: HomeThemeColors?,
    spec: HomeThemeSpec?,
    dark: Boolean,
    selected: Boolean,
    onSelect: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(shape)
            .background(MiuixTheme.colorScheme.surfaceVariant)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MiuixTheme.colorScheme.primary
                else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                shape = shape
            )
            .clickable { onSelect() }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ThemeThumb(colors = colors, spec = spec, dark = dark)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.headline1,
                color = MiuixTheme.colorScheme.onBackground
            )
            Text(
                text = subtitle,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "已选择",
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** 缩略图：按主题自己的配色、背景图与顺序画几块占位，保证预览和实际首页一致 */
@Composable
private fun ThemeThumb(colors: HomeThemeColors?, spec: HomeThemeSpec?, dark: Boolean) {
    val c = colors ?: HomeThemeColors(
        background = Color(0xFFF5F5F5),
        cardTop = Color(0xF2FFFFFF),
        cardBottom = Color(0xE6EEEEEE),
        cardBorder = Color(0xCCFFFFFF),
        textPrimary = Color(0xFF222222),
        textSecondary = Color(0xFF666666),
        accent = Color(0xFF2E7D32),
        green = Color(0xFF2E7D32),
        orange = Color(0xFFED7B3B),
        blue = Color(0xFF2D8FD0),
        purple = Color(0xFF7B61D9)
    )
    val blocks = spec?.blocks ?: listOf(
        HomeBlock.HEADER, HomeBlock.STATS, HomeBlock.ACCOUNTS, HomeBlock.SHORTCUTS
    )
    val columns = spec?.shortcutColumns ?: 3
    // 带上背景图：四套主题的底色接近，只看色块很难分辨，预览必须和头区用的是同一张图
    val backdrop = rememberHomeThemeBackdrop(spec?.backgroundPath(dark))
    Box(
        Modifier
            .width(64.dp)
            .height(104.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(c.background, c.cardBottom)))
    ) {
        if (backdrop != null) {
            Image(
                bitmap = backdrop,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Column(
            Modifier.fillMaxSize().padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            blocks.forEach { block ->
                when (block) {
                    HomeBlock.HEADER -> ThumbBlock(c.cardTop, 26)
                    HomeBlock.STATS -> ThumbBlock(c.cardTop.copy(alpha = 0.9f), 18)
                    HomeBlock.ACCOUNTS -> ThumbBlock(c.cardTop.copy(alpha = 0.8f), 22)
                    HomeBlock.SHORTCUTS -> Row(
                        Modifier.fillMaxWidth().height(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        repeat(columns.coerceIn(1, 3)) {
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(c.accent.copy(alpha = 0.35f))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThumbBlock(color: Color, heightDp: Int) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(color)
    )
}

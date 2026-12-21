package io.github.daqinshihuang.sesame.ui.homeTheme

import android.content.Intent
import android.os.Build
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.daqinshihuang.sesame.BuildConfig
import io.github.daqinshihuang.sesame.ui.miuix.githubBuildState
import io.github.daqinshihuang.sesame.ui.miuix.hasUpdateState
import io.github.daqinshihuang.sesame.ui.miuix.liquidGlassCardBrush
import io.github.daqinshihuang.sesame.ui.miuix.MiuixAccountSwitchActivity
import io.github.daqinshihuang.sesame.ui.miuix.MiuixCloudBackupActivity
import io.github.daqinshihuang.sesame.ui.miuix.MiuixMainActivity
import io.github.daqinshihuang.sesame.ui.miuix.MiuixTodayActivity
import io.github.daqinshihuang.sesame.ui.miuix.StatisticsPage
import io.github.daqinshihuang.sesame.update.AppUpdateManager
import io.github.daqinshihuang.sesame.util.Statistics
import io.github.daqinshihuang.sesame.util.Statistics.DataType
import io.github.daqinshihuang.sesame.util.Statistics.TimeType
import io.github.daqinshihuang.sesame.data.ViewAppInfo
import io.github.daqinshihuang.sesame.util.GitHubApkVerifier
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 内置主题首页。
 *
 * <p>只有这一份渲染实现：四套主题的差别全部来自 [HomeThemeSpec] 的区块顺序、快捷列数与配色，
 * 因此新增主题只需要加一条数据，不需要再写一套布局，也不会出现「改首页要改八遍」。
 *
 * <p>材质仍由液态玻璃控制，主题只管颜色、背景、圆角与顺序，两者正交。
 */
@Composable
fun HomeThemeHome(
    activity: MiuixMainActivity,
    spec: HomeThemeSpec,
    onSelectTab: (Int) -> Unit
) {
    // 订阅统计版本：后台刷新后自增，首页数字跟着变，和经典首页一致
    activity.statisticsVersion
    val pages = activity.statisticsPages
    val total = pages.firstOrNull()
    val accounts = pages.drop(1)
    val dark = isHomeThemeDark()
    val colors = spec.colors(dark)

    Column(Modifier.fillMaxWidth()) {
        spec.blocks.forEach { block ->
            when (block) {
                HomeBlock.HEADER -> ThemeHeader(activity, spec, colors, dark, total?.statistics)
                HomeBlock.STATS -> {
                    Spacer(Modifier.height(12.dp))
                    ThemeStatsCard(spec, colors, total?.statistics)
                }
                HomeBlock.ACCOUNTS -> {
                    Spacer(Modifier.height(12.dp))
                    ThemeAccountsCard(spec, colors, accounts)
                }
                HomeBlock.SHORTCUTS -> {
                    Spacer(Modifier.height(12.dp))
                    ThemeShortcuts(spec, colors, onSelectTab)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        // 经典首页的「运行环境」卡是排查框架/注入问题的唯一入口，套主题后不能丢，这里给一张同口径精简卡
        ThemeEnvironmentCard(spec, colors, activity)
        Spacer(Modifier.height(8.dp))
    }
}

/** 运行环境精简卡：SDK / 设备 / 架构 / 框架 / 构建校验，一行一项，配色跟随主题 */
@Composable
private fun ThemeEnvironmentCard(
    spec: HomeThemeSpec,
    colors: HomeThemeColors,
    activity: MiuixMainActivity
) {
    ThemeCard(spec, colors) {
        Text(
            text = "运行环境",
            style = MiuixTheme.textStyles.headline1,
            color = colors.textPrimary,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        EnvRow("SDK API", Build.VERSION.SDK_INT.toString(), colors)
        EnvRow("设备", MiuixMainActivity.getDeviceDisplayName(), colors)
        EnvRow("系统架构", Build.SUPPORTED_ABIS?.firstOrNull() ?: "未知", colors)
        val injection = activity.frameworkInjection
        val framework = if (injection.isNullOrBlank() || activity.frameworkName.contains(injection)) {
            activity.frameworkName
        } else {
            "${activity.frameworkName} $injection"
        }
        EnvRow(
            when (activity.frameworkRoot) {
                true -> "root"
                false -> "免root"
                null -> "框架"
            },
            framework,
            colors
        )
        val buildState = githubBuildState.value
        EnvRow(
            "GitHub 构建校验",
            when (buildState) {
                GitHubApkVerifier.State.MATCH -> "通过"
                GitHubApkVerifier.State.MISMATCH -> "不通过"
                GitHubApkVerifier.State.UNKNOWN -> "未知"
                null -> "检测中"
            },
            colors,
            if (buildState == GitHubApkVerifier.State.MISMATCH) Color(0xFFD32F2F) else null
        )
    }
}

@Composable
private fun EnvRow(label: String, value: String, colors: HomeThemeColors, valueColor: Color? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.body2,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MiuixTheme.textStyles.body2,
            color = valueColor ?: colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 插画头：标题、激活状态、版本与今日三件事，背景用主题自带图 */
@Composable
private fun ThemeHeader(
    activity: MiuixMainActivity,
    spec: HomeThemeSpec,
    colors: HomeThemeColors,
    dark: Boolean,
    statistics: Statistics?
) {
    val context = LocalContext.current
    val backdrop = rememberHomeThemeBackdrop(spec.backgroundPath(dark))
    val shape = RoundedCornerShape(spec.cardRadius)
    Box(
        Modifier
            .fillMaxWidth()
            .height(184.dp)
            .clip(shape)
            .then(
                if (backdrop == null) {
                    Modifier.background(Brush.verticalGradient(listOf(colors.cardTop, colors.cardBottom)))
                } else {
                    Modifier
                }
            )
            .border(1.dp, colors.cardBorder, shape)
    ) {
        if (backdrop != null) {
            Image(
                bitmap = backdrop,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            // 压一层主题底色，保证任何背景图上文字都能读清
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                colors.background.copy(alpha = 0.10f),
                                colors.background.copy(alpha = 0.78f)
                            )
                        )
                    )
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = ViewAppInfo.getAppTitle(),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = runStateText(activity),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                    modifier = Modifier
                        .background(colors.cardTop.copy(alpha = 0.85f), RoundedCornerShape(percent = 50))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HeaderMetric("今日收取", statistics?.dataOf(TimeType.DAY, DataType.COLLECTED) ?: 0, colors.green, colors)
                HeaderMetric("今日帮收", statistics?.dataOf(TimeType.DAY, DataType.HELPED) ?: 0, colors.orange, colors)
                HeaderMetric("今日浇水", statistics?.dataOf(TimeType.DAY, DataType.WATERINGCOUNT) ?: 0, colors.blue, colors)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${ViewAppInfo.getAppVersion()} (${BuildConfig.VERSION_CODE})",
                    style = MiuixTheme.textStyles.body2,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                // 经典首页的「🔔 有新版」只在首页出现，套用主题后也必须保留，
                // 否则主题用户完全看不到更新入口（设置页没有别的地方能触发检查更新弹窗）。
                if (hasUpdateState.value) {
                    Text(
                        text = "🔔 有新版",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        modifier = Modifier
                            .background(colors.cardTop.copy(alpha = 0.85f), RoundedCornerShape(percent = 50))
                            .clickable { AppUpdateManager.openDialog(context) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

/** 激活状态：从完整标题里取出括号内的词，取不到就按检测中显示 */
private fun runStateText(activity: MiuixMainActivity): String {
    val text = activity.runTypeText
    val state = text.substringAfter("【", "").substringBefore("】", "")
    return state.ifEmpty { "检测中" }
}

@Composable
private fun HeaderMetric(label: String, value: Int, tint: Color, colors: HomeThemeColors) {
    Column {
        Text(text = label, fontSize = 11.sp, color = colors.textSecondary)
        Text(
            text = value.toString(),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = tint
        )
    }
}

/** 统计概览：收/帮/浇 × 今日/本月/今年，与经典首页的统计表同口径 */
@Composable
private fun ThemeStatsCard(spec: HomeThemeSpec, colors: HomeThemeColors, statistics: Statistics?) {
    ThemeCard(spec, colors) {
        Text(
            text = "数据统计",
            style = MiuixTheme.textStyles.headline1,
            color = colors.textPrimary,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f))
            listOf("今日", "本月", "今年").forEach { header ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(text = header, style = MiuixTheme.textStyles.body2, color = colors.accent)
                }
            }
        }
        val rows = listOf(
            "收" to DataType.COLLECTED,
            "帮" to DataType.HELPED,
            "浇" to DataType.WATERED
        )
        rows.forEach { (label, type) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    Text(text = label, style = MiuixTheme.textStyles.headline1, color = colors.textPrimary)
                }
                listOf(TimeType.DAY, TimeType.MONTH, TimeType.YEAR).forEach { time ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = (statistics?.dataOf(time, type) ?: 0).toString(),
                            style = MiuixTheme.textStyles.body2,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }
        if (statistics == null) {
            Text(
                text = "暂无统计数据，进入首页或切回首页后会刷新",
                style = MiuixTheme.textStyles.body2,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/** 账号卡：每个账号一行，显示今日收/帮/浇，账号多时按条数截断并提示总数 */
@Composable
private fun ThemeAccountsCard(spec: HomeThemeSpec, colors: HomeThemeColors, accounts: List<StatisticsPage>) {
    ThemeCard(spec, colors) {
        Text(
            text = "账号统计",
            style = MiuixTheme.textStyles.headline1,
            color = colors.textPrimary,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        if (accounts.isEmpty()) {
            Text(
                text = "暂无账号数据",
                style = MiuixTheme.textStyles.body2,
                color = colors.textSecondary
            )
            return@ThemeCard
        }
        // 首页只铺最近 6 个账号，再多会挤掉后面的快捷入口
        accounts.take(6).forEach { page ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = page.label,
                    style = MiuixTheme.textStyles.headline1,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "收 ${page.statistics.dataOf(TimeType.DAY, DataType.COLLECTED)}" +
                            " · 帮 ${page.statistics.dataOf(TimeType.DAY, DataType.HELPED)}" +
                            " · 浇 ${page.statistics.dataOf(TimeType.DAY, DataType.WATERED)}",
                    style = MiuixTheme.textStyles.body2,
                    color = colors.textSecondary
                )
            }
        }
        if (accounts.size > 6) {
            Text(
                text = "另有 ${accounts.size - 6} 个账号，进入今日概览查看",
                style = MiuixTheme.textStyles.body2,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

private data class ThemeShortcut(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val onClick: () -> Unit
)

/** 快捷入口：1 列是列表行，2/3 列是平铺小块，列数由主题决定 */
@Composable
private fun ThemeShortcuts(spec: HomeThemeSpec, colors: HomeThemeColors, onSelectTab: (Int) -> Unit) {
    val context = LocalContext.current
    val items = remember(colors, onSelectTab) {
        listOf(
            ThemeShortcut("今日概览", "模块执行明细", Icons.Filled.Info, colors.green) {
                context.startActivity(Intent(context, MiuixTodayActivity::class.java))
            },
            ThemeShortcut("运行日志", "最近运行记录", Icons.Filled.Description, colors.blue) { onSelectTab(1) },
            ThemeShortcut("配置", "账号与任务设置", Icons.Filled.Tune, colors.purple) { onSelectTab(2) },
            ThemeShortcut("设置", "通知、备份与外观", Icons.Filled.Settings, colors.orange) { onSelectTab(3) },
            ThemeShortcut("账号切换", "切号顺序与勾选", Icons.Filled.SwapHoriz, colors.green) {
                context.startActivity(Intent(context, MiuixAccountSwitchActivity::class.java))
            },
            ThemeShortcut("云端备份", "备份与还原", Icons.Filled.Cloud, colors.blue) {
                context.startActivity(Intent(context, MiuixCloudBackupActivity::class.java))
            }
        )
    }
    ThemeCard(spec, colors) {
        Text(
            text = "快捷入口",
            style = MiuixTheme.textStyles.headline1,
            color = colors.textPrimary,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        val columns = spec.shortcutColumns.coerceIn(1, 3)
        if (columns == 1) {
            items.forEach { item -> ShortcutRow(item, colors, spec.smallRadius) }
        } else {
            items.chunked(columns).forEach { rowItems ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { item ->
                        ShortcutTile(item, colors, spec.smallRadius, Modifier.weight(1f))
                    }
                    // 末行不满时补空位，避免最后一块被拉伸成整行宽
                    repeat(columns - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutRow(item: ThemeShortcut, colors: HomeThemeColors, radius: Dp) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radius))
            .clickable { item.onClick() }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShortcutIcon(item, radius)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(text = item.title, style = MiuixTheme.textStyles.headline1, color = colors.textPrimary)
            Text(text = item.subtitle, style = MiuixTheme.textStyles.body2, color = colors.textSecondary)
        }
        Text(text = "›", fontSize = 18.sp, color = colors.textSecondary)
    }
}

@Composable
private fun ShortcutTile(item: ThemeShortcut, colors: HomeThemeColors, radius: Dp, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(radius))
            .background(colors.cardTop.copy(alpha = 0.55f))
            .clickable { item.onClick() }
            .padding(10.dp)
    ) {
        ShortcutIcon(item, radius)
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ShortcutIcon(item: ThemeShortcut, radius: Dp) {
    Box(
        Modifier
            .size(32.dp)
            .background(item.tint.copy(alpha = 0.16f), RoundedCornerShape(radius / 2)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = item.tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

/** 统一的卡片底：先铺液态玻璃（关闭时是纯色），再叠主题色渐变，材质与配色各管一层 */
@Composable
private fun ThemeCard(
    spec: HomeThemeSpec,
    colors: HomeThemeColors,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(spec.cardRadius)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            // 主题卡片的颜色带透明度（0xF2/0xE6 一类），叠在玻璃底上才能透出背景，
            // 否则「材质由液态玻璃控制」只是句空话，开不开玻璃主题卡片都长一样
            .background(liquidGlassCardBrush(), shape)
            .background(Brush.verticalGradient(listOf(colors.cardTop, colors.cardBottom)), shape)
            .border(1.dp, colors.cardBorder, shape)
            .padding(16.dp)
    ) {
        content()
    }
}

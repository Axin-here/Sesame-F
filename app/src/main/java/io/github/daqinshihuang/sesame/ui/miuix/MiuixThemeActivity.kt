package io.github.daqinshihuang.sesame.ui.miuix

import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.daqinshihuang.sesame.ui.theme.BINDING_GLASS_LEVEL
import io.github.daqinshihuang.sesame.ui.theme.BINDING_MONET
import io.github.daqinshihuang.sesame.ui.theme.BuiltInClassicTheme
import io.github.daqinshihuang.sesame.ui.theme.PreparedThemeImport
import io.github.daqinshihuang.sesame.ui.theme.THEME_FONT_PERCENT_MAX
import io.github.daqinshihuang.sesame.ui.theme.THEME_FONT_PERCENT_MIN
import io.github.daqinshihuang.sesame.ui.theme.ThemePackage
import io.github.daqinshihuang.sesame.ui.theme.ThemePrefs
import io.github.daqinshihuang.sesame.ui.theme.ThemeSettingDefinition
import io.github.daqinshihuang.sesame.ui.theme.ThemeSettingType
import io.github.daqinshihuang.sesame.ui.theme.ThemeStore
import io.github.daqinshihuang.sesame.ui.theme.ThemeBackgroundImage
import io.github.daqinshihuang.sesame.util.ToastUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * 设置 → 外观 → 主题：管理全局主题包（经典内置 + 导入主题），并提供当前主题自己的设置项。
 *
 * - 主题包可改全局背景、所有界面的 Miuix 配色、玻璃卡片圆角/底色、字号比例；
 * - 主题可声明自己的设置项（悬浮底栏/动态取色/液态玻璃/折射强度），按主题独立保存；
 * - 全局字体百分比属于每个主题自己的设置，作用于首页、日志、配置、设置项等所有界面。
 */
class MiuixThemeActivity : MiuixBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setAppContent { ThemeScreen(this) }
    }
}

@Composable
fun ThemeScreen(activity: MiuixThemeActivity) {
    val context = activity
    val scope = rememberCoroutineScope()
    LaunchedEffect(context) { ThemePrefs.ensureLoaded(context) }

    val activeId = ThemePrefs.themeId
    val activeTheme = ThemePrefs.activeTheme
    val installedThemes = ThemePrefs.installedThemes
    val fontPercent = ThemePrefs.fontPercent
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.35f

    var busy by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<PreparedThemeImport?>(null) }
    var pendingDelete by remember { mutableStateOf<ThemePackage?>(null) }
    var exportPackage by remember { mutableStateOf<ThemePackage?>(null) }
    var showFontDialog by remember { mutableStateOf(false) }
    var fontSlider by remember { mutableFloatStateOf(fontPercent.toFloat()) }
    var fontText by remember { mutableStateOf(fontPercent.toString()) }
    var choiceDialog by remember { mutableStateOf<ThemeSettingDefinition?>(null) }

    fun select(prefId: String) {
        if (ThemePrefs.themeId == prefId) return
        ThemePrefs.setThemeId(context, prefId)
        ToastUtil.show(context, "已切换为「${ThemePrefs.activeTheme.name}」")
    }

    fun commitPrepared(prepared: PreparedThemeImport) {
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ThemeStore.commitImport(context, prepared) }
            }
            busy = false
            result.onSuccess { pkg ->
                ThemePrefs.refreshInstalled(context)
                ThemePrefs.setThemeId(context, pkg.prefId)
                ToastUtil.show(context, "已导入并应用「${pkg.name}」")
            }.onFailure { t ->
                ToastUtil.show(context, t.message ?: "导入失败")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ThemeStore.prepareImport(context, uri) }
            }
            busy = false
            result.onSuccess { prepared ->
                if (prepared.replacesExisting) {
                    pendingImport = prepared
                } else {
                    commitPrepared(prepared)
                }
            }.onFailure { t ->
                ToastUtil.show(context, t.message ?: "导入失败")
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val pkg = exportPackage
        exportPackage = null
        if (uri == null || pkg == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ThemeStore.exportTheme(context, pkg, uri) }
            }
            busy = false
            ToastUtil.show(
                context,
                if (result.isSuccess) "已导出主题包" else (result.exceptionOrNull()?.message ?: "导出失败")
            )
        }
    }

    fun startExport(pkg: ThemePackage) {
        if (busy) return
        exportPackage = pkg
        try {
            exportLauncher.launch(ThemeStore.suggestedExportFileName(pkg))
        } catch (t: Throwable) {
            exportPackage = null
            ToastUtil.show(context, "无法打开文件选择器")
        }
    }

    fun deleteTheme(pkg: ThemePackage) {
        if (busy) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ThemeStore.deleteInstalled(context, pkg.id) }
            }
            busy = false
            result.onSuccess { deleted ->
                ThemePrefs.refreshInstalled(context)
                ToastUtil.show(
                    context,
                    if (deleted) "已删除「${pkg.name}」" else "主题不存在或已删除"
                )
            }.onFailure { t ->
                ToastUtil.show(context, t.message ?: "删除失败")
            }
        }
    }

    fun openFontDialog() {
        fontText = ThemePrefs.fontPercent.toString()
        fontSlider = ThemePrefs.fontPercent.toFloat()
        showFontDialog = true
    }

    Scaffold(
        topBar = { LogTopBar(title = "主题", onBack = { activity.finish() }) },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 28.dp)
        ) {
            SmallTitle(text = "内置主题")
            ThemeOptionCard(
                title = BuiltInClassicTheme.name,
                subtitle = "内置 · ${BuiltInClassicTheme.version}",
                description = BuiltInClassicTheme.description,
                selected = activeId == BuiltInClassicTheme.prefId,
                onClick = { select(BuiltInClassicTheme.prefId) }
            ) {
                ThemePreviewBox(theme = BuiltInClassicTheme, dark = dark)
            }

            Spacer(Modifier.height(16.dp))
            SmallTitle(text = "导入主题")
            if (installedThemes.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .padding(16.dp)
                ) {
                    Text(
                        text = "还没有导入的主题包。点下方「导入主题包」，选择 .sftheme 文件即可添加。",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 13.sp
                    )
                }
            } else {
                installedThemes.forEachIndexed { index, pkg ->
                    if (index > 0) Spacer(Modifier.height(10.dp))
                    ThemeOptionCard(
                        title = pkg.name,
                        subtitle = listOf(pkg.author, "v${pkg.version}").filter { it.isNotBlank() }.joinToString(" · "),
                        description = pkg.description,
                        selected = activeId == pkg.prefId,
                        onClick = { select(pkg.prefId) },
                        actions = {
                            TextButton(text = "导出", onClick = { startExport(pkg) })
                            TextButton(text = "删除", onClick = { if (!busy) pendingDelete = pkg })
                        }
                    ) {
                        ThemePreviewBox(theme = pkg, dark = dark)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            SmallTitle(text = "主题设置")
            CardColumn {
                ArrowPreference(
                    title = "全局字体大小",
                    summary = "${fontPercent}%（作用于首页、日志、设置等全部界面）",
                    onClick = { openFontDialog() }
                )
                val definitions = activeTheme.effectiveSettings()
                definitions.forEach { def ->
                    when (def.type) {
                        ThemeSettingType.BOOLEAN -> {
                            val checked = ThemePrefs.settingValue(def.key) == "true"
                            val summary = if (def.binding == BINDING_MONET && !LiquidGlass.monetSupported) {
                                "当前系统低于 Android 12，不支持动态取色"
                            } else {
                                def.summary
                            }
                            BooleanSwitch(
                                title = def.title,
                                checked = checked,
                                summary = summary.ifBlank { null }
                            ) { checkedValue ->
                                ThemePrefs.setSetting(context, def.key, checkedValue.toString())
                            }
                        }
                        ThemeSettingType.CHOICE -> {
                            val current = ThemePrefs.settingValue(def.key)
                            val option = def.options.firstOrNull { it.value == current } ?: def.options.firstOrNull()
                            val baseSummary = if (option != null) {
                                listOf(option.label, option.summary).filter { it.isNotBlank() }.joinToString("：")
                            } else {
                                def.summary
                            }
                            val summary = if (def.binding == BINDING_GLASS_LEVEL) {
                                val level = LiquidGlass.level
                                when {
                                    level == GlassLevel.ENHANCED && LiquidGlass.effectiveLevel != level ->
                                        "当前设备不支持背景模糊，已按「标准」渲染"
                                    else -> baseSummary
                                }
                            } else {
                                baseSummary
                            }
                            ArrowPreference(
                                title = def.title,
                                summary = summary.ifBlank { def.summary },
                                onClick = { choiceDialog = def }
                            )
                        }
                    }
                }
            }
            if (activeTheme.isClassic) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "提示：导入的主题可以在自己的 theme.json 里声明专属设置项，选中该主题后会在这里显示，并按主题分别保存取值。",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            Spacer(Modifier.height(16.dp))
            SmallTitle(text = "主题包")
            CardColumn {
                ArrowPreference(
                    title = if (busy) "正在处理…" else "导入主题包",
                    summary = "选择 .sftheme（zip）文件；同 id 主题会先确认再覆盖",
                    onClick = { if (!busy) importLauncher.launch(arrayOf("*/*")) }
                )
                ArrowPreference(
                    title = "导出经典主题模板",
                    summary = "导出含默认设置项的 .sftheme 模板，方便开发者修改",
                    onClick = { startExport(BuiltInClassicTheme) }
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "主题包可统一调整所有界面的配色、全局背景图、玻璃卡片圆角与底色、状态栏图标明暗和全局字号比例，并可声明自己的设置项；只提供数据，不执行代码。主题文件保存在应用私有目录，不占 APK 体积。",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }

    if (showFontDialog) {
        DialogBox(onDismiss = { showFontDialog = false }) {
            Text(
                text = "全局字体大小",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MiuixTheme.colorScheme.onBackground
            )
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                SliderPreference(
                    title = "缩放比例",
                    summary = "作用于首页、日志、配置与设置项等全部界面",
                    value = fontSlider,
                    valueRange = THEME_FONT_PERCENT_MIN.toFloat()..THEME_FONT_PERCENT_MAX.toFloat(),
                    valueText = "${fontSlider.roundToInt()}%",
                    onClick = {},
                    onValueChange = { value ->
                        val rounded = value.roundToInt().toFloat()
                        fontSlider = rounded
                        fontText = rounded.toInt().toString()
                    },
                    onValueChangeFinished = {}
                )
                Spacer(Modifier.height(10.dp))
                top.yukonga.miuix.kmp.basic.TextField(
                    value = fontText,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() }.take(3)
                        fontText = filtered
                        filtered.toIntOrNull()?.let { parsed ->
                            fontSlider = parsed
                                .coerceIn(THEME_FONT_PERCENT_MIN, THEME_FONT_PERCENT_MAX)
                                .toFloat()
                        }
                    },
                    label = "手动输入百分比（${THEME_FONT_PERCENT_MIN}–${THEME_FONT_PERCENT_MAX}）",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(text = "取消", onClick = { showFontDialog = false })
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        text = "确定",
                        onClick = {
                            val parsed = fontText.toIntOrNull() ?: fontSlider.roundToInt()
                            ThemePrefs.setFontPercent(
                                context,
                                parsed.coerceIn(THEME_FONT_PERCENT_MIN, THEME_FONT_PERCENT_MAX)
                            )
                            showFontDialog = false
                        }
                    )
                }
            }
        }
    }

    choiceDialog?.let { def ->
        val current = ThemePrefs.settingValue(def.key)
        DialogBox(onDismiss = { choiceDialog = null }) {
            Text(
                text = def.title,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MiuixTheme.colorScheme.onBackground
            )
            def.options.forEach { option ->
                RadioButtonPreference(
                    title = option.label,
                    summary = option.summary.ifBlank { null },
                    selected = current == option.value,
                    onClick = {
                        ThemePrefs.setSetting(context, def.key, option.value)
                        choiceDialog = null
                    }
                )
            }
        }
    }

    pendingImport?.let { prepared ->
        ConfirmDialog(
            title = "覆盖已有主题",
            text = "已存在 id 为「${prepared.theme.id}」的主题，继续导入会替换它（新主题：${prepared.theme.name}）。",
            onConfirm = {
                pendingImport = null
                commitPrepared(prepared)
            },
            onDismiss = {
                pendingImport = null
                ThemeStore.discardImport(prepared)
            }
        )
    }

    pendingDelete?.let { pkg ->
        ConfirmDialog(
            title = "删除主题",
            text = "确定删除「${pkg.name}」吗？删除后无法恢复；若正在使用该主题会自动回退到经典主题。",
            onConfirm = {
                pendingDelete = null
                deleteTheme(pkg)
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

/** 统一的弹窗卡片容器（与设置页其它弹窗风格一致） */
@Composable
private fun DialogBox(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        val dialogShape = RoundedCornerShape(16.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .background(MiuixTheme.colorScheme.surface, dialogShape)
                .border(1.dp, MiuixTheme.colorScheme.onSurface.copy(alpha = 0.12f), dialogShape)
                .padding(vertical = 8.dp)
        ) {
            Column(Modifier.fillMaxWidth()) { content() }
        }
    }
}

@Composable
private fun ThemeOptionCard(
    title: String,
    subtitle: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    actions: (@Composable () -> Unit)? = null,
    preview: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val borderColor = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MiuixTheme.colorScheme.surface, shape)
            .border(if (selected) 2.dp else 1.dp, borderColor, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .width(94.dp)
                    .height(132.dp)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                preview()
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (selected) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "当前使用",
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (description.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = description,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (actions != null) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) { actions() }
                }
            }
        }
    }
}

/** 主题缩略预览：背景图/底色 + 主题配色的小卡片与标题 */
@Composable
private fun ThemePreviewBox(theme: ThemePackage, dark: Boolean) {
    val base = MiuixTheme.colorScheme
    val overrides = theme.colors(dark)
    fun c(key: String, fallback: Color): Color = overrides[key] ?: fallback
    val bgPath = theme.backgroundFile(dark)?.absolutePath
    val overlay = if (dark) theme.style.overlayDark else theme.style.overlayLight
    val background = c("background", base.background)
    val onBackground = c("onBackground", base.onBackground)
    val surface = c("surfaceContainer", c("surface", base.surface))
    val outline = c("outline", base.outline)
    val primary = c("primary", base.primary)
    val secondary = c("secondary", base.secondary)
    val tertiary = c("primaryVariant", base.primaryVariant)
    val corner = (theme.style.cardCornerDp / 2f).coerceIn(4f, 16f)

    Box(Modifier.fillMaxSize()) {
        if (bgPath != null) {
            ThemeBackgroundImage(
                filePath = bgPath,
                modifier = Modifier.fillMaxSize(),
                maxDimension = 384,
                fallbackColor = background
            )
        } else {
            Box(Modifier.fillMaxSize().background(background))
        }
        if (overlay != null && overlay.alpha > 0f) {
            Box(Modifier.fillMaxSize().background(overlay))
        }
        Column(Modifier.fillMaxSize().padding(7.dp)) {
            BasicText(
                text = "芝麻粒-F",
                style = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Bold, color = onBackground),
                maxLines = 1
            )
            Spacer(Modifier.height(5.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(corner.dp))
                    .background(surface)
                    .border(0.5.dp, outline.copy(alpha = 0.35f), RoundedCornerShape(corner.dp))
                    .padding(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(RoundedCornerShape(2.dp)).background(primary))
                    Box(Modifier.height(3.dp).weight(1f).clip(RoundedCornerShape(2.dp)).background(onBackground.copy(alpha = 0.55f)))
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(3.dp)).background(primary.copy(alpha = 0.22f)))
                    Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(3.dp)).background(secondary.copy(alpha = 0.22f)))
                    Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(3.dp)).background(tertiary.copy(alpha = 0.22f)))
                }
            }
            Spacer(Modifier.height(5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(20.dp)
                        .clip(RoundedCornerShape(corner.coerceAtMost(8f).dp))
                        .background(primary.copy(alpha = 0.16f))
                )
                Box(
                    Modifier
                        .weight(1f)
                        .height(20.dp)
                        .clip(RoundedCornerShape(corner.coerceAtMost(8f).dp))
                        .background(surface)
                        .border(0.5.dp, outline.copy(alpha = 0.3f), RoundedCornerShape(corner.coerceAtMost(8f).dp))
                )
            }
        }
    }
}

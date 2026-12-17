package io.github.daqinshihuang.sesame.ui.theme

import androidx.compose.ui.graphics.Color
import java.io.File

/** 内置经典主题：不覆盖任何配色/背景，保持上游 MIUIX 默认外观 */
const val THEME_ID_CLASSIC = "classic"
/** 导入主题在偏好里的前缀："imported:<id>" */
const val THEME_ID_PREFIX_IMPORTED = "imported:"
/** 当前主题包 schema 版本 */
const val THEME_SCHEMA = 1

/** 全局字体缩放百分比范围与默认值（覆盖所有界面，允许较小手机与大屏平板各自调节） */
const val THEME_FONT_PERCENT_MIN = 40
const val THEME_FONT_PERCENT_MAX = 300
const val THEME_FONT_PERCENT_DEFAULT = 100

/** 状态栏/导航栏图标明暗策略（作用于全部界面） */
enum class StatusBarIconMode(val jsonName: String) {
    /** 浅色（白色）图标，适合深色背景 */
    LIGHT("light"),
    /** 深色图标，适合浅色背景 */
    DARK("dark"),
    /** 深色模式用浅色图标；浅色模式按全局背景顶部亮度自动判断（无背景时按浅色背景用深色图标） */
    AUTO("auto");

    companion object {
        fun fromJson(value: String): StatusBarIconMode? =
            entries.firstOrNull { it.jsonName.equals(value.trim(), ignoreCase = true) }
    }
}

/**
 * 主题包可覆盖的全局 UI 风格参数。
 * 未提供的字段保持现有默认值（圆角 24dp、玻璃底色用内置值、无蒙层）。
 */
data class ThemeStyle(
    /** 玻璃卡片圆角（dp），0–40 */
    val cardCornerDp: Float = 24f,
    /** 玻璃卡片底色（浅色/深色覆盖，可选） */
    val glassSurfaceLight: Color? = null,
    val glassSurfaceDark: Color? = null,
    /** 铺在全局背景图上的蒙层（浅色/深色，可选） */
    val overlayLight: Color? = null,
    val overlayDark: Color? = null,
    val statusBarIcons: StatusBarIconMode = StatusBarIconMode.AUTO
)

// ---------- 主题自定义设置项（按主题独立保存取值） ----------

const val BINDING_FLOATING_NAV = "floatingNav"
const val BINDING_MONET = "monet"
const val BINDING_GLASS_LEVEL = "glassLevel"
const val BINDING_GLASS_REFRACTION = "glassRefraction"

val SUPPORTED_SETTING_BINDINGS = listOf(
    BINDING_FLOATING_NAV,
    BINDING_MONET,
    BINDING_GLASS_LEVEL,
    BINDING_GLASS_REFRACTION
)

enum class ThemeSettingType(val jsonName: String) {
    BOOLEAN("boolean"),
    CHOICE("choice")
}

data class ThemeSettingOption(
    val value: String,
    val label: String,
    val summary: String = ""
)

/**
 * 主题包声明的一个设置项；[binding] 绑定到应用现有的外观能力。
 * 取值为字符串：布尔为 "true"/"false"，选择项为对应 option.value。
 */
data class ThemeSettingDefinition(
    val key: String,
    val binding: String,
    val type: ThemeSettingType,
    val title: String,
    val summary: String = "",
    val options: List<ThemeSettingOption> = emptyList(),
    val defaultValue: String
)

/** 没有在主题包里显式声明 settings 时使用的默认设置项（与上游外观设置对应） */
val defaultThemeSettings: List<ThemeSettingDefinition> = listOf(
    ThemeSettingDefinition(
        key = "floatingNav",
        binding = BINDING_FLOATING_NAV,
        type = ThemeSettingType.BOOLEAN,
        title = "悬浮底栏",
        summary = "在主界面使用悬浮底栏；Android 13 以下效果不完整",
        defaultValue = "true"
    ),
    ThemeSettingDefinition(
        key = "monet",
        binding = BINDING_MONET,
        type = ThemeSettingType.BOOLEAN,
        title = "动态取色",
        summary = "跟随系统壁纸颜色 (Android 12+)",
        defaultValue = "true"
    ),
    ThemeSettingDefinition(
        key = "glassLevel",
        binding = BINDING_GLASS_LEVEL,
        type = ThemeSettingType.CHOICE,
        title = "液态玻璃",
        summary = "卡片与底栏的玻璃材质档位",
        options = listOf(
            ThemeSettingOption("off", "关闭", "卡片与底栏使用不透明纯色"),
            ThemeSettingOption("standard", "标准", "真实背景磨砂（Android 13+），低版本半透明渐变"),
            ThemeSettingOption("enhanced", "增强", "标准效果 + 边缘折射与光照（Android 13+）")
        ),
        defaultValue = "enhanced"
    ),
    ThemeSettingDefinition(
        key = "glassRefraction",
        binding = BINDING_GLASS_REFRACTION,
        type = ThemeSettingType.CHOICE,
        title = "玻璃强度",
        summary = "仅液态玻璃增强档生效；边缘折射强度，越大弯曲越明显",
        options = listOf(
            ThemeSettingOption("weak", "弱", "16dp"),
            ThemeSettingOption("medium", "中", "24dp"),
            ThemeSettingOption("strong", "强", "32dp")
        ),
        defaultValue = "medium"
    )
)

/**
 * 一个可导入的主题包。只包含数据（背景图、颜色覆盖、风格参数与设置项定义），不执行任何代码。
 */
data class ThemePackage(
    val schema: Int = THEME_SCHEMA,
    val id: String,
    val name: String,
    val author: String = "",
    val version: String = "1.0",
    val description: String = "",
    val minAppVersion: String? = null,
    /** 全局背景图（所有界面共用同一张底图）；可选 */
    val backgroundLight: String? = null,
    val backgroundDark: String? = null,
    val preview: String? = null,
    /** 浅色/深色下覆盖的 Miuix 颜色字段（key 见 THEME_COLOR_KEYS） */
    val colorsLight: Map<String, Color> = emptyMap(),
    val colorsDark: Map<String, Color> = emptyMap(),
    val style: ThemeStyle = ThemeStyle(),
    /** null 表示沿用默认设置项；空列表表示只保留全局字体大小 */
    val settings: List<ThemeSettingDefinition>? = null,
    /** 主题推荐的全局字体百分比（40–300，默认 100） */
    val defaultFontPercent: Int = THEME_FONT_PERCENT_DEFAULT,
    val builtIn: Boolean = false,
    val dirPath: String? = null
) {
    /** 写进 SharedPreferences 的主题标识；经典主题为 "classic"，导入主题为 "imported:<id>" */
    val prefId: String
        get() = if (builtIn) id else THEME_ID_PREFIX_IMPORTED + id

    val isClassic: Boolean
        get() = builtIn && id == THEME_ID_CLASSIC

    fun colors(dark: Boolean): Map<String, Color> = if (dark) colorsDark else colorsLight

    fun effectiveSettings(): List<ThemeSettingDefinition> = settings ?: defaultThemeSettings

    fun resolveFile(name: String?): File? {
        val dir = dirPath ?: return null
        val fileName = name?.takeIf { it.isNotBlank() } ?: return null
        return File(dir, fileName)
    }

    fun backgroundLightFile(): File? = resolveFile(backgroundLight)?.takeIf { it.isFile }

    fun backgroundDarkFile(): File? = resolveFile(backgroundDark)?.takeIf { it.isFile }

    fun previewFile(): File? = resolveFile(preview)?.takeIf { it.isFile }

    /** 实际用于浅色/深色模式的全局背景图；深色缺省回落到浅色图 */
    fun backgroundFile(dark: Boolean): File? {
        val light = backgroundLightFile()
        if (!dark) return light
        return backgroundDarkFile() ?: light
    }
}

/** 内置经典主题：无背景/无颜色覆盖，带默认设置项 */
val BuiltInClassicTheme = ThemePackage(
    id = THEME_ID_CLASSIC,
    name = "经典",
    author = "Sesame-F",
    version = "1.0",
    description = "MIUIX 默认外观",
    builtIn = true
)

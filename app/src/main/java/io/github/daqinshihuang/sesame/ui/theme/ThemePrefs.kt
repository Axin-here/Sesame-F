package io.github.daqinshihuang.sesame.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.daqinshihuang.sesame.ui.miuix.GlassLevel
import io.github.daqinshihuang.sesame.ui.miuix.GlassRefraction
import io.github.daqinshihuang.sesame.ui.miuix.LiquidGlass

/**
 * 全局主题偏好与按主题独立保存的设置项。
 *
 * - 当前主题 id 与各主题的字体百分比/设置项取值存于 SharedPreferences；
 * - 主题包声明的设置项（悬浮底栏/动态取色/液态玻璃/折射强度）取值为每个主题各自一份，
 *   切换主题时自动加载该主题的设置并生效；
 * - 首次升级时把旧版全局外壳偏好快照到经典主题，保证老用户原有设置不变。
 */
object ThemePrefs {
    private const val PREFS_NAME = "sesame_theme_state"
    private const val KEY_ACTIVE_ID = "active_theme_id"
    private const val KEY_CLASSIC_MIGRATED = "classic_settings_migrated"
    private const val KEY_FONT_PREFIX = "font:"
    private const val KEY_SETTING_PREFIX = "setting:"

    private var loaded = false

    var themeId by mutableStateOf(THEME_ID_CLASSIC)
        private set

    var installedThemes by mutableStateOf<List<ThemePackage>>(emptyList())
        private set

    var activeTheme by mutableStateOf(BuiltInClassicTheme)
        private set

    /** 当前主题生效的全局字体百分比（40–300） */
    var fontPercent by mutableStateOf(THEME_FONT_PERCENT_DEFAULT)
        private set

    /** 当前主题声明的设置项当前取值：key -> 字符串值 */
    var settingValues by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    val fontScale: Float
        get() = fontPercent / 100f

    val isThemed: Boolean
        get() = !activeTheme.isClassic

    fun ensureLoaded(context: Context) {
        val app = context.applicationContext
        val sp = prefs(app)
        if (!loaded) {
            LiquidGlass.ensureLoaded(app)
            themeId = sp.getString(KEY_ACTIVE_ID, THEME_ID_CLASSIC)?.takeIf { it.isNotBlank() } ?: THEME_ID_CLASSIC
            migrateClassicSettingsIfNeeded(sp)
            loaded = true
        }
        refreshInstalledInternal(app)
        val resolved = resolve(themeId)
        if (resolved.prefId != themeId) {
            themeId = resolved.prefId
            sp.edit().putString(KEY_ACTIVE_ID, themeId).apply()
        }
        applyActive(app, resolved)
    }

    /** 导入/删除主题后刷新已安装列表，并在当前主题失效时回退经典主题 */
    fun refreshInstalled(context: Context) {
        val app = context.applicationContext
        refreshInstalledInternal(app)
        val resolved = resolve(themeId)
        if (resolved.prefId != themeId) {
            themeId = resolved.prefId
            prefs(app).edit().putString(KEY_ACTIVE_ID, themeId).apply()
        }
        applyActive(app, resolved)
    }

    fun setThemeId(context: Context, prefId: String) {
        val app = context.applicationContext
        refreshInstalledInternal(app)
        val resolved = resolve(prefId)
        themeId = resolved.prefId
        prefs(app).edit().putString(KEY_ACTIVE_ID, themeId).apply()
        applyActive(app, resolved)
    }

    fun setSetting(context: Context, key: String, value: String) {
        val app = context.applicationContext
        val def = activeTheme.effectiveSettings().firstOrNull { it.key == key } ?: return
        val normalized = normalizeValue(def, value)
        settingValues = settingValues + (key to normalized)
        prefs(app).edit().putString(settingKey(activeTheme.prefId, key), normalized).apply()
        applyBindingsToApp(app)
    }

    fun setFontPercent(context: Context, percent: Int) {
        val app = context.applicationContext
        val clamped = percent.coerceIn(THEME_FONT_PERCENT_MIN, THEME_FONT_PERCENT_MAX)
        fontPercent = clamped
        prefs(app).edit().putInt(fontKey(activeTheme.prefId), clamped).apply()
    }

    fun settingValue(key: String): String {
        settingValues[key]?.let { return it }
        val def = activeTheme.effectiveSettings().firstOrNull { it.key == key } ?: return ""
        return def.defaultValue
    }

    private fun applyActive(context: Context, pkg: ThemePackage) {
        activeTheme = pkg
        val sp = prefs(context)
        val defs = pkg.effectiveSettings()
        val values = LinkedHashMap<String, String>()
        for (def in defs) {
            val stored = sp.getString(settingKey(pkg.prefId, def.key), null)
            values[def.key] = normalizeValue(def, stored ?: def.defaultValue)
        }
        settingValues = values
        val storedFont = sp.getInt(fontKey(pkg.prefId), pkg.defaultFontPercent)
        fontPercent = storedFont.coerceIn(THEME_FONT_PERCENT_MIN, THEME_FONT_PERCENT_MAX)
        applyBindingsToApp(context)
    }

    private fun applyBindingsToApp(context: Context) {
        val sp = prefs(context)
        val declared = activeTheme.effectiveSettings().associateBy { it.binding }
        fun bindingValue(binding: String): String? {
            val def = declared[binding]
            if (def != null) return normalizeValue(def, settingValues[def.key] ?: def.defaultValue)
            // 当前主题未声明该设置项时，回退到经典主题保存的值（或内置默认）
            val classicDef = defaultThemeSettings.firstOrNull { it.binding == binding } ?: return null
            val stored = sp.getString(settingKey(THEME_ID_CLASSIC, classicDef.key), null)
            return normalizeValue(classicDef, stored ?: classicDef.defaultValue)
        }
        LiquidGlass.applyThemeValues(
            nav = bindingValue(BINDING_FLOATING_NAV)?.toBooleanStrictOrNull(),
            monet = bindingValue(BINDING_MONET)?.toBooleanStrictOrNull(),
            glassLevel = bindingValue(BINDING_GLASS_LEVEL)?.let { glassLevelFromValue(it) },
            glassRefraction = bindingValue(BINDING_GLASS_REFRACTION)?.let { glassRefractionFromValue(it) }
        )
    }

    private fun migrateClassicSettingsIfNeeded(sp: SharedPreferences) {
        if (sp.getBoolean(KEY_CLASSIC_MIGRATED, false)) return
        val editor = sp.edit()
        for (def in defaultThemeSettings) {
            val value = when (def.binding) {
                BINDING_FLOATING_NAV -> LiquidGlass.floatingNavEnabled.toString()
                BINDING_MONET -> LiquidGlass.monetEnabled.toString()
                BINDING_GLASS_LEVEL -> glassLevelValue(LiquidGlass.level)
                BINDING_GLASS_REFRACTION -> glassRefractionValue(LiquidGlass.refraction)
                else -> def.defaultValue
            }
            editor.putString(settingKey(THEME_ID_CLASSIC, def.key), value)
        }
        editor.putBoolean(KEY_CLASSIC_MIGRATED, true).apply()
    }

    private fun refreshInstalledInternal(context: Context) {
        val list = try {
            ThemeStore.listInstalled(context)
        } catch (t: Throwable) {
            emptyList()
        }
        if (list != installedThemes) installedThemes = list
    }

    private fun resolve(prefId: String): ThemePackage {
        if (prefId.startsWith(THEME_ID_PREFIX_IMPORTED)) {
            val id = prefId.removePrefix(THEME_ID_PREFIX_IMPORTED)
            installedThemes.firstOrNull { it.id == id }?.let { return it }
        }
        return BuiltInClassicTheme
    }

    private fun normalizeValue(def: ThemeSettingDefinition, raw: String): String = when (def.type) {
        ThemeSettingType.BOOLEAN -> when (raw.trim().lowercase()) {
            "true" -> "true"
            "false" -> "false"
            else -> def.defaultValue
        }
        ThemeSettingType.CHOICE -> if (def.options.any { it.value == raw }) raw else def.defaultValue
    }

    private fun glassLevelValue(level: GlassLevel): String = when (level) {
        GlassLevel.OFF -> "off"
        GlassLevel.STANDARD -> "standard"
        GlassLevel.ENHANCED -> "enhanced"
    }

    private fun glassLevelFromValue(value: String): GlassLevel? = when (value) {
        "off" -> GlassLevel.OFF
        "standard" -> GlassLevel.STANDARD
        "enhanced" -> GlassLevel.ENHANCED
        else -> null
    }

    private fun glassRefractionValue(refraction: GlassRefraction): String = when (refraction) {
        GlassRefraction.WEAK -> "weak"
        GlassRefraction.MEDIUM -> "medium"
        GlassRefraction.STRONG -> "strong"
    }

    private fun glassRefractionFromValue(value: String): GlassRefraction? = when (value) {
        "weak" -> GlassRefraction.WEAK
        "medium" -> GlassRefraction.MEDIUM
        "strong" -> GlassRefraction.STRONG
        else -> null
    }

    private fun settingKey(prefId: String, key: String): String = "$KEY_SETTING_PREFIX$prefId|$key"

    private fun fontKey(prefId: String): String = "$KEY_FONT_PREFIX$prefId"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

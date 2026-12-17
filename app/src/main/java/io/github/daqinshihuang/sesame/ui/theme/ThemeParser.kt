package io.github.daqinshihuang.sesame.ui.theme

import androidx.compose.ui.graphics.Color
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import java.util.Locale

/** 主题包解析/校验失败时抛出，message 直接展示给用户 */
class ThemeImportException(message: String) : Exception(message)

/**
 * 主题包 theme.json 的解析、校验与导出序列化。
 * 纯数据逻辑，不触碰 Android 文件系统，便于 JVM 单元测试。
 */
object ThemeParser {
    private const val MAX_JSON_CHARS = 128 * 1024
    private const val MAX_ID_LENGTH = 40
    private const val MAX_NAME_LENGTH = 60
    private const val MAX_AUTHOR_LENGTH = 60
    private const val MAX_VERSION_LENGTH = 24
    private const val MAX_DESCRIPTION_LENGTH = 200
    private const val MAX_SETTINGS = 12

    private val ID_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*$")
    private val SETTING_KEY_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]*$")
    private val ASSET_NAME_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*\\.(png|jpe?g|webp)$", RegexOption.IGNORE_CASE)
    private val COLOR_KEYS = THEME_COLOR_KEYS.toSet()
    private val BINDING_TYPES = mapOf(
        BINDING_FLOATING_NAV to ThemeSettingType.BOOLEAN,
        BINDING_MONET to ThemeSettingType.BOOLEAN,
        BINDING_GLASS_LEVEL to ThemeSettingType.CHOICE,
        BINDING_GLASS_REFRACTION to ThemeSettingType.CHOICE
    )
    private val BINDING_VALUES = mapOf(
        BINDING_GLASS_LEVEL to setOf("off", "standard", "enhanced"),
        BINDING_GLASS_REFRACTION to setOf("weak", "medium", "strong")
    )
    private val BINDING_DEFAULT = mapOf(
        BINDING_FLOATING_NAV to "true",
        BINDING_MONET to "true",
        BINDING_GLASS_LEVEL to "enhanced",
        BINDING_GLASS_REFRACTION to "medium"
    )

    private val mapper = ObjectMapper()

    fun isSafeAssetName(name: String?): Boolean =
        name != null && name.length <= 80 && ASSET_NAME_REGEX.matches(name)

    fun parse(
        jsonText: String,
        currentAppVersion: String = ""
    ): ThemePackage {
        if (jsonText.isBlank()) throw ThemeImportException("theme.json 为空")
        if (jsonText.length > MAX_JSON_CHARS) throw ThemeImportException("theme.json 过大（上限 128KB）")
        val root = try {
            mapper.readTree(jsonText.removePrefix("\uFEFF"))
        } catch (t: Throwable) {
            throw ThemeImportException("theme.json 不是合法 JSON：${t.message ?: "解析失败"}")
        }
        if (root == null || !root.isObject) throw ThemeImportException("theme.json 顶层必须是对象")

        val schemaNode = root.get("schema") ?: throw ThemeImportException("theme.json 缺少 schema")
        if (!schemaNode.isIntegralNumber) throw ThemeImportException("schema 必须是整数")
        val schema = schemaNode.asInt()
        if (schema < 1) throw ThemeImportException("schema 必须大于 0")
        if (schema > THEME_SCHEMA) {
            throw ThemeImportException("主题包版本过高（schema=$schema），请升级应用后再导入")
        }

        val id = requireText(root, "id", "id", MAX_ID_LENGTH)
        if (!ID_REGEX.matches(id)) {
            throw ThemeImportException("id 只能包含字母、数字、点、下划线和短横线，且需以字母或数字开头")
        }
        if (id.equals(THEME_ID_CLASSIC, ignoreCase = true)) {
            throw ThemeImportException("id「$id」是内置保留名，请换一个")
        }

        val name = requireText(root, "name", "name", MAX_NAME_LENGTH)
        val author = optionalText(root, "author", "author", MAX_AUTHOR_LENGTH).takeIf { it.isNotBlank() } ?: "未知作者"
        val version = optionalText(root, "version", "version", MAX_VERSION_LENGTH).takeIf { it.isNotBlank() } ?: "1.0"
        val description = optionalText(root, "description", "description", MAX_DESCRIPTION_LENGTH)
        val minAppVersion = optionalText(root, "minAppVersion", "minAppVersion", MAX_VERSION_LENGTH)
            .takeIf { it.isNotBlank() }
        if (minAppVersion != null && currentAppVersion.isNotBlank() &&
            compareAppVersions(currentAppVersion, minAppVersion) < 0
        ) {
            throw ThemeImportException("主题需要应用版本 $minAppVersion 及以上（当前 $currentAppVersion）")
        }

        val backgroundNode = root.get("background")
        if (backgroundNode != null && !backgroundNode.isNull && !backgroundNode.isObject) {
            throw ThemeImportException("background 必须是对象")
        }
        val backgroundLight = optionalAssetName(backgroundNode, "light", "background.light")
        val backgroundDark = optionalAssetName(backgroundNode, "dark", "background.dark")
        val preview = optionalAssetName(root, "preview", "preview")

        val colorsNode = root.get("colors")
        if (colorsNode != null && !colorsNode.isNull && !colorsNode.isObject) {
            throw ThemeImportException("colors 必须是对象")
        }
        val colorsLight = parseColors(colorsNode?.get("light"), "colors.light")
        val colorsDark = parseColors(colorsNode?.get("dark"), "colors.dark")

        val style = parseStyle(root.get("style"))
        val settings = parseSettings(root.get("settings"))

        val fontNode = root.get("fontPercent")
        val fontPercent = if (fontNode == null || fontNode.isNull) {
            THEME_FONT_PERCENT_DEFAULT
        } else {
            if (!fontNode.isIntegralNumber) throw ThemeImportException("fontPercent 必须是整数（百分比）")
            val percent = fontNode.asInt()
            if (percent < THEME_FONT_PERCENT_MIN || percent > THEME_FONT_PERCENT_MAX) {
                throw ThemeImportException("fontPercent 需在 ${THEME_FONT_PERCENT_MIN}–${THEME_FONT_PERCENT_MAX} 之间")
            }
            percent
        }

        return ThemePackage(
            schema = schema,
            id = id,
            name = name,
            author = author,
            version = version,
            description = description,
            minAppVersion = minAppVersion,
            backgroundLight = backgroundLight,
            backgroundDark = backgroundDark,
            preview = preview,
            colorsLight = colorsLight,
            colorsDark = colorsDark,
            style = style,
            settings = settings,
            defaultFontPercent = fontPercent,
            builtIn = false
        )
    }

    /** 把主题包序列化为可再导入的完整 theme.json（导出导入主题/经典模板用） */
    fun toJson(pkg: ThemePackage): String {
        val root: ObjectNode = mapper.createObjectNode()
        root.put("schema", THEME_SCHEMA)
        root.put("id", pkg.id)
        root.put("name", pkg.name)
        root.put("author", pkg.author)
        root.put("version", pkg.version)
        if (pkg.description.isNotBlank()) root.put("description", pkg.description)
        pkg.minAppVersion?.takeIf { it.isNotBlank() }?.let { root.put("minAppVersion", it) }
        if (pkg.backgroundLight != null || pkg.backgroundDark != null) {
            val bg = root.putObject("background")
            pkg.backgroundLight?.let { bg.put("light", it) }
            pkg.backgroundDark?.let { bg.put("dark", it) }
        }
        pkg.preview?.let { root.put("preview", it) }
        root.put("fontPercent", pkg.defaultFontPercent)
        val style = root.putObject("style")
        style.put("cardCornerDp", pkg.style.cardCornerDp)
        pkg.style.glassSurfaceLight?.let { style.put("glassSurfaceLight", colorToHex(it)) }
        pkg.style.glassSurfaceDark?.let { style.put("glassSurfaceDark", colorToHex(it)) }
        pkg.style.overlayLight?.let { style.put("overlayLight", colorToHex(it)) }
        pkg.style.overlayDark?.let { style.put("overlayDark", colorToHex(it)) }
        style.put("statusBarIcons", pkg.style.statusBarIcons.jsonName)
        val colors = root.putObject("colors")
        colors.set<JsonNode>("light", colorsToNode(pkg.colorsLight))
        colors.set<JsonNode>("dark", colorsToNode(pkg.colorsDark))
        pkg.settings?.let { defs ->
            val array = root.putArray("settings")
            for (def in defs) {
                val node = array.addObject()
                node.put("key", def.key)
                node.put("binding", def.binding)
                node.put("type", def.type.jsonName)
                node.put("title", def.title)
                if (def.summary.isNotBlank()) node.put("summary", def.summary)
                if (def.options.isNotEmpty()) {
                    val opts = node.putArray("options")
                    for (opt in def.options) {
                        val o = opts.addObject()
                        o.put("value", opt.value)
                        o.put("label", opt.label)
                        if (opt.summary.isNotBlank()) o.put("summary", opt.summary)
                    }
                }
                node.put("default", def.defaultValue)
            }
        }
        return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(root)
    }

    private fun colorsToNode(colors: Map<String, Color>): ObjectNode {
        val node = mapper.createObjectNode()
        for (key in THEME_COLOR_KEYS) {
            val color = colors[key] ?: continue
            node.put(key, colorToHex(color))
        }
        return node
    }

    private fun parseColors(node: JsonNode?, prefix: String): Map<String, Color> {
        if (node == null || node.isNull) return emptyMap()
        if (!node.isObject) throw ThemeImportException("$prefix 必须是对象")
        val result = LinkedHashMap<String, Color>()
        val fields = node.fields()
        while (fields.hasNext()) {
            val entry = fields.next()
            val key = entry.key
            if (key !in COLOR_KEYS) {
                throw ThemeImportException("未知颜色字段：$prefix.$key（允许：${THEME_COLOR_KEYS.joinToString(", ")}）")
            }
            val value = entry.value
            if (value == null || !value.isTextual) {
                throw ThemeImportException("$prefix.$key 必须是颜色字符串")
            }
            result[key] = parseThemeColor(value.asText(), "$prefix.$key")
        }
        return result
    }

    private fun parseStyle(node: JsonNode?): ThemeStyle {
        val base = ThemeStyle()
        if (node == null || node.isNull) return base
        if (!node.isObject) throw ThemeImportException("style 必须是对象")
        fun colorField(key: String): Color? {
            val value = node.get(key) ?: return null
            if (value.isNull) return null
            if (!value.isTextual) throw ThemeImportException("style.$key 必须是颜色字符串")
            return parseThemeColor(value.asText(), "style.$key")
        }
        val corner = node.get("cardCornerDp")?.takeIf { !it.isNull }?.let { value ->
            if (!value.isNumber) throw ThemeImportException("style.cardCornerDp 必须是数字")
            value.asDouble().toFloat().coerceIn(0f, 40f)
        } ?: base.cardCornerDp
        val statusIcons = node.get("statusBarIcons")?.takeIf { !it.isNull }?.let { value ->
            if (!value.isTextual) throw ThemeImportException("style.statusBarIcons 必须是字符串")
            StatusBarIconMode.fromJson(value.asText())
                ?: throw ThemeImportException("style.statusBarIcons 只能是 light / dark / auto")
        } ?: base.statusBarIcons
        return ThemeStyle(
            cardCornerDp = corner,
            glassSurfaceLight = colorField("glassSurfaceLight"),
            glassSurfaceDark = colorField("glassSurfaceDark"),
            overlayLight = colorField("overlayLight"),
            overlayDark = colorField("overlayDark"),
            statusBarIcons = statusIcons
        )
    }

    private fun parseSettings(node: JsonNode?): List<ThemeSettingDefinition>? {
        if (node == null || node.isNull) return null
        if (!node.isArray) throw ThemeImportException("settings 必须是数组")
        if (node.size() > MAX_SETTINGS) throw ThemeImportException("settings 最多 $MAX_SETTINGS 项")
        val result = ArrayList<ThemeSettingDefinition>()
        val keys = HashSet<String>()
        for (item in node) {
            if (!item.isObject) throw ThemeImportException("settings 每一项必须是对象")
            val key = requireText(item, "key", "settings[].key", 32)
            if (!SETTING_KEY_REGEX.matches(key)) {
                throw ThemeImportException("设置项 key「$key」只能包含字母、数字、下划线，且以字母开头")
            }
            if (!keys.add(key)) throw ThemeImportException("设置项 key 重复：$key")
            val binding = requireText(item, "binding", "settings[].binding", 32)
            val expectedType = BINDING_TYPES[binding]
                ?: throw ThemeImportException("设置项 $key 的 binding 不支持：$binding（支持：${SUPPORTED_SETTING_BINDINGS.joinToString(", ")}）")
            val typeText = requireText(item, "type", "settings[].type", 16)
            val type = ThemeSettingType.entries.firstOrNull { it.jsonName == typeText }
                ?: throw ThemeImportException("设置项 $key 的 type 只能是 boolean / choice")
            if (type != expectedType) {
                throw ThemeImportException("设置项 $key 的绑定 $binding 需要 type=${expectedType.jsonName}")
            }
            val title = requireText(item, "title", "settings[].title", 30)
            val summary = optionalText(item, "summary", "settings[].summary", 120)

            if (type == ThemeSettingType.BOOLEAN) {
                val opts = item.get("options")
                if (opts != null && !opts.isNull && (!opts.isArray || opts.size() > 0)) {
                    throw ThemeImportException("设置项 $key 是 boolean，不能声明 options")
                }
                val defaultNode = item.get("default")
                val defaultValue = when {
                    defaultNode == null || defaultNode.isNull -> BINDING_DEFAULT[binding] ?: "true"
                    defaultNode.isBoolean -> defaultNode.asBoolean().toString()
                    defaultNode.isTextual && defaultNode.asText().trim().lowercase(Locale.ROOT) in setOf("true", "false") ->
                        defaultNode.asText().trim().lowercase(Locale.ROOT)
                    else -> throw ThemeImportException("设置项 $key 的 default 必须是 true / false")
                }
                result.add(
                    ThemeSettingDefinition(
                        key = key,
                        binding = binding,
                        type = type,
                        title = title,
                        summary = summary,
                        defaultValue = defaultValue
                    )
                )
            } else {
                val optsNode = item.get("options") ?: throw ThemeImportException("设置项 $key 需要 options")
                if (!optsNode.isArray || optsNode.size() == 0) throw ThemeImportException("设置项 $key 的 options 必须是非空数组")
                if (optsNode.size() > 6) throw ThemeImportException("设置项 $key 的 options 最多 6 项")
                val allowedValues = BINDING_VALUES[binding]
                val options = ArrayList<ThemeSettingOption>()
                val values = HashSet<String>()
                for (optNode in optsNode) {
                    if (!optNode.isObject) throw ThemeImportException("设置项 $key 的 options 每项必须是对象")
                    val value = requireText(optNode, "value", "settings[].options[].value", 24)
                    if (allowedValues != null && value !in allowedValues) {
                        throw ThemeImportException("设置项 $key 的选项值 $value 不合法（允许：${allowedValues.joinToString(", ")}）")
                    }
                    if (!values.add(value)) throw ThemeImportException("设置项 $key 的选项值重复：$value")
                    val label = requireText(optNode, "label", "settings[].options[].label", 20)
                    val optSummary = optionalText(optNode, "summary", "settings[].options[].summary", 60)
                    options.add(ThemeSettingOption(value, label, optSummary))
                }
                val defaultNode = item.get("default")
                val defaultValue = if (defaultNode == null || defaultNode.isNull) {
                    options.first().value
                } else {
                    if (!defaultNode.isTextual) throw ThemeImportException("设置项 $key 的 default 必须是字符串")
                    val v = defaultNode.asText().trim()
                    if (v !in values) throw ThemeImportException("设置项 $key 的 default 必须是 options 中的值")
                    v
                }
                result.add(
                    ThemeSettingDefinition(
                        key = key,
                        binding = binding,
                        type = type,
                        title = title,
                        summary = summary,
                        options = options,
                        defaultValue = defaultValue
                    )
                )
            }
        }
        return result
    }

    private fun requireText(parent: JsonNode, key: String, field: String, maxLength: Int): String {
        val node = parent.get(key) ?: throw ThemeImportException("theme.json 缺少 $field")
        if (!node.isTextual) throw ThemeImportException("$field 必须是字符串")
        val text = node.asText().trim()
        if (text.isEmpty()) throw ThemeImportException("$field 不能为空")
        if (text.length > maxLength) throw ThemeImportException("$field 过长（上限 $maxLength 字）")
        return text
    }

    private fun optionalText(parent: JsonNode, key: String, field: String, maxLength: Int): String {
        val node = parent.get(key) ?: return ""
        if (node.isNull) return ""
        if (!node.isTextual) throw ThemeImportException("$field 必须是字符串")
        val text = node.asText().trim()
        if (text.length > maxLength) throw ThemeImportException("$field 过长（上限 $maxLength 字）")
        return text
    }

    private fun optionalAssetName(parent: JsonNode?, key: String, field: String): String? {
        val node = parent?.get(key) ?: return null
        if (node.isNull) return null
        if (!node.isTextual) throw ThemeImportException("$field 必须是文件名")
        val name = node.asText().trim()
        if (name.isEmpty()) return null
        if (!isSafeAssetName(name)) {
            throw ThemeImportException("$field 必须是 png/jpg/jpeg/webp 文件名，不能包含路径或特殊字符")
        }
        return name
    }

    /** 解析 #RRGGBB / #AARRGGBB 颜色 */
    fun parseThemeColor(value: String, field: String): Color {
        val raw = value.trim()
        if (!raw.startsWith("#")) throw ThemeImportException("$field 颜色需以 # 开头")
        val hex = raw.substring(1)
        val argb: Long = when (hex.length) {
            6 -> ("FF$hex").toLongOrNull(16)
            8 -> hex.toLongOrNull(16)
            else -> null
        } ?: throw ThemeImportException("$field 颜色格式应为 #RRGGBB 或 #AARRGGBB")
        return Color(argb.toInt())
    }

    private fun colorToHex(color: Color): String {
        fun channel(v: Float): Int = (v * 255f + 0.5f).toInt().coerceIn(0, 255)
        return String.format(
            Locale.ROOT, "#%02X%02X%02X%02X",
            channel(color.alpha), channel(color.red), channel(color.green), channel(color.blue)
        )
    }

    /** 比较版本号（忽略 -beta 等后缀，只比较数字段） */
    fun compareAppVersions(a: String, b: String): Int {
        fun parts(s: String): List<Int> = s.trim()
            .removePrefix("v").removePrefix("V")
            .substringBefore('-')
            .split('.')
            .map { it.toIntOrNull() ?: 0 }
        val pa = parts(a)
        val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }
}

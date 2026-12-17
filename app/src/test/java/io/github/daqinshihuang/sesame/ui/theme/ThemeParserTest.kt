package io.github.daqinshihuang.sesame.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ThemeParserTest {

    @Test
    fun minimalThemeUsesClassicDefaults() {
        val pkg = ThemeParser.parse("""{"schema":1,"id":"minimal","name":"极简"}""", "3.6.0")
        assertEquals("minimal", pkg.id)
        assertEquals("极简", pkg.name)
        assertEquals("未知作者", pkg.author)
        assertEquals("1.0", pkg.version)
        assertNull(pkg.backgroundLight)
        assertNull(pkg.backgroundDark)
        assertNull(pkg.preview)
        assertNull(pkg.settings)
        assertEquals(THEME_FONT_PERCENT_DEFAULT, pkg.defaultFontPercent)
        assertTrue(pkg.colorsLight.isEmpty())
        assertTrue(pkg.colorsDark.isEmpty())
        assertEquals(ThemeStyle(), pkg.style)
        assertEquals("imported:minimal", pkg.prefId)
        assertEquals(false, pkg.builtIn)
        assertEquals(StatusBarIconMode.AUTO, pkg.style.statusBarIcons)
    }

    @Test
    fun fullThemeParsesColorsStyleSettingsAndFont() {
        val json = """
            {
              "schema": 1,
              "id": "sakura-pink",
              "name": "樱花粉",
              "author": "someone",
              "version": "1.2.0",
              "description": "浅粉全局主题",
              "minAppVersion": "3.5.0",
              "background": { "light": "bg_light.webp", "dark": "bg_dark.png" },
              "preview": "preview.jpg",
              "fontPercent": 165,
              "style": {
                "cardCornerDp": 18,
                "glassSurfaceLight": "#CCFFE8F2",
                "glassSurfaceDark": "#CC2A1730",
                "overlayLight": "#26FFFFFF",
                "overlayDark": "#66000000",
                "statusBarIcons": "light"
              },
              "colors": {
                "light": {
                  "primary": "#FFD94F85",
                  "background": "#00FFFFFF",
                  "surface": "#B3FFF5F9",
                  "onSurfaceVariantSummary": "#FF744A66"
                },
                "dark": {
                  "primary": "#FFFF9EC4",
                  "surface": "#B326142B"
                }
              },
              "settings": [
                {
                  "key": "monet",
                  "binding": "monet",
                  "type": "boolean",
                  "title": "动态取色",
                  "summary": "跟随壁纸取色会冲淡主题配色",
                  "default": false
                },
                {
                  "key": "glassLevel",
                  "binding": "glassLevel",
                  "type": "choice",
                  "title": "液态玻璃",
                  "options": [
                    { "value": "off", "label": "关闭", "summary": "不透明" },
                    { "value": "standard", "label": "标准" }
                  ],
                  "default": "standard"
                }
              ]
            }
        """.trimIndent()
        val pkg = ThemeParser.parse(json, "3.6.0")
        assertEquals("sakura-pink", pkg.id)
        assertEquals("樱花粉", pkg.name)
        assertEquals("someone", pkg.author)
        assertEquals("1.2.0", pkg.version)
        assertEquals("浅粉全局主题", pkg.description)
        assertEquals("3.5.0", pkg.minAppVersion)
        assertEquals("bg_light.webp", pkg.backgroundLight)
        assertEquals("bg_dark.png", pkg.backgroundDark)
        assertEquals("preview.jpg", pkg.preview)
        assertEquals(165, pkg.defaultFontPercent)
        assertEquals(18f, pkg.style.cardCornerDp, 0.01f)
        assertEquals(Color(0xCCFFE8F2), pkg.style.glassSurfaceLight)
        assertEquals(Color(0xCC2A1730), pkg.style.glassSurfaceDark)
        assertEquals(Color(0x26FFFFFF), pkg.style.overlayLight)
        assertEquals(Color(0x66000000), pkg.style.overlayDark)
        assertEquals(StatusBarIconMode.LIGHT, pkg.style.statusBarIcons)
        assertEquals(Color(0xFFD94F85), pkg.colorsLight["primary"])
        assertEquals(Color(0x00FFFFFF), pkg.colorsLight["background"])
        assertEquals(Color(0xFF744A66), pkg.colorsLight["onSurfaceVariantSummary"])
        assertEquals(Color(0xFFFF9EC4), pkg.colorsDark["primary"])
        assertEquals(Color(0xB326142B), pkg.colorsDark["surface"])
        assertNull(pkg.colorsLight["secondary"])

        val settings = pkg.settings
        assertNotNull(settings)
        assertEquals(2, settings!!.size)
        assertEquals(ThemeSettingType.BOOLEAN, settings[0].type)
        assertEquals("false", settings[0].defaultValue)
        assertEquals(ThemeSettingType.CHOICE, settings[1].type)
        assertEquals("glassLevel", settings[1].binding)
        assertEquals(2, settings[1].options.size)
        assertEquals("standard", settings[1].defaultValue)
        assertEquals("关闭", settings[1].options[0].label)
        assertEquals("不透明", settings[1].options[0].summary)
    }

    @Test
    fun emptySettingsArrayIsPreserved() {
        val pkg = ThemeParser.parse("""{"schema":1,"id":"a","name":"A","settings":[]}""", "3.6.0")
        assertNotNull(pkg.settings)
        assertTrue(pkg.settings!!.isEmpty())
        assertTrue(pkg.effectiveSettings().isEmpty())
        assertEquals(4, BuiltInClassicTheme.effectiveSettings().size)
    }

    @Test
    fun exportedPackageRoundTrips() {
        val pkg = ThemePackage(
            id = "classic-template-copy",
            name = "模板",
            author = "dev",
            version = "2.0",
            description = "测试导出",
            backgroundLight = "bg.jpg",
            colorsLight = mapOf("primary" to Color(0xFF112233), "surface" to Color(0x88FFFFFF)),
            colorsDark = mapOf("primary" to Color(0xFFAABBCC)),
            style = ThemeStyle(
                cardCornerDp = 12f,
                glassSurfaceLight = Color(0xCCFFFFFF),
                overlayDark = Color(0x55000000),
                statusBarIcons = StatusBarIconMode.DARK
            ),
            settings = listOf(
                ThemeSettingDefinition(
                    key = "glass",
                    binding = BINDING_GLASS_LEVEL,
                    type = ThemeSettingType.CHOICE,
                    title = "玻璃",
                    options = listOf(
                        ThemeSettingOption("off", "关"),
                        ThemeSettingOption("standard", "标准")
                    ),
                    defaultValue = "standard"
                )
            ),
            defaultFontPercent = 140
        )
        val json = ThemeParser.toJson(pkg)
        val again = ThemeParser.parse(json, "3.6.0")
        assertEquals(pkg.id, again.id)
        assertEquals(pkg.name, again.name)
        assertEquals(pkg.backgroundLight, again.backgroundLight)
        assertEquals(pkg.colorsLight, again.colorsLight)
        assertEquals(pkg.colorsDark, again.colorsDark)
        assertEquals(pkg.style, again.style)
        assertEquals(pkg.settings, again.settings)
        assertEquals(pkg.defaultFontPercent, again.defaultFontPercent)
    }

    @Test
    fun rejectsUnsupportedSchemaAndShape() {
        assertImportError("""{"schema":2,"id":"a","name":"A"}""", "版本过高")
        assertImportError("""{"id":"a","name":"A"}""", "缺少 schema")
        assertImportError("""{"schema":1,"id":"a"}""", "缺少 name")
        assertImportError("""[1,2]""", "顶层必须是对象")
        assertImportError("""{not json""", "不是合法 JSON")
    }

    @Test
    fun rejectsReservedOrInvalidId() {
        assertImportError("""{"schema":1,"id":"classic","name":"A"}""", "内置保留名")
        assertImportError("""{"schema":1,"id":"../evil","name":"A"}""", "id 只能包含")
        assertImportError("""{"schema":1,"id":"a/b","name":"A"}""", "id 只能包含")
    }

    @Test
    fun rejectsInvalidColors() {
        assertImportError(
            """{"schema":1,"id":"a","name":"A","colors":{"light":{"green":"#FF0000"}}}""",
            "未知颜色字段"
        )
        assertImportError(
            """{"schema":1,"id":"a","name":"A","colors":{"light":{"primary":"red"}}}""",
            "颜色需以 # 开头"
        )
        assertImportError(
            """{"schema":1,"id":"a","name":"A","colors":{"light":{"primary":"#12345"}}}""",
            "颜色格式"
        )
        assertImportError(
            """{"schema":1,"id":"a","name":"A","colors":{"dark":{"surface":123}}}""",
            "必须是颜色字符串"
        )
        assertImportError(
            """{"schema":1,"id":"a","name":"A","style":{"glassSurfaceLight":123}}""",
            "style.glassSurfaceLight 必须是颜色字符串"
        )
    }

    @Test
    fun rejectsInvalidAssets() {
        assertImportError(
            """{"schema":1,"id":"a","name":"A","background":{"light":"../evil.png"}}""",
            "文件名"
        )
        assertImportError(
            """{"schema":1,"id":"a","name":"A","background":{"light":"bg.exe"}}""",
            "文件名"
        )
        assertImportError(
            """{"schema":1,"id":"a","name":"A","preview":"sub/preview.png"}""",
            "文件名"
        )
    }

    @Test
    fun rejectsInvalidFontPercent() {
        assertImportError("""{"schema":1,"id":"a","name":"A","fontPercent":39}""", "40–300")
        assertImportError("""{"schema":1,"id":"a","name":"A","fontPercent":301}""", "40–300")
        assertImportError("""{"schema":1,"id":"a","name":"A","fontPercent":"110"}""", "必须是整数")
    }

    @Test
    fun acceptsWideFontRange() {
        assertEquals(40, ThemeParser.parse("""{"schema":1,"id":"a","name":"A","fontPercent":40}""", "3.6.0").defaultFontPercent)
        assertEquals(300, ThemeParser.parse("""{"schema":1,"id":"a","name":"A","fontPercent":300}""", "3.6.0").defaultFontPercent)
    }

    @Test
    fun rejectsInvalidSettings() {
        assertImportError(
            """{"schema":1,"id":"a","name":"A","settings":[{"key":"x","binding":"nope","type":"boolean","title":"X"}]}""",
            "binding 不支持"
        )
        assertImportError(
            """{"schema":1,"id":"a","name":"A","settings":[{"key":"x","binding":"monet","type":"choice","title":"X","options":[{"value":"a","label":"A"}]}]}""",
            "需要 type=boolean"
        )
        assertImportError(
            """{"schema":1,"id":"a","name":"A","settings":[{"key":"x","binding":"glassLevel","type":"choice","title":"X","options":[{"value":"bad","label":"坏"}]}]}""",
            "选项值 bad 不合法"
        )
        assertImportError(
            """{"schema":1,"id":"a","name":"A","settings":[{"key":"x","binding":"glassLevel","type":"choice","title":"X","options":[{"value":"off","label":"关"}],"default":"enhanced"}]}""",
            "default 必须是 options 中的值"
        )
        assertImportError(
            """{"schema":1,"id":"a","name":"A","settings":[{"key":"x","binding":"monet","type":"boolean","title":"X"},{"key":"x","binding":"floatingNav","type":"boolean","title":"Y"}]}""",
            "key 重复"
        )
        assertImportError(
            """{"schema":1,"id":"a","name":"A","settings":[{"key":"1bad","binding":"monet","type":"boolean","title":"X"}]}""",
            "只能包含字母"
        )
    }

    @Test
    fun rejectsNewerMinAppVersion() {
        assertImportError(
            """{"schema":1,"id":"a","name":"A","minAppVersion":"9.0.0"}""",
            "需要应用版本 9.0.0"
        )
    }

    @Test
    fun comparesVersions() {
        assertTrue(ThemeParser.compareAppVersions("3.6.0", "3.5.9") > 0)
        assertEquals(0, ThemeParser.compareAppVersions("v3.6.0", "3.6"))
        assertTrue(ThemeParser.compareAppVersions("3.6.0", "3.6.1") < 0)
    }

    private fun assertImportError(json: String, expectedPart: String) {
        try {
            ThemeParser.parse(json, "3.6.0")
            fail("应抛出 ThemeImportException：$json")
        } catch (e: ThemeImportException) {
            assertTrue(
                "错误信息「${e.message}」应包含「$expectedPart」",
                e.message?.contains(expectedPart) == true
            )
        }
    }
}

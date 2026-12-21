package io.github.daqinshihuang.sesame.ui.homeTheme

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.daqinshihuang.sesame.data.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 首页区块：主题只决定这些块的先后顺序，不引入第二套布局代码。
 *
 * <p>芝麻粒-X 的八套首页用的就是这四块（插画头、统计概览、账号卡、快捷入口），
 * 差异只有顺序与快捷列数；把顺序做成数据，就不必为每套主题重写一遍首页。
 */
enum class HomeBlock {
    HEADER,
    STATS,
    ACCOUNTS,
    SHORTCUTS
}

/** 一套主题的一套配色；浅色/深色各一份，数值直接取自 .sftheme 的 tokens，不自行调配 */
data class HomeThemeColors(
    val background: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val green: Color,
    val orange: Color,
    val blue: Color,
    val purple: Color
)

/**
 * 内置首页主题。
 *
 * @param blocks           区块顺序
 * @param shortcutColumns  快捷入口列数（1/2/3），对应八套主题里的三种稠密度
 * @param backgroundLight  浅色背景资源（assets 相对路径），为空时只用渐变色
 * @param backgroundDark   深色背景资源
 */
data class HomeThemeSpec(
    val id: String,
    val name: String,
    val author: String,
    val blocks: List<HomeBlock>,
    val shortcutColumns: Int,
    val cardRadius: Dp,
    val smallRadius: Dp,
    val backgroundLight: String?,
    val backgroundDark: String?,
    val light: HomeThemeColors,
    val dark: HomeThemeColors
) {
    fun colors(darkMode: Boolean): HomeThemeColors = if (darkMode) dark else light
    fun backgroundPath(darkMode: Boolean): String? = if (darkMode) backgroundDark else backgroundLight
}

/** 内置主题清单：素材随包分发，因此不使用动态解析，也没有外部代码执行面 */
object HomeThemeCatalog {

    /** 默认值：不算一套主题，直接用现有的经典首页 */
    const val DEFAULT_ID = "classic"

    fun color(hex: String): Color = Color(android.graphics.Color.parseColor(hex))

    /** 芝麻树：Sesame-F 自有示例主题，浅蓝天空 + 树影背景 */
    private val sesameTree = HomeThemeSpec(
        id = "sesame-tree",
        name = "芝麻树",
        author = "Sesame-F",
        blocks = listOf(HomeBlock.HEADER, HomeBlock.STATS, HomeBlock.ACCOUNTS, HomeBlock.SHORTCUTS),
        shortcutColumns = 3,
        cardRadius = 22.dp,
        smallRadius = 18.dp,
        backgroundLight = "homeTheme/sesame-tree.webp",
        backgroundDark = "homeTheme/sesame-tree.webp",
        light = HomeThemeColors(
            background = color("#FFEAF6FF"),
            cardTop = color("#E6FFFFFF"),
            cardBottom = color("#BFDDF1FF"),
            cardBorder = color("#E6FFFFFF"),
            textPrimary = color("#FF1B4B68"),
            textSecondary = color("#FF3A6A86"),
            accent = color("#FF2EBD80"),
            green = color("#FF2F9E5B"),
            orange = color("#FFED7B3B"),
            blue = color("#FF2D8FD0"),
            purple = color("#FF7B61D9")
        ),
        dark = HomeThemeColors(
            background = color("#FF0D1B2A"),
            cardTop = color("#D9163853"),
            cardBottom = color("#C20A2236"),
            cardBorder = color("#33FFFFFF"),
            textPrimary = color("#FFF1F8FF"),
            textSecondary = color("#FFD3E4F2"),
            accent = color("#FF2EBD80"),
            green = color("#FF8CE8B0"),
            orange = color("#FFFFB38A"),
            blue = color("#FF8DD0FF"),
            purple = color("#FFC4B2FF")
        )
    )

    /** 樱花粉：Sesame-F 自有示例主题，樱花瓣背景 */
    private val sakuraPink = HomeThemeSpec(
        id = "sakura-pink",
        name = "樱花粉",
        author = "Sesame-F",
        blocks = listOf(HomeBlock.HEADER, HomeBlock.STATS, HomeBlock.ACCOUNTS, HomeBlock.SHORTCUTS),
        shortcutColumns = 3,
        cardRadius = 20.dp,
        smallRadius = 16.dp,
        backgroundLight = "homeTheme/sakura-light.jpg",
        backgroundDark = "homeTheme/sakura-dark.jpg",
        light = HomeThemeColors(
            background = color("#FFFFEFF5"),
            cardTop = color("#F2FFFFFF"),
            cardBottom = color("#E6FFE4EE"),
            cardBorder = color("#CCFFFFFF"),
            textPrimary = color("#FF4A1F3D"),
            textSecondary = color("#FF744A66"),
            accent = color("#FFD94F85"),
            green = color("#FF3F9E7A"),
            orange = color("#FFED7B5B"),
            blue = color("#FF6B8FD9"),
            purple = color("#FF9B6BE0")
        ),
        dark = HomeThemeColors(
            background = color("#FF1A1020"),
            cardTop = color("#D92A1730"),
            cardBottom = color("#C21C0F24"),
            cardBorder = color("#33FF9EC4"),
            textPrimary = color("#FFF5E8FF"),
            textSecondary = color("#FFE2CBE0"),
            accent = color("#FFFF9EC4"),
            green = color("#FF8CE8B0"),
            orange = color("#FFFFB38A"),
            blue = color("#FF8DD0FF"),
            purple = color("#FFFF9EC4")
        )
    )

    /** 雾紫行囊：芝麻粒-X，快捷入口两列且排在最前 */
    private val lilac = HomeThemeSpec(
        id = "sx-lilac",
        name = "雾紫行囊",
        author = "芝麻粒-X",
        blocks = listOf(HomeBlock.HEADER, HomeBlock.SHORTCUTS, HomeBlock.STATS, HomeBlock.ACCOUNTS),
        shortcutColumns = 2,
        cardRadius = 22.dp,
        smallRadius = 18.dp,
        backgroundLight = "homeTheme/lilac-light.png",
        backgroundDark = "homeTheme/lilac-dark.png",
        light = HomeThemeColors(
            background = color("#FFF4F1FF"),
            cardTop = color("#FFFFFFFF"),
            cardBottom = color("#FFF4F1FF"),
            cardBorder = color("#E6FFFFFF"),
            textPrimary = color("#FF30254C"),
            textSecondary = color("#FF575361"),
            accent = color("#FF6742D5"),
            green = color("#FF2F9E5B"),
            orange = color("#FFED7B3B"),
            blue = color("#FF6742D5"),
            purple = color("#FF7B61D9")
        ),
        dark = HomeThemeColors(
            // 深色档必须留在紫色系：之前照抄了深海极光的藏青配色，
            // 连背景图都和 sea-dark 完全一样，两套主题在深色下看起来就是同一套。
            background = color("#FF141022"),
            cardTop = color("#FF241A38"),
            cardBottom = color("#FF1A1230"),
            cardBorder = color("#33FFFFFF"),
            textPrimary = color("#FFF3EDFF"),
            textSecondary = color("#FFCFC4E6"),
            accent = color("#FFB9A6FF"),
            green = color("#FF8CE8B0"),
            orange = color("#FFFFB38A"),
            blue = color("#FFA9B8FF"),
            purple = color("#FFC4B2FF")
        )
    )

    /** 深海极光：芝麻粒-X，快捷入口单列、账号卡在统计之前；浅色档是浅青海面，深色档是深海 */
    private val sea = HomeThemeSpec(
        id = "sx-sea",
        name = "深海极光",
        author = "芝麻粒-X",
        blocks = listOf(HomeBlock.HEADER, HomeBlock.ACCOUNTS, HomeBlock.SHORTCUTS, HomeBlock.STATS),
        shortcutColumns = 1,
        cardRadius = 22.dp,
        smallRadius = 18.dp,
        backgroundLight = "homeTheme/sea-light.png",
        backgroundDark = "homeTheme/sea-dark.png",
        light = HomeThemeColors(
            background = color("#FFEAF9FC"),
            cardTop = color("#F2FFFFFF"),
            cardBottom = color("#E6DDF3F8"),
            cardBorder = color("#CCFFFFFF"),
            textPrimary = color("#FF13404E"),
            textSecondary = color("#FF3D6A78"),
            accent = color("#FF0E9BB0"),
            green = color("#FF2F9E5B"),
            orange = color("#FFED7B3B"),
            blue = color("#FF1C8FB8"),
            purple = color("#FF6A79D9")
        ),
        dark = HomeThemeColors(
            background = color("#FF0D1827"),
            cardTop = color("#FF19293C"),
            cardBottom = color("#FF122238"),
            cardBorder = color("#33FFFFFF"),
            textPrimary = color("#FFEEF7FF"),
            textSecondary = color("#FFBDCBDB"),
            accent = color("#FF68EEDB"),
            green = color("#FF8CE8B0"),
            orange = color("#FFFFB38A"),
            blue = color("#FF68EEDB"),
            purple = color("#FFC4B2FF")
        )
    )

    val themes: List<HomeThemeSpec> = listOf(sesameTree, sakuraPink, lilac, sea)

    fun byId(id: String?): HomeThemeSpec? = themes.firstOrNull { it.id == id }
}

/** 当前选中的首页主题：和液态玻璃一样用独立 SharedPreferences，换主题不需要重启宿主 */
object HomeThemeStore {

    private const val PREFS = "sesame_home_theme"
    private const val KEY_ID = "home_theme_id"

    fun currentId(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ID, HomeThemeCatalog.DEFAULT_ID)
            ?: HomeThemeCatalog.DEFAULT_ID

    fun setCurrentId(context: Context, id: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ID, id).apply()
    }

    /** 未选择主题（经典首页）时返回 null */
    fun current(context: Context): HomeThemeSpec? = HomeThemeCatalog.byId(currentId(context))
}

/**
 * 首页主题的深浅档判定。
 *
 * <p>必须与 MiuixBaseActivity.isDarkTheme() 同源：应用里有独立的「跟随系统设置 / 深色模式」开关，
 * 如果这里直接看系统，用户手动关掉跟随系统并开启深色模式后，界面变深、首页主题却仍停在浅色档，
 * 首页会与其余页面颜色不一致。
 */
@Composable
fun isHomeThemeDark(): Boolean =
    if (AppConfig.INSTANCE.followSystem != false) {
        isSystemInDarkTheme()
    } else {
        AppConfig.INSTANCE.darkMode == true
    }

/** 背景图缓存：4 套主题最多 8 张，数量固定，不进 LruCache 也不会无限增长 */
private val backdropCache = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()

/** 解码宽度上限：主题头区最高 184dp，1080px 足够覆盖 3x 屏，再大只是白占内存 */
private const val BACKDROP_MAX_WIDTH = 1080

/**
 * 读取主题背景图（assets）。
 *
 * <p>随包素材最大 1440×3168（芝麻树），直接 decodeStream 会在组合线程上分配十几 MB 位图，
 * 首页首次进入必然掉帧甚至 OOM；改成 IO 线程 + 降采样，并按路径缓存一份供头区与预览复用。
 */
@Composable
fun rememberHomeThemeBackdrop(path: String?): ImageBitmap? {
    val context = LocalContext.current
    val state = produceState(initialValue = path?.let { backdropCache[it] }, path) {
        val target = path
        // 切换主题/深浅档时先清成新路径对应的缓存值，避免旧图停留一帧
        value = target?.let { backdropCache[it] }
        if (target == null || value != null) {
            return@produceState
        }
        value = withContext(Dispatchers.IO) { decodeBackdrop(context, target) }
    }
    return state.value
}

private fun decodeBackdrop(context: Context, path: String): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= BACKDROP_MAX_WIDTH) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    context.assets.open(path).use { stream ->
        BitmapFactory.decodeStream(stream, null, options)?.asImageBitmap()
    }?.also { backdropCache[path] = it }
}.getOrNull()

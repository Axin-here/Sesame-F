package io.github.daqinshihuang.sesame.ui.theme.layouts

import androidx.compose.runtime.*
import io.github.daqinshihuang.sesame.ui.theme.ThemePackage
import io.github.daqinshihuang.sesame.ui.miuix.LiquidGlass as HostGlass

// Schema 2 extensions select only compiled layouts. No executable content is loaded.
internal fun resolveNativeLayout(theme: ThemePackage): HomeStyle? {
    val key = theme.pages["home"]?.str("sesameLayout") ?: return null
    return HomeStyle.entries.firstOrNull { it.name == key }
}


internal val packLevel: GlassLevel @Composable get() =
    if (HostGlass.backdropSampling) GlassLevel.valueOf(HostGlass.effectiveLevel.name) else GlassLevel.OFF
internal val packRefraction: GlassRefraction @Composable get() =
    GlassRefraction.valueOf(HostGlass.refraction.name)

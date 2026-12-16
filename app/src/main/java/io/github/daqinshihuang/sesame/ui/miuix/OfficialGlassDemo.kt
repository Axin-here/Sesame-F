package io.github.daqinshihuang.sesame.ui.miuix

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.daqinshihuang.sesame.R
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassShape

/**
 * 官方液态玻璃试点（miuix-glass / miuix-blur）：验证后移除。
 *
 * 插画由官方 [rememberLayerBackdrop] + [layerBackdrop] 实时采样，
 * 卡片用官方 [glassPanel] 渲染（模糊 + 折射 + 高光 + 阴影），
 * 与自研 kyant 体系、静态模糊贴图方案做真机对比。
 * 注意：玻璃卡必须是采样源的兄弟节点（官方 rc06 会跳过自采样）。
 */
@Composable
fun OfficialGlassDemo() {
    SmallTitle(text = "官方玻璃试点 · miuix-glass（验证后移除）")
    val backdrop = rememberLayerBackdrop()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
            .clip(RoundedCornerShape(26.dp))
    ) {
        // 采样源：清晰插画
        Image(
            painter = painterResource(id = R.drawable.bg_forest_demo),
            contentDescription = null,
            modifier = Modifier
                .matchParentSize()
                .layerBackdrop(backdrop),
            contentScale = ContentScale.Crop
        )
        // 官方玻璃卡（采样源的兄弟节点）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .glassPanel(
                    backdrop = backdrop,
                    shape = GlassShape(cornerRadius = 24.dp),
                    fallback = Modifier.background(Color.White.copy(alpha = 0.6f))
                )
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Text(text = "今年数据", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3D5A4A))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                OfficialGlassStat("收获", "160649", Color(0xFF3F9E4D), Modifier.weight(1f))
                OfficialGlassStat("帮助", "33698", Color(0xFFE8912D), Modifier.weight(1f))
                OfficialGlassStat("浇水", "3762", Color(0xFF3A9BC9), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun OfficialGlassStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = label, fontSize = 13.sp, color = Color(0xFF5B6F63))
        Text(text = value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
    }
}

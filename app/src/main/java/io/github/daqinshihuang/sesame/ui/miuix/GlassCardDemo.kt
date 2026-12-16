package io.github.daqinshihuang.sesame.ui.miuix

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.daqinshihuang.sesame.R
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text

/**
 * 玻璃卡打样（验证后移除）：静态模糊贴图方案。
 *
 * 卡片内的模糊图与底层插画是同一图源、同一 Crop 参数、同一打样区尺寸，
 * 按卡片在打样区中的位置反向偏移，使模糊区与底层插画逐像素对齐，
 * 形成磨砂玻璃观感。全程无实时模糊计算，滚动无额外渲染负担。
 */
@Composable
fun GlassCardDemo() {
    SmallTitle(text = "玻璃卡打样 · 静态模糊贴图（验证后移除）")
    val demoHeight = 210.dp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(demoHeight)
            .clip(RoundedCornerShape(26.dp))
    ) {
        // 底层：清晰插画
        Image(
            painter = painterResource(R.drawable.bg_forest_demo),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        var cardOffset by remember { mutableStateOf(Offset.Zero) }
        Box(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .onGloballyPositioned { cardOffset = it.positionInParent() }
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
        ) {
            // 模糊贴图：与打样区同尺寸同 Crop，反向偏移对齐底层插画
            Image(
                painter = painterResource(R.drawable.bg_forest_demo_blur),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .offset { IntOffset(-cardOffset.x.roundToInt(), -cardOffset.y.roundToInt()) }
                    .fillMaxWidth()
                    .height(demoHeight)
            )
            // 玻璃高光渐变 + 示例内容
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.52f), Color.White.copy(alpha = 0.30f))
                        )
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Text(text = "今年数据", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3D5A4A))
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth()) {
                    GlassStat("收获", "160649", Color(0xFF3F9E4D), Modifier.weight(1f))
                    GlassStat("帮助", "33698", Color(0xFFE8912D), Modifier.weight(1f))
                    GlassStat("浇水", "3762", Color(0xFF3A9BC9), Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun GlassStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = label, fontSize = 13.sp, color = Color(0xFF5B6F63))
        Text(text = value, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

package io.github.daqinshihuang.sesame.ui.miuix

import io.github.daqinshihuang.sesame.ui.theme.LocalHostThemeStyle
import io.github.daqinshihuang.sesame.ui.theme.ThemeActionButton

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    // 需要「三选一」时用：例如导出配置可以选择含/不含任务黑名单，取消仍然是不导出
    confirmText: String = "确定",
    secondaryText: String? = null,
    onSecondary: (() -> Unit)? = null
) {
    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(16.dp)
        val dialogBg = LocalHostThemeStyle.current?.palette?.surface ?: MiuixTheme.colorScheme.surface
        Box(
            Modifier
                .fillMaxWidth()
                .shadow(20.dp, shape, clip = false)
                .background(dialogBg, shape)
                // 加深边缘：白底弹窗加一层中性描边，边界才完整
                .border(1.dp, MiuixTheme.colorScheme.onSurface.copy(alpha = 0.12f), shape)
                .padding(16.dp)
        ) {
            Column {
                Text(title, color = MiuixTheme.colorScheme.onBackground)
                Spacer(Modifier.height(8.dp))
                Text(text, color = MiuixTheme.colorScheme.onBackground)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    ThemeActionButton(text = "取消", onClick = onDismiss)
                    if (secondaryText != null && onSecondary != null) {
                        Spacer(Modifier.width(8.dp))
                        ThemeActionButton(text = secondaryText, onClick = onSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    ThemeActionButton(text = confirmText, onClick = onConfirm, primary = true)
                }
            }
        }
    }
}

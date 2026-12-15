package io.github.daqinshihuang.sesame.ui.miuix

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.daqinshihuang.sesame.dingtalk.DdCapture
import io.github.daqinshihuang.sesame.dingtalk.DdRecord
import io.github.daqinshihuang.sesame.dingtalk.DdRuntime
import io.github.daqinshihuang.sesame.dingtalk.DdWater
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.delay

/** 钉钉日志分类：与 GR 钉钉设置页的选项卡命名一致 */
internal const val DD_LOG_RECORD = "record"
internal const val DD_LOG_WATER = "water"
internal const val DD_LOG_RUNTIME = "runtime"
internal const val DD_LOG_CAPTURE = "capture"

/** 只读文件末尾这么多字节，避免整份日志读进内存 */
private const val DD_LOG_TAIL_BYTES = 256 * 1024

internal fun ddLogTitle(kind: String): String = when (kind) {
    DD_LOG_WATER -> "要情(浇水/贴贴)"
    DD_LOG_RUNTIME -> "运行"
    DD_LOG_CAPTURE -> "抓包"
    else -> "记录(贴浇/观察/失败)"
}

/** 分类对应的当日日志文件 */
private fun ddLogFile(kind: String): File = when (kind) {
    DD_LOG_WATER -> DdWater.getLogFile()
    DD_LOG_RUNTIME -> DdRuntime.getLogFile()
    DD_LOG_CAPTURE -> DdCapture.getLogFile()
    else -> DdRecord.getLogFile()
}

/** 读文件末尾若干字节；丢掉首行半截内容，避免出现乱码行 */
private fun readLogTail(file: File): String {
    return try {
        if (!file.isFile) return ""
        RandomAccessFile(file, "r").use { raf ->
            val length = raf.length()
            val start = (length - DD_LOG_TAIL_BYTES).coerceAtLeast(0L)
            raf.seek(start)
            val bytes = ByteArray((length - start).toInt())
            raf.readFully(bytes)
            val text = String(bytes, Charsets.UTF_8)
            if (start == 0L) text else text.substringAfter('\n', text)
        }
    } catch (t: Throwable) {
        ""
    }
}

/**
 * 钉钉日志面板：供钉钉配置页的「要情 / 记录 / 运行 / 抓包」选项卡直接内嵌。
 * 钉钉日志与支付宝日志目录、内容都不同，因此不放进日志页分类。
 */
@Composable
internal fun DdLogPane(kind: String, modifier: Modifier = Modifier) {
    val file = remember(kind) { ddLogFile(kind) }
    var text by remember(kind) { mutableStateOf("") }
    val scrollState = rememberScrollState()

    // 2 秒追加一次：与钉钉进程写日志的节奏对齐，页面停留期间持续可见最新内容
    LaunchedEffect(kind) {
        while (true) {
            text = readLogTail(file)
            delay(2000)
        }
    }
    // 有新内容时滚到末尾，保持看最新
    LaunchedEffect(text) {
        scrollState.scrollTo(scrollState.maxValue)
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = file.absolutePath,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        )
        if (text.isBlank()) {
            SmallTitle(text = "暂无日志")
            Text(
                text = "钉钉进程执行过一轮任务后才会产生该分类的日志。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.fillMaxWidth()
            )
            return@Column
        }
        Text(
            text = text,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

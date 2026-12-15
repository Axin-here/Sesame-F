package io.github.daqinshihuang.sesame.ui.miuix

import android.os.Bundle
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
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.delay

/**
 * 钉钉侧日志页：贴浇(记录) / 要情 / 运行 / 抓包。
 * 钉钉日志与支付宝日志是两个目录、两类内容，因此独立放在钉钉配置里，不混进日志页分类。
 */
class MiuixDdLogActivity : MiuixBaseActivity() {

    companion object {
        const val EXTRA_KIND = "ddLogKind"

        const val KIND_RECORD = "record"
        const val KIND_WATER = "water"
        const val KIND_RUNTIME = "runtime"
        const val KIND_CAPTURE = "capture"

        /** 只读文件末尾这么多字节，避免整份日志读进内存 */
        const val TAIL_BYTES = 256 * 1024
    }

    private var kind: String = KIND_RECORD

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        kind = intent.getStringExtra(EXTRA_KIND) ?: KIND_RECORD
        setAppContent {
            Scaffold(
                topBar = {
                    LogTopBar(title = ddLogTitle(kind), onBack = { finish() })
                },
                containerColor = MiuixTheme.colorScheme.surface
            ) { padding ->
                DdLogContent(kind, Modifier.padding(padding))
            }
        }
    }
}

/** 分类标题：与 GR 钉钉设置页的选项卡命名保持一致 */
internal fun ddLogTitle(kind: String): String = when (kind) {
    MiuixDdLogActivity.KIND_WATER -> "要情(浇水/贴贴)"
    MiuixDdLogActivity.KIND_RUNTIME -> "运行"
    MiuixDdLogActivity.KIND_CAPTURE -> "抓包"
    else -> "记录(贴浇/观察/失败)"
}

/** 分类对应的当日日志文件 */
private fun ddLogFile(kind: String): File = when (kind) {
    MiuixDdLogActivity.KIND_WATER -> DdWater.getLogFile()
    MiuixDdLogActivity.KIND_RUNTIME -> DdRuntime.getLogFile()
    MiuixDdLogActivity.KIND_CAPTURE -> DdCapture.getLogFile()
    else -> DdRecord.getLogFile()
}

/** 读文件末尾若干字节；丢掉首行半截内容，避免出现乱码行 */
private fun readLogTail(file: File): String {
    return try {
        if (!file.isFile) return ""
        RandomAccessFile(file, "r").use { raf ->
            val length = raf.length()
            val start = (length - MiuixDdLogActivity.TAIL_BYTES).coerceAtLeast(0L)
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

@Composable
private fun DdLogContent(kind: String, modifier: Modifier = Modifier) {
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

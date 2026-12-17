package io.github.daqinshihuang.sesame.ui.miuix

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.daqinshihuang.sesame.data.AppConfig
import io.github.daqinshihuang.sesame.ui.HostBridge
import io.github.daqinshihuang.sesame.util.CloudBackupManager
import io.github.daqinshihuang.sesame.util.CloudBackupScheduler
import io.github.daqinshihuang.sesame.util.ToastUtil
import io.github.daqinshihuang.sesame.util.WebDavClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 设置-功能-配置云备份。
 * <p>把任务配置、能量统计与每日统计快照打包上传到用户自己的 WebDAV（坚果云 / AList / 自建均可）。
 * 每日定时与任务结束后的自动触发由 [CloudBackupScheduler] 与宿主广播负责，本页只做配置与手动执行。
 */
class MiuixCloudBackupActivity : MiuixBaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setAppContent {
            CloudBackupScreen(this)
        }
    }
}

@Composable
fun CloudBackupScreen(activity: MiuixCloudBackupActivity) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var enabled by remember { mutableStateOf(AppConfig.INSTANCE.cloudBackupEnabled ?: false) }
    var afterTask by remember { mutableStateOf(AppConfig.INSTANCE.cloudBackupAfterTask ?: true) }
    var url by remember { mutableStateOf(AppConfig.INSTANCE.cloudBackupUrl ?: "") }
    var username by remember { mutableStateOf(AppConfig.INSTANCE.cloudBackupUsername ?: "") }
    var password by remember { mutableStateOf(AppConfig.INSTANCE.cloudBackupPassword ?: "") }
    var remoteDir by remember { mutableStateOf(AppConfig.INSTANCE.cloudBackupRemoteDir ?: "sesame-backup") }
    var dailyTime by remember { mutableStateOf(AppConfig.INSTANCE.cloudBackupDailyTime ?: "23:30") }
    var taskConfig by remember { mutableStateOf(AppConfig.INSTANCE.cloudBackupTaskConfig ?: true) }
    var statistics by remember { mutableStateOf(AppConfig.INSTANCE.cloudBackupStatistics ?: true) }
    var trend by remember { mutableStateOf(AppConfig.INSTANCE.cloudBackupTrend ?: true) }
    var busy by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf(lastResultText()) }

    /** 把界面上的值写回 appConfig.json 并重排定时，不做输入校验 */
    fun writeConfig() {
        val config = AppConfig.INSTANCE
        config.cloudBackupEnabled = enabled
        config.cloudBackupAfterTask = afterTask
        config.cloudBackupUrl = url.trim()
        config.cloudBackupUsername = username.trim()
        config.cloudBackupPassword = password
        config.cloudBackupRemoteDir = remoteDir.trim()
        config.cloudBackupDailyTime = dailyTime.trim()
        config.cloudBackupTaskConfig = taskConfig
        config.cloudBackupStatistics = statistics
        config.cloudBackupTrend = trend
        AppConfig.save()
        CloudBackupScheduler.reschedule(context)
        // 宿主也要拿到新开关，任务结束时才会触发备份
        HostBridge.send(context, "reloadConfig", null, null, false)
    }

    /** 写盘前校验地址与时间；校验不过返回 false，不写盘 */
    fun persist(): Boolean {
        val trimmedUrl = url.trim()
        if (trimmedUrl.isNotEmpty() && !trimmedUrl.startsWith("http://") && !trimmedUrl.startsWith("https://")) {
            ToastUtil.show(context, "地址需以 http:// 或 https:// 开头")
            return false
        }
        val time = dailyTime.trim()
        if (!Regex("^\\d{1,2}:\\d{2}$").matches(time)) {
            ToastUtil.show(context, "每日备份时间格式应为 HH:mm")
            return false
        }
        writeConfig()
        return true
    }

    fun runBackup() {
        if (!persist()) {
            return
        }
        if (url.trim().isEmpty()) {
            ToastUtil.show(context, "请先填写 WebDAV 地址")
            return
        }
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { CloudBackupManager.backupNow(context) }
            busy = false
            lastResult = lastResultText()
            ToastUtil.show(context, result.message)
        }
    }

    fun testConnection() {
        if (!persist()) {
            return
        }
        if (url.trim().isEmpty()) {
            ToastUtil.show(context, "请先填写 WebDAV 地址")
            return
        }
        busy = true
        scope.launch {
            val error = withContext(Dispatchers.IO) {
                try {
                    val client = WebDavClient(url.trim(), username.trim(), password)
                    client.verify()
                    client.ensureDirectory(remoteDir.trim())
                    null
                } catch (t: Throwable) {
                    t.message ?: t.javaClass.simpleName
                }
            }
            busy = false
            ToastUtil.show(context, if (error == null) "连接成功，目录可用" else "连接失败：$error")
        }
    }

    Scaffold(
        topBar = { LogTopBar(title = "配置云备份", onBack = { activity.finish() }) },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(top = 8.dp)
        ) {
            SmallTitle(text = "云备份")
            CardColumn {
                BooleanSwitch(
                    "启用云备份", enabled,
                    "按下方时间每日自动上传一次；关闭后不再定时上传"
                ) {
                    enabled = it
                    writeConfig()
                }
                BooleanSwitch(
                    "任务执行完成后自动备份", afterTask,
                    "整轮任务结束且 90 秒内没有新任务时触发；同一天覆盖同一个文件"
                ) {
                    afterTask = it
                    writeConfig()
                }
            }
            Spacer(Modifier.height(12.dp))

            SmallTitle(text = "WebDAV")
            CardColumn {
                Column(Modifier.padding(16.dp)) {
                    TextField(
                        value = url,
                        onValueChange = { url = it },
                        label = "服务器地址（如 https://dav.jianguoyun.com/dav/）",
                        singleLine = true,
                        colors = liquidTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    TextField(
                        value = username,
                        onValueChange = { username = it },
                        label = "用户名",
                        singleLine = true,
                        colors = liquidTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    TextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "密码（坚果云请使用应用密码）",
                        singleLine = true,
                        colors = liquidTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    TextField(
                        value = remoteDir,
                        onValueChange = { remoteDir = it },
                        label = "远端目录（留空表示根目录）",
                        singleLine = true,
                        colors = liquidTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    TextField(
                        value = dailyTime,
                        onValueChange = { dailyTime = it },
                        label = "每日备份时间（HH:mm）",
                        singleLine = true,
                        colors = liquidTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "账号密码与其他本机配置一起保存在 appConfig.json，不会随备份包上传。",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            SmallTitle(text = "备份内容")
            CardColumn {
                BooleanSwitch("任务配置", taskConfig, "appConfig、config_common 与各账号 config_v2") {
                    taskConfig = it
                    writeConfig()
                }
                BooleanSwitch("能量统计", statistics, "各账号 statistics.json 与钉钉统计") {
                    statistics = it
                    writeConfig()
                }
                BooleanSwitch("趋势历史", trend, "每日统计快照，按日期归档后即可回看趋势") {
                    trend = it
                    writeConfig()
                }
            }
            Spacer(Modifier.height(12.dp))

            SmallTitle(text = "操作")
            CardColumn {
                ArrowPreference(
                    title = if (busy) "正在处理…" else "立即备份",
                    summary = "手动上传一次完整备份，文件名带时分秒，不会覆盖自动备份",
                    onClick = { if (!busy) runBackup() }
                )
                ArrowPreference(
                    title = "测试连接",
                    summary = "校验地址、账号密码与远端目录是否可用",
                    onClick = { if (!busy) testConnection() }
                )
                ArrowPreference(
                    title = "保存配置",
                    summary = "保存地址、账号与备份时间，并重排每日定时",
                    onClick = { if (persist()) ToastUtil.show(context, "已保存") }
                )
            }
            Spacer(Modifier.height(12.dp))

            SmallTitle(text = "最近备份")
            CardColumn {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = lastResult,
                        color = MiuixTheme.colorScheme.onBackground
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** 最近一次备份结果：时间 + 成功/失败 + 描述；没有记录时给出提示文案 */
private fun lastResultText(): String {
    val config = AppConfig.INSTANCE
    val at = config.cloudBackupLastAt ?: 0L
    val message = config.cloudBackupLastMessage ?: ""
    if (at <= 0L || message.isEmpty()) {
        return "还没有备份记录。配置好地址后点「立即备份」，或等待每日定时。"
    }
    val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(at))
    return "$time\n$message"
}

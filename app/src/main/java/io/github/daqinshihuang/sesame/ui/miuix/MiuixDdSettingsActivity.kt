package io.github.daqinshihuang.sesame.ui.miuix

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.daqinshihuang.sesame.data.AccountSwitchConfig
import io.github.daqinshihuang.sesame.data.ModelField
import io.github.daqinshihuang.sesame.dingtalk.DdAccount
import io.github.daqinshihuang.sesame.dingtalk.DdAccountSwitchConfig
import io.github.daqinshihuang.sesame.dingtalk.DdConfigV2
import io.github.daqinshihuang.sesame.dingtalk.DdEnergyLogSync
import io.github.daqinshihuang.sesame.dingtalk.DdGroupCache
import io.github.daqinshihuang.sesame.dingtalk.DdHostEntry
import io.github.daqinshihuang.sesame.dingtalk.DdVerifyStats
import io.github.daqinshihuang.sesame.ui.HostBridge
import io.github.daqinshihuang.sesame.util.FileUtil
import io.github.daqinshihuang.sesame.util.JsonUtil
import io.github.daqinshihuang.sesame.util.ToastUtil
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 钉钉配置页：采用与 GR 钉钉设置一致的顶部选项卡（基础/提醒/浇水/盲贴/互贴/核贴/贴情/应贴/要情/记录/运行/抓包），
 * 全部内容仍用 miuix 组件渲染，不使用原生控件。
 * userId 为空表示「默认」配置，非空表示某个钉钉账号的独立配置。
 */
class MiuixDdSettingsActivity : MiuixBaseActivity() {

    companion object {
        const val EXTRA_USER_ID = "ddUserId"
    }

    private var userId: String? = null
    private var config: DdConfigV2? = null

    /** 保存失败时置为 true，驱动页面显示权限提示 */
    val saveFailed = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        userId = intent.getStringExtra(EXTRA_USER_ID)
        // 存储权限缺失时 load 可能抛异常：仍展示默认配置，让用户可以先配置再授权
        config = runCatching { DdConfigV2.load(userId) }.getOrNull()
            ?: runCatching { DdConfigV2() }.getOrNull()
        setAppContent { DdSettingsContent(this, config, userId) }
    }

    override fun onBackPressed() {
        save()
        super.onBackPressed()
    }

    fun saveAndFinish() {
        save()
        finish()
    }

    /** 供页面内即时提交（账号绑定、群配置等）使用，不关闭页面。 */
    fun persist() {
        save()
    }

    /** 静默落盘：跳转群页前使用，避免每次进入都弹提示。 */
    fun persistSilent() {
        save(showToast = false)
    }

    /** 配置文件位置：默认配置与账号独立配置分开 */
    fun configFile(): File =
        if (userId.isNullOrEmpty()) DdConfigV2.getDefaultFile() else DdConfigV2.getUserConfigFile(userId!!)

    fun save(showToast: Boolean = true): Boolean {
        val target = config ?: return false
        val ok = runCatching { target.save(userId) }.getOrDefault(false)
        // 与 GR 一致：保存后通知钉钉进程重载配置，否则要等进程重启才生效
        if (ok) {
            saveFailed.value = false
            runCatching {
                sendBroadcast(
                    Intent(DdHostEntry.ACTION_RELOAD).setPackage(DdHostEntry.PACKAGE_NAME)
                )
            }
        } else {
            saveFailed.value = true
        }
        if (showToast) {
            ToastUtil.show(this, if (ok) "保存成功！" else "保存失败，改动未落盘")
        }
        return ok
    }
}

/** 导出文件名：钉钉-账号vMMdd.json */
private fun ddExportFileName(userId: String?): String {
    val date = SimpleDateFormat("MMdd", Locale.ROOT).format(Date())
    val account = if (userId.isNullOrEmpty()) "默认" else userId
    return "钉钉配置-$account-$date.json"
}

/** 选项卡：名称与顺序对齐 GR 钉钉设置页 */
internal enum class DdTab(val label: String) {
    BASIC("基础"),
    REMIND("提醒"),
    WATERING("浇水"),
    BLIND("盲贴"),
    EMOTION("互贴"),
    VERIFY("核贴"),
    TA_EMOTION("贴情"),
    BE_EMOTION("应贴"),
    WATER("要情"),
    RECORDS("记录"),
    RUNTIME("运行"),
    CAPTURE("抓包")
}

/** 各选项卡内的字段编码（与 GR 的放置保持一致） */
private fun ddTabFields(tab: DdTab): List<String> = when (tab) {
    DdTab.BASIC -> DdConfigV2.BASIC_FIELD_CODES.toList() + DdConfigV2.F_AUTH_REBIND
    DdTab.REMIND -> DdConfigV2.REMIND_FIELD_CODES.toList()
    DdTab.WATERING -> listOf(
        DdConfigV2.F_WATERING_ENABLED,
        DdConfigV2.F_SPECIAL_MAX_DEPTH,
        DdConfigV2.F_SPECIAL_MAX_JOIN,
        DdConfigV2.F_WATER_MUTE_GROUP,
        DdConfigV2.F_WATER_CONTINUE_OVER200
    )
    else -> emptyList()
}

@Composable
private fun DdSettingsContent(
    activity: MiuixDdSettingsActivity,
    config: DdConfigV2?,
    userId: String?
) {
    val context = LocalContext.current
    var showDeleteDialog by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(DdTab.BASIC) }

    // 导出：把当前账号的 config_v2.json 复制到用户选择的文件
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val file = activity.configFile()
        try {
            context.contentResolver.openOutputStream(uri)?.use { os ->
                file.inputStream().use { it.copyTo(os) }
            }
            ToastUtil.show(context, "导出成功！")
        } catch (e: Exception) {
            ToastUtil.show(context, "导出失败！")
        }
    }
    // 导入：校验 JSON 结构后再覆盖，成功后重建页面让新配置生效
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val text = context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
            if (text.isNullOrBlank()) throw IllegalArgumentException("empty config")
            val node = JsonUtil.toNode(text) as? com.fasterxml.jackson.databind.JsonNode
            // 钉钉配置的顶层结构里必须含 fields，挡掉误选的支付宝配置或其它 JSON
            if (node?.has("fields") != true) throw IllegalArgumentException("not a dd config json")
            if (!FileUtil.write2File(text, activity.configFile())) {
                throw IllegalStateException("write config failed")
            }
            runCatching {
                activity.sendBroadcast(
                    Intent(DdHostEntry.ACTION_RELOAD).setPackage(DdHostEntry.PACKAGE_NAME)
                )
            }
            ToastUtil.show(context, "导入成功！")
            activity.recreate()
        } catch (e: Exception) {
            ToastUtil.show(context, "导入失败！")
        }
    }

    Scaffold(
        topBar = {
            LogTopBar(
                title = if (userId.isNullOrEmpty()) "钉钉配置 · 默认" else "钉钉配置 · $userId",
                onBack = { activity.saveAndFinish() },
                onImport = { importLauncher.launch("*/*") },
                onExport = { exportLauncher.launch(ddExportFileName(userId)) },
                onClear = { showDeleteDialog = true }
            )
        },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            DdTabStrip(selected = tab, onSelect = { tab = it })
            if (config == null) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                ) {
                    SmallTitle(text = "无法读取钉钉配置")
                    Text(
                        text = "请先在模块首页授予「所有文件访问权限」，否则无法读写钉钉配置目录。",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    )
                }
            } else {
                when (tab) {
                    DdTab.BASIC, DdTab.REMIND, DdTab.WATERING -> DdFieldsPane(
                        activity = activity,
                        config = config,
                        codes = ddTabFields(tab),
                        footer = when (tab) {
                            DdTab.BASIC -> DdFooter.BASIC
                            DdTab.REMIND -> DdFooter.REMIND
                            else -> DdFooter.WATERING
                        }
                    )

                    DdTab.BLIND, DdTab.EMOTION, DdTab.TA_EMOTION, DdTab.BE_EMOTION ->
                        DdGroupListPane(activity, config, userId, tab)

                    DdTab.VERIFY -> DdVerifyPane(activity, config)

                    DdTab.WATER -> DdLogPane(DD_LOG_WATER)
                    DdTab.RECORDS -> DdLogPane(DD_LOG_RECORD)
                    DdTab.RUNTIME -> DdLogPane(DD_LOG_RUNTIME)
                    DdTab.CAPTURE -> DdLogPane(DD_LOG_CAPTURE)
                }
            }
        }

        if (showDeleteDialog) {
            ConfirmDialog(
                title = "警告",
                text = "确认删除该钉钉配置？删除后将从默认配置重新开始。",
                onConfirm = {
                    showDeleteDialog = false
                    val deleted = FileUtil.deleteFile(activity.configFile())
                    ToastUtil.show(context, if (deleted) "配置删除成功" else "删除失败，请检查存储权限")
                    activity.finish()
                },
                onDismiss = { showDeleteDialog = false }
            )
        }
    }
}

/** 顶部选项卡条：横向滚动，选中项高亮，样式沿用 miuix 配色 */
@Composable
private fun DdTabStrip(selected: DdTab, onSelect: (DdTab) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DdTab.entries.forEach { item ->
            val isSelected = item == selected
            Box(
                Modifier
                    .padding(horizontal = 4.dp)
                    .background(
                        color = if (isSelected) MiuixTheme.colorScheme.primary
                        else MiuixTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(50)
                    )
                    .clickable { onSelect(item) }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = item.label,
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    color = if (isSelected) MiuixTheme.colorScheme.onPrimary
                    else MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
        }
    }
}

/** 字段页底部附加区块（与 GR 各选项卡内的附加设置对应） */
private enum class DdFooter { BASIC, REMIND, WATERING }

@Composable
private fun DdFieldsPane(
    activity: MiuixDdSettingsActivity,
    config: DdConfigV2,
    codes: List<String>,
    footer: DdFooter
) {
    var refreshKey by remember { mutableIntStateOf(0) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
    ) {
        val fields = remember(codes) { codes.mapNotNull { config.get(it) } }
        CardColumn {
            fields.forEach { field ->
                DdFieldRow(activity, config, field, refreshKey) { refreshKey++ }
            }
        }
        Spacer(Modifier.height(16.dp))
        when (footer) {
            DdFooter.BASIC -> {
                SmallTitle(text = "账号绑定")
                CardColumn {
                    DdAccountBinding(activity, config)
                }
                Spacer(Modifier.height(16.dp))
                SmallTitle(text = "钉钉切号")
                CardColumn {
                    DdAccountSwitch()
                }
            }

            DdFooter.REMIND -> {
                SmallTitle(text = "浇水未浇够提醒群")
                CardColumn {
                    DdWaterRemindGroups(activity, config)
                }
            }

            DdFooter.WATERING -> {
                SmallTitle(text = "群浇水与批量退群")
                CardColumn {
                    ArrowPreference(
                        title = "钉钉群",
                        summary = "按群设置每日/总浇水量、专列起点，并批量退群",
                        onClick = {
                            activity.persistSilent()
                            activity.startActivity(
                                Intent(activity, MiuixDdGroupsActivity::class.java).apply {
                                    putExtra(MiuixDdGroupsActivity.EXTRA_USER_ID, activity.intent.getStringExtra(MiuixDdSettingsActivity.EXTRA_USER_ID))
                                    putExtra(MiuixDdGroupsActivity.EXTRA_SECTION, "watering")
                                }
                            )
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** 单个字段行：启用开关即时落盘并立即执行一轮，其余字段切换选项卡/退出时落盘 */
@Composable
private fun DdFieldRow(
    activity: MiuixDdSettingsActivity,
    config: DdConfigV2,
    field: ModelField<*>,
    refreshKey: Int,
    onFieldChanged: () -> Unit
) {
    if (field.code != DdConfigV2.F_ENABLED) {
        FieldItem(field = field, onFieldChanged = { onFieldChanged() }, refreshKey = refreshKey)
        return
    }
    var enabled by remember { mutableStateOf(config.enabledValue()) }
    BooleanSwitch(
        title = "启用钉钉",
        checked = enabled,
        summary = "拨动后立即保存；开启后立即执行一轮"
    ) { checked ->
        val previous = config.enabledValue()
        field.setObjectValue(checked)
        if (activity.save(showToast = false)) {
            enabled = checked
            ToastUtil.show(activity, if (checked) "钉钉已启用" else "钉钉已关闭")
            if (checked) {
                runCatching {
                    activity.sendBroadcast(
                        Intent(DdHostEntry.ACTION_RUN).setPackage(DdHostEntry.PACKAGE_NAME)
                    )
                }
            }
        } else {
            // 写盘失败时同时回退字段与开关，避免界面显示已开、重进却仍关闭
            field.setObjectValue(previous)
            ToastUtil.show(activity, "保存失败，请检查「所有文件访问权限」")
        }
    }
}

/** 群列表：盲贴/互贴/贴情/应贴/核贴选项卡共用，点群进入该群的对应设置 */
@Composable
private fun DdGroupListPane(
    activity: MiuixDdSettingsActivity,
    config: DdConfigV2,
    userId: String?,
    tab: DdTab
) {
    val groups = remember(config) {
        val merged = LinkedHashMap<String, String>()
        config.groupsValue().forEach { if (it.cid.isNotEmpty()) merged[it.cid] = it.name ?: "" }
        runCatching { DdGroupCache.loadGroups() }.getOrDefault(emptyMap()).forEach { (cid, name) ->
            if (cid.isNotEmpty() && merged[cid].isNullOrBlank()) merged[cid] = name
        }
        merged.entries.map { it.key to it.value }
    }
    val section = when (tab) {
        DdTab.BLIND -> "blind"
        DdTab.EMOTION -> "emotion"
        DdTab.TA_EMOTION -> "taEmotion"
        DdTab.BE_EMOTION -> "beEmotion"
        else -> "verify"
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
    ) {
        if (tab == DdTab.VERIFY) {
            Text(
                text = "核贴用于核对「钉钉侧收到的贴贴」与「支付宝侧实际到账能量」，按贴贴时间与能量偏差判定是否有效。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
        }
        if (groups.isEmpty()) {
            SmallTitle(text = "暂无群")
            Text(
                text = "钉钉进程执行过一轮任务后会自动同步群列表，稍后返回本页即可看到。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            return@Column
        }
        SmallTitle(text = "${tab.label}设置")
        CardColumn {
            groups.forEach { (cid, name) ->
                ArrowPreference(
                    title = name.ifBlank { cid },
                    onClick = {
                        activity.persistSilent()
                        activity.startActivity(
                            Intent(activity, MiuixDdGroupsActivity::class.java).apply {
                                putExtra(MiuixDdGroupsActivity.EXTRA_USER_ID, userId)
                                putExtra(MiuixDdGroupsActivity.EXTRA_CID, cid)
                                putExtra(MiuixDdGroupsActivity.EXTRA_SECTION, section)
                            }
                        )
                    }
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** 核贴：核对当天「钉钉收到的贴贴」与「支付宝实际到账能量」，按时间偏离判定是否有效 */
@Composable
private fun DdVerifyPane(activity: MiuixDdSettingsActivity, config: DdConfigV2) {
    val scope = rememberCoroutineScope()
    val selfUid = remember {
        runCatching { DdAccount.load().optLong("uid", 0L) }.getOrDefault(0L)
    }
    var deviation by remember { mutableFloatStateOf(config.verifyDeviationMsValue().toFloat()) }
    var busy by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var stats by remember { mutableStateOf<List<DdVerifyStats.Group>>(emptyList()) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
    ) {
        Text(
            text = "核对钉钉侧收到的贴贴与支付宝侧森林能量的实际到账：能量相同且时间偏离不超过下方间隔的判为已确认；"
                + "支付宝记录已推进到该时间之后仍对不上的判为失败。",
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )
        // 核对动作：读当天钉钉贴贴 + 支付宝能量明细，主线程只负责展示
        fun startVerify() {
            if (busy || selfUid <= 0L) {
                return
            }
            busy = true
            val groups = config.toRuntimeConfig().groups
            val threshold = deviation.roundToInt()
            val dingUid = selfUid.toString()
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        DdVerifyStats.today(groups, selfUid, threshold, dingUid, "")
                    }.getOrDefault(emptyList())
                }
                stats = result
                busy = false
                if (result.isEmpty()) {
                    ToastUtil.show(activity, "今天暂无可核对的贴贴记录")
                }
            }
        }

        CardColumn {
            SliderModePreference(
                title = "判定偏离间隔",
                summary = "贴贴时间与到账时间的最大差值",
                value = deviation,
                valueRange = 0f..10000f,
                valueText = "${deviation.roundToInt()} ms",
                onValueChange = { deviation = it },
                onValueChangeFinished = {
                    config.setVerifyDeviationMs(deviation.roundToInt())
                    activity.persistSilent()
                }
            )
            ArrowPreference(
                title = if (busy) "正在核对…" else "开始核对",
                summary = if (selfUid <= 0L) "未读取到钉钉账号，无法核对" else "统计今天各群贴贴的到账情况",
                onClick = { startVerify() }
            )
            // 同步支付宝数据：让支付宝进程补拉今天的能量到账明细，再复制到钉钉目录后自动核对
            ArrowPreference(
                title = if (syncing) "正在同步支付宝数据…" else "同步支付宝数据",
                summary = "补拉今天的能量到账明细，同步完成后自动核对",
                onClick = {
                    if (syncing || busy) return@ArrowPreference
                    syncing = true
                    val keepDays = config.toRuntimeConfig().logKeepDays
                    // 配对未完成时 send 只会触发配对，这里直接提示，避免空等
                    if (!HostBridge.isPaired(activity)) {
                        HostBridge.send(activity, "energyDynamic", null, null, false)
                        syncing = false
                        ToastUtil.show(activity, "正在与支付宝建立连接，请稍后再试")
                        return@ArrowPreference
                    }
                    HostBridge.send(activity, "energyDynamic", null, null, false)
                    scope.launch {
                        var copied = 0
                        // 支付宝拉明细是异步的：每 2 秒尝试复制一次，最多等 30 秒
                        for (i in 1..15) {
                            delay(2000)
                            copied = withContext(Dispatchers.IO) {
                                runCatching { DdEnergyLogSync.sync(keepDays) }.getOrDefault(0)
                            }
                            if (copied > 0) break
                        }
                        syncing = false
                        if (copied <= 0) {
                            ToastUtil.show(activity, "未同步到新记录，请确认支付宝已登录并运行过森林任务")
                            return@launch
                        }
                        ToastUtil.show(activity, "已同步 $copied 条能量记录")
                        startVerify()
                    }
                }
            )
        }
        Spacer(Modifier.height(16.dp))

        if (stats.isEmpty()) {
            Text(
                text = if (busy) "正在读取支付宝能量明细…" else "点击「开始核对」后显示各群到账情况。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            return@Column
        }
        stats.forEach { stat ->
            SmallTitle(text = stat.name)
            CardColumn {
                Text(
                    text = "贴贴 ${stat.totalCount} 条 · 已到账 ${stat.confirmedCount}"
                        + " · 未确认 ${stat.unconfirmedCount} · 失败 ${stat.failedCount}",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onBackground,
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                )
                stat.members.forEach { member ->
                    Text(
                        text = "${member.name.ifBlank { "UID ${member.uid}" }}："
                            + "已到账 ${member.confirmedCount} / 未确认 ${member.unconfirmedCount}"
                            + if (member.failedCount > 0) " / 失败 ${member.failedCount}" else "",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** 钉钉账号 ↔ 支付宝账号绑定（用于贴贴到账对账与授权续绑） */
@Composable
private fun DdAccountBinding(activity: MiuixDdSettingsActivity, config: DdConfigV2) {
    var bindExpanded by remember { mutableStateOf(false) }
    val boundUid = config.boundAccountUid()
    ArrowPreference(
        title = "绑定支付宝账号",
        summary = if (boundUid > 0L) "已绑定 UID $boundUid" else "未绑定",
        onClick = { bindExpanded = !bindExpanded }
    )
    if (!bindExpanded) {
        return
    }
    val accounts = remember {
        runCatching { AccountSwitchConfig.read().accountSwitchAccounts }.getOrDefault(emptyList())
    }
    if (accounts.isEmpty()) {
        ArrowPreference(title = "暂无支付宝账号", summary = "先在支付宝侧登录并让模块同步账号列表")
        return
    }
    accounts.forEach { account ->
        val uid = account.uid?.toLongOrNull() ?: 0L
        ArrowPreference(
            title = account.displayName ?: "UID $uid",
            summary = if (uid == boundUid && uid > 0L) "当前绑定" else "UID $uid",
            onClick = {
                config.bindAccount(uid, "", "")
                activity.save(showToast = false)
                bindExpanded = false
            }
        )
    }
    ArrowPreference(
        title = "解除绑定",
        onClick = {
            config.bindAccount(0L, "", "")
            activity.save(showToast = false)
            bindExpanded = false
        }
    )
}

/** 钉钉切号：总开关 + 参与切号账号的勾选 */
@Composable
private fun DdAccountSwitch() {
    var switchEnabled by remember { mutableStateOf(DdAccountSwitchConfig.read().isAccountSwitchEnabled) }
    BooleanSwitch("自动切号", switchEnabled, summary = "开启后按勾选顺序轮换钉钉账号") {
        val snapshot = DdAccountSwitchConfig.read()
        snapshot.isAccountSwitchEnabled = it
        DdAccountSwitchConfig.saveSnapshot(snapshot)
        switchEnabled = it
    }
    val switchAccounts = remember { DdAccountSwitchConfig.getAccountSwitchAccounts() }
    if (switchAccounts.isEmpty()) {
        Text(
            text = "暂无钉钉账号，钉钉进程同步切号页后自动显示",
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        )
        return
    }
    switchAccounts.forEach { account ->
        var checked by remember(account.uid) { mutableStateOf(account.isSwitchEnabled) }
        BooleanSwitch(account.displayLabel(), checked, summary = "勾选后参与自动切号") {
            val snapshot = DdAccountSwitchConfig.read()
            snapshot.accountSwitchAccounts.forEach { a ->
                if (a.uid == account.uid) a.setSwitchEnabled(it)
            }
            DdAccountSwitchConfig.saveSnapshot(snapshot)
            checked = it
        }
    }
}

/** 浇水未浇够提醒的群勾选（对应 GR「浇水 | 提醒群列表」） */
@Composable
private fun DdWaterRemindGroups(activity: MiuixDdSettingsActivity, config: DdConfigV2) {
    val groups = remember(config) {
        val merged = LinkedHashMap<String, String>()
        config.groupsValue().forEach { if (it.cid.isNotEmpty()) merged[it.cid] = it.name ?: "" }
        runCatching { DdGroupCache.loadGroups() }.getOrDefault(emptyMap()).forEach { (cid, name) ->
            if (cid.isNotEmpty() && merged[cid].isNullOrBlank()) merged[cid] = name
        }
        merged.entries.map { it.key to it.value }
    }
    if (groups.isEmpty()) {
        ArrowPreference(title = "暂无群", summary = "钉钉进程同步群列表后可勾选")
        return
    }
    groups.forEach { (cid, name) ->
        var checked by remember(cid) { mutableStateOf(config.isWaterRemindGroup(cid)) }
        BooleanSwitch(name.ifBlank { cid }, checked, summary = "当天没浇够时提醒该群") {
            checked = it
            config.setWaterRemindGroup(cid, it)
            activity.persist()
        }
    }
}

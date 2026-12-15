package io.github.daqinshihuang.sesame.ui.miuix

import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.daqinshihuang.sesame.data.AccountSwitchConfig
import io.github.daqinshihuang.sesame.data.ModelField
import io.github.daqinshihuang.sesame.dingtalk.DdAccountSwitchConfig
import io.github.daqinshihuang.sesame.dingtalk.DdConfigV2
import io.github.daqinshihuang.sesame.dingtalk.DdHostEntry
import io.github.daqinshihuang.sesame.util.ToastUtil
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * 钉钉配置分组页（三级）：展示某个分组下的配置项，结构与支付宝配置的三级页一致。
 * 基础分组附带「账号绑定」，运行分组附带「保活」「钉钉切号」。
 */
class MiuixDdGroupFieldsActivity : MiuixBaseActivity() {

    companion object {
        const val EXTRA_USER_ID = "ddUserId"
        const val EXTRA_SECTION = "ddSection"
        const val EXTRA_SEARCH_QUERY = "ddSearchQuery"
    }

    private var userId: String? = null
    private var sectionCode: String? = null
    private var initialQuery: String? = null
    private var config: DdConfigV2? = null

    val saveFailed = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        userId = intent.getStringExtra(EXTRA_USER_ID)
        sectionCode = intent.getStringExtra(EXTRA_SECTION)
        initialQuery = intent.getStringExtra(EXTRA_SEARCH_QUERY)
        config = runCatching { DdConfigV2.load(userId) }.getOrNull()
        val section = ddSections().firstOrNull { it.code == sectionCode }
        setAppContent {
            if (section == null) {
                Text("分组不存在: $sectionCode", color = MiuixTheme.colorScheme.error)
            } else {
                DdGroupFieldsContent(this, config, userId, section, initialQuery)
            }
        }
    }

    override fun onBackPressed() {
        save()
        super.onBackPressed()
    }

    override fun onPause() {
        // 与支付宝三级页一致：切走先静默落盘，缩小异常退出丢配置的窗口
        save(showToast = false)
        super.onPause()
    }

    fun saveAndFinish() {
        save()
        finish()
    }

    fun save(showToast: Boolean = true): Boolean {
        val target = config ?: return false
        val ok = runCatching { target.save(userId) }.getOrDefault(false)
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

/** 一个配置分组：标题 + 该组字段编码（顺序即展示顺序） */
internal data class DdSection(
    val code: String,
    val label: String,
    val summary: String,
    val codes: List<String>
)

/**
 * 钉钉配置分组，与支付宝配置的分组目录同构。
 * 钉钉特有字段按语义归组：授权续绑随基础，专列/免打扰随浇水。
 */
internal fun ddSections(): List<DdSection> = listOf(
    DdSection(
        "basic",
        "基础",
        "总开关、执行间隔、定时执行、授权凭证续绑",
        listOf(
            DdConfigV2.F_ENABLED, DdConfigV2.F_INTERVAL,
            DdConfigV2.F_EXEC_AT_TIMES, DdConfigV2.F_AUTH_REBIND
        )
    ),
    DdSection(
        "emotion",
        "互贴",
        "每日贴贴上限、扫描条数",
        listOf(
            DdConfigV2.F_PER_USER_LIMIT, DdConfigV2.F_DAILY_MSG_LIMIT,
            DdConfigV2.F_DAILY_USER_LIMIT, DdConfigV2.F_MAX_SCAN, DdConfigV2.F_EMOTION_ANY_DAY
        )
    ),
    DdSection(
        "watering",
        "浇水",
        "公益林开关、专列浇水、群消息免打扰",
        listOf(
            DdConfigV2.F_WATERING_ENABLED, DdConfigV2.F_SPECIAL_MAX_DEPTH,
            DdConfigV2.F_SPECIAL_MAX_JOIN, DdConfigV2.F_WATER_MUTE_GROUP,
            DdConfigV2.F_WATER_CONTINUE_OVER200
        )
    ),
    DdSection("remind", "提醒", "群成员消息与应贴提醒", DdConfigV2.REMIND_FIELD_CODES.toList()),
    DdSection(
        "runtime",
        "运行",
        "群间隔、重试、日志保留、抓包与保活",
        listOf(
            DdConfigV2.F_MIN_INTERVAL, DdConfigV2.F_MAX_INTERVAL, DdConfigV2.F_RETRY,
            DdConfigV2.F_MESSAGE_KEEP_DAYS, DdConfigV2.F_LOG_KEEP_DAYS,
            DdConfigV2.F_CAPTURE, DdConfigV2.F_RUNTIME_LOG,
            DdConfigV2.F_KEEP_ALIVE_ALIPAY, DdConfigV2.F_KEEP_ALIVE_INTERVAL
        )
    )
)

/** 字段搜索：字段名/编码/说明含关键字（忽略大小写） */
private fun ddFieldMatches(query: String, field: ModelField<*>): Boolean {
    return field.name?.contains(query, ignoreCase = true) == true
        || field.code.contains(query, ignoreCase = true)
        || field.description?.contains(query, ignoreCase = true) == true
}

@Composable
private fun DdGroupFieldsContent(
    activity: MiuixDdGroupFieldsActivity,
    config: DdConfigV2?,
    userId: String?,
    section: DdSection,
    initialQuery: String?
) {
    var refreshKey by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf(initialQuery ?: "") }
    Scaffold(
        topBar = {
            LogTopBar(title = section.label, onBack = { activity.saveAndFinish() })
        },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "搜索",
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            Text(
                                "×",
                                fontSize = 16.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(end = 12.dp).clickable { searchQuery = "" }
                            )
                        }
                    }
                )
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp)
            ) {
                if (config == null) {
                    SmallTitle(text = "无法读取钉钉配置")
                    Text(
                        text = "请先在模块首页授予「所有文件访问权限」，否则无法读写钉钉配置目录。",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    )
                    return@Column
                }

                val query = searchQuery.trim()
                val fields = remember(query, section) {
                    section.codes.mapNotNull { config.get(it) }
                        .filter { query.isEmpty() || ddFieldMatches(query, it) }
                }
                if (query.isNotEmpty() && fields.isEmpty()) {
                    SmallTitle(text = "无匹配字段")
                } else if (fields.isNotEmpty()) {
                    CardColumn {
                        fields.forEach { field ->
                            DdFieldRow(activity, config, field, refreshKey) { refreshKey++ }
                        }
                    }
                }

                // 基础分组末尾：钉钉账号 ↔ 支付宝账号绑定（授权续绑依赖该关联）
                if (section.code == "basic" && "账号绑定".contains(query, ignoreCase = true)) {
                    Spacer(Modifier.height(16.dp))
                    SmallTitle(text = "账号绑定")
                    CardColumn {
                        DdAccountBinding(activity, config)
                    }
                }
                // 运行分组末尾：保活与钉钉切号
                if (section.code == "runtime") {
                    if (query.isEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        SmallTitle(text = "保活")
                        CardColumn {
                            DdKeepAlive(activity)
                        }
                        Spacer(Modifier.height(16.dp))
                        SmallTitle(text = "钉钉切号")
                        CardColumn {
                            DdAccountSwitch()
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

/** 单个字段行：启用开关即时落盘并立即执行一轮，其余字段退出页面时统一落盘 */
@Composable
private fun DdFieldRow(
    activity: MiuixDdGroupFieldsActivity,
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

/** 钉钉账号 ↔ 支付宝账号绑定（用于贴贴到账对账与授权续绑） */
@Composable
private fun DdAccountBinding(activity: MiuixDdGroupFieldsActivity, config: DdConfigV2) {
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

/** 保活：支付宝侧按间隔检查并尝试拉起钉钉 */
@Composable
private fun DdKeepAlive(activity: MiuixDdGroupFieldsActivity) {
    var keepAlive by remember { mutableStateOf(AccountSwitchConfig.isKeepAliveRimetEnabled()) }
    BooleanSwitch("保活钉钉", keepAlive, summary = "钉钉未运行时尝试拉起") {
        AccountSwitchConfig.setKeepAliveRimetEnabled(it)
        keepAlive = it
    }
    var keepAliveInterval by remember {
        mutableFloatStateOf(AccountSwitchConfig.getKeepAliveIntervalMinutes().toFloat())
    }
    SliderModePreference(
        title = "支付宝侧保活检测间隔",
        summary = "支付宝按此间隔检查并尝试拉起钉钉",
        value = keepAliveInterval,
        valueRange = 1f..(24 * 60).toFloat(),
        valueText = "${keepAliveInterval.roundToInt()} 分钟",
        onValueChange = { keepAliveInterval = it },
        onValueChangeFinished = {
            val minutes = keepAliveInterval.roundToInt()
            keepAliveInterval = minutes.toFloat()
            if (!AccountSwitchConfig.setKeepAliveIntervalMinutes(minutes)) {
                ToastUtil.show(activity, "保活间隔保存失败")
            }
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

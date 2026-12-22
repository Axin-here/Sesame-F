package io.github.daqinshihuang.sesame.ui.miuix

import android.content.Context
import android.content.Intent
import android.app.TimePickerDialog
import io.github.daqinshihuang.sesame.ui.HostBridge
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.daqinshihuang.sesame.data.ConfigPreload
import io.github.daqinshihuang.sesame.data.ConfigV2
import io.github.daqinshihuang.sesame.data.GlobalConfigField
import io.github.daqinshihuang.sesame.data.ViewAppInfo
import io.github.daqinshihuang.sesame.data.Model
import io.github.daqinshihuang.sesame.data.ModelField
import io.github.daqinshihuang.sesame.data.ModelGroup
import io.github.daqinshihuang.sesame.data.modelFieldExt.ChoiceModelField
import io.github.daqinshihuang.sesame.data.modelFieldExt.EmptyModelField
import io.github.daqinshihuang.sesame.data.modelFieldExt.IntegerModelField
import io.github.daqinshihuang.sesame.data.modelFieldExt.RiskThrottleModelField
import io.github.daqinshihuang.sesame.data.modelFieldExt.SelectAndCountModelField
import io.github.daqinshihuang.sesame.data.modelFieldExt.SelectAndCountOneModelField
import io.github.daqinshihuang.sesame.data.modelFieldExt.SelectModelField
import io.github.daqinshihuang.sesame.data.modelFieldExt.SelectOneModelField
import io.github.daqinshihuang.sesame.entity.IdAndName
import io.github.daqinshihuang.sesame.entity.KVNode
import io.github.daqinshihuang.sesame.entity.UserEntity
import io.github.daqinshihuang.sesame.util.FileUtil
import io.github.daqinshihuang.sesame.util.JsonUtil
import io.github.daqinshihuang.sesame.util.Log
import io.github.daqinshihuang.sesame.util.StringUtil
import io.github.daqinshihuang.sesame.util.ToastUtil
import io.github.daqinshihuang.sesame.util.idMap.UserIdMap
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Calendar
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MiuixSettingsActivity : MiuixBaseActivity() {

    companion object {
        const val EXTRA_USER_ID = "userId"
    }

    private var userId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        userId = intent.getStringExtra(EXTRA_USER_ID)
        Model.initAllModel()
        ConfigPreload.prepare(userId)
        setAppContent {
            SettingsContent(this, userId)
        }
    }

    override fun onBackPressed() {
        save()
        super.onBackPressed()
    }

    /** 顶部返回按钮与系统返回统一入口：先保存再退出（与三级/四级保持一致）。 */
    fun saveAndFinish() {
        save()
        finish()
    }

    /**
     * 统一落盘入口（二级/三级/四级同款）：无改动直接短路，有改动走 force=true，
     * 免掉 save() 内部的全量序列化比较。
     * <p>写盘失败必须出声，否则改动无声消失。
     */
    fun save() {
        if (!ConfigV2.hasFieldChanges()) return
        if (ConfigV2.save(userId, true)) {
            ToastUtil.show(this, "保存成功！")
            sendRestartIfNeeded()
        } else {
            ToastUtil.show(this, "保存失败，改动未落盘")
        }
    }

    internal fun sendRestartIfNeeded() {
        if (StringUtil.isEmpty(userId)) {
            return
        }
        // 全局配置页没有对应账号：只让宿主重载当前账号配置（全局模式会重新叠加覆盖层）
        if (ConfigV2.isGlobalPage(userId)) {
            HostBridge.send(this, "reloadConfig", null, null, false)
            return
        }
        HostBridge.send(this, "restart", userId, null, false)
    }

    /** 打开搜索命中：选择型进四级编辑页，其余进三级页并把字段名当搜索词带过去 */
    internal fun openFieldHit(hit: FieldHit) {
        if (hit.field.type in SELECTION_FIELD_TYPES) {
            startActivity(
                Intent(this, MiuixSelectionEditActivity::class.java).apply {
                    putExtra(MiuixSelectionEditActivity.EXTRA_USER_ID, userId)
                    putExtra(MiuixSelectionEditActivity.EXTRA_GROUP_CODE, hit.groupCode)
                    putExtra(MiuixSelectionEditActivity.EXTRA_FIELD_CODE, hit.field.code)
                    putExtra(MiuixSelectionEditActivity.EXTRA_MODEL_CODE, hit.modelCode)
                }
            )
        } else {
            startActivity(
                Intent(this, MiuixGroupFieldsActivity::class.java).apply {
                    putExtra(MiuixGroupFieldsActivity.EXTRA_USER_ID, userId)
                    putExtra(MiuixGroupFieldsActivity.EXTRA_GROUP_CODE, hit.groupCode)
                    putExtra(MiuixGroupFieldsActivity.EXTRA_SEARCH_QUERY, hit.field.name ?: hit.field.code)
                }
            )
        }
    }
}

private val TIME_LIST_CODES = setOf("execAtTimeList", "wakenAtTimeList", "accountSwitchScheduleTimes")
private val TIME_WINDOW_CODES = setOf("accountSwitchLockWindow", "allowRunTime", "runTimeWindow")

private fun showTimePicker(context: Context, initial: String, onPicked: (String) -> Unit) {
    val digits = initial.filter(Char::isDigit)
    val hour = digits.take(2).toIntOrNull()?.coerceIn(0, 23)
        ?: Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val minute = digits.drop(2).take(2).toIntOrNull()?.coerceIn(0, 59)
        ?: Calendar.getInstance().get(Calendar.MINUTE)
    TimePickerDialog(context, { _, pickedHour, pickedMinute ->
        onPicked("%02d%02d".format(Locale.US, pickedHour, pickedMinute))
    }, hour, minute, true).show()
}

@Composable
private fun TimeListEditor(
    times: List<String>,
    onChange: (List<String>) -> Unit
) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        times.forEachIndexed { index, time ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(text = time, modifier = Modifier.weight(1f), color = MiuixTheme.colorScheme.onBackground)
                TextButton(text = "删除", onClick = {
                    onChange(times.toMutableList().also { it.removeAt(index) })
                })
            }
        }
        TextButton(text = "添加时间", onClick = {
            showTimePicker(context, times.lastOrNull().orEmpty()) { picked ->
                if (picked !in times) onChange((times + picked).sorted())
            }
        })
    }
}

@Composable
private fun TimeWindowEditor(
    context: Context,
    start: String,
    end: String,
    onChange: (String, String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        TextButton(text = "开始时间：${start.ifBlank { "请选择" }}", onClick = {
            showTimePicker(context, start) { picked -> onChange(picked, end) }
        })
        TextButton(text = "结束时间：${end.ifBlank { "请选择" }}", onClick = {
            showTimePicker(context, end) { picked -> onChange(start, picked) }
        })
    }
}

/** 导出文件名：用户名v版本号.MMdd[-当日递增序号]-[用户ID]-config_v2.json */
private fun configExportFileName(context: Context, userId: String?): String {
    val user = userId?.let { uid ->
        UserIdMap.get(uid) ?: try {
            val body = FileUtil.readFromFile(FileUtil.getSelfIdFile(uid))
            if (body.isEmpty()) null
            else JsonUtil.parseObject(body, UserEntity.UserDto::class.java)?.toEntity()
        } catch (t: Throwable) {
            Log.printStackTrace(t)
            null
        }
    }
    val rawName = user?.showName?.takeIf { it.isNotBlank() }
        ?: user?.account?.takeIf { it.isNotBlank() }
        ?: "默认"
    val userName = rawName.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "默认" }
    val date = SimpleDateFormat("MMdd", Locale.ROOT).format(Date())
    // 同一天导出多项配置时，从第二份起在日期后添加 -1、-2…，避免重名且保留时间顺序。
    val prefs = context.getSharedPreferences("config_export_names", Context.MODE_PRIVATE)
    val sequenceKey = "sequence_$date"
    val sequence = prefs.getInt(sequenceKey, 0)
    prefs.edit().putInt(sequenceKey, sequence + 1).apply()
    val sequenceSuffix = if (sequence == 0) "" else "-$sequence"
    val accountId = userId ?: "默认"
    return "${userName}v${ViewAppInfo.getAppVersion()}.$date$sequenceSuffix-[$accountId]-config_v2.json"
}

@Composable
fun SettingsContent(activity: MiuixSettingsActivity, userId: String?) {
    val context = LocalContext.current
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    // 导出前由弹窗决定是否带上任务黑名单；默认带上，保持与以前一致的行为
    var exportWithBlackList by remember { mutableStateOf(true) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) {
            val file = ConfigPreload.getConfigFile(userId)
            try {
                var text = file.readText()
                if (!exportWithBlackList) {
                    text = ConfigV2.withoutTaskBlackList(text)
                }
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(text.toByteArray(Charsets.UTF_8))
                }
                ToastUtil.show(
                    context,
                    if (exportWithBlackList) "导出成功（含任务黑名单）" else "导出成功（不含任务黑名单）"
                )
            } catch (e: Exception) {
                ToastUtil.show(context, "导出失败！")
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val file = ConfigPreload.getConfigFile(userId)
            try {
                val text = context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
                // 必须是合法的 config_v2（顶层含 modelFieldsMap）：只验 JSON 语法挡不住误选其它 JSON
                if (text.isNullOrBlank()) throw IllegalArgumentException("empty config")
                val node = JsonUtil.toNode(text) as? com.fasterxml.jackson.databind.JsonNode
                if (node?.has("modelFieldsMap") != true) throw IllegalArgumentException("not a config_v2 json")
                // 覆盖前先备份现有配置：即时快照与每日滚动备份各自独立
                FileUtil.backupConfigV2BeforeWrite(userId ?: "")
                FileUtil.backupConfigV2WithRolling(if (StringUtil.isEmpty(userId)) "默认" else userId!!)
                if (!FileUtil.write2File(text, file)) throw IllegalStateException("write config failed")
                Model.initAllModel()
                ConfigPreload.prepare(userId)
                // 两个进程的可用主目录可能不同，先把整包推给宿主；宿主写入完成后会按本次
                // 导入请求重载并执行，不再要求用户回首页重进，也不会抢在落盘前读取旧配置。
                val appContext = context.applicationContext
                val targetUserId = userId
                Thread({
                    val execute = !StringUtil.isEmpty(targetUserId)
                    val pushed = HostBridge.pushConfigNow(appContext, targetUserId, execute)
                    activity.runOnUiThread {
                        ToastUtil.show(
                            context,
                            if (pushed) "导入成功，正在支付宝中生效"
                            else "配置已保存，但支付宝未响应；请确认支付宝正在运行后重新导入"
                        )
                    }
                }, "Sesame-ImportSync").start()
            } catch (e: Exception) {
                ToastUtil.show(context, "导入失败！")
            }
        }
    }

    // ============ 二级:分组目录 ============
    // 全局字段搜索：搜到任意分组下的配置项，直接跳到可编辑处，
    // 免去「进分组→进三级页→再搜一次」的来回切换（如清理各模块黑名单）
    var searchQuery by remember { mutableStateOf("") }
    val query = searchQuery.trim()
    // 命中项连同归属一起攒好，用于结果行显示与跳转
    val hits = remember(query) {
        if (query.isEmpty()) emptyList() else buildFieldHits(query)
    }
    // 搜索默认收起，只在右上角留图标；展开后顶栏整体换成「返回 + 搜索框」，与日志页一致
    var searchExpanded by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            if (searchExpanded) {
                SearchTopBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    // 这里是「分组目录」，收起搜索就该回到完整目录，不像列表页那样保留过滤
                    onCollapse = {
                        searchExpanded = false
                        searchQuery = ""
                    }
                )
            } else {
                LogTopBar(
                    title = if (ConfigV2.isGlobalPage(userId)) "全局配置" else "配置设置",
                    onBack = { activity.saveAndFinish() },
                    onImport = { importLauncher.launch("*/*") },
                    onExport = { showExportDialog = true },
                    onClear = { showDeleteDialog = true },
                    actions = {
                        top.yukonga.miuix.kmp.basic.IconButton(onClick = { searchExpanded = true }) {
                            top.yukonga.miuix.kmp.basic.Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "展开搜索",
                                tint = MiuixTheme.colorScheme.onBackground
                            )
                        }
                    }
                )
            }
        },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            if (query.isNotEmpty()) {
                // ============ 搜索结果 ============
                if (hits.isEmpty()) {
                    SmallTitle(text = "无匹配字段")
                } else {
                    // 标题里已是「分组 | 字段名」，summary 再给模型名，两者合起来足以区分同名字段
                    CardColumn {
                        hits.forEach { hit ->
                            ArrowPreference(
                                title = hit.field.name ?: hit.field.code,
                                summary = hit.modelName,
                                onClick = { activity.openFieldHit(hit) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            } else {
                // ============ 全局配置开关（仅真实账号）============
                if (!StringUtil.isEmpty(userId) && !ConfigV2.isGlobalPage(userId)) {
                    var globalMode by remember(userId) {
                        mutableStateOf(io.github.daqinshihuang.sesame.data.AppConfig.isGlobalConfigMode(userId))
                    }
                    CardColumn {
                        BooleanSwitch(
                            "使用全局配置",
                            globalMode,
                            summary = "开启后本账号以账号配置为底，叠加全局配置里改过的项目"
                        ) {
                            globalMode = it
                            io.github.daqinshihuang.sesame.data.AppConfig.setGlobalConfigMode(userId!!, it)
                            // 重新加载：全局模式要叠加覆盖层，账号模式要恢复账号自己的值
                            ConfigV2.load(userId)
                            ConfigPreload.prepare(userId)
                            activity.sendRestartIfNeeded()
                            ToastUtil.show(context, if (it) "已切换为全局配置" else "已切换为账号配置")
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                // ============ 配置分组目录 ============
                CardColumn {
                    ModelGroup.values().forEach { g ->
                        if (Model.getGroupModelConfig(g).isNotEmpty()) {
                            ArrowPreference(
                                title = g.getName(),
                                onClick = {
                                    activity.startActivity(
                                        Intent(activity, MiuixGroupFieldsActivity::class.java).apply {
                                            putExtra(MiuixGroupFieldsActivity.EXTRA_USER_ID, userId)
                                            putExtra(MiuixGroupFieldsActivity.EXTRA_GROUP_CODE, g.name)
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (showExportDialog) {
                ConfirmDialog(
                    title = "导出配置",
                    text = "任务黑名单记录的是「哪些任务不做」。导入到别的账号后会沿用同一份跳过名单，可能一导入就跳过大量任务；只想迁移开关与参数时选「不含黑名单」。",
                    confirmText = "含黑名单",
                    onConfirm = {
                        showExportDialog = false
                        exportWithBlackList = true
                        exportLauncher.launch(configExportFileName(context, userId))
                    },
                    secondaryText = "不含黑名单",
                    onSecondary = {
                        showExportDialog = false
                        exportWithBlackList = false
                        exportLauncher.launch(configExportFileName(context, userId))
                    },
                    onDismiss = { showExportDialog = false }
                )
            }

            if (showDeleteDialog) {
                ConfirmDialog(
                    title = "警告",
                    text = "确认删除该配置？",
                    onConfirm = {
                        showDeleteDialog = false
                        if (ConfigPreload.getConfigFile(userId).let { io.github.daqinshihuang.sesame.util.FileUtil.deleteFile(it) }) {
                            ToastUtil.show(context, "配置删除成功")
                        }
                        activity.finish()
                    },
                    onDismiss = { showDeleteDialog = false }
                )
            }
        }
    }

}

/** 可在四级页编辑的字段类型（与三级页的分派保持一致） */
private val SELECTION_FIELD_TYPES = setOf("SELECT", "SELECT_ONE", "SELECT_AND_COUNT", "SELECT_AND_COUNT_ONE")

/** 一条搜索命中：字段本身 + 它所属的分组与模型（跳转与展示都需要） */
internal data class FieldHit(
    val groupCode: String,
    val modelCode: String,
    val modelName: String,
    val field: ModelField<*>
)

/**
 * 在全部模块的可见字段里搜关键字。
 * <p>可见性沿用三级页判据（父字段未激活则不可见），保证搜到的字段点进去能看到。
 */
private fun buildFieldHits(query: String): List<FieldHit> {
    val result = ArrayList<FieldHit>()
    ModelGroup.values().forEach { group ->
        Model.getGroupModelConfig(group).values.forEach { modelConfig ->
            val visible = modelConfig.fields.values.filter { it.isVisible(modelConfig) }
            visible.forEach { field ->
                if (fieldMatchesSearch(query, field)) {
                    result.add(
                        FieldHit(
                            groupCode = group.name,
                            modelCode = modelConfig.getCode(),
                            modelName = modelConfig.name ?: "",
                            field = field
                        )
                    )
                }
            }
        }
    }
    return result
}

/**
 * 配置字段编辑项（原地展开编辑）。变更只调 setObjectValue() 写内存，落盘交给页面退出流程，
 * 否则每次拨开关、每次提交输入都要做一次全量序列化 + 写盘 + 备份检查。
 *
 * @param onGlobalChanged 全局字段（切号等）改动时的回调：这类字段的值已经即时写进公共配置文件，
 *   不走账号配置的落盘流程，页面需要单独提示"已保存"。
 * @param refreshKey 变化时强制重算摘要。字段值存在文件里而不是 Compose 状态里，
 *   改完之后摘要不会自己刷新，调用方把版本号传进来即可触发重算。
 */
@Composable
fun FieldItem(
    field: ModelField<*>,
    onFieldChanged: (() -> Unit)? = null,
    onGlobalChanged: (() -> Unit)? = null,
    refreshKey: Int = 0
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        FieldItemBody(field, onFieldChanged, onGlobalChanged, refreshKey)
        // 字段说明统一在这里渲染；BOOLEAN 的说明由 SwitchPreference(summary) 承载，不重复
        val description = field.description
        if (field.type != "BOOLEAN" && !description.isNullOrBlank()) {
            Text(
                text = description,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
            )
        }
    }
}

@Composable
private fun FieldItemBody(
    field: ModelField<*>,
    onFieldChanged: (() -> Unit)? = null,
    onGlobalChanged: (() -> Unit)? = null,
    refreshKey: Int = 0
) {
    // 用字段名唯一标识展开状态，避免 LazyColumn 复用导致错位
    val fieldKey = "${field.type}:${field.name}"
    var expanded by remember { mutableStateOf(false) }
    var expandedFieldKey by remember { mutableStateOf<String?>(null) }
    // 全局字段（切号等）值存在公共配置文件里：改动即时落盘，不进账号配置
    val globalField = field as? GlobalConfigField
    // 全局字段改动：写公共文件 + 通知页面（账号配置的落盘流程看不到这类改动）
    fun applyGlobal(value: Any?) {
        globalField?.applyGlobalValue(value)
        onGlobalChanged?.invoke()
        onFieldChanged?.invoke()
    }
    when {
        // 秒杀静默：状态由静默记录驱动，开关不接受手动切换
        field.type == "BOOLEAN" && field.code == "memberSecKillSilence" -> {
            val context = LocalContext.current
            // 以静默记录为准：记录过期（7 天已过）时开关自动回到关闭
            var silent by remember(field.code, refreshKey) {
                mutableStateOf(io.github.daqinshihuang.sesame.model.task.antMember.MemberExchangeGuard.isSilenced())
            }
            var taps by remember(field.code) { mutableStateOf(0) }
            var lastTapAt by remember(field.code) { mutableStateOf(0L) }
            var showCode by remember(field.code) { mutableStateOf(false) }
            SwitchPreference(
                title = field.name ?: "",
                summary = if (silent)
                    "已静默：" + io.github.daqinshihuang.sesame.model.task.antMember.MemberExchangeGuard.remainDays() + " 天内暂停积分秒杀"
                else "未静默：秒杀成功后自动开启",
                checked = silent,
                onCheckedChange = {
                    // 开关本身不接受手动切换，点击只累计次数；间隔超过 5 秒重新计数
                    val now = System.currentTimeMillis()
                    taps = if (now - lastTapAt > 5_000L) 1 else taps + 1
                    lastTapAt = now
                    if (taps >= 10) {
                        taps = 0
                        showCode = true
                    }
                }
            )
            if (showCode) {
                InputCodeDialog(
                    title = "解除秒杀静默",
                    hint = "授权码",
                    onDismiss = { showCode = false },
                    onConfirm = { code ->
                        if (io.github.daqinshihuang.sesame.model.task.antMember.MemberExchangeGuard
                                .unlockWithCode(code)
                        ) {
                            silent = false
                            field.setObjectValue(false)
                            onFieldChanged?.invoke()
                            ToastUtil.show(context, "已解除秒杀静默")
                        } else {
                            ToastUtil.show(context, "授权码不正确")
                        }
                        showCode = false
                    }
                )
            }
        }

        field.type == "BOOLEAN" -> {
            // 以字段编码为 key：行被复用/重排时不要沿用上一个字段的勾选状态
            var checked by remember(field.code) { mutableStateOf(field.value as? Boolean ?: false) }
            SwitchPreference(
                title = field.name ?: "",
                summary = field.description,
                checked = checked,
                onCheckedChange = {
                    checked = it
                    if (globalField != null) applyGlobal(it) else field.setObjectValue(it)
                    onFieldChanged?.invoke()
                }
            )
        }

        field.type in listOf("INTEGER", "MULTIPLY_INTEGER") -> {
            val imf = field as? IntegerModelField
            val lowerLimit = imf?.minLimit
            val maxLimit = imf?.maxLimit
            val current = (field as? IntegerModelField.MultiplyIntegerModelField)?.getConfigValue()?.toInt()
                ?: (field.value as? Int ?: 0)
            // 未声明边界的数值项同样使用滑块；给出通用可调区间，并容纳已有的较大配置值。
            val rangeStart = lowerLimit ?: minOf(0, current)
            val rangeEnd = maxLimit ?: maxOf(0, current, rangeStart + 1000)
            var sliderValue by remember(field.code, refreshKey) {
                mutableFloatStateOf(current.coerceIn(rangeStart, rangeEnd).toFloat())
            }
            SliderModePreference(
                title = field.name ?: "",
                summary = if (lowerLimit != null && lowerLimit < 0) "-1 表示按最大额度" else null,
                value = sliderValue,
                valueRange = rangeStart.toFloat()..rangeEnd.toFloat(),
                valueText = sliderValue.roundToInt().toString(),
                onValueChange = { sliderValue = it },
                onValueChangeFinished = {
                    val value = sliderValue.roundToInt().coerceIn(rangeStart, rangeEnd)
                    sliderValue = value.toFloat()
                    if (globalField != null) {
                        applyGlobal(value.toString())
                    } else {
                        field.setConfigValue(value.toString())
                        onFieldChanged?.invoke()
                    }
                }
            )
        }

        field.type in listOf("STRING", "TEXT") && field.code in TIME_WINDOW_CODES -> {
            val context = LocalContext.current
            val raw = field.configValue.orEmpty()
            val parts = raw.split('-').map { it.trim() }
            var start by remember(field.code, refreshKey) { mutableStateOf(parts.getOrNull(0).orEmpty()) }
            var end by remember(field.code, refreshKey) { mutableStateOf(parts.getOrNull(1).orEmpty()) }
            if (expandedFieldKey != fieldKey) {
                expanded = false
                expandedFieldKey = null
            }
            ArrowPreference(
                title = field.name ?: "",
                summary = if (start.isNotBlank() && end.isNotBlank()) "$start - $end" else "未设置",
                onClick = { expanded = !expanded; expandedFieldKey = fieldKey }
            )
            if (expanded) {
                TimeWindowEditor(
                    context = context,
                    start = start,
                    end = end,
                    onChange = { newStart, newEnd ->
                        start = newStart
                        end = newEnd
                        val value = if (newStart.isNotBlank() && newEnd.isNotBlank()) "$newStart-$newEnd" else ""
                        if (globalField != null) applyGlobal(value) else field.setObjectValue(value)
                        onFieldChanged?.invoke()
                    }
                )
            }
        }

        field.type in listOf("STRING", "TEXT") -> {
            if (expandedFieldKey != fieldKey) {
                expanded = false
                expandedFieldKey = null
            }
            ArrowPreference(
                title = field.name ?: "",
                // 锁定时段留空代表「不限时段」，直接显示空串会让人以为是没读到配置
                summary = field.configValue?.takeIf { it.isNotBlank() }
                    ?: if (field.code == "accountSwitchLockWindow") "未设置（全天可切号）" else "",
                onClick = {
                    expanded = !expanded
                    expandedFieldKey = fieldKey
                }
            )
            if (expanded) {
                var text by remember { mutableStateOf(field.configValue ?: "") }
                Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp).padding(horizontal = 16.dp)) {
                    TextField(
                        value = text,
                        onValueChange = {
                            text = it
                            if (globalField != null) {
                                applyGlobal(it)
                            } else {
                                field.setObjectValue(it)
                            }
                            onFieldChanged?.invoke()
                        },
                        label = "",
                        colors = liquidTextFieldColors(),
                    )
                }
            }
        }

        field.type == "READ_TEXT" || field.type == "URL_TEXT" -> {
            ArrowPreference(title = field.name ?: "", summary = field.configValue)
        }

        field.type == "ACCOUNT_LIST" -> {
            // 账号顺序有专门的编辑页（上下移动 + 保存）
            val context = LocalContext.current
            ArrowPreference(
                title = field.name ?: "",
                summary = field.configValue,
                onClick = {
                    context.startActivity(Intent(context, MiuixAccountOrderActivity::class.java))
                }
            )
        }

        field.type in listOf("SELECT", "SELECT_ONE", "SELECT_AND_COUNT", "SELECT_AND_COUNT_ONE") -> {} // 由 GroupFieldsPage 处理
        field.type == "EMPTY" -> {
            val emf = field as? EmptyModelField
            ArrowPreference(title = field.name ?: "", onClick = { emf?.clickRunner?.run() })
        }

        field.type == "RISK_THROTTLE" -> {
            val rtf = field as? RiskThrottleModelField
            val context = LocalContext.current
            // 当前档位实时读取：调整后立刻刷新标题里的「当前 Lx」
            var level by remember(field.code) { mutableStateOf(rtf?.currentLevel ?: 0) }
            if (expandedFieldKey != fieldKey) {
                expanded = false
                expandedFieldKey = null
            }
            ArrowPreference(
                title = "${field.name}（当前 L$level）",
                summary = if (level > 0) {
                    (0 until level).joinToString("、") { "L$it" } + " 可调整"
                } else "当前满速，无需结束风控",
                onClick = {
                    expanded = !expanded
                    expandedFieldKey = fieldKey
                }
            )
            if (expanded) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    if (level <= 0) {
                        Text(
                            text = "当前未被降速，无需操作。",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    } else {
                        // 只允许往下降：当前 L3 列出 0/1/2，当前 L2 列出 0/1，点选即生效
                        (0 until level).forEach { target ->
                            RadioButtonPreference(
                                title = when (target) {
                                    0 -> "L0 恢复满速"
                                    1 -> "L1 轻度降速（间隔×1.5、批量3、重试1次）"
                                    else -> "L2 中度降速（间隔×2.5、批量2、不重试、跳过剩余好友）"
                                },
                                selected = false,
                                onClick = {
                                    val applied = rtf?.applyLevel(target) ?: target
                                    // 本进程改的是共享目录里的降档文件，宿主内存中的档位要经控制通道同步降，
                                    // 否则本轮收能量仍按旧档位执行
                                    HostBridge.send(
                                        context, "forestThrottle",
                                        rtf?.uid, null, target.toString(), false

                                    )
                                    level = rtf?.currentLevel ?: applied
                                    expanded = false
                                    ToastUtil.show(
                                        context,
                                        if (applied <= target) "已调整为 L$applied"
                                        else "当前已是 L$applied，未做调整"
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        field.type == "LIST" && field.code in TIME_LIST_CODES -> {
            val context = LocalContext.current
            val initial = (field.value as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }
                ?: emptyList()
            var times by remember(field.code, refreshKey) { mutableStateOf(initial) }
            if (expandedFieldKey != fieldKey) {
                expanded = false
                expandedFieldKey = null
            }
            ArrowPreference(
                title = field.name ?: "",
                summary = times.joinToString(",").ifBlank { "未设置" },
                onClick = {
                    expanded = !expanded
                    expandedFieldKey = fieldKey
                }
            )
            if (expanded) {
                TimeListEditor(
                    times = times,
                    onChange = { updated ->
                        times = updated
                        if (globalField != null) applyGlobal(updated) else field.setObjectValue(updated)
                        onFieldChanged?.invoke()
                    }
                )
            }
        }

        field.type == "LIST" -> {
            val list = (field.value as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
            if (expandedFieldKey != fieldKey) {
                expanded = false
                expandedFieldKey = null
            }
            ArrowPreference(
                title = field.name ?: "",
                summary = list.joinToString(","),
                onClick = {
                    expanded = !expanded
                    expandedFieldKey = fieldKey
                }
            )
            if (expanded) {
                var text by remember { mutableStateOf(list.joinToString("\n")) }
                Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp).padding(horizontal = 16.dp)) {
                    TextField(
                        value = text,
                        onValueChange = { input ->
                            text = input
                            val lines = input.lines().map { it.trim() }.filter { it.isNotEmpty() }
                            if (globalField != null) {
                                applyGlobal(lines)
                            } else {
                                field.setObjectValue(lines)
                            }
                            onFieldChanged?.invoke()
                        },
                        label = "",
                        singleLine = false,
                        maxLines = 8,
                        colors = liquidTextFieldColors(),
                    )
                }
            }
        }

        field.type == "CHOICE" -> {
            val cmf = field as? ChoiceModelField
            val choiceArray = cmf?.expandKey ?: emptyArray()
            val current = field.value as? Int ?: 0
            if (expandedFieldKey != fieldKey) {
                expanded = false
                expandedFieldKey = null
            }
            ArrowPreference(
                title = field.name ?: "",
                summary = choiceArray.getOrNull(current),
                onClick = {
                    expanded = !expanded
                    expandedFieldKey = fieldKey
                }
            )
            if (expanded) {
                var sel by remember { mutableStateOf(current) }
                Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    choiceArray.forEachIndexed { index, opt ->
                        // 点选即生效（不再需要保存按钮）
                        RadioButtonPreference(
                            title = opt,
                            selected = sel == index,
                            onClick = {
                                sel = index
                                if (globalField != null) {
                                    applyGlobal(index)
                                } else {
                                    field.setObjectValue(index)
                                }
                                onFieldChanged?.invoke()
                            }
                        )
                    }
                }
            }
        }

        else -> {
            Text(text = field.name ?: "", color = MiuixTheme.colorScheme.onBackground)
        }
    }
}

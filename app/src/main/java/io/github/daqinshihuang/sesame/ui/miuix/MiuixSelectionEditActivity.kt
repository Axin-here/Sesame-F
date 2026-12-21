package io.github.daqinshihuang.sesame.ui.miuix

import android.content.Intent
import io.github.daqinshihuang.sesame.ui.HostBridge
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.daqinshihuang.sesame.data.ConfigV2
import io.github.daqinshihuang.sesame.data.Model
import io.github.daqinshihuang.sesame.data.ModelField
import io.github.daqinshihuang.sesame.data.ModelFields
import io.github.daqinshihuang.sesame.data.modelFieldExt.SelectAndCountModelField
import io.github.daqinshihuang.sesame.data.modelFieldExt.SelectAndCountOneModelField
import io.github.daqinshihuang.sesame.data.modelFieldExt.IntegerModelField
import io.github.daqinshihuang.sesame.data.modelFieldExt.SelectModelField
import io.github.daqinshihuang.sesame.data.modelFieldExt.SelectOneModelField
import io.github.daqinshihuang.sesame.entity.IdAndName
import io.github.daqinshihuang.sesame.entity.KVNode
import io.github.daqinshihuang.sesame.entity.MemberBenefit
import io.github.daqinshihuang.sesame.util.Log
import io.github.daqinshihuang.sesame.util.MessageUtil
import io.github.daqinshihuang.sesame.util.ToastUtil
import io.github.daqinshihuang.sesame.util.idMap.CooperationIdMap
import io.github.daqinshihuang.sesame.util.idMap.MemberBenefitIdMap
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/** 选填编辑页（四级）：编辑 SELECT* 类型字段，Intent 传入 userId/groupCode/fieldCode/modelCode */
class MiuixSelectionEditActivity : MiuixBaseActivity() {

    companion object {
        const val EXTRA_USER_ID = "userId"
        const val EXTRA_GROUP_CODE = "groupCode"
        const val EXTRA_FIELD_CODE = "fieldCode"
        const val EXTRA_MODEL_CODE = "modelCode"
    }

    private var userId: String? = null
    private var groupCode: String? = null
    private var fieldCode: String? = null
    private var modelCode: String? = null

    /** 顶部返回与系统返回键都先调用它再退出，避免 dirty 变更因直接 finish 而丢失 */
    internal var saveHandler: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        userId = intent.getStringExtra(EXTRA_USER_ID)
        groupCode = intent.getStringExtra(EXTRA_GROUP_CODE)
        fieldCode = intent.getStringExtra(EXTRA_FIELD_CODE)
        modelCode = intent.getStringExtra(EXTRA_MODEL_CODE)
        // 系统返回键也走「先保存再退出」；用 OnBackPressedDispatcher 取代已废弃的 onBackPressed 重写
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                saveAndFinish()
            }
        })
        // 合种列表的条目由宿主进程写入文件，App 进程内存里没有：
        // 进入本页时重载一次，才能看到刚刷新出来的合种。
        if (fieldCode == "cooperateWaterList" || fieldCode == "cooperateWaterTotalLimitList") {
            CooperationIdMap.load(userId ?: "")
        }
        setAppContent {
            val modelCodeVal = modelCode
            val fieldCodeVal = fieldCode
            if (fieldCodeVal != null && modelCodeVal != null) {
                @Suppress("UNCHECKED_CAST")
                val field = (ConfigV2.INSTANCE.getModelFields(modelCodeVal) as? ModelFields)?.get(fieldCodeVal) as? ModelField<*>
                if (field != null) {
                    SelectionEditContent(
                        activity = this,
                        field = field,
                        modelCode = modelCodeVal,
                        userId = userId
                    )
                } else {
                    top.yukonga.miuix.kmp.basic.Text("字段不存在: $fieldCodeVal")
                }
            } else {
                top.yukonga.miuix.kmp.basic.Text("缺少参数")
            }
        }
    }

    /** 顶部返回按钮与系统返回统一入口：先保存再退出。 */
    fun saveAndFinish() {
        saveHandler?.invoke()
        finish()
    }
}

@Composable
fun SelectionEditContent(
    activity: MiuixSelectionEditActivity,
    field: ModelField<*>,
    modelCode: String,
    userId: String?
) {
    // 始终以 ConfigV2.INSTANCE 中的实时字段读取当前值，
    // 避免传入引用与单例不一致时读不到已保存的勾选。
    val liveField = ConfigV2.INSTANCE.getModelFields(modelCode)?.get(field.code) ?: field
    val single = liveField.type == "SELECT_ONE" || liveField.type == "SELECT_AND_COUNT_ONE"
    // 所有 SELECT_AND_COUNT 类型字段都带"数量/次数"语义，统一显示次数编辑（滑块），
    // 例如小鸡乐园兑奖、帮喂小鸡、送麦子等"请填写X次数(每日)"字段。
    val withCount = liveField.type == "SELECT_AND_COUNT"
    // withCount 字段的新勾选项默认值取字段数值下限（合种浇水=0、浇水好友=1）；非 withCount 维持 1 不变，避免影响其它列表
    val defaultCount = if (withCount) ((liveField as? SelectAndCountModelField)?.valueRangeMin?.toInt() ?: 1) else 1
    // 合种列表的候选项来自宿主进程查到的合种数据，App 进程拿不到，需要手动触发刷新
    val isCooperateList = liveField.code == "cooperateWaterList" || liveField.code == "cooperateWaterTotalLimitList"
    // 会员权益库同样由宿主进程拉取：列表为空时给一个手动刷新入口，不必等到第二天任务
    val isMemberBenefitList = liveField.code == "memberPointExchangeBenefitList" ||
        liveField.code == "memberPointExchangeExtraList"

    @Suppress("UNCHECKED_CAST")
    val smf = when {
        liveField.type == "SELECT" -> liveField as? SelectModelField
        liveField.type == "SELECT_ONE" -> liveField as? SelectOneModelField
        liveField.type == "SELECT_AND_COUNT" -> liveField as? SelectAndCountModelField
        liveField.type == "SELECT_AND_COUNT_ONE" -> liveField as? SelectAndCountOneModelField
        else -> null
    }

    // 选项列表与初始勾选只在进入页面时解析一次（remember 键为不变量）：
    // getExpandValue() 走 AlipayUser::getList 时是「遍历全部好友 + 逐个 new 对象」的 O(n) 分配，
    // 若每次重组都执行，还会让下游 filteredOptions 的 remember(options, ...) 缓存永久失效。
    val initialState = remember(modelCode, field.code) {
        @Suppress("UNCHECKED_CAST")
        val baseOptions: List<IdAndName> = (smf?.expandValue ?: emptyList<Any>()) as List<IdAndName>
        val v = liveField.value
        val ids: Set<String> = when {
            liveField.type == "SELECT" -> (v as? Set<*>)?.mapNotNull { it?.toString() }?.toSet() ?: emptySet()
            liveField.type == "SELECT_ONE" -> {
                val sv = v as? String
                if (sv != null && sv.isNotEmpty()) setOf(sv) else emptySet()
            }
            liveField.type == "SELECT_AND_COUNT_ONE" -> {
                // value 是 KVNode<String, Integer>，取 key
                val key = (v as? KVNode<*, *>)?.key?.toString()
                if (key != null && key.isNotEmpty()) setOf(key) else emptySet()
            }
            else -> {
                // SELECT_AND_COUNT：value 是 Map<String, Integer>，取 key 集合
                (v as? Map<*, *>)?.keys?.mapNotNull { it?.toString() }?.toSet() ?: emptySet()
            }
        }
        val initialCounts: Map<String, Int> = when {
            withCount -> (v as? Map<*, *>)
                ?.mapValues { (_, value) -> (value as? Int) ?: defaultCount }
                ?.mapKeys { (k, _) -> k as? String ?: "" }
                ?.filterKeys { it in ids } ?: emptyMap()
            liveField.type == "SELECT_AND_COUNT_ONE" -> {
                val kv = v as? KVNode<*, *>
                val key = kv?.key?.toString()
                val count = (kv?.value as? Int) ?: 1
                if (key != null && key.isNotEmpty()) mapOf(key to count) else emptyMap()
            }
            else -> emptyMap()
        }
        // 权益列表默认只提供限量商品，但手动添加的商品没有开抢整点。
        // 已从完整权益库勾选的商品必须补回候选，否则返回再进时商品仍在兑换配置里，页面却看不到。
        val options = if (liveField.code == "memberPointExchangeBenefitList" && ids.isNotEmpty()) {
            val existingIds = baseOptions.mapTo(mutableSetOf()) { it.id }
            baseOptions + MemberBenefit.getAllList().filter { it.id in ids && it.id !in existingIds }
        } else {
            baseOptions
        }
        Triple(options, ids, initialCounts)
    }
    // 手动添加的条目（目前仅会员权益库）：追加进候选列表并自动勾选，退出时随勾选一起落盘
    var manualOptions by remember { mutableStateOf(listOf<IdAndName>()) }
    var removedBenefitIds by remember { mutableStateOf(setOf<String>()) }
    val options = (initialState.first.filter { initial ->
        manualOptions.none { manual -> manual.id == initial.id }
    } + manualOptions).filterNot { it.id in removedBenefitIds }
    val selectedIds = initialState.second
    val initialCounts = initialState.third

    // 黑名单来源标注（id -> "（手动）"/"（默认）"/"（自动）"/"（自动·永久）"）：进入页面时算一次，
    // 避免在列表渲染循环里逐项查表。非黑名单字段反查不到目标，标注为空。
    // 注意：候选项里含"从未拉黑"的任务，所以"手动"只标注**确实在黑名单里**的（进入页面时的选中集），
    // 否则会把未拉黑的候选项全标成手动。
    val blackListMarks: Map<String, String> = remember(modelCode, field.code, selectedIds) {
        val target = MessageUtil.autoBlackListTarget(field.code) ?: return@remember emptyMap()
        options.mapNotNull { opt ->
            when (MessageUtil.blackListOrigin(target[0], field.code, opt.id)) {
                MessageUtil.ORIGIN_AUTO_PERMANENT -> opt.id to "（自动·永久）"
                MessageUtil.ORIGIN_AUTO -> opt.id to "（自动）"
                MessageUtil.ORIGIN_PRESET -> opt.id to "（默认）"
                else -> if (opt.id in selectedIds) opt.id to "（手动）" else null
            }
        }.toMap()
    }

    // 诊断日志只写一次：放在 Composable 主体会导致每次重组都做 O(n) 的 value.toString() 并入队写盘。
    LaunchedEffect(Unit) {
        Log.i("SelectionEdit", "Entry: field=${liveField.code}, type=${liveField.type}, value=${liveField.value}, selectedIds=$selectedIds")
    }

    var sel by remember { mutableStateOf(selectedIds) }
    var counts by remember {
        mutableStateOf(selectedIds.associateWith { initialCounts[it] ?: defaultCount })
    }
    var searchQuery by remember { mutableStateOf("") }
    var dirty by remember { mutableStateOf(false) }
    // 会员商品沿用账号行的左滑交互：同一时间只展开一行，点击删除后再确认
    var revealedBenefitId by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<IdAndName?>(null) }

    val filteredOptions = remember(options, searchQuery) {
        if (searchQuery.isBlank()) options
        else options.filter { it.name.contains(searchQuery, ignoreCase = true) || it.id.contains(searchQuery) }
    }

    // 选中项自动置顶
    val sortedOptions = remember(filteredOptions, sel) {
        filteredOptions.sortedByDescending { it.id in sel }
    }

    val lazyListState = androidx.compose.foundation.lazy.rememberLazyListState()

    fun applyAndSave(): Boolean {
        // 始终以 ConfigV2.INSTANCE 中的字段为准，避免传入引用与单例不一致导致写入丢失。
        val configField = ConfigV2.INSTANCE.getModelFields(modelCode)?.get(field.code) ?: field
        when (configField.type) {
            "SELECT" -> configField.setObjectValue(sel)
            "SELECT_ONE" -> configField.setObjectValue(sel.firstOrNull())
            "SELECT_AND_COUNT" -> {
                val csmf = configField as? SelectAndCountModelField
                csmf?.clear()
                sel.forEach { id -> csmf?.add(id, counts[id] ?: 1) }
            }
            "SELECT_AND_COUNT_ONE" -> {
                val csmf = configField as? SelectAndCountOneModelField
                csmf?.clear()
                csmf?.add(sel.firstOrNull() ?: "", counts[sel.firstOrNull()] ?: 1)
            }
        }
        // userId 为空表示「默认」配置，同样需要落盘；之前这里直接返回 false，
        // 从「默认」进入编辑名单时改动全部丢失并提示「保存失败」。
        val saved = ConfigV2.save(userId, true)
        Log.i("SelectionEdit", "applyAndSave: field=${field.code}, saved=$saved, value=${configField.value}")
        if (saved) {
            // 本页的保存是"退出时隐式落盘"，成功不弹气泡（失败才提示）
            dirty = false
            if (userId != null) {
                HostBridge.send(activity, "restart", userId, null, false)
            }
        } else {
            ToastUtil.show(activity, "保存失败")
        }
        return saved
    }

    fun deleteMemberBenefit(target: IdAndName) {
        try {
            // 名称与兑换详情分别存储，remove 会一起清理；保存失败则重新读盘恢复页面数据源
            MemberBenefitIdMap.load(userId ?: "")
            MemberBenefitIdMap.remove(target.id)
            if (!MemberBenefitIdMap.save(userId)) {
                MemberBenefitIdMap.load(userId ?: "")
                ToastUtil.show(activity, "删除失败，请检查存储权限")
                return
            }
            removedBenefitIds = removedBenefitIds + target.id
            manualOptions = manualOptions.filterNot { it.id == target.id }
            sel = sel - target.id
            counts = counts - target.id
            // 同一个商品可能同时被「权益列表」和「额外兑换」勾选，另一项也要同步取消
            val otherCode = if (field.code == "memberPointExchangeBenefitList") {
                "memberPointExchangeExtraList"
            } else {
                "memberPointExchangeBenefitList"
            }
            val otherField = ConfigV2.INSTANCE.getModelFields(modelCode)?.get(otherCode)
            val otherSelected = otherField?.value as? Set<*>
            if (otherField != null && otherSelected != null && otherSelected.any { it?.toString() == target.id }) {
                val updated = otherSelected.mapNotNull { it?.toString() }
                    .filterNot { it == target.id }
                    .toCollection(java.util.LinkedHashSet())
                otherField.setObjectValue(updated)
            }
            dirty = true
            if (applyAndSave()) {
                ToastUtil.show(activity, "已删除商品，并取消两个列表中的勾选")
            }
        } catch (t: Throwable) {
            Log.printStackTrace(t)
            ToastUtil.show(activity, "删除失败")
        }
    }

    // 退出前统一先保存：顶部返回按钮与系统返回键（手势/物理键）共用同一逻辑。
    androidx.compose.runtime.SideEffect {
        activity.saveHandler = { if (dirty) applyAndSave() }
    }

    // 搜索默认收起，只在右上角留图标；展开后顶栏整体换成「返回 + 搜索框」，与日志页一致
    var searchExpanded by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            if (searchExpanded) {
                SearchTopBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onCollapse = { searchExpanded = false }
                )
            } else {
            LogTopBar(
                // 顶栏只显示简略名：「会员积分 | 权益列表」→「权益列表」，配置项里仍保留完整层级名
                title = field.name?.substringAfterLast("|")?.trim() ?: "",
                // 无改动时静默退出，不再提示"没有未保存的更改"
                onBack = { activity.saveAndFinish() },
                actions = {
                    if (!single) {
                        // 多选列表才有搜索意义：单选页保持原样，避免顶栏过挤
                        top.yukonga.miuix.kmp.basic.IconButton(onClick = { searchExpanded = true }) {
                            top.yukonga.miuix.kmp.basic.Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "展开搜索",
                                tint = MiuixTheme.colorScheme.onBackground
                            )
                        }
                        top.yukonga.miuix.kmp.basic.IconButton(onClick = {
                            val added = filteredOptions.map { it.id }.filter { it !in sel }
                            sel = sel + added
                            var nc = counts
                            added.forEach { id -> if (id !in nc) nc = nc + (id to (initialCounts[id] ?: defaultCount)) }
                            counts = nc
                            dirty = true
                        }) {
                            top.yukonga.miuix.kmp.basic.Icon(
                                imageVector = Icons.Filled.SelectAll,
                                contentDescription = "全选",
                                tint = MiuixTheme.colorScheme.onBackground
                            )
                        }
                        top.yukonga.miuix.kmp.basic.IconButton(onClick = {
                            var ns = sel
                            var nc = counts
                            filteredOptions.forEach { opt ->
                                if (opt.id in ns) {
                                    ns = ns - opt.id
                                } else {
                                    ns = ns + opt.id
                                    if (opt.id !in nc) nc = nc + (opt.id to (initialCounts[opt.id] ?: defaultCount))
                                }
                            }
                            sel = ns
                            counts = nc
                            dirty = true
                        }) {
                            top.yukonga.miuix.kmp.basic.Icon(
                                imageVector = Icons.Filled.FlipToBack,
                                contentDescription = "反选",
                                tint = MiuixTheme.colorScheme.onBackground
                            )
                        }
                        // 权益库由支付宝进程拉取：刷新挪到顶栏图标，原位置留给「手动添加」卡片。
                        // 原「取消」叉与左上角返回功能重叠，已移除（返回即保存并退出）。
                        if (isMemberBenefitList) {
                            top.yukonga.miuix.kmp.basic.IconButton(onClick = {
                                HostBridge.send(activity, "memberExchange", null, "fetch", null, false)
                                ToastUtil.show(activity, "已请求刷新权益库，请稍候重新进入本页")
                            }) {
                                top.yukonga.miuix.kmp.basic.Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "刷新权益库",
                                    tint = MiuixTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                }
            )
            }
        },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // 合种列表的候选项来自宿主进程查到的合种数据（App 进程发不了这类 RPC），
            // 首次使用 / 新增合种时列表是空的，这里给一个主动刷新的入口。
            if (isCooperateList) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    top.yukonga.miuix.kmp.basic.Text(
                        "合种数据在支付宝进程查询，需刷新后才有条目",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        text = "刷新合种列表",
                        onClick = {
                            HostBridge.send(activity, "refreshCooperateList", userId, null, false)
                            ToastUtil.show(activity, "已请求刷新合种列表，请稍候重新进入本页")
                        }
                    )
                }
            }
            // 会员权益库：手动添加只要填商品名称，权益 ID 由本地权益库自动匹配；
            // 本地匹配不到时请宿主按名称向服务端查询并写回权益库，用户不必知道 benefitId 从哪来。
            if (isMemberBenefitList) {
                var manualName by remember { mutableStateOf("") }
                var manualId by remember { mutableStateOf("") }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(GlassCardShape)
                        .background(liquidGlassCardBrush(), GlassCardShape)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    top.yukonga.miuix.kmp.basic.Text(
                        "手动添加",
                        fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onBackground
                    )
                    top.yukonga.miuix.kmp.basic.Text(
                        "填商品名称即可，权益 ID 可留空自动获取；也可粘贴支付宝商品链接里的 benefitId",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    top.yukonga.miuix.kmp.basic.TextField(
                        value = manualName,
                        onValueChange = { manualName = it },
                        label = "商品名称",
                        colors = liquidTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    top.yukonga.miuix.kmp.basic.TextField(
                        value = manualId,
                        onValueChange = { manualId = it },
                        label = "权益 ID（可留空自动获取）",
                        colors = liquidTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(
                            text = "添加",
                            onClick = {
                                val typedId = manualId.trim()
                                val name = manualName.trim()
                                if (name.isEmpty() && typedId.isEmpty()) {
                                    ToastUtil.show(activity, "请填写商品名称")
                                } else {
                                    MemberBenefitIdMap.load(userId ?: "")
                                    // 填了 ID 就以用户为准；留空则依次按名称精确、关键字、列表包含匹配
                                    val resolvedId = if (typedId.isNotEmpty()) {
                                        typedId
                                    } else {
                                        options.firstOrNull { it.name == name }?.id
                                            // 展示名带「（150积分 · 10点）」后缀，用户通常只填商品名
                                            ?: options.firstOrNull {
                                                it.name.substringBefore("（").trim() == name
                                            }?.id
                                            ?: MemberBenefitIdMap.getBenefitId(name)
                                            ?: MemberBenefitIdMap.searchBenefitByKeyword(name)
                                            ?: options.firstOrNull {
                                                name.isNotEmpty() && it.name.contains(name, ignoreCase = true)
                                            }?.id
                                            ?: ""
                                    }
                                    val displayName = name.ifEmpty {
                                        MemberBenefitIdMap.getRealName(typedId) ?: typedId
                                    }
                                    when {
                                        resolvedId.isEmpty() -> {
                                            HostBridge.send(activity, "memberExchange", null, "search", name, false)
                                            ToastUtil.show(
                                                activity,
                                                "权益库暂无「$name」，已请服务端查询，请稍后重新进入本页再添加"
                                            )
                                        }
                                        options.any { it.id == resolvedId } -> {
                                            removedBenefitIds = removedBenefitIds - resolvedId
                                            sel = sel + resolvedId
                                            dirty = true
                                            ToastUtil.show(activity, "已匹配权益 ID「$resolvedId」，并自动勾选")
                                        }
                                        else -> {
                                            MemberBenefitIdMap.add(resolvedId, displayName)
                                            MemberBenefitIdMap.save(userId)
                                            removedBenefitIds = removedBenefitIds - resolvedId
                                            manualOptions = manualOptions + MemberBenefit(resolvedId, displayName)
                                            sel = sel + resolvedId
                                            dirty = true
                                            manualName = ""
                                            manualId = ""
                                            ToastUtil.show(activity, "已添加并勾选（ID $resolvedId），返回时保存")
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    // 先裁到圆角再画底；并且**不在这里加左右内边距**：
                    // 行的文字缩进由行自身的 insideMargin 提供，行顶满卡片宽度后
                    // 条目的按压效果才是通栏色带，否则会露出方框
                    .clip(GlassCardShape)
                    .background(liquidGlassCardBrush(), GlassCardShape)
            ) {
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(count = sortedOptions.size, key = { idx -> sortedOptions[idx].id }) { idx ->
                        val opt = sortedOptions[idx]
                        val isChecked = sel.contains(opt.id)
                        val preferenceRow: @Composable () -> Unit = {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (single) {
                                    RadioButtonPreference(
                                        title = opt.name + (blackListMarks[opt.id] ?: ""),
                                        selected = isChecked,
                                        onClick = {
                                            sel = setOf(opt.id)
                                            dirty = true
                                        }
                                    )
                                } else {
                                    CheckboxPreference(
                                        title = opt.name + (blackListMarks[opt.id] ?: ""),
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            if (checked) {
                                                sel = sel + opt.id
                                                if (!counts.containsKey(opt.id)) {
                                                    counts = counts + (opt.id to (initialCounts[opt.id] ?: defaultCount))
                                                }
                                            } else {
                                                sel = sel - opt.id
                                            }
                                            dirty = true
                                        }
                                    )
                                }
                            }
                        }
                        if (isMemberBenefitList) {
                            SwipeRevealRow(
                                rowKey = opt.id,
                                revealedKey = revealedBenefitId,
                                onRevealChange = { revealedBenefitId = it },
                                onDelete = { pendingDelete = opt }
                            ) {
                                preferenceRow()
                            }
                        } else {
                            preferenceRow()
                        }
                        if (withCount && isChecked) {
                            key(opt.id) {
                                var sliderValue by remember(opt.id) {
                                    mutableFloatStateOf((counts[opt.id] ?: defaultCount).toFloat())
                                }
                                SliderModePreference(
                                    title = if (isCooperateList) "数量（克）" else "数量",
                                    value = sliderValue,
                                    valueRange = run {
                                        val f = liveField as? SelectAndCountModelField
                                        (f?.valueRangeMin ?: 0f)..(f?.valueRangeMax ?: 100f)
                                    },
                                    valueText = if (isCooperateList) "${sliderValue.roundToInt()} 克" else sliderValue.roundToInt().toString(),
                                    onValueChange = { sliderValue = it },
                                    onValueChangeFinished = {
                                        val value = sliderValue.roundToInt()
                                        sliderValue = value.toFloat()
                                        counts = counts + (opt.id to value)
                                        dirty = true
                                    }
                                )
                            }
                        }
                    }
                    if (sortedOptions.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        ConfirmDialog(
            title = "删除商品",
            text = "将从权益库删除「${target.name}」，并取消权益列表和额外兑换中的对应勾选。",
            onConfirm = {
                pendingDelete = null
                revealedBenefitId = null
                deleteMemberBenefit(target)
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

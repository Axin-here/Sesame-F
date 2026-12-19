package io.github.daqinshihuang.sesame.ui.miuix

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.daqinshihuang.sesame.data.ConfigPreload
import io.github.daqinshihuang.sesame.data.ConfigV2
import io.github.daqinshihuang.sesame.data.Model
import io.github.daqinshihuang.sesame.model.task.antMember.MemberExchangeGuard
import io.github.daqinshihuang.sesame.ui.HostBridge
import io.github.daqinshihuang.sesame.ui.SecKillWake
import io.github.daqinshihuang.sesame.util.ToastUtil
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 会员兑换（扩展功能首项）：整点开抢总开关 + 秒杀时间 + 10/20 点商品列表，
 * 逐商品「自动」「立即兑换」。
 *
 * <p>本页是整点兑换的主配置面：勾「自动」写 memberPointExchangeAutoIds（秒杀时优先级最高），
 * 「立即兑换」经宿主进程立刻发一次兑换 RPC。商品数据直接读账号目录里宿主写下的商品库文件，
 * 不依赖宿主回包；点「刷新商品」会请求宿主全量刷新权益库。
 */
class MiuixMemberExchangeActivity : MiuixBaseActivity() {

    /** 后台初始化是否完成；false 时只渲染占位页，避免首帧长时间白屏。 */
    private var ready by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 配置加载、会员兑换守卫初始化、闹钟排程都是磁盘 IO，配置大时在 onCreate 里同步跑
        // 会让首帧迟迟画不出来（点开即黑屏，系统随后报「芝麻粒-F 没有响应」）。
        // 只 setContent 一次，用状态切换占位页与正式页。
        setAppContent {
            if (ready) MemberExchangeScreen(this) else MemberExchangeLoading(this)
        }
        val thread = Thread({
            runCatching {
                Model.initAllModel()
                ConfigPreload.prepare(null)
                // 不加载配置就没有字段基线，setObjectValue 之后 save 会判定“无改动”而静默不落盘,
                // 表现就是秒杀时间填了却保存不上
                ConfigV2.load(null)
                MemberExchangeGuard.init(this)
                // 进程被杀也要在整点前把宿主拉起来：这里排的是模块 App 自己的精确闹钟
                SecKillWake.schedule(this, secKillTimes())
            }.onFailure {
                io.github.daqinshihuang.sesame.util.Log.printStackTrace(it)
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) ready = true
            }
        }, "Sesame-MemberExchange-Init")
        thread.isDaemon = true
        thread.start()
    }

    /** 只有开关打开且配了时间点才排闹钟，否则会白拉一次宿主。 */
    private fun secKillTimes(): String? {
        if (!readSecKillEnabled()) return null
        return ConfigV2.INSTANCE.getModelFields("antMember")
            ?.get("memberPointExchangeSecKillTimes")?.value?.toString().orEmpty()
            .ifBlank { null }
    }

    /** 「自动」开关写回配置并让宿主重载，宿主侧秒杀按该名单优先抢。 */
    fun setAuto(benefitId: String, auto: Boolean) {
        // 始终以 ConfigV2 单例里的字段为准，避免拿到的是副本导致写入丢失
        val field = ConfigV2.INSTANCE.getModelFields("antMember")
            ?.get("memberPointExchangeAutoIds") ?: return
        val current = field.value.toString()
            .split(',', '，', ';', '；')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableSet()
        if (auto) current.add(benefitId) else current.remove(benefitId)
        field.setObjectValue(current.joinToString(","))
        if (!ConfigV2.save(null, true)) {
            ToastUtil.show(this, "保存失败，改动未落盘")
            return
        }
        ToastUtil.show(this, if (auto) "已加入自动兑换" else "已取消自动兑换")
        HostBridge.send(this, "restart", null, null, false)
    }

    /** 「整点开抢」总开关：关掉后宿主不再到点秒杀，只保留手动「立即兑换」。 */
    fun setSecKillEnabled(enabled: Boolean): Boolean {
        val field = ConfigV2.INSTANCE.getModelFields("antMember")
            ?.get("memberPointExchangeSecKill") ?: return false
        field.setObjectValue(enabled)
        if (!ConfigV2.save(null, true)) {
            ToastUtil.show(this, "保存失败，改动未落盘")
            return false
        }
        // 闹钟跟着开关走：关掉就不该再把宿主拉起来
        SecKillWake.schedule(this, if (enabled) secKillTimes() else null)
        ToastUtil.show(this, if (enabled) "整点开抢已开启" else "整点开抢已关闭")
        HostBridge.send(this, "restart", null, null, false)
        return true
    }

    /** 秒杀自检：宿主跑一遍关键链路并写日志，用来判断下一次整点是否真准备好了。 */
    fun selfTest() {
        HostBridge.send(this, "memberExchange", null, "selftest", null, false)
        ToastUtil.show(this, "已发起自检，结果见会员日志")
    }

    /** 白名单口令校验：只有仓库所有者知道口令，激活后本机不受静默期限制。 */
    fun activateWhitelist(code: String): Boolean {
        val ok = MemberExchangeGuard.activateWhitelist(code)
        ToastUtil.show(this, if (ok) "白名单已激活" else "口令不正确")
        return ok
    }

    /** 调整「自动」名单里的先后顺序：整点秒杀按这个顺序抢（越靠前越先发）。 */
    fun moveAuto(benefitId: String, delta: Int) {
        val field = ConfigV2.INSTANCE.getModelFields("antMember")
            ?.get("memberPointExchangeAutoIds") ?: return
        val ids = field.value.toString()
            .split(',', '，', ';', '；')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableList()
        val from = ids.indexOf(benefitId)
        if (from < 0) return
        val to = from + delta
        if (to < 0 || to >= ids.size) return
        val tmp = ids[from]
        ids[from] = ids[to]
        ids[to] = tmp
        field.setObjectValue(ids.joinToString(","))
        if (!ConfigV2.save(null, true)) {
            ToastUtil.show(this, "保存失败，改动未落盘")
            return
        }
        HostBridge.send(this, "restart", null, null, false)
    }

    /** 保存秒杀时间（支持 HH:mm:ss，冒号写法由页面兜底补全）。 */
    fun saveSecKillTimes(times: String): Boolean {
        val field = ConfigV2.INSTANCE.getModelFields("antMember")
            ?.get("memberPointExchangeSecKillTimes") ?: return false
        field.setObjectValue(times)
        if (!ConfigV2.save(null, true)) {
            ToastUtil.show(this, "保存失败，改动未落盘")
            return false
        }
        SecKillWake.schedule(this, times)
        ToastUtil.show(this, "已保存秒杀时间：$times")
        HostBridge.send(this, "restart", null, null, false)
        return true
    }

    /** 「立即兑换」：宿主进程按 benefitId 立刻兑换。 */
    fun grabNow(benefitId: String, name: String) {
        HostBridge.send(this, "memberExchange", null, "grab", benefitId, false)
        ToastUtil.show(this, "已请求立即兑换：$name（结果见会员日志）")
    }

    /** 保存「自动刷新」区间：前秒,后秒,间隔秒。 */
    fun saveStockRefresh(value: String): Boolean {
        val field = ConfigV2.INSTANCE.getModelFields("antMember")
            ?.get("memberPointExchangeStockRefresh") ?: return false
        field.setObjectValue(value)
        if (!ConfigV2.save(null, true)) {
            ToastUtil.show(this, "保存失败，改动未落盘")
            return false
        }
        ToastUtil.show(this, "已保存自动刷新区间：$value")
        HostBridge.send(this, "restart", null, null, false)
        return true
    }

    /** 顶栏「立即执行」：刷新商品 + 跑一轮自动会员任务，一个按钮全包。 */
    fun runAll() {
        HostBridge.send(this, "memberExchange", null, "run", null, false)
        ToastUtil.show(this, "已发起执行：刷新商品 + 跑一轮会员任务（结果见日志）")
    }
}

private class GrabItem(
    val benefitId: String,
    val name: String,
    val point: Int,
    val yuan: String,
)

/** 配置与商品库都还在后台读，先给一个轻量占位，避免点开就是一片空白。 */
@Composable
private fun MemberExchangeLoading(activity: MiuixMemberExchangeActivity) {
    Scaffold(
        topBar = { LogTopBar(title = "会员兑换", onBack = { activity.finish() }) },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("正在加载会员兑换…", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
    }
}

@Composable
fun MemberExchangeScreen(activity: MiuixMemberExchangeActivity) {
    val context = LocalContext.current
    var reloadKey by remember { mutableStateOf(0) }
    var keyword by remember { mutableStateOf("") }

    val autoOrder = remember(reloadKey) {
        ConfigV2.INSTANCE.getModelFields("antMember")
            ?.get("memberPointExchangeAutoIds")?.value.toString()
            .split(',', '，', ';', '；')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
    val autoIds = autoOrder.toSet()
    // 商品、在线快照和库存比对共用一次后台读取；无论成功失败都要结束加载态，
    // 否则一次解析异常就会让页面永远停在「正在读取商品库」。
    var grabList by remember { mutableStateOf<GrabList?>(null) }
    var online by remember { mutableStateOf<Set<String>>(emptySet()) }
    var diff by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    LaunchedEffect(reloadKey) {
        loading = true
        try {
            val page = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    loadMemberExchangePage(context)
                } catch (t: Throwable) {
                    if (t is kotlinx.coroutines.CancellationException) throw t
                    io.github.daqinshihuang.sesame.util.Log.printStackTrace(t)
                    MemberExchangePageData(
                        GrabList(emptyList(), "商品库读取失败，请重进本页或点右上角 ▶ 后重试"),
                        emptySet(),
                        ""
                    )
                }
            }
            grabList = page.grabList
            online = page.online
            diff = page.diff
        } finally {
            loading = false
        }
    }
    val items = grabList?.items ?: emptyList()
    val shown = remember(items, keyword) {
        if (keyword.isBlank()) items else items.filter { it.name.contains(keyword, true) }
    }

    var tick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            tick = System.currentTimeMillis()
        }
    }
    // 按用户配置的间隔刷新；上一轮尚未结束时不再叠加新的磁盘读取。
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(stockRefreshIntervalMillis())
            if (!loading && inStockRefreshWindow()) {
                reloadKey++
            }
        }
    }
    val countdown = remember(tick) { nextSecKillCountdown() }

    val cooling = remember(reloadKey) {
        MemberExchangeGuard.inCooldown() && !MemberExchangeGuard.isWhitelisted()
    }
    Scaffold(
        topBar = {
            LogTopBar(
                title = "会员兑换",
                onBack = { activity.finish() },
                // 一键执行：刷新商品 + 库存自动刷新 + 跑一轮自动会员任务
                onExecute = { activity.runAll() }
            )
        },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        // 商品库可能有几百条记录，LazyColumn 只组合可见项；普通 Column + verticalScroll
        // 会在一次重组里创建全部玻璃卡片，商品返回后直接把主线程拖到无响应。
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (cooling) {
                item {
                    CoolDownCard(MemberExchangeGuard.remainDays(), onActivate = { code ->
                        if (activity.activateWhitelist(code)) {
                            reloadKey++
                        }
                    })
                }
            } else {
                item {
                    SecKillCard(
                        activity = activity,
                        countdown = countdown,
                        diff = diff
                    )
                }
                item { StockRefreshCard(activity) }
                item { WakeUpCard(context) }

                if (autoOrder.isEmpty()) {
                    // 自动名单为空时整点秒杀没有可抢商品，日志里只会反复「没有可抢商品」，必须显式提示
                    item {
                        CardColumn {
                            Column(Modifier.padding(16.dp)) {
                                Text(
                                    "自动名单为空：整点开抢只抢「自动名单」里的商品，" +
                                        "请先在下面点商品右侧的「自动」加入，否则到点只会空跑。",
                                    color = MiuixTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                item {
                    Column {
                        Text(
                            "整点开抢商品，共 ${shown.size} 件",
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        if (grabList == null) {
                            Text("正在读取商品库…", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        } else if (grabList!!.note.isNotEmpty()) {
                            Text(grabList!!.note, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        }
                        Text(
                            "自动名单按先后顺序抢，用 ▲▼ 调整（越靠前越先发首枪）",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        Spacer(Modifier.height(8.dp))
                        TextField(
                            value = keyword,
                            onValueChange = { keyword = it },
                            label = "搜索商品（留空显示全部）",
                            colors = liquidTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (grabList != null && items.isEmpty()) {
                    item {
                        CardColumn {
                            Column(Modifier.padding(16.dp)) {
                                Text(
                                    "暂无商品数据。点右上角 ▶ 执行一次（刷新商品 + 会员任务），" +
                                        "或先把「会员积分 | 兑换权益」跑一轮拉库，然后重进本页。",
                                    color = MiuixTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                } else {
                    items(shown, key = { it.benefitId }) { benefit ->
                        CardColumn(showShadow = false) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        benefit.name,
                                        color = MiuixTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        if (benefit.yuan.isNotEmpty() && benefit.yuan != "0")
                                            "${benefit.point}积分+${benefit.yuan}元"
                                        else "${benefit.point}积分",
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                    if (online.isNotEmpty() && !online.contains(benefit.benefitId)) {
                                        Text(
                                            "本轮未在售，可能已下架",
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                if (autoIds.contains(benefit.benefitId)) {
                                    val order = autoOrder.indexOf(benefit.benefitId) + 1
                                    Text(
                                        "第${order}位",
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                    TextButton(text = "▲", onClick = {
                                        activity.moveAuto(benefit.benefitId, -1)
                                        reloadKey++
                                    })
                                    TextButton(text = "▼", onClick = {
                                        activity.moveAuto(benefit.benefitId, 1)
                                        reloadKey++
                                    })
                                }
                                TextButton(
                                    text = if (autoIds.contains(benefit.benefitId)) "取消" else "自动",
                                    onClick = {
                                        activity.setAuto(benefit.benefitId, !autoIds.contains(benefit.benefitId))
                                        reloadKey++
                                    }
                                )
                                TextButton(
                                    text = "立即兑换",
                                    onClick = { activity.grabNow(benefit.benefitId, benefit.name) }
                                )
                            }
                        }
                    }
                    if (items.isNotEmpty()) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(text = "秒杀自检", onClick = { activity.selfTest() })
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 整点开抢（含守候）：开关默认开启，打开后才显示时间输入；填入即自动保存、实时生效。
 * 倒计时与使用说明放在卡片里，关掉开关只留一行状态，不再单占一张「整点守候」卡。
 */
@Composable
private fun SecKillCard(
    activity: MiuixMemberExchangeActivity,
    countdown: String,
    diff: String,
) {
    var enabled by remember { mutableStateOf(readSecKillEnabled()) }
    val initialTimes = remember {
        ConfigV2.INSTANCE.getModelFields("antMember")
            ?.get("memberPointExchangeSecKillTimes")?.value?.toString().orEmpty()
    }
    var text by remember { mutableStateOf(initialTimes) }
    var saved by remember { mutableStateOf(initialTimes) }
    // 输入停顿即落盘：去掉保存按钮，填完就生效
    LaunchedEffect(text) {
        if (text == saved) return@LaunchedEffect
        kotlinx.coroutines.delay(700)
        val normalized = normalizeTimes(text)
        if (normalized.isNotEmpty() && normalized != saved && activity.saveSecKillTimes(normalized)) {
            saved = normalized
        }
    }
    CardColumn {
        Column(Modifier.padding(bottom = 8.dp)) {
            // 开关直接复用设置页的样式（整行可点、右侧拨杆），与「黑名单重置」等保持一致
            BooleanSwitch(
                title = "整点开抢",
                checked = enabled,
                summary = if (enabled) "已开启 · 到点自动抢" else "已关闭 · 只保留手动「立即兑换」"
            ) {
                if (activity.setSecKillEnabled(it)) {
                    enabled = it
                }
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                // 输入框常驻：开关只管「到点抢不抢」，不藏输入框，避免关了开关就找不到时间设置
                TextField(
                    value = text,
                    onValueChange = { text = it },
                    label = "10:00:00,20:00:00（填入即保存）",
                    colors = liquidTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(text = "填入当前时间", onClick = {
                        text = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date())
                    })
                }
                Text(countdown, color = MiuixTheme.colorScheme.onSurface)
                if (diff.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(diff, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "使用说明：时间填入后自动保存，宿主到点前 15 秒预热、整点毫秒连打；" +
                        "开抢时请让本页与支付宝保持前台，抢到混合支付商品会自动跳收银台，" +
                        "请在超时前输入支付密码锁单。右上角 ▶ 一键执行：刷新商品 + 自动刷新 + 跑一轮会员任务。",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
        }
    }
}

/** 自动刷新：整点前 N 秒到整点后 M 秒之间，每隔 K 秒重新拉一次库存；填入即保存。 */
@Composable
private fun StockRefreshCard(activity: MiuixMemberExchangeActivity) {
    val initial = remember {
        ConfigV2.INSTANCE.getModelFields("antMember")
            ?.get("memberPointExchangeStockRefresh")?.value?.toString().orEmpty()
    }
    var saved by remember { mutableStateOf(initial) }
    var text by remember { mutableStateOf(initial) }
    var expanded by remember { mutableStateOf(false) }
    // 输入停顿即落盘：去掉保存按钮，填完就生效
    LaunchedEffect(text) {
        if (text == saved) return@LaunchedEffect
        kotlinx.coroutines.delay(700)
        val normalized = normalizeStockRefresh(text) ?: return@LaunchedEffect
        if (normalized != saved && activity.saveStockRefresh(normalized)) {
            saved = normalized
        }
    }
    CardColumn {
        Column(Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = "自动刷新",
                summary = describeStockRefresh(saved),
                onClick = { expanded = !expanded }
            )
            if (expanded) {
                Column(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp)
                ) {
                    TextField(
                        value = text,
                        onValueChange = { text = it },
                        label = "前秒,后秒,间隔秒（填入即保存）",
                        colors = liquidTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "整点前 N 秒到整点后 M 秒之间，每隔 K 秒重新拉一次库存并把候选同步成最新；" +
                            "间隔最小 3 秒，刷太密会触发风控。",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }
        }
    }
}

/** 静默期拦截：本机已抢到过兑换，入口关闭；只有正确口令可临时解锁。 */
@Composable
private fun CoolDownCard(remainDays: Int, onActivate: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    CardColumn {
        Column(Modifier.padding(16.dp)) {
            Text(
                "会员兑换 · 静默期（剩余${remainDays}天）",
                color = MiuixTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "本机已成功兑换过商品，7 天内全部账号暂停整点兑换，避免高频抢购触发风控。" +
                    "静默期记录带签名，被修改后整个模块会自我停用。",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            Spacer(Modifier.height(10.dp))
            TextField(
                value = code,
                onValueChange = { code = it },
                label = "白名单口令",
                colors = liquidTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(text = "解锁", onClick = { onActivate(code) })
            }
        }
    }
}

/** 免杀兜底：电池优化白名单（HyperOS 上还要在系统里放开自启动/后台运行）。 */
@Composable
private fun WakeUpCard(context: Context) {
    val ignoring = remember {
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                pm.isIgnoringBatteryOptimizations(context.packageName)
            } else true
        } catch (t: Throwable) {
            false
        }
    }
    var expanded by remember { mutableStateOf(false) }
    CardColumn {
        Column(Modifier.fillMaxWidth()) {
            ArrowPreference(
                title = "后台唤醒自检",
                summary = "省电策略：" + if (ignoring) "已加入白名单 ✓" else "受限（整点可能打不开支付宝）",
                onClick = { expanded = !expanded }
            )
            if (expanded) {
                Column(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp)
                ) {
                    Text(
                        "整点前要靠精确闹钟把支付宝拉起来；省电策略受限时这一步会被系统拦下，" +
                            "请把本应用加入白名单并允许自启动。",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(text = "省电设置", onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        })
                        TextButton(text = "应用详情", onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        })
                    }
                }
            }
        }
    }
}

/** 把 "10、10:00、10:00:00" 统一成 HH:mm:ss，多时间点用逗号连接。 */
private fun normalizeTimes(raw: String): String {
    val out = ArrayList<String>()
    for (part in raw.split(',', '，', ';', '；')) {
        val t = part.trim()
        if (t.isEmpty()) continue
        val bits = t.split(':')
        val h = bits.getOrNull(0)?.trim()?.toIntOrNull() ?: continue
        val m = bits.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
        val s = bits.getOrNull(2)?.trim()?.toIntOrNull() ?: 0
        if (h !in 0..23 || m !in 0..59 || s !in 0..59) continue
        out.add(String.format(Locale.ROOT, "%02d:%02d:%02d", h, m, s))
    }
    return out.joinToString(",")
}

/** 规整「前秒,后秒,间隔秒」；正在输入、解析不全时返回 null（不落盘，避免存进半截值）。 */
private fun normalizeStockRefresh(raw: String): String? {
    val parts = raw.split(',', '，', ';', '；').map { it.trim() }
    val before = parts.getOrNull(0)?.toIntOrNull()
    val after = parts.getOrNull(1)?.toIntOrNull()
    val interval = parts.getOrNull(2)?.toIntOrNull() ?: 10
    if (before == null || after == null || before <= 0 || after <= 0) return null
    return "$before,$after,${maxOf(3, interval)}"
}

/** 摘要文案：30,180,10 → 前30s ~ 后180s，每10s 刷一次。 */
private fun describeStockRefresh(raw: String): String {
    val parts = raw.split(',', '，', ';', '；').map { it.trim() }
    val before = parts.getOrNull(0)?.toIntOrNull() ?: 0
    val after = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val interval = parts.getOrNull(2)?.toIntOrNull() ?: 0
    if (before <= 0 || after <= 0) return "默认 前30s ~ 后180s，每10s 一次"
    return "前${before}s ~ 后${after}s，每${maxOf(3, interval)}s 一次"
}

/**
 * 当前是否处在「库存自动刷新」区间：秒杀时间点前后按配置区间判断。
 * 页面据此自动重读商品文件，不需要用户手动点刷新。
 */
private fun inStockRefreshWindow(): Boolean {
    val raw = ConfigV2.INSTANCE.getModelFields("antMember")
        ?.get("memberPointExchangeStockRefresh")?.value?.toString().orEmpty()
    val parts = raw.split(',', '，', ';', '；').map { it.trim() }
    val before = (parts.getOrNull(0)?.toIntOrNull() ?: 30).coerceAtLeast(0) * 1000L
    val after = (parts.getOrNull(1)?.toIntOrNull() ?: 180).coerceAtLeast(0) * 1000L
    val times = ConfigV2.INSTANCE.getModelFields("antMember")
        ?.get("memberPointExchangeSecKillTimes")?.value?.toString().orEmpty()
    val now = System.currentTimeMillis()
    for (part in times.split(',', '，', ';', '；')) {
        val bits = part.trim().split(':')
        if (bits.size < 2) continue
        val h = bits[0].trim().toIntOrNull() ?: continue
        val m = bits[1].trim().toIntOrNull() ?: 0
        val s = bits.getOrNull(2)?.trim()?.toIntOrNull() ?: 0
        if (h !in 0..23 || m !in 0..59 || s !in 0..59) continue
        val target = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, h)
            set(java.util.Calendar.MINUTE, m)
            set(java.util.Calendar.SECOND, s)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        if (now >= target - before && now <= target + after) return true
    }
    return false
}

/** 「整点开抢」开关状态：直接读 ConfigV2 字段，避免拿到旧副本。 */
private fun readSecKillEnabled(): Boolean {
    val v = ConfigV2.INSTANCE.getModelFields("antMember")
        ?.get("memberPointExchangeSecKill")?.value
    return v == true || v?.toString().equals("true", true)
}

/** 读宿主最近一轮「在售快照」；读不到返回空集（此时不做下架标记，避免误伤）。 */
private fun readOnlineIds(): Set<String> {
    val ids = LinkedHashSet<String>()
    runCatching {
        val f = File(
            io.github.daqinshihuang.sesame.util.FileUtil.MAIN_DIRECTORY_FILE,
            "member-benefit-online.json"
        )
        if (!f.exists()) return@runCatching
        val arr = org.json.JSONObject(
            io.github.daqinshihuang.sesame.util.FileUtil.readFromFile(f)
        ).optJSONArray("ids") ?: return@runCatching
        for (i in 0 until arr.length()) {
            ids.add(arr.optString(i))
        }
    }
    return ids
}

/**
 * 商品名称 + 积分基本不变，只有上新/下架，所以每次进页面记一份快照并与上次比对，
 * 让用户一眼看到「这次上新了什么、下架了什么、哪个改了积分」。
 */
private fun saveAndDiff(context: Context, items: List<GrabItem>): String {
    val prefs = context.getSharedPreferences("sesame_f_member_exchange", Context.MODE_PRIVATE)
    val key = "snapshot_all"
    val now = items.joinToString(";") { "${it.benefitId}:${it.point}" }
    val old = prefs.getString(key, null)
    prefs.edit().putString(key, now).apply()
    if (old.isNullOrEmpty()) return ""
    val oldMap = HashMap<String, Int>()
    for (entry in old.split(';')) {
        val bits = entry.split(':')
        if (bits.size == 2) {
            bits[1].toIntOrNull()?.let { oldMap[bits[0]] = it }
        }
    }
    val nowIds = items.map { it.benefitId }.toSet()
    var added = 0
    var pointChanged = 0
    for (item in items) {
        val last = oldMap[item.benefitId]
        if (last == null) added++ else if (last != item.point) pointChanged++
    }
    val removed = oldMap.keys.count { it !in nowIds }
    if (added == 0 && removed == 0 && pointChanged == 0) {
        return "相比上次：无变化（${items.size}件）"
    }
    return "相比上次：上新${added}件 · 下架${removed}件 · 积分变动${pointChanged}件"
}

/** 自动刷新间隔；输入尚未完整时沿用默认 10 秒，最小 3 秒。 */
private fun stockRefreshIntervalMillis(): Long {
    val raw = ConfigV2.INSTANCE.getModelFields("antMember")
        ?.get("memberPointExchangeStockRefresh")?.value?.toString().orEmpty()
    val parts = raw.split(',', '，', ';', '；').map { it.trim() }
    val seconds = parts.getOrNull(2)?.toIntOrNull() ?: 10
    return maxOf(3, seconds) * 1000L
}

/** 距下一个秒杀时间点的倒计时文案；没配时间点时给出提示。 */
private fun nextSecKillCountdown(): String {
    val times = ConfigV2.INSTANCE.getModelFields("antMember")
        ?.get("memberPointExchangeSecKillTimes")?.value?.toString().orEmpty()
    var best = -1L
    var bestText = ""
    val now = System.currentTimeMillis()
    var any = false
    for (part in times.split(',', '，', ';', '；')) {
        val bits = part.trim().split(':')
        if (bits.size < 2) continue
        val h = bits[0].trim().toIntOrNull() ?: continue
        val m = bits[1].trim().toIntOrNull() ?: 0
        val s = bits.getOrNull(2)?.trim()?.toIntOrNull() ?: 0
        if (h !in 0..23 || m !in 0..59 || s !in 0..59) continue
        any = true
        val c = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, h)
            set(java.util.Calendar.MINUTE, m)
            set(java.util.Calendar.SECOND, s)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        var t = c.timeInMillis
        if (t <= now) {
            c.add(java.util.Calendar.DAY_OF_YEAR, 1)
            t = c.timeInMillis
        }
        if (best < 0 || t < best) {
            best = t
            bestText = String.format(Locale.ROOT, "%02d:%02d:%02d", h, m, s)
        }
    }
    if (!any || best < 0) return "未配置秒杀时间（点开「秒杀时间」填入并保存）"
    val remain = best - now
    val hh = remain / 3_600_000
    val mm = remain % 3_600_000 / 60_000
    val ss = remain % 60_000 / 1000
    return String.format(Locale.ROOT, "距 %s 还有 %02d:%02d:%02d（整点前15秒开始预热）", bestText, hh, mm, ss)
}

/** 一轮后台读取的完整结果，三个状态只在全部就绪后一起回到主线程。 */
private class MemberExchangePageData(
    val grabList: GrabList,
    val online: Set<String>,
    val diff: String,
)

private fun loadMemberExchangePage(context: Context): MemberExchangePageData {
    val grabList = loadGrabItems()
    return MemberExchangePageData(
        grabList = grabList,
        online = readOnlineIds(),
        diff = saveAndDiff(context, grabList.items)
    )
}

/** 商品列表：各账号目录合并后的全部已收录商品 + 提示（没数据时告诉用户去点 ▶ 拉一次）。 */
private class GrabList(val items: List<GrabItem>, val note: String)

/**
 * 商品库按账号分目录存放：宿主只写「当前账号目录」，主目录那份通常是空的。
 * 这里与账号设置页读取相同的文件并使用相同的 Jackson 解析，但每份文件只生成本轮局部快照；
 * 不再逐账号 load 进同一套静态 StringMapStore，避免反复清表、锁等待和并发读取互相覆盖。
 */
private fun loadGrabItems(): GrabList {
    val names = LinkedHashMap<String, String>()
    val details = LinkedHashMap<String, String>()
    var dirs = 0
    for (userId in benefitUserIds()) {
        dirs++
        names.putAll(readStringMap(io.github.daqinshihuang.sesame.util.FileUtil.getMemberBenefitIdMapFile(userId)))
        details.putAll(readStringMap(io.github.daqinshihuang.sesame.util.FileUtil.getMemberBenefitDetailMapFile(userId)))
    }

    val all = ArrayList<GrabItem>()
    for ((benefitId, detail) in details) {
        // detail 结构：itemId|strategyType|point|yuan|grabHour|pic
        val parts = detail.split('|')
        all.add(
            GrabItem(
                benefitId = benefitId,
                name = names[benefitId].orEmpty().ifEmpty { benefitId },
                point = parts.getOrNull(2).orEmpty().trim().toIntOrNull() ?: 0,
                yuan = parts.getOrNull(3).orEmpty().trim()
            )
        )
    }
    io.github.daqinshihuang.sesame.util.Log.i(
        "MemberExchange",
        "读取商品：目录" + dirs + "个，明细" + details.size + "条"
    )

    // 权益库里绝大多数商品没有开抢整点字段，10/20 点分开过滤只会得到 0 件，
    // 所以不再按整点切分：一次列出全部已收录商品，自动名单决定整点抢哪些。
    return if (all.isEmpty()) {
        GrabList(emptyList(), "还没读到商品：点右上角 ▶ 拉一次权益库，或先在支付宝里打开会员兑换页")
    } else {
        GrabList(all.sortedBy { it.point }, "")
    }
}

/** 与 StringMapStore 使用同一套 JSON 类型解析，但结果只归本轮读取所有。 */
private fun readStringMap(file: File): Map<String, String> {
    val body = io.github.daqinshihuang.sesame.util.FileUtil.readFromFile(file)
    if (body.isEmpty()) return emptyMap()
    return io.github.daqinshihuang.sesame.util.JsonUtil.parseObject(
        body,
        object : com.fasterxml.jackson.core.type.TypeReference<Map<String, String>>() {}
    ) ?: emptyMap()
}

/**
 * 可能存在商品库的账号：null（主目录/默认配置）+ config 下每个账号目录。
 * 与账号设置页用同一个 userId 口径，保证两处看到的数据一致。
 */
private fun benefitUserIds(): List<String?> {
    val ids = ArrayList<String?>()
    ids.add(null)
    runCatching {
        io.github.daqinshihuang.sesame.util.FileUtil.CONFIG_DIRECTORY_FILE
            .listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { dir -> dir.name?.takeIf { it.isNotEmpty() } }
            ?.let { ids.addAll(it) }
    }
    return ids
}

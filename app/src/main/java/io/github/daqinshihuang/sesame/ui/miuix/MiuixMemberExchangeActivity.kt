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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import io.github.daqinshihuang.sesame.model.task.antMember.AntMember
import io.github.daqinshihuang.sesame.model.task.antMember.MemberExchangeGuard
import io.github.daqinshihuang.sesame.ui.HostBridge
import io.github.daqinshihuang.sesame.ui.SecKillWake
import io.github.daqinshihuang.sesame.util.ToastUtil
import io.github.daqinshihuang.sesame.util.idMap.MemberBenefitIdMap
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 会员兑换（扩展功能首项）：10 点 / 20 点整点开抢商品列表，逐商品「自动」「立即兑换」。
 *
 * <p>本页是整点兑换的主配置面：勾「自动」写 memberPointExchangeAutoIds（秒杀时优先级最高），
 * 「立即兑换」经宿主进程立刻发一次兑换 RPC。商品数据取自 App 侧已加载的 MemberBenefitIdMap，
 * 不需要宿主回包；点两个整点卡片会请求宿主全量刷新权益库，刷新后重新渲染。
 */
class MiuixMemberExchangeActivity : MiuixBaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Model.initAllModel()
        ConfigPreload.prepare(null)
        // 不加载配置就没有字段基线，setObjectValue 之后 save 会判定“无改动”而静默不落盘,
        // 表现就是秒杀时间填了却保存不上
        ConfigV2.load(null)
        io.github.daqinshihuang.sesame.model.task.antMember.MemberExchangeGuard.init(this)        // 进程被杀也要在整点前把宿主拉起来：这里排的是模块 App 自己的精确闹钟
        SecKillWake.schedule(this, secKillTimes())
        setAppContent { MemberExchangeScreen(this) }
    }

    private fun secKillTimes(): String? {
        val member = Model.getModel(AntMember::class.java) ?: return null
        if (member.memberPointExchangeSecKill.value != true) return null
        return member.memberPointExchangeSecKillTimes.value
    }

    /** 把「自动」开关写回配置并让宿主重载，宿主侧秒杀按该名单优先抢。 */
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

    /** 秒杀自检：宿主跑一遍关键链路并写日志，用来判断下一次整点是否真准备好了。 */
    fun selfTest() {
        HostBridge.send(this, "memberExchange", null, "selftest", null, false)
        ToastUtil.show(this, "已发起自检，结果见会员日志")
    }

    /** 白名单口令校验：只有仓库所有者知道口令，激活后本机不受静默期限制。 */
    fun activateWhitelist(code: String): Boolean {
        val ok = io.github.daqinshihuang.sesame.model.task.antMember.MemberExchangeGuard
            .activateWhitelist(code)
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

    /** 保存秒杀时间点（支持 HH:mm:ss，冒号写法由页面兜底补全）。 */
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

    /** 「10点/20点开抢」：请求宿主全量刷新权益库，稍后本页重新渲染。 */
    fun refreshLibrary(hour: Int) {
        HostBridge.send(this, "memberExchange", null, "fetch", null, false)
        ToastUtil.show(this, "已请求拉取$hour 点商品，稍后刷新本页")
    }
}

private class GrabItem(
    val benefitId: String,
    val name: String,
    val point: Int,
    val yuan: String,
)

@Composable
fun MemberExchangeScreen(activity: MiuixMemberExchangeActivity) {
    val context = LocalContext.current
    var reloadKey by remember { mutableStateOf(0) }
    var hour by remember { mutableStateOf(10) }
    var keyword by remember { mutableStateOf("") }

    val autoOrder = remember(reloadKey) {
        ConfigV2.INSTANCE.getModelFields("antMember")
            ?.get("memberPointExchangeAutoIds")?.value.toString()
            .split(',', '，', ';', '；')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
    val autoIds = autoOrder.toSet()
    val items = remember(hour, reloadKey) { loadGrabItems(hour) }
    val shown = remember(items, keyword) {
        if (keyword.isBlank()) items else items.filter { it.name.contains(keyword, true) }
    }
    val online = remember(reloadKey) { readOnlineIds() }
    val diff = remember(hour, reloadKey, items) { saveAndDiff(context, hour, items) }

    var tick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            tick = System.currentTimeMillis()
        }
    }
    val countdown = remember(tick) { nextSecKillCountdown() }

    Scaffold(
        topBar = { LogTopBar(title = "会员兑换", onBack = { activity.finish() }) },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            val cooling = remember(reloadKey) {
                MemberExchangeGuard.inCooldown() && !MemberExchangeGuard.isWhitelisted()
            }
            if (cooling) {
                CoolDownCard(MemberExchangeGuard.remainDays(), onActivate = { code ->
                    if (activity.activateWhitelist(code)) {
                        reloadKey++
                    }
                })
                return@Column
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HourCard("10点开抢", hour == 10, Modifier.weight(1f)) {
                    hour = 10
                    activity.refreshLibrary(10)
                }
                HourCard("20点开抢", hour == 20, Modifier.weight(1f)) {
                    hour = 20
                    activity.refreshLibrary(20)
                }
            }
            Spacer(Modifier.height(12.dp))

            SecKillTimeCard(activity)
            Spacer(Modifier.height(12.dp))

            WaitCard(countdown, diff)
            Spacer(Modifier.height(12.dp))

            WakeUpCard(context)
            Spacer(Modifier.height(12.dp))

            Text(
                "$hour 点整点开抢商品，共 ${shown.size} 件",
                color = MiuixTheme.colorScheme.onSurface
            )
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
            Spacer(Modifier.height(8.dp))

            if (items.isEmpty()) {
                CardColumn {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "暂无商品数据。先把「会员积分 | 兑换权益」跑一轮拉库，" +
                                "或点上面的整点卡片请求宿主刷新，然后重进本页。",
                            color = MiuixTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                shown.forEach { item ->
                    CardColumn {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.name,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    if (item.yuan.isNotEmpty() && item.yuan != "0")
                                        "${item.point}积分+${item.yuan}元"
                                    else "${item.point}积分",
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                                if (online.isNotEmpty() && !online.contains(item.benefitId)) {
                                    Text(
                                        "本轮未在售，可能已下架",
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            if (autoIds.contains(item.benefitId)) {
                                val order = autoOrder.indexOf(item.benefitId) + 1
                                Text(
                                    "第${order}位",
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                                TextButton(text = "▲", onClick = {
                                    activity.moveAuto(item.benefitId, -1)
                                    reloadKey++
                                })
                                TextButton(text = "▼", onClick = {
                                    activity.moveAuto(item.benefitId, 1)
                                    reloadKey++
                                })
                            }
                            TextButton(
                                text = if (autoIds.contains(item.benefitId)) "取消" else "自动",
                                onClick = {
                                    activity.setAuto(item.benefitId, !autoIds.contains(item.benefitId))
                                    reloadKey++
                                }
                            )
                            TextButton(
                                text = "立即兑换",
                                onClick = { activity.grabNow(item.benefitId, item.name) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        text = "刷新商品列表",
                        onClick = {
                            activity.refreshLibrary(hour)
                            reloadKey++
                        }
                    )
                    TextButton(text = "秒杀自检", onClick = { activity.selfTest() })
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** 秒杀时间点：预填当前配置，可一键填当前时间，保存时自动补冒号与秒。 */
@Composable
private fun SecKillTimeCard(activity: MiuixMemberExchangeActivity) {
    val initial = remember {
        ConfigV2.INSTANCE.getModelFields("antMember")
            ?.get("memberPointExchangeSecKillTimes")?.value?.toString().orEmpty()
    }
    var text by remember { mutableStateOf(initial) }
    CardColumn {
        Column(Modifier.padding(16.dp)) {
            Text("秒杀时间点", color = MiuixTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
            Text(
                "支持 10:00:00,20:00:00（秒可省略）。整点前 15 秒预热，到点毫秒连打。",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            Spacer(Modifier.height(8.dp))
            TextField(
                value = text,
                onValueChange = { text = it },
                label = "HH:mm:ss，多个用逗号分隔",
                colors = liquidTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(text = "填入当前时间", onClick = {
                    text = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date())
                })
                TextButton(text = "保存", onClick = {
                    if (activity.saveSecKillTimes(normalizeTimes(text))) {
                        text = normalizeTimes(text)
                    }
                })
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

/** 整点守候：倒计时 + 前台提示 + 上次刷新比对结果。 */
@Composable
private fun WaitCard(countdown: String, diff: String) {
    CardColumn {
        Column(Modifier.padding(16.dp)) {
            Text("整点守候", color = MiuixTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
            Text(countdown, color = MiuixTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(
                "开抢前请让本页与支付宝保持前台；抢到混合支付商品会自动跳到收银台，" +
                    "请立刻输入支付密码锁单，超时未付会被取消。",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            if (diff.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(diff, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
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
    CardColumn {
        Column(Modifier.padding(16.dp)) {
            Text("后台唤醒自检", color = MiuixTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
            Text(
                "省电策略：" + if (ignoring) "已加入白名单 ✓" else "受限（整点可能打不开支付宝）",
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

@Composable
private fun HourCard(title: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    CardColumn(modifier = modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                title,
                color = MiuixTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (selected) "当前展示 · 点此刷新" else "拉取该整点商品",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
            Spacer(Modifier.height(8.dp))
            TextButton(text = if (selected) "刷新" else "开抢列表", onClick = onClick)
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

/** 读宿主最近一轮「在售快照」；读不到返回空集（此时不做下架标记，避免误伤）。 */
private fun readOnlineIds(): Set<String> {
    val ids = LinkedHashSet<String>()
    runCatching {
        val f = java.io.File(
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
private fun saveAndDiff(context: Context, hour: Int, items: List<GrabItem>): String {
    val prefs = context.getSharedPreferences("sesame_f_member_exchange", Context.MODE_PRIVATE)
    val key = "snapshot_$hour"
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
    if (!any || best < 0) return "未配置秒杀时间点（上方填入 10:00:00,20:00:00 并保存）"
    val remain = best - now
    val hh = remain / 3_600_000
    val mm = remain % 3_600_000 / 60_000
    val ss = remain % 60_000 / 1000
    return String.format(Locale.ROOT, "距 %s 还有 %02d:%02d:%02d（整点前15秒开始预热）", bestText, hh, mm, ss)
}

/** 从 App 侧已加载的权益库按 grabHour 取整点商品。 */
private fun loadGrabItems(hour: Int): List<GrabItem> {
    val list = ArrayList<GrabItem>()
    for (benefitId in MemberBenefitIdMap.getMap().keys) {
        val grabHour = MemberBenefitIdMap.getGrabHour(benefitId).orEmpty()
        if (grabHour.isEmpty() || grabHour == "-1") continue
        if (grabHour.trim().toIntOrNull() != hour) continue
        list.add(
            GrabItem(
                benefitId = benefitId,
                name = MemberBenefitIdMap.getRealName(benefitId).orEmpty().ifEmpty { benefitId },
                point = MemberBenefitIdMap.getPoint(benefitId).orEmpty().trim().toIntOrNull() ?: 0,
                yuan = MemberBenefitIdMap.getYuan(benefitId).orEmpty()
            )
        )
    }
    return list.sortedBy { it.point }
}

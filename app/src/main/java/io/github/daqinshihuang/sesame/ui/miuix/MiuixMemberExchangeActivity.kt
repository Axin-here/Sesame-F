package io.github.daqinshihuang.sesame.ui.miuix

import android.os.Bundle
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.daqinshihuang.sesame.data.ConfigPreload
import io.github.daqinshihuang.sesame.data.ConfigV2
import io.github.daqinshihuang.sesame.data.Model
import io.github.daqinshihuang.sesame.model.task.antMember.AntMember
import io.github.daqinshihuang.sesame.ui.HostBridge
import io.github.daqinshihuang.sesame.util.ToastUtil
import io.github.daqinshihuang.sesame.util.idMap.MemberBenefitIdMap
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
        setAppContent { MemberExchangeScreen(this) }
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
    // 每次进入页面重新读一次权益库（宿主可能刚刷新过）
    var reloadKey by remember { mutableStateOf(0) }
    var hour by remember { mutableStateOf(10) }

    val autoIds = remember(reloadKey) {
        ConfigV2.INSTANCE.getModelFields("antMember")
            ?.get("memberPointExchangeAutoIds")?.value.toString()
            .split(',', '，', ';', '；')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }
    val items = remember(hour, reloadKey) { loadGrabItems(hour) }

    Scaffold(
        topBar = {
            LogTopBar(title = "会员兑换", onBack = { activity.finish() })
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

            Text(
                "$hour 点整点开抢商品，共 ${items.size} 件",
                color = MiuixTheme.colorScheme.onBackground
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
                items.forEach { item ->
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
                            }
                            Spacer(Modifier.width(8.dp))
                            TextButton(
                                text = if (autoIds.contains(item.benefitId)) "自动 ✓" else "自动",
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
                TextButton(
                    text = "刷新商品列表",
                    onClick = {
                        activity.refreshLibrary(hour)
                        reloadKey++
                    }
                )
                Spacer(Modifier.height(24.dp))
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

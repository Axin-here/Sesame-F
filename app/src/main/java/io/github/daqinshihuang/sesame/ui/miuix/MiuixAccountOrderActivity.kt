package io.github.daqinshihuang.sesame.ui.miuix

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.daqinshihuang.sesame.data.AccountSwitchConfig
import io.github.daqinshihuang.sesame.util.ToastUtil
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 宿主包名：点「+」拉起支付宝去登录新账号 */
private const val HOST_PACKAGE = "com.eg.android.AlipayGphone"

/** 列表行固定高度：拖动排序按这个高度换算目标位置，行高不一致会算错 */
private val ROW_HEIGHT = 64.dp

/**
 * 账号切换顺序编辑页：长按拖动排序、左滑删除，保存后写回公共配置文件 config/config_common.json。
 *
 * 账号列表由支付宝侧读取并合并进配置文件（模块启动时自动同步），这里只负责调整顺序。
 * 顶栏「刷新」请宿主进程重新读取支付宝登录账号并合并进配置；
 * 「+」拉起支付宝让用户登录新账号，返回本页时自动刷新一次。
 */
class MiuixAccountOrderActivity : MiuixBaseActivity() {

    /** 点过「+」去支付宝登录账号：回到本页时自动刷新列表 */
    var awaitingAddReturn = false

    /** 每次从支付宝返回 +1，用来触发界面重新刷新 */
    val addReturnTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setAppContent {
            AccountOrderScreen(this)
        }
    }

    override fun onResume() {
        super.onResume()
        if (awaitingAddReturn) {
            awaitingAddReturn = false
            addReturnTick.intValue++
        }
    }
}

@Composable
fun AccountOrderScreen(activity: MiuixAccountOrderActivity) {
    val context = LocalContext.current
    // 进入页面时的账号快照；顺序调整在本地做，点「保存」后一次性写回
    var accounts by remember {
        mutableStateOf(
            AccountSwitchConfig.getAccountSwitchAccounts().map { it.copy() }
        )
    }
    var refreshing by remember { mutableStateOf(false) }
    // 正在被拖动的行：非空时锁住外层滚动，否则拖动会被页面滚动抢走
    var draggingUid by remember { mutableStateOf<String?>(null) }
    var dragDelta by remember { mutableFloatStateOf(0f) }
    // 同一时间只允许一行左滑露出「删除」
    var revealedUid by remember { mutableStateOf<String?>(null) }
    val rowHeightPx = with(LocalDensity.current) { ROW_HEIGHT.toPx() }

    /*
     * 刷新：宿主进程读支付宝账号需要走反射，耗时且只能在宿主进程里做，
     * 这里发一条控制指令过去，再等宿主回一条同步结果。流程见 AccountListSync。
     */
    LaunchedEffect(refreshing) {
        if (!refreshing) {
            return@LaunchedEffect
        }
        val result = AccountListSync.refresh(context)
        // 列表内容有变化就先把界面更新上，回包可能稍晚才到
        val fresh = AccountSwitchConfig.readFresh().accountSwitchAccounts
        if (fresh.map { it.uid } != accounts.map { it.uid }) {
            accounts = fresh.map { it.copy() }
        }
        refreshing = false
        ToastUtil.show(context, result.tip())
    }
    // 从支付宝登录完新账号回来：自动刷新一次，省掉再点一次刷新按钮
    LaunchedEffect(activity.addReturnTick.intValue) {
        if (activity.addReturnTick.intValue > 0) {
            refreshing = true
        }
    }

    // 刷新中的旋转动画：账号同步要等宿主回包，十几秒没有任何反馈会让人以为没点到
    val spin = rememberInfiniteTransition(label = "refresh")
    val spinAngle by spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "refreshAngle"
    )

    Scaffold(
        topBar = {
            LogTopBar(
                title = "账号切换顺序",
                onBack = { activity.finish() },
                actions = {
                    IconButton(onClick = {
                        if (!refreshing) {
                            refreshing = true
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "刷新账号列表",
                            tint = if (refreshing) MiuixTheme.colorScheme.primary
                            else MiuixTheme.colorScheme.onBackground,
                            modifier = if (refreshing) Modifier.rotate(spinAngle) else Modifier
                        )
                    }
                    IconButton(onClick = { openHostToAddAccount(activity, context) }) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "添加账号",
                            tint = MiuixTheme.colorScheme.onBackground
                        )
                    }
                }
            )
        },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState(), enabled = draggingUid == null)
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            if (accounts.isEmpty()) {
                SmallTitle(text = "暂无账号")
                Text(
                    text = "启动模块后会自动读取支付宝已登录账号；也可先在支付宝登录多个账号再回到本页，"
                            + "或点右上角刷新按钮、加号按钮。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
                Spacer(Modifier.height(12.dp))
            } else {
                SmallTitle(text = "切号顺序（第 1 个先执行，循环执行）")
                CardColumn {
                    accounts.forEachIndexed { index, account ->
                        // 必须按 uid 分组：拖动交换后同一行会换到别的下标，
                        // 没有 key 时 Compose 会把「换下来的另一行」当成这一行，
                        // pointerInput 因 key 变化重启，拖到一半手势就断了
                        key(account.uid) {
                            val isDragging = draggingUid == account.uid
                            val dragModifier = Modifier.pointerInput(account.uid, accounts.size) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingUid = account.uid
                                        dragDelta = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragDelta += amount.y
                                        val from = accounts.indexOfFirst { it.uid == account.uid }
                                        if (from < 0) {
                                            return@detectDragGesturesAfterLongPress
                                        }
                                        // 越过半行就与相邻项交换：交换后视觉位置正好补上一行，
                                        // 从累计位移里扣掉行高，行才会一直粘在手指下面
                                        if (dragDelta > rowHeightPx / 2 && from < accounts.lastIndex) {
                                            accounts = accounts.toMutableList().also {
                                                it.add(from + 1, it.removeAt(from))
                                            }
                                            dragDelta -= rowHeightPx
                                        } else if (dragDelta < -rowHeightPx / 2 && from > 0) {
                                            accounts = accounts.toMutableList().also {
                                                it.add(from - 1, it.removeAt(from))
                                            }
                                            dragDelta += rowHeightPx
                                        }
                                    },
                                    onDragEnd = {
                                        draggingUid = null
                                        dragDelta = 0f
                                    },
                                    onDragCancel = {
                                        draggingUid = null
                                        dragDelta = 0f
                                    }
                                )
                            }
                            SwipeRevealRow(
                                rowKey = account.uid ?: "",
                                revealedKey = revealedUid,
                                onRevealChange = { revealedUid = it },
                                onDelete = {
                                    revealedUid = null
                                    accounts = accounts.filterNot { it.uid == account.uid }
                                    ToastUtil.show(context, "已移除，点「保存」生效")
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(ROW_HEIGHT)
                                    .zIndex(if (isDragging) 1f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragging) dragDelta else 0f
                                    }
                                    .background(
                                        if (isDragging) MiuixTheme.colorScheme.surface
                                        else Color.Transparent
                                    )
                                    .then(dragModifier)
                            ) {
                                Row(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${index + 1}. ${account.displayName}",
                                        style = MiuixTheme.textStyles.headline1,
                                        color = MiuixTheme.colorScheme.onBackground,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(text = "保存", onClick = {
                        val saved = AccountSwitchConfig.setAccountSwitchAccounts(accounts)
                        if (saved) {
                            ToastUtil.show(context, "保存成功！")
                            activity.finish()
                        } else {
                            ToastUtil.show(context, "保存失败，请检查存储权限")
                        }
                    })
                }
            }
        }
    }
}

/**
 * 拉起支付宝去登录新账号。
 *
 * <p>添加账号必须走支付宝自己的登录流程（模块拿不到登录态），
 * 这里只负责把用户送过去；回到本页时由 {@link MiuixAccountOrderActivity#onResume} 触发一次自动刷新。
 * 只能用 launcher intent：直接启动支付宝内部页面会被宿主当成外部深链拦掉。
 */
private fun openHostToAddAccount(activity: MiuixAccountOrderActivity, context: android.content.Context) {
    try {
        val intent = context.packageManager.getLaunchIntentForPackage(HOST_PACKAGE)
        if (intent == null) {
            ToastUtil.show(context, "未安装支付宝，无法添加账号")
            return
        }
        activity.awaitingAddReturn = true
        intent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        )
        context.startActivity(intent)
        ToastUtil.show(context, "请在支付宝「我的-设置-账号管理」登录新账号，返回后自动刷新")
    } catch (t: Throwable) {
        ToastUtil.show(context, "打开支付宝失败：${t.message}")
    }
}

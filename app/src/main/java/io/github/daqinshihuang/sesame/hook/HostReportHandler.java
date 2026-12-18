package io.github.daqinshihuang.sesame.hook;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD;
import io.github.daqinshihuang.sesame.BuildConfig;
import io.github.daqinshihuang.sesame.util.ServerGuard;
import io.github.daqinshihuang.sesame.util.Status;
import io.github.daqinshihuang.sesame.util.TodayLedger;
import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;

/**
 * 今日概览快照：把「限停状态、各模块最近一次执行、接口冷却、今日次数」一次返回给模块 App。
 *
 * <p>为什么要有这个接口：这些状态都只存在于宿主进程内存里（注入在支付宝进程内），
 * 模块 App 是另一个进程，读不到；以前用户只能翻日志逐条拼，还经常把
 * 「每日次数上限」「接口 102 冷却」「风控限停」误判成功能失效。
 *
 * <p>只读：不触发任务、不改冷却、不写盘。令牌校验沿用 {@link BaseHandler}，无令牌 401。
 * <p>数据边界：只返回模块名与状态，不返回请求体、不返回账号列表。
 */
public class HostReportHandler extends BaseHandler {

    public HostReportHandler(String secretToken) {
        super(secretToken);
    }

    @Override
    protected NanoHTTPD.Response onGet(NanoHTTPD.IHTTPSession session) {
        Map<String, Object> data = new HashMap<>();
        long now = System.currentTimeMillis();
        data.put("generatedAt", now);
        data.put("version", BuildConfig.VERSION_NAME);
        String uid = UserIdMap.getCurrentUid();
        data.put("uid", uid == null ? "" : uid);
        data.put("online", !ApplicationHook.isOffline());

        // 全局限停：页面顶部状态条靠这块决定红/黄/绿
        Map<String, Object> suspend = new HashMap<>();
        boolean suspended = ServerGuard.isSuspended();
        suspend.put("active", suspended);
        if (suspended) {
            suspend.put("kind", String.valueOf(ServerGuard.suspendKind()));
            suspend.put("tip", ServerGuard.suspendTip());
            suspend.put("until", ServerGuard.suspendUntil());
        }
        data.put("suspend", suspend);

        // 各模块最近一次执行：未启动过的模块不在列表里，由 App 侧与启用列表取并集
        List<Map<String, Object>> modules = new ArrayList<>();
        for (TodayLedger.Entry entry : TodayLedger.snapshot()) {
            Map<String, Object> item = new HashMap<>();
            item.put("name", entry.module);
            item.put("state", entry.state);
            item.put("at", entry.at);
            item.put("costMs", entry.costMs);
            item.put("reason", entry.reason);
            modules.add(item);
        }
        data.put("modules", modules);

        // 接口冷却：只给展示名与剩余毫秒，App 侧自己算分钟
        List<Map<String, Object>> cooldowns = new ArrayList<>();
        for (ServerGuard.Cooldown cooldown : ServerGuard.cooldownSnapshot()) {
            Map<String, Object> item = new HashMap<>();
            item.put("name", cooldown.name);
            item.put("until", cooldown.until);
            item.put("remainMs", Math.max(0L, cooldown.until - now));
            cooldowns.add(item);
        }
        data.put("cooldowns", cooldowns);

        // 今日次数：只给聚合值，不暴露内部任务键
        Map<String, Object> counters = new HashMap<>();
        try {
            counters.put("gameTaskToday", Status.getGameTaskSubmitTotalToday());
        } catch (Throwable t) {
            // 状态文件不可读时不影响其它段落展示
            counters.put("gameTaskToday", -1);
        }
        data.put("counters", counters);

        return ok(data);
    }
}

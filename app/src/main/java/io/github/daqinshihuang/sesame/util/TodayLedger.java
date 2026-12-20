package io.github.daqinshihuang.sesame.util;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 今日执行台账：每个模块「最近一次」执行的时间、耗时与结果，供「今日概览」展示。
 *
 * <p>为什么单独存一份而不是解析日志：日志是纯文本，按行反解既慢又容易随文案改动失效；
 * 这里只在「执行开始/结束」两个既有埋点各写一次内存，读取是一次快照，成本可忽略。
 *
 * <p>只保留当天：跨天后首次访问即整体清空，不需要常驻任务或周期定时器。
 * 数据仅存内存，进程重启后从空开始——页面会明确标注「本次启动以来」，不假装成完整历史。
 */
public final class TodayLedger {

    /** 运行中 */
    public static final String RUNNING = "running";
    /** 本轮正常结束 */
    public static final String DONE = "done";
    /** 本轮异常结束 */
    public static final String FAILED = "failed";
    /** 本轮被作废/限停提前结束 */
    public static final String CANCELLED = "cancelled";
    /** 本轮未启动 */
    public static final String SKIPPED = "skipped";

    private static final Map<String, Entry> ENTRIES = new ConcurrentHashMap<>();
    private static volatile String dayKey = "";

    private TodayLedger() {
    }

    /** 单条台账 */
    public static final class Entry {
        public final String module;
        public volatile String state;
        /** 状态变化时间：开始时为开始时刻，结束后为结束时刻 */
        public volatile long at;
        /** 本轮耗时；未结束时为 0 */
        public volatile long costMs;
        /** 未执行/失败原因，正常结束为空串 */
        public volatile String reason;
        /** 本轮实际操作条数（日志计数）；-1 表示未采集 */
        public volatile int actions = -1;
        /** 本轮结束时是否仍有待完成 / 待领取任务 */
        public volatile boolean unresolved;

        Entry(String module) {
            this.module = module;
            this.state = RUNNING;
            this.at = System.currentTimeMillis();
            this.reason = "";
        }
    }

    public static void start(String module) {
        if (module == null || module.isEmpty()) {
            return;
        }
        rollIfNewDay();
        ENTRIES.put(module, new Entry(module));
    }

    public static void finish(String module, String state, long costMs, String reason) {
        finish(module, state, costMs, reason, -1, false);
    }

    /**
     * @param actions    本轮实际操作条数，-1 表示未采集
     * @param unresolved 本轮结束时是否仍有待完成 / 待领取任务
     */
    public static void finish(String module, String state, long costMs, String reason,
                              int actions, boolean unresolved) {
        if (module == null || module.isEmpty()) {
            return;
        }
        rollIfNewDay();
        Entry entry = ENTRIES.get(module);
        if (entry == null) {
            // 没有开始记录（例如直接调用 run）时补一条，避免结束后反而没有台账
            entry = new Entry(module);
            ENTRIES.put(module, entry);
        }
        entry.state = state;
        entry.at = System.currentTimeMillis();
        entry.costMs = Math.max(0L, costMs);
        entry.reason = reason == null ? "" : reason;
        entry.actions = actions;
        entry.unresolved = unresolved;
    }

    /**
     * 本轮未启动。
     * <p>已经有当天结束记录（跑过/失败/作废）时不覆盖：否则同一模块前一轮跑过、
     * 下一轮因条件不满足被跳过，页面上就会从「已完成」倒回「未执行」，反而误导。
     */
    public static void skip(String module, String reason) {
        if (module == null || module.isEmpty()) {
            return;
        }
        rollIfNewDay();
        Entry existing = ENTRIES.get(module);
        if (existing != null && !SKIPPED.equals(existing.state)) {
            return;
        }
        Entry entry = new Entry(module);
        entry.state = SKIPPED;
        entry.reason = reason == null ? "" : reason;
        ENTRIES.put(module, entry);
    }

    /** 今日快照：按状态变化时间倒序（最近的在前面） */
    public static List<Entry> snapshot() {
        rollIfNewDay();
        List<Entry> list = new ArrayList<>(ENTRIES.values());
        list.sort((a, b) -> Long.compare(b.at, a.at));
        return list;
    }

    /** 跨天清空：只看日期，不依赖 Status 的保存节奏 */
    private static void rollIfNewDay() {
        // 时区显式用上海，和日志时间戳口径一致
        SimpleDateFormat shanghai = new SimpleDateFormat("yyyyMMdd", Locale.ROOT);
        shanghai.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
        String today = shanghai.format(new Date());
        if (!today.equals(dayKey)) {
            ENTRIES.clear();
            dayKey = today;
        }
    }
}

package io.github.daqinshihuang.sesame.model.task.antMember;

import org.json.JSONObject;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 会员（antMember）每日请求预算：按「uid + 北京业务日」落盘，限制签到、任务列表、积分凭证、
 * 黄金票、芝麻信用、我的快递、游戏中心宝箱等各类动作的每日请求次数。
 *
 * <p>现状问题（antMember/ 模块）：
 * <ul>
 *   <li>会员链路只有「当日完成/失败」布尔标记，没有「每日最多请求几次」的硬上限：
 *       任务失败、风控冷却到期、切号或重启进程后，同一批接口会按轮次重新累计请求，
 *       多账号/重试场景下请求数被无形放大，容易触发 1009 限流；</li>
 *   <li>{@code queryPointCert} 翻页与逐条领取只受单轮上限约束，跨轮累计次数不可见；</li>
 *   <li>黄金票收取/消费、芝麻粒上报/领取、快递任务、游戏中心宝箱等同样缺少跨轮、跨重启的预算。</li>
 * </ul>
 *
 * <p>通过 {@link Store} 持久化（接入方用 FileUtil 写到 {@code config/<uid>/member_daily_budget.json}），
 * JSON 含业务日 + 作用域（uid）+ counts；跨天自动清零、作用域不匹配时忽略旧数据、损坏按空预算。
 * 纯逻辑类，无 Android / Xposed 依赖，线程安全。
 */
public final class MemberActionBudget {

    /** 简易持久化接口；接入方用 FileUtil.readFromFile / write2File 实现。 */
    public interface Store {
        String read();

        void write(String content);
    }

    /** 会员签到（每日 1 次）。 */
    public static final String CAT_MEMBER_SIGN = "member.sign";
    /** 积分凭证分页（每页一次；默认最多 10 页/日）。 */
    public static final String CAT_CERT_PAGE = "cert.page";
    /** 积分凭证逐条领取。 */
    public static final String CAT_CERT_RECEIVE = "cert.receive";
    /** signPageTaskList 取数。 */
    public static final String CAT_TASK_FETCH = "task.fetch";
    /** queryAllStatusTaskList 取数。 */
    public static final String CAT_TASK_QUERY = "task.query";
    /** 会员/广告浏览任务执行（每完成一次 apply+execute 计 1）。 */
    public static final String CAT_TASK_APPLY = "task.apply";
    /** 广告任务（申请+完成）。 */
    public static final String CAT_AD_TASK = "ad.task";
    /** 黄金票签到。 */
    public static final String CAT_GOLD_SIGN = "gold.sign";
    /** 黄金票首页/福利中心收取。 */
    public static final String CAT_GOLD_COLLECT = "gold.collect";
    /** 黄金票提取（消费）。 */
    public static final String CAT_GOLD_CONSUME = "gold.consume";
    /** 黄金票任务报名/提交。 */
    public static final String CAT_GOLD_TASK = "gold.task";
    /** 芝麻信用任务上报。 */
    public static final String CAT_SESAME_TASK = "sesame.task";
    /** 芝麻粒反馈领取。 */
    public static final String CAT_SESAME_CLAIM = "sesame.claim";
    /** 芝麻粒每日签到。 */
    public static final String CAT_SESAME_SIGN = "sesame.sign";
    /** 我的快递任务（推荐+普通）。 */
    public static final String CAT_EXPRESS_TASK = "express.task";
    /** 游戏中心会员场景宝箱领取。 */
    public static final String CAT_GAME_PRIZE = "game.prize";

    /** 默认各分类每日上限（保守值；按真机实测可调）。 */
    public static Map<String, Integer> defaultLimits() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put(CAT_MEMBER_SIGN, 3);
        m.put(CAT_CERT_PAGE, 30);
        m.put(CAT_CERT_RECEIVE, 40);
        m.put(CAT_TASK_FETCH, 20);
        m.put(CAT_TASK_QUERY, 20);
        m.put(CAT_TASK_APPLY, 60);
        m.put(CAT_AD_TASK, 20);
        m.put(CAT_GOLD_SIGN, 1);
        m.put(CAT_GOLD_COLLECT, 3);
        m.put(CAT_GOLD_CONSUME, 5);
        m.put(CAT_GOLD_TASK, 20);
        m.put(CAT_SESAME_TASK, 20);
        m.put(CAT_SESAME_CLAIM, 20);
        m.put(CAT_SESAME_SIGN, 1);
        m.put(CAT_EXPRESS_TASK, 12);
        m.put(CAT_GAME_PRIZE, 1);
        return m;
    }

    /** 分类对应的中文标签，用于日志与审计。 */
    public static String label(String category) {
        String cat = norm(category);
        if (CAT_MEMBER_SIGN.equals(cat)) {
            return "会员签到";
        }
        if (CAT_CERT_PAGE.equals(cat)) {
            return "积分凭证分页";
        }
        if (CAT_CERT_RECEIVE.equals(cat)) {
            return "积分凭证领取";
        }
        if (CAT_TASK_FETCH.equals(cat)) {
            return "会员任务列表";
        }
        if (CAT_TASK_QUERY.equals(cat)) {
            return "可领任务列表";
        }
        if (CAT_TASK_APPLY.equals(cat)) {
            return "会员浏览任务";
        }
        if (CAT_AD_TASK.equals(cat)) {
            return "会员广告任务";
        }
        if (CAT_GOLD_SIGN.equals(cat)) {
            return "黄金票签到";
        }
        if (CAT_GOLD_COLLECT.equals(cat)) {
            return "黄金票收取";
        }
        if (CAT_GOLD_CONSUME.equals(cat)) {
            return "黄金票提取";
        }
        if (CAT_GOLD_TASK.equals(cat)) {
            return "黄金票任务";
        }
        if (CAT_SESAME_TASK.equals(cat)) {
            return "芝麻信用任务";
        }
        if (CAT_SESAME_CLAIM.equals(cat)) {
            return "芝麻粒领取";
        }
        if (CAT_SESAME_SIGN.equals(cat)) {
            return "芝麻粒签到";
        }
        if (CAT_EXPRESS_TASK.equals(cat)) {
            return "我的快递任务";
        }
        if (CAT_GAME_PRIZE.equals(cat)) {
            return "游戏中心宝箱";
        }
        return cat;
    }

    private final Store store;
    private final String scope;
    private final Map<String, Integer> limits;
    private final Map<String, Integer> counts = new LinkedHashMap<>();

    private String dayKey = "";
    private boolean loaded;

    public MemberActionBudget(Store store, String scope, long nowMillis) {
        this(store, scope, defaultLimits(), nowMillis);
    }

    public MemberActionBudget(Store store, String scope, Map<String, Integer> limits, long nowMillis) {
        this.store = store;
        this.scope = scope == null ? "" : scope;
        this.limits = new LinkedHashMap<>();
        if (limits != null) {
            for (Map.Entry<String, Integer> e : limits.entrySet()) {
                String k = norm(e.getKey());
                if (!k.isEmpty()) {
                    this.limits.put(k, Math.max(0, e.getValue() == null ? 0 : e.getValue()));
                }
            }
        }
        roll(nowMillis);
    }

    /** 对齐北京业务日：跨天清空内存计数并尝试从存储加载当日记录（读操作不落盘）。 */
    public synchronized void roll(long nowMillis) {
        String today = MemberClock.todayKey(nowMillis);
        if (loaded && today.equals(dayKey)) {
            return;
        }
        dayKey = today;
        counts.clear();
        loaded = true;
        if (store == null) {
            return;
        }
        try {
            String raw = store.read();
            if (raw == null || raw.trim().isEmpty()) {
                return;
            }
            JSONObject jo = new JSONObject(raw);
            if (!today.equals(jo.optString("day", "")) || !scope.equals(jo.optString("scope", ""))) {
                return;
            }
            JSONObject c = jo.optJSONObject("counts");
            if (c != null) {
                for (Iterator<String> it = c.keys(); it.hasNext(); ) {
                    String k = it.next();
                    int v = Math.max(0, c.optInt(k, 0));
                    if (!norm(k).isEmpty() && v > 0) {
                        counts.put(norm(k), v);
                    }
                }
            }
        } catch (Throwable ignored) {
            counts.clear();
        }
    }

    /** 今日该分类是否还有额度（未知分类或额度为 0 返回 false）。 */
    public synchronized boolean canConsume(String category, long nowMillis) {
        roll(nowMillis);
        int limit = limitOf(category);
        return limit > 0 && countOf(category) < limit;
    }

    /** 占用一次额度并落盘；超限返回 false 且不计数、不写盘。 */
    public synchronized boolean tryConsume(String category, long nowMillis) {
        roll(nowMillis);
        if (!canConsume(category, nowMillis)) {
            return false;
        }
        String cat = norm(category);
        counts.put(cat, countOf(cat) + 1);
        persist();
        return true;
    }

    public synchronized int count(String category, long nowMillis) {
        roll(nowMillis);
        return countOf(category);
    }

    public synchronized int remaining(String category, long nowMillis) {
        roll(nowMillis);
        return Math.max(0, limitOf(category) - countOf(category));
    }

    /** 某分类的每日上限（未配置返回 0）。 */
    public synchronized int limit(String category) {
        return limitOf(category);
    }

    public synchronized String dayKey() {
        return dayKey;
    }

    public synchronized String scope() {
        return scope;
    }

    /** 一行摘要：已用/上限为正的分类。 */
    public synchronized String summary(long nowMillis) {
        roll(nowMillis);
        StringBuilder sb = new StringBuilder("会员预算：");
        boolean first = true;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (e.getValue() == null || e.getValue() <= 0) {
                continue;
            }
            if (!first) {
                sb.append("，");
            }
            first = false;
            sb.append(label(e.getKey())).append(" ").append(e.getValue())
                    .append("/").append(limitOf(e.getKey()));
        }
        if (first) {
            sb.append("未消耗");
        }
        return sb.toString();
    }

    private int limitOf(String category) {
        Integer v = limits.get(norm(category));
        return v == null ? 0 : Math.max(0, v);
    }

    private int countOf(String category) {
        Integer v = counts.get(norm(category));
        return v == null ? 0 : v;
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim();
    }

    private void persist() {
        if (store == null) {
            return;
        }
        try {
            JSONObject jo = new JSONObject();
            jo.put("day", dayKey);
            jo.put("scope", scope);
            JSONObject c = new JSONObject();
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                if (e.getValue() != null && e.getValue() > 0) {
                    c.put(e.getKey(), e.getValue());
                }
            }
            jo.put("counts", c);
            store.write(jo.toString());
        } catch (Throwable ignored) {
            // 落盘失败不影响本轮内存计数，下次成功写入时覆盖
        }
    }
}

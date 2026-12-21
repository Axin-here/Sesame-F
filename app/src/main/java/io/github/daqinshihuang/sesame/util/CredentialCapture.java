package io.github.daqinshihuang.sesame.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.github.daqinshihuang.sesame.data.TokenConfig;
import io.github.daqinshihuang.sesame.model.normal.base.BaseModel;

/**
 * 接口凭证自动更新：宿主页面发出的请求头里往往带着平台凭证（如淘宝 3小时公益的 csr-token），
 * 模块既然已注入宿主，就可以在请求经过时把新凭证留下来，不需要 root 抓包工具、也不需要电脑。
 *
 * <p>通用设计：每种凭证只注册一个目标（页面域名 + 要取的请求头 + 保存方式），
 * 拦截、比对、写盘、日志全部复用。以后要支持别的凭证，在 {@link #TARGETS} 里加一条即可。
 *
 * <p>使用方式：打开「自动更新接口凭证」开关后，正常打开一次对应页面即完成更新；
 * 凭证失效时模块会登记待抓取并给出提示，抓没抓到日志里都写明确结论。
 */
public final class CredentialCapture {

    private static final String TAG = "CredentialCapture";

    /** 一个凭证目标：host 命中且请求头里带齐 headers 时才采纳 */
    private static final class Target {
        final String id;
        final String label;
        final String host;
        final String[] headers;

        Target(String id, String label, String host, String... headers) {
            this.id = id;
            this.label = label;
            this.host = host;
            this.headers = headers;
        }
    }

    private static final List<Target> TARGETS = new ArrayList<>();

    /** 各目标当天是否已提示过「待抓取」，避免每次失败都刷一条 */
    private static final Map<String, String> pendingDay = new ConcurrentHashMap<>();

    static {
        TARGETS.add(new Target("3hours", "3小时公益", "m.3hours.taobao.com", "csr-token", "csr-uuid"));
    }

    private CredentialCapture() {
    }

    /** 总开关：默认开启，关闭后完全不读取任何请求头 */
    public static boolean isEnabled() {
        try {
            return Boolean.TRUE.equals(BaseModel.getAutoCredentialUpdate().getValue());
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 请求经过时的入口（只读，不影响请求本身）。
     *
     * @param url     请求地址
     * @param headers 请求头，可能为 null
     */
    public static void onRequest(String url, Map<String, String> headers) {
        if (url == null || headers == null || headers.isEmpty() || !isEnabled()) {
            return;
        }
        try {
            for (Target target : TARGETS) {
                if (!url.contains(target.host)) {
                    continue;
                }
                List<String> values = new ArrayList<>(target.headers.length);
                for (String name : target.headers) {
                    String value = header(headers, name);
                    if (value == null || value.isEmpty()) {
                        // 头不齐不采纳，避免把半套凭证写进去
                        values.clear();
                        break;
                    }
                    values.add(value);
                }
                if (!values.isEmpty()) {
                    apply(target, values);
                }
                return;
            }
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
    }

    /** 请求头名不区分大小写 */
    private static String header(Map<String, String> headers, String name) {
        String value = headers.get(name);
        if (value != null) {
            return value;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    /** 与现值不同才写盘，并记一条明确结论 */
    private static void apply(Target target, List<String> values) {
        if (!"3hours".equals(target.id)) {
            return;
        }
        TokenConfig config = TokenConfig.INSTANCE;
        String newToken = values.get(0);
        String newUuid = values.get(1);
        boolean tokenChanged = !newToken.equals(config.getThreeHoursCsrToken());
        boolean uuidChanged = !newUuid.equals(config.getThreeHoursCsrUuid());
        if (!tokenChanged && !uuidChanged) {
            return;
        }
        config.setThreeHoursCsrToken(newToken);
        config.setThreeHoursCsrUuid(newUuid);
        TokenConfig.save();
        pendingDay.remove(target.id);
        Log.record("凭证🔄" + target.label + "已自动更新"
                + (tokenChanged ? " csr-token" : "") + (uuidChanged ? " csr-uuid" : ""));
    }

    /** 接口报凭证失效时调用：登记待抓取，当天只提示一次 */
    public static void markExpired(String targetId) {
        String today = TimeUtil.getDateStr();
        if (today.equals(pendingDay.put(targetId, today))) {
            return;
        }
        for (Target target : TARGETS) {
            if (target.id.equals(targetId)) {
                Log.record("凭证⚠️" + target.label + "凭证失效，打开一次" + target.label + "页面即可自动更新（无需抓包工具）");
                return;
            }
        }
    }
}

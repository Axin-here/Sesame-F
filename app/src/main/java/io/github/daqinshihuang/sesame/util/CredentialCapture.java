package io.github.daqinshihuang.sesame.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.daqinshihuang.sesame.data.TokenConfig;
import io.github.daqinshihuang.sesame.model.normal.base.BaseModel;
import io.github.daqinshihuang.sesame.util.compat.XC_MethodHook;
import io.github.daqinshihuang.sesame.util.compat.XposedBridge;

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

    /** 小程序 my.request 实际经过的原生网络代理；3 小时公益的凭证只在这条通道出现。 */
    private static final String CRV_REQUEST_PROXY = "com.alibaba.xriver.android.proxy.CRVRequestProxy";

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

    /** 已 hook 的 WebViewClient 类，避免重复挂钩 */
    private static final Set<String> hookedClients = ConcurrentHashMap.newKeySet();

    private static final AtomicBoolean installed = new AtomicBoolean();

    static {
        TARGETS.add(new Target("3hours", "3小时公益", "m.3hours.taobao.com", "csr-token", "csr-uuid"));
    }

    private CredentialCapture() {
    }

    /**
     * 独立安装轻量拦截通道。
     * <p>不能挂在 MiniProgramCaptureHook 上：调试开关关闭时它整套都不安装，凭证功能会随之失效。
     * WebViewClient 覆盖普通 WebView 资源请求，CRVRequestProxy 覆盖小程序 my.request 原生网络请求；
     * 两条都只读目标请求头，不开 WebView 调试、不注入 JS，与完整抓包开关无关。
     */
    public static void install(ClassLoader classLoader) {
        if (classLoader == null || !installed.compareAndSet(false, true)) {
            return;
        }
        hookWebView(classLoader, "android.webkit.WebView");
        hookWebView(classLoader, "com.uc.webview.export.WebView");
        hookNativeRequestProxy(classLoader);
    }

    /** 原生请求只读监听：handleRequest(Page, JSONObject, long)，不改参数与返回值。 */
    private static void hookNativeRequestProxy(ClassLoader classLoader) {
        try {
            Class<?> proxyClass = XHelpers.findClassIfExists(CRV_REQUEST_PROXY, classLoader);
            if (proxyClass == null) {
                return;
            }
            int count = XposedBridge.hookAllMethods(proxyClass, "handleRequest", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    if (!isEnabled() || p.args == null) {
                        return;
                    }
                    for (Object arg : p.args) {
                        if (arg instanceof Map && captureNativeRequest((Map<?, ?>) arg)) {
                            return;
                        }
                    }
                }
            }).size();
            if (count > 0) {
                Log.debug("凭证原生请求监听已安装: handleRequest(" + count + ")");
            }
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
    }

    /** 从 my.request 参数取 URL 和 headers；不是请求 JSON 时返回 false，继续检查其他参数。 */
    private static boolean captureNativeRequest(Map<?, ?> request) {
        Object url = request.get("url");
        if (url == null || url.toString().isEmpty()) {
            return false;
        }
        Map<String, String> headers = new HashMap<>();
        collectHeaders(request.get("headers"), headers);
        onRequest(url.toString(), headers);
        return true;
    }

    /** 宿主 headers 常见两种结构：{名称:值} 的 Map，或 [{名称:值}, ...] 的 JSON 数组。 */
    private static void collectHeaders(Object raw, Map<String, String> output) {
        if (raw instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) raw).entrySet()) {
                addHeader(output, entry.getKey(), entry.getValue());
            }
        } else if (raw instanceof Iterable) {
            for (Object item : (Iterable<?>) raw) {
                if (!(item instanceof Map)) {
                    continue;
                }
                Map<?, ?> header = (Map<?, ?>) item;
                Object name = header.get("name");
                if (name != null && header.containsKey("value")) {
                    addHeader(output, name, header.get("value"));
                } else {
                    for (Map.Entry<?, ?> entry : header.entrySet()) {
                        addHeader(output, entry.getKey(), entry.getValue());
                    }
                }
            }
        }
    }

    private static void addHeader(Map<String, String> output, Object name, Object value) {
        if (name != null && value != null) {
            output.put(name.toString(), value.toString());
        }
    }

    private static void hookWebView(ClassLoader classLoader, String className) {
        try {
            Class<?> webViewClass = XHelpers.findClassIfExists(className, classLoader);
            if (webViewClass == null) {
                return;
            }
            XposedBridge.hookAllMethods(webViewClass, "setWebViewClient", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    if (!isEnabled() || p.args == null || p.args.length == 0 || p.args[0] == null) {
                        return;
                    }
                    hookClient(p.args[0].getClass());
                }
            });
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
    }

    /** 只读 shouldInterceptRequest 的请求头，不改写返回值，业务链路不变 */
    private static void hookClient(Class<?> clientClass) {
        if (!hookedClients.add(clientClass.getName())) {
            return;
        }
        try {
            XposedBridge.hookAllMethods(clientClass, "shouldInterceptRequest", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    if (!isEnabled() || p.args == null || p.args.length < 2) {
                        return;
                    }
                    try {
                        Object request = p.args[1];
                        // (WebView, String) 旧签名拿不到请求头，直接跳过
                        if (request == null || request instanceof String) {
                            return;
                        }
                        Object url = XHelpers.callMethod(request, "getUrl");
                        Object headers = XHelpers.callMethod(request, "getRequestHeaders");
                        if (url != null && headers instanceof Map) {
                            @SuppressWarnings("unchecked")
                            Map<String, String> map = (Map<String, String>) headers;
                            onRequest(url.toString(), map);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            hookedClients.remove(clientClass.getName());
        }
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

package io.github.daqinshihuang.sesame.model.base;

import org.json.JSONObject;

import java.net.URLDecoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.normal.base.BaseModel;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.StringUtil;

/**
 * GR1.9 游戏小程序 / 第三方跳转任务的精简移植。
 *
 * <p>只在「任务已进黑名单」的分支调用：不改变原有任务完成逻辑，黑名单任务如果
 * 带跳转链接，才尝试用游戏中心/淘宝 life 接口补做。每个任务每天默认可执行 1 次。
 */
public final class GameTaskCompleter {

    private static final String TAG = "GameTask";
    private static final String CH_INFO = "chInfo_ch_appcenter__chsub_9patch";
    private static final String DEFAULT_SCENE = "ANTFOREST";
    private static final String TAOBAO_REFERER = "https://market.m.taobao.com";
    private static final String TB_TTID = "10001@alipay_android_10.5.0";
    private static final Map<String, Integer> COUNT = new LinkedHashMap<>();
    private static String countDay = "";

    private GameTaskCompleter() {
    }

    /** 黑名单分支调用；返回 true 表示本任务已接管（无论执行成功与否）。 */
    public static boolean handle(String listTitle, String title, String desc, String url) {
        String name = title + (StringUtil.isEmpty(desc) ? "" : "[" + desc + "]");
        if (StringUtil.isEmpty(url) && knownAppId(title).isEmpty()) {
            return false;
        }
        try {
            if (BaseModel.isMiniGameTaskDisallowed(title, desc, listTitle)) {
                Log.i("游戏任务⏭️跳过[" + name + "]#已加入不执行黑名单");
                return true;
            }
            boolean third = isThirdParty(url);
            String appId = urlParam(url, "appId");
            if (appId.isEmpty()) {
                appId = knownAppId(title);
            }
            boolean game = !third && !appId.isEmpty() && !url.contains("VISIT_FLOAT_BALL");
            if (!third && !game) {
                return false;
            }
            if (!hasQuota(listTitle, name)) {
                return true;
            }
            boolean done = third ? completeThirdParty(name, url) : completeGame(name, appId, url);
            if (done) {
                recordQuota(listTitle, name);
            }
            return true;
        } catch (Throwable t) {
            Log.i(TAG, "handle err[" + name + "]: " + t.getMessage());
            return true;
        }
    }

    /** 云端任务可能没有 targetUrl；这两个游戏用真机抓到的 appId 兜底。 */
    private static String knownAppId(String title) {
        if (title == null) {
            return "";
        }
        if (title.contains("梦幻消除战")) {
            return "2021005155672857";
        }
        if (title.contains("龙迹之城")) {
            return "2060170000380982";
        }
        return "";
    }

    private static boolean completeGame(String name, String appId, String url) {
        try {
            String chInfo = first(urlParam(url, "chInfo"), CH_INFO);
            String scene = first(urlParam(url, "scene"), DEFAULT_SCENE);
            JSONObject query = new JSONObject();
            query.put("appId", appId);
            query.put("chInfo", chInfo);
            query.put("reqType", "START_APP_FIRST_REQ");
            query.put("scene", scene);
            query.put("closeAd", false);
            String component = request("com.alipay.gamecenteruprod.biz.rpc.queryGameComponent", "[" + query + "]");

            JSONObject enter = new JSONObject();
            enter.put("actionCode", "enterGame");
            enter.put("gameId", appId);
            enter.put("paladinxVersion", "10.5.0");
            enter.put("source", "gameFramework");
            String enterResp = request("com.alipay.gamecenteruprod.biz.rpc.v3.submitUserAction", "[" + enter + "]");

            JSONObject attr = new JSONObject();
            attr.put("ALIVE_ENTER", "0");
            attr.put("CH_INFO", chInfo);
            attr.put("CPS_ID", "unknown");
            attr.put("PALADINX_VERSION", "10.5.0");
            attr.put("PLAY_SCENE", "NORMAL");
            attr.put("SCENE_ID", scene);
            JSONObject event = new JSONObject();
            event.put("appId", appId);
            event.put("eventAttrMap", attr);
            event.put("eventId", "GAME_FIRST_FRAME");
            event.put("idempotentNo", "platform_" + System.currentTimeMillis() + "_" + (int) (Math.random() * 100000) + "_0");
            event.put("source", "paladinx_auto");
            String eventResp = request("com.alipay.gameevent.biz.rpc.submitEvent", "[" + event + "]");
            // GR2 静态游戏表 + 厂商行为上报：表里有的游戏才按厂商协议上报进度
            boolean vendorSupported = io.github.daqinshihuang.sesame.model.task.antGame
                    .MiniGameVendorReporter.supports(appId);
            boolean vendorOk = false;
            if (vendorSupported) {
                java.util.List<String> actions = io.github.daqinshihuang.sesame.model.task.antGame
                        .MiniGameVendorReporter.resolveActions(appId, name);
                for (String action : actions) {
                    vendorOk |= io.github.daqinshihuang.sesame.model.task.antGame
                            .MiniGameVendorReporter.report(appId, name, "", action, 1, "GameTask");
                }
            }
            String durationResp = request("com.alipay.gamecenteruprod.biz.rpc.v3.submitUserPlayDurationAction",
                    "[{\"gameAppId\":\"" + appId + "\",\"playTime\":60,\"source\":\"" + chInfo + "\",\"statisticTag\":\"\"}]");
            Log.farm("游戏任务▶️[" + name + "]#进入游戏中心 appId=" + appId
                    + " component=" + brief(component) + " event=" + brief(eventResp)
                    + " duration=" + brief(durationResp)
                    + " 厂商=" + (vendorSupported ? "已上报(" + vendorOk + ")" : "无适配"));
            return true;
        } catch (Throwable t) {
            Log.i(TAG, "completeGame err: " + t.getMessage());
            return false;
        }
    }

    private static boolean completeThirdParty(String name, String url) {
        try {
            String token = deep(url, "userToken");
            if (token.isEmpty()) token = deep(url, "third_token");
            if (token.isEmpty()) token = deep(url, "token");
            String scene = deep(url, "iepTaskSceneCode");
            if (scene.isEmpty()) scene = deep(url, "sceneCode");
            String taskType = deep(url, "iepTaskType");
            if (taskType.isEmpty()) taskType = deep(url, "taskType");
            if (token.isEmpty() || scene.isEmpty() || taskType.isEmpty()) {
                Log.i("跳转任务⏭️[" + name + "]#链接缺少 token/sceneCode/taskType");
                return false;
            }
            JSONObject biz = new JSONObject();
            biz.put("source", "taobao");
            biz.put("token", token);
            biz.put("taskType", taskType);
            biz.put("sceneCode", scene);
            JSONObject data = new JSONObject();
            data.put("bizType", "achievement.antFinishTask");
            data.put("bizParam", biz.toString());
            data.put("ttid", TB_TTID);
            String resp = request("mtop.aplatform.taobaolife.get", data.toString());
            Log.farm("跳转任务↗️[" + name + "]#" + brief(resp));
            return true;
        } catch (Throwable t) {
            Log.i(TAG, "completeThirdParty err: " + t.getMessage());
            return false;
        }
    }

    private static boolean hasQuota(String listTitle, String name) {
        int max = BaseModel.getMaxGameTaskSubmitPerDay().getValue();
        if (max <= 0) {
            Log.i("游戏任务⏭️[" + name + "]#每日执行次数为0，仅收集不执行");
            return false;
        }
        String key = listTitle + "|" + name;
        return count(key) < max;
    }

    private static void recordQuota(String listTitle, String name) {
        String key = listTitle + "|" + name;
        COUNT.put(key, count(key) + 1);
    }

    private static int count(String key) {
        String today = new SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(new Date());
        if (!today.equals(countDay)) {
            COUNT.clear();
            countDay = today;
        }
        Integer n = COUNT.get(key);
        return n == null ? 0 : n;
    }

    private static String request(String api, String data) {
        try {
            String s = ApplicationHook.requestString(api, data);
            return s == null ? "" : s;
        } catch (Throwable t) {
            return "";
        }
    }

    private static boolean isThirdParty(String url) {
        return url.contains("jumpAction=") || url.contains("wakeup-transit")
                || url.contains("market.m.taobao.com") || url.contains("external_task_param=")
                || !deep(url, "userToken").isEmpty() || !deep(url, "tToken").isEmpty();
    }

    private static String deep(String url, String key) {
        String v = urlParam(url, key);
        if (!v.isEmpty()) return v;
        String nested = urlParam(url, "targetUrl");
        if (nested.isEmpty()) nested = urlParam(url, "url");
        if (nested.isEmpty()) return "";
        String decoded;
        try {
            decoded = URLDecoder.decode(nested, "UTF-8");
        } catch (Throwable t) {
            decoded = nested;
        }
        return urlParam(decoded, key);
    }

    private static String urlParam(String url, String key) {
        if (url == null) return "";
        Matcher m = Pattern.compile("[?&]" + Pattern.quote(key) + "=([^&#]*)").matcher(url);
        if (!m.find()) return "";
        try {
            return URLDecoder.decode(m.group(1), "UTF-8");
        } catch (Throwable t) {
            return m.group(1);
        }
    }

    private static String first(String a, String b) {
        return a == null || a.isEmpty() ? b : a;
    }

    private static String brief(String s) {
        if (s == null) return "";
        return s.length() > 180 ? s.substring(0, 180) + "..." : s;
    }
}

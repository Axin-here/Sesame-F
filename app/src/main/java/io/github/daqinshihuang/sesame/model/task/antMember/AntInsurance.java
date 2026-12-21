/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.antMember;

import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.MessageUtil;
import io.github.daqinshihuang.sesame.util.Status;
import io.github.daqinshihuang.sesame.util.ThrottleRetry;
import java.util.Iterator;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

public class AntInsurance {
    private static final String TAG = "AntInsurance";

    public static void executeTask(Set<String> set) {
        if (set.contains("beanSignIn")) {
            beanSignIn();
        }
        if (set.contains("beanExchangeBubbleBoost")) {
            beanExchange("IT20230214000700069722");
        }
        if (set.contains("beanExchangeGoldenTicket")) {
            beanExchange("IT20240322000100086304");
        }
        if (set.contains("gainSumInsured")) {
            lotteryDraw();
            gainSumInsured();
        }
    }

    private static void gainSumInsured() {
        try {
            JSONObject jSONObject = new JSONObject(AntInsuranceRpcCall.queryMultiSceneWaitToGainList());
            if (MessageUtil.checkSuccess(TAG, jSONObject).booleanValue()) {
                JSONObject jSONObject2 = jSONObject.getJSONObject("data");
                Iterator<String> itKeys = jSONObject2.keys();
                while (itKeys.hasNext()) {
                    Object obj = jSONObject2.get(itKeys.next());
                    if (obj instanceof JSONArray) {
                        JSONArray jSONArray = (JSONArray) obj;
                        for (int i = 0; i < jSONArray.length(); i++) {
                            gainMyAndFamilySumInsured(jSONArray.getJSONObject(i));
                        }
                    } else if (obj instanceof JSONObject) {
                        JSONObject jSONObject3 = (JSONObject) obj;
                        if (jSONObject3.length() != 0) {
                            gainMyAndFamilySumInsured(jSONObject3);
                        }
                    }
                }
            }
        } catch (Throwable th) {
            String str = TAG;
            Log.i(str, "gainSumInsured err:");
            Log.printStackTrace(str, th);
        }
    }

    private static void gainMyAndFamilySumInsured(JSONObject jSONObject) {
        if (jSONObject == null || jSONObject.optInt("sendType", 2) != 1) {
            return;
        }
        try {
            jSONObject.put("entrance", "jkj_zhima_dairy66");
            JSONObject jSONObject2 = ThrottleRetry.call(TAG + " gainMyAndFamilySumInsured",
                    () -> AntInsuranceRpcCall.gainMyAndFamilySumInsured(jSONObject));
            if (jSONObject2 != null && MessageUtil.checkSuccess(TAG, jSONObject2).booleanValue()) {
                Log.other("蚂蚁保障🛡️领取保障金#获得[" + jSONObject2.getJSONObject("data").getJSONObject("gainSumInsuredDTO").optString("gainSumInsuredYuan") + "元保额]");
            }
        } catch (Throwable th) {
            String str = TAG;
            Log.i(str, "gainMyAndFamilySumInsured err:");
            Log.printStackTrace(str, th);
        }
    }

    private static void lotteryDraw() {
        if (Status.hasFlagToday("insurance::lotteryDraw").booleanValue()) {
            return;
        }
        try {
            JSONObject jSONObject = new JSONObject(AntInsuranceRpcCall.queryAvailableNum());
            String str = TAG;
            if (MessageUtil.checkSuccess(str, jSONObject).booleanValue()) {
                if (jSONObject.getJSONObject("result").getInt("num") == 3) {
                    JSONObject jSONObject2 = new JSONObject(AntInsuranceRpcCall.lotteryDraw());
                    if (!MessageUtil.checkSuccess(str, jSONObject2).booleanValue()) {
                        return;
                    }
                    JSONArray jSONArray = jSONObject2.getJSONArray("result");
                    for (int i = 0; i < jSONArray.length(); i++) {
                        Log.other("蚂蚁保障🛡️天天领取保障福利#获得[" + jSONArray.getJSONObject(i).getString("prizeName") + "]");
                    }
                }
                Status.flagToday("insurance::lotteryDraw");
            }
        } catch (Throwable th) {
            String str2 = TAG;
            Log.i(str2, "lotteryDraw err:");
            Log.printStackTrace(str2, th);
        }
    }

    private static void beanSignIn() {
        try {
            JSONObject jSONObject = new JSONObject(AntInsuranceRpcCall.beanQuerySignInProcess());
            String str = TAG;
            if (MessageUtil.checkSuccess(str, jSONObject).booleanValue() && jSONObject.getJSONObject("result").getBoolean("canPush")) {
                JSONObject jSONObject2 = new JSONObject(AntInsuranceRpcCall.beanSignInTrigger());
                if (MessageUtil.checkSuccess(str, jSONObject2).booleanValue()) {
                    Log.other("蚂蚁保障🛡️安心豆签到#获得[" + jSONObject2.getJSONObject("result").getJSONArray("prizeSendOrderDTOList").getJSONObject(0).getString("prizeName") + "]");
                }
            }
        } catch (Throwable th) {
            String str2 = TAG;
            Log.i(str2, "beanSignIn err:");
            Log.printStackTrace(str2, th);
        }
    }

    private static void beanExchange(String str) {
        try {
            JSONObject jSONObject = new JSONObject(AntInsuranceRpcCall.queryUserAccountInfo("INS_BLUE_BEAN"));
            String str2 = TAG;
            if (MessageUtil.checkSuccess(str2, jSONObject).booleanValue()) {
                JSONObject result = jSONObject.optJSONObject("result");
                /*
                 * 服务端并非所有账号都带 userCurrentPoint：缺字段是正常的业务差异，
                 * 以前直接 getInt 会抛 JSONException 并写一条异常栈，日志里看着像崩溃，这里静默跳过。
                 */
                if (result == null || !result.has("userCurrentPoint")) {
                    return;
                }
                int i = result.optInt("userCurrentPoint", 0);
                if (i <= 0) {
                    return;
                }
                JSONObject jSONObject2 = new JSONObject(AntInsuranceRpcCall.beanExchangeDetail(str));
                if (MessageUtil.checkSuccess(str2, jSONObject2).booleanValue()) {
                    /*
                     * result → rspContext → params → exchangeDetail → itemExchangeConsultDTO 逐层 opt：
                     * 服务端改结构或不下发某层都是正常业务差异，直取会抛 JSONException 写一整段栈，
                     * 缺任何一层就静默跳过，日志里只留真正需要排查的异常。
                     */
                    JSONObject result2 = jSONObject2.optJSONObject("result");
                    JSONObject rspContext = result2 == null ? null : result2.optJSONObject("rspContext");
                    JSONObject params = rspContext == null ? null : rspContext.optJSONObject("params");
                    JSONObject exchangeDetail = params == null ? null : params.optJSONObject("exchangeDetail");
                    JSONObject consult = exchangeDetail == null
                            ? null : exchangeDetail.optJSONObject("itemExchangeConsultDTO");
                    if (consult == null) {
                        return;
                    }
                    String itemName = exchangeDetail.optString("itemName", "");
                    int cost = consult.optInt("realConsumePointAmount", 0);
                    if (!consult.optBoolean("canExchange", false) || cost <= 0 || cost > i) {
                        return;
                    }
                    if (MessageUtil.checkSuccess(str2,
                            new JSONObject(AntInsuranceRpcCall.beanExchange(str, cost))).booleanValue()) {
                        Log.other("蚂蚁保障🛡️安心豆兑换[" + itemName + "]#消耗[" + cost + "安心豆]");
                    }
                }
            }
        } catch (Throwable th) {
            String str3 = TAG;
            Log.i(str3, "beanExchange err:");
            Log.printStackTrace(str3, th);
        }
    }
}

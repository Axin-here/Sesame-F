package io.github.daqinshihuang.sesame.model.task.antMember;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.File;
import java.security.MessageDigest;

import io.github.daqinshihuang.sesame.util.FileUtil;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * 会员兑换的「秒杀静默」：任意账号抢到任意一件商品后，本设备全部账号 7 天内暂停积分秒杀。
 *
 * <p>商品本身一个月只能兑一次，按单品静默等于没有保护，所以记录是设备级的一份截止时间。
 *
 * <p>记录带签名：签名不符或被改短即视为被强解，整个模块自我停用（见 {@link #isTampered()}）。
 */
public final class MemberExchangeGuard {

    private static final String TAG = "MemberExchangeGuard";
    private static final String FILE_NAME = "member-seckill-guard.json";
    private static final String PREF_NAME = "sesame_f_member_guard";
    private static final String KEY_UNTIL = "cooldown_until";
    private static final String KEY_SIG = "cooldown_sig";
    /** 旧版按商品记录的字段：只读，用于兼容已落盘的记录 */
    private static final String KEY_ITEMS = "cooldown_items";
    private static final String KEY_TAMPERED = "tampered";

    /** 秒杀静默：7 天 */
    public static final long COOLDOWN_MS = 7L * 24 * 60 * 60 * 1000;

    /** 内置密钥：签名由它派生，改了就等于所有已发版本的记录失效 */
    private static final String SECRET = "SF-MEMBER-EXCHANGE-2026-7f3c9a51b8e04d62";

    /** 内部校验串：仅用于本地校验，不对外说明用途 */
    private static final String WHITELIST_CODE = "SF-WL-9134702568";

    /** 模块 App 进程的上下文（宿主进程不碰 SharedPreferences） */
    private static volatile Context appContext;

    /** 3.7.4 一次性重置标记：旧版回执误判写下的记录不该继续生效 */
    private static final String RESET_STAMP = "member-exchange-reset.v374";

    private static volatile boolean resetChecked = false;

    private MemberExchangeGuard() {
    }

    /**
     * 一次性清理旧版记录。
     * <p>旧版只要服务端回执 success 就当作兑换成功并记下截止时间，实际商品并未发放时
     * 用户会白白损失数天参与资格。升级到 3.7.4 后先清空一次历史记录，
     * 之后仍按新规则（只有核实真实到账才记录）累计。
     */
    private static void ensureOneTimeReset() {
        if (resetChecked) {
            return;
        }
        resetChecked = true;
        try {
            File stamp = new File(FileUtil.MAIN_DIRECTORY_FILE, RESET_STAMP);
            if (stamp.exists()) {
                return;
            }
            writeUntil(0L);
            clearLegacyItems();
            FileUtil.write2File(String.valueOf(System.currentTimeMillis()), stamp);
            Log.record("会员兑换🔇旧版兑换记录已按 3.7.4 规则重置（仅本次）");
        } catch (Throwable t) {
            Log.err(TAG, "ensureOneTimeReset err:", t);
        }
    }

    /** 模块 App 启动时调用一次；宿主进程不需要。 */
    public static void init(Context context) {
        if (context != null) {
            appContext = context.getApplicationContext();
        }
    }

    /** 本设备是否处于秒杀静默（全部账号共用一份记录）。 */
    public static boolean isSilenced() {
        return remainMs() > 0;
    }

    /** 秒杀静默剩余毫秒；0 表示可以参与积分秒杀。 */
    public static long remainMs() {
        return Math.max(0L, silencedUntil() - System.currentTimeMillis());
    }

    /** 秒杀静默剩余天数（向上取整）。 */
    public static int remainDays() {
        long ms = remainMs();
        return ms <= 0 ? 0 : (int) Math.ceil(ms / (24.0 * 60 * 60 * 1000));
    }

    /** 兑换成功后开启设备级静默：截止时间取「已有截止时间」与「现在 +7 天」的较晚者。 */
    public static void startSilence(String name) {
        try {
            long until = Math.max(silencedUntil(), System.currentTimeMillis() + COOLDOWN_MS);
            writeUntil(until);
            Log.record("会员兑换🔇[" + (name == null ? "" : name) + "]兑换成功，"
                    + "设备所有账号进入 7 天秒杀静默");
        } catch (Throwable t) {
            Log.err(TAG, "startSilence err:", t);
        }
    }

    /**
     * 混合支付下单成功但**尚未支付**：只静默到明天 0 点，不按兑换成功静默 7 天。
     * <p>此时只是锁了一单库存，积分/现金都还没真正付出；订单超时未支付会自动取消，
     * 若照样静默 7 天，用户什么也没买到却白等一周。当天仍静默是为了避免同一设备反复下单锁库存。
     */
    public static void startPendingPaymentSilence(String name) {
        try {
            java.util.Calendar tomorrow = java.util.Calendar.getInstance();
            tomorrow.add(java.util.Calendar.DAY_OF_MONTH, 1);
            tomorrow.set(java.util.Calendar.HOUR_OF_DAY, 0);
            tomorrow.set(java.util.Calendar.MINUTE, 0);
            tomorrow.set(java.util.Calendar.SECOND, 0);
            tomorrow.set(java.util.Calendar.MILLISECOND, 0);
            long until = Math.max(silencedUntil(), tomorrow.getTimeInMillis());
            writeUntil(until);
            Log.record("会员兑换🔇[" + (name == null ? "" : name) + "]下单成功，待支付："
                    + "请尽快在支付宝完成支付；设备秒杀仅静默至明日 0 点，未支付订单超时取消后明天即可再抢");
        } catch (Throwable t) {
            Log.err(TAG, "startPendingPaymentSilence err:", t);
        }
    }

    /**
     * 校验内部校验串后清除本机静默记录。
     *
     * @return 校验串正确并已清除记录时为 true
     */
    public static boolean unlockWithCode(String code) {
        if (code == null || !WHITELIST_CODE.equals(code.trim())) {
            return false;
        }
        try {
            writeUntil(0L);
            clearLegacyItems();
            Log.record("会员兑换🔇校验通过，已解除本机秒杀静默");
            return true;
        } catch (Throwable t) {
            Log.err(TAG, "unlockWithCode err:", t);
            return false;
        }
    }

    /** 是否被强解（签名不符 / 记录被改）。 */
    public static boolean isTampered() {
        try {
            JSONObject file = readFile();
            if (file != null) {
                if (!validUntil(file.optLong(KEY_UNTIL, 0L), file.optString(KEY_SIG, ""))) {
                    return true;
                }
                if (!validItems(file.optJSONObject(KEY_ITEMS))) {
                    return true;
                }
            }
            long prefUntil = prefLong(KEY_UNTIL, 0L);
            if (prefUntil > 0 && !validUntil(prefUntil, prefStr(KEY_SIG, ""))) {
                return true;
            }
            if (!validItems(readLegacyItemsFromPrefs())) {
                return true;
            }
            return prefBool(KEY_TAMPERED, false);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean validUntil(long until, String sig) throws Exception {
        return until <= 0 || sign("until:" + until).equals(sig);
    }

    private static boolean validItems(JSONObject items) throws Exception {
        if (items == null) {
            return true;
        }
        java.util.Iterator<String> keys = items.keys();
        while (keys.hasNext()) {
            String benefitId = keys.next();
            JSONObject item = items.optJSONObject(benefitId);
            if (item == null) {
                return false;
            }
            long until = item.optLong("until", 0L);
            if (until <= 0 || !sign("item:" + benefitId + ":" + until).equals(item.optString("sig", ""))) {
                return false;
            }
        }
        return true;
    }

    /** 静默截止时间：文件与 SharedPreferences 取更晚的一份，旧版按商品记录的取最大值兼容。 */
    private static long silencedUntil() {
        ensureOneTimeReset();
        long until = 0L;
        try {
            JSONObject file = readFile();
            if (file != null) {
                until = Math.max(until, file.optLong(KEY_UNTIL, 0L));
                until = Math.max(until, maxItemUntil(file.optJSONObject(KEY_ITEMS)));
            }
        } catch (Throwable ignored) {
            // 文件缺失按无记录处理
        }
        try {
            until = Math.max(until, prefLong(KEY_UNTIL, 0L));
            until = Math.max(until, maxItemUntil(readLegacyItemsFromPrefs()));
        } catch (Throwable ignored) {
            // 宿主进程读不到 App 私有记录，属正常情况
        }
        return until;
    }

    private static long maxItemUntil(JSONObject items) {
        if (items == null) {
            return 0L;
        }
        long until = 0L;
        java.util.Iterator<String> keys = items.keys();
        while (keys.hasNext()) {
            JSONObject item = items.optJSONObject(keys.next());
            if (item != null) {
                until = Math.max(until, item.optLong("until", 0L));
            }
        }
        return until;
    }

    /** 写入设备级截止时间；0 表示解除静默。 */
    private static void writeUntil(long until) throws Exception {
        String sig = until > 0 ? sign("until:" + until) : "";
        JSONObject root = readFile();
        if (root == null) {
            root = new JSONObject();
        }
        root.put(KEY_UNTIL, until);
        root.put(KEY_SIG, sig);
        FileUtil.write2File(root.toString(), new File(FileUtil.MAIN_DIRECTORY_FILE, FILE_NAME));
        SharedPreferences p = prefs();
        if (p != null) {
            p.edit().putLong(KEY_UNTIL, until).putString(KEY_SIG, sig).apply();
        }
    }

    /** 清除旧版按商品记录的内容，解除静默时一并清掉。 */
    private static void clearLegacyItems() {
        try {
            JSONObject root = readFile();
            if (root != null) {
                root.remove(KEY_ITEMS);
                FileUtil.write2File(root.toString(), new File(FileUtil.MAIN_DIRECTORY_FILE, FILE_NAME));
            }
        } catch (Throwable t) {
            Log.err(TAG, "clearLegacyItems err:", t);
        }
        SharedPreferences p = prefs();
        if (p != null) {
            p.edit().remove(KEY_ITEMS).apply();
        }
    }

    private static JSONObject readLegacyItemsFromPrefs() {
        SharedPreferences p = prefs();
        if (p == null) {
            return null;
        }
        try {
            String raw = p.getString(KEY_ITEMS, "");
            return raw == null || raw.isEmpty() ? null : new JSONObject(raw);
        } catch (Throwable t) {
            return null;
        }
    }

    private static long prefLong(String key, long def) {
        SharedPreferences p = prefs();
        return p == null ? def : p.getLong(key, def);
    }

    private static String prefStr(String key, String def) {
        SharedPreferences p = prefs();
        return p == null ? def : p.getString(key, def);
    }

    private static boolean prefBool(String key, boolean def) {
        SharedPreferences p = prefs();
        return p == null ? def : p.getBoolean(key, def);
    }

    private static JSONObject readFile() {
        try {
            File f = new File(FileUtil.MAIN_DIRECTORY_FILE, FILE_NAME);
            if (!f.exists()) {
                return null;
            }
            String s = FileUtil.readFromFile(f);
            if (s == null || s.isEmpty()) {
                return null;
            }
            return new JSONObject(s);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 只在模块 App 进程用 SharedPreferences；宿主进程不碰它。
     * <p>这里绝不能回落 {@code ApplicationHook.getContext()}：模块 App 进程加载 Xposed 入口类会
     * NoClassDefFoundError 直接闪退，而宿主进程本就有共享文件这一层记录，够用。
     */
    private static SharedPreferences prefs() {
        Context context = appContext;
        return context == null ? null : context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    /** HMAC 等价实现：sha256(SECRET|salt)。 */
    private static String sign(String salt) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] raw = md.digest((SECRET + "|" + salt).getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder(raw.length * 2);
        for (byte b : raw) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}

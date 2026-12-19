package io.github.daqinshihuang.sesame.model.task.antMember;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.File;
import java.security.MessageDigest;

import io.github.daqinshihuang.sesame.util.FileUtil;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * 会员兑换的「成功静默期」闸门：本机任一次兑换成功后，整台设备 + 全部账号进入强制静默，
 * 期间会员兑换入口关闭、宿主侧也不再排秒杀，避免把整点兑换刷成羊毛流水。
 *
 * <p>状态落两处：共享目录文件（宿主与模块 App 都能读）与各自 SharedPreferences（Android 17
 * 宿主私有目录隔离时的兜底）。读取时取两者中更严格的一份。
 *
 * <p>防强解：文件带 HMAC 签名，签名不符或静默期被改短即视为被改，整个模块自我停用（见
 * {@link #isTampered()}）。不直接 crash 宿主进程——那会把支付宝一起带崩，自我停用同样达到
 * 「破了就谁都别用」的目的，且不伤用户数据。
 */
public final class MemberExchangeGuard {

    private static final String TAG = "MemberExchangeGuard";
    private static final String FILE_NAME = "member-seckill-guard.json";
    private static final String PREF_NAME = "sesame_f_member_guard";
    private static final String KEY_UNTIL = "cooldown_until";
    private static final String KEY_SIG = "cooldown_sig";
    private static final String KEY_WHITELIST = "whitelist_sig";
    private static final String KEY_TAMPERED = "tampered";

    /** 静默期：7 天 */
    public static final long COOLDOWN_MS = 7L * 24 * 60 * 60 * 1000;

    /** 内置密钥：签名与白名单口令都由它派生，改了就等于所有已发版本失效 */
    private static final String SECRET = "SF-MEMBER-EXCHANGE-2026-7f3c9a51b8e04d62";

    /** 白名单口令（只有仓库所有者知道；填对后本机不再受静默期限制） */
    private static final String WHITELIST_CODE = "SF-WL-9134702568";

    /** 模块 App 进程的上下文（宿主进程走 ApplicationHook.getContext()） */
    private static volatile Context appContext;

    private MemberExchangeGuard() {
    }

    /** 模块 App 启动时调用一次；宿主进程不需要。 */
    public static void init(Context context) {
        if (context != null) {
            appContext = context.getApplicationContext();
        }
    }

    /** 是否处于静默期（含被改检测）。 */
    public static boolean inCooldown() {
        return remainCooldownMs() > 0 || isTamperedQuiet();
    }

    /** 剩余静默时长；0 表示不在静默期。 */
    public static long remainCooldownMs() {
        return Math.max(0L, cooldownUntil() - System.currentTimeMillis());
    }

    /** 剩余天数（向上取整），用于界面展示。 */
    public static int remainDays() {
        long ms = remainCooldownMs();
        return ms <= 0 ? 0 : (int) Math.ceil(ms / (24.0 * 60 * 60 * 1000));
    }

    /** 白名单是否已激活。 */
    public static boolean isWhitelisted() {
        try {
            return sign("whitelist").equals(prefStr(KEY_WHITELIST, ""));
        } catch (Throwable t) {
            return false;
        }
    }

    /** 白名单激活：口令正确才写入带签名的标记。 */
    public static boolean activateWhitelist(String code) {
        if (code == null || !WHITELIST_CODE.equals(code.trim())) {
            return false;
        }
        SharedPreferences p = prefs();
        if (p == null) {
            return false;
        }
        try {
            p.edit().putString(KEY_WHITELIST, sign("whitelist")).apply();
            Log.record("会员兑换🛡白名单已激活，本次不受静默期限制");
            return true;
        } catch (Throwable t) {
            Log.err(TAG, "activateWhitelist err:", t);
            return false;
        }
    }

    /** 是否被强解（签名不符 / 记录被改）。 */
    public static boolean isTampered() {
        try {
            JSONObject jo = readFile();
            if (jo != null) {
                long until = jo.optLong("until", 0L);
                String sig = jo.optString("sig", "");
                if (until > 0 && !sign("until:" + until).equals(sig)) {
                    return true;
                }
            }
            long prefUntil = prefLong(KEY_UNTIL, 0L);
            if (prefUntil > 0 && !sign("until:" + prefUntil).equals(prefStr(KEY_SIG, ""))) {
                return true;
            }
            return prefBool(KEY_TAMPERED, false);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isTamperedQuiet() {
        boolean tampered = isTampered();
        if (tampered && !prefBool(KEY_TAMPERED, false)) {
            SharedPreferences p = prefs();
            if (p != null) {
                p.edit().putBoolean(KEY_TAMPERED, true).apply();
            }
            Log.error(TAG, "静默期记录校验失败，判定为被强解，模块自我停用");
        }
        return tampered;
    }

    /** 秒杀成功后立刻起算静默期（本机全部账号共享）。 */
    public static void startCooldown(String reason) {
        try {
            long until = Math.max(cooldownUntil(), System.currentTimeMillis() + COOLDOWN_MS);
            String sig = sign("until:" + until);
            SharedPreferences p = prefs();
            if (p != null) {
                p.edit().putLong(KEY_UNTIL, until).putString(KEY_SIG, sig).apply();
            }
            JSONObject jo = new JSONObject();
            jo.put("until", until);
            jo.put("sig", sig);
            jo.put("reason", reason == null ? "" : reason);
            FileUtil.write2File(jo.toString(), new File(FileUtil.MAIN_DIRECTORY_FILE, FILE_NAME));
            Log.record("会员兑换🛡进入静默期" + remainDays() + "天#" + reason);
        } catch (Throwable t) {
            Log.err(TAG, "startCooldown err:", t);
        }
    }

    private static long cooldownUntil() {
        long until = 0L;
        try {
            JSONObject jo = readFile();
            if (jo != null) {
                until = Math.max(until, jo.optLong("until", 0L));
            }
        } catch (Throwable ignored) {
            // 文件缺失按无记录处理
        }
        until = Math.max(until, prefLong(KEY_UNTIL, 0L));
        return until;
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

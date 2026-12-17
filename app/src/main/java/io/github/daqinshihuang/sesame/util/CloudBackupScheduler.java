package io.github.daqinshihuang.sesame.util;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;
import java.util.Locale;

import io.github.daqinshihuang.sesame.data.AppConfig;

/**
 * 每日云备份的定时排期。
 * <p>用 {@link AlarmManager#setAndAllowWhileIdle} 而不是精确闹钟：云备份差几分钟无所谓，
 * 也就不需要 SCHEDULE_EXACT_ALARM 这类厂商敏感权限。
 * <p>闹钟在修改配置、App 启动、每次备份结束后都会重排；设备重启由接收器补排。
 */
public final class CloudBackupScheduler {

    private static final int REQUEST_CODE = 0x5E5A;
    /** 共享目录里的云备份令牌：宿主触发备份时带上它，App 侧据此挡掉第三方伪造的广播 */
    public static final String SHARED_TOKEN_FILE_NAME = "cloud_backup_token";

    private CloudBackupScheduler() {
    }

    /** 按当前配置取消并重排下一次每日备份；未启用或时间非法时不排期 */
    public static void reschedule(Context context) {
        if (context == null) {
            return;
        }
        try {
            // 顺带保证共享令牌存在：宿主侧只会读取，不生成
            ensureSharedToken();
            AppConfig config = AppConfig.load();
            AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (manager == null) {
                return;
            }
            PendingIntent pending = pendingIntent(context);
            manager.cancel(pending);
            if (!Boolean.TRUE.equals(config.getCloudBackupEnabled())) {
                return;
            }
            String url = config.getCloudBackupUrl();
            if (url == null || url.trim().isEmpty()) {
                // 地址没填完时不排期：否则每天都会跑一次注定失败的备份
                return;
            }
            Long at = nextTriggerAt(config.getCloudBackupDailyTime());
            if (at == null) {
                Log.i("CloudBackup", "每日备份时间格式不正确，暂不排期：" + config.getCloudBackupDailyTime());
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending);
            } else {
                manager.set(AlarmManager.RTC_WAKEUP, at, pending);
            }
            Log.i("CloudBackup", "下次云备份：" + new java.text.SimpleDateFormat("MM-dd HH:mm", Locale.ROOT)
                    .format(new java.util.Date(at)));
        } catch (Throwable t) {
            Log.printStackTrace("CloudBackup#排期失败", t);
        }
    }

    /**
     * 计算下一次触发时间：今天的时间点若已过（或就在一分钟内）则顺延到明天。
     *
     * @param hhmm 24 小时制 "HH:mm"
     * @return 触发时间戳；格式非法返回 null
     */
    static Long nextTriggerAt(String hhmm) {
        if (hhmm == null) {
            return null;
        }
        String value = hhmm.trim();
        int colon = value.indexOf(':');
        if (colon <= 0 || colon >= value.length() - 1) {
            return null;
        }
        int hour;
        int minute;
        try {
            hour = Integer.parseInt(value.substring(0, colon).trim());
            minute = Integer.parseInt(value.substring(colon + 1).trim());
        } catch (NumberFormatException e) {
            return null;
        }
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
            return null;
        }
        Calendar next = Calendar.getInstance();
        next.set(Calendar.HOUR_OF_DAY, hour);
        next.set(Calendar.MINUTE, minute);
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);
        if (next.getTimeInMillis() <= System.currentTimeMillis() + 60_000L) {
            next.add(Calendar.DAY_OF_MONTH, 1);
        }
        return next.getTimeInMillis();
    }

    private static PendingIntent pendingIntent(Context context) {
        Intent intent = new Intent(context, io.github.daqinshihuang.sesame.ui.CloudBackupReceiver.class);
        intent.setAction(CloudBackupManager.ACTION_DAILY);
        // 闹钟由本 App 自己发出，带上本地随机令牌，接收端据此挡掉第三方伪造的定时广播
        intent.putExtra(CloudBackupManager.EXTRA_TOKEN, localToken(context));
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags);
    }

    /** 本地随机令牌（只存在 App 私有 SharedPreferences 里），用于校验自家闹钟广播 */
    public static String localToken(Context context) {
        String prefsName = "sesame_f_cloud_backup";
        String key = "local_token";
        android.content.SharedPreferences prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE);
        String token = prefs.getString(key, null);
        if (token != null && !token.isEmpty()) {
            return token;
        }
        token = randomHex(16);
        prefs.edit().putString(key, token).apply();
        return token;
    }

    /**
     * 共享目录里的云备份令牌（宿主与模块 App 都可读写）。
     * <p>宿主在任务结束时用这份令牌发触发广播；App 侧没有时才生成。
     */
    public static String ensureSharedToken() {
        String existing = readSharedToken();
        if (existing != null && !existing.isEmpty()) {
            return existing;
        }
        String token = randomHex(16);
        try {
            FileUtil.write2File(token, sharedTokenFile());
            return token;
        } catch (Throwable t) {
            Log.printStackTrace("CloudBackup#写令牌失败", t);
            return null;
        }
    }

    /** 读取共享目录里的云备份令牌；不存在或读失败返回 null */
    public static String readSharedToken() {
        try {
            java.io.File file = sharedTokenFile();
            if (file == null || !file.exists()) {
                return null;
            }
            String token = FileUtil.readFromFile(file);
            if (token == null) {
                return null;
            }
            token = token.trim();
            return token.isEmpty() ? null : token;
        } catch (Throwable t) {
            return null;
        }
    }

    private static java.io.File sharedTokenFile() {
        return new java.io.File(FileUtil.MAIN_DIRECTORY_FILE, SHARED_TOKEN_FILE_NAME);
    }

    private static String randomHex(int bytes) {
        byte[] raw = new byte[bytes];
        new java.security.SecureRandom().nextBytes(raw);
        StringBuilder builder = new StringBuilder(raw.length * 2);
        for (byte b : raw) {
            builder.append(String.format(Locale.ROOT, "%02x", b));
        }
        return builder.toString();
    }
}

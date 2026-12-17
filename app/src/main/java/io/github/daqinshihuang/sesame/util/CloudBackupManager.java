package io.github.daqinshihuang.sesame.util;

import android.content.Context;
import android.os.Environment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.daqinshihuang.sesame.data.AppConfig;

/**
 * 云备份：把任务配置、能量统计与每日统计快照打成一个 zip，上传到用户自己的 WebDAV。
 * <p>备份由模块 App 进程执行（它有 INTERNET 权限），宿主进程只在任务跑完后发一条触发广播，
 * 所以上传失败不会影响任务本身。
 */
public final class CloudBackupManager {

    private static final String TAG = "CloudBackup";

    /** 宿主 → App：任务执行完成，请补一次自动备份 */
    public static final String ACTION_REQUEST = "io.github.daqinshihuang.sesame.cloudbackup.request";
    /** App 自身的每日定时闹钟 */
    public static final String ACTION_DAILY = "io.github.daqinshihuang.sesame.cloudbackup.daily";
    /** 宿主触发时必须带上共享令牌，App 侧用它挡掉第三方伪造的广播 */
    public static final String EXTRA_TOKEN = "token";
    public static final String EXTRA_REASON = "reason";

    /** 文件名前缀；自动备份每天覆盖同一个文件，手动备份另存为带时分秒的文件 */
    private static final String FILE_PREFIX = "sesame-backup-";
    private static final String FILE_SUFFIX = ".zip";
    /** 远端最多保留的备份份数，超出后按文件名倒序删除最旧的 */
    private static final int KEEP_MAX = 30;
    /** 自动备份的最小间隔：避免同一天多轮任务反复上传同一份数据 */
    private static final long AUTO_MIN_INTERVAL_MS = 30 * 60_000L;
    /** 单个文件超过该大小就不进包（配置都是小 JSON，异常大文件多半是别的东西） */
    private static final long MAX_SINGLE_FILE = 4 * 1024 * 1024L;
    /** 账号目录名白名单，与 FileUtil 保持一致 */
    private static final Pattern USER_ID_PATTERN = Pattern.compile("[0-9A-Za-z_-]+");

    private static final Object LOCK = new Object();
    private static volatile long lastAttemptAt = 0L;
    private static volatile boolean running = false;

    private CloudBackupManager() {
    }

    /** 一次备份的结果；skipped 表示被开关/间隔挡掉，不代表失败 */
    public static final class Result {
        public final boolean success;
        public final boolean skipped;
        public final String message;

        Result(boolean success, boolean skipped, String message) {
            this.success = success;
            this.skipped = skipped;
            this.message = message;
        }
    }

    /** 手动备份：不受「自动备份最小间隔」限制，文件名带时分秒，不会覆盖已有备份 */
    public static Result backupNow(Context context) {
        return run(context, true, "手动");
    }

    /** 自动备份（每日定时 / 任务结束触发）：同一天覆盖同一个文件，且有最小间隔 */
    public static Result backupAuto(Context context, String reason) {
        return run(context, false, reason);
    }

    private static Result run(Context context, boolean manual, String reason) {
        if (context == null) {
            return new Result(false, false, "上下文为空");
        }
        synchronized (LOCK) {
            if (running) {
                return new Result(false, true, "已有备份任务正在进行");
            }
            running = true;
        }
        File zip = null;
        try {
            AppConfig.load();
            AppConfig config = AppConfig.INSTANCE;
            String url = trim(config.getCloudBackupUrl());
            if (!manual) {
                if (!Boolean.TRUE.equals(config.getCloudBackupEnabled())) {
                    return new Result(true, true, "云备份未启用");
                }
                if (url.isEmpty()) {
                    return new Result(true, true, "未配置 WebDAV 地址");
                }
                long now = System.currentTimeMillis();
                long last = Math.max(lastAttemptAt, config.getCloudBackupLastAt() == null ? 0L : config.getCloudBackupLastAt());
                if (last > 0 && now - last < AUTO_MIN_INTERVAL_MS) {
                    return new Result(true, true, "距上次备份不足 30 分钟，本次跳过");
                }
                lastAttemptAt = now;
            }
            if (url.isEmpty()) {
                return fail(config, "请先填写 WebDAV 地址");
            }
            if (trim(config.getCloudBackupUsername()).isEmpty()) {
                return fail(config, "请先填写 WebDAV 用户名");
            }

            String remoteDir = trim(config.getCloudBackupRemoteDir());
            zip = buildZip(context, config);
            if (zip == null || zip.length() == 0) {
                return fail(config, "没有可备份的数据，请检查备份内容开关");
            }

            String name = buildFileName(manual);
            WebDavClient client = new WebDavClient(url,
                    config.getCloudBackupUsername(), config.getCloudBackupPassword());
            client.ensureDirectory(remoteDir);
            String remotePath = remoteDir.isEmpty() ? name : remoteDir + "/" + name;
            client.put(remotePath, readAll(zip));
            prune(client, remoteDir);

            String message = "备份成功 · " + formatSize(zip.length()) + " · " + reason;
            record(config, true, message);
            Log.i(TAG, message + " -> " + remotePath);
            return new Result(true, false, message);
        } catch (Throwable t) {
            String detail = t.getMessage();
            if (detail == null || detail.isEmpty()) {
                detail = t.getClass().getSimpleName();
            }
            String message = "备份失败：" + detail;
            Log.i(TAG, message);
            Log.printStackTrace(TAG, t);
            try {
                record(AppConfig.INSTANCE, false, message);
            } catch (Throwable ignored) {
                // 连结果都写不进去时只能放弃记录，不能把异常抛给调用方
            }
            return new Result(false, false, message);
        } finally {
            running = false;
            if (zip != null && zip.exists()) {
                // 缓存目录里的临时包用完即删
                zip.delete();
            }
        }
    }

    private static Result fail(AppConfig config, String message) {
        record(config, false, message);
        return new Result(false, false, message);
    }

    private static void record(AppConfig config, boolean success, String message) {
        config.setCloudBackupLastAt(System.currentTimeMillis());
        config.setCloudBackupLastSuccess(success);
        config.setCloudBackupLastMessage(message);
        AppConfig.save();
    }

    private static String buildFileName(boolean manual) {
        Date now = new Date();
        if (manual) {
            String stamp = new SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.ROOT).format(now);
            return FILE_PREFIX + stamp + FILE_SUFFIX;
        }
        String day = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(now);
        return FILE_PREFIX + day + FILE_SUFFIX;
    }

    /**
     * 打包备份内容。目录结构：
     * <pre>
     * config/            任务配置（appConfig 已剔除 WebDAV 凭据）
     * statistics/        能量统计
     * history/老日期       当日统计快照，多天的压缩包叠起来就是趋势
     * </pre>
     *
     * @return 临时 zip；没有任何文件可打包时返回 null
     */
    private static File buildZip(Context context, AppConfig config) throws IOException {
        File out = new File(context.getCacheDir(), "cloud-backup.zip");
        if (out.exists() && !out.delete()) {
            Log.debug(TAG + " 旧缓存包删除失败");
        }
        int count = 0;
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
        List<File> accounts = listAccountDirs();
        try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out)))) {
            if (Boolean.TRUE.equals(config.getCloudBackupTaskConfig())) {
                byte[] appConfig = sanitizedAppConfig();
                if (appConfig != null && appConfig.length > 0) {
                    writeEntry(zos, "config/appConfig.json", appConfig);
                    count++;
                }
                count += addFile(zos, new File(FileUtil.MAIN_DIRECTORY_FILE, "accountIndex.json"), "config/accountIndex.json");
                count += addFile(zos, new File(FileUtil.MAIN_DIRECTORY_FILE, "config_common.json"), "config/config_common.json");
                for (File dir : accounts) {
                    count += addFile(zos, new File(dir, "config_v2.json"),
                            "config/" + dir.getName() + "/config_v2.json");
                }
            }
            if (Boolean.TRUE.equals(config.getCloudBackupStatistics())) {
                for (File dir : accounts) {
                    count += addFile(zos, new File(dir, "statistics.json"),
                            "statistics/" + dir.getName() + "/statistics.json");
                }
                count += addFile(zos, dingTalkStatisticsFile(), "statistics/dingtalk/statistics.json");
            }
            if (Boolean.TRUE.equals(config.getCloudBackupTrend())) {
                for (File dir : accounts) {
                    count += addFile(zos, new File(dir, "statistics.json"),
                            "history/" + dir.getName() + "/" + today + ".json");
                }
            }
        }
        if (count == 0) {
            out.delete();
            return null;
        }
        return out;
    }

    /** appConfig 里带着 WebDAV 账号密码，打进包等于把凭据又传了一份，这里整组剔除 */
    private static byte[] sanitizedAppConfig() {
        try {
            File file = new File(FileUtil.MAIN_DIRECTORY_FILE, "appConfig.json");
            if (!file.exists()) {
                return null;
            }
            JsonNode root = JsonUtil.copyMapper().readTree(FileUtil.readFromFile(file));
            if (root instanceof ObjectNode) {
                ObjectNode object = (ObjectNode) root;
                Iterator<String> names = object.fieldNames();
                List<String> remove = new ArrayList<>();
                while (names.hasNext()) {
                    String name = names.next();
                    if (name.startsWith("cloudBackup")) {
                        remove.add(name);
                    }
                }
                object.remove(remove);
            }
            return JsonUtil.copyMapper().writerWithDefaultPrettyPrinter().writeValueAsBytes(root);
        } catch (Throwable t) {
            Log.debug(TAG + " appConfig 脱敏失败，跳过该文件: " + t);
            return null;
        }
    }

    private static List<File> listAccountDirs() {
        List<File> accounts = new ArrayList<>();
        File[] dirs = FileUtil.CONFIG_DIRECTORY_FILE.listFiles();
        if (dirs == null) {
            return accounts;
        }
        Arrays.sort(dirs, (a, b) -> a.getName().compareTo(b.getName()));
        for (File dir : dirs) {
            if (dir.isDirectory() && USER_ID_PATTERN.matcher(dir.getName()).matches()) {
                accounts.add(dir);
            }
        }
        return accounts;
    }

    /** 钉钉侧的统计文件与支付宝侧结构一致，单独放在 statistics/dingtalk 下 */
    private static File dingTalkStatisticsFile() {
        File base = new File(Environment.getExternalStorageDirectory(),
                "Android/media/com.alibaba.android.rimet/sesame");
        return new File(base, "statistics.json");
    }

    private static int addFile(ZipOutputStream zos, File file, String entryName) {
        if (file == null || !file.isFile() || !file.exists()) {
            return 0;
        }
        long length = file.length();
        if (length <= 0 || length > MAX_SINGLE_FILE) {
            return 0;
        }
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            zos.putNextEntry(new ZipEntry(entryName));
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) {
                zos.write(buffer, 0, read);
            }
            zos.closeEntry();
            return 1;
        } catch (Throwable t) {
            Log.debug(TAG + " 打包失败 " + file.getName() + ": " + t);
            return 0;
        }
    }

    private static void writeEntry(ZipOutputStream zos, String entryName, byte[] data) throws IOException {
        zos.putNextEntry(new ZipEntry(entryName));
        zos.write(data);
        zos.closeEntry();
    }

    /** 远端清理：只动自己的备份文件，失败不影响本次备份结果 */
    private static void prune(WebDavClient client, String remoteDir) {
        try {
            List<String> names = client.listFiles(remoteDir);
            List<String> archives = new ArrayList<>();
            for (String name : names) {
                if (name.startsWith(FILE_PREFIX) && name.endsWith(FILE_SUFFIX)) {
                    archives.add(name);
                }
            }
            List<String> newest = WebDavClient.newestFirst(archives);
            for (int i = KEEP_MAX; i < newest.size(); i++) {
                String path = remoteDir.isEmpty() ? newest.get(i) : remoteDir + "/" + newest.get(i);
                try {
                    client.delete(path);
                } catch (Throwable t) {
                    Log.debug(TAG + " 清理旧备份失败 " + newest.get(i) + ": " + t);
                }
            }
        } catch (Throwable t) {
            Log.debug(TAG + " 清理旧备份失败: " + t);
        }
    }

    private static byte[] readAll(File file) throws IOException {
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            byte[] data = new byte[(int) file.length()];
            int offset = 0;
            while (offset < data.length) {
                int read = in.read(data, offset, data.length - offset);
                if (read < 0) {
                    break;
                }
                offset += read;
            }
            return data;
        }
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        }
        return String.format(Locale.ROOT, "%.1f MB", bytes / 1024.0 / 1024.0);
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}

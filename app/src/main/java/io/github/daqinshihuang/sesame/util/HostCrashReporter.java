package io.github.daqinshihuang.sesame.util;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 宿主未捕获异常捕获：支付宝反复重启时，模块自己的日志里看不到任何崩溃堆栈，
 * 因为 Java 崩溃默认只进系统 logcat，而多数用户没有电脑、抓不了 adb。
 *
 * <p>这里包装宿主默认的 UncaughtExceptionHandler：崩溃时先把完整堆栈（含 Caused by）
 * 追加到模块日志目录的 crash.日期.log，然后**原样交还给之前的处理器**。
 * 不吞异常、不尝试恢复、不改变宿主崩溃行为，只是多留一份证据。
 */
public final class HostCrashReporter {

    private static final AtomicBoolean installed = new AtomicBoolean();

    private HostCrashReporter() {
    }

    public static void install() {
        if (!installed.compareAndSet(false, true)) {
            return;
        }
        try {
            final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
                try {
                    write(thread, throwable);
                } catch (Throwable ignored) {
                }
                // 交还原处理器（系统/框架的崩溃上报与杀进程逻辑都在里面）
                if (previous != null) {
                    previous.uncaughtException(thread, throwable);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void write(Thread thread, Throwable throwable) {
        File dir = FileUtil.LOG_DIRECTORY_FILE;
        if (dir == null) {
            return;
        }
        if (!dir.exists() && !dir.mkdirs()) {
            return;
        }
        String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.println(time + " CRASH pid=" + android.os.Process.myPid()
                + " 线程=" + (thread == null ? "?" : thread.getName()));
        if (throwable != null) {
            throwable.printStackTrace(pw);
        }
        pw.println("----------------------------------------");
        pw.flush();
        String text = sw.toString();
        // 崩溃路径上不走 Log 类：它受日志开关与初始化状态影响，可能把唯一的证据丢掉
        appendTo(new File(dir, "crash." + day + ".log"), text);
        // 同时并进「异常日志」当前分段：模块 App 的日志页能直接看、直接分享，不用翻文件管理器
        mirrorToErrorLog(dir, time, text);
    }

    /** 追加到最新的 error 分段；没有分段就只留 crash 文件，不自行创建（命名规则归 Log 管） */
    private static void mirrorToErrorLog(File dir, String time, String text) {
        try {
            File[] segments = dir.listFiles((d, name) -> name.startsWith("error.") && name.endsWith(".log"));
            if (segments == null || segments.length == 0) {
                return;
            }
            File latest = null;
            for (File segment : segments) {
                if (latest == null || segment.lastModified() > latest.lastModified()) {
                    latest = segment;
                }
            }
            if (latest == null) {
                return;
            }
            // 行首时间与查看器的解析格式一致：HH:mm:ss.SSS TAG: 内容
            String head = time.substring(11) + " ERROR: 宿主崩溃(未捕获异常)，堆栈如下";
            appendTo(latest, head + "\n" + text);
        } catch (Throwable ignored) {
        }
    }

    private static void appendTo(File file, String text) {
        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(file, true), StandardCharsets.UTF_8)) {
            writer.write(text);
        } catch (Throwable ignored) {
        }
    }
}

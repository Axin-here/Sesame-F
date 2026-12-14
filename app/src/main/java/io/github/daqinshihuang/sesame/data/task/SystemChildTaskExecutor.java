package io.github.daqinshihuang.sesame.data.task;

import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.ThreadUtil;

import java.util.Map;
import java.util.concurrent.*;

public class SystemChildTaskExecutor implements ChildTaskExecutor {

    private final Handler handler;

    private final Map<String, ThreadPoolExecutor> groupChildTaskExecutorMap = new ConcurrentHashMap<>();

    /** 每组 boost 并发的截止时间戳（ms），用于判断恢复任务是否仍有效 */
    private final Map<String, Long> boostDeadlineMap = new ConcurrentHashMap<>();
    /** 每组已调度的并发恢复 runnable，重复 boost 时先移除旧的 */
    private final Map<String, Runnable> boostResetRunnableMap = new ConcurrentHashMap<>();

    /** 每组常态允许同时运行的最大子任务线程数（原先上限是 Integer.MAX_VALUE，等于无限起线程） */
    private static final int MAX_CHILD_TASK_THREADS = 32;

    /** 抢点时段（蹲点集中触发）临时放开的组并发上限，窗口过后自动回落至 {@link #MAX_CHILD_TASK_THREADS} */
    public static final int BOOST_CHILD_TASK_THREADS = 64;

    public SystemChildTaskExecutor() {
        // mainHandler 仅在 Service onCreate hook 内赋值，构造期可能还没就绪；
        // Handler 只绑定 Looper，主 Looper 在 App 进程内必然存在，故兜底现建一个，
        // 避免把 null 固定进字段后延迟子任务被静默丢弃
        Handler initHandler = ApplicationHook.getMainHandler();
        handler = initHandler != null ? initHandler : new Handler(Looper.getMainLooper());
    }

    @Override
    public Boolean addChildTask(ModelTask.ChildModelTask childTask) {
        ThreadPoolExecutor threadPoolExecutor = getChildGroupHandler(childTask.getGroup());
        /*
         * 线程池可能刚被 clearAllChildTask 关掉（切号时）：此时 submit 会抛
         * RejectedExecutionException。addChildTask 是从模型线程调用的，
         * 抛出去会让整轮任务崩掉，这里拦下来按「提交失败」处理。
         */
        if (threadPoolExecutor.isShutdown()) {
            Log.record("子任务提交失败：线程池已关闭");
            return false;
        }
        long execTime = childTask.getExecTime();
        if (execTime > 0) {
            Runnable runnable = () -> {
                if (childTask.getIsCancel()) {
                    return;
                }
                //String modelTaskId = getName();
                Future<?> future = submitQuietly(threadPoolExecutor, () -> {
                    try {
                        long delay = childTask.getExecTime() - System.currentTimeMillis();
                        if (delay > 0) {
                            try {
                                Thread.sleep(delay);
                            } catch (Exception e) {
                                return;
                            }
                        }
                        childTask.run();
                    } catch (Exception e) {
                        Log.printStackTrace(e);
                    } finally {
                        childTask.getModelTask().removeChildTask(childTask);
                    }
                });
                // 取消动作要「叠加」而不是「覆盖」：
                // 延迟投递的 runnable 已经触发时，removeCallbacks 无效，
                // 只有取消线程池里的 future 才真正停得住。
                // 原写法第二次 setCancelTask 会把前一个覆盖掉，
                // 于是「已投递到线程池、正在 sleep 等 execTime」的子任务
                // 在切号后仍会醒来执行 —— 表现为上一个账号的定时任务跑到新账号上。
                if (future != null) {
                    childTask.appendCancelTask(() -> future.cancel(true));
                }
            };
            long delayMillis = execTime - System.currentTimeMillis();
            if (delayMillis > 3000) {
                handler.postDelayed(runnable, delayMillis - 2500);
                childTask.appendCancelTask(() -> handler.removeCallbacks(runnable));
            } else {
                childTask.appendCancelTask(() -> handler.removeCallbacks(runnable));
                handler.post(runnable);
            }
        } else {
            Future<?> future = submitQuietly(threadPoolExecutor, () -> {
                try {
                    childTask.run();
                } catch (Exception e) {
                    Log.printStackTrace(e);
                } finally {
                    childTask.getModelTask().removeChildTask(childTask);
                }
            });
            if (future != null) {
                childTask.appendCancelTask(() -> future.cancel(true));
            }
        }
        return true;
    }

    /** 提交子任务：线程池已关闭时返回 null 而不是抛异常，避免打断整轮任务 */
    private static Future<?> submitQuietly(ThreadPoolExecutor executor, Runnable task) {
        try {
            return executor.submit(task);
        } catch (RejectedExecutionException e) {
            Log.record("子任务提交被拒：线程池已关闭");
            return null;
        }
    }

    @Override
    public Boolean removeChildTask(ModelTask.ChildModelTask childTask) {
        childTask.cancel();
        return true;
    }

    @Override
    public Boolean clearGroupChildTask(String group) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            groupChildTaskExecutorMap.compute(group, (keyInner, valueInner) -> {
                if (valueInner != null) {
                    ThreadUtil.shutdownAndAwaitTermination(valueInner, 3, TimeUnit.SECONDS);
                }
                return null;
            });
        } else {
            synchronized (groupChildTaskExecutorMap) {
                ThreadPoolExecutor threadPoolExecutor = groupChildTaskExecutorMap.get(group);
                if (threadPoolExecutor != null) {
                    ThreadUtil.shutdownAndAwaitTermination(threadPoolExecutor, 3, TimeUnit.SECONDS);
                    groupChildTaskExecutorMap.remove(group);
                }
            }
        }
        return true;
    }

    @Override
    public Boolean clearAllChildTask() {
        for (ThreadPoolExecutor threadPoolExecutor : groupChildTaskExecutorMap.values()) {
            ThreadUtil.shutdownNow(threadPoolExecutor);
        }
        groupChildTaskExecutorMap.clear();
        return true;
    }

    @Override
    public Boolean isUsable() {
        // 线程池被 clearAllChildTask 关掉后 map 会清空，视为不可用，需要重建
        return !groupChildTaskExecutorMap.isEmpty();
    }

    private ThreadPoolExecutor getChildGroupHandler(String group) {
        ThreadPoolExecutor threadPoolExecutor = groupChildTaskExecutorMap.get(group);
        if (threadPoolExecutor != null) {
            return threadPoolExecutor;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            threadPoolExecutor = groupChildTaskExecutorMap.compute(group, (keyInner, valueInner) -> {
                if (valueInner == null) {
                    // 子任务有时效性，必须立即开始，所以保留 SynchronousQueue（不排队）；
                    // 但上限不能是 Integer.MAX_VALUE——那等于"每个子任务新建一条线程"。
                    // 改为有限上限后，超出部分由 CallerRunsPolicy 在提交线程内执行（背压，仍然立即执行不排队）。
                    valueInner = new ThreadPoolExecutor(1, MAX_CHILD_TASK_THREADS, 30L, TimeUnit.SECONDS, new SynchronousQueue<>(), new ThreadPoolExecutor.CallerRunsPolicy());
                }
                return valueInner;
            });
        } else {
            synchronized (groupChildTaskExecutorMap) {
                threadPoolExecutor = groupChildTaskExecutorMap.get(group);
                if (threadPoolExecutor == null) {
                    threadPoolExecutor = new ThreadPoolExecutor(1, MAX_CHILD_TASK_THREADS, 30L, TimeUnit.SECONDS, new SynchronousQueue<>(), new ThreadPoolExecutor.CallerRunsPolicy());
                    groupChildTaskExecutorMap.put(group, threadPoolExecutor);
                }
            }
        }
        return threadPoolExecutor;
    }

    /**
     * 临时放开指定组的子任务并发上限，{@code windowMs} 后自动恢复到 {@link #MAX_CHILD_TASK_THREADS}。
     * 重复调用只刷新窗口（以最晚截止时间为准），不会叠加线程数。用于蹲点抢点集中触发时，
     * 避免子任务池排队导致「发现成熟球 → 发出收取请求」的延迟被竞品抢先。
     */
    public void boostGroupConcurrency(String group, int boostThreads, long windowMs) {
        if (group == null || boostThreads <= MAX_CHILD_TASK_THREADS || windowMs <= 0) {
            return;
        }
        ThreadPoolExecutor executor = getChildGroupHandler(group);
        try {
            executor.setMaximumPoolSize(boostThreads);
        } catch (Exception ignored) {
            return;
        }
        long deadline = System.currentTimeMillis() + windowMs;
        boostDeadlineMap.merge(group, deadline, (a, b) -> a > b ? a : b);
        Runnable oldReset = boostResetRunnableMap.remove(group);
        if (oldReset != null) {
            handler.removeCallbacks(oldReset);
        }
        Runnable reset = new Runnable() {
            @Override
            public void run() {
                Long cur = boostDeadlineMap.get(group);
                long now = System.currentTimeMillis();
                if (cur != null && cur > now) {
                    // 窗口被后续 boost 刷新延长，重新调度到新截止时间
                    handler.postDelayed(this, cur - now);
                    return;
                }
                ThreadPoolExecutor ex = groupChildTaskExecutorMap.get(group);
                if (ex != null) {
                    try {
                        ex.setMaximumPoolSize(MAX_CHILD_TASK_THREADS);
                    } catch (Exception ignored) {
                    }
                }
                boostDeadlineMap.remove(group);
                boostResetRunnableMap.remove(group, this);
            }
        };
        boostResetRunnableMap.put(group, reset);
        handler.postDelayed(reset, windowMs);
    }

}

package io.github.daqinshihuang.sesame.util;

/**
 * 代际作废时从检查点（{@link TimeUtil#sleep}、RPC 桥入口）抛出，由 {@code ModelTask.mainRunnable} 收尾。
 * <p>用异常而非返回值：检查点散落在成百上千处调用点，无法逐一改造。
 */
public class TaskCancelledException extends RuntimeException {

    public TaskCancelledException() {
        this("任务代际已作废");
    }

    /** reason 会原样写进日志，用于区分「代际作废」与「服务端限停」。 */
    public TaskCancelledException(String reason) {
        super(reason == null || reason.isEmpty() ? "任务代际已作废" : reason);
    }
}

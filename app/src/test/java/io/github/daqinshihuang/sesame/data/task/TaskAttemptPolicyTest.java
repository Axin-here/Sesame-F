package io.github.daqinshihuang.sesame.data.task;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class TaskAttemptPolicyTest {

    @Test
    public void mapsServerStatusToProbeResult() {
        assertEquals(TaskAttemptPolicy.ProbeResult.FINISHED,
                TaskAttemptPolicy.ProbeResult.of("FINISHED"));
        assertEquals(TaskAttemptPolicy.ProbeResult.RECEIVED,
                TaskAttemptPolicy.ProbeResult.of("RECEIVED"));
        assertEquals(TaskAttemptPolicy.ProbeResult.TODO,
                TaskAttemptPolicy.ProbeResult.of("TODO"));
        assertEquals(TaskAttemptPolicy.ProbeResult.TODO,
                TaskAttemptPolicy.ProbeResult.of(null));
    }

    @Test
    public void completionAndReceiptUseDifferentRules() {
        assertTrue(TaskAttemptPolicy.isDone(TaskAttemptPolicy.ProbeResult.FINISHED));
        assertTrue(TaskAttemptPolicy.isDone(TaskAttemptPolicy.ProbeResult.RECEIVED));
        assertTrue(TaskAttemptPolicy.isDone(TaskAttemptPolicy.ProbeResult.GONE));
        assertFalse(TaskAttemptPolicy.isDone(TaskAttemptPolicy.ProbeResult.TODO));
        assertFalse(TaskAttemptPolicy.isDone(TaskAttemptPolicy.ProbeResult.UNKNOWN));

        assertTrue(TaskAttemptPolicy.isReceived(TaskAttemptPolicy.ProbeResult.RECEIVED));
        assertTrue(TaskAttemptPolicy.isReceived(TaskAttemptPolicy.ProbeResult.GONE));
        assertFalse(TaskAttemptPolicy.isReceived(TaskAttemptPolicy.ProbeResult.FINISHED));
        assertFalse(TaskAttemptPolicy.isReceived(TaskAttemptPolicy.ProbeResult.TODO));
    }

    @Test
    public void detectsOnlyExplicitCyclicMarkers() throws Exception {
        assertTrue(TaskAttemptPolicy.isCyclicTask(taskWithBizInfo("{\"countdown\":true}")));
        assertTrue(TaskAttemptPolicy.isCyclicTask(taskWithBizInfo("{\"deadline\":true}")));
        assertTrue(TaskAttemptPolicy.isCyclicTask(taskWithBizInfo("{\"curCycleFinishedBtn\":false}")));
        assertFalse(TaskAttemptPolicy.isCyclicTask(taskWithBizInfo("{\"curCycleFinished\":true}")));
        assertFalse(TaskAttemptPolicy.isCyclicTask(taskWithBizInfo("not-json")));
        assertFalse(TaskAttemptPolicy.isCyclicTask(new JSONObject()));
        assertFalse(TaskAttemptPolicy.isCyclicTask(null));
    }

    private static JSONObject taskWithBizInfo(String bizInfo) throws Exception {
        return new JSONObject().put("bizInfo", bizInfo);
    }
}

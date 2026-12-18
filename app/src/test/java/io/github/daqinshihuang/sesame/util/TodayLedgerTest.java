package io.github.daqinshihuang.sesame.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

/**
 * 今日台账的展示语义：跑过的模块不能因为下一轮被跳过就倒回「未执行」。
 * <p>这正是用户最容易误解的一条——页面上「未执行」必须意味着今天真的没跑过。
 */
public class TodayLedgerTest {

    @Test
    public void completedModuleIsNotOverwrittenByLaterSkip() {
        TodayLedger.start("森林");
        TodayLedger.finish("森林", TodayLedger.DONE, 1234L, "");
        TodayLedger.skip("森林", "未到执行条件");

        TodayLedger.Entry entry = find("森林");
        assertEquals(TodayLedger.DONE, entry.state);
        assertEquals(1234L, entry.costMs);
        assertEquals("", entry.reason);
    }

    @Test
    public void skipKeepsReasonWhenNeverRan() {
        TodayLedger.skip("庄园", "风控限停中");

        TodayLedger.Entry entry = find("庄园");
        assertEquals(TodayLedger.SKIPPED, entry.state);
        assertEquals("风控限停中", entry.reason);
    }

    @Test
    public void cancelledRunCarriesReason() {
        TodayLedger.start("农场");
        TodayLedger.finish("农场", TodayLedger.CANCELLED, 800L, "服务端限流，已暂停至 10:00");

        TodayLedger.Entry entry = find("农场");
        assertEquals(TodayLedger.CANCELLED, entry.state);
        assertTrue(entry.reason.contains("限流"));
    }

    @Test
    public void snapshotIsSortedByLatestActivity() throws Exception {
        TodayLedger.start("物种");
        TodayLedger.finish("物种", TodayLedger.DONE, 10L, "");
        Thread.sleep(5L);
        TodayLedger.start("海洋");
        TodayLedger.finish("海洋", TodayLedger.DONE, 10L, "");

        List<TodayLedger.Entry> entries = TodayLedger.snapshot();
        assertEquals("海洋", entries.get(0).module);
    }

    private static TodayLedger.Entry find(String module) {
        for (TodayLedger.Entry entry : TodayLedger.snapshot()) {
            if (module.equals(entry.module)) {
                return entry;
            }
        }
        throw new AssertionError("台账里没有模块: " + module);
    }
}

package io.github.daqinshihuang.sesame.util;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TodayReportClientTest {

    @Test
    public void legacyDoneRecordDefaultsToEnabled() throws Exception {
        TodayReportClient.Report report = TodayReportClient.parse(
                "{\"modules\":[{\"name\":\"庄园\",\"state\":\"done\"}]}");

        assertTrue(report.modules.get(0).enabled);
    }

    @Test
    public void legacyDisabledSkipRemainsDisabled() throws Exception {
        TodayReportClient.Report report = TodayReportClient.parse(
                "{\"modules\":[{\"name\":\"庄园\",\"state\":\"skipped\",\"reason\":\"未开启\"}]}");

        assertFalse(report.modules.get(0).enabled);
    }

    @Test
    public void explicitEnabledStateIsPreserved() throws Exception {
        TodayReportClient.Report report = TodayReportClient.parse(
                "{\"modules\":[{\"name\":\"庄园\",\"state\":\"done\",\"enabled\":false}]}");

        assertFalse(report.modules.get(0).enabled);
    }
}

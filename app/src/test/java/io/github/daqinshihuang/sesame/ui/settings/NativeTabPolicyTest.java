package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class NativeTabPolicyTest {

    @Test
    public void displayLabelFallsBackInOrder() {
        assertEquals("小明", NativeTabPolicy.displayLabel(" 小明 ", "alipay@a", "2088001"));
        assertEquals("alipay@a", NativeTabPolicy.displayLabel("  ", " alipay@a ", "2088001"));
        assertEquals("2088001", NativeTabPolicy.displayLabel(null, null, "2088001"));
    }

    @Test
    public void accountSummaryPrefersNameColonAccount() {
        assertEquals("小明: alipay@a", NativeTabPolicy.accountSummary("小明", "alipay@a", "2088001"));
        assertEquals("alipay@a", NativeTabPolicy.accountSummary("", "alipay@a", "2088001"));
        assertEquals("2088001", NativeTabPolicy.accountSummary(null, null, "2088001"));
        assertFalse(NativeTabPolicy.accountSummary("小明", null, "2088001").contains("null"));
    }

    @Test
    public void countAndHints() {
        assertEquals("支付宝 · 共 0 个账号", NativeTabPolicy.accountCountLabel(0));
        assertEquals("支付宝 · 共 3 个账号", NativeTabPolicy.accountCountLabel(3));
        assertTrue(NativeTabPolicy.emptyAccountsHint().contains("尚未同步到支付宝账号"));
        assertTrue(NativeTabPolicy.hostRunningHint().contains("强制停止支付宝"));
    }

    @Test
    public void deleteTexts() {
        assertEquals("账号1", NativeTabPolicy.deleteDisplay("账号1", null));
        assertEquals("账号1", NativeTabPolicy.deleteDisplay("账号1", "  "));
        assertEquals("账号1（小明: alipay@a）", NativeTabPolicy.deleteDisplay("账号1", "小明: alipay@a"));
        assertTrue(NativeTabPolicy.deleteConfirmText("账号1（小明: alipay@a）")
                .startsWith("将删除 账号1（小明: alipay@a） 的配置、状态与备份"));
        assertEquals("已删除账号 账号1", NativeTabPolicy.deleteSuccessText("账号1"));
        assertEquals("删除失败，请检查存储权限", NativeTabPolicy.deleteFailedText());
        assertEquals("删除账号", NativeTabPolicy.deleteTitle());
    }
}

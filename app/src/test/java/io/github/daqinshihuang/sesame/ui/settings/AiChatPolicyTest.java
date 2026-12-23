package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public class AiChatPolicyTest {

    @Test
    public void accountSummaryPrefersNameThenAccountThenUid() {
        assertEquals("小明：a@b.c", AiChatPolicy.accountSummary("小明", "a@b.c", "2088001"));
        assertEquals("a@b.c", AiChatPolicy.accountSummary("", "a@b.c", "2088001"));
        assertEquals("2088001", AiChatPolicy.accountSummary(null, "  ", "2088001"));
    }

    @Test
    public void resetSelectionOnlyWhenMissing() {
        assertFalse(AiChatPolicy.shouldResetSelection(Arrays.asList("u1", "u2"), "u1"));
        assertTrue(AiChatPolicy.shouldResetSelection(Arrays.asList("u1", "u2"), "u3"));
        // 空串是默认项，不在账号目录里也不该被重置
        assertFalse(AiChatPolicy.shouldResetSelection(Collections.<String>emptyList(), ""));
        assertTrue(AiChatPolicy.shouldResetSelection(null, "u1"));
    }

    @Test
    public void staleGenerationIsDiscarded() {
        assertFalse(AiChatPolicy.isStale(3, 3));
        assertTrue(AiChatPolicy.isStale(2, 3));
    }

    @Test
    public void texts() {
        assertEquals("已选择默认配置，后续问答、指令与配置均使用该配置。", AiChatPolicy.switchMessage(null));
        assertEquals("已选择小明，后续问答、指令与配置均使用该配置。", AiChatPolicy.switchMessage("小明"));
        assertEquals("请等待当前请求完成", AiChatPolicy.busyToast());
        assertEquals("账号配置加载失败", AiChatPolicy.loadFailedToast());
        assertEquals("请输入内容", AiChatPolicy.emptyInputToast());
        assertEquals("默认", AiChatPolicy.DEFAULT_TITLE);
        assertEquals("读取中…", AiChatPolicy.LOADING_TITLE);
        assertEquals("正在读取账号列表…", AiChatPolicy.PENDING_LIST_TEXT);
        assertTrue(AiChatPolicy.WELCOME_TEXT.startsWith("你好，我是 AI 助手"));
    }
}

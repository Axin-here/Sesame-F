package io.github.daqinshihuang.sesame.ui.settings;

import java.util.List;

/**
 * AI 助手页的账号列表与提示文案。
 *
 * <p>账号列表原本在 {@code onCreate / onResume} 里于主线程遍历配置目录、逐个读 {@code self.json}，
 * 且循环里用 {@code UserIdMap.loadSelf} 反复清空全局账号表；异步化之后还需要丢弃「慢的旧结果」。
 * 这里把默认项文案、账号摘要、选中项重置与读取代际判断收成一处，便于单测。
 */
public final class AiChatPolicy {

    /** 默认项（不对应具体账号） */
    public static final String DEFAULT_TITLE = "默认";
    public static final String DEFAULT_SUMMARY = "使用默认配置，不对应具体账号";
    /** 切换提示里对默认项的称呼 */
    public static final String DEFAULT_CONFIG_NAME = "默认配置";
    /** 账号列表还没读完时的标题与占位 */
    public static final String LOADING_TITLE = "读取中…";
    public static final String PENDING_LIST_TEXT = "正在读取账号列表…";
    public static final String WELCOME_TEXT = "你好，我是 AI 助手。可以问我问题，也可以说“开启森林收集能量”。";

    private AiChatPolicy() {
    }

    /** 账号摘要：「昵称：账号」，缺昵称只显示账号，都没有则退回 uid。 */
    public static String accountSummary(String showName, String account, String uid) {
        String name = showName == null ? "" : showName.trim();
        String acc = account == null ? "" : account.trim();
        if (!name.isEmpty()) {
            return name + "：" + (acc.isEmpty() ? (uid == null ? "" : uid) : acc);
        }
        if (!acc.isEmpty()) return acc;
        return uid == null ? "" : uid;
    }

    /** 所选账号在新列表里不存在时需要回退默认（列表为空时也回退，避免停在空白标题）。 */
    public static boolean shouldResetSelection(List<String> userIds, String current) {
        if (userIds == null) return true;
        String target = current == null ? "" : current;
        // 空串是「默认」项，本来就不在账号目录里
        if (target.isEmpty()) return false;
        return !userIds.contains(target);
    }

    /** 读取代际：回填前比较，代际不同说明期间又发起过读取，旧结果必须丢弃。 */
    public static boolean isStale(int generation, int currentGeneration) {
        return generation != currentGeneration;
    }

    public static String switchMessage(String targetName) {
        String name = targetName == null || targetName.trim().isEmpty() ? DEFAULT_CONFIG_NAME : targetName.trim();
        return "已选择" + name + "，后续问答、指令与配置均使用该配置。";
    }

    public static String busyToast() {
        return "请等待当前请求完成";
    }

    public static String loadFailedToast() {
        return "账号配置加载失败";
    }

    public static String emptyInputToast() {
        return "请输入内容";
    }
}

package io.github.daqinshihuang.sesame.model.task.antMember;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MemberGrabRulesTest {

    @Test
    public void onlyPositiveHourCountsAsGrabItem() {
        assertTrue(MemberGrabRules.isGrabItem("10"));
        assertTrue(MemberGrabRules.isGrabItem("20"));
        // 权益库缺失开抢整点时写的是 -1，普通商品没有整点限制
        assertFalse(MemberGrabRules.isGrabItem("-1"));
        assertFalse(MemberGrabRules.isGrabItem(""));
        assertFalse(MemberGrabRules.isGrabItem(null));
    }

    @Test
    public void abnormalHourFallsBackToZero() {
        assertEquals(0, MemberGrabRules.grabHour("25"));
        assertEquals(0, MemberGrabRules.grabHour("abc"));
        assertEquals(0, MemberGrabRules.grabHour("-1"));
        assertEquals(10, MemberGrabRules.grabHour(" 10 "));
    }

    @Test
    public void onlyBlocksBeforeGrabHour() {
        // 10 点去兑 20 点的商品：未开抢，必须拦下，否则会拿到「成功」但查不到东西
        assertTrue(MemberGrabRules.notStartedYet("20", 10));
        assertTrue(MemberGrabRules.notStartedYet("20", 19));
        // 到点当场可以兑
        assertFalse(MemberGrabRules.notStartedYet("20", 20));
        // 整点之后的补兑放行，避免剩余库存被挡掉
        assertFalse(MemberGrabRules.notStartedYet("10", 11));
        // 开抢整点未知或为普通商品时不拦
        assertFalse(MemberGrabRules.notStartedYet("-1", 10));
        assertFalse(MemberGrabRules.notStartedYet("", 10));
        assertFalse(MemberGrabRules.notStartedYet(null, 10));
        assertFalse(MemberGrabRules.notStartedYet("0", 10));
    }

    @Test
    public void unknownHourStillListedInBenefitList() {
        // 服务端不再返回 grabHour：未知要按可能限量收录，否则权益列表整库为空
        assertTrue(MemberGrabRules.listInGrabList("-1"));
        assertTrue(MemberGrabRules.listInGrabList(""));
        assertTrue(MemberGrabRules.listInGrabList(null));
        assertTrue(MemberGrabRules.listInGrabList("10"));
        // 明确不限整点的普通商品仍排除，避免全是随时可兑的商品
        assertFalse(MemberGrabRules.listInGrabList("0"));
    }

    @Test
    public void purePointPriceHasNoCash() {
        assertEquals("150积分", MemberGrabRules.priceText("150", "0"));
        assertEquals("150积分", MemberGrabRules.priceText("150", "0.00"));
        assertEquals("150积分", MemberGrabRules.priceText("150", ""));
    }

    @Test
    public void mixedPayPriceShowsTrimmedAmount() {
        assertEquals("150积分+9.9元", MemberGrabRules.priceText("150", "9.90"));
        assertEquals("150积分+10元", MemberGrabRules.priceText("150", "10.00"));
    }

    @Test
    public void displayNameCarriesPriceAndHour() {
        assertEquals("星巴克券（150积分 · 10点）",
                MemberGrabRules.displayName("星巴克券", "150", "0", "10"));
        assertEquals("洗衣液（300积分+9.9元 · 20点）",
                MemberGrabRules.displayName("洗衣液", "300", "9.90", "20"));
    }
}

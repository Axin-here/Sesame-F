package io.github.daqinshihuang.sesame.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AccountSwitchDisplayNumberTest {
    @Test
    public void displayNumberIsIndependentFromUidAndEnabledState() {
        AccountSwitchConfig.Account account =
                new AccountSwitchConfig.Account("uid-1", "login", "name", 7, false);
        AccountSwitchConfig.Account copy = account.copy();

        assertEquals("uid-1", copy.getUid());
        assertEquals(7, copy.getDisplayNumber());
        assertTrue(!copy.isEnabled());

        copy.setDisplayNumber(-2);
        assertEquals(0, copy.getDisplayNumber());
        assertEquals("uid-1", copy.getUid());
    }
}

package com.reazip.economycraft.i18n;

import com.reazip.economycraft.util.MenuUiSupport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemSearchTest {
    @Test
    void matchesItemIds() {
        for (String query : new String[]{"diamond", " DIAMOND ", "minecraft:diamond", "minecraft:", "mond"}) {
            assertTrue(MenuUiSupport.idMatches("minecraft:diamond", query), query);
        }
        for (String query : new String[]{"emerald", "minecraft:diamond_sword", "diamonds", "", " "}) {
            assertFalse(MenuUiSupport.idMatches("minecraft:diamond", query), query);
        }
        assertTrue(MenuUiSupport.idMatches("minecraft:diamond_sword", "diamond_sword"));
        assertTrue(MenuUiSupport.idMatches("othermod:ruby", "othermod:ruby"));
        assertFalse(MenuUiSupport.idMatches(null, "diamond"));
    }
}

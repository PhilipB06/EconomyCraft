package com.reazip.economycraft.sell;

import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.util.MoneyMath;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class SaleSummary {
    private ItemStack kind = ItemStack.EMPTY;
    private boolean mixed;
    private int count;
    private long payout;

    public void add(ItemStack sold, int amount, long value) {
        if (amount <= 0) return;
        if (kind.isEmpty()) {
            kind = sold.copyWithCount(1);
        } else if (!sameKind(kind, sold)) {
            mixed = true;
        }
        count += amount;
        payout = MoneyMath.saturatedAdd(payout, value);
    }

    private static boolean sameKind(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getHoverName().getString().equals(b.getHoverName().getString());
    }

    public int count() {
        return count;
    }

    public Component message(Translator t) {
        return SellTexts.sold(t, mixed ? null : Translations.itemName(kind), count, payout);
    }
}

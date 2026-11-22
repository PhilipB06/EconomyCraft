package com.reazip.economycraft.shop;

import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.network.chat.Component;

public final class ShopTexts {
    private ShopTexts() {}

    public static Component stackAction(Translator t, boolean canSell, int stackSize) {
        return canSell
                ? t.tr("economycraft.shop.action.buy_sell_stack", stackSize)
                : t.tr("economycraft.shop.action.buy_stack", stackSize);
    }
}

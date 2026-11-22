package com.reazip.economycraft.auction;

import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public final class AuctionTexts {
    private AuctionTexts() {}

    public static Component listed(Translator t, int amount, Component itemName, long price, long tax) {
        String money = EconomyCraft.formatMoneyChat(price);
        return (tax > 0
                ? t.tr("economycraft.auction.message.listed_with_tax", amount, itemName, money,
                        EconomyCraft.formatMoneyChat(price + tax))
                : t.tr("economycraft.auction.message.listed", amount, itemName, money))
                .withStyle(ChatFormatting.GREEN);
    }
}

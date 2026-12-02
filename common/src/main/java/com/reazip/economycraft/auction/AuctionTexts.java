package com.reazip.economycraft.auction;

import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public final class AuctionTexts {
    private AuctionTexts() {}

    public static Component listed(Translator t, int amount, Component itemName, long price) {
        return t.tr("economycraft.auction.message.listed", amount, itemName, EconomyCraft.formatMoneyChat(price))
                .withStyle(ChatFormatting.GREEN);
    }
}

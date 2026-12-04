package com.reazip.economycraft.orders;

import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public final class OrdersTexts {
    private OrdersTexts() {}

    public static Component requested(Translator t, int amount, Component itemName, long price) {
        return t.tr("economycraft.orders.message.requested", amount, itemName, EconomyCraft.formatMoneyChat(price))
                .withStyle(ChatFormatting.GREEN);
    }

    public static Component fulfilled(Translator t, int given, Component itemName, String requesterName, long payout) {
        return t.tr("economycraft.orders.message.fulfilled", given, itemName, requesterName, EconomyCraft.formatMoneyChat(payout))
                .withStyle(ChatFormatting.GREEN);
    }

    public static Component droppedDeliveries(Translator t, int count) {
        return t.plural("economycraft.orders.claims.dropped", count, count).withStyle(ChatFormatting.GREEN);
    }

    public static String expiredKey(long refund) {
        return refund > 0 ? "economycraft.orders.notify.expired_refunded" : "economycraft.orders.notify.expired";
    }

    public static String clearedKey(long refund) {
        return refund > 0 ? "economycraft.orders.notify.cleared_refunded" : "economycraft.orders.notify.cleared";
    }
}

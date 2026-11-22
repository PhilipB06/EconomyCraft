package com.reazip.economycraft.orders;

import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public final class OrdersTexts {
    private OrdersTexts() {}

    public static Component requested(Translator t, int amount, Component itemName, long price, long tax) {
        String money = EconomyCraft.formatMoneyChat(price);
        return (tax > 0
                ? t.tr("economycraft.orders.message.requested_with_tax", amount, itemName, money,
                        EconomyCraft.formatMoneyChat(price - tax))
                : t.tr("economycraft.orders.message.requested", amount, itemName, money))
                .withStyle(ChatFormatting.GREEN);
    }

    public static Component fulfilled(Translator t, int given, Component itemName, String requesterName, long payout, int remaining) {
        String money = EconomyCraft.formatMoneyChat(payout);
        return (remaining > 0
                ? t.tr("economycraft.orders.message.fulfilled_remaining", given, itemName, requesterName, money, remaining)
                : t.tr("economycraft.orders.message.fulfilled", given, itemName, requesterName, money))
                .withStyle(ChatFormatting.GREEN);
    }

    public static String expiredKey(long refund) {
        return refund > 0 ? "economycraft.orders.notify.expired_refunded" : "economycraft.orders.notify.expired";
    }

    public static String clearedKey(long refund) {
        return refund > 0 ? "economycraft.orders.notify.cleared_refunded" : "economycraft.orders.notify.cleared";
    }
}

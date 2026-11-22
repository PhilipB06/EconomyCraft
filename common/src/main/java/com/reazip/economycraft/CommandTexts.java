package com.reazip.economycraft;

import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.shop.ShopDisplay;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

public final class CommandTexts {
    private CommandTexts() {}

    public static Component addedMany(Translator t, long amount, int count) {
        return t.plural("economycraft.command.addmoney.many", count, EconomyCraft.formatMoneyChat(amount), count)
                .withStyle(ChatFormatting.GREEN);
    }

    public static Component setMany(Translator t, long amount, int count) {
        return t.plural("economycraft.command.setmoney.many", count, EconomyCraft.formatMoneyChat(amount), count)
                .withStyle(ChatFormatting.GREEN);
    }

    public static Component removedAllMany(Translator t, int count) {
        return t.plural("economycraft.command.removemoney.all_many", count, count).withStyle(ChatFormatting.GREEN);
    }

    public static Component removedMany(Translator t, long amount, int count) {
        return t.plural("economycraft.command.removemoney.many", count, EconomyCraft.formatMoneyChat(amount), count)
                .withStyle(ChatFormatting.GREEN);
    }

    public static Component removedPlayers(Translator t, int count) {
        return t.plural("economycraft.command.removeplayer.many", count, count).withStyle(ChatFormatting.GREEN);
    }

    public static Component listedItem(Translator t, long price, long tax) {
        String money = EconomyCraft.formatMoneyChat(price);
        return (tax > 0
                ? t.tr("economycraft.command.auction.listed_with_tax", money, EconomyCraft.formatMoneyChat(price + tax))
                : t.tr("economycraft.command.auction.listed", money))
                .withStyle(ChatFormatting.GREEN);
    }

    public static Component createdRequest(Translator t, long price, long tax) {
        return (tax > 0
                ? t.tr("economycraft.command.orders.created_with_tax", EconomyCraft.formatMoneyChat(price - tax))
                : t.tr("economycraft.command.orders.created"))
                .withStyle(ChatFormatting.GREEN);
    }

    public static @Nullable Component worth(Translator t, Component itemName, int amount, boolean buyable,
                                            long unitBuy, long unitSell) {
        Component buy = buyable ? worthAmount(t, unitBuy, amount) : Component.empty();
        Component sell = unitSell <= 0 ? t.tr("economycraft.worth.not_sellable") : worthAmount(t, unitSell, amount);
        if (buy == null || sell == null) return null;

        Component subject = amount == 1 ? itemName : Component.literal(amount + "x ").append(itemName);
        return (buyable
                ? t.tr("economycraft.worth.message.buy_sell", subject, buy, sell)
                : t.tr("economycraft.worth.message.sell_only", subject, sell))
                .withStyle(ChatFormatting.YELLOW);
    }

    private static @Nullable Component worthAmount(Translator t, long unit, int amount) {
        if (amount == 1) return Component.literal(EconomyCraft.formatMoneyChat(unit));
        Long total = ShopDisplay.safeMultiply(unit, amount);
        if (total == null) return null;
        return t.tr("economycraft.worth.each", EconomyCraft.formatMoneyChat(total), EconomyCraft.formatMoneyChat(unit));
    }
}

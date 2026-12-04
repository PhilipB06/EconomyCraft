package com.reazip.economycraft.sell;

import com.reazip.economycraft.DailyReset;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.util.MenuUiSupport;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

public final class SellTexts {
    private SellTexts() {}

    public static Component title(Translator t) {
        return t.tr("economycraft.sell.menu.title");
    }

    public static Component nothingSellable(Translator t) {
        return MenuUiSupport.line(t.tr("economycraft.sell.message.nothing_sellable"), ChatFormatting.RED);
    }

    public static Component disabled(Translator t) {
        return t.tr("economycraft.sell.message.disabled").withStyle(ChatFormatting.RED);
    }

    public static Component sold(Translator t, @Nullable Component item, int totalSold, long totalPayout) {
        String payout = EconomyCraft.formatMoneyChat(totalPayout);
        return (item != null
                ? t.tr("economycraft.shop.message.sold", totalSold, item, payout)
                : t.plural("economycraft.sell.message.sold", totalSold, totalSold, payout))
                .withStyle(ChatFormatting.GREEN);
    }

    public static Component limitBlocked(Translator t, int blocked, long remaining, long resetMillis) {
        String resetsIn = DailyReset.timeLeft(t, resetMillis);
        return (remaining > 0
                ? t.plural("economycraft.sell.message.limit_blocked_left", blocked, blocked,
                        EconomyCraft.formatMoneyChat(remaining), resetsIn)
                : t.plural("economycraft.sell.message.limit_blocked_resets", blocked, blocked, resetsIn))
                .withStyle(ChatFormatting.RED);
    }

    public static Component balanceBlocked(Translator t, int blocked) {
        return t.plural("economycraft.sell.message.balance_blocked", blocked, blocked).withStyle(ChatFormatting.RED);
    }

    public static Component shulkerBoxesKept(Translator t, int kept) {
        return t.plural("economycraft.sell.message.shulker_kept", kept, kept).withStyle(ChatFormatting.RED);
    }

    public static Component cannotBeSold(Translator t, Component itemName) {
        return t.tr("economycraft.sell.message.cannot_be_sold", itemName).withStyle(ChatFormatting.RED);
    }

    public static Component playersOnly(Translator t) {
        return t.tr("economycraft.command.error.players_only").withStyle(ChatFormatting.RED);
    }

    public static Component openFailed(Translator t) {
        return t.tr("economycraft.sell.command.open_failed");
    }
}

package com.reazip.economycraft.autosell;

import com.reazip.economycraft.DailyReset;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public final class AutosellTexts {
    private AutosellTexts() {}

    public static Component title(Translator t) {
        return t.tr("economycraft.autosell.name");
    }

    public static Component limitReached(Translator t, long resetMillis) {
        return t.tr("economycraft.autosell.message.limit_reached_resets", DailyReset.timeLeft(t, resetMillis))
                .withStyle(ChatFormatting.RED);
    }

    public static Component balanceFull(Translator t) {
        return t.tr("economycraft.autosell.message.balance_full").withStyle(ChatFormatting.RED);
    }

    public static Component disabled(Translator t) {
        return t.tr("economycraft.autosell.message.disabled").withStyle(ChatFormatting.RED);
    }

    public static Component openFailed(Translator t) {
        return t.tr("economycraft.autosell.command.open_failed");
    }
}

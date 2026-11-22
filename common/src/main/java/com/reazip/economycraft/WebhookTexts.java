package com.reazip.economycraft;

import com.reazip.economycraft.api.v1.BalanceMutationType;
import com.reazip.economycraft.api.v1.Translator;
import org.jetbrains.annotations.Nullable;

public final class WebhookTexts {
    private WebhookTexts() {}

    public static String balanceChange(Translator t, BalanceMutationType type, String player, @Nullable String counterparty,
                                       long difference, long newBalance, @Nullable String source) {
        String other = counterparty != null ? counterparty : t.string("economycraft.webhook.someone");
        String suffix = suffix(t, source);
        return switch (type) {
            case ADD -> t.string("economycraft.webhook.add", player, EconomyCraft.signedMoney(difference),
                    EconomyCraft.formatMoney(newBalance), suffix);
            case REMOVE -> t.string("economycraft.webhook.remove", player, EconomyCraft.signedMoney(difference),
                    EconomyCraft.formatMoney(newBalance), suffix);
            case SET -> t.string("economycraft.webhook.set", player, EconomyCraft.formatMoney(newBalance), suffix);
            case PAYMENT_SENT -> t.string("economycraft.webhook.payment_sent", player, EconomyCraft.formatMoney(-difference),
                    other, suffix);
            case PAYMENT_RECEIVED -> t.string("economycraft.webhook.payment_received", player, EconomyCraft.formatMoney(difference),
                    other, suffix);
        };
    }

    public static String transfer(Translator t, String sender, String receiver, long debit, long credit, @Nullable String source) {
        String suffix = suffix(t, source);
        return credit != debit
                ? t.string("economycraft.webhook.transfer_with_credit", sender, EconomyCraft.formatMoney(debit), receiver,
                        EconomyCraft.formatMoney(credit), suffix)
                : t.string("economycraft.webhook.transfer", sender, EconomyCraft.formatMoney(debit), receiver, suffix);
    }

    private static String suffix(Translator t, @Nullable String source) {
        return source != null ? t.string("economycraft.webhook.source_suffix", source) : "";
    }
}

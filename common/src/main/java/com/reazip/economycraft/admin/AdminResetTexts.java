package com.reazip.economycraft.admin;

import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.network.chat.Component;

public final class AdminResetTexts {
    private AdminResetTexts() {}

    public static Component balancesReset(Translator t, int changed, long starting) {
        return t.plural("economycraft.admin.reset.balances.done", changed, changed, EconomyCraft.formatMoneyChat(starting));
    }

    public static Component auctionsCleared(Translator t, int cleared) {
        return t.plural("economycraft.admin.reset.auctions.done", cleared, cleared);
    }

    public static Component ordersCleared(Translator t, int cleared) {
        return t.plural("economycraft.admin.reset.orders.done", cleared, cleared);
    }

    public static Component itemsRemoved(Translator t, int removed) {
        return t.plural("economycraft.admin.reset.items.done", removed, removed);
    }

    public static Component everythingReset(Translator t, int balances, int auctions, int orders) {
        return t.tr("economycraft.admin.reset.everything.done",
                t.plural("economycraft.admin.reset.count.balances", balances, balances),
                t.plural("economycraft.admin.reset.count.auctions", auctions, auctions),
                t.plural("economycraft.admin.reset.count.orders", orders, orders));
    }
}

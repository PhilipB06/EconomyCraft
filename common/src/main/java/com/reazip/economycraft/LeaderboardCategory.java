package com.reazip.economycraft;

import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.network.chat.Component;

import java.util.Locale;

public enum LeaderboardCategory {
    BALANCE("Top Balances", "Balance", "See who is richest on the server."),
    EARNED("Top Earners", "Earned", "Who has earned the most money, from any source."),
    SPENT("Top Spenders", "Spent", "Who has spent the most money, on anything."),
    SOLD("Top Sellers", "Sold", "Who has made the most money selling items."),
    BOUGHT("Top Buyers", "Bought", "Who has spent the most money buying items."),
    TRADED("Top Traders", "Traded", "Who has moved the most money buying and selling.");

    private final String title;
    private final String metricLabel;
    private final String hint;

    LeaderboardCategory(String title, String metricLabel, String hint) {
        this.title = title;
        this.metricLabel = metricLabel;
        this.hint = hint;
    }

    private String key(String part) {
        return "economycraft.leaderboard." + name().toLowerCase(Locale.ROOT) + "." + part;
    }

    public Component title(Translator t) {
        return t.tr(key("title"));
    }

    public Component metricLabel(Translator t) {
        return t.tr(key("metric"));
    }

    public Component hint(Translator t) {
        return t.tr(key("hint"));
    }

    public Component empty(Translator t) {
        return t.tr(key("empty"));
    }

    @Deprecated
    public String title() {
        return title;
    }

    @Deprecated
    public String metricLabel() {
        return metricLabel;
    }

    @Deprecated
    public String hint() {
        return hint;
    }
}

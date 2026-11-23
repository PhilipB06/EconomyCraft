package com.reazip.economycraft;

import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.network.chat.Component;

import java.util.Locale;

public enum LeaderboardCategory {
    BALANCE,
    EARNED,
    SPENT,
    SOLD,
    BOUGHT,
    TRADED;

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
}

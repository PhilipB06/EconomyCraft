package com.reazip.economycraft.util;

import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.network.chat.Component;

public final class ExpirationUtil {
    private ExpirationUtil() {}

    public static long expiresAt(long createdAt, int expirationHours) {
        return expirationHours <= 0 ? 0L : createdAt + expirationHours * 3_600_000L;
    }

    public static boolean isExpired(long expiresAt, long now) {
        return expiresAt > 0 && now >= expiresAt;
    }

    public static Component expiresIn(Translator t, long expiresAt) {
        return expiresIn(t, expiresAt, System.currentTimeMillis());
    }

    public static Component expiresIn(Translator t, long expiresAt, long now) {
        if (expiresAt <= 0) return t.tr("economycraft.common.expires.never");
        long remaining = expiresAt - now;
        if (remaining <= 0) return t.tr("economycraft.common.expires.expired");
        long hours = Math.max(1, (long) Math.ceil(remaining / 3_600_000.0));
        return t.plural("economycraft.common.expires.in", hours, hours);
    }

    @Deprecated
    public static String expiresInLabel(long expiresAt) {
        return expiresIn(Translations.serverDefault(), expiresAt).getString();
    }
}

package com.reazip.economycraft.admin;

import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.util.NumberInputUi;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.time.ZoneId;

public final class AdminSettingsTexts {
    private AdminSettingsTexts() {}

    public static final long SAMPLE_AMOUNT = 1234567;
    public static final String KEYWORD_SPACE = "economycraft.admin.settings.keyword.space";
    public static final String KEYWORD_NONE = "economycraft.admin.settings.keyword.none";

    public static boolean isKeyword(Translator t, String text, String english, String key) {
        return text.equalsIgnoreCase(english) || text.equalsIgnoreCase(t.string(key));
    }

    public static Component separatorValue(Translator t, String separator) {
        return t.tr("economycraft.admin.settings.gives", separator, EconomyCraft.formatMoney(SAMPLE_AMOUNT));
    }

    public static Component currencySymbolValue(Translator t, String symbol) {
        return symbol.isEmpty()
                ? t.tr("economycraft.admin.settings.symbol_none", EconomyCraft.formatMoney(SAMPLE_AMOUNT))
                : t.tr("economycraft.admin.settings.gives", symbol, EconomyCraft.formatMoney(SAMPLE_AMOUNT));
    }

    public static Component currencyPositionValue(Translator t, EconomyConfig.CurrencyPosition position) {
        return t.tr(position == EconomyConfig.CurrencyPosition.SUFFIX
                        ? "economycraft.admin.settings.position.after"
                        : "economycraft.admin.settings.position.before",
                EconomyCraft.formatMoney(SAMPLE_AMOUNT));
    }

    public static Component currencyNameValue(Translator t, String name) {
        return name.isEmpty()
                ? t.tr("economycraft.admin.settings.not_set")
                : t.tr("economycraft.admin.settings.gives", name, EconomyCraft.formatMoneyChat(SAMPLE_AMOUNT));
    }

    public static Component dailyLimitValue(Translator t, long limit) {
        return limit <= 0 ? t.tr("economycraft.admin.settings.no_limit") : Component.literal(EconomyCraft.formatMoney(limit));
    }

    public static Component dailyResetModeValue(Translator t, EconomyConfig.DailyResetMode mode) {
        return t.tr(mode == EconomyConfig.DailyResetMode.COOLDOWN
                ? "economycraft.admin.settings.daily_reset_mode.cooldown"
                : "economycraft.admin.settings.daily_reset_mode.time");
    }

    public static Component timeZoneValue(Translator t, String zone) {
        return zone.isEmpty()
                ? t.tr("economycraft.admin.settings.time_zone.server", ZoneId.systemDefault().getId())
                : Component.literal(zone);
    }

    public static String percent(double factor) {
        return NumberInputUi.formatHundredths(Math.round(factor * 10000)) + "%";
    }

    public static String days(Translator t, long value) {
        return t.pluralString("economycraft.common.days", value, value);
    }

    public static String activeDays(Translator t, long value) {
        return value <= 0 ? t.string("economycraft.admin.settings.all_players") : days(t, value);
    }

    public static String minutes(Translator t, long value) {
        return t.pluralString("economycraft.common.minutes", value, value);
    }

    public static String hours(Translator t, long value) {
        return value <= 0 ? t.string("economycraft.common.expires.never") : t.pluralString("economycraft.common.hours", value, value);
    }

    public static String limit(Translator t, long value) {
        return value <= 0 ? t.string("economycraft.common.unlimited") : String.valueOf(value);
    }

    public static Component onOff(Translator t, boolean enabled) {
        return t.tr(enabled ? "economycraft.common.on" : "economycraft.common.off");
    }

    public static Component toggleAction(Translator t, boolean enabled) {
        return t.tr(enabled ? "economycraft.common.turn_off" : "economycraft.common.turn_on");
    }

    public static Component languageValue(Translator t, String language) {
        return t.tr("economycraft.admin.settings.language_value", language, Translations.languageName(language));
    }

    public static Component rejected(Translator t, Component setting, EconomyConfig.TextProblem problem) {
        return t.tr("economycraft.admin.settings.rejected", setting, problem.describe(t)).withStyle(ChatFormatting.RED);
    }
}

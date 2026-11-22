package com.reazip.economycraft.api.v1;

import java.nio.file.Path;

public final class TranslationTestAccess {
    private TranslationTestAccess() {}

    public static void reset() {
        TranslationsBootstrap.registerCore();
        Translations.configure(null, Translations.FALLBACK_LANGUAGE, false);
    }

    public static void configure(Path overrideDir, String defaultLanguage, boolean forceDefault) {
        TranslationsBootstrap.registerCore();
        Translations.configure(overrideDir, defaultLanguage, forceDefault);
    }

    public static String playerLanguage(String clientLanguage) {
        return Translations.store().playerLanguage(clientLanguage);
    }

    public static int argumentCount(String template) {
        return TranslationFormat.argumentCount(template);
    }

    public static String groupKey(String key) {
        return TranslationLoader.groupKey(key);
    }

    public static String pluralCategory(String language, long count) {
        return PluralRules.category(language, count);
    }
}

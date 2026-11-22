package com.reazip.economycraft.api.v1;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class Translator {
    private final String language;

    Translator(String language) {
        this.language = language;
    }

    public String language() {
        return language;
    }

    public boolean has(String key) {
        return Translations.store().has(language, key);
    }

    public MutableComponent tr(String key, Object... args) {
        return Component.translatableWithFallback(key, Translations.store().template(language, key), arguments(args));
    }

    public MutableComponent plural(String key, long count, Object... args) {
        TranslationStore.Match match = Translations.store().plural(language, key, count);
        return Component.translatableWithFallback(match.key(), match.template(), arguments(args));
    }

    public String string(String key, Object... args) {
        return TranslationFormat.format(Translations.store().template(language, key), args);
    }

    public String pluralString(String key, long count, Object... args) {
        return TranslationFormat.format(Translations.store().plural(language, key, count).template(), args);
    }

    private static Object[] arguments(Object[] args) {
        Object[] out = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            out[i] = arg instanceof Component ? arg : String.valueOf(arg);
        }
        return out;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Translator translator && translator.language.equals(language);
    }

    @Override
    public int hashCode() {
        return language.hashCode();
    }

    @Override
    public String toString() {
        return "Translator[" + language + "]";
    }
}

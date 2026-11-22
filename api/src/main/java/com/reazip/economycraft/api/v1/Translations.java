package com.reazip.economycraft.api.v1;

import com.mojang.logging.LogUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class Translations {
    public static final String FALLBACK_LANGUAGE = "en_us";
    public static final String LANGUAGE_NAME_KEY = "economycraft.language.name";

    static final Logger LOGGER = LogUtils.getLogger();

    private static final Object LOCK = new Object();
    private static final List<TranslationLoader.Source> SOURCES = new ArrayList<>();
    private static Path overrideDir;
    private static String configuredDefault = FALLBACK_LANGUAGE;
    private static boolean configuredForce = false;
    private static volatile TranslationStore store = TranslationStore.EMPTY;

    private Translations() {}

    public static void registerNamespace(String namespace, Class<?> owner) {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(owner, "owner");
        if (!namespace.matches("[a-z0-9_]+")) {
            throw new IllegalArgumentException("Invalid translation namespace: " + namespace);
        }
        synchronized (LOCK) {
            for (TranslationLoader.Source source : SOURCES) {
                if (source.namespace().equals(namespace)) return;
            }
            SOURCES.add(new TranslationLoader.Source(namespace, owner));
            rebuild();
        }
    }

    public static Translator of(ServerPlayer player) {
        return new Translator(languageOf(player));
    }

    public static Translator of(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return player != null ? of(player) : serverDefault();
    }

    public static Translator ofLanguage(String language) {
        return new Translator(store.resolve(language));
    }

    public static Translator serverDefault() {
        return new Translator(store.defaultLanguage());
    }

    public static String languageOf(ServerPlayer player) {
        return store.playerLanguage(player.clientInformation().language());
    }

    public static String defaultLanguage() {
        return store.defaultLanguage();
    }

    public static String forcedLanguage() {
        String forced = store.forcedLanguage();
        return forced == null ? "" : forced;
    }

    public static String languageName(String language) {
        String name = store.ownTemplate(language, LANGUAGE_NAME_KEY);
        return name != null ? name : language;
    }

    public static Set<String> languages() {
        return store.languages();
    }

    public static Component itemName(ItemStack stack) {
        return plainName(stack.getHoverName());
    }

    public static Component plainName(Component name) {
        if (name.getStyle().isEmpty() && name.getSiblings().isEmpty()) {
            ComponentContents contents = name.getContents();
            if (contents instanceof PlainTextContents) return name;
            if (contents instanceof TranslatableContents translatable && !hasComponentArgument(translatable)) {
                return name;
            }
        }
        return Component.literal(name.getString());
    }

    private static boolean hasComponentArgument(TranslatableContents contents) {
        for (Object arg : contents.getArgs()) {
            if (arg instanceof Component) return true;
        }
        return false;
    }

    static void configure(Path newOverrideDir, String defaultLanguage, boolean forceDefault) {
        synchronized (LOCK) {
            overrideDir = newOverrideDir;
            configuredDefault = defaultLanguage;
            configuredForce = forceDefault;
            rebuild();
        }
    }

    static TranslationStore store() {
        return store;
    }

    private static void rebuild() {
        Map<String, Map<String, String>> languages = TranslationLoader.load(List.copyOf(SOURCES), overrideDir);

        String defaultLanguage = TranslationStore.normalize(configuredDefault);
        if (defaultLanguage.isEmpty()) defaultLanguage = FALLBACK_LANGUAGE;
        if (!languages.containsKey(defaultLanguage)) {
            if (!defaultLanguage.equals(FALLBACK_LANGUAGE)) {
                LOGGER.warn("[EconomyCraft] language.default_language ({}) has no translation file; using {}.",
                        defaultLanguage, FALLBACK_LANGUAGE);
            }
            defaultLanguage = FALLBACK_LANGUAGE;
        }

        store = new TranslationStore(languages, defaultLanguage, configuredForce ? defaultLanguage : null);
    }
}

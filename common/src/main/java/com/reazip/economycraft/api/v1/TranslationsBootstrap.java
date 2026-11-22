package com.reazip.economycraft.api.v1;

import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.util.EconomyPaths;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class TranslationsBootstrap {
    public static final String OVERRIDE_DIR_NAME = "lang";

    private TranslationsBootstrap() {}

    public static void registerCore() {
        Translations.registerNamespace(EconomyCraft.MOD_ID, EconomyCraft.class);
    }

    public static void load(MinecraftServer server) {
        Path dir = EconomyPaths.configDir(server).resolve(OVERRIDE_DIR_NAME);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new IllegalStateException("[EconomyCraft] Failed to create " + dir, e);
        }
        EconomyConfig.Language language = EconomyConfig.get().language;
        Translations.configure(dir, language.defaultLanguage, language.forceLanguage);
    }
}

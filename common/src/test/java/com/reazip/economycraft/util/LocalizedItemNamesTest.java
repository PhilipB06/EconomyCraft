package com.reazip.economycraft.util;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalizedItemNamesTest {
    private static final Map<String, String> GERMAN = Map.of(
            "item.minecraft.diamond", "Diamant",
            "enchantment.minecraft.sharpness", "Schärfe",
            "test.economycraft.format", "%2$s und %1$s, 100%% %s");

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void rendersNamesInTheGivenLanguage() {
        assertEquals("Diamant", LocalizedItemNames.render(Component.translatable("item.minecraft.diamond"), GERMAN));
        assertEquals("Emerald", LocalizedItemNames.render(Component.translatable("item.minecraft.emerald"), GERMAN));
        assertEquals("Shiny Diamant!", LocalizedItemNames.render(
                Component.literal("Shiny ").append(Component.translatable("item.minecraft.diamond")).append("!"), GERMAN));
        assertEquals("Schärfe und Diamant, 100% Diamant", LocalizedItemNames.render(
                Component.translatable("test.economycraft.format", Component.translatable("item.minecraft.diamond"),
                        Component.translatable("enchantment.minecraft.sharpness")), GERMAN));
        assertEquals("custom", LocalizedItemNames.render(
                Component.translatableWithFallback("test.economycraft.missing", "custom"), GERMAN));
    }

    @Test
    void searchMatchesLocalizedEnglishAndIds() {
        Component diamond = Component.translatable("item.minecraft.diamond");
        assertTrue(ItemSearch.withNames("diamant", GERMAN).nameMatches(diamond));
        assertTrue(ItemSearch.withNames(" DIAM ", GERMAN).nameMatches(diamond));
        assertTrue(ItemSearch.withNames("diamond", GERMAN).nameMatches(diamond));
        assertFalse(ItemSearch.withNames("smaragd", GERMAN).nameMatches(diamond));
        assertFalse(ItemSearch.of("diamant").nameMatches(diamond));
        assertTrue(ItemSearch.of("diamond").nameMatches(diamond));
    }

    @Test
    void readsCachedFilesAndIgnoresBrokenOnes(@TempDir Path dir) throws Exception {
        Path cached = dir.resolve("26.3").resolve("de_de.json");
        Files.createDirectories(cached.getParent());
        Files.writeString(cached, "{\"item.minecraft.diamond\": \"Diamant\", \"ignored\": 1}", StandardCharsets.UTF_8);
        assertEquals(Map.of("item.minecraft.diamond", "Diamant"), LocalizedItemNames.vanillaNames(dir, "26.3", "de_de", false));

        Files.writeString(cached, "{ broken", StandardCharsets.UTF_8);
        assertEquals(Map.of(), LocalizedItemNames.vanillaNames(dir, "26.3", "de_de", false));
        assertFalse(Files.exists(cached));

        assertEquals(Map.of(), LocalizedItemNames.vanillaNames(dir, "26.3", "fr_fr", false));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "ECONOMYCRAFT_NETWORK_TESTS", matches = "1")
    void downloadsAndCachesMinecraftNamesFromMojang(@TempDir Path dir) throws Exception {
        String version = VersionCompat.minecraftVersion();
        Map<String, String> names = LocalizedItemNames.vanillaNames(dir, version, "de_de", true);
        assertEquals("Diamant", names.get("item.minecraft.diamond"));
        assertEquals("Schärfe", names.get("enchantment.minecraft.sharpness"));
        assertTrue(ItemSearch.withNames("diamant", names).nameMatches(Component.translatable("item.minecraft.diamond")));
        Path cached = dir.resolve(version).resolve("de_de.json");
        assertTrue(Files.isRegularFile(cached));
        assertEquals(names, LocalizedItemNames.vanillaNames(dir, version, "de_de", false));
        assertEquals(Map.of(), LocalizedItemNames.vanillaNames(dir, version, "xx_xx", true));
        System.out.println("[item-names] " + version + " de_de: " + names.size() + " entries, diamond = "
                + names.get("item.minecraft.diamond") + ", sharpness = " + names.get("enchantment.minecraft.sharpness"));
    }

    @Test
    void onlyPlainLanguageCodesAreAccepted() {
        for (String code : new String[]{"de_de", "zh_tw", "lzh", "enws", "nds_de", "qya_aa"}) {
            assertTrue(LocalizedItemNames.isLanguageCode(code), code);
        }
        for (String code : new String[]{"", "/data/ops", "../../ops", "c:/x", "de_de/..", "de.de", "a"}) {
            assertFalse(LocalizedItemNames.isLanguageCode(code), code);
        }
    }
}

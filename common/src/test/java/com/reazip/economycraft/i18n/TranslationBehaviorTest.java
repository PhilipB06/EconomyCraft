package com.reazip.economycraft.i18n;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.reazip.economycraft.api.v1.TranslationTestAccess;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ClientInformation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TranslationBehaviorTest {
    private static final String SOLD = "economycraft.sell.message.sold";

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @BeforeEach
    @AfterEach
    void reset() {
        TranslationTestAccess.reset();
    }

    @Test
    void clientLanguagesResolveToSupportedOnes() {
        assertEquals("de_de", TranslationTestAccess.playerLanguage("de_de"));
        assertEquals("de_de", TranslationTestAccess.playerLanguage("de_DE"));
        assertEquals("de_de", TranslationTestAccess.playerLanguage("de_at"));
        assertEquals("de_de", TranslationTestAccess.playerLanguage("de_ch"));
        assertEquals("de_de", TranslationTestAccess.playerLanguage("bar"));
        assertEquals("pl_pl", TranslationTestAccess.playerLanguage("szl"));
        assertEquals("zh_cn", TranslationTestAccess.playerLanguage("zh-CN"));
        assertEquals("en_us", TranslationTestAccess.playerLanguage("en_gb"));
        assertEquals("en_us", TranslationTestAccess.playerLanguage("en_pt"));
        assertEquals("en_us", TranslationTestAccess.playerLanguage("vi_vn"));
        assertEquals("en_us", TranslationTestAccess.playerLanguage(""));
        assertEquals("en_us", TranslationTestAccess.playerLanguage(null));
        assertEquals("en_us", TranslationTestAccess.playerLanguage("not a language"));
    }

    @Test
    void defaultClientInformationReportsEnglish() {
        assertEquals("en_us", ClientInformation.createDefault().language());
    }

    @Test
    void polishPluralForms() {
        Translator pl = Translations.ofLanguage("pl_pl");
        assertEquals("Sprzedano 1 przedmiot za $5.", pl.pluralString(SOLD, 1, 1, "$5"));
        for (int few : new int[]{2, 3, 4, 22, 23, 24, 102, 1004}) {
            assertEquals("Sprzedano " + few + " przedmioty za $5.", pl.pluralString(SOLD, few, few, "$5"));
        }
        for (int many : new int[]{0, 5, 6, 10, 11, 12, 13, 14, 15, 20, 21, 25, 100, 101, 111, 112, 114, 1000}) {
            assertEquals("Sprzedano " + many + " przedmiotów za $5.", pl.pluralString(SOLD, many, many, "$5"));
        }
    }

    @Test
    void germanEnglishAndChinesePluralForms() {
        Translator de = Translations.ofLanguage("de_de");
        assertEquals("1 Gegenstand für $5 verkauft.", de.pluralString(SOLD, 1, 1, "$5"));
        assertEquals("0 Gegenstände für $5 verkauft.", de.pluralString(SOLD, 0, 0, "$5"));
        assertEquals("2 Gegenstände für $5 verkauft.", de.pluralString(SOLD, 2, 2, "$5"));

        Translator en = Translations.ofLanguage("en_us");
        assertEquals("Successfully sold 1 item for $5.", en.pluralString(SOLD, 1, 1, "$5"));
        assertEquals("Successfully sold 21 items for $5.", en.pluralString(SOLD, 21, 21, "$5"));

        Translator zh = Translations.ofLanguage("zh_cn");
        assertEquals(zh.pluralString(SOLD, 1, "N", "$5"), zh.pluralString(SOLD, 7, "N", "$5"));
        assertTrue(zh.pluralString(SOLD, 1, 1, "$5").contains("1"));
    }

    @Test
    void pluralCategoriesForLaterLanguages() {
        assertEquals("one", TranslationTestAccess.pluralCategory("ru_ru", 21));
        assertEquals("few", TranslationTestAccess.pluralCategory("ru_ru", 22));
        assertEquals("many", TranslationTestAccess.pluralCategory("ru_ru", 11));
        assertEquals("many", TranslationTestAccess.pluralCategory("uk_ua", 5));
        assertEquals("one", TranslationTestAccess.pluralCategory("fr_fr", 0));
        assertEquals("one", TranslationTestAccess.pluralCategory("pt_br", 0));
        assertEquals("other", TranslationTestAccess.pluralCategory("es_es", 0));
        assertEquals("other", TranslationTestAccess.pluralCategory("ja_jp", 1));
        assertEquals("other", TranslationTestAccess.pluralCategory("ko_kr", 1));
        assertEquals("other", TranslationTestAccess.pluralCategory("zh_tw", 1));
        assertEquals("one", TranslationTestAccess.pluralCategory("tr_tr", 1));
        assertEquals("one", TranslationTestAccess.pluralCategory("it_it", 1));
        assertEquals("one", TranslationTestAccess.pluralCategory("nl_nl", 1));
    }

    @Test
    void componentCarriesKeyFallbackAndArguments() {
        Translator de = Translations.ofLanguage("de_de");
        Component message = de.plural(SOLD, 3, 3, "$5");
        TranslatableContents contents = (TranslatableContents) message.getContents();
        assertEquals(SOLD + ".other", contents.getKey());
        assertEquals("%1$s Gegenstände für %2$s verkauft.", contents.getFallback());
        assertEquals("3 Gegenstände für $5 verkauft.", message.getString());
    }

    @Test
    void fallbackSurvivesSerialization() {
        Component message = Translations.ofLanguage("pl_pl").plural(SOLD, 22, 22, Component.translatable("item.minecraft.diamond"));
        JsonElement json = ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, message).getOrThrow();
        assertTrue(json.toString().contains("\"fallback\""), json.toString());
        Component decoded = ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(message.getString(), decoded.getString());
        assertEquals(((TranslatableContents) message.getContents()).getFallback(),
                ((TranslatableContents) decoded.getContents()).getFallback());
    }

    @Test
    void unknownKeysAndMissingTranslationsFallBack() {
        Translator zh = Translations.ofLanguage("zh_cn");
        assertEquals("economycraft.does.not.exist", zh.string("economycraft.does.not.exist"));
        assertFalse(zh.has("economycraft.does.not.exist"));
        assertTrue(zh.has("economycraft.sell.menu.title"));
    }

    @Test
    void overrideFolderDefaultAndForcedLanguage(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("de_de.json"), """
                {
                  "economycraft.sell.menu.title": "Ankauf",
                  "economycraft.sell.help.name": "broken %d",
                  "economycraft.sell.message.cannot_be_sold": "%1$s %2$s zu viele Argumente"
                }
                """, StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("vi_vn.json"), """
                { "economycraft.sell.menu.title": "Bán" }
                """, StandardCharsets.UTF_8);

        TranslationTestAccess.configure(dir, "de_de", false);
        assertEquals("de_de", Translations.defaultLanguage());
        assertEquals("", Translations.forcedLanguage());
        assertEquals("Ankauf", Translations.serverDefault().string("economycraft.sell.menu.title"));
        assertEquals("So funktioniert es", Translations.ofLanguage("de_de").string("economycraft.sell.help.name"));
        assertEquals("X kann nicht verkauft werden.",
                Translations.ofLanguage("de_de").string("economycraft.sell.message.cannot_be_sold", "X"));

        assertEquals("vi_vn", TranslationTestAccess.playerLanguage("vi_vn"));
        Translator vi = Translations.ofLanguage("vi_vn");
        assertEquals("Bán", vi.string("economycraft.sell.menu.title"));
        assertEquals("So funktioniert es", vi.string("economycraft.sell.help.name"));
        assertEquals("de_de", TranslationTestAccess.playerLanguage("th_th"));
        assertEquals("ja_jp", TranslationTestAccess.playerLanguage("ja_jp"));
        assertEquals("zh_tw", TranslationTestAccess.playerLanguage("zh_hk"));
        assertEquals("zh_cn", TranslationTestAccess.playerLanguage("zh_cn"));

        TranslationTestAccess.configure(dir, "pl_pl", true);
        assertEquals("pl_pl", Translations.defaultLanguage());
        assertEquals("pl_pl", Translations.forcedLanguage());
        assertEquals("pl_pl", TranslationTestAccess.playerLanguage("de_de"));
        assertEquals("pl_pl", TranslationTestAccess.playerLanguage("vi_vn"));

        TranslationTestAccess.configure(dir, "xx_xx", true);
        assertEquals("en_us", Translations.defaultLanguage());
        assertEquals("en_us", Translations.forcedLanguage());
        assertEquals("en_us", TranslationTestAccess.playerLanguage("de_de"));

        TranslationTestAccess.configure(dir, "xx_xx", false);
        assertEquals("", Translations.forcedLanguage());
        assertEquals("de_de", TranslationTestAccess.playerLanguage("de_de"));
    }
}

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
        assertEquals("ar_sa", TranslationTestAccess.playerLanguage("ar_sa"));
        assertEquals("vi_vn", TranslationTestAccess.playerLanguage("vi_vn"));
        assertEquals("id_id", TranslationTestAccess.playerLanguage("id_id"));
        assertEquals("en_us", TranslationTestAccess.playerLanguage("en_gb"));
        assertEquals("en_us", TranslationTestAccess.playerLanguage("en_pt"));
        assertEquals("en_us", TranslationTestAccess.playerLanguage("hu_hu"));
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
        assertEquals("Sprzedano 1 przedmiot za $5", pl.pluralString(SOLD, 1, 1, "$5"));
        for (int few : new int[]{2, 3, 4, 22, 23, 24, 102, 1004}) {
            assertEquals("Sprzedano " + few + " przedmioty za $5", pl.pluralString(SOLD, few, few, "$5"));
        }
        for (int many : new int[]{0, 5, 6, 10, 11, 12, 13, 14, 15, 20, 21, 25, 100, 101, 111, 112, 114, 1000}) {
            assertEquals("Sprzedano " + many + " przedmiotów za $5", pl.pluralString(SOLD, many, many, "$5"));
        }
    }

    @Test
    void germanEnglishAndChinesePluralForms() {
        Translator de = Translations.ofLanguage("de_de");
        assertEquals("1 Gegenstand für $5 verkauft", de.pluralString(SOLD, 1, 1, "$5"));
        assertEquals("0 Gegenstände für $5 verkauft", de.pluralString(SOLD, 0, 0, "$5"));
        assertEquals("2 Gegenstände für $5 verkauft", de.pluralString(SOLD, 2, 2, "$5"));

        Translator en = Translations.ofLanguage("en_us");
        assertEquals("Sold 1 item for $5", en.pluralString(SOLD, 1, 1, "$5"));
        assertEquals("Sold 21 items for $5", en.pluralString(SOLD, 21, 21, "$5"));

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
        assertEquals("other", TranslationTestAccess.pluralCategory("vi_vn", 1));
        assertEquals("other", TranslationTestAccess.pluralCategory("id_id", 1));
    }

    @Test
    void vietnameseAndIndonesianUseOneForm() {
        Translator vi = Translations.ofLanguage("vi_vn");
        assertEquals("Đã bán 1 vật phẩm với giá $5", vi.pluralString(SOLD, 1, 1, "$5"));
        assertEquals("Đã bán 64 vật phẩm với giá $5", vi.pluralString(SOLD, 64, 64, "$5"));

        Translator id = Translations.ofLanguage("id_id");
        assertEquals("Menjual 1 benda seharga $5", id.pluralString(SOLD, 1, 1, "$5"));
        assertEquals("Menjual 64 benda seharga $5", id.pluralString(SOLD, 64, 64, "$5"));
    }

    @Test
    void arabicPluralForms() {
        assertEquals("zero", TranslationTestAccess.pluralCategory("ar_sa", 0));
        assertEquals("one", TranslationTestAccess.pluralCategory("ar_sa", 1));
        assertEquals("two", TranslationTestAccess.pluralCategory("ar_sa", 2));
        for (int few : new int[]{3, 7, 10, 103, 110, 1005}) {
            assertEquals("few", TranslationTestAccess.pluralCategory("ar_sa", few), String.valueOf(few));
        }
        for (int many : new int[]{11, 26, 99, 111, 199, 1011}) {
            assertEquals("many", TranslationTestAccess.pluralCategory("ar_sa", many), String.valueOf(many));
        }
        for (int other : new int[]{100, 101, 102, 200, 1000, 1002}) {
            assertEquals("other", TranslationTestAccess.pluralCategory("ar_sa", other), String.valueOf(other));
        }

        Translator ar = Translations.ofLanguage("ar_sa");
        assertEquals("تم بيع عنصر واحد مقابل $5", ar.pluralString(SOLD, 1, 1, "$5"));
        assertEquals("تم بيع عنصرين مقابل $5", ar.pluralString(SOLD, 2, 2, "$5"));
        assertEquals("تم بيع 5 عناصر مقابل $5", ar.pluralString(SOLD, 5, 5, "$5"));
        assertEquals("تم بيع 64 عنصرا مقابل $5", ar.pluralString(SOLD, 64, 64, "$5"));
        assertEquals("تم بيع 100 عنصر مقابل $5", ar.pluralString(SOLD, 100, 100, "$5"));
    }

    @Test
    void componentCarriesKeyFallbackAndArguments() {
        Translator de = Translations.ofLanguage("de_de");
        Component message = de.plural(SOLD, 3, 3, "$5");
        TranslatableContents contents = (TranslatableContents) message.getContents();
        assertEquals(SOLD + ".other", contents.getKey());
        assertEquals("%1$s Gegenstände für %2$s verkauft", contents.getFallback());
        assertEquals("3 Gegenstände für $5 verkauft", message.getString());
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
        Files.writeString(dir.resolve("hu_hu.json"), """
                { "economycraft.sell.menu.title": "Eladás" }
                """, StandardCharsets.UTF_8);

        TranslationTestAccess.configure(dir, "de_de", false);
        assertEquals("de_de", Translations.defaultLanguage());
        assertEquals("", Translations.forcedLanguage());
        assertEquals("Ankauf", Translations.serverDefault().string("economycraft.sell.menu.title"));
        assertEquals("So funktioniert es", Translations.ofLanguage("de_de").string("economycraft.sell.help.name"));
        assertEquals("X kann nicht verkauft werden.",
                Translations.ofLanguage("de_de").string("economycraft.sell.message.cannot_be_sold", "X"));

        assertEquals("hu_hu", TranslationTestAccess.playerLanguage("hu_hu"));
        Translator hu = Translations.ofLanguage("hu_hu");
        assertEquals("Eladás", hu.string("economycraft.sell.menu.title"));
        assertEquals("So funktioniert es", hu.string("economycraft.sell.help.name"));
        assertEquals("de_de", TranslationTestAccess.playerLanguage("th_th"));
        assertEquals("ja_jp", TranslationTestAccess.playerLanguage("ja_jp"));
        assertEquals("zh_tw", TranslationTestAccess.playerLanguage("zh_hk"));
        assertEquals("zh_cn", TranslationTestAccess.playerLanguage("zh_cn"));

        TranslationTestAccess.configure(dir, "pl_pl", true);
        assertEquals("pl_pl", Translations.defaultLanguage());
        assertEquals("pl_pl", Translations.forcedLanguage());
        assertEquals("pl_pl", TranslationTestAccess.playerLanguage("de_de"));
        assertEquals("pl_pl", TranslationTestAccess.playerLanguage("hu_hu"));

        TranslationTestAccess.configure(dir, "xx_xx", true);
        assertEquals("en_us", Translations.defaultLanguage());
        assertEquals("en_us", Translations.forcedLanguage());
        assertEquals("en_us", TranslationTestAccess.playerLanguage("de_de"));

        TranslationTestAccess.configure(dir, "xx_xx", false);
        assertEquals("", Translations.forcedLanguage());
        assertEquals("de_de", TranslationTestAccess.playerLanguage("de_de"));
    }
}

package com.reazip.economycraft.i18n;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.reazip.economycraft.api.v1.TranslationTestAccess;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TranslationFilesTest {
    private static final Path DIR = Path.of(System.getProperty("economycraft.translationsDir",
            "src/main/resources/assets/economycraft/translations"));
    private static final Set<String> PLURAL_FORMS = Set.of("zero", "one", "two", "few", "many", "other");
    private static final Object[] SAMPLE_ARGS = {"A1", "A2", "A3", "A4", "A5", "A6"};

    private static final Map<String, Map<String, String>> FILES = new TreeMap<>();

    @BeforeAll
    static void load() throws Exception {
        TranslationTestAccess.reset();
        assertTrue(Files.isDirectory(DIR), "translation folder not found: " + DIR.toAbsolutePath());
        try (DirectoryStream<Path> files = Files.newDirectoryStream(DIR, "*.json")) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                Map<String, String> entries = new TreeMap<>();
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    for (Map.Entry<String, JsonElement> entry : JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
                        assertTrue(entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isString(),
                                name + ": " + entry.getKey() + " is not a string");
                        entries.put(entry.getKey(), entry.getValue().getAsString());
                    }
                }
                FILES.put(name.substring(0, name.length() - ".json".length()), entries);
            }
        }
        assertTrue(FILES.containsKey("en_us"), "en_us.json is missing");
    }

    private static boolean isPluralKey(String key) {
        return !TranslationTestAccess.groupKey(key).equals(key);
    }

    @Test
    void everyBundledFileIsLoaded() {
        assertEquals(FILES.keySet(), Translations.languages());
    }

    @Test
    void keysUseTheNamespace() {
        FILES.forEach((language, entries) -> entries.keySet().forEach(key ->
                assertTrue(key.startsWith("economycraft.") && key.matches("[a-z0-9_.]+"), language + ": bad key " + key)));
    }

    @Test
    void templatesAreValidAndMatchEnglishArguments() {
        Map<String, Integer> allowed = new HashMap<>();
        FILES.get("en_us").forEach((key, template) -> {
            int count = TranslationTestAccess.argumentCount(template);
            assertTrue(count >= 0, "en_us: invalid template for " + key);
            allowed.merge(TranslationTestAccess.groupKey(key), count, Math::max);
        });

        FILES.forEach((language, entries) -> entries.forEach((key, template) -> {
            int count = TranslationTestAccess.argumentCount(template);
            assertTrue(count >= 0, language + ": invalid template for " + key + ": " + template);
            Integer max = allowed.get(TranslationTestAccess.groupKey(key));
            assertTrue(max != null, language + ": key does not exist in en_us: " + key);
            assertTrue(count <= max, language + ": " + key + " uses %" + count + "$s but en_us only has " + max);
        }));
    }

    @Test
    void pluralGroupsAreComplete() {
        Set<String> groups = new TreeSet<>();
        for (String key : FILES.get("en_us").keySet()) {
            if (isPluralKey(key)) groups.add(TranslationTestAccess.groupKey(key));
        }
        assertTrue(!groups.isEmpty(), "expected at least one plural group");

        FILES.forEach((language, entries) -> {
            Set<String> needed = new TreeSet<>();
            for (long n = 0; n <= 250; n++) needed.add(TranslationTestAccess.pluralCategory(language, n));
            for (String group : groups) {
                boolean present = PLURAL_FORMS.stream().anyMatch(form -> entries.containsKey(group + "." + form));
                if (!present) continue;
                for (String form : needed) {
                    assertTrue(entries.containsKey(group + "." + form),
                            language + ": " + group + " is missing the ." + form + " form");
                }
            }
        });
    }

    @Test
    void vanillaFormattingAgreesWithOurs() {
        FILES.forEach((language, entries) -> {
            Translator t = Translations.ofLanguage(language);
            assertEquals(language, t.language());
            entries.forEach((key, template) -> {
                if (isPluralKey(key)) return;
                assertEquals(t.string(key, SAMPLE_ARGS), t.tr(key, SAMPLE_ARGS).getString(), language + ": " + key);
            });
        });
    }

    @Test
    void reportMissingKeys() {
        Set<String> english = new TreeSet<>();
        FILES.get("en_us").keySet().forEach(key -> english.add(TranslationTestAccess.groupKey(key)));
        FILES.forEach((language, entries) -> {
            Set<String> present = new TreeSet<>();
            entries.keySet().forEach(key -> present.add(TranslationTestAccess.groupKey(key)));
            Set<String> missing = new TreeSet<>(english);
            missing.removeAll(present);
            String detail = missing.isEmpty() ? ""
                    : missing.size() <= 10 ? ", missing " + missing : " (" + missing.size() + " missing)";
            System.out.println("[translations] " + language + ": " + present.size() + "/" + english.size() + " keys" + detail);
        });
    }
}

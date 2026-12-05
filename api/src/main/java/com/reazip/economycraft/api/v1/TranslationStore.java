package com.reazip.economycraft.api.v1;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

final class TranslationStore {
    static final TranslationStore EMPTY =
            new TranslationStore(Map.of(), Translations.FALLBACK_LANGUAGE, null);

    private static final Map<String, String> REGIONAL_FALLBACKS = Map.ofEntries(
            Map.entry("zh_hk", "zh_tw"),
            Map.entry("lzh", "zh_tw"),
            Map.entry("pt_pt", "pt_br"),
            Map.entry("es_mx", "es_es"),
            Map.entry("es_ar", "es_es"),
            Map.entry("es_cl", "es_es"),
            Map.entry("es_ec", "es_es"),
            Map.entry("es_uy", "es_es"),
            Map.entry("es_ve", "es_es"),
            Map.entry("en_gb", "en_us"),
            Map.entry("en_au", "en_us"),
            Map.entry("en_ca", "en_us"),
            Map.entry("en_nz", "en_us"),
            Map.entry("enp", "en_us"),
            Map.entry("enws", "en_us"),
            Map.entry("fr_ca", "fr_fr"),
            Map.entry("fr_ch", "fr_fr"),
            Map.entry("de_at", "de_de"),
            Map.entry("de_ch", "de_de"),
            Map.entry("bar", "de_de"),
            Map.entry("ksh", "de_de"),
            Map.entry("nds_de", "de_de"),
            Map.entry("sxu", "de_de"),
            Map.entry("swg", "de_de"),
            Map.entry("nl_be", "nl_nl"),
            Map.entry("szl", "pl_pl"),
            Map.entry("rpr", "ru_ru")
    );

    private static final Pattern LANGUAGE_CODE = Pattern.compile("[a-z]{2,8}(?:_[a-z0-9]{2,8})?");

    private final Map<String, Map<String, String>> languages;
    private final String defaultLanguage;
    private final String forcedLanguage;
    private final Map<String, String> resolved = new ConcurrentHashMap<>();
    private final Set<String> reportedMissing = ConcurrentHashMap.newKeySet();

    TranslationStore(Map<String, Map<String, String>> languages, String defaultLanguage, String forcedLanguage) {
        this.languages = languages;
        this.defaultLanguage = defaultLanguage;
        this.forcedLanguage = forcedLanguage;
    }

    record Match(String key, String template) {}

    static String normalize(String raw) {
        if (raw == null) return "";
        String code = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        return code.length() > 16 ? code.substring(0, 16) : code;
    }

    String defaultLanguage() {
        return defaultLanguage;
    }

    String forcedLanguage() {
        return forcedLanguage;
    }

    Set<String> languages() {
        return new TreeSet<>(languages.keySet());
    }

    boolean hasLanguage(String language) {
        return languages.containsKey(language);
    }

    String playerLanguage(String clientLanguage) {
        return forcedLanguage != null ? forcedLanguage : resolve(clientLanguage);
    }

    String resolve(String raw) {
        String code = normalize(raw);
        if (code.isEmpty()) return defaultLanguage;
        if (!LANGUAGE_CODE.matcher(code).matches()) return defaultLanguage;
        return resolved.computeIfAbsent(code, this::resolveUncached);
    }

    private String resolveUncached(String code) {
        if (languages.containsKey(code)) return code;

        String regional = REGIONAL_FALLBACKS.get(code);
        if (regional != null && languages.containsKey(regional)) return regional;

        int split = code.indexOf('_');
        if (split > 0) {
            String prefix = code.substring(0, split + 1);
            String best = null;
            for (String candidate : languages.keySet()) {
                if (candidate.startsWith(prefix) && (best == null || candidate.compareTo(best) < 0)) {
                    best = candidate;
                }
            }
            if (best != null) return best;
        }
        return defaultLanguage;
    }

    private List<String> chain(String language) {
        List<String> chain = new ArrayList<>(3);
        chain.add(language);
        if (!chain.contains(defaultLanguage)) chain.add(defaultLanguage);
        if (!chain.contains(Translations.FALLBACK_LANGUAGE)) chain.add(Translations.FALLBACK_LANGUAGE);
        return chain;
    }

    String ownTemplate(String language, String key) {
        Map<String, String> table = languages.get(language);
        return table == null ? null : table.get(key);
    }

    boolean has(String language, String key) {
        for (String candidate : chain(language)) {
            Map<String, String> table = languages.get(candidate);
            if (table != null && table.containsKey(key)) return true;
        }
        return false;
    }

    String template(String language, String key) {
        for (String candidate : chain(language)) {
            Map<String, String> table = languages.get(candidate);
            if (table == null) continue;
            String template = table.get(key);
            if (template != null) return template;
        }
        reportMissing(key);
        return key;
    }

    Match plural(String language, String key, long count) {
        for (String candidate : chain(language)) {
            Map<String, String> table = languages.get(candidate);
            if (table == null) continue;
            String category = PluralRules.category(candidate, count);
            for (String form : new String[]{category, PluralRules.OTHER, PluralRules.MANY}) {
                String formKey = key + "." + form;
                String template = table.get(formKey);
                if (template != null) return new Match(formKey, template);
            }
        }
        String missing = key + "." + PluralRules.OTHER;
        reportMissing(missing);
        return new Match(missing, missing);
    }

    private void reportMissing(String key) {
        if (reportedMissing.add(key)) {
            Translations.LOGGER.warn("[EconomyCraft] Missing translation key {}", key);
        }
    }
}

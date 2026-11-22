package com.reazip.economycraft.api.v1;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class TranslationLoader {
    private TranslationLoader() {}

    record Source(String namespace, Class<?> owner) {}

    private static final String[] KNOWN_LANGUAGES = (
            "af_za ar_sa ast_es az_az ba_ru bar be_by be_latn bg_bg br_fr brb bs_ba ca_es cbk_zam cs_cz cv_cu cy_gb "
            + "da_dk de_at de_ch de_de el_gr en_au en_ca en_gb en_nz en_pt en_ud en_us enp enws eo_uy es_ar es_cl "
            + "es_ec es_es es_mx es_uy es_ve esan et_ee eu_es fa_ir fi_fi fil_ph fo_fo fr_ca fr_ch fr_fr fra_de "
            + "fur_it fy_nl ga_ie gd_gb gl_es go_fr got_de hal_ua haw_us he_il hi_in hn_no hr_hr hu_hu hy_am id_id "
            + "ig_ng io_en is_is isv it_it ja_jp jbo_en jv_id ka_ge kk_kz kn_in ko_kr ksh kw_gb ky_kg la_la lb_lu "
            + "li_li lmo lo_la lol_us lt_lt lv_lv lzh mk_mk mn_mn ms_my mt_mt nah nds_de nl_be nl_nl nn_no no_no "
            + "oc_fr ovd pl_pl pls pt_br pt_pt qcb_es qid qya_aa ro_ro rpr ru_ru ry_ua sah_sah se_no sk_sk sl_si "
            + "so_so sq_al sr_cs sr_sp sv_se sxu szl ta_in th_th tl_ph tlh_aa tok tr_tr tt_ru tzo_mx uk_ua uz_uz "
            + "val_es vec_it vi_vn vp_vl vro yi_de yo_ng zh_cn zh_hk zh_tw zlm_arab").split(" ");

    static String resourcePath(String namespace, String language) {
        return "/assets/" + namespace + "/translations/" + language + ".json";
    }

    static Map<String, Map<String, String>> load(List<Source> sources, Path overrideDir) {
        Map<String, Map<String, String>> languages = new HashMap<>();

        for (Source source : sources) {
            String prefix = source.namespace() + ".";
            for (String language : KNOWN_LANGUAGES) {
                String path = resourcePath(source.namespace(), language);
                try (InputStream in = source.owner().getResourceAsStream(path)) {
                    if (in == null) continue;
                    Map<String, String> entries = parse(new InputStreamReader(in, StandardCharsets.UTF_8), path);
                    Map<String, String> table = languages.computeIfAbsent(language, k -> new HashMap<>());
                    for (Map.Entry<String, String> entry : entries.entrySet()) {
                        if (!entry.getKey().startsWith(prefix)) {
                            Translations.LOGGER.warn("[EconomyCraft] Ignoring key {} in {}: keys must start with {}",
                                    entry.getKey(), path, prefix);
                            continue;
                        }
                        table.put(entry.getKey(), entry.getValue());
                    }
                } catch (Exception e) {
                    Translations.LOGGER.error("[EconomyCraft] Failed to read bundled translations {}", path, e);
                }
            }
        }

        Map<String, Integer> allowed = allowedArguments(languages.get(Translations.FALLBACK_LANGUAGE));
        for (Map.Entry<String, Map<String, String>> language : languages.entrySet()) {
            if (!language.getKey().equals(Translations.FALLBACK_LANGUAGE)) {
                dropMismatchedArguments(language.getValue(), language.getKey(), allowed);
            }
        }

        if (overrideDir != null && Files.isDirectory(overrideDir)) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(overrideDir, "*.json")) {
                for (Path file : files) {
                    String name = file.getFileName().toString();
                    String language = TranslationStore.normalize(name.substring(0, name.length() - ".json".length()));
                    if (language.isEmpty()) continue;
                    try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                        Map<String, String> entries = parse(reader, file.toString());
                        dropMismatchedArguments(entries, file.toString(), allowed);
                        languages.computeIfAbsent(language, k -> new HashMap<>()).putAll(entries);
                        Translations.LOGGER.info("[EconomyCraft] Loaded {} translation override(s) from {}",
                                entries.size(), file);
                    } catch (Exception e) {
                        Translations.LOGGER.error("[EconomyCraft] Failed to read translation overrides {}", file, e);
                    }
                }
            } catch (IOException e) {
                Translations.LOGGER.error("[EconomyCraft] Failed to list translation overrides in {}", overrideDir, e);
            }
        }

        return languages;
    }

    private static Map<String, String> parse(Reader reader, String origin) {
        Map<String, String> entries = new HashMap<>();
        JsonElement root = JsonParser.parseReader(reader);
        if (!root.isJsonObject()) {
            Translations.LOGGER.warn("[EconomyCraft] {} is not a JSON object; ignoring it", origin);
            return entries;
        }
        for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject().entrySet()) {
            JsonElement value = entry.getValue();
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) continue;
            String template = value.getAsString();
            if (!TranslationFormat.isValid(template)) {
                Translations.LOGGER.warn("[EconomyCraft] Ignoring {} in {}: only %s, %1$s and %% are allowed",
                        entry.getKey(), origin);
                continue;
            }
            entries.put(entry.getKey(), template);
        }
        return entries;
    }

    private static Map<String, Integer> allowedArguments(Map<String, String> reference) {
        Map<String, Integer> allowed = new HashMap<>();
        if (reference == null) return allowed;
        for (Map.Entry<String, String> entry : reference.entrySet()) {
            allowed.merge(groupKey(entry.getKey()), TranslationFormat.argumentCount(entry.getValue()), Math::max);
        }
        return allowed;
    }

    private static void dropMismatchedArguments(Map<String, String> entries, String origin, Map<String, Integer> allowed) {
        entries.entrySet().removeIf(entry -> {
            Integer max = allowed.get(groupKey(entry.getKey()));
            if (max == null || TranslationFormat.argumentCount(entry.getValue()) <= max) return false;
            Translations.LOGGER.warn("[EconomyCraft] Ignoring {} in {}: it uses more arguments than the bundled {}",
                    entry.getKey(), origin, Translations.FALLBACK_LANGUAGE);
            return true;
        });
    }

    static String groupKey(String key) {
        int split = key.lastIndexOf('.');
        if (split < 0) return key;
        return switch (key.substring(split + 1)) {
            case "zero", "one", "two", "few", "many", "other" -> key.substring(0, split);
            default -> key;
        };
    }
}

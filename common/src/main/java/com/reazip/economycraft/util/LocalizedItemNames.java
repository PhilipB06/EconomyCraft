package com.reazip.economycraft.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LocalizedItemNames {
    private LocalizedItemNames() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    private static final String RESOURCES_URL = "https://resources.download.minecraft.net/";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private static final long RETRY_AFTER_MILLIS = Duration.ofMinutes(10).toMillis();
    private static final Pattern FORMAT = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%]|$)");

    private static final Pattern LANGUAGE_CODE = Pattern.compile("[a-z]{2,8}(?:_[a-z0-9]{2,8})?");

    private static final Map<String, Loading> LOADED = new ConcurrentHashMap<>();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "EconomyCraft item names");
        thread.setDaemon(true);
        return thread;
    });

    private static volatile @Nullable Settings settings;
    private static @Nullable String assetObjectsVersion;
    private static @Nullable JsonObject assetObjects;

    private record Settings(Path cacheDir, String version, Set<String> namespaces) {}

    private record Result(Map<String, String> names, boolean failed) {}

    private record Loading(CompletableFuture<Result> future, long startedAt) {}

    public static void configure(MinecraftServer server) {
        settings = new Settings(EconomyPaths.configDir(server).resolve("cache").resolve("item-names"),
                VersionCompat.minecraftVersion(), namespaces());
        LOADED.clear();
    }

    public static void clear() {
        settings = null;
        LOADED.clear();
    }

    public static void prefetch(ServerPlayer player) {
        names(clientLanguage(player));
    }

    public static @Nullable Map<String, String> names(ServerPlayer player) {
        return names(clientLanguage(player));
    }

    public static String clientLanguage(ServerPlayer player) {
        String language = player.clientInformation().language();
        return language == null ? "" : language.trim().toLowerCase(Locale.ROOT);
    }

    static @Nullable Map<String, String> names(String language) {
        Settings current = settings;
        if (current == null || !isLanguageCode(language) || language.equals("en_us")) return null;

        long now = System.currentTimeMillis();
        Loading loading = LOADED.compute(language, (key, existing) -> {
            if (existing != null) {
                Result done = existing.future().getNow(null);
                if (done == null || !done.failed() || now - existing.startedAt() < RETRY_AFTER_MILLIS) return existing;
            }
            return new Loading(CompletableFuture.supplyAsync(() -> load(current, key), EXECUTOR), now);
        });
        Result result = loading.future().getNow(null);
        return result == null || result.names().isEmpty() ? null : result.names();
    }

    static boolean isLanguageCode(String language) {
        return language != null && LANGUAGE_CODE.matcher(language).matches();
    }

    private static Result load(Settings settings, String language) {
        Map<String, String> names = new HashMap<>();
        boolean failed = false;
        try {
            names.putAll(vanillaNames(settings.cacheDir(), settings.version(), language, true));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            failed = true;
        } catch (Exception e) {
            failed = true;
            if (WARNED.add(language)) {
                LOGGER.warn("[EconomyCraft] Could not get Minecraft's {} item names, so search uses English names and item IDs for these players: {}",
                        language, e.toString());
            } else {
                LOGGER.debug("[EconomyCraft] Retrying {} item names failed: {}", language, e.toString());
            }
        }
        names.putAll(modNames(settings.namespaces(), language));
        return new Result(Map.copyOf(names), failed);
    }

    public static Map<String, String> vanillaNames(Path cacheDir, String version, String language, boolean download)
            throws IOException, InterruptedException {
        Path file = cacheDir.resolve(version).resolve(language + ".json");
        if (Files.isRegularFile(file)) {
            try {
                return parse(Files.readString(file, StandardCharsets.UTF_8));
            } catch (RuntimeException e) {
                LOGGER.warn("[EconomyCraft] Ignoring broken cached item names {}: {}", file, e.toString());
                Files.deleteIfExists(file);
            }
        }
        if (!download) return Map.of();

        JsonObject asset = assetObjects(version).getAsJsonObject("minecraft/lang/" + language + ".json");
        if (asset == null) return Map.of();

        String hash = asset.get("hash").getAsString().toLowerCase(Locale.ROOT);
        byte[] data = fetch(RESOURCES_URL + hash.substring(0, 2) + "/" + hash);
        if (!sha1(data).equals(hash)) {
            throw new IOException("checksum mismatch for minecraft/lang/" + language + ".json");
        }
        Map<String, String> names = parse(new String(data, StandardCharsets.UTF_8));

        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(temp, data);
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        LOGGER.info("[EconomyCraft] Downloaded Minecraft's {} item names for search to {}", language, file);
        return names;
    }

    private static synchronized JsonObject assetObjects(String version) throws IOException, InterruptedException {
        if (assetObjects != null && version.equals(assetObjectsVersion)) return assetObjects;

        String versionUrl = null;
        for (JsonElement element : fetchJson(MANIFEST_URL).getAsJsonArray("versions")) {
            JsonObject entry = element.getAsJsonObject();
            if (version.equals(entry.get("id").getAsString())) {
                versionUrl = entry.get("url").getAsString();
                break;
            }
        }
        if (versionUrl == null) throw new IOException("Minecraft " + version + " is not in Mojang's version list");

        String indexUrl = fetchJson(versionUrl).getAsJsonObject("assetIndex").get("url").getAsString();
        JsonObject objects = fetchJson(indexUrl).getAsJsonObject("objects");
        if (objects == null) throw new IOException("Mojang's asset index for " + version + " has no objects");
        assetObjectsVersion = version;
        assetObjects = objects;
        return objects;
    }

    private static JsonObject fetchJson(String url) throws IOException, InterruptedException {
        return JsonParser.parseString(new String(fetch(url), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static byte[] fetch(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("User-Agent", "EconomyCraft")
                .GET()
                .build();
        HttpResponse<byte[]> response = Http.CLIENT.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode() + " from " + url);
        return response.body();
    }

    private static String sha1(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<String, String> modNames(Set<String> namespaces, String language) {
        Map<String, String> names = new HashMap<>();
        ClassLoader loader = LocalizedItemNames.class.getClassLoader();
        for (String namespace : namespaces) {
            String path = "assets/" + namespace + "/lang/" + language + ".json";
            try {
                Enumeration<URL> files = loader.getResources(path);
                while (files.hasMoreElements()) {
                    URL url = files.nextElement();
                    try (InputStream in = url.openStream()) {
                        names.putAll(parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
                    } catch (Exception e) {
                        LOGGER.debug("[EconomyCraft] Skipping item names in {}: {}", url, e.toString());
                    }
                }
            } catch (IOException e) {
                LOGGER.debug("[EconomyCraft] Could not look up {}: {}", path, e.toString());
            }
        }
        return names;
    }

    private static Set<String> namespaces() {
        Set<String> namespaces = new TreeSet<>();
        for (Item item : BuiltInRegistries.ITEM) {
            IdentifierCompat.Id id = IdentifierCompat.wrap(BuiltInRegistries.ITEM.getKey(item));
            if (id != null) namespaces.add(id.namespace());
        }
        return namespaces;
    }

    static Map<String, String> parse(String json) {
        Map<String, String> names = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : JsonParser.parseString(json).getAsJsonObject().entrySet()) {
            JsonElement value = entry.getValue();
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                names.put(entry.getKey(), value.getAsString());
            }
        }
        return names;
    }

    public static String render(Component component, Map<String, String> names) {
        StringBuilder out = new StringBuilder();
        append(component, names, out);
        return out.toString();
    }

    private static void append(Component component, Map<String, String> names, StringBuilder out) {
        ComponentContents contents = component.getContents();
        if (contents instanceof TranslatableContents translatable) {
            String template = names.get(translatable.getKey());
            if (template == null) {
                String fallback = translatable.getFallback();
                template = Language.getInstance().getOrDefault(translatable.getKey(),
                        fallback != null ? fallback : translatable.getKey());
            }
            format(template, translatable.getArgs(), names, out);
        } else {
            contents.visit(text -> {
                out.append(text);
                return Optional.empty();
            });
        }
        for (Component sibling : component.getSiblings()) {
            append(sibling, names, out);
        }
    }

    private static void format(String template, Object[] args, Map<String, String> names, StringBuilder out) {
        Matcher matcher = FORMAT.matcher(template);
        int position = 0;
        int implicit = 0;
        while (matcher.find(position)) {
            out.append(template, position, matcher.start());
            String type = matcher.group(2);
            if (type.equals("%") && matcher.group(1) == null) {
                out.append('%');
            } else if (type.equals("s")) {
                int index = matcher.group(1) != null ? Integer.parseInt(matcher.group(1)) - 1 : implicit++;
                if (index >= 0 && index < args.length) {
                    Object arg = args[index];
                    if (arg instanceof Component nested) {
                        append(nested, names, out);
                    } else {
                        out.append(arg);
                    }
                }
            } else {
                out.append(matcher.group());
            }
            position = matcher.end();
        }
        out.append(template, position, template.length());
    }

    private static final class Http {
        private static final HttpClient CLIENT = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }
}

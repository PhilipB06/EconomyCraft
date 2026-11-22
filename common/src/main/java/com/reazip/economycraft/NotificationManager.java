package com.reazip.economycraft;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.reflect.TypeToken;
import com.mojang.logging.LogUtils;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.util.AsyncFileWriter;
import com.reazip.economycraft.util.EconomyPaths;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

public final class NotificationManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type TYPE = new TypeToken<Map<UUID, List<JsonElement>>>(){}.getType();

    private final MinecraftServer server;
    private final Path file;
    private final Map<UUID, List<JsonElement>> pending = new ConcurrentHashMap<>();
    private final AtomicBoolean dirty = new AtomicBoolean(false);

    public NotificationManager(MinecraftServer server) {
        this.server = server;
        this.file = EconomyPaths.dataDir(server).resolve("notifications.json");
        load();
    }

    @Deprecated
    public void notify(UUID player, String message) {
        deliver(player, new JsonPrimitive(message));
    }

    public void notifyTranslated(UUID player, String key, Object... args) {
        deliver(player, encode(key, args));
    }

    private void deliver(UUID player, JsonElement entry) {
        if (player == null) return;

        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online != null) {
            send(online, entry);
            return;
        }
        pending.computeIfAbsent(player, k -> new CopyOnWriteArrayList<>()).add(entry);
        dirty.set(true);
    }

    public void flush() {
        if (dirty.compareAndSet(true, false)) save();
    }

    public void sendPending(ServerPlayer player) {
        List<JsonElement> messages = pending.remove(player.getUUID());
        if (messages == null || messages.isEmpty()) return;
        for (JsonElement message : messages) send(player, message);
        save();
    }

    private void send(ServerPlayer player, JsonElement entry) {
        Component message = render(Translations.of(player), entry);
        if (message != null) player.sendSystemMessage(message);
    }

    public static JsonElement encode(String key, Object... args) {
        JsonObject entry = new JsonObject();
        entry.addProperty("key", key);
        JsonArray encoded = new JsonArray();
        for (Object arg : args) {
            if (arg instanceof Component component) {
                Component plain = Translations.plainName(component);
                if (plain.getContents() instanceof TranslatableContents contents && contents.getArgs().length == 0) {
                    JsonObject translated = new JsonObject();
                    translated.addProperty("translate", contents.getKey());
                    encoded.add(translated);
                } else {
                    encoded.add(plain.getString());
                }
            } else {
                encoded.add(String.valueOf(arg));
            }
        }
        entry.add("args", encoded);
        return entry;
    }

    public static @Nullable Component render(Translator t, JsonElement entry) {
        try {
            if (entry.isJsonPrimitive()) {
                return Component.literal(entry.getAsString()).withStyle(ChatFormatting.YELLOW);
            }
            JsonObject object = entry.getAsJsonObject();
            String key = object.get("key").getAsString();
            JsonArray encoded = object.has("args") ? object.getAsJsonArray("args") : new JsonArray();
            Object[] args = new Object[encoded.size()];
            for (int i = 0; i < args.length; i++) {
                JsonElement arg = encoded.get(i);
                args[i] = arg.isJsonObject()
                        ? Component.translatable(arg.getAsJsonObject().get("translate").getAsString())
                        : arg.getAsString();
            }
            return t.tr(key, args).withStyle(ChatFormatting.YELLOW);
        } catch (RuntimeException ex) {
            LOGGER.warn("[EconomyCraft] Skipping an unreadable notification: {}", entry);
            return null;
        }
    }

    private void load() {
        if (!Files.exists(file)) return;
        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            Map<UUID, List<JsonElement>> map = GSON.fromJson(json, TYPE);
            if (map != null) {
                for (var entry : map.entrySet()) {
                    if (entry.getValue() != null && !entry.getValue().isEmpty()) {
                        pending.put(entry.getKey(), new CopyOnWriteArrayList<>(entry.getValue()));
                    }
                }
            }
        } catch (Exception ex) {
            LOGGER.error("[EconomyCraft] Failed to load {}", file, ex);
        }
    }

    private void save() {
        AsyncFileWriter.writeAsync(file, GSON.toJson(new HashMap<>(pending), TYPE));
    }
}

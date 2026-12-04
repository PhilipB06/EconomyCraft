package com.reazip.economycraft.sell;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.reazip.economycraft.util.AsyncFileWriter;
import com.reazip.economycraft.util.EconomyPaths;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SellSettings {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String SELL_ON_CLOSE = "sell_on_close";

    private final Path file;
    private final Set<UUID> sellOnClose = ConcurrentHashMap.newKeySet();

    public SellSettings(MinecraftServer server) {
        this.file = EconomyPaths.dataDir(server).resolve("sell_settings.json");
        load();
    }

    public boolean sellsOnClose(UUID player) {
        return sellOnClose.contains(player);
    }

    public void setSellOnClose(UUID player, boolean on) {
        if (on ? sellOnClose.add(player) : sellOnClose.remove(player)) save();
    }

    public void removePlayer(UUID player) {
        if (sellOnClose.remove(player)) save();
    }

    private void load() {
        if (Files.notExists(file)) return;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) return;
            for (Map.Entry<String, JsonElement> e : parsed.getAsJsonObject().entrySet()) {
                try {
                    UUID id = UUID.fromString(e.getKey());
                    JsonObject obj = e.getValue().getAsJsonObject();
                    if (obj.has(SELL_ON_CLOSE) && obj.get(SELL_ON_CLOSE).getAsBoolean()) sellOnClose.add(id);
                } catch (RuntimeException ex) {
                    LOGGER.error("[EconomyCraft] Dropping an unreadable sell settings entry '{}'", e.getKey(), ex);
                }
            }
        } catch (Exception ex) {
            LOGGER.error("[EconomyCraft] Failed to load {}", file, ex);
        }
    }

    private void save() {
        JsonObject root = new JsonObject();
        for (UUID id : sellOnClose) {
            JsonObject obj = new JsonObject();
            obj.addProperty(SELL_ON_CLOSE, true);
            root.add(id.toString(), obj);
        }
        AsyncFileWriter.writeAsync(file, GSON.toJson(root));
    }
}

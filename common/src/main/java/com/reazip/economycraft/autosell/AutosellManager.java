package com.reazip.economycraft.autosell;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.EconomyManager;
import com.reazip.economycraft.EconomySources;
import com.reazip.economycraft.PriceRegistry;
import com.reazip.economycraft.PriceRegistry.PriceEntry;
import com.reazip.economycraft.SellService;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.sell.SaleSummary;
import com.reazip.economycraft.util.AsyncFileWriter;
import com.reazip.economycraft.util.ChatCompat;
import com.reazip.economycraft.util.EconomyPaths;
import com.reazip.economycraft.util.EconomyPermissions;
import com.reazip.economycraft.util.EconomyPermissions.Nodes;
import com.reazip.economycraft.util.EconomySounds;
import com.reazip.economycraft.util.TransactionItems;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class AutosellManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final int INTERVAL_TICKS = 20;

    private final MinecraftServer server;
    private final Path file;
    private final Map<UUID, Settings> settings = new ConcurrentHashMap<>();
    private final Map<UUID, Map<Item, Integer>> pickedUp = new HashMap<>();
    private final Map<String, Item> itemsByKey = new HashMap<>();
    private final Set<UUID> limitNotified = new HashSet<>();
    private final Set<UUID> balanceNotified = new HashSet<>();

    private record Settings(boolean enabled, List<String> items) {
        static final Settings DEFAULT = new Settings(true, List.of());
    }

    public AutosellManager(MinecraftServer server) {
        this.server = server;
        this.file = EconomyPaths.dataDir(server).resolve("autosell.json");
        load();
    }

    public static boolean isAvailable() {
        EconomyConfig config = EconomyConfig.get();
        return config.selling.enabled && config.autosell.enabled;
    }

    public static int maxItems() {
        return Math.clamp(EconomyConfig.get().autosell.maxItems, EconomyConfig.MIN_AUTOSELL_ITEMS, EconomyConfig.MAX_AUTOSELL_ITEMS);
    }

    public boolean isEnabled(UUID player) {
        return settingsOf(player).enabled();
    }

    public List<String> items(UUID player) {
        return settingsOf(player).items();
    }

    public List<String> activeItems(UUID player, int max) {
        List<String> items = items(player);
        return items.size() <= max ? items : items.subList(0, max);
    }

    public void setEnabled(UUID player, boolean enabled) {
        update(player, new Settings(enabled, items(player)));
    }

    public boolean add(UUID player, String key) {
        List<String> items = items(player);
        if (key == null || items.contains(key) || items.size() >= maxItems()) return false;
        List<String> next = new ArrayList<>(items);
        next.add(key);
        update(player, new Settings(isEnabled(player), List.copyOf(next)));
        return true;
    }

    public void remove(UUID player, String key) {
        List<String> next = new ArrayList<>(items(player));
        if (!next.remove(key)) return;
        update(player, new Settings(isEnabled(player), List.copyOf(next)));
    }

    public void removePlayer(UUID player) {
        pickedUp.remove(player);
        limitNotified.remove(player);
        balanceNotified.remove(player);
        if (settings.remove(player) != null) save();
    }

    public static @Nullable String keyOf(PriceRegistry prices, ItemStack stack) {
        PriceEntry entry = prices.resolve(stack);
        if (entry == null || SellService.sellableUnitSell(prices, stack) == null) return null;
        return entry.key();
    }

    public static ItemStack prototype(PriceRegistry prices, String key) {
        PriceEntry entry = prices.findByKey(key);
        if (entry == null) entry = prices.findRemovedByKey(key);
        if (entry != null) {
            ItemStack stack = prices.createPrototype(entry);
            if (!stack.isEmpty()) return stack;
        }
        Item item = TransactionItems.resolve(key);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    public static @Nullable Long unitSell(PriceRegistry prices, String key, ItemStack prototype) {
        if (prototype.isEmpty()) return null;
        PriceEntry entry = prices.resolve(prototype);
        if (entry == null || !key.equals(entry.key())) return null;
        return SellService.sellableUnitSell(prices, prototype);
    }

    private Settings settingsOf(UUID player) {
        return settings.getOrDefault(player, Settings.DEFAULT);
    }

    private void update(UUID player, Settings next) {
        if (next.equals(Settings.DEFAULT)) {
            settings.remove(player);
        } else {
            settings.put(player, next);
        }
        save();
    }

    public void tick(EconomyManager eco) {
        if (!isAvailable()) {
            pickedUp.clear();
            return;
        }
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            online.add(player.getUUID());
            try {
                tickPlayer(player, eco);
            } catch (Exception e) {
                LOGGER.error("[EconomyCraft] Autosell failed for {}", player.getName().getString(), e);
            }
        }
        pickedUp.keySet().retainAll(online);
        limitNotified.retainAll(online);
        balanceNotified.retainAll(online);
    }

    private void tickPlayer(ServerPlayer player, EconomyManager eco) {
        UUID id = player.getUUID();
        List<String> keys = activeItems(id, maxItems());
        if (!isEnabled(id) || keys.isEmpty()) {
            pickedUp.remove(id);
            return;
        }

        PriceRegistry prices = eco.getPrices();
        ServerStatsCounter stats = player.getStats();
        Map<Item, Integer> previous = pickedUp.get(id);
        Map<Item, Integer> current = new HashMap<>();
        Set<Item> fresh = new HashSet<>();
        for (String key : keys) {
            Item item = trackedItem(prices, key);
            if (item == null || current.containsKey(item)) continue;
            int total = stats.getValue(Stats.ITEM_PICKED_UP.get(item));
            current.put(item, total);
            Integer before = previous == null ? null : previous.get(item);
            if (before != null && total > before) fresh.add(item);
        }
        pickedUp.put(id, current);

        if (fresh.isEmpty()) return;
        if (!EconomyPermissions.checkCommand(player, Nodes.COMMAND_AUTOSELL)) return;
        sell(player, eco, Set.copyOf(keys), fresh);
    }

    public void sellCarried(ServerPlayer player, EconomyManager eco, Collection<String> keys) {
        UUID id = player.getUUID();
        if (!isAvailable() || !isEnabled(id)) return;
        Set<String> active = new HashSet<>(activeItems(id, maxItems()));
        active.retainAll(keys);
        if (active.isEmpty()) return;
        if (!EconomyPermissions.checkCommand(player, Nodes.COMMAND_AUTOSELL)) return;
        sell(player, eco, active, null);
    }

    private @Nullable Item trackedItem(PriceRegistry prices, String key) {
        Item cached = itemsByKey.get(key);
        if (cached != null) return cached;
        ItemStack stack = prototype(prices, key);
        if (stack.isEmpty()) return null;
        itemsByKey.put(key, stack.getItem());
        return stack.getItem();
    }

    private static final class Sale {
        final SaleSummary summary = new SaleSummary();
        boolean limitBlocked;
        boolean balanceBlocked;
    }

    private void sell(ServerPlayer player, EconomyManager eco, Set<String> keys, @Nullable Set<Item> items) {
        PriceRegistry prices = eco.getPrices();
        Inventory inv = player.getInventory();
        Sale sale = new Sale();
        for (int i = 0; i <= Inventory.INVENTORY_SIZE; i++) {
            boolean offhand = i == Inventory.INVENTORY_SIZE;
            ItemStack stack = offhand ? player.getOffhandItem() : inv.getItem(i);
            if (stack.isEmpty() || (items != null && !items.contains(stack.getItem()))) continue;
            PriceEntry entry = prices.resolve(stack);
            if (entry == null || !keys.contains(entry.key())) continue;
            Long unitSell = SellService.sellableUnitSell(prices, stack);
            if (unitSell == null) continue;

            sellStack(player, eco, stack, stack.getCount(), unitSell, sale);
            if (stack.isEmpty()) {
                if (offhand) {
                    player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                } else {
                    inv.setItem(i, ItemStack.EMPTY);
                }
            }
        }
        report(player, eco, sale);
    }

    private void sellStack(ServerPlayer player, EconomyManager eco, ItemStack stack, int amount, long unitSell, Sale sale) {
        UUID id = player.getUUID();
        ItemStack shown = stack.copyWithCount(1);
        String name = stack.getHoverName().getString();
        String itemKey = TransactionItems.keyOf(stack);

        SellService.SaleSplit split = SellService.sellHandWithRouting(eco, player, stack, amount, unitSell);
        sale.summary.add(shown, split.orderGiven(), split.orderPayout());

        int allowed = split.serverRemaining();
        if (allowed > 0) {
            boolean limited = EconomyConfig.get().selling.dailyLimit > 0;
            if (limited) {
                long fit = eco.getDailySellRemaining(id) / unitSell;
                if (fit < allowed) {
                    sale.limitBlocked = true;
                    allowed = (int) fit;
                }
            }
            long room = Math.max(0, EconomyManager.maxBalance() - eco.getBalance(id, true));
            if (room / unitSell < allowed) {
                sale.balanceBlocked = true;
                allowed = (int) (room / unitSell);
            }
            if (allowed > 0) {
                long value = unitSell * allowed;
                var result = eco.addMoney(id, value, EconomySources.SHOP_SALE, EconomyCraft.describeItem(allowed, name), itemKey);
                if (result.successful()) {
                    if (limited) eco.recordDailySell(id, value);
                    stack.shrink(allowed);
                    sale.summary.add(shown, allowed, value);
                } else {
                    sale.balanceBlocked = true;
                }
            }
        }

    }

    private void report(ServerPlayer player, EconomyManager eco, Sale sale) {
        UUID id = player.getUUID();
        Translator t = Translations.of(player);
        int sold = sale.summary.count();
        if (sold > 0) {
            ChatCompat.sendPopup(player, sale.summary.message(t));
        }

        if (!sale.limitBlocked) {
            if (sold > 0) limitNotified.remove(id);
        } else if (limitNotified.add(id)) {
            EconomySounds.failure(player);
            player.sendSystemMessage(AutosellTexts.limitReached(t, eco.millisUntilSellReset(id)));
        }

        if (!sale.balanceBlocked) {
            if (sold > 0) balanceNotified.remove(id);
        } else if (balanceNotified.add(id)) {
            EconomySounds.failure(player);
            player.sendSystemMessage(AutosellTexts.balanceFull(t));
        }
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
                    boolean enabled = !obj.has("enabled") || obj.get("enabled").getAsBoolean();
                    List<String> items = new ArrayList<>();
                    if (obj.has("items")) {
                        for (JsonElement item : obj.getAsJsonArray("items")) {
                            String key = item.getAsString();
                            if (!items.contains(key)) items.add(key);
                        }
                    }
                    Settings loaded = new Settings(enabled, List.copyOf(items));
                    if (!loaded.equals(Settings.DEFAULT)) settings.put(id, loaded);
                } catch (RuntimeException ex) {
                    LOGGER.error("[EconomyCraft] Dropping an unreadable autosell entry '{}'", e.getKey(), ex);
                }
            }
        } catch (Exception ex) {
            LOGGER.error("[EconomyCraft] Failed to load {}", file, ex);
        }
    }

    private void save() {
        JsonObject root = new JsonObject();
        for (Map.Entry<UUID, Settings> e : settings.entrySet()) {
            JsonObject obj = new JsonObject();
            obj.addProperty("enabled", e.getValue().enabled());
            JsonArray items = new JsonArray();
            for (String key : e.getValue().items()) items.add(key);
            obj.add("items", items);
            root.add(e.getKey().toString(), obj);
        }
        AsyncFileWriter.writeAsync(file, GSON.toJson(root));
    }
}

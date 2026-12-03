package com.reazip.economycraft.orders;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.util.AsyncFileWriter;
import com.reazip.economycraft.util.EconomyPaths;
import com.reazip.economycraft.util.ExpirationUtil;
import com.reazip.economycraft.util.PlayerLimitOverrides;
import com.reazip.economycraft.util.SequentialIdAllocator;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Inventory;
import org.slf4j.Logger;

import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class OrderManager {
    public static final int MAX_AMOUNT = Integer.MAX_VALUE;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new Gson();
    private final MinecraftServer server;
    private final Path file;
    private final Map<Integer, OrderRequest> requests = new ConcurrentHashMap<>();
    private final PlayerLimitOverrides limitOverrides = new PlayerLimitOverrides();
    private final List<Runnable> listeners = new ArrayList<>();
    private int nextId = 1;

    public OrderManager(MinecraftServer server) {
        this.server = server;
        this.file = EconomyPaths.dataDir(server).resolve("orders.json");
        load();
    }

    public List<OrderRequest> getRequests() {
        List<OrderRequest> out = new ArrayList<>(requests.values());
        out.sort((a, b) -> Integer.compare(b.id, a.id));
        return out;
    }

    public OrderRequest getRequest(int id) {
        return requests.get(id);
    }

    public void addRequest(OrderRequest r) {
        r.id = SequentialIdAllocator.nextId(nextId, requests, LOGGER, "Order request");
        nextId = SequentialIdAllocator.advance(r.id);
        putAndPersist(r);
    }

    public OrderRequest removeRequest(int id) {
        return removeRequest(id, true);
    }

    OrderRequest removeRequest(int id, boolean persist) {
        OrderRequest r = requests.remove(id);
        if (r != null) {
            notifyListeners();
            if (persist) save();
        }
        return r;
    }

    public int removeAllFor(UUID player) {
        int removed = 0;
        for (OrderRequest request : getRequests()) {
            if (player.equals(request.requester) && requests.remove(request.id) != null) removed++;
        }
        limitOverrides.set(player, null);
        if (removed > 0) notifyListeners();
        save();
        return removed;
    }

    private void putAndPersist(OrderRequest request) {
        requests.put(request.id, request);
        notifyListeners();
        save();
    }

    public void markChanged() {
        notifyListeners();
        save();
    }

    public enum ClaimStatus { OK, ORDER_GONE, INVALID_AMOUNT, MIN_AMOUNT_REQUIRED, NOT_ENOUGH_ITEMS }

    public record ClaimResult(ClaimStatus status, OrderRequest order, int given, long payment, long escrowUsed, boolean exhausted) {
        public boolean success() {
            return status == ClaimStatus.OK;
        }
    }

    public ClaimResult claim(int id, int requestedAmount, int held, boolean clampToHeld) {
        OrderRequest order = requests.get(id);
        if (order == null) {
            return new ClaimResult(ClaimStatus.ORDER_GONE, null, 0, 0, 0, false);
        }

        int give = requestedAmount <= 0 ? order.amount : Math.min(requestedAmount, order.amount);
        if (clampToHeld) {
            give = Math.min(give, held);
        }
        if (give <= 0) {
            return new ClaimResult(ClaimStatus.INVALID_AMOUNT, order, 0, 0, 0, false);
        }
        if (give < minFill(order)) {
            return new ClaimResult(ClaimStatus.MIN_AMOUNT_REQUIRED, order, 0, 0, 0, false);
        }
        if (!clampToHeld && held < give) {
            return new ClaimResult(ClaimStatus.NOT_ENOUGH_ITEMS, order, 0, 0, 0, false);
        }

        long payment = partialPayment(order, give);
        long escrowUsed = Math.min(payment, Math.max(0, order.escrow));

        order.amount -= give;
        order.price -= payment;
        order.escrow -= escrowUsed;
        boolean exhausted = order.amount <= 0;
        if (exhausted) requests.remove(id);

        return new ClaimResult(ClaimStatus.OK, order, give, payment, escrowUsed, exhausted);
    }

    public void rollbackClaim(OrderRequest order, int give, long payment, long escrowUsed, boolean exhausted) {
        requests.compute(order.id, (key, existing) -> {
            if (existing == null && !exhausted) {
                return null;
            }
            OrderRequest target = existing != null ? existing : order;
            target.amount += give;
            target.price += payment;
            target.escrow += escrowUsed;
            return target;
        });
    }

    static long partialPayment(OrderRequest order, int give) {
        if (order == null || order.amount <= 0 || give <= 0) return 0;
        if (give >= order.amount) return order.price;
        if (order.price <= 0) return 0;
        return BigInteger.valueOf(order.price).multiply(BigInteger.valueOf(give))
                .divide(BigInteger.valueOf(order.amount)).longValue();
    }

    public static int minFill(OrderRequest order) {
        if (order.amount <= 1) return 1;
        if (order.price <= 0) return order.amount;
        long paying = order.amount / order.price + (order.amount % order.price == 0 ? 0 : 1);
        return (int) Math.min(order.amount, paying);
    }

    public static long minPrice(int maxStackSize, int amount) {
        int perFill = Inventory.INVENTORY_SIZE * Math.max(1, maxStackSize);
        return Math.max(1, amount / perFill + (amount % perFill == 0 ? 0 : 1));
    }

    public static long rewardPerItem(long reward, int amount) {
        return amount <= 0 ? 0 : Math.round((double) reward / amount);
    }

    public int countActive(UUID player) {
        int count = 0;
        for (OrderRequest r : requests.values()) {
            if (player.equals(r.requester)) count++;
        }
        return count;
    }

    public Integer getLimitOverride(UUID player) {
        return limitOverrides.get(player);
    }

    public void setLimitOverride(UUID player, Integer limit) {
        limitOverrides.set(player, limit);
        save();
    }

    public int getEffectiveLimit(UUID player) {
        return limitOverrides.effectiveLimit(player, EconomyConfig.get().orders.maxActivePerPlayer);
    }

    public boolean hasReachedLimit(UUID player) {
        return limitOverrides.hasReachedLimit(player, countActive(player), EconomyConfig.get().orders.maxActivePerPlayer);
    }

    public void load() {
        if (Files.exists(file)) {
            try {
                String json = Files.readString(file);
                JsonObject root = GSON.fromJson(json, JsonObject.class);
                if (root == null) return;

                if (root.has("nextId")) {
                    nextId = root.get("nextId").getAsInt();
                }
                JsonArray savedRequests = root.has("requests")
                        ? root.getAsJsonArray("requests")
                        : new JsonArray();
                long now = System.currentTimeMillis();
                boolean migrated = false;
                for (var el : savedRequests) {
                    try {
                        OrderRequest r = OrderRequest.load(el.getAsJsonObject(), server.registryAccess());
                        if (r.item == null || r.item.isEmpty()) {
                            LOGGER.error("[EconomyCraft] Dropping order request {} with an unreadable item in {}", r.id, file);
                            continue;
                        }
                        if (r.requester == null) {
                            LOGGER.error("[EconomyCraft] Dropping order request {} with no requester in {}", r.id, file);
                            continue;
                        }
                        if (r.createdAt <= 0) {
                            r.createdAt = now;
                            r.expiresAt = ExpirationUtil.expiresAt(now, EconomyConfig.get().orders.expirationHours);
                            migrated = true;
                        }
                        requests.put(r.id, r);
                        if (r.id >= nextId) nextId = SequentialIdAllocator.advance(r.id);
                    } catch (Exception ex) {
                        LOGGER.error("[EconomyCraft] Dropping an unreadable order request in {}", file, ex);
                    }
                }
                limitOverrides.loadFrom(root);
                if (migrated) save();
            } catch (Exception ex) {
                LOGGER.error("[EconomyCraft] Failed to load {}", file, ex);
            }
        }
    }

    public void save() {
        JsonObject root = new JsonObject();
        root.addProperty("nextId", nextId);
        JsonArray reqArr = new JsonArray();
        for (OrderRequest r : requests.values()) {
            reqArr.add(r.save(server.registryAccess()));
        }
        root.add("requests", reqArr);
        limitOverrides.saveTo(root);
        AsyncFileWriter.writeAsync(file, GSON.toJson(root));
    }

    public void addListener(Runnable run) {
        listeners.add(run);
    }

    public void removeListener(Runnable run) {
        listeners.remove(run);
    }

    private void notifyListeners() {
        for (Runnable r : new ArrayList<>(listeners)) {
            r.run();
        }
    }
}

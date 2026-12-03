package com.reazip.economycraft;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import com.reazip.economycraft.util.EconomyPaths;
import com.reazip.economycraft.util.IdentifierCompat;
import com.reazip.economycraft.util.ItemSearch;
import com.reazip.economycraft.util.ItemsCompat;
import com.reazip.economycraft.util.MoneyMath;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.function.Predicate;

public final class PriceRegistry {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String DEFAULT_RESOURCE_PATH = "/assets/economycraft/prices.json";
    private static final String CATEGORY_OVERRIDES_KEY = "_categories";
    public static final String MISC = "misc";
    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .create();
    private final Path file;
    private final HolderLookup.Provider registryAccess;
    private final Map<IdentifierCompat.Id, List<PriceEntry>> prices = new LinkedHashMap<>();
    private final Map<String, CategorySettings> categorySettings = new LinkedHashMap<>();
    private final List<PriceEntry> removedEntries = new ArrayList<>();
    private JsonObject bundledDefaults;

    public PriceRegistry(MinecraftServer server) {
        this.file = EconomyPaths.configDir(server).resolve("prices.json");
        this.registryAccess = server.registryAccess();

        if (Files.notExists(this.file)) {
            createFromBundledDefault();
        } else {
            mergeNewDefaultsFromBundledDefault();
        }
        addMissingModdedItems();
        ensureMiscCategorySettings();

        reload();
    }

    public void reload() {
        this.prices.clear();
        this.categorySettings.clear();
        this.categorySettings.put(MISC, new CategorySettings(null, null, null, false, true));
        this.removedEntries.clear();

        if (Files.notExists(file)) {
            LOGGER.warn("[EconomyCraft] prices.json not found at {} (prices map will be empty).", file);
            return;
        }

        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject root = GSON.fromJson(json, JsonObject.class);
            if (root == null) return;
            loadCategorySettings(root);

            int entryCount = 0;
            int invalidCustomItemCount = 0;
            List<String> missingItems = new ArrayList<>();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                String key = e.getKey();
                if (CATEGORY_OVERRIDES_KEY.equals(key)) continue;
                String baseKeyStr = key;
                int hashIdx = key.indexOf('#');
                if (hashIdx >= 0) {
                    baseKeyStr = key.substring(0, hashIdx);
                }

                IdentifierCompat.Id id = IdentifierCompat.tryParse(baseKeyStr);
                if (id == null) {
                    LOGGER.warn("[EconomyCraft] Invalid item id in prices.json: {}", key);
                    continue;
                }

                JsonElement el = e.getValue();
                if (el == null || !el.isJsonObject()) {
                    LOGGER.warn("[EconomyCraft] Invalid entry for {} (expected object).", key);
                    continue;
                }
                JsonObject obj = el.getAsJsonObject();

                boolean removed = isRemoved(obj);
                if (removed) {
                    obj = removedEntryData(key, obj);
                    if (obj == null) continue;
                }

                boolean isRealItem = IdentifierCompat.registryContainsKey(BuiltInRegistries.ITEM, id);
                boolean isVirtual = isVirtualPriceId(id);
                if (!isRealItem && !isVirtual) {
                    if (!removed) missingItems.add(key);
                    continue;
                }

                ItemStack customItem = null;
                if (obj.has("components")) {
                    if (!isRealItem) {
                        if (removed) continue;
                        LOGGER.warn("[EconomyCraft] Price entry '{}' has 'components' but '{}' is not a real item; skipping.", key, id.asString());
                        invalidCustomItemCount++;
                        continue;
                    }
                    customItem = decodeComponents(key, id, obj.get("components"));
                    if (customItem == null || customItem.isEmpty()) {
                        if (!removed) invalidCustomItemCount++;
                        continue;
                    }
                }

                String category = getString(obj);
                int stack = getInt(obj);
                long unitBuy = getLong(obj, "unit_buy");
                long unitSell = getLong(obj, "unit_sell");
                boolean dynamicPriceEnabled = getBoolean(obj, "dynamic_price_enabled", true);

                PriceEntry entry = new PriceEntry(key, id, category, stack, unitBuy, unitSell, customItem, dynamicPriceEnabled);
                if (removed) {
                    removedEntries.add(entry);
                    continue;
                }
                prices.computeIfAbsent(id, k -> new ArrayList<>()).add(entry);
                entryCount++;
            }

            if (!missingItems.isEmpty()) {
                List<String> shown = missingItems.size() > 10 ? missingItems.subList(0, 10) : missingItems;
                String more = missingItems.size() > shown.size() ? " and " + (missingItems.size() - shown.size()) + " more" : "";
                LOGGER.warn("[EconomyCraft] Skipped {} price entries whose item is not present on this server: {}{}",
                        missingItems.size(), String.join(", ", shown), more);
            }
            if (invalidCustomItemCount > 0) {
                LOGGER.warn("[EconomyCraft] Skipped {} price entries with an invalid 'components' payload.", invalidCustomItemCount);
            }

            LOGGER.info("[EconomyCraft] Loaded {} price entries from {}", entryCount, file);
        } catch (Exception ex) {
            LOGGER.error("[EconomyCraft] Failed to load prices.json from {}", file, ex);
        }
    }

    public PriceEntry resolve(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;

        for (IdentifierCompat.Id key : resolvePriceKeys(stack)) {
            List<PriceEntry> candidates = prices.get(key);
            if (candidates == null) continue;

            PriceEntry custom = findCustomMatch(candidates, stack);
            if (custom != null) return custom;
            for (PriceEntry p : candidates) {
                if (p.customItem() == null) return p;
            }
        }
        return null;
    }

    /** Creates a detached representative stack for internal display and API snapshots. */
    public ItemStack createPrototype(PriceEntry entry) {
        if (entry == null) return ItemStack.EMPTY;
        if (entry.customItem() != null) return entry.customItem().copy();

        Optional<?> item = IdentifierCompat.registryGetOptional(BuiltInRegistries.ITEM, entry.id());
        if (item.isPresent()) {
            Item resolved = resolveItemValue(item.get());
            return resolved == null || resolved == Items.AIR ? ItemStack.EMPTY : new ItemStack(resolved);
        }

        String path = entry.id().path();
        return path.startsWith("enchanted_book_")
                ? createEnchantedBookPrototype(entry.id())
                : createPotionPrototype(entry.id());
    }

    private ItemStack createEnchantedBookPrototype(IdentifierCompat.Id key) {
        String suffix = key.path().substring("enchanted_book_".length());
        int lastUnderscore = suffix.lastIndexOf('_');
        if (lastUnderscore <= 0 || lastUnderscore >= suffix.length() - 1) return ItemStack.EMPTY;

        String enchantPath = suffix.substring(0, lastUnderscore);
        int level;
        try {
            level = Integer.parseInt(suffix.substring(lastUnderscore + 1));
        } catch (NumberFormatException ignored) {
            return ItemStack.EMPTY;
        }
        if (enchantPath.equals("curse_of_binding")) enchantPath = "binding_curse";
        else if (enchantPath.equals("curse_of_vanishing")) enchantPath = "vanishing_curse";

        IdentifierCompat.Id enchantId = IdentifierCompat.fromNamespaceAndPath(key.namespace(), enchantPath);
        ResourceKey<Enchantment> resourceKey = enchantId == null
                ? null : IdentifierCompat.createResourceKey(Registries.ENCHANTMENT, enchantId);
        if (resourceKey == null) return ItemStack.EMPTY;

        HolderLookup.RegistryLookup<Enchantment> lookup = registryAccess.lookupOrThrow(Registries.ENCHANTMENT);
        Optional<Holder.Reference<Enchantment>> holder = lookup.get(resourceKey);
        if (holder.isEmpty()) return ItemStack.EMPTY;

        ItemStack stack = new ItemStack(Items.ENCHANTED_BOOK);
        ItemEnchantments.Mutable enchantments = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        enchantments.set(holder.get(), level);
        stack.set(DataComponents.STORED_ENCHANTMENTS, enchantments.toImmutable());
        return stack;
    }

    private static ItemStack createPotionPrototype(IdentifierCompat.Id key) {
        String path = key.path();
        Item baseItem = Items.POTION;
        String working = path;
        if (path.startsWith("splash_")) {
            baseItem = Items.SPLASH_POTION;
            working = path.substring("splash_".length());
        } else if (path.startsWith("lingering_")) {
            baseItem = Items.LINGERING_POTION;
            working = path.substring("lingering_".length());
        } else if (path.startsWith("arrow_of_")) {
            baseItem = Items.TIPPED_ARROW;
            working = path.substring("arrow_of_".length());
        }
        if (working.startsWith("potion_of_")) working = working.substring("potion_of_".length());
        if (working.endsWith("_splash_potion")) {
            baseItem = Items.SPLASH_POTION;
            working = working.substring(0, working.length() - "_splash_potion".length());
        } else if (working.endsWith("_lingering_potion")) {
            baseItem = Items.LINGERING_POTION;
            working = working.substring(0, working.length() - "_lingering_potion".length());
        } else if (working.endsWith("_potion")) {
            working = working.substring(0, working.length() - "_potion".length());
        }

        String potionPath;
        if (working.equals("water_bottle") || working.equals("water")) {
            potionPath = "water";
        } else {
            String effect = working;
            String strength = "";
            if (effect.endsWith("_extended")) {
                effect = effect.substring(0, effect.length() - "_extended".length());
                strength = "long_";
            } else if (effect.endsWith("_2")) {
                effect = effect.substring(0, effect.length() - 2);
                strength = "strong_";
            } else if (effect.endsWith("_1")) {
                effect = effect.substring(0, effect.length() - 2);
            }
            if (effect.equals("the_turtle_master")) effect = "turtle_master";
            potionPath = strength + effect;
        }

        IdentifierCompat.Id potionId = IdentifierCompat.fromNamespaceAndPath(key.namespace(), potionPath);
        if (potionId == null) return ItemStack.EMPTY;
        Optional<?> potion = IdentifierCompat.registryGetOptional(BuiltInRegistries.POTION, potionId);
        if (potion.isEmpty()) return ItemStack.EMPTY;
        Holder<Potion> holder = resolvePotionHolder(potion.get());
        return holder == null ? ItemStack.EMPTY : PotionContents.createItemStack(baseItem, holder);
    }

    private static Item resolveItemValue(Object value) {
        if (value instanceof Item item) return item;
        if (value instanceof Holder<?> holder && holder.value() instanceof Item item) return item;
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Holder<Potion> resolvePotionHolder(Object value) {
        if (value instanceof Potion potion) return BuiltInRegistries.POTION.wrapAsHolder(potion);
        if (value instanceof Holder<?> holder && holder.value() instanceof Potion) return (Holder<Potion>) holder;
        return null;
    }

    public boolean matches(ItemStack stack, PriceEntry expected) {
        if (stack == null || stack.isEmpty() || expected == null) return false;
        if (expected.customItem() != null) {
            return ItemStack.isSameItemSameComponents(stack, expected.customItem());
        }
        if (stack.is(Items.ENCHANTED_BOOK) && storedEnchantments(stack).size() > 1) return false;
        for (IdentifierCompat.Id key : resolvePriceKeys(stack)) {
            if (!key.equals(expected.id())) continue;
            List<PriceEntry> candidates = prices.get(key);
            return candidates != null && findCustomMatch(candidates, stack) == null;
        }
        return false;
    }

    @Nullable
    private static PriceEntry findCustomMatch(List<PriceEntry> candidates, ItemStack stack) {
        for (PriceEntry p : candidates) {
            if (p.customItem() != null && ItemStack.isSameItemSameComponents(stack, p.customItem())) return p;
        }
        return null;
    }

    private ItemStack decodeComponents(String key, IdentifierCompat.Id id, JsonElement el) {
        Optional<Item> item = IdentifierCompat.registryGetOptional(BuiltInRegistries.ITEM, id);
        if (item.isEmpty()) return null;

        try {
            DataComponentPatch patch = DataComponentPatch.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registryAccess), el)
                    .resultOrPartial(err -> LOGGER.warn("[EconomyCraft] Could not decode 'components' for price entry '{}': {}", key, err))
                    .orElse(null);
            if (patch == null) return null;

            ItemStack stack = new ItemStack(item.get(), 1);
            stack.applyComponents(patch);
            return stack;
        } catch (Exception ex) {
            LOGGER.warn("[EconomyCraft] Could not decode 'components' for price entry '{}': {}", key, ex.toString());
            return null;
        }
    }

    public Long getUnitSell(ItemStack stack, PriceEntry p) {
        if (p == null || p.unitSell() <= 0) return null;
        if (p.customItem() != null) return p.unitSell();
        long total;
        try {
            total = stack.is(Items.ENCHANTED_BOOK)
                    ? Math.max(p.unitSell(), enchantmentSellValue(storedEnchantments(stack)))
                    : Math.addExact(p.unitSell(), enchantmentSellValue(stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY)));
        } catch (ArithmeticException ex) {
            return null;
        }
        if (isDamaged(stack)) total = scaleByDurability(total, stack);
        return total > 0 ? total : null;
    }

    private static ItemEnchantments storedEnchantments(ItemStack stack) {
        return stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
    }

    private long enchantmentSellValue(ItemEnchantments enchantments) {
        long sum = 0;
        for (Object2IntMap.Entry<Holder<Enchantment>> e : enchantments.entrySet()) {
            sum = Math.addExact(sum, enchantmentUnitSell(e.getKey(), e.getIntValue()));
        }
        return sum;
    }

    private long enchantmentUnitSell(Holder<Enchantment> holder, int level) {
        for (IdentifierCompat.Id key : enchantedBookKeys(holder, level)) {
            List<PriceEntry> candidates = prices.get(key);
            if (candidates == null) continue;
            for (PriceEntry p : candidates) {
                if (p.customItem() == null && p.unitSell() > 0) return p.unitSell();
            }
        }
        return 0;
    }

    private static long scaleByDurability(long unit, ItemStack stack) {
        long max = stack.getMaxDamage();
        if (max <= 0) return unit;
        long remaining = Math.max(0, max - stack.getDamageValue());
        return MoneyMath.scale(unit, remaining, max);
    }

    public boolean isDamaged(ItemStack stack) {
        return stack != null && stack.isDamageableItem() && stack.getDamageValue() > 0;
    }

    public boolean isSellBlockedByContents(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ItemContainerContents container = stack.get(DataComponents.CONTAINER);
        if (container != null && container.nonEmptyItems().iterator().hasNext()) return true;
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        return bundle != null && !bundle.isEmpty();
    }

    private static final Predicate<PriceEntry> ANY = p -> true;

    private boolean isBuyable(PriceEntry entry) {
        return entry.unitBuy() > 0 && isCategoryEnabled(entry.category());
    }

    public boolean isBuyable(ItemStack stack, PriceEntry entry) {
        return EconomyConfig.get().shop.enabled && isBuyable(entry)
                && ItemStack.isSameItemSameComponents(stack, createPrototype(entry));
    }

    public Set<String> buyCategories() {
        Set<String> out = new LinkedHashSet<>();
        for (PriceEntry p : entries(this::isBuyable)) {
            out.add(p.category());
        }
        return out;
    }

    public List<PriceEntry> buyableByCategory(String category) {
        return byCategory(category, this::isBuyable);
    }

    public List<PriceEntry> search(String query, @Nullable String category) {
        return search(ItemSearch.of(query), category);
    }

    public List<PriceEntry> search(ItemSearch search, @Nullable String category) {
        return search(search, category, this::isBuyable);
    }

    public List<String> buyTopCategories() {
        return topCategories(this::isBuyable);
    }

    public List<String> buySubcategories(String topCategory) {
        return subcategories(topCategory, this::isBuyable);
    }

    @Nullable
    public CategorySettings categorySettings(String category) {
        return categorySettings.get(normalizeCategory(category));
    }

    public boolean isCategoryEnabled(String category) {
        return cascadesEnabled(category, CategorySettings::enabled);
    }

    public boolean isCategoryDynamicPricingEnabled(String category) {
        return cascadesEnabled(category, CategorySettings::dynamicPriceEnabled);
    }

    private boolean cascadesEnabled(String category, Predicate<CategorySettings> enabled) {
        String current = normalizeCategory(category);
        if (current.isBlank()) return true;

        while (true) {
            CategorySettings settings = categorySettings.get(current);
            if (settings != null && !enabled.test(settings)) return false;
            int dot = current.lastIndexOf('.');
            if (dot < 0) return true;
            current = current.substring(0, dot);
        }
    }

    public boolean isDynamicPricingEnabled(String category, boolean itemEnabled) {
        return itemEnabled && isCategoryDynamicPricingEnabled(category);
    }

    public boolean isDynamicPricingEnabled(PriceEntry entry) {
        return isDynamicPricingEnabled(entry.category(), entry.dynamicPriceEnabled());
    }

    public int categoryItemCount(String category) {
        String normalized = normalizeCategory(category);
        if (normalized.isBlank()) return 0;
        int count = 0;
        for (PriceEntry entry : entries(ANY)) {
            if (isCategoryOrChild(entry.category(), normalized)) count++;
        }
        return count;
    }

    public List<PriceEntry> allEntries() {
        return entries(ANY);
    }

    public List<PriceEntry> allByCategory(String category) {
        return byCategory(category, ANY);
    }

    public List<String> allTopCategories() {
        return topCategories(ANY);
    }

    public List<String> allSubcategories(String topCategory) {
        return subcategories(topCategory, ANY);
    }

    public List<String> topCategoriesInShopOrder() {
        LinkedHashSet<String> out = new LinkedHashSet<>(buyTopCategories());
        out.addAll(allTopCategories());
        return new ArrayList<>(out);
    }

    public List<String> subcategoriesInShopOrder(String topCategory) {
        LinkedHashSet<String> out = new LinkedHashSet<>(buySubcategories(topCategory));
        out.addAll(allSubcategories(topCategory));
        return new ArrayList<>(out);
    }

    public List<PriceEntry> searchAll(String query) {
        return searchAll(ItemSearch.of(query), null);
    }

    public List<PriceEntry> searchAll(String query, @Nullable String category) {
        return searchAll(ItemSearch.of(query), category);
    }

    public List<PriceEntry> searchAll(ItemSearch search, @Nullable String category) {
        return search(search, category, ANY);
    }

    @Nullable
    public PriceEntry findByKey(String key) {
        if (key == null) return null;
        for (PriceEntry p : entries(ANY)) {
            if (key.equals(p.key())) return p;
        }
        return null;
    }

    private List<PriceEntry> entries(Predicate<PriceEntry> keep) {
        List<PriceEntry> out = new ArrayList<>();
        for (List<PriceEntry> list : prices.values()) {
            for (PriceEntry p : list) {
                if (keep.test(p)) out.add(p);
            }
        }
        return out;
    }

    private List<PriceEntry> byCategory(String category, Predicate<PriceEntry> keep) {
        if (category == null) return List.of();
        String c = category.trim().toLowerCase(Locale.ROOT);

        List<PriceEntry> out = new ArrayList<>();
        for (PriceEntry p : entries(keep)) {
            if (matchesCategory(p, c)) out.add(p);
        }
        return out;
    }

    public List<PriceEntry> removedEntries() {
        List<PriceEntry> out = new ArrayList<>(removedEntries);
        out.sort((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(a.key(), b.key()));
        return out;
    }

    public List<PriceEntry> searchRemoved(String query) {
        return searchRemoved(ItemSearch.of(query));
    }

    public List<PriceEntry> searchRemoved(ItemSearch search) {
        return search(search, null, removedEntries());
    }

    @Nullable
    public PriceEntry findRemovedByKey(String key) {
        if (key == null) return null;
        for (PriceEntry p : removedEntries) {
            if (key.equals(p.key())) return p;
        }
        return null;
    }

    private List<PriceEntry> search(ItemSearch search, @Nullable String category, Predicate<PriceEntry> keep) {
        return search(search, category, entries(keep));
    }

    private static List<PriceEntry> search(ItemSearch search, @Nullable String category, List<PriceEntry> source) {
        if (search.isEmpty()) return List.of();
        String q = search.query();
        String c = category != null ? category.trim().toLowerCase(Locale.ROOT) : null;

        List<PriceEntry> out = new ArrayList<>();
        for (PriceEntry p : source) {
            if (c != null && !matchesCategory(p, c)) continue;
            String name = p.id().path().replace('_', ' ').toLowerCase(Locale.ROOT);
            if (name.contains(q)
                    || p.id().asString().toLowerCase(Locale.ROOT).contains(q)
                    || (p.category() != null && p.category().toLowerCase(Locale.ROOT).contains(q))
                    || (p.customItem() != null ? search.matches(p.customItem()) : itemNameMatches(search, p))) {
                out.add(p);
            }
        }
        return out;
    }

    private static boolean itemNameMatches(ItemSearch search, PriceEntry entry) {
        Optional<Item> item = IdentifierCompat.registryGetOptional(BuiltInRegistries.ITEM, entry.id());
        return item.isPresent() && search.matchesName(new ItemStack(item.get()));
    }

    private static boolean matchesCategory(PriceEntry p, String normalizedCategory) {
        return p.category() != null && p.category().trim().toLowerCase(Locale.ROOT).equals(normalizedCategory);
    }

    private List<String> topCategories(Predicate<PriceEntry> keep) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (PriceEntry p : entries(keep)) {
            if (p.category() == null) continue;
            String cat = p.category();
            int dot = cat.indexOf('.');
            out.add(dot > 0 ? cat.substring(0, dot) : cat);
        }
        return new ArrayList<>(out);
    }

    private List<String> subcategories(String topCategory, Predicate<PriceEntry> keep) {
        if (topCategory == null || topCategory.isBlank()) return List.of();
        String root = topCategory.trim().toLowerCase(Locale.ROOT);
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (PriceEntry p : entries(keep)) {
            if (p.category() == null) continue;
            String cat = p.category().trim();
            int dot = cat.indexOf('.');
            if (dot <= 0 || dot >= cat.length() - 1) continue;
            if (cat.substring(0, dot).toLowerCase(Locale.ROOT).equals(root)) {
                out.add(cat.substring(dot + 1));
            }
        }
        return new ArrayList<>(out);
    }

    public synchronized boolean upsert(String key, String category, int stack, long unitBuy, long unitSell,
                                       @Nullable ItemStack customItem, boolean dynamicPriceEnabled) {
        if (key == null || key.isBlank()) return false;
        return mutate(root -> {
            JsonObject obj = new JsonObject();
            obj.addProperty("category", category == null || category.isBlank() ? MISC : category.trim());
            obj.addProperty("stack", Math.max(1, stack));
            obj.addProperty("unit_buy", Math.max(0, unitBuy));
            obj.addProperty("unit_sell", Math.max(0, unitSell));
            if (!dynamicPriceEnabled) obj.addProperty("dynamic_price_enabled", false);
            JsonElement components = customItem == null ? null : encodeComponents(key, customItem);
            if (components != null) obj.add("components", components);
            root.add(key, obj);
        });
    }

    public synchronized boolean remove(String key) {
        if (key == null || key.isBlank()) return false;
        return mutate(root -> markRemoved(root, key));
    }

    public synchronized int removeAll() {
        int count = allEntries().size();
        boolean ok = mutate(root -> {
            for (String key : root.keySet()) {
                markRemoved(root, key);
            }
        });
        return ok ? count : -1;
    }

    public synchronized boolean restore(String key, @Nullable String category) {
        if (key == null || key.isBlank()) return false;
        return mutate(root -> {
            JsonElement element = root.get(key);
            if (element == null || !element.isJsonObject()) return;
            JsonObject obj = element.getAsJsonObject();
            obj.remove("removed");
            if (obj.size() == 0) {
                obj = bundledDefaultCopy(key);
                if (obj == null) {
                    root.remove(key);
                    return;
                }
                root.add(key, obj);
            }
            if (category != null && !category.isBlank()) obj.addProperty("category", category.trim());
        });
    }

    @Nullable
    private JsonObject bundledDefaultCopy(String key) {
        JsonObject defaults = readBundledDefaultJson();
        JsonElement fallback = defaults == null ? null : defaults.get(key);
        return fallback != null && fallback.isJsonObject() ? fallback.getAsJsonObject().deepCopy() : null;
    }

    public synchronized boolean resetToDefaults() {
        if (readBundledDefaultJson() == null) return false;
        if (Files.exists(file) && backup("prices.json.before-reset-") == null) return false;
        if (!createFromBundledDefault()) return false;
        addMissingModdedItems();
        ensureMiscCategorySettings();
        reload();
        return true;
    }

    public synchronized boolean upsertCategory(String category, @Nullable String name, @Nullable String color,
                                               @Nullable String icon, boolean enabled, boolean dynamicPriceEnabled) {
        String normalized = normalizeCategory(category);
        if (normalized.isBlank()) return false;

        IdentifierCompat.Id iconId = icon == null || icon.isBlank() ? null : IdentifierCompat.tryParse(icon);
        if (icon != null && !icon.isBlank() && iconId == null) return false;
        if (iconId != null) {
            Item iconItem = IdentifierCompat.registryGetOptional(BuiltInRegistries.ITEM, iconId).orElse(null);
            if (iconItem == null || iconItem == Items.AIR) return false;
        }

        return mutate(root -> {
            JsonObject categories = getOrCreateCategoryOverrides(root);
            JsonObject settings = new JsonObject();
            if (name != null && !name.isBlank()) settings.addProperty("name", name.trim());
            if (color != null && !color.isBlank()) settings.addProperty("color", color.trim().toLowerCase(Locale.ROOT));
            if (iconId != null) settings.addProperty("icon", iconId.asString());
            settings.addProperty("enabled", enabled);
            settings.addProperty("dynamic_price_enabled", dynamicPriceEnabled);
            categories.add(normalized, settings);
        });
    }

    public synchronized boolean deleteCategory(String category) {
        String normalized = normalizeCategory(category);
        if (normalized.isBlank() || MISC.equals(normalized)) return false;

        return mutate(root -> applyCategoryDeletion(root, normalized));
    }

    private void applyCategoryDeletion(JsonObject root, String normalized) {
        for (String key : new ArrayList<>(root.keySet())) {
            JsonElement element = root.get(key);
            if (CATEGORY_OVERRIDES_KEY.equals(key) || !element.isJsonObject()) continue;
            JsonObject item = element.getAsJsonObject();
            if (isRemoved(item) && item.size() == 1) {
                JsonObject defaults = bundledDefaultCopy(key);
                if (defaults == null || !isCategoryOrChild(getString(defaults), normalized)) continue;
                root.add(key, defaults);
                item = defaults;
            }
            if (!isCategoryOrChild(getString(item), normalized)) continue;
            item.addProperty("category", MISC);
            item.addProperty("removed", true);
        }

        JsonElement overridesElement = root.get(CATEGORY_OVERRIDES_KEY);
        if (overridesElement == null || !overridesElement.isJsonObject()) return;
        JsonObject overrides = overridesElement.getAsJsonObject();
        List<String> remove = new ArrayList<>();
        for (String key : overrides.keySet()) {
            if (isCategoryOrChild(key, normalized)) remove.add(key);
        }
        for (String key : remove) overrides.remove(key);
        if (overrides.size() == 0) root.remove(CATEGORY_OVERRIDES_KEY);
    }

    public synchronized boolean keyExists(String key) {
        if (key == null || key.isBlank()) return false;
        JsonObject root = readUserJson();
        return root != null && root.has(key);
    }

    public String uniqueKeyFor(IdentifierCompat.Id id, @Nullable String label) {
        String base = id.asString();
        if (label == null || label.isBlank()) {
            return base;
        }
        String slug = label.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (slug.isBlank()) slug = "custom";
        String candidate = base + "#" + slug;
        int suffix = 2;
        while (keyExists(candidate)) {
            candidate = base + "#" + slug + "_" + suffix++;
        }
        return candidate;
    }

    private static void markRemoved(JsonObject root, String key) {
        if (CATEGORY_OVERRIDES_KEY.equals(key)) return;
        JsonElement element = root.get(key);
        if (element != null && element.isJsonObject()) element.getAsJsonObject().addProperty("removed", true);
    }

    private boolean mutate(java.util.function.Consumer<JsonObject> edit) {
        JsonObject root = readUserJson();
        if (root == null) root = new JsonObject();
        edit.accept(root);
        moveCategoryOverridesToBottom(root);
        try {
            Files.writeString(file, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            LOGGER.error("[EconomyCraft] Failed to write prices.json at {}", file, ex);
            return false;
        }
        reload();
        return true;
    }

    private void loadCategorySettings(JsonObject root) {
        JsonElement element = root.get(CATEGORY_OVERRIDES_KEY);
        if (element == null || !element.isJsonObject()) return;

        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            String key = normalizeCategory(entry.getKey());
            if (key.isBlank() || !entry.getValue().isJsonObject()) continue;

            JsonObject value = entry.getValue().getAsJsonObject();
            String name = getOptionalString(value, "name");
            String color = getOptionalString(value, "color");
            IdentifierCompat.Id icon = IdentifierCompat.tryParse(getOptionalString(value, "icon"));
            boolean enabled = getBoolean(value, "enabled", true);
            boolean dynamicPriceEnabled = getBoolean(value, "dynamic_price_enabled", true);
            categorySettings.put(key, new CategorySettings(name, color, icon, enabled, dynamicPriceEnabled));
        }
    }

    private void ensureMiscCategorySettings() {
        JsonObject root = readUserJson();
        if (root == null) return;
        JsonElement existing = root.get(CATEGORY_OVERRIDES_KEY);
        if (existing != null && existing.isJsonObject()) {
            for (String key : existing.getAsJsonObject().keySet()) {
                if (MISC.equals(normalizeCategory(key))) return;
            }
        }

        boolean sellsMiscItems = false;
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            if (CATEGORY_OVERRIDES_KEY.equals(entry.getKey()) || !entry.getValue().isJsonObject()) continue;
            JsonObject item = entry.getValue().getAsJsonObject();
            if (!isRemoved(item) && MISC.equals(normalizeCategory(getString(item))) && getLong(item, "unit_buy") > 0) {
                sellsMiscItems = true;
                break;
            }
        }

        JsonObject settings = new JsonObject();
        settings.addProperty("enabled", sellsMiscItems);
        settings.addProperty("dynamic_price_enabled", true);
        getOrCreateCategoryOverrides(root).add(MISC, settings);
        moveCategoryOverridesToBottom(root);
        try {
            Files.writeString(file, GSON.toJson(root), StandardCharsets.UTF_8);
            if (sellsMiscItems) {
                LOGGER.info("[EconomyCraft] Kept the misc shop category visible because it has items for sale.");
            }
        } catch (IOException ex) {
            LOGGER.error("[EconomyCraft] Failed to write misc category settings to prices.json at {}", file, ex);
        }
    }

    private static JsonObject getOrCreateCategoryOverrides(JsonObject root) {
        JsonElement existing = root.get(CATEGORY_OVERRIDES_KEY);
        if (existing != null && existing.isJsonObject()) return existing.getAsJsonObject();
        JsonObject created = new JsonObject();
        root.add(CATEGORY_OVERRIDES_KEY, created);
        return created;
    }

    private static void moveCategoryOverridesToBottom(JsonObject root) {
        JsonElement categories = root.remove(CATEGORY_OVERRIDES_KEY);
        if (categories != null) root.add(CATEGORY_OVERRIDES_KEY, categories);
    }

    private static String normalizeCategory(@Nullable String category) {
        return category == null ? "" : category.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isCategoryOrChild(@Nullable String candidate, String category) {
        String normalized = normalizeCategory(candidate);
        return normalized.equals(category) || normalized.startsWith(category + ".");
    }

    @Nullable
    private static String getOptionalString(JsonObject obj, String key) {
        if (!obj.has(key) || !obj.get(key).isJsonPrimitive()
                || !obj.get(key).getAsJsonPrimitive().isString()) return null;
        String value = obj.get(key).getAsString().trim();
        return value.isBlank() ? null : value;
    }

    private static boolean getBoolean(JsonObject obj, String key, boolean fallback) {
        if (!obj.has(key) || !obj.get(key).isJsonPrimitive()
                || !obj.get(key).getAsJsonPrimitive().isBoolean()) return fallback;
        return obj.get(key).getAsBoolean();
    }

    @Nullable
    private JsonObject readUserJson() {
        if (Files.notExists(file)) return new JsonObject();
        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject root = GSON.fromJson(json, JsonObject.class);
            return root == null ? new JsonObject() : root;
        } catch (Exception ex) {
            LOGGER.error("[EconomyCraft] Failed to read prices.json at {}", file, ex);
            return null;
        }
    }

    @Nullable
    private JsonElement encodeComponents(String key, ItemStack stack) {
        DataComponentPatch patch = stack.getComponentsPatch();
        if (patch.isEmpty()) return null;
        try {
            return DataComponentPatch.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, registryAccess), patch)
                    .resultOrPartial(err -> LOGGER.warn("[EconomyCraft] Could not encode components for '{}': {}", key, err))
                    .orElse(null);
        } catch (Exception ex) {
            LOGGER.warn("[EconomyCraft] Could not encode components for '{}': {}", key, ex.toString());
            return null;
        }
    }

    private static boolean isRemoved(JsonObject obj) {
        return obj.has("removed")
                && obj.get("removed").isJsonPrimitive()
                && obj.get("removed").getAsJsonPrimitive().isBoolean()
                && obj.get("removed").getAsBoolean();
    }

    @Nullable
    private JsonObject removedEntryData(String key, JsonObject obj) {
        for (String field : obj.keySet()) {
            if (!"removed".equals(field)) return obj;
        }
        JsonObject defaults = readBundledDefaultJson();
        JsonElement fallback = defaults == null ? null : defaults.get(key);
        return fallback != null && fallback.isJsonObject() ? fallback.getAsJsonObject() : null;
    }

    private boolean createFromBundledDefault() {
        try (InputStream in = PriceRegistry.class.getResourceAsStream(DEFAULT_RESOURCE_PATH)) {
            if (in == null) {
                LOGGER.error("[EconomyCraft] Default prices resource not found at {}. Creating empty {}",
                        DEFAULT_RESOURCE_PATH, file);
                Files.writeString(file, "{}", StandardCharsets.UTF_8);
                return false;
            }

            Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
            JsonObject created = readUserJson();
            if (created != null && created.has(CATEGORY_OVERRIDES_KEY)) {
                moveCategoryOverridesToBottom(created);
                Files.writeString(file, GSON.toJson(created), StandardCharsets.UTF_8);
            }
            LOGGER.info("[EconomyCraft] Created {} from bundled default {}", file, DEFAULT_RESOURCE_PATH);
            return true;
        } catch (IOException e) {
            LOGGER.error("[EconomyCraft] Failed to create prices.json at {}", file, e);
            return false;
        }
    }

    private static final Set<String> REMOVED_LEGACY_IDS = Set.of(
            "minecraft:potion_of_wind_charging_1",
            "minecraft:splash_potion_of_wind_charging_1",
            "minecraft:lingering_potion_of_wind_charging_1",
            "minecraft:arrow_of_wind_charging_1",
            "minecraft:potion_of_infestation_1",
            "minecraft:splash_potion_of_infestation_1",
            "minecraft:lingering_potion_of_infestation_1",
            "minecraft:arrow_of_infestation_1"
    );

    private void mergeNewDefaultsFromBundledDefault() {
        JsonObject defaults = readBundledDefaultJson();
        if (defaults == null) {
            LOGGER.warn("[EconomyCraft] No bundled defaults found; skipping merge.");
            return;
        }

        JsonObject userRoot;
        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            userRoot = GSON.fromJson(json, JsonObject.class);
            if (userRoot == null) userRoot = new JsonObject();
        } catch (Exception ex) {
            backupBrokenConfig();
            createFromBundledDefault();
            return;
        }

        String before = GSON.toJson(userRoot);

        int removed = 0;
        for (String legacyId : REMOVED_LEGACY_IDS) {
            if (userRoot.remove(legacyId) != null) removed++;
        }

        JsonObject merged = new JsonObject();
        int added = 0;
        for (Map.Entry<String, JsonElement> e : defaults.entrySet()) {
            String key = e.getKey();

            if (IdentifierCompat.tryParse(key) == null) {
                LOGGER.warn("[EconomyCraft] Bundled default contains invalid key '{}', skipping.", key);
                continue;
            }

            if (userRoot.has(key)) {
                merged.add(key, userRoot.get(key));
            } else {
                JsonElement value = e.getValue();
                merged.add(key, value == null ? null : value.deepCopy());
                added++;
            }
        }

        for (Map.Entry<String, JsonElement> e : userRoot.entrySet()) {
            if (!merged.has(e.getKey())) {
                merged.add(e.getKey(), e.getValue());
            }
        }

        moveCategoryOverridesToBottom(merged);
        String after = GSON.toJson(merged);
        if (!after.equals(before)) {
            try {
                Files.writeString(file, after, StandardCharsets.UTF_8);
                LOGGER.info("[EconomyCraft] prices.json synced with bundled defaults ({} added, {} legacy removed).", added, removed);
            } catch (IOException ex) {
                LOGGER.error("[EconomyCraft] Failed to write merged prices.json at {}", file, ex);
            }
        }
    }

    private void addMissingModdedItems() {
        JsonObject root = readUserJson();
        if (root == null) return;

        Map<String, SortedMap<String, Item>> missingByMod = new TreeMap<>();
        for (Item item : ItemsCompat.allItems()) {
            IdentifierCompat.Id id = IdentifierCompat.wrap(BuiltInRegistries.ITEM.getKey(item));
            if (id == null || "minecraft".equals(id.namespace()) || root.has(id.asString())) continue;

            missingByMod.computeIfAbsent(id.namespace(), ignored -> new TreeMap<>())
                    .put(id.asString(), item);
        }
        if (missingByMod.isEmpty()) return;

        for (Map.Entry<String, SortedMap<String, Item>> mod : missingByMod.entrySet()) {
            for (Map.Entry<String, Item> entry : mod.getValue().entrySet()) {
                JsonObject price = new JsonObject();
                price.addProperty("category", mod.getKey());
                price.addProperty("stack", Math.max(1, new ItemStack(entry.getValue()).getMaxStackSize()));
                price.addProperty("unit_buy", 0);
                price.addProperty("unit_sell", 0);
                root.add(entry.getKey(), price);
            }
        }
        moveCategoryOverridesToBottom(root);

        try {
            Files.writeString(file, GSON.toJson(root), StandardCharsets.UTF_8);
            for (Map.Entry<String, SortedMap<String, Item>> mod : missingByMod.entrySet()) {
                int count = mod.getValue().size();
                LOGGER.info("[EconomyCraft] Added {} new {} from mod '{}' to prices.json.",
                        count, count == 1 ? "item" : "items", mod.getKey());
            }
        } catch (IOException ex) {
            LOGGER.error("[EconomyCraft] Failed to add modded items to prices.json at {}", file, ex);
        }
    }

    private JsonObject readBundledDefaultJson() {
        if (bundledDefaults != null) return bundledDefaults;
        try (InputStream in = PriceRegistry.class.getResourceAsStream(DEFAULT_RESOURCE_PATH)) {
            if (in == null) return null;

            byte[] bytes = in.readAllBytes();
            String json = new String(bytes, StandardCharsets.UTF_8);
            bundledDefaults = GSON.fromJson(json, JsonObject.class);
            return bundledDefaults;

        } catch (Exception ex) {
            LOGGER.error("[EconomyCraft] Failed to read bundled default prices.json from {}", DEFAULT_RESOURCE_PATH, ex);
            return null;
        }
    }

    private void backupBrokenConfig() {
        backup("prices.json.broken-");
    }

    @Nullable
    private Path backup(String prefix) {
        if (Files.notExists(file)) return null;
        Path target = file.resolveSibling(prefix + System.currentTimeMillis());
        try {
            Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
            LOGGER.warn("[EconomyCraft] Backed up prices.json to {}", target);
            return target;
        } catch (IOException e) {
            LOGGER.error("[EconomyCraft] Failed to back up prices.json at {}", file, e);
            return null;
        }
    }

    private static boolean isVirtualPriceId(IdentifierCompat.Id id) {
        if (!"minecraft".equals(id.namespace())) return false;

        String p = id.path();

        if (p.equals("potion") || p.equals("splash_potion") || p.equals("lingering_potion") || p.equals("tipped_arrow")) {
            return false;
        }

        if (p.equals("water_bottle") || p.equals("splash_water_bottle") || p.equals("lingering_water_bottle")) return true;
        if (p.endsWith("_potion")) return true;
        if (p.startsWith("potion_of_")) return true;
        if (p.startsWith("splash_potion_of_")) return true;
        if (p.startsWith("lingering_potion_of_")) return true;
        if (p.startsWith("arrow_of_")) return true;
        return p.startsWith("enchanted_book_") && looksLikeEnchantedBookKey(p);
    }

    private static boolean looksLikeEnchantedBookKey(String path) {
        String rest = path.substring("enchanted_book_".length());
        int lastUnderscore = rest.lastIndexOf('_');
        if (lastUnderscore <= 0 || lastUnderscore >= rest.length() - 1) return false;

        String lvlStr = rest.substring(lastUnderscore + 1);
        try {
            int lvl = Integer.parseInt(lvlStr);
            return lvl > 0;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private static List<IdentifierCompat.Id> resolvePriceKeys(ItemStack stack) {
        List<IdentifierCompat.Id> out = new ArrayList<>(4);

        IdentifierCompat.Id itemId = IdentifierCompat.wrap(BuiltInRegistries.ITEM.getKey(stack.getItem()));

        if (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION) || stack.is(Items.TIPPED_ARROW)) {
            IdentifierCompat.Id potionId = readPotionId(stack);
            if (potionId == null) potionId = IdentifierCompat.withDefaultNamespace("water");

            out.addAll(buildVirtualPotionKeys(stack, potionId));
        }

        if (stack.is(Items.ENCHANTED_BOOK)) {
            ItemEnchantments stored = storedEnchantments(stack);
            for (Object2IntMap.Entry<Holder<Enchantment>> e : stored.entrySet()) {
                out.addAll(enchantedBookKeys(e.getKey(), e.getIntValue()));
            }
        }

        out.add(itemId);
        return out;
    }

    private static List<IdentifierCompat.Id> enchantedBookKeys(Holder<Enchantment> holder, int level) {
        if (level <= 0) return List.of();
        IdentifierCompat.Id enchId = holder.unwrapKey().map(IdentifierCompat::fromResourceKey).orElse(null);
        if (enchId == null) return List.of();

        List<IdentifierCompat.Id> out = new ArrayList<>(2);
        out.add(IdentifierCompat.fromNamespaceAndPath(enchId.namespace(), "enchanted_book_" + enchId.path() + "_" + level));
        if ("binding_curse".equals(enchId.path())) {
            out.add(IdentifierCompat.fromNamespaceAndPath(enchId.namespace(), "enchanted_book_curse_of_binding_" + level));
        } else if ("vanishing_curse".equals(enchId.path())) {
            out.add(IdentifierCompat.fromNamespaceAndPath(enchId.namespace(), "enchanted_book_curse_of_vanishing_" + level));
        }
        return out;
    }

    private static IdentifierCompat.Id readPotionId(ItemStack stack) {
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return null;

        Optional<Holder<Potion>> opt = contents.potion();
        if (opt.isEmpty()) return null;

        Potion potion = opt.get().value();
        return IdentifierCompat.wrap(BuiltInRegistries.POTION.getKey(potion));
    }

    private static List<IdentifierCompat.Id> buildVirtualPotionKeys(ItemStack stack, IdentifierCompat.Id potionId) {
        String potionPath = potionId.path();
        String form;
        if (stack.is(Items.SPLASH_POTION)) form = "splash";
        else if (stack.is(Items.LINGERING_POTION)) form = "lingering";
        else if (stack.is(Items.TIPPED_ARROW)) form = "arrow";
        else form = "potion";

        if (potionPath.equals("water")) {
            String key = switch (form) {
                case "splash" -> "splash_water_bottle";
                case "lingering" -> "lingering_water_bottle";
                case "potion" -> "water_bottle";
                case "arrow" -> "arrow_of_water_1";
                default -> "water_bottle";
            };
            return List.of(IdentifierCompat.withDefaultNamespace(key));
        }

        if (potionPath.equals("awkward") || potionPath.equals("mundane") || potionPath.equals("thick")) {
            String key = switch (form) {
                case "potion" -> potionPath + "_potion";
                case "splash" -> potionPath + "_splash_potion";
                case "lingering" -> potionPath + "_lingering_potion";
                case "arrow" -> "arrow_of_" + potionPath + "_1";
                default -> potionPath + "_potion";
            };
            return List.of(IdentifierCompat.withDefaultNamespace(key));
        }

        String effect = potionPath;
        String suffix = "_1";
        if (effect.startsWith("long_")) {
            effect = effect.substring("long_".length());
            suffix = "_extended";
        } else if (effect.startsWith("strong_")) {
            effect = effect.substring("strong_".length());
            suffix = "_2";
        }

        if (effect.equals("turtle_master")) {
            effect = "the_turtle_master";
        }

        String base = switch (form) {
            case "potion" -> "potion_of_" + effect;
            case "splash" -> "splash_potion_of_" + effect;
            case "lingering" -> "lingering_potion_of_" + effect;
            case "arrow" -> "arrow_of_" + effect;
            default -> "potion_of_" + effect;
        };

        if (suffix.equals("_1")) {
            return List.of(
                    IdentifierCompat.withDefaultNamespace(base + "_1"),
                    IdentifierCompat.withDefaultNamespace(base)
            );
        } else {
            return List.of(IdentifierCompat.withDefaultNamespace(base + suffix));
        }
    }

    private static String getString(JsonObject obj) {
        if (obj.has("category") && obj.get("category").isJsonPrimitive() && obj.get("category").getAsJsonPrimitive().isString()) {
            return obj.get("category").getAsString();
        }
        return MISC;
    }

    private static int getInt(JsonObject obj) {
        if (obj.has("stack") && obj.get("stack").isJsonPrimitive() && obj.get("stack").getAsJsonPrimitive().isNumber()) {
            try {
                return obj.get("stack").getAsInt();
            } catch (Exception ignored) {}
        }
        return 1;
    }

    private static long getLong(JsonObject obj, String key) {
        if (obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsJsonPrimitive().isNumber()) {
            try {
                return obj.get(key).getAsLong();
            } catch (Exception ignored) {}
        }
        return 0L;
    }

    public record PriceEntry(
            String key,
            IdentifierCompat.Id id,
            String category,
            int stack,
            long unitBuy,
            long unitSell,
            ItemStack customItem,
            boolean dynamicPriceEnabled
    ) { }

    public record CategorySettings(@Nullable String name, @Nullable String color,
                                   @Nullable IdentifierCompat.Id icon, boolean enabled,
                                   boolean dynamicPriceEnabled) { }
}

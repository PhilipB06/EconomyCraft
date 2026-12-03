package com.reazip.economycraft.admin;

import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.EconomyManager;
import com.reazip.economycraft.PriceRegistry;
import com.reazip.economycraft.shop.ShopDisplay;
import com.reazip.economycraft.util.ClickKind;
import com.reazip.economycraft.util.CompatMenu;
import com.reazip.economycraft.util.ConfirmUi;
import com.reazip.economycraft.util.EconomyPermissions;
import com.reazip.economycraft.util.EconomyPermissions.Nodes;
import com.reazip.economycraft.util.EconomySounds;
import com.reazip.economycraft.shop.ShopUi;
import com.reazip.economycraft.util.IdentifierCompat;
import com.reazip.economycraft.util.ItemPickerUi;
import com.reazip.economycraft.util.ItemsCompat;
import com.reazip.economycraft.util.ItemSearch;
import com.reazip.economycraft.util.MenuUiSupport;
import com.reazip.economycraft.util.NumberInputUi;
import com.reazip.economycraft.util.TextInputUi;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class AdminShopUi {
    private AdminShopUi() {}

    private static final int GRID_SLOTS = 45;
    private static final int NAV = GRID_SLOTS;
    private static final long DEFAULT_BUY = 100;
    private static final long DEFAULT_SELL = 0;
    private static final String OWN_ITEMS = "";

    public enum Origin {
        ADMIN,
        SHOP
    }

    public record Draft(String key, ItemStack display, @Nullable ItemStack customItem, String category,
                        int stack, long unitBuy, long unitSell, boolean dynamicPriceEnabled) {

        Draft withCategory(String value) {
            return new Draft(key, display, customItem, value, stack, unitBuy, unitSell, dynamicPriceEnabled);
        }

        Draft withStack(int value) {
            return new Draft(key, display, customItem, category, value, unitBuy, unitSell, dynamicPriceEnabled);
        }

        Draft withBuy(long value) {
            return new Draft(key, display, customItem, category, stack, value, unitSell, dynamicPriceEnabled);
        }

        Draft withSell(long value) {
            return new Draft(key, display, customItem, category, stack, unitBuy, value, dynamicPriceEnabled);
        }

        Draft withDynamicPriceEnabled(boolean value) {
            return new Draft(key, display, customItem, category, stack, unitBuy, unitSell, value);
        }
    }

    private record CategoryDraft(String key, @Nullable String name, @Nullable ChatFormatting color,
                                 @Nullable String icon, boolean enabled, boolean dynamicPriceEnabled) {
        CategoryDraft withName(String value) {
            return new CategoryDraft(key, value, color, icon, enabled, dynamicPriceEnabled);
        }

        CategoryDraft withColor(@Nullable ChatFormatting value) {
            return new CategoryDraft(key, name, value, icon, enabled, dynamicPriceEnabled);
        }

        CategoryDraft withIcon(@Nullable String value) {
            return new CategoryDraft(key, name, color, value, enabled, dynamicPriceEnabled);
        }

        CategoryDraft withEnabled(boolean value) {
            return new CategoryDraft(key, name, color, icon, value, dynamicPriceEnabled);
        }

        CategoryDraft withDynamicPriceEnabled(boolean value) {
            return new CategoryDraft(key, name, color, icon, enabled, value);
        }
    }

    public static void open(ServerPlayer player, EconomyManager eco, Origin origin) {
        if (!MenuUiSupport.checkOrDeny(player, EconomyPermissions.checkAdmin(player, Nodes.ADMIN_SHOP))) return;
        openRoot(player, eco, origin, 0);
    }

    private static void openRoot(ServerPlayer player, EconomyManager eco, Origin origin, int page) {
        Translator t = Translations.of(player);
        MenuUiSupport.openMenu(player, t.tr("economycraft.admin.shop.editor.title"), (id, inv) -> new CategoryMenu(id, inv, player, eco, origin, page));
    }

    private static void exit(ServerPlayer player, EconomyManager eco, Origin origin) {
        if (origin == Origin.SHOP) {
            ShopUi.open(player, eco);
        } else {
            AdminUi.open(player, eco);
        }
    }

    private static void openTop(ServerPlayer player, EconomyManager eco, Origin origin, String top) {
        PriceRegistry prices = eco.getPrices();
        if (!prices.allSubcategories(top).isEmpty()) {
            openSubcategories(player, eco, origin, top, 0);
        } else if (!prices.allByCategory(top).isEmpty()) {
            openList(player, eco, origin, top, null, 0);
        } else {
            openRoot(player, eco, origin, 0);
        }
    }

    private static void openParent(ServerPlayer player, EconomyManager eco, Origin origin, @Nullable String category) {
        if (category == null) {
            openRoot(player, eco, origin, 0);
            return;
        }
        int dot = category.indexOf('.');
        String top = dot > 0 ? category.substring(0, dot) : category;
        if (dot > 0 || !eco.getPrices().allSubcategories(top).isEmpty()) {
            openTop(player, eco, origin, top);
        } else {
            openRoot(player, eco, origin, 0);
        }
    }

    private static void openSubcategories(ServerPlayer player, EconomyManager eco, Origin origin, String top, int page) {
        MenuUiSupport.openMenu(player, Component.literal(ShopDisplay.getCategoryName(eco.getPrices(), top, top)),
                (id, inv) -> new SubcategoryMenu(id, inv, player, eco, origin, top, page));
    }

    private static void openList(ServerPlayer player, EconomyManager eco, Origin origin, @Nullable String category,
                                 @Nullable String query, int page) {
        Translator t = Translations.of(player);
        Component title;
        if (query != null && category != null) {
            title = t.tr("economycraft.admin.shop.list.category_search", categoryName(eco.getPrices(), category), query);
        } else if (query != null) {
            title = t.tr("economycraft.input.text.search", query);
        } else if (category != null) {
            title = Component.literal(categoryName(eco.getPrices(), category));
        } else {
            title = t.tr("economycraft.admin.shop.list.all_title");
        }
        MenuUiSupport.openMenu(player, title, (id, inv) -> new ListMenu(id, inv, player, eco, origin, category, query, page, false));
    }

    private static void openListAt(ServerPlayer player, EconomyManager eco, Origin origin, String category, String key) {
        List<PriceRegistry.PriceEntry> entries = eco.getPrices().allByCategory(category);
        int page = 0;
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).key().equals(key)) {
                page = i / GRID_SLOTS;
                break;
            }
        }
        openList(player, eco, origin, category, null, page);
    }

    private static void openRemoved(ServerPlayer player, EconomyManager eco, Origin origin, @Nullable String query, int page) {
        Translator t = Translations.of(player);
        Component title = query != null ? t.tr("economycraft.admin.shop.removed.search_title", query) : t.tr("economycraft.admin.shop.removed.title");
        MenuUiSupport.openMenu(player, title, (id, inv) -> new ListMenu(id, inv, player, eco, origin, null, query, page, true));
    }

    private static void openEditor(ServerPlayer player, EconomyManager eco, Origin origin, Draft draft,
                                   Consumer<ServerPlayer> back) {
        Translator t = Translations.of(player);
        MenuUiSupport.openMenu(player, t.tr("economycraft.admin.shop.item_editor.title"),
                (id, inv) -> new EditorMenu(id, inv, player, eco, origin, draft, back));
    }

    private static void openCategoryEditor(ServerPlayer player, EconomyManager eco, Origin origin,
                                           String category, Consumer<ServerPlayer> back) {
        Translator t = Translations.of(player);
        MenuUiSupport.openMenu(player, t.tr("economycraft.admin.shop.category_editor.title"), (id, inv) -> new CategoryEditorMenu(
                id, inv, player, eco, origin, toCategoryDraft(eco.getPrices(), category), back));
    }

    private static void openCategoryPicker(ServerPlayer player, EconomyManager eco, @Nullable String current,
                                           BiConsumer<ServerPlayer, String> onChoose, Consumer<ServerPlayer> onBack) {
        Translator t = Translations.of(player);
        MenuUiSupport.openMenu(player, t.tr("economycraft.admin.shop.item.category.pick_title"),
                (id, inv) -> new CategoryPickerMenu(id, inv, player, eco, current, onChoose, onBack));
    }

    private static void startAdd(ServerPlayer player, EconomyManager eco, Origin origin, @Nullable String category,
                                 Consumer<ServerPlayer> back) {
        Translator t = Translations.of(player);
        ItemPickerUi.open(player, t.tr("economycraft.admin.shop.add.pick_title"), ItemPickerUi.Source.INVENTORY_AND_ALL, null,
                (picker, choice) -> addPicked(picker, eco, origin, category, choice.prototype().copyWithCount(1), back),
                back);
    }

    private static void addPicked(ServerPlayer player, EconomyManager eco, Origin origin, @Nullable String category,
                                  ItemStack prototype, Consumer<ServerPlayer> back) {
        Translator t = Translations.of(player);
        PriceRegistry prices = eco.getPrices();
        IdentifierCompat.Id id = IdentifierCompat.wrap(BuiltInRegistries.ITEM.getKey(prototype.getItem()));
        if (id == null) {
            EconomySounds.failure(player);
            player.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.admin.shop.add.error.no_id"),
                    ChatFormatting.RED));
            back.accept(player);
            return;
        }

        boolean custom = !prototype.getComponentsPatch().isEmpty();
        if (!custom) {
            PriceRegistry.PriceEntry existing = prices.findByKey(id.asString());
            if (existing != null) {
                if (category != null && category.trim().equalsIgnoreCase(existing.category().trim())) {
                    player.sendSystemMessage(MenuUiSupport.line(
                            t.tr("economycraft.admin.shop.add.already_in_category", Translations.itemName(prototype)),
                            ChatFormatting.YELLOW));
                    openListAt(player, eco, origin, existing.category(), existing.key());
                } else {
                    player.sendSystemMessage(MenuUiSupport.line(
                            t.tr("economycraft.admin.shop.add.already_in_shop", Translations.itemName(prototype),
                                    categoryName(prices, existing.category())),
                            ChatFormatting.YELLOW));
                    openEditor(player, eco, origin, toDraft(existing, player), back);
                }
                return;
            }
            if (prices.findRemovedByKey(id.asString()) != null) {
                PriceRegistry.PriceEntry restored = restore(player, eco, id.asString(), category);
                if (restored == null) {
                    back.accept(player);
                    return;
                }
                player.sendSystemMessage(t.tr("economycraft.admin.shop.add.restored", Translations.itemName(prototype),
                        categoryName(prices, restored.category())).withStyle(ChatFormatting.GREEN));
                openListAt(player, eco, origin, restored.category(), restored.key());
                return;
            }
        }

        if (category != null) {
            addNew(player, eco, origin, id, prototype, custom, category, back);
        } else {
            openCategoryPicker(player, eco, null,
                    (p, picked) -> addNew(p, eco, origin, id, prototype, custom, picked, back),
                    back);
        }
    }

    private static void addNew(ServerPlayer player, EconomyManager eco, Origin origin, IdentifierCompat.Id id,
                               ItemStack prototype, boolean custom, String category, Consumer<ServerPlayer> back) {
        Translator t = Translations.of(player);
        PriceRegistry prices = eco.getPrices();
        String key = custom ? prices.uniqueKeyFor(id, labelFor(prototype)) : id.asString();
        Draft draft = new Draft(key, prototype, custom ? prototype : null, category,
                prototype.getMaxStackSize(), DEFAULT_BUY, DEFAULT_SELL, true);
        if (!store(player, eco, draft)) {
            back.accept(player);
            return;
        }
        player.sendSystemMessage(t.tr("economycraft.admin.shop.add.added", Translations.itemName(prototype),
                categoryName(prices, category)).withStyle(ChatFormatting.GREEN));
        openListAt(player, eco, origin, category, key);
    }

    private static boolean store(ServerPlayer player, EconomyManager eco, Draft draft) {
        Translator t = Translations.of(player);
        boolean ok = eco.getPrices().upsert(draft.key(), draft.category(), draft.stack(),
                draft.unitBuy(), draft.unitSell(), draft.customItem(), draft.dynamicPriceEnabled());
        if (!ok) {
            EconomySounds.failure(player);
            player.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.admin.error.prices_write"),
                    ChatFormatting.RED));
        }
        return ok;
    }

    @Nullable
    private static PriceRegistry.PriceEntry restore(ServerPlayer player, EconomyManager eco, String key,
                                                    @Nullable String category) {
        Translator t = Translations.of(player);
        PriceRegistry prices = eco.getPrices();
        PriceRegistry.PriceEntry restored = prices.restore(key, category) ? prices.findByKey(key) : null;
        if (restored == null) {
            EconomySounds.failure(player);
            player.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.admin.shop.error.restore_failed"),
                    ChatFormatting.RED));
        }
        return restored;
    }

    private static String labelFor(ItemStack stack) {
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        if (name != null && !name.getString().isBlank()) return name.getString();
        return "custom";
    }

    private static Draft toDraft(PriceRegistry.PriceEntry entry, ServerPlayer viewer) {
        ItemStack display = ShopDisplay.createDisplayStack(entry, viewer);
        if (display.isEmpty()) display = new ItemStack(Items.BARRIER);
        return new Draft(entry.key(), display, entry.customItem(), entry.category(),
                Math.max(1, entry.stack()), entry.unitBuy(), entry.unitSell(), entry.dynamicPriceEnabled());
    }

    private static List<Component> dynamicPriceLines(Translator t, EconomyManager eco, Draft draft) {
        boolean active = draft.unitBuy() > 0 && eco.isDynamicPricingActive(draft.category(), draft.dynamicPriceEnabled());
        if (!active) {
            return List.of();
        }
        long current = eco.getEffectiveBuyPrice(draft.unitBuy(), active);
        return List.of(
                MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.dynamic.base_buy"), EconomyCraft.formatMoney(draft.unitBuy()), MenuUiSupport.LABEL_PRIMARY_COLOR),
                MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.dynamic.current_buy"), EconomyCraft.formatMoney(current), MenuUiSupport.LABEL_PRIMARY_COLOR),
                MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.dynamic.current_multiplier"), EconomyCraft.formatMultiplier(eco.getDynamicPriceMultiplier()), MenuUiSupport.LABEL_PRIMARY_COLOR)
        );
    }

    private static ItemStack dynamicPriceToggleButton(Translator t, boolean enabled, Component hint) {
        return MenuUiSupport.button(
                enabled ? ItemsCompat.limeStainedGlassPane() : ItemsCompat.redStainedGlassPane(),
                t.tr("economycraft.admin.shop.dynamic.name"), enabled ? ChatFormatting.GREEN : ChatFormatting.RED,
                MenuUiSupport.hint(hint),
                MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"), enabled ? t.tr("economycraft.common.on") : t.tr("economycraft.common.off"), MenuUiSupport.LABEL_PRIMARY_COLOR),
                MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), enabled ? t.tr("economycraft.common.turn_off") : t.tr("economycraft.common.turn_on"), MenuUiSupport.LABEL_SECONDARY_COLOR));
    }

    private static List<Component> draftLore(Translator t, Draft draft, List<Component> dynamicLines) {
        List<Component> lore = new ArrayList<>();
        lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.label.category"), draft.category(), MenuUiSupport.LABEL_PRIMARY_COLOR));
        if (!dynamicLines.isEmpty()) {
            lore.addAll(dynamicLines);
        } else {
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.shop.label.buy"), draft.unitBuy() > 0
                    ? Component.literal(EconomyCraft.formatMoney(draft.unitBuy())) : t.tr("economycraft.admin.shop.not_for_sale"), MenuUiSupport.LABEL_PRIMARY_COLOR));
        }
        lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.shop.label.sell"), draft.unitSell() > 0
                ? Component.literal(EconomyCraft.formatMoney(draft.unitSell())) : t.tr("economycraft.admin.shop.not_sellable"), MenuUiSupport.LABEL_PRIMARY_COLOR));
        lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.label.bulk_amount"), String.valueOf(draft.stack()),
                MenuUiSupport.LABEL_PRIMARY_COLOR));
        if (draft.customItem() != null) {
            lore.add(MenuUiSupport.hint(t.tr("economycraft.admin.shop.custom_data_kept")));
        }
        return lore;
    }

    private static String lastSegment(String category) {
        int dot = category.indexOf('.');
        return dot > 0 && dot < category.length() - 1 ? category.substring(dot + 1) : category;
    }

    private static String categoryName(PriceRegistry prices, String category) {
        return ShopDisplay.getCategoryName(prices, category, lastSegment(category));
    }

    private static ItemStack categoryIcon(String category, PriceRegistry prices, ServerPlayer viewer) {
        return ShopDisplay.createCategoryIcon(lastSegment(category), category, prices, viewer, false);
    }

    private static ItemStack categoryButton(Translator t, PriceRegistry prices, ServerPlayer viewer, String category,
                                            boolean inShop, int subcategoryCount) {
        ItemStack icon = categoryIcon(category, prices, viewer);
        icon.setCount(1);
        icon.set(DataComponents.CUSTOM_NAME, Component.literal(categoryName(prices, category))
                .withStyle(s -> s.withItalic(false).withBold(true)
                        .withColor(ShopDisplay.getCategoryColor(prices, category, category))));
        boolean enabled = prices.isCategoryEnabled(category);
        List<Component> lore = new ArrayList<>();
        lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.label.id"), category, MenuUiSupport.LABEL_PRIMARY_COLOR));
        lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.items"), String.valueOf(prices.categoryItemCount(category)),
                MenuUiSupport.LABEL_PRIMARY_COLOR));
        if (subcategoryCount > 0) {
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.subcategories"), String.valueOf(subcategoryCount),
                    MenuUiSupport.LABEL_PRIMARY_COLOR));
        }
        lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.status"), enabled ? t.tr("economycraft.common.on") : t.tr("economycraft.common.off"),
                MenuUiSupport.LABEL_PRIMARY_COLOR));
        if (enabled && !inShop) {
            lore.add(MenuUiSupport.hint(t.tr("economycraft.admin.shop.category.nothing_for_sale")));
        }
        lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.left_click"), subcategoryCount > 0
                ? t.tr("economycraft.admin.shop.category.show_subcategories")
                : t.tr("economycraft.admin.shop.category.edit_items"), MenuUiSupport.LABEL_SECONDARY_COLOR));
        lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.right_click"), t.tr("economycraft.admin.shop.category.edit_category"), MenuUiSupport.LABEL_SECONDARY_COLOR));
        icon.set(DataComponents.LORE, new ItemLore(lore));
        return icon;
    }

    private static CategoryDraft toCategoryDraft(PriceRegistry prices, String category) {
        PriceRegistry.CategorySettings settings = prices.categorySettings(category);
        String name = settings != null ? settings.name() : null;
        ChatFormatting color = null;
        if (settings != null && settings.color() != null) {
            for (ChatFormatting candidate : ShopDisplay.CATEGORY_COLORS) {
                if (candidate.name().equalsIgnoreCase(settings.color())) {
                    color = candidate;
                    break;
                }
            }
        }
        String icon = settings != null && settings.icon() != null ? settings.icon().asString() : null;
        return new CategoryDraft(category, name, color, icon, settings == null || settings.enabled(),
                settings == null || settings.dynamicPriceEnabled());
    }

    private static String categoryDraftName(CategoryDraft draft) {
        return draft.name() != null ? draft.name() : ShopDisplay.formatCategoryTitle(lastSegment(draft.key()));
    }

    private static boolean storeCategory(ServerPlayer player, EconomyManager eco, CategoryDraft draft) {
        Translator t = Translations.of(player);
        boolean ok = eco.getPrices().upsertCategory(draft.key(), draft.name(),
                draft.color() != null ? draft.color().name().toLowerCase(Locale.ROOT) : null,
                draft.icon(), draft.enabled(), draft.dynamicPriceEnabled());
        if (!ok) {
            EconomySounds.failure(player);
            player.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.admin.error.prices_write"),
                    ChatFormatting.RED));
        }
        return ok;
    }

    private static void updateCategory(ServerPlayer player, EconomyManager eco, Origin origin,
                                       CategoryDraft draft, Consumer<ServerPlayer> back) {
        if (storeCategory(player, eco, draft)) {
            openCategoryEditor(player, eco, origin, draft.key(), back);
        } else {
            back.accept(player);
        }
    }

    private static Item colorItem(ChatFormatting color) {
        String path = switch (color) {
            case BLACK -> "black_dye";
            case DARK_BLUE, BLUE -> "blue_dye";
            case DARK_AQUA -> "cyan_dye";
            case AQUA -> "light_blue_dye";
            case DARK_GREEN -> "green_dye";
            case GREEN -> "lime_dye";
            case DARK_RED, RED -> "red_dye";
            case DARK_PURPLE -> "purple_dye";
            case LIGHT_PURPLE -> "magenta_dye";
            case GOLD -> "orange_dye";
            case YELLOW -> "yellow_dye";
            case DARK_GRAY -> "gray_dye";
            case GRAY -> "light_gray_dye";
            case WHITE -> "white_dye";
            default -> "paper";
        };
        return IdentifierCompat.registryGetOptional(BuiltInRegistries.ITEM,
                IdentifierCompat.withDefaultNamespace(path)).orElse(Items.PAPER);
    }

    private static class CategoryMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager eco;
        private final Origin origin;
        private final SimpleContainer container = new SimpleContainer(54);
        private final List<String> categories;
        private final Set<String> inShop;
        private final int[] slotToIndex = new int[54];
        private int page;

        CategoryMenu(int id, Inventory inv, ServerPlayer viewer, EconomyManager eco, Origin origin, int page) {
            super(MenuType.GENERIC_9x6, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.eco = eco;
            this.origin = origin;
            this.categories = eco.getPrices().topCategoriesInShopOrder();
            this.inShop = new HashSet<>(eco.getPrices().buyTopCategories());
            this.page = Math.clamp(page, 0, Math.max(0, MenuUiSupport.totalPages(categories.size(), GRID_SLOTS) - 1));

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, 54)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + 6 * 18 + 14)) {
                this.addSlot(slot);
            }
            render();
        }

        private void render() {
            container.clearContent();
            java.util.Arrays.fill(slotToIndex, -1);
            int start = page * GRID_SLOTS;
            int totalPages = MenuUiSupport.totalPages(categories.size(), GRID_SLOTS);
            PriceRegistry prices = eco.getPrices();

            for (int i = 0; i < GRID_SLOTS; i++) {
                int index = start + i;
                if (index >= categories.size()) break;

                String category = categories.get(index);
                int slot = ShopDisplay.STAR_SLOT_ORDER.get(i);
                container.setItem(slot, categoryButton(t, prices, viewer, category, inShop.contains(category),
                        prices.allSubcategories(category).size()));
                slotToIndex[slot] = index;
            }

            if (categories.isEmpty()) {
                container.setItem(22, MenuUiSupport.emptyState(t.tr("economycraft.admin.shop.empty.name"),
                        t.tr("economycraft.admin.shop.empty.desc1"), t.tr("economycraft.admin.shop.empty.desc2")));
            }

            container.setItem(NAV, MenuUiSupport.backButton(t));
            container.setItem(NAV + 1, MenuUiSupport.button(Items.WRITABLE_BOOK, t.tr("economycraft.admin.shop.add.name"), ChatFormatting.GREEN,
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.add.desc")),
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.add.desc_custom1")),
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.add.desc_custom2"))));
            container.setItem(NAV + 2, MenuUiSupport.button(Items.CAULDRON, t.tr("economycraft.admin.shop.removed.name"), ChatFormatting.RED,
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.removed.desc1")),
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.removed.desc2")),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.total"), String.valueOf(prices.removedEntries().size()),
                            MenuUiSupport.LABEL_PRIMARY_COLOR)));

            if (page > 0) container.setItem(NAV + 3, MenuUiSupport.prevPageButton(t));
            container.setItem(NAV + 4, MenuUiSupport.pageIndicator(t, page, totalPages));
            if (start + GRID_SLOTS < categories.size()) container.setItem(NAV + 5, MenuUiSupport.nextPageButton(t));

            container.setItem(NAV + 7, MenuUiSupport.button(Items.CHEST, t.tr("economycraft.admin.shop.all.name"), ChatFormatting.GOLD,
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.total"), String.valueOf(prices.allEntries().size()),
                            MenuUiSupport.LABEL_PRIMARY_COLOR)));
            container.setItem(NAV + 8, MenuUiSupport.searchButton(t));

            MenuUiSupport.fillBackground(container);
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= 54) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            if (slot < GRID_SLOTS) {
                int index = slotToIndex[slot];
                if (index >= 0 && index < categories.size()) {
                    EconomySounds.click(viewer);
                    String category = categories.get(index);
                    if (dragType == 1) {
                        int returnPage = page;
                        openCategoryEditor(viewer, eco, origin, category, p -> openRoot(p, eco, origin, returnPage));
                    } else {
                        openTop(viewer, eco, origin, category);
                    }
                }
                return true;
            }
            if (slot == NAV) {
                EconomySounds.click(viewer);
                exit(viewer, eco, origin);
                return true;
            }
            if (slot == NAV + 1) {
                EconomySounds.click(viewer);
                MenuUiSupport.close(viewer);
                int returnPage = page;
                startAdd(viewer, eco, origin, null, p -> openRoot(p, eco, origin, returnPage));
                return true;
            }
            if (slot == NAV + 2) {
                EconomySounds.click(viewer);
                openRemoved(viewer, eco, origin, null, 0);
                return true;
            }
            if (slot == NAV + 3 && page > 0) { EconomySounds.page(viewer); page--; render(); return true; }
            if (slot == NAV + 5 && (page + 1) * GRID_SLOTS < categories.size()) { EconomySounds.page(viewer); page++; render(); return true; }
            if (slot == NAV + 7) {
                EconomySounds.click(viewer);
                openList(viewer, eco, origin, null, null, 0);
                return true;
            }
            if (slot == NAV + 8) {
                EconomySounds.click(viewer);
                TextInputUi.openSearch(viewer, t.tr("economycraft.admin.shop.search.title"), (p, q) -> openList(p, eco, origin, null, q, 0));
                return true;
            }
            return true;
        }
    }

    private static class SubcategoryMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager eco;
        private final Origin origin;
        private final String top;
        private final SimpleContainer container = new SimpleContainer(54);
        private final List<String> subcategories;
        private final Set<String> inShop;
        private int page;

        SubcategoryMenu(int id, Inventory inv, ServerPlayer viewer, EconomyManager eco, Origin origin, String top, int page) {
            super(MenuType.GENERIC_9x6, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.eco = eco;
            this.origin = origin;
            this.top = top;
            PriceRegistry prices = eco.getPrices();
            this.subcategories = new ArrayList<>(prices.subcategoriesInShopOrder(top));
            if (!prices.allByCategory(top).isEmpty()) subcategories.add(OWN_ITEMS);
            this.inShop = new HashSet<>(prices.buySubcategories(top));
            this.page = Math.clamp(page, 0, Math.max(0, MenuUiSupport.totalPages(subcategories.size(), GRID_SLOTS) - 1));

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, 54)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + 6 * 18 + 14)) {
                this.addSlot(slot);
            }
            render();
        }

        private void render() {
            container.clearContent();
            int start = page * GRID_SLOTS;
            int totalPages = MenuUiSupport.totalPages(subcategories.size(), GRID_SLOTS);
            PriceRegistry prices = eco.getPrices();

            for (int i = 0; i < GRID_SLOTS; i++) {
                int index = start + i;
                if (index >= subcategories.size()) break;

                String sub = subcategories.get(index);
                container.setItem(i, OWN_ITEMS.equals(sub)
                        ? ownItemsButton(prices)
                        : categoryButton(t, prices, viewer, top + "." + sub, inShop.contains(sub), 0));
            }

            if (subcategories.isEmpty()) {
                container.setItem(22, MenuUiSupport.emptyState(t.tr("economycraft.admin.shop.list.empty.name")));
            }

            container.setItem(NAV, MenuUiSupport.backButton(t));
            if (page > 0) container.setItem(NAV + 3, MenuUiSupport.prevPageButton(t));
            container.setItem(NAV + 4, MenuUiSupport.pageIndicator(t, page, totalPages));
            if (start + GRID_SLOTS < subcategories.size()) container.setItem(NAV + 5, MenuUiSupport.nextPageButton(t));

            MenuUiSupport.fillFooter(container);
        }

        private ItemStack ownItemsButton(PriceRegistry prices) {
            List<PriceRegistry.PriceEntry> own = prices.allByCategory(top);
            ItemStack icon = ShopDisplay.createDisplayStack(own.get(0), viewer);
            if (icon.isEmpty()) icon = new ItemStack(Items.BOOK);
            icon.setCount(1);
            icon.set(DataComponents.CUSTOM_NAME, t.tr("economycraft.shop.category.other_items")
                    .withStyle(s -> s.withItalic(false).withBold(true)
                            .withColor(ShopDisplay.getCategoryColor(prices, top, top))));
            icon.set(DataComponents.LORE, new ItemLore(List.of(
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.label.id"), top, MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.items"), String.valueOf(own.size()),
                            MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), t.tr("economycraft.admin.shop.category.edit_items"),
                            MenuUiSupport.LABEL_SECONDARY_COLOR))));
            return icon;
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= 54) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            if (slot < GRID_SLOTS) {
                int index = page * GRID_SLOTS + slot;
                if (index < subcategories.size()) {
                    String sub = subcategories.get(index);
                    if (OWN_ITEMS.equals(sub)) {
                        if (dragType != 1) {
                            EconomySounds.click(viewer);
                            openList(viewer, eco, origin, top, null, 0);
                        }
                        return true;
                    }
                    EconomySounds.click(viewer);
                    String category = top + "." + sub;
                    if (dragType == 1) {
                        openCategoryEditor(viewer, eco, origin, category, p -> openTop(p, eco, origin, top));
                    } else {
                        openList(viewer, eco, origin, category, null, 0);
                    }
                }
                return true;
            }
            if (slot == NAV) {
                EconomySounds.click(viewer);
                openRoot(viewer, eco, origin, 0);
                return true;
            }
            if (slot == NAV + 3 && page > 0) { EconomySounds.page(viewer); page--; render(); return true; }
            if (slot == NAV + 5 && (page + 1) * GRID_SLOTS < subcategories.size()) { EconomySounds.page(viewer); page++; render(); return true; }
            return true;
        }
    }

    private static class ListMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager eco;
        private final Origin origin;
        @Nullable private final String category;
        @Nullable private final String query;
        private final SimpleContainer container = new SimpleContainer(54);
        private final List<PriceRegistry.PriceEntry> entries;
        private final boolean removed;
        private int page;

        ListMenu(int id, Inventory inv, ServerPlayer viewer, EconomyManager eco, Origin origin,
                 @Nullable String category, @Nullable String query, int page, boolean removed) {
            super(MenuType.GENERIC_9x6, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.eco = eco;
            this.origin = origin;
            this.category = category;
            this.query = query;
            this.removed = removed;
            this.entries = removed
                    ? (query != null ? eco.getPrices().searchRemoved(ItemSearch.of(query, viewer)) : eco.getPrices().removedEntries())
                    : resolve(eco.getPrices(), category, query, viewer);
            this.page = Math.clamp(page, 0, Math.max(0, MenuUiSupport.totalPages(entries.size(), GRID_SLOTS) - 1));

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, 54)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + 6 * 18 + 14)) {
                this.addSlot(slot);
            }
            render();
        }

        private static List<PriceRegistry.PriceEntry> resolve(PriceRegistry prices, @Nullable String category,
                                                              @Nullable String query, ServerPlayer viewer) {
            if (query != null) return prices.searchAll(ItemSearch.of(query, viewer), category);
            if (category != null) return prices.allByCategory(category);
            List<PriceRegistry.PriceEntry> all = new ArrayList<>(prices.allEntries());
            all.sort((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(a.key(), b.key()));
            return all;
        }

        private void render() {
            container.clearContent();
            int start = page * GRID_SLOTS;
            int totalPages = MenuUiSupport.totalPages(entries.size(), GRID_SLOTS);

            for (int i = 0; i < GRID_SLOTS; i++) {
                int index = start + i;
                if (index >= entries.size()) break;

                PriceRegistry.PriceEntry entry = entries.get(index);
                ItemStack display = ShopDisplay.createDisplayStack(entry, viewer);
                if (display.isEmpty()) display = new ItemStack(Items.BARRIER);
                display.setCount(1);

                Draft itemDraft = toDraft(entry, viewer);
                List<Component> lore = new ArrayList<>(draftLore(t, itemDraft,
                        removed ? List.of() : dynamicPriceLines(t, eco, itemDraft)));
                lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), removed ? t.tr("economycraft.admin.shop.removed.put_back") : t.tr("economycraft.admin.shop.edit"),
                        MenuUiSupport.LABEL_SECONDARY_COLOR));
                display.set(DataComponents.LORE, new ItemLore(lore));
                container.setItem(i, display);
            }

            if (entries.isEmpty()) {
                container.setItem(22, query != null
                        ? MenuUiSupport.noMatches(t, query)
                        : removed
                        ? MenuUiSupport.emptyState(t.tr("economycraft.admin.shop.removed.empty.name"), t.tr("economycraft.admin.shop.removed.empty.desc"))
                        : MenuUiSupport.emptyState(t.tr("economycraft.admin.shop.list.empty.name"), t.tr("economycraft.admin.shop.list.empty.desc")));
            }

            container.setItem(NAV, MenuUiSupport.backButton(t));
            if (!removed) {
                container.setItem(NAV + 1, MenuUiSupport.button(Items.WRITABLE_BOOK, t.tr("economycraft.admin.shop.add.name"), ChatFormatting.GREEN,
                        MenuUiSupport.hint(category != null
                                ? t.tr("economycraft.admin.shop.add.lands_in", category)
                                : t.tr("economycraft.admin.shop.add.desc"))));
            }

            if (page > 0) container.setItem(NAV + 3, MenuUiSupport.prevPageButton(t));
            container.setItem(NAV + 4, MenuUiSupport.pageIndicator(t, page, totalPages));
            if (start + GRID_SLOTS < entries.size()) container.setItem(NAV + 5, MenuUiSupport.nextPageButton(t));

            container.setItem(NAV + 8, query != null
                    ? MenuUiSupport.clearSearchButton(t, query)
                    : MenuUiSupport.searchButton(t));

            MenuUiSupport.fillFooter(container);
        }

        private Consumer<ServerPlayer> backHere() {
            int returnPage = page;
            return p -> reopen(p, query, returnPage);
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= 54) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            if (slot < GRID_SLOTS) {
                int index = page * GRID_SLOTS + slot;
                if (index < entries.size()) {
                    if (removed) {
                        restoreAt(index);
                    } else {
                        EconomySounds.click(viewer);
                        openEditor(viewer, eco, origin, toDraft(entries.get(index), viewer), backHere());
                    }
                }
                return true;
            }
            if (slot == NAV) {
                EconomySounds.click(viewer);
                if (removed) {
                    openRoot(viewer, eco, origin, 0);
                } else {
                    openParent(viewer, eco, origin, category);
                }
                return true;
            }
            if (slot == NAV + 1 && !removed) {
                EconomySounds.click(viewer);
                MenuUiSupport.close(viewer);
                startAdd(viewer, eco, origin, category, backHere());
                return true;
            }
            if (slot == NAV + 3 && page > 0) { EconomySounds.page(viewer); page--; render(); return true; }
            if (slot == NAV + 5 && (page + 1) * GRID_SLOTS < entries.size()) { EconomySounds.page(viewer); page++; render(); return true; }
            if (slot == NAV + 8) {
                EconomySounds.click(viewer);
                if (query != null) {
                    reopen(viewer, null, 0);
                } else {
                    Component title = removed
                            ? t.tr("economycraft.admin.shop.removed.search_input_title")
                            : category == null
                            ? t.tr("economycraft.admin.shop.search.title")
                            : t.tr("economycraft.admin.shop.search.category_title", categoryName(eco.getPrices(), category));
                    TextInputUi.openSearch(viewer, title, (p, q) -> reopen(p, q, 0));
                }
                return true;
            }
            return true;
        }

        private void reopen(ServerPlayer player, @Nullable String newQuery, int newPage) {
            if (removed) {
                openRemoved(player, eco, origin, newQuery, newPage);
            } else {
                openList(player, eco, origin, category, newQuery, newPage);
            }
        }

        private void restoreAt(int index) {
            PriceRegistry.PriceEntry entry = entries.get(index);
            Component name = Translations.itemName(ShopDisplay.createDisplayStack(entry, viewer));
            PriceRegistry.PriceEntry restored = restore(viewer, eco, entry.key(), null);
            if (restored == null) return;
            EconomySounds.click(viewer);
            viewer.sendSystemMessage(t.tr("economycraft.admin.shop.removed.restored", name,
                            categoryName(eco.getPrices(), restored.category()))
                    .withStyle(ChatFormatting.GREEN));
            reopen(viewer, query, page);
        }
    }

    private static class CategoryEditorMenu extends CompatMenu {
        private static final int CATEGORY = 4;
        private static final int DELETE = 8;
        private static final int NAME = 10;
        private static final int COLOR = 12;
        private static final int ICON = 14;
        private static final int ENABLED = 16;
        private static final int DYNAMIC_PRICE = 17;
        private static final int BACK = 18;

        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager eco;
        private final Origin origin;
        private final CategoryDraft draft;
        private final Consumer<ServerPlayer> back;
        private final SimpleContainer container = new SimpleContainer(27);

        CategoryEditorMenu(int id, Inventory inv, ServerPlayer viewer, EconomyManager eco, Origin origin,
                           CategoryDraft draft, Consumer<ServerPlayer> back) {
            super(MenuType.GENERIC_9x3, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.eco = eco;
            this.origin = origin;
            this.draft = draft;
            this.back = back;

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, 27)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + 3 * 18 + 14)) {
                this.addSlot(slot);
            }
            render();
        }

        private ChatFormatting effectiveColor() {
            return draft.color() != null ? draft.color() : ShopDisplay.getCategoryColor(draft.key());
        }

        private void render() {
            container.clearContent();

            ItemStack display = categoryIcon(draft.key(), eco.getPrices(), viewer);
            display.setCount(1);
            display.set(DataComponents.CUSTOM_NAME, Component.literal(categoryDraftName(draft))
                    .withStyle(s -> s.withItalic(false).withBold(true).withColor(effectiveColor())));
            display.set(DataComponents.LORE, new ItemLore(List.of(
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.label.id"), draft.key(), MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.items"), String.valueOf(eco.getPrices().categoryItemCount(draft.key())),
                            MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.status"), draft.enabled() ? t.tr("economycraft.common.on") : t.tr("economycraft.common.off"),
                            MenuUiSupport.LABEL_PRIMARY_COLOR))));
            container.setItem(CATEGORY, display);

            container.setItem(NAME, MenuUiSupport.button(Items.NAME_TAG, t.tr("economycraft.admin.shop.category.name.name"), ChatFormatting.AQUA,
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.category.name.desc")),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"), categoryDraftName(draft), MenuUiSupport.LABEL_PRIMARY_COLOR)));

            container.setItem(COLOR, MenuUiSupport.button(colorItem(effectiveColor()), t.tr("economycraft.admin.shop.category.color.name"), effectiveColor(),
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.category.color.desc")),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"), draft.color() == null
                                    ? t.tr("economycraft.admin.shop.default") : AdminShopTexts.colorName(t, draft.color()),
                            MenuUiSupport.LABEL_PRIMARY_COLOR)));

            ItemStack icon = categoryIcon(draft.key(), eco.getPrices(), viewer);
            icon.setCount(1);
            icon.set(DataComponents.CUSTOM_NAME, t.tr("economycraft.admin.shop.category.icon.name")
                    .withStyle(s -> s.withItalic(false).withBold(true).withColor(ChatFormatting.YELLOW)));
            List<Component> iconLore = new ArrayList<>();
            iconLore.add(MenuUiSupport.hint(t.tr("economycraft.admin.shop.category.icon.desc")));
            iconLore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"), draft.icon() == null ? t.tr("economycraft.admin.shop.default") : Component.literal(draft.icon()),
                    MenuUiSupport.LABEL_PRIMARY_COLOR));
            if (draft.icon() != null) {
                iconLore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.right_click"), t.tr("economycraft.admin.shop.reset_to_default"),
                        MenuUiSupport.LABEL_SECONDARY_COLOR));
            }
            icon.set(DataComponents.LORE, new ItemLore(iconLore));
            container.setItem(ICON, icon);

            container.setItem(ENABLED, MenuUiSupport.button(
                    draft.enabled() ? ItemsCompat.limeStainedGlassPane() : ItemsCompat.redStainedGlassPane(),
                    t.tr("economycraft.admin.shop.category.status.name"), draft.enabled() ? ChatFormatting.GREEN : ChatFormatting.RED,
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.category.status.desc")),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"), draft.enabled() ? t.tr("economycraft.common.on") : t.tr("economycraft.common.off"),
                            MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), draft.enabled() ? t.tr("economycraft.common.turn_off") : t.tr("economycraft.common.turn_on"),
                            MenuUiSupport.LABEL_SECONDARY_COLOR)));

            container.setItem(DYNAMIC_PRICE, dynamicPriceToggleButton(t, draft.dynamicPriceEnabled(),
                    t.tr("economycraft.admin.shop.category.dynamic_desc")));

            Component deleteHint = PriceRegistry.MISC.equalsIgnoreCase(draft.key())
                    ? MenuUiSupport.hint(t.tr("economycraft.admin.shop.category.delete.fallback"))
                    : MenuUiSupport.hint(t.tr("economycraft.admin.shop.category.delete.desc"));
            container.setItem(DELETE, MenuUiSupport.button(Items.TNT, t.tr("economycraft.admin.shop.category.delete.name"),
                    ChatFormatting.DARK_RED,
                    deleteHint));

            container.setItem(BACK, MenuUiSupport.backButton(t, t.tr("economycraft.admin.shop.already_saved")));
            MenuUiSupport.fillBackground(container);
        }

        private void editIcon() {
            ItemPickerUi.open(viewer, t.tr("economycraft.admin.shop.category.icon.pick_title"), ItemPickerUi.Source.INVENTORY_AND_ALL, null,
                    (picker, choice) -> {
                        IdentifierCompat.Id id = IdentifierCompat.wrap(
                                BuiltInRegistries.ITEM.getKey(choice.prototype().getItem()));
                        if (id == null) {
                            picker.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.admin.shop.category.icon.error"),
                                    ChatFormatting.RED));
                            openCategoryEditor(picker, eco, origin, draft.key(), back);
                            return;
                        }
                        updateCategory(picker, eco, origin, draft.withIcon(id.asString()), back);
                    },
                    p -> openCategoryEditor(p, eco, origin, draft.key(), back));
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= 27) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            switch (slot) {
                case NAME -> {
                    EconomySounds.click(viewer);
                    TextInputUi.open(viewer, t.tr("economycraft.admin.shop.category.name.input_title"), categoryDraftName(draft), Items.NAME_TAG,
                            v -> TextInputUi.useLabel(t, v), t.tr("economycraft.common.input.type_name"),
                            (p, text) -> updateCategory(p, eco, origin, draft.withName(text), back));
                }
                case COLOR -> {
                    EconomySounds.click(viewer);
                    MenuUiSupport.openMenu(viewer, t.tr("economycraft.admin.shop.category.color.title"),
                            (id, inv) -> new CategoryColorMenu(id, inv, viewer, eco, origin, draft, back));
                }
                case ICON -> {
                    EconomySounds.click(viewer);
                    if (dragType == 1 && draft.icon() != null) {
                        updateCategory(viewer, eco, origin, draft.withIcon(null), back);
                    } else {
                        editIcon();
                    }
                }
                case ENABLED -> {
                    EconomySounds.click(viewer);
                    updateCategory(viewer, eco, origin, draft.withEnabled(!draft.enabled()), back);
                }
                case DYNAMIC_PRICE -> {
                    EconomySounds.click(viewer);
                    updateCategory(viewer, eco, origin, draft.withDynamicPriceEnabled(!draft.dynamicPriceEnabled()), back);
                }
                case DELETE -> {
                    if (PriceRegistry.MISC.equalsIgnoreCase(draft.key())) {
                        EconomySounds.failure(viewer);
                        viewer.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.admin.shop.category.delete.misc"),
                                ChatFormatting.RED));
                        render();
                    } else {
                        EconomySounds.click(viewer);
                        confirmCategoryDelete(viewer, eco, origin, draft, back);
                    }
                }
                case BACK -> {
                    EconomySounds.click(viewer);
                    back.accept(viewer);
                }
                default -> {
                }
            }
            return true;
        }
    }

    private static class CategoryColorMenu extends CompatMenu {
        private static final int BACK = 18;

        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager eco;
        private final Origin origin;
        private final CategoryDraft draft;
        private final Consumer<ServerPlayer> back;
        private final SimpleContainer container = new SimpleContainer(27);

        CategoryColorMenu(int id, Inventory inv, ServerPlayer viewer, EconomyManager eco, Origin origin,
                          CategoryDraft draft, Consumer<ServerPlayer> back) {
            super(MenuType.GENERIC_9x3, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.eco = eco;
            this.origin = origin;
            this.draft = draft;
            this.back = back;

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, 27)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + 3 * 18 + 14)) {
                this.addSlot(slot);
            }
            render();
        }

        private void render() {
            container.clearContent();
            boolean defaultSelected = draft.color() == null;
            container.setItem(0, MenuUiSupport.button(Items.PAPER, t.tr("economycraft.admin.shop.default"), defaultSelected
                            ? ChatFormatting.GREEN : ChatFormatting.WHITE,
                    defaultSelected ? MenuUiSupport.line(t.tr("economycraft.admin.shop.currently_selected"), ChatFormatting.GREEN)
                            : MenuUiSupport.hint(t.tr("economycraft.admin.shop.category.color.default_desc"))));

            for (int i = 0; i < ShopDisplay.CATEGORY_COLORS.size(); i++) {
                ChatFormatting color = ShopDisplay.CATEGORY_COLORS.get(i);
                boolean selected = color == draft.color();
                container.setItem(i + 1, MenuUiSupport.button(colorItem(color),
                        AdminShopTexts.colorName(t, color), selected ? ChatFormatting.GREEN : color,
                        selected ? MenuUiSupport.line(t.tr("economycraft.admin.shop.currently_selected"), ChatFormatting.GREEN)
                                : MenuUiSupport.hint(t.tr("economycraft.admin.shop.category.color.click"))));
            }

            container.setItem(BACK, MenuUiSupport.backButton(t));
            MenuUiSupport.fillBackground(container);
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= 27) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            if (slot == 0) {
                EconomySounds.click(viewer);
                updateCategory(viewer, eco, origin, draft.withColor(null), back);
                return true;
            }
            int colorIndex = slot - 1;
            if (colorIndex >= 0 && colorIndex < ShopDisplay.CATEGORY_COLORS.size()) {
                EconomySounds.click(viewer);
                updateCategory(viewer, eco, origin,
                        draft.withColor(ShopDisplay.CATEGORY_COLORS.get(colorIndex)), back);
                return true;
            }
            if (slot == BACK) {
                EconomySounds.click(viewer);
                openCategoryEditor(viewer, eco, origin, draft.key(), back);
                return true;
            }
            return true;
        }
    }

    private static void confirmCategoryDelete(ServerPlayer player, EconomyManager eco, Origin origin,
                                              CategoryDraft draft, Consumer<ServerPlayer> back) {
        Translator t = Translations.of(player);
        int itemCount = eco.getPrices().categoryItemCount(draft.key());
        ItemStack subject = categoryIcon(draft.key(), eco.getPrices(), player);
        subject.set(DataComponents.CUSTOM_NAME, Component.literal(categoryDraftName(draft))
                .withStyle(s -> s.withItalic(false).withBold(true).withColor(ChatFormatting.RED)));
        List<Component> lore = List.of(
                MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.items"), String.valueOf(itemCount), MenuUiSupport.LABEL_PRIMARY_COLOR),
                MenuUiSupport.line(t.tr("economycraft.admin.shop.category.delete.warning1"), ChatFormatting.RED),
                MenuUiSupport.hint(t.tr("economycraft.admin.shop.category.delete.warning2")),
                MenuUiSupport.hint(t.tr("economycraft.admin.shop.category.delete.warning3")));

        ConfirmUi.open(player, t.tr("economycraft.admin.shop.category.delete.title"), subject, t.tr("economycraft.admin.shop.category.delete.confirm"), lore,
                p -> {
                    boolean ok = eco.getPrices().deleteCategory(draft.key());
                    if (ok) EconomySounds.click(p); else EconomySounds.failure(p);
                    p.sendSystemMessage(ok
                            ? AdminShopTexts.categoryDeleted(Translations.of(p), categoryDraftName(draft), itemCount)
                                    .withStyle(ChatFormatting.GREEN)
                            : MenuUiSupport.line(t.tr("economycraft.admin.error.prices_write"),
                                    ChatFormatting.RED));
                    back.accept(p);
                },
                p -> openCategoryEditor(p, eco, origin, draft.key(), back));
    }

    private static class EditorMenu extends CompatMenu {
        private static final int ITEM = 4;
        private static final int DELETE = 8;
        private static final int BUY = 10;
        private static final int SELL = 12;
        private static final int STACK = 14;
        private static final int CATEGORY = 16;
        private static final int DYNAMIC_PRICE = 17;
        private static final int BACK = 18;

        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager eco;
        private final Origin origin;
        private final Draft draft;
        private final Consumer<ServerPlayer> back;
        private final SimpleContainer container = new SimpleContainer(27);

        EditorMenu(int id, Inventory inv, ServerPlayer viewer, EconomyManager eco, Origin origin, Draft draft,
                   Consumer<ServerPlayer> back) {
            super(MenuType.GENERIC_9x3, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.eco = eco;
            this.origin = origin;
            this.draft = draft;
            this.back = back;

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, 27)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + 3 * 18 + 14)) {
                this.addSlot(slot);
            }
            render();
        }

        private void render() {
            container.clearContent();

            List<Component> dynamicLines = dynamicPriceLines(t, eco, draft);

            ItemStack display = draft.display().copy();
            display.setCount(1);
            List<Component> lore = new ArrayList<>(draftLore(t, draft, dynamicLines));
            lore.add(MenuUiSupport.italicHint(Component.literal(draft.key())));
            display.set(DataComponents.LORE, new ItemLore(lore));
            container.setItem(ITEM, display);

            List<Component> buyLore = new ArrayList<>();
            buyLore.add(MenuUiSupport.hint(t.tr("economycraft.admin.shop.item.buy.desc")));
            if (!dynamicLines.isEmpty()) {
                buyLore.addAll(dynamicLines);
            } else {
                buyLore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"), draft.unitBuy() > 0
                        ? Component.literal(EconomyCraft.formatMoney(draft.unitBuy())) : t.tr("economycraft.admin.shop.not_for_sale"), MenuUiSupport.LABEL_PRIMARY_COLOR));
            }
            buyLore.add(MenuUiSupport.italicHint(t.tr("economycraft.admin.shop.item.buy.hint")));
            container.setItem(BUY, MenuUiSupport.button(Items.GOLD_INGOT, t.tr("economycraft.admin.shop.item.buy.name"), ChatFormatting.GOLD,
                    buyLore.toArray(new Component[0])));

            container.setItem(SELL, MenuUiSupport.button(Items.EMERALD, t.tr("economycraft.admin.shop.item.sell.name"), ChatFormatting.GREEN,
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.item.sell.desc")),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"), draft.unitSell() > 0
                            ? Component.literal(EconomyCraft.formatMoney(draft.unitSell())) : t.tr("economycraft.admin.shop.not_sellable"), MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.italicHint(t.tr("economycraft.admin.shop.item.sell.hint"))));

            container.setItem(STACK, MenuUiSupport.button(Items.CHEST, t.tr("economycraft.admin.shop.item.bulk.name"), ChatFormatting.AQUA,
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.item.bulk.desc")),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"), String.valueOf(draft.stack()), MenuUiSupport.LABEL_PRIMARY_COLOR)));

            container.setItem(CATEGORY, MenuUiSupport.button(Items.BOOK, t.tr("economycraft.admin.shop.label.category"), ChatFormatting.YELLOW,
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.item.category.desc")),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"), draft.category(), MenuUiSupport.LABEL_PRIMARY_COLOR)));

            container.setItem(DYNAMIC_PRICE, dynamicPriceToggleButton(t, draft.dynamicPriceEnabled(),
                    t.tr("economycraft.admin.shop.item.dynamic_desc")));

            container.setItem(DELETE, MenuUiSupport.button(Items.TNT, t.tr("economycraft.admin.shop.item.remove.name"),
                    ChatFormatting.DARK_RED,
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.item.remove.desc1")),
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.item.remove.desc2"))));

            container.setItem(BACK, MenuUiSupport.backButton(t, t.tr("economycraft.admin.shop.already_saved")));

            MenuUiSupport.fillBackground(container);
        }

        private void update(Draft next) {
            if (store(viewer, eco, next)) {
                EconomySounds.click(viewer);
                openEditor(viewer, eco, origin, next, back);
            } else {
                back.accept(viewer);
            }
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= 27) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            switch (slot) {
                case BUY -> {
                    EconomySounds.click(viewer);
                    NumberInputUi.openMoney(viewer, t.tr("economycraft.admin.shop.item.buy.input"), draft.display(), t.tr("economycraft.admin.shop.item.buy.input"),
                            draft.unitBuy(), 0, EconomyManager.ABSOLUTE_MAX_BALANCE,
                            (p, value) -> update(draft.withBuy(value)),
                            p -> openEditor(p, eco, origin, draft, back));
                }
                case SELL -> {
                    EconomySounds.click(viewer);
                    NumberInputUi.openMoney(viewer, t.tr("economycraft.admin.shop.item.sell.input"), draft.display(), t.tr("economycraft.admin.shop.item.sell.input"),
                            draft.unitSell(), 0, EconomyManager.ABSOLUTE_MAX_BALANCE,
                            (p, value) -> update(draft.withSell(value)),
                            p -> openEditor(p, eco, origin, draft, back));
                }
                case STACK -> {
                    EconomySounds.click(viewer);
                    NumberInputUi.openCount(viewer, t.tr("economycraft.admin.shop.label.bulk_amount"), draft.display(), t.tr("economycraft.admin.shop.label.bulk_amount"),
                            draft.stack(), 1, 64,
                            (p, value) -> update(draft.withStack(value.intValue())),
                            p -> openEditor(p, eco, origin, draft, back));
                }
                case CATEGORY -> {
                    EconomySounds.click(viewer);
                    openCategoryPicker(viewer, eco, draft.category(),
                            (p, category) -> {
                                Draft next = draft.withCategory(category);
                                if (store(p, eco, next)) {
                                    openEditor(p, eco, origin, next, back);
                                } else {
                                    back.accept(p);
                                }
                            },
                            p -> openEditor(p, eco, origin, draft, back));
                }
                case DYNAMIC_PRICE -> {
                    EconomySounds.click(viewer);
                    update(draft.withDynamicPriceEnabled(!draft.dynamicPriceEnabled()));
                }
                case DELETE -> {
                    EconomySounds.click(viewer);
                    confirmDelete(viewer, eco, origin, draft, back);
                }
                case BACK -> {
                    EconomySounds.click(viewer);
                    back.accept(viewer);
                }
                default -> {
                }
            }
            return true;
        }
    }

    private static void confirmDelete(ServerPlayer player, EconomyManager eco, Origin origin, Draft draft,
                                      Consumer<ServerPlayer> back) {
        Translator t = Translations.of(player);
        List<Component> lore = new ArrayList<>(draftLore(t, draft, dynamicPriceLines(t, eco, draft)));
        lore.add(MenuUiSupport.line(t.tr("economycraft.admin.shop.item.remove.warning"), ChatFormatting.RED));

        ConfirmUi.open(player, t.tr("economycraft.admin.shop.item.remove.title"), draft.display(), t.tr("economycraft.admin.shop.item.remove.confirm"), lore,
                p -> {
                    boolean ok = eco.getPrices().remove(draft.key());
                    if (ok) EconomySounds.click(p); else EconomySounds.failure(p);
                    p.sendSystemMessage(ok
                            ? t.tr("economycraft.admin.shop.item.removed", Translations.itemName(draft.display())).withStyle(ChatFormatting.GREEN)
                            : MenuUiSupport.line(t.tr("economycraft.admin.error.prices_write"), ChatFormatting.RED));
                    back.accept(p);
                },
                p -> openEditor(p, eco, origin, draft, back));
    }

    private static class CategoryPickerMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager eco;
        @Nullable private final String current;
        private final BiConsumer<ServerPlayer, String> onChoose;
        private final Consumer<ServerPlayer> onBack;
        private final SimpleContainer container = new SimpleContainer(54);
        private final List<String> categories;
        private int page;

        CategoryPickerMenu(int id, Inventory inv, ServerPlayer viewer, EconomyManager eco, @Nullable String current,
                           BiConsumer<ServerPlayer, String> onChoose, Consumer<ServerPlayer> onBack) {
            super(MenuType.GENERIC_9x6, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.eco = eco;
            this.current = current;
            this.onChoose = onChoose;
            this.onBack = onBack;
            this.categories = collect(eco.getPrices());
            this.page = 0;

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, 54)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + 6 * 18 + 14)) {
                this.addSlot(slot);
            }
            render();
        }

        private static List<String> collect(PriceRegistry prices) {
            List<String> out = new ArrayList<>();
            for (String top : prices.topCategoriesInShopOrder()) {
                List<String> subs = prices.subcategoriesInShopOrder(top);
                if (subs.isEmpty() || !prices.allByCategory(top).isEmpty()) out.add(top);
                for (String sub : subs) out.add(top + "." + sub);
            }
            return out;
        }

        private void render() {
            container.clearContent();
            int start = page * GRID_SLOTS;
            int totalPages = MenuUiSupport.totalPages(categories.size(), GRID_SLOTS);

            for (int i = 0; i < GRID_SLOTS; i++) {
                int index = start + i;
                if (index >= categories.size()) break;

                String category = categories.get(index);
                boolean selected = current != null && category.equalsIgnoreCase(current);
                ItemStack icon = categoryIcon(category, eco.getPrices(), viewer);
                icon.setCount(1);
                icon.set(DataComponents.CUSTOM_NAME, Component.literal(
                                ShopDisplay.getCategoryName(eco.getPrices(), category, category))
                        .withStyle(s -> s.withItalic(false).withBold(true)
                                .withColor(selected ? ChatFormatting.GREEN
                                        : ShopDisplay.getCategoryColor(eco.getPrices(), category, category))));
                icon.set(DataComponents.LORE, new ItemLore(List.of(
                        MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.label.id"), category, MenuUiSupport.LABEL_PRIMARY_COLOR),
                        selected ? MenuUiSupport.line(t.tr("economycraft.admin.shop.currently_selected"), ChatFormatting.GREEN)
                                : MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), t.tr("economycraft.admin.shop.move_here"), MenuUiSupport.LABEL_SECONDARY_COLOR))));
                container.setItem(i, icon);
            }

            container.setItem(NAV, MenuUiSupport.backButton(t));
            if (page > 0) container.setItem(NAV + 3, MenuUiSupport.prevPageButton(t));
            container.setItem(NAV + 4, MenuUiSupport.pageIndicator(t, page, totalPages));
            if (start + GRID_SLOTS < categories.size()) container.setItem(NAV + 5, MenuUiSupport.nextPageButton(t));

            container.setItem(NAV + 8, MenuUiSupport.button(Items.NAME_TAG, t.tr("economycraft.admin.shop.new_category.name"), ChatFormatting.AQUA,
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.new_category.desc1")),
                    MenuUiSupport.hint(t.tr("economycraft.admin.shop.new_category.desc2"))));

            MenuUiSupport.fillFooter(container);
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= 54) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            if (slot < GRID_SLOTS) {
                int index = page * GRID_SLOTS + slot;
                if (index < categories.size()) {
                    EconomySounds.click(viewer);
                    onChoose.accept(viewer, categories.get(index));
                }
                return true;
            }
            if (slot == NAV) {
                EconomySounds.click(viewer);
                onBack.accept(viewer);
                return true;
            }
            if (slot == NAV + 3 && page > 0) { EconomySounds.page(viewer); page--; render(); return true; }
            if (slot == NAV + 5 && (page + 1) * GRID_SLOTS < categories.size()) { EconomySounds.page(viewer); page++; render(); return true; }
            if (slot == NAV + 8) {
                EconomySounds.click(viewer);
                TextInputUi.open(viewer, t.tr("economycraft.admin.shop.new_category.name"), current != null ? current : "", Items.NAME_TAG, v -> TextInputUi.useLabel(t, v), t.tr("economycraft.common.input.type_name"),
                        (p, text) -> onChoose.accept(p, sanitize(text)));
                return true;
            }
            return true;
        }

        private static String sanitize(String raw) {
            String cleaned = raw.trim().toLowerCase(Locale.ROOT)
                    .replaceAll("[^a-z0-9._ ]", "")
                    .replace(' ', '_')
                    .replaceAll("_+", "_")
                    .replaceAll("^[._]+|[._]+$", "");
            return cleaned.isBlank() ? PriceRegistry.MISC : cleaned;
        }
    }
}

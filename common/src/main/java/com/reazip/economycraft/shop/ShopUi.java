package com.reazip.economycraft.shop;

import com.reazip.economycraft.DailyReset;
import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.EconomyManager;
import com.reazip.economycraft.EconomySources;
import com.reazip.economycraft.HubUi;
import com.reazip.economycraft.PriceRegistry;
import com.reazip.economycraft.SellService;
import com.reazip.economycraft.admin.AdminShopUi;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.util.ChatCompat;
import com.reazip.economycraft.util.ClickKind;
import com.reazip.economycraft.util.CompatMenu;
import com.reazip.economycraft.util.ContainerPreviewUi;
import com.reazip.economycraft.util.EconomyPermissions;
import com.reazip.economycraft.util.EconomyPermissions.Nodes;
import com.reazip.economycraft.util.EconomySounds;
import com.reazip.economycraft.util.ItemSearch;
import com.reazip.economycraft.util.MenuUiSupport;
import com.reazip.economycraft.util.SortMode;
import com.reazip.economycraft.util.TextInputUi;
import com.reazip.economycraft.util.TransactionItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class ShopUi {
    private ShopUi() {}

    public static void open(ServerPlayer player, EconomyManager eco) {
        open(player, eco, null);
    }

    public static void open(ServerPlayer player, EconomyManager eco, @Nullable String category) {
        if (!MenuUiSupport.checkOrDeny(player, EconomyPermissions.checkCommand(player, Nodes.COMMAND_SHOP))) return;
        if (category == null || category.isBlank()) {
            openRoot(player, eco);
            return;
        }

        PriceRegistry prices = eco.getPrices();
        String cat = category.trim();
        if (!prices.isCategoryEnabled(cat)) {
            openRoot(player, eco);
            return;
        }
        if (cat.contains(".")) {
            openItems(player, eco, cat);
            return;
        }

        List<String> subs = prices.buySubcategories(cat);
        if (!subs.isEmpty()) {
            openSubcategories(player, eco, cat);
            return;
        }

        openItems(player, eco, cat);
    }

    public static void openSearch(ServerPlayer player, EconomyManager eco, String query) {
        if (!MenuUiSupport.checkOrDeny(player, EconomyPermissions.checkCommand(player, Nodes.COMMAND_SHOP))) return;
        openSearchResults(player, eco, null, null, query, 0, SortMode.DEFAULT);
    }

    private static void openSearchResults(ServerPlayer player, EconomyManager eco, @Nullable String category,
                                          @Nullable String displayTitle, String query, int page, SortMode sort) {
        MenuUiSupport.openMenu(player, Translations.of(player).tr("economycraft.input.text.search", query), (id, inv) ->
                new ItemMenu(id, inv, eco, category, displayTitle, query, page, player, sort));
    }

    private static void openRoot(ServerPlayer player, EconomyManager eco) {
        MenuUiSupport.openMenu(player, Translations.of(player).tr("economycraft.shop.title"), (id, inv) -> new CategoryMenu(id, inv, eco, player));
    }

    private static void openSubcategories(ServerPlayer player, EconomyManager eco, String topCategory) {
        MenuUiSupport.openMenu(player, Component.literal(ShopDisplay.getCategoryName(eco.getPrices(), topCategory, topCategory)), (id, inv) ->
                new SubcategoryMenu(id, inv, eco, topCategory, player));
    }

    private static void openItems(ServerPlayer player, EconomyManager eco, String category) {
        openItems(player, eco, category, null, 0, SortMode.DEFAULT);
    }

    private static void openItems(ServerPlayer player, EconomyManager eco, String category, @Nullable String displayTitle) {
        openItems(player, eco, category, displayTitle, 0, SortMode.DEFAULT);
    }

    private static void openItems(ServerPlayer player, EconomyManager eco, String category,
                                  @Nullable String displayTitle, int page, SortMode sort) {
        String title = ShopDisplay.getCategoryName(eco.getPrices(), category,
                displayTitle != null ? displayTitle : category);
        MenuUiSupport.openMenu(player, Component.literal(title), (id, inv) ->
                new ItemMenu(id, inv, eco, category, displayTitle, null, page, player, sort));
    }

    private static class CategoryMenu extends CompatMenu {
        private final EconomyManager eco;
        private final PriceRegistry prices;
        private final ServerPlayer viewer;
        private final Translator t;
        private List<String> categories = new ArrayList<>();
        private final SimpleContainer container;
        private final int itemsPerPage = 45;
        private final int navRowStart = 45;
        private final int[] slotToIndex = new int[54];
        private int page;

        CategoryMenu(int id, Inventory inv, EconomyManager eco, ServerPlayer viewer) {
            super(MenuType.GENERIC_9x6, id);
            this.eco = eco;
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.prices = eco.getPrices();

            refreshCategories();
            this.container = new SimpleContainer(54);
            setupSlots(inv);
            updatePage();
        }

        private void refreshCategories() {
            categories = new ArrayList<>();
            for (String cat : prices.buyTopCategories()) {
                if (ShopDisplay.hasItems(prices, cat, true)) categories.add(cat);
            }
        }

        private void setupSlots(Inventory inv) {
            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, 54)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + 6 * 18 + 14)) {
                this.addSlot(slot);
            }
        }

        private void updatePage() {
            container.clearContent();
            java.util.Arrays.fill(slotToIndex, -1);
            int start = page * itemsPerPage;
            int totalPages = MenuUiSupport.totalPages(categories.size(), itemsPerPage);

            for (int i = 0; i < itemsPerPage; i++) {
                int idx = start + i;
                if (idx >= categories.size()) break;

                String cat = categories.get(idx);
                ItemStack icon = ShopDisplay.createCategoryIcon(cat, cat, prices, viewer, true);
                if (icon.isEmpty()) continue;

                icon.set(DataComponents.CUSTOM_NAME, Component.literal(ShopDisplay.getCategoryName(prices, cat, cat))
                        .withStyle(s -> s.withItalic(false)
                                .withColor(ShopDisplay.getCategoryColor(prices, cat, cat)).withBold(true)));
                icon.set(DataComponents.LORE, new ItemLore(List.of(MenuUiSupport.hint(t.tr("economycraft.shop.category.click_to_view")))));
                int slot = ShopDisplay.STAR_SLOT_ORDER.get(i);
                container.setItem(slot, icon);
                slotToIndex[slot] = idx;
            }

            if (page > 0) container.setItem(navRowStart + 3, MenuUiSupport.prevPageButton(t));
            if (start + itemsPerPage < categories.size()) container.setItem(navRowStart + 5, MenuUiSupport.nextPageButton(t));

            container.setItem(navRowStart, MenuUiSupport.createBalanceItem(viewer));
            container.setItem(navRowStart + 4, MenuUiSupport.pageIndicator(t, page, totalPages));

            if (EconomyPermissions.checkAdmin(viewer, Nodes.ADMIN_SHOP)) {
                container.setItem(navRowStart + 1, MenuUiSupport.button(Items.COMMAND_BLOCK, t.tr("economycraft.shop.edit.name"),
                        ChatFormatting.LIGHT_PURPLE,
                        MenuUiSupport.hint(t.tr("economycraft.shop.edit.desc1")),
                        MenuUiSupport.hint(t.tr("economycraft.shop.edit.desc2"))));
            }

            container.setItem(navRowStart + 7, MenuUiSupport.mainMenuButton(t));

            container.setItem(navRowStart + 8, MenuUiSupport.searchButton(t));

            MenuUiSupport.fillBackground(container);
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return false;

            if (slot >= 0 && slot < navRowStart) {
                int index = slotToIndex[slot];
                if (index >= 0 && index < categories.size()) {
                    EconomySounds.click(viewer);
                    String cat = categories.get(index);
                    if (prices.buySubcategories(cat).isEmpty()) {
                        openItems(viewer, eco, cat);
                    } else {
                        openSubcategories(viewer, eco, cat);
                    }
                    return true;
                }
            }
            if (slot == navRowStart + 3 && page > 0) { EconomySounds.page(viewer); page--; updatePage(); return true; }
            if (slot == navRowStart + 5 && (page + 1) * itemsPerPage < categories.size()) { EconomySounds.page(viewer); page++; updatePage(); return true; }
            if (slot == navRowStart + 1 && EconomyPermissions.checkAdmin(viewer, Nodes.ADMIN_SHOP)) {
                EconomySounds.click(viewer);
                AdminShopUi.open(viewer, eco, AdminShopUi.Origin.SHOP);
                return true;
            }
            if (slot == navRowStart + 7) {
                EconomySounds.click(viewer);
                HubUi.open(viewer);
                return true;
            }
            if (slot == navRowStart + 8) {
                EconomySounds.click(viewer);
                TextInputUi.openSearch(viewer, t.tr("economycraft.shop.search.title"), (p, q) -> ShopUi.openSearch(p, eco, q));
                return true;
            }
            return false;
        }
    }

    private static class SubcategoryMenu extends CompatMenu {
        private static final String OWN_ITEMS = "";

        private final EconomyManager eco;
        private final PriceRegistry prices;
        private final ServerPlayer viewer;
        private final Translator t;
        private final String topCategory;
        private final List<String> subcategories;
        private final SimpleContainer container;
        private final int rows;
        private final int itemsPerPage;
        private final int navRowStart;
        private int page;

        SubcategoryMenu(int id, Inventory inv, EconomyManager eco, String topCategory, ServerPlayer viewer) {
            this(id, inv, eco, topCategory, viewer, collect(eco.getPrices(), topCategory));
        }

        private SubcategoryMenu(int id, Inventory inv, EconomyManager eco, String topCategory, ServerPlayer viewer,
                                List<String> subcategories) {
            super(MenuUiSupport.getMenuType(MenuUiSupport.requiredRows(subcategories.size())), id);
            this.eco = eco;
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.topCategory = topCategory;
            this.prices = eco.getPrices();
            this.subcategories = subcategories;
            this.rows = MenuUiSupport.requiredRows(subcategories.size());
            this.itemsPerPage = (rows - 1) * 9;
            this.navRowStart = itemsPerPage;
            this.container = new SimpleContainer(rows * 9);
            setupSlots(inv);
            updatePage();
        }

        private static List<String> collect(PriceRegistry prices, String topCategory) {
            List<String> out = new ArrayList<>();
            for (String sub : prices.buySubcategories(topCategory)) {
                if (ShopDisplay.hasItems(prices, topCategory + "." + sub, true)) {
                    out.add(sub);
                }
            }
            if (!prices.buyableByCategory(topCategory).isEmpty()) out.add(OWN_ITEMS);
            return out;
        }

        private void setupSlots(Inventory inv) {
            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, rows * 9)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + rows * 18 + 14)) {
                this.addSlot(slot);
            }
        }

        private void updatePage() {
            container.clearContent();
            int start = page * itemsPerPage;
            int totalPages = MenuUiSupport.totalPages(subcategories.size(), itemsPerPage);

            for (int i = 0; i < itemsPerPage; i++) {
                int idx = start + i;
                if (idx >= subcategories.size()) break;

                String sub = subcategories.get(idx);
                ItemStack icon;
                Component name;
                ChatFormatting color;
                if (OWN_ITEMS.equals(sub)) {
                    icon = ShopDisplay.createDisplayStack(prices.buyableByCategory(topCategory).get(0), viewer);
                    name = t.tr("economycraft.shop.category.other_items");
                    color = ShopDisplay.getCategoryColor(prices, topCategory, topCategory);
                } else {
                    String full = topCategory + "." + sub;
                    icon = ShopDisplay.createCategoryIcon(sub, full, prices, viewer, true);
                    name = Component.literal(ShopDisplay.getCategoryName(prices, full, sub));
                    color = ShopDisplay.getCategoryColor(prices, full, full);
                }
                if (icon.isEmpty()) continue;

                icon.setCount(1);
                icon.set(DataComponents.CUSTOM_NAME, name.copy()
                        .withStyle(s -> s.withItalic(false).withColor(color).withBold(true)));
                icon.set(DataComponents.LORE, new ItemLore(List.of(MenuUiSupport.hint(t.tr("economycraft.shop.category.click_to_view")))));
                container.setItem(i, icon);
            }

            if (page > 0) container.setItem(navRowStart + 3, MenuUiSupport.prevPageButton(t));
            if (start + itemsPerPage < subcategories.size()) container.setItem(navRowStart + 5, MenuUiSupport.nextPageButton(t));

            container.setItem(navRowStart + 8, MenuUiSupport.backButton(t));
            container.setItem(navRowStart, MenuUiSupport.createBalanceItem(viewer));
            container.setItem(navRowStart + 4, MenuUiSupport.pageIndicator(t, page, totalPages));

            MenuUiSupport.fillFooter(container);
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return false;

            if (slot >= 0 && slot < navRowStart) {
                int index = page * itemsPerPage + slot;
                if (index < subcategories.size()) {
                    EconomySounds.click(viewer);
                    String sub = subcategories.get(index);
                    if (OWN_ITEMS.equals(sub)) {
                        openItems(viewer, eco, topCategory);
                    } else {
                        openItems(viewer, eco, topCategory + "." + sub, sub);
                    }
                    return true;
                }
            }
            if (slot == navRowStart + 3 && page > 0) { EconomySounds.page(viewer); page--; updatePage(); return true; }
            if (slot == navRowStart + 5 && (page + 1) * itemsPerPage < subcategories.size()) { EconomySounds.page(viewer); page++; updatePage(); return true; }
            if (slot == navRowStart + 8) { EconomySounds.click(viewer); openRoot(viewer, eco); return true; }
            return false;
        }
    }

    private static class ItemMenu extends CompatMenu {
        private final EconomyManager eco;
        private final PriceRegistry prices;
        private final ServerPlayer viewer;
        private final Translator t;
        @Nullable private final String category;
        @Nullable private final String displayTitle;
        @Nullable private final String searchQuery;
        private SortMode sort;
        private List<PriceRegistry.PriceEntry> entries;
        private final SimpleContainer container;
        private final int rows;
        private final int itemsPerPage;
        private final int navRowStart;
        private int page;

        ItemMenu(int id, Inventory inv, EconomyManager eco, @Nullable String category, @Nullable String displayTitle,
                 @Nullable String searchQuery, int page, ServerPlayer viewer, SortMode sort) {
            this(id, inv, eco, category, displayTitle, searchQuery, page, viewer, sort,
                    applySort(eco, resolveEntries(eco, category, searchQuery, viewer), sort));
        }

        private ItemMenu(int id, Inventory inv, EconomyManager eco, @Nullable String category, @Nullable String displayTitle,
                         @Nullable String searchQuery, int page, ServerPlayer viewer, SortMode sort,
                         List<PriceRegistry.PriceEntry> resolved) {
            super(MenuUiSupport.getMenuType(MenuUiSupport.requiredRows(resolved.size())), id);
            this.eco = eco;
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.category = category;
            this.displayTitle = displayTitle;
            this.searchQuery = searchQuery;
            this.sort = sort;
            this.prices = eco.getPrices();

            this.entries = resolved;
            this.rows = MenuUiSupport.requiredRows(resolved.size());
            this.itemsPerPage = (rows - 1) * 9;
            this.navRowStart = itemsPerPage;
            this.page = page;
            this.container = new SimpleContainer(rows * 9);
            setupSlots(inv);
            updatePage();
        }

        private static List<PriceRegistry.PriceEntry> resolveEntries(EconomyManager eco, @Nullable String category,
                                                                    @Nullable String searchQuery, ServerPlayer viewer) {
            return searchQuery != null
                    ? eco.getPrices().search(ItemSearch.of(searchQuery, viewer), category)
                    : eco.getPrices().buyableByCategory(category);
        }

        private static List<PriceRegistry.PriceEntry> applySort(EconomyManager eco, List<PriceRegistry.PriceEntry> list, SortMode sort) {
            if (sort == SortMode.DEFAULT) return list;
            List<PriceRegistry.PriceEntry> copy = new ArrayList<>(list);
            Comparator<PriceRegistry.PriceEntry> cmp = Comparator.comparingLong(eco::getEffectiveBuyPrice);
            copy.sort(sort == SortMode.PRICE_DESC ? cmp.reversed() : cmp);
            return copy;
        }

        private void setupSlots(Inventory inv) {
            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, rows * 9)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + rows * 18 + 14)) {
                this.addSlot(slot);
            }
        }

        private void updatePage() {
            container.clearContent();
            int start = page * itemsPerPage;
            int totalPages = MenuUiSupport.totalPages(entries.size(), itemsPerPage);

            for (int i = 0; i < itemsPerPage; i++) {
                int idx = start + i;
                if (idx >= entries.size()) break;

                PriceRegistry.PriceEntry entry = entries.get(idx);
                ItemStack display = ShopDisplay.createDisplayStack(entry, viewer);
                if (display.isEmpty()) continue;

                int stackSize = Math.max(1, entry.stack());
                long unitBuy = eco.getEffectiveBuyPrice(entry);
                boolean canSell = entry.unitSell() > 0 && EconomyConfig.get().selling.enabled;
                boolean hasContents = MenuUiSupport.hasContainerContents(display);

                List<Component> lore = new ArrayList<>();
                Component buyLore = MenuUiSupport.labeledValue(t, t.tr("economycraft.shop.label.buy"), EconomyCraft.formatMoney(unitBuy), MenuUiSupport.LABEL_PRIMARY_COLOR);
                if (canSell) {
                    Component sellLore = MenuUiSupport.labeledValue(t, t.tr("economycraft.shop.label.sell"), EconomyCraft.formatMoney(entry.unitSell()), MenuUiSupport.LABEL_PRIMARY_COLOR);
                    lore.add(MenuUiSupport.joinLore(buyLore, sellLore));
                } else {
                    lore.add(buyLore);
                }

                if (stackSize > 1) {
                    Long buyStack = ShopDisplay.safeMultiply(unitBuy, stackSize);
                    Long sellStack = ShopDisplay.safeMultiply(entry.unitSell(), stackSize);
                    if (buyStack != null) {
                        Component label = t.tr("economycraft.shop.label.stack", stackSize);
                        if (canSell && sellStack != null) {
                            lore.add(MenuUiSupport.labeledValues(t, label, MenuUiSupport.LABEL_PRIMARY_COLOR,
                                    EconomyCraft.formatMoney(buyStack), EconomyCraft.formatMoney(sellStack)));
                        } else {
                            lore.add(MenuUiSupport.labeledValue(t, label, EconomyCraft.formatMoney(buyStack), MenuUiSupport.LABEL_PRIMARY_COLOR));
                        }
                    }
                }

                lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.left_click"), t.tr("economycraft.shop.action.buy_one"), MenuUiSupport.LABEL_SECONDARY_COLOR));
                if (canSell) {
                    lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.right_click"), t.tr("economycraft.shop.action.sell_one"), MenuUiSupport.LABEL_SECONDARY_COLOR));
                }
                if (stackSize > 1) {
                    lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.shift_click"), ShopTexts.stackAction(t, canSell, stackSize), MenuUiSupport.LABEL_SECONDARY_COLOR));
                }
                if (hasContents) {
                    lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.ctrl_q"), t.tr("economycraft.common.preview_contents"), MenuUiSupport.LABEL_SECONDARY_COLOR));
                }

                display.set(DataComponents.LORE, new ItemLore(lore));
                display.setCount(1);
                container.setItem(i, display);
            }

            if (entries.isEmpty() && searching()) {
                container.setItem(Math.min(4, itemsPerPage - 1), MenuUiSupport.noMatches(t, searchQuery));
            }

            if (page > 0) container.setItem(navRowStart + 3, MenuUiSupport.prevPageButton(t));
            if (start + itemsPerPage < entries.size()) container.setItem(navRowStart + 5, MenuUiSupport.nextPageButton(t));

            container.setItem(navRowStart + 7, MenuUiSupport.backButton(t));
            container.setItem(navRowStart + 8, searching()
                    ? MenuUiSupport.clearSearchButton(t, searchQuery)
                    : MenuUiSupport.searchButton(t));

            container.setItem(navRowStart, MenuUiSupport.createSellingBalanceItem(viewer));

            container.setItem(navRowStart + 1, MenuUiSupport.button(Items.HOPPER, t.tr("economycraft.common.sort"),
                    MenuUiSupport.LABEL_PRIMARY_COLOR,
                    MenuUiSupport.italicHint(t.tr("economycraft.common.hint.click_to_cycle")),
                    MenuUiSupport.toggleOption(t.tr("economycraft.shop.sort.default"), sort == SortMode.DEFAULT),
                    MenuUiSupport.toggleOption(t.tr("economycraft.common.sort.lowest_price"), sort == SortMode.PRICE_ASC),
                    MenuUiSupport.toggleOption(t.tr("economycraft.common.sort.highest_price"), sort == SortMode.PRICE_DESC)));

            container.setItem(navRowStart + 4, MenuUiSupport.pageIndicator(t, page, totalPages));

            MenuUiSupport.fillFooter(container);
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (kind == ClickKind.THROW && slot >= 0 && slot < navRowStart) {
                int index = page * itemsPerPage + slot;
                if (index < entries.size()) {
                    ItemStack display = ShopDisplay.createDisplayStack(entries.get(index), viewer);
                    if (MenuUiSupport.hasContainerContents(display)) {
                        ContainerPreviewUi.open(viewer, display, () -> {
                            if (searchQuery != null) {
                                openSearchResults(viewer, eco, category, displayTitle, searchQuery, page, sort);
                            } else {
                                openItems(viewer, eco, category, displayTitle, page, sort);
                            }
                        });
                    }
                }
                return true;
            }
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return false;

            if (slot >= 0 && slot < navRowStart) {
                int index = page * itemsPerPage + slot;
                if (index < entries.size()) {
                    PriceRegistry.PriceEntry entry = prices.findByKey(entries.get(index).key());
                    if (entry == null) {
                        EconomySounds.failure(viewer);
                        viewer.sendSystemMessage(t.tr("economycraft.shop.error.no_longer_in_shop")
                                .withStyle(ChatFormatting.RED));
                        return true;
                    }
                    int amount = kind == ClickKind.QUICK_MOVE ? Math.max(1, entry.stack()) : 1;
                    if (dragType == 1) {
                        handleSell(entry, amount);
                    } else {
                        handlePurchase(entry, amount);
                    }
                    return true;
                }
            }
            if (slot == navRowStart + 3 && page > 0) { EconomySounds.page(viewer); page--; updatePage(); return true; }
            if (slot == navRowStart + 5 && (page + 1) * itemsPerPage < entries.size()) { EconomySounds.page(viewer); page++; updatePage(); return true; }
            if (slot == navRowStart + 8) {
                EconomySounds.click(viewer);
                if (searching()) {
                    if (category != null) {
                        openItems(viewer, eco, category, displayTitle, 0, sort);
                    } else {
                        openRoot(viewer, eco);
                    }
                } else {
                    TextInputUi.openSearch(viewer, t.tr("economycraft.shop.search.title"),
                            (p, q) -> ShopUi.openSearchResults(p, eco, category, displayTitle, q, 0, sort));
                }
                return true;
            }
            if (slot == navRowStart + 1) {
                EconomySounds.click(viewer);
                sort = sort.next();
                entries = applySort(eco, resolveEntries(eco, category, searchQuery, viewer), sort);
                page = 0;
                updatePage();
                return true;
            }
            if (slot == navRowStart + 7) {
                EconomySounds.click(viewer);
                if (category != null && category.contains(".")) {
                    openSubcategories(viewer, eco, category.substring(0, category.indexOf('.')));
                } else if (category != null && !prices.buySubcategories(category).isEmpty()) {
                    openSubcategories(viewer, eco, category);
                } else {
                    openRoot(viewer, eco);
                }
                return true;
            }
            return false;
        }

        private boolean searching() {
            return searchQuery != null && !searchQuery.isBlank();
        }

        private void handlePurchase(PriceRegistry.PriceEntry entry, int amount) {
            if (!EconomyConfig.get().shop.enabled) {
                EconomySounds.failure(viewer);
                viewer.sendSystemMessage(t.tr("economycraft.shop.error.disabled").withStyle(ChatFormatting.RED));
                return;
            }
            if (entry.unitBuy() <= 0 || !prices.isCategoryEnabled(entry.category())) {
                EconomySounds.failure(viewer);
                viewer.sendSystemMessage(t.tr("economycraft.shop.error.cannot_purchase")
                        .withStyle(ChatFormatting.RED));
                return;
            }

            ItemStack base = ShopDisplay.createDisplayStack(entry, viewer);
            if (base.isEmpty()) {
                EconomySounds.failure(viewer);
                viewer.sendSystemMessage(t.tr("economycraft.shop.error.unavailable")
                        .withStyle(ChatFormatting.RED));
                return;
            }

            long unitPrice = eco.getEffectiveBuyPrice(entry);
            Long total = ShopDisplay.safeMultiply(unitPrice, amount);
            if (total == null) {
                EconomySounds.failure(viewer);
                viewer.sendSystemMessage(t.tr("economycraft.shop.error.price_too_large")
                        .withStyle(ChatFormatting.RED));
                return;
            }

            long balance = eco.getBalance(viewer.getUUID(), true);
            if (balance < total) {
                EconomySounds.failure(viewer);
                viewer.sendSystemMessage(t.tr("economycraft.common.error.not_enough_balance")
                        .withStyle(ChatFormatting.RED));
                return;
            }

            String detail = EconomyCraft.describeItem(amount, base.getHoverName().getString());
            if (!eco.removeMoney(viewer.getUUID(), total, EconomySources.SHOP_PURCHASE, detail, TransactionItems.keyOf(base)).successful()) {
                EconomySounds.failure(viewer);
                viewer.sendSystemMessage(t.tr("economycraft.common.error.not_enough_balance")
                        .withStyle(ChatFormatting.RED));
                return;
            }

            boolean stored = giveToPlayer(base, amount);

            EconomySounds.success(viewer);
            ChatCompat.sendPopup(viewer, t.tr("economycraft.shop.message.purchased", amount, Translations.itemName(base), EconomyCraft.formatMoneyChat(total))
                    .withStyle(ChatFormatting.GREEN));

            if (stored) {
                ChatCompat.sendClaimPrompt(viewer, t.tr("economycraft.common.prompt.item_stored"));
            }

            updatePage();
        }

        private void handleSell(PriceRegistry.PriceEntry entry, int amount) {
            if (!EconomyConfig.get().selling.enabled || entry.unitSell() <= 0) {
                EconomySounds.failure(viewer);
                viewer.sendSystemMessage(t.tr("economycraft.shop.error.cannot_sell").withStyle(ChatFormatting.RED));
                return;
            }

            boolean excludeEnchanted = entry.customItem() == null;
            int have = SellService.countMatching(viewer, prices, entry, excludeEnchanted);
            if (have <= 0) {
                EconomySounds.failure(viewer);
                viewer.sendSystemMessage(t.tr("economycraft.shop.error.none_to_sell").withStyle(ChatFormatting.RED));
                return;
            }

            int toSell = Math.min(amount, have);
            Long total = ShopDisplay.safeMultiply(entry.unitSell(), toSell);
            if (total == null) {
                EconomySounds.failure(viewer);
                viewer.sendSystemMessage(t.tr("economycraft.shop.error.price_too_large").withStyle(ChatFormatting.RED));
                return;
            }

            long remaining = eco.getDailySellRemaining(viewer.getUUID());
            if (EconomyConfig.get().selling.dailyLimit > 0 && total > remaining) {
                EconomySounds.failure(viewer);
                viewer.sendSystemMessage((remaining <= 0
                        ? t.tr("economycraft.shop.error.daily_limit_resets",
                                DailyReset.timeLeft(t, eco.millisUntilSellReset(viewer.getUUID())))
                        : t.tr("economycraft.shop.error.exceeds_daily_limit")).withStyle(ChatFormatting.RED));
                return;
            }

            ItemStack disp = ShopDisplay.createDisplayStack(entry, viewer);
            String name = disp.isEmpty() ? entry.id().path() : disp.getHoverName().getString();
            Component shownName = disp.isEmpty() ? Component.literal(name) : Translations.itemName(disp);

            var result = eco.addMoney(viewer.getUUID(), total, EconomySources.SHOP_SALE,
                    EconomyCraft.describeItem(toSell, name), TransactionItems.keyOf(disp));
            if (!result.successful()) {
                EconomySounds.failure(viewer);
                viewer.sendSystemMessage(t.tr("economycraft.shop.error.balance_too_high")
                        .withStyle(ChatFormatting.RED));
                return;
            }
            if (EconomyConfig.get().selling.dailyLimit > 0) {
                eco.recordDailySell(viewer.getUUID(), total);
            }

            SellService.removeMatching(viewer, prices, entry, toSell, excludeEnchanted);

            EconomySounds.success(viewer);
            ChatCompat.sendPopup(viewer, t.tr("economycraft.shop.message.sold", toSell, shownName, EconomyCraft.formatMoneyChat(total))
                    .withStyle(ChatFormatting.GREEN));
            updatePage();
        }

        private boolean giveToPlayer(ItemStack base, int amount) {
            int remaining = amount;
            boolean stored = false;
            while (remaining > 0) {
                int give = Math.min(base.getMaxStackSize(), remaining);
                ItemStack stack = base.copyWithCount(give);
                if (!viewer.getInventory().add(stack)) {
                    eco.getDeliveries().addDelivery(viewer.getUUID(), stack);
                    stored = true;
                }
                remaining -= give;
            }
            return stored;
        }
    }
}

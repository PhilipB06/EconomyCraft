package com.reazip.economycraft.orders;

import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.EconomyManager;
import com.reazip.economycraft.HubUi;
import com.reazip.economycraft.SellService;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.util.ChatCompat;
import com.reazip.economycraft.util.ClickKind;
import com.reazip.economycraft.util.CompatMenu;
import com.reazip.economycraft.util.ConfirmUi;
import com.reazip.economycraft.util.ContainerPreviewUi;
import com.reazip.economycraft.util.EconomyPermissions;
import com.reazip.economycraft.util.EconomyPermissions.Nodes;
import com.reazip.economycraft.util.EconomySounds;
import com.reazip.economycraft.util.ExpirationUtil;
import com.reazip.economycraft.util.ItemPickerUi;
import com.reazip.economycraft.util.ItemSearch;
import com.reazip.economycraft.util.MenuUiSupport;
import com.reazip.economycraft.util.NumberInputUi;
import com.reazip.economycraft.util.SortMode;
import com.reazip.economycraft.util.TextInputUi;
import com.reazip.economycraft.util.MoneyMath;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class OrdersUi {
    private OrdersUi() {}

    public static void open(ServerPlayer player, EconomyManager eco) {
        open(player, eco, 0, null, SortMode.DEFAULT, false);
    }

    public static void openSearch(ServerPlayer player, EconomyManager eco, String query) {
        open(player, eco, 0, query, SortMode.DEFAULT, false);
    }

    private static void open(ServerPlayer player, EconomyManager eco, int page, @Nullable String query,
                             SortMode sort, boolean mineOnly) {
        Translator t = Translations.of(player);
        if (!MenuUiSupport.checkOrDeny(player, EconomyPermissions.checkCommand(player, Nodes.COMMAND_ORDERS))) return;
        MenuUiSupport.openMenu(player, t.tr("economycraft.orders.title"), (id, inv) ->
                new RequestMenu(id, inv, eco.getOrders(), eco, player, page, query, sort, mineOnly));
    }

    public static void openClaims(ServerPlayer player, EconomyManager eco) {
        openClaims(player, eco, 0);
    }

    private static void openClaims(ServerPlayer player, EconomyManager eco, int page) {
        Translator t = Translations.of(player);
        if (!MenuUiSupport.checkOrDeny(player, EconomyPermissions.checkCommand(player, Nodes.COMMAND_DELIVERIES))) return;
        MenuUiSupport.openMenu(player, t.tr("economycraft.common.deliveries.name"), (id, inv) -> new ClaimMenu(id, inv, eco, player, page));
    }

    private static Component createRewardLore(Translator t, Component label, long reward, long tax) {
        return MenuUiSupport.labeledValue(t, label, MenuUiSupport.moneyWithTax(t, reward, tax, false), MenuUiSupport.LABEL_PRIMARY_COLOR);
    }

    private static Component createRewardLore(Translator t, long reward, long tax) {
        return createRewardLore(t, t.tr("economycraft.orders.label.reward"), reward, tax);
    }

    private static void addRewardLore(Translator t, List<Component> lore, long reward, long tax, int amount) {
        lore.add(createRewardLore(t, reward, tax));
        if (amount > 1) {
            long rewardPerItem = OrderManager.rewardPerItem(reward, amount);
            if (rewardPerItem > 0) {
                long taxPerItem = MoneyMath.tax(rewardPerItem);
                lore.add(createRewardLore(t, t.tr("economycraft.orders.label.reward_per_item"), rewardPerItem, taxPerItem));
            }
        }
    }

    public static void startRequest(ServerPlayer player, EconomyManager eco) {
        Translator t = Translations.of(player);
        if (eco.getOrders().hasReachedLimit(player.getUUID())) {
            EconomySounds.failure(player);
            player.sendSystemMessage(t.tr("economycraft.orders.error.limit_reached", eco.getOrders().getEffectiveLimit(player.getUUID()))
                    .withStyle(ChatFormatting.RED));
            open(player, eco);
            return;
        }
        ItemPickerUi.open(player, t.tr("economycraft.orders.request.pick_title"), ItemPickerUi.Source.INVENTORY_AND_ALL, null,
                (picker, choice) -> chooseAmount(picker, eco, choice.prototype()),
                p -> open(p, eco));
    }

    private static void chooseAmount(ServerPlayer player, EconomyManager eco, ItemStack prototype) {
        Translator t = Translations.of(player);
        NumberInputUi.openCount(player, t.tr("economycraft.common.how_many"), prototype, t.tr("economycraft.common.amount"), prototype.getMaxStackSize(), 1, OrderManager.MAX_AMOUNT,
                (p, amount) -> choosePrice(p, eco, prototype, amount.intValue()),
                p -> startRequest(p, eco));
    }

    private static void choosePrice(ServerPlayer player, EconomyManager eco, ItemStack prototype, int amount) {
        Translator t = Translations.of(player);
        NumberInputUi.openMoney(player, t.tr("economycraft.orders.request.price_title"),
                prototype.copyWithCount(Math.min(amount, prototype.getMaxStackSize())),
                t.tr("economycraft.orders.request.total_reward"), 100L * amount,
                Math.min(OrderManager.minPrice(prototype.getMaxStackSize(), amount), EconomyManager.maxBalance()), EconomyManager.maxBalance(),
                t.tr("economycraft.orders.request.confirm"), price -> requestLore(player, eco, amount, price),
                (p, price) -> createRequest(p, eco, prototype, amount, price),
                p -> chooseAmount(p, eco, prototype));
    }

    private static List<Component> requestLore(ServerPlayer player, EconomyManager eco, int amount, long price) {
        Translator t = Translations.of(player);
        long tax = MoneyMath.tax(price);
        long balance = eco.getBalance(player.getUUID(), true);

        List<Component> lore = new ArrayList<>();
        lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.amount"), String.valueOf(amount), MenuUiSupport.LABEL_PRIMARY_COLOR));
        lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.orders.request.you_pay"), EconomyCraft.formatMoney(price), MenuUiSupport.LABEL_PRIMARY_COLOR));
        addRewardLore(t, lore, price, tax, amount);
        lore.add(MenuUiSupport.hint(t.tr("economycraft.orders.request.reserved_hint")));
        if (balance < price) {
            lore.add(MenuUiSupport.line(t.tr("economycraft.orders.request.balance_lower", EconomyCraft.formatMoney(balance)),
                    ChatFormatting.RED));
        }
        return lore;
    }

    private static void createRequest(ServerPlayer player, EconomyManager eco, ItemStack prototype, int amount, long price) {
        Translator t = Translations.of(player);
        if (!EconomyConfig.get().orders.enabled) {
            EconomySounds.failure(player);
            player.sendSystemMessage(t.tr("economycraft.orders.error.disabled").withStyle(ChatFormatting.RED));
            MenuUiSupport.close(player);
            return;
        }
        if (eco.getOrders().hasReachedLimit(player.getUUID())) {
            EconomySounds.failure(player);
            player.sendSystemMessage(t.tr("economycraft.orders.error.limit_reached", eco.getOrders().getEffectiveLimit(player.getUUID()))
                    .withStyle(ChatFormatting.RED));
            open(player, eco);
            return;
        }
        OrderRequest request = OrderFulfillment.createEscrowedRequest(eco, player.getUUID(), prototype.copyWithCount(1), amount, price);
        if (request == null) {
            EconomySounds.failure(player);
            player.sendSystemMessage(t.tr("economycraft.orders.error.cant_afford", EconomyCraft.formatMoneyChat(price))
                    .withStyle(ChatFormatting.RED));
            open(player, eco);
            return;
        }

        EconomySounds.success(player);
        ChatCompat.sendPopup(player, OrdersTexts.requested(t, amount, Translations.itemName(prototype), price));
        open(player, eco);
    }

    private static List<Component> orderLore(Translator t, ServerPlayer viewer, OrderRequest req, boolean mine) {
        List<Component> lore = new ArrayList<>();
        addRewardLore(t, lore, req.price, MoneyMath.tax(req.price), req.amount);
        lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.amount"), String.valueOf(req.amount), MenuUiSupport.LABEL_PRIMARY_COLOR));
        lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.orders.label.requester"), mine
                ? t.tr("economycraft.common.you")
                : Component.literal(String.valueOf(MenuUiSupport.resolvePlayerName(viewer.level().getServer(), req.requester))),
                MenuUiSupport.LABEL_PRIMARY_COLOR));
        lore.add(MenuUiSupport.hint(ExpirationUtil.expiresIn(t, req.expiresAt)));
        return lore;
    }

    private static void openFulfill(ServerPlayer player, EconomyManager eco, OrderRequest req,
                                    @Nullable String query, SortMode sort, boolean mineOnly) {
        Translator t = Translations.of(player);
        int give = Math.min(SellService.countHeld(player, req.item), req.amount);
        long payout = OrderFulfillment.payoutFor(req, give);
        List<Component> confirmLore = List.of(
                MenuUiSupport.labeledValue(t, t.tr("economycraft.orders.fulfill.give"), t.tr("economycraft.orders.fulfill.give_value", give, req.amount), MenuUiSupport.LABEL_PRIMARY_COLOR),
                MenuUiSupport.labeledValue(t, t.tr("economycraft.orders.fulfill.earn"), EconomyCraft.formatMoney(payout), MenuUiSupport.LABEL_PRIMARY_COLOR));
        ConfirmUi.open(player, t.tr("economycraft.orders.fulfill.title"), req.item.copyWithCount(1),
                give >= req.amount ? t.tr("economycraft.orders.fulfill.complete") : t.tr("economycraft.orders.fulfill.partial"),
                confirmLore, orderLore(t, player, req, false),
                p -> fulfill(p, eco, req, query, sort, mineOnly),
                p -> open(p, eco, 0, query, sort, mineOnly));
    }

    private static void fulfill(ServerPlayer player, EconomyManager eco, OrderRequest req,
                                @Nullable String query, SortMode sort, boolean mineOnly) {
        Translator t = Translations.of(player);
        if (!EconomyConfig.get().orders.enabled) {
            fail(player, t.tr("economycraft.orders.error.disabled"));
            return;
        }
        OrderRequest current = eco.getOrders().getRequest(req.id);
        int give = current == null ? 0 : Math.min(SellService.countHeld(player, current.item), current.amount);
        if (current == null) {
            fail(player, t.tr("economycraft.orders.error.unavailable"));
        } else if (give <= 0) {
            fail(player, t.tr("economycraft.orders.error.none_to_give"));
        } else {
            OrderFulfillment.Result result = OrderFulfillment.fulfill(eco, player, current.id, give);
            switch (result.status()) {
                case OK -> {
                    EconomySounds.success(player);
                    String requesterName = MenuUiSupport.resolvePlayerName(player.level().getServer(), result.requester());
                    ChatCompat.sendPopup(player, OrdersTexts.fulfilled(t, result.given(),
                            Translations.itemName(result.item()), requesterName, result.payout()));
                }
                case REQUESTER_CANT_PAY -> fail(player, t.tr("economycraft.orders.error.requester_cant_pay"));
                case FULFILLER_CANT_RECEIVE -> fail(player, t.tr("economycraft.orders.error.balance_too_high"));
                case OWN_ORDER -> fail(player, t.tr("economycraft.orders.error.own_request"));
                case MIN_AMOUNT_REQUIRED -> fail(player, t.tr("economycraft.orders.error.min_fill", OrderManager.minFill(current)));
                default -> fail(player, t.tr("economycraft.orders.error.unavailable"));
            }
        }
        open(player, eco, 0, query, sort, mineOnly);
    }

    private static void openRemove(ServerPlayer player, EconomyManager eco, OrderRequest req,
                                   @Nullable String query, SortMode sort, boolean mineOnly) {
        Translator t = Translations.of(player);
        List<Component> lore = orderLore(t, player, req, true);
        lore.add(MenuUiSupport.line(t.tr("economycraft.orders.remove.warning"), ChatFormatting.RED));
        ConfirmUi.open(player, t.tr("economycraft.orders.remove.title"), req.item.copyWithCount(1), t.tr("economycraft.orders.action.remove"), lore,
                p -> remove(p, eco, req, query, sort, mineOnly),
                p -> open(p, eco, 0, query, sort, mineOnly));
    }

    private static void remove(ServerPlayer player, EconomyManager eco, OrderRequest req,
                               @Nullable String query, SortMode sort, boolean mineOnly) {
        Translator t = Translations.of(player);
        if (OrderFulfillment.cancel(eco, player.getUUID(), req.id) == OrderFulfillment.CancelStatus.OK) {
            EconomySounds.itemPickedUp(player);
            ChatCompat.sendPopup(player, t.tr("economycraft.orders.message.removed").withStyle(ChatFormatting.GREEN));
        } else {
            fail(player, t.tr("economycraft.orders.error.unavailable"));
        }
        open(player, eco, 0, query, sort, mineOnly);
    }

    private static void fail(ServerPlayer player, Component message) {
        EconomySounds.failure(player);
        player.sendSystemMessage(message.copy().withStyle(ChatFormatting.RED));
    }

    private static class RequestMenu extends CompatMenu {
        private final OrderManager orders;
        private final EconomyManager eco;
        private final ServerPlayer viewer;
        private final Translator t;
        @Nullable private final String query;
        private SortMode sort;
        private boolean mineOnly;
        private List<OrderRequest> requests;
        private final SimpleContainer container;
        private final int rows;
        private final int itemsPerPage;
        private final int navRowStart;
        private int page;
        private final Runnable listener = this::updatePage;

        RequestMenu(int id, Inventory inv, OrderManager orders, EconomyManager eco, ServerPlayer viewer, int page,
                    @Nullable String query, SortMode sort, boolean mineOnly) {
            this(id, inv, orders, eco, viewer, page, query, sort, mineOnly,
                    resolveRequests(orders, query, sort, mineOnly, viewer));
        }

        private RequestMenu(int id, Inventory inv, OrderManager orders, EconomyManager eco, ServerPlayer viewer, int page,
                            @Nullable String query, SortMode sort, boolean mineOnly, List<OrderRequest> resolved) {
            super(MenuUiSupport.getMenuType(MenuUiSupport.listMenuRows(resolved.size())), id);
            this.orders = orders;
            this.eco = eco;
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.page = page;
            this.query = query;
            this.sort = sort;
            this.mineOnly = mineOnly;
            this.rows = MenuUiSupport.listMenuRows(resolved.size());
            this.itemsPerPage = (rows - 1) * 9;
            this.navRowStart = itemsPerPage;
            this.container = new SimpleContainer(rows * 9);
            this.requests = resolved;
            renderPage();
            orders.addListener(listener);
            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, rows * 9)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + rows * 18 + 14)) {
                this.addSlot(slot);
            }
        }

        private static List<OrderRequest> resolveRequests(OrderManager orders, @Nullable String query, SortMode sort,
                                                         boolean mineOnly, ServerPlayer viewer) {
            List<OrderRequest> list = new ArrayList<>(orders.getRequests());
            var server = viewer.level().getServer();
            list.removeIf(r -> MenuUiSupport.resolvePlayerName(server, r.requester) == null);
            if (query != null && !query.isBlank()) {
                ItemSearch search = ItemSearch.of(query, viewer);
                list.removeIf(r -> !search.matches(r.item));
            }
            if (mineOnly) {
                list.removeIf(r -> !viewer.getUUID().equals(r.requester));
            }
            if (sort == SortMode.PRICE_ASC) {
                list.sort(Comparator.comparingLong(r -> r.price));
            } else if (sort == SortMode.PRICE_DESC) {
                list.sort((a, b) -> Long.compare(b.price, a.price));
            }
            return list;
        }

        private void updatePage() {
            List<OrderRequest> updated = resolveRequests(orders, query, sort, mineOnly, viewer);
            if (MenuUiSupport.listMenuRows(updated.size()) != rows) {
                OrdersUi.open(viewer, eco, 0, query, sort, mineOnly);
                return;
            }
            requests = updated;
            renderPage();
        }

        private void cycleSort() {
            if (mineOnly) {
                mineOnly = false;
                sort = SortMode.DEFAULT;
            } else if (sort == SortMode.DEFAULT) {
                sort = SortMode.PRICE_ASC;
            } else if (sort == SortMode.PRICE_ASC) {
                sort = SortMode.PRICE_DESC;
            } else {
                sort = SortMode.DEFAULT;
                mineOnly = true;
            }
        }

        private void renderPage() {
            container.clearContent();
            int totalPages = MenuUiSupport.totalPages(requests.size(), itemsPerPage);
            page = Math.min(page, totalPages - 1);
            int start = page * itemsPerPage;

            for (int i = 0; i < itemsPerPage; i++) {
                int index = start + i;
                if (index >= requests.size()) break;

                OrderRequest r = requests.get(index);
                ItemStack display = r.item.copy();

                boolean mine = viewer.getUUID().equals(r.requester);

                List<Component> lore = orderLore(t, viewer, r, mine);
                lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), mine ? t.tr("economycraft.orders.action.remove") : t.tr("economycraft.orders.action.fulfill"),
                        MenuUiSupport.LABEL_SECONDARY_COLOR));
                if (MenuUiSupport.hasContainerContents(r.item)) {
                    lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.ctrl_q"), t.tr("economycraft.common.preview_contents"), MenuUiSupport.LABEL_SECONDARY_COLOR));
                }
                display.set(DataComponents.LORE, new ItemLore(lore));
                display.setCount(1);
                container.setItem(i, display);
            }

            boolean searching = query != null && !query.isBlank();
            if (requests.isEmpty()) {
                container.setItem(Math.min(4, itemsPerPage - 1), searching
                        ? MenuUiSupport.noMatches(t, query)
                        : MenuUiSupport.emptyState(t.tr("economycraft.orders.empty.name"), t.tr("economycraft.orders.empty.desc")));
            }

            if (page > 0) container.setItem(navRowStart + 3, MenuUiSupport.prevPageButton(t));
            if (start + itemsPerPage < requests.size()) container.setItem(navRowStart + 5, MenuUiSupport.nextPageButton(t));

            container.setItem(navRowStart, MenuUiSupport.createBalanceItem(viewer));

            container.setItem(navRowStart + 1, MenuUiSupport.button(Items.HOPPER, t.tr("economycraft.common.sort"),
                    MenuUiSupport.LABEL_PRIMARY_COLOR,
                    MenuUiSupport.italicHint(t.tr("economycraft.common.hint.click_to_cycle")),
                    MenuUiSupport.toggleOption(t.tr("economycraft.common.sort.recently_listed"), !mineOnly && sort == SortMode.DEFAULT),
                    MenuUiSupport.toggleOption(t.tr("economycraft.orders.sort.lowest_reward"), !mineOnly && sort == SortMode.PRICE_ASC),
                    MenuUiSupport.toggleOption(t.tr("economycraft.orders.sort.highest_reward"), !mineOnly && sort == SortMode.PRICE_DESC),
                    MenuUiSupport.toggleOption(t.tr("economycraft.common.sort.mine_only"), mineOnly)));

            container.setItem(navRowStart + 2, MenuUiSupport.button(Items.WRITABLE_BOOK, t.tr("economycraft.orders.request.name"),
                    ChatFormatting.GREEN, MenuUiSupport.hint(t.tr("economycraft.orders.request.desc"))));

            container.setItem(navRowStart + 4, MenuUiSupport.pageIndicator(t, page, totalPages));

            if (EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_DELIVERIES)) {
                container.setItem(navRowStart + 6, MenuUiSupport.deliveriesButton(t, eco, viewer.getUUID()));
            }

            container.setItem(navRowStart + 7, MenuUiSupport.mainMenuButton(t));

            container.setItem(navRowStart + 8, searching
                    ? MenuUiSupport.clearSearchButton(t, query)
                    : MenuUiSupport.searchButton(t));

            MenuUiSupport.fillFooter(container);
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (kind == ClickKind.THROW && slot >= 0 && slot < navRowStart) {
                int index = page * itemsPerPage + slot;
                if (index < requests.size() && MenuUiSupport.hasContainerContents(requests.get(index).item)) {
                    ContainerPreviewUi.open(viewer, requests.get(index).item,
                            () -> OrdersUi.open(viewer, eco, page, query, sort, mineOnly));
                }
                return true;
            }
            if (slot < 0 || slot >= rows * 9) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            if (slot < navRowStart) {
                int index = page * itemsPerPage + slot;
                if (index < requests.size()) {
                    OrderRequest req = requests.get(index);
                    int held = SellService.countHeld(viewer, req.item);
                    if (req.requester.equals(viewer.getUUID())) {
                        EconomySounds.click(viewer);
                        openRemove(viewer, eco, req, query, sort, mineOnly);
                    } else if (held <= 0) {
                        EconomySounds.failure(viewer);
                        viewer.sendSystemMessage(t.tr("economycraft.orders.error.no_items", Translations.itemName(req.item)).withStyle(ChatFormatting.RED));
                    } else if (held < OrderManager.minFill(req)) {
                        EconomySounds.failure(viewer);
                        viewer.sendSystemMessage(t.tr("economycraft.orders.error.min_fill", OrderManager.minFill(req))
                                .withStyle(ChatFormatting.RED));
                    } else {
                        EconomySounds.click(viewer);
                        openFulfill(viewer, eco, req, query, sort, mineOnly);
                    }
                    return true;
                }
            }
            if (slot == navRowStart + 3 && page > 0) { EconomySounds.page(viewer); page--; updatePage(); return true; }
            if (slot == navRowStart + 5 && (page + 1) * itemsPerPage < requests.size()) { EconomySounds.page(viewer); page++; updatePage(); return true; }
            if (slot == navRowStart + 1) {
                EconomySounds.click(viewer);
                cycleSort();
                page = 0;
                updatePage();
                return true;
            }
            if (slot == navRowStart + 2) {
                EconomySounds.click(viewer);
                MenuUiSupport.close(viewer);
                startRequest(viewer, eco);
                return true;
            }
            if (slot == navRowStart + 6) {
                if (EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_DELIVERIES)) {
                    EconomySounds.click(viewer);
                    MenuUiSupport.close(viewer);
                    openClaims(viewer, eco);
                }
                return true;
            }
            if (slot == navRowStart + 7) {
                EconomySounds.click(viewer);
                MenuUiSupport.close(viewer);
                HubUi.open(viewer);
                return true;
            }
            if (slot == navRowStart + 8) {
                EconomySounds.click(viewer);
                if (query != null && !query.isBlank()) {
                    OrdersUi.open(viewer, eco, 0, null, sort, mineOnly);
                } else {
                    TextInputUi.openSearch(viewer, t.tr("economycraft.orders.search.title"), (p, q) -> OrdersUi.open(p, eco, 0, q, sort, mineOnly));
                }
                return true;
            }
            return false;
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            orders.removeListener(listener);
        }
    }

    private static class ClaimMenu extends CompatMenu {
        private final EconomyManager eco;
        private final ServerPlayer viewer;
        private final Translator t;
        private final List<ItemStack> items;
        private final SimpleContainer container;
        private final int rows;
        private final int itemsPerPage;
        private final int navRowStart;
        private int page;

        ClaimMenu(int id, Inventory inv, EconomyManager eco, ServerPlayer viewer, int page) {
            this(id, inv, eco, viewer, page, new ArrayList<>(eco.getDeliveries().getDeliveries(viewer.getUUID())));
        }

        private ClaimMenu(int id, Inventory inv, EconomyManager eco, ServerPlayer viewer, int page, List<ItemStack> resolved) {
            super(MenuUiSupport.getMenuType(MenuUiSupport.listMenuRows(resolved.size())), id);
            this.eco = eco;
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.items = resolved;
            this.rows = MenuUiSupport.listMenuRows(resolved.size());
            this.itemsPerPage = (rows - 1) * 9;
            this.navRowStart = itemsPerPage;
            this.container = new SimpleContainer(rows * 9);
            this.page = page;

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, rows * 9)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + rows * 18 + 14)) {
                this.addSlot(slot);
            }
            render();
        }

        private void refresh() {
            List<ItemStack> updated = eco.getDeliveries().getDeliveries(viewer.getUUID());
            if (MenuUiSupport.listMenuRows(updated.size()) != rows) {
                openClaims(viewer, eco, page);
                return;
            }
            items.clear();
            items.addAll(updated);
            render();
        }

        private void render() {
            container.clearContent();
            int totalPages = MenuUiSupport.totalPages(items.size(), itemsPerPage);
            page = Math.clamp(page, 0, totalPages - 1);
            int start = page * itemsPerPage;

            for (int i = 0; i < itemsPerPage; i++) {
                int index = start + i;
                if (index >= items.size()) break;
                container.setItem(i, display(items.get(index)));
            }

            if (items.isEmpty()) {
                container.setItem(Math.min(4, itemsPerPage - 1), MenuUiSupport.emptyState(t.tr("economycraft.orders.claims.empty.name"),
                        t.tr("economycraft.orders.claims.empty.desc1"), t.tr("economycraft.orders.claims.empty.desc2")));
            }

            if (page > 0) container.setItem(navRowStart + 3, MenuUiSupport.prevPageButton(t));
            if (start + itemsPerPage < items.size()) container.setItem(navRowStart + 5, MenuUiSupport.nextPageButton(t));

            container.setItem(navRowStart, MenuUiSupport.createBalanceItem(viewer));
            container.setItem(navRowStart + 4, MenuUiSupport.pageIndicator(t, page, totalPages));
            if (!items.isEmpty()) {
                container.setItem(navRowStart + 7, MenuUiSupport.button(Items.DROPPER, t.tr("economycraft.orders.claims.drop_all.name"),
                        ChatFormatting.AQUA, MenuUiSupport.hint(t.tr("economycraft.orders.claims.drop_all.desc"))));
            }
            container.setItem(navRowStart + 8, MenuUiSupport.mainMenuButton(t));

            MenuUiSupport.fillFooter(container);
        }

        private ItemStack display(ItemStack stored) {
            ItemStack display = stored.copy();
            List<Component> lore = new ArrayList<>();
            ItemLore existing = display.get(DataComponents.LORE);
            if (existing != null) lore.addAll(existing.lines());
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), t.tr("economycraft.orders.claims.action"),
                    MenuUiSupport.LABEL_SECONDARY_COLOR));
            if (MenuUiSupport.hasContainerContents(stored)) {
                lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.ctrl_q"), t.tr("economycraft.common.preview_contents"),
                        MenuUiSupport.LABEL_SECONDARY_COLOR));
            }
            display.set(DataComponents.LORE, new ItemLore(lore));
            return display;
        }

        private boolean stillWaiting(ItemStack stored) {
            for (ItemStack delivery : eco.getDeliveries().getDeliveries(viewer.getUUID())) {
                if (delivery == stored) return true;
            }
            return false;
        }

        private int claim(ItemStack stored) {
            if (!stillWaiting(stored)) return 0;
            ItemStack remainder = stored.copy();
            viewer.getInventory().add(remainder);
            int taken = stored.getCount() - remainder.getCount();
            if (taken <= 0) return 0;

            if (remainder.isEmpty()) {
                eco.getDeliveries().removeDelivery(viewer.getUUID(), stored);
            } else {
                stored.shrink(taken);
                eco.getDeliveries().save();
            }
            return taken;
        }

        private void dropAll() {
            int dropped = 0;
            for (ItemStack stack : eco.getDeliveries().takeAll(viewer.getUUID())) {
                dropped += stack.getCount();
                ItemEntity entity = new ItemEntity(viewer.level(), viewer.getX(), viewer.getY(), viewer.getZ(), stack);
                entity.setPickUpDelay(40);
                entity.setThrower(viewer);
                viewer.level().addFreshEntity(entity);
            }
            if (dropped > 0) {
                EconomySounds.click(viewer);
                ChatCompat.sendPopup(viewer, OrdersTexts.droppedDeliveries(t, dropped));
            }
            refresh();
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= rows * 9) return false;

            if (slot < navRowStart) {
                int index = page * itemsPerPage + slot;
                if (index >= items.size()) return true;
                ItemStack stored = items.get(index);
                if (kind == ClickKind.THROW) {
                    if (MenuUiSupport.hasContainerContents(stored)) {
                        ContainerPreviewUi.open(viewer, stored, () -> openClaims(viewer, eco, page));
                    }
                    return true;
                }
                if (kind == ClickKind.PICKUP || kind == ClickKind.QUICK_MOVE) {
                    if (claim(stored) > 0) EconomySounds.itemPickedUp(viewer);
                    refresh();
                }
                return true;
            }

            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;
            if (slot == navRowStart + 3 && page > 0) { EconomySounds.page(viewer); page--; render(); return true; }
            if (slot == navRowStart + 5 && (page + 1) * itemsPerPage < items.size()) { EconomySounds.page(viewer); page++; render(); return true; }
            if (slot == navRowStart + 7 && !items.isEmpty()) {
                dropAll();
                return true;
            }
            if (slot == navRowStart + 8) {
                EconomySounds.click(viewer);
                MenuUiSupport.close(viewer);
                HubUi.open(viewer);
                return true;
            }
            return true;
        }
    }
}

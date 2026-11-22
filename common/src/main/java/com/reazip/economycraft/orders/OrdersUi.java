package com.reazip.economycraft.orders;

import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.EconomyManager;
import com.reazip.economycraft.HubUi;
import com.reazip.economycraft.SellService;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.util.ClickKind;
import com.reazip.economycraft.util.CompatMenu;
import com.reazip.economycraft.util.ContainerPreviewUi;
import com.reazip.economycraft.util.EconomyPermissions;
import com.reazip.economycraft.util.EconomyPermissions.Nodes;
import com.reazip.economycraft.util.EconomySounds;
import com.reazip.economycraft.util.ExpirationUtil;
import com.reazip.economycraft.util.IdentityCompat;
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
import java.util.UUID;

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
        MenuUiSupport.openMenu(player, t.tr("economycraft.common.deliveries.name"), (id, inv) -> new ClaimMenu(id, inv, eco, player.getUUID(), page));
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
        int max = Inventory.INVENTORY_SIZE * prototype.getMaxStackSize();
        NumberInputUi.openCount(player, t.tr("economycraft.common.how_many"), prototype, t.tr("economycraft.common.amount"), prototype.getMaxStackSize(), 1, max,
                (p, amount) -> choosePrice(p, eco, prototype, amount.intValue()),
                p -> startRequest(p, eco));
    }

    private static void choosePrice(ServerPlayer player, EconomyManager eco, ItemStack prototype, int amount) {
        Translator t = Translations.of(player);
        NumberInputUi.openMoney(player, t.tr("economycraft.orders.request.price_title"),
                prototype.copyWithCount(Math.min(amount, prototype.getMaxStackSize())),
                t.tr("economycraft.orders.request.total_reward"), 100L * amount, 1, EconomyManager.maxBalance(),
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

        long tax = MoneyMath.tax(price);
        EconomySounds.success(player);
        player.sendSystemMessage(OrdersTexts.requested(t, amount, Translations.itemName(prototype), price, tax));
        open(player, eco);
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

            var server = viewer.level().getServer();

            for (int i = 0; i < itemsPerPage; i++) {
                int index = start + i;
                if (index >= requests.size()) break;

                OrderRequest r = requests.get(index);
                ItemStack display = r.item.copy();

                boolean mine = viewer.getUUID().equals(r.requester);
                String reqName = MenuUiSupport.resolvePlayerName(server, r.requester);

                long tax = MoneyMath.tax(r.price);
                List<Component> lore = new ArrayList<>();
                addRewardLore(t, lore, r.price, tax, r.amount);
                lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.amount"), String.valueOf(r.amount), MenuUiSupport.LABEL_PRIMARY_COLOR));
                lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.orders.label.requester"), mine ? t.tr("economycraft.common.you") : Component.literal(reqName), MenuUiSupport.LABEL_PRIMARY_COLOR));
                lore.add(MenuUiSupport.hint(ExpirationUtil.expiresIn(t, r.expiresAt)));
                lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), mine ? t.tr("economycraft.orders.action.cancel") : t.tr("economycraft.orders.action.fulfill"),
                        MenuUiSupport.LABEL_SECONDARY_COLOR));
                if (MenuUiSupport.hasContainerContents(r.item)) {
                    lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.ctrl_q"), t.tr("economycraft.common.preview_contents"), MenuUiSupport.LABEL_SECONDARY_COLOR));
                }
                display.set(DataComponents.LORE, new ItemLore(lore));
                display.setCount(1);
                container.setItem(i, display);
            }

            if (requests.isEmpty()) {
                container.setItem(Math.min(4, itemsPerPage - 1), MenuUiSupport.button(Items.BOOK, t.tr("economycraft.orders.empty.name"),
                        ChatFormatting.YELLOW, MenuUiSupport.hint(t.tr("economycraft.orders.empty.desc"))));
            }

            if (page > 0) container.setItem(navRowStart + 3, MenuUiSupport.prevPageButton(t));
            if (start + itemsPerPage < requests.size()) container.setItem(navRowStart + 5, MenuUiSupport.nextPageButton(t));

            container.setItem(navRowStart, MenuUiSupport.createBalanceItem(eco, viewer.getUUID(), viewer,
                    IdentityCompat.of(viewer).name()));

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
                container.setItem(navRowStart + 6, MenuUiSupport.button(Items.ENDER_CHEST, t.tr("economycraft.common.deliveries.name"),
                        ChatFormatting.LIGHT_PURPLE, MenuUiSupport.hint(t.tr("economycraft.common.deliveries.desc"))));
            }

            container.setItem(navRowStart + 7, MenuUiSupport.button(Items.NETHER_STAR, t.tr("economycraft.common.button.main_menu"), ChatFormatting.YELLOW));

            boolean searching = query != null && !query.isBlank();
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
            if (kind != ClickKind.PICKUP) return false;

            if (slot >= 0 && slot < navRowStart) {
                int index = page * itemsPerPage + slot;
                if (index < requests.size()) {
                    OrderRequest req = requests.get(index);
                    int held = SellService.countHeld(viewer, req.item);
                    if (req.requester.equals(viewer.getUUID())) {
                        EconomySounds.click(viewer);
                        openRemove(viewer, req);
                    } else if (held <= 0) {
                        EconomySounds.failure(viewer);
                        viewer.sendSystemMessage(t.tr("economycraft.orders.error.no_items", Translations.itemName(req.item)).withStyle(ChatFormatting.RED));
                    } else if (OrderManager.requiresCompleteFulfillment(req) && held < req.amount) {
                        EconomySounds.failure(viewer);
                        viewer.sendSystemMessage(t.tr("economycraft.orders.error.all_at_once")
                                .withStyle(ChatFormatting.RED));
                    } else {
                        EconomySounds.click(viewer);
                        openConfirm(viewer, req);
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

        private void openConfirm(ServerPlayer player, OrderRequest req) {
            MenuUiSupport.openMenu(player, t.tr("economycraft.common.button.confirm"), (id, inv) -> new ConfirmMenu(id, inv, req, RequestMenu.this));
        }

        private void openRemove(ServerPlayer player, OrderRequest req) {
            MenuUiSupport.openMenu(player, t.tr("economycraft.orders.remove.title"), (id, inv) -> new RemoveMenu(id, inv, req, RequestMenu.this));
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            orders.removeListener(listener);
        }
    }

    private static class ConfirmMenu extends CompatMenu {
        private final OrderRequest request;
        private final RequestMenu parent;
        private final Translator t;
        private final SimpleContainer container = new SimpleContainer(9);

        ConfirmMenu(int id, Inventory inv, OrderRequest req, RequestMenu parent) {
            super(MenuType.GENERIC_9x1, id);
            this.request = req;
            this.parent = parent;
            this.t = parent.t;

            int give = Math.min(SellService.countHeld(parent.viewer, req.item), req.amount);
            boolean complete = give >= req.amount;
            long payout = OrderFulfillment.payoutFor(req, give);

            container.setItem(MenuUiSupport.ROW_CONFIRM, MenuUiSupport.confirmButton(complete ? t.tr("economycraft.orders.fulfill.complete") : t.tr("economycraft.orders.fulfill.partial"),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.orders.fulfill.give"), t.tr("economycraft.orders.fulfill.give_value", give, req.amount), MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.orders.fulfill.earn"), EconomyCraft.formatMoney(payout), MenuUiSupport.LABEL_PRIMARY_COLOR)));

            ItemStack item = req.item.copy();
            var server = parent.viewer.level().getServer();
            String requesterName = MenuUiSupport.resolvePlayerName(server, req.requester);
            long tax = MoneyMath.tax(req.price);
            item.setCount(1);
            List<Component> itemLore = new ArrayList<>();
            addRewardLore(t, itemLore, req.price, tax, req.amount);
            itemLore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.amount"), String.valueOf(req.amount), MenuUiSupport.LABEL_PRIMARY_COLOR));
            itemLore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.orders.label.requester"), requesterName, MenuUiSupport.LABEL_PRIMARY_COLOR));
            itemLore.add(MenuUiSupport.hint(ExpirationUtil.expiresIn(t, req.expiresAt)));
            if (MenuUiSupport.hasContainerContents(req.item)) {
                itemLore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.ctrl_q"), t.tr("economycraft.common.preview_contents"), MenuUiSupport.LABEL_SECONDARY_COLOR));
            }
            item.set(DataComponents.LORE, new ItemLore(itemLore));
            container.setItem(MenuUiSupport.ROW_SUBJECT, item);

            container.setItem(MenuUiSupport.ROW_CANCEL, MenuUiSupport.cancelButton(t));
            MenuUiSupport.fillFooter(container);

            for (Slot slot : MenuUiSupport.confirmRowSlots(container)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 40)) {
                this.addSlot(slot);
            }
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (kind == ClickKind.THROW && slot == MenuUiSupport.ROW_SUBJECT && MenuUiSupport.hasContainerContents(request.item)) {
                ContainerPreviewUi.open((ServerPlayer) player, request.item,
                        () -> parent.openConfirm((ServerPlayer) player, request));
                return true;
            }
            if (kind != ClickKind.PICKUP) return false;

            if (slot == MenuUiSupport.ROW_CONFIRM) {
                ServerPlayer serverPlayer = (ServerPlayer) player;
                var server = serverPlayer.level().getServer();

                if (!EconomyConfig.get().orders.enabled) {
                    fail(serverPlayer, t.tr("economycraft.orders.error.disabled"));
                    MenuUiSupport.close(serverPlayer);
                    return true;
                }
                OrderRequest current = parent.orders.getRequest(request.id);
                int give = current == null ? 0 : Math.min(SellService.countHeld(serverPlayer, current.item), current.amount);
                if (current == null) {
                    EconomySounds.failure(serverPlayer);
                    serverPlayer.sendSystemMessage(t.tr("economycraft.orders.error.unavailable").withStyle(ChatFormatting.RED));
                } else if (give <= 0) {
                    EconomySounds.failure(serverPlayer);
                    serverPlayer.sendSystemMessage(t.tr("economycraft.orders.error.none_to_give").withStyle(ChatFormatting.RED));
                } else {
                    OrderFulfillment.Result result = OrderFulfillment.fulfill(parent.eco, serverPlayer, current.id, give);
                    switch (result.status()) {
                        case OK -> {
                            EconomySounds.success(serverPlayer);
                            String requesterName = MenuUiSupport.resolvePlayerName(server, result.requester());
                            serverPlayer.sendSystemMessage(OrdersTexts.fulfilled(t, result.given(),
                                    Translations.itemName(result.item()), requesterName, result.payout(), result.remaining()));
                        }
                        case REQUESTER_CANT_PAY -> fail(serverPlayer, t.tr("economycraft.orders.error.requester_cant_pay"));
                        case FULFILLER_CANT_RECEIVE -> fail(serverPlayer, t.tr("economycraft.orders.error.balance_too_high"));
                        case OWN_ORDER -> fail(serverPlayer, t.tr("economycraft.orders.error.own_request"));
                        case FULL_AMOUNT_REQUIRED -> fail(serverPlayer, t.tr("economycraft.orders.error.all_at_once"));
                        default -> fail(serverPlayer, t.tr("economycraft.orders.error.unavailable"));
                    }
                }

                parent.updatePage();
                MenuUiSupport.close(serverPlayer);
                OrdersUi.open(serverPlayer, parent.eco, 0, parent.query, parent.sort, parent.mineOnly);
                return true;
            }

            if (slot == MenuUiSupport.ROW_CANCEL) {
                EconomySounds.click((ServerPlayer) player);
                MenuUiSupport.close((ServerPlayer) player);
                OrdersUi.open((ServerPlayer) player, parent.eco, 0, parent.query, parent.sort, parent.mineOnly);
                return true;
            }
            return false;
        }

        private static void fail(ServerPlayer player, Component message) {
            EconomySounds.failure(player);
            player.sendSystemMessage(message.copy().withStyle(ChatFormatting.RED));
        }
    }

    private static class RemoveMenu extends CompatMenu {
        private final OrderRequest request;
        private final RequestMenu parent;
        private final Translator t;
        private final SimpleContainer container = new SimpleContainer(9);

        RemoveMenu(int id, Inventory inv, OrderRequest req, RequestMenu parent) {
            super(MenuType.GENERIC_9x1, id);
            this.request = req;
            this.parent = parent;
            this.t = parent.t;

            container.setItem(MenuUiSupport.ROW_CONFIRM, MenuUiSupport.confirmButton(t.tr("economycraft.common.button.confirm")));

            ItemStack item = req.item.copy();
            long tax = MoneyMath.tax(req.price);
            List<Component> itemLore = new ArrayList<>();
            addRewardLore(t, itemLore, req.price, tax, req.amount);
            itemLore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.amount"), String.valueOf(req.amount), MenuUiSupport.LABEL_PRIMARY_COLOR));
            itemLore.add(MenuUiSupport.hint(ExpirationUtil.expiresIn(t, req.expiresAt)));
            itemLore.add(MenuUiSupport.line(t.tr("economycraft.orders.remove.warning"), ChatFormatting.RED));
            item.set(DataComponents.LORE, new ItemLore(itemLore));
            container.setItem(MenuUiSupport.ROW_SUBJECT, item);

            container.setItem(MenuUiSupport.ROW_CANCEL, MenuUiSupport.cancelButton(t));
            MenuUiSupport.fillFooter(container);

            for (Slot slot : MenuUiSupport.confirmRowSlots(container)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 40)) {
                this.addSlot(slot);
            }
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (kind != ClickKind.PICKUP) return false;

            if (slot == MenuUiSupport.ROW_CONFIRM) {
                ServerPlayer serverPlayer = (ServerPlayer) player;
                OrderFulfillment.CancelStatus status = OrderFulfillment.cancel(parent.eco, serverPlayer.getUUID(), request.id);
                switch (status) {
                    case OK -> {
                        EconomySounds.itemPickedUp(serverPlayer);
                        serverPlayer.sendSystemMessage(t.tr("economycraft.orders.message.removed").withStyle(ChatFormatting.GREEN));
                    }
                    default -> {
                        EconomySounds.failure(serverPlayer);
                        serverPlayer.sendSystemMessage(t.tr("economycraft.orders.error.unavailable").withStyle(ChatFormatting.RED));
                    }
                }
                MenuUiSupport.close(serverPlayer);
                OrdersUi.open(serverPlayer, parent.eco, 0, parent.query, parent.sort, parent.mineOnly);
                return true;
            }
            if (slot == MenuUiSupport.ROW_CANCEL) {
                EconomySounds.click((ServerPlayer) player);
                MenuUiSupport.close((ServerPlayer) player);
                OrdersUi.open((ServerPlayer) player, parent.eco, 0, parent.query, parent.sort, parent.mineOnly);
                return true;
            }
            return false;
        }
    }

    private static class ClaimMenu extends CompatMenu {
        private final EconomyManager eco;
        private final UUID owner;
        private final Translator t;
        private final SimpleContainer container = new SimpleContainer(54);
        private final List<ItemStack> items = new ArrayList<>();
        private int page;
        private final int navRowStart = 45;

        ClaimMenu(int id, Inventory inv, EconomyManager eco, UUID owner, int page) {
            super(MenuType.GENERIC_9x6, id);
            this.eco = eco;
            this.owner = owner;
            this.t = Translations.of((ServerPlayer) inv.player);
            this.page = page;
            updatePage();
            for (int i = 0; i < 54; i++) {
                int r = i / 9;
                int c = i % 9;
                int idx = i;
                this.addSlot(new Slot(container, i, 8 + c * 18, 18 + r * 18) {
                    @Override public boolean mayPlace(ItemStack stack) { return false; }
                    @Override public boolean mayPickup(Player player) {
                        return isDeliverySlot(idx) && super.mayPickup(player);
                    }
                });
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + 6 * 18 + 14)) {
                this.addSlot(slot);
            }
        }

        private void updatePage() {
            items.clear();
            items.addAll(eco.getDeliveries().getDeliveries(owner));
            container.clearContent();
            int start = page * 45;
            int totalPages = MenuUiSupport.totalPages(items.size(), 45);
            for (int i = 0; i < 45; i++) {
                int index = start + i;
                if (index >= items.size()) break;
                container.setItem(i, items.get(index));
            }

            if (items.isEmpty()) {
                container.setItem(22, MenuUiSupport.button(Items.BOOK, t.tr("economycraft.orders.claims.empty.name"), ChatFormatting.YELLOW,
                        MenuUiSupport.hint(t.tr("economycraft.orders.claims.empty.desc1")),
                        MenuUiSupport.hint(t.tr("economycraft.orders.claims.empty.desc2"))));
            }

            if (page > 0) container.setItem(navRowStart + 3, MenuUiSupport.prevPageButton(t));
            if (start + 45 < items.size()) container.setItem(navRowStart + 5, MenuUiSupport.nextPageButton(t));

            ServerPlayer viewer = getViewer();
            String name = MenuUiSupport.resolvePlayerName(eco.getServer(), owner);
            container.setItem(navRowStart, MenuUiSupport.createBalanceItem(t, eco, owner, viewer, name));
            container.setItem(navRowStart + 4, MenuUiSupport.pageIndicator(t, page, totalPages));
            container.setItem(navRowStart + 8, MenuUiSupport.button(Items.NETHER_STAR, t.tr("economycraft.common.button.main_menu"), ChatFormatting.YELLOW));

            MenuUiSupport.fillFooter(container);
        }

        private ServerPlayer getViewer() {
            return eco.getServer().getPlayerList().getPlayer(owner);
        }

        private int claimStack(Player player, ItemStack stack) {
            ItemStack remainder = stack.copy();
            player.getInventory().add(remainder);
            int taken = stack.getCount() - remainder.getCount();
            if (taken <= 0) return 0;

            if (remainder.isEmpty()) {
                eco.getDeliveries().removeDelivery(owner, stack);
            } else {
                stack.shrink(taken);
                eco.getDeliveries().save();
            }
            return taken;
        }

        private boolean isDeliverySlot(int slot) {
            return slot >= 0 && slot < 45 && page * 45 + slot < items.size();
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= 54) return false;

            if (kind == ClickKind.THROW && slot < 45) {
                Slot s = this.slots.get(slot);
                if (s.hasItem() && MenuUiSupport.hasContainerContents(s.getItem())) {
                    ServerPlayer sp = (ServerPlayer) player;
                    ContainerPreviewUi.open(sp, s.getItem(), () -> OrdersUi.openClaims(sp, eco, page));
                }
                return true;
            }
            if (kind == ClickKind.PICKUP) {
                if (slot < 45) {
                    if (isDeliverySlot(slot)) {
                        Slot s = this.slots.get(slot);
                        if (claimStack(player, s.getItem()) > 0) {
                            EconomySounds.itemPickedUp((ServerPlayer) player);
                            updatePage();
                        }
                    }
                    return true;
                }
                if (slot == navRowStart + 3 && page > 0) { EconomySounds.page((ServerPlayer) player); page--; updatePage(); return true; }
                if (slot == navRowStart + 5 && (page + 1) * 45 < items.size()) { EconomySounds.page((ServerPlayer) player); page++; updatePage(); return true; }
                if (slot == navRowStart + 8) {
                    EconomySounds.click((ServerPlayer) player);
                    MenuUiSupport.close((ServerPlayer) player);
                    HubUi.open((ServerPlayer) player);
                    return true;
                }
                return true;
            }
            return kind != ClickKind.QUICK_MOVE;
        }

        @Override
        public ItemStack quickMoveStack(Player player, int idx) {
            Slot slot = this.slots.get(idx);
            if (!slot.hasItem()) return ItemStack.EMPTY;
            if (isDeliverySlot(idx)) {
                ItemStack stack = slot.getItem();
                ItemStack claimed = stack.copy();
                int taken = claimStack(player, stack);
                if (taken <= 0) return ItemStack.EMPTY;

                EconomySounds.itemPickedUp((ServerPlayer) player);
                updatePage();
                return claimed.copyWithCount(taken);
            }
            return ItemStack.EMPTY;
        }
    }
}

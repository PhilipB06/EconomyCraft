package com.reazip.economycraft.auction;

import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.EconomyManager;
import com.reazip.economycraft.HubUi;
import com.reazip.economycraft.SellService;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.orders.OrdersUi;
import com.reazip.economycraft.util.ChatCompat;
import com.reazip.economycraft.util.ClickKind;
import com.reazip.economycraft.util.CompatMenu;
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

public final class AuctionUi {
    private AuctionUi() {}

    public static void open(ServerPlayer player, AuctionManager auctions) {
        open(player, auctions, 0, null, SortMode.DEFAULT, false);
    }

    public static void openSearch(ServerPlayer player, AuctionManager auctions, String query) {
        open(player, auctions, 0, query, SortMode.DEFAULT, false);
    }

    static void open(ServerPlayer player, AuctionManager auctions, int page, @Nullable String query, SortMode sort, boolean mineOnly) {
        Translator t = Translations.of(player);
        if (!MenuUiSupport.checkOrDeny(player, EconomyPermissions.checkCommand(player, Nodes.COMMAND_AUCTION))) return;
        MenuUiSupport.openMenu(player, t.tr("economycraft.auction.title"), (id, inv) -> new AuctionMenu(id, inv, auctions, player, page, query, sort, mineOnly));
    }

    private static void openConfirm(ServerPlayer player, AuctionManager auctions, AuctionListing listing,
                                    @Nullable String query, SortMode sort, boolean mineOnly) {
        Translator t = Translations.of(player);
        MenuUiSupport.openMenu(player, t.tr("economycraft.common.button.confirm"), (id, inv) ->
                new ConfirmMenu(id, inv, auctions, listing, player, query, sort, mineOnly));
    }

    private static void openRemove(ServerPlayer player, AuctionManager auctions, AuctionListing listing,
                                   @Nullable String query, SortMode sort, boolean mineOnly) {
        Translator t = Translations.of(player);
        MenuUiSupport.openMenu(player, t.tr("economycraft.auction.remove.title"), (id, inv) ->
                new RemoveMenu(id, inv, auctions, listing, player, query, sort, mineOnly));
    }

    private static boolean canAfford(ServerPlayer player, long price) {
        long total = price + MoneyMath.tax(price);
        return EconomyCraft.getManager(player.level().getServer()).getBalance(player.getUUID(), true) >= total;
    }

    private static Component createPriceLore(Translator t, long price, long tax) {
        return MenuUiSupport.labeledValue(t, t.tr("economycraft.common.price"), MenuUiSupport.moneyWithTax(t, price, tax, true), MenuUiSupport.LABEL_PRIMARY_COLOR);
    }

    private static void startListing(ServerPlayer player, AuctionManager auctions) {
        Translator t = Translations.of(player);
        if (auctions.hasReachedLimit(player.getUUID())) {
            EconomySounds.failure(player);
            player.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.auction.error.limit_reached", auctions.getEffectiveLimit(player.getUUID())), ChatFormatting.RED));
            open(player, auctions);
            return;
        }
        ItemPickerUi.open(player, t.tr("economycraft.auction.list.pick_title"), ItemPickerUi.Source.INVENTORY, null,
                (picker, choice) -> chooseAmount(picker, auctions, choice),
                p -> open(p, auctions));
    }

    private static void chooseAmount(ServerPlayer player, AuctionManager auctions, ItemPickerUi.Choice choice) {
        Translator t = Translations.of(player);
        ItemStack prototype = choice.prototype();
        int max = Math.min(choice.heldCount(), prototype.getMaxStackSize());
        if (max <= 0) {
            EconomySounds.failure(player);
            player.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.auction.error.item_gone"), ChatFormatting.RED));
            open(player, auctions);
            return;
        }
        if (max == 1) {
            choosePrice(player, auctions, prototype, 1);
            return;
        }

        NumberInputUi.openCount(player, t.tr("economycraft.common.how_many"), prototype, t.tr("economycraft.common.amount"), max, 1, max,
                (p, amount) -> choosePrice(p, auctions, prototype, amount.intValue()),
                p -> startListing(p, auctions));
    }

    private static void choosePrice(ServerPlayer player, AuctionManager auctions, ItemStack prototype, int amount) {
        Translator t = Translations.of(player);
        NumberInputUi.openMoney(player, t.tr("economycraft.auction.list.price_title"), prototype.copyWithCount(amount), t.tr("economycraft.common.price"),
                100, 1, EconomyManager.maxBalance(), t.tr("economycraft.auction.list.confirm"), price -> listingLore(t, amount, price),
                (p, price) -> createListing(p, auctions, prototype, amount, price),
                p -> backFromPrice(player, auctions, prototype));
    }

    private static void backFromPrice(ServerPlayer player, AuctionManager auctions, ItemStack prototype) {
        int held = SellService.countHeld(player, prototype);
        if (Math.min(held, prototype.getMaxStackSize()) <= 1) {
            startListing(player, auctions);
        } else {
            chooseAmount(player, auctions, new ItemPickerUi.Choice(prototype, held));
        }
    }

    private static List<Component> listingLore(Translator t, int amount, long price) {
        long tax = MoneyMath.tax(price);
        List<Component> lore = new ArrayList<>();
        lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.amount"), String.valueOf(amount), MenuUiSupport.LABEL_PRIMARY_COLOR));
        lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.auction.list.you_receive"), EconomyCraft.formatMoney(price),
                MenuUiSupport.LABEL_PRIMARY_COLOR));
        if (tax > 0) {
            lore.add(MenuUiSupport.hint(t.tr("economycraft.auction.list.buyer_pays", EconomyCraft.formatMoney(price + tax))));
        }
        return lore;
    }

    private static void createListing(ServerPlayer player, AuctionManager auctions, ItemStack prototype, int amount, long price) {
        Translator t = Translations.of(player);
        if (!EconomyConfig.get().auction.enabled) {
            EconomySounds.failure(player);
            player.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.auction.error.disabled"), ChatFormatting.RED));
            MenuUiSupport.close(player);
            return;
        }
        if (auctions.hasReachedLimit(player.getUUID())) {
            EconomySounds.failure(player);
            player.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.auction.error.limit_reached", auctions.getEffectiveLimit(player.getUUID())), ChatFormatting.RED));
            open(player, auctions);
            return;
        }
        if (!takeFromInventory(player, prototype, amount)) {
            EconomySounds.failure(player);
            player.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.auction.error.no_longer_have", amount, Translations.itemName(prototype)), ChatFormatting.RED));
            open(player, auctions);
            return;
        }

        AuctionListing listing = new AuctionListing();
        listing.seller = player.getUUID();
        listing.price = price;
        listing.item = prototype.copyWithCount(amount);
        listing.createdAt = System.currentTimeMillis();
        listing.expiresAt = ExpirationUtil.expiresAt(listing.createdAt, EconomyConfig.get().auction.expirationHours);
        auctions.addListing(listing);

        long tax = MoneyMath.tax(price);
        EconomySounds.success(player);
        player.sendSystemMessage(AuctionTexts.listed(t, amount, Translations.itemName(prototype), price, tax));
        open(player, auctions);
    }

    private static boolean takeFromInventory(ServerPlayer player, ItemStack prototype, int amount) {
        if (SellService.countHeld(player, prototype) < amount) return false;
        SellService.removeHeld(player, prototype, amount);
        return true;
    }

    private static class AuctionMenu extends CompatMenu {
        private final AuctionManager auctions;
        private final ServerPlayer viewer;
        private final Translator t;
        @Nullable private final String query;
        private SortMode sort;
        private boolean mineOnly;
        private List<AuctionListing> listings;
        private final SimpleContainer container;
        private final int rows;
        private final int itemsPerPage;
        private final int navRowStart;
        private int page;
        private final Runnable listener = this::updatePage;

        AuctionMenu(int id, Inventory inv, AuctionManager auctions, ServerPlayer viewer, int page, @Nullable String query,
                 SortMode sort, boolean mineOnly) {
            this(id, inv, auctions, viewer, page, query, sort, mineOnly, resolveListings(auctions, query, sort, mineOnly, viewer));
        }

        private AuctionMenu(int id, Inventory inv, AuctionManager auctions, ServerPlayer viewer, int page, @Nullable String query,
                         SortMode sort, boolean mineOnly, List<AuctionListing> resolved) {
            super(MenuUiSupport.getMenuType(MenuUiSupport.listMenuRows(resolved.size())), id);
            this.auctions = auctions;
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
            this.listings = resolved;
            renderPage();
            auctions.addListener(listener);
            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, rows * 9)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + rows * 18 + 14)) {
                this.addSlot(slot);
            }
        }

        private static List<AuctionListing> resolveListings(AuctionManager auctions, @Nullable String query, SortMode sort,
                                                         boolean mineOnly, ServerPlayer viewer) {
            List<AuctionListing> list = new ArrayList<>(auctions.getListings());
            var server = viewer.level().getServer();
            list.removeIf(l -> MenuUiSupport.resolvePlayerName(server, l.seller) == null);
            if (query != null && !query.isBlank()) {
                ItemSearch search = ItemSearch.of(query, viewer);
                list.removeIf(l -> !search.matches(l.item));
            }
            if (mineOnly) {
                list.removeIf(l -> !viewer.getUUID().equals(l.seller));
            }
            if (sort == SortMode.PRICE_ASC) {
                list.sort(Comparator.comparingLong(l -> l.price));
            } else if (sort == SortMode.PRICE_DESC) {
                list.sort((a, b) -> Long.compare(b.price, a.price));
            }
            return list;
        }

        private void updatePage() {
            List<AuctionListing> updated = resolveListings(auctions, query, sort, mineOnly, viewer);
            if (MenuUiSupport.listMenuRows(updated.size()) != rows) {
                AuctionUi.open(viewer, auctions, 0, query, sort, mineOnly);
                return;
            }
            listings = updated;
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
            int totalPages = MenuUiSupport.totalPages(listings.size(), itemsPerPage);
            page = Math.min(page, totalPages - 1);
            int start = page * itemsPerPage;

            for (int i = 0; i < itemsPerPage; i++) {
                int idx = start + i;
                if (idx >= listings.size()) break;

                AuctionListing l = listings.get(idx);
                ItemStack display = l.item.copy();

                String sellerName = MenuUiSupport.resolvePlayerName(viewer.level().getServer(), l.seller);
                boolean mine = viewer.getUUID().equals(l.seller);

                long tax = MoneyMath.tax(l.price);
                List<Component> lore = new ArrayList<>();
                lore.add(createPriceLore(t, l.price, tax));
                lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.auction.label.seller"), mine ? t.tr("economycraft.common.you") : Component.literal(sellerName), MenuUiSupport.LABEL_PRIMARY_COLOR));
                lore.add(MenuUiSupport.hint(ExpirationUtil.expiresIn(t, l.expiresAt)));
                lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), mine ? t.tr("economycraft.auction.action.remove") : t.tr("economycraft.auction.action.buy"), MenuUiSupport.LABEL_SECONDARY_COLOR));
                if (MenuUiSupport.hasContainerContents(l.item)) {
                    lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.ctrl_q"), t.tr("economycraft.common.preview_contents"), MenuUiSupport.LABEL_SECONDARY_COLOR));
                }
                display.set(DataComponents.LORE, new ItemLore(lore));
                container.setItem(i, display);
            }

            if (listings.isEmpty()) {
                container.setItem(Math.min(4, itemsPerPage - 1), MenuUiSupport.button(Items.BOOK, t.tr("economycraft.auction.empty.name"),
                        ChatFormatting.YELLOW, MenuUiSupport.hint(t.tr("economycraft.auction.empty.desc"))));
            }

            if (page > 0) container.setItem(navRowStart + 3, MenuUiSupport.prevPageButton(t));
            if (start + itemsPerPage < listings.size()) container.setItem(navRowStart + 5, MenuUiSupport.nextPageButton(t));

            container.setItem(navRowStart, MenuUiSupport.createBalanceItem(viewer));

            container.setItem(navRowStart + 1, MenuUiSupport.button(Items.HOPPER, t.tr("economycraft.common.sort"),
                    MenuUiSupport.LABEL_PRIMARY_COLOR,
                    MenuUiSupport.italicHint(t.tr("economycraft.common.hint.click_to_cycle")),
                    MenuUiSupport.toggleOption(t.tr("economycraft.common.sort.recently_listed"), !mineOnly && sort == SortMode.DEFAULT),
                    MenuUiSupport.toggleOption(t.tr("economycraft.common.sort.lowest_price"), !mineOnly && sort == SortMode.PRICE_ASC),
                    MenuUiSupport.toggleOption(t.tr("economycraft.common.sort.highest_price"), !mineOnly && sort == SortMode.PRICE_DESC),
                    MenuUiSupport.toggleOption(t.tr("economycraft.common.sort.mine_only"), mineOnly)));

            container.setItem(navRowStart + 2, MenuUiSupport.button(Items.WRITABLE_BOOK, t.tr("economycraft.auction.list.name"),
                    ChatFormatting.GREEN, MenuUiSupport.hint(t.tr("economycraft.auction.list.desc"))));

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
                if (index < listings.size() && MenuUiSupport.hasContainerContents(listings.get(index).item)) {
                    ContainerPreviewUi.open(viewer, listings.get(index).item,
                            () -> AuctionUi.open(viewer, auctions, page, query, sort, mineOnly));
                }
                return true;
            }
            if (kind != ClickKind.PICKUP) return false;

            if (slot >= 0 && slot < navRowStart) {
                int index = page * itemsPerPage + slot;
                if (index < listings.size()) {
                    AuctionListing listing = listings.get(index);
                    if (listing.seller.equals(viewer.getUUID())) {
                        EconomySounds.click(viewer);
                        openRemove(viewer, auctions, listing, query, sort, mineOnly);
                    } else if (!canAfford(viewer, listing.price)) {
                        EconomySounds.failure(viewer);
                        viewer.sendSystemMessage(t.tr("economycraft.auction.error.not_enough_balance").withStyle(ChatFormatting.RED));
                    } else {
                        EconomySounds.click(viewer);
                        openConfirm(viewer, auctions, listing, query, sort, mineOnly);
                    }
                    return true;
                }
            }
            if (slot == navRowStart + 3 && page > 0) { EconomySounds.page(viewer); page--; updatePage(); return true; }
            if (slot == navRowStart + 5 && (page + 1) * itemsPerPage < listings.size()) { EconomySounds.page(viewer); page++; updatePage(); return true; }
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
                startListing(viewer, auctions);
                return true;
            }
            if (slot == navRowStart + 6) {
                if (EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_DELIVERIES)) {
                    EconomySounds.click(viewer);
                    MenuUiSupport.close(viewer);
                    OrdersUi.openClaims(viewer, EconomyCraft.getManager(viewer.level().getServer()));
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
                    AuctionUi.open(viewer, auctions, 0, null, sort, mineOnly);
                } else {
                    TextInputUi.openSearch(viewer, t.tr("economycraft.auction.search.title"), (p, q) -> AuctionUi.open(p, auctions, 0, q, sort, mineOnly));
                }
                return true;
            }
            return false;
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            auctions.removeListener(listener);
        }
    }

    private static class ConfirmMenu extends CompatMenu {
        private final AuctionManager auctions;
        private final AuctionListing listing;
        @Nullable private final String query;
        private final SortMode sort;
        private final boolean mineOnly;
        private final Translator t;
        private final SimpleContainer container = new SimpleContainer(9);

        ConfirmMenu(int id, Inventory inv, AuctionManager auctions, AuctionListing listing, ServerPlayer viewer,
                    @Nullable String query, SortMode sort, boolean mineOnly) {
            super(MenuType.GENERIC_9x1, id);
            this.auctions = auctions;
            this.listing = listing;
            this.t = Translations.of(viewer);
            this.query = query;
            this.sort = sort;
            this.mineOnly = mineOnly;

            container.setItem(MenuUiSupport.ROW_CONFIRM, MenuUiSupport.confirmButton(t.tr("economycraft.common.button.confirm")));

            String sellerName = MenuUiSupport.resolvePlayerName(viewer.level().getServer(), listing.seller);

            ItemStack item = listing.item.copy();
            long tax = MoneyMath.tax(listing.price);
            List<Component> lore = new ArrayList<>();
            lore.add(createPriceLore(t, listing.price, tax));
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.auction.label.seller"), sellerName, MenuUiSupport.LABEL_PRIMARY_COLOR));
            lore.add(MenuUiSupport.hint(ExpirationUtil.expiresIn(t, listing.expiresAt)));
            if (MenuUiSupport.hasContainerContents(listing.item)) {
                lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.ctrl_q"), t.tr("economycraft.common.preview_contents"), MenuUiSupport.LABEL_SECONDARY_COLOR));
            }
            item.set(DataComponents.LORE, new ItemLore(lore));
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
            if (kind == ClickKind.THROW && slot == MenuUiSupport.ROW_SUBJECT && MenuUiSupport.hasContainerContents(listing.item)) {
                ContainerPreviewUi.open((ServerPlayer) player, listing.item,
                        () -> AuctionUi.openConfirm((ServerPlayer) player, auctions, listing, query, sort, mineOnly));
                return true;
            }
            if (kind != ClickKind.PICKUP) return false;

            if (slot == MenuUiSupport.ROW_CONFIRM) {
                ServerPlayer sp = (ServerPlayer) player;
                var server = sp.level().getServer();
                EconomyManager eco = EconomyCraft.getManager(server);

                if (!EconomyConfig.get().auction.enabled) {
                    fail(sp, t.tr("economycraft.auction.error.disabled"));
                    MenuUiSupport.close(sp);
                    return true;
                }
                AuctionTrade.PurchaseResult result = AuctionTrade.purchase(eco, sp, listing.id);
                switch (result.status()) {
                    case OK -> {
                        EconomySounds.success(sp);
                        if (result.stored()) {
                            ChatCompat.sendClaimPrompt(sp, t.tr("economycraft.common.prompt.item_stored"));
                        } else {
                            String sellerName = MenuUiSupport.resolvePlayerName(server, result.seller());
                            sp.sendSystemMessage(
                                    t.tr("economycraft.auction.message.purchased", result.item().getCount(), Translations.itemName(result.item()), sellerName, EconomyCraft.formatMoneyChat(result.totalPaid()))
                                            .withStyle(ChatFormatting.GREEN));
                        }
                    }
                    case OWN_LISTING -> fail(sp, t.tr("economycraft.auction.error.own_listing"));
                    case CANT_AFFORD -> fail(sp, t.tr("economycraft.auction.error.not_enough_balance"));
                    case SELLER_CANT_RECEIVE -> fail(sp, t.tr("economycraft.auction.error.seller_cant_receive"));
                    default -> fail(sp, t.tr("economycraft.auction.error.unavailable"));
                }
                MenuUiSupport.close(sp);
                AuctionUi.open(sp, auctions, 0, query, sort, mineOnly);
                return true;
            }

            if (slot == MenuUiSupport.ROW_CANCEL) {
                EconomySounds.click((ServerPlayer) player);
                MenuUiSupport.close((ServerPlayer) player);
                AuctionUi.open((ServerPlayer) player, auctions, 0, query, sort, mineOnly);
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
        private final AuctionManager auctions;
        private final AuctionListing listing;
        private final ServerPlayer viewer;
        private final Translator t;
        @Nullable private final String query;
        private final SortMode sort;
        private final boolean mineOnly;
        private final SimpleContainer container = new SimpleContainer(9);

        RemoveMenu(int id, Inventory inv, AuctionManager auctions, AuctionListing listing, ServerPlayer viewer,
                   @Nullable String query, SortMode sort, boolean mineOnly) {
            super(MenuType.GENERIC_9x1, id);
            this.auctions = auctions;
            this.listing = listing;
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.query = query;
            this.sort = sort;
            this.mineOnly = mineOnly;

            container.setItem(MenuUiSupport.ROW_CONFIRM, MenuUiSupport.confirmButton(t.tr("economycraft.common.button.confirm")));

            ItemStack item = listing.item.copy();
            long tax = MoneyMath.tax(listing.price);
            item.set(DataComponents.LORE, new ItemLore(List.of(
                    createPriceLore(t, listing.price, tax),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.auction.label.seller"), t.tr("economycraft.common.you"), MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.hint(ExpirationUtil.expiresIn(t, listing.expiresAt)),
                    MenuUiSupport.line(t.tr("economycraft.auction.remove.warning"), ChatFormatting.RED))));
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
                ServerPlayer sp = (ServerPlayer) player;
                AuctionTrade.CancelResult result = AuctionTrade.cancel(EconomyCraft.getManager(sp.level().getServer()), sp, listing.id);
                switch (result.status()) {
                    case OK -> {
                        EconomySounds.itemPickedUp(viewer);
                        if (result.stored()) {
                            ChatCompat.sendClaimPrompt(sp, t.tr("economycraft.common.prompt.item_stored"));
                        } else {
                            viewer.sendSystemMessage(t.tr("economycraft.auction.message.removed"));
                        }
                    }
                    case NOT_OWNER -> {
                        EconomySounds.failure(viewer);
                        viewer.sendSystemMessage(t.tr("economycraft.auction.error.not_owner").withStyle(ChatFormatting.RED));
                    }
                    default -> {
                        EconomySounds.failure(viewer);
                        viewer.sendSystemMessage(t.tr("economycraft.auction.error.unavailable"));
                    }
                }
                MenuUiSupport.close(sp);
                AuctionUi.open(sp, auctions, 0, query, sort, mineOnly);
                return true;
            }
            if (slot == MenuUiSupport.ROW_CANCEL) {
                EconomySounds.click((ServerPlayer) player);
                MenuUiSupport.close((ServerPlayer) player);
                AuctionUi.open((ServerPlayer) player, auctions, 0, query, sort, mineOnly);
                return true;
            }
            return false;
        }
    }
}

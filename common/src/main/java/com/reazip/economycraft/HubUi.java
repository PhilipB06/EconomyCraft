package com.reazip.economycraft;

import com.reazip.economycraft.admin.AdminUi;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.auction.AuctionUi;
import com.reazip.economycraft.orders.OrdersUi;
import com.reazip.economycraft.sell.SellUi;
import com.reazip.economycraft.shop.ShopUi;
import com.reazip.economycraft.util.ClickKind;
import com.reazip.economycraft.util.CompatMenu;
import com.reazip.economycraft.util.EconomyPermissions;
import com.reazip.economycraft.util.EconomyPermissions.Nodes;
import com.reazip.economycraft.util.EconomySounds;
import com.reazip.economycraft.util.ItemPickerUi;
import com.reazip.economycraft.util.MenuUiSupport;
import com.reazip.economycraft.util.NumberInputUi;
import com.reazip.economycraft.util.PlayerPickerUi;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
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

import java.util.ArrayList;
import java.util.List;

public final class HubUi {
    private HubUi() {}

    private static final int SIZE = 45;
    private static final int BALANCE = 4;
    private static final int SHOP = 10;
    private static final int AUCTION = 12;
    private static final int SELL = 14;
    private static final int ORDERS = 16;
    private static final int DAILY = 19;
    private static final int PAY = 21;
    private static final int LEADERBOARDS = 23;
    private static final int WORTH = 25;
    private static final int TRANSACTIONS = 28;
    private static final int DELIVERIES = 30;
    private static final int HELP = 32;
    private static final int CLOSE = 40;
    private static final int ADMIN = 44;

    public static void open(ServerPlayer player) {
        if (!EconomyPermissions.checkCommand(player, Nodes.COMMAND_MENU)) {
            MenuUiSupport.denyPermission(player);
            return;
        }
        MenuUiSupport.openMenu(player, Translations.of(player).tr("economycraft.hub.title"), (id, inv) -> new HubMenu(id, inv, player));
    }

    public static void openLeaderboards(ServerPlayer player) {
        MenuUiSupport.openMenu(player, Translations.of(player).tr("economycraft.leaderboard.title"), (id, inv) -> new LeaderboardsMenu(id, inv, player));
    }

    public static void openTop(ServerPlayer player, LeaderboardCategory category) {
        MenuUiSupport.openMenu(player, category.title(Translations.of(player)), (id, inv) -> new TopMenu(id, inv, player, category));
    }

    private static void startPay(ServerPlayer player) {
        EconomyManager eco = EconomyCraft.getManager(player.level().getServer());
        Translator t = Translations.of(player);
        PlayerPickerUi.open(player, t.tr("economycraft.hub.pay.pick_title"), false,
                (picker, target) -> {
                    long balance = eco.getBalance(picker.getUUID(), true);
                    if (balance <= 0) {
                        EconomySounds.failure(picker);
                        picker.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.hub.pay.no_money"), ChatFormatting.RED));
                        open(picker);
                        return;
                    }
                    ItemStack subject = MenuUiSupport.createBalanceItem(t, eco, target.id(), null, target.name());
                    NumberInputUi.openMoney(picker, t.tr("economycraft.hub.pay.title", target.name()), subject, t.tr("economycraft.common.amount"),
                            Math.min(100, balance), 1, balance,
                            t.tr("economycraft.hub.pay.confirm"),
                            amount -> List.of(
                                    MenuUiSupport.labeledValue(t, t.tr("economycraft.hub.pay.sending"), EconomyCraft.formatMoney(amount),
                                            MenuUiSupport.LABEL_PRIMARY_COLOR),
                                    MenuUiSupport.labeledValue(t, t.tr("economycraft.hub.pay.to"), target.name(), MenuUiSupport.LABEL_PRIMARY_COLOR),
                                    MenuUiSupport.hint(t.tr("economycraft.common.cannot_be_undone"))),
                            (p, amount) -> pay(p, target, amount),
                            HubUi::startPay);
                },
                HubUi::open);
    }

    private static void pay(ServerPlayer player, PlayerPickerUi.Target target, long amount) {
        EconomyManager eco = EconomyCraft.getManager(player.level().getServer());
        Translator t = Translations.of(player);
        var payment = eco.pay(player.getUUID(), target.id(), amount, EconomySources.PLAYER_PAYMENT);
        if (payment.successful()) {
            EconomySounds.success(player);
            player.sendSystemMessage(t.tr("economycraft.pay.sent", EconomyCraft.formatMoneyChat(amount), target.name())
                    .withStyle(ChatFormatting.GREEN));
            ServerPlayer online = player.level().getServer().getPlayerList().getPlayer(target.id());
            if (online != null) {
                EconomySounds.moneyReceived(online);
                online.sendSystemMessage(Translations.of(online).tr("economycraft.pay.received", player.getName().getString(), EconomyCraft.formatMoneyChat(amount)).withStyle(ChatFormatting.GREEN));
            }
        } else {
            EconomySounds.failure(player);
            Component message = payment.status() == com.reazip.economycraft.api.v1.BalanceMutationStatus.MAX_BALANCE_EXCEEDED
                    ? t.tr("economycraft.hub.pay.error.max_balance")
                    : t.tr("economycraft.common.error.not_enough_balance");
            player.sendSystemMessage(MenuUiSupport.line(message, ChatFormatting.RED));
        }
        open(player);
    }

    private static void startWorth(ServerPlayer player) {
        if (!EconomyConfig.get().selling.worthEnabled) {
            open(player);
            return;
        }

        ItemPickerUi.open(player, Translations.of(player).tr("economycraft.hub.worth.pick_title"), ItemPickerUi.Source.INVENTORY_AND_ALL, null,
                (picker, choice) -> {
                    if (!EconomyConfig.get().selling.worthEnabled) {
                        open(picker);
                        return;
                    }

                    ItemStack item = choice.prototype();
                    WorthCommand.showWorth(picker.createCommandSourceStack(), item, 1);
                    startWorth(picker);
                },
                HubUi::open);
    }

    private static class HubMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager eco;
        private final SimpleContainer container = new SimpleContainer(SIZE);

        HubMenu(int id, Inventory inv, ServerPlayer viewer) {
            super(MenuType.GENERIC_9x5, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.eco = EconomyCraft.getManager(viewer.level().getServer());

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, SIZE)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + 5 * 18 + 14)) {
                this.addSlot(slot);
            }
            render();
        }

        private void render() {
            container.clearContent();
            EconomyConfig config = EconomyConfig.get();

            ItemStack balance = MenuUiSupport.createBalanceItem(viewer);
            List<Component> balanceLore = new ArrayList<>();
            balanceLore.add(MenuUiSupport.balanceLore(t, eco.getBalance(viewer.getUUID(), true)));
            if (config.selling.dailyLimit > 0) {
                balanceLore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.hub.sell_limit_left"),
                        EconomyCraft.formatMoney(eco.getDailySellRemaining(viewer.getUUID())),
                        MenuUiSupport.LABEL_PRIMARY_COLOR));
            }
            balance.set(DataComponents.LORE, new ItemLore(balanceLore));
            container.setItem(BALANCE, balance);

            if (config.shop.enabled && EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_SHOP)) {
                container.setItem(SHOP, MenuUiSupport.button(Items.EMERALD, t.tr("economycraft.hub.shop.name"), ChatFormatting.GREEN,
                        MenuUiSupport.hint(t.tr("economycraft.hub.shop.desc1")),
                        MenuUiSupport.hint(t.tr("economycraft.hub.shop.desc2"))));
            }

            if (config.auction.enabled && EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_AUCTION)) {
                container.setItem(AUCTION, MenuUiSupport.button(Items.CHEST, t.tr("economycraft.hub.auction.name"), ChatFormatting.GOLD,
                        MenuUiSupport.hint(t.tr("economycraft.hub.auction.desc1")),
                        MenuUiSupport.hint(t.tr("economycraft.hub.auction.desc2"))));
            }

            if (config.selling.enabled && EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_SELL)) {
                container.setItem(SELL, MenuUiSupport.button(Items.GOLD_INGOT, t.tr("economycraft.hub.sell.name"), ChatFormatting.YELLOW,
                        MenuUiSupport.hint(t.tr("economycraft.hub.sell.desc1")),
                        MenuUiSupport.hint(t.tr("economycraft.hub.sell.desc2"))));
            }

            if (config.orders.enabled && EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_ORDERS)) {
                container.setItem(ORDERS, MenuUiSupport.button(Items.WRITABLE_BOOK, t.tr("economycraft.hub.orders.name"), ChatFormatting.AQUA,
                        MenuUiSupport.hint(t.tr("economycraft.hub.orders.desc1")),
                        MenuUiSupport.hint(t.tr("economycraft.hub.orders.desc2"))));
            }

            if (EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_DAILY)) {
                boolean claimed = eco.hasClaimedDailyToday(viewer.getUUID());
                container.setItem(DAILY, MenuUiSupport.button(Items.CLOCK, t.tr("economycraft.hub.daily.name"),
                        claimed ? ChatFormatting.GRAY : ChatFormatting.GOLD,
                        MenuUiSupport.labeledValue(t, t.tr("economycraft.common.amount"), EconomyCraft.formatMoney(config.economy.dailyReward),
                                MenuUiSupport.LABEL_PRIMARY_COLOR),
                        claimed
                                ? MenuUiSupport.line(t.tr("economycraft.hub.daily.claimed"), ChatFormatting.RED)
                                : MenuUiSupport.line(t.tr("economycraft.hub.daily.ready"), ChatFormatting.GREEN),
                        MenuUiSupport.hint(claimed ? t.tr("economycraft.hub.daily.come_back") : t.tr("economycraft.hub.daily.click_to_claim"))));
            }

            if (EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_PAY)) {
                container.setItem(PAY, MenuUiSupport.button(Items.PAPER, t.tr("economycraft.hub.pay.name"), ChatFormatting.GREEN,
                        MenuUiSupport.hint(t.tr("economycraft.hub.pay.desc"))));
            }

            if (EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_BALANCE)) {
                container.setItem(LEADERBOARDS, MenuUiSupport.button(Items.GOLDEN_APPLE, t.tr("economycraft.leaderboard.title"), ChatFormatting.GOLD,
                        MenuUiSupport.hint(t.tr("economycraft.hub.leaderboards.desc"))));
            }

            if (config.selling.worthEnabled && EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_WORTH)) {
                container.setItem(WORTH, MenuUiSupport.button(Items.SPYGLASS, t.tr("economycraft.hub.worth.name"), ChatFormatting.AQUA,
                        MenuUiSupport.hint(t.tr("economycraft.hub.worth.desc1")),
                        MenuUiSupport.hint(t.tr("economycraft.hub.worth.desc2"))));
            }

            if (EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_TRANSACTIONS)) {
                container.setItem(TRANSACTIONS, MenuUiSupport.button(Items.MAP, t.tr("economycraft.hub.transactions.name"), ChatFormatting.AQUA,
                        MenuUiSupport.hint(t.tr("economycraft.hub.transactions.desc"))));
            }

            if (EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_DELIVERIES)) {
                container.setItem(DELIVERIES, MenuUiSupport.button(Items.ENDER_CHEST, t.tr("economycraft.hub.deliveries.name"),
                        ChatFormatting.LIGHT_PURPLE,
                        MenuUiSupport.hint(eco.getDeliveries().hasDeliveries(viewer.getUUID())
                                ? t.tr("economycraft.hub.deliveries.waiting")
                                : t.tr("economycraft.hub.deliveries.none"))));
            }

            container.setItem(HELP, MenuUiSupport.button(Items.BOOK, t.tr("economycraft.hub.help.name"), ChatFormatting.YELLOW,
                    MenuUiSupport.hint(t.tr("economycraft.hub.help.line1")),
                    MenuUiSupport.hint(t.tr("economycraft.hub.help.line2")),
                    MenuUiSupport.hint(t.tr("economycraft.hub.help.line3"))));

            container.setItem(CLOSE, MenuUiSupport.closeButton(t));

            if (EconomyPermissions.hasAnyAdmin(viewer)) {
                container.setItem(ADMIN, MenuUiSupport.button(Items.COMMAND_BLOCK, t.tr("economycraft.hub.admin.name"), ChatFormatting.LIGHT_PURPLE,
                        MenuUiSupport.hint(t.tr("economycraft.hub.admin.desc1")),
                        MenuUiSupport.hint(t.tr("economycraft.hub.admin.desc2"))));
            }

            MenuUiSupport.fillBackground(container);
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= SIZE) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            EconomyConfig config = EconomyConfig.get();
            switch (slot) {
                case SHOP -> {
                    if (config.shop.enabled && EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_SHOP)) {
                        EconomySounds.click(viewer);
                        ShopUi.open(viewer, eco);
                    }
                }
                case AUCTION -> {
                    if (config.auction.enabled && EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_AUCTION)) {
                        EconomySounds.click(viewer);
                        AuctionUi.open(viewer, eco.getAuctions());
                    }
                }
                case SELL -> {
                    if (config.selling.enabled && EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_SELL)) {
                        EconomySounds.click(viewer);
                        SellUi.open(viewer, eco);
                    }
                }
                case ORDERS -> {
                    if (config.orders.enabled && EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_ORDERS)) {
                        EconomySounds.click(viewer);
                        OrdersUi.open(viewer, eco);
                    }
                }
                case TRANSACTIONS -> {
                    if (EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_TRANSACTIONS)) {
                        EconomySounds.click(viewer);
                        MenuUiSupport.close(viewer);
                        TransactionsUi.open(viewer);
                    }
                }
                case DELIVERIES -> {
                    if (EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_DELIVERIES)) {
                        EconomySounds.click(viewer);
                        MenuUiSupport.close(viewer);
                        OrdersUi.openClaims(viewer, eco);
                    }
                }
                case LEADERBOARDS -> {
                    if (EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_BALANCE)) {
                        EconomySounds.click(viewer);
                        openLeaderboards(viewer);
                    }
                }
                case PAY -> {
                    if (EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_PAY)) {
                        EconomySounds.click(viewer);
                        MenuUiSupport.close(viewer);
                        startPay(viewer);
                    }
                }
                case WORTH -> {
                    if (config.selling.worthEnabled && EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_WORTH)) {
                        EconomySounds.click(viewer);
                        MenuUiSupport.close(viewer);
                        startWorth(viewer);
                    }
                }
                case DAILY -> {
                    if (EconomyPermissions.checkCommand(viewer, Nodes.COMMAND_DAILY)) {
                        boolean alreadyClaimed = eco.hasClaimedDailyToday(viewer.getUUID());
                        if (eco.claimDaily(viewer.getUUID())) {
                            EconomySounds.dailyReward(viewer);
                            viewer.sendSystemMessage(t.tr("economycraft.daily.claimed", EconomyCraft.formatMoneyChat(config.economy.dailyReward)).withStyle(ChatFormatting.GREEN));
                        } else if (alreadyClaimed) {
                            EconomySounds.failure(viewer);
                            viewer.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.hub.daily.error.already_claimed"),
                                    ChatFormatting.RED));
                        } else {
                            EconomySounds.failure(viewer);
                            viewer.sendSystemMessage(MenuUiSupport.line(
                                    t.tr("economycraft.daily.error.max_balance"), ChatFormatting.RED));
                        }
                        render();
                    }
                }
                case ADMIN -> {
                    if (EconomyPermissions.hasAnyAdmin(viewer)) {
                        EconomySounds.click(viewer);
                        AdminUi.open(viewer, eco);
                    }
                }
                case CLOSE -> {
                    EconomySounds.click(viewer);
                    MenuUiSupport.close(viewer);
                }
                default -> {
                }
            }
            return true;
        }
    }

    private static class LeaderboardsMenu extends CompatMenu {
        private static final int[] CATEGORY_SLOTS = {2, 4, 6, 11, 13, 15};

        private final ServerPlayer viewer;
        private final Translator t;
        private final SimpleContainer container = new SimpleContainer(27);

        LeaderboardsMenu(int id, Inventory inv, ServerPlayer viewer) {
            super(MenuType.GENERIC_9x3, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);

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
            LeaderboardCategory[] categories = LeaderboardCategory.values();
            for (int i = 0; i < categories.length; i++) {
                container.setItem(CATEGORY_SLOTS[i], MenuUiSupport.button(icon(categories[i]), categories[i].title(t),
                        ChatFormatting.GOLD, MenuUiSupport.hint(categories[i].hint(t))));
            }

            container.setItem(22, MenuUiSupport.button(Items.NETHER_STAR, t.tr("economycraft.common.button.main_menu"), ChatFormatting.YELLOW));
            MenuUiSupport.fillBackground(container);
        }

        private static Item icon(LeaderboardCategory category) {
            return switch (category) {
                case BALANCE -> Items.GOLDEN_APPLE;
                case EARNED -> Items.GOLD_INGOT;
                case SPENT -> Items.PAPER;
                case SOLD -> Items.EMERALD;
                case BOUGHT -> Items.CHEST;
                case TRADED -> Items.COMPASS;
            };
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= 27) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            LeaderboardCategory[] categories = LeaderboardCategory.values();
            for (int i = 0; i < CATEGORY_SLOTS.length; i++) {
                if (slot == CATEGORY_SLOTS[i]) {
                    EconomySounds.click(viewer);
                    openTop(viewer, categories[i]);
                    return true;
                }
            }
            if (slot == 22) {
                EconomySounds.click(viewer);
                HubUi.open(viewer);
            }
            return true;
        }
    }

    private static class TopMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final Translator t;
        private final LeaderboardCategory category;
        private final SimpleContainer container = new SimpleContainer(27);

        TopMenu(int id, Inventory inv, ServerPlayer viewer, LeaderboardCategory category) {
            super(MenuType.GENERIC_9x3, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.category = category;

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
            EconomyManager eco = EconomyCraft.getManager(viewer.level().getServer());

            boolean any = false;
            for (int rank = 1; rank <= 10; rank++) {
                EconomyManager.LeaderboardEntry entry = eco.getLeaderboardEntry(category, rank);
                if (entry == null) break;
                any = true;

                ServerPlayer online = viewer.level().getServer().getPlayerList().getPlayer(entry.id());
                ItemStack head = MenuUiSupport.createBalanceItem(t, eco, entry.id(), online, entry.name());
                ChatFormatting nameColor = rank == 1 ? ChatFormatting.GOLD : MenuUiSupport.BALANCE_NAME_COLOR;
                head.set(DataComponents.CUSTOM_NAME, Component.literal("#" + rank + " " + entry.name())
                        .withStyle(s -> s.withItalic(false).withBold(true).withColor(nameColor)));
                head.set(DataComponents.LORE, new ItemLore(List.of(MenuUiSupport.balanceLore(t, category.metricLabel(t), entry.value()))));
                head.setCount(Math.min(64, rank));
                container.setItem(rank <= 5 ? rank + 1 : rank + 5, head);
            }

            if (!any) {
                container.setItem(13, MenuUiSupport.button(Items.BOOK, category.empty(t), ChatFormatting.YELLOW));
            }

            container.setItem(22, MenuUiSupport.button(Items.BARRIER, t.tr("economycraft.common.button.back"), ChatFormatting.DARK_RED,
                    MenuUiSupport.hint(t.tr("economycraft.leaderboard.back_hint"))));
            MenuUiSupport.fillBackground(container);
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= 27) return false;
            if (kind == ClickKind.PICKUP && slot == 22) {
                EconomySounds.click(viewer);
                HubUi.openLeaderboards(viewer);
            }
            return true;
        }
    }
}

package com.reazip.economycraft.admin;

import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.EconomyManager;
import com.reazip.economycraft.auction.AuctionExpiration;
import com.reazip.economycraft.orders.OrderFulfillment;
import com.reazip.economycraft.util.ClickKind;
import com.reazip.economycraft.util.CompatMenu;
import com.reazip.economycraft.util.ConfirmUi;
import com.reazip.economycraft.util.EconomyPermissions;
import com.reazip.economycraft.util.EconomyPermissions.Nodes;
import com.reazip.economycraft.util.EconomySounds;
import com.reazip.economycraft.util.MenuUiSupport;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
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

import java.util.List;

public final class AdminResetUi {
    private AdminResetUi() {}

    private static final int SIZE = 27;
    private static final int RESET_BALANCES = 1;
    private static final int RESET_DAILY_REWARD = 3;
    private static final int RESET_DAILY_SELL = 5;
    private static final int CLEAR_AUCTIONS = 7;
    private static final int CLEAR_ORDERS = 10;
    private static final int REMOVE_ALL_ITEMS = 12;
    private static final int RESET_PRICES = 14;
    private static final int RESET_EVERYTHING = 16;
    private static final int BACK = 22;

    public static void open(ServerPlayer player, EconomyManager eco) {
        Translator t = Translations.of(player);
        if (!MenuUiSupport.checkOrDeny(player, EconomyPermissions.checkAdmin(player, Nodes.ADMIN_RESET))) return;
        MenuUiSupport.openMenu(player, t.tr("economycraft.admin.reset.name"), (id, inv) -> new ResetMenu(id, inv, player, eco));
    }

    private static class ResetMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager eco;
        private final SimpleContainer container = new SimpleContainer(SIZE);

        ResetMenu(int id, Inventory inv, ServerPlayer viewer, EconomyManager eco) {
            super(MenuType.GENERIC_9x3, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.eco = eco;

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, SIZE)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + 3 * 18 + 14)) {
                this.addSlot(slot);
            }
            render();
        }

        private void render() {
            container.clearContent();

            container.setItem(RESET_BALANCES, MenuUiSupport.button(Items.GOLD_INGOT, t.tr("economycraft.admin.reset.balances.name"), ChatFormatting.RED,
                    MenuUiSupport.hint(t.tr("economycraft.admin.reset.balances.desc1")),
                    MenuUiSupport.hint(t.tr("economycraft.admin.reset.balances.desc2"))));

            container.setItem(RESET_DAILY_REWARD, MenuUiSupport.button(Items.CLOCK, t.tr("economycraft.admin.reset.daily.name"), ChatFormatting.RED,
                    MenuUiSupport.hint(t.tr("economycraft.admin.reset.daily.desc1")),
                    MenuUiSupport.hint(t.tr("economycraft.admin.reset.daily.desc2"))));

            container.setItem(RESET_DAILY_SELL, MenuUiSupport.button(Items.HOPPER, t.tr("economycraft.admin.reset.sell_limits.name"), ChatFormatting.RED,
                    MenuUiSupport.hint(t.tr("economycraft.admin.reset.sell_limits.desc1")),
                    MenuUiSupport.hint(t.tr("economycraft.admin.reset.sell_limits.desc2"))));

            container.setItem(CLEAR_AUCTIONS, MenuUiSupport.button(Items.CHEST, t.tr("economycraft.admin.reset.auctions.name"), ChatFormatting.RED,
                    MenuUiSupport.hint(t.tr("economycraft.admin.reset.auctions.desc1")),
                    MenuUiSupport.hint(t.tr("economycraft.admin.reset.auctions.desc2"))));

            container.setItem(CLEAR_ORDERS, MenuUiSupport.button(Items.WRITABLE_BOOK, t.tr("economycraft.admin.reset.orders.name"), ChatFormatting.RED,
                    MenuUiSupport.hint(t.tr("economycraft.admin.reset.orders.desc1")),
                    MenuUiSupport.hint(t.tr("economycraft.admin.reset.orders.desc2"))));

            container.setItem(REMOVE_ALL_ITEMS, MenuUiSupport.button(Items.BARRIER, t.tr("economycraft.admin.reset.items.name"), ChatFormatting.RED,
                    MenuUiSupport.hint(t.tr("economycraft.admin.reset.items.desc"))));

            container.setItem(RESET_PRICES, MenuUiSupport.button(Items.EMERALD, t.tr("economycraft.admin.reset.prices.name"), ChatFormatting.RED,
                    MenuUiSupport.hint(t.tr("economycraft.admin.reset.prices.desc1")),
                    MenuUiSupport.hint(t.tr("economycraft.admin.reset.prices.desc2"))));

            container.setItem(RESET_EVERYTHING, MenuUiSupport.button(Items.TNT, t.tr("economycraft.admin.reset.everything.name"), ChatFormatting.DARK_RED,
                    MenuUiSupport.line(t.tr("economycraft.admin.reset.everything.desc1"), ChatFormatting.RED),
                    MenuUiSupport.line(t.tr("economycraft.admin.reset.everything.desc2"), ChatFormatting.RED),
                    MenuUiSupport.hint(t.tr("economycraft.admin.reset.everything.desc3"))));

            container.setItem(BACK, MenuUiSupport.button(Items.NETHER_STAR, t.tr("economycraft.common.button.back"), ChatFormatting.YELLOW));
            MenuUiSupport.fillBackground(container);
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= SIZE) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;
            if (!EconomyPermissions.checkAdmin(viewer, Nodes.ADMIN_RESET)) return true;

            switch (slot) {
                case RESET_BALANCES -> {
                    EconomySounds.click(viewer);
                    confirmResetBalances(viewer, eco);
                }
                case RESET_DAILY_REWARD -> {
                    EconomySounds.click(viewer);
                    confirmResetDailyReward(viewer, eco);
                }
                case RESET_DAILY_SELL -> {
                    EconomySounds.click(viewer);
                    confirmResetDailySell(viewer, eco);
                }
                case CLEAR_AUCTIONS -> {
                    EconomySounds.click(viewer);
                    confirmClearAuctions(viewer, eco);
                }
                case CLEAR_ORDERS -> {
                    EconomySounds.click(viewer);
                    confirmClearOrders(viewer, eco);
                }
                case REMOVE_ALL_ITEMS -> {
                    EconomySounds.click(viewer);
                    confirmRemoveAllItems(viewer, eco);
                }
                case RESET_PRICES -> {
                    EconomySounds.click(viewer);
                    confirmResetPrices(viewer, eco);
                }
                case RESET_EVERYTHING -> {
                    EconomySounds.click(viewer);
                    confirmResetEverything(viewer, eco);
                }
                case BACK -> {
                    EconomySounds.click(viewer);
                    AdminUi.open(viewer, eco);
                }
                default -> {
                }
            }
            return true;
        }
    }

    private static void confirmResetBalances(ServerPlayer viewer, EconomyManager eco) {
        Translator t = Translations.of(viewer);
        long starting = EconomyConfig.get().economy.startingBalance;
        ConfirmUi.open(viewer, t.tr("economycraft.admin.reset.balances.title"), warningIcon(Items.GOLD_INGOT, t.tr("economycraft.admin.reset.balances.name")),
                t.tr("economycraft.admin.reset.balances.confirm"),
                List.of(MenuUiSupport.line(t.tr("economycraft.admin.reset.balances.warning", EconomyCraft.formatMoney(starting)), ChatFormatting.RED),
                        MenuUiSupport.hint(t.tr("economycraft.common.cannot_be_undone"))),
                p -> {
                    int changed = eco.resetAllBalances();
                    announce(p, AdminResetTexts.balancesReset(Translations.of(p), changed, starting));
                    open(p, eco);
                },
                p -> open(p, eco));
    }

    private static void confirmResetDailyReward(ServerPlayer viewer, EconomyManager eco) {
        Translator t = Translations.of(viewer);
        ConfirmUi.open(viewer, t.tr("economycraft.admin.reset.daily.title"), warningIcon(Items.CLOCK, t.tr("economycraft.admin.reset.daily.name")),
                t.tr("economycraft.admin.reset.daily.confirm"),
                List.of(MenuUiSupport.line(t.tr("economycraft.admin.reset.daily.warning"), ChatFormatting.RED),
                        MenuUiSupport.hint(t.tr("economycraft.admin.reset.balances_not_affected"))),
                p -> {
                    eco.resetDailyRewards();
                    announce(p, t.tr("economycraft.admin.reset.daily.done"));
                    open(p, eco);
                },
                p -> open(p, eco));
    }

    private static void confirmResetDailySell(ServerPlayer viewer, EconomyManager eco) {
        Translator t = Translations.of(viewer);
        ConfirmUi.open(viewer, t.tr("economycraft.admin.reset.sell_limits.title"), warningIcon(Items.HOPPER, t.tr("economycraft.admin.reset.sell_limits.name")),
                t.tr("economycraft.admin.reset.sell_limits.confirm"),
                List.of(MenuUiSupport.line(t.tr("economycraft.admin.reset.sell_limits.warning"), ChatFormatting.RED),
                        MenuUiSupport.hint(t.tr("economycraft.admin.reset.balances_not_affected"))),
                p -> {
                    eco.resetDailySellLimits();
                    announce(p, t.tr("economycraft.admin.reset.sell_limits.done"));
                    open(p, eco);
                },
                p -> open(p, eco));
    }

    private static void confirmClearAuctions(ServerPlayer viewer, EconomyManager eco) {
        Translator t = Translations.of(viewer);
        ConfirmUi.open(viewer, t.tr("economycraft.admin.reset.auctions.title"), warningIcon(Items.CHEST, t.tr("economycraft.admin.reset.auctions.name")),
                t.tr("economycraft.admin.reset.auctions.confirm"),
                List.of(MenuUiSupport.line(t.tr("economycraft.admin.reset.auctions.warning"), ChatFormatting.RED),
                        MenuUiSupport.hint(t.tr("economycraft.admin.reset.auctions.hint"))),
                p -> {
                    int cleared = AuctionExpiration.clearAll(eco);
                    announce(p, AdminResetTexts.auctionsCleared(Translations.of(p), cleared));
                    open(p, eco);
                },
                p -> open(p, eco));
    }

    private static void confirmClearOrders(ServerPlayer viewer, EconomyManager eco) {
        Translator t = Translations.of(viewer);
        ConfirmUi.open(viewer, t.tr("economycraft.admin.reset.orders.title"), warningIcon(Items.WRITABLE_BOOK, t.tr("economycraft.admin.reset.orders.name")),
                t.tr("economycraft.admin.reset.orders.confirm"),
                List.of(MenuUiSupport.line(t.tr("economycraft.admin.reset.orders.warning"), ChatFormatting.RED),
                        MenuUiSupport.hint(t.tr("economycraft.admin.reset.orders.hint"))),
                p -> {
                    int cleared = OrderFulfillment.clearAll(eco);
                    announce(p, AdminResetTexts.ordersCleared(Translations.of(p), cleared));
                    open(p, eco);
                },
                p -> open(p, eco));
    }

    private static void confirmRemoveAllItems(ServerPlayer viewer, EconomyManager eco) {
        Translator t = Translations.of(viewer);
        ConfirmUi.open(viewer, t.tr("economycraft.admin.reset.items.title"), warningIcon(Items.BARRIER, t.tr("economycraft.admin.reset.items.name")),
                t.tr("economycraft.admin.reset.items.confirm"),
                List.of(MenuUiSupport.line(t.tr("economycraft.admin.reset.items.desc"), ChatFormatting.RED),
                        MenuUiSupport.hint(t.tr("economycraft.admin.reset.items.hint"))),
                p -> {
                    int removed = eco.getPrices().removeAll();
                    if (removed < 0) {
                        EconomySounds.failure(p);
                        p.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.admin.error.prices_write"),
                                ChatFormatting.RED));
                    } else {
                        announce(p, AdminResetTexts.itemsRemoved(Translations.of(p), removed));
                    }
                    open(p, eco);
                },
                p -> open(p, eco));
    }

    private static void confirmResetPrices(ServerPlayer viewer, EconomyManager eco) {
        Translator t = Translations.of(viewer);
        ConfirmUi.open(viewer, t.tr("economycraft.admin.reset.prices.title"), warningIcon(Items.EMERALD, t.tr("economycraft.admin.reset.prices.name")),
                t.tr("economycraft.admin.reset.prices.confirm"),
                List.of(MenuUiSupport.line(t.tr("economycraft.admin.reset.prices.warning1"), ChatFormatting.RED),
                        MenuUiSupport.line(t.tr("economycraft.admin.reset.prices.warning2"), ChatFormatting.RED),
                        MenuUiSupport.line(t.tr("economycraft.admin.reset.prices.warning3"), ChatFormatting.RED),
                        MenuUiSupport.hint(t.tr("economycraft.admin.reset.prices.hint"))),
                p -> {
                    if (eco.getPrices().resetToDefaults()) {
                        announce(p, t.tr("economycraft.admin.reset.prices.done"));
                    } else {
                        EconomySounds.failure(p);
                        p.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.admin.reset.prices.error"),
                                ChatFormatting.RED));
                    }
                    open(p, eco);
                },
                p -> open(p, eco));
    }

    private static void confirmResetEverything(ServerPlayer viewer, EconomyManager eco) {
        Translator t = Translations.of(viewer);
        ConfirmUi.open(viewer, t.tr("economycraft.admin.reset.everything.title"), warningIcon(Items.TNT, t.tr("economycraft.admin.reset.everything.name")),
                t.tr("economycraft.admin.reset.everything.confirm"),
                List.of(MenuUiSupport.line(t.tr("economycraft.admin.reset.everything.warning1"), ChatFormatting.RED),
                        MenuUiSupport.line(t.tr("economycraft.admin.reset.everything.warning2"), ChatFormatting.RED),
                        MenuUiSupport.line(t.tr("economycraft.admin.reset.everything.warning3"), ChatFormatting.RED),
                        MenuUiSupport.line(t.tr("economycraft.admin.reset.everything.warning4"), ChatFormatting.RED),
                        MenuUiSupport.hint(t.tr("economycraft.common.cannot_be_undone"))),
                p -> {
                    int auctionsCleared = AuctionExpiration.clearAll(eco);
                    int ordersCleared = OrderFulfillment.clearAll(eco, false);
                    int changed = eco.resetAllBalances();
                    eco.resetDailyRewards();
                    eco.resetDailySellLimits();
                    eco.resetStats();
                    eco.resetTransactionLog();
                    announce(p, AdminResetTexts.everythingReset(Translations.of(p), changed, auctionsCleared, ordersCleared));
                    open(p, eco);
                },
                p -> open(p, eco));
    }

    private static ItemStack warningIcon(Item item, Component name) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, name.copy()
                .withStyle(s -> s.withItalic(false).withBold(true).withColor(ChatFormatting.RED)));
        return stack;
    }

    private static void announce(ServerPlayer admin, Component message) {
        EconomySounds.click(admin);
        admin.sendSystemMessage(message.copy().withStyle(ChatFormatting.GREEN));
    }
}

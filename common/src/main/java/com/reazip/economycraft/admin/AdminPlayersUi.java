package com.reazip.economycraft.admin;

import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.EconomyManager;
import com.reazip.economycraft.EconomySources;
import com.reazip.economycraft.TransactionsUi;
import com.reazip.economycraft.util.ClickKind;
import com.reazip.economycraft.util.CompatMenu;
import com.reazip.economycraft.util.ConfirmUi;
import com.reazip.economycraft.util.EconomyPermissions;
import com.reazip.economycraft.util.EconomyPermissions.Nodes;
import com.reazip.economycraft.util.EconomySounds;
import com.reazip.economycraft.util.ItemsCompat;
import com.reazip.economycraft.util.MenuUiSupport;
import com.reazip.economycraft.util.NumberInputUi;
import com.reazip.economycraft.util.PlayerPickerUi;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;

public final class AdminPlayersUi {
    private AdminPlayersUi() {}

    private static final int TARGET = 4;
    private static final int MAX_ORDERS = 9;
    private static final int GIVE = 10;
    private static final int TAKE = 12;
    private static final int TRANSACTIONS = 13;
    private static final int SET = 14;
    private static final int WIPE = 16;
    private static final int MAX_AUCTIONS = 17;
    private static final int BACK = 18;

    public static void open(ServerPlayer player, EconomyManager eco) {
        Translator t = Translations.of(player);
        if (!MenuUiSupport.checkOrDeny(player, EconomyPermissions.checkAdmin(player, Nodes.ADMIN_PLAYERS))) return;
        PlayerPickerUi.open(player, t.tr("economycraft.admin.players.pick_title"), true,
                (picker, target) -> openTarget(picker, eco, target),
                p -> AdminUi.open(p, eco));
    }

    private static void openTarget(ServerPlayer player, EconomyManager eco, PlayerPickerUi.Target target) {
        MenuUiSupport.openMenu(player, Component.literal(target.name()), (id, inv) -> new TargetMenu(id, inv, player, eco, target));
    }

    private static PlayerPickerUi.Target refresh(EconomyManager eco, PlayerPickerUi.Target target) {
        return new PlayerPickerUi.Target(target.id(), target.name(), eco.getBalance(target.id(), true));
    }

    private static Component limitLabel(Translator t, Integer override, int serverDefault) {
        if (override == null) {
            return t.tr("economycraft.admin.players.limit.server_default", describeLimit(t, serverDefault));
        }
        return t.tr("economycraft.admin.players.limit.override", describeLimit(t, override));
    }

    private static String describeLimit(Translator t, long limit) {
        return limit <= 0 ? t.string("economycraft.common.unlimited") : String.valueOf(limit);
    }

    private static class TargetMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager eco;
        private final PlayerPickerUi.Target target;
        private final SimpleContainer container = new SimpleContainer(27);

        TargetMenu(int id, Inventory inv, ServerPlayer viewer, EconomyManager eco, PlayerPickerUi.Target target) {
            super(MenuType.GENERIC_9x3, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.eco = eco;
            this.target = refresh(eco, target);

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
            long balance = eco.getBalance(target.id(), true);

            ServerPlayer online = viewer.level().getServer().getPlayerList().getPlayer(target.id());
            ItemStack head = MenuUiSupport.createBalanceItem(t, eco, target.id(), online, target.name());
            head.set(DataComponents.LORE, new ItemLore(List.of(
                    MenuUiSupport.balanceLore(t, balance),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.status"), online != null ? t.tr("economycraft.common.online") : t.tr("economycraft.common.offline"),
                            MenuUiSupport.LABEL_PRIMARY_COLOR))));
            container.setItem(TARGET, head);

            Integer orderOverride = eco.getOrders().getLimitOverride(target.id());
            container.setItem(MAX_ORDERS, MenuUiSupport.button(Items.WRITABLE_BOOK, t.tr("economycraft.admin.players.max_orders.name"), ChatFormatting.AQUA,
                    MenuUiSupport.hint(t.tr("economycraft.admin.players.max_orders.desc")),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"),
                            limitLabel(t, orderOverride, EconomyConfig.get().orders.maxActivePerPlayer),
                            MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), t.tr("economycraft.admin.players.limit.set"), MenuUiSupport.LABEL_SECONDARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.right_click"), t.tr("economycraft.admin.players.limit.use_default"), MenuUiSupport.LABEL_SECONDARY_COLOR)));

            container.setItem(GIVE, MenuUiSupport.button(Items.EMERALD, t.tr("economycraft.admin.players.give.name"), ChatFormatting.GREEN,
                    MenuUiSupport.hint(t.tr("economycraft.admin.players.give.desc"))));
            container.setItem(TAKE, MenuUiSupport.button(Items.REDSTONE, t.tr("economycraft.admin.players.take.name"), ChatFormatting.RED,
                    MenuUiSupport.hint(t.tr("economycraft.admin.players.take.desc"))));
            container.setItem(TRANSACTIONS, MenuUiSupport.button(Items.MAP, t.tr("economycraft.admin.players.transactions.name"), ChatFormatting.AQUA,
                    MenuUiSupport.hint(t.tr("economycraft.admin.players.transactions.desc"))));
            container.setItem(SET, MenuUiSupport.button(Items.GOLD_INGOT, t.tr("economycraft.admin.players.set.name"), ChatFormatting.GOLD,
                    MenuUiSupport.hint(t.tr("economycraft.admin.players.set.desc"))));
            container.setItem(WIPE, MenuUiSupport.button(ItemsCompat.redStainedGlassPane(), t.tr("economycraft.admin.players.remove.name"),
                    ChatFormatting.DARK_RED,
                    MenuUiSupport.hint(t.tr("economycraft.admin.players.remove.desc1")),
                    MenuUiSupport.hint(t.tr("economycraft.admin.players.remove.desc2"))));

            Integer auctionOverride = eco.getAuctions().getLimitOverride(target.id());
            container.setItem(MAX_AUCTIONS, MenuUiSupport.button(Items.CHEST, t.tr("economycraft.admin.players.max_auctions.name"), ChatFormatting.AQUA,
                    MenuUiSupport.hint(t.tr("economycraft.admin.players.max_auctions.desc")),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"),
                            limitLabel(t, auctionOverride, EconomyConfig.get().auction.maxActivePerPlayer),
                            MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), t.tr("economycraft.admin.players.limit.set"), MenuUiSupport.LABEL_SECONDARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.right_click"), t.tr("economycraft.admin.players.limit.use_default"), MenuUiSupport.LABEL_SECONDARY_COLOR)));

            container.setItem(BACK, MenuUiSupport.button(Items.BARRIER, t.tr("economycraft.common.button.back"),
                    ChatFormatting.DARK_RED, MenuUiSupport.hint(t.tr("economycraft.admin.players.back_hint"))));
            MenuUiSupport.fillBackground(container);
        }

        private ItemStack subject() {
            return MenuUiSupport.createBalanceItem(t, eco, target.id(), null, target.name());
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= 27) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            long balance = eco.getBalance(target.id(), true);
            if (slot == GIVE || slot == TAKE || slot == SET || slot == WIPE || slot == BACK
                    || slot == MAX_ORDERS || slot == MAX_AUCTIONS || slot == TRANSACTIONS) {
                EconomySounds.click(viewer);
            }
            switch (slot) {
                case MAX_ORDERS -> {
                    if (kind == ClickKind.PICKUP && dragType == 1) {
                        eco.getOrders().setLimitOverride(target.id(), null);
                        announce(viewer, t.tr("economycraft.admin.players.max_orders.reset", target.name()));
                        openTarget(viewer, eco, target);
                    } else {
                        Integer override = eco.getOrders().getLimitOverride(target.id());
                        long initial = override != null ? override : EconomyConfig.get().orders.maxActivePerPlayer;
                        NumberInputUi.open(viewer, t.tr("economycraft.admin.players.max_orders.title", target.name()), subject(), t.tr("economycraft.admin.players.max_orders.label"),
                                initial, 0, Integer.MAX_VALUE, new int[]{100, 10, 5, 1}, value -> describeLimit(t, value),
                                t.tr("economycraft.common.button.confirm"), null,
                                (p, value) -> {
                                    eco.getOrders().setLimitOverride(target.id(), value.intValue());
                                    announce(p, t.tr("economycraft.admin.players.max_orders.set", target.name(), describeLimit(t, value)));
                                    openTarget(p, eco, target);
                                },
                                p -> openTarget(p, eco, target));
                    }
                }
                case MAX_AUCTIONS -> {
                    if (kind == ClickKind.PICKUP && dragType == 1) {
                        eco.getAuctions().setLimitOverride(target.id(), null);
                        announce(viewer, t.tr("economycraft.admin.players.max_auctions.reset", target.name()));
                        openTarget(viewer, eco, target);
                    } else {
                        Integer override = eco.getAuctions().getLimitOverride(target.id());
                        long initial = override != null ? override : EconomyConfig.get().auction.maxActivePerPlayer;
                        NumberInputUi.open(viewer, t.tr("economycraft.admin.players.max_auctions.title", target.name()), subject(), t.tr("economycraft.admin.players.max_auctions.label"),
                                initial, 0, Integer.MAX_VALUE, new int[]{100, 10, 5, 1}, value -> describeLimit(t, value),
                                t.tr("economycraft.common.button.confirm"), null,
                                (p, value) -> {
                                    eco.getAuctions().setLimitOverride(target.id(), value.intValue());
                                    announce(p, t.tr("economycraft.admin.players.max_auctions.set", target.name(), describeLimit(t, value)));
                                    openTarget(p, eco, target);
                                },
                                p -> openTarget(p, eco, target));
                    }
                }
                case GIVE -> NumberInputUi.openMoney(viewer, t.tr("economycraft.admin.players.give.title", target.name()), subject(), t.tr("economycraft.common.amount"),
                        100, 1, EconomyManager.maxBalance(),
                        (p, amount) -> {
                            if (eco.addMoney(target.id(), amount, EconomySources.ADMIN_ADD).successful()) {
                                announce(p, t.tr("economycraft.admin.players.give.done", EconomyCraft.formatMoneyChat(amount), target.name()));
                            } else {
                                EconomySounds.failure(p);
                                p.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.admin.players.give.error", target.name()),
                                        ChatFormatting.RED));
                            }
                            openTarget(p, eco, target);
                        },
                        p -> openTarget(p, eco, target));
                case TAKE -> NumberInputUi.openMoney(viewer, t.tr("economycraft.admin.players.take.title", target.name()), subject(), t.tr("economycraft.common.amount"),
                        Math.min(100, Math.max(1, balance)), 1, Math.max(1, balance),
                        (p, amount) -> {
                            if (eco.removeMoney(target.id(), amount, EconomySources.ADMIN_REMOVE).successful()) {
                                announce(p, t.tr("economycraft.admin.players.take.done", EconomyCraft.formatMoneyChat(amount), target.name()));
                            } else {
                                EconomySounds.failure(p);
                                p.sendSystemMessage(MenuUiSupport.line(t.tr("economycraft.admin.players.take.error", target.name()),
                                        ChatFormatting.RED));
                            }
                            openTarget(p, eco, target);
                        },
                        p -> openTarget(p, eco, target));
                case SET -> NumberInputUi.openMoney(viewer, t.tr("economycraft.admin.players.set.title", target.name()), subject(), t.tr("economycraft.common.balance"),
                        balance, 0, EconomyManager.maxBalance(),
                        (p, amount) -> {
                            eco.setMoney(target.id(), amount, EconomySources.ADMIN_SET);
                            announce(p, t.tr("economycraft.admin.players.set.done", target.name(), EconomyCraft.formatMoneyChat(amount)));
                            openTarget(p, eco, target);
                        },
                        p -> openTarget(p, eco, target));
                case TRANSACTIONS -> {
                    MenuUiSupport.close(viewer);
                    TransactionsUi.openAdmin(viewer, target, p -> openTarget(p, eco, target));
                }
                case WIPE -> ConfirmUi.open(viewer, t.tr("economycraft.admin.players.remove.title", target.name()), subject(), t.tr("economycraft.admin.players.remove.confirm"),
                        List.of(MenuUiSupport.balanceLore(t, balance),
                                MenuUiSupport.line(t.tr("economycraft.admin.players.remove.warning"), ChatFormatting.RED),
                                MenuUiSupport.hint(t.tr("economycraft.admin.players.remove.hint"))),
                        p -> {
                            eco.removePlayer(target.id());
                            announce(p, t.tr("economycraft.admin.players.remove.done", target.name()));
                            AdminPlayersUi.open(p, eco);
                        },
                        p -> openTarget(p, eco, target));
                case BACK -> AdminPlayersUi.open(viewer, eco);
                default -> {
                }
            }
            return true;
        }

        private void announce(ServerPlayer admin, Component message) {
            EconomySounds.click(admin);
            admin.sendSystemMessage(message.copy().withStyle(ChatFormatting.GREEN));
        }
    }
}

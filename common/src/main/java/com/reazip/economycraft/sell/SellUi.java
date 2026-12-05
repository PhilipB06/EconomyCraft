package com.reazip.economycraft.sell;

import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.EconomyManager;
import com.reazip.economycraft.EconomySources;
import com.reazip.economycraft.HubUi;
import com.reazip.economycraft.PriceRegistry;
import com.reazip.economycraft.SellService;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.autosell.AutosellManager;
import com.reazip.economycraft.autosell.AutosellUi;
import com.reazip.economycraft.shop.ShopDisplay;
import com.reazip.economycraft.util.ChatCompat;
import com.reazip.economycraft.util.ClickKind;
import com.reazip.economycraft.util.CompatMenu;
import com.reazip.economycraft.util.EconomyPermissions;
import com.reazip.economycraft.util.EconomyPermissions.Nodes;
import com.reazip.economycraft.util.EconomySounds;
import com.reazip.economycraft.util.MenuUiSupport;
import com.reazip.economycraft.util.TransactionItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;

public final class SellUi {
    private SellUi() {}

    private static final int DEPOSIT_ROWS = 5;
    private static final int DEPOSIT_SLOTS = DEPOSIT_ROWS * 9;
    private static final int NAV_BALANCE = 0;
    private static final int NAV_SHULKER = 2;
    private static final int NAV_FILL = 3;
    private static final int NAV_HELP = 4;
    private static final int NAV_AUTOSELL = 5;
    private static final int NAV_MENU = 7;
    private static final int NAV_CONFIRM = 8;
    private static final int NAV_ROW_SLOTS = 9;
    private static final int NAV_ROW_END = DEPOSIT_SLOTS + NAV_ROW_SLOTS;

    private enum ShulkerSellMode { DISALLOW, CONTENTS_ONLY, EVERYTHING }

    private static final int SHULKER_SLOTS = 27;

    public static void open(ServerPlayer player, EconomyManager manager) {
        if (!MenuUiSupport.checkOrDeny(player, EconomyPermissions.checkCommand(player, Nodes.COMMAND_SELL))) return;
        MenuUiSupport.openMenu(player, SellTexts.title(Translations.of(player)), (id, inv) -> new SellMenu(id, inv, player, manager));
    }

    private static class SellMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager manager;
        private final PriceRegistry prices;
        private final SellSettings settings;
        private final SimpleContainer depositContainer = new SimpleContainer(DEPOSIT_SLOTS);
        private final SimpleContainer navContainer = new SimpleContainer(9);
        private ShulkerSellMode shulkerMode = ShulkerSellMode.DISALLOW;
        private boolean navigating;

        SellMenu(int id, Inventory inv, ServerPlayer viewer, EconomyManager manager) {
            super(MenuType.GENERIC_9x6, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.manager = manager;
            this.prices = manager.getPrices();
            this.settings = manager.getSellSettings();

            for (Slot slot : MenuUiSupport.openGridSlots(depositContainer, DEPOSIT_SLOTS, this::isDepositAcceptable)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.lockedRowSlots(navContainer, 18 + DEPOSIT_ROWS * 18)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + 6 * 18 + 14)) {
                this.addSlot(slot);
            }

            renderNavRow();
        }

        private record SellPreview(int count, long total) {}

        private static final class PreviewAccumulator {
            int count;
            long total;
        }

        private void addPreview(PreviewAccumulator acc, ItemStack stack, Long unitSell) {
            if (unitSell == null) return;
            Long value = ShopDisplay.safeMultiply(unitSell, stack.getCount());
            if (value == null) return;
            Long sum = ShopDisplay.safeAdd(acc.total, value);
            if (sum == null) return;
            acc.total = sum;
            acc.count += stack.getCount();
        }

        private void previewStack(ItemStack stack, PreviewAccumulator acc) {
            addPreview(acc, stack, SellService.sellableUnitSell(prices, stack));
        }

        private NonNullList<ItemStack> readShulkerContents(ItemStack box) {
            ItemContainerContents contents = box.get(DataComponents.CONTAINER);
            if (contents == null) return null;

            NonNullList<ItemStack> inner = NonNullList.withSize(SHULKER_SLOTS, ItemStack.EMPTY);
            contents.copyInto(inner);
            return inner;
        }

        private boolean isShulkerCandidate(ItemStack stack) {
            return stack.getCount() == 1 && SellService.isShulkerBox(stack) && MenuUiSupport.hasContainerContents(stack);
        }

        private boolean hasSellableShulkerContent(ItemStack box) {
            NonNullList<ItemStack> inner = readShulkerContents(box);
            if (inner == null) return false;
            for (ItemStack innerStack : inner) {
                if (!innerStack.isEmpty() && SellService.sellableUnitSell(prices, innerStack) != null) return true;
            }
            return false;
        }

        private boolean previewShulkerContents(ItemStack box, PreviewAccumulator acc) {
            NonNullList<ItemStack> inner = readShulkerContents(box);
            if (inner == null) return true;

            boolean allSellable = true;
            long before = acc.total;
            for (ItemStack innerStack : inner) {
                if (innerStack.isEmpty()) continue;
                Long unitSell = SellService.sellableUnitSell(prices, innerStack);
                if (unitSell == null) {
                    allSellable = false;
                    continue;
                }
                addPreview(acc, innerStack, unitSell);
            }

            long contentsValue = acc.total - before;
            if (allSellable && EconomyConfig.get().selling.dailyLimit > 0
                    && contentsValue > manager.getDailySellRemaining(viewer.getUUID())) {
                allSellable = false;
            }
            if (allSellable && contentsValue > EconomyManager.maxBalance() - manager.getBalance(viewer.getUUID(), true)) {
                allSellable = false;
            }
            return allSellable;
        }

        private SellPreview previewTotals() {
            PreviewAccumulator acc = new PreviewAccumulator();
            for (int i = 0; i < DEPOSIT_SLOTS; i++) {
                ItemStack stack = depositContainer.getItem(i);
                if (stack.isEmpty()) continue;

                if (shulkerMode != ShulkerSellMode.DISALLOW && isShulkerCandidate(stack)) {
                    boolean allContentsSellable = previewShulkerContents(stack, acc);
                    if (shulkerMode == ShulkerSellMode.CONTENTS_ONLY) continue;
                    if (allContentsSellable) {
                        addPreview(acc, stack, SellService.sellableUnitSellIgnoringContents(prices, stack));
                    }
                    continue;
                }

                previewStack(stack, acc);
            }
            return new SellPreview(acc.count, acc.total);
        }

        private void renderNavRow() {
            navContainer.clearContent();
            navContainer.setItem(NAV_BALANCE, MenuUiSupport.createSellingBalanceItem(viewer));

            boolean sellOnClose = sellsOnClose();
            navContainer.setItem(NAV_HELP, MenuUiSupport.button(Items.BOOK, t.tr("economycraft.sell.help.name"), ChatFormatting.YELLOW,
                    MenuUiSupport.hint(t.tr("economycraft.sell.help.line1")),
                    MenuUiSupport.hint(t.tr(sellOnClose ? "economycraft.sell.help.closing_sells" : "economycraft.sell.help.line2")),
                    MenuUiSupport.hint(t.tr(sellOnClose ? "economycraft.sell.help.unsold_back" : "economycraft.sell.help.line3"))));

            navContainer.setItem(NAV_FILL, MenuUiSupport.button(Items.HOPPER, t.tr("economycraft.sell.fill.name"),
                    ChatFormatting.AQUA, MenuUiSupport.hint(t.tr("economycraft.sell.fill.desc"))));

            navContainer.setItem(NAV_SHULKER, MenuUiSupport.button(Items.SHULKER_BOX, t.tr("economycraft.sell.shulker.name"),
                    ChatFormatting.LIGHT_PURPLE,
                    MenuUiSupport.italicHint(t.tr("economycraft.common.hint.click_to_cycle")),
                    MenuUiSupport.toggleOption(t.tr("economycraft.sell.shulker.disallow"), shulkerMode == ShulkerSellMode.DISALLOW),
                    MenuUiSupport.toggleOption(t.tr("economycraft.sell.shulker.contents_only"), shulkerMode == ShulkerSellMode.CONTENTS_ONLY),
                    MenuUiSupport.toggleOption(t.tr("economycraft.sell.shulker.everything"), shulkerMode == ShulkerSellMode.EVERYTHING)));

            if (AutosellManager.isAvailable()) {
                navContainer.setItem(NAV_AUTOSELL, AutosellUi.sellPageButton(t, manager, viewer));
            }

            navContainer.setItem(sellOnCloseSlot(), MenuUiSupport.button(Items.LEVER, t.tr("economycraft.sell.on_close.name"),
                    sellOnClose ? ChatFormatting.GREEN : ChatFormatting.RED,
                    MenuUiSupport.hint(t.tr("economycraft.sell.on_close.desc")),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"),
                            t.tr(sellOnClose ? "economycraft.common.on" : "economycraft.common.off"), MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"),
                            t.tr(sellOnClose ? "economycraft.common.turn_off" : "economycraft.common.turn_on"), MenuUiSupport.LABEL_SECONDARY_COLOR)));

            navContainer.setItem(NAV_MENU, MenuUiSupport.mainMenuButton(t));

            SellPreview preview = previewTotals();
            navContainer.setItem(NAV_CONFIRM, MenuUiSupport.confirmButton(t.tr("economycraft.common.button.confirm"),
                    MenuUiSupport.hint(t.tr("economycraft.sell.confirm.desc")),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.sell.confirm.items"), String.valueOf(preview.count()), MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.sell.confirm.total"), EconomyCraft.formatMoney(preview.total()), MenuUiSupport.LABEL_PRIMARY_COLOR)));

            MenuUiSupport.fillFooter(navContainer);
        }

        private boolean sellsOnClose() {
            return settings.sellsOnClose(viewer.getUUID());
        }

        private static int sellOnCloseSlot() {
            return AutosellManager.isAvailable() ? NAV_AUTOSELL + 1 : NAV_AUTOSELL;
        }

        private void toggleSellOnClose() {
            settings.setSellOnClose(viewer.getUUID(), !sellsOnClose());
            renderNavRow();
        }

        private boolean isDepositAcceptable(ItemStack stack) {
            if (isShulkerCandidate(stack)) {
                return shulkerMode != ShulkerSellMode.DISALLOW && hasSellableShulkerContent(stack);
            }
            return SellService.sellableUnitSell(prices, stack) != null;
        }

        private void cycleShulkerMode() {
            shulkerMode = switch (shulkerMode) {
                case DISALLOW -> ShulkerSellMode.CONTENTS_ONLY;
                case CONTENTS_ONLY -> ShulkerSellMode.EVERYTHING;
                case EVERYTHING -> ShulkerSellMode.DISALLOW;
            };
            renderNavRow();
        }

        private void fillFromInventory(Player player) {
            Inventory inv = player.getInventory();
            int moved = 0;
            for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
                ItemStack stack = inv.getItem(i);
                if (stack.isEmpty()) continue;
                if (!isDepositAcceptable(stack)) continue;

                ItemStack remainder = depositContainer.addItem(stack.copy());
                int placed = stack.getCount() - remainder.getCount();
                if (placed <= 0) continue;
                stack.shrink(placed);
                if (stack.isEmpty()) inv.setItem(i, ItemStack.EMPTY);
                moved += placed;
            }

            if (moved == 0) {
                EconomySounds.failure(viewer);
                viewer.sendSystemMessage(SellTexts.nothingSellable(t));
            } else {
                EconomySounds.itemsStored(viewer);
            }
            renderNavRow();
        }

        private static final class SaleTotals {
            final SaleSummary summary = new SaleSummary();
            int limitBlocked;
            int balanceBlocked;
            int shulkerBoxesKept;
        }

        private void sellStack(ServerPlayer player, ItemStack stack, long unitSell, SaleTotals totals) {
            ItemStack sold = stack.copyWithCount(1);
            SellService.SaleSplit split = SellService.sellHandWithRouting(manager, player, stack, stack.getCount(), unitSell);
            totals.summary.add(sold, split.orderGiven(), split.orderPayout());
            if (split.serverRemaining() <= 0) return;

            Long potential = ShopDisplay.safeMultiply(unitSell, split.serverRemaining());
            if (potential == null) return;

            if (EconomyConfig.get().selling.dailyLimit > 0
                    && potential > manager.getDailySellRemaining(player.getUUID())) {
                totals.limitBlocked += split.serverRemaining();
                return;
            }

            String detail = EconomyCraft.describeItem(split.serverRemaining(), stack.getHoverName().getString());
            var result = manager.addMoney(player.getUUID(), potential, EconomySources.SHOP_SALE, detail, TransactionItems.keyOf(stack));
            if (!result.successful()) {
                totals.balanceBlocked += split.serverRemaining();
                return;
            }

            if (EconomyConfig.get().selling.dailyLimit > 0) {
                manager.recordDailySell(player.getUUID(), potential);
            }
            totals.summary.add(sold, split.serverRemaining(), potential);
            stack.shrink(split.serverRemaining());
        }

        private void sellShulkerContents(ServerPlayer player, ItemStack box, SaleTotals totals) {
            NonNullList<ItemStack> inner = readShulkerContents(box);
            if (inner == null) return;

            for (ItemStack innerStack : inner) {
                if (innerStack.isEmpty()) continue;
                Long unitSell = SellService.sellableUnitSell(prices, innerStack);
                if (unitSell == null) continue;
                sellStack(player, innerStack, unitSell, totals);
            }

            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(inner));
        }

        private void performSale(ServerPlayer player) {
            sellDeposit(player);
            renderNavRow();
        }

        private void sellDeposit(ServerPlayer player) {
            if (!EconomyConfig.get().selling.enabled) {
                EconomySounds.failure(player);
                player.sendSystemMessage(SellTexts.disabled(t));
                return;
            }
            SaleTotals totals = new SaleTotals();

            for (int i = 0; i < DEPOSIT_SLOTS; i++) {
                ItemStack stack = depositContainer.getItem(i);
                if (stack.isEmpty()) continue;

                boolean keepBox = false;
                if (shulkerMode != ShulkerSellMode.DISALLOW && isShulkerCandidate(stack)) {
                    sellShulkerContents(player, stack, totals);
                    keepBox = shulkerMode == ShulkerSellMode.CONTENTS_ONLY;
                }
                if (keepBox) continue;

                Long unitSell = SellService.sellableUnitSell(prices, stack);
                if (unitSell != null) {
                    sellStack(player, stack, unitSell, totals);
                } else if (isShulkerCandidate(stack)) {
                    totals.shulkerBoxesKept++;
                }

                if (stack.isEmpty()) depositContainer.setItem(i, ItemStack.EMPTY);
            }

            int totalSold = totals.summary.count();
            if (totalSold > 0) {
                EconomySounds.success(player);
                ChatCompat.sendPopup(player, totals.summary.message(t));
            }

            if (totals.limitBlocked > 0) {
                long remaining = manager.getDailySellRemaining(player.getUUID());
                player.sendSystemMessage(SellTexts.limitBlocked(t, totals.limitBlocked, remaining,
                        manager.millisUntilSellReset(player.getUUID())));
            }

            if (totals.balanceBlocked > 0) {
                player.sendSystemMessage(SellTexts.balanceBlocked(t, totals.balanceBlocked));
            }

            if (totals.shulkerBoxesKept > 0) {
                player.sendSystemMessage(SellTexts.shulkerBoxesKept(t, totals.shulkerBoxesKept));
            }

            if (totalSold == 0) {
                EconomySounds.failure(player);
            }
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot >= DEPOSIT_SLOTS && slot < NAV_ROW_END) {
                if (kind == ClickKind.PICKUP || kind == ClickKind.QUICK_MOVE) {
                    int navSlot = slot - DEPOSIT_SLOTS;
                    if (navSlot == NAV_CONFIRM) {
                        performSale((ServerPlayer) player);
                    } else if (navSlot == NAV_FILL) {
                        fillFromInventory(player);
                    } else if (navSlot == sellOnCloseSlot()) {
                        EconomySounds.click((ServerPlayer) player);
                        toggleSellOnClose();
                    } else if (navSlot == NAV_SHULKER) {
                        EconomySounds.click((ServerPlayer) player);
                        cycleShulkerMode();
                    } else if (navSlot == NAV_AUTOSELL && AutosellManager.isAvailable()) {
                        EconomySounds.click((ServerPlayer) player);
                        navigating = true;
                        AutosellUi.open((ServerPlayer) player, manager, true);
                    } else if (navSlot == NAV_MENU) {
                        EconomySounds.click((ServerPlayer) player);
                        navigating = true;
                        MenuUiSupport.close((ServerPlayer) player);
                        HubUi.open((ServerPlayer) player);
                    }
                }
                return true;
            }
            if (slot >= 0 && slot < DEPOSIT_SLOTS) {
                ItemStack carried = this.getCarried();
                if (!carried.isEmpty() && !isDepositAcceptable(carried)) {
                    rejectUnsellable(player, carried);
                    return true;
                }
            }
            return false;
        }

        @Override
        protected void afterClick(int slot, int dragType, ClickKind kind, Player player) {
            renderNavRow();
        }

        private void rejectUnsellable(Player player, ItemStack stack) {
            if (player instanceof ServerPlayer sp) {
                EconomySounds.failure(sp);
                sp.sendSystemMessage(SellTexts.cannotBeSold(t, Translations.itemName(stack)));
            }
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            if (player instanceof ServerPlayer sp && !navigating && sellsOnClose() && !depositContainer.isEmpty()
                    && manager.getServer().isRunning()) {
                sellDeposit(sp);
            }
            clearContainer(player, depositContainer);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            Slot slot = this.getSlot(index);
            if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;

            ItemStack original = slot.getItem();
            ItemStack copy = original.copy();

            boolean moved;
            if (index < DEPOSIT_SLOTS) {
                moved = this.moveItemStackTo(original, NAV_ROW_END, this.slots.size(), true);
            } else if (index >= NAV_ROW_END) {
                if (!isDepositAcceptable(original)) {
                    rejectUnsellable(player, original);
                    return ItemStack.EMPTY;
                }
                moved = this.moveItemStackTo(original, 0, DEPOSIT_SLOTS, false);
            } else {
                return ItemStack.EMPTY;
            }

            if (!moved) return ItemStack.EMPTY;

            if (original.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            renderNavRow();
            return copy;
        }
    }
}

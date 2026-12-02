package com.reazip.economycraft.autosell;

import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.EconomyManager;
import com.reazip.economycraft.HubUi;
import com.reazip.economycraft.PriceRegistry;
import com.reazip.economycraft.SellService;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.sell.SellUi;
import com.reazip.economycraft.util.ClickKind;
import com.reazip.economycraft.util.CompatMenu;
import com.reazip.economycraft.util.EconomyPermissions;
import com.reazip.economycraft.util.EconomyPermissions.Nodes;
import com.reazip.economycraft.util.EconomySounds;
import com.reazip.economycraft.util.ItemPickerUi;
import com.reazip.economycraft.util.ItemsCompat;
import com.reazip.economycraft.util.MenuUiSupport;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class AutosellUi {
    private AutosellUi() {}

    private static final int NAV_BALANCE = 0;
    private static final int NAV_TOGGLE = 3;
    private static final int NAV_HELP = 4;
    private static final int NAV_EXIT = 8;

    public static void open(ServerPlayer player, EconomyManager eco, boolean fromSell) {
        if (!MenuUiSupport.checkOrDeny(player, EconomyPermissions.checkCommand(player, Nodes.COMMAND_AUTOSELL))) return;
        Translator t = Translations.of(player);
        if (!AutosellManager.isAvailable()) {
            EconomySounds.failure(player);
            player.sendSystemMessage(AutosellTexts.disabled(t));
            return;
        }
        int max = AutosellManager.maxItems();
        MenuUiSupport.openMenu(player, AutosellTexts.title(t), (id, inv) -> new AutosellMenu(id, inv, player, eco, fromSell, max));
    }

    public static ItemStack sellPageButton(Translator t, EconomyManager eco, ServerPlayer viewer) {
        boolean on = eco.getAutosell().isEnabled(viewer.getUUID());
        return MenuUiSupport.button(Items.HOPPER_MINECART, t.tr("economycraft.autosell.name"), ChatFormatting.GOLD,
                MenuUiSupport.hint(t.tr("economycraft.autosell.desc")),
                MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"), onOff(t, on), MenuUiSupport.LABEL_PRIMARY_COLOR),
                MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), t.tr("economycraft.admin.settings.open"),
                        MenuUiSupport.LABEL_SECONDARY_COLOR));
    }

    private static Component onOff(Translator t, boolean on) {
        return t.tr(on ? "economycraft.common.on" : "economycraft.common.off");
    }

    private static int gridRows(int max) {
        return Math.clamp((max + 8) / 9, 1, 5);
    }

    private static int[] spots(int max) {
        int[] out = new int[max];
        for (int i = 0; i < max; i++) {
            int row = i / 9;
            int inRow = Math.min(9, max - row * 9);
            out[i] = row * 9 + (9 - inRow) / 2 + i % 9;
        }
        return out;
    }

    private static class AutosellMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager eco;
        private final AutosellManager autosell;
        private final PriceRegistry prices;
        private final boolean fromSell;
        private final int max;
        private final int size;
        private final int nav;
        private final int[] spots;
        private final SimpleContainer container;
        private List<String> listed = List.of();

        AutosellMenu(int id, Inventory inv, ServerPlayer viewer, EconomyManager eco, boolean fromSell, int max) {
            super(MenuUiSupport.getMenuType(gridRows(max) + 1), id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.eco = eco;
            this.autosell = eco.getAutosell();
            this.prices = eco.getPrices();
            this.fromSell = fromSell;
            this.max = max;
            int rows = gridRows(max) + 1;
            this.size = rows * 9;
            this.nav = (rows - 1) * 9;
            this.spots = spots(max);
            this.container = new SimpleContainer(size);

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, size)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + rows * 18 + 14)) {
                this.addSlot(slot);
            }
            render();
        }

        private void render() {
            container.clearContent();
            listed = List.copyOf(autosell.activeItems(viewer.getUUID(), max));

            for (int i = 0; i < max; i++) {
                container.setItem(spots[i], i < listed.size() ? listedItem(listed.get(i)) : addButton());
            }

            container.setItem(nav + NAV_BALANCE, MenuUiSupport.createSellingBalanceItem(viewer));
            container.setItem(nav + NAV_TOGGLE, toggleButton());
            container.setItem(nav + NAV_HELP, helpButton());
            container.setItem(nav + NAV_EXIT, fromSell ? MenuUiSupport.backButton(t) : MenuUiSupport.mainMenuButton(t));
            MenuUiSupport.fillFooter(container);
        }

        private ItemStack listedItem(String key) {
            ItemStack prototype = AutosellManager.prototype(prices, key);
            Long unitSell = AutosellManager.unitSell(prices, key, prototype);
            ItemStack display = prototype.isEmpty() ? new ItemStack(Items.BARRIER) : prototype.copyWithCount(1);

            List<Component> lore = new ArrayList<>();
            if (unitSell != null) {
                lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.shop.label.sell"), EconomyCraft.formatMoney(unitSell),
                        MenuUiSupport.LABEL_PRIMARY_COLOR));
            } else {
                lore.add(MenuUiSupport.line(t.tr("economycraft.autosell.item.not_sellable"), ChatFormatting.RED));
            }
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), t.tr("economycraft.autosell.item.remove"),
                    MenuUiSupport.LABEL_SECONDARY_COLOR));
            display.set(DataComponents.LORE, new ItemLore(lore));
            return display;
        }

        private ItemStack addButton() {
            return MenuUiSupport.button(Items.ITEM_FRAME, t.tr("economycraft.admin.shop.add.name"), ChatFormatting.GREEN,
                    MenuUiSupport.hint(t.tr("economycraft.autosell.add.desc")),
                    MenuUiSupport.line(t.tr("economycraft.autosell.add.carried"), ChatFormatting.RED));
        }

        private ItemStack toggleButton() {
            boolean on = autosell.isEnabled(viewer.getUUID());
            return MenuUiSupport.button(on ? ItemsCompat.limeStainedGlassPane() : ItemsCompat.redStainedGlassPane(),
                    t.tr("economycraft.autosell.name"), on ? ChatFormatting.GREEN : ChatFormatting.RED,
                    MenuUiSupport.hint(t.tr("economycraft.autosell.desc")),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"), onOff(t, on), MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.autosell.listed"), listed.size() + "/" + max,
                            MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"),
                            t.tr(on ? "economycraft.common.turn_off" : "economycraft.common.turn_on"), MenuUiSupport.LABEL_SECONDARY_COLOR));
        }

        private ItemStack helpButton() {
            List<Component> lines = new ArrayList<>();
            lines.add(MenuUiSupport.hint(t.tr("economycraft.autosell.help.prices")));
            lines.add(MenuUiSupport.hint(t.tr("economycraft.hub.sell.desc2")));
            if (EconomyConfig.get().selling.dailyLimit > 0) {
                lines.add(MenuUiSupport.hint(t.tr("economycraft.autosell.help.limit")));
            }
            return MenuUiSupport.button(Items.BOOK, t.tr("economycraft.sell.help.name"), ChatFormatting.YELLOW,
                    lines.toArray(new Component[0]));
        }

        private int spotIndex(int slot) {
            for (int i = 0; i < spots.length; i++) {
                if (spots[i] == slot) return i;
            }
            return -1;
        }

        private void openPicker() {
            Set<String> already = Set.copyOf(autosell.items(viewer.getUUID()));
            ItemPickerUi.open(viewer, t.tr("economycraft.autosell.pick_title"), ItemPickerUi.Source.INVENTORY_AND_ALL,
                    stack -> {
                        String key = AutosellManager.keyOf(prices, stack);
                        return key != null && !already.contains(key);
                    },
                    this::priceLore,
                    (p, choice) -> {
                        String key = AutosellManager.keyOf(prices, choice.prototype());
                        if (autosell.add(p.getUUID(), key)) {
                            autosell.sellCarried(p, eco, Set.of(key));
                        } else {
                            EconomySounds.failure(p);
                        }
                        open(p, eco, fromSell);
                    },
                    p -> open(p, eco, fromSell));
        }

        private List<Component> priceLore(ItemStack stack) {
            Long unitSell = SellService.sellableUnitSell(prices, stack);
            if (unitSell == null) return List.of();
            return List.of(MenuUiSupport.labeledValue(t, t.tr("economycraft.shop.label.sell"), EconomyCraft.formatMoney(unitSell),
                    MenuUiSupport.LABEL_PRIMARY_COLOR));
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= size) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            if (slot == nav + NAV_EXIT) {
                EconomySounds.click(viewer);
                if (fromSell) {
                    SellUi.open(viewer, eco);
                } else {
                    MenuUiSupport.close(viewer);
                    HubUi.open(viewer);
                }
                return true;
            }
            if (slot == nav + NAV_TOGGLE) {
                EconomySounds.click(viewer);
                boolean on = !autosell.isEnabled(viewer.getUUID());
                autosell.setEnabled(viewer.getUUID(), on);
                if (on) autosell.sellCarried(viewer, eco, autosell.items(viewer.getUUID()));
                render();
                return true;
            }

            int index = slot < nav ? spotIndex(slot) : -1;
            if (index < 0) return true;
            EconomySounds.click(viewer);
            if (index < listed.size()) {
                autosell.remove(viewer.getUUID(), listed.get(index));
                render();
            } else {
                openPicker();
            }
            return true;
        }
    }
}

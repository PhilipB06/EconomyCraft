package com.reazip.economycraft.util;

import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class ConfirmUi {
    private ConfirmUi() {}

    private static final int CANCEL_SLOT = MenuUiSupport.ROW_CANCEL;
    private static final int SUBJECT_SLOT = MenuUiSupport.ROW_SUBJECT;
    private static final int CONFIRM_SLOT = MenuUiSupport.ROW_CONFIRM;

    public static void open(ServerPlayer player, Component title, ItemStack subject, Component confirmLabel,
                            List<Component> lore, Consumer<ServerPlayer> onConfirm, Consumer<ServerPlayer> onCancel) {
        open(player, title, subject, confirmLabel, List.of(), lore, onConfirm, onCancel);
    }

    public static void open(ServerPlayer player, Component title, ItemStack subject, Component confirmLabel,
                            List<Component> confirmLore, List<Component> lore,
                            Consumer<ServerPlayer> onConfirm, Consumer<ServerPlayer> onCancel) {
        Runnable reopen = () -> open(player, title, subject, confirmLabel, confirmLore, lore, onConfirm, onCancel);
        MenuUiSupport.openMenu(player, title, (id, inv) ->
                new ConfirmMenu(id, inv, player, subject, confirmLabel, confirmLore, lore, onConfirm, onCancel, reopen));
    }

    private static class ConfirmMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final ItemStack subject;
        private final Consumer<ServerPlayer> onConfirm;
        private final Consumer<ServerPlayer> onCancel;
        private final Runnable reopen;
        private final SimpleContainer container = new SimpleContainer(9);

        ConfirmMenu(int id, Inventory inv, ServerPlayer viewer, ItemStack subject, Component confirmLabel,
                    List<Component> confirmLore, List<Component> lore,
                    Consumer<ServerPlayer> onConfirm, Consumer<ServerPlayer> onCancel, Runnable reopen) {
            super(MenuType.GENERIC_9x1, id);
            this.viewer = viewer;
            this.subject = subject == null || subject.isEmpty() ? new ItemStack(Items.PAPER) : subject.copy();
            this.onConfirm = onConfirm;
            this.onCancel = onCancel;
            this.reopen = reopen;
            Translator t = Translations.of(viewer);

            container.setItem(CONFIRM_SLOT, MenuUiSupport.confirmButton(confirmLabel, confirmLore.toArray(new Component[0])));

            ItemStack display = this.subject.copy();
            List<Component> displayLore = new ArrayList<>(lore);
            if (MenuUiSupport.hasContainerContents(this.subject)) {
                displayLore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.ctrl_q"), t.tr("economycraft.common.preview_contents"),
                        MenuUiSupport.LABEL_SECONDARY_COLOR));
            }
            display.set(DataComponents.LORE, new ItemLore(displayLore));
            container.setItem(SUBJECT_SLOT, display);

            container.setItem(CANCEL_SLOT, MenuUiSupport.cancelButton(t));
            MenuUiSupport.fillBackground(container);

            for (Slot slot : MenuUiSupport.confirmRowSlots(container)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 40)) {
                this.addSlot(slot);
            }
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= 9) return false;
            if (kind == ClickKind.THROW && slot == SUBJECT_SLOT && MenuUiSupport.hasContainerContents(subject)) {
                ContainerPreviewUi.open(viewer, subject, reopen);
                return true;
            }
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            if (slot == CONFIRM_SLOT) {
                MenuUiSupport.close(viewer);
                onConfirm.accept(viewer);
                return true;
            }
            if (slot == CANCEL_SLOT) {
                EconomySounds.click(viewer);
                MenuUiSupport.close(viewer);
                if (onCancel != null) onCancel.accept(viewer);
                return true;
            }
            return true;
        }
    }
}

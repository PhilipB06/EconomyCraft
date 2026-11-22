package com.reazip.economycraft.util;

import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

public final class TextInputUi {
    private TextInputUi() {}

    public static void openSearch(ServerPlayer player, Component title, BiConsumer<ServerPlayer, String> onSearch) {
        Translator t = Translations.of(player);
        open(player, title, "", Items.COMPASS, value -> t.tr("economycraft.input.text.search", value),
                t.tr("economycraft.input.text.placeholder.search"), onSearch);
    }

    @Deprecated
    public static void openSearch(ServerPlayer player, String title, BiConsumer<ServerPlayer, String> onSearch) {
        openSearch(player, Component.literal(title), onSearch);
    }

    public static void open(ServerPlayer player, Component title, String initial, Item icon,
                            Function<String, Component> confirmLabel, Component placeholder,
                            BiConsumer<ServerPlayer, String> onConfirm) {
        Translator t = Translations.of(player);
        MenuUiSupport.openMenu(player, title, (id, inv) ->
                new InputMenu(id, inv, t, initial, icon, confirmLabel, placeholder, onConfirm));
    }

    @Deprecated
    public static void open(ServerPlayer player, String title, String initial, Item icon,
                            String confirmPrefix, String placeholder, BiConsumer<ServerPlayer, String> onConfirm) {
        open(player, Component.literal(title), initial, icon, value -> Component.literal(confirmPrefix + value),
                Component.literal(placeholder), onConfirm);
    }

    public static Component useLabel(Translator t, String value) {
        return t.tr("economycraft.input.text.use", value);
    }

    public static Component resultName(String value, Function<String, Component> confirmLabel, Component placeholder) {
        return value.isBlank()
                ? placeholder.copy().withStyle(s -> s.withItalic(false))
                : confirmLabel.apply(value).copy()
                        .withStyle(s -> s.withItalic(false).withBold(true).withColor(ChatFormatting.GREEN));
    }

    public static Component resultHint(Translator t, String value) {
        return MenuUiSupport.hint(value.isBlank() ? t.tr("economycraft.input.text.hint.type") : t.tr("economycraft.input.text.hint.confirm"));
    }

    private static class InputMenu extends AnvilMenu {
        private final Translator t;
        private final Item icon;
        private final Function<String, Component> confirmLabel;
        private final Component placeholder;
        private final BiConsumer<ServerPlayer, String> onConfirm;
        private String text;

        InputMenu(int id, Inventory inv, Translator t, String initial, Item icon,
                  Function<String, Component> confirmLabel, Component placeholder,
                  BiConsumer<ServerPlayer, String> onConfirm) {
            super(id, inv, ContainerLevelAccess.NULL);
            this.t = t;
            this.icon = icon;
            this.confirmLabel = confirmLabel;
            this.placeholder = placeholder;
            this.onConfirm = onConfirm;
            this.text = initial == null ? "" : initial;

            ItemStack input = new ItemStack(Items.PAPER);
            input.set(DataComponents.CUSTOM_NAME, Component.literal(this.text));
            this.inputSlots.setItem(INPUT_SLOT, input);
            lockInputSlot(INPUT_SLOT);
            lockInputSlot(ADDITIONAL_SLOT);
            renderResult();
        }

        private void lockInputSlot(int index) {
            Slot original = this.slots.get(index);
            this.slots.set(index, MenuUiSupport.lockedSlot(this.inputSlots, index, original.x, original.y));
        }

        @Override
        public boolean setItemName(String name) {
            this.text = name;
            renderResult();
            return true;
        }

        private void renderResult() {
            String value = text == null ? "" : text;
            ItemStack result = new ItemStack(icon);
            result.set(DataComponents.CUSTOM_NAME, resultName(value, confirmLabel, placeholder));
            result.set(DataComponents.LORE, new ItemLore(List.of(resultHint(t, value))));
            this.resultSlots.setItem(0, result);
        }

        @Override
        protected boolean mayPickup(Player player, boolean hasItem) {
            return hasItem && text != null && !text.isBlank();
        }

        @Override
        protected void onTake(Player player, ItemStack stack) {
            String value = text;
            this.setCarried(ItemStack.EMPTY);
            MenuUiSupport.close((ServerPlayer) player);
            ServerPlayer serverPlayer = (ServerPlayer) player;
            serverPlayer.connection.send(new ClientboundSetExperiencePacket(
                    serverPlayer.experienceProgress, serverPlayer.totalExperience, serverPlayer.experienceLevel));
            if (value != null && !value.isBlank()) {
                EconomySounds.click(serverPlayer);
                onConfirm.accept(serverPlayer, value.trim());
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }
    }
}

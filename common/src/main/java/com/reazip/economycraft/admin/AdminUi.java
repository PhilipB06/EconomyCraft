package com.reazip.economycraft.admin;

import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.EconomyManager;
import com.reazip.economycraft.HubUi;
import com.reazip.economycraft.WebhookConfig;
import com.reazip.economycraft.api.v1.TranslationsBootstrap;
import com.reazip.economycraft.util.ClickKind;
import com.reazip.economycraft.util.CompatMenu;
import com.reazip.economycraft.util.EconomyPermissions;
import com.reazip.economycraft.util.EconomyPermissions.Nodes;
import com.reazip.economycraft.util.EconomySounds;
import com.reazip.economycraft.util.MenuUiSupport;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;

public final class AdminUi {
    private AdminUi() {}

    private static final int SIZE = 27;
    private static final int SHOP = 10;
    private static final int SETTINGS = 12;
    private static final int PLAYERS = 14;
    private static final int RELOAD = 16;
    private static final int BACK = 18;
    private static final int RESET = 22;

    public static void open(ServerPlayer player, EconomyManager eco) {
        Translator t = Translations.of(player);
        if (!MenuUiSupport.checkOrDeny(player, EconomyPermissions.hasAnyAdmin(player))) return;
        MenuUiSupport.openMenu(player, t.tr("economycraft.admin.title"), (id, inv) -> new AdminMenu(id, inv, player, eco));
    }

    private static class AdminMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager eco;
        private final SimpleContainer container = new SimpleContainer(SIZE);

        AdminMenu(int id, Inventory inv, ServerPlayer viewer, EconomyManager eco) {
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

            if (EconomyPermissions.checkAdmin(viewer, Nodes.ADMIN_SHOP)) {
                container.setItem(SHOP, MenuUiSupport.button(Items.EMERALD, t.tr("economycraft.admin.shop.name"), ChatFormatting.GREEN,
                        MenuUiSupport.hint(t.tr("economycraft.admin.shop.desc")),
                        MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.shop.items"), String.valueOf(eco.getPrices().allEntries().size()),
                                MenuUiSupport.LABEL_PRIMARY_COLOR)));
            }

            if (EconomyPermissions.checkAdmin(viewer, Nodes.ADMIN_SETTINGS)) {
                container.setItem(SETTINGS, MenuUiSupport.button(Items.COMPARATOR, t.tr("economycraft.admin.settings.name"), ChatFormatting.AQUA,
                        MenuUiSupport.hint(t.tr("economycraft.admin.settings.desc1")),
                        MenuUiSupport.hint(t.tr("economycraft.admin.settings.desc2"))));
            }

            if (EconomyPermissions.checkAdmin(viewer, Nodes.ADMIN_PLAYERS)) {
                container.setItem(PLAYERS, MenuUiSupport.button(Items.PLAYER_HEAD, t.tr("economycraft.admin.players.name"), ChatFormatting.GOLD,
                        MenuUiSupport.hint(t.tr("economycraft.admin.players.desc"))));
            }

            if (EconomyPermissions.checkAdmin(viewer, Nodes.ADMIN_RELOAD)) {
                container.setItem(RELOAD, MenuUiSupport.button(Items.CLOCK, t.tr("economycraft.admin.reload.name"), ChatFormatting.YELLOW,
                        MenuUiSupport.hint(t.tr("economycraft.admin.reload.desc1")),
                        MenuUiSupport.italicHint(t.tr("economycraft.admin.reload.desc2"))));
            }

            if (EconomyPermissions.checkAdmin(viewer, Nodes.ADMIN_RESET)) {
                container.setItem(RESET, MenuUiSupport.button(Items.TNT, t.tr("economycraft.admin.reset.name"), ChatFormatting.DARK_RED,
                        MenuUiSupport.hint(t.tr("economycraft.admin.reset.desc1")),
                        MenuUiSupport.line(t.tr("economycraft.admin.reset.desc2"), ChatFormatting.RED)));
            }

            container.setItem(BACK, MenuUiSupport.button(Items.NETHER_STAR, t.tr("economycraft.common.button.main_menu"), ChatFormatting.YELLOW));

            MenuUiSupport.fillBackground(container);
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= SIZE) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            switch (slot) {
                case SHOP -> {
                    if (EconomyPermissions.checkAdmin(viewer, Nodes.ADMIN_SHOP)) {
                        EconomySounds.click(viewer);
                        AdminShopUi.open(viewer, eco, AdminShopUi.Origin.ADMIN);
                    }
                }
                case SETTINGS -> {
                    if (EconomyPermissions.checkAdmin(viewer, Nodes.ADMIN_SETTINGS)) {
                        EconomySounds.click(viewer);
                        AdminSettingsUi.open(viewer, eco);
                    }
                }
                case PLAYERS -> {
                    if (EconomyPermissions.checkAdmin(viewer, Nodes.ADMIN_PLAYERS)) {
                        EconomySounds.click(viewer);
                        AdminPlayersUi.open(viewer, eco);
                    }
                }
                case RELOAD -> {
                    if (EconomyPermissions.checkAdmin(viewer, Nodes.ADMIN_RELOAD)) {
                        EconomySounds.click(viewer);
                        EconomyConfig.load(viewer.level().getServer());
                        TranslationsBootstrap.load(viewer.level().getServer());
                        eco.refreshScoreboardTitle();
                        WebhookConfig.load(viewer.level().getServer());
                        eco.getPrices().reload();
                        AdminSettingsUi.applyRuntimeSettings(viewer.level().getServer());
                        viewer.sendSystemMessage(t.tr("economycraft.admin.reload.done")
                                .withStyle(ChatFormatting.GREEN));
                        render();
                    }
                }
                case RESET -> {
                    if (EconomyPermissions.checkAdmin(viewer, Nodes.ADMIN_RESET)) {
                        EconomySounds.click(viewer);
                        AdminResetUi.open(viewer, eco);
                    }
                }
                case BACK -> {
                    EconomySounds.click(viewer);
                    HubUi.open(viewer);
                }
                default -> {
                }
            }
            return true;
        }
    }
}

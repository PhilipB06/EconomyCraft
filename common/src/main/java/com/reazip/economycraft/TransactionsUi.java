package com.reazip.economycraft;

import com.mojang.logging.LogUtils;
import com.reazip.economycraft.api.v1.BalanceMutationType;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.util.ClickKind;
import com.reazip.economycraft.util.CompatMenu;
import com.reazip.economycraft.util.EconomyPaths;
import com.reazip.economycraft.util.EconomyPermissions;
import com.reazip.economycraft.util.EconomyPermissions.Nodes;
import com.reazip.economycraft.util.EconomySounds;
import com.reazip.economycraft.util.MenuUiSupport;
import com.reazip.economycraft.util.PlayerPickerUi;
import com.reazip.economycraft.util.TransactionEntry;
import com.reazip.economycraft.util.TransactionItems;
import com.reazip.economycraft.util.TransactionLogReader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TransactionsUi {
    private TransactionsUi() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", Locale.ROOT);
    private static final Set<String> LOGGED_UNKNOWN_SOURCES = ConcurrentHashMap.newKeySet();

    private static final Pattern COUNTED_DETAIL = Pattern.compile("(\\d+)x (.+)");

    record SourceStyle(Item icon, @Nullable String id, boolean summarized, @Nullable TransactionCategory category,
                       @Nullable String fallbackLabel) {
        static SourceStyle of(Item icon, String id, boolean summarized, TransactionCategory category) {
            return new SourceStyle(icon, id, summarized, category, null);
        }

        Component typeLabel(Translator t) {
            return id != null ? t.tr("economycraft.transactions.type." + id) : Component.literal(String.valueOf(fallbackLabel));
        }

        Component summary(Translator t, Component subject) {
            return t.tr("economycraft.transactions.summary." + id, subject);
        }
    }

    private static final SourceStyle AUCTION_SALE_STYLE = SourceStyle.of(Items.CHEST, "auction_sale", true, TransactionCategory.AUCTION);

    private static final Map<String, SourceStyle> SOURCE_STYLES = Map.ofEntries(
            Map.entry(EconomySources.SHOP_PURCHASE.asString(), SourceStyle.of(Items.EMERALD, "shop_purchase", true, TransactionCategory.SHOP)),
            Map.entry(EconomySources.SHOP_SALE.asString(), SourceStyle.of(Items.EMERALD, "shop_sale", true, TransactionCategory.SHOP)),
            Map.entry(EconomySources.AUCTION_PURCHASE.asString(), SourceStyle.of(Items.CHEST, "auction_purchase", true, TransactionCategory.AUCTION)),
            Map.entry(EconomySources.ORDER_FULFILLMENT.asString(), SourceStyle.of(Items.WRITABLE_BOOK, "order_fulfillment", true, TransactionCategory.ORDERS)),
            Map.entry(EconomySources.ORDER_ESCROW_HOLD.asString(), SourceStyle.of(Items.WRITABLE_BOOK, "order_placed", true, TransactionCategory.ORDERS)),
            Map.entry(EconomySources.ORDER_ESCROW_REFUND.asString(), SourceStyle.of(Items.WRITABLE_BOOK, "order_refund", true, TransactionCategory.ORDERS)),
            Map.entry(EconomySources.ADMIN_ADD.asString(), SourceStyle.of(Items.COMMAND_BLOCK, "admin_add", false, TransactionCategory.ADMIN)),
            Map.entry(EconomySources.ADMIN_REMOVE.asString(), SourceStyle.of(Items.COMMAND_BLOCK, "admin_remove", false, TransactionCategory.ADMIN)),
            Map.entry(EconomySources.ADMIN_SET.asString(), SourceStyle.of(Items.COMMAND_BLOCK, "admin_set", false, TransactionCategory.ADMIN)),
            Map.entry(EconomySources.ADMIN_RESET.asString(), SourceStyle.of(Items.COMMAND_BLOCK, "admin_reset", false, TransactionCategory.ADMIN)),
            Map.entry(EconomySources.DAILY_REWARD.asString(), SourceStyle.of(Items.CLOCK, "daily_reward", false, TransactionCategory.REWARDS))
    );

    public static void open(ServerPlayer player) {
        if (!MenuUiSupport.checkOrDeny(player, EconomyPermissions.checkCommand(player, Nodes.COMMAND_TRANSACTIONS))) return;
        openInternal(player, player.getUUID(), null, false, null, 0, TransactionCategory.ALL);
    }

    public static void openAdmin(ServerPlayer admin, PlayerPickerUi.Target target, Consumer<ServerPlayer> onBack) {
        openInternal(admin, target.id(), target.name(), true, onBack, 0, TransactionCategory.ALL);
    }

    private static void openInternal(ServerPlayer viewer, UUID targetId, @Nullable String targetName, boolean adminMode,
                                      @Nullable Consumer<ServerPlayer> onBack, int page, TransactionCategory category) {
        MinecraftServer server = viewer.level().getServer();
        AbstractContainerMenu expectedMenu = viewer.containerMenu;
        TransactionLogReader.readForPlayerAsync(EconomyPaths.logsDir(server), targetId)
                .whenComplete((allEntries, error) -> {
                    if (error != null) {
                        LOGGER.error("[EconomyCraft] Failed to read the transaction log for {}", targetId, error);
                    }
                    List<TransactionEntry> loaded = allEntries != null ? allEntries : List.of();
                    try {
                        server.execute(() -> {
                            if (server.getPlayerList().getPlayer(viewer.getUUID()) != viewer) return;
                            if (viewer.containerMenu != expectedMenu) return;
                            reopenWithEntries(viewer, targetId, targetName, adminMode, onBack, page, category, loaded);
                        });
                    } catch (RuntimeException ex) {
                        LOGGER.error("[EconomyCraft] Failed to reopen Transactions for {}", targetId, ex);
                    }
                });
    }

    private static void reopenWithEntries(ServerPlayer viewer, UUID targetId, @Nullable String targetName, boolean adminMode,
                                           @Nullable Consumer<ServerPlayer> onBack, int page, TransactionCategory category,
                                           List<TransactionEntry> allEntries) {
        Translator t = Translations.of(viewer);
        Component title = adminMode ? t.tr("economycraft.transactions.title_of", targetName) : t.tr("economycraft.transactions.title");
        MenuUiSupport.openMenu(viewer, title, (id, inv) ->
                new TransactionsMenu(id, inv, viewer, targetId, targetName, adminMode, onBack, page, category, allEntries));
    }

    private static List<TransactionEntry> filterEntries(List<TransactionEntry> all, TransactionCategory category) {
        if (category == TransactionCategory.ALL) return all;

        List<TransactionEntry> filtered = new ArrayList<>();
        for (TransactionEntry entry : all) {
            if (category.matches(entry)) filtered.add(entry);
        }
        return filtered;
    }

    static SourceStyle styleFor(TransactionEntry entry) {
        SourceStyle known = entry.source() != null ? SOURCE_STYLES.get(entry.source()) : null;
        if (known != null) {
            if (entry.type() == BalanceMutationType.PAYMENT_RECEIVED
                    && EconomySources.AUCTION_PURCHASE.asString().equals(entry.source())) {
                return AUCTION_SALE_STYLE;
            }
            return known;
        }

        if (entry.type() == BalanceMutationType.PAYMENT_SENT) {
            return SourceStyle.of(Items.PAPER, "payment_sent", true, TransactionCategory.PAYMENTS);
        }
        if (entry.type() == BalanceMutationType.PAYMENT_RECEIVED) {
            return SourceStyle.of(Items.PAPER, "payment_received", true, TransactionCategory.PAYMENTS);
        }

        String fallbackLabel = entry.source() != null ? entry.source() : entry.type().name();
        if (entry.source() != null && LOGGED_UNKNOWN_SOURCES.add(entry.source())) {
            LOGGER.warn("[EconomyCraft] Transaction source '{}' has no entry in TransactionsUi.SOURCE_STYLES; it will only show under the \"All\" category filter.", entry.source());
        }
        return new SourceStyle(Items.GOLD_INGOT, null, false, null, fallbackLabel);
    }

    public static Component typeLabel(Translator t, TransactionEntry entry) {
        return styleFor(entry).typeLabel(t);
    }

    public static Component rowText(Translator t, TransactionEntry entry) {
        return Component.literal(EconomyCraft.signedMoney(entry.amount()) + " ").append(rowSummary(t, entry, styleFor(entry)));
    }

    private static Component rowSummary(Translator t, TransactionEntry entry, SourceStyle style) {
        if (style.category() == TransactionCategory.PAYMENTS) {
            return style.summary(t, nameOrFallback(t, entry.counterpartyName()));
        }
        if (entry.detail() != null) {
            return style.summarized() ? style.summary(t, detail(entry)) : detail(entry);
        }
        return style.typeLabel(t);
    }

    private static Component nameOrFallback(Translator t, @Nullable String name) {
        return name != null && !name.isBlank() ? Component.literal(name) : t.tr("economycraft.transactions.someone");
    }

    private static Component detail(TransactionEntry entry) {
        String detail = entry.detail();
        Item item = TransactionItems.resolve(entry.item());
        if (item == null) return Component.literal(detail);

        Component name = Component.translatable(item.getDescriptionId());
        String plainName = name.getString();
        if (detail.equals(plainName)) return name;
        Matcher counted = COUNTED_DETAIL.matcher(detail);
        if (counted.matches() && counted.group(2).equals(plainName)) {
            return Component.literal(counted.group(1) + "x ").append(name);
        }
        return Component.literal(detail);
    }

    private static String formatDate(Instant time) {
        return DATE_FORMAT.format(time.atZone(ZoneId.systemDefault()));
    }

    private static class TransactionsMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final Translator t;
        private final UUID targetId;
        @Nullable private final String targetName;
        private final boolean adminMode;
        @Nullable private final Consumer<ServerPlayer> onBack;
        private final List<TransactionEntry> allEntries;
        private final SimpleContainer container;
        private final int rows;
        private final int itemsPerPage;
        private final int navRowStart;
        private TransactionCategory category;
        private List<TransactionEntry> entries;
        private int page;

        private TransactionsMenu(int id, Inventory inv, ServerPlayer viewer, UUID targetId, @Nullable String targetName, boolean adminMode,
                                  @Nullable Consumer<ServerPlayer> onBack, int page, TransactionCategory category,
                                  List<TransactionEntry> allEntries) {
            super(MenuUiSupport.getMenuType(MenuUiSupport.listMenuRows(filterEntries(allEntries, category).size())), id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.targetId = targetId;
            this.targetName = targetName;
            this.adminMode = adminMode;
            this.onBack = onBack;
            this.allEntries = allEntries;
            this.category = category;
            this.entries = filterEntries(allEntries, category);
            this.page = page;
            this.rows = MenuUiSupport.listMenuRows(entries.size());
            this.itemsPerPage = (rows - 1) * 9;
            this.navRowStart = itemsPerPage;
            this.container = new SimpleContainer(rows * 9);

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, rows * 9)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + rows * 18 + 14)) {
                this.addSlot(slot);
            }
            renderPage();
        }

        private void renderPage() {
            container.clearContent();
            int totalPages = MenuUiSupport.totalPages(entries.size(), itemsPerPage);
            page = Math.min(page, totalPages - 1);
            int start = page * itemsPerPage;

            for (int i = 0; i < itemsPerPage; i++) {
                int idx = start + i;
                if (idx >= entries.size()) break;
                container.setItem(i, buildRowItem(entries.get(idx)));
            }

            if (entries.isEmpty()) {
                container.setItem(Math.min(4, itemsPerPage - 1), MenuUiSupport.button(Items.BOOK, t.tr("economycraft.transactions.empty.name"),
                        ChatFormatting.YELLOW, MenuUiSupport.hint(t.tr("economycraft.transactions.empty.desc"))));
            }

            if (page > 0) container.setItem(navRowStart + 3, MenuUiSupport.prevPageButton(t));
            if (start + itemsPerPage < entries.size()) container.setItem(navRowStart + 5, MenuUiSupport.nextPageButton(t));
            container.setItem(navRowStart + 4, MenuUiSupport.pageIndicator(t, page, totalPages));

            container.setItem(navRowStart, headerItem());
            container.setItem(navRowStart + 1, filterButton());
            container.setItem(navRowStart + 8, backButton());

            MenuUiSupport.fillFooter(container);
        }

        private ItemStack buildRowItem(TransactionEntry entry) {
            SourceStyle style = styleFor(entry);
            boolean positive = entry.amount() >= 0;
            String amountText = EconomyCraft.signedMoney(entry.amount());
            ChatFormatting color = positive ? ChatFormatting.GREEN : ChatFormatting.RED;

            List<Component> lore = new ArrayList<>();
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.transactions.field.type"), style.typeLabel(t), MenuUiSupport.LABEL_PRIMARY_COLOR));
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.amount"), amountText, MenuUiSupport.LABEL_PRIMARY_COLOR));
            if (adminMode) {
                lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.transactions.field.balance_before"), EconomyCraft.formatMoney(entry.balanceBefore()), MenuUiSupport.LABEL_PRIMARY_COLOR));
                lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.transactions.field.balance_after"), EconomyCraft.formatMoney(entry.balanceAfter()), MenuUiSupport.LABEL_PRIMARY_COLOR));
            }
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.transactions.field.date"), formatDate(entry.time()), MenuUiSupport.LABEL_PRIMARY_COLOR));

            return MenuUiSupport.button(rowIcon(entry, style), rowText(t, entry), color, lore.toArray(new Component[0]));
        }

        private ItemStack rowIcon(TransactionEntry entry, SourceStyle style) {
            if (style.category() == TransactionCategory.PAYMENTS) {
                return MenuUiSupport.playerHead(viewer.level().getServer(), entry.counterparty(), entry.counterpartyName());
            }
            Item item = TransactionItems.resolve(entry.item());
            return new ItemStack(item != null ? item : style.icon());
        }

        private ItemStack headerItem() {
            if (!adminMode) return MenuUiSupport.createBalanceItem(viewer);

            EconomyManager eco = EconomyCraft.getManager(viewer.level().getServer());
            ServerPlayer online = viewer.level().getServer().getPlayerList().getPlayer(targetId);
            return MenuUiSupport.createBalanceItem(t, eco, targetId, online, targetName);
        }

        private ItemStack filterButton() {
            TransactionCategory[] categories = TransactionCategory.values();
            Component[] lore = new Component[1 + categories.length];
            lore[0] = MenuUiSupport.italicHint(t.tr("economycraft.common.hint.click_to_cycle"));
            for (int i = 0; i < categories.length; i++) {
                lore[i + 1] = MenuUiSupport.toggleOption(categories[i].label(t), category == categories[i]);
            }
            return MenuUiSupport.button(Items.HOPPER, t.tr("economycraft.transactions.filter"), MenuUiSupport.LABEL_PRIMARY_COLOR, lore);
        }

        private ItemStack backButton() {
            if (!adminMode) {
                return MenuUiSupport.button(Items.NETHER_STAR, t.tr("economycraft.common.button.main_menu"), ChatFormatting.YELLOW);
            }
            return MenuUiSupport.button(Items.BARRIER, t.tr("economycraft.common.button.back"), ChatFormatting.DARK_RED,
                    MenuUiSupport.hint(t.tr("economycraft.common.back_to", targetName)));
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= rows * 9) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            if (slot < navRowStart) return true;

            if (slot == navRowStart + 3 && page > 0) {
                EconomySounds.page(viewer);
                page--;
                renderPage();
                return true;
            }
            if (slot == navRowStart + 5 && (page + 1) * itemsPerPage < entries.size()) {
                EconomySounds.page(viewer);
                page++;
                renderPage();
                return true;
            }
            if (slot == navRowStart + 1) {
                EconomySounds.click(viewer);
                TransactionCategory nextCategory = category.next();
                List<TransactionEntry> updated = filterEntries(allEntries, nextCategory);
                if (MenuUiSupport.listMenuRows(updated.size()) != rows) {
                    reopenWithEntries(viewer, targetId, targetName, adminMode, onBack, 0, nextCategory, allEntries);
                    return true;
                }
                category = nextCategory;
                entries = updated;
                page = 0;
                renderPage();
                return true;
            }
            if (slot == navRowStart + 8) {
                EconomySounds.click(viewer);
                MenuUiSupport.close(viewer);
                if (adminMode && onBack != null) {
                    onBack.accept(viewer);
                } else {
                    HubUi.open(viewer);
                }
                return true;
            }
            return false;
        }
    }
}

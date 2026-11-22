package com.reazip.economycraft.util;

import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.EconomyManager;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;

public final class MenuUiSupport {
    private MenuUiSupport() {}

    public static final ChatFormatting LABEL_PRIMARY_COLOR = ChatFormatting.GOLD;
    public static final ChatFormatting LABEL_SECONDARY_COLOR = ChatFormatting.AQUA;
    public static final ChatFormatting VALUE_COLOR = ChatFormatting.WHITE;
    public static final ChatFormatting BALANCE_NAME_COLOR = ChatFormatting.YELLOW;
    public static final ChatFormatting BALANCE_LABEL_COLOR = ChatFormatting.GOLD;
    public static final ChatFormatting BALANCE_VALUE_COLOR = ChatFormatting.GREEN;

    public static final int ROW_CANCEL = 2;
    public static final int ROW_SUBJECT = 4;
    public static final int ROW_CONFIRM = 6;

    private static final int SLOT_SIZE = 18;
    private static final Map<ServerPlayer, Integer> PENDING_CLOSES = new LinkedHashMap<>();
    private static final int GRID_LEFT = 8;
    private static final int GRID_TOP = 18;
    private static final int CONFIRM_ROW_Y = 20;

    public static Translator translator(ServerPlayer player) {
        return Translations.of(player);
    }

    public static void openMenu(ServerPlayer player, Component title, BiFunction<Integer, Inventory, AbstractContainerMenu> factory) {
        Integer pendingClose = PENDING_CLOSES.remove(player);
        int closedId = pendingClose != null ? pendingClose : -1;
        if (player.containerMenu != player.inventoryMenu) {
            closedId = player.containerMenu.containerId;
            player.doCloseContainer();
        }
        boolean opened = false;
        try {
            opened = player.openMenu(new MenuProvider() {
                @Override
                public Component getDisplayName() {
                    return title;
                }

                @Override
                public AbstractContainerMenu createMenu(int id, Inventory inv, Player p) {
                    return factory.apply(id, inv);
                }
            }).isPresent();
        } finally {
            if (!opened && closedId >= 0) {
                player.connection.send(new ClientboundContainerClosePacket(closedId));
            }
        }
    }

    public static void close(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu) {
            PENDING_CLOSES.putIfAbsent(player, player.containerMenu.containerId);
            player.doCloseContainer();
        } else if (!PENDING_CLOSES.containsKey(player)) {
            player.closeContainer();
        }
    }

    public static void flushPendingCloses() {
        if (PENDING_CLOSES.isEmpty()) return;
        Map<ServerPlayer, Integer> pending = new LinkedHashMap<>(PENDING_CLOSES);
        PENDING_CLOSES.clear();
        for (Map.Entry<ServerPlayer, Integer> entry : pending.entrySet()) {
            ServerPlayer player = entry.getKey();
            if (player.hasDisconnected() || player.containerMenu != player.inventoryMenu) continue;
            player.connection.send(new ClientboundContainerClosePacket(entry.getValue()));
        }
    }

    @Deprecated
    public static void openMenu(ServerPlayer player, String title, BiFunction<Integer, Inventory, AbstractContainerMenu> factory) {
        openMenu(player, Component.literal(title), factory);
    }

    public static Component buttonName(Component name, ChatFormatting color) {
        return name.copy().withStyle(s -> s.withItalic(false).withBold(true).withColor(color));
    }

    public static ItemStack button(Item item, Component name, ChatFormatting color, Component... lore) {
        return button(new ItemStack(item), name, color, lore);
    }

    public static ItemStack button(ItemStack stack, Component name, ChatFormatting color, Component... lore) {
        stack.set(DataComponents.CUSTOM_NAME, buttonName(name, color));
        if (lore.length > 0) {
            stack.set(DataComponents.LORE, new ItemLore(List.of(lore)));
        }
        return stack;
    }

    @Deprecated
    public static ItemStack button(Item item, String name, ChatFormatting color, Component... lore) {
        return button(new ItemStack(item), Component.literal(name), color, lore);
    }

    @Deprecated
    public static ItemStack button(ItemStack stack, String name, ChatFormatting color, Component... lore) {
        return button(stack, Component.literal(name), color, lore);
    }

    public static Component hint(Component text) {
        return text.copy().withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY));
    }

    @Deprecated
    public static Component hint(String text) {
        return hint(Component.literal(text));
    }

    public static Component italicHint(Component text) {
        return text.copy().withStyle(s -> s.withItalic(true).withColor(ChatFormatting.DARK_GRAY));
    }

    @Deprecated
    public static Component italicHint(String text) {
        return italicHint(Component.literal(text));
    }

    public static Component line(Component text, ChatFormatting color) {
        return text.copy().withStyle(s -> s.withItalic(false).withColor(color));
    }

    @Deprecated
    public static Component line(String text, ChatFormatting color) {
        return line(Component.literal(text), color);
    }

    public static Component noPermission(Translator t) {
        return line(t.tr("economycraft.common.error.no_permission"), ChatFormatting.RED);
    }

    public static void denyPermission(ServerPlayer player) {
        EconomySounds.failure(player);
        player.sendSystemMessage(noPermission(Translations.of(player)));
    }

    public static boolean checkOrDeny(ServerPlayer player, boolean allowed) {
        if (!allowed) denyPermission(player);
        return allowed;
    }

    public static Component toggleOption(Component label, boolean active) {
        return Component.literal("• ").append(label).withStyle(s -> s.withItalic(false).withBold(active)
                .withColor(active ? ChatFormatting.WHITE : ChatFormatting.GRAY));
    }

    @Deprecated
    public static Component toggleOption(String label, boolean active) {
        return toggleOption(Component.literal(label), active);
    }

    public static ItemStack backButton(Translator t) {
        return button(Items.BARRIER, t.tr("economycraft.common.button.back"), ChatFormatting.DARK_RED);
    }

    @Deprecated
    public static ItemStack backButton() {
        return backButton(Translations.serverDefault());
    }

    public static ItemStack closeButton(Translator t) {
        return button(Items.BARRIER, t.tr("economycraft.common.button.close"), ChatFormatting.DARK_RED);
    }

    @Deprecated
    public static ItemStack closeButton() {
        return closeButton(Translations.serverDefault());
    }

    public static ItemStack cancelButton(Translator t) {
        return button(ItemsCompat.redStainedGlassPane(), t.tr("economycraft.common.button.cancel"), ChatFormatting.DARK_RED);
    }

    @Deprecated
    public static ItemStack cancelButton() {
        return cancelButton(Translations.serverDefault());
    }

    public static ItemStack confirmButton(Component name, Component... lore) {
        return button(ItemsCompat.limeStainedGlassPane(), name, ChatFormatting.GREEN, lore);
    }

    @Deprecated
    public static ItemStack confirmButton(String name, Component... lore) {
        return confirmButton(Component.literal(name), lore);
    }

    public static ItemStack prevPageButton(Translator t) {
        return button(Items.ARROW, t.tr("economycraft.common.button.previous_page"), ChatFormatting.WHITE);
    }

    @Deprecated
    public static ItemStack prevPageButton() {
        return prevPageButton(Translations.serverDefault());
    }

    public static ItemStack nextPageButton(Translator t) {
        return button(Items.ARROW, t.tr("economycraft.common.button.next_page"), ChatFormatting.WHITE);
    }

    @Deprecated
    public static ItemStack nextPageButton() {
        return nextPageButton(Translations.serverDefault());
    }

    public static Component pageLabel(Translator t, int page, int totalPages) {
        return t.tr("economycraft.common.page", page + 1, Math.max(1, totalPages));
    }

    public static ItemStack pageIndicator(Translator t, int page, int totalPages) {
        return button(Items.PAPER, pageLabel(t, page, totalPages), ChatFormatting.WHITE);
    }

    @Deprecated
    public static ItemStack pageIndicator(int page, int totalPages) {
        return pageIndicator(Translations.serverDefault(), page, totalPages);
    }

    public static ItemStack filler() {
        ItemStack stack = new ItemStack(ItemsCompat.grayStainedGlassPane());
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
        return stack;
    }

    public static void fillEmpty(Container container, int from, int to) {
        ItemStack filler = filler();
        for (int i = from; i < to && i < container.getContainerSize(); i++) {
            if (container.getItem(i).isEmpty()) {
                container.setItem(i, filler.copy());
            }
        }
    }

    public static void fillFooter(Container container) {
        int size = container.getContainerSize();
        fillEmpty(container, Math.max(0, size - 9), size);
    }

    public static void fillBackground(Container container) {
        fillEmpty(container, 0, container.getContainerSize());
    }

    public static ItemStack clearSearchButton(Translator t, String query) {
        return button(ItemsCompat.redStainedGlassPane(), t.tr("economycraft.common.button.clear_search"), ChatFormatting.RED,
                hint(t.tr("economycraft.common.search.showing", query)));
    }

    @Deprecated
    public static ItemStack clearSearchButton(String query) {
        return clearSearchButton(Translations.serverDefault(), query);
    }

    public static ItemStack searchButton(Translator t) {
        return button(Items.COMPASS, t.tr("economycraft.common.button.search"), ChatFormatting.GREEN);
    }

    @Deprecated
    public static ItemStack searchButton() {
        return searchButton(Translations.serverDefault());
    }

    public static int totalPages(int size, int perPage) {
        return Math.max(1, (int) Math.ceil(size / (double) perPage));
    }

    public static MenuType<?> getMenuType(int rows) {
        return switch (rows) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
    }

    public static int requiredRows(int itemCount) {
        int contentRows = (int) Math.ceil(Math.max(1, itemCount) / 9.0);
        return Math.clamp(contentRows + 1, 2, 6);
    }

    public static int listMenuRows(int itemCount) {
        return itemCount == 0 ? 2 : 6;
    }

    public static Component labeledValue(Translator t, Component label, String value, ChatFormatting labelColor) {
        return labeledValues(t, label, labelColor, value);
    }

    public static Component labeledValues(Translator t, Component label, ChatFormatting labelColor, String... values) {
        Component[] components = new Component[values.length];
        for (int i = 0; i < values.length; i++) components[i] = Component.literal(values[i]);
        return appendValues(labelPrefix(t, label, labelColor), components);
    }

    public static Component labeledValue(Translator t, Component label, Component value, ChatFormatting labelColor) {
        return appendValues(labelPrefix(t, label, labelColor), value);
    }

    public static Component labeledValues(Translator t, Component label, ChatFormatting labelColor, Component first, Component... rest) {
        Component[] components = new Component[rest.length + 1];
        components[0] = first;
        System.arraycopy(rest, 0, components, 1, rest.length);
        return appendValues(labelPrefix(t, label, labelColor), components);
    }

    private static MutableComponent labelPrefix(Translator t, Component label, ChatFormatting labelColor) {
        return t.tr("economycraft.common.label", label).withStyle(s -> s.withItalic(false).withColor(labelColor));
    }

    @Deprecated
    public static Component labeledValue(String label, String value, ChatFormatting labelColor) {
        return labeledValues(label, labelColor, value);
    }

    @Deprecated
    public static Component labeledValues(String label, ChatFormatting labelColor, String... values) {
        Component[] components = new Component[values.length];
        for (int i = 0; i < values.length; i++) components[i] = Component.literal(values[i]);
        return appendValues(Component.literal(label + ": ")
                .withStyle(s -> s.withItalic(false).withColor(labelColor)), components);
    }

    private static Component appendValues(MutableComponent line, Component... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                line.append(Component.literal(" | ").withStyle(s -> s.withItalic(false).withColor(ChatFormatting.DARK_GRAY)));
            }
            line.append(values[i].copy().withStyle(s -> s.withItalic(false).withColor(VALUE_COLOR)));
        }
        return line;
    }

    public static Component joinLore(Component... parts) {
        MutableComponent joined = parts[0].copy();
        for (int i = 1; i < parts.length; i++) {
            joined.append(Component.literal(" | ").withStyle(s -> s.withItalic(false).withColor(ChatFormatting.DARK_GRAY)))
                    .append(parts[i]);
        }
        return joined;
    }

    public static Component balanceLore(Translator t, long balance) {
        return balanceLore(t, t.tr("economycraft.common.balance"), balance);
    }

    public static Component balanceLore(Translator t, Component label, long amount) {
        return moneyLore(t.tr("economycraft.common.label", label), EconomyCraft.formatMoney(amount));
    }

    @Deprecated
    public static Component balanceLore(long balance) {
        return balanceLore(Translations.serverDefault(), balance);
    }

    @Deprecated
    public static Component balanceLore(String label, long amount) {
        return moneyLore(Component.literal(label + ": "), EconomyCraft.formatMoney(amount));
    }

    public static Component moneyWithTax(Translator t, long amount, long tax, boolean taxAdded) {
        String money = EconomyCraft.formatMoney(amount);
        if (tax <= 0) return Component.literal(money);
        return t.tr(taxAdded ? "economycraft.common.money.plus_tax" : "economycraft.common.money.minus_tax",
                money, EconomyCraft.formatMoney(tax));
    }

    public static Component moneyLore(MutableComponent label, String money) {
        return label
                .withStyle(s -> s.withItalic(false).withColor(BALANCE_LABEL_COLOR))
                .append(Component.literal(money)
                        .withStyle(s -> s.withItalic(false).withColor(BALANCE_VALUE_COLOR)));
    }

    public static ItemStack createBalanceItem(ServerPlayer player) {
        EconomyManager eco = EconomyCraft.getManager(player.level().getServer());
        return createBalanceItem(Translations.of(player), eco, player.getUUID(), player, IdentityCompat.of(player).name());
    }

    @Deprecated
    public static ItemStack createBalanceItem(EconomyManager eco, UUID playerId, @Nullable ServerPlayer player, @Nullable String name) {
        return createBalanceItem(Translations.serverDefault(), eco, playerId, player, name);
    }

    public static ItemStack createBalanceItem(Translator t, EconomyManager eco, UUID playerId, @Nullable ServerPlayer player, @Nullable String name) {
        if (player == null && (name == null || name.isBlank())) return ItemStack.EMPTY;

        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        var profile = player != null
                ? ProfileComponentCompat.tryResolvedOrUnresolved(player.getGameProfile())
                : ProfileComponentCompat.tryUnresolved(name);
        profile.ifPresent(resolvable -> head.set(DataComponents.PROFILE, resolvable));
        long balance = eco.getBalance(playerId, true);
        String displayName = player != null ? IdentityCompat.of(player).name() : name;
        head.set(DataComponents.CUSTOM_NAME, Component.literal(displayName).withStyle(s -> s.withItalic(false).withBold(true).withColor(BALANCE_NAME_COLOR)));
        head.set(DataComponents.LORE, new ItemLore(List.of(balanceLore(t, balance))));
        return head;
    }

    public static ItemStack playerHead(MinecraftServer server, @Nullable UUID playerId, @Nullable String fallbackName) {
        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        ServerPlayer online = playerId != null ? server.getPlayerList().getPlayer(playerId) : null;
        Optional<ResolvableProfile> profile;
        if (online != null) {
            profile = ProfileComponentCompat.tryResolvedOrUnresolved(online.getGameProfile());
        } else {
            String name = playerId != null ? resolvePlayerName(server, playerId) : null;
            if (name == null || name.isBlank()) name = fallbackName;
            profile = name == null || name.isBlank() ? Optional.empty() : ProfileComponentCompat.tryUnresolved(name);
        }
        profile.ifPresent(resolvable -> head.set(DataComponents.PROFILE, resolvable));
        return head;
    }

    public static @Nullable String resolvePlayerName(MinecraftServer server, UUID playerId) {
        ServerPlayer online = server.getPlayerList().getPlayer(playerId);
        if (online != null) return IdentityCompat.of(online).name();
        return EconomyCraft.getManager(server).getBestName(playerId);
    }

    public static Slot lockedSlot(Container container, int index, int x, int y) {
        return new Slot(container, index, x, y) {
            @Override public boolean mayPickup(Player player) { return false; }
            @Override public boolean mayPlace(ItemStack stack) { return false; }
        };
    }

    public static List<Slot> readOnlyGridSlots(Container container, int slotCount) {
        List<Slot> slots = new ArrayList<>(slotCount);
        for (int i = 0; i < slotCount; i++) {
            int r = i / 9;
            int c = i % 9;
            slots.add(lockedSlot(container, i, GRID_LEFT + c * SLOT_SIZE, GRID_TOP + r * SLOT_SIZE));
        }
        return slots;
    }

    public static List<Slot> confirmRowSlots(Container container) {
        return lockedRowSlots(container, CONFIRM_ROW_Y);
    }

    public static List<Slot> lockedRowSlots(Container container, int y) {
        List<Slot> slots = new ArrayList<>(9);
        for (int i = 0; i < 9; i++) {
            slots.add(lockedSlot(container, i, GRID_LEFT + i * SLOT_SIZE, y));
        }
        return slots;
    }

    public static List<Slot> openGridSlots(Container container, int slotCount) {
        return openGridSlots(container, slotCount, stack -> true);
    }

    public static List<Slot> openGridSlots(Container container, int slotCount, java.util.function.Predicate<ItemStack> mayPlace) {
        List<Slot> slots = new ArrayList<>(slotCount);
        for (int i = 0; i < slotCount; i++) {
            int r = i / 9;
            int c = i % 9;
            slots.add(new Slot(container, i, GRID_LEFT + c * SLOT_SIZE, GRID_TOP + r * SLOT_SIZE) {
                @Override public boolean mayPlace(ItemStack stack) { return mayPlace.test(stack); }
            });
        }
        return slots;
    }

    public static List<Slot> playerInventorySlots(Inventory inv, int y) {
        List<Slot> slots = new ArrayList<>(36);
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                slots.add(new Slot(inv, c + r * 9 + 9, GRID_LEFT + c * SLOT_SIZE, y + r * SLOT_SIZE));
            }
        }
        for (int c = 0; c < 9; c++) {
            slots.add(new Slot(inv, c, GRID_LEFT + c * SLOT_SIZE, y + 58));
        }
        return slots;
    }

    public static boolean hasContainerContents(ItemStack stack) {
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        return contents != null && contents.nonEmptyItems().iterator().hasNext();
    }

    public static boolean matchesSearch(ItemStack stack, @Nullable String query) {
        return ItemSearch.of(query).matches(stack);
    }

    public static boolean itemIdMatches(ItemStack stack, String lowerQuery) {
        return idMatches(TransactionItems.keyOf(stack), lowerQuery);
    }

    public static boolean idMatches(@Nullable String id, String query) {
        if (id == null || query == null || query.isBlank()) return false;
        return id.toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT));
    }

    public static void copyContainerContents(ItemStack stack, Container target, int slots) {
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents == null) return;
        NonNullList<ItemStack> list = NonNullList.withSize(slots, ItemStack.EMPTY);
        contents.copyInto(list);
        for (int i = 0; i < slots; i++) {
            target.setItem(i, list.get(i));
        }
    }
}

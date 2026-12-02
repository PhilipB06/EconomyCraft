package com.reazip.economycraft.util;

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
import net.minecraft.world.item.component.ItemLore;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

public final class ItemPickerUi {
    private ItemPickerUi() {}

    private static final int MAX_SEARCH_RESULTS = 450;

    public enum Source {
        INVENTORY,
        INVENTORY_AND_ALL
    }

    public record Choice(ItemStack prototype, int heldCount) {}

    public static void open(ServerPlayer player, Component title, Source source, @Nullable Predicate<ItemStack> filter,
                            BiConsumer<ServerPlayer, Choice> onPick, Consumer<ServerPlayer> onCancel) {
        open(player, title, source, filter, false, null, null, 0, onPick, onCancel);
    }

    public static void open(ServerPlayer player, Component title, Source source, @Nullable Predicate<ItemStack> filter,
                            Function<ItemStack, List<Component>> details,
                            BiConsumer<ServerPlayer, Choice> onPick, Consumer<ServerPlayer> onCancel) {
        open(player, title, source, filter, false, details, null, 0, onPick, onCancel);
    }

    public static void open(ServerPlayer player, Component title, Source source, @Nullable Predicate<ItemStack> filter,
                            boolean mainMenu, BiConsumer<ServerPlayer, Choice> onPick, Consumer<ServerPlayer> onCancel) {
        open(player, title, source, filter, mainMenu, null, null, 0, onPick, onCancel);
    }

    private static void open(ServerPlayer player, Component title, Source source, @Nullable Predicate<ItemStack> filter,
                             boolean mainMenu, @Nullable Function<ItemStack, List<Component>> details,
                             @Nullable String query, int page,
                             BiConsumer<ServerPlayer, Choice> onPick, Consumer<ServerPlayer> onCancel) {
        MenuUiSupport.openMenu(player, title, (id, inv) ->
                new PickerMenu(id, inv, player, title, source, filter, mainMenu, details, query, page, onPick, onCancel));
    }

    private static class PickerMenu extends CompatMenu {
        private final Component title;
        private final Source source;
        private final boolean mainMenu;
        @Nullable private final Function<ItemStack, List<Component>> details;
        @Nullable private final Predicate<ItemStack> filter;
        @Nullable private final String query;
        private final BiConsumer<ServerPlayer, Choice> onPick;
        private final Consumer<ServerPlayer> onCancel;
        private final ServerPlayer viewer;
        private final Translator t;
        private final SimpleContainer container;
        private final List<Choice> choices;
        private final int rows;
        private final int gridSlots;
        private final int nav;
        private int page;

        PickerMenu(int id, Inventory inv, ServerPlayer viewer, Component title, Source source,
                   @Nullable Predicate<ItemStack> filter, boolean mainMenu,
                   @Nullable Function<ItemStack, List<Component>> details, @Nullable String query, int page,
                   BiConsumer<ServerPlayer, Choice> onPick, Consumer<ServerPlayer> onCancel) {
            this(id, inv, viewer, title, source, filter, mainMenu, details, query, page, onPick, onCancel,
                    collect(viewer, source, filter, query));
        }

        private PickerMenu(int id, Inventory inv, ServerPlayer viewer, Component title, Source source,
                           @Nullable Predicate<ItemStack> filter, boolean mainMenu,
                           @Nullable Function<ItemStack, List<Component>> details, @Nullable String query, int page,
                           BiConsumer<ServerPlayer, Choice> onPick, Consumer<ServerPlayer> onCancel,
                           List<Choice> resolved) {
            super(MenuUiSupport.getMenuType(MenuUiSupport.requiredRows(resolved.size())), id);
            this.title = title;
            this.source = source;
            this.mainMenu = mainMenu;
            this.details = details;
            this.filter = filter;
            this.query = query;
            this.onPick = onPick;
            this.onCancel = onCancel;
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.choices = resolved;
            this.rows = MenuUiSupport.requiredRows(resolved.size());
            this.gridSlots = (rows - 1) * 9;
            this.nav = gridSlots;
            this.container = new SimpleContainer(rows * 9);
            this.page = Math.clamp(page, 0, Math.max(0, MenuUiSupport.totalPages(choices.size(), gridSlots) - 1));

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, rows * 9)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + rows * 18 + 14)) {
                this.addSlot(slot);
            }
            render();
        }

        private static List<Choice> collect(ServerPlayer player, Source source, @Nullable Predicate<ItemStack> filter,
                                            @Nullable String query) {
            List<Choice> out = new ArrayList<>();
            ItemSearch search = ItemSearch.of(query, player);
            Inventory inv = player.getInventory();
            for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
                addChoice(out, inv.getItem(i), filter, search);
            }
            addChoice(out, player.getOffhandItem(), filter, search);

            if (source == Source.INVENTORY_AND_ALL && query != null && !query.isBlank()) {
                for (Item item : ItemsCompat.allItems()) {
                    if (out.size() >= MAX_SEARCH_RESULTS) break;
                    ItemStack stack = new ItemStack(item);
                    if (filter != null && !filter.test(stack)) continue;
                    if (!search.matches(stack)) continue;
                    if (indexOf(out, stack) >= 0) continue;
                    out.add(new Choice(stack, 0));
                }
            }
            return out;
        }

        private static void addChoice(List<Choice> out, ItemStack stack, @Nullable Predicate<ItemStack> filter,
                                      ItemSearch search) {
            if (stack.isEmpty()) return;
            if (filter != null && !filter.test(stack)) return;
            if (!search.matches(stack)) return;

            ItemStack prototype = stack.copyWithCount(1);
            int existing = indexOf(out, prototype);
            if (existing >= 0) {
                Choice previous = out.get(existing);
                out.set(existing, new Choice(previous.prototype(), previous.heldCount() + stack.getCount()));
            } else {
                out.add(new Choice(prototype, stack.getCount()));
            }
        }

        private static int indexOf(List<Choice> list, ItemStack stack) {
            for (int i = 0; i < list.size(); i++) {
                if (ItemStack.isSameItemSameComponents(list.get(i).prototype(), stack)) return i;
            }
            return -1;
        }

        private boolean searching() {
            return query != null && !query.isBlank();
        }

        private void render() {
            container.clearContent();
            int start = page * gridSlots;
            int totalPages = MenuUiSupport.totalPages(choices.size(), gridSlots);

            for (int i = 0; i < gridSlots; i++) {
                int index = start + i;
                if (index >= choices.size()) break;

                Choice choice = choices.get(index);
                ItemStack display = choice.prototype().copy();
                List<Component> lore = new ArrayList<>();
                if (choice.heldCount() > 0) {
                    lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.picker.item.you_have"), String.valueOf(choice.heldCount()),
                            MenuUiSupport.LABEL_PRIMARY_COLOR));
                }
                if (details != null) lore.addAll(details.apply(choice.prototype()));
                lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), t.tr("economycraft.picker.item.choose"), MenuUiSupport.LABEL_SECONDARY_COLOR));
                display.set(DataComponents.LORE, new ItemLore(lore));
                container.setItem(i, display);
            }

            if (choices.isEmpty()) {
                container.setItem(Math.min(4, gridSlots - 1), searching()
                        ? MenuUiSupport.noMatches(t, query)
                        : MenuUiSupport.emptyState(t.tr("economycraft.picker.item.empty.name"), t.tr("economycraft.picker.item.empty.desc")));
            }

            if (mainMenu) {
                container.setItem(nav, MenuUiSupport.createBalanceItem(viewer));
                container.setItem(nav + 7, MenuUiSupport.mainMenuButton(t));
            } else {
                container.setItem(nav, MenuUiSupport.backButton(t));
            }

            if (page > 0) container.setItem(nav + 3, MenuUiSupport.prevPageButton(t));
            container.setItem(nav + 4, MenuUiSupport.pageIndicator(t, page, totalPages));
            if (start + gridSlots < choices.size()) container.setItem(nav + 5, MenuUiSupport.nextPageButton(t));

            container.setItem(nav + 1, MenuUiSupport.button(Items.BOOK, t.tr("economycraft.picker.item.help.name"), ChatFormatting.YELLOW,
                    MenuUiSupport.hint(t.tr("economycraft.picker.item.help.click")),
                    MenuUiSupport.hint(source == Source.INVENTORY_AND_ALL
                            ? t.tr("economycraft.picker.item.help.search_all")
                            : t.tr("economycraft.picker.item.help.inventory_only"))));

            container.setItem(nav + 8, searching()
                    ? MenuUiSupport.clearSearchButton(t, query)
                    : MenuUiSupport.searchButton(t, source == Source.INVENTORY_AND_ALL
                            ? t.tr("economycraft.picker.item.search.all")
                            : t.tr("economycraft.picker.item.search.inventory")));

            MenuUiSupport.fillFooter(container);
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= rows * 9) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            if (slot < gridSlots) {
                int index = page * gridSlots + slot;
                if (index < choices.size()) {
                    EconomySounds.click(viewer);
                    MenuUiSupport.close(viewer);
                    onPick.accept(viewer, choices.get(index));
                }
                return true;
            }

            if (slot == (mainMenu ? nav + 7 : nav)) {
                EconomySounds.click(viewer);
                MenuUiSupport.close(viewer);
                if (onCancel != null) onCancel.accept(viewer);
                return true;
            }
            if (slot == nav + 3 && page > 0) {
                EconomySounds.page(viewer);
                page--;
                render();
                return true;
            }
            if (slot == nav + 5 && (page + 1) * gridSlots < choices.size()) {
                EconomySounds.page(viewer);
                page++;
                render();
                return true;
            }
            if (slot == nav + 8) {
                EconomySounds.click(viewer);
                if (searching()) {
                    open(viewer, title, source, filter, mainMenu, details, null, 0, onPick, onCancel);
                } else {
                    TextInputUi.openSearch(viewer, t.tr("economycraft.picker.item.search.title"),
                            (p, q) -> open(p, title, source, filter, mainMenu, details, q, 0, onPick, onCancel));
                }
                return true;
            }
            return true;
        }
    }
}

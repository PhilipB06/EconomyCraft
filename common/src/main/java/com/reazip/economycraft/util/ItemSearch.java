package com.reazip.economycraft.util;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Map;

public final class ItemSearch {
    private final String query;
    private final @Nullable Map<String, String> names;

    private ItemSearch(@Nullable String query, @Nullable Map<String, String> names) {
        this.query = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        this.names = names;
    }

    public static ItemSearch of(@Nullable String query) {
        return new ItemSearch(query, null);
    }

    public static ItemSearch of(@Nullable String query, @Nullable ServerPlayer viewer) {
        if (query == null || query.isBlank() || viewer == null) return of(query);
        return new ItemSearch(query, LocalizedItemNames.names(viewer));
    }

    static ItemSearch withNames(@Nullable String query, @Nullable Map<String, String> names) {
        return new ItemSearch(query, names);
    }

    public boolean isEmpty() {
        return query.isEmpty();
    }

    public String query() {
        return query;
    }

    public boolean matchesText(@Nullable String text) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(query);
    }

    public boolean matches(ItemStack stack) {
        if (isEmpty()) return true;
        if (stackMatches(stack)) return true;
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents != null) {
            NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
            contents.copyInto(items);
            for (ItemStack inner : items) {
                if (!inner.isEmpty() && stackMatches(inner)) return true;
            }
        }
        return false;
    }

    public boolean matchesName(ItemStack stack) {
        return !isEmpty() && nameMatches(stack.getHoverName());
    }

    private boolean stackMatches(ItemStack stack) {
        if (nameMatches(stack.getHoverName())) return true;
        if (MenuUiSupport.idMatches(TransactionItems.keyOf(stack), query)) return true;
        return enchantmentsMatch(stack.get(DataComponents.ENCHANTMENTS))
                || enchantmentsMatch(stack.get(DataComponents.STORED_ENCHANTMENTS));
    }

    boolean nameMatches(Component name) {
        if (matchesText(name.getString())) return true;
        return names != null && matchesText(LocalizedItemNames.render(name, names));
    }

    private boolean enchantmentsMatch(@Nullable ItemEnchantments enchantments) {
        if (enchantments == null) return false;
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
            if (nameMatches(entry.getKey().value().description())) return true;
        }
        return false;
    }
}

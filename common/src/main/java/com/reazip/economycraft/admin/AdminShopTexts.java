package com.reazip.economycraft.admin;

import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Locale;

public final class AdminShopTexts {
    private AdminShopTexts() {}

    public static Component colorName(Translator t, ChatFormatting color) {
        return t.tr("economycraft.common.color." + color.name().toLowerCase(Locale.ROOT));
    }

    public static MutableComponent categoryDeleted(Translator t, String categoryName, int itemCount) {
        return t.plural("economycraft.admin.shop.category.deleted", itemCount, categoryName, itemCount);
    }
}

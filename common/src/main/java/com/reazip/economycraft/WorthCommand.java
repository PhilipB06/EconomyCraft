package com.reazip.economycraft;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.reazip.economycraft.PriceRegistry.PriceEntry;
import com.reazip.economycraft.shop.ShopDisplay;
import com.reazip.economycraft.util.ChatCompat;
import com.reazip.economycraft.util.ItemArgumentCompat;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class WorthCommand {
    private WorthCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> register(CommandBuildContext buildContext) {
        return literal("worth")
                .executes(WorthCommand::worthHand)
                .then(argument("item", ItemArgument.item(buildContext))
                        .executes(ctx -> worthItem(ctx.getSource(), ItemArgument.getItem(ctx, "item"), 1))
                        .then(argument("amount", IntegerArgumentType.integer(1))
                                .executes(ctx -> worthItem(ctx.getSource(), ItemArgument.getItem(ctx, "item"),
                                        IntegerArgumentType.getInteger(ctx, "amount")))));
    }

    private static int worthHand(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = getPlayer(source);
        if (player == null) return 0;

        ItemStack hand = player.getMainHandItem();
        if (hand.isEmpty()) {
            source.sendFailure(Translations.of(source).tr("economycraft.worth.error.empty_hand").withStyle(ChatFormatting.RED));
            return 0;
        }

        return showWorth(source, hand, 1);
    }

    private static int worthItem(CommandSourceStack source, ItemInput input, int amount) {
        Translator t = Translations.of(source);
        ItemStack stack;
        try {
            stack = ItemArgumentCompat.createItemStack(input, 1);
        } catch (CommandSyntaxException e) {
            source.sendFailure(t.tr("economycraft.command.error.invalid_item").withStyle(ChatFormatting.RED));
            return 0;
        }

        return showWorth(source, stack, amount);
    }

    public static int showWorth(CommandSourceStack source, ItemStack stack, int amount) {
        Translator t = Translations.of(source);
        Component itemName = Translations.itemName(stack);
        EconomyManager eco = EconomyCraft.getManager(source.getServer());
        PriceRegistry prices = eco.getPrices();
        PriceEntry entry = prices.resolve(stack);
        if (entry == null || (entry.unitBuy() <= 0 && entry.unitSell() <= 0)) {
            source.sendFailure(t.tr("economycraft.worth.error.no_price", itemName).withStyle(ChatFormatting.RED));
            return 0;
        }

        boolean buyable = prices.isBuyable(stack, entry);
        Long unitSell = prices.getUnitSell(stack, entry);
        Component msg = CommandTexts.worth(t, itemName, amount, buyable,
                buyable ? eco.getEffectiveBuyPrice(entry) : 0, unitSell == null ? 0 : unitSell);
        if (msg == null) {
            source.sendFailure(t.tr("economycraft.worth.error.amount_too_large").withStyle(ChatFormatting.RED));
            return 0;
        }

        ServerPlayer executor = tryGetPlayer(source);
        if (executor != null) {
            ChatCompat.sendPopup(executor, msg);
        } else {
            source.sendSuccess(() -> msg, false);
        }

        return 1;
    }

    @Nullable
    private static ServerPlayer getPlayer(CommandSourceStack source) {
        Translator t = Translations.of(source);
        try {
            return source.getPlayerOrException();
        } catch (Exception e) {
            source.sendFailure(t.tr("economycraft.command.error.players_only").withStyle(ChatFormatting.RED));
            return null;
        }
    }

    @Nullable
    private static ServerPlayer tryGetPlayer(CommandSourceStack source) {
        try {
            return source.getPlayerOrException();
        } catch (Exception e) {
            return null;
        }
    }
}

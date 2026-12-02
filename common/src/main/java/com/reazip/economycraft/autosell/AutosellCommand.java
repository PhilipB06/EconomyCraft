package com.reazip.economycraft.autosell;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.logging.LogUtils;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.sell.SellTexts;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

import static net.minecraft.commands.Commands.literal;

public final class AutosellCommand {
    private static final Logger LOGGER = LogUtils.getLogger();

    private AutosellCommand() {}

    public static LiteralArgumentBuilder<CommandSourceStack> register() {
        return literal("autosell").executes(AutosellCommand::openAutosellUi);
    }

    private static int openAutosellUi(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception e) {
            source.sendFailure(SellTexts.playersOnly(Translations.of(source)));
            return 0;
        }

        try {
            AutosellUi.open(player, EconomyCraft.getManager(source.getServer()), false);
            return 1;
        } catch (Exception e) {
            LOGGER.error("[EconomyCraft] Failed to open /autosell for {}", player.getDisplayName().getString(), e);
            source.sendFailure(AutosellTexts.openFailed(Translations.of(source)));
            return 0;
        }
    }
}

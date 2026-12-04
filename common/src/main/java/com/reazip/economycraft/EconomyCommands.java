package com.reazip.economycraft;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.logging.LogUtils;
import com.reazip.economycraft.admin.AdminUi;
import com.reazip.economycraft.util.AsyncFileWriter;
import com.reazip.economycraft.util.ChatCompat;
import com.reazip.economycraft.util.EconomyPaths;
import com.reazip.economycraft.util.EconomySounds;
import com.reazip.economycraft.util.ExpirationUtil;
import com.reazip.economycraft.util.EconomyPermissions;
import com.reazip.economycraft.util.EconomyPermissions.Nodes;
import com.reazip.economycraft.util.IdentityCompat;
import com.reazip.economycraft.util.ItemArgumentCompat;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

import java.util.*;

import java.util.concurrent.CompletableFuture;
import com.reazip.economycraft.auction.AuctionListing;
import com.reazip.economycraft.auction.AuctionManager;
import com.reazip.economycraft.auction.AuctionUi;
import com.reazip.economycraft.autosell.AutosellCommand;
import com.reazip.economycraft.autosell.AutosellManager;
import com.reazip.economycraft.shop.ShopUi;
import com.reazip.economycraft.orders.OrderFulfillment;
import com.reazip.economycraft.orders.OrderManager;
import com.reazip.economycraft.orders.OrderRequest;
import com.reazip.economycraft.orders.OrdersUi;
import net.minecraft.world.item.ItemStack;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import org.jetbrains.annotations.Nullable;

public final class EconomyCommands {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext buildContext,
                                Commands.CommandSelection selection) {
        dispatcher.register(buildRoot(
                buildContext,
                selection,
                buildAddMoney(),
                buildSetMoney(),
                buildRemoveMoney(),
                buildRemovePlayer()
        ));

        dispatcher.register(withCommandPermission(
                buildBalance().requires(s -> EconomyConfig.get().commands.standalone), Nodes.COMMAND_BALANCE));
        dispatcher.register(withCommandPermission(
                buildPay().requires(s -> EconomyConfig.get().commands.standalone), Nodes.COMMAND_PAY));
        dispatcher.register(withCommandPermission(
                SellCommand.register().requires(s -> EconomyConfig.get().commands.standalone && EconomyConfig.get().selling.enabled),
                Nodes.COMMAND_SELL));
        dispatcher.register(withCommandPermission(
                AutosellCommand.register().requires(s -> EconomyConfig.get().commands.standalone && AutosellManager.isAvailable()),
                Nodes.COMMAND_AUTOSELL));
        registerStandalone(dispatcher, buildAuction("ah"), Nodes.COMMAND_AUCTION);
        registerStandalone(dispatcher, buildAuction("auction"), Nodes.COMMAND_AUCTION);
        registerStandalone(dispatcher, buildShop(), Nodes.COMMAND_SHOP);
        dispatcher.register(withCommandPermission(
                buildOrders(buildContext).requires(s -> EconomyConfig.get().commands.standalone), Nodes.COMMAND_ORDERS));
        dispatcher.register(withCommandPermission(
                buildDeliveries().requires(s -> EconomyConfig.get().commands.standalone), Nodes.COMMAND_DELIVERIES));
        dispatcher.register(withCommandPermission(
                buildDaily().requires(s -> EconomyConfig.get().commands.standalone), Nodes.COMMAND_DAILY));
        dispatcher.register(withCommandPermission(
                buildTransactions().requires(s -> EconomyConfig.get().commands.standalone), Nodes.COMMAND_TRANSACTIONS));
        dispatcher.register(withCommandPermission(
                WorthCommand.register(buildContext).requires(s ->
                        EconomyConfig.get().commands.standalone && EconomyConfig.get().selling.worthEnabled),
                Nodes.COMMAND_WORTH));

        dispatcher.register(
                buildAddMoney().requires(src ->
                        EconomyPermissions.checkAdmin(src, Nodes.ADMIN_PLAYERS)
                                && EconomyConfig.get().commands.standaloneAdmin
                )
        );

        dispatcher.register(
                buildSetMoney().requires(src ->
                        EconomyPermissions.checkAdmin(src, Nodes.ADMIN_PLAYERS)
                                && EconomyConfig.get().commands.standaloneAdmin
                )
        );

        dispatcher.register(
                buildRemoveMoney().requires(src ->
                        EconomyPermissions.checkAdmin(src, Nodes.ADMIN_PLAYERS)
                                && EconomyConfig.get().commands.standaloneAdmin
                )
        );

        dispatcher.register(
                buildRemovePlayer().requires(src ->
                        EconomyPermissions.checkAdmin(src, Nodes.ADMIN_PLAYERS)
                                && EconomyConfig.get().commands.standaloneAdmin
                )
        );

    }

    private static void registerStandalone(CommandDispatcher<CommandSourceStack> dispatcher,
                                           LiteralArgumentBuilder<CommandSourceStack> command, String node) {
        withCommandPermission(command, node);
        command.requires(command.getRequirement().and(src -> EconomyConfig.get().commands.standalone));
        dispatcher.register(command);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> withCommandPermission(
            LiteralArgumentBuilder<CommandSourceStack> command, String node) {
        command.requires(command.getRequirement().and(src -> EconomyPermissions.checkCommand(src, node)));
        return command;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildRoot(
            CommandBuildContext buildContext,
            Commands.CommandSelection selection,
            LiteralArgumentBuilder<CommandSourceStack> addMoney,
            LiteralArgumentBuilder<CommandSourceStack> setMoney,
            LiteralArgumentBuilder<CommandSourceStack> removeMoney,
            LiteralArgumentBuilder<CommandSourceStack> removePlayer
    ) {
        LiteralArgumentBuilder<CommandSourceStack> root = literal("eco");

        root.executes(ctx -> openHub(ctx.getSource()));
        root.then(literal("menu")
                .requires(src -> EconomyPermissions.checkCommand(src, Nodes.COMMAND_MENU))
                .executes(ctx -> openHub(ctx.getSource())));
        root.then(literal("admin").requires(EconomyPermissions::hasAnyAdmin)
                .executes(ctx -> openAdmin(ctx.getSource())));

        root.then(withCommandPermission(buildBalance(), Nodes.COMMAND_BALANCE));
        root.then(withCommandPermission(buildPay(), Nodes.COMMAND_PAY));
        root.then(withCommandPermission(
                SellCommand.register().requires(s -> EconomyConfig.get().selling.enabled), Nodes.COMMAND_SELL));
        root.then(withCommandPermission(
                AutosellCommand.register().requires(s -> AutosellManager.isAvailable()), Nodes.COMMAND_AUTOSELL));
        root.then(withCommandPermission(buildAuction("ah"), Nodes.COMMAND_AUCTION));
        root.then(withCommandPermission(buildAuction("auction"), Nodes.COMMAND_AUCTION));
        root.then(withCommandPermission(buildShop(), Nodes.COMMAND_SHOP));
        root.then(withCommandPermission(buildOrders(buildContext), Nodes.COMMAND_ORDERS));
        root.then(withCommandPermission(buildDeliveries(), Nodes.COMMAND_DELIVERIES));
        root.then(withCommandPermission(buildDaily(), Nodes.COMMAND_DAILY));
        root.then(withCommandPermission(buildTransactions(), Nodes.COMMAND_TRANSACTIONS));
        root.then(withCommandPermission(
                WorthCommand.register(buildContext).requires(s -> EconomyConfig.get().selling.worthEnabled), Nodes.COMMAND_WORTH));

        root.then(addMoney);
        root.then(setMoney);
        root.then(removeMoney);
        root.then(removePlayer);

        if (selection != Commands.CommandSelection.DEDICATED) {
            root.then(literal("import")
                    .requires(s -> EconomyCraft.canImportSharedFolder())
                    .executes(ctx -> importSharedFolder(ctx.getSource())));
        }

        return root;
    }

    private static int importSharedFolder(CommandSourceStack source) {
        Translator t = Translations.of(source);
        MinecraftServer server = source.getServer();

        if (!EconomyPaths.hasSharedFolder(server)) {
            source.sendFailure(t.tr("economycraft.command.import.nothing").withStyle(ChatFormatting.RED));
            return 0;
        }

        AsyncFileWriter.flush();

        if (!EconomyPaths.importSharedFolder(server)) {
            source.sendFailure(t.tr("economycraft.command.import.failed")
                    .withStyle(ChatFormatting.RED));
            return 0;
        }

        EconomyCraft.reloadFromDisk(server);
        resyncCommands(server);

        source.sendSuccess(() -> t.tr("economycraft.command.import.done")
                .withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    public static void resyncCommands(MinecraftServer server) {
        if (server == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            server.getCommands().sendCommands(player);
        }
    }

    private static int openHub(CommandSourceStack source) {
        Translator t = Translations.of(source);
        ServerPlayer player = tryGetPlayer(source);
        if (player == null) {
            source.sendFailure(t.tr("economycraft.command.error.players_only_menu").withStyle(ChatFormatting.RED));
            return 0;
        }
        if (!EconomyPermissions.checkCommand(source, Nodes.COMMAND_MENU)) {
            source.sendFailure(t.tr("economycraft.common.error.no_permission").withStyle(ChatFormatting.RED));
            return 0;
        }
        try {
            HubUi.open(player);
            return 1;
        } catch (Exception e) {
            LOGGER.error("[EconomyCraft] Failed to open the menu for {}", player.getDisplayName().getString(), e);
            source.sendFailure(t.tr("economycraft.command.menu.open_failed"));
            return 0;
        }
    }

    private static int openAdmin(CommandSourceStack source) {
        Translator t = Translations.of(source);
        ServerPlayer player = tryGetPlayer(source);
        if (player == null) {
            source.sendFailure(t.tr("economycraft.command.error.players_only_admin_menu").withStyle(ChatFormatting.RED));
            return 0;
        }
        try {
            AdminUi.open(player, EconomyCraft.getManager(source.getServer()));
            return 1;
        } catch (Exception e) {
            LOGGER.error("[EconomyCraft] Failed to open the admin menu for {}", player.getDisplayName().getString(), e);
            source.sendFailure(t.tr("economycraft.command.admin.open_failed"));
            return 0;
        }
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildBalance() {
        return literal("bal")
                .executes(ctx -> showBalance(IdentityCompat.of(ctx.getSource().getPlayerOrException()), ctx.getSource()))
                .then(argument("target", StringArgumentType.word())
                        .suggests((ctx, builder) -> suggestPlayers(ctx.getSource(), builder))
                        .executes(ctx -> showBalance(StringArgumentType.getString(ctx, "target"), ctx.getSource())));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildPay() {
        String payUsage = "/pay <player> <amount>";
        return literal("pay")
                .executes(ctx -> usage(ctx.getSource(), payUsage))
                .then(argument("player", StringArgumentType.word())
                        .suggests((ctx, builder) -> suggestPlayers(ctx.getSource(), builder))
                        .executes(ctx -> usage(ctx.getSource(), payUsage))
                        .then(argument("amount", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    Long amount = parseAmount(ctx.getSource(), StringArgumentType.getString(ctx, "amount"), 1, EconomyManager.maxBalance());
                                    if (amount == null) return 0;
                                    return pay(ctx.getSource().getPlayerOrException(),
                                            StringArgumentType.getString(ctx, "player"),
                                            amount, ctx.getSource());
                                })));
    }

    private static int usage(CommandSourceStack source, String usage) {
        Translator t = Translations.of(source);
        source.sendFailure(t.tr("economycraft.command.usage", usage).withStyle(ChatFormatting.RED));
        return 0;
    }

    private static @Nullable Long parseAmount(CommandSourceStack source, String raw, long min, long max) {
        Translator t = Translations.of(source);
        Long amount = EconomyCraft.parseMoneyShort(raw);
        if (amount == null) {
            source.sendFailure(t.tr("economycraft.command.error.invalid_amount", raw)
                    .withStyle(ChatFormatting.RED));
            return null;
        }
        if (amount < min || amount > max) {
            source.sendFailure(t.tr("economycraft.command.error.amount_range", min, max)
                    .withStyle(ChatFormatting.RED));
            return null;
        }
        return amount;
    }

    private static int showBalance(IdentityCompat.PlayerRef target, CommandSourceStack source) {
        Translator t = Translations.of(source);
        EconomyManager manager = EconomyCraft.getManager(source.getServer());
        Long bal = manager.getBalance(target.id(), false);
        if (bal == null) {
            source.sendFailure(t.tr("economycraft.command.error.unknown_player").withStyle(ChatFormatting.RED));
            return 0;
        }

        ServerPlayer executor = tryGetPlayer(source);

        Component msg;
        if (executor != null && executor.getUUID().equals(target.id())) {
            msg = t.tr("economycraft.command.balance.self", EconomyCraft.formatMoneyChat(bal))
                    .withStyle(ChatFormatting.YELLOW);
        } else {
            msg = t.tr("economycraft.command.balance.of_player", target.name(), EconomyCraft.formatMoneyChat(bal))
                    .withStyle(ChatFormatting.YELLOW);
        }

        popup(source, executor, msg);

        return 1;
    }

    private static int showBalance(String targetName, CommandSourceStack source) {
        Translator t = Translations.of(source);
        EconomyManager manager = EconomyCraft.getManager(source.getServer());
        UUID targetId = manager.tryResolveUuidByName(targetName);
        if (targetId == null) {
            source.sendFailure(t.tr("economycraft.command.error.unknown_player").withStyle(ChatFormatting.RED));
            return 0;
        }
        if (manager.getBalance(targetId, false) == null) {
            source.sendFailure(t.tr("economycraft.command.error.unknown_player").withStyle(ChatFormatting.RED));
            return 0;
        }

        String resolvedName = manager.getBestName(targetId);
        return showBalance(new IdentityCompat.PlayerRef(targetId,
                resolvedName == null || resolvedName.isBlank() ? targetName : resolvedName), source);
    }

    private static int pay(ServerPlayer from, String target, long amount, CommandSourceStack source) {
        Translator t = Translations.of(source);
        var server = source.getServer();
        EconomyManager manager = EconomyCraft.getManager(server);

        ServerPlayer toOnline = server.getPlayerList().getPlayerByName(target);
        UUID toId = (toOnline != null) ? toOnline.getUUID() : null;

        if (toId == null) {
            try { toId = UUID.fromString(target); } catch (IllegalArgumentException ignored) {}
        }

        if (toId == null) {
            toId = manager.tryResolveUuidByName(target);
        }

        if (toId == null) {
            EconomySounds.failure(from);
            source.sendFailure(t.tr("economycraft.command.error.unknown_player").withStyle(ChatFormatting.RED));
            return 0;
        }

        if (from.getUUID().equals(toId)) {
            EconomySounds.failure(from);
            source.sendFailure(t.tr("economycraft.command.pay.error.self").withStyle(ChatFormatting.RED));
            return 0;
        }

        if (manager.getBalance(toId, false) == null) {
            EconomySounds.failure(from);
            source.sendFailure(t.tr("economycraft.command.error.unknown_player").withStyle(ChatFormatting.RED));
            return 0;
        }

        String displayName = toOnline != null ? IdentityCompat.of(toOnline).name() : manager.getBestName(toId);
        if (displayName == null || displayName.isBlank()) {
            EconomySounds.failure(from);
            source.sendFailure(t.tr("economycraft.command.error.unknown_player").withStyle(ChatFormatting.RED));
            return 0;
        }

        var payment = manager.pay(from.getUUID(), toId, amount, EconomySources.PLAYER_PAYMENT);
        if (payment.successful()) {

            ServerPlayer executor = tryGetPlayer(source);
            if (executor != null) EconomySounds.success(executor);

            Component msg = t.tr("economycraft.pay.sent", EconomyCraft.formatMoneyChat(amount), displayName)
                    .withStyle(ChatFormatting.GREEN);

            popup(source, executor, msg);

            if (toOnline != null) {
                EconomySounds.moneyReceived(toOnline);
                ChatCompat.sendPopup(toOnline,
                        Translations.of(toOnline).tr("economycraft.pay.received", from.getName().getString(), EconomyCraft.formatMoneyChat(amount))
                                .withStyle(ChatFormatting.GREEN)
                );
            }
        } else {
            EconomySounds.failure(from);
            Component message = payment.status() == com.reazip.economycraft.api.v1.BalanceMutationStatus.MAX_BALANCE_EXCEEDED
                    ? t.tr("economycraft.command.pay.error.max_balance")
                    : t.tr("economycraft.command.pay.error.not_enough");
            source.sendFailure(message.copy().withStyle(ChatFormatting.RED));
        }
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildAddMoney() {
        return literal("addmoney").requires(src -> EconomyPermissions.checkAdmin(src, Nodes.ADMIN_PLAYERS))
                .then(argument("targets", GameProfileArgument.gameProfile())
                        .then(argument("amount", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    Long amount = parseAmount(ctx.getSource(), StringArgumentType.getString(ctx, "amount"), 1, EconomyManager.maxBalance());
                                    if (amount == null) return 0;
                                    return addMoney(
                                            IdentityCompat.getArgAsPlayerRefs(ctx, "targets"),
                                            amount,
                                            ctx.getSource());
                                })));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSetMoney() {
        return literal("setmoney").requires(src -> EconomyPermissions.checkAdmin(src, Nodes.ADMIN_PLAYERS))
                .then(argument("targets", GameProfileArgument.gameProfile())
                        .then(argument("amount", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    Long amount = parseAmount(ctx.getSource(), StringArgumentType.getString(ctx, "amount"), 0, EconomyManager.maxBalance());
                                    if (amount == null) return 0;
                                    return setMoney(
                                            IdentityCompat.getArgAsPlayerRefs(ctx, "targets"),
                                            amount,
                                            ctx.getSource());
                                })));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildRemoveMoney() {
        return literal("removemoney").requires(src -> EconomyPermissions.checkAdmin(src, Nodes.ADMIN_PLAYERS))
                .then(argument("targets", GameProfileArgument.gameProfile())
                        .executes(ctx -> removeMoney(
                                IdentityCompat.getArgAsPlayerRefs(ctx, "targets"),
                                null,
                                ctx.getSource()))
                        .then(argument("amount", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    Long amount = parseAmount(ctx.getSource(), StringArgumentType.getString(ctx, "amount"), 1, EconomyManager.maxBalance());
                                    if (amount == null) return 0;
                                    return removeMoney(
                                            IdentityCompat.getArgAsPlayerRefs(ctx, "targets"),
                                            amount,
                                            ctx.getSource());
                                })));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildRemovePlayer() {
        return literal("removeplayer").requires(src -> EconomyPermissions.checkAdmin(src, Nodes.ADMIN_PLAYERS))
                .then(argument("targets", GameProfileArgument.gameProfile())
                        .executes(ctx -> removePlayers(
                                IdentityCompat.getArgAsPlayerRefs(ctx, "targets"),
                                ctx.getSource())));
    }

    private static int addMoney(Collection<IdentityCompat.PlayerRef> profiles, long amount, CommandSourceStack source) {
        Translator t = Translations.of(source);
        if (profiles.isEmpty()) {
            source.sendFailure(t.tr("economycraft.command.error.no_targets").withStyle(ChatFormatting.RED));
            return 0;
        }

        EconomyManager manager = EconomyCraft.getManager(source.getServer());
        ServerPlayer executor = tryGetPlayer(source);

        if (profiles.size() == 1) {
            var p = profiles.iterator().next();
            var result = manager.addMoney(p.id(), amount, EconomySources.ADMIN_ADD);
            if (!result.successful()) {
                source.sendFailure(t.tr("economycraft.command.addmoney.error.max_balance")
                        .withStyle(ChatFormatting.RED));
                return 0;
            }

            Component msg = t.tr("economycraft.command.addmoney.single", EconomyCraft.formatMoneyChat(amount), p.name())
                    .withStyle(ChatFormatting.GREEN);

            reply(source, executor, msg, true);

            return 1;
        }

        int count = 0;
        for (var p : profiles) {
            if (manager.addMoney(p.id(), amount, EconomySources.ADMIN_ADD).successful()) count++;
        }

        if (count == 0) {
            source.sendFailure(t.tr("economycraft.command.addmoney.error.all_max")
                    .withStyle(ChatFormatting.RED));
            return 0;
        }

        Component msg = CommandTexts.addedMany(t, amount, count);

        reply(source, executor, msg, true);

        return count;
    }

    private static int setMoney(Collection<IdentityCompat.PlayerRef> profiles, long amount, CommandSourceStack source) {
        Translator t = Translations.of(source);
        if (profiles.isEmpty()) {
            source.sendFailure(t.tr("economycraft.command.error.no_targets").withStyle(ChatFormatting.RED));
            return 0;
        }

        EconomyManager manager = EconomyCraft.getManager(source.getServer());
        ServerPlayer executor = tryGetPlayer(source);

        if (profiles.size() == 1) {
            var p = profiles.iterator().next();
            manager.setMoney(p.id(), amount, EconomySources.ADMIN_SET);

            Component msg = t.tr("economycraft.command.setmoney.single", p.name(), EconomyCraft.formatMoneyChat(amount))
                    .withStyle(ChatFormatting.GREEN);

            reply(source, executor, msg, true);

            return 1;
        }

        for (var p : profiles) {
            manager.setMoney(p.id(), amount, EconomySources.ADMIN_SET);
        }

        int count = profiles.size();

        Component msg = CommandTexts.setMany(t, amount, count);

        reply(source, executor, msg, true);

        return count;
    }

    private static int removeMoney(Collection<IdentityCompat.PlayerRef> profiles, Long amount, CommandSourceStack source) {
        Translator t = Translations.of(source);
        if (profiles.isEmpty()) {
            source.sendFailure(t.tr("economycraft.command.error.no_targets").withStyle(ChatFormatting.RED));
            return 0;
        }

        EconomyManager manager = EconomyCraft.getManager(source.getServer());
        ServerPlayer executor = tryGetPlayer(source);

        int success = 0;

        if (profiles.size() == 1) {
            var p = profiles.iterator().next();
            UUID id = p.id();

            if (amount == null) {
                if (manager.getBalance(id, false) == null) {
                    source.sendFailure(t.tr("economycraft.command.removemoney.error.unknown", p.name())
                            .withStyle(ChatFormatting.RED));
                    return 1;
                }
                manager.setMoney(id, 0L, EconomySources.ADMIN_REMOVE);
                Component msg = t.tr("economycraft.command.removemoney.all_single", p.name())
                        .withStyle(ChatFormatting.GREEN);
                reply(source, executor, msg, true);
                return 1;
            }

            if (!manager.removeMoney(id, amount, EconomySources.ADMIN_REMOVE).successful()) {
                source.sendFailure(t.tr("economycraft.command.removemoney.error.insufficient", EconomyCraft.formatMoneyChat(amount), p.name())
                        .withStyle(ChatFormatting.RED));
                return 1;
            }

            Component msg = t.tr("economycraft.command.removemoney.single", EconomyCraft.formatMoneyChat(amount), p.name())
                    .withStyle(ChatFormatting.GREEN);
            reply(source, executor, msg, true);
            return 1;
        }

        for (var p : profiles) {
            UUID id = p.id();
            if (amount == null) {
                if (manager.getBalance(id, false) == null) {
                    source.sendFailure(t.tr("economycraft.command.removemoney.error.unknown", p.name())
                            .withStyle(ChatFormatting.RED));
                    continue;
                }
                manager.setMoney(id, 0L, EconomySources.ADMIN_REMOVE);
                success++;
            } else {
                if (manager.removeMoney(id, amount, EconomySources.ADMIN_REMOVE).successful()) {
                    success++;
                } else {
                    source.sendFailure(t.tr("economycraft.command.removemoney.error.insufficient", EconomyCraft.formatMoneyChat(amount), p.name())
                            .withStyle(ChatFormatting.RED));
                }
            }
        }

        if (success > 0) {
            Component msg;
            if (amount == null) {
                msg = CommandTexts.removedAllMany(t, success);
            } else {
                msg = CommandTexts.removedMany(t, amount, success);
            }
            reply(source, executor, msg, true);
        }

        return profiles.size();
    }

    private static int removePlayers(Collection<IdentityCompat.PlayerRef> profiles, CommandSourceStack source) {
        Translator t = Translations.of(source);
        if (profiles.isEmpty()) {
            source.sendFailure(t.tr("economycraft.command.error.no_targets").withStyle(ChatFormatting.RED));
            return 0;
        }

        EconomyManager manager = EconomyCraft.getManager(source.getServer());
        ServerPlayer executor = tryGetPlayer(source);

        if (profiles.size() == 1) {
            var p = profiles.iterator().next();
            manager.removePlayer(p.id());

            Component msg = t.tr("economycraft.command.removeplayer.single", p.name())
                    .withStyle(ChatFormatting.GREEN);

            reply(source, executor, msg, true);

            return 1;
        }

        for (var p : profiles) {
            manager.removePlayer(p.id());
        }

        int count = profiles.size();

        Component msg = CommandTexts.removedPlayers(t, count);

        reply(source, executor, msg, true);

        return count;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildAuction(String command) {
        return literal(command)
                .requires(src -> EconomyConfig.get().auction.enabled)
                .executes(ctx -> openAuction(ctx.getSource().getPlayerOrException(), ctx.getSource()))
                .then(literal("list")
                        .executes(ctx -> usage(ctx.getSource(), "/" + command + " list <price> [<amount>]"))
                        .then(argument("price", LongArgumentType.longArg(1))
                                .executes(ctx -> listAuctionItem(ctx.getSource().getPlayerOrException(),
                                         LongArgumentType.getLong(ctx, "price"), -1,
                                         ctx.getSource()))
                                .then(argument("amount", IntegerArgumentType.integer(1))
                                        .executes(ctx -> listAuctionItem(ctx.getSource().getPlayerOrException(),
                                                 LongArgumentType.getLong(ctx, "price"),
                                                 IntegerArgumentType.getInteger(ctx, "amount"),
                                                 ctx.getSource())))))
                .then(literal("search")
                        .executes(ctx -> usage(ctx.getSource(), "/" + command + " search <query>"))
                        .then(argument("query", StringArgumentType.greedyString())
                                .executes(ctx -> searchAuction(ctx.getSource().getPlayerOrException(),
                                         StringArgumentType.getString(ctx, "query"),
                                         ctx.getSource()))));
    }

    private static int openAuction(ServerPlayer player, CommandSourceStack source) {
        Translator t = Translations.of(source);
        if (!EconomyConfig.get().auction.enabled) {
            source.sendFailure(t.tr("economycraft.auction.error.disabled").withStyle(ChatFormatting.RED));
            return 0;
        }
        try {
            AuctionUi.open(player, EconomyCraft.getManager(source.getServer()).getAuctions());
            return 1;
        } catch (Exception e) {
            LOGGER.error("[EconomyCraft] Failed to open the auction house for {}", player.getDisplayName().getString(), e);
            source.sendFailure(t.tr("economycraft.command.auction.open_failed"));
            return 0;
        }
    }

    private static int searchAuction(ServerPlayer player, String query, CommandSourceStack source) {
        Translator t = Translations.of(source);
        if (!EconomyConfig.get().auction.enabled) {
            source.sendFailure(t.tr("economycraft.auction.error.disabled").withStyle(ChatFormatting.RED));
            return 0;
        }
        try {
            AuctionUi.openSearch(player, EconomyCraft.getManager(source.getServer()).getAuctions(), query);
            return 1;
        } catch (Exception e) {
            LOGGER.error("[EconomyCraft] Failed to search the auction house for {}", player.getDisplayName().getString(), e);
            source.sendFailure(t.tr("economycraft.command.auction.open_failed"));
            return 0;
        }
    }

    private static int listAuctionItem(ServerPlayer player, long price, int amount, CommandSourceStack source) {
        Translator t = Translations.of(source);
        if (!EconomyConfig.get().auction.enabled) {
            EconomySounds.failure(player);
            source.sendFailure(t.tr("economycraft.auction.error.disabled").withStyle(ChatFormatting.RED));
            return 0;
        }
        if (price > EconomyManager.maxBalance()) {
            EconomySounds.failure(player);
            source.sendFailure(t.tr("economycraft.command.error.price_too_high", EconomyCraft.formatMoneyChat(EconomyManager.maxBalance())).withStyle(ChatFormatting.RED));
            return 0;
        }
        ItemStack hand = player.getMainHandItem();
        if (hand.isEmpty()) {
            EconomySounds.failure(player);
            source.sendFailure(t.tr("economycraft.command.auction.error.empty_hand").withStyle(ChatFormatting.RED));
            return 0;
        }

        int count = amount > 0 ? amount : Math.min(hand.getCount(), hand.getMaxStackSize());
        if (count > hand.getCount()) {
            EconomySounds.failure(player);
            source.sendFailure(t.tr("economycraft.command.auction.error.only_have", hand.getCount()).withStyle(ChatFormatting.RED));
            return 0;
        }

        AuctionManager auctions = EconomyCraft.getManager(source.getServer()).getAuctions();
        if (auctions.hasReachedLimit(player.getUUID())) {
            EconomySounds.failure(player);
            source.sendFailure(t.tr("economycraft.auction.error.limit_reached", auctions.getEffectiveLimit(player.getUUID())).withStyle(ChatFormatting.RED));
            return 0;
        }
        AuctionListing listing = new AuctionListing();
        listing.seller = player.getUUID();
        listing.price = price;
        listing.item = hand.copyWithCount(count);
        listing.createdAt = System.currentTimeMillis();
        listing.expiresAt = ExpirationUtil.expiresAt(listing.createdAt, EconomyConfig.get().auction.expirationHours);
        hand.shrink(count);
        auctions.addListing(listing);

        EconomySounds.success(player);
        ChatCompat.sendPopup(player, CommandTexts.listedItem(t, price));

        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildShop() {
        return literal("shop")
                .requires(src -> EconomyConfig.get().shop.enabled)
                .executes(ctx -> openShop(ctx.getSource().getPlayerOrException(), ctx.getSource(), null))
                .then(argument("category", StringArgumentType.greedyString())
                        .suggests((ctx, builder) -> suggestShopCategories(ctx.getSource(), builder))
                        .executes(ctx -> openShop(
                                ctx.getSource().getPlayerOrException(),
                                ctx.getSource(),
                                StringArgumentType.getString(ctx, "category")
                        )))
                .then(literal("search")
                        .executes(ctx -> usage(ctx.getSource(), "/shop search <query>"))
                        .then(argument("query", StringArgumentType.greedyString())
                                .executes(ctx -> searchShop(ctx.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(ctx, "query"),
                                        ctx.getSource()))));
    }

    private static int openShop(ServerPlayer player, CommandSourceStack source, @Nullable String category) {
        Translator t = Translations.of(source);
        if (!EconomyConfig.get().shop.enabled) {
            source.sendFailure(t.tr("economycraft.shop.error.disabled").withStyle(ChatFormatting.RED));
            return 0;
        }
        EconomyManager manager = EconomyCraft.getManager(source.getServer());
        try {
            ShopUi.open(player, manager, category);
            return 1;
        } catch (Exception e) {
            LOGGER.error("[EconomyCraft] Failed to open /shop for {} (category={})",
                    player.getDisplayName().getString(), category, e);
            source.sendFailure(t.tr("economycraft.command.shop.open_failed"));
            return 0;
        }
    }

    private static int searchShop(ServerPlayer player, String query, CommandSourceStack source) {
        Translator t = Translations.of(source);
        if (!EconomyConfig.get().shop.enabled) {
            source.sendFailure(t.tr("economycraft.shop.error.disabled").withStyle(ChatFormatting.RED));
            return 0;
        }
        try {
            ShopUi.openSearch(player, EconomyCraft.getManager(source.getServer()), query);
            return 1;
        } catch (Exception e) {
            LOGGER.error("[EconomyCraft] Failed to search /shop for {}", player.getDisplayName().getString(), e);
            source.sendFailure(t.tr("economycraft.command.shop.open_failed"));
            return 0;
        }
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildOrders(CommandBuildContext buildContext) {
        String requestUsage = "/orders request <item> <amount> <price>";
        return literal("orders")
                .executes(ctx -> openOrders(ctx.getSource().getPlayerOrException(), ctx.getSource()))
                .then(literal("request")
                        .requires(src -> EconomyConfig.get().orders.enabled)
                        .executes(ctx -> usage(ctx.getSource(), requestUsage))
                        .then(argument("item", ItemArgument.item(buildContext))
                                .executes(ctx -> usage(ctx.getSource(), requestUsage))
                                .then(argument("amount", IntegerArgumentType.integer(1))
                                        .executes(ctx -> usage(ctx.getSource(), requestUsage))
                                        .then(argument("price", LongArgumentType.longArg(1))
                                                .executes(ctx -> requestItem(ctx.getSource().getPlayerOrException(),
                                                        ItemArgument.getItem(ctx, "item"),
                                                        IntegerArgumentType.getInteger(ctx, "amount"),
                                                        LongArgumentType.getLong(ctx, "price"),
                                                        ctx.getSource()))))))
                .then(literal("search")
                        .requires(src -> EconomyConfig.get().orders.enabled)
                        .executes(ctx -> usage(ctx.getSource(), "/orders search <query>"))
                        .then(argument("query", StringArgumentType.greedyString())
                                .executes(ctx -> searchOrders(ctx.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(ctx, "query"),
                                        ctx.getSource()))));
    }

    private static int openOrders(ServerPlayer player, CommandSourceStack source) {
        Translator t = Translations.of(source);
        if (!EconomyConfig.get().orders.enabled) {
            source.sendFailure(t.tr("economycraft.orders.error.disabled").withStyle(ChatFormatting.RED));
            return 0;
        }
        try {
            OrdersUi.open(player, EconomyCraft.getManager(source.getServer()));
            return 1;
        } catch (Exception e) {
            LOGGER.error("[EconomyCraft] Failed to open /orders for {}", player.getDisplayName().getString(), e);
            source.sendFailure(t.tr("economycraft.command.orders.open_failed"));
            return 0;
        }
    }

    private static int requestItem(ServerPlayer player, ItemInput input, int amount, long price, CommandSourceStack source) {
        Translator t = Translations.of(source);
        if (price > EconomyManager.maxBalance()) {
            EconomySounds.failure(player);
            source.sendFailure(t.tr("economycraft.command.error.price_too_high", EconomyCraft.formatMoneyChat(EconomyManager.maxBalance())).withStyle(ChatFormatting.RED));
            return 0;
        }
        ItemStack item;
        try {
            item = ItemArgumentCompat.createItemStack(input, 1);
        } catch (CommandSyntaxException e) {
            EconomySounds.failure(player);
            source.sendFailure(t.tr("economycraft.command.error.invalid_item").withStyle(ChatFormatting.RED));
            return 0;
        }
        EconomyManager eco = EconomyCraft.getManager(source.getServer());
        OrderManager orders = eco.getOrders();
        if (orders.hasReachedLimit(player.getUUID())) {
            EconomySounds.failure(player);
            source.sendFailure(t.tr("economycraft.orders.error.limit_reached", orders.getEffectiveLimit(player.getUUID())).withStyle(ChatFormatting.RED));
            return 0;
        }
        long minPrice = OrderManager.minPrice(item.getMaxStackSize(), amount);
        if (price < minPrice) {
            EconomySounds.failure(player);
            source.sendFailure(t.tr("economycraft.command.orders.error.price_too_low", EconomyCraft.formatMoneyChat(minPrice)).withStyle(ChatFormatting.RED));
            return 0;
        }

        OrderRequest r = OrderFulfillment.createEscrowedRequest(eco, player.getUUID(), item, amount, price);
        if (r == null) {
            EconomySounds.failure(player);
            source.sendFailure(t.tr("economycraft.orders.error.cant_afford", EconomyCraft.formatMoneyChat(price)).withStyle(ChatFormatting.RED));
            return 0;
        }
        EconomySounds.success(player);
        ChatCompat.sendPopup(player, CommandTexts.createdRequest(t));

        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildDeliveries() {
        return literal("deliveries")
                .executes(ctx -> openDeliveries(ctx.getSource().getPlayerOrException(), ctx.getSource()));
    }

    private static int openDeliveries(ServerPlayer player, CommandSourceStack source) {
        OrdersUi.openClaims(player, EconomyCraft.getManager(source.getServer()));
        return 1;
    }

    private static int searchOrders(ServerPlayer player, String query, CommandSourceStack source) {
        Translator t = Translations.of(source);
        if (!EconomyConfig.get().orders.enabled) {
            source.sendFailure(t.tr("economycraft.orders.error.disabled").withStyle(ChatFormatting.RED));
            return 0;
        }
        try {
            OrdersUi.openSearch(player, EconomyCraft.getManager(source.getServer()), query);
            return 1;
        } catch (Exception e) {
            LOGGER.error("[EconomyCraft] Failed to search /orders for {}", player.getDisplayName().getString(), e);
            source.sendFailure(t.tr("economycraft.command.orders.open_failed"));
            return 0;
        }
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildDaily() {
        return literal("daily")
                .executes(ctx -> daily(ctx.getSource().getPlayerOrException(), ctx.getSource()));
    }

    private static int daily(ServerPlayer player, CommandSourceStack source) {
        Translator t = Translations.of(source);
        EconomyManager manager = EconomyCraft.getManager(source.getServer());
        boolean alreadyClaimed = manager.hasClaimedDaily(player.getUUID());
        if (manager.claimDaily(player.getUUID())) {
            EconomySounds.dailyReward(player);
            ChatCompat.sendPopup(player, t.tr("economycraft.daily.claimed",
                    EconomyCraft.formatMoneyChat(EconomyConfig.get().economy.dailyReward)).withStyle(ChatFormatting.GREEN));
        } else if (alreadyClaimed) {
            EconomySounds.failure(player);
            source.sendFailure(t.tr("economycraft.command.daily.error.claimed_wait",
                    DailyReset.timeLeft(t, manager.millisUntilDaily(player.getUUID()))).withStyle(ChatFormatting.RED));
        } else {
            EconomySounds.failure(player);
            source.sendFailure(t.tr("economycraft.command.daily.error.max_balance")
                    .withStyle(ChatFormatting.RED));
        }
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildTransactions() {
        return literal("transactions")
                .executes(ctx -> openTransactions(ctx.getSource().getPlayerOrException(), ctx.getSource()));
    }

    private static int openTransactions(ServerPlayer player, CommandSourceStack source) {
        Translator t = Translations.of(source);
        try {
            TransactionsUi.open(player);
            return 1;
        } catch (Exception e) {
            LOGGER.error("[EconomyCraft] Failed to open /transactions for {}", player.getDisplayName().getString(), e);
            source.sendFailure(t.tr("economycraft.command.transactions.open_failed"));
            return 0;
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

    private static void popup(CommandSourceStack source, @Nullable ServerPlayer executor, Component msg) {
        if (executor != null) {
            ChatCompat.sendPopup(executor, msg);
        } else {
            source.sendSuccess(() -> msg, false);
        }
    }

    private static void reply(CommandSourceStack source, @Nullable ServerPlayer executor, Component msg, boolean broadcastToOps) {
        if (executor != null) {
            executor.sendSystemMessage(msg);
        } else {
            source.sendSuccess(() -> msg, broadcastToOps);
        }
    }

    private static CompletableFuture<Suggestions> suggestPlayers(CommandSourceStack source, SuggestionsBuilder builder) {
        var server = source.getServer();
        var manager = EconomyCraft.getManager(server);
        Set<String> suggestions = new HashSet<>();

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            suggestions.add(IdentityCompat.of(p).name());
        }

        for (UUID id : manager.getBalances().keySet()) {
            String name = manager.getBestName(id);
            if (name != null && !name.isBlank()) {
                suggestions.add(name);
            }
        }

        String typed = builder.getRemainingLowerCase();
        suggestions.stream()
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(typed))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .forEach(builder::suggest);
        return builder.buildFuture();
    }

    private static CompletableFuture<Suggestions> suggestShopCategories(CommandSourceStack source, SuggestionsBuilder builder) {
        PriceRegistry prices = EconomyCraft.getManager(source.getServer()).getPrices();
        for (String cat : prices.buyCategories()) {
            builder.suggest(cat);
        }
        return builder.buildFuture();
    }
}

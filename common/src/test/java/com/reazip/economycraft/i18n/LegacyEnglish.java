package com.reazip.economycraft.i18n;

import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.EconomySources;
import com.reazip.economycraft.LeaderboardCategory;
import com.reazip.economycraft.TransactionCategory;
import com.reazip.economycraft.api.v1.BalanceMutationType;
import com.reazip.economycraft.shop.ShopDisplay;
import com.reazip.economycraft.util.TransactionEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Locale;
import java.util.Map;

final class LegacyEnglish {
    private LegacyEnglish() {}

    static final ChatFormatting VALUE_COLOR = ChatFormatting.WHITE;
    static final ChatFormatting BALANCE_LABEL_COLOR = ChatFormatting.GOLD;
    static final ChatFormatting BALANCE_VALUE_COLOR = ChatFormatting.GREEN;

    static Component buttonName(String name, ChatFormatting color) {
        return Component.literal(name)
                .withStyle(s -> s.withItalic(false).withBold(true).withColor(color));
    }

    static Component hint(String text) {
        return Component.literal(text).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY));
    }

    static Component italicHint(String text) {
        return Component.literal(text).withStyle(s -> s.withItalic(true).withColor(ChatFormatting.DARK_GRAY));
    }

    static Component line(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(s -> s.withItalic(false).withColor(color));
    }

    static Component denyPermission() {
        return line("You don't have permission for that.", ChatFormatting.RED);
    }

    static Component toggleOption(String label, boolean active) {
        return Component.literal("• " + label).withStyle(s -> s.withItalic(false).withBold(active)
                .withColor(active ? ChatFormatting.WHITE : ChatFormatting.GRAY));
    }

    static Component pageIndicatorName(int page, int totalPages) {
        return buttonName("Page " + (page + 1) + "/" + Math.max(1, totalPages), ChatFormatting.WHITE);
    }

    static Component clearSearchHint(String query) {
        return hint("Showing: " + query);
    }

    static Component labeledValue(String label, String value, ChatFormatting labelColor) {
        return labeledValues(label, labelColor, value);
    }

    static Component labeledValues(String label, ChatFormatting labelColor, String... values) {
        MutableComponent line = Component.literal(label + ": ").withStyle(s -> s.withItalic(false).withColor(labelColor));
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                line.append(Component.literal(" | ").withStyle(s -> s.withItalic(false).withColor(ChatFormatting.DARK_GRAY)));
            }
            line.append(Component.literal(values[i]).withStyle(s -> s.withItalic(false).withColor(VALUE_COLOR)));
        }
        return line;
    }

    static Component balanceLore(long balance) {
        return balanceLore("Balance", balance);
    }

    static Component balanceLore(String label, long amount) {
        return Component.literal(label + ": ")
                .withStyle(s -> s.withItalic(false).withColor(BALANCE_LABEL_COLOR))
                .append(Component.literal(EconomyCraft.formatMoney(amount))
                        .withStyle(s -> s.withItalic(false).withColor(BALANCE_VALUE_COLOR)));
    }

    static Component sellNothingSellable() {
        return line("Nothing in your inventory can be sold.", ChatFormatting.RED);
    }

    static Component sellDisabled() {
        return Component.literal("Selling is disabled.").withStyle(ChatFormatting.RED);
    }

    static Component sellSold(int totalSold, long totalPayout, int orderGiven) {
        return Component.literal("Successfully sold " + totalSold + " item" + (totalSold == 1 ? "" : "s") +
                        " for " + EconomyCraft.formatMoneyChat(totalPayout) +
                        (orderGiven > 0 ? " (" + orderGiven + " to open orders for a better price)" : "") + ".")
                .withStyle(ChatFormatting.GREEN);
    }

    static Component sellLimitBlocked(int limitBlocked, long remaining) {
        return Component.literal(limitBlocked + " item" + (limitBlocked == 1 ? " was" : "s were") +
                        " not sold: daily sell limit reached" +
                        (remaining > 0 ? " (" + EconomyCraft.formatMoneyChat(remaining) + " left today)." : "."))
                .withStyle(ChatFormatting.RED);
    }

    static Component sellBalanceBlocked(int balanceBlocked) {
        return Component.literal(balanceBlocked + " item"
                        + (balanceBlocked == 1 ? " was" : "s were")
                        + " not sold: your balance is too high to receive the payout.")
                .withStyle(ChatFormatting.RED);
    }

    static Component sellShulkerBoxesKept(int shulkerBoxesKept) {
        return Component.literal(shulkerBoxesKept + " shulker box"
                        + (shulkerBoxesKept == 1 ? " was not sold: it still has" : "es were not sold: they still have")
                        + " unsellable contents.")
                .withStyle(ChatFormatting.RED);
    }

    static Component sellCannotBeSold(Component hoverName) {
        return Component.literal(hoverName.getString() + " cannot be sold.")
                .withStyle(ChatFormatting.RED);
    }

    static Component sellPlayersOnly() {
        return Component.literal("Only players can use this command.").withStyle(ChatFormatting.RED);
    }

    static Component sellOpenFailed() {
        return Component.literal("Failed to open sell menu. Check server logs.");
    }

    static Component textInputName(String value, String confirmPrefix, String placeholder) {
        return value.isBlank()
                ? Component.literal(placeholder).withStyle(s -> s.withItalic(false))
                : Component.literal(confirmPrefix + value)
                        .withStyle(s -> s.withItalic(false).withBold(true).withColor(ChatFormatting.GREEN));
    }

    static Component textInputHint(String value) {
        return hint(value.isBlank() ? "Type in the field above" : "Click here to confirm");
    }

    static String leaderboardTitle(LeaderboardCategory category) {
        return switch (category) {
            case BALANCE -> "Top Balances";
            case EARNED -> "Top Earners";
            case SPENT -> "Top Spenders";
            case SOLD -> "Top Sellers";
            case BOUGHT -> "Top Buyers";
            case TRADED -> "Top Traders";
        };
    }

    static String leaderboardMetric(LeaderboardCategory category) {
        return switch (category) {
            case BALANCE -> "Balance";
            case EARNED -> "Earned";
            case SPENT -> "Spent";
            case SOLD -> "Sold";
            case BOUGHT -> "Bought";
            case TRADED -> "Traded";
        };
    }

    static String leaderboardHint(LeaderboardCategory category) {
        return switch (category) {
            case BALANCE -> "See who is richest on the server.";
            case EARNED -> "Who has earned the most money, from any source.";
            case SPENT -> "Who has spent the most money, on anything.";
            case SOLD -> "Who has made the most money selling items.";
            case BOUGHT -> "Who has spent the most money buying items.";
            case TRADED -> "Who has moved the most money buying and selling.";
        };
    }

    static String transactionCategory(TransactionCategory category) {
        return switch (category) {
            case ALL -> "All";
            case PAYMENTS -> "Payments";
            case SHOP -> "Shop";
            case AUCTION -> "Auction";
            case ORDERS -> "Orders";
            case ADMIN -> "Admin";
            case REWARDS -> "Rewards";
        };
    }

    static String leaderboardEmpty(LeaderboardCategory category) {
        String noun = leaderboardTitle(category).substring("Top ".length()).toLowerCase(Locale.ROOT);
        return "No " + noun + " yet";
    }

    record SourceStyle(String typeLabel, String verb, TransactionCategory category) {}

    private static final SourceStyle AUCTION_SALE_STYLE = new SourceStyle("Auction Sale", "Sold", TransactionCategory.AUCTION);

    private static final Map<String, SourceStyle> SOURCE_STYLES = Map.ofEntries(
            Map.entry(EconomySources.SHOP_PURCHASE.asString(), new SourceStyle("Shop Purchase", "Bought", TransactionCategory.SHOP)),
            Map.entry(EconomySources.SHOP_SALE.asString(), new SourceStyle("Shop Sale", "Sold", TransactionCategory.SHOP)),
            Map.entry(EconomySources.AUCTION_PURCHASE.asString(), new SourceStyle("Auction Purchase", "Bought", TransactionCategory.AUCTION)),
            Map.entry(EconomySources.ORDER_FULFILLMENT.asString(), new SourceStyle("Order Fulfillment", "Order fulfilled:", TransactionCategory.ORDERS)),
            Map.entry(EconomySources.ORDER_ESCROW_HOLD.asString(), new SourceStyle("Order Placed", "Order placed:", TransactionCategory.ORDERS)),
            Map.entry(EconomySources.ORDER_ESCROW_REFUND.asString(), new SourceStyle("Order Refund", "Order refunded:", TransactionCategory.ORDERS)),
            Map.entry(EconomySources.ADMIN_ADD.asString(), new SourceStyle("Admin Add", null, TransactionCategory.ADMIN)),
            Map.entry(EconomySources.ADMIN_REMOVE.asString(), new SourceStyle("Admin Remove", null, TransactionCategory.ADMIN)),
            Map.entry(EconomySources.ADMIN_SET.asString(), new SourceStyle("Admin Set", null, TransactionCategory.ADMIN)),
            Map.entry(EconomySources.ADMIN_RESET.asString(), new SourceStyle("Admin Reset", null, TransactionCategory.ADMIN)),
            Map.entry(EconomySources.DAILY_REWARD.asString(), new SourceStyle("Daily Reward", null, TransactionCategory.REWARDS))
    );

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
            return new SourceStyle("Payment Sent", "Paid", TransactionCategory.PAYMENTS);
        }
        if (entry.type() == BalanceMutationType.PAYMENT_RECEIVED) {
            return new SourceStyle("Payment Received", "From", TransactionCategory.PAYMENTS);
        }

        String fallbackLabel = entry.source() != null ? entry.source() : entry.type().name();
        return new SourceStyle(fallbackLabel, null, null);
    }

    private static String rowSummary(TransactionEntry entry, SourceStyle style) {
        if (style.category() == TransactionCategory.PAYMENTS) {
            return style.verb() + " " + nameOrFallback(entry.counterpartyName());
        }
        if (entry.detail() != null) {
            return style.verb() != null ? style.verb() + " " + entry.detail() : entry.detail();
        }
        return style.typeLabel();
    }

    private static String nameOrFallback(String name) {
        return name != null && !name.isBlank() ? name : "someone";
    }

    static String transactionRowText(TransactionEntry entry) {
        return EconomyCraft.signedMoney(entry.amount()) + " " + rowSummary(entry, styleFor(entry));
    }

    static Component auctionPriceLore(long price, long tax) {
        StringBuilder value = new StringBuilder(EconomyCraft.formatMoney(price));
        if (tax > 0) {
            value.append(" (+").append(EconomyCraft.formatMoney(tax)).append(" tax)");
        }
        return labeledValue("Price", value.toString(), ChatFormatting.GOLD);
    }

    static Component ordersRewardLore(String label, long reward, long tax) {
        StringBuilder value = new StringBuilder(EconomyCraft.formatMoney(reward));
        if (tax > 0) {
            value.append(" (-").append(EconomyCraft.formatMoney(tax)).append(" tax)");
        }
        return labeledValue(label, value.toString(), ChatFormatting.GOLD);
    }

    static Component auctionListed(int amount, String itemName, long price, long tax) {
        return Component.literal("Listed " + amount + "x " + itemName
                        + " for " + EconomyCraft.formatMoneyChat(price)
                        + (tax > 0 ? " (buyers pay " + EconomyCraft.formatMoneyChat(price + tax) + ")" : ""))
                .withStyle(ChatFormatting.GREEN);
    }

    static Component ordersRequested(int amount, String itemName, long price, long tax) {
        return Component.literal("Requested " + amount + "x "
                        + itemName + " for " + EconomyCraft.formatMoneyChat(price)
                        + (tax > 0 ? " (fulfiller receives " + EconomyCraft.formatMoneyChat(price - tax) + ")" : ""))
                .withStyle(ChatFormatting.GREEN);
    }

    static Component ordersFulfilled(int given, String itemName, String requesterName, long payout, int remaining) {
        String extra = remaining > 0 ? " (" + remaining + " still wanted)" : "";
        return Component.literal("Fulfilled " + given + "x " +
                        itemName + " (" + requesterName + ") and earned " +
                        EconomyCraft.formatMoneyChat(payout) + extra)
                .withStyle(ChatFormatting.GREEN);
    }

    static Component shopStackAction(boolean canSell, int stackSize) {
        return labeledValue("Shift-click", (canSell ? "Buy/Sell " : "Buy ") + stackSize + "x", ChatFormatting.AQUA);
    }

    static Component prompt(String text, String label, ClickEvent ev) {
        return Component.literal(text)
                .withStyle(ChatFormatting.YELLOW)
                .append(Component.literal(label)
                        .withStyle(s -> s.withUnderlined(true).withColor(ChatFormatting.GREEN).withClickEvent(ev)));
    }

    static Component notification(String message) {
        return Component.literal(message).withStyle(ChatFormatting.YELLOW);
    }

    static String orderExpired(int amount, String itemName, long refund) {
        return "Your order for " + amount + "x " + itemName + " expired"
                + (refund > 0 ? " and " + EconomyCraft.formatMoneyChat(refund) + " was refunded." : ".");
    }

    static String orderCleared(int amount, String itemName, long refund) {
        return "Your order for " + amount + "x " + itemName + " was cleared by an admin"
                + (refund > 0 ? " and " + EconomyCraft.formatMoneyChat(refund) + " was refunded." : ".");
    }

    static String auctionExpired(int count, String itemName) {
        return "Your auction listing for " + count + "x " + itemName
                + " expired; the item was returned to your deliveries.";
    }

    static String auctionCleared(int count, String itemName) {
        return "Your auction listing for " + count + "x " + itemName
                + " was cleared by an admin; the item was returned to your deliveries.";
    }

    static Component cmdAddedMany(long amount, int count) {
        return Component.literal(
                        "Added " + EconomyCraft.formatMoneyChat(amount) + " to " + count + " player" + (count > 1 ? "s" : ""))
                .withStyle(ChatFormatting.GREEN);
    }

    static Component cmdSetMany(long amount, int count) {
        return Component.literal(
                        "Set balance to " + EconomyCraft.formatMoneyChat(amount) + " for " + count + " player" + (count > 1 ? "s" : ""))
                .withStyle(ChatFormatting.GREEN);
    }

    static Component cmdRemovedAllMany(int success) {
        return Component.literal(
                        "Removed all money from " + success + " player" + (success > 1 ? "s" : "") + ".")
                .withStyle(ChatFormatting.GREEN);
    }

    static Component cmdRemovedMany(long amount, int success) {
        return Component.literal(
                        "Successfully removed " + EconomyCraft.formatMoneyChat(amount) + " from " + success + " player" + (success > 1 ? "s" : "") + ".")
                .withStyle(ChatFormatting.GREEN);
    }

    static Component cmdRemovedPlayers(int count) {
        return Component.literal(
                        "Removed " + count + " player" + (count > 1 ? "s" : "") + " from economy")
                .withStyle(ChatFormatting.GREEN);
    }

    static Component cmdListedItem(long price, long tax) {
        return Component.literal("Listed item for " + EconomyCraft.formatMoneyChat(price) +
                        (tax > 0 ? " (buyers pay " + EconomyCraft.formatMoneyChat(price + tax) + ")" : ""))
                .withStyle(ChatFormatting.GREEN);
    }

    static Component cmdCreatedRequest(long price, long tax) {
        return Component.literal("Created request" +
                        (tax > 0 ? " (fulfiller receives " + EconomyCraft.formatMoneyChat(price - tax) + ")" : ""))
                .withStyle(ChatFormatting.GREEN);
    }

    static Component worth(String itemName, int amount, boolean buyable, long unitBuy, long unitSell) {
        String buy = buyable ? worthAmount(unitBuy, amount) : "";
        String sell = worthSell(unitSell, amount);
        if (buy == null || sell == null) {
            return null;
        }

        String prefix = amount == 1 ? itemName : amount + "x " + itemName;
        return Component.literal(prefix + " - " + (buyable ? "Buy: " + buy + ", " : "") + "Sell: " + sell)
                .withStyle(ChatFormatting.YELLOW);
    }

    private static String worthSell(long unitSell, int amount) {
        if (unitSell <= 0) return "not sellable";
        return worthAmount(unitSell, amount);
    }

    private static String worthAmount(long unit, int amount) {
        if (amount == 1) return EconomyCraft.formatMoneyChat(unit);
        Long total = ShopDisplay.safeMultiply(unit, amount);
        if (total == null) return null;
        return EconomyCraft.formatMoneyChat(total) + " (" + EconomyCraft.formatMoneyChat(unit) + " each)";
    }

    static Component adminAnnounce(String message) {
        return Component.literal(message).withStyle(ChatFormatting.GREEN);
    }

    static String resetBalances(int changed, long starting) {
        return "Reset " + changed + " balance" + (changed == 1 ? "" : "s")
                + " to " + EconomyCraft.formatMoneyChat(starting) + ".";
    }

    static String resetAuctions(int cleared) {
        return "Cleared " + cleared + " auction listing" + (cleared == 1 ? "" : "s") + ".";
    }

    static String resetOrders(int cleared) {
        return "Cleared " + cleared + " order" + (cleared == 1 ? "" : "s") + ".";
    }

    static String resetItems(int removed) {
        return "Removed " + removed + " item" + (removed == 1 ? "" : "s") + " from the shop.";
    }

    static String resetEverything(int changed, int auctionsCleared, int ordersCleared) {
        return "Reset the entire economy: " + changed + " balance" + (changed == 1 ? "" : "s")
                + ", " + auctionsCleared + " auction" + (auctionsCleared == 1 ? "" : "s")
                + ", " + ordersCleared + " order" + (ordersCleared == 1 ? "" : "s") + ".";
    }

    static String settingsSeparator(String separator) {
        return "\"" + separator + "\" gives " + EconomyCraft.formatMoney(1234567);
    }

    static String settingsSymbol(String symbol) {
        return symbol.isEmpty()
                ? "None, gives " + EconomyCraft.formatMoney(1234567)
                : "\"" + symbol + "\" gives " + EconomyCraft.formatMoney(1234567);
    }

    static String settingsPosition(boolean suffix) {
        return (suffix ? "After" : "Before") + ", gives " + EconomyCraft.formatMoney(1234567);
    }

    static String settingsName(String name) {
        return name.isEmpty() ? "Not set" : "\"" + name + "\" gives " + EconomyCraft.formatMoneyChat(1234567);
    }

    static String settingsDailyLimit(long limit) {
        return limit <= 0 ? "No limit" : EconomyCraft.formatMoney(limit);
    }

    static String days(long value) {
        return value + (value == 1 ? " day" : " days");
    }

    static String activeDays(long value) {
        return value <= 0 ? "All players" : days(value);
    }

    static String minutes(long value) {
        return value + (value == 1 ? " minute" : " minutes");
    }

    static String hours(long value) {
        return value <= 0 ? "Never expires" : value + (value == 1 ? " hour" : " hours");
    }

    static String limit(long value) {
        return value <= 0 ? "Unlimited" : String.valueOf(value);
    }

    static String symbolProblem(String symbol) {
        if (symbol.length() > 16) {
            return "is longer than " + 16 + " characters";
        }
        String problem = textProblem(symbol);
        if (problem != null) return problem;
        if (symbol.chars().anyMatch(Character::isDigit)) return "contains a digit";
        if (EconomyCraft.isShortMoneySuffix(symbol)) return "clashes with the " + symbol + " amount shorthand";
        return null;
    }

    static String nameProblem(String name) {
        if (name.length() > 32) {
            return "is longer than " + 32 + " characters";
        }
        return textProblem(name);
    }

    static String textProblem(String text) {
        if (text.indexOf('§') >= 0) return "contains a § formatting code";
        if (text.chars().anyMatch(Character::isISOControl)) return "contains a control character";
        return null;
    }

    static Component rejected(String label, String error) {
        return Component.literal(label + " not changed: it " + error + ".")
                .withStyle(ChatFormatting.RED);
    }

    static String webhookMessage(BalanceMutationType type, String player, String counterpartyOrNull,
                                 long difference, long newBalance, String source) {
        String counterparty = counterpartyOrNull != null ? counterpartyOrNull : "someone";
        String suffix = source != null ? " (" + source + ")" : "";

        return switch (type) {
            case ADD -> player + " received " + EconomyCraft.signedMoney(difference)
                    + ", balance now " + EconomyCraft.formatMoney(newBalance) + suffix;
            case REMOVE -> player + " lost " + EconomyCraft.signedMoney(difference)
                    + ", balance now " + EconomyCraft.formatMoney(newBalance) + suffix;
            case SET -> player + "'s balance was set to " + EconomyCraft.formatMoney(newBalance) + suffix;
            case PAYMENT_SENT -> player + " paid " + EconomyCraft.formatMoney(-difference)
                    + " to " + counterparty + suffix;
            case PAYMENT_RECEIVED -> player + " received " + EconomyCraft.formatMoney(difference)
                    + " from " + counterparty + suffix;
        };
    }

    static String webhookTransfer(String sender, String receiver, long debit, long credit, String source) {
        String suffix = source != null ? " (" + source + ")" : "";
        String message = sender + " paid " + EconomyCraft.formatMoney(debit) + " to " + receiver;
        if (credit != debit) {
            message += ", who received " + EconomyCraft.formatMoney(credit);
        }
        return message + suffix;
    }

    static String expiresInLabel(long expiresAt, long now) {
        if (expiresAt <= 0) return "Never expires";
        long remaining = expiresAt - now;
        if (remaining <= 0) return "Expired";
        long hours = Math.max(1, (long) Math.ceil(remaining / 3_600_000.0));
        return "Expires in " + hours + (hours == 1 ? " hour" : " hours");
    }
}

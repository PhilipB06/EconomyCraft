package com.reazip.economycraft.i18n;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.reazip.economycraft.CommandTexts;
import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.LeaderboardCategory;
import com.reazip.economycraft.NotificationManager;
import com.reazip.economycraft.TransactionCategory;
import com.reazip.economycraft.TransactionsUi;
import com.reazip.economycraft.WebhookTexts;
import com.reazip.economycraft.api.v1.BalanceMutationType;
import com.reazip.economycraft.api.v1.TranslationTestAccess;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.admin.AdminResetTexts;
import com.reazip.economycraft.admin.AdminShopTexts;
import com.reazip.economycraft.admin.AdminSettingsTexts;
import com.reazip.economycraft.auction.AuctionTexts;
import com.reazip.economycraft.orders.OrdersTexts;
import com.reazip.economycraft.sell.SellTexts;
import com.reazip.economycraft.shop.ShopDisplay;
import com.reazip.economycraft.shop.ShopTexts;
import com.reazip.economycraft.util.ChatCompat;
import com.reazip.economycraft.util.ExpirationUtil;
import com.reazip.economycraft.util.MenuUiSupport;
import com.reazip.economycraft.util.TextInputUi;
import com.reazip.economycraft.util.TransactionEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class EnglishParityTest {
    private static final int[] COUNTS = {0, 1, 2, 3, 4, 5, 11, 12, 21, 22, 64, 101, 1000, 2304};
    private static final long[] AMOUNTS = {0, 1, 999, 1000, 1234567, 1_000_000_000_000_000_000L};
    private static final ChatFormatting[] COLORS = {
            ChatFormatting.DARK_RED, ChatFormatting.RED, ChatFormatting.GREEN, ChatFormatting.WHITE,
            ChatFormatting.YELLOW, ChatFormatting.AQUA, ChatFormatting.LIGHT_PURPLE, ChatFormatting.GOLD};

    private static final String[] SAMPLE_ARGS = {"<A1>", "<A2>", "<A3>", "<A4>", "<A5>", "<A6>", "<A7>", "<A8>"};
    private static final Set<String> NEW_TEXT = Set.of(
            "economycraft.language.name",
            "economycraft.admin.settings.category.language.name",
            "economycraft.admin.settings.category.language.desc",
            "economycraft.admin.settings.default_language.name",
            "economycraft.admin.settings.default_language.desc",
            "economycraft.admin.settings.default_language.extra",
            "economycraft.admin.settings.force_language.name",
            "economycraft.admin.settings.force_language.desc",
            "economycraft.admin.settings.force_language.extra",
            "economycraft.admin.settings.language_value",
            "economycraft.admin.settings.language.next",
            "economycraft.admin.settings.language.previous",
            "economycraft.input.number.allowed_min",
            "economycraft.auction.buy.title",
            "economycraft.auction.remove.title",
            "economycraft.auction.search.title",
            "economycraft.orders.fulfill.title",
            "economycraft.orders.remove.title",
            "economycraft.orders.search.title",
            "economycraft.orders.action.remove",
            "economycraft.orders.claims.action",
            "economycraft.shop.search.title",
            "economycraft.common.left_click",
            "economycraft.common.you",
            "economycraft.admin.players.remove.warning",
            "economycraft.autosell.name",
            "economycraft.autosell.desc",
            "economycraft.autosell.listed",
            "economycraft.autosell.help.prices",
            "economycraft.autosell.help.limit",
            "economycraft.autosell.add.desc",
            "economycraft.autosell.add.carried",
            "economycraft.autosell.item.remove",
            "economycraft.autosell.item.not_sellable",
            "economycraft.autosell.pick_title",
            "economycraft.autosell.message.limit_reached_resets",
            "economycraft.autosell.message.balance_full",
            "economycraft.autosell.message.disabled",
            "economycraft.autosell.command.open_failed",
            "economycraft.admin.settings.autosell.name",
            "economycraft.admin.settings.autosell.desc",
            "economycraft.admin.settings.autosell_max_items.name",
            "economycraft.admin.settings.autosell_max_items.desc",
            "economycraft.sell.message.sold.one",
            "economycraft.sell.message.sold.other",
            "economycraft.sell.message.shulker_kept.one",
            "economycraft.sell.message.shulker_kept.other",
            "economycraft.shop.category.other_items",
            "economycraft.admin.shop.subcategories",
            "economycraft.admin.shop.category.show_subcategories",
            "economycraft.admin.shop.category.nothing_for_sale",
            "economycraft.admin.shop.add.desc",
            "economycraft.admin.shop.add.already_in_category",
            "economycraft.admin.shop.add.already_in_shop",
            "economycraft.admin.shop.add.restored",
            "economycraft.admin.shop.add.added",
            "economycraft.admin.shop.removed.restored",
            "economycraft.admin.shop.category.delete.desc",
            "economycraft.admin.shop.category.delete.warning2",
            "economycraft.admin.shop.category.delete.warning3",
            "economycraft.orders.error.min_fill",
            "economycraft.command.orders.error.price_too_low",
            "economycraft.sell.message.limit_blocked_resets.one",
            "economycraft.sell.message.limit_blocked_resets.other",
            "economycraft.sell.message.limit_blocked_left.one",
            "economycraft.sell.message.limit_blocked_left.other",
            "economycraft.hub.sell_limit_left",
            "economycraft.hub.daily.claimed",
            "economycraft.hub.daily.come_back_in",
            "economycraft.hub.daily.click_to_claim_every",
            "economycraft.hub.daily.error.claimed_wait",
            "economycraft.shop.error.daily_limit_resets",
            "economycraft.command.daily.error.claimed_wait",
            "economycraft.common.duration.hours_minutes",
            "economycraft.common.duration.hours",
            "economycraft.common.duration.minutes",
            "economycraft.config.problem.time",
            "economycraft.config.problem.time_zone",
            "economycraft.admin.settings.daily_reset_mode.name",
            "economycraft.admin.settings.daily_reset_mode.desc",
            "economycraft.admin.settings.daily_reset_mode.time",
            "economycraft.admin.settings.daily_reset_mode.cooldown",
            "economycraft.admin.settings.daily_reset_time.name",
            "economycraft.admin.settings.daily_reset_time.desc",
            "economycraft.admin.settings.daily_reset_time.placeholder",
            "economycraft.admin.settings.daily_reset_time_zone.name",
            "economycraft.admin.settings.daily_reset_time_zone.desc",
            "economycraft.admin.settings.daily_reset_time_zone.extra",
            "economycraft.admin.settings.daily_reset_time_zone.placeholder",
            "economycraft.admin.settings.time_zone.server",
            "economycraft.admin.settings.daily_cooldown_hours.name",
            "economycraft.admin.settings.daily_cooldown_hours.desc",
            "economycraft.sell.help.closing_sells",
            "economycraft.sell.help.unsold_back",
            "economycraft.sell.on_close.name",
            "economycraft.sell.on_close.desc",
            "economycraft.orders.claims.drop_all.name",
            "economycraft.orders.claims.drop_all.desc",
            "economycraft.orders.claims.dropped.one",
            "economycraft.orders.claims.dropped.other");
    private static final Set<String> EXERCISED = new TreeSet<>();
    private static Translator en;

    @BeforeAll
    static void load() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        TranslationTestAccess.reset();
        en = Translations.ofLanguage("en_us");
        assertEquals("en_us", en.language());
    }

    private static void same(String what, Component legacy, Component current) {
        collectKeys(current);
        if (!ComponentRuns.identical(legacy, current)) {
            fail(what + "\nlegacy:  " + ComponentRuns.describe(legacy) + "\ncurrent: " + ComponentRuns.describe(current));
        }
    }

    private static void collectKeys(Component component) {
        if (component.getContents() instanceof TranslatableContents contents) {
            EXERCISED.add(contents.getKey());
            for (Object arg : contents.getArgs()) {
                if (arg instanceof Component nested) collectKeys(nested);
            }
        }
        for (Component sibling : component.getSiblings()) collectKeys(sibling);
    }

    @Test
    @Order(1)
    void fixedButtonNames() {
        Map<String, String> buttons = new LinkedHashMap<>();
        buttons.put("economycraft.common.button.back", "Back");
        buttons.put("economycraft.common.button.close", "Close");
        buttons.put("economycraft.common.button.cancel", "Cancel");
        buttons.put("economycraft.common.button.confirm", "Confirm");
        buttons.put("economycraft.common.button.previous_page", "Previous page");
        buttons.put("economycraft.common.button.next_page", "Next page");
        buttons.put("economycraft.common.button.search", "Search");
        buttons.put("economycraft.common.button.clear_search", "Clear search");
        buttons.put("economycraft.common.button.main_menu", "Main menu");
        for (Map.Entry<String, String> button : buttons.entrySet()) {
            for (ChatFormatting color : COLORS) {
                same(button.getKey(), LegacyEnglish.buttonName(button.getValue(), color),
                        MenuUiSupport.buttonName(en.tr(button.getKey()), color));
            }
        }
    }

    @Test
    @Order(1)
    void loreHelpers() {
        same("hint", LegacyEnglish.hint("Sells the items above"),
                MenuUiSupport.hint(en.tr("economycraft.sell.confirm.desc")));
        same("italicHint", LegacyEnglish.italicHint("Click to cycle"),
                MenuUiSupport.italicHint(en.tr("economycraft.common.hint.click_to_cycle")));
        for (ChatFormatting color : COLORS) {
            same("line", LegacyEnglish.line("Nothing in your inventory can be sold.", color),
                    MenuUiSupport.line(en.tr("economycraft.sell.message.nothing_sellable"), color));
        }
        for (boolean active : new boolean[]{true, false}) {
            same("toggle disallow", LegacyEnglish.toggleOption("Don't accept filled shulkers", active),
                    MenuUiSupport.toggleOption(en.tr("economycraft.sell.shulker.disallow"), active));
            same("toggle contents", LegacyEnglish.toggleOption("Sell only contents", active),
                    MenuUiSupport.toggleOption(en.tr("economycraft.sell.shulker.contents_only"), active));
            same("toggle everything", LegacyEnglish.toggleOption("Sell everything incl. box", active),
                    MenuUiSupport.toggleOption(en.tr("economycraft.sell.shulker.everything"), active));
        }
        same("no permission", LegacyEnglish.denyPermission(), MenuUiSupport.noPermission(en));
    }

    @Test
    @Order(1)
    void labeledValues() {
        for (ChatFormatting color : COLORS) {
            for (int count : COUNTS) {
                same("Items", LegacyEnglish.labeledValue("Items", String.valueOf(count), color),
                        MenuUiSupport.labeledValue(en, en.tr("economycraft.sell.confirm.items"), String.valueOf(count), color));
            }
            same("Total", LegacyEnglish.labeledValue("Total", "$1.000", color),
                    MenuUiSupport.labeledValue(en, en.tr("economycraft.sell.confirm.total"), "$1.000", color));
            same("multi", LegacyEnglish.labeledValues("Total", color, "a", "b", "c"),
                    MenuUiSupport.labeledValues(en, en.tr("economycraft.sell.confirm.total"), color, "a", "b", "c"));
            same("none", LegacyEnglish.labeledValues("Total", color),
                    MenuUiSupport.labeledValues(en, en.tr("economycraft.sell.confirm.total"), color, new String[0]));
            same("component value", LegacyEnglish.labeledValue("Click", "Choose this item", color),
                    MenuUiSupport.labeledValue(en, en.tr("economycraft.common.click"), en.tr("economycraft.picker.item.choose"), color));
            same("component values", LegacyEnglish.labeledValues("Status", color, "Online", "Offline"),
                    MenuUiSupport.labeledValues(en, en.tr("economycraft.common.status"), color,
                            en.tr("economycraft.common.online"), en.tr("economycraft.common.offline")));
        }
    }

    @Test
    @Order(1)
    void balanceLore() {
        for (long amount : AMOUNTS) {
            same("balance " + amount, LegacyEnglish.balanceLore(amount), MenuUiSupport.balanceLore(en, amount));
            same("balance -" + amount, LegacyEnglish.balanceLore(-amount), MenuUiSupport.balanceLore(en, -amount));
            same("labeled " + amount, LegacyEnglish.balanceLore("Total", amount),
                    MenuUiSupport.balanceLore(en, en.tr("economycraft.sell.confirm.total"), amount));
        }
    }

    @Test
    @Order(1)
    void paging() {
        for (int page = 0; page < 12; page++) {
            for (int total : new int[]{-1, 0, 1, 2, 11, 250}) {
                same("page " + page + "/" + total, LegacyEnglish.pageIndicatorName(page, total),
                        MenuUiSupport.buttonName(MenuUiSupport.pageLabel(en, page, total), ChatFormatting.WHITE));
            }
        }
        for (String query : new String[]{"diamond", "", "50% off", "a b  c", "%s", "%1$s"}) {
            same("showing " + query, LegacyEnglish.clearSearchHint(query),
                    MenuUiSupport.hint(en.tr("economycraft.common.search.showing", query)));
        }
    }

    @Test
    @Order(1)
    void sellStaticMessages() {
        same("title", Component.literal("Sell"), SellTexts.title(en));
        same("nothing sellable", LegacyEnglish.sellNothingSellable(), SellTexts.nothingSellable(en));
        same("disabled", LegacyEnglish.sellDisabled(), SellTexts.disabled(en));
        same("players only", LegacyEnglish.sellPlayersOnly(), SellTexts.playersOnly(en));
        same("open failed", LegacyEnglish.sellOpenFailed(), SellTexts.openFailed(en));
    }

    @Test
    @Order(1)
    void sellSummaryMessages() {
        for (int count : COUNTS) {
            same("balance blocked " + count, LegacyEnglish.sellBalanceBlocked(count), SellTexts.balanceBlocked(en, count));
        }
    }

    @Test
    @Order(1)
    void sellSoldWording() {
        assertEquals("Sold 3x String for $3", SellTexts.sold(en, Component.literal("String"), 3, 3).getString());
        assertEquals("Sold 5 items for $5", SellTexts.sold(en, null, 5, 5).getString());
        assertEquals("1 shulker box was not sold: it has unsellable contents.", SellTexts.shulkerBoxesKept(en, 1).getString());
        assertEquals("2 shulker boxes were not sold: they have unsellable contents.", SellTexts.shulkerBoxesKept(en, 2).getString());
        long resetMillis = (2 * 60 + 14) * 60_000L;
        assertEquals("1 item was not sold: daily sell limit reached, resets in 2h 14m.",
                SellTexts.limitBlocked(en, 1, 0, resetMillis).getString());
        assertEquals("3 items were not sold: daily sell limit reached ($1.000 left, resets in 2h 14m).",
                SellTexts.limitBlocked(en, 3, 1000, resetMillis).getString());
    }

    @Test
    @Order(1)
    void droppedDeliveriesWording() {
        assertEquals("Dropped 1 item", OrdersTexts.droppedDeliveries(en, 1).getString());
        assertEquals("Dropped 64 items", OrdersTexts.droppedDeliveries(en, 64).getString());
    }

    @Test
    @Order(1)
    void sellItemNames() {
        Component[] names = {
                Component.literal("Diamond"),
                Component.translatable("item.minecraft.diamond"),
                Component.translatable("block.minecraft.player_head.named", "Steve"),
                Component.literal("Excalibur").withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC),
                Component.literal("Two ").append(Component.literal("parts").withStyle(ChatFormatting.BLUE)),
                Component.translatable("item.minecraft.diamond").withStyle(ChatFormatting.UNDERLINE),
                Component.translatable("block.minecraft.player_head.named",
                        Component.literal("Alex").withStyle(ChatFormatting.OBFUSCATED)),
                Component.literal("100% %s %1$s"),
        };
        for (Component name : names) {
            same("cannot be sold: " + name.getString(), LegacyEnglish.sellCannotBeSold(name),
                    SellTexts.cannotBeSold(en, Translations.plainName(name)));
        }
    }

    @Test
    @Order(1)
    void textInput() {
        for (String value : new String[]{"", " ", "diamond", "1.5k", "100% %s"}) {
            same("use " + value, LegacyEnglish.textInputName(value, "Use: ", "Type a number"),
                    TextInputUi.resultName(value, v -> TextInputUi.useLabel(en, v),
                            en.tr("economycraft.input.number.type.placeholder")));
            same("search " + value, LegacyEnglish.textInputName(value, "Search: ", "Type to search"),
                    TextInputUi.resultName(value, v -> en.tr("economycraft.input.text.search", v),
                            en.tr("economycraft.input.text.placeholder.search")));
            same("hint " + value, LegacyEnglish.textInputHint(value), TextInputUi.resultHint(en, value));
        }
    }

    @Test
    @Order(1)
    void expiration() {
        long now = 1_700_000_000_000L;
        long hour = 3_600_000L;
        for (long expiresAt : new long[]{0, -5, now - 1, now, now + 1, now + hour, now + hour + 1, now + 2 * hour,
                now + 23 * hour, now + 168 * hour, now + 1000 * hour}) {
            same("expires " + (expiresAt - now), Component.literal(LegacyEnglish.expiresInLabel(expiresAt, now)),
                    ExpirationUtil.expiresIn(en, expiresAt, now));
        }
    }

    @Test
    @Order(1)
    void leaderboards() {
        for (LeaderboardCategory category : LeaderboardCategory.values()) {
            same(category + " title", Component.literal(LegacyEnglish.leaderboardTitle(category)), category.title(en));
            same(category + " hint", LegacyEnglish.hint(LegacyEnglish.leaderboardHint(category)), MenuUiSupport.hint(category.hint(en)));
            same(category + " empty", LegacyEnglish.buttonName(LegacyEnglish.leaderboardEmpty(category), ChatFormatting.YELLOW),
                    MenuUiSupport.buttonName(category.empty(en), ChatFormatting.YELLOW));
            for (long amount : AMOUNTS) {
                same(category + " metric", LegacyEnglish.balanceLore(LegacyEnglish.leaderboardMetric(category), amount),
                        MenuUiSupport.balanceLore(en, category.metricLabel(en), amount));
            }
        }
        for (TransactionCategory category : TransactionCategory.values()) {
            for (boolean active : new boolean[]{true, false}) {
                same(category + " filter", LegacyEnglish.toggleOption(LegacyEnglish.transactionCategory(category), active),
                        MenuUiSupport.toggleOption(category.label(en), active));
            }
        }
    }

    @Test
    @Order(1)
    void transactionRows() {
        List<String> sources = new ArrayList<>(List.of("economycraft:player_payment", "economycraft:admin_add",
                "economycraft:admin_remove", "economycraft:admin_set", "economycraft:admin_reset",
                "economycraft:daily_reward", "economycraft:shop_purchase", "economycraft:shop_sale",
                "economycraft:auction_purchase", "economycraft:order_fulfillment", "economycraft:order_escrow_hold",
                "economycraft:order_escrow_refund", "othermod:bounty"));
        sources.add(null);
        String[] details = {null, "Diamond", "3x Diamond", "3x Excalibur", "Excalibur"};
        String[] items = {null, "minecraft:diamond", "minecraft:not_an_item"};
        String[] names = {null, "", "Steve"};
        int cases = 0;
        for (String source : sources) {
            for (BalanceMutationType type : BalanceMutationType.values()) {
                for (String detail : details) {
                    for (String item : items) {
                        for (String name : names) {
                            for (long amount : new long[]{-1500, 0, 250}) {
                                TransactionEntry entry = new TransactionEntry(Instant.EPOCH, type, UUID.randomUUID(),
                                        "Alex", null, name, amount, 10, 10 + amount, source, detail, item);
                                same("row " + source + "/" + type + "/" + detail + "/" + item + "/" + name,
                                        Component.literal(LegacyEnglish.transactionRowText(entry)),
                                        TransactionsUi.rowText(en, entry));
                                same("type " + source + "/" + type,
                                        Component.literal(LegacyEnglish.styleFor(entry).typeLabel()),
                                        TransactionsUi.typeLabel(en, entry));
                                cases++;
                            }
                        }
                    }
                }
            }
        }
        assertTrue(cases > 5000);
    }

    private static final Component[] ITEM_NAMES = {
            Component.literal("Diamond"),
            Component.translatable("item.minecraft.diamond"),
            Component.literal("Excalibur").withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC),
            Component.literal("100% %s"),
    };

    @Test
    @Order(1)
    void tradeMessages() {
        for (long price : AMOUNTS) {
            for (long tax : new long[]{0, 1, 250}) {
                same("price lore", LegacyEnglish.auctionPriceLore(price, tax),
                        MenuUiSupport.labeledValue(en, en.tr("economycraft.common.price"),
                                MenuUiSupport.moneyWithTax(en, price, tax, true), ChatFormatting.GOLD));
                same("reward lore", LegacyEnglish.ordersRewardLore("Reward", price, tax),
                        MenuUiSupport.labeledValue(en, en.tr("economycraft.orders.label.reward"),
                                MenuUiSupport.moneyWithTax(en, price, tax, false), ChatFormatting.GOLD));
                same("reward per item", LegacyEnglish.ordersRewardLore("Reward per item", price, tax),
                        MenuUiSupport.labeledValue(en, en.tr("economycraft.orders.label.reward_per_item"),
                                MenuUiSupport.moneyWithTax(en, price, tax, false), ChatFormatting.GOLD));
                for (Component name : ITEM_NAMES) {
                    Component shown = Translations.plainName(name);
                    for (int amount : new int[]{1, 2, 64}) {
                        same("listed", LegacyEnglish.auctionListed(amount, name.getString(), price, 0),
                                AuctionTexts.listed(en, amount, shown, price));
                        same("requested", LegacyEnglish.ordersRequested(amount, name.getString(), price + tax, 0),
                                OrdersTexts.requested(en, amount, shown, price + tax));
                        same("fulfilled", LegacyEnglish.ordersFulfilled(amount, name.getString(), "Steve", price, 0),
                                OrdersTexts.fulfilled(en, amount, shown, "Steve", price));
                    }
                }
            }
        }
        for (int stack : new int[]{2, 16, 64}) {
            for (boolean canSell : new boolean[]{true, false}) {
                same("stack action", LegacyEnglish.shopStackAction(canSell, stack),
                        MenuUiSupport.labeledValue(en, en.tr("economycraft.common.shift_click"),
                                ShopTexts.stackAction(en, canSell, stack), ChatFormatting.AQUA));
            }
        }
    }

    @Test
    @Order(1)
    void promptsAndNotifications() {
        ClickEvent event = ChatCompat.runCommandEvent("/eco deliveries");
        assertTrue(event != null, "run_command click event could not be built");
        same("item stored", LegacyEnglish.prompt("Item stored: ", "[Claim]", event),
                ChatCompat.commandPrompt(en.tr("economycraft.common.prompt.item_stored"),
                        en.tr("economycraft.common.prompt.claim"), event));

        for (Component name : ITEM_NAMES) {
            Component shown = Translations.plainName(name);
            for (int amount : new int[]{1, 3, 64}) {
                same("partly fulfilled", LegacyEnglish.prompt(amount + "x " + name.getString() + " of your request has been fulfilled: ", "[Claim]", event),
                        ChatCompat.commandPrompt(en.tr("economycraft.orders.message.partly_fulfilled", amount, shown),
                                en.tr("economycraft.common.prompt.claim"), event));
                same("auction expired", LegacyEnglish.notification(LegacyEnglish.auctionExpired(amount, name.getString())),
                        stored("economycraft.auction.notify.expired", amount, shown));
                same("auction cleared", LegacyEnglish.notification(LegacyEnglish.auctionCleared(amount, name.getString())),
                        stored("economycraft.auction.notify.cleared", amount, shown));
                for (long refund : new long[]{0, 1, 123456}) {
                    String money = EconomyCraft.formatMoneyChat(refund);
                    same("order expired", LegacyEnglish.notification(LegacyEnglish.orderExpired(amount, name.getString(), refund)),
                            stored(OrdersTexts.expiredKey(refund), amount, shown, money));
                    same("order cleared", LegacyEnglish.notification(LegacyEnglish.orderCleared(amount, name.getString(), refund)),
                            stored(OrdersTexts.clearedKey(refund), amount, shown, money));
                }
            }
        }
        same("legacy stored text", LegacyEnglish.notification("Old plain message"),
                NotificationManager.render(en, new JsonPrimitive("Old plain message")));
    }

    @Test
    @Order(1)
    void commandFeedback() {
        for (int count : new int[]{1, 2, 3, 5, 21, 100}) {
            same("removed all " + count, LegacyEnglish.cmdRemovedAllMany(count), CommandTexts.removedAllMany(en, count));
            same("removed players " + count, LegacyEnglish.cmdRemovedPlayers(count), CommandTexts.removedPlayers(en, count));
            for (long amount : AMOUNTS) {
                same("added " + count, LegacyEnglish.cmdAddedMany(amount, count), CommandTexts.addedMany(en, amount, count));
                same("set " + count, LegacyEnglish.cmdSetMany(amount, count), CommandTexts.setMany(en, amount, count));
                same("removed " + count, LegacyEnglish.cmdRemovedMany(amount, count), CommandTexts.removedMany(en, amount, count));
            }
        }
        for (long price : AMOUNTS) {
            for (long tax : new long[]{0, 1, 250}) {
                same("listed item", LegacyEnglish.cmdListedItem(price, 0), CommandTexts.listedItem(en, price));
                same("created request", LegacyEnglish.cmdCreatedRequest(price + tax, 0), CommandTexts.createdRequest(en));
            }
        }

        ClickEvent importEvent = ChatCompat.runCommandEvent("/eco import");
        same("import prompt", LegacyEnglish.prompt("Found an older EconomyCraft setup. ", "[Import]", importEvent),
                ChatCompat.commandPrompt(en.tr("economycraft.join.import_found"),
                        en.tr("economycraft.join.import_label"), importEvent));
        ClickEvent claimEvent = ChatCompat.runCommandEvent("/eco deliveries");
        same("unclaimed prompt", LegacyEnglish.prompt("You have unclaimed items: ", "[Claim]", claimEvent),
                ChatCompat.commandPrompt(en.tr("economycraft.join.unclaimed"),
                        en.tr("economycraft.common.prompt.claim"), claimEvent));
    }

    @Test
    @Order(1)
    void worthMessages() {
        int shown = 0;
        for (Component name : ITEM_NAMES) {
            for (int amount : new int[]{1, 2, 64, Integer.MAX_VALUE}) {
                for (boolean buyable : new boolean[]{true, false}) {
                    for (long unitBuy : new long[]{5, 1000, Long.MAX_VALUE / 2}) {
                        for (long unitSell : new long[]{0, 3, 1000, Long.MAX_VALUE / 2}) {
                            Component legacy = LegacyEnglish.worth(name.getString(), amount, buyable, unitBuy, unitSell);
                            Component current = CommandTexts.worth(en, Translations.plainName(name), amount, buyable, unitBuy, unitSell);
                            assertEquals(legacy == null, current == null, "overflow handling differs");
                            if (legacy != null) {
                                same("worth " + amount + "/" + buyable + "/" + unitBuy + "/" + unitSell, legacy, current);
                                shown++;
                            }
                        }
                    }
                }
            }
        }
        assertTrue(shown > 100);
    }

    private static Component announced(Component message) {
        return message.copy().withStyle(ChatFormatting.GREEN);
    }

    @Test
    @Order(1)
    void adminResetMessages() {
        for (int count : COUNTS) {
            same("auctions " + count, LegacyEnglish.adminAnnounce(LegacyEnglish.resetAuctions(count)),
                    announced(AdminResetTexts.auctionsCleared(en, count)));
            same("orders " + count, LegacyEnglish.adminAnnounce(LegacyEnglish.resetOrders(count)),
                    announced(AdminResetTexts.ordersCleared(en, count)));
            same("items " + count, LegacyEnglish.adminAnnounce(LegacyEnglish.resetItems(count)),
                    announced(AdminResetTexts.itemsRemoved(en, count)));
            for (long starting : AMOUNTS) {
                same("balances " + count, LegacyEnglish.adminAnnounce(LegacyEnglish.resetBalances(count, starting)),
                        announced(AdminResetTexts.balancesReset(en, count, starting)));
            }
            for (int auctions : new int[]{0, 1, 7}) {
                for (int orders : new int[]{0, 1, 7}) {
                    same("everything " + count + "/" + auctions + "/" + orders,
                            LegacyEnglish.adminAnnounce(LegacyEnglish.resetEverything(count, auctions, orders)),
                            announced(AdminResetTexts.everythingReset(en, count, auctions, orders)));
                }
            }
        }
    }

    @Test
    @Order(1)
    void settingsValues() {
        for (String separator : new String[]{".", ",", " ", "'", "%"}) {
            same("separator " + separator, Component.literal(LegacyEnglish.settingsSeparator(separator)),
                    AdminSettingsTexts.separatorValue(en, separator));
        }
        for (String symbol : new String[]{"", "$", "€", "Gold", "%s"}) {
            same("symbol " + symbol, Component.literal(LegacyEnglish.settingsSymbol(symbol)),
                    AdminSettingsTexts.currencySymbolValue(en, symbol));
        }
        for (EconomyConfig.CurrencyPosition position : EconomyConfig.CurrencyPosition.values()) {
            same("position " + position, Component.literal(LegacyEnglish.settingsPosition(position == EconomyConfig.CurrencyPosition.SUFFIX)),
                    AdminSettingsTexts.currencyPositionValue(en, position));
        }
        for (String name : new String[]{"", "Gold", "100% coins"}) {
            same("name " + name, Component.literal(LegacyEnglish.settingsName(name)),
                    AdminSettingsTexts.currencyNameValue(en, name));
        }
        for (long limit : new long[]{-1, 0, 1, 10000}) {
            same("daily limit " + limit, Component.literal(LegacyEnglish.settingsDailyLimit(limit)),
                    AdminSettingsTexts.dailyLimitValue(en, limit));
        }
        for (long value = 0; value <= 400; value++) {
            assertEquals(LegacyEnglish.days(value), AdminSettingsTexts.days(en, value));
            assertEquals(LegacyEnglish.activeDays(value), AdminSettingsTexts.activeDays(en, value));
            assertEquals(LegacyEnglish.minutes(value), AdminSettingsTexts.minutes(en, value));
            assertEquals(LegacyEnglish.hours(value), AdminSettingsTexts.hours(en, value));
            assertEquals(LegacyEnglish.limit(value), AdminSettingsTexts.limit(en, value));
        }
        for (long value : new long[]{1, 2}) {
            same("days", Component.literal(LegacyEnglish.days(value)), en.plural("economycraft.common.days", value, value));
            same("minutes", Component.literal(LegacyEnglish.minutes(value)), en.plural("economycraft.common.minutes", value, value));
            same("hours", Component.literal(LegacyEnglish.hours(value)), en.plural("economycraft.common.hours", value, value));
        }

        same("separator extra", LegacyEnglish.italicHint("Type \"space\" for a blank one."),
                MenuUiSupport.italicHint(en.tr("economycraft.admin.settings.separator.extra", en.string(AdminSettingsTexts.KEYWORD_SPACE))));
        same("symbol extra", LegacyEnglish.italicHint("Type \"none\" for no symbol."),
                MenuUiSupport.italicHint(en.tr("economycraft.admin.settings.currency_symbol.extra", en.string(AdminSettingsTexts.KEYWORD_NONE))));
        same("name extra", LegacyEnglish.italicHint("Type \"none\" to clear it."),
                MenuUiSupport.italicHint(en.tr("economycraft.admin.settings.currency_name.extra", en.string(AdminSettingsTexts.KEYWORD_NONE))));
    }

    @Test
    @Order(1)
    void settingsInputChecks() {
        String[] inputs = {"", "$", "€", "k", "K", "Qa", "qi", "1$", "§a", "a\u0007b",
                "x".repeat(16), "x".repeat(17), "x".repeat(32), "x".repeat(33)};
        for (String input : inputs) {
            assertEquals(LegacyEnglish.symbolProblem(input), EconomyConfig.currencySymbolProblem(input), "symbol " + input);
            assertEquals(LegacyEnglish.nameProblem(input), EconomyConfig.currencyNameProblem(input), "name " + input);
            assertEquals(LegacyEnglish.textProblem(input), EconomyConfig.textProblem(input), "text " + input);

            EconomyConfig.TextProblem symbol = EconomyConfig.currencySymbolIssue(input);
            if (symbol != null) {
                same("symbol rejected " + input, LegacyEnglish.rejected("Currency Symbol", LegacyEnglish.symbolProblem(input)),
                        AdminSettingsTexts.rejected(en, en.tr("economycraft.admin.settings.currency_symbol.name"), symbol));
            }
            EconomyConfig.TextProblem name = EconomyConfig.currencyNameIssue(input);
            if (name != null) {
                same("name rejected " + input, LegacyEnglish.rejected("Currency Name", LegacyEnglish.nameProblem(input)),
                        AdminSettingsTexts.rejected(en, en.tr("economycraft.admin.settings.currency_name.name"), name));
            }
            EconomyConfig.TextProblem text = EconomyConfig.textIssue(input);
            if (text != null) {
                same("separator rejected " + input, LegacyEnglish.rejected("Number Separator", LegacyEnglish.textProblem(input)),
                        AdminSettingsTexts.rejected(en, en.tr("economycraft.admin.settings.separator.name"), text));
            }
        }

        Translator de = Translations.ofLanguage("de_de");
        for (Translator t : new Translator[]{en, de}) {
            assertTrue(AdminSettingsTexts.isKeyword(t, "space", "space", AdminSettingsTexts.KEYWORD_SPACE));
            assertTrue(AdminSettingsTexts.isKeyword(t, "NONE", "none", AdminSettingsTexts.KEYWORD_NONE));
            assertTrue(!AdminSettingsTexts.isKeyword(t, "$", "none", AdminSettingsTexts.KEYWORD_NONE));
        }
    }

    @Test
    @Order(1)
    void shopEditorTexts() {
        for (ChatFormatting color : ShopDisplay.CATEGORY_COLORS) {
            for (ChatFormatting style : new ChatFormatting[]{ChatFormatting.GREEN, color}) {
                same("color " + color, LegacyEnglish.buttonName(ShopDisplay.formatCategoryTitle(color.name()), style),
                        MenuUiSupport.buttonName(AdminShopTexts.colorName(en, color), style));
            }
        }
        for (String name : new String[]{"Ores", "Deep dark", "100% %s"}) {
            for (int count : COUNTS) {
                same("category deleted " + count,
                        Component.literal("Deleted " + name + " and moved " + count
                                + " item" + (count == 1 ? "" : "s") + " to \"Removed items\".").withStyle(ChatFormatting.GREEN),
                        AdminShopTexts.categoryDeleted(en, name, count).withStyle(ChatFormatting.GREEN));
            }
        }
    }

    @Test
    @Order(1)
    void webhookMessages() {
        String[] sources = {null, "economycraft:shop_sale", "othermod:bounty"};
        String[] counterparties = {null, "Steve"};
        for (BalanceMutationType type : BalanceMutationType.values()) {
            for (String source : sources) {
                for (String counterparty : counterparties) {
                    for (long difference : new long[]{-1500, -1, 0, 1, 250, 1_000_000}) {
                        assertEquals(LegacyEnglish.webhookMessage(type, "Alex", counterparty, difference, 4200, source),
                                WebhookTexts.balanceChange(en, type, "Alex", counterparty, difference, 4200, source),
                                type + "/" + source + "/" + counterparty + "/" + difference);
                    }
                }
            }
        }
        for (String source : sources) {
            for (long[] amounts : new long[][]{{100, 100}, {100, 90}, {0, 0}, {1_000_000, 999_000}}) {
                assertEquals(LegacyEnglish.webhookTransfer("Alex", "Steve", amounts[0], amounts[1], source),
                        WebhookTexts.transfer(en, "Alex", "Steve", amounts[0], amounts[1], source));
            }
        }
        for (String key : new String[]{"add", "remove", "set", "payment_sent", "payment_received", "transfer",
                "transfer_with_credit", "someone", "source_suffix"}) {
            EXERCISED.add("economycraft.webhook." + key);
        }
    }

    private static Component stored(String key, Object... args) {
        JsonElement encoded = JsonParser.parseString(NotificationManager.encode(key, args).toString());
        Component rendered = NotificationManager.render(en, encoded);
        assertTrue(rendered != null, "notification did not render: " + encoded);
        return rendered;
    }

    @Test
    @Order(2)
    void everyEnglishTemplateIsAccountedFor() throws Exception {
        Set<String> legacy = new HashSet<>();
        for (JsonElement literal : readJson("/legacy/literals.json").getAsJsonArray("literals")) {
            legacy.add(literal.getAsString());
        }
        assertTrue(legacy.size() > 1000, "legacy literal snapshot looks truncated");

        Set<String> legacyRendered = new HashSet<>();
        for (JsonElement pattern : readJson("/legacy/literals.json").getAsJsonArray("patterns")) {
            legacyRendered.add(renderPattern(pattern.getAsString()));
        }
        assertTrue(legacyRendered.size() > 100, "legacy pattern snapshot looks truncated");

        Set<String> unaccounted = new TreeSet<>();
        for (Map.Entry<String, JsonElement> entry : readJson("/assets/economycraft/translations/en_us.json").entrySet()) {
            String template = entry.getValue().getAsString();
            boolean verbatimLegacy = template.contains("%")
                    ? legacyRendered.contains(en.tr(entry.getKey(), (Object[]) SAMPLE_ARGS).getString())
                    : legacy.contains(template);
            if (!verbatimLegacy && !EXERCISED.contains(entry.getKey()) && !NEW_TEXT.contains(entry.getKey())) {
                unaccounted.add(entry.getKey() + " = " + template);
            }
        }
        assertTrue(unaccounted.isEmpty(),
                "en_us templates that neither match a pre-migration string nor have a differential test:\n"
                        + String.join("\n", unaccounted));
    }

    private static String renderPattern(String pattern) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < pattern.length()) {
            char c = pattern.charAt(i);
            if (c == '%' && i + 1 < pattern.length() && pattern.charAt(i + 1) == '%') {
                out.append('%');
                i += 2;
            } else if (c == '%') {
                int end = pattern.indexOf("$s", i);
                out.append(SAMPLE_ARGS[Integer.parseInt(pattern.substring(i + 1, end)) - 1]);
                i = end + 2;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    private static JsonObject readJson(String resource) throws Exception {
        try (InputStream in = EnglishParityTest.class.getResourceAsStream(resource)) {
            if (in == null) throw new IllegalStateException("Missing test resource " + resource);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}

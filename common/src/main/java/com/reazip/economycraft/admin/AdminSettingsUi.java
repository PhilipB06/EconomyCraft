package com.reazip.economycraft.admin;

import com.reazip.economycraft.EconomyCommands;
import com.reazip.economycraft.EconomyConfig;
import com.reazip.economycraft.EconomyCraft;
import com.reazip.economycraft.EconomyManager;
import com.reazip.economycraft.api.v1.Translations;
import com.reazip.economycraft.api.v1.TranslationsBootstrap;
import com.reazip.economycraft.api.v1.Translator;
import com.reazip.economycraft.util.ClickKind;
import com.reazip.economycraft.util.CompatMenu;
import com.reazip.economycraft.util.EconomyPermissions;
import com.reazip.economycraft.util.EconomyPermissions.Nodes;
import com.reazip.economycraft.util.EconomySounds;
import com.reazip.economycraft.util.ItemsCompat;
import com.reazip.economycraft.util.MenuUiSupport;
import com.reazip.economycraft.util.NumberInputUi;
import com.reazip.economycraft.util.TextInputUi;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.LongFunction;

public final class AdminSettingsUi {
    private AdminSettingsUi() {}

    private static final int SIZE = 45;
    private static final int HEADER = 4;
    private static final int BACK = 36;
    private static final int SETTINGS_ROW_CENTER = 22;
    private static final int[] CATEGORY_SLOTS = {10, 12, 14, 16, 28, 30, 32, 34, 22};

    public static void open(ServerPlayer player, EconomyManager eco) {
        if (!MenuUiSupport.checkOrDeny(player, EconomyPermissions.checkAdmin(player, Nodes.ADMIN_SETTINGS))) return;
        MenuUiSupport.openMenu(player, Translations.of(player).tr("economycraft.admin.settings.name"),
                (id, inv) -> new CategoriesMenu(id, inv, player, eco));
    }

    private static void open(ServerPlayer player, EconomyManager eco, Category category) {
        MenuUiSupport.openMenu(player, category.label(Translations.of(player)),
                (id, inv) -> new SettingsMenu(id, inv, player, eco, category));
    }

    public static void applyRuntimeSettings(MinecraftServer server) {
        if (server == null) return;
        EconomyCommands.resyncCommands(server);
    }

    private static void save(ServerPlayer player) {
        EconomyConfig.save();
        applyRuntimeSettings(player.level().getServer());
    }

    private enum Category {
        ECONOMY(Items.GOLD_INGOT),
        DISPLAY(Items.OAK_SIGN),
        COMMANDS(Items.COMMAND_BLOCK),
        SHOP(Items.EMERALD),
        DYNAMIC_PRICES(Items.REDSTONE),
        AUCTION(Items.CHEST),
        ORDERS(Items.WRITABLE_BOOK),
        TRANSACTION_LOG(Items.MAP),
        LANGUAGE(Items.NAME_TAG);

        final Item icon;

        Category(Item icon) {
            this.icon = icon;
        }

        private String key(String part) {
            return "economycraft.admin.settings.category." + name().toLowerCase(Locale.ROOT) + "." + part;
        }

        Component label(Translator t) {
            return t.tr(key("name"));
        }

        Component description(Translator t) {
            return t.tr(key("desc"));
        }

        List<Setting> settings() {
            List<Setting> out = new ArrayList<>();
            for (Setting setting : Setting.values()) {
                if (setting.category == this && setting.visible()) out.add(setting);
            }
            return out;
        }
    }

    private enum Setting {
        STARTING_BALANCE(Category.ECONOMY, false),
        MAX_BALANCE(Category.ECONOMY, false),
        DAILY_REWARD(Category.ECONOMY, false),
        DAILY_RESET_MODE(Category.ECONOMY, false),
        DAILY_RESET_TIME(Category.ECONOMY, false),
        DAILY_RESET_TIME_ZONE(Category.ECONOMY, true),
        DAILY_COOLDOWN_HOURS(Category.ECONOMY, false),
        TAX_RATE(Category.ECONOMY, false),
        SEPARATOR(Category.DISPLAY, true),
        CURRENCY_SYMBOL(Category.DISPLAY, true),
        CURRENCY_POSITION(Category.DISPLAY, false),
        CURRENCY_NAME(Category.DISPLAY, true),
        SCOREBOARD(Category.DISPLAY, false),
        STANDALONE(Category.COMMANDS, false),
        STANDALONE_ADMIN(Category.COMMANDS, false),
        SHOP(Category.SHOP, false),
        SELL(Category.SHOP, false),
        DAILY_SELL_LIMIT(Category.SHOP, true),
        WORTH(Category.SHOP, false),
        AUTOSELL(Category.SHOP, false),
        AUTOSELL_MAX_ITEMS(Category.SHOP, false),
        DYNAMIC_PRICES(Category.DYNAMIC_PRICES, false),
        DYNAMIC_PRICE_MIN_MULT(Category.DYNAMIC_PRICES, false),
        DYNAMIC_PRICE_MAX_MULT(Category.DYNAMIC_PRICES, false),
        DYNAMIC_PRICE_ACTIVE_DAYS(Category.DYNAMIC_PRICES, true),
        DYNAMIC_PRICE_UPDATE_MINUTES(Category.DYNAMIC_PRICES, false),
        AUCTION(Category.AUCTION, false),
        AUCTION_EXPIRATION_HOURS(Category.AUCTION, true),
        MAX_ACTIVE_AUCTIONS_PER_PLAYER(Category.AUCTION, true),
        ORDERS(Category.ORDERS, false),
        ORDER_EXPIRATION_HOURS(Category.ORDERS, true),
        MAX_ACTIVE_ORDERS_PER_PLAYER(Category.ORDERS, true),
        TRANSACTION_LOG(Category.TRANSACTION_LOG, false),
        TRANSACTION_LOG_RETENTION(Category.TRANSACTION_LOG, false),
        DEFAULT_LANGUAGE(Category.LANGUAGE, true),
        FORCE_LANGUAGE(Category.LANGUAGE, true);

        final Category category;
        final boolean hasExtra;

        Setting(Category category, boolean hasExtra) {
            this.category = category;
            this.hasExtra = hasExtra;
        }

        private String key(String part) {
            return "economycraft.admin.settings." + name().toLowerCase(Locale.ROOT) + "." + part;
        }

        boolean visible() {
            boolean cooldown = EconomyConfig.get().dailyReset.mode == EconomyConfig.DailyResetMode.COOLDOWN;
            return switch (this) {
                case DAILY_RESET_TIME, DAILY_RESET_TIME_ZONE -> !cooldown;
                case DAILY_COOLDOWN_HOURS -> cooldown;
                default -> true;
            };
        }

        Component label(Translator t) {
            return t.tr(key("name"));
        }

        Component description(Translator t) {
            return t.tr(key("desc"));
        }

        Component extra(Translator t) {
            return switch (this) {
                case SEPARATOR -> t.tr(key("extra"), t.string(AdminSettingsTexts.KEYWORD_SPACE));
                case CURRENCY_SYMBOL, CURRENCY_NAME, DAILY_RESET_TIME_ZONE -> t.tr(key("extra"), t.string(AdminSettingsTexts.KEYWORD_NONE));
                default -> t.tr(key("extra"));
            };
        }
    }

    private static int[] settingSlots(int count) {
        int[] slots = new int[count];
        boolean spaced = count <= 4;
        int first = spaced ? SETTINGS_ROW_CENTER - (count - 1) : SETTINGS_ROW_CENTER - count / 2;
        for (int i = 0; i < count; i++) {
            slots[i] = first + (spaced ? 2 * i : i);
        }
        return slots;
    }

    private static int indexOf(int[] slots, int slot) {
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == slot) return i;
        }
        return -1;
    }

    private static class CategoriesMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager eco;
        private final SimpleContainer container = new SimpleContainer(SIZE);
        private final Category[] categories = Category.values();

        CategoriesMenu(int id, Inventory inv, ServerPlayer viewer, EconomyManager eco) {
            super(MenuType.GENERIC_9x5, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.eco = eco;

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, SIZE)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + 5 * 18 + 14)) {
                this.addSlot(slot);
            }
            render();
        }

        private void render() {
            container.clearContent();

            container.setItem(HEADER, MenuUiSupport.button(Items.BOOK, t.tr("economycraft.admin.settings.header.name"), ChatFormatting.YELLOW,
                    MenuUiSupport.hint(t.tr("economycraft.admin.settings.header.desc")),
                    MenuUiSupport.hint(t.tr("economycraft.admin.settings.saves_to_config"))));

            for (int i = 0; i < categories.length && i < CATEGORY_SLOTS.length; i++) {
                Category category = categories[i];
                container.setItem(CATEGORY_SLOTS[i], MenuUiSupport.button(category.icon, category.label(t), ChatFormatting.AQUA,
                        MenuUiSupport.hint(category.description(t)),
                        MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.settings.name"), String.valueOf(category.settings().size()),
                                MenuUiSupport.LABEL_PRIMARY_COLOR),
                        MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), t.tr("economycraft.admin.settings.open"),
                                MenuUiSupport.LABEL_SECONDARY_COLOR)));
            }

            container.setItem(BACK, MenuUiSupport.backButton(t));
            MenuUiSupport.fillBackground(container);
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= SIZE) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            if (slot == BACK) {
                EconomySounds.click(viewer);
                AdminUi.open(viewer, eco);
                return true;
            }

            int index = indexOf(CATEGORY_SLOTS, slot);
            if (index < 0 || index >= categories.length) return true;
            EconomySounds.click(viewer);
            open(viewer, eco, categories[index]);
            return true;
        }
    }

    private static class SettingsMenu extends CompatMenu {
        private final ServerPlayer viewer;
        private final Translator t;
        private final EconomyManager eco;
        private final SimpleContainer container = new SimpleContainer(SIZE);
        private final Category category;
        private final List<Setting> settings;
        private final int[] slots;

        SettingsMenu(int id, Inventory inv, ServerPlayer viewer, EconomyManager eco, Category category) {
            super(MenuType.GENERIC_9x5, id);
            this.viewer = viewer;
            this.t = Translations.of(viewer);
            this.eco = eco;
            this.category = category;
            this.settings = category.settings();
            this.slots = settingSlots(settings.size());

            for (Slot slot : MenuUiSupport.readOnlyGridSlots(container, SIZE)) {
                this.addSlot(slot);
            }
            for (Slot slot : MenuUiSupport.playerInventorySlots(inv, 18 + 5 * 18 + 14)) {
                this.addSlot(slot);
            }
            render();
        }

        private void render() {
            container.clearContent();
            EconomyConfig config = EconomyConfig.get();

            container.setItem(HEADER, MenuUiSupport.button(category.icon, category.label(t), ChatFormatting.YELLOW,
                    MenuUiSupport.hint(category.description(t)),
                    MenuUiSupport.hint(t.tr("economycraft.admin.settings.saves_to_config"))));

            for (int i = 0; i < settings.size(); i++) {
                container.setItem(slots[i], buildItem(settings.get(i), config));
            }

            container.setItem(BACK, MenuUiSupport.backButton(t));
            MenuUiSupport.fillBackground(container);
        }

        private static Component money(long amount) {
            return Component.literal(EconomyCraft.formatMoney(amount));
        }

        private ItemStack buildItem(Setting setting, EconomyConfig config) {
            return switch (setting) {
                case STARTING_BALANCE -> valueItem(setting, Items.GOLD_INGOT, money(config.economy.startingBalance));
                case MAX_BALANCE -> valueItem(setting, Items.GOLD_BLOCK, money(config.economy.maxBalance));
                case DAILY_REWARD -> valueItem(setting, Items.CLOCK, money(config.economy.dailyReward));
                case DAILY_RESET_MODE -> valueItem(setting, Items.DAYLIGHT_DETECTOR,
                        AdminSettingsTexts.dailyResetModeValue(t, config.dailyReset.mode));
                case DAILY_RESET_TIME -> valueItem(setting, Items.SUNFLOWER, Component.literal(config.dailyReset.time));
                case DAILY_RESET_TIME_ZONE -> valueItem(setting, Items.COMPASS,
                        AdminSettingsTexts.timeZoneValue(t, config.dailyReset.timeZone));
                case DAILY_COOLDOWN_HOURS -> valueItem(setting, Items.REPEATER,
                        Component.literal(AdminSettingsTexts.hours(t, config.dailyReset.cooldownHours)));
                case DAILY_SELL_LIMIT -> valueItem(setting, Items.HOPPER, AdminSettingsTexts.dailyLimitValue(t, config.selling.dailyLimit));
                case TAX_RATE -> valueItem(setting, Items.PAPER, Component.literal(AdminSettingsTexts.percent(config.economy.taxRate)));
                case SEPARATOR -> valueItem(setting, Items.NAME_TAG, AdminSettingsTexts.separatorValue(t, config.display.balanceSeparator));
                case CURRENCY_SYMBOL -> valueItem(setting, Items.GOLD_NUGGET, AdminSettingsTexts.currencySymbolValue(t, config.display.currencySymbol));
                case CURRENCY_POSITION -> valueItem(setting, Items.ARROW, AdminSettingsTexts.currencyPositionValue(t, config.display.currencySymbolPosition));
                case CURRENCY_NAME -> valueItem(setting, Items.WRITABLE_BOOK, AdminSettingsTexts.currencyNameValue(t, config.display.currencyName));
                case SCOREBOARD -> toggleItem(setting, config.display.scoreboardEnabled);
                case SHOP -> toggleItem(setting, config.shop.enabled);
                case AUCTION -> toggleItem(setting, config.auction.enabled);
                case ORDERS -> toggleItem(setting, config.orders.enabled);
                case SELL -> toggleItem(setting, config.selling.enabled);
                case WORTH -> toggleItem(setting, config.selling.worthEnabled);
                case AUTOSELL -> toggleItem(setting, config.autosell.enabled);
                case AUTOSELL_MAX_ITEMS -> valueItem(setting, Items.HOPPER_MINECART,
                        Component.literal(String.valueOf(config.autosell.maxItems)));
                case STANDALONE -> toggleItem(setting, config.commands.standalone);
                case STANDALONE_ADMIN -> toggleItem(setting, config.commands.standaloneAdmin);
                case TRANSACTION_LOG -> toggleItem(setting, config.transactionLog.enabled);
                case TRANSACTION_LOG_RETENTION -> valueItem(setting, Items.MAP,
                        Component.literal(AdminSettingsTexts.days(t, config.transactionLog.retentionDays)));
                case DYNAMIC_PRICES -> dynamicPricesItem(config);
                case DYNAMIC_PRICE_MIN_MULT -> valueItem(setting, Items.PAPER,
                        Component.literal(EconomyCraft.formatMultiplier(config.dynamicPrices.minMultiplier)));
                case DYNAMIC_PRICE_MAX_MULT -> valueItem(setting, Items.PAPER,
                        Component.literal(EconomyCraft.formatMultiplier(config.dynamicPrices.maxMultiplier)));
                case DYNAMIC_PRICE_ACTIVE_DAYS -> valueItem(setting, Items.CLOCK,
                        Component.literal(AdminSettingsTexts.activeDays(t, config.dynamicPrices.minActiveDays)));
                case DYNAMIC_PRICE_UPDATE_MINUTES -> valueItem(setting, Items.REPEATER,
                        Component.literal(AdminSettingsTexts.minutes(t, config.dynamicPrices.updateMinutes)));
                case ORDER_EXPIRATION_HOURS -> valueItem(setting, Items.CLOCK,
                        Component.literal(AdminSettingsTexts.hours(t, config.orders.expirationHours)));
                case AUCTION_EXPIRATION_HOURS -> valueItem(setting, Items.CLOCK,
                        Component.literal(AdminSettingsTexts.hours(t, config.auction.expirationHours)));
                case MAX_ACTIVE_ORDERS_PER_PLAYER -> valueItem(setting, Items.WRITABLE_BOOK,
                        Component.literal(AdminSettingsTexts.limit(t, config.orders.maxActivePerPlayer)));
                case MAX_ACTIVE_AUCTIONS_PER_PLAYER -> valueItem(setting, Items.CHEST,
                        Component.literal(AdminSettingsTexts.limit(t, config.auction.maxActivePerPlayer)));
                case DEFAULT_LANGUAGE -> languageItem(setting, AdminSettingsTexts.languageValue(t, Translations.defaultLanguage()));
                case FORCE_LANGUAGE -> toggleItem(setting, config.language.forceLanguage);
            };
        }

        private ItemStack dynamicPricesItem(EconomyConfig config) {
            List<Component> lore = new ArrayList<>();
            lore.add(MenuUiSupport.hint(Setting.DYNAMIC_PRICES.description(t)));
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"),
                    AdminSettingsTexts.onOff(t, config.dynamicPrices.enabled), MenuUiSupport.LABEL_PRIMARY_COLOR));
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.admin.settings.current_multiplier"),
                    EconomyCraft.formatMultiplier(eco.getDynamicPriceMultiplier()), MenuUiSupport.LABEL_PRIMARY_COLOR));
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"),
                    AdminSettingsTexts.toggleAction(t, config.dynamicPrices.enabled), MenuUiSupport.LABEL_SECONDARY_COLOR));
            return MenuUiSupport.button(
                    config.dynamicPrices.enabled ? ItemsCompat.limeStainedGlassPane() : ItemsCompat.redStainedGlassPane(),
                    Setting.DYNAMIC_PRICES.label(t), config.dynamicPrices.enabled ? ChatFormatting.GREEN : ChatFormatting.RED,
                    lore.toArray(new Component[0]));
        }

        private ItemStack valueItem(Setting setting, Item icon, Component current) {
            List<Component> lore = new ArrayList<>();
            lore.add(MenuUiSupport.hint(setting.description(t)));
            if (setting.hasExtra) lore.add(MenuUiSupport.italicHint(setting.extra(t)));
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"), current, MenuUiSupport.LABEL_PRIMARY_COLOR));
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), t.tr("economycraft.admin.settings.change_it"),
                    MenuUiSupport.LABEL_SECONDARY_COLOR));
            return MenuUiSupport.button(icon, setting.label(t), ChatFormatting.AQUA, lore.toArray(new Component[0]));
        }

        private ItemStack toggleItem(Setting setting, boolean enabled) {
            List<Component> lore = new ArrayList<>();
            lore.add(MenuUiSupport.hint(setting.description(t)));
            if (setting.hasExtra) lore.add(MenuUiSupport.italicHint(setting.extra(t)));
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"), AdminSettingsTexts.onOff(t, enabled),
                    MenuUiSupport.LABEL_PRIMARY_COLOR));
            lore.add(MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), AdminSettingsTexts.toggleAction(t, enabled),
                    MenuUiSupport.LABEL_SECONDARY_COLOR));
            return MenuUiSupport.button(
                    enabled ? ItemsCompat.limeStainedGlassPane() : ItemsCompat.redStainedGlassPane(),
                    setting.label(t),
                    enabled ? ChatFormatting.GREEN : ChatFormatting.RED,
                    lore.toArray(new Component[0]));
        }

        private ItemStack languageItem(Setting setting, Component current) {
            return MenuUiSupport.button(Items.NAME_TAG, setting.label(t), ChatFormatting.AQUA,
                    MenuUiSupport.hint(setting.description(t)),
                    MenuUiSupport.italicHint(setting.extra(t)),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.now"), current, MenuUiSupport.LABEL_PRIMARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.click"), t.tr("economycraft.admin.settings.language.next"),
                            MenuUiSupport.LABEL_SECONDARY_COLOR),
                    MenuUiSupport.labeledValue(t, t.tr("economycraft.common.right_click"), t.tr("economycraft.admin.settings.language.previous"),
                            MenuUiSupport.LABEL_SECONDARY_COLOR));
        }

        private void cycleDefaultLanguage(boolean backwards) {
            List<String> options = new ArrayList<>(Translations.languages());
            int next = Math.floorMod(options.indexOf(Translations.defaultLanguage()) + (backwards ? -1 : 1), options.size());
            EconomyConfig.get().language.defaultLanguage = options.get(next);
            applyLanguageChange();
        }

        private void toggleForceLanguage() {
            EconomyConfig.Language language = EconomyConfig.get().language;
            language.forceLanguage = !language.forceLanguage;
            applyLanguageChange();
        }

        private void applyLanguageChange() {
            save(viewer);
            TranslationsBootstrap.load(viewer.level().getServer());
            eco.refreshScoreboardTitle();
            open(viewer, eco, category);
        }

        private void reopenAfterSave(ServerPlayer p) {
            save(p);
            EconomySounds.click(p);
            open(p, eco, category);
        }

        private void editMoney(Setting setting, long current, long min, Item icon,
                               java.util.function.LongConsumer apply) {
            editMoney(setting, current, min, EconomyManager.maxBalance(), icon, apply);
        }

        private void editMoney(Setting setting, long current, long min, long max, Item icon,
                               java.util.function.LongConsumer apply) {
            NumberInputUi.openMoney(viewer, setting.label(t), new ItemStack(icon), setting.label(t), current, min,
                    max,
                    (p, next) -> {
                        apply.accept(next);
                        reopenAfterSave(p);
                    },
                    p -> open(p, eco, category));
        }

        private void editPercent(Setting setting, double current, Item icon,
                                 java.util.function.DoubleConsumer apply) {
            NumberInputUi.openDecimal(viewer, setting.label(t), new ItemStack(icon), setting.label(t),
                    Math.round(current * 10000), 0, 10000, "%",
                    (p, hundredths) -> {
                        apply.accept(hundredths / 10000.0);
                        reopenAfterSave(p);
                    },
                    p -> open(p, eco, category));
        }

        private void editWhole(Setting setting, long current, long min, int[] steps, LongFunction<String> format, Item icon,
                               java.util.function.LongConsumer apply, boolean refreshPrices) {
            editWhole(setting, current, min, Integer.MAX_VALUE, steps, format, icon, apply, refreshPrices);
        }

        private void editWhole(Setting setting, long current, long min, long max, int[] steps, LongFunction<String> format,
                               Item icon, java.util.function.LongConsumer apply, boolean refreshPrices) {
            NumberInputUi.openWhole(viewer, setting.label(t), new ItemStack(icon), setting.label(t), current,
                    min, max, steps, format, setting.hasExtra ? setting.extra(t) : null,
                    (p, next) -> {
                        apply.accept(next);
                        save(p);
                        if (refreshPrices) eco.refreshDynamicPrices();
                        EconomySounds.click(p);
                        open(p, eco, category);
                    },
                    p -> open(p, eco, category));
        }

        private void editMultiplier(Setting setting, double current, Item icon,
                                    java.util.function.DoubleConsumer apply) {
            NumberInputUi.openDecimal(viewer, setting.label(t), new ItemStack(icon), setting.label(t),
                    Math.round(current * 100), Math.round(EconomyConfig.MIN_DYNAMIC_PRICE_MULTIPLIER * 100),
                    NumberInputUi.NO_MAX, "x",
                    (p, hundredths) -> {
                        apply.accept(hundredths / 100.0);
                        EconomyConfig.normalizeDynamicPriceBounds();
                        save(p);
                        eco.refreshDynamicPrices();
                        EconomySounds.click(p);
                        open(p, eco, category);
                    },
                    p -> open(p, eco, category));
        }

        private void editCurrencyText(Setting setting, String current, Item icon, Component placeholder,
                                      java.util.function.Function<String, EconomyConfig.TextProblem> problem,
                                      java.util.function.Consumer<String> apply) {
            TextInputUi.open(viewer, setting.label(t), current, icon, v -> TextInputUi.useLabel(t, v), placeholder,
                    (p, text) -> {
                        String value = AdminSettingsTexts.isKeyword(t, text, "none", AdminSettingsTexts.KEYWORD_NONE) ? "" : text.trim();
                        EconomyConfig.TextProblem error = problem.apply(value);
                        if (error != null) {
                            rejectText(p, setting, error);
                        } else {
                            apply.accept(value);
                            save(p);
                            EconomySounds.click(p);
                        }
                        open(p, eco, category);
                    });
        }

        private void rejectText(ServerPlayer player, Setting setting, EconomyConfig.TextProblem error) {
            EconomySounds.failure(player);
            player.sendSystemMessage(AdminSettingsTexts.rejected(t, setting.label(t), error));
        }

        @Override
        protected boolean onClick(int slot, int dragType, ClickKind kind, Player player) {
            if (slot < 0 || slot >= SIZE) return false;
            if (kind != ClickKind.PICKUP && kind != ClickKind.QUICK_MOVE) return true;

            if (slot == BACK) {
                EconomySounds.click(viewer);
                AdminSettingsUi.open(viewer, eco);
                return true;
            }

            int index = indexOf(slots, slot);
            if (index < 0) return true;

            Setting setting = settings.get(index);
            EconomySounds.click(viewer);
            EconomyConfig config = EconomyConfig.get();
            switch (setting) {
                case STARTING_BALANCE -> editMoney(setting, config.economy.startingBalance, 0, Items.GOLD_INGOT,
                        v -> EconomyConfig.get().economy.startingBalance = v);
                case MAX_BALANCE -> editMoney(setting, config.economy.maxBalance, 1, EconomyManager.ABSOLUTE_MAX_BALANCE,
                        Items.GOLD_BLOCK, v -> EconomyConfig.get().economy.maxBalance = v);
                case DAILY_REWARD -> editMoney(setting, config.economy.dailyReward, 0, Items.CLOCK,
                        v -> EconomyConfig.get().economy.dailyReward = v);
                case DAILY_RESET_MODE -> {
                    config.dailyReset.mode = config.dailyReset.mode == EconomyConfig.DailyResetMode.COOLDOWN
                            ? EconomyConfig.DailyResetMode.TIME : EconomyConfig.DailyResetMode.COOLDOWN;
                    save(viewer);
                    open(viewer, eco, category);
                }
                case DAILY_RESET_TIME -> TextInputUi.open(viewer, setting.label(t), config.dailyReset.time, Items.SUNFLOWER,
                        v -> TextInputUi.useLabel(t, v), t.tr("economycraft.admin.settings.daily_reset_time.placeholder"),
                        (p, text) -> {
                            EconomyConfig.TextProblem error = EconomyConfig.resetTimeIssue(text);
                            if (error != null) {
                                rejectText(p, setting, error);
                            } else {
                                EconomyConfig.get().dailyReset.time = EconomyConfig.formatResetTime(EconomyConfig.parseResetTime(text));
                                save(p);
                                EconomySounds.click(p);
                            }
                            open(p, eco, category);
                        });
                case DAILY_RESET_TIME_ZONE -> TextInputUi.open(viewer, setting.label(t), config.dailyReset.timeZone, Items.COMPASS,
                        v -> TextInputUi.useLabel(t, v), t.tr("economycraft.admin.settings.daily_reset_time_zone.placeholder"),
                        (p, text) -> {
                            String value = AdminSettingsTexts.isKeyword(t, text, "none", AdminSettingsTexts.KEYWORD_NONE) ? "" : text.trim();
                            EconomyConfig.TextProblem error = EconomyConfig.timeZoneIssue(value);
                            if (error != null) {
                                rejectText(p, setting, error);
                            } else {
                                EconomyConfig.get().dailyReset.timeZone = value.isEmpty() ? "" : EconomyConfig.resolveTimeZone(value).getId();
                                save(p);
                                EconomySounds.click(p);
                            }
                            open(p, eco, category);
                        });
                case DAILY_COOLDOWN_HOURS -> editWhole(setting, config.dailyReset.cooldownHours,
                        EconomyConfig.MIN_DAILY_COOLDOWN_HOURS, new int[]{24, 6, 1},
                        v -> AdminSettingsTexts.hours(t, v), Items.REPEATER,
                        v -> EconomyConfig.get().dailyReset.cooldownHours = (int) v, false);
                case DAILY_SELL_LIMIT -> NumberInputUi.openMoney(viewer, setting.label(t), new ItemStack(Items.HOPPER), setting.label(t),
                        config.selling.dailyLimit, 0, EconomyManager.maxBalance(),
                        t.string("economycraft.admin.settings.no_limit"), setting.extra(t),
                        (p, next) -> {
                            EconomyConfig.get().selling.dailyLimit = next;
                            reopenAfterSave(p);
                        },
                        p -> open(p, eco, category));
                case TAX_RATE -> editPercent(setting, config.economy.taxRate, Items.PAPER,
                        v -> EconomyConfig.get().economy.taxRate = v);
                case SEPARATOR -> TextInputUi.open(viewer, t.tr("economycraft.admin.settings.separator.title"),
                        config.display.balanceSeparator, Items.NAME_TAG, v -> TextInputUi.useLabel(t, v),
                        t.tr("economycraft.admin.settings.separator.placeholder"),
                        (p, text) -> {
                            String separator = AdminSettingsTexts.isKeyword(t, text, "space", AdminSettingsTexts.KEYWORD_SPACE)
                                    ? " " : text.substring(0, 1);
                            EconomyConfig.TextProblem error = EconomyConfig.textIssue(separator);
                            if (error != null) {
                                rejectText(p, setting, error);
                            } else {
                                EconomyConfig.get().display.balanceSeparator = separator;
                                save(p);
                                EconomySounds.click(p);
                            }
                            open(p, eco, category);
                        });
                case CURRENCY_SYMBOL -> editCurrencyText(setting, config.display.currencySymbol, Items.GOLD_NUGGET,
                        t.tr("economycraft.admin.settings.currency_symbol.placeholder"), EconomyConfig::currencySymbolIssue,
                        v -> EconomyConfig.get().display.currencySymbol = v);
                case CURRENCY_POSITION -> {
                    config.display.currencySymbolPosition =
                            config.display.currencySymbolPosition == EconomyConfig.CurrencyPosition.SUFFIX
                                    ? EconomyConfig.CurrencyPosition.PREFIX : EconomyConfig.CurrencyPosition.SUFFIX;
                    save(viewer);
                    render();
                }
                case CURRENCY_NAME -> editCurrencyText(setting, config.display.currencyName, Items.WRITABLE_BOOK,
                        t.tr("economycraft.common.input.type_name"), EconomyConfig::currencyNameIssue,
                        v -> EconomyConfig.get().display.currencyName = v);
                case SCOREBOARD -> {
                    eco.toggleScoreboard();
                    applyRuntimeSettings(viewer.level().getServer());
                    render();
                }
                case SHOP -> {
                    config.shop.enabled = !config.shop.enabled;
                    save(viewer);
                    render();
                }
                case AUCTION -> {
                    config.auction.enabled = !config.auction.enabled;
                    save(viewer);
                    render();
                }
                case ORDERS -> {
                    config.orders.enabled = !config.orders.enabled;
                    save(viewer);
                    render();
                }
                case SELL -> {
                    config.selling.enabled = !config.selling.enabled;
                    save(viewer);
                    render();
                }
                case WORTH -> {
                    config.selling.worthEnabled = !config.selling.worthEnabled;
                    save(viewer);
                    render();
                }
                case AUTOSELL -> {
                    config.autosell.enabled = !config.autosell.enabled;
                    save(viewer);
                    render();
                }
                case AUTOSELL_MAX_ITEMS -> editWhole(setting, config.autosell.maxItems,
                        EconomyConfig.MIN_AUTOSELL_ITEMS, EconomyConfig.MAX_AUTOSELL_ITEMS, new int[]{10, 5, 1},
                        String::valueOf, Items.HOPPER_MINECART,
                        v -> EconomyConfig.get().autosell.maxItems = (int) v, false);
                case STANDALONE -> {
                    config.commands.standalone = !config.commands.standalone;
                    save(viewer);
                    render();
                }
                case STANDALONE_ADMIN -> {
                    config.commands.standaloneAdmin = !config.commands.standaloneAdmin;
                    save(viewer);
                    render();
                }
                case TRANSACTION_LOG -> {
                    config.transactionLog.enabled = !config.transactionLog.enabled;
                    save(viewer);
                    render();
                }
                case TRANSACTION_LOG_RETENTION -> editWhole(setting, config.transactionLog.retentionDays,
                        EconomyConfig.MIN_TRANSACTION_LOG_RETENTION_DAYS, new int[]{30, 7, 1},
                        v -> AdminSettingsTexts.days(t, v), Items.MAP,
                        v -> EconomyConfig.get().transactionLog.retentionDays = (int) v, false);
                case DYNAMIC_PRICES -> {
                    config.dynamicPrices.enabled = !config.dynamicPrices.enabled;
                    save(viewer);
                    eco.refreshDynamicPrices();
                    render();
                }
                case DYNAMIC_PRICE_MIN_MULT -> editMultiplier(setting, config.dynamicPrices.minMultiplier, Items.PAPER,
                        v -> EconomyConfig.get().dynamicPrices.minMultiplier = v);
                case DYNAMIC_PRICE_MAX_MULT -> editMultiplier(setting, config.dynamicPrices.maxMultiplier, Items.PAPER,
                        v -> EconomyConfig.get().dynamicPrices.maxMultiplier = v);
                case DYNAMIC_PRICE_ACTIVE_DAYS -> editWhole(setting, config.dynamicPrices.minActiveDays, 0,
                        new int[]{30, 7, 1}, v -> AdminSettingsTexts.activeDays(t, v), Items.CLOCK,
                        v -> EconomyConfig.get().dynamicPrices.minActiveDays = (int) v, true);
                case DYNAMIC_PRICE_UPDATE_MINUTES -> editWhole(setting, config.dynamicPrices.updateMinutes,
                        EconomyConfig.MIN_DYNAMIC_PRICE_UPDATE_MINUTES, new int[]{60, 10, 1},
                        v -> AdminSettingsTexts.minutes(t, v), Items.REPEATER,
                        v -> EconomyConfig.get().dynamicPrices.updateMinutes = (int) v, false);
                case ORDER_EXPIRATION_HOURS -> editWhole(setting, config.orders.expirationHours, 0,
                        new int[]{168, 24, 1}, v -> AdminSettingsTexts.hours(t, v), Items.CLOCK,
                        v -> EconomyConfig.get().orders.expirationHours = (int) v, false);
                case AUCTION_EXPIRATION_HOURS -> editWhole(setting, config.auction.expirationHours, 0,
                        new int[]{168, 24, 1}, v -> AdminSettingsTexts.hours(t, v), Items.CLOCK,
                        v -> EconomyConfig.get().auction.expirationHours = (int) v, false);
                case MAX_ACTIVE_ORDERS_PER_PLAYER -> editWhole(setting, config.orders.maxActivePerPlayer, 0,
                        new int[]{100, 10, 5, 1}, v -> AdminSettingsTexts.limit(t, v), Items.WRITABLE_BOOK,
                        v -> EconomyConfig.get().orders.maxActivePerPlayer = (int) v, false);
                case MAX_ACTIVE_AUCTIONS_PER_PLAYER -> editWhole(setting, config.auction.maxActivePerPlayer, 0,
                        new int[]{100, 10, 5, 1}, v -> AdminSettingsTexts.limit(t, v), Items.CHEST,
                        v -> EconomyConfig.get().auction.maxActivePerPlayer = (int) v, false);
                case DEFAULT_LANGUAGE -> cycleDefaultLanguage(kind == ClickKind.PICKUP && dragType == 1);
                case FORCE_LANGUAGE -> toggleForceLanguage();
            }
            return true;
        }
    }
}

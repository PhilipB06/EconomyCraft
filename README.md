# EconomyCraft

A server-side economy for Fabric and NeoForge.

**Add-On:** [EconomyCraft Bounties](https://modrinth.com/mod/economycraft-bounties)

---

## The `/eco` menu

| Button            | Description                                                                                                              |
|-------------------|--------------------------------------------------------------------------------------------------------------------------|
| **Shop**          | Buy and sell at fixed prices with unlimited stock. Left-click buys, right-click sells, shift-click uses the bulk amount. |
| **Auction House** | Buy items other players have listed, or list your own.                                                                   |
| **Sell Items**    | Drop items in, check the total, confirm. Unpriced items can't be sold. Damaged items sell for less, enchanted for more.  |
| **Orders**        | Request an item, amount and price. Other players fill the order, also in parts, and get paid.                            |
| **Daily Reward**  | Claims the daily payout, then shows the time until the next one.                                                         |
| **Pay a Player**  | Send money to another player.                                                                                            |
| **Leaderboards**  | Top Balances, Earners, Spenders, Sellers, Buyers and Traders.                                                            |
| **Item Value**    | The buy and sell price of any item.                                                                                      |
| **Deliveries**    | Items that couldn't be delivered directly (full inventory/completed while offline).                                      |
| **Transactions**  | Your recent balance history.                                                                                             |

Each screen also has a command: `/bal`, `/pay`, `/daily`, `/shop`, `/ah`, `/auction`, `/sell`, `/autosell`, `/worth`, `/orders`, `/deliveries`, `/transactions`.

Amounts can be typed as shorthand in commands and menus: `500`, `1.5k`, `20M`, `3B`, `2T`, `2.5Qa`, `1Qi`.

---

## The Admin (`/eco admin`) menu

### Shop editor

Browse the categories and click an item to edit it.

- **Category editor**: right-click a category to rename it, change its color, icon or visibility, or exclude it from dynamic pricing. Deleting a category moves its items to **Removed items**.
- **Add item**: pick any item in the game or from your inventory. New items can't be sold until you set a sell price. Custom names, enchantments and container contents are kept.
- **Buy Price / Sell Price**: the price of one item. `0` turns buying or selling off.
- **Dynamic Pricing**: exclude this item from dynamic pricing.
- **Bulk Amount**: how many items a shift-click buys or sells.
- **Category**: the shop page the item is on. `blocks.wood` creates a sub-page.
- **Remove**: takes the item out of the shop. Its price is kept.
- **Removed items**: click a removed item to put it back with its old price.

### Dynamic shop pricing

Optional and off by default (`dynamic_prices.enabled`). Buy prices are scaled by:

```
current price = base price × median balance of active players / starting balance
```

The scale stays between `dynamic_prices.min_multiplier` and `dynamic_prices.max_multiplier` and is updated every `dynamic_prices.update_minutes`. Sell prices never change. Categories and items can be excluded in the Shop editor.

### Settings

Edit every `config.json` option in-game. If you edit the files by hand, use **Reload from disk** in the admin menu.

### Players

Pick any player, online or offline, to give, take or set their balance, remove them from the economy, or change their max active orders and auctions.

### Reset Tools

| Tool                        | What it does                                                                                                     |
|-----------------------------|------------------------------------------------------------------------------------------------------------------|
| **Reset All Balances**      | Sets every balance back to `economy.starting_balance`.                                                           |
| **Reset Daily Reward Data** | Everyone can claim their daily reward again.                                                                     |
| **Reset Daily Sell Limits** | Everyone's daily sell limit starts over.                                                                         |
| **Clear Auctions**          | Cancels every listing. Items are returned to sellers' deliveries.                                             |
| **Clear Orders**            | Cancels every order. The reserved money is refunded.                                                             |
| **Remove All Items**        | Removes every item from the shop. They can be put back from **Removed items**.                                   |
| **Reset Shop Prices**       | Restores the default prices and categories. Custom items are deleted, the old `prices.json` is kept as a backup. |
| **Reset Entire Economy**    | Resets balances, daily rewards, sell limits and leaderboards. Clears auctions, orders and the transaction log.   |

None of the tools touch permission settings.

### Admin commands

`/eco addmoney`, `/eco setmoney`, `/eco removemoney`, `/eco removeplayer`.

---

## Permissions

Admin nodes default to OP, command nodes default to everyone. A permission plugin can change both.

### Admin nodes

| Node                          | Grants                                                                                        |
|-------------------------------|-----------------------------------------------------------------------------------------------|
| `economycraft.admin`          | Everything below                                                                              |
| `economycraft.admin.players`  | `/eco addmoney`, `/eco setmoney`, `/eco removemoney`, `/eco removeplayer`, the Players screen |
| `economycraft.admin.settings` | The Settings screen                                                                           |
| `economycraft.admin.shop`     | The Shop editor (from the admin menu or the edit button in the shop)                          |
| `economycraft.admin.reload`   | The **Reload from disk** button                                                               |
| `economycraft.admin.reset`    | The Reset Tools screen                                                                        |

### Command nodes

| Node                                | Grants              |
|-------------------------------------|---------------------|
| `economycraft.command.menu`         | `/eco`, `/eco menu` |
| `economycraft.command.balance`      | `/bal`              |
| `economycraft.command.pay`          | `/pay`              |
| `economycraft.command.shop`         | `/shop`             |
| `economycraft.command.auction`      | `/ah`, `/auction`   |
| `economycraft.command.sell`         | `/sell`             |
| `economycraft.command.orders`       | `/orders`           |
| `economycraft.command.deliveries`   | `/deliveries`       |
| `economycraft.command.daily`        | `/daily`            |
| `economycraft.command.transactions` | `/transactions`     |
| `economycraft.command.worth`        | `/worth`            |
| `economycraft.command.autosell`     | `/autosell`         |

---

## Config files

On a server they are in `config/economycraft/`, in singleplayer in `saves/<world>/economycraft/`. Player data is stored in `data/`.

### `config.json`

| Key                                | Default               | Description                                                                                              |
|------------------------------------|-----------------------|----------------------------------------------------------------------------------------------------------|
| `economy.starting_balance`         | `1000`                | Money new players start with.                                                                            |
| `economy.max_balance`              | `1000000000000000000` | Most money one player can hold, from `1` up to `$1Qi`.                                                   |
| `economy.daily_reward`             | `100`                 | Money given by the daily reward.                                                                         |
| `economy.tax_rate`                 | `0.1`                 | Tax on auctions and orders, as a decimal (`0.1` = 10%).                                                  |
| `daily_reset.mode`                 | `"time"`              | When the daily reward and sell limit reset: `"time"` at a set time, `"cooldown"` after a cooldown.       |
| `daily_reset.time`                 | `"00:00"`             | Reset time for `"time"`, e.g. `"06:00"`.                                                                 |
| `daily_reset.time_zone`            | `""`                  | Time zone of the reset time, e.g. `"UTC"` or `"Europe/Berlin"`. `""` uses the server's.                  |
| `daily_reset.cooldown_hours`       | `24`                  | Hours for `"cooldown"`, counted from the claim or the first sale. Minimum `1`.                           |
| `display.balance_separator`        | `"."`                 | Thousands separator, e.g. `","` gives `$1,000`.                                                          |
| `display.currency_symbol`          | `"$"`                 | Symbol shown with every amount, up to 16 characters. `""` for none.                                      |
| `display.currency_symbol_position` | `"prefix"`            | `"prefix"` gives `$100`, `"suffix"` gives `100$`.                                                        |
| `display.currency_name`            | `""`                  | Optional name used instead of the symbol in chat, e.g. `"Gold"` gives `100 Gold`. Menus keep the symbol. |
| `display.scoreboard_enabled`       | `true`                | Show the balance sidebar.                                                                                |
| `language.default_language`        | `"en_us"`             | Fallback language, also used for the console, sidebar title and webhooks. See [Languages](#languages).   |
| `language.force_language`          | `false`               | Show every player the default language instead of their own.                                             |
| `commands.standalone`              | `true`                | Allow `/pay`, `/daily` etc. without the `/eco` prefix.                                                   |
| `commands.standalone_admin`        | `false`               | Allow `/addmoney`, `/setmoney` etc. without the `/eco` prefix.                                           |
| `shop.enabled`                     | `true`                | Enable the shop.                                                                                         |
| `selling.enabled`                  | `true`                | Enable selling.                                                                                          |
| `selling.daily_limit`              | `10000`               | Most a player can earn per day from selling. `0` disables the limit.                                     |
| `selling.worth_enabled`            | `true`                | Enable item value lookups (`/worth`).                                                                    |
| `autosell.enabled`                 | `true`                | Let players autosell items they pick up.                                                                 |
| `autosell.max_items`               | `5`                   | Most items on one player's autosell list, `1` to `45`.                                                   |
| `dynamic_prices.enabled`           | `false`               | Scale shop buy prices with the economy. See [Dynamic shop pricing](#dynamic-shop-pricing).               |
| `dynamic_prices.min_multiplier`    | `0.5`                 | Lowest price scale. Minimum `0.5`.                                                       |
| `dynamic_prices.max_multiplier`    | `5.0`                 | Highest price scale. Minimum `0.5`.                                                      |
| `dynamic_prices.min_active_days`   | `30`                  | Players count as active if they logged in within this many days. `0` counts everyone.                    |
| `dynamic_prices.update_minutes`    | `60`                  | Minutes between price scale updates. Minimum `1`.                                                        |
| `auction.enabled`                  | `true`                | Enable the auction house.                                                                                |
| `auction.expiration_hours`         | `168`                 | Hours until an unsold listing expires and its item goes to deliveries. `0` = never.                      |
| `auction.max_active_per_player`    | `0`                   | Most active listings per player. `0` = unlimited. Can be changed per player.                             |
| `orders.enabled`                   | `true`                | Enable orders. Deliveries work either way.                                                               |
| `orders.expiration_hours`          | `168`                 | Hours until an open order expires and its money is refunded. `0` = never.                                |
| `orders.max_active_per_player`     | `0`                   | Most open orders per player. `0` = unlimited. Can be changed per player.                                 |
| `transaction_log.enabled`          | `true`                | Write every balance change to a daily log file.                                                          |
| `transaction_log.retention_days`   | `7`                   | Days to keep transaction logs.                                                                           |

### `webhook.json`

| Key                  | Default | Description                          |
|----------------------|---------|--------------------------------------|
| `webhook_enabled`    | `false` | Post transactions to `webhook_url`.  |
| `webhook_url`        | `""`    | Discord-compatible webhook URL.      |
| `webhook_min_amount` | `0`     | Skip transactions smaller than this. |

### `prices.json`

One entry per shop item, keyed by item ID:

```json
{
  "minecraft:diamond": {
    "category": "ores",
    "stack": 64,
    "unit_buy": 800,
    "unit_sell": 200
  }
}
```

`category` can be `top.sub` for a sub-page, `stack` is the shift-click amount, and `unit_buy`/`unit_sell` are the price of one item (`0` turns that direction off). Items from other mods are added automatically with their mod ID as category and both prices at `0`.

The Shop editor can also add:

- `components`: custom item data (name, enchantments, contents). Copies of the same item get a `#label` suffix, e.g. `minecraft:shulker_box#loot_rare`.
- `"removed": true`: hides the item from the shop. Delete the key to bring it back.
- `"dynamic_price_enabled": false`: excludes an item, or a category under `_categories`, from dynamic pricing.

---

## Languages

Every menu and message is shown in each player's own Minecraft language.

| Language            | Code    | Language   | Code    | Language   | Code    |
|---------------------|---------|------------|---------|------------|---------|
| English             | `en_us` | Japanese   | `ja_jp` | Spanish    | `es_es` |
| German              | `de_de` | Korean     | `ko_kr` | French     | `fr_fr` |
| Polish              | `pl_pl` | Russian    | `ru_ru` | Portuguese | `pt_br` |
| Simplified Chinese  | `zh_cn` | Ukrainian  | `uk_ua` | Italian    | `it_it` |
| Traditional Chinese | `zh_tw` | Turkish    | `tr_tr` | Dutch      | `nl_nl` |
| Arabic              | `ar_sa` | Vietnamese | `vi_vn` | Indonesian | `id_id` |

To change a text, put a `<language>.json` with the keys you want into the `lang/` folder next to `config.json`.

---

## Placeholders

Works with [Text Placeholder API](https://modrinth.com/mod/placeholder-api) on Fabric and [Placeholder API NeoForge](https://modrinth.com/mod/placeholder-api-neoforge) on NeoForge. Both are optional; install the one for your loader to use these placeholders.

| Placeholder                                   | Description                                                              |
|-----------------------------------------------|--------------------------------------------------------------------------|
| `%economycraft:balance%`                      | Raw balance, e.g. `1000`.                                                |
| `%economycraft:balance_formatted%`            | Formatted balance, e.g. `$1.000`.                                        |
| `%economycraft:balance_short%`                | Short balance, e.g. `$1.2k`.                                             |
| `%economycraft:daily_sell_remaining%`         | How much the player can still earn from selling today. `∞` if unlimited. |
| `%economycraft:top_name <rank>%`              | Name of the player at that rank (`1` = richest).                         |
| `%economycraft:top_balance <rank>%`           | Raw balance at that rank.                                                |
| `%economycraft:top_balance_formatted <rank>%` | Formatted balance at that rank.                                          |
| `%economycraft:top_balance_short <rank>%`     | Short balance at that rank.                                              |

---

## Transaction logs and webhook

Every balance change is written to `logs/transactions-YYYY-MM-DD.log` in the config folder and kept for `transaction_log.retention_days` days.

Turn on `webhook_enabled` in `webhook.json` to also post every transaction to a Discord webhook. `webhook_min_amount` skips small ones.

---

## Developer API

Other server-side mods can use the API built into the EconomyCraft jar: balances and payments, money formatting, item prices, leaderboards, balance events and translations. See the [Developer API wiki](https://github.com/PhilipB06/EconomyCraft/wiki) for setup and the full reference.

---

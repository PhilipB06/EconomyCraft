### Features
- Every menu and message is now shown in each player's own language: English, German, Polish, Simplified and Traditional Chinese, Japanese, Korean, Russian, Ukrainian, Spanish, French, Portuguese, Italian, Dutch and Turkish.
- Added `language.default_language` and `language.force_language` to `config.json` and the admin settings panel.
- API: added `Translations` and `Translator` so addons can show their own text in each player's language.

### Improvements
- `dynamic_prices.min_multiplier` and `dynamic_prices.max_multiplier` no longer stop at `100`.

### Fixes
- Fixed some inconsistencies between menus.
- Removing a player from the economy now deletes all their data (stats, listings, orders, deliveries), not just their balance.

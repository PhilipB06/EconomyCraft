### Features
- Menus and messages are shown in each player's language (18 languages).
- Added `language.default_language` and `language.force_language` settings.
- Added autosell: chosen items are sold when you pick them up.
- Daily reward and sell limit can reset at a set time or after a cooldown.
- Added a "Sell on close" toggle to the sell menu.
- Added a "Drop all" button to the deliveries menu.
- API: added `Translations` and `Translator`.

### Improvements
- Raised the maximum order amount.
- Shop editor: easier to navigate, and deleted categories keep their item prices.
- Shop editor: new items can't be sold until priced, and `misc` is off by default.
- Success messages show above the hotbar instead of in chat.
- Dynamic price multipliers no longer stop at `100`.

### Fixes
- The last items of an order are no longer left unpaid.
- Removing a player now deletes all their data.
- Items in a main category with subcategories now show under "Other".
- Fixed some menu inconsistencies.

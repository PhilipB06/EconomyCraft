### Features
- Every menu and message is now shown in each player's own language (18 languages).
- Added `language.default_language` and `language.force_language` settings.
- API: added `Translations` and `Translator` for addon texts.
- Added autosell: chosen items are sold as soon as you pick them up (`/autosell` or the Sell menu).
- The daily reward and sell limit can reset at a set time, in any time zone, or after a cooldown.
- Sell menu: "Sell on close" toggle sells the items when you close the menu.
- Deliveries: "Drop all" button drops every waiting item on the ground.

### Improvements
- Success messages now show above the hotbar instead of in chat.
- `dynamic_prices.min_multiplier` and `max_multiplier` no longer stop at `100`.
- Shop editor: easier to navigate, and deleting a category moves its items to "Removed items" with their prices.
- Shop editor: new items can't be sold until priced, and `misc` is now off by default.
- Orders can ask for up to 2,147,483,647 of any item and can be filled in parts.

### Fixes
- Fixed some menu inconsistencies.
- Removing a player now deletes all their data, not just their balance.
- Items in a main category with subcategories now show in the shop under "Other".
- The last items of an order are no longer left unpaid.

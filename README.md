# Stash Notifier

A client-side Fabric mod for **Hypixel SkyBlock** that tracks what goes into your sacks and shows it on a HUD, styled like SkyHanni's trackers. It works for Ironman profiles.

```
Stash Tracker
 Mode: Goal  Prices: BZ Sell Offer
 Time: 42m 10s

 Rough Ruby Gemstone: 312,400 / 512,000 (61.0%)
   Sacks: 310,200  Inventory: 2,200
   Rate: 48.2k/h  Coins: 192k/h  ETA: 4h 8m
   Craft: 0.61x Flawless Ruby Gemstone  Next: 61.0%  ETA: 4h 8m

 Acacia Minion I: Can craft 0 (62.5%)
   Acacia Log: 50 / 80  1.2k/h
   Wooden Axe: 0 / 1
```

## Features

- **Choose what to track:** only the items you add appear on the HUD. Or start a session with `/stash session start` to see everything you gain, grouped into **Collections**, **Gemstones** and **Other Items** (anything under 1% of your coins per hour). Each group is one line until you open your inventory, which shows every item.
- **SkyBlock only:** tracking and the HUD switch on only while you're on Hypixel SkyBlock, not in lobbies. This can be turned off in settings.
- **Two modes:**
  - **Session** shows how much you've gained since you started.
  - **Goal** shows your sack amount plus your inventory, measured against a target.
- **Rates:** items per hour and coins per hour. Prices come from one of three sources:
  - Bazaar sell offer
  - Bazaar insta-sell
  - NPC sell price
- **Craft progress:** shows how far you are toward a compressed item. For example, one Flawless gemstone is 512,000 Rough. Gemstone and enchanted chains are built in, and you can add your own.
- **Recipe tracking:** for things that can't go in a sack, such as minions and gear, it tracks the ingredients instead, as a tree down to enchanted materials. Raw items count toward their enchanted forms, and progress follows your scarcest ingredient. Recipes are downloaded automatically.
- **Combined materials:** an item used in several places in a recipe is added up into one row, and when you track two or more recipes an **All Recipes** list totals the materials across them.
- **Sack reading:** opening any sack menu saves its contents, whichever way you open it:
  - `/sacks`
  - Sack of Sacks
  - a single sack
  - enchanted sacks
- **Goal alerts:** a green **Goal Completed!** title appears in the middle of the screen with a sound when a goal is reached, or when you have everything needed for a recipe. Both can be turned off.
- **Clean chat:** you can hide Hypixel's `[Sacks] +N items` messages. The mod still reads them, so tracking keeps working.
- **Per-item rates:** each item's rate uses its last 5 minutes of active time and pauses on its own when you stop getting it, so switching grinds doesn't drag the other rates down. Rates only change when a sack message arrives, settle within about 2 minutes and are saved between restarts.
- **Live prediction:** between sack messages, amounts and ETAs count up smoothly from your rate (shown with `~`), then snap to the real number when the next message arrives. A **Next Sack Message** line counts down to it.
- **Ender Chest and backpacks:** open an Ender Chest page or backpack once and the items in it are added to your totals and recipe progress. This can be turned off in settings.
- **Ingredient alerts:** when you have enough of one ingredient for a tracked recipe, a chat message and a short sound tell you, and the row shows **✔ Done**.
- **Turn items on and off:** switch a tracked item off while you grind something else, without losing its goal or recipe. Use the **Shown** button in `/stash items` or `/stash disable <item>`.
- **Settings:** a settings screen built with MoulConfig, an item editor, and a HUD you can drag to move and scroll to resize.

## Requirements

| | Version |
|---|---|
| Minecraft | 26.2 |
| Fabric Loader | 0.20.1+ |
| Fabric API | any version for 26.2 |
| Fabric Language Kotlin | 1.14.0+ |
| Java | 25+ |

MoulConfig is bundled inside the mod jar, so you don't need to install it separately.

## Installation

1. Install Fabric Loader for Minecraft 26.2.
2. Put these jars in your `mods` folder:
   - `stashnotifier-1.4.0.jar`
   - Fabric API
   - Fabric Language Kotlin
3. On Hypixel, turn **Sack Notifications** on in your SkyBlock settings. The mod reads the `[Sacks] +N items` chat messages.

## Getting started

1. Track an item with `/stash add Rough Ruby Gemstone`. You can also use `/stash items` and type the name into the box; Tab completes names.
2. Open the sack that holds the item once, so the mod knows how many you already have.
3. Set a goal with `/stash goal 512k Rough Ruby Gemstone`. This also switches the HUD to Goal mode.
4. Move the HUD with `/stash hud`.

To track the ingredients for something that can't go in a sack:

```
/stash recipe 5 Acacia Minion I
```

## Commands

| Command | Description |
|---|---|
| `/stash` | Open the settings screen |
| `/stash items` | Edit tracked items, goals, craft targets and recipe mode |
| `/stash help` | List all commands in chat |
| `/stash add <item>` | Track an item |
| `/stash remove <item>` | Stop tracking an item |
| `/stash list` | Show tracked items in chat |
| `/stash enable <item>` | Turn a tracked item back on |
| `/stash disable <item>` | Hide a tracked item from the HUD and alerts without removing it |
| `/stash mode session\|goal` | Switch between gains since start and totals |
| `/stash goal <amount\|clear> <item>` | Set a target, e.g. `512k`, `1.5m` |
| `/stash set <amount> <item>` | Set a sack amount manually |
| `/stash craft <item> > <target>` | Show progress toward a crafted item |
| `/stash recipe [amount] <item>` | Track the ingredients needed to craft an item |
| `/stash recipe off <item>` | Stop ingredient tracking |
| `/stash compress <output> = <n> <input>` | Add your own compression step |
| `/stash price offer\|insta\|npc` | Choose the price source |
| `/stash session start\|stop` | Start or end a session that shows everything you gain, even untracked items |
| `/stash session` | Show what you've gained this session |
| `/stash reset` | Reset session gains and the timer |
| `/stash hud` | Move or resize the HUD |
| `/stash toggle` | Turn the tracker on or off |
| `/stash refresh` | Reload item names and prices |

## Keybinds

Two keybinds are available under **Controls → Stash Notifier**, and both start unbound:

- **Open Stash Notifier Settings**
- **Edit Sack Tracker HUD**

## HUD editor

| Action | Effect |
|---|---|
| Drag | Move the HUD |
| Scroll | Change its size |
| Right-click | Switch the background between None, Grey and Dark |

## Data sources

- **Sack contents:** Hypixel's chat messages and the `Stored:` lines in sack menus.
- **Storage contents:** the items shown in Ender Chest pages and backpacks when you open them.
- **Prices and item names:** the public [Hypixel API](https://api.hypixel.net/). No API key is needed.
- **Recipes:** the [NotEnoughUpdates item repo](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO). Recipes are fetched only for the items you track.

## Files

| Path | Contents |
|---|---|
| `config/stashnotifier.json` | Settings, tracked items and saved sack totals |
| `config/stashnotifier/recipes/` | Cached recipes, refreshed weekly |
| `config/stashnotifier/menu-dumps/` | Debug menu dumps, only created when that option is turned on |

## Troubleshooting

- **An item shows "open its sack once":** open the sack menu that holds the item. The amount is then saved and survives restarts.
- **Nothing happens when items go into sacks:** check that Hypixel's Sack Notifications setting is on.
- **An Ender Chest page or backpack isn't counted:** turn on *Debug: Save Sack Menus*, open the page, and share the file it writes. The menu title may differ from what the mod expects.
- **A sack isn't detected:** turn on *Debug: Save Sack Menus* in `/stash` → General, open the sack, and share the file it writes to `config/stashnotifier/menu-dumps/`.
- **A recipe shows "No recipe found":** the item has no crafting or forge recipe in the NEU repo. Turn recipe mode off for it with `/stash recipe off <item>`.

## Building from source

```
./gradlew build
```

The mod jar is written to `build/libs/`. Use `./gradlew runClient` to start a development client.

## License

[CC0-1.0](LICENSE)

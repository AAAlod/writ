[English](gameplay.md) | [简体中文](gameplay.zh-CN.md)

# Writ Gameplay Guide

This guide covers finding and using writs and tools in survival, plus the server settings that affect them. To customize content with datapacks, see the [Datapack Reference](datapacks.md).

## Contents

- [The three writs](#the-three-writs)
- [Getting writs](#getting-writs)
- [Using a writ on a villager](#using-a-writ-on-a-villager)
- [Reading a trade writ](#reading-a-trade-writ)
- [Tiers](#tiers)
- [Choices](#choices)
- [Random writs](#random-writs)
- [Chaos writs](#chaos-writs)
- [Tools](#tools)
  - [Stitched Doll](#stitched-doll)
  - [Resonance Focus](#resonance-focus)
  - [Enlightenment Crystal](#enlightenment-crystal)
  - [Lightning tools](#lightning-tools)
- [Content overview](#content-overview)
- [Server settings](#server-settings)
- [Common problems](#common-problems)
- [Compatibility and limitations](#compatibility-and-limitations)

## The three writs

| Item | What it does |
|---|---|
| **Trade Writ** | Carries one specific trade. Using it on a villager adds that trade to the villager's trade list. |
| **Random Writ** | Carries no trade. Using it on a villager draws a trade for that villager's profession; if it offers multiple choices, select one before signing. |
| **Chaos Writ** | Carries no trade. When a villager signs it, a trade is rolled on the spot: one random item as payment for one random item. |

A trade writ tells you exactly what you will get. A random writ draws from regular trades that suit the villager, if any are available. A chaos writ is a gamble on a much broader item pool.

All three items appear in the **Writ** creative tab. The trade writ there is *blank*: it carries no trade and can be used for crafting but cannot be signed. Trade writs with trades come from loot, boss kills or server commands.

## Getting writs

### Structure chests

When a chest in one of the supported structures generates its loot (normally when it is first opened), Writ makes **two independent special attempts** to add a trade writ, each with that structure's chance. Structure-specific attempts can produce duplicate writs.

A pack can also add independent sources to the same chest. Each gets one extra roll.

Each structure favors certain tiers and kinds of trades: a desert pyramid leans toward masonry and desert trades, a Nether fortress toward Nether materials. See [Structure sources](#structure-sources).

### General Overworld loot

When a supported Overworld loot chest, barrel or chest minecart generates its loot, it also gets **two independent attempts** to add a general writ, each with a **25%** chance by default. A structure chest can yield writs from both pools, and duplicate writs are possible.

Among the many everyday trades in this pool are **Log Supply**, **Sapling Supply** and **Saplings for Logs**. The first two offer items from the server's log and sapling tags, including compatible modded items. Saplings for Logs uses explicit sapling-to-log pairs.

### Bosses

Killing the Elder Guardian, Ender Dragon, Warden or Wither has a 30% chance (with the built-in data) to award a trade writ to the player credited with the kill:

- The player sees the writ’s name and hears a sound when it enters their inventory. If the inventory is full, the writ drops at their feet and glows for 10 seconds. If another mod intercepts a drop, Writ reports any unconfirmed rewards separately and logs the details. It does not issue replacements automatically, to avoid duplicates.
- If you get credit for the kill while dead, check chat. With `keepInventory` off, rewards drop where you died. If you keep your inventory, Writ fills available space first and drops any excess there. The message lists unconfirmed deliveries separately.
- With the built-in data, each boss awards at most one writ. Datapacks can add rewards through independent sources.
- Only a real, online player can receive it. Kills credited to "fake players" from automation mods award nothing.
- Nothing is awarded when the `doMobLoot` game rule is `false`.

The built-in boss-exclusive writs carry trades that do not appear in chest loot. This describes the writ presets, not other ways to obtain their goods. See [Boss sources](#boss-sources).

### Crafting random writs

Four trade writs in any arrangement, in a 2×2 or 3×3 grid, craft one random writ. The inputs can be any trade writs, including blank ones and writs with different trades or choices; the random writ keeps nothing from them. The recipe appears in your recipe book once you pick up a trade writ.

### Hero of the Village gifts

When a villager of one of the 13 vanilla trading professions throws a gift to a player with Hero of the Village, the gift can be replaced by a writ. By default: 90% the normal gift, 8% a random writ, 2% a chaos writ. If the server currently has no usable random or chaos trades, that share keeps the normal gift. The server can change or disable this (see [Server settings](#server-settings)), and it works the same in both obtain modes.

Packs can change gift tables and rates by profession. Omitted rates use server defaults. A global disable applies to every profession. You can take a Random Writ to a villager of another profession.

### Chaos writs and obtain modes

The server's obtain mode selects the main route to new chaos writs. Hero gifts work in either mode:

| | `TRADE` (default) | `CRAFT_9` |
|---|---|---|
| **Chaos Writ Unlock** trade writs in dungeon chests | Yes | No |
| Crafting recipe: 9 trade writs → 1 chaos writ (full 3×3 grid, any trade writs) | Not available | Available, and added to every player's recipe book |
| Other built-in trade writs | Unchanged | Unchanged |

**Chaos Writ Unlock** is a trade writ with no profession restriction, but the usual signing conditions still apply. That villager then sells chaos writs for emeralds. A newly signed unlock trade has a base price of 32 emeralds; demand, reputation and Hero of the Village still change the actual price as with any trade.

After a switch to `CRAFT_9`, existing unlock writs still work and villagers that already learned the chaos writ trade keep it. Unlock writs simply stop appearing in new natural loot. Custom presets can also depend on the mode through `loot_modes`.

## Using a writ on a villager

You and the villager must both be alive. If either has died, the server explains why signing was refused and leaves the writ unused.

Hold the writ and use it on a villager (right-click by default). If the villager accepts:

- The new trade is added to the **end** of its trade list.
- One writ is used up (not in Creative mode).
- The villager makes an agreeing sound and shows green particles, and a message above the hotbar names the added trade.

Added trades are saved with the villager and restock under the usual vanilla rules. Writ does not remove them or rewrite them when datapacks reload. See [Compatibility and limitations](#compatibility-and-limitations) for interactions with other mods and villager conversion.

### Which villagers can sign

| Condition | Message if it fails |
|---|---|
| Alive | "This villager has died and cannot sign a writ." |
| Adult | "This villager is too young to sign a writ" |
| Has a profession | "This villager needs a profession first" |
| Not a nitwit | "Nitwits don't trade" |
| Villager has at least 1 point of trading XP | "This villager is still learning the ropes. Trade with them first." |
| Not currently in a trade session | "This villager is busy with another customer" |
| No Writ Exemption | "This villager is exempt from writs" |

To meet the trading XP requirement, complete one ordinary trade with an employed villager or use an Enlightenment Crystal to give it trading XP. Trading XP locks the villager's profession.

Only regular villagers can sign. Using a writ on a wandering trader or a merchant from another mod shows "Only villagers can sign writs", and the normal interaction continues: a wandering trader still opens its trade screen.

### Profession restrictions

Most trade writs list the professions that can sign them on the tooltip's **For:** line. A villager with another profession refuses with "Wrong profession; this writ is for: …". **Any profession** means there is no profession restriction beyond the usual signing conditions. Random writs pick a trade that suits the villager, and chaos writs have no profession restriction.

### Per-villager limits

| Limit | Default |
|---|---|
| Trade writs and random writs combined | 8 |
| Chaos writs | 3 |
| All writs combined | 10 |

All three limits apply simultaneously. For example, 8 trade/random writs plus 2 chaos writs or 7 trade/random writs plus 3 chaos writs both reach the default total limit of 10. A villager at an applicable limit refuses with a message naming that limit. The server can change these numbers (see [Server settings](#server-settings)).

### When a villager refuses

If signing is refused, the writ offered for signing is kept. A random writ that has already turned into a trade writ stays in that form even if signing later fails (see [Random writs](#random-writs)). A busy villager only shows a message. For age, profession, experience, exemption and limit problems the villager shakes its head and the reason appears above your hotbar. Other problems, such as a trade the server no longer knows, are reported with a message only. See [Common problems](#common-problems).

## Reading a trade writ

A trade writ is named after its trade, for example *Trade Writ: Ore Smelting*, and the name is colored by its [tier](#tiers). The tooltip shows:

- The **tier**, or the **purpose** for special writs such as Chaos Writ Unlock.
- **For:** the professions that can sign it.
- **The trade**, as *payment (+ second payment) → result*.
- The **current choice**, if the writ offers [choices](#choices).

Writs with multiple choices also show a short control hint without Shift. Hold **Shift** to also see enchantments, potion effects or container contents of the result, a usage line, detailed choice controls, and a line of flavor text. Blank and error lines are always visible. Random and chaos writs show a one-line summary, and Shift adds how to use them.

**Elytra Reinforcement** consumes your original elytra. Its enchantments and custom attributes are lost.

The tooltip shows the stored trade preview, which can be refreshed by confirming a choice. Signing uses the server's current definition, so data changes can make the preview out of date. The displayed quantities are base trade values: actual prices follow vanilla demand and reputation rules.

## Tiers

Trade writs come in five tiers, each with its own name color.

The table shows built-in tiers. Packs can customize pool colors. Existing writs keep the saved color and preview until you successfully confirm a choice again.

| Tier | Name | Color | What to expect |
|---|---|---|---|
| N | Common | White | Everyday bulk goods: building blocks, food, maps, coal. |
| R | Rare | Green | Larger supplies and processing services, such as smelting ore or curing concrete. |
| SR | Superior | Aqua | Enchanted books, potions, armor trims, filled supply kits, single enchanted tools. |
| SSR | Precious | Light purple | Rare materials and high-end enchanted gear: Mending, Heart of the Sea, netherite templates. |
| UR | Legendary | Gold | End-game items: Nether Star, Totem of Undying, Enchanted Golden Apple, high-end enchanted gear. |

Higher tiers are generally rarer and come mostly from dangerous structures and bosses. In the built-in trades, higher tiers tend to allow fewer uses before restocking (many SSR and UR trades allow only one or two) and grant more villager trading XP per trade. These values are defined per trade, not automatically by tier.

Writ tiers are separate from vanilla item rarity. Chaos Writ Unlock has no tier; its tooltip shows **Purpose: Unlock**.

## Choices

Some trade writs offer several versions of one trade. *Terracotta Supply* offers plain terracotta or any of the 16 dyed colors; *Glass Supply* lets you buy glass outright or bring your own sand to have it smelted. Such a writ shows a line like **Choice: Blue Terracotta (13/17)**.

Hold the writ and use it while looking at **empty space** to open the trade selector. Scroll the list or search by option name, choice ID, or the name or ID of an item in the trade. Click an option to preview its payments and result on the parchment. Searching keeps your selection. You cannot save while the results are empty. Click the wax seal to save, or press Enter when the search field is unfocused. Press Esc to close without saving. The inventory key (E by default) also closes the screen while the search field is unfocused.

When trade settings differ, hover over a choice to compare uses per restock, villager XP per trade and price multiplier. After a successful server datapack reload, the old selector closes and prompts you to reopen it. You keep any trade writ you already drew. Older clients receive the prompt and need to close the old selector manually.

A choice applies to the **whole stack** in your hand. To set different choices, split the stack first. Writs with different choices do not stack.

The villager receives the selected choice. If the server removes that choice, use the writ in the air and confirm an available option before signing. If all options are gone, the pack author must restore an eligible option first.

## Random writs

When a random writ is used on an eligible villager, the server draws one preset from the trades that trade writs can carry naturally:

- Only trades the villager's profession can sign are considered.
- Lower tiers are generally more likely. The draw uses global tier weights (defaults: N 45, R 35, SR 14, SSR 5, UR 1), not structure drop chances. Tiers without eligible candidates are skipped, so these weights are not fixed percentages.
- Boss-exclusive trades and trades that sell writs (such as Chaos Writ Unlock) are never drawn.
- A full inventory is fine if every eligible trade can be signed directly. If any trade requires a choice, leave one slot free before drawing, including in Creative. In Survival, the last random writ in your hand frees its own slot. If there is no room, Writ prompts you before drawing and leaves your writ untouched.
- A preset with one valid choice is signed immediately. For multiple choices, the draw turns the random writ into a trade writ in Survival and opens the selector. Confirming saves your choice and attempts to sign with the original villager. If you close the screen, the villager dies or signing fails, you keep the generated trade writ for use with any eligible villager. The number of choices does not affect the preset's chance.

If nothing fits the villager, it refuses with "No random trades are available; please tell an administrator", and the writ is kept. Random writs count toward the same limit as trade writs. The exact rules are in the [Datapack Reference](datapacks.md#random-writ-candidates).

## Chaos writs

When a villager signs a chaos writ, the server rolls a trade:

- **Payment:** one random item, quantity 1.
- **Result:** one random item, quantity 1.
- Both are drawn independently from eligible item pools, which by default cover most registered items, **including items from other installed mods**.
- By default the trade can be used 12 times before restocking and each completed trade grants the villager 0 trading XP. Both are server settings.

Air, certain technical items such as command blocks, and the three writ items can never be drawn. See the [full exclusion rules](datapacks.md#chaos-configuration). Other technical items, such as barriers, light blocks and debug sticks, can be drawn unless the server excludes them.

Packs can exclude an item from payments, results or both. Changes to exclusion tags affect newly generated trades.

Keep in mind:

- Any eligible villager can sign a chaos writ, whatever its profession.
- The draw is truly random. The trade can be a bargain, useless, or impossible to pay for, for example an item that cannot be obtained in survival. Server owners can exclude such items; see [Chaos configuration](datapacks.md#chaos-configuration).
- Chaos writs count toward the villager's chaos limit and total limit.
- If the server's chaos item lists are empty or misconfigured, villagers refuse with "No chaos trades are available; please tell an administrator", and the writ is kept.

## Tools

### Stitched Doll

A witch has a 1% chance to drop an unbound Stitched Doll (Looting does not change this chance). Each chest using the Woodland Mansion loot table also has a 50% chance to contain one when its contents first generate.

- **Binding:** Sneak-right-click an adult villager with an unbound doll. If the held stack contains more than one doll, an empty inventory slot is needed for the bound doll; a single doll binds in place. Bound dolls do not stack. Hold Shift to see the target ID. Newly bound dolls also show the name, profession and maximum range recorded at binding. Trying to bind a baby villager consumes one unbound doll in Survival and plays a happy sound, while Creative mode plays only the feedback.
- **Following:** Hold a bound doll to guide its villager back within three blocks.
- **Move order:** Without sneaking, hold the bound doll and right-click once (aim at open air to avoid other interactions) to send the villager to your current foot position, not the block under your crosshair. Holding the button does not keep updating the destination. Step aside if needed to make room. Normal interactions such as opening doors and trading take priority. Once the villager arrives, it resumes following if you are still holding the doll. If another player already issued an active move order for that villager, wait until it finishes before clicking again.
- **Feedback and protection:** The villager glows while guided and stops when you put the doll away. Writ Exemption blocks both binding and following.
- A doll stays bound to the same individual if the villager becomes a zombie villager or a witch. Guidance resumes once the target is a villager again and meets the usual conditions. The doll does not load chunks. If the server stops tracking the villager, guidance can resume once the villager is active nearby again.

### Resonance Focus

Craft a Resonance Focus at a crafting table. Picking up an emerald unlocks the recipe in both acquisition modes. You can also find the focus in the **Writ** creative tab.

| Left | Center | Right |
| --- | --- | --- |
| Empty | Copper Ingot | Emerald |
| Empty | Stick | Copper Ingot |
| Leather | Empty | Empty |

Use an unbound focus in the air or on a creature to bind it to yourself. This first use only binds it; after that, only you can use it to apply **Writ Exemption** to a creature. Armor stands keep their normal interaction. Exempt villagers refuse new writs and doll binding or guidance while keeping their existing trades. Exempt creatures are protected against [tool lightning](#lightning-tools); ordinary damage and natural lightning follow their usual rules.

One-to-one conversions preserve the owner and expiration time of Writ Exemption. The timer keeps running during zombification. Offspring and creatures produced by splitting do not inherit the exemption. Conversions from other mods need to fire the Forge living conversion event for automatic inheritance.

Sneak-use the focus to remove an exemption you applied. Exemptions are tied to your player identity, not the item. If you lose the focus, bind a replacement and sneak-use it to remove your exemption. Server operators can clear an exemption with `/writ exemption clear <target>`, where the target must resolve to one living entity (for example, `/writ exemption clear @e[type=minecraft:villager,sort=nearest,limit=1]`).

Successfully applying or removing an effect starts a cooldown shared by all of that player's focuses. For custom effects, a message tells you if nothing could be applied or removed. Even one successful effect starts the cooldown. The item overlay shows the remaining time (5 seconds by default; see [Per-world cooldowns](#per-world-cooldowns)). It is excluded from chaos trades by default. Modpack authors can [configure custom effects](datapacks.md#resonance-focus-effects) or edit the [chaos rules](datapacks.md#chaos-configuration).

*Also available in [French](resonance.fr-FR.md).*

### Enlightenment Crystal

Each chest using the End City loot table has a 20% chance to contain an Enlightenment Crystal when its contents first generate.

| Right-click target | Effect | Default cooldown |
| --- | --- | --- |
| Nitwit | Becomes an unemployed adult who can take a profession at a job site. | 60 seconds, shown by a cooldown overlay. |
| Employed villager below master level | Gains 1 point of trading XP. This locks in its profession if it had no XP yet and can advance its level at the usual thresholds. | 5 seconds, shown by a grayscale item icon. |

A converted nitwit must still take a profession and gain trading XP before it can sign a writ. The two cooldowns are tracked separately for each player, and both indicators can appear on the crystal at once. Babies, unemployed villagers and masters are ineligible. An exempt villager can still be enlightened. See [Per-world cooldowns](#per-world-cooldowns) to tune either action, or [Tool loot modifiers](datapacks.md#tool-loot-modifiers) to change the chest drop.

### Lightning tools

Right-click a creature within normal interaction reach to strike it with lightning. Armor stands retain their normal interaction. The strike targets that creature and can trigger vanilla transformations, such as turning a villager into a witch. Writ Exemption blocks a tool strike on a protected creature, while natural lightning follows vanilla rules. If you target a protected creature directly, a message above the hotbar explains the refusal. Neither tool starts its cooldown for that attempt.

The **Lightning Crystal** deals 2 points (one heart) of base direct backlash damage to the user; the **Lightning Staff** avoids this direct backlash. Both share a fixed 100-tick cooldown (5 seconds at normal tick rate) per player, shown by an overlay on both items. This cooldown is not configurable.

| Result | Ingredients in any arrangement |
| --- | --- |
| Lightning Crystal | 1 Enlightenment Crystal + 1 enchanted book with Channeling |
| Lightning Staff | 1 Lightning Crystal + 1 stick |
| Lightning Staff (direct) | 1 Enlightenment Crystal + 1 enchanted book with Channeling + 1 stick |

Modpack authors can [override the recipes](datapacks.md#tool-recipes) in a datapack.

## Content overview

The built-in content changes between versions, so this section gives examples rather than a full catalog.

### Kinds of trades

- **Supplies:** buy items such as bookshelves, rails and ender pearls with emeralds. Some trades also need materials. The base price for eight golden carrots is two emeralds and 64 gold nuggets.
- **Processing services:** bring raw materials and a few emeralds, and the villager returns the processed form: raw iron to iron ingots, concrete powder to concrete, logs to stripped logs, sand to glass.
- **Supply kits:** pay emeralds or diamonds and an **empty** shulker box, receive a filled one, such as the Engineer's Kit with redstone components or the Expedition Kit.
  Concrete and terracotta kits cost 16 diamonds each, glazed terracotta costs 24. Each also requires an empty shulker box.
- **Enchanted gear and books:** tools, weapons and armor with fixed enchantments, plus enchanted books.
- **Rare materials:** items that are normally hard to farm, such as Echo Shards, Nether Stars, Totems of Undying, Sniffer Eggs and Hearts of the Sea.

If you pay for a kit with a filled shulker box, Writ returns its contents to your inventory; anything that does not fit drops near you. The same protection applies to fully consumed payment stacks that store contents in `BlockEntityTag.Items`, including ordinary villager trades, unless the offer explicitly requires container contents. For containers from other mods, empty them first if their storage format is different or unknown.

### Professions

Built-in trade writs cover all 13 trading professions in vanilla Minecraft. **Chaos Writ Unlock**, **Log Supply**, **Sapling Supply** and **Saplings for Logs** have no profession restriction, but the usual signing conditions still apply.

| Profession | Example trades |
|---|---|
| Armorer | Armor Trims (Overworld / Nether / Hidden Places), Elytra Reinforcement, Bulwark (chestplate) |
| Butcher | Meat Smoking, Froglights, Sniffer Eggs |
| Cartographer | Empty Maps, Eye of Ender Resupply, Heart of the Sea Resupply |
| Cleric | Long potions, Blaze Rod Supply, Echo Shard Resupply, Nether Star |
| Farmer | Composting, Golden Carrot Supply, Enchanted Golden Apple Resupply |
| Fisherman | Cooked Fish Supply, Axolotl Buckets, Sea's Favor Fishing Rod |
| Fletcher | Log Stripping, Expedition Kit, Skyfall (bow) |
| Leatherworker | Bookbinding, Leather Tanning, Frost Walker Boots |
| Librarian | Bookshelf Supply, Enchantment books, Mending |
| Mason | Terracotta Supply, Concrete Curing, 16-Color Concrete Palette Kit |
| Shepherd | 16-Color Wool Supply, Banner Patterns, Wither Roses |
| Toolsmith | Ore Smelting, Engineer's Kit, Motherlode (pickaxe) |
| Weaponsmith | Anvil Supply, Netherite Upgrade Resupply, Executioner (sword) |

### Structure sources

The table shows the chance of each of the two structure-specific attempts, not the chance per chest. Supported Overworld chests can also receive two separate general loot attempts. For example, a dungeon chest with a 60% chance per structure attempt has an 84% chance of at least one structure writ if eligible candidates are available.

| Structure | Chests | Tiers | Chance per attempt |
|---|---|---|---|
| Dungeon | Dungeon chest | N, R, SR, plus Chaos Writ Unlock in `TRADE` mode | 60% |
| Mineshaft | Mineshaft chest | N, R, SR | 6% |
| Desert Pyramid | Pyramid chests | R, SR | 12% |
| Pillager Outpost | Outpost chest | N, R, SR, SSR | 39% |
| Shipwreck | Supply, map and treasure chests | N, R, SR, SSR | 22% |
| Ocean Ruins | Small and big ruin chests | R, SR | 39% |
| Buried Treasure | Treasure chest | SR, SSR | 39% |
| Stronghold | Library, corridor and crossing chests | N, R, SR, SSR | 10% |
| Woodland Mansion | Mansion chests | N, SR, SSR, UR | 10% |
| Nether Fortress | Fortress chests | R, SR, SSR | 15% |
| Bastion Remnant | Generic, bridge and hoglin stable chests | R, SR, SSR | 10% |
| Bastion Remnant | Treasure room chest | SSR, UR | 39% |
| Ancient City | Ancient City chests | SR, SSR | 5% |
| End City | End City treasure chests | R, SR, SSR, UR | 12% |

Structure-specific loot follows a theme: mineshafts favor toolsmith and mining trades, ocean ruins favor ocean-themed trades, and so on. General loot is separate.

### Boss sources

With the built-in data, an eligible player kill has a 30% chance to award a writ (see [Bosses](#bosses) for the conditions).

| Boss | Tiers | Example exclusive trades |
|---|---|---|
| Elder Guardian | SR, SSR, UR | Sponge Resupply, Deep Diver (helmet), Tidecaller Trident |
| Warden | SR, SSR, UR | Sculk Catalysts, Echo Shard Resupply, Shadow (leggings) |
| Ender Dragon | SR, SSR, UR | Dragon's Breath Supply, End Crystal Resupply, Skyfall (bow) |
| Wither | SSR, UR | Wither Roses, Nether Star, Bulwark (chestplate), Executioner (sword) |

## Server settings

[Trade and doll settings](#game-and-server-process-settings) apply to the whole game or server process. The [cooldowns for the Resonance Focus and Enlightenment Crystal](#per-world-cooldowns) are set per world.

### Game and server process settings

Writ's trade settings live in `config/writ-common.toml` in the game folder (single player) or the server folder. One file applies to every world. Writ creates it with defaults on first start; the comments in the file describe each option.

Writ reads `writ-common.toml` only when the game or dedicated server process starts. `/reload` and switching worlds do not reread it. **Restart the game or server process after editing trade settings.**

| Section | Option | Default | Range | Effect |
|---|---|---|---|---|
| (top) | `general_loot_chance` | 0.25 | 0–1 | Chance per general Overworld container attempt; two attempts per recognized container. |
| (top) | `max_normal_added_per_villager` | 8 | 0–1000000 | Trade writs and random writs one villager can accept together. `0` blocks both. |
| (top) | `max_chaos_added_per_villager` | 3 | 0–1000000 | Chaos writs one villager can accept. `0` blocks them. |
| (top) | `max_total_added_per_villager` | 10 | 0–2000000 | All writs one villager can accept, on top of the two limits above. |
| `[chaos_writ]` | `obtain_mode` | `TRADE` | `TRADE`, `CRAFT_9` | See [Chaos writs and obtain modes](#chaos-writs-and-obtain-modes). Any other value falls back to `TRADE`. |
| `[chaos_writ]` | `max_uses` | 12 | 1 or more | Uses of each new chaos trade before restocking. |
| `[chaos_writ]` | `villager_xp` | 0 | 0 or more | Villager experience per chaos trade. |
| `[chaos_writ]` | `price_multiplier` | 0.05 | 0 or more | How strongly demand and reputation change the price of new chaos trades. |
| `[hero_gifts]` | `enabled` | `true` | | Whether hero gifts can be replaced by writs. |
| `[hero_gifts]` | `random_percent` | 8 | 0–100 | Chance that a gift becomes a random writ. |
| `[hero_gifts]` | `chaos_percent` | 2 | 0–100 | Chance that a gift becomes a chaos writ. |
| `[stitched_doll]` | `max_follow_distance` | 32 | 3 or more | Maximum straight-line distance in blocks from the holder to a loaded villager in the same dimension. |

- Limits are checked each time a writ is used. Lowering a limit never removes trades that were already added.
- Chaos trade parameters apply to newly signed chaos trades only; existing trades keep their values.
- If `random_percent` and `chaos_percent` add up to more than 100, gift replacement is disabled and an error is logged.
- Leave `schema_version` alone. Writ uses it to recognize the file format.

Datapacks define trades, specific loot sources and their chances; the general Overworld drop chance is set in this file. See the [Datapack Reference](datapacks.md).

### Upgrading from 1.0.0

Writ 1.0.0 used a per-world `serverconfig/writ-server.toml` (and `defaultconfigs/writ-server.toml`). Writ 1.1.0 and later ignore these files. Copy any settings you changed into `config/writ-common.toml` by hand.

### When the file is rewritten

Writ leaves a valid, complete config unchanged on a normal start. It may write to the file in the following cases.

- Writ creates defaults on first start. Missing or damaged files follow the recovery rules below.
- Writ corrects and saves missing or out-of-range settings, with the exception for gifts described below.
- When a new Writ version changes the format, Writ saves the previous file as `writ-common.toml.bak`.

Edits to comments alone do not trigger a rewrite if the file still contains recognized settings.

**Gift settings are protected.** If `[hero_gifts]` has the wrong structure, `enabled` is not a boolean, or either rate is not an integer from 0 to 100, Writ leaves the file unchanged and disables gift replacement. Two valid rates totaling more than 100 also disable replacement. Check the log, correct the file and restart the game or dedicated server process. Reloading datapacks alone will not apply the fix.

### Backups and recovery

If `writ-common.toml` is missing or damaged, Writ logs the source of its settings and continues startup. It checks `.bak` and then `.bak.tmp` for a usable configuration. If neither qualifies, it checks them in the same order for a backup with invalid hero gift settings. Writ uses just one source and keeps both backups intact.

If the only usable settings come from a backup with invalid hero gift settings, Writ uses the other settings in memory, disables gift replacement and leaves all files untouched. If no settings can be recovered and either backup is unreadable, unrecognized or too new, Writ also leaves all files untouched and uses defaults in memory. Otherwise the following rules apply.

| Situation | What Writ does | What to do |
|---|---|---|
| Empty file, only whitespace or comments, or invalid TOML | Preserves the original as `writ-common.toml.broken` before rebuilding from a backup or defaults. Reuses an independent, byte-identical copy if available, otherwise adds a numeric suffix as needed | Check the log and recovered settings, especially signing limits |
| Missing main file with a usable backup | Restores the main file from the backup | Check the restored settings |
| Valid TOML with no recognized Writ settings, a newer schema, or an unreadable main file | Leaves the file intact and uses a compatible backup or defaults in memory | Check file ownership, version and permissions |
| Missing main file and only missing or damaged backups | Creates a default file | Check backups and logs |
| Unable to preserve the original or save the main file | Keeps the original and uses recovered settings in memory | Check permissions and disk space, then restart |

`writ-common.toml.bak.tmp` is an interrupted backup. If the main config is usable, Writ can promote a usable staged backup when `.bak` is absent, discard an identical duplicate, or preserve a different staged backup as `.bak.tmp.orphan` (with a numeric suffix if needed). It never overwrites an existing valid backup with a different staged file; if the existing backup is unusable or recovery cannot be resolved, check the log before moving any files.

Every one of these cases is reported in the game or server log.

### Per-world cooldowns

Forge stores these files in the world's `serverconfig/` folder, for example `saves/My World/serverconfig/` in single player or `world/serverconfig/` on a server using the default world name.

| File in `serverconfig/` | Section | Option | Default | Range |
| --- | --- | --- | --- | --- |
| `writ-resonance-server.toml` | Top level | `cooldown_ticks` | 100 ticks (5 seconds) | 0–6000 |
| `writ-crystal-tools-server.toml` | `[enlightenment_crystal]` | `conversion_cooldown_ticks` | 1200 ticks (60 seconds) | 0–2147483647 |
| `writ-crystal-tools-server.toml` | `[enlightenment_crystal]` | `experience_cooldown_ticks` | 100 ticks (5 seconds) | 0–2147483647 |

Set an option to `0` to disable its cooldown. Edit with the world closed or the server stopped, then reopen it to apply. For new worlds, put a copy of the desired file in `defaultconfigs/`.

If Forge reports that it cannot load one of these files, correct the TOML syntax while the world is closed. To regenerate it, move the damaged file out of `serverconfig/` and reopen the world. If you supplied a template in `defaultconfigs/`, check its syntax too.

## Common problems

**Why does the game say the villager is still learning the ropes?**
Complete one ordinary trade with the employed villager, or give it trading XP using an Enlightenment Crystal. Then offer the writ again.

**"Wrong profession; this writ is for: …"**
Find a villager with one of the listed professions. A villager with no trading XP can still claim a job site block for the matching profession.

**"This villager can't take on any more … writs."**
The villager has reached either the relevant category limit or the total limit. If only a category is full, it may still accept the other category; otherwise use another villager.

**"This writ is blank; it carries no trade."**
Blank trade writs from the creative tab have no trade to sign, but can be used as crafting ingredients. Naturally generated trade writs carry a preset.

**"This server doesn't know the trade on this writ."**
The trade was removed from the server, or the writ came from a world with different data. Keep the writ: it can be used again if the preset and its selected choice are restored.

**"The trade on this writ is misconfigured on this server."**
The server has a broken definition for this trade. Report it to the server owner.

**"This writ comes from an incompatible version of the mod."**
The writ was created by an incompatible version of Writ and cannot be used here.

**"This villager's writ record is damaged; please tell an administrator."**
The data Writ stores on this villager is corrupted. Writ will not change this villager until the data is repaired.

**"No random trades are available" / "No chaos trades are available".**
The server's data leaves nothing to draw from. Tell the server owner; the writ is kept.

**The trade I received differs from the tooltip.**
The server's data may have changed since the preview was stored. Signing uses the current definition, and the actual price also follows vanilla trading price adjustments.

**The tooltip says "No preview available for this trade".**
A vanilla `/give` command that only sets the preset ID may leave the preview empty. A valid static trade can still be signed. Dynamic trades need a valid item choice. Use the writ in the air to confirm one if needed. Administrators can issue a writ with a preview using `/writ give`.

**Can I still sign an old writ?**

- A pause stops new distribution. Valid existing writs still allow signing and reselection. A hard disable blocks both. Villagers keep signed trades in either case.
- If the choice list or preview data exceeds the limit, a valid current choice can still be signed. Before you can reselect, an administrator must reduce the list or preview size and reload.
- If loading conditions are unmet, ask the administrator to check dependencies. If no eligible items remain, restore the tag entries or adjust exclusions.
- If the trade would issue a blocked writ, check the output preset. If the writ or options changed while the selector was open, reopen it and confirm again.

**How can an administrator check?**

With permission level 2, use `/writ inspect hand` for the main-hand writ and `/writ stats errors` for loading errors. With the example pack installed, test delivery using `/writ give @s example:apple`. See [Administration](datapacks.md#administration).

**Using the writ in the air does nothing.**
Look at empty space beyond reach and check that the writ offers another choice or has an outdated choice to recover. The tooltip may reflect older data after a reload. Spectator mode cannot open the selector.

**I can't craft a chaos writ.**
The server is in `TRADE` mode. Look for Chaos Writ Unlock writs in dungeons instead.

**A chaos trade asks for something I can't get.**
Chaos trades can include unobtainable items. The server owner can exclude them in the chaos configuration.

**Why did Writ start with a backup or default settings?**
See [Backups and recovery](#backups-and-recovery).

**My Stitched Doll won't bind or guide its villager.**
For binding, sneak-right-click an adult villager with an unbound doll; a stack of multiple dolls needs an empty inventory slot. Baby villagers take a doll only in Survival. Writ Exemption prevents binding and guiding. For guiding, the bound villager must also be loaded, in the same dimension and within `max_follow_distance`.

Wait until the villager finishes trading, wakes up or leaves its vehicle. Panic, hiding, raids and disabled AI can interrupt movement. Try a nearby destination with a clear path.

**I can't remove Writ Exemption with a Resonance Focus.**
Sneak-use only removes exemptions applied by you. If another player applied it, ask them to remove it or have an operator run `/writ exemption clear <target>`.

**The Enlightenment Crystal does nothing or shows two cooldown icons.**
The two actions have independent cooldowns, so both indicators may appear at once. By default, converting an adult nitwit uses a 60-second overlay cooldown and adding XP to an employed villager below master uses a 5-second grayscale icon cooldown. Both are configurable. Babies, unemployed villagers and masters are ineligible.

**Lightning tools hurt me or fail to strike a villager.**
The Lightning Crystal deals direct backlash; craft a Lightning Staff to avoid it. If no strike occurs, check Writ Exemption, the shared cooldown and whether the target is within normal interaction reach. Armor stands do not trigger a strike.

## Compatibility and limitations

- Install the same Writ version on **both the server and every client**.
- Only the vanilla villager accepts writs. Wandering traders and villager-like entities from other mods are not supported. Professions added by other mods are recognized. Profession-restricted built-in writs target vanilla professions; unrestricted writs can also be signed by eligible villagers with modded professions.
- Chaos trades can draw eligible items from any installed mod, including creative-only and technical items.
- Behavior with mods that reroll, reset or replace villager trades, or that change how structure chests generate loot (for example per-player loot mods), has not been verified.
- Zombifying and curing a villager preserves existing trades and both normal and chaos writ counts. The individual and combined limits still apply. Counts already lost in an older save cannot be reconstructed from the trade list.
- All built-in drop chances, prices and limits are starting values and may be tuned in later versions.

# Changelog

## 1.4.1

### Gameplay

- Villagers keep their signing counts through zombification and curing. Writ Exemption follows the same creature through one-to-one conversions, with the original owner and expiry time. Offspring and creatures created by splitting do not inherit it.
- Stitched Dolls stay bound through conversions. Guidance pauses while the target is no longer a villager. Fixed a case where a cured villager would stop responding to its doll after chunk tracking changed.
- Players and villagers must both be alive to sign a writ. A refused attempt explains why.
- Random Writs check for space before drawing if any possible result needs a selector. A full inventory still works when every result can be signed directly.
- Fixed lost boss rewards when a player gets credit for a kill after dying. Messages distinguish rewards added to inventory, dropped on the ground and left unconfirmed. Death messages go to chat and identify drops at the death site.
- A successful datapack reload closes open selectors and prompts players to reopen them. Players keep any trade writs they already drew.

### Configuration and datapacks

- Writ can continue startup if `writ-common.toml` is damaged. It checks both backups, preserves the original before replacing it and avoids saving duplicate copies of the same damaged file.
- Writ leaves unreadable, unrecognized and newer configurations untouched. If the best available backup has invalid hero gift settings, Writ uses its other settings in memory with gift replacement off. The log identifies the settings source and any recovery failure.
- New config files explain general loot rolls, profession gift overrides, startup settings and per-world cooldowns. Changes to comments alone do not trigger a rewrite of an existing Writ common config.
- Building the chaos item pools takes less work on large registries. Selection rules and datapack formats are unchanged. Writ 1.4.0 packs work without edits.

### Languages and feedback

- Filled the remaining gaps in ten core translations. All thirteen core languages now cover the same keys. Improved signing tips, capacity warnings and command feedback.
- The Resonance Focus distinguishes failed applications from failed removals. The Lightning Crystal and Lightning Staff now explain when Writ Exemption blocks a strike.

## 1.4.0

### Gameplay

- Open a multi-choice writ and hover over a choice to compare uses per restock, villager XP and price multiplier. Details appear only when the choices differ.
- If the server reloads datapacks while you are choosing, reopen the selector to use the latest trade data.
- Pack makers can set a custom pool color. Existing writs keep their color until you successfully choose again.
- Fixed lost writs in Creative mode. Command deliveries, Random Writ draws and boss rewards drop any excess at your feet.
- Villagers keep signed offers. All 128 built-in presets retain their 1.3.1 base prices and drop rules.

### Datapacks

- A basic trade needs only `cost_a` and `result` inside `trade`. A plain item ID means one item. Defaults are 8 uses, 1 villager XP and a 0.05 price multiplier.
- Omit `weight` to keep a preset out of natural drops and Random Writ draws. Give it by command first, then set a positive weight and choose its sources.
- Override villager XP and price multiplier per choice. Explicit and tag-generated lists now support up to 16,384 effective choices including the default, subject to packet size limits.
- A higher-priority file containing only `{"enabled":false}` stops new distribution while existing valid writs remain usable. Use `hard_disabled` to block signing and reselection too, or `random_writ: false` to exclude only random draws.
- Apply Forge conditions to presets, individual variants, pools, chest and boss sources and profession gifts. Skip trades for mods that are not installed.
- Use `append` to add weights to an existing roll or `independent` for a separate chance at an extra writ. Existing sources use `base` by default.
- Customize gift tables and replacement rates per profession, including modded professions. Defaults remain 8% Random Writ and 2% Chaos Writ. An empty draw keeps the original gift.
- Three new item tags exclude items from payments, results or both. All three start empty.

### Administration

- `/writ give` issues 1–64 writs per player and accepts a specific variant. With the [writ-basics](examples/writ-basics) example pack installed, try `/writ give @s example:bread pie count 2`.
- `/writ inspect hand` shows the held writ. Inspect a preset, loot table, boss, profession or item to trace drop rules and eligibility.
- After `/reload`, check `/writ stats errors`, `/writ stats warnings` and `/writ stats skipped`. Common field misspellings now include suggested corrections.
- The new commands require permission level 2. New trade tips and command messages support all 13 languages.

## 1.3.1

- The trade selector keeps your selection while you search. An empty result list now blocks confirmation. Click the wax seal or press Enter outside the search field to save.
- Kit names follow the client language. Writ tooltips show the use key for trade selection and warn that upgrading elytra consumes the original item and its enchantments. Villagers with no trading XP now suggest trading first.
- Added bamboo block stripping. Adjusted the prices for bulk TNT, rabbit hide processing, blue axolotls, extended Turtle Master potions and the Special Materials Kit.
- Bound Stitched Dolls show details recorded at binding. A sound confirms binding and particles mark move orders.
- Boss rewards now announce the writ. If your inventory is full, the dropped writ glows for 10 seconds.

## 1.3.0

### Gameplay

- Added the Enlightenment Crystal. Each End City loot chest has a 20% chance to contain one by default. Use it to make a nitwit eligible for a profession or give an employed villager 1 point of trading XP. A villager can meet the signing XP requirement this way.
- Added the Lightning Crystal and Lightning Staff. Craft a Lightning Crystal from an Enlightenment Crystal and a Channeling book. Add a stick to make the staff, or combine all three ingredients in one recipe.
- Both tools strike the selected creature and can trigger vanilla lightning transformations. The crystal also deals backlash to its user. Writ Exemption protects creatures from tool lightning.

### Server settings and fixes

- The Enlightenment Crystal has separate cooldowns per player. Conversion defaults to 60 seconds and shows a cooldown overlay. Granting XP defaults to 5 seconds and turns the icon grayscale. Both can be set independently in the world's `writ-crystal-tools-server.toml`.
- The Resonance Focus uses only its item overlay to show cooldown. Both lightning tools display an overlay for their shared cooldown.
- Fixed unintended off-hand actions when the Resonance Focus or crystal tools handle a right-click on a creature.
- Updated the signing feedback for villagers with no trading XP and clarified the requirement in the player guides.

## 1.2.0

### Gameplay

- Added the Stitched Doll. Witches have a 1% chance to drop an unbound doll, and each woodland mansion loot chest has a 50% chance to contain one by default.
- Sneak-right-click an adult villager to bind a doll to it. A bound doll gets a random appearance and occupies its own inventory slot. In Survival, a baby villager takes one unbound doll if you try to bind it.
- Hold the doll to guide its villager within three blocks. Right-click to send the villager to the block where you stand. The villager glows while being guided.

### Server settings and fixes

- Set `[stitched_doll].max_follow_distance` in `config/writ-common.toml` to change the default maximum guiding distance of 32 blocks. Datapacks can override both doll loot modifiers.
- The Resonance Focus now lets armor stand interactions proceed normally. With the cooldown disabled, it processes each player and target pair only once per game tick.

## 1.1.3

### Gameplay

- Added the Resonance Focus to survival crafting and the Writ Creative tab. Pick up an emerald to unlock its recipe. It binds to the first player who uses it. An unconfigured focus applies Writ Exemption to a creature, and its owner can sneak-use the focus to remove an exemption they applied.
- Exempt villagers refuse new writs and keep their existing offers. Server operators can clear exemptions with `/writ exemption clear <target>`.
- Administrators can give a focus an explicit NBT list of status effects. Sneak-use removes the listed effects. The per-world `cooldown_ticks` setting in `serverconfig/writ-resonance-server.toml` defaults to 100 ticks (5 seconds). Set it to 0 to disable the cooldown.

## 1.1.2.1

### Bug fixes

- Added choice names to trade-row tooltips so players can distinguish offers with identical item icons.
- Added missing trade selector translations and clarified why a writ cannot be reopened when its preset or choices are unavailable.
- Datapack reloads now diagnose presets whose choices exceed the selector's capacity and keep them out of natural acquisition. Existing writs can still sign with a currently valid choice.

## 1.1.2

### Gameplay

- Replaced cycling with a searchable trade selector. Use a trade writ in the air to preview payments and output, then confirm a choice for the whole stack.
- Random writs with one valid choice still sign immediately. A multi-choice draw produces a trade writ and opens the selector. Confirming tries to sign with the original villager. Canceling or failing to sign leaves the resulting trade writ for later.
- Added Log Supply and Sapling Supply, with choices generated from item tags, and Saplings for Logs, with explicit sapling-to-log pairs.
- Supported Overworld loot chests, barrels and chest minecarts get two additional general loot attempts, each at 25% by default. Structure-specific attempts retain their existing rates.

### Datapacks and compatibility

- Added `general_loot` for presets and `general_loot_chance` for the server's per-attempt chance.
- Added `dynamic_result`, a shared exclusion tag, optional per-preset exclusion tags, and an ingot supply example datapack.
- Fixed natural drop filtering in `CRAFT_9` mode for presets with enabled Chaos Writ outputs. Added warnings for unknown preset fields and improved acquisition diagnostics.
- Existing signed trades keep their terms. Players can recover a stale choice on an unsigned writ by confirming an available choice. Multiplayer requires updating both the client and server.

## 1.1.1

### Localization

- Added German, Spanish (Spain and Latin America), Italian, Japanese, Korean, Polish, Brazilian Portuguese, Russian and Traditional Chinese localizations.
- Reworded several Simplified Chinese and French in-game messages and tooltips.

### Documentation

- Reorganized the documentation; server settings, migration and config recovery are now described in the Gameplay Guide.
- Corrected the config recovery description: a missing config with no recovery files is recreated with defaults, while a config that cannot be read without a usable backup, or a missing config with unusable recovery files, still refuses startup.

## 1.1.0

### Writs and acquisition

- Added random writs: craft one from four trade writs in any 2×2 or 3×3 arrangement. On signing, an eligible preset is drawn for the villager's profession using global pool weights; enabled variants are chosen uniformly after the preset.
- Profession-based Hero of the Village gifts can be replaced by one random writ (8%) or chaos writ (2%); the remaining 90% keeps the original gift by default. This is independent of the chaos obtain mode.
- Trade and random writs share the normal per-villager limit; chaos and total limits remain separate.
- Tooltips show core information by default and expand usage, notices and item details with Shift.
- Newly signed Chaos Writ Unlock trades have a base price of 32 emeralds; existing villager offers are unchanged.

### Customization

- Moved settings to the shared `config/writ-common.toml`; old per-world `serverconfig/writ-server.toml` files are ignored and settings must be copied manually.
- Chaos trades hard-deny structure blocks, structure voids and jigsaws; barriers, light blocks and debug sticks remain eligible.
- Unverified staging is isolated as `.bak.tmp.orphan` (with numbered suffixes when needed) without replacing a valid backup.
- Configuration backups rotate only on schema upgrades; comment-only edits are not written, and a newer `schema_version` is rejected instead of silently using an older backup.
- If the active config is missing and existing `.bak` / `.bak.tmp` files are unusable, startup now fails instead of silently creating defaults.
- Added `[hero_gifts]` server settings: `enabled`, `random_percent` and `chaos_percent`, read at game or dedicated server process startup; `/reload` and switching worlds do not reread them. Invalid percentage totals disable replacement.

## 1.0.0

First public release of Writ (商契) for Minecraft 1.20.1 and Forge 47.4.10+.

### Writs

- **Trade writ:** carries one predefined trade. Using it on a villager adds that trade to the end of the villager's trade list.
- **Chaos writ:** adds a random trade on use. One random item is the payment and one random item is the result, drawn from every registered item except a fixed deny list and any configured exclusions.
- Villagers accept writs only if they are adults, have a profession, are not nitwits, have traded at least once and are not trading with another player. A refused writ is never consumed, and every refusal explains its reason.
- Per-villager limits for trade writs, chaos writs and writs in total (default 8 / 3 / 10).
- Tooltips show the tier, the eligible professions, the exact trade and the current choice. Hold Shift for enchantments, potion effects and container contents.

### Acquisition

- Writs drop from chests in 13 kinds of structures. Each generated chest makes two independent drop attempts, and every structure has its own tier mix and themed trades.
- The Elder Guardian, Warden, Ender Dragon and Wither can award exclusive writs to the player credited with the kill.
- Chaos writ obtain modes: `TRADE` (a Chaos Writ Unlock writ found in dungeons teaches a villager to sell chaos writs) or `CRAFT_9` (craft one chaos writ from nine trade writs).

### Content

- Five tiers: N Common, R Rare, SR Superior, SSR Precious and UR Legendary, each with its own name color.
- Trades for all 13 vanilla villager professions: bulk supplies, processing services, shulker-box supply kits, enchanted books, named enchanted gear and rare materials.
- Ordered variants: some writs offer several versions of a trade. Cycle forward by using the writ in the air, or backward while sneaking. The choice applies to the whole stack.
- When a villager trade is paid with a container that still holds items, the contents are returned to the player.

### Customization

- Datapack-driven presets, pools, chest sources, boss sources and chaos item lists, validated on every `/reload` with diagnostics in the server log.
- Server configuration (`serverconfig/writ-server.toml`) for the per-villager limits, the chaos writ obtain mode and the parameters of chaos trades.

### Localization

- English, Simplified Chinese and French.

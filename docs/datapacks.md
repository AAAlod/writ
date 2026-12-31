[English](datapacks.md) | [简体中文](datapacks.zh-CN.md)

# Writ Datapack Reference

This reference is for datapack and modpack authors. It covers trade data formats, loot rolls, validation and tool customization. See the [Gameplay Guide](gameplay.md) for how these features work in play.

> **For Writ 1.4.1.** Writ 1.4.0 datapacks work without changes. Servers still on 1.3.1 can use the [1.3.1 datapack reference](https://github.com/AAAlod/writ/blob/v1.3.1/docs/datapacks.md).

## Contents

- [From manual tests to natural drops](#from-manual-tests-to-natural-drops)
- [Layers and lifecycle](#layers-and-lifecycle)
- [Combining sources and gifts](#combining-sources-and-gifts)
- [Administration](#administration)
- [Upgrading from 1.3.1](#upgrading-from-131)
- [Fundamentals](#fundamentals)
- [Pools](#pools)
- [Presets](#presets)
- [Variants](#variants)
- [Acquisition sources](#acquisition-sources)
- [Hero of the Village gifts](#hero-of-the-village-gifts)
- [Chaos configuration](#chaos-configuration)
- [Tool customization](#tool-customization)
- [Server configuration](#server-configuration)
- [Complete example](#complete-example)
- [Reloading, validation and troubleshooting](#reloading-validation-and-troubleshooting)

## From manual tests to natural drops

Put [writ-basics](../examples/writ-basics) in a test world's `datapacks` and run `/reload`. Each file defines one trade. Start with just `cost_a` and `result` inside `trade`. Test by command before choosing where to distribute the writ.

**Manual only** · `data/example/writs/presets/apple.json`. Defaults are pool `writ:n`, preset weight 0, 8 uses, 1 villager XP and price multiplier 0.05. A string item ID means one item without NBT.

```json
{
  "trade": {
    "cost_a": "minecraft:emerald",
    "result": "minecraft:apple"
  }
}
```

**Positive weight and full trade** · `data/example/writs/presets/bread.json`. End cities roll R. This preset allows just that source and opts out of random writs. Pie inherits uses and multiplier, yields one item and awards 3 XP. Omitting `sources` allows all matching specific chest and boss sources. General loot still needs `general_loot: true`.

```json
{
  "pool": "r",
  "weight": 1,
  "sources": [
    "writ:end_city"
  ],
  "random_writ": false,
  "trade": {
    "cost_a": {
      "item": "minecraft:emerald",
      "count": 2
    },
    "result": {
      "item": "minecraft:bread",
      "count": 4
    },
    "max_uses": 6,
    "villager_xp": 2,
    "price_multiplier": 0.05
  },
  "variants": [
    {
      "id": "pie",
      "villager_xp": 3,
      "trade": {
        "result": "minecraft:pumpkin_pie"
      }
    }
  ]
}
```

**Pause and restore** · Issue a writ first using the commands below. Enable [writ-pause](../examples/writ-pause) at higher priority. Its bread.json at the same path contains only a flag. Existing writs can still be signed or reselected. New distribution including admin give stops. Remove the overlay and reload to restore it.

```json
{
  "enabled": false
}
```

Start with only `writ-basics`. Hold the issued writ in your main hand before inspecting it. Then enable `writ-pause`, run `/reload` and repeat the bread command. The server should refuse the new delivery.

```mcfunction
/writ inspect example:apple
/writ give @s example:apple
/writ inspect example:bread pie
/writ give @s example:bread pie count 2
/writ inspect hand
/writ stats errors
```

**Repair** · An overlay containing `{"enabled":false,"weight":0}` mixes a flag with an incomplete definition. Check `/writ stats errors` and the preset origin, remove weight and reload. For manual distribution copy the full definition and set weight to zero.

## Layers and lifecycle

- Presets, pools, chest and boss sources, gifts and explicit variants accept Forge `"conditions":[{"type":"forge:mod_loaded","modid":"examplemod"}]`. All must match. Unmet conditions skip a layer or option. Invalid conditions block fallback for that ID. Weights for conditionally skipped pools are removed. Misspelled pools remain errors.
- Read from highest priority to the first full definition. Definitions replace whole objects. A preset flag layer contains at least one boolean among `enabled`, `hard_disabled`, `random_writ` plus optional conditions. A full definition ignores lower `enabled` and `random_writ` values. Both default to `true` unless set here or in a higher flag layer. The highest explicit hard flag wins across definitions, default false. Unreadable layers encountered while resolving it freeze the ID.
- `hard_disabled: true` also blocks signing and reselection until cleared or overridden with false. Signed offers remain intact. A new signature that would issue a specific blocked trade writ fails without consuming the input. `random_writ: false` opts out of random draws. True still requires eligibility.
- At most 16,384 effective choices including the default and 8 MiB encoded total. Each option must fit a 256 KiB chunk including its header. Overflow blocks distribution and reselection. Existing valid choices can sign. Repair stale choices by selecting again after recovery. Hover to compare differing parameters. Reopen the selector after reload.

### What each preset state allows

Assume all other requirements are met and the old selection is valid. Villagers keep signed offers in every row. A dash means the action is unavailable.

| State | Natural drops | Random draws | `/writ give` | Sign existing | Reselect |
|---|---|---|---|---|---|
| Active | Yes | Yes | Yes | Yes | Yes |
| `weight: 0` | — | — | Yes | Yes | Yes |
| `random_writ: false` | Yes | — | Yes | Yes | Yes |
| `enabled: false` | — | — | — | Yes | Yes |
| `hard_disabled: true` | — | — | — | — | — |
| Choice limit exceeded | — | — | — | Yes | — |
| Missing or broken definition | — | — | — | — | — |

Suppose the bottom pack defines a trade, the middle pack supplies only `{"enabled":false}`, and the top pack supplies a conditional replacement trade. If the condition passes, the new definition defaults to `enabled: true`. If it fails, the original trade stays paused. A malformed condition blocks the ID. If the middle pack instead sets `hard_disabled: true`, even a full replacement needs an explicit `hard_disabled: false` to lift it.

## Combining sources and gifts

- Chest and boss `mode` defaults to `base`. Conflicting bases disable the shared roll for that target. An `append` requires a valid base, omits chance and cannot inherit global weights. Each contribution matches its own source key. Pool weights add unless explicitly zero in the base. Independent sources each roll once in ID order, separately from general loot. Append and independent default to no global inheritance. Avoid cross-category ID collisions and reserve `writ:general`.
- Save these as `data/example/writs/loot/sources/extra.json` and `bonus.json`. For bosses use `loot/bosses/` and `entity`.

```json
{"mode":"append","loot_table":"minecraft:chests/end_city_treasure","pool_weights":{"r":5}}
```

```json
{"mode":"independent","loot_table":"minecraft:chests/end_city_treasure","contract_drop_chance":0.1,"pool_weights":{"r":1}}
```

- `data/minecraft/writs/hero_gifts/farmer.json` maps to profession `minecraft:farmer`. Repeat `loot_table` or nonempty `loot_tables` in replacements. To disable use just `{"enabled":false}`. Omitted percentages inherit startup configuration. Global disable wins. Total must be at most 100. Chaos rolls first, then random. The remainder and empty draws keep the original gift.

```json
{"loot_table":"minecraft:gameplay/hero_of_the_village/farmer_gift","chaos_percent":2.5,"random_percent":5}
```

- Pools accept `"color":"#789ABC"` or one of 16 vanilla color names. Invalid colors fall back. Existing display snapshots update on successful reselection.
- Under `data/writ/tags/items/` use `chaos_exclusions.json` for both directions or `chaos_payment_exclusions.json` and `chaos_result_exclusions.json` separately. These add to config and hard exclusions. Example `{"replace":false,"values":["minecraft:apple"]}`.

## Administration

Permission level 2. Queries are read-only. Lists show ten entries per page. Append `page 2` to a list query. The bare `/writ stats` summary has no pages. Give issues 1–64 per player, default 1. Overflow drops at their feet.

```text
/writ inspect <preset> [variant_id]
/writ inspect hand [player <player>] [offhand]
/writ inspect <chaos|pool|source|boss|gift|table|entity> <id>
/writ stats [presets|variants|pools|sources|gifts|chaos|errors|warnings|skipped]
/writ give <targets> <preset> [variant_id|variant <variant_id>] [count <n>]
/writ exemption clear <target>
```

- Bare preset, pool, source and boss IDs use `writ:`. Gift professions, chaos items, loot tables and entities default to `minecraft:`.
- Only `give` uses `variant <id>` for choices named `count` or `variant`. For a choice named `page`, use `/writ inspect <preset> page`. Append `page 2` for its second page.
- `exemption clear` removes protection from one living entity.

| Question | Command |
|---|---|
| Which rolls target End City chests? | `/writ inspect table minecraft:chests/end_city_treasure` |
| What drops from the Wither? | `/writ inspect entity minecraft:wither` |
| Which rates apply to farmers? | `/writ inspect gift minecraft:farmer` |
| Can chaos trades take or give apples? | `/writ inspect chaos minecraft:apple` |

## Upgrading from 1.3.1

1. Keep existing full trades and sources. Sources without `mode` use `base`. New presets without `weight` are manual only.
2. Run `/reload` and check `/writ stats errors` for misspellings and misplaced fields. Use `/writ stats warnings` and `/writ stats skipped` to distinguish warnings from unmet conditions.
3. Compare `/writ inspect hand` with the current definition, for example `/writ inspect example:bread pie`. Reopen the selector after a reload. Confirming a choice updates the snapshot. Signed offers stay unchanged.

## Fundamentals

### What a datapack can customize

A datapack can customize trades, loot and tools.

- Add, change or retire **presets**: the trades that trade writs carry;
- Add, change or disable **pools**: the tiers and other groups that presets belong to;
- Add or change **chest sources** and **boss sources**: where writs drop and with which pools;
- Set **Hero of the Village gifts** by profession;
- Restrict which items **chaos writs** can draw.
- Override [tool drops and recipes](#tool-customization).

These things are fixed and cannot be changed by data:

- Writs can only be applied to the vanilla `minecraft:villager`. The villager eligibility rules cannot be changed.
- The per-villager limits, the obtain mode and the parameters of chaos trades are [server configuration](#server-configuration), not datapack data.
- Shared chest sources roll twice and shared boss sources once. Each independent source adds one roll.
- A chaos trade always costs one item and gives one item. The hard-deny list for chaos writs cannot be lifted.

### Directory structure

Writ reads JSON files under `data/<namespace>/writs/` in every enabled datapack:

```text
data/<namespace>/writs/
├── hero_gifts/       profession gifts
├── presets/          trade presets, one per file (subfolders allowed)
├── loot/
│   ├── pools/        pools (tiers and purpose groups)
│   ├── sources/      chest sources
│   └── bosses/       boss sources
└── chaos/
    └── config.json   chaos configuration (read only from the writ namespace)
```

Files elsewhere under `writs/` are ignored.

The file path determines each object's ID:

| File | ID |
|---|---|
| `data/example/writs/presets/honey_supply.json` | preset `example:honey_supply` |
| `data/example/writs/presets/food/bread.json` | preset `example:food/bread` |
| `data/example/writs/loot/pools/mythic.json` | pool `example:mythic` |
| `data/example/writs/loot/sources/plains_houses.json` | source key `example:plains_houses` |
| `data/example/writs/loot/bosses/evoker.json` | source key `example:evoker` |
| `data/minecraft/writs/hero_gifts/farmer.json` | gift mapping for `minecraft:farmer` |

Wherever a pool ID or source key is written in JSON without a namespace, it means the `writ` namespace. For example, `"r"` means `writ:r` and `"simple_dungeon"` means `writ:simple_dungeon`. Item, entity, profession and loot table IDs without a namespace mean `minecraft`, as usual.

### pack.mcmeta

Minecraft 1.20.1 uses data pack format `15`:

```json
{
  "pack": {
    "pack_format": 15,
    "description": "My Writ content"
  }
}
```

### Pack priority and overriding

Writ follows the normal Minecraft datapack rules:

- Full definitions replace lower ones at the same path. See above for conditions and preset flags. Recipes replace whole recipes.
- Built-in preset data lives in the `writ` namespace, for example `data/writ/writs/presets/glass.json`. To change a built-in file, copy it to the same path in your pack and edit the copy. A pack in the world's `datapacks` folder normally has priority over mod data. You can check and change the order with `/datapack list` and `/datapack enable`.
- Gift mappings use the profession namespace. Override a vanilla profession under `data/minecraft/writs/hero_gifts/`.
- To add new content, use your own namespace.

You cannot delete a built-in file through a datapack, but you can disable its natural distribution:

| Goal | Override |
|---|---|
| Stop a built-in preset from dropping | Set its `weight` to `0`. |
| Turn off a built-in chest or boss source | Set its `contract_drop_chance` to `0`. |
| Remove a whole tier from natural and random selection | Add `"disabled": true` to the pool file. |
| Pause new distribution but keep valid old writs usable | Add a higher layer with `{"enabled":false}`. |
| Also block signing and reselection | Use `{"hard_disabled":true}`. Signed offers remain. |

All these overrides preserve signed trades. Only `hard_disabled: true` blocks signing an otherwise valid existing writ. Setting a base chance to zero stops its shared rolls, including appended contributions. Independent rolls keep their own chances. Zero preset weight or a disabled pool also excludes affected presets from random draws.

### Reload behavior

Writ rebuilds all of its data at world load and on every `/reload`. A reload has these effects:

- Pools, presets, sources, profession gift mappings and chaos configuration update together.
- A successful server datapack reload closes open selectors and prompts players to reopen them. Players keep any trade writs they already drew. On older clients, close the old screen manually before reopening it.
- **Existing trade writs immediately use the new definitions.** The trade a villager receives is always resolved from the current preset.
- Reloading does **not** refresh existing writ previews. They show the stored snapshot, which can be updated when a choice is confirmed.
- Reloading does not rewrite trades already added to villagers.
- Chests whose loot has already been generated are not affected.
- The obtain mode is **not** re-read on `/reload` or when switching worlds. Restart the game or dedicated server process to change it.

## Pools

A pool groups presets for natural drops. Writ defines the five tiers and one purpose pool:

| Pool | `weight` | `kind` | Notes |
|---|---|---|---|
| `writ:n` | 45 | `rarity` | Tier N |
| `writ:r` | 35 | `rarity` | Tier R |
| `writ:sr` | 14 | `rarity` | Tier SR |
| `writ:ssr` | 5 | `rarity` | Tier SSR |
| `writ:ur` | 1 | `rarity` | Tier UR |
| `writ:unlock` | 0 | `purpose` | Holds the Chaos Writ Unlock preset |

Every built-in chest and boss source sets its own pool weights and does not inherit these global weights (see [Pool weights at a source](#pool-weights-at-a-source)). General Overworld loot and random writs use global weights, independently of source-specific weights.

### Random writ candidates

When `sources` is omitted, the preset can still be drawn with all chest and general drops disabled. Set `random_writ: false` to exclude it from random draws.

Random writs need no extra fields; they draw from existing presets. A preset is a candidate for a villager when all of the following hold:

- Distribution is allowed, `random_writ` is `true` (default) and the preset meets [natural eligibility](#natural-eligibility).
- its pool is an enabled `rarity` pool with a positive global `weight`;
- `allowed_professions` is empty or contains the villager's profession;
- neither its default result nor any enabled variant result is a trade, random or chaos writ;
- it has enabled general loot with a positive general chance, omits `sources`, or at least one listed **chest** source can reach it (positive `contract_drop_chance` and a positive effective weight for its pool). Boss sources alone do not qualify;
- a dynamic preset has at least one valid choice.

The draw picks a pool by global pool weight (built-in N 45 / R 35 / SR 14 / SSR 5 / UR 1), counting only pools that have candidates, then a preset by `weight` within that pool. Source chances and `pool_weights` only decide reachability; they do not change the odds. Omitting `sources` satisfies the source condition even when no chest source is reachable, so disabling every chest source does not necessarily disable random writs. A single valid choice signs immediately. With multiple choices, the draw consumes the random writ in Survival and produces a trade writ before opening the selector. Confirming attempts to sign with the original villager; cancellation or a failed signing attempt keeps the generated trade writ. Choices do not make a preset more likely to be drawn.

### Pool fields

File: `data/<namespace>/writs/loot/pools/<name>.json`

| Field | Type | Required | Default | Description |
|---|---|---|---|---|
| `weight` | integer ≥ 0 | yes | — | Global weight, used by random writs and sources that inherit global weights. It must be written as a plain integer: `5` is valid, `5.0` is not. |
| `kind` | `"rarity"` or `"purpose"` | yes | — | Controls the tooltip. `rarity` shows the pool as a tier line. `purpose` shows "Purpose: *label*". |
| `label` | non-empty string | yes | — | Display text. It is also the fallback when `translation_key` is missing on the client. |
| `translation_key` | string | no | none | Language key for the display text. |
| `disabled` | boolean | no | `false` | When `true`, presets in this pool never drop naturally. |
| `color` | string | no | pool fallback | Use `#RRGGBB` or a vanilla color name. Invalid values fall back with a warning in `/writ inspect pool <id>`. Existing snapshots retain their color until a successful reselection. |
| `conditions` | array | no | none | All Forge conditions must pass. Otherwise try the next lower layer. |

```json
{
  "weight": 2,
  "kind": "rarity",
  "label": "Mythic",
  "translation_key": "example.pool.mythic"
}
```

### Validation and disabled pools

- An invalid pool file is discarded and reported.
- Presets that name a missing pool still load, but they are excluded from natural drops. A warning is logged.
- A source whose `pool_weights` names a missing pool is disabled. A disabled pool still counts as a known pool, so a source that weights it stays enabled. The disabled pool is simply never selected, and a warning is logged when a positive weight points to it.
- A pool skipped by conditions is different from a missing ID. Its weight is removed. If all explicitly listed pools are skipped, global weights do not take over.
- If no valid pool exists at all, natural writ drops are switched off entirely.

## Presets

Flag-only layers accept only flags and conditions. See the validation rules below for full definitions.

A preset defines one trade that trade writs can carry.

File: `data/<namespace>/writs/presets/<path>.json`, with ID `<namespace>:<path>`

### Preset fields

| Field | Type | Required | Default | Description |
|---|---|---|---|---|
| `pool` | pool ID | no | `writ:n` | The pool (tier) of this preset. A bare name means the `writ` namespace. |
| `rarity` | pool ID | no | same as `pool` | Legacy alias. If both are set, they must identify the same pool. |
| `enabled` | boolean | no | `true` | `false` stops distribution. Valid existing writs can still be signed or reselected. |
| `hard_disabled` | boolean | no | inherited, otherwise `false` | `true` also blocks signing and reselection. Explicit `false` clears a lower hard disable. Signed offers stay intact. |
| `random_writ` | boolean | no | `true` | `false` excludes random draws. `true` still requires eligibility. |
| `conditions` | array | no | none | All Forge conditions must pass. Otherwise try the next lower layer. |
| `weight` | integer ≥ 0 | no | `0` | Weight within the pool. `0` means the preset never drops naturally. |
| `trade` | object | full definitions only | — | The trade. See [Trade object](#trade-object). |
| `allowed_professions` | array of profession IDs | no | any profession | Professions that can sign the writ. Every ID must be a registered villager profession. An empty array also means any profession. |
| `sources` | array of source keys | no | any source | Permitted specific chest and boss sources; general Overworld loot is controlled independently by `general_loot`. See [Source restrictions](#source-restrictions). If present, the array must be non-empty, contain only strings and contain no duplicates. |
| `loot_modes` | array of `"TRADE"` / `"CRAFT_9"` | no | both | Obtain modes in which the preset drops naturally. An empty array means it never drops naturally, and a warning is logged. |
| `display_name` | non-empty string | no | none | Plain-text name of the trade. |
| `display_translation_key` | string | no | none | Language key for the name of the trade. |
| `default_variant_label` | non-empty string | no | none | Plain-text name of the default choice. Only shown when the preset has variants. |
| `default_variant_translation_key` | non-empty string | no | none | Language key for the default choice. |
| `variants` | array | no | none | Ordered alternative trades. See [Variants](#variants). |
| `dynamic_result` | object | no | none | Generate result choices from an item tag; see [Dynamic result choices](#dynamic-result-choices). Cannot be combined with nonempty `variants`. |
| `general_loot` | boolean | no | `false` | Opt this preset into the general Overworld container pool independently of `sources`, subject to natural eligibility and a positive global rarity-pool weight. |

### Dynamic result choices

`dynamic_result.tag` is the required item tag ID (without `#`), and `exclude_tag` is an optional item tag ID to exclude in addition to `#writ:contract_exclusions`. Every explicitly named tag must exist: a missing `tag` or `exclude_tag` invalidates the preset. If filtering leaves no choices, the preset stays loaded but drops, random draws, `/writ give`, signing and reselection stop. Restore a valid candidate and reload. Signed offers remain.

For example, to draw logs while honoring the log-specific exclusion tag, add this field to a preset:

```json
{
  "dynamic_result": {
    "tag": "minecraft:logs",
    "exclude_tag": "writ:log_contract_exclusions"
  }
}
```

Choices are deduplicated and sorted by item ID, with the first item becoming the default. Each choice inherits the template result's count and NBT, costs and `max_uses`, `villager_xp` and `price_multiplier`. Items whose maximum stack size is smaller than the template result's `count` are filtered out; authors should ensure any inherited NBT makes sense for all matching items. Dynamic choices cannot be combined with nonempty explicit `variants`.

The built-in exclusion tags (`#writ:contract_exclusions`, `#writ:log_contract_exclusions` and `#writ:sapling_contract_exclusions`) are ordinary item tags that are empty by default. Datapacks can merge, nest or `replace` them—for example, to exclude valuable logs from `writ:log_supply` and offer them in a separate preset. If a saved choice on an unsigned writ is later removed or excluded, use the writ in the air to confirm a remaining choice (or restore an eligible item in data if none remain). Reloading these tags does not rewrite existing signed trades.

By contrast, `writ:sapling_for_logs` uses explicit `variants` for sapling-to-log pairs rather than `dynamic_result`; datapacks can override or extend its `variants` directly, and it does not use dynamic exclusion tags.

In `CRAFT_9` mode, any preset whose default trade or any enabled choice yields `writ:chaos_writ` is excluded from natural drops as a whole and logged. It remains loaded for manual or existing writs, and already signed trades remain unchanged.

A complete non-wood example is in [`examples/ingot-writ`](../examples/ingot-writ/). Copy that directory to a world's `datapacks` folder and reload. Its price is illustrative, not balanced. It combines vanilla items with the optional Forge ingots tag; individual mods must register their items in that tag. To add a dedicated exclusion list, create an item tag and set `exclude_tag` to its ID.

### Trade object

| Field | Type | Required | Description |
|---|---|---|---|
| `cost_a` | item stack | yes | First payment. |
| `cost_b` | item stack or `null` | no | Second payment. Omit it or use `null` for none. |
| `result` | item stack | yes | What the villager sells. |
| `max_uses` | integer > 0 | no, default 8 | Uses before the trade is out of stock until the villager restocks. |
| `villager_xp` | integer ≥ 0 | no, default 1 | Experience the villager gains per trade. |
| `price_multiplier` | number ≥ 0 | no, default 0.05 | Vanilla price multiplier: how strongly demand and reputation move the price. Vanilla commonly uses `0.05`, and `0.2` for tools and armor. Must be finite. |

### Item stacks

`"minecraft:emerald"` means one emerald without NBT. Use an object for a different count or custom NBT.

| Field | Type | Required | Description |
|---|---|---|---|
| `item` | item ID | yes | A registered item. Air is not allowed. |
| `count` | integer | no, default 1 | From 1 to the item's maximum stack size. For example, a pickaxe allows only 1 and an ender pearl at most 16. |
| `nbt` | SNBT string or JSON object | no | Item NBT. |

`nbt` rules:

- It must describe a compound tag.
- An SNBT string is recommended, because it keeps exact NBT types such as `1b` or `5s`. In the JSON object form, numbers are converted without explicit types.
- It must not contain the keys `preset_id`, `contract_version` or `display_snapshot`.
- Its serialized size must not exceed 65,536 bytes.

```json
{
  "item": "minecraft:diamond_pickaxe",
  "count": 1,
  "nbt": "{Enchantments:[{id:\"minecraft:efficiency\",lvl:5s},{id:\"minecraft:silk_touch\",lvl:1s}]}"
}
```

When any item in the trade has NBT, the writ stores the full item for its tooltip. Players can then hold Shift to read the result item's enchantments, potion effects or container contents.

### Container payments

To sell a filled container, use an empty shulker box as `cost_b` and a filled one as `result`, as the built-in kits do. Vanilla trade matching can accept a payment with additional NBT, so a player could pay with a box that still holds items. For normal merchant-menu trades, Writ refunds contents stored in `BlockEntityTag.Items` when a payment stack is fully consumed. If either cost explicitly specifies that contents list, no refund is attempted for the offer. Other storage formats and partially consumed stacks are not covered.

### Display names

The writ's name is *Trade Writ: …* followed by the name of the trade. The trade name is resolved in this order:

1. `display_translation_key`. If the client has no such key, `display_name` is used, then the preset ID.
2. `display_name`.
3. The language key `<namespace>.preset.<path>`. If the client has no such key, the raw preset ID is used.

A datapack cannot ship language files. Always provide `display_name` as a readable fallback, and ship a resource pack if you need translations. The preview stores naming metadata and trade details when the writ is generated or a choice is confirmed. Reloading alone does not update the snapshot; translated text still depends on the client's language resources.

### Natural eligibility

A preset can drop naturally only if all of these hold:

- `enabled` is true, `hard_disabled` is false and the selector fits its budget;
- its pool exists and is not disabled;
- its `weight` is greater than 0;
- its `loot_modes` contains the server's current obtain mode;
- In `CRAFT_9` mode, neither the base trade nor any enabled choice may give `writ:chaos_writ` if the preset is to drop naturally.
- A dynamic preset needs at least one valid choice.

Zero weight still allows manual distribution. See above for hard disables, stale choices and overflow.

### Invalid presets

If a defined field is invalid, or a variant contains an invalid or unrecognized field, the whole preset is discarded and the error is logged. Writs that carry the ID of a discarded preset are refused with "The trade on this writ is misconfigured on this server". Writs for IDs that do not exist at all are refused with "This server doesn't know the trade on this writ".

Check `/writ inspect hand` before replacing the file. A flag layer alone has no base definition (`preset_missing`). If all definitions fail their conditions (`preset_conditions`), check mod dependencies. For `preset_disabled`, check the effective `hard_disabled` flag. For `variant.no_choices`, restore an eligible item. For `result_blocked`, check whether the **output** writ can currently be issued.

Recognized misspellings and misplaced fields invalidate the preset. For example, correct `weigth` to `weight` and move `trade.weight` to the top level. Use `enabled: false` to pause a preset. Other unrecognized extension metadata, such as a top-level `extension_metadata`, produces a warning and is ignored. Unknown fields in variants and their `trade` objects are errors.

## Variants

Variants turn one preset into an ordered list of choices. Players browse and confirm choices in the trade selector. The preset's own trade is always the first choice, and the enabled variants follow in array order.

### Variant fields

| Field | Type | Required | Default | Description |
|---|---|---|---|---|
| `id` | string | yes | — | Lowercase letters, digits and `_`, at most 128 characters. Must not be `default` and must be unique within the preset, including disabled and conditionally skipped variants. |
| `label` | non-empty string | no | none | Plain-text name of the choice. |
| `translation_key` | non-empty string | no | none | Language key for the choice. If the client has no such key, `label` is used, then `id`. |
| `enabled` | boolean | no | `true` | `false` hides the variant. It is still validated. |
| `max_uses` | integer > 0 | no | the preset's | Overrides `max_uses`. |
| `conditions` | array | no | none | Forge conditions. |
| `villager_xp`, `price_multiplier` | as in trade | no | inherited | Alongside id. |
| `trade` | object | no | the preset's | May contain only `cost_a`, `cost_b` and `result`. |

Other rules:

- Up to 65,536 raw variants. Disabled and skipped entries count and must still have unique IDs.
- Up to 16,384 choices including the default and 8 MiB encoded total. Each choice must fit a 256 KiB chunk including its header. Overflow blocks drops, random draws, `/writ give` and reselection. Valid old choices can still be signed.
- Any field not listed above is an error, both in the variant and in its `trade` object.
- Replacing a slot resets omitted count to one and clears inherited NBT.
- A `writ:chaos_writ` base result cannot have active variants. Disabled variants still validate items. Unmet conditions skip item checks. Malformed conditions invalidate the preset.
- If a choice has neither a translation key nor a label, it is named after its result item.

### Inheritance

| Property | Variant behavior |
|---|---|
| `cost_a`, `result` | Inherited unless given in `trade`. |
| `cost_b` | Inherited unless given in `trade`. `"cost_b": null` removes the second payment. |
| `max_uses` | Inherited unless given. |
| `villager_xp`, `price_multiplier` | Override separately on the variant itself. Omitted values inherit. |
| `pool`, `weight`, `sources`, `allowed_professions`, `loot_modes`, `general_loot`, `enabled`, `hard_disabled`, `random_writ`, display name | Always the preset's values. Variants do not change what drops or who can sign. |

### Example

```json
{
  "pool": "r",
  "weight": 2,
  "sources": ["desert_pyramid", "simple_dungeon"],
  "allowed_professions": ["minecraft:mason"],
  "display_name": "Glass Supply",
  "default_variant_label": "Buy Outright",
  "trade": {
    "cost_a": { "item": "minecraft:emerald", "count": 5 },
    "result": { "item": "minecraft:glass", "count": 16 },
    "max_uses": 6,
    "villager_xp": 2,
    "price_multiplier": 0.05
  },
  "variants": [
    {
      "id": "smelt_sand",
      "label": "Smelt Your Sand",
      "max_uses": 24,
      "trade": {
        "cost_a": { "item": "minecraft:emerald", "count": 1 },
        "cost_b": { "item": "minecraft:sand", "count": 16 },
        "result": { "item": "minecraft:glass", "count": 16 }
      }
    }
  ]
}
```

### Changing variants later

A writ remembers its choice by the variant `id`:

- **Reordering** variants is safe.
- Removing, disabling, renaming or conditionally skipping the selected variant invalidates that choice. Use the writ in the air to choose again. If the selector also exceeds capacity, fix the size first (`variant.too_large`).
- If all explicit variants are removed, an older writ with a stale choice can still open the selector and confirm the base trade to clear that choice.
- Natural drops select the first option. Admin give can select a variant.

## Acquisition sources

### How a writ is selected

Every chest attempt and every boss attempt works the same way:

1. **Chance.** The attempt succeeds with probability `contract_drop_chance`. If it fails, no extra trade writ is generated by that attempt.
2. **Candidates.** Writ collects the presets that are [naturally eligible](#natural-eligibility) and allowed at this source (see [Source restrictions](#source-restrictions)).
3. **Pool.** A pool is drawn by its [effective weight at this source](#pool-weights-at-a-source). Only pools with a positive effective weight **and** at least one candidate take part. Pools without candidates therefore do not dilute the roll.
4. **Preset.** A preset is drawn from that pool's candidates by preset `weight`.
5. The writ is created with the default choice selected. If no pool qualifies in step 3, the attempt adds no writ. The original loot is unaffected.

### Source modes

| Mode | Chance | Inherit global weights by default | Per chest / death | Multiple declarations for one target |
|---|---|---|---|---|
| `base` (default) | Required | Yes | 2 / 1 | Conflict disables shared rolls |
| `append` | Must omit | No, cannot enable | Shares a valid base | Contributions add up |
| `independent` | Required | No, can enable | 1 / 1 per source | Each rolls separately |

An End City chest with one base, two appends and one independent source gets two shared attempts and one separate attempt. If bases conflict, only the independent attempt remains. General Overworld loot rolls separately.

### Pool weights at a source

Calculate each declaration’s weight separately.

- If the pool is listed in the source's `pool_weights`, the listed value is used.
- For an unlisted pool, use its global `weight` if `inherit_global_weights` is `true`. Only `base` enables this by default.
- Otherwise the effective weight is 0.

Shared rolls add base and append weights per pool. An explicit zero in the base blocks all additions for that pool. A preset must match the source key of at least one positive contributor. If conditions filter out every explicitly listed pool, the declaration does not fall back to global weights.

Set `inherit_global_weights` to `false` when you want a source to roll only the pools it lists. All built-in sources do this.

### Source restrictions

A preset's `sources` restricts specific chest and boss sources; it does not restrict general Overworld loot enabled by `general_loot`. A source key is the source file's ID without the `loot/sources/` or `loot/bosses/` folder:

| Source file | Key |
|---|---|
| `data/writ/writs/loot/sources/nether_bridge.json` | `writ:nether_bridge` |
| `data/writ/writs/loot/bosses/warden.json` | `writ:warden` |
| `data/example/writs/loot/sources/plains_houses.json` | `example:plains_houses` |

- If `sources` is omitted, the preset can drop from **every** source that gives its pool a positive weight, including the built-in sources. Use `sources` to keep custom presets out of built-in specific sources, and leave `general_loot` disabled if they should also stay out of general loot.
- A key that matches no enabled source only causes a warning. The preset just never drops there.
- Chest sources and boss sources share one key space. Do not give a chest source file and a boss source file the same name in the same namespace.

Built-in source keys: `writ:abandoned_mineshaft`, `writ:ancient_city`, `writ:bastion`, `writ:bastion_treasure`, `writ:buried_treasure`, `writ:desert_pyramid`, `writ:end_city`, `writ:nether_bridge`, `writ:pillager_outpost`, `writ:shipwreck`, `writ:simple_dungeon`, `writ:stronghold`, `writ:underwater_ruin`, `writ:woodland_mansion`, and the bosses `writ:elder_guardian`, `writ:ender_dragon`, `writ:warden`, `writ:wither`.

### Chest sources

File: `data/<namespace>/writs/loot/sources/<name>.json`

| Field | Type | Required | Default | Description |
|---|---|---|---|---|
| `mode` | string | no | `base` | `base` defines the shared roll. `append` adds weights to a valid base and forbids an explicit chance or global inheritance. `independent` makes one separate attempt. |
| `conditions` | array | no | none | All Forge conditions must pass. Otherwise try the next lower layer. |
| `loot_table` | loot table ID | one of the two | — | A single loot table. |
| `loot_tables` | array of loot table IDs | one of the two | — | Several loot tables that share the settings of this file. The array must be non-empty and contain no duplicates. |
| `contract_drop_chance` | number from 0 to 1 | required except append | — | Chance of each attempt. |
| `pool_weights` | object: pool ID → integer ≥ 0 | no | `{}` | Per-pool weights at this source. Keys may omit the `writ` namespace. Unknown IDs invalidate the source. Pools skipped by conditions are filtered out. |
| `inherit_global_weights` | boolean | no | true for base only | Whether unlisted pools use their global weight. |

Exactly one of `loot_table` and `loot_tables` must be present.

For an extra roll, save this as `data/example/writs/loot/sources/library_bonus.json`. Omitting `mode` would create a second base and disable shared rolls on both tables.

```json
{
  "mode": "independent",
  "loot_tables": [
    "minecraft:chests/stronghold_library",
    "minecraft:chests/stronghold_corridor"
  ],
  "contract_drop_chance": 0.1,
  "inherit_global_weights": false,
  "pool_weights": { "r": 40, "sr": 40, "ssr": 20 }
}
```

To **replace** the built-in base instead, copy `data/writ/writs/loot/sources/stronghold.json` to the same path in your pack. For example, to change only the chance to 10%, edit `contract_drop_chance` to `0.1` and keep all three tables, including `minecraft:chests/stronghold_crossing`.

#### The two attempts

For the two shared attempts alone, assuming eligible candidates and probability `p` per attempt

- the chance of at least one writ is `1 − (1 − p)²`, for example 0.39 → about 63%;
- the expected number of writs is `2p`.

Only the loot table that is actually being generated counts. Tables pulled in through `minecraft:loot_table` entries inside another table do not trigger attempts of their own.

#### Validation

Each loot table in a source file is validated separately:

- The loot table must exist as a JSON file in the loaded data (`data/<ns>/loot_tables/<path>.json`). Unknown tables are disabled and reported.
- One base per table. Append and independent sources can coexist.
- Invalid chances or weights exclude the declaration from draws. A `base` with a readable target still counts toward base conflicts. A malformed `append` or `independent` does not disable other valid rolls.
- If the mode and target were read before parsing failed, use `/writ inspect table <id>` or `/writ inspect entity <id>` to locate the error. For unreadable targets use `/writ stats errors`.

#### Custom and modded loot tables

Any loot table that exists as a data file can be listed, including tables from your own datapack and from other mods, for example `somemod:chests/tower`. Writ adds its writs on top of the table's normal loot and does not modify the table itself. Sources are designed for chest loot tables. Loot tables that are not stored as data files cannot be detected and are disabled. Mods that replace how containers generate loot have not been verified.

### Boss sources

File: `data/<namespace>/writs/loot/bosses/<name>.json`

| Field | Type | Required | Default | Description |
|---|---|---|---|---|
| `mode` | string | no | `base` | `base` defines the shared roll. `append` adds weights to a valid base and forbids an explicit chance or global inheritance. `independent` makes one separate attempt. |
| `conditions` | array | no | none | All Forge conditions must pass. Otherwise try the next lower layer. |
| `entity` | entity type ID | yes | — | A registered entity type. Exactly one entity per file. The `entities` field is not supported and is an error. |
| `contract_drop_chance` | number from 0 to 1 | required except append | — | Chance per death. |
| `pool_weights` | object: pool ID → integer ≥ 0 | no | `{}` | As for chest sources. |
| `inherit_global_weights` | boolean | no | true for base only | As for chest sources. |

```json
{
  "entity": "minecraft:evoker",
  "contract_drop_chance": 0.1,
  "inherit_global_weights": false,
  "pool_weights": { "sr": 1 }
}
```

Behavior:

- Despite the folder name, any living entity type can be used.
- Settle once per death. Roll once for the shared source and once per independent source.
- The writ goes to the player who gets credit for the kill: into their inventory, or dropped at their feet if the inventory is full. No writ is given if the credited killer is not a real online player (for example, a mod's fake player), or if the `doMobLoot` game rule is `false`.
- Unregistered entities are invalid. Multiple bases for one entity conflict.

### General Overworld loot

Set `"general_loot": true` on a preset to opt it into general Overworld container loot (defaults to `false` for compatibility). The general pool ignores `sources`; for example, a preset with `sources: ["writ:end_city"]` and `general_loot: true` can appear both in End City loot and general Overworld loot. To restrict natural acquisition to general Overworld loot, set `"sources": ["writ:general"]` (a virtual source key used in preset `sources` filters, not a source file).

Each recognized Overworld chest, barrel or chest minecart makes two general attempts at `general_loot_chance` in `config/writ-common.toml` (default `0.25`). Setting it to `0` disables general attempts. At that setting, presets restricted to `writ:general` also leave the random writ candidate pool, assuming no other qualifying source. General loot rolls only `rarity` pools, using global pool weights and preset weights.

General loot approximates chest, barrel and chest-minecart detection from the dimension and loot context: modded containers may be missed, and non-container loot generated at a container's position can occasionally be matched.

## Hero of the Village gifts

Use `data/<profession namespace>/writs/hero_gifts/<profession path>.json` for a registered profession other than unemployed or nitwit. Replacement requires a nonempty gift, the matching villager profession and a listed loot table. Professions can share a table. Higher layers replace the entire mapping. To disable it, use `{"enabled":false}` alone.

| Field | Rule |
|---|---|
| `enabled` | Boolean, defaults to `true`. False keeps the original gift. |
| `loot_table` / `loot_tables` | When enabled, supply exactly one existing table ID or a nonempty list of distinct existing IDs. |
| `random_percent` | 0–100, decimals allowed. Inherits the global random rate, initially 8. |
| `chaos_percent` | 0–100, decimals allowed. Inherits the global chaos rate, initially 2. |
| `conditions` | Optional Forge condition array. Unmet conditions allow a lower mapping. |

Unknown fields invalidate a mapping. Even with `enabled: false`, any supplied tables must exist.

The server reads `hero_gifts` in `writ-common.toml` at startup. Global disable or invalid global rates prevent replacement. If inherited and explicit rates total more than 100, the profession keeps its original gift. One draw assigns the chaos interval first, then random. The remainder or an unavailable outcome keeps the original gift. Random writs are unbound, so any eligible profession can supply candidates. After editing the farmer example, run `/reload` and `/writ inspect gift minecraft:farmer`.

## Chaos configuration

File: `data/writ/writs/chaos/config.json`

Only this exact path in the `writ` namespace is read. Files at `chaos/config.json` in other namespaces are ignored with a warning. To change the configuration, override this file in your datapack. The built-in file excludes the Resonance Focus from both pools:

```json
{
  "exclude": ["writ:resonance_device"]
}
```

### Fields

| Field | Type | Default | Description |
|---|---|---|---|
| `exclude` | array of entries | `[]` | Never drawn, neither as payment nor as result. |
| `payment_allow` | array of entries | every item | When present, payments are drawn only from these entries. |
| `result_allow` | array of entries | every item | When present, results are drawn only from these entries. |

Each entry is a string: an item ID such as `"minecraft:bedrock"`, or an item tag prefixed with `#`, such as `"#minecraft:logs"`. Tags are expanded with the item tags of the current reload.

### How the lists are built

The payment and result lists are each built in four steps:

1. Start from the allow list if one is given. Otherwise start from every registered item, including items from other mods.
2. Remove the fixed **hard-deny** items. These are always removed and cannot be re-allowed: `minecraft:air`, `minecraft:command_block`, `minecraft:chain_command_block`, `minecraft:repeating_command_block`, `minecraft:command_block_minecart`, `minecraft:structure_block`, `minecraft:structure_void`, `minecraft:jigsaw`, `writ:trade_writ`, `writ:random_writ` and `writ:chaos_writ`.
3. Remove everything in `exclude`.
4. Remove `#writ:chaos_exclusions` from both lists, `#writ:chaos_payment_exclusions` from payments and `#writ:chaos_result_exclusions` from results. `allow` cannot override these exclusions.

Each chaos trade then draws one payment and one result, uniformly and independently.

### Validation

- An unknown item or tag only causes a warning. That entry is skipped.
- If the file is malformed, for example a field is not an array or an entry is not a string, the whole configuration is rejected and **both lists become empty**.
- If either list is empty, chaos writs are refused with "No chaos trades are available". An empty allow list such as `"payment_allow": []` is therefore a way to switch chaos trades off.

### Example

```json
{
  "exclude": [
    "writ:resonance_device",
    "minecraft:bedrock",
    "minecraft:barrier",
    "minecraft:light",
    "minecraft:debug_stick",
    "minecraft:knowledge_book",
    "minecraft:spawner",
    "minecraft:end_portal_frame",
    "minecraft:reinforced_deepslate",
    "minecraft:petrified_oak_slab"
  ],
  "payment_allow": ["#minecraft:logs", "#minecraft:wool", "minecraft:emerald"]
}
```

In this example, payments are always logs, wool or an emerald. Results can be any item except the excluded and hard-denied ones.

Replacing the file also replaces its exclusions. Keep `writ:resonance_device` to preserve the default. For additive changes, use the shared or side-specific exclusion tags above.

## Tool customization

### Resonance Focus effects

Set `effects` on the item stack's NBT. For example, this command gives a focus that applies Resistance I for 60 seconds. The same NBT can be supplied on an item stack in a loot table.

```mcfunction
/give @s writ:resonance_device{effects:[{id:"minecraft:resistance",duration_ticks:1200,amplifier:0}]} 1
```

| Field in each list entry | Accepted value |
| --- | --- |
| `id` | Required string ID of a registered status effect, including effects from other mods. |
| `duration_ticks` | Optional positive NBT integer. Omitting it gives a lasting effect with no expiration. Instant effects use one tick. |
| `amplifier` | Optional NBT integer from 0 to 127. The default is 0 (level I). |

An absent or empty `effects` list uses Writ Exemption. A nonempty list replaces the default exemption behavior. It applies effects in order on use and removes them on sneak-use, regardless of who originally applied those ordinary status effects. The focus validates the whole list before applying any effect. Execution is not transactional: a target rejecting one effect does not roll back the other effects that succeeded. A successful change starts the shared per-player cooldown. Duplicate IDs, unknown keys inside an entry, unregistered effects and invalid field types or values cause the whole list to be rejected with a configuration message.

Write `amplifier` as an NBT integer, for example `0`. The byte `0b` is rejected.

### Tool loot modifiers

These are Forge global loot modifiers. To change a chance, override the modifier at the path below. The End City modifier is available starting in 1.3.0.

| Modifier file | Loot table | Default chance |
| --- | --- | --- |
| `data/writ/loot_modifiers/stitched_doll_witch.json` | `minecraft:entities/witch` | 1% |
| `data/writ/loot_modifiers/stitched_doll_mansion.json` | `minecraft:chests/woodland_mansion` | 50% |
| `data/writ/loot_modifiers/enlightenment_crystal_end_city.json` | `minecraft:chests/end_city_treasure` | 20% |

For example, place this file at `data/writ/loot_modifiers/enlightenment_crystal_end_city.json` in your datapack to lower the chance to 10%. Use a chance of `0` to disable this source.

```json
{
  "type": "writ:end_city_enlightenment",
  "conditions": [
    { "condition": "forge:loot_table_id", "loot_table_id": "minecraft:chests/end_city_treasure" },
    { "condition": "minecraft:random_chance", "chance": 0.1 }
  ]
}
```

Forge combines the registration lists at `data/forge/loot_modifiers/global_loot_modifiers.json` in pack priority order. A list with `"replace": false` keeps the lower-priority entries and adds its own. With `"replace": true`, Forge clears the entries gathered so far before adding that list. To change a single drop, override its modifier file and keep the existing registrations.

### Tool recipes

Use the same file path in a higher-priority datapack to override a recipe. The Resonance Focus recipe is at `data/writ/recipes/resonance_device.json`. The lightning recipes are available starting in 1.3.0.

| Recipe ID | File |
| --- | --- |
| `writ:lightning_crystal` | `data/writ/recipes/lightning_crystal.json` |
| `writ:lightning_staff` | `data/writ/recipes/lightning_staff.json` |
| `writ:lightning_staff_direct` | `data/writ/recipes/lightning_staff_direct.json` |

The crystal and direct staff recipes use this ingredient entry for an enchanted book carrying Channeling. Books with Channeling plus other enchantments also match.

```json
{ "type": "writ:channeling_book" }
```

The [Gameplay Guide](gameplay.md#lightning-tools) lists the default ingredients.

## Server configuration

Some behavior is set in `config/writ-common.toml` rather than in data: the per-villager limits, the chaos writ obtain mode, the uses, experience and price multiplier of chaos trades, and Hero of the Village gift replacement. The file is read only at game or dedicated server process startup. Every option, its default and range, migration from 1.0.0 and backup recovery are described in [Server settings](gameplay.md#server-settings).

The same file controls `general_loot_chance` and `stitched_doll.max_follow_distance`. Gift percentages are defaults for professions without overrides.

The [gameplay guide](gameplay.md#per-world-cooldowns) also covers per-world cooldowns for the Resonance Focus and Enlightenment Crystal.

The obtain mode interacts with datapack data in two ways:

- It decides which presets drop naturally, through each preset's `loot_modes` and the chaos-writ rule in [Natural eligibility](#natural-eligibility).
- It decides whether the crafting recipe `writ:chaos_writ` exists. The recipe is an ordinary recipe file (`data/writ/recipes/chaos_writ.json`) that a datapack can override, but Writ removes it whenever the mode is not `CRAFT_9`.

See profession mappings above. Reload keeps the startup configuration.

## Complete example

This datapack adds one farmer trade with two choices and makes it drop from plains and savanna village houses.

```text
honey_writs/
├── pack.mcmeta
└── data/
    └── example/
        └── writs/
            ├── presets/
            │   └── honey_supply.json
            └── loot/
                └── sources/
                    └── village_houses.json
```

**`pack.mcmeta`**

```json
{
  "pack": {
    "pack_format": 15,
    "description": "Honey trade writs"
  }
}
```

**`data/example/writs/presets/honey_supply.json`** defines preset `example:honey_supply`:

```json
{
  "pool": "r",
  "weight": 1,
  "sources": ["example:village_houses"],
  "allowed_professions": ["minecraft:farmer"],
  "display_name": "Honey Supply",
  "default_variant_label": "Honey Bottles",
  "trade": {
    "cost_a": { "item": "minecraft:emerald", "count": 3 },
    "cost_b": { "item": "minecraft:glass_bottle", "count": 4 },
    "result": { "item": "minecraft:honey_bottle", "count": 4 },
    "max_uses": 8,
    "villager_xp": 2,
    "price_multiplier": 0.05
  },
  "variants": [
    {
      "id": "honeycomb",
      "label": "Honeycomb",
      "trade": {
        "cost_b": null,
        "result": { "item": "minecraft:honeycomb", "count": 8 }
      }
    }
  ]
}
```

**`data/example/writs/loot/sources/village_houses.json`** defines source `example:village_houses`:

```json
{
  "loot_tables": [
    "minecraft:chests/village/village_plains_house",
    "minecraft:chests/village/village_savanna_house"
  ],
  "contract_drop_chance": 0.25,
  "inherit_global_weights": false,
  "pool_weights": { "r": 1 }
}
```

How the pieces fit together:

- The preset is in tier R (`"r"` → `writ:r`). Only farmers can sign it.
- Its default choice sells 4 honey bottles for 3 emeralds and 4 glass bottles. The `honeycomb` variant drops the glass bottles (`"cost_b": null`) and sells 8 honeycomb. It keeps the preset's price and `max_uses`.
- `"sources": ["example:village_houses"]` keeps the preset out of the built-in structures, which also weight tier R.
- The source claims two village house loot tables that no built-in source uses, so there is no conflict. Each generated house chest makes two attempts at 25%.
- `inherit_global_weights: false` with only `r` listed means this source rolls tier R only. Because no built-in preset lists `example:village_houses`, it produces only this preset, plus any tier R preset from other packs that omits `sources`.

Install the folder (or a zip of it) in the world's `datapacks` folder and run `/reload`.

## Reloading, validation and troubleshooting

Start with `/writ stats`. For a missing preset, check `/writ stats errors` and `/writ stats skipped`. If you can give a writ but it never drops, inspect the preset (for example `/writ inspect example:bread`) and its loot table. Consult the server log for file paths.

### Reading the log

After every reload Writ writes a summary to the server log, similar to this:

```text
Contract reload: pools=6 (disabled=0), presets=… (natural=…, manual-only=…), sources=14/14 enabled, bosses=4/4 enabled, trade-chain=reachable
```

Problems are logged under these headings:

| Log heading | Meaning |
|---|---|
| `Writ layer errors` | Broken layers or missing base definitions. |
| `Writ conditions skipped` | Skipped layers and choices. |
| `Contract source key diagnostics` | Conflicting or reserved source keys. |
| `Invalid hero gift mappings` | Invalid profession mappings. |
| `Chaos candidate pool sizes` | Payment and result counts. |
| `Contract rolls by target` | Shared and independent roll counts. |
| `Discarded contract presets` | Invalid presets, with the reason for each. |
| `Contract preset diagnostics` | Presets that loaded but cannot drop naturally (unknown pool, empty `loot_modes`). |
| `Contract pool diagnostics` | Invalid pool files. |
| `Natural contract loot disabled: no valid pools` | No pool loaded, so nothing drops. |
| `Contract loot source diagnostics` | Disabled chest sources: unknown or conflicting loot tables, invalid chances or weights. |
| `Contract boss diagnostics` | Disabled boss sources. |
| `Positive weights reference disabled pools` | A source weights a disabled pool. |
| `Contract sources with no positive-weight candidates` | An enabled source that can never produce a writ. |
| `Preset sources reference no enabled source` | A preset lists a source key that does not exist or is disabled. |
| `Natural contract presets unreachable from every enabled source` | A naturally eligible preset that no source can produce. |
| `TRADE acquisition chain unreachable` | In `TRADE` mode, no source can drop a preset that sells chaos writs. |
| `Chaos config diagnostics` | Unknown chaos entries, an ignored foreign config, or a rejected config. |
| `Chaos candidate pool is empty; offers disabled` | Chaos writs cannot be used. |

### Testing a preset

Use `/writ give` for normal tests. The vanilla command below simulates a legacy item without a snapshot. Signing still checks current status.

```mcfunction
/give @s writ:trade_writ{preset_id:"example:honey_supply"}
```

A writ created this way has no stored preview. Its tooltip says "No preview available for this trade", and the name falls back as described in [Display names](#display-names). Confirming a choice in the selector stores or refreshes the preview. For a dynamic preset, also supply a valid `selected_variant` item ID (for example, `selected_variant:"minecraft:oak_log"` for `writ:log_supply` if oak logs are still eligible), or confirm a valid choice in the selector before signing. Loot functions can set these tags in the same way.

### Troubleshooting

| Symptom | Check |
|---|---|
| A new preset never drops | Is it listed in the log as discarded or unreachable? Is its pool weighted by a source that it is allowed at? Is `weight` > 0? Does `loot_modes` include the current mode? |
| A custom preset appears in vanilla structures | Check both fields: omitting `sources` allows every specific source weighting its pool, while `general_loot: true` independently allows general drops. Restrict the appropriate field. |
| Missing structure drops | Check base conflicts, chance and candidate weights. |
| A source is "unknown loot table" | Check the spelling and namespace. The table must exist as a data file. |
| Writs are refused as "misconfigured" | The preset failed validation. See `Discarded contract presets` and `Writ layer errors`. |
| Writs are refused as "doesn't know the trade" | No preset with that ID is loaded. Check the path and namespace, and that the pack is enabled. |
| The tooltip shows old values | Tooltips are stored when a writ is generated. The villager still receives the current definition. |
| Chaos writs are refused | Check `Chaos config diagnostics`. Malformed config or an empty allow list empties the lists. |
| A change to the obtain mode does nothing | Restart the game or dedicated server process; switching worlds does not reread it. |

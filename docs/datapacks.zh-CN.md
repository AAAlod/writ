[English](datapacks.md) | [简体中文](datapacks.zh-CN.md)

# 商契数据包参考

本参考面向数据包作者和整合包作者，涵盖交易数据格式、掉落抽取、数据校验和工具自定义。同一套机制在玩家眼中的表现，请参阅[玩法指南](gameplay.zh-CN.md)。

> **适用于 Writ 1.4.1。** 1.4.0 的数据包无需修改即可继续使用。仍在运行 1.3.1 的服务器请查阅[1.3.1 数据包参考](https://github.com/AAAlod/writ/blob/v1.3.1/docs/datapacks.zh-CN.md)。

## 目录

- [从手动测试到自然投放](#从手动测试到自然投放)
- [分层与生命周期](#分层与生命周期)
- [组合来源与赠礼](#组合来源与赠礼)
- [管理命令](#管理命令)
- [从 1.3.1 升级](#从-131-升级)
- [基础知识](#基础知识)
- [池](#池)
- [预设](#预设)
- [变体](#变体)
- [获取来源](#获取来源)
- [村庄英雄赠礼](#村庄英雄赠礼)
- [混沌配置](#混沌配置)
- [工具自定义](#工具自定义)
- [服务器配置](#服务器配置)
- [完整示例](#完整示例)
- [重载、校验与排错](#重载校验与排错)

## 从手动测试到自然投放

将 [writ-basics](../examples/writ-basics) 放到测试存档的 `datapacks`，执行 `/reload`。每个文件独立定义一项交易。 最简文件只需在 `trade` 内填写 `cost_a` 和 `result`。先用命令验证，再决定在哪里投放。

**仅手动发放**　`data/example/writs/presets/apple.json`。默认池 `writ:n`，预设权重 0，默认使用 8 次、村民经验 1、价格倍率 0.05。物品 ID 字符串表示 1 件、无 NBT。

```json
{
  "trade": {
    "cost_a": "minecraft:emerald",
    "result": "minecraft:apple"
  }
}
```

**正权重与完整交易**　`data/example/writs/presets/bread.json`。末地城有 R 池，预设限该来源，关闭随机契约。南瓜派继承使用次数和价格倍率，产出改为一个，村民经验为 3。省略 `sources` 会放开所有匹配的特定箱子和首领来源，通用掉落仍须 `general_loot: true`。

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

**暂停与恢复**　先用下方命令领取，再把 [writ-pause](../examples/writ-pause) 放在更高优先级。同一路径的 bread.json 只写状态。旧契约可签约、可重选，新增发放包括管理命令均停止。移除上层包并重载即可恢复。

```json
{
  "enabled": false
}
```

先只启用 `writ-basics`，按顺序测试。执行 `inspect hand` 前把刚领到的契约拿在主手。再启用 `writ-pause` 并执行 `/reload`，重复面包发放命令应被拒绝。

```mcfunction
/writ inspect example:apple
/writ give @s example:apple
/writ inspect example:bread pie
/writ give @s example:bread pie count 2
/writ inspect hand
/writ stats errors
```

**修复错误**　若上层误写 `{"enabled":false,"weight":0}`，它既不是纯状态也缺少完整交易。检查 `/writ stats errors` 和预设来源，删除多余的 weight 并重载。若要保留手动发放，复制完整定义并将权重设为 0。

## 分层与生命周期

- 预设、池、箱子、首领、赠礼及显式变体支持 Forge `"conditions":[{"type":"forge:mod_loaded","modid":"examplemod"}]`。全部满足才参与。条件不满足跳过该层或选项，条件格式错误阻止该 ID 回退。池因条件跳过时剔除对应权重，不能把池名拼错当作跳过。
- 从高到低找最近的完整定义，字段不跨定义拼接。预设纯状态层至少指定一个布尔值 `enabled`、`hard_disabled`、`random_writ`，另可带条件。完整定义不继承低层的 `enabled` 和 `random_writ`。两者默认均为 `true`，可由该定义或更高的纯状态层指定。硬禁用跨完整定义取最高显式值，默认 false。查找硬禁用时遇到无法解析的层也会冻结该 ID。
- `hard_disabled: true` 另阻止旧契约签约与重选，移除生效的禁用层或显式设为 `false` 可解除。已签入村民的报价不变。新签约若会发放已禁止分发的指定交易契约，拒绝签约并保留原件。`random_writ: false` 仅退出随机抽取，true 仍要满足候选规则。
- 有效选项含默认项最多 16,384 个，编码总量最多 8 MiB，单项必须放入一个 256 KiB 分片（含包头）。超限停止发放和重选，仍有效的旧选择可签。失效选择须修复后主动重选。参数不同时悬停比较各项，重载后重新打开界面。

### 同一预设在不同状态下能做什么

下表假定其他资格均满足，旧契约选择仍有效。所有行都保留已签入村民的交易。表中“—”表示不可用。

| 状态 | 自然掉落 | 随机抽取 | `/writ give` | 旧契约签约 | 重选 |
|---|---|---|---|---|---|
| 正常启用 | 可 | 可 | 可 | 可 | 可 |
| `weight: 0` | — | — | 可 | 可 | 可 |
| `random_writ: false` | 可 | — | 可 | 可 | 可 |
| `enabled: false` | — | — | — | 可 | 可 |
| `hard_disabled: true` | — | — | — | — | — |
| 选项超限 | — | — | — | 可 | — |
| 定义缺失或损坏 | — | — | — | — | — |

例如，底包提供完整交易，中层只写 `{"enabled":false}`，上层提供带条件的新完整交易。条件满足时采用新交易，省略的 `enabled` 恢复为 `true`。条件不满足时沿用底包交易和中层暂停状态。若上层条件格式错误，该 ID 停止加载。若中层改用 `hard_disabled: true`，即使上层完整交易生效，也须显式写 `hard_disabled: false` 才能解除。

## 组合来源与赠礼

- 箱子和首领 `mode` 默认 `base`。同目标多份基础声明冲突时停用该目标的共享抽取。`append` 依赖有效基础，不能写概率或继承全局权重。各贡献按自己的来源键匹配预设，池权重相加，基础显式 0 优先。独立来源按 ID 排序各抽一次，另计通用掉落。追加和独立默认不继承全局权重。跨类别避免同 ID，保留 `writ:general`。
- 下例各存为 `data/example/writs/loot/sources/extra.json` 和 `bonus.json`。首领改用 `loot/bosses/` 与 `entity`。

```json
{"mode":"append","loot_table":"minecraft:chests/end_city_treasure","pool_weights":{"r":5}}
```

```json
{"mode":"independent","loot_table":"minecraft:chests/end_city_treasure","contract_drop_chance":0.1,"pool_weights":{"r":1}}
```

- `data/minecraft/writs/hero_gifts/farmer.json` 对应职业 `minecraft:farmer`。整份覆盖需保留 `loot_table` 或非空 `loot_tables`，单独停用可只写 `{"enabled":false}`。缺省比例继承启动配置，不能绕过全局关闭。百分比之和不得超过 100，先判混沌、再判随机，剩余或抽中空池保留原礼物。

```json
{"loot_table":"minecraft:gameplay/hero_of_the_village/farmer_gift","chaos_percent":2.5,"random_percent":5}
```

- 池可写 `"color":"#789ABC"` 或原版 16 色名，非法值回退。旧契约保留显示快照，成功重选时更新。
- 在 `data/writ/tags/items/` 使用 `chaos_exclusions.json` 双向排除，或 `chaos_payment_exclusions.json`、`chaos_result_exclusions.json` 单向排除。与配置和硬限制取并集。例如 `{"replace":false,"values":["minecraft:apple"]}`。

## 管理命令

权限等级 2。查询只读，列表每页十项，列表查询末尾可加 `page 2`。无参 `/writ stats` 汇总不分页。发放数量每人 1–64，默认 1，溢出物品掉在脚边。

```text
/writ inspect <preset> [variant_id]
/writ inspect hand [player <player>] [offhand]
/writ inspect <chaos|pool|source|boss|gift|table|entity> <id>
/writ stats [presets|variants|pools|sources|gifts|chaos|errors|warnings|skipped]
/writ give <targets> <preset> [variant_id|variant <variant_id>] [count <n>]
/writ exemption clear <target>
```

- 预设、池、箱子来源和首领来源的裸 ID 默认使用 `writ:`。赠礼职业、混沌物品、战利品表和实体默认使用 `minecraft:`。
- 只有 `give` 用 `variant <id>` 明示名为 `count` 或 `variant` 的选项。若选项名为 `page`，用 `/writ inspect <preset> page` 查看，末尾再加 `page 2` 可看第二页。
- `exemption clear` 解除单个生物的契约豁免。

| 要查什么 | 命令 |
|---|---|
| 末地城有哪些共享和独立抽取 | `/writ inspect table minecraft:chests/end_city_treasure` |
| 凋灵死亡时的奖励 | `/writ inspect entity minecraft:wither` |
| 农民赠礼的实际比例 | `/writ inspect gift minecraft:farmer` |
| 苹果可否用于混沌支付或产出 | `/writ inspect chaos minecraft:apple` |

## 从 1.3.1 升级

1. 保留原有完整交易和来源文件。未写 `mode` 的来源沿用 `base`。新增预设省略 `weight` 时只能手动发放。
2. 执行 `/reload`，先查 `/writ stats errors` 修正拼写和字段位置，再查 `/writ stats warnings` 与 `/writ stats skipped`，区分警告和条件跳过。
3. 用 `/writ inspect hand` 对照 `/writ inspect example:bread pie` 等当前定义。重载后重新打开选择器。确认新选项会更新快照，已签交易保持原样。

## 基础知识

### 数据包可以定制什么

数据包可以自定义交易、掉落和工具。

- 添加、修改 **预设**（交易契约记载的交易），或让内置预设不再掉落；
- 添加、修改或禁用 **池**（预设所属的档位和其他分组）；
- 添加或修改 **箱子来源** 和 **首领来源**（契约从哪里掉落、使用哪些池）；
- 按职业调整**村庄英雄赠礼**；
- 限制 **混沌契约** 可以抽到哪些物品；
- 覆盖[工具掉落与配方](#工具自定义)。

以下内容是固定的，不能通过数据修改：

- 契约只能用于原版 `minecraft:villager`，村民的签约资格规则无法修改。
- 每位村民的上限、获取模式和混沌交易参数属于[服务器配置](#服务器配置)，不属于数据包数据。
- 共享箱子来源尝试两次，共享首领来源一次。每个独立来源另抽一次。
- 混沌交易总是支付一个物品、换得一个物品。混沌契约的硬性禁止列表无法解除。

### 目录结构

商契读取每个已启用数据包中 `data/<namespace>/writs/` 下的 JSON 文件：

```text
data/<namespace>/writs/
├── hero_gifts/       职业赠礼
├── presets/          交易预设，每个文件一个（可使用子文件夹）
├── loot/
│   ├── pools/        池（档位和用途分组）
│   ├── sources/      箱子来源
│   └── bosses/       首领来源
└── chaos/
    └── config.json   混沌配置（只读取 writ 命名空间中的这个文件）
```

`writs/` 下其他位置的文件会被忽略。

文件路径决定了各对象的 ID：

| 文件 | ID |
|---|---|
| `data/example/writs/presets/honey_supply.json` | 预设 `example:honey_supply` |
| `data/example/writs/presets/food/bread.json` | 预设 `example:food/bread` |
| `data/example/writs/loot/pools/mythic.json` | 池 `example:mythic` |
| `data/example/writs/loot/sources/plains_houses.json` | 来源键 `example:plains_houses` |
| `data/example/writs/loot/bosses/evoker.json` | 来源键 `example:evoker` |
| `data/minecraft/writs/hero_gifts/farmer.json` | 赠礼职业 `minecraft:farmer` |

在 JSON 中，凡是不带命名空间的池 ID 或来源键，都表示 `writ` 命名空间。例如 `"r"` 表示 `writ:r`，`"simple_dungeon"` 表示 `writ:simple_dungeon`。物品、实体、职业和战利品表 ID 不带命名空间时，照常表示 `minecraft`。

### pack.mcmeta

Minecraft 1.20.1 使用数据包格式 `15`：

```json
{
  "pack": {
    "pack_format": 15,
    "description": "My Writ content"
  }
}
```

### 数据包优先级与覆盖

商契遵循 Minecraft 的常规数据包规则：

- 同路径完整定义按优先级替换，预设状态及条件见上文。配方整体替换。
- 商契的内置预设位于 `writ` 命名空间，例如 `data/writ/writs/presets/glass.json`。要修改内置文件，把它复制到自己数据包中的相同路径再编辑。存档 `datapacks` 文件夹中的数据包通常比模组数据优先级更高；可以用 `/datapack list` 和 `/datapack enable` 查看和调整顺序。
- 赠礼映射使用职业所属的命名空间。覆盖原版职业时请放在 `data/minecraft/writs/hero_gifts/` 下。
- 添加新内容时，请使用自己的命名空间。

数据包不能直接删除内置文件，但可以关闭其自然掉落：

| 目标 | 覆盖方式 |
|---|---|
| 让某个内置预设不再掉落 | 把它的 `weight` 设为 `0`。 |
| 关闭某个内置箱子来源或首领来源 | 把它的 `contract_drop_chance` 设为 `0`。 |
| 让整个档位退出自然掉落与随机抽取 | 在池文件中加入 `"disabled": true`。 |
| 暂停新发放，保留有效旧契约的使用能力 | 在高层写 `{"enabled":false}`。 |
| 同时阻止签约和重选 | 写 `{"hard_disabled":true}`，已签交易保留。 |

以上方式均保留已签交易。只有 `hard_disabled: true` 会阻止原本有效的旧契约签约。基础来源概率为零时，整个共享抽取停止，包括追加贡献。独立来源仍按各自概率抽取。预设权重为零或池被禁用时，相关预设也会退出随机抽取。

### 重载行为

商契在加载存档时以及每次执行 `/reload` 时重建全部数据。重载会产生以下效果：

- 池、预设、来源、职业赠礼映射和混沌配置一起更新。
- 服务器成功重载数据包后，已打开的交易选择器会自动关闭，并提示玩家重新打开。已经抽出的交易契约仍会保留。旧版客户端需要先手动关闭旧界面。
- **已有的交易契约会立即使用新定义。** 村民得到的交易始终按当前预设解析。
- 重载**不会**刷新已有契约的交易预览；提示框仍使用保存的快照，确认选项时可以刷新。
- 重载不会改写已经追加到村民身上的交易。
- 已经生成过战利品的箱子不受影响。
- 获取模式在 `/reload` 或切换存档时 **不会** 重新读取；修改后须重启游戏或专用服务器进程。

## 池

池把预设分组，用于自然掉落。商契定义了五个档位和一个用途池：

| 池 | `weight` | `kind` | 说明 |
|---|---|---|---|
| `writ:n` | 45 | `rarity` | N 档 |
| `writ:r` | 35 | `rarity` | R 档 |
| `writ:sr` | 14 | `rarity` | SR 档 |
| `writ:ssr` | 5 | `rarity` | SSR 档 |
| `writ:ur` | 1 | `rarity` | UR 档 |
| `writ:unlock` | 0 | `purpose` | 存放混沌契约解锁预设 |

所有内置箱子和首领来源都自行设置池权重，不继承全局权重（见[来源中的池权重](#来源中的池权重)）。主世界通用掉落和随机契约使用全局权重，不使用来源专属权重抽取。

### 随机契约候选

省略 `sources` 时，关闭全部箱子和通用掉落仍可能抽到该预设。要单独排除随机抽取，请设置 `random_writ: false`。

随机契约不需要额外字段，直接从现有预设中抽取。一个预设要成为某位村民的候选，须同时满足：

- 允许分发，`random_writ` 为 `true`（默认），且有[自然掉落资格](#自然掉落资格)。
- 所在池是已启用、全局 `weight` 为正的 `rarity` 池；
- `allowed_professions` 为空，或包含该村民的职业；
- 默认产出和所有已启用变体的产出都不是交易契约、随机契约或混沌契约；
- 已启用通用掉落且通用掉落概率为正，或省略了 `sources`，或所列来源中至少有一个**箱子来源**能掉落它（`contract_drop_chance` 为正，且它所在池在该来源的有效权重为正）；仅列出首领来源且没有其他可达来源的预设不参与抽取；
- 动态预设至少有一个合法选项。

抽取时先按全局池权重（内置 N 45 / R 35 / SR 14 / SSR 5 / UR 1）选池，只有存在候选的池参与；再在池内按预设的 `weight` 选预设。来源的掉率和 `pool_weights` 只用来判断能否掉落，不影响抽中的概率。省略 `sources` 本身即满足来源条件，即使没有可达的箱子来源也成立。因此，仅关闭所有箱子来源不一定能关闭随机契约。仅有一个合法选项时直接签入。多个选项时，生存模式下先消耗随机契约并生成交易契约，再打开选择器。确认后尝试签入原村民；取消或签约失败时保留生成的交易契约。选项数量不增加预设被抽中的概率。

### 池字段

文件：`data/<namespace>/writs/loot/pools/<name>.json`

| 字段 | 类型 | 必需 | 默认值 | 说明 |
|---|---|---|---|---|
| `weight` | 整数 ≥ 0 | 是 | — | 全局权重，供随机契约及继承全局权重的来源使用。必须写成普通整数：`5` 有效，`5.0` 无效。 |
| `kind` | `"rarity"` 或 `"purpose"` | 是 | — | 决定提示框的显示方式。`rarity` 显示为档位行；`purpose` 显示为“用途：*label*”。 |
| `label` | 非空字符串 | 是 | — | 显示文本；客户端缺少 `translation_key` 时也用它作为后备。 |
| `translation_key` | 字符串 | 否 | 无 | 显示文本的语言键。 |
| `disabled` | 布尔值 | 否 | `false` | 为 `true` 时，此池中的预设不会自然掉落。 |
| `color` | 字符串 | 否 | 默认池色 | `#RRGGBB` 或原版 16 色名。非法值警告并回退，使用 `/writ inspect pool <id>` 查询。旧契约保留快照颜色，成功重选时更新。 |
| `conditions` | 数组 | 否 | 无 | Forge 条件全部满足才采用该层，否则继续查找下层。 |

```json
{
  "weight": 2,
  "kind": "rarity",
  "label": "Mythic",
  "translation_key": "example.pool.mythic"
}
```

### 校验与禁用的池

- 无效的池文件会被丢弃并报告。
- 指定了不存在的池的预设仍会加载，但不参与自然掉落，并记录警告。
- 来源的 `pool_weights` 中引用了不存在的池时，该来源会被禁用。禁用的池仍算已知的池，因此给它设置权重的来源仍保持启用；只是这个池永远不会被抽中，并且当有正权重指向它时会记录警告。
- 因条件不满足而跳过的池不算引用错误，只剔除相应权重。若显式列出的池全部被跳过，不会回退到全局权重。
- 如果一个有效的池都没有，自然掉落会完全关闭。

## 预设

纯状态层只接受状态字段和条件。完整定义的字段校验见下文。

一个预设定义一项可由交易契约记载的交易。

文件：`data/<namespace>/writs/presets/<path>.json`，ID 为 `<namespace>:<path>`

### 预设字段

| 字段 | 类型 | 必需 | 默认值 | 说明 |
|---|---|---|---|---|
| `pool` | 池 ID | 否 | `writ:n` | 预设所属的池（档位）。不带命名空间时表示 `writ` 命名空间。 |
| `rarity` | 池 ID | 否 | 同 `pool` | 旧别名。与 `pool` 同时提供时必须指向同一池。 |
| `enabled` | 布尔值 | 否 | `true` | `false` 停止新发放，已有合法契约仍可签约和重选。 |
| `hard_disabled` | 布尔值 | 否 | 继承，未设置时为 `false` | `true` 还禁止旧契约签约和重选。显式 `false` 解除下层硬禁用。已签交易不变。 |
| `random_writ` | 布尔值 | 否 | `true` | `false` 排除随机抽取。`true` 仍须满足候选条件。 |
| `conditions` | 数组 | 否 | 无 | Forge 条件全部满足才采用该层，否则继续查找下层。 |
| `weight` | 整数 ≥ 0 | 否 | `0` | 在池内的权重。`0` 表示永远不会自然掉落。 |
| `trade` | 对象 | 仅完整定义必填 | — | 交易内容，见[交易对象](#交易对象)。 |
| `allowed_professions` | 职业 ID 数组 | 否 | 不限职业 | 可以签订此契约的职业。每个 ID 都必须是已注册的村民职业。空数组同样表示不限职业。 |
| `sources` | 来源键数组 | 否 | 任意来源 | 允许掉落此预设的特定箱子和首领来源；主世界通用掉落独立由 `general_loot` 控制。见[来源限制](#来源限制)。如果提供，数组必须非空、只含字符串且没有重复项。 |
| `loot_modes` | `"TRADE"` / `"CRAFT_9"` 组成的数组 | 否 | 两者 | 在哪些获取模式下自然掉落。空数组表示永远不会自然掉落，并记录警告。 |
| `display_name` | 非空字符串 | 否 | 无 | 交易的纯文本名称。 |
| `display_translation_key` | 字符串 | 否 | 无 | 交易名称的语言键。 |
| `default_variant_label` | 非空字符串 | 否 | 无 | 默认选项的纯文本名称，仅在预设有变体时显示。 |
| `default_variant_translation_key` | 非空字符串 | 否 | 无 | 默认选项的语言键。 |
| `variants` | 数组 | 否 | 无 | 有序的备选交易，见[变体](#变体)。 |
| `dynamic_result` | 对象 | 否 | 无 | 从物品 Tag 生成产出选项，见[动态产出选项](#动态产出选项)。不能与非空的 `variants` 混用。 |
| `general_loot` | 布尔值 | 否 | `false` | 是否独立于 `sources` 加入主世界通用掉落候选池，仍须满足自然掉落资格及档位池全局权重为正的条件。 |

### 动态产出选项

`dynamic_result.tag` 是必填的物品 Tag ID（不带 `#`）；`exclude_tag` 可选，用于在公共 `#writ:contract_exclusions` 之外再指定一个排除 Tag。显式指定的 Tag 都必须存在：指定的 `tag` 或 `exclude_tag` 不存在时预设无效。若筛选后候选为空，预设仍会加载，但自然掉落、随机抽取、`/writ give`、签约和重选全部停止。恢复有效候选并重载即可。已签交易保留。

例如，在预设中添加以下字段，即可从原木标签取候选，并应用原木专用排除标签：

```json
{
  "dynamic_result": {
    "tag": "minecraft:logs",
    "exclude_tag": "writ:log_contract_exclusions"
  }
}
```

候选去重后按物品 ID 排序，第一项为默认选项。每项继承模板结果的数量与 NBT、支付物及 `max_uses`、`villager_xp`、`price_multiplier`；最大堆叠数不足模板产出 `count` 的物品会被过滤，作者需确认继承的 NBT 对各候选物品均有意义。动态选项不能与非空的显式 `variants` 混用。

内置的排除标签（`#writ:contract_exclusions`、`#writ:log_contract_exclusions` 和 `#writ:sapling_contract_exclusions`）都是标准数据包物品 Tag，默认空，可通过合并、嵌套或 `replace` 修改——例如把珍贵原木从 `writ:log_supply` 排除，再单独做成不同定价的预设。如果未签约契约已选中的物品被移除或排除，对空打开选择器确认其余可用选项即可；若候选全部消失，需先在数据包中恢复可用物品。重载这些标签不会改写已签入村民的交易。

相比之下，`writ:sapling_for_logs` 使用显式 `variants` 配对树苗与原木，不会从 Tag 自动猜测，也不受动态排除标签影响；数据包可以直接覆盖或扩展它的 `variants`。

`CRAFT_9` 模式下，默认交易或任一启用选项产出 `writ:chaos_writ` 的预设会整体退出自然掉落并记录日志；预设仍会加载，手动获取及已有契约仍可使用，已签入交易不变。

完整的非木材示例见 [`examples/ingot-writ`](../examples/ingot-writ/)，将该文件夹放入存档的 `datapacks` 后重载即可。示例价格仅作演示，未做数值平衡。示例组合了原版物品与可选的 Forge 锭 Tag，各模组需自行将物品加入该 Tag。需要专用排除列表时，可创建物品 Tag 并在 `exclude_tag` 中填写其 ID。

### 交易对象

| 字段 | 类型 | 必需 | 说明 |
|---|---|---|---|
| `cost_a` | 物品堆叠 | 是 | 第一支付物。 |
| `cost_b` | 物品堆叠或 `null` | 否 | 第二支付物。省略或设为 `null` 表示没有。 |
| `result` | 物品堆叠 | 是 | 村民出售的物品。 |
| `max_uses` | 整数 > 0 | 否，默认 8 | 售罄前的可用次数，村民补货后恢复。 |
| `villager_xp` | 整数 ≥ 0 | 否，默认 1 | 每次交易村民获得的经验。 |
| `price_multiplier` | 数字 ≥ 0 | 否，默认 0.05 | 原版价格乘数，决定需求和声望对价格的影响程度。原版通常使用 `0.05`，工具和盔甲使用 `0.2`。必须是有限数。 |

### 物品堆叠

`"minecraft:emerald"` 表示一颗无 NBT 的绿宝石。指定数量或 NBT 时使用对象。

| 字段 | 类型 | 必需 | 说明 |
|---|---|---|---|
| `item` | 物品 ID | 是 | 已注册的物品，不能是空气。 |
| `count` | 整数 | 否，默认 1 | 从 1 到该物品的最大堆叠数。例如镐只能是 1，末影珍珠最多 16。 |
| `nbt` | SNBT 字符串或 JSON 对象 | 否 | 物品 NBT。 |

`nbt` 的规则：

- 必须是复合标签。
- 推荐使用 SNBT 字符串，因为它能保留 `1b`、`5s` 这类精确的 NBT 类型。使用 JSON 对象形式时，数字不带显式类型。
- 不能包含 `preset_id`、`contract_version` 或 `display_snapshot` 键。
- 序列化后的大小不能超过 65,536 字节。

```json
{
  "item": "minecraft:diamond_pickaxe",
  "count": 1,
  "nbt": "{Enchantments:[{id:\"minecraft:efficiency\",lvl:5s},{id:\"minecraft:silk_touch\",lvl:1s}]}"
}
```

交易中任一物品带有 NBT 时，契约会为提示框保存完整物品。玩家可以按住 Shift 查看产出物品的附魔、药水效果或容器内容物。

### 容器支付

要出售装满物品的容器，可以像内置物资箱那样，把空潜影盒设为 `cost_b`，把装满物品的潜影盒设为 `result`。原版交易匹配可以接受带有额外 NBT 的支付物，因此玩家可能用仍装有物品的潜影盒支付。在普通村民交易界面中，商契会退还已完全消耗的支付物堆叠中以 `BlockEntityTag.Items` 保存的内容物。如果任一支付物明确规定了此内容物列表，则整项交易不执行退还。其他存储格式以及只消耗部分的支付物堆叠不在保护范围内。

### 显示名称

契约名称是“交易契约：”加上交易名称。交易名称按以下顺序确定：

1. `display_translation_key`。客户端没有该键时，依次使用 `display_name`、预设 ID。
2. `display_name`。
3. 语言键 `<namespace>.preset.<path>`。客户端没有该键时，使用原始预设 ID。

数据包无法附带语言文件。请始终提供 `display_name` 作为可读的后备名称；需要翻译时，另行提供资源包。契约生成或确认选项时，预览快照会记录名称相关信息及交易内容。单独重载数据包不会更新旧快照；翻译文本仍取决于客户端语言资源。

### 自然掉落资格

预设只有同时满足以下条件，才能自然掉落：

- `enabled` 为真，`hard_disabled` 为假，且选择器未超限；
- 它的池存在且未被禁用；
- 它的 `weight` 大于 0；
- 它的 `loot_modes` 包含服务器当前的获取模式；
- 在 `CRAFT_9` 模式下，基础交易或任一启用选项产出 `writ:chaos_writ` 的预设无法自然掉落；
- 动态预设至少有一个有效选项。

零权重预设仍可手动发放。硬禁用、选项失效和超限的处理见上文。

### 无效预设

只要预设的已定义字段无效，或任一变体含有无效或未知字段，整个预设都会被丢弃并记录错误。记载了被丢弃预设 ID 的契约会被拒绝，提示“此契约记载的交易在服务器上配置有误”。记载了根本不存在的 ID 的契约会被拒绝，提示“服务器上没有此契约记载的交易”。

替换文件前先查 `/writ inspect hand`。只有状态层而无基础定义时提示缺失（`preset_missing`）。所有定义都因条件跳过时检查模组依赖（`preset_conditions`）。彻底禁用时检查生效的 `hard_disabled`（`preset_disabled`）。动态候选为空时恢复合规物品（`variant.no_choices`）。若提示 `result_blocked`，检查交易**产出**的契约当前能否发放。

已识别的误拼和错位字段会使整份预设失效。例如，将 `weigth` 改为 `weight`，将 `trade.weight` 移到顶层。预设要暂停发放应写 `enabled: false`。其他未识别的扩展元数据（如预设顶层的 `extension_metadata`）会警告并忽略。变体及其 `trade` 对象中的未知字段会报错。

## 变体

变体把一个预设变成一组有序的选项，玩家可在交易选择器里浏览并确认选项。预设本身的交易始终是第一个选项，已启用的变体按数组顺序排在后面。

### 变体字段

| 字段 | 类型 | 必需 | 默认值 | 说明 |
|---|---|---|---|---|
| `id` | 字符串 | 是 | — | 只能使用小写字母、数字和 `_`，最多 128 个字符。不能是 `default`，并且在预设内（包括禁用及因条件跳过的变体）必须唯一。 |
| `label` | 非空字符串 | 否 | 无 | 选项的纯文本名称。 |
| `translation_key` | 非空字符串 | 否 | 无 | 选项的语言键。客户端没有该键时，依次使用 `label`、`id`。 |
| `enabled` | 布尔值 | 否 | `true` | 为 `false` 时隐藏此变体，但仍会校验。 |
| `max_uses` | 整数 > 0 | 否 | 预设的值 | 覆盖 `max_uses`。 |
| `conditions` | 数组 | 否 | 无 | Forge 条件。 |
| `villager_xp`, `price_multiplier` | 同基础交易 | 否 | 继承 | 与 id 同级。 |
| `trade` | 对象 | 否 | 预设的值 | 只能包含 `cost_a`、`cost_b` 和 `result`。 |

其他规则：

- 最多 65,536 个原始变体，禁用及条件跳过项仍计数并检查 ID 唯一性。
- 含默认项最多 16,384 个选项，编码总量最多 8 MiB。单项必须放入一个含包头的 256 KiB 分片。超限停止自然掉落、随机抽取、`/writ give` 和重选。已有的有效选择仍可签约。
- 变体及其 `trade` 对象中出现上表以外的字段都会报错。
- 替换整个物品槽，省略数量时为 1，不继承旧 NBT。
- 基础产出为 `writ:chaos_writ` 时不能有生效的变体。禁用变体仍校验物品，条件不满足则跳过物品校验。条件格式错误会使整份预设失效。
- 选项既没有语言键也没有标签时，以其产出物品命名。

### 继承

| 属性 | 变体的行为 |
|---|---|
| `cost_a`、`result` | 未在 `trade` 中给出时继承。 |
| `cost_b` | 未在 `trade` 中给出时继承。`"cost_b": null` 会移除第二支付物。 |
| `max_uses` | 未给出时继承。 |
| `villager_xp`、`price_multiplier` | 变体顶层分别覆盖，省略则继承。 |
| `pool`、`weight`、`sources`、`allowed_professions`、`loot_modes`、`general_loot`、`enabled`、`hard_disabled`、`random_writ`、显示名称 | 始终使用预设的值。变体不会改变掉落位置，也不会改变谁能签约。 |

### 示例

```json
{
  "pool": "r",
  "weight": 2,
  "sources": ["desert_pyramid", "simple_dungeon"],
  "allowed_professions": ["minecraft:mason"],
  "display_name": "玻璃供货",
  "default_variant_label": "直接购买",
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
      "label": "自备沙子烧制",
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

### 之后修改变体

契约通过变体的 `id` 记住所选选项：

- **调整变体顺序** 是安全的。
- 已选变体被删除、禁用、重命名或因条件跳过时，原选择失效。对空使用契约重新选择。若同时超限，须先解决容量问题（`variant.too_large`）。
- 如果预设的显式变体全部被移除，带有失效选项的旧契约仍可打开选择器。确认基础交易会清除旧选项。
- 自然生成默认选中首项，管理命令可以指定变体。

## 获取来源

### 契约如何抽取

每次箱子尝试和每次首领尝试都按相同的步骤进行：

1. **概率。** 尝试以 `contract_drop_chance` 的概率成功；失败时本次尝试不额外生成交易契约。
2. **候选。** 收集[有自然掉落资格](#自然掉落资格)且允许在此来源掉落的预设（见[来源限制](#来源限制)）。
3. **池。** 按[各池在此来源的有效权重](#来源中的池权重)抽取一个池。只有有效权重为正 **并且** 至少有一个候选的池才参与，因此没有候选的池不会稀释抽取。
4. **预设。** 在该池的候选中按预设 `weight` 抽取一个预设。
5. 生成契约，默认选中默认选项。如果第 3 步没有符合条件的池，本次尝试不追加契约；原有战利品不受影响。

### 来源模式对照

| 模式 | 概率 | 默认继承全局权重 | 每个箱子 / 每次死亡 | 同目标多份声明 |
|---|---|---|---|---|
| `base`（默认） | 必填 | 是 | 2 次 / 1 次 | 冲突，停用共享抽取 |
| `append` | 不能填写 | 否，禁止开启 | 与有效基础来源共享 | 可叠加 |
| `independent` | 必填 | 否，可显式开启 | 每个独立来源各 1 次 | 各自结算 |

例如，末地城有一个基础来源、两个追加来源和一个独立来源。每个箱子进行两次共享尝试和一次独立尝试。若基础来源冲突，只剩独立尝试。主世界通用掉落另计。

### 来源中的池权重

先分别计算每份声明的权重。

- 如果该池列在来源的 `pool_weights` 中，使用列出的值。
- 未列出且 `inherit_global_weights` 为 `true` 时，使用全局 `weight`。只有 `base` 默认开启。
- 否则有效权重为 0。

共享抽取按池累加基础和追加权重。基础显式写 `0` 的池不能被追加重新开启。预设须匹配至少一份为该池贡献正权重的声明的来源键。若显式列表中的池全部因条件跳过，不会回退到全局抽取。

希望某个来源只抽取它列出的池时，把 `inherit_global_weights` 设为 `false`。所有内置来源都是这样设置的。

### 来源限制

预设的 `sources` 限制特定箱子和首领来源，不限制通过 `general_loot` 启用的主世界通用掉落。来源键是来源文件的 ID 去掉 `loot/sources/` 或 `loot/bosses/` 文件夹后的部分：

| 来源文件 | 键 |
|---|---|
| `data/writ/writs/loot/sources/nether_bridge.json` | `writ:nether_bridge` |
| `data/writ/writs/loot/bosses/warden.json` | `writ:warden` |
| `data/example/writs/loot/sources/plains_houses.json` | `example:plains_houses` |

- 省略 `sources` 时，**所有** 给该预设所在池正权重的来源都可能掉落它，内置来源也包括在内。若不希望自定义预设进入内置结构的专属掉落，请设置 `sources`；若也不希望它进入通用掉落，则保持 `general_loot` 关闭。
- 引用了不存在或未启用来源的键只会产生警告，只是该预设永远不会在那里掉落。
- 箱子来源和首领来源共用同一套键。同一命名空间中，不要让箱子来源文件和首领来源文件同名。

内置来源键：`writ:abandoned_mineshaft`、`writ:ancient_city`、`writ:bastion`、`writ:bastion_treasure`、`writ:buried_treasure`、`writ:desert_pyramid`、`writ:end_city`、`writ:nether_bridge`、`writ:pillager_outpost`、`writ:shipwreck`、`writ:simple_dungeon`、`writ:stronghold`、`writ:underwater_ruin`、`writ:woodland_mansion`，以及首领 `writ:elder_guardian`、`writ:ender_dragon`、`writ:warden`、`writ:wither`。

### 箱子来源

文件：`data/<namespace>/writs/loot/sources/<name>.json`

| 字段 | 类型 | 必需 | 默认值 | 说明 |
|---|---|---|---|---|
| `mode` | 字符串 | 否 | `base` | `base` 提供共享抽取，`append` 向有效基础追加权重，`independent` 单独尝试一次。追加不能写概率或启用全局继承。 |
| `conditions` | 数组 | 否 | 无 | Forge 条件全部满足才采用该层，否则继续查找下层。 |
| `loot_table` | 战利品表 ID | 二选一 | — | 单个战利品表。 |
| `loot_tables` | 战利品表 ID 数组 | 二选一 | — | 共用本文件设置的多个战利品表。数组必须非空且没有重复项。 |
| `contract_drop_chance` | 0 到 1 之间的数字 | 除 append 外必填 | — | 每次尝试的概率。 |
| `pool_weights` | 对象：池 ID → 整数 ≥ 0 | 否 | `{}` | 此来源中各池的权重。键可以省略 `writ` 命名空间，未知池会使来源失效，因条件跳过的池只剔除权重。 |
| `inherit_global_weights` | 布尔值 | 否 | 仅 base 为 true | 未列出的池是否使用其全局权重。 |

`loot_table` 和 `loot_tables` 必须有且只有一个。

若要额外抽取一次，把下例保存为 `data/example/writs/loot/sources/library_bonus.json`。省略 `mode` 会造成基础来源冲突，使两张表的共享抽取失效。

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

若要**替换**内置基础来源，将 `data/writ/writs/loot/sources/stronghold.json` 复制到数据包相同路径。例如只调整概率至 10% 时，将 `contract_drop_chance` 改为 `0.1`，保留包括 `minecraft:chests/stronghold_crossing` 在内的三张表。

#### 两次尝试

以下只计算共享来源的两次尝试，独立和通用抽取另计。候选充足且每次概率为 `p` 时

- 至少得到一张契约的概率为 `1 − (1 − p)²`，例如 0.39 → 约 63%；
- 期望得到的契约数为 `2p`。

只有实际被生成的那个战利品表才算数。其他战利品表通过 `minecraft:loot_table` 条目引用的表不会单独触发尝试。

#### 校验

来源文件中的每个战利品表单独校验：

- 战利品表必须以 JSON 文件的形式存在于已加载的数据中（`data/<ns>/loot_tables/<path>.json`）。未知的表会被禁用并报告。
- 每张表只允许一个 base，追加和独立来源可共存。
- 概率或权重无效时，该声明不能参与抽取。成功读取目标的 `base` 仍参与基础冲突判定。无效的 `append` 或 `independent` 不会关闭其他有效抽取。
- 目标和模式已读出但后续解析失败时，可用 `/writ inspect table <id>` 或 `/writ inspect entity <id>` 反查错误。目标无法识别时用 `/writ stats errors`。

#### 自定义和其他模组的战利品表

任何以数据文件形式存在的战利品表都可以列出，包括你自己数据包中的表和其他模组的表，例如 `somemod:chests/tower`。商契在战利品表原有掉落之外追加契约，不会修改战利品表本身。来源是为箱子战利品表设计的。不以数据文件形式存在的战利品表无法被识别，会被禁用。会替换容器战利品生成方式的模组尚未验证。

### 首领来源

文件：`data/<namespace>/writs/loot/bosses/<name>.json`

| 字段 | 类型 | 必需 | 默认值 | 说明 |
|---|---|---|---|---|
| `mode` | 字符串 | 否 | `base` | `base` 提供共享抽取，`append` 向有效基础追加权重，`independent` 单独尝试一次。追加不能写概率或启用全局继承。 |
| `conditions` | 数组 | 否 | 无 | Forge 条件全部满足才采用该层，否则继续查找下层。 |
| `entity` | 实体类型 ID | 是 | — | 已注册的实体类型，每个文件只能有一个实体。不支持 `entities` 字段，写了会报错。 |
| `contract_drop_chance` | 0 到 1 之间的数字 | 除 append 外必填 | — | 每次死亡的概率。 |
| `pool_weights` | 对象：池 ID → 整数 ≥ 0 | 否 | `{}` | 同箱子来源。 |
| `inherit_global_weights` | 布尔值 | 否 | 仅 base 为 true | 同箱子来源。 |

```json
{
  "entity": "minecraft:evoker",
  "contract_drop_chance": 0.1,
  "inherit_global_weights": false,
  "pool_weights": { "sr": 1 }
}
```

行为：

- 虽然文件夹名为 bosses，但可以使用任何生物实体类型。
- 每次死亡只结算一次，共享来源与每个独立来源各尝试一次。
- 契约交给获得击杀归属的玩家：放入其物品栏；物品栏已满时掉落在其脚下。如果获得击杀归属的不是真实在线的玩家（例如模组的假玩家），或者 `doMobLoot` 游戏规则为 `false`，则不给出契约。
- 未注册实体无效，同一实体的多个 base 会冲突。

### 主世界通用掉落

预设设置 `"general_loot": true` 后会加入主世界容器的通用掉落池（默认 `false`，以免自动扩大旧数据包的掉落范围）。通用掉落不检查 `sources`。例如，`sources` 为 `["writ:end_city"]` 且 `general_loot` 为 `true` 的预设既可能出现在末地城专属掉落中，也可能出现在主世界通用掉落中。若希望自然掉落仅来自通用池，可设置 `"sources": ["writ:general"]`（该虚拟来源键用于预设的 `sources` 筛选，不对应具体的来源文件）。

每个可识别的主世界箱子、木桶和箱子矿车会进行两次通用尝试，单次概率由 `config/writ-common.toml` 中的 `general_loot_chance` 控制（默认 `0.25`）。设为 `0` 时关闭通用掉落。此时若预设的 `sources` 仅包含 `writ:general` 且没有其他符合条件的来源，它也会退出随机契约候选。通用池只使用 `rarity` 类型的池，按全局池权重和预设权重抽取。

通用掉落依据维度与战利品上下文近似识别箱子、木桶和箱子矿车：部分模组容器可能无法识别，而在容器位置触发的非容器战利品生成也可能被误判。

## 村庄英雄赠礼

在 `data/<职业命名空间>/writs/hero_gifts/<职业路径>.json` 声明已注册职业（不含无职业和傻子）。只有送礼村民的职业和实际战利品表同时匹配，且原礼物非空时才尝试替换。多个职业可以使用同一张表。高优先级文件整份替换，单独停用可写 `{"enabled":false}`。

| 字段 | 规则 |
|---|---|
| `enabled` | 布尔值，默认 `true`。关闭时保留原礼物。 |
| `loot_table` / `loot_tables` | 启用时二选一。填写已有战利品表 ID，或非空且无重复的 ID 数组。 |
| `random_percent` | 0–100，可用小数。缺省继承全局随机比例，出厂值 8。 |
| `chaos_percent` | 0–100，可用小数。缺省继承全局混沌比例，出厂值 2。 |
| `conditions` | 可选 Forge 条件数组，未满足时查找下层映射。 |

未知字段会使映射失效。即使 `enabled: false`，显式提供的战利品表也必须存在。

`writ-common.toml` 的 `hero_gifts` 在启动时读取。全局关闭或全局比例无效时，职业映射不能开启替换。继承后总和超过 100 时，该职业保留原礼物。一次抽取先分配混沌区间，再分配随机区间，剩余区间或命中不可用类型时保留原礼物。随机契约不绑定赠礼职业，任何有效职业有候选即可。修改映射后执行 `/reload` 和 `/writ inspect gift minecraft:farmer` 检查农民示例。

## 混沌配置

文件：`data/writ/writs/chaos/config.json`

只读取 `writ` 命名空间中的这个路径。其他命名空间中的 `chaos/config.json` 会被忽略，并记录警告。要修改配置，请在数据包中覆盖这个文件。内置文件会从两个候选池中排除共鸣法器：

```json
{
  "exclude": ["writ:resonance_device"]
}
```

### 字段

| 字段 | 类型 | 默认值 | 说明 |
|---|---|---|---|
| `exclude` | 条目数组 | `[]` | 永远不会被抽到，无论作为支付物还是产出。 |
| `payment_allow` | 条目数组 | 全部物品 | 提供时，支付物只从这些条目中抽取。 |
| `result_allow` | 条目数组 | 全部物品 | 提供时，产出只从这些条目中抽取。 |

每个条目都是一个字符串：物品 ID（如 `"minecraft:bedrock"`），或以 `#` 开头的物品标签（如 `"#minecraft:logs"`）。标签按本次重载加载的物品标签展开。

### 列表的构建方式

支付物列表和产出列表分别按以下四步构建：

1. 有允许列表时从允许列表开始；否则从所有已注册物品开始，包括其他模组的物品。
2. 移除固定的 **硬性禁止** 物品。这些物品总是被移除，无法重新允许：`minecraft:air`、`minecraft:command_block`、`minecraft:chain_command_block`、`minecraft:repeating_command_block`、`minecraft:command_block_minecart`、`minecraft:structure_block`、`minecraft:structure_void`、`minecraft:jigsaw`、`writ:trade_writ`、`writ:random_writ` 和 `writ:chaos_writ`。
3. 移除 `exclude` 中的所有条目。
4. 从两侧移除 `#writ:chaos_exclusions`，从支付侧移除 `#writ:chaos_payment_exclusions`，从产出侧移除 `#writ:chaos_result_exclusions`。`allow` 无法覆盖这些排除。

之后，每项混沌交易独立、均匀地抽取一个支付物和一个产出。

### 校验

- 未知的物品或标签只会产生警告，该条目被跳过。
- 文件格式错误时（例如某个字段不是数组，或某个条目不是字符串），整个配置被拒绝，**两个列表都变为空**。
- 任一列表为空时，混沌契约会被拒绝，提示“当前没有可用的混沌交易”。因此 `"payment_allow": []` 这样的空允许列表可以用来关闭混沌交易。

### 示例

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

在这个示例中，支付物总是原木、羊毛或绿宝石；产出可以是除被排除物品和硬性禁止物品之外的任何物品。

覆盖文件会替换原排除列表。保留 `writ:resonance_device` 才能沿用默认的法器排除规则。只想追加限制时，可使用前述双向或单向排除标签。

## 工具自定义

### 共鸣法器效果

在物品堆叠的 NBT 中设置 `effects`。以下命令给予一件能施加 60 秒抗性提升 I 的法器。也可以把这份 NBT 写入战利品表生成的物品堆叠。

```mcfunction
/give @s writ:resonance_device{effects:[{id:"minecraft:resistance",duration_ticks:1200,amplifier:0}]} 1
```

| 列表条目的字段 | 取值 |
| --- | --- |
| `id` | 必填字符串，填写已注册的状态效果 ID，可使用其他模组的效果。 |
| `duration_ticks` | 可选，必须是正数的 NBT 整数。省略时效果持续到被移除。即时效果按 1 刻结算。 |
| `amplifier` | 可选，取值为 0 至 127 的 NBT 整数。默认 0，表示 I 级。 |

缺少 `effects` 或列表为空时，法器使用默认的契约豁免。非空列表会替代默认契约豁免行为，按顺序施加其中的状态效果；潜行使用会移除这些状态效果，不论最初由谁施加。执行前会校验整个列表，但实际效果并非事务式执行：若目标拒绝某一项效果，其他已成功的效果不会回滚。至少一项效果成功施加或移除时，开始计算玩家共享冷却。遇到重复 ID、条目内未知字段、未注册的效果或不合法的类型和值时，法器会拒绝整份列表并提示配置问题。

`amplifier` 使用 NBT 整数，如 `0`。字节值 `0b` 会被拒绝。

### 工具掉落修改器

这些掉落使用 Forge 全局战利品修改器。要调整某处的掉率，在数据包中覆盖下表对应的文件。末地城修改器从 1.3.0 起可用。

| 修改器文件 | 战利品表 | 默认概率 |
| --- | --- | --- |
| `data/writ/loot_modifiers/stitched_doll_witch.json` | `minecraft:entities/witch` | 1% |
| `data/writ/loot_modifiers/stitched_doll_mansion.json` | `minecraft:chests/woodland_mansion` | 50% |
| `data/writ/loot_modifiers/enlightenment_crystal_end_city.json` | `minecraft:chests/end_city_treasure` | 20% |

例如，把下面的文件放在数据包的 `data/writ/loot_modifiers/enlightenment_crystal_end_city.json`，可以将点化晶石的末地城箱掉率调为 10%。将概率设为 `0` 可以关闭该来源。

```json
{
  "type": "writ:end_city_enlightenment",
  "conditions": [
    { "condition": "forge:loot_table_id", "loot_table_id": "minecraft:chests/end_city_treasure" },
    { "condition": "minecraft:random_chance", "chance": 0.1 }
  ]
}
```

Forge 按数据包优先级合并 `data/forge/loot_modifiers/global_loot_modifiers.json` 的注册列表。`"replace": false` 会保留低优先级的条目并加入这一份列表。`"replace": true` 会先清空此前收集的条目，再加入这一份列表。只改一个掉落来源时，覆盖对应修改器文件即可沿用现有注册。

### 工具配方

在更高优先级的数据包中提供相同路径即可覆盖配方。共鸣法器的配方在 `data/writ/recipes/resonance_device.json`。雷击配方从 1.3.0 起可用。

| 配方 ID | 文件 |
| --- | --- |
| `writ:lightning_crystal` | `data/writ/recipes/lightning_crystal.json` |
| `writ:lightning_staff` | `data/writ/recipes/lightning_staff.json` |
| `writ:lightning_staff_direct` | `data/writ/recipes/lightning_staff_direct.json` |

合成雷击晶石或直接合成雷击法杖时，用以下材料条目匹配带引雷的附魔书。一本书同时带有引雷和其他附魔也符合要求。

```json
{ "type": "writ:channeling_book" }
```

默认材料见[玩法指南](gameplay.zh-CN.md#雷击工具)。

## 服务器配置

有些行为不由数据决定，而是写在 `config/writ-common.toml` 中：每位村民的签约上限、混沌契约的获取模式、混沌交易的可交易次数、村民经验和价格乘数，以及村庄英雄礼物的替换。该文件只在游戏或专用服务器进程启动时读取。各选项的默认值与范围、从 1.0.0 迁移的方法以及备份恢复，统一见玩法指南的[服务器设置](gameplay.zh-CN.md#服务器设置)。

同一文件还控制 `general_loot_chance` 和 `stitched_doll.max_follow_distance`。赠礼比例是未单独覆盖时的默认值。

共鸣法器与点化晶石的存档级冷却见[存档冷却设置](gameplay.zh-CN.md#存档冷却设置)。

获取模式通过两种方式与数据包数据相互作用：

- 它通过各预设的 `loot_modes`，以及[自然掉落资格](#自然掉落资格)中关于混沌契约的规则，决定哪些预设会自然掉落。
- 它决定合成配方 `writ:chaos_writ` 是否存在。该配方是普通的配方文件（`data/writ/recipes/chaos_writ.json`），数据包可以覆盖它，但只要模式不是 `CRAFT_9`，商契就会移除它。

职业赠礼映射见上文，重载不会重读全局配置。

## 完整示例

这个数据包添加一项带两个选项的农民交易，并让它从平原和热带草原村庄的房屋箱子中掉落。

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

**`data/example/writs/presets/honey_supply.json`** 定义预设 `example:honey_supply`：

```json
{
  "pool": "r",
  "weight": 1,
  "sources": ["example:village_houses"],
  "allowed_professions": ["minecraft:farmer"],
  "display_name": "蜂蜜供货",
  "default_variant_label": "蜂蜜瓶",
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
      "label": "蜜脾",
      "trade": {
        "cost_b": null,
        "result": { "item": "minecraft:honeycomb", "count": 8 }
      }
    }
  ]
}
```

**`data/example/writs/loot/sources/village_houses.json`** 定义来源 `example:village_houses`：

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

各部分如何配合：

- 该预设属于 R 档（`"r"` → `writ:r`），只有农民可以签订。
- 默认选项用 3 个绿宝石和 4 个玻璃瓶换取 4 瓶蜂蜜。`honeycomb` 变体去掉了玻璃瓶（`"cost_b": null`），改为出售 8 个蜜脾，价格和 `max_uses` 沿用预设的值。
- `"sources": ["example:village_houses"]` 让这个预设不会出现在同样设置了 R 档权重的内置结构中。
- 该来源认领了两个没有被任何内置来源使用的村庄房屋战利品表，因此不会冲突。每个房屋箱子生成时尝试两次，每次 25%。
- `inherit_global_weights: false` 且只列出 `r`，意味着这个来源只抽取 R 档。由于没有内置预设在 `sources` 中列出 `example:village_houses`，它只会产出这个预设，以及其他数据包中省略了 `sources` 的 R 档预设。

把这个文件夹（或其 zip 压缩包）放进存档的 `datapacks` 文件夹，然后执行 `/reload`。

## 重载、校验与排错

先执行 `/writ stats` 查看概况。预设缺失时查 `/writ stats errors` 和 `/writ stats skipped`。若能发放却不掉落，用 `/writ inspect example:bread` 检查权重和来源，再查对应的战利品表。需要完整文件路径时查看服务器日志。

### 查看日志

每次重载后，商契都会在服务器日志中写入一条摘要，类似这样：

```text
Contract reload: pools=6 (disabled=0), presets=… (natural=…, manual-only=…), sources=14/14 enabled, bosses=4/4 enabled, trade-chain=reachable
```

问题会记录在以下标题下：

| 日志标题 | 含义 |
|---|---|
| `Writ layer errors` | 损坏的层或缺少基础定义。 |
| `Writ conditions skipped` | 条件跳过的层和选项数量。 |
| `Contract source key diagnostics` | 来源键冲突或使用保留键。 |
| `Invalid hero gift mappings` | 职业赠礼映射错误。 |
| `Chaos candidate pool sizes` | 支付与产出候选数。 |
| `Contract rolls by target` | 共享和独立抽取统计。 |
| `Discarded contract presets` | 无效的预设及各自的原因。 |
| `Contract preset diagnostics` | 已加载但无法自然掉落的预设（未知的池、空的 `loot_modes`）。 |
| `Contract pool diagnostics` | 无效的池文件。 |
| `Natural contract loot disabled: no valid pools` | 没有加载任何池，因此什么都不会掉落。 |
| `Contract loot source diagnostics` | 被禁用的箱子来源：未知或冲突的战利品表、无效的概率或权重。 |
| `Contract boss diagnostics` | 被禁用的首领来源。 |
| `Positive weights reference disabled pools` | 某个来源给已禁用的池设置了权重。 |
| `Contract sources with no positive-weight candidates` | 已启用但永远无法产出契约的来源。 |
| `Preset sources reference no enabled source` | 预设列出的来源键不存在或未启用。 |
| `Natural contract presets unreachable from every enabled source` | 有自然掉落资格、但没有任何来源能产出的预设。 |
| `TRADE acquisition chain unreachable` | 在 `TRADE` 模式下，没有任何来源能掉落出售混沌契约的预设。 |
| `Chaos config diagnostics` | 未知的混沌条目、被忽略的其他命名空间配置，或被拒绝的配置。 |
| `Chaos candidate pool is empty; offers disabled` | 混沌契约无法使用。 |

### 测试预设

建议用 `/writ give` 测试。以下原版命令用于模拟缺少快照的旧契约，签约仍检查当前状态。

```mcfunction
/give @s writ:trade_writ{preset_id:"example:honey_supply"}
```

这样创建的契约没有保存预览，提示框显示“无法预览此交易”，名称按[显示名称](#显示名称)中的顺序后备。在选择器中确认选项会保存或刷新预览。对于动态预设，还须提供有效的 `selected_variant` 物品 ID（例如在橡木仍是有效候选时，`writ:log_supply` 可指定 `selected_variant:"minecraft:oak_log"`），或在签约前通过选择器确认有效选项。战利品函数也可以设置这些标签。

### 排错

| 现象 | 检查项 |
|---|---|
| 新预设从不掉落 | 日志中它是否被列为已丢弃或无法获得？是否有允许它掉落的来源给它的池设置了权重？`weight` 是否大于 0？`loot_modes` 是否包含当前模式？ |
| 自定义预设出现在原版结构中 | 检查两个字段：省略 `sources` 会允许所有为该池设置正权重的特定来源；`general_loot: true` 则独立启用通用掉落。按需要限制对应字段。 |
| 结构不再掉落 | 检查 base 冲突、概率和候选权重。 |
| 来源报告“unknown loot table” | 检查拼写和命名空间，战利品表必须以数据文件形式存在。 |
| 契约被拒绝，提示“配置有误” | 预设未通过校验，见 `Discarded contract presets` 和 `Writ layer errors`。 |
| 契约被拒绝，提示“没有此契约记载的交易” | 没有加载该 ID 的预设。检查路径、命名空间以及数据包是否已启用。 |
| 提示框显示旧数值 | 提示框内容在契约生成时保存。村民得到的仍是当前定义。 |
| 混沌契约被拒绝 | 查看 `Chaos config diagnostics`。格式错误的配置或空的允许列表会使列表为空。 |
| 修改获取模式没有效果 | 请重启游戏或专用服务器进程；切换存档不会重新读取。 |

**Writ** turns villager trading into something you discover. Trade writs appear in loot containers and as boss drops. Each one carries a trade, such as a smelting service, a stack of rare materials or a piece of high-end enchanted gear. Hand the writ to a villager, the villager signs, and the new trade is saved with the villager and restocks like its other trades.

Instead of breaking and replacing job site blocks until the right book shows up, you explore, collect writs and decide which villager learns what.

## Features

- **Trades worth exploring for.** Thirteen kinds of structures hide their own themed writs, from dungeons and shipwrecks to bastions and End cities. Supported Overworld loot containers can also contain general writs. The Elder Guardian, Warden, Ender Dragon and Wither also have their own themed writs.
- **Five tiers, from everyday to legendary.** A Common writ might restock building stone; a Legendary one might sell a Nether Star or a Totem of Undying. Each tier has its own name color.
- **Something new for every profession.** Masons cure concrete, toolsmiths smelt ore in bulk, librarians sell bottles o' enchanting, fletchers pack an expedition kit.
- **Choose before you sign.** Search and preview the choices on a writ before you sign it. Try different terracotta colors or choose logs and saplings from item tags.
- **Random writs.** Craft four trade writs into one random writ. Use it on a villager to draw from the trades available to its profession. A draw with multiple choices turns the random writ into a trade writ and opens the selector.
- **Chaos writs for the brave.** A random one-for-one trade drawn from a broad pool of items, modded items included. It might be a bargain. It might be nonsense.
- **Hero of the Village gifts** can occasionally become a random or chaos writ.
- **Guide and protect villagers.** Use a Stitched Doll to guide a villager, or grant Writ Exemption with a Resonance Focus to prevent signing and doll guidance on villagers and protect creatures from tool-generated lightning.
- **Enlightenment and lightning.** Cultivate villagers with the Enlightenment Crystal and craft lightning tools that can strike and transform creatures.

## How it works

1. Check supported Overworld loot chests, barrels and chest minecarts for general writs, or explore structures and defeat bosses for themed writs.
2. Read its tooltip: tier, the professions that can sign it, and the trade details. Hold Shift for item details.
3. If the writ offers choices, use it while looking at empty space. Pick a trade in the selector and confirm.
4. Use the writ on an adult villager with the right profession and at least 1 point of trading XP.
5. The trade is added to the end of the villager's list. If a trade writ is refused, it stays in your inventory and the message tells you why.

By default, each villager can accept at most 10 writs in total. Within that total, trade and random writs share a limit of 8, and chaos writs have a limit of 3.

## Other ways to get writs

- **Random writs:** craft four trade writs together in any arrangement.
- **Chaos writs:** the server selects the main route: find a *Chaos Writ Unlock* writ in dungeon loot to teach a villager to sell chaos writs, or craft one from nine trade writs. Hero gifts work in either mode.
- **Hero of the Village:** a villager's thank-you gift is occasionally a random writ or a chaos writ (8% and 2% by default).

## Requirements

Minecraft 1.20.1 with Forge 47.4.10 or newer (below 48). Install the same Writ version on **both client and server**.

## Configuration and datapacks

Writ has process-wide settings and per-world cooldown settings. File locations, defaults and migration from 1.0.0 are covered in [Server settings](https://github.com/AAAlod/writ/blob/integration-forge-1.20.1/docs/gameplay.md#server-settings).

Datapacks can customize trades, tiers, chest and mob sources, chaos payment and result exclusions, tool drops and crafting recipes. The [Datapack Reference](https://github.com/AAAlod/writ/blob/integration-forge-1.20.1/docs/datapacks.md) explains the formats and includes examples.

### For pack makers

Copy [writ-basics](https://github.com/AAAlod/writ/tree/integration-forge-1.20.1/examples/writ-basics) into a test world's `datapacks` folder and run `/reload`. Its `data/example/writs/presets/apple.json` trades one emerald for one apple.

Omitting `weight` keeps this trade out of loot and Random Writ draws. With permission level 2, run `/writ give @s example:apple` to try it and `/writ inspect example:apple` to check its rules.

Load trades only when a mod is installed, give bosses an extra reward roll or change Hero of the Village gifts by profession. Run `/writ stats errors` after reloading to diagnose a pack.

## AI usage disclosure

Writ is an AI-assisted project. AI coding assistants, including Claude Code, OpenAI Codex and DeepSeek Harness, were used for code generation and refactoring, drafting tests and documentation, and debugging.

## Links

- [Gameplay Guide](https://github.com/AAAlod/writ/blob/integration-forge-1.20.1/docs/gameplay.md)
- [Datapack Reference](https://github.com/AAAlod/writ/blob/integration-forge-1.20.1/docs/datapacks.md)
- [Source code](https://github.com/AAAlod/writ)
- [Bug reports and suggestions](https://github.com/AAAlod/writ/issues)

*简体中文介绍见下方。*

---

# 商契（Writ）

**商契**让村民的新交易要靠探索来获得。交易契约可从战利品容器和首领掉落中获得，每张都写着一项具体交易：帮你熔炼矿石、出售一批稀有材料、卖一件高级附魔装备……把契约交给村民签下，新交易便会随村民保存，和原版交易一样补货。

出门探索、收集契约，再决定让哪位村民学会什么交易。

## 特色

- **交易藏在战利品里**：地牢、废弃矿井、沙漠神殿、沉船、海底废墟、埋藏的宝藏、掠夺者前哨站、要塞、林地府邸、下界要塞、堡垒遗迹、远古城市和末地城，各有一套主题交易。主世界可识别的战利品容器还可能开出通用契约。远古守卫者、监守者、末影龙和凋灵也有各自的主题契约。
- **五个档位**：N 普通、R 稀有、SR 精良、SSR 珍稀、UR 传说，名称颜色各不相同。普通契约可能是建筑石材供货，传说契约可能直接卖下界之星或不死图腾。
- **每种职业都有新活**：石匠能固化混凝土，工具匠能批量熔炼矿石，图书管理员能卖附魔之瓶，制箭师能备好一整箱远征物资。
- **签约前先挑选**：签约前可在选择器里搜索和预览交易。陶瓦可选颜色，原木和树苗可从物品标签提供的选项中挑选。
- **随机契约**：4 张交易契约合成 1 张随机契约。对村民使用时从其职业适用的交易中抽取，抽到多个选项时，随机契约会转化为交易契约并打开选择器。
- **混沌契约**：随机一种物品换随机一种物品，抽取范围涵盖游戏中的绝大多数物品，包括其他模组的物品。可能捡到宝，也可能完全用不上。
- **村庄英雄的礼物**：偶尔会变成随机契约或混沌契约。
- **牵引和保护村民**：用缝线布偶引导村民移动，也可以用共鸣法器施加契约豁免，让村民免受签约和布偶牵引影响，并保护生物免受工具雷击。
- **点化与雷击**：用点化晶石培养村民，或把它做成能雷击并转化生物的工具。

## 怎么用

1. 在可识别的主世界战利品箱、木桶和箱子矿车里找通用契约，也可以探索结构或击败首领来获得主题契约。
2. 看提示框：档位、适用职业、具体交易都写在上面，按住 Shift 查看物品详情。
3. 有选项时，看向空处使用契约，在选择器中挑选交易并确认。
4. 找一位职业符合要求、至少有 1 点交易经验的成年村民，对它使用契约。
5. 新交易加在交易列表最后。交易契约被拒绝时会保留，提示会说明原因。

默认每位村民最多签订 10 张契约。在此总上限内，交易契约与随机契约合计不得超过 8 张，混沌契约不得超过 3 张。

## 其他获取途径

- **随机契约**：4 张交易契约随意摆放即可合成。
- **混沌契约**：主要获取途径由服务器设置决定：在地牢寻找“混沌契约解锁”，让村民学会出售混沌契约，或用 9 张交易契约合成。两种模式下都可通过村庄英雄赠礼获得。
- **村庄英雄**：村民送的礼物偶尔会变成随机契约或混沌契约（默认概率分别为 8% 和 2%）。

## 运行环境

Minecraft 1.20.1，Forge 47.4.10 或更高（低于 48）。**客户端和服务器都要安装相同版本的商契。**

## 配置与数据包

商契提供进程级设置和各存档独立的冷却设置。文件位置、默认值和从 1.0.0 升级的方法见[服务器设置](https://github.com/AAAlod/writ/blob/integration-forge-1.20.1/docs/gameplay.zh-CN.md#服务器设置)。

数据包可以自定义交易、档位、箱子和生物来源，可分别排除混沌支付物和产出物，也可以修改工具掉落与配方。文件格式和示例见[数据包参考](https://github.com/AAAlod/writ/blob/integration-forge-1.20.1/docs/datapacks.zh-CN.md)。

### 整合包作者入门

把 [writ-basics](https://github.com/AAAlod/writ/tree/integration-forge-1.20.1/examples/writ-basics) 放进测试存档的 `datapacks` 目录，执行 `/reload`。其中 `data/example/writs/presets/apple.json` 定义了用一颗绿宝石换一个苹果的交易。

省略 `weight` 时，交易不会自然掉落或被随机契约抽中。用权限等级 2 执行 `/writ give @s example:apple` 测试发放，再用 `/writ inspect example:apple` 查看规则。

可按模组安装条件加载交易，为首领增加独立奖励，或按职业调整村庄英雄赠礼。重载后用 `/writ stats errors` 排查数据包错误。

## AI 使用说明

商契在开发中使用了 AI 辅助，包括 Claude Code、OpenAI Codex 和 DeepSeek Harness，用于代码生成与重构、编写测试和文档草稿，以及调试。

## 链接

- [玩法指南](https://github.com/AAAlod/writ/blob/integration-forge-1.20.1/docs/gameplay.zh-CN.md)
- [数据包参考](https://github.com/AAAlod/writ/blob/integration-forge-1.20.1/docs/datapacks.zh-CN.md)
- [源代码](https://github.com/AAAlod/writ)
- [问题反馈与建议](https://github.com/AAAlod/writ/issues)

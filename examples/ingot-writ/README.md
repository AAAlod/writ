# Selectable ingot writ / 可选金属锭契约

Copy this folder into the world's `datapacks` directory and run `/reload`. The preset `example:ingot_supply` can appear in end-city chests through the existing `writ:end_city` source. Its price is only an example and has not been balanced. The tag includes four vanilla ingots and optionally `#forge:ingots`; modded items appear only when their mods add them to that tag. Public `#writ:contract_exclusions` still applies.

将本文件夹放进存档的 `datapacks` 目录并执行 `/reload`。预设 `example:ingot_supply` 通过现有 `writ:end_city` 来源在末地城箱子中出现。价格仅为示例，未经平衡。Tag 包含四种原版锭，并可选地包含 `#forge:ingots`；模组物品需要由模组加入该 Tag 才会出现。公共 `#writ:contract_exclusions` 仍然生效。

For a dedicated exclusion, create `data/example/tags/items/ingot_exclusions.json` and add `"exclude_tag": "example:ingot_exclusions"` inside `dynamic_result`. / 如需专用排除名单，创建 `data/example/tags/items/ingot_exclusions.json`，并在 `dynamic_result` 中添加 `"exclude_tag": "example:ingot_exclusions"`。

After reload, run `/writ inspect example:ingot_supply` and `/writ give @s example:ingot_supply`. Use completion to select a full dynamic ID. For a manual-only test set weight to 0. See [the layered examples](../../docs/datapacks.md).

重载后用 `/writ inspect example:ingot_supply` 查看预设，使用 `/writ give @s example:ingot_supply` 领取契约。通过补全指定完整动态 ID。若仅手动测试，把权重设为 0。另见[分层示例](../../docs/datapacks.zh-CN.md)。

To keep End City drops but exclude Random Writ draws, add `"random_writ": false` at the preset root. Remove the example folder and run `/reload` to stop loading the preset. Unsigned copies need the definition to work again. Signed trades remain.

若要保留末地城掉落并排除随机抽取，在预设顶层加入 `"random_writ": false`。移除示例文件夹并执行 `/reload` 后，未签约的示例契约须恢复定义才能使用，已签入的交易保留。

# Writ Forge 1.20.1 总库

核心库维护交易、签约、契约豁免和缝线布偶。法器库维护 NBT 效果工具。晶石工具库维护点化与雷击工具。各子库的独立构建用于各自验收，集成库按锁定提交重新编译源码，只发行这一份 Writ JAR。

玩家和整合包作者可从[项目文档](README.zh-CN.md#文档)进入玩法指南、数据包参考和版本日志。

| 路径 | 维护方式 |
| --- | --- |
| `modules/writ-core` | 从核心仓库导入生产源码、资源和回归测试。独立启动入口留在核心库。 |
| `modules/resonance-device` | 从法器仓库导入业务源码和指定资源。独立开发外壳和测试效果留在法器库。 |
| `modules/crystal-tools` | 从晶石工具库导入生产源码、指定资源和 Access Transformer。开发外壳、测试和独立构建元数据留在来源库。 |
| `integration/src` | Writ 正式入口、默认效果接线及跨模块 GameTest。 |
| `modules.lock.json` | 各子库的 commit、tree 和导入文件哈希。 |

## 更新模块

`modules/` 下是各子库锁定的源码与资源快照。**模块行为的修改必须在对应来源库完成并提交**，再通过同步脚本更新总库快照与锁文件；正式入口、宿主接线与跨模块测试在 `integration/src/` 维护。

### 日常同步流程

1. 子库完成修改、通过独立构建与测试后，由子库提交完整 commit SHA 与验收结果给集成人。
2. 集成人确认总库工作区干净，且候选分支包含当前本地正式分支 `integration-forge-1.20.1` 的最新提交，从正式分支建立 `sync/*` 候选分支并执行同步（以下为 PowerShell 示例，子库路径可用绝对路径）：

```powershell
git status --short
git switch -c sync/resonance-device-<SHORT_SHA> integration-forge-1.20.1
python scripts/sync-modules.py --module resonance-device '<DEVICE_REPO>' <FULL_SHA>
```

3. 同步脚本会读取指定 Git 提交中的文件、校验现有快照、检查冲突并生成一条本地同步提交；重复同步同一提交不会产生多余提交。
   - **首次从空快照导入**：同时为 `writ-core`、`resonance-device` 和 `crystal-tools` 各传一个 `--module` 参数。
   - **日常增量更新**：只传本次待同步的模块，例如更新晶石工具库时运行 `python scripts/sync-modules.py --module crystal-tools '<CRYSTAL_REPO>' <FULL_SHA>`。
   - **未分类文件处理**：若遇到未分类的 `src/main/` 文件，同步会列出路径并停止。请先确认文件属于发行资源、独立开发入口还是测试素材，再更新同步规则（法器和晶石工具的独立入口、开发夹具和独立构建元数据均有明确排除规则）。
4. 已获集成授权时，也可在子库根目录直接触发同步（总库仍需先切好本次的 `sync/*` 分支），例如在核心库根目录执行：

   将 `<INTEGRATION_REPO>` 替换为总库路径，例如本工作区的 `../writ-integration`。

```powershell
python "<INTEGRATION_REPO>/scripts/sync-modules.py" --module writ-core . (git rev-parse HEAD)
```

总库的正式分支合入、远端推送、标签与发行按各自审核流程执行。

### 同步提交失败或重导处理

- **仅 Git 提交失败（快照已写入）**：用 `git status --short`、`git diff` 和 `git diff --cached` 核对新快照与锁文件。修复 Git 身份或钩子问题后，重新暂存本次涉及的模块目录和 `modules.lock.json`，运行 `git diff --cached --check`，再按同步提交格式完成提交。
- **需要放弃并重跑同步**：确认候选分支仅包含本次失败留下的改动，将本次涉及的模块目录与 `modules.lock.json` 恢复至 `HEAD`，确认工作区干净后重跑同步。

### 发布校验

在总库根目录运行 `./scripts/verify-release.ps1` 执行完整发布校验，默认要求至少通过 169 项 GameTest。校验同时检查生物转化脚本及其入口、十三种语言的核心词条、职业赠礼和混沌排除标签。`examples/` 下的示例不打入发行 JAR，可复制到测试存档、修改并用于自己的整合包。

- 验证两种混沌契约获取模式时，可分别在 `run-gametest/config/writ-common.toml` 设置 `TRADE` 和 `CRAFT_9`；第二次复核同一份已构建产物时可追加 `-SkipBuild`。
- 跳过构建或 GameTest 的运行仅用于局部复核；正式发布前的完整校验必须从当前源码清理并重新构建。

## 宿主接线与联调

- **模组入口与创造栏**：子库负责行为逻辑、独立默认值和最小接入接口；总库负责统一模组入口与玩家可见接线。总库在同一个 `@Mod` 入口初始化核心、法器与晶石模块，读取服务端配置并调用 `ResonanceModule.setDefaultCooldownTicks`，通过 Forge 的 `BuildCreativeModeTabContentsEvent` 将法器及晶石工具加入 `writ:writs`。各子库仍保留各自的独立构建能力。
- **晶石、雷击与契约豁免联动**：总库使用晶石快照中的 Access Transformer 编译并打包，独立开发外壳及测试素材留在来源库。雷击工具会为自己生成的闪电标记来源；总库在工具交互前检查目标的契约豁免，并在 Forge 逐实体雷击事件中跳过受保护的波及目标（点化晶石与自然闪电沿用原有规则）。
- **多语言合并与校验**：核心的十三种语言由 `LangCoverageTest` 校验完整键集、非空文本及占位参数，并保留选择器与数据包管理等专项检查。法器、晶石及宿主提供 `en_us`、`zh_cn`、`fr_fr` 三语片段，其他语言的这些词条回退至英文。
  宿主提供 `writ.message.lightning_blocked_by_exemption` 说明工具雷击被拦截，且只允许覆写法器的 `writ.resonance.tooltip.default_effect`。构建时检查键冲突，发布校验核对 JAR 中的各语言内容。
- **数据包与全局战利品列表**：总库的数据包资源维护集成后的默认策略。当前总库在 `integration/src/main/resources/data/writ/writs/chaos/config.json` 中默认将共鸣法器排除出混沌池（整合包可通过数据包覆盖同一路径放行），核心独立构建仍使用其自身配置。共鸣法器的配方与配方书进度由总库维护于 `integration/src/main/resources/data/writ/`；宿主资源与模块资源发生路径冲突时构建会失败。全局战利品修改器列表在保留核心已有条目的前提下合并各模块条目。
  `integrated-modules.gradle` 对 `integration/src/main/resources` 中的数据资源按路径白名单打包。新增其他路径时同步检查 `include`、资源合并逻辑及发行 JAR 清单。
- **配置与冷却状态**：冷却由服务端执行，客户端提示读取 Forge 登录时同步的服务端配置；调整影响提示的设置后需同时验证服务端实际拦截与客户端显示，并在修改配置后重启存档或服务器。点化冷却通过 `EnlightenmentCooldownSync` 单独同步。停服时，法器模块清理交互与冷却记录，晶石模块清理点化和雷击状态，核心模块清理选择器会话及布偶输入状态，避免跨存档残留。
- **资源清单、测试前置与跨壳兼容性**：新增生产纹理或模型时，需同步纳入模块同步白名单与 `verify-release.ps1` 的 JAR 预期条目；冷却相关 GameTest 应从实际配置读取冷却值，分别覆盖到期前拦截与到期时放行；调整默认行为时同步复核总库既有的测试前置条件。`verify-release.ps1` 支持 Windows PowerShell 5.1 与 PowerShell 7（Gradle 调用先经 `cmd.exe` 合并输出，避免 5.1 将 JVM 启动提示误判为终止错误）；若遇环境差异，记录 Shell 版本、复现命令、临时规避与仓库内修复以便后续复现。

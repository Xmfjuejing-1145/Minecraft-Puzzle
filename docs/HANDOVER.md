<!-- Minecraft Puzzle — Copyright (C) 2026 OMS Work! — Apache-2.0 (see LICENSE). WIP / incomplete. -->

# Minecraft Puzzle 交接文档

> **未完成（WIP）/ 实验性**：Minecraft Puzzle 仍是早期开发版本，功能不完整、已知问题很多，**请勿用于日常游玩**。
> 本文档最初更新于 2026-12-15 20:05（Round 22 进行中），后续进展见顶部各批次记录与 §10（客户端离屏）、§11（2026-12-17 PDT 通用化）；记录现状、最近改动、未决问题、调试手段与踩坑，供后续开发者无缝接手。
> **2026-12-18（Forge 块路线纠正 P1/P2）**：内核变换流水线升级为 `stage/priority/owner` 可归因原语（`dev.puzzle.kernel.TransformPipeline`、`TransformStage`、`TransformContext`），平台 SPI 薄层 `dev.puzzle.kernel.spi.PlatformAdapter`，边界门禁 `tools/check_boundaries.py` + `tools/kernel_gate.sh`（接入 `check.sh`），链接审计器 `dev.puzzle.diag.LinkageAuditMain`；详见 `docs/KERNEL_REWRITE.md §9` 与 `docs/adr/0001-kernel-invariants.md`。原有兼容层行为与批次 6 事项未改动。

> **2026-12-19（P4 第三波 / round6：阶段 D/E/F/G + P3 差分 + P5 文档 + Tier B）**：`platform-forge-family` 落地注册表委托 `RegistryService`（D，opt-in `puzzle.platform.family.registry`）、`AttachmentService` + capability shim（E）、`ChannelService` + `SimpleChannel` loopback 往返（F）、数据包/配置证据与 `tools/tier_a_gate.sh` 逐探针契约断言（G，8/8 PASS）；`probe-mixin` 修复并跑通（`[probe-mixin] initialised` + tickServer hook），G4 差分 11/11；P5 文档（ADR-0005、`CONTRIBUTING.md`、`COMPAT_SWITCHES.md`、`P5_CLEANUP_PLAN.md`）与 Tier B 报告。门禁 459 checks（含新自测 Registry 106 / Attachment 58 / Network 20），详见 `docs/round6/README.md`、ADR-0005–0010。
>
> **2026-12-19（P4 第四波 / round7：阶段 D 切默认 + 阶段 E 对象创建钩子 + Tier B 默认参数回归）**：`puzzle.platform.family.registry` 改为默认启用（唯一退回口子 `-Dpuzzle.platform.family.registry=false`），`RegisterEvent.getForgeRegistry()` 提供最小真实 `IForgeRegistry` 视图，`DeferredRegister` 在 family 路径仍构造绑定 NeoForge `DeferredHolder`（不入 Pending 队列）；Entity/BlockEntity/ItemStack/Level 构造器注入 capability 创建钩子，`CapabilityAttachBridge` 在对象创建时自动挂载 provider 并提供对象级解析；默认参数重跑 Tier B 18 样本结果与 round6 一致（9 成功/4 失败/5 客户端跳过，18/18 到 `Done (`）；门禁 468 checks / 0 failed、conformance 8/8 PASS；详见 `docs/round7/README.md`、`d-default.md`、`e-creation-hooks.md`、`tier-b-report.md`。
>
> **2026-12-19（P4 第五波 / round8：P5 清理第一批 + 阶段 E/F/G 遗留缺口 + Tier B 缺口与工具链 + FORGE_COMPAT §7 事件/形状桩 + P3 自研注入器）**：两批工作已合入 PR #7 当前 head（基线 `1922352`）。（1）**P5 清理第一批**：删除阶段 D 旧注册表回退路径与 `puzzle.platform.family.registry` 开关，`DeferredRegister`/`RegistryObject`/`RegisterEvent`/`ForgeRegisterEventDriver` 只保留 family `RegistryService` STAGED→land→freeze 唯一路径（NeoForge Pending 镜像与旧直写分支已删；`DeferredRegister.register(IEventBus)` 空实现保持源码兼容）。（2）**缺口补齐六工作流**：E 补 `AttachmentSerializer` 持久化契约 + loopback 附件同步 + 根类 `getCapability(Capability, Direction)` graft + 对象摘除/`LazyOptional` invalidate 监听 + 事件总线泛型过滤（attachment 自测 62→100）；F 补跨进程 TCP `SocketTransport` + 分侧派发 + 版本握手（network 自测 20→32，`tools/network_transport_check.sh` 两进程往返 PASS；**真实 MC Netty 连接仍未桥接**）；G 补 `ResourceManager` 数据包回读 + `AddReloadListenerEvent` 监听 + COMMON/CLIENT/SERVER 配置档（config 自测 22，已入门禁）；EV 补 `BlockEvent.EntityPlaceEvent`/`EntityMultiPlaceEvent` 触发、`ScreenEvent.Opening#setNewScreen` 回写、`ClientPacketListenerMixin` shadow 修复、`@HasResult`/`enqueueWork` 语义（family 160→169）；TB 补 `PlayerXpEvent`（clumps 修复；Tier B 默认参数重跑进世界 18/18、ok 10/跳过 5/失败 3）、离屏客户端 6 样本回归、便携 Go 1.27.5 重建 `pdt`（audit 0 problems）；P3 自研原生注入器落地（HEAD 真实注入 + @Shadow/@Accessor/@Invoker，`self-applied=1`）与 P5 门槛评估（§2.1 维持 NO-GO）。E/F/G 旧 shim 与 §2.1–2.5 候选继续按 P5 门槛保留。合并后门禁 **546 checks / 0 failed**（registry 108）、conformance **8/8 PASS**；详见 `docs/round8/README.md`、`docs/P5_CLEANUP_PLAN.md` §5 与各工作流文档。
>
> **2026-12-19（issue #9/#10 修复批次，本地提交 `108cee3` + 后续收尾）**：模组统计改为 `[Puzzle] mod-summary discovered/initialized/failed` 真实值（`ModLoaderImpl` / `mod_matrix.py` / `pdt-go`）；`FabricLoaderShim.MappingResolver` 接 `FabricMappingIndex`，`fabricloader` 独立容器；`GameClassLoader` 缺失 intermediary 空类兜底改为 opt-in（`puzzle.plus.stubRemoved=false` 可关）；NeoForge `EventBus` 真正按优先级/取消/注销工作，`ICondition` 实现真实条件 codec；modernfix 不再全局关闭 `puzzle.mixins.apply`，改为只把 `modernfix` 加入 `puzzle.mixins.skip` 并保留其他 mod mixin；客户端就绪改用 `[Puzzle] client-ready`（主界面稳定后输出），`mod_matrix.py` / `reference_check.py` / `pdt-go matrix` 等待该标记并留 4s 稳定期再结束进程。验证：build EXIT=0；kernel_gate 546 checks / 0 failed；pdt audit 0 problems；`go test ./...` PASS；43 模组确认 modernfix 初始化成功且仅跳过 1 个 mixin config；离屏客户端确认 `client-ready` 出现在 `Sound engine started` 之后。文档中旧的“361 模组双端 0 失败”口径已更正为“双端可启动，成功数看 mod-summary”。

> **2026-12-19（加载器缺口补齐：`f8f23cf` + 后续批次）**：补上 `preLaunch` entrypoint（Fabric / PulMod 接口，`Bootstrap` 在模组初始化前派发）；`AccessWidener` 支持 `classTweaker` v1/v2 头、`transitive-` 前缀和 Quilt `quilt.mod.json` 的 `access_widener`，并扫描 `.classtweaker`；新增 Fabric `LanguageAdapter` / `LanguageAdapterException` 与 `languageAdapters` 元数据解析，entrypoint 对象按 `adapter` 走适配器；新增 `dev.puzzle.api.transform.AsmTransformer` SPI，`ModAsmTransformers` 在构建 `GameClassLoader` 后、任何模组类加载前扫描 `META-INF/services`，注册到 post 转换管线；新增 NeoForge/Forge `ICoreMod` 服务发现与 ModLauncher `ITransformer` 桥接（`dev.puzzle.transform` 包，避免 kernel 边界依赖平台包）；新增客户端 Swing 早期加载窗 `EarlyLoadingScreen`（离屏、headless 或 `-Dpuzzle.earlyScreen=false` 时跳过）。验证：build EXIT=0；kernel_gate 通过（边界 I1/I2 通过）；pdt audit 0 problems。仍待处理：完整 NeoForge SPI（`IModLanguageLoader` / `IModFileReader` / locator）和 `ITransformationService` 尚未实现，`MCML_SPI` 含义/接口未在仓库或上游确认。

> **2026-12-20（跨平台入口收尾、贡献者/许可整理、三加载器混合包实测）**：补齐全部 `.sh` 入口对应的 PowerShell 版本（`build.ps1`、`puzzle.ps1`、`check.ps1`、`pdt.ps1` 与 `tools/*.ps1`，共用 `tools/shell/portable.ps1`），Windows 不需要 Git Bash，macOS/Linux 保留 `.sh` 路线；已验证构建、`kernel_gate.ps1`、`network_transport_check.ps1`、`linkage_audit.ps1`、`pdt.ps1`、`conformance.ps1` 等入口。许可统一为 Apache-2.0（旧版本说明保留在 `COMMERCIAL.md` 与 `NOTICE.md`）；`CONTRIBUTORS.md` 收录 `SodiumMC`、`XG-cyhilu`、`LJHs2`、`Xmfjuejing-1145`、`Autotto`；清理了历史提交里的 `Co-Authored-By: Doubao` 误署名与 `LJH2s` 拼写。新建本地三加载器测试包 `run-mixed-3way`（27 个 mod：Fabric 10 / NeoForge 10 / Forge 4，另有 3 个多加载器），服务端实测 `Done (27.565s)`；同时暴露两个兼容问题：带真实 `fabric-api` jar 时 `RegistryEntryAddedCallback` 空 stub 触发 `NoSuchMethodError`，`c2me` / `lithium` 依赖缺失字段 `ChunkHolder.currentlyLoading`。当前测试包按 Puzzle 自带 shim 路线不装真实 Fabric API。

> **2026-12-20（Forge 长尾块上游 PR 同步：`longtail/forge`）**：从 `forge-compat-p4-round6` @ `693e7c1` 新建独立 worktree `E:\Minecraft-Puzzle-wt\forge-pr` / 分支 `longtail/forge`，合并 `upstream/main` @ `266b771`（含 PR #15、`EventBridgeRules`、加载器扩展、Apache-2.0 许可与跨平台入口）。保留 Forge 长尾块（W2-2 / W2-13b / W2-15 / W3-3 / W2-16）与上游最新内容；删除被 PR #15 取代的 4 个旧 compat 类；Forge delta 169 个旧头文件统一 Apache-2.0；`git diff upstream/main..HEAD` 仅 191 个 Forge 长尾块相关文件。合并树最终门禁：`./build.sh` EXIT 0；`./tools/kernel_gate.sh` **1011 checks / 0 failed**（含上游 `EventBridgeRuleSelfTest` 40、`StubTrackerSelfTest` 10）；conformance **9/9 PASS**（含 `probe-eventbridge`）；`./pdt issues --fail-on P0` EXIT 0；`./pdt audit` **0 problems**（92 tools / 1242 java / 218 compat）；Tier B round12 在合并树复跑：`entered_world` 23/23，success 17，skipped 6，failed 0。详见 §24。


> **2026-12-19（P4 第二波：阶段 B/C/H + conformance 运行期）**：`platform-forge-family` 新增事件模型与分发语义（`EventBus` 优先级/取消/结果/反射注解、`DualBus` 阶段事件）、AT 统一访问变更表与 ACCESS 阶段 `AccessChangeTransformer`、`FamilyProfile`/`ForgeProfile`/`NeoForgeProfile` 配置档（opt-in 系统属性 `puzzle.platform.family.access` / `puzzle.platform.family.at.file` / `puzzle.platform.family.profiles`，默认全关）；`tools/conformance.py run` 在 Windows 解锁；自测 160/0、门禁 275 checks、默认/opt-in 服务端烟测 0 ERROR、conformance `run: pass`。详见 `docs/adr/0004-forge-family-dispatch-and-access.md` 与《重构落地报告》第五轮。

## 0. 一句话现状

- **项目**：Minecraft Puzzle —— 从零实现的 Minecraft 1.21.1 独立模组加载器，原生承载 Fabric / Forge / NeoForge 与自有格式 **PulMod（`.PulMod`）**；**不修改模组文件**（mods 字节级只读，靠运行时 ASM/AT/AW/compat 适配）。
- **许可/版权**：Apache License 2.0（`LICENSE`），版权 **OMS Work!**；2026-12-19 前发布的旧版本仍为 AGPL-3.0-or-later + 商业许可（见 `COMMERCIAL.md` / `NOTICE.md`）；所有源码文件头带 Apache-2.0 + WIP 标注，请保持。
- **仓库**：上游 `https://github.com/SodiumMC/Minecraft-Puzzle`；当前交付 PR 分支 `longtail/forge`（worktree `E:\Minecraft-Puzzle-wt\forge-pr`，fork `origin` = `https://github.com/Xmfjuejing-1145/Minecraft-Puzzle.git`），从 `forge-compat-p4-round6` @ `693e7c1` 合并 `upstream/main` @ `266b771` 得到；推送只到 fork `origin/longtail/forge`，不动 `origin/forge-compat-p4-round6`，不推 upstream。PR #4 / #7 / #8 / #15 已合并。
- **当前阶段**：主线维护与多加载器兼容（Fabric / NeoForge / Forge / PulMod）；上游 `main` 已含 PR #15（非 Forge L0/L3/L1、`EventBridgeRules`、Apache-2.0 许可、加载器扩展）；当前 PR 分支专注 Forge 长尾块（W2-2 / W2-13b / W2-15 / W3-3 / W2-16）与上游同步后的全量回归。
- **当前构建状态**：2026-12-20 在本机 Windows + Temurin JDK 21（Git Bash，`PUZZLE_JAVA_HOME=/d/forge/runtime/jdk-21.0.9+10`）下 `./build.sh` EXIT 0；`build/puzzle.jar` 已更新。构建前需 `unset _JAVA_OPTIONS` 并设置 `PUZZLE_META` / `PUZZLE_VERSION_JSON`，否则库去重可能选到不兼容的 authlib 版本。
- **最近一次回归基线**：合并树（`longtail/forge`）实测 `./build.sh` EXIT 0、`./tools/kernel_gate.sh` **1011 checks / 0 failed**、conformance **9/9 PASS**（含 `probe-eventbridge`）、`./pdt issues --fail-on P0` EXIT 0、`./pdt audit` **0 problems**（92 tools / 1242 java / 218 compat）；Tier B round12 专用服务端矩阵进世界 23/23（success 17 / skipped 6 / failed 0）；详见顶部 Forge 同步记录与 §24。
- **当前未决**：上游记录的 `fabric-api` 真实 jar 冲突与 `c2me` / `lithium` 字段缺口仍按上游状态保留；Forge 方面真实玩家进服交互、真实 MC Netty 管线、客户端渲染运行期矩阵仍缺；Bookshelf / Architectury / 能量 / 流体 / ItemStackHandler 的诚实限制见 `docs/FORGE_COMPAT.md` §7 与 §24.4。

> 历史快照：§1 及 §5 前段为更早 Round 22（NeoForge ingredient / 数据包路线）记录，属历史状态，不代表当前 Forge 分支；Forge 时间线见 §15 起。

## 1. 本轮（Round 22）已提交改动

### 1.1 物品 Ingredient 兼容

- 新增 NeoForge ingredient shim 类：`BlockTagIngredient`、`CompoundIngredient`、`DataComponentIngredient`、`DifferenceIngredient`、`IntersectionIngredient`，以及内部桥 `IngredientBridge`（位于 `neoforge-shim/src/net/neoforged/neoforge/common/crafting/`）。
- `NeoForgeMod` 注册了内置物品 ingredient 类型：`compound`、`components`、`difference`、`intersection`、`block_tag`。
- `NeoForgeRegistries`：`INGREDIENT_TYPES` 改为带类型 `Registry<IngredientType<?>>`，新增 `Keys.INGREDIENT_TYPES` 类型化 key；`NeoForgeExtraCodecs` 补齐 `optionalFieldAlwaysWrite`、`aliasedFieldOf`、`dispatchMapOrElse`、`withAlternative` 等行为。
- `ItemCodecCompat` 扩展 vanilla `Ingredient` 及其嵌套 `Value` 类的运行时 ASM 补丁：自定义 ingredient 字段/getter、`CODEC`/`CODEC_NONEMPTY`/`MAP_CODEC_NONEMPTY`/`LIST_CODEC`/`LIST_CODEC_NONEMPTY`、`CONTENTS_STREAM_CODEC` 等（调用 `IngredientBridge` 做分派与反射兼容）。
- 注意：补丁代码中 ASM 描述符必须带 `L`（如 `[Lnet/...;`），否则会出现 `ClassFormatError: Illegal class name`；此前已修过一次。

### 1.2 流体 Ingredient / FluidStack 兼容

- `FluidIngredient` 实现完整 codec / stream codec / 注册表分派逻辑；实现 `FluidIngredientType`（record：MapCodec + StreamCodec）、`SizedFluidIngredient`（`FLAT_CODEC`/`NESTED_CODEC`/`STREAM_CODEC`）。
- 新增流体 ingredient 子类：`SingleFluidIngredient`、`TagFluidIngredient`、`EmptyFluidIngredient`、`CompoundFluidIngredient`、`DataComponentFluidIngredient`、`DifferenceFluidIngredient`、`IntersectionFluidIngredient`（`neoforge-shim/src/net/neoforged/neoforge/fluids/crafting/`）。
- `NeoForgeMod` 注册内置流体 ingredient 类型：`single`、`tag`、`empty`、`compound`、`components`、`difference`、`intersection`；`NeoForgeRegistries` 将 `FLUID_INGREDIENT_TYPES` 改为类型化 `Registry<FluidIngredientType<?>>` 并补 `Keys.FLUID_INGREDIENT_TYPES`。
- `DeferredHolder` 在解析内置 NeoForge 注册表时支持回退查询 `NeoForgeRegistries.byId`。
- `FluidStack` 扩展为接近真实的 components 数据组件支持（`PatchedDataComponentMap`、codecs、`isSameFluid*`、`copyWithAmount`、`getComponents` 等）；`MutableDataComponentHolder`、`FluidType`、`FluidUtil` 同步补方法。

### 1.3 其他兼容与基础设施

- `NonNullListBridge`（`neoforge-shim/src/dev/puzzle/bridge/NonNullListBridge.java`）：实现 NeoForge 补丁加入的 `NonNullList.copyOf(Collection)` 与 `NonNullList.codecOf(Codec)`。
- `NeoForgeVanillaMembersCompat` 给 vanilla `NonNullList` 注入上述两个静态方法；`GameClassLoader.localFirst` 新增 `dev.puzzle.bridge.` 前缀（这些运行时桥类必须由子类加载器加载）。
- `StaticAccessorBridge` 支持 `<init>` 构造器 invoker（此前 `@Invoker("<init>")` 反射调用会失败；修复后 Create 的 `Ingredient$TagValue` 等构造恢复正常）。
- Logo 与品牌素材属于项目商标/品牌资产，不随开源仓库分发（保存在仓库外，切勿提交到仓库）。`docs/media/fonts/` 仍保留 Monocraft.ttf、Cubic_11.ttf 供文档使用。
- `README.md` 增加 `docs/HANDOVER.md` 开发者入口链接。

## 2. 环境 / 常用命令

### 当前 Windows 开发机实测（Forge 分支，2026-12-18）

- 在仓库根目录开发；Shell 用 PowerShell 或 Git Bash（如 `C:\Program Files\Git\bin\bash.exe`）。
- JDK 21：用 `PUZZLE_JAVA_HOME` 指向本机 JDK 21 安装目录。
- 环境变量（构建/启动前，路径按本机调整）：
  ```
  unset _JAVA_OPTIONS          # 否则库去重选到 authlib-7.0.63，neoforge-shim 两处既有代码编译失败
  PUZZLE_META="/path/to/.minecraft"
  PUZZLE_VERSION_JSON="$PUZZLE_META/versions/<1.21.1-NeoForge>/<版本>.json"
  ```
- 回归脚本与日志（本机 scratch）：`build_unified.sh`（统一构建）、`run_server.sh`（服务端矩阵，`timeout 40`）、`run_client.sh`（离屏客户端矩阵，`timeout 180`，`JAVA_TOOL_OPTIONS=-Dpuzzle.offscreen=true -Dpuzzle.debug.timing=true -Dpuzzle.debug.events=true -Dpuzzle.debug.forge.screen=true`）；日志 `server_forge.log` / `client_matrix.log`。
- 矩阵模组（`run-test/mods`，不入库）：MouseTweaks、GuiScaleKeys、TagTooltips、MacroKeybinds、DayCount、CoordinatesDisplay + BoxLib，另 4 个 demo。
- 游戏 mojmap jar：`run-test/.puzzle/game/minecraft-1.21.1-mojmap.jar`；Forge 参考件：`.puzzle-cache/forge-ref/`（sources / eventbus-6.2.31 / fmlcore / forgespi / javafml）。

### 历史环境记录（更早 macOS / 旧 Windows 机，仅供参考）

- JDK：本机 `/Library/Java/JavaVirtualMachines/jdk-21.jdk` 可用；`build.sh` 默认优先 JDK 21。命令：
  ```
  JAVA_HOME=/Library/Java/JavaVirtualMachines/jdk-21.jdk/Contents/Home ./build.sh
  ```
  也可回退到 `jdk-26.jdk`，但验证请尽量用 21。
- **Windows（Git Bash / MSYS2 / Cygwin）**：`build.sh` / `puzzle` / `check.sh` / `pdt` 已跨平台，
  平台差异集中在 `tools/shell/portable.sh`：classpath 分隔符（`;` vs `:`）、`cygpath` 路径转换、
  大 classpath 走 `@argfile` 绕开 Windows 32KB 命令行上限、libraries 多版本按版本 json 精确取库。
  PowerShell 里的等价调用：
  ```
  & 'C:\Program Files\Git\bin\bash.exe' -lc 'cd /d/dev/Project/SodiumMC/Puzzle && \
      PUZZLE_JAVA_HOME=/d/dev/Runtime/Lang/Java/Temurin/21 \
      PUZZLE_META="/d/MC/plain craft launcher 2/3_XG_PCL_long" \
      PUZZLE_VERSION_JSON="/d/MC/plain craft launcher 2/3_XG_PCL_long/versions/1.21.1-Fabric 0.19.2/1.21.1-Fabric 0.19.2.json" \
      ./build.sh'
  ```
  `PUZZLE_VERSION_JSON` 仅在 meta 下存在多个版本时需要（不指定时按 artifact 取最高版本，可能命中过新的库）。
  当前 Windows 开发机（2026-12-17 实测）：`PUZZLE_JAVA_HOME=/d/dev/Runtime/Lang/Java/Temurin/21`、
  `PUZZLE_META="/d/MC/plain craft launcher 2/3_XG_PCL_long"`、Go 在 `D:\dev\Runtime\Lang\Go\bin`；
  不确定环境先跑 `./pdt doctor`（JSON 用 `--json`），会逐项检查 JDK 21/Go/Python/bash/git/游戏 jar/日志发现。
  缺少去混淆 jar 时用（参数与 `./puzzle` 一致，只会准备并缓存，不启动游戏）：
  ```
  ./puzzle --target server --game-dir run-test --version-json "<版本 json>" --client-jar "<client jar>" \
      --libraries-dir "<meta>/libraries" --assets-dir "<meta>/assets" --prepare-only --accept-eula
  ```
- 构建：`./build.sh` → 产出 `build/puzzle.jar`、`puzzle.jar`（启动器）、`plus-shim.jar`；**`build.sh` 会先 `rm -rf build`**，RIR 的 `build/reference` 会被清（RIR 相关不要与 build 并发）。构建需要 Mojmap jar：`/Users/e4mc/Library/Application Support/ModrinthApp/meta/.puzzle/game/minecraft-1.21.1-mojmap.jar`（已缓存；缺失时构建脚本会跳过部分 shim 并有回退逻辑）。
- 真机 devkit（关键验证手段，**必须串行**）：
  ```
  python3 tools/devkit/run.py tools/devkit/scripts/items-probe.txt --save "新的世界" --timeout 420
  ```
  - 实例 mods：`/Users/e4mc/Library/Application Support/ModrinthApp/meta/versions/1.21.1-puzzle/mods`（123 jar，只读，禁止改）。
  - 游戏输出：`/tmp/puzzle-devkit/session.log`；devkit 启动日志：`/tmp/devkit-rNN.log`。存档在 `/tmp/puzzle-devkit/game/saves/`（首次会从实例 saves 复制 `新的世界`）。
  - `run.py` 会自动写 `options.txt`（关声音、fov 0、渲染距离 6 等）；结束看 `[devkit] PASS/FAIL`。
  - 追加 JVM 参数：`JAVA_TOOL_OPTIONS="..."`；常用：`-Dpuzzle.packs.data=true`（让服务端/WorldLoader 的 PackRepository 包含 mod 的 `data/`，否则 OPAC/BOP 等数据包内容缺失）。
  - **并行/残留进程禁忌**：devkit 共享 `/tmp/puzzle-devkit` 与 `session.log`。启动前先 `pkill -f "tools/devkit/run.py"` + `pkill -f "Dpuzzle.home=/Users/e4mc/Documents/Puzzle"`。
- devkit 脚本命令（`neoforge-shim/.../client/gui/DevKitDriver.java`）：
  `wait_player`、`wait N`、`log <msg>`、`open_creative`、`close`、`page prev|next`、`tab <filter>`（**已知失效**：缺 `net.neoforged.neoforge.client.gui.CreativeTabsScreenPage`，`NoClassDefFoundError`）、`pick <itemId>`、`creative`、`place <itemId>`、`use`、`setblock <blockId>`、`click <button label>`（需当前有界面）、`chat <msg>`、`screenshot <name>`、`quit`。
  - 不要用 AutoPuzzle 的 `%` 命令做 devkit 脚本（结束会 `System.exit`）。
  - `quit` 偶发 spark 关闭触发 SIGSEGV，退出码 134；功能已 PASS 时属已知无害。
- 其它工具：`tools/autopuzzle`（游戏内 `%` 自然语言测试代理，`tools/AUTO_PUZZLE.md`）、`tools/reference_check.py`（RIR，需 `reference/reference.json` + 语料）、`tools/mod_matrix.py`（Modrinth 矩阵/语料）、`tools/pdt-go/`（Go 版 PDT，`pdt` wrapper 自动增量构建，见 `docs/PDT.md`；支持 `doctor`、多类型日志 `issues`、项目级 `audit`、`missing --prefix/--json`、`matrix --mods/--game-dir`、`status --json`、跨平台 `pick`）、`tools/compat_scan.py`、`tools/missing_apis.py`、`tools/fetch_mods.py`、`tools/pick_mods.py`。
- **matrix 语料已清理**：`matrix/`、`run-test/`、`logs/`、`dist/`、`build/` 不入库。`./pdt issues` 已可用：未指定日志时会扫描 `matrix/packs/*/{server,client}.log`、`run-*/logs/latest.log`、`logs/latest.log`，并写回 `matrix/issues.{json,md}`；无日志时输出 0 条不报错。`./pdt matrix --mods run-mixed/mods --game-dir run-mixed` 可直接复用现有整合包，无需重建 `matrix/mods`；`./pdt missing` 会自动回退 `run-mixed/mods`。RIR 矩阵回归仍需按需重建语料（联网用 `tools/mod_matrix.py` 等）。

## 3. 调试开关（系统属性，用 `JAVA_TOOL_OPTIONS` 传入）

- `-Dpuzzle.debug.events=true`：事件监听器异常打印完整栈 + 事件总线 subscribe 日志（`EventBus.java:66-70`）。
- `-Dpuzzle.debug.mixin=true` / `-Dpuzzle.debug.mixin.configs=true`：mixin 注入/配置日志。
- `-Dpuzzle.debug.graft=<SimpleClassName>`：把 graft 后的类 dump 到 `/tmp/graft-<Class>.class`。
- `-Dpuzzle.debug.classsource=true` + `-Dpuzzle.debug.classsource.match=<prefix>`：打印某前缀类的来源（`GameClassLoader`）。
- `-Dpuzzle.debug.modlist`：打印 mod 列表发布日志。
- `-Dpuzzle.packs.data=true`：服务端/WorldLoader 启用 mod 数据包（`JarPackResources.includeData`）。
- `-Xlog:class+init=info:stdout`：看 enum 类初始化顺序（排查枚举扩展时序）。
- 组合示例：`JAVA_TOOL_OPTIONS="-Dpuzzle.packs.data=true -Dpuzzle.debug.events=true" python3 tools/devkit/run.py ...`

## 4. 架构速查（详见 `docs/ARCHITECTURE.md`、`README.md`）

- 两阶段：`dev.puzzle.launch.Launch`（选 JDK、mappings、deobf、构造 Plan、spawn 游戏 JVM）→ `dev.puzzle.boot.Bootstrap`（GameClassLoader、mod 发现、mixin、client/server 入口 → `net.minecraft.client.main.Main` / `net.minecraft.server.Main`）。
- `GameClassLoader`（`src/main/java/dev/puzzle/boot/GameClassLoader.java`）：`net.fabricmc.fabric.*`、`net.neoforged.*`、`dev.architectury.placeholder.*`、`dev.puzzle.bridge.*` 以及 `localClasses`（mod/库/合并 jar 暴露的类）child-first；其余父优先；`rawClassBytes` 会过 `compatTransformer`（`CompatPatches` 全部 ASM 补丁）。
- `compat/`：大量 `*Compat` 类；新增兼容优先写 `XxxCompat` 并在 `CompatPatches` 注册（注意 `PatchTransformer` 签名与 `GameClassLoader` 调用方式；`KeyBindingCompat` 等是模板）。`shim` 目录：`neoforge-shim/`（NeoForge API 模拟）、`fabric-api-shim/`（Fabric API 子集）、`plus-shim/`。
- 加载流程：`adapter/`（Fabric/NeoForge/Forge/native）解析 → `ModDescriptor`/`ModResolver`/`Plan`（`boot/plan/`）→ `ModLoaderImpl` 分发入口、事件；`api/EventBus` 为自有总线，`neoforge-shim` 提供 `IEventBus`/`NeoForge.EVENT_BUS` 兼容层。
- 注册表/生命周期：`RegistryBootstrapCompat` 钩 `BuiltInRegistries.bootStrap()`（头：`onBootStrapStart` → 枚举扩展；尾：`onBootStrapEnd` → `ModBootstrap.runIfPending` 等）；事件桥（`*Bridge`）把 NeoForge 事件发到各 mod bus 与 `NeoForge.EVENT_BUS`。
- Mixin：`mixin/`（`MixinEngine`、`PuzzleMixinService`、`MixinInterfaceInjection`、`MixinAccessorInjection`）——真实 Mixin 默认关闭（refmap 动态名限制），兼容主要靠 ASM 补丁；`MixinInterfaceInjection` 会把 mixin 的接口/字段/方法 graft 到目标类（如 `MinecraftServer` 的 `IOpenPACMinecraftServer`、`IMinecraftServer` 等）。
- 控件/图形：`GuiHeightsCompat`、`BlockColorsCompat`、`ParticleEngineCompat`、`RenderTargetStencilCompat`、`KeyBindingCompat`、`GuiLayersCompat`、`ClientRegistrationDriver`（统一 post 客户端注册事件）、`LifecycleEventDriver`（生命周期事件；客户端 `FMLLoadCompleteEvent` 延后到 `postClientSetup` 末尾）。
- 数据包/资源包：`PuzzleModPacks`（client 自动把 mod jar 作为资源包；`-Dpuzzle.packs.data=true` 时才包含 `data/`）；`JarPackResources`（`serves` 过滤）。
- 枚举扩展：`EnumExtensionLoader`（NeoForge `IExtensibleEnum`；`applyEntry` 调 `IExtensibleEnum.createEnum`；刷新 `MobCategory`/`Rarity` 缓存；Rarity `id` 修正）。
- 存档/映射/AT/AW：`AccessWidener`（可递归嵌套 jar，支持 `*.accesswidener` 与 `META-INF/accesstransformer.cfg`，见 `src/main/resources/dev/puzzle/aw/neoforge.accesstransformer.cfg`）；`MinecraftInstall` 解析固定布局；`tools/scl_launch.py` 是 SCL 启动封装。
- Ingredient 兼容层：`ItemCodecCompat`（运行时 patch vanilla `Ingredient`/`Value` 类）+ `IngredientBridge`（反射读取 vanilla 私有字段、构建自定义 ingredient、生成 codec/stream codec）；`FluidIngredient` 家族直接实现 NeoForge 侧抽象；注册通过 `NeoForgeMod` + `NeoForgeRegistries` + `DeferredHolder` 完成。

## 5. 当前未决问题（按优先级）

> **2026-12-18 晚 · Forge 分支当前未决（批次5 之后）**：
> 1. **交互事件取消结果：已决定维持布尔取消 + 固定 `FAIL`，不接 `cancellationResult` 三态映射（当前决策）**：`EntityInteract` / `EntityInteractSpecific` / `LeftClickBlock` 桥接返回 `isCanceled()`，取消时返回 `InteractionResult.FAIL`。决策理由：① 仓内两套已验证 ASM 包络（`FrameSafeWriter` COMPUTE_FRAMES、`ClassWriter(0)` + `F_SAME`）都不接纳新局部，动态 `cancellationResult` 必须保留 invoke 结果引用、需要新局部，实测在 COMPUTE_FRAMES 下抛 `NegativeArraySizeException`，仓内也无第二个可验证的对象动态返回补丁可参考；② 与既有 `RightClickItem/RightClickBlock` 固定失败口径一致；③ 遵循「真实模组报错触发、不做预防性大而全」——矩阵 Forge jar 无监听器使用 `cancellationResult`，当前行为等价。后续若有真实模组依赖自定义取消结果，再单做带显式帧/新局部的 writer 方案并经真实类加载校验。
> 2. **仍类形状、未接触发点**：`RightClickEmpty`、`AttachCapabilitiesEvent`、`BlockEvent.EntityPlaceEvent` / `EntityMultiPlaceEvent`；`RenderGuiOverlayEvent`、`RenderLevelStageEvent`、`RegisterClientCommandsEvent` 未接桥。
> 3. **整块空白**：Capability / 网络（`SimpleChannel`）/ 流体 / 物品处理（`IItemHandler` 等）。
> 4. **进服场景未覆盖**：离屏客户端不进世界、专用服务端无玩家；`PlayerTickEvent`、真实交互、方块放置、创造标签页刷新等需联机/进世界环境补测。
> 5. **fork 推送阻塞**：`github.com:443` 空回复/TLS 失败，批次5 提交 `e2b2c37` 仅在本地，待网络恢复后补推 `origin forge-compat-1.21.1`。
> 完整缺口清单与备注见 `docs/FORGE_COMPAT.md` §7。

> **2026-12-16 进展（Windows 服务端，26 mod「航空学」整合包）**：连续复验推进后，全部 26 个模组初始化失败已清零、无 `event listener failed`、无方块注册失败，`Loaded 1290 recipes` / `Done`。主要修复：按平台伪装的 TCCL（`PlatformContextClassLoader`）；FramedBlocks 兼容（`BlockStateBase` 状态缓存接口 graft、`PoweredRailBlock(Properties, boolean)`、铁轨构造器默认状态抽成可覆写钩子、`StairBlock` 的 `WATERLOGGED` 用 `trySetValue`）；mixin 引擎默认关闭时在游戏类加载器内提前实例化 ModernFix 的 mixin 插件并补 `TracingPrintStream` shim。Create 序列装配空 ingredient 崩溃在服务端路径始终未复现（仅客户端 devkit 出现过），后续仍需客户端侧验证。

1. **[已解决] 带 `-Dpuzzle.packs.data=true` 时世界加载在数据包解析阶段 `IndexOutOfBoundsException`**
   - 根因：`SequencedRecipe.initFromSequencedAssembly` 对 Create 序列装配中的流体专用步骤执行 `NonNullList.set(0, ...)`，但该步骤 `getIngredients()` 为空。
   - 修复：`444720c` 新增 `CreateSequencedRecipeCompat`，把该 `NonNullList.set` 调用替换为 `NonNullListBridge.setOrAdd`（索引等于当前大小时追加占位 item ingredient）；`PuzzleCreateRecipeProbe`（`-Dpuzzle.debug.createRecipe=true` + `-Dpuzzle.debug.createRecipeJar=...`）验证 `precision_mechanism.json` 3 步 sequence 全部通过。
   - 复验：2026-12-17 晚 95-mod 服务端带 `-Dpuzzle.packs.data=true` 启动到 `Done (24.364s)`，无 `IndexOutOfBounds`、无 `event listener failed`/`subscriber failed`，`./pdt issues --min P1` 为 `P0=0 P1=0 P2=0`。
2. **[待复验] 其它 Round 21 遗留项**（这些在数据包路线稳定后继续）：
   - ~~`ItemBlockRenderTypes` 缺 `setRenderLayer(Block, ChunkRenderTypeSet)` 与 `getRenderLayers(BlockState)`；`ChunkRenderTypeSet` 缺 `isEmpty()`/`iterator()`~~ → 已解决：`NeoForgeVanillaMembersCompat.renderLayer()` 注入 `setRenderLayer` 重载与 `getRenderLayers(BlockState)`，`ChunkRenderTypeSet` 补 `isEmpty()`/`iterator()`（实现 `Iterable<RenderType>`）。
   - ~~`ClassCastException: FluidType cannot be cast to AeroFluidType`（aeronautics；2×）~~ → 已复验通过：2026-12-17 的 95-mod 包中 `client registration` 摘要正常、无 `RegisterClientExtensionsEvent failed`，aeronautics `registerClientExtensions` 的 `(AeroFluidType) LEVITITE_BLEND.getType()` 已正确返回子类实例。
   - railways `AccessorBlockEntityType.getValidBlocks()` NPE（`type` null）。
   - `PonderPlugin.registerTags` ISE（依赖事件/注册顺序）。
   - CCA `org/ladysnake/cca/api/v3/component/ComponentKey` NoClassDefFoundError（Create `DeployerFakePlayer`、DS `DragonEntity` 两个订阅者失败）——CCA 不在实例中，疑似多加载器 jar 的 Fabric 分支被加载。
   - 2× 空 `IllegalStateException` 监听失败（需 `-Dpuzzle.debug.events=true` 取栈定位）。
   - Aether `VanillaLeftTitleScreen` 写 `TitleScreen.logoRenderer` → `IllegalAccessError`。
   - OPAC 14 NPE + 1 chunkProtection NPE：根因链已修（`ModConfigSpec.correct`），需数据包可加载后复验。
   - `biomesoplenty:end_wilds` 等缺失 biome（需 `-Dpuzzle.packs.data=true` 下确认）。
3. **[流程] 本轮改动的真机回归**：2026-12-17 晚已完成 95-mod 数据包服务端回归（`Done (24.364s)`、listener/subscriber 0 失败）；后续改动仍需按“构建 → 串行验证 → PDT → 提交”流程执行。

## 6. 已知限制 / 硬约束（必须遵守）

- **禁止修改任何 mod jar**；也不要为了让测试通过去改用户实例里的 mods（只读）。兼容必须落在 `compat/`、shim、AW/AT、运行时桥接。
- 禁止删除/改掉 Apache-2.0 + WIP 头与 `LICENSE`/`NOTICE.md` 版权（OMS Work!）；历史版本许可说明见 `COMMERCIAL.md`。
- 不要并发跑 devkit（共享 `/tmp/puzzle-devkit` 与 `session.log`，并发会互相覆盖日志/抢存档锁 → 看似“卡标题/无输出”）。先清理残留进程再启动。
- 不要把 `build/`、`run-test/`、`logs/`、`dist/`、`matrix/` 提交进 git（`.gitignore` 已覆盖大部分；`puzzle.jar`/`plus-shim.jar` 也在 gitignore）。
- `matrix/`、`run-*/logs/` 等为生成物不入库；临时测试文件在 `/tmp`（如 `/tmp/patch-test`、`/tmp/logo/`、`/tmp/puzzle-devkit/session.log`），不在仓库内。
- 用户偏好：少烧额度、批量修一批再跑一次验证、每步汇报；界面/结果要诚实（WIP 声明）。

## 7. 关键文件 / 目录索引

- `README.md`、`docs/HANDOVER.md`（本文档）、`docs/ARCHITECTURE.md`、`docs/MATRIX.md`、`docs/PROGRESS.md`、`docs/ROADMAP.md`、`docs/COMPATIBILITY.md`、`docs/PDT.md`、`docs/SCL.md`、`docs/media/fonts/*`。
- Forge 长尾：`docs/FORGE_COMPAT.md`、`docs/LOADER_FEATURES.md`、`docs/LONGTAIL_PLAN.md`、`docs/LONGTAIL_FORGE_W0.md`、`docs/LONGTAIL_NONFORGE_ISOLATION.md`、`docs/longtail/*-evidence.md`。
- 入口：`src/main/java/dev/puzzle/launch/Launch.java`、`src/main/java/dev/puzzle/boot/{Bootstrap,GameClassLoader,ModLoaderImpl,ModBootstrap,EnumExtensionLoader}.java`、`src/main/java/dev/puzzle/boot/plan/*`。
- 平台适配：`src/main/java/dev/puzzle/adapter/{fabric,neoforge,forge,nativeformat}/*`。
- 补丁/桥：`src/main/java/dev/puzzle/compat/*`（`CompatPatches.java` 集中注册；本轮涉及 `ItemCodecCompat`、`NeoForgeVanillaMembersCompat`、`StaticAccessorBridge`）、`neoforge-shim/src/**`、`fabric-api-shim/src/**`、`plus-shim/src/**`。
- ingredient 相关重点：
  - `neoforge-shim/src/net/neoforged/neoforge/common/crafting/`（物品 ingredient 实现 + `IngredientBridge`）
  - `neoforge-shim/src/net/neoforged/neoforge/fluids/crafting/`（流体 ingredient 实现）
  - `neoforge-shim/src/net/neoforged/neoforge/common/NeoForgeMod.java`（内置类型注册）
  - `neoforge-shim/src/net/neoforged/neoforge/registries/NeoForgeRegistries.java`、`DeferredHolder.java`
  - `neoforge-shim/src/dev/puzzle/bridge/NonNullListBridge.java` + `src/main/java/dev/puzzle/compat/NeoForgeVanillaMembersCompat.java`
- **Forge 兼容层重点（当前主线）**：
  - `forge-shim/src/net/minecraftforge/**`：`eventbus.api`（`Event`/`IEventBus`/`EventPriority`/`SubscribeEvent`）、`eventbus.EventBus`、`fml`（`@Mod`/`ModContainer`/`ModList`/生命周期/`ForgeLifecycleDriver`）、`registries`、`impl/ForgeEvents` 桥、`client.event.*`、`event.*`。
  - `src/main/java/dev/puzzle/compat/`：运行时 ASM 补丁集中登记在 `CompatPatches.stages`；上游 PR #15 已用 `EventBridgeRules`（`kernel/patch/eventbridge/`）取代 `ForgePlayInteractCompat` / `ForgePlayLeftClickCompat` / `ForgePlayRightClickEmptyCompat` / `ForgeXpEventCompat` 并删除这四个旧类——**不要重新带回引用**；Forge 长尾新增最小共享挂点 `AttachmentNbtHookCompat` / `ConfigPhaseCompat` / `BoxLibClientCompat`。已验证可用的对象返回补丁参考 `PlayerInteractEventCompat`（`ClassWriter(0)` + `F_SAME` 帧，不新增局部）。
  - 参考件缓存：`.puzzle-cache/forge-ref/`（forge sources / eventbus / fmlcore / forgespi / javafml）；游戏 mojmap jar：`run-test/.puzzle/game/minecraft-1.21.1-mojmap.jar`。
- 构建/启动：`build.sh`、`puzzle`、`pdt`+`tools/pdt-go/`、`check.sh`。
- 测试/工具：`tools/devkit/{run.py,scripts/*}`、`tools/autopuzzle/*`、`tools/reference_check.py`、`tools/mod_matrix.py`、`tools/compat_scan.py`、`tools/missing_apis.py`。

## 8. 上手建议（前三步）

1. **先确认构建与基线**：`JAVA_HOME=/Library/Java/JavaVirtualMachines/jdk-21.jdk/Contents/Home ./build.sh`（EXIT=0）；串行跑无数据包 devkit 冒烟确认 Round 21 基线未回归，再跑 `JAVA_TOOL_OPTIONS="-Dpuzzle.packs.data=true"` 复现当前世界加载崩溃并抓完整栈。
2. **优先解决 §5 第 1 项 Create 序列装配空 ingredient**：围绕 `SequencedAssemblyRecipeSerializer` → `SequencedRecipe.initFromSequencedAssembly` → `ProcessingRecipeParams.CODEC`（`Codec.either(SIZED_FLUID_INGREDIENT, Ingredient.CODEC)`）加日志/单测定位；修复后确认数据包能完整加载、Create 配方错误日志大幅减少。
3. **再按 §5 清单逐项处理**：ItemBlockRenderTypes/ChunkRenderTypeSet、AeroFluidType CCE、railways、Ponder、CCA ComponentKey、空 ISE 等；每批修完 `./build.sh` → 串行 devkit → 汇总 `[Puzzle] event listener failed`/`subscriber failed` → 确认无回退再提交；提交前 `git diff` 检查 WIP/版权头。

## 9. 交接检查清单

- [ ] 阅读 §5，确认当前最高阻塞仍是 Create 序列装配空 ingredient（或已被后续提交解决）。
- [ ] `JAVA_HOME=/Library/Java/JavaVirtualMachines/jdk-21.jdk/Contents/Home ./build.sh` EXIT=0；Windows 用 §2 的 `PUZZLE_JAVA_HOME`，并先跑 `./pdt doctor` 确认环境。
- [ ] devkit 串行复跑：无数据包基线 + `-Dpuzzle.packs.data=true`，记录 listener/subscriber 失败数量与 place/世界加载结果。
- [ ] `git status` 干净；`docs/HANDOVER.md`、shim、compat、Logo/README 均已随提交推送。
- [ ] 接手者知晓：网络/推送状态以 `git status -sb` 和远端为准；matrix 语料不在库中、PDT 可直接扫描现有日志（多类型日志/详细 detail）且 `check.sh` 已接入 `pdt audit` 与最新日志 `pdt issues --fail-on P0` 门禁；devkit 并发禁忌；`-Dpuzzle.packs.data=true` 的作用；禁止修改 mod jar。
- [ ] 当前 Windows 已知环境问题：`tools/reference_check.py` 已做跨平台改造（bash/JDK 发现、Windows 进程组/`taskkill`/进程树挂起恢复、自测通过，jar 体积阈值调至 3072 KB），`./check.sh --only integrity` 在 Windows 已能跑通 build/audit/PDT/RIR；`tools/devkit/run.py` 及 `reference_check.py` 中仍有少量旧测试夹具路径假设，全量 `check.sh` 场景尚未在 Windows 全跑。

## 10. 2026-12-16 客户端离屏冒烟更新

- 客户端 `ClientInit.run()` 已从 `EntityRenderers.<clinit>` 改为注入 `Minecraft.<init>` 初始资源重载前；离屏模式由 `-Dpuzzle.offscreen=true`（`OffscreenWindowCompat`）隐藏窗口。
- 本轮新增兼容：`AccessWidener` 去重与 `extendable/mutable` 语义补全；`ModelRotationCompat`（新版 rotation 格式 + 任意单轴角度）；`ReloadListenerContextCompat` + `ContextAwareReloadListener`；`ModelProperty` / `ModelData` / `SimpleModelState` / `ConcatenatedListView`。
- 基线：服务端 mixed11 `Done (34.544s)`、`P0=0 P1=0 P2=169`、`./pdt audit` problems 0；客户端 `puzzle-client9.log` 离屏启动到标题界面并截图。
- 下一步：先查 Veil 自定义注册表与 `veil:camera` buffer 缺失，再处理 `ItemBlockRenderTypes.setRenderLayer`、`KeyMapping` 构造器、HBM `RenderStateShard` 访问、Aero `FluidType` 强转等客户端事件异常。

## 11. 2026-12-17 PDT 通用化与最新基线

> 相关提交：`056c140`（客户端兼容收尾）、`d88e56a`（PDT 问题聚合与门禁）、`09f15a8`（PDT 项目级通用化），均已推送 `SodiumMC/Minecraft-Puzzle` `main`。

- **PDT 升级到 1.1.0**（统一入口仍为 `./pdt`，Go 源码 `tools/pdt-go/`，详见 `docs/PDT.md`）：
  - `pdt doctor [--json]`：Puzzle 开发环境预检——仓库入口、Go/gofmt、JDK 21/javac（兼容 Git Bash 的 `/d/...` 路径）、Python 3、bash/git、build/puzzle.jar+plus-shim.jar、mojmap jar、vendored libs、run 目录、日志发现；每项给出 PASS/WARN/FAIL、版本/路径和修复 hint。当前 Windows 用 `PUZZLE_JAVA_HOME=/d/dev/Runtime/Lang/Java/Temurin/21` 实测 12 项 PASS；不设置时能指出默认 Java 17 不满足要求。
  - `pdt issues`：自动识别日志类型并输出详细定位——
    - Minecraft 服务端/客户端日志（原有 P0/P1/P2 规则保留，新增 `detail` 与 `first_seen` 列、side/mod 归属）；
    - Minecraft crash report：P0 `CrashReport`，带 Description + 异常 + 首个 `at` 栈帧，另抓 Mixin apply failed；
    - Java 异常/堆栈：P1 `JavaException`，带顶层栈帧，`NoClassDefFoundError` 等仍归 P0 `LinkageError` 并带栈帧；
    - javac 错误：P0 `CompileError`，消息含 `文件:行`，detail 带源码/symbol/location；Go 编译/vet：P0 `GoCompileError`，带 `文件:行:列`；
    - Python traceback：P1 `PythonTraceback`，消息为异常行，detail 带最后 `File ..., line N, in fn`（已用于定位 `reference_check.py` 的 `os.setsid` 问题）；
    - shell 报错：P1 `ShellError`，带 `file: line N`；
    - `--log -` 读 stdin；`--fail-on` 按全部检测结果判断（不受 `--min` 影响）；显式 `--log/--dir` 不存在或目录无日志时直接报错，不再静默回退；自动发现新增 `matrix/packs/*/crash-reports/*.txt`、`run-*/crash-reports/*.txt`、`build/*.log`。
    - 当前实跑 `run-mixed/logs/latest.log`：`P0=0 P1=3 P2=194 (66 unique)`；P1 为 2 条 `Invalid path''` 噪音和 1 条 Veil `necromancer/skinned_mesh` shader 编译错误。
  - `pdt audit [--json]`：除原有 compat 检查（重复注册/无源/未引用，均带 `文件:行`）外，新增 Go `gofmt`/`go vet`、shell `bash -n`、Python `ast.parse`、脚本失效 `tools/...` 引用检查（已修 `tools/package.py` 中 `tools/pdt.py`）；输出 `matrix/audit.{md,json}`。当前实测 `problems: 0`（235 个文件）。
  - `pdt missing [--prefix ...] [--game-jar ...] [--json]`：默认前缀扩为 NeoForge/Forge/Architectury/ComputerCraft/Fabric API/Sponge；输出 jar/class 扫描统计与不可读 jar 告警；矩阵目录缺失回退 `run-mixed/mods`。当前 44 jar / 16850 class，默认前缀下 681 个缺失 API 类。
  - `pdt matrix --mods DIR --game-dir DIR`：`--mods` 对具体 loader 均生效；启动前用 zip 校验 jar，坏 jar 列出文件名+原因并计入结果 `invalid_jars`；结果带 `log` 路径；修复只打印一条失败项的 bug。
  - `pdt pick`：跨平台自动发现 Modrinth/Prism/MultiMC/CurseForge/`.minecraft` 模组池，支持 `PUZZLE_MOD_POOLS`、`--pool`、`--platform`，输出 scanned/candidates/skipped 统计与明确报错。
  - `pdt status [--json]`：汇总双端矩阵、问题唯一条数与 P0/P1/P2 事件、最近 audit、缺失 API 数、发布包大小、最新日志路径与时间。
  - `pdt package`：Go PDT 二进制构建失败改为致命错误并带路径；`check.sh` 的 PDT 门禁只跑最新日志（`matrix/packs/*/{server,client}.log`、`run-*/logs/latest.log`、`logs/latest.log` 中 mtime 最新者），避免旧 `run-test` 基线误伤。
- **最新客户端基线**：`puzzle-client19.log` 离屏启动进入标题界面（`run-mixed/screenshots/2026-12-17_12.08.27.png`），`event listener failed` 0 条、`must have an associated BlockItem` 0 条、9 个 shader 注册。
- **验证记录（2026-12-17）**：`go build`/`go vet` 通过；`./pdt audit` 0 problems；`./pdt doctor`（带 Temurin 21）全 PASS；`./pdt issues` 对 Minecraft 日志与合成的编译错误/Python traceback/crash report/Java 异常日志均正确分类并带定位；`./pdt missing --json`、`./pdt status --json`、`./pdt pick --pool run-mixed`、坏 jar 的 `./pdt matrix` 校验均通过。
- **未决环境问题**：`tools/reference_check.py` 在 Windows 上仍因 `os.setsid` 失败，导致完整 `./check.sh` 在 RIR 阶段退出 1（build/audit/PDT 门禁在此之前均通过）；这是 Windows 跨平台兼容待修项，不属于 PDT。

## 12. 2026-12-17 下午客户端 P1 清零与 Windows 验证链路

- **Windows 验证链路**：`tools/reference_check.py` 增加 Windows/POSIX 兼容（Git Bash 路径规范化、`PUZZLE_JAVA_HOME`/`JAVA_HOME` 与 bash 发现、`CREATE_NEW_PROCESS_GROUP`/`taskkill /T /F`、通过 `NtSuspendProcess` 挂起/恢复整棵进程树、`jstack.exe`/`tasklist`、跨平台挂起自测），`HEAVY` jar 体积阈值 2048→3072 KB（客户端兼容类增长）。`python tools/reference_check.py --self-test-suspend` 全 PASS，`./check.sh --only integrity` 在 Windows 跑通（build、PDT audit、PDT issues 门禁、RIR `integrity: PASS`）。
- **客户端兼容修复**：
  - `GlShaderSourceCompat` + `GlShaderSourceFix`：对 `GlStateManager.glShaderSource` 做 ASM 钩子，仅当 GLSL 声明 `uniform uint` 且与 `gl_InstanceID` 相乘时把实例 ID 转成 `uint(...)`（老驱动严格 GLSL 规则），消除 Veil `necromancer/skinned_mesh` 着色器编译失败。
  - `FileUtilCompat`：空路径 `FileUtil.decomposePath("")` 直接返回成功空段列表，修复 `PathPackResources`、`VanillaPackResources` 及 Moonlight 同类路径枚举在 `listResources("", ...)` 时刷 `Invalid path ''` 并漏列资源的问题。
- **后续客户端/工具小修（2026-12-17）**：
  - `c3f4814`：`ChunkRenderTypeSet` 实现 `Iterable<RenderType>` 并补 `iterator()`，支持直接 foreach。
  - `2dc6b1c`：`NeoForgeVanillaMembersCompat.renderLayer()` 注入 `ItemBlockRenderTypes.getRenderLayers(BlockState)`，桥接返回 `ChunkRenderTypeSet`。
  - `31e6f3b`：`tools/devkit/run.py` 跨平台化（`PUZZLE_META`/`PUZZLE_INSTANCE`/`PUZZLE_DEVKIT_HOME`、平台默认路径、Windows Git Bash 启动、透传 version/client/libraries/assets 参数）。
  - `a65e5a4`：Veil 着色器兼容、`FileUtil.decomposePath("")` 空路径修复、`reference_check.py` Windows 跨平台与 jar 阈值 3072 KB。
  - Aero `FluidType cannot be cast to AeroFluidType`：当前 95-mod 包复验 `client registration` 摘要正常、无 `RegisterClientExtensionsEvent failed`，`registerClientExtensions` 强转已通过，记录在 §5。
- **Create 序列装配修复（2026-12-17 晚）**：
  - `444720c`：`CreateSequencedRecipeCompat` 将 `SequencedRecipe.initFromSequencedAssembly` 的 `NonNullList.set` 替换为 `NonNullListBridge.setOrAdd`，支持流体专用步骤补占位物品 ingredient。
  - `1f8c346`：清理 Create 兼容相关文件冗余注释。
  - 配方探针：`precision_mechanism.json` 3 个 sequence 全部 `PASS`；服务端 95-mod 带 `-Dpuzzle.packs.data=true` 到 `Done (24.364s)`，`P0=0 P1=0 P2=0`。
- **最新客户端基线（2026-12-17 16:06）**：`run-mixed/screenshots/2026-12-17_16.06.18.png`，离屏启动进入标题界面并正常退出（exit 0）；`./pdt issues --log run-mixed/logs/latest.log --min P1` 输出 `P0=0 P1=0 P2=0 (issues=0)`；日志无 `Failed to create shader`、无 `Invalid path ''`。
- 仍待处理项：外网版本检查超时（偶发，非启动阻断）；Xaero 在线版本检查在部分运行中出现 `BadPaddingException`（外部网络响应/解密问题，未计入 P1）；§5 的 railways `getValidBlocks` NPE、Ponder `registerTags` ISE、CCA `ComponentKey`、空 `IllegalStateException`、Aether `TitleScreen.logoRenderer`、OPAC/chunkProtection NPE 等数据包/专项实例复验项。

## 13. 2026-12-18 客户端真正进入世界（95-mod 混合包）

> 相关提交（均已推送到 `SodiumMC/Minecraft-Puzzle` `main`）：`a61389c`、`c556041`、`c004e05`、`d063acb`、`18122e5`、`33bb294`、`caaf0da`、`2bb89d2`。

- **加载界面卡住根因**：`FileUtilCompat` 插入的 `DataResult.success` 是接口静态方法，但 ASM `MethodInsnNode` 的 `itf` 写成了 `false`（生成 `Methodref` 而非 `InterfaceMethodref`），Veil 扫描原版资源包时在 `FileUtil.decomposePath` 抛 `IncompatibleClassChangeError`；该异常被 Veil `CompositeReloadListener` 的 `CompletableFuture.allOf` 吞掉，`SimpleReloadInstance` 永远停在 `progress≈0.983`。改为 `itf=true` 后客户端资源重载正常完成（`done=true progress=1.0`）。
- **进世界发包失败**：`serverbound/clientbound update_recipes` 编码时抛 `IllegalStateException: Missing registry: neoforge:fluid_ingredient_types`。根因是 `NeoForgeRegistries` 的内置占位注册表只存在于独立实例中，没有进入 `BuiltInRegistries.REGISTRY`，`RegistryAccess` 查不到；修复为 `NewRegistryDriver.fire()` 先加载 `NeoForgeMod` 并把 `NeoForgeRegistries.builtinRegistries()` 一并交给 `NewRegistryEvent.fill()` 发布，启动日志显示 `new registries: 16 created [... neoforge:fluid_ingredient_types ...]`。
- **进世界后问题**：
  - HBM 客户端监听器访问 `Entity.level` / `blockPosition` 等报 `IllegalAccessError`：在 `neoforge.accesstransformer.cfg` 放开 `Entity.level`、`blockPosition`、`position`、`random` 及 `Player.hurtDir`，对齐 NeoForge。
  - Create 负载 `create:clientbound_chain_conveyor` / `create:server_speed` 已被 `NeoForgePayloads.handle` 处理，但 `ClientPacketListener.handleCustomPayload` 继续执行并误报 `Unknown custom packet payload`：`ClientPayloadBridge.handle` 返回是否已处理，`ClientPayloadCompat` 注入 `IFEQ` 跳过后续原版分发，并把吞掉的异常改为打印。
  - Create 负载处理实际抛 `NoSuchMethodError: IPayloadContext.enqueueWork(Runnable)` 期望 `CompletableFuture`：把 `IPayloadContext.enqueueWork` 及 `SimplePayloadContext` / `ServerPayloadContext` 返回类型改为 `CompletableFuture<Void>`。
- **devkit**：`DevKitDriver` 新增 `wait_screen <simpleName> [maxTicks]`（按 Screen 简单类名包含匹配，支持 `BackupConfirmScreen` 等确认界面等待后再 `click`）。
- **验证（最终 `puzzle-client-world11.log`）**：
  - quickplay 进入 `run-mixed/saves/world`，`wait_screen BackupConfirmScreen` 命中后点击 `I know what I'm doing!` 跳过备份确认，`Puzzle joined the game`、`wait_player ok`、`wait 300`，`world-client-entered` 后正常 `quit`。
  - 进世界后 `ERROR|Exception|failed|Unknown custom` 计数 **0**；全日志 `Unknown custom packet payload` 0、`payload handler failed` 0、`IllegalAccessError` 0、`Failed to encode packet` 0。
  - 截图 `run-mixed/screenshots/2026-12-18_11.51.42.png`：真实世界画面（夜晚森林，准星、快捷栏、生命/饥饿值、移动提示均渲染正常）。
  - 说明：`run-mixed/options.txt` 中 `onboardAccessibility:false` 是验证实例配置（生成物，不提交）。

## 14. 2026-12-18 自研 Mixin 引擎与 Fabric refmap 修复

> 相关提交（已推送到 `SodiumMC/Minecraft-Puzzle` `main`）：`8ffb3b7`、`c335842`、`56408e9`、`f38b099`、`f278e7d`。

- **MixinExtras 初始化与 @Local 兼容（`f278e7d`）**：`MixinEngine` 在首次 `Mixins.getConfigs()` 前创建 transformer、绑定活动 transformer，并通过游戏 loader 初始化 `MixinExtrasBootstrap`、刷新 `extensions.select(env)`；修复 BrewingStand `@WrapOperation`、SimpleResourceReload `@Redirect`、PersistentStateManager `@WrapOperation`。`FabricMixinSupport` 对纯描述符 refmap 选择器和列表元素也走 `mapDescriptor`，缓存版本升到 `46`。Minecraft 发布 jar 缺少大部分 LVT，新增 `LocalTableSynthesis`：Mixin 报 `Unable to find matching local` 时用 ASM 数据流重建局部变量表并重试；对原版目标的 `@Local(name=...)` 由 `LocalSugarCompat` 去掉名称过滤，改按回调类型/序号匹配（不处理 mod 目标类自身的 LVT 名称）。`DimensionDataStorageCompat` 从预 compat 移到 `DimensionDataStoragePostStage`，避免提前替换 `DataFixTypes.update` 导致 Fabric API 注入失败。清理了 `MixinEngine` 的 `skipBrokenPlugins`、`recreateTransformer`、`accessorFromFailure`、`loadWithFallback` 与 `MixinInterfaceStage.bindLabels`。
- **最新服务端验证（`puzzle-server-mixin32.log`）**：`Done (54.002s)!`，`EXIT=0`，隔离数由 12 降到 8：`lithium.mixins.json:alloc.nbt.CompoundTagMixin`、`lithium.mixins.json:alloc.nbt.CompoundTagMixin$Type`（与 C2ME 的 `@Redirect` 真实冲突）、`lithium.mixins.json:entity.collisions.unpushable_cramming.EntityMixin`、`lithium-neoforge.mixins.json:block.hopper.LevelMixin`、`lithium-neoforge.mixins.json:util.inventory_change_listening.ChestBlockEntityMixin`、`framedblocks.mixin.json:MixinHopperBlockEntity`（均依赖 NeoForge 补丁后的方法/调用点）、`sable-neoforge.mixins.json:entities_stick_sublevels.effects.LivingEntityMixin`（原版 1.21.1 `playBlockFallSound` 把 `BlockPos` 留在操作数栈上，没有局部变量槽）、`sable-neoforge.mixins.json:compatibility.create.frogports.FrogportBlockMixin`（Create `FrogportBlock` 的局部变量匹配仍失败）。

- **配置注册**：`LaunchPlanner` 遍历 `classpath.nested()`，读取嵌套 Fabric mod 的 `fabric.mod.json`，按客户端/服务端环境过滤后把 mixin 配置加入 `LaunchPlan`；`fabric-transfer-api-v1.mixins.json` 等嵌套配置已能生效。Fabric API 跳过开关改为 `puzzle.mixins.skipFabricApi`（默认 `false`）。
- **隔离与容错**：`MixinEngine` 按配置准备，单个 mixin 应用失败时通过 `findFailingMixin` / `quarantineMixin` 移除该 mixin 并重试，其余 mixin 继续应用；冲突类异常（如 `@Redirect` 优先级冲突、其他 mod 合并方法后注入点失效）不再拖垮整个类。`GameClassLoader` 将当前 loader 传给 `MixinTransformer` 与 `MixinInterfaceStage`。
- **接口 / accessor mixin**：`MixinInterfaceRegistry` 只把 accessor mixin（全部方法均为 `@Accessor`/`@Invoker`）自身接口加入贡献，普通接口 mixin 只贡献父接口；`MixinEngine.engineOn()` 时禁用旧的 `MixinAccessorInjection`、`MixinInterfaceInjection`、`MixinInterfaceStage` 预注入，避免双重应用和 `cannot overwrite method` / `ClassCircularityError`。
- **Fabric refmap 动态改写**：`FabricMixinSupport.rewriteRuntimeMixinSelectors` 在运行时解析 refmap 选择器；`shapePreserving` 仅在 `Lowner;` 前缀时剥离 owner，保留 `method_xxx(L...;)V` 完整描述符（修复 Architectury `LivingDeathInvoker` 的 `Invalid name: )V`）；`@Accessor`/`@Invoker` 先按目标类的 intermediary owner 映射，再回退全局映射及 owner+descriptor 查找（修复 Moonlight `PoiTypeAccessor` 的 `comp_815` 歧义）。改动 `FabricRemapper.PIPELINE_VERSION` 到 `45` 以刷新缓存的重映射 jar。
- **NeoForge shim**：`BaseFlowingFluid` 补回 `Properties.block(Supplier)` 保存、`block()` 与 `createLegacyBlock(FluidState)`，`Source`/`Flowing` 委托父类；修复 Aeronautics `LevititeBlendNeoForge` 的 `AbstractMethodError`。`FluidInteractionRegistry` 增加 `INTERACTIONS` 字段供 Create accessor 使用。
- **服务端 95-mod 验证（`puzzle-server-mixin18.log`，使用 `run-mixed-mods-noap` 43 jar，排除 Android ARM64 原生库补丁 `sable-android-patch.jar`）**：到达 `Done (27.861s)!`；`LivingDeathInvoker`、`PoiTypeAccessor` 等 accessor/refmap 失败已消失。剩余约 13 个 mixin 被单个隔离，主因是真实 mod 冲突（如 Sable 合并 `Entity.getInBlockState` 后 Lithium 的 `INVOKE_ASSIGN` 注入点失效、C2ME 与 Lithium 的 `@Redirect` 优先级冲突），属预期隔离而非引擎崩溃。
- **未决**：服务端 `Done` 后关闭阶段仍出现 Fabric API 模块版本/签名不一致（`AbstractNetworkAddon.<init>(GlobalReceiverRegistry, String)` 的 `NoSuchMethodError`、`ServerLifecycleEvents.BEFORE_SAVE` 的 `NoSuchFieldError`）；完整 95-mod 包在 Windows 上仍会被 `sable-android-patch.jar` 的 Android ARM64 原生库拖崩，属包内平台问题，未改动原始 mods 目录。
- **遗留待清理**：`MixinTransformer` 仍保留 `puzzle.debug.mixin*` 诊断开关（含 `puzzle.debug.mixin.stack` 堆栈输出）；原 `MixinEngine` 旧辅助方法已在 `f278e7d` 删除。

## 15. 2026-12-18 晚 关闭阶段崩溃与 NeoForge seam 补齐

> 相关提交（已推送到 `SodiumMC/Minecraft-Puzzle` `main`）：`6831adb`、`be2a7b4`。

- **任务 3：客户端离屏进世界（已完成）**：用 `run-mixed-mods-noap`（43 jar）跑 `--target client --quickPlaySingleplayer world`，devkit 依次 `wait_screen BackupConfirmScreen` → `click "I know what I'm doing!"` → `wait_player ok` → `wait 300` → `world-client-entered` → `quit`，截图 `run-mixed/screenshots/2026-12-18_19.54.20.png`（夜晚森林、准星/生命/快捷栏正常）。
- **任务 4：Fabric API 关闭阶段崩溃（`6831adb`，已验证）**：
  - 根因：`ClasspathBuilder` 把 `puzzle.jar` 里的 shim 放在 child classpath 前面，且 `GameClassLoader.localFirst` 对 `net.fabricmc.fabric.*` 直接 child-first，导致整个命名空间（包括真实模块类）被 shim 遮蔽，于是「真实 `ServerPlayNetworkAddon`/`AbstractChanneledNetworkAddon` + shim 的占位 `AbstractNetworkAddon`」混搭。`ServerPlayNetworkAddon` 构造时 `NoSuchMethodError: AbstractNetworkAddon.<init>(GlobalReceiverRegistry, String)`；真实 lifecycle 模块注入进 `MinecraftServer` 的保存路径按自己的描述符读 `ServerLifecycleEvents.BEFORE_SAVE`，shim 没有该字段 → 关闭时 `NoSuchFieldError`。
  - 修法：
    - `MixinEngine` 新增 `SHIMMED_MODULES`，跳过 `fabric-networking-api-v1` 的 `fabric-networking-api-v1.mixins.json` 与 `.client.mixins.json`（该模块的负载通路已由 shim 接管，不跳过会构造真实 addon 对象）。
    - shim 的 `ServerLifecycleEvents` 按真实模块描述符补齐 `BEFORE_SAVE`/`AFTER_SAVE`（`(MinecraftServer, boolean, boolean)`）、`START_DATA_PACK_RELOAD`（`(MinecraftServer, CloseableResourceManager)`）、`END_DATA_PACK_RELOAD` 参数类型改为 `CloseableResourceManager`，`SYNC_DATA_PACK_CONTENTS` 改为真实签名 `(ServerPlayer, boolean)`；字段与方法描述符必须与真实模块逐字节一致，否则真实 mixin 注入后按描述符解析会 `NoSuchMethodError`/`NoSuchFieldError`。
    - `FabricLifecycleHooks` 在真实 `fabric-lifecycle-events-v1.mixins.json` 已应用（`MixinEngine.isApplied`）时不再派发 lifecycle/tick 事件，避免真实模块与 shim 各触发一遍（监听器与 NeoForge 桥双跑）。
  - 验证：`puzzle-server-mixin34.log` `Done (38.069s)!` → `Stopping server` → `Saving worlds` → `EXIT=0`，无 `NoSuchMethodError`/`NoSuchFieldError`、无 `Exception stopping the server`。
- **任务 1：Sable 两个 mixin（一修一未通）**：
  - `sable-neoforge.mixins.json:compatibility.create.frogports.FrogportBlockMixin` **已修好**：其 `@Local(name="arg2")` 是「无参数元数据编译」产生的 javac 生成名，而 Create 的 `FrogportBlock.lambda$setPlacedBy$0` 里该参数叫 `be`。`LocalSugarCompat.strip` 现在对原版目标照旧剥名、对 mod 目标额外剥掉 `arg\d+` 形式的生成名（保留真实名如 `picked` 等，避免混装包继续 `mixin31` 时 Create 两个 mixin 反被剥坏）。`mixin36` 中该 mixin 已不再出现在隔离清单。
  - `sable-neoforge.mixins.json:entities_stick_sublevels.effects.LivingEntityMixin` **仍未通**：它要 `playBlockFallSound` 里有 NeoForge 补丁版的 `BlockPos standingPos` 局部（原版 1.21.1 把坐标留在操作数栈上）。已写 `LivingEntityFallSoundCompat`（把 `new BlockPos(III)` 结果 `ASTORE` 进新槽再 `ALOAD`，补 `standingPos` 的 LVT 条目），但 `mixin36` 里 compat 日志 `keeps its position` 未出现，说明该 compat 没有命中/未执行，待查（检查 `CompatPatches` 的接入、`LivingEntity` 是否在 compat 之前加载、`findBlockPosConstructor` 是否匹配；那次构建里 `localVariables == null` 已修）。
- **任务 2：NeoForge seam 补齐（`be2a7b4`，已编译进源码但尚未构建/未跑服务端验证）**：按 `refs/neoforge`（1.21.1 分支）补丁写：
  - `LevelMarkAndNotifyCompat`：给 `Level` 新增 `markAndNotifyBlock(BlockPos, LevelChunk, BlockState, BlockState, int, int)`，并把 `setBlock` 里对 `onBlockStateChange` 的调用点换成对 seam 的调用、由 seam 转发 `onBlockStateChange`（保证钩子只触发一次）。
  - `ContainerSetBlockStateCompat`：给 `ChestBlockEntity` 补 `setBlockState(BlockState)` 覆盖（只补 `ChestBlockEntity`，参考仓库里 `ShulkerBoxBlockEntity` 的补丁并不含该方法；NeoForge 在覆盖里做的 `invalidateCapabilities` 未实现，Puzzle 每次现查 capability）。
  - `LivingEntityFallSoundCompat` 见上。
  - 这三项目标是让 `lithium-neoforge.mixins.json:block.hopper.LevelMixin`（`markAndNotifyBlock`）、`lithium-neoforge.mixins.json:util.inventory_change_listening.ChestBlockEntityMixin`（`setBlockState`）与 Sable 的 `LivingEntityMixin` 可解析；其中前两项在 `mixin36`（尚未含 seam）仍被隔离。
- **当前隔离清单（`puzzle-server-mixin36.log`，Done (83.546s)! / Stopping server / EXIT=0，共 7 项，比 mixin32 的 8 项少 `FrogportBlockMixin`）**：
  - `lithium.mixins.json:alloc.nbt.CompoundTagMixin` 与 `...$Type`（与 c2me-opts-allocs 的 `@Redirect` 优先级冲突，1100 > 1000，属真实 mod 冲突）
  - `lithium.mixins.json:entity.collisions.unpushable_cramming.EntityMixin`（Sable 合并 `Entity.getInBlockState` 后 `INVOKE_ASSIGN` 失效，属真实 mod 冲突）
  - `lithium-neoforge.mixins.json:block.hopper.LevelMixin`（缺 `Level.markAndNotifyBlock`；seam 已在 `be2a7b4` 加入，待验证）
  - `lithium-neoforge.mixins.json:util.inventory_change_listening.ChestBlockEntityMixin`（缺 `ChestBlockEntity.setBlockState`；同上，待验证）
  - `framedblocks.mixin.json:MixinHopperBlockEntity`（`Container.setChanged` ordinal=1 不匹配，待查）
  - `sable-neoforge.mixins.json:entities_stick_sublevels.effects.LivingEntityMixin`（`standingPos` 局部，compat 未命中，待查）
- **构建与测试脚本**：`puzzle.jar` 最后成功构建于 `be2a7b4` 之前（含 `LivingEntityFallSoundCompat` 的 `localVariables == null` 修复，未含三个 seam 的最终状态——`LevelMarkAndNotifyCompat`/`ContainerSetBlockStateCompat` 与 `CompatPatches` 注册是提交前才写入的，下一次需重新构建后再跑 43-mod 服务端）；`run-mixin34.sh`（`timeout 330`，`( sleep 100; echo stop )` 自动关服）、`run-mixin35.sh`、`run-mixin36.sh`（`sleep 420`/`timeout 660`）均在 `C:\Users\Administrator\AppData\Local\Temp\`。
## 16. 2026-12-18 Forge API 层最小闭环（M4.1）与主类兼容修复

> 相关提交（已推送到 `Xmfjuejing-1145/Minecraft-Puzzle` `main`）：`16cdff0`（主类替换），随后为 Forge M4.1 提交。

- **主类兼容缺口**：NeoForge（及 Forge）合并版版本 json 的 `mainClass` 是 `cpw.mods.bootstraplauncher.BootstrapLauncher`，`Launch` 原先只替换 `net.fabricmc.` / `net.neoforged.` 前缀，导致 `NoSuchMethodError: JarMetadata.from(JarContents)`；现在 `cpw.mods.bootstraplauncher.` 与 `cpw.mods.modlauncher.` 也替换为 `net.minecraft.client.main.Main`，原始版本 json 直接可启动（客户端离屏到标题界面 tick 39，0 ERROR）。
- **Forge 适配器（`ForgeAdapter`）**：`mods.toml` 按 `[[header]]` 分块解析，读取 `modLoader`（只接受 javafml / lowcodefml）、`[[mods]]` 首个 `modId` / `version` / `displayName`、`[[dependencies.x]]`、`[[mixins]] config`；用 ASM 扫描 `@Mod`（`value` 匹配 modId）、`@Mod.EventBusSubscriber`（`modid` / `value` 是否全为 CLIENT / 普通订阅类）与 `@OnlyIn(Dist.CLIENT)`，分别映射为 `main` / `client` / `subscriber` / `subscriberClient` 入口点；无 `@Mod` 类时按嵌套 jar 容器（JarJar）处理，不报错。
- **Forge 50+ 无需重映射**：1.20.6 起 Forge 运行时直接使用 Mojmap，1.21.1 Forge 模组与 Puzzle 运行的游戏命名空间一致；已用 Forge 1.21.1-52.1.21 的 universal / eventbus 6.2.33 / fmlcore / javafmllanguage jar `javap` 核对签名。
- **`forge-shim/`（新增目录，随 fabric-api-shim 一起编译进 `build/puzzle.jar`）**：
  - `net.minecraftforge.eventbus.api`：`IEventBus`（与 Forge 6.2.33 同签名）、`Event` / `EventPriority` / `GenericEvent` / `@SubscribeEvent` / `IEventListener`；`net.minecraftforge.eventbus.EventBus` 为同步实现，`register(Object)` 反射扫 `@SubscribeEvent`，`registerStatic(Class)` 支持静态订阅类，`addListener(Consumer)` 用 `TypeResolver` 还原事件类型，`post` 沿事件类继承链向上派发。
  - `net.minecraftforge.fml`：`@Mod`（内含 `@EventBusSubscriber` 与 `Bus{FORGE,MOD}`）、`ModContainer`、`ModList`、`ModLoadingContext`、`FMLJavaModLoadingContext`（ThreadLocal 当前上下文 + 当前容器）、`common.MinecraftForge.EVENT_BUS`。
  - 生命周期事件：`FMLCommonSetupEvent` / `FMLClientSetupEvent` / `FMLDedicatedServerSetupEvent`（`ParallelDispatchEvent.enqueueWork` 同步执行）、`InterModEnqueueEvent` / `InterModProcessEvent` / `FMLLoadCompleteEvent`。
  - 服务器事件：`ServerAboutToStartEvent` / `ServerStartingEvent` / `ServerStartedEvent` / `ServerStoppingEvent` / `ServerStoppedEvent`。
  - 注册表：`IForgeRegistry` / `ForgeRegistries`（24 个常用注册表字段，直接包 `BuiltInRegistries`；BIOME / ENCHANTMENT 在 1.21.1 为动态注册表，未提供）、`DeferredRegister`（委托 NeoForge `DeferredRegister` 的待注册队列，复用现有 flush 路径）、`RegistryObject`、`RegisterEvent`（`RegisterHelper` / `getRegistryKey` / `getVanillaRegistry`）。
  - 驱动：`net.minecraftforge.impl.ForgeLoaderSupport`（每模组 `EventBus`、构造器注入 `IEventBus` / `ModContainer` / `FMLJavaModLoadingContext` / `Dist`、无参回退）、`ForgeRegisterEventDriver`（对每个 built-in 注册表向全部 Forge 模组总线发 `RegisterEvent`）、`ForgeEvents`（服务器事件 → `MinecraftForge.EVENT_BUS`）、`fml.event.lifecycle.ForgeLifecycleDriver`（按序发 FML 事件）。
- **加载链路接线**：`GameClassLoader.localFirst` 增加 `net.minecraftforge.`；`ModLoaderImpl.dispatch` / `registerSubscribers` 对 `Platform.FORGE` 调用 `ForgeLoaderSupport`；`RegistryBootstrapBridge.onBootStrapEnd` 在 NeoForge 的注册事件驱动 / 生命周期驱动之后分别调用 `ForgeRegisterEventDriver.fire()` 与 `ForgeLifecycleDriver.fire()`（随后仍执行 NeoForge `DeferredRegister` flush，Forge 的 `DeferredRegister` 共用同一队列）；`FabricLifecycleHooks.serverStarting/Stopping/Stopped/onTick` 同步转发 `ForgeEvents`；`Bootstrap.fireClientSetup` 追加 `ForgeLifecycleDriver.postClientSetup()`；`build.sh` 的 shim 编译 `find` 增加 `forge-shim/src`，并新增 `forge-demo` 构建（输出 `run-test/mods/forgedemo.jar`）。
- **`forge-demo/`**：`META-INF/mods.toml`（`modLoader="javafml"`、`loaderVersion="[1,)"`、`[[mods]] modId="forgedemo"`、`[[dependencies.forgedemo]] modId="forge"`）+ `forgedemo.ForgeDemo`：静态 `DeferredRegister<Item>` 注册 `forgedemo:puzzle_forge_item`，`FMLJavaModLoadingContext.get().getModEventBus()` 上 `addListener(this::commonSetup)`，`MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ServerStartedEvent.class, …)`，另有两个 `@Mod.EventBusSubscriber` 静态订阅类（MOD 总线收 `FMLLoadCompleteEvent`，游戏总线收 `ServerStartedEvent`）。
- **验证（Windows 本机，JDK 21，`run-test`，5 个 demo 模组：demo / mixindemo / fabdemo / neodemo / forgedemo）**：
  - `./build.sh` EXIT=0，`built run-test/mods/forgedemo.jar`。
  - 服务端：`[Puzzle] Forge mod forgedemo -> forgedemo.ForgeDemo`、`[ForgeDemo] constructed`、`[Puzzle] registered 2 Forge event subscriber class(es) for forgedemo`、`fired forge register events for 90 registries (90 deliveries)`、`registered forgedemo:puzzle_forge_item`、`[ForgeDemo] common setup, item present=true`、`[ForgeDemo] load complete (MOD bus subscriber)`、`[ForgeDemo] registry lookup=forgedemo:puzzle_forge_item`、`fired forge lifecycle events (server)`、`Done (3.559s)!`、`[ForgeDemo] server started, item=forgedemo:puzzle_forge_item`、`[ForgeDemo] game-bus subscriber saw server started`；`ERROR` 0、`Exception` 0（仅 4 条已知 mixin WARN）。
  - 客户端离屏（`JAVA_TOOL_OPTIONS="-Dpuzzle.offscreen=true -Dpuzzle.debug.timing=true"`）：`[ForgeDemo] constructed`、`fired forge lifecycle events (client)`、`[ForgeDemo] common setup, item present=true`、`[ForgeDemo] load complete (MOD bus subscriber)`、`[ForgeDemo] registry lookup=forgedemo:puzzle_forge_item`、`title screen reached at tick 37`；`ERROR` 0（仅 3 条 demo 物品缺模型文件的 `FileNotFoundException` WARN，属既有 demo 通用现象）。
  - 既有 4 个 demo 模组输出正常（`[Puzzle] hello from the demo mod`、`[FabDemo] initialised`、`[Puzzle] mixin demo mod initialised`、`[NeoDemo] constructed`），无回归。
- **已知限制 / 下一步**：Forge shim 只覆盖「注册 + 事件 + 生命周期」最小面；Capability、`SimpleChannel` 网络、`ForgeConfigSpec`、数据组件/附件、客户端注册事件等在真实模组链接期仍会缺失。`Event.isCancelable` / 事件优先级排序 / `receiveCanceled` 语义尚未完整还原。下一步：挑一个只依赖注册与事件的小型真实 Forge 模组做验收，再用 `tools/compat_scan.py`（Forge 前缀）量化补齐顺序。

## 17. 2026-12-18 Forge 真实模组验证：Mouse Tweaks 2.26（客户端延迟构造 + ScreenEvent）

- **真实模组样本**：`matrix/forge/mods/MouseTweaks-forge-mc1.21-2.26.jar`（被 gitignore），只引用 13 个 Forge 类：`client.event.ScreenEvent` 及 4 个 Mouse 事件内部类、`MinecraftForge`、`eventbus.api.IEventBus` / `SubscribeEvent`、`fml.common.Mod`。
- **`ForgeAdapter` 增强**：读取 `META-INF/MANIFEST.MF`（折行展开）把 `MixinConfigs:` 并入 mixin 配置；顶层标量只取首个 `[[block]]` 之前；支持未加引号的 `clientSideOnly=true`；`${file.jarVersion}` 用 `Implementation-Version` 替换（缺省 `0.0NONE`）；`clientSideOnly` 在服务端返回空入口点/mixin 并输出 `Forge mod <id> is clientSideOnly -> skipped on server`，在客户端把 `@Mod` 类放 `client` 入口点、订阅者合并为 `clientSubscriber`。
- **客户端延迟构造**：`ModLoaderImpl.deferredForgeClient(mod)` 标记 `clientSideOnly` 模组；`initialize()` 不注册其订阅者，`initializeClient()`（`Minecraft.<init>` 内 `ClientInit` 触发，此时 `Minecraft.getInstance()` 已可用）分发 `client` 入口点并为延迟模组调 `registerSubscribers`（含 `clientSubscriber`）；`ForgeLoaderSupport.construct(...)` 构造完成后 pop 上下文并调用新增的 `ForgeLifecycleDriver.fireLate(container)` 补发 `FMLCommonSetupEvent` / `InterModEnqueueEvent` / `InterModProcessEvent`。
- **ScreenEvent**：新增 `net.minecraftforge.eventbus.api.Cancelable`、`net.minecraftforge.client.event.ScreenEvent`（`MouseInput`、`MouseButtonPressed/Released/Dragged/Scrolled` 及 Pre/Post，Pre 标 `@Cancelable`，`MouseButtonPressed.Post` 带 `wasHandled()`）；`Event.isCancelable()` 用 `ClassValue` 检测 `@Cancelable`；`ForgeScreenEvents` 提供 `mouseClickedPre/Post` 等入口并用 `ThreadLocal ACTIVE` 防 `super` 嵌套重复派发（Pre 取消后不触发 Post，debug 开关 `-Dpuzzle.debug.forge.screen=true`）；`ForgeScreenInputMixin`（`AbstractContainerScreen`）+ 接口 mixin `ForgeContainerInputMixin`（`ContainerEventHandler`）在 `puzzle.mixins.json` 的 `client` 列表注册。`MinecraftForge` 新增 `registerConfigScreen(Function/BiFunction)` 与 `CONFIG_SCREENS`。
- **`tools/pdt-go/audit.go`**：`extraRoots` 增加 `forge-shim/src`（本机无 Go 工具链，未本地重新构建 `./pdt`）。
- **验证（Windows 本机，JDK 21，`run-test/mods` 含 Mouse Tweaks jar）**：
  - 构建：`./build.sh` 需带 `PUZZLE_VERSION_JSON` 指向 `1.21.1-NeoForge_21.1.268` 的版本 json（否则选到 `authlib-7.0.63`，neoforge-shim 两处既有 `getName()` 编译失败）；构建 EXIT=0。
  - 服务端：`[Puzzle] Forge mod mousetweaks is clientSideOnly -> skipped on server`、`loading Mouse Tweaks 2.26` + `warning: clientSideOnly -> skipped on server`、`Done (1.152s)!`；0 ERROR / 0 Exception。
  - 客户端离屏：`[Puzzle] Forge mod mousetweaks -> client yalter.mousetweaks.forge.MouseTweaksForge (clientSideOnly)`；`Mixing ForgeContainerInputMixin ... into ContainerEventHandler`、`Mixing ForgeScreenInputMixin ... into AbstractContainerScreen`、`Mixing AbstractContainerScreenAccessor from mousetweaks.mixins.json`；`[Mouse Tweaks] Main.initialize()` → 生成 `run-test/config/MouseTweaks.cfg` → `fired late forge lifecycle events for mousetweaks` → `initialised mousetweaks` → `title screen reached at tick 35`；0 ERROR（`mousetweaks.mixins.json` 声明 `JAVA_17` 而类版本 65 的 WARN 无害）。
- **方案文档**：新增 `docs/FORGE_COMPAT.md`（可行性、现状、架构、P0–P4 分层、F0–F5 里程碑、风险、下一步）。下一步：补 EventBus 语义（优先级 / receiveCanceled / HasResult）、`ForgeConfigSpec`、`client.event.*` 其余事件，并用第二批真实 Forge 模组驱动 F2–F4。

## 18. 2026-12-18 Forge 兼容第二批：EventBus 语义、配置层、客户端输入与五模组矩阵

- **并行推进（3 条工作流合并）**：
  - **EventBus / FML / Adapter**：`EventBus` 支持 `priority`（`HIGHEST → ... → MONITOR`）/ `receiveCanceled` / `unregister(Object)`（按 owner 移除）与 `BusBuilder` / `IEventExceptionHandler`；新增 `DistExecutor`、`InterModComms`、`IExtensionPoint.DisplayTest`、`LogicalSide`、`FMLEnvironment` / `FMLPaths` / `FMLConfig` / `FMLLoader`；`ModList` 增加 `getModObjectById` / `getModContainerByObject` / `forEachModContainer` / `forEachModInOrder` / `applyForEachModContainer`；`ModContainer` 增加 `getMod / setMod / getNamespace` 与元数据；`ForgeAdapter` 支持多 `[[mods]]` 条目并过滤内置依赖；`forge-demo` 增加 `PriorityDemoEvent` / `CancelableDemoEvent` / `UnregisterDemoEvent` 验收（服务端日志确认 HIGHEST/LOWEST 顺序、取消、`receiveCanceled=true` 仍收到、注销后不再收到、`DistExecutor client branch executed`）。
  - **配置层**：新增 `ForgeConfigSpec`（NightConfig 3.8.1，Builder / ConfigValue / BooleanValue / IntValue / DoubleValue 等）、`ForgeConfigRegistry`、`ModConfigEvent`、`IConfigSpec`、`ModLoadingContext.registerConfig` / `registerExtensionPoint`；`ForgeLifecycleDriver` 读取 `config/<modid>-<type>.toml` 并投递 `ModConfigEvent`。DayCount 实测：`accepted Forge config daycount-client.toml (CLIENT)` → `loaded Forge config daycount-client.toml for daycount (CLIENT, corrections=12)` → `Loading daycount client config`。
  - **客户端输入/网络**：新增 `InputEvent`（Key、MouseButton.Pre/Post）、`ClientPlayerNetworkEvent`（LoggingIn/LoggingOut/Clone）、`KeyModifier`、`IKeyConflictContext`、`KeyConflictContext`、`ForgeInputEvents`；新增 mixin `ForgeKeyboardHandlerMixin`（`KeyboardHandler`）、`ForgeMouseHandlerMixin`（`MouseHandler`），`ClientPacketListenerMixin` 投递登录/登出；`ClientTickBridge`（`fabric-api-shim/.../lifecycle`）经 `TickEventsCompat` 驱动 `TickEvent.ClientTickEvent.Pre/Post`；`ScreenEvent.KeyPressed/KeyReleased` + `ForgeScreenKeyMixin`（`Screen`），`ForgeContainerInputMixin` 增加 `keyReleased`；`RegisterKeyMappingsEvent` 在 `ForgeLifecycleDriver.postClientSetup()` 开头发出；新增 `ConfigScreenHandler`、`RenderTooltipEvent.GatherComponents`、`CustomizeGuiOverlayEvent.Chat`、`BuildCreativeModeTabContentsEvent`、`MutableHashedLinkedMap`（后三类仅类形状、暂无触发桥）。
- **整合修复**：重写 `BuildCreativeModeTabContentsEvent` 避免引用 vanilla `protected` 的 `CreativeModeTab.TabVisibility`；修复 `EventBus.scan` lambda 泛型类型；`KeyMappingCompat` 增加 `net/minecraftforge/client/settings/IKeyConflictContext` 四套构造描述符（含 `KeyModifier`），解决 DayCount `KeyBinding.<clinit>` 的 `NoSuchMethodError`。
- **验证（Windows 本机，JDK 21，`run-test`）**：

  | 样本 | 服务端 | 离屏客户端 |
  |---|---|---|
  | MouseTweaks 2.26 | `clientSideOnly -> skipped on server` | 加载、late lifecycle、标题界面 |
  | GuiScaleKeys 1.0.0.1 | 正常加载 | 注册 `key.guiscalekeys.decrease_scale` / `increase_scale` |
  | TagTooltips 1.2.0 | `clientSideOnly -> skipped on server` | 注册 `key.tagtooltips.show_tag_tooltip` |
  | MacroKeybinds 1.3.1 | 正常加载 | 注册 `key.com.thomas7520.macrokeybinds.openoptions.desc` |
  | DayCount 1.6.2 | 正常加载 | 配置读取 + `ModConfigEvent` + 注册 `key.daycount.day_count` |

  - 服务端：`Done (1.121s)!`，0 ERROR / 0 Exception。
  - 客户端五模组矩阵：`title screen reached at tick 35`，`ForgeScreenKeyMixin` / `ForgeContainerInputMixin` / `ForgeScreenInputMixin` / `ForgeKeyboardHandlerMixin` / `ForgeMouseHandlerMixin` 全部注入成功，0 ERROR / 0 Exception（仅 `JAVA_17` Mixin WARN 与既有 demo 模型缺失 WARN）。
  - `CoordinatesDisplay-forge-13.2.0.jar`：构造期缺外置依赖 BoxLib（`dev.boxadactle.boxlib.gui.config.BOptionScreen`），非独立样本，已从当前矩阵脚本移除，待补 BoxLib 后回归。
- **文档**：更新 `docs/FORGE_COMPAT.md`（§0 进度、§1.2 改动表、§1.3 验证矩阵、§4 分层状态、§5 F1–F3、§7 下一步）、`docs/CHANGELOG.md`、`docs/COMPATIBILITY.md`。

## 19. 2026-12-18 Forge 兼容第三批：事件桥主体、渲染期事件、客户端构造时序对齐

- **事件桥（服务端）**：`ForgeEvents` 增加 `serverTickPre/Post`、`levelTickPre/Post`、`playerTickPre/Post`、`onLivingHurt` / `onLivingDeath`、`onBlockBreak`、`onPlayerLoggedIn/Out`、`onRegisterCommands`、`onTagsUpdated`。注入方式全部走 `compat/` 运行时补丁（`GameEventCompat` 扩展 `ServerPlayerGameMode.useItemOn` 与 `LivingEntity.hurt`；新增 `ForgePlayerEventCompat` 补 `PlayerList.placeNewPlayer` / `remove`；`ForgeCommandsCompat` / `ForgeTagsUpdatedCompat` 挂命令注册与标签更新阶段），不新增服务端 mixin。
- **事件桥（客户端）**：新增 `ForgeItemStackTooltipMixin`（`ItemStack.getTooltipLines` RETURN → `RenderTooltipEvent.GatherComponents`，`List<Component>` ↔ `List<Either<FormattedText, TooltipComponent>>` 双向转换，无监听器时行为不变）、`ForgeChatComponentMixin`（`ChatComponent.render` HEAD → `CustomizeGuiOverlayEvent.Chat`，`posX/posY` 作渲染偏移）、`ForgeScreenInitMixin`（`Screen.init` RETURN → `ScreenEvent.Init.Post`）、`ForgeClientEvents` 统一入口；三者均登记在 `puzzle.mixins.json` 的 `client` 列表。
- **客户端构造时序（重要语义修正）**：真实 Forge 在 `Minecraft.<init>` 的 `ClientModLoader.gatherAndInitializeMods` 里构造**所有**模组，因此模组构造期 `Minecraft.getInstance()` 必定可用。`ModLoaderImpl.deferredForgeClient(mod)` 从「只延迟 `clientSideOnly`」改为「客户端侧延迟所有 `FORGE` 模组」，`initializeClient()` 分发 `main` + `client` 入口点并注册订阅者，随后 `flushLateForgeRegistrations()` 调 `ForgeRegisterEventDriver.fireForLateBuses()` 与 `DeferredRegister.flushAll()` 补齐晚构造模组的注册；`ForgeLifecycleDriver.fireLate(container)` 继续补发早段生命周期。专用服务端路径不变。
- **vanilla 侧补方法**：Forge 通过 AT 给原版类加的方法在 Puzzle 里用运行时补丁提供——`BucketItemFluidCompat`（`BucketItem.getFluid()` 读私有 `content`，修 tagtooltips 的 `NoSuchMethodError`）、`EntityTypeGetTagsCompat`（`EntityType.getTags()`，委托 `BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(this).tags()`）。
- **API 收尾**：`HasResult` + `Event.Result`、`BuildCreativeModeTabContentsEvent` 真触发（`ForgeCreativeTabDriver`）、`RegisterClientCommandsEvent` 形状类（BoxLib 依赖）、`ForgeMod` 最小桩、`ObfuscationReflectionHelper`。
- **验证（Windows 本机，JDK 21，`run-test`，`matrix/forge/mods` 六个真实模组 + BoxLib）**：
  - 服务端：`Done (1.328s)!`；`[ForgeDemo] commands registering`、`[ForgeDemo] tags updated`、`[ForgeDemo] level tick`、`[ForgeDemo] server tick` 全部出现；`mousetweaks` / `tagtooltips` 仍按 `clientSideOnly` 跳过。
  - 离屏客户端：`boxlib` / `coordinatesdisplay` / `daycount` / `forgedemo` / `guiscalekeys` / `macrokeybinds` 全部 `fired late forge lifecycle events`；`RegisterKeyMappingsEvent` 共注册 13 个按键（CoordinatesDisplay 8 个、DayCount 1、GuiScaleKeys 2、MacroKeybinds 1、TagTooltips 1）；`[ForgeDemo] screen init post (TitleScreen)`、`[ForgeDemo] tooltip gather fired (no crash)`、`tooltip probe lines=1`；`title screen reached at tick 37`；**0 ERROR / 0 Exception**（仅既有 demo 模型缺失 WARN 与 `EntityModelLayerImpl` 探针提示）。
  - `CoordinatesDisplay` 专用服务端仍失败：它未声明 `clientSideOnly`，构造期 `BoxLib.ClientUtils.getClient().gameDirectory` 为 null（`Minecraft` 在专用服务端不存在）。Puzzle 记录 `mod coordinatesdisplay failed ...` 后继续启动，不影响其它模组；真实 Forge 同样无法让这类模组跑在专用服务端。
- **剩余缺口**：`PlayerTickEvent` / `PlayerInteractEvent` / `BlockEvent.PlaceEvent` / `BuildCreativeModeTabContentsEvent` 的刷新路径需要「有玩家进服」才能覆盖；`RegisterClientCommandsEvent` 仅形状；`LivingDamageEvent`、`LootTableLoadEvent`、`AttachCapabilitiesEvent`；能力 / 网络（`SimpleChannel`）/ 流体 / `ScreenEvent.Render` 等渲染阶段事件。

## 20. 2026-12-18 上游 rebase 与对外贡献（PR #4）

- **rebase**：fork 上 5 个 Forge 提交重放到上游 `main` `fd86407` 之上（本地分支 `forge-compat-1.21.1`）。仅第二批提交的 `docs/HANDOVER.md` 出现内容冲突：裁决保留上游 §14 后更新的遗留待清理说明，丢弃过时旧条目，再接 Forge §15 正文；§16 / §17 / §18 后续干净落地，工作区无冲突标记残留。
- **复验（与上游 `f278e7d` MixinExtras locals / refmap / engine bootstrap 修复合并后）**：构建仅既有 deprecation / unchecked 告警；服务端 `Done (1.236s)!`，0 ERROR；离屏客户端六模组 + BoxLib 全部构造，13 个按键注册，标题屏 tick 45，0 ERROR；未发现与上游 Mixin 引擎改动的回归。
- **对外贡献**：draft PR `SodiumMC/Minecraft-Puzzle#4`，head `Xmfjuejing-1145:forge-compat-1.21.1`，base `main`，允许维护者编辑。fork 仓库 Issues 功能已关闭（API 返回 410 `Issues has been disabled`），跟踪讨论只走 PR 评论。
- **剩余缺口**：汇总见 `docs/FORGE_COMPAT.md` §7——进服场景事件未覆盖、形状桩/桥接不全、能力/网络/流体整块空白、注册与生命周期语义余项、CoordinatesDisplay 服务端归属、pdt 工具链需 Go 环境重建。

## 21. 2026-12-18 晚 Forge 兼容第四批：玩法事件形状、屏幕/渲染接桥、总线结果与注册语义

- **并行三条线（服务端玩法 / 客户端屏幕渲染 / 总线·生命周期·注册），文件所有权互斥**：
  - **服务端玩法**：`LivingDamageEvent`（`LivingEntity, DamageSource, float`，`@Cancelable`）在 `LivingEntity.hurt` 头部与 `LivingHurtEvent` 并列触发，改量/取消回写伤害局部变量；`PlayerInteractEvent` 补齐 `EntityInteractSpecific` / `EntityInteract` / `RightClickEmpty` / `LeftClickBlock`（`Action` 枚举 + `convert(ServerboundPlayerActionPacket.Action)`，`useBlock/useItem` 三态）；`BlockEvent.EntityPlaceEvent` / `EntityMultiPlaceEvent` + `common/util/BlockSnapshot` 形状（核对 52.1.21 universal 后确认 1.21.1 无 `BlockEvent.PlaceEvent`）；`LootTableLoadEvent`、`AttachCapabilitiesEvent<T>`、`common/capabilities/ICapabilityProvider` 形状就位。
  - **客户端屏幕/渲染**：`ScreenEvent.Opening`（`Minecraft.setScreen` HEAD，取消阻止开屏）与 `ScreenEvent.Render.Pre/Post`（`Screen.render` HEAD/RETURN）接桥；新增 mixin `ForgeScreenOpenMixin`（`Minecraft`）、`ForgeScreenRenderMixin`（`Screen`），登记 `puzzle.mixins.json` client 列表；`RegisterMenuScreensEvent` / `RegisterColorHandlersEvent` / `EntityRenderersEvent` / `RenderGuiOverlayEvent` / `RenderLevelStageEvent` / `RegisterClientReloadListenersEvent` / `RegisterParticleProvidersEvent` 为委托 NeoForge shim 的形状桩。
  - **总线/生命周期/注册**：`@Cancelable` / `@HasResult` 沿父类链识别（`ClassValue` 缓存），`Event.HasResult` 改为 `Event` 内嵌注解（删除原顶层 `HasResult` 接口），`Result` 初始 `DEFAULT`，总线不跨监听器合并 DENY/ALLOW；`enqueueWork` 入 vanilla 客户端任务队列（渲染线程/服务端内联，`Runnable→CompletableFuture<Void>`、`Supplier→CompletableFuture<T>`，异常 `completeExceptionally`）；`DeferredRegister.register(bus)` 订阅 mod bus `RegisterEvent` 按注册表过滤逐条注册，`flushAll` 兜底；`ModContainer` / `ModLoadingContext` / `ModConfigEvent` 补状态、扩展点、配置登记与 `IConfigEvent`，新增 `ModLoadingStage` 枚举。
- **整合修复（主代理统一构建）**：`RegisterColorHandlersEvent.Block` 内部类遮蔽 vanilla `Block` 导入，varargs 签名不匹配导致编译失败；改为全限定 `net.minecraft.world.level.block.Block...` 后构建 EXIT=0。
- **验证（Windows 本机，JDK 21，`run-test`，六模组 + BoxLib）**：
  - 服务端：`Done (1.188s)!`，0 ERROR；唯一异常链为 `CoordinatesDisplay` 专用服务端访问 `Minecraft` 实例的已知 NPE（§7.6，非致命，Puzzle 记录并继续）。
  - 离屏客户端：六模组 + BoxLib 全部构造，13 个按键注册，`ForgeScreenOpenMixin` → `Minecraft`、`ForgeScreenRenderMixin` → `Screen` 注入成功，`title screen reached at tick 35`，0 ERROR；F1 验收（HIGHEST→LOWEST、取消、`receiveCanceled`、注销、DistExecutor）、DayCount 配置读取、`tooltip gather fired` / `tooltip probe lines=1` 无回归。
- **剩余缺口**：形状桩事件尚未 post 到 Forge mod bus（当前复用 NeoForge 注册聚合，Forge 监听器不被调用）；`EntityInteract` / `LeftClickBlock` / `LootTableLoadEvent` / `AttachCapabilitiesEvent` / `EntityPlaceEvent` 触发点未接；`Opening` 监听器 `setNewScreen` 替换未回写；tooltip `Either.right` 不回写；能力/网络/流体/物品处理整块空白；`DeferredRegister` 动态/数据包阶段注册不支持。完整清单见 `docs/FORGE_COMPAT.md` §7。

## 22. 2026-12-18 晚 Forge 兼容第五批：客户端注册事件派发、交互/战利品触发点、总线取消语义

- **并行三条互斥 Lane**：
  - **Lane 1 客户端注册/渲染事件派发**：`ForgeLifecycleDriver.postClientSetup()` 在 `RegisterKeyMappingsEvent` 之后、`FMLClientSetupEvent` 之前，经既有 `postEventEach` 逐 Forge mod bus 派发 9 类事件——`RegisterColorHandlersEvent.Block/Item/ColorResolvers`、`RegisterParticleProvidersEvent`、`RegisterMenuScreensEvent`、`EntityRenderersEvent.RegisterLayerDefinitions/RegisterRenderers/AddLayers`、`RegisterClientReloadListenersEvent`；`Minecraft` 实例与私有字段（`itemColors`、`particleEngine`）反射读取全部 null 安全，专用服务端/测试容忍空注册表。
  - **Lane 2 玩法交互/战利品触发点**：新增 `ForgePlayInteractCompat`（`Player#interactOn` → `EntityInteract`；`Entity#interactAt` / `ArmorStand#interactAt` → `EntityInteractSpecific`）、`ForgePlayLeftClickCompat`（`ServerPlayerGameMode#handleBlockBreakAction` → `LeftClickBlock`）、`ForgePlayLootTableCompat`（`LootDataType#deserialize` 每个 `ARETURN` 前交桥，取消丢弃/替换回写）；三个 stage 登记进 `CompatPatches.stages`。
  - **Lane 3 总线/生命周期余项**：`Event.setCanceled` 对不可取消事件抛 `UnsupportedOperationException`（携带事件类规范名）、MONITOR 相位之后取消抛 `IllegalStateException`；总线按优先级单调盖戳 `phase`（`seenPhase` 判定），`setPhase` 拒 null、回溯到更早/等相位抛 `IllegalArgumentException`；`ModList` 补 5 个 forgespi 形状桩（`getModFiles` / `getModFileById` / `getAllScanData` / `forEachModFile` / `applyForEachModFile`）；`RegisterEvent.getForgeRegistry()` 保留 null 占位并补阻塞说明。
- **主代理整合修复（关键 ASM 缺陷）**：首版 Interact 补丁把桥接 `InteractionResult` 存入新局部后 `IFNULL` 跳转，非空分支 `ARETURN` 时栈为空导致 `VerifyError: Operand stack underflow`；改存局部后又在 `FrameSafeWriter`（COMPUTE_FRAMES）帧计算抛 `NegativeArraySizeException: -1`（`Frame.merge`）。根因：既有 `FrameSafeWriter` + COMPUTE_FRAMES 包络在本仓内从不新增局部（其余补丁均复用既有局部、只做 void/int 返回），新局部与该 writer 的帧计算不兼容。最终方案改为参照已验证可用的 `PlayerInteractEventCompat`：桥接改为布尔取消（`entityInteract` / `entityInteractSpecific` 返回 `isCanceled()`），注入 `IFEQ` + `GETSTATIC InteractionResult.FAIL` + `ARETURN`，`ClassWriter(0)` + 显式 `F_SAME` 帧，不新增局部。`ForgePlayLeftClickCompat`（void `IFEQ`+`RETURN`）与 `ForgePlayLootTableCompat`（`SWAP` 替换 Optional、无分支、无新局部）沿用既有安全包络。
- **验证（Windows 本机，JDK 21，`run-test`，六模组 + BoxLib）**：
  - 统一构建 EXIT=0（仅既有 `DataPackRegistryDriver` Unsafe 告警，非错误）。
  - 服务端：`Done (1.361s)!`，0 ERROR；唯一异常链仍为 `CoordinatesDisplay` 专用服务端访问 `Minecraft` 实例的已知 NPE（§7.6，非致命，不变）。三个新 compat 补丁加载期干净落表：`forge entity interaction events wired into Entity/Player/ArmorStand`、`forge LeftClickBlock event wired into ServerPlayerGameMode`、`forge LootTableLoadEvent wired into LootDataType`；无 `VerifyError` / `NegativeArraySizeException` / `NoClassDef` / `NoSuchMethod` / `NoSuchField`。
  - 离屏客户端：六模组 + BoxLib 全部构造，`forge client registration events posted (colors/particles/menus/renderers/reload listeners)`，实体渲染器事件逐家派发，13 个按键注册；F1 探针（HIGHEST/LOWEST 优先级、取消、`receiveCanceled=true` 仍收到取消事件、注销监听者首帖后不再收到、DistExecutor 客户端分支）全部在跑；`title screen reached at tick 41`，0 ERROR / 0 校验与链接错误。
- **语义决策（已定）**：`EntityInteract` / `EntityInteractSpecific` / `LeftClickBlock` 维持布尔取消 + 固定 `FAIL`，不接 `cancellationResult` 三态映射（理由见 §5 第 1 条；与既有 `RightClickItem/RightClickBlock` 口径一致）。`RightClickEmpty`、`AttachCapabilitiesEvent`、`BlockEvent.EntityPlaceEvent` 仍类形状；`RenderGuiOverlayEvent` / `RenderLevelStageEvent` / `RegisterClientCommandsEvent` 未接；能力/网络/流体/物品处理整块空白。
- **提交状态**：本轮改动已在分支 `forge-compat-1.21.1` 提交 `e2b2c37`（20 文件 +672/−28）；fork 推送此前 GitHub `github.com:443` 不可达（TLS 握手失败/空回复/超时），本地提交安全保留，待网络恢复后补推。

## 23. 2026-12-19 PDT 1.2.0：更广的规则、并行化与缓存

- **issues**：日志文件并行分析（`runtime.NumCPU()` worker，按文件顺序确定性合并，`FirstSeen`/samples 稳定），逐行关键词快速过滤；新增规则——加载器依赖/解析失败（Fabric incompatible mod set / NeoForge-Forge ModLoadingException / failed to load mod 等，P0 `LoaderDependency`）、通用日志中的 Mixin 注入失败（P1 `MixinError`，带栈帧/Caused by）、Mixin 可选目标探测单列（P2 `MixinProbe`，不再误报 P0 `LinkageError`）、JVM 错误（OOM/StackOverflow，P0 `JvmError`）、更多链接错误（VerifyError/IllegalAccessError/AbstractMethodError/IncompatibleClassChangeError/ClassNotFoundException）、Forge 事件派发异常、贴图/精灵资源警告（P2 `ResourceWarning`）、非法资源位置/重复配方（P1 `DataPackParse`）、网络异常扩展。样本日志（838KB）分类：旧版 34 类/36 事件 → 新版 108 类（新增 84 条真实 Mixin 注入失败聚合），CPU 基准 ~294ms/次。
- **missing**：jar 并行扫描（`--workers N`，默认 NumCPU）、递归扫描 `META-INF/jars/` 与 `META-INF/jarjar/` 嵌套 jar（深度 3，可 `--no-nested` 关闭），`providedClasses` 补入 `libs/*.jar`、`puzzle.jar` 与 `run-*/matrix` mojmap 路径；前缀扩为 `net/fabricmc/`、`cpw/mods/`、`dev/emi/`（保留 NeoForge/Forge/Architectury/CC/Sponge）；报告新增 `nested_jars_scanned` 与 libs 缺失告警。44 jar 样本：嵌套 jar 123、扫描 class 16850→36658。
- **audit**：compat 静态检查、全 Java 源码树（1041 文件）未使用 import（剥离注释/字符串后按标识符判断）、shell `bash -n`（并行）、Python `ast.parse`、`gofmt`（按内容比较，CRLF 不误报）、`go vet`（hash 缓存到 `.puzzle-cache/pdt-audit-cache.json`，`--no-cache` 强制重跑）、失效 `tools/...` 路径引用（修复 `typetools/...` 类 URL 误报）全部并行；默认 audit 结果 0 problems。
- **doctor**：`PUZZLE_JDK_ROOTS`（支持 Windows 盘符与多根）扫描 JDK 21；Git Bash 在 PATH 缺失时从 git 安装目录旁路发现；`libs/*.jar` 为空时按需拉取语义报告 WARN 而非 FAIL。
- **测试与验证**：新增 `tools/pdt-go/pdt_test.go`（规则覆盖、合并确定性、嵌套 jar 扫描、路径边界、日志基准），`go test ./...` 通过；`pdt issues` 样本运行正常；`pdt audit` 报告 0 problems（含缓存复用）；`pdt doctor` 在本机自动选中 JDK 21 与 Git Bash。

## 24. 2026-12-20 Forge 长尾块上游 PR 分支收尾（`longtail/forge`）

### 24.1 上游同步与许可证

- 从主检出 `forge-compat-p4-round6` @ `693e7c1` 新建独立 worktree `E:\Minecraft-Puzzle-wt\forge-pr` / 分支 `longtail/forge`；合并 `upstream/main` @ `266b77125596e2bf03bf36cc351d890e89eed0d2`（含 PR #15 `9afa5fd` 及后续提交），合并提交 `4ff1c27`。主检出 `E:\Minecraft-Puzzle` 保持 `693e7c1` clean，未修改；`origin/forge-compat-p4-round6` 未动。
- 冲突策略：非 Forge delta 冲突（旧谱系大范围头注释/文件差异）一律取 `upstream/main`；50 个与 Forge delta 相交的文件逐个语义合并：`GameClassLoader`（上游外部 transformer / `puzzle.plus.stubRemoved` + `ClientOnlyClassGuard`）、`AccessWidener`（上游 Quilt AW / `classTweaker` 头 / `transitive-*` + `AtSrgMapper` SRG→Mojmap）、`CompatPatches`（上游 `EventBridgeRules` + `AttachmentNbtHookCompat`/`ConfigPhaseCompat`/`BoxLibClientCompat`，删除 4 个上游已删旧 compat 类）、`tools/kernel_gate.sh`（保留上游 `EventBridgeRuleSelfTest`/`StubTrackerSelfTest` + Forge 长尾自测）、`tools/reference_check.py`（上游 `client-ready`/`_version_json_args` + ForgeDemo/network-version/渲染探针期望）。其余 Forge 长尾 shim/自测/文档取 Forge 最新内容并统一 Apache-2.0 头。
- 许可证：Forge delta 内 169 个旧头文件改写为 Apache-2.0 + WIP；`git diff upstream/main..HEAD` 无旧许可证头残留（上游既有历史说明文件保留）。
- 范围：`git diff --name-only upstream/main..HEAD` 共 191 文件，全部属于 Forge 长尾块（`forge-shim/src` 106、`neoforge-shim/src` 21、`src/main` 17、`tools/kernel_selftest` 13、`docs/longtail` 9、`conformance/tier-a` 5、`forge-demo/src` 3、`fabric-api-shim/src` 3、文档/报告/参考等 14），无旧谱系噪声、无上游 PR #15 已删文件被带回。

### 24.2 最终门禁（合并树实测）

| 门禁 | 结果 |
|---|---|
| `./build.sh` | EXIT 0 |
| `./tools/kernel_gate.sh` | **1011 checks / 0 failed**（pipeline 36、patch-rules 35、event-bridge 40、stub-tracker 10、mapping 44、family 169、at-srg 34、registry 108、attachment 122、network 44、payload-channel 41、config 33、config-socket 13、reload 4、fluid-item-handler 158、eventbus-semantics 28、architectury-support 55、client-only-guard 14、bookshelf-shim 23） |
| conformance | `build` compiled=9 → `run --port 27416` pass → `verify` **9/9 PASS**（linkage / at / mixin / lifecycle / registry / capability / network / resource / eventbridge） |
| `./pdt issues --fail-on P0` | EXIT 0（P0=0；基于 conformance 运行日志） |
| `./pdt audit` | **0 problems**（92 tools / 1242 java / 218 compat） |

### 24.3 Tier B round12 最终矩阵（合并树复跑）

- 最终证据：`conformance/matrix-report.json` 的 `tier_b_round12_forge`（runner 端口 28200+，日志 `E:\_puzzle-scratch\forge-pr\matrix_final.log`，逐样本日志 `conformance/build/tier-b-run-forge-pr/<sample>/server.log`）。
- 汇总：样本 23，**`entered_world` 23/23**，**success 17**，**skipped 6**，**failed 0**。
  - success 17：`1.21.1-macrokeybinds-1.3.1`、`BetterF3-11.0.3-Forge-1.21.1`、`Boxlib-forge-14.4.2`、`cloth-config-15.0.166-forge`、`Clumps-forge-1.21.1-19.0.0.1`、`dynamic-fps-3.11.4+minecraft-1.21.0-forge`、`enchdesc-forge-1.21.1-21.1.11`、`guiscalekeys-forge-1.21.1-1.0.0.1`、`jei-1.21.1-forge-19.76.1.484`、`NoChatReports-FORGE-1.21.1-v2.9.1`、`Searchables-forge-1.21.1-1.0.2`、`shulkerboxtooltip-forge-5.1.9+1.21.1`、`asteorbar-forge-1.21.1-1.5.3`、`Bookshelf-forge-1.21.1-21.1.60`、`BuildGuide-1.21-0.4.9`、`outerjardemo`、`wthit-1.21.1-forge-12.11.0`。
  - skipped 6：`Controlling-forge-1.21.1-19.0.7`、`DayCount-1.6.2-Forge-mc1.21`、`entityculling-forge-1.12.3-mc1.21.1`、`MouseTweaks-forge-mc1.21-2.26`、`tagtooltips-forge-1.21.1-1.2.0`（专用服务端 `clientSideOnly`）；`CoordinatesDisplay-forge-13.2.0`（客户端专属入口在专用服务端跳过；`constructed=true`、`entered_world=true`、无样本失败链）。
- 口径：仅专用服务端 23 个真实样本，无玩家进服交互；样本级探针 N/A（L3 仅系统级 kernel_gate 1011 + conformance 9/9）；`success` 不代表客户端渲染/交互已验证；`level1_constructed` 16/23：success 中 `BuildGuide`、`outerjardemo`、`wthit` 的 `constructed=false`（未由生命周期标记确认入口点构造）。

### 24.4 收尾文档、commit、push 与残余缺口

- 文档：主检出 5 个 M（`README.md`、`docs/CHANGELOG.md`、`docs/FORGE_COMPAT.md`、`docs/HANDOVER.md`、`docs/ROADMAP.md`）+ 4 个 ??（`docs/LOADER_FEATURES.md`、`docs/LONGTAIL_FORGE_W0.md`、`docs/LONGTAIL_NONFORGE_ISOLATION.md`、`docs/LONGTAIL_PLAN.md`）+ `docs/longtail/` 9 份证据，均以合并后代码/门禁/矩阵复核并提交到 `longtail/forge`；`LOADER_FEATURES` 更新为 12 已有/等价、4 半有、1 没有（不建议 1:1）；`FORGE_COMPAT` §7 更新为最终现状/矩阵/缺口，§7.5 更新 EventBus 与 AT SRG 映射。
- 分支/推送：`longtail/forge` 正常 push（非 force）到 fork `origin`；不动 `origin/forge-compat-p4-round6`；不自行调用 GitHub 创建 PR（留给用户）。合并提交后的文档与矩阵报告在独立提交中，最终工作区 clean。
- 残余缺口与诚实限制（与 `docs/FORGE_COMPAT.md` §7.8 对齐）：
  - **真实玩家进服交互 / 真实网络管线未验证**：真实玩家进服交互、真实 MC Netty 完整管线、真实收件人路由（`PLAYER` / `ALL` / `EXCEPT` / `TRACKING` / `CHUNK` / `DIMENSION`）、登录握手全路径仍未验证；网络与配置同步自测走的是家族中性 `SocketTransport` loopback TCP 往返（`ConfigSyncService` 亦为本地 TCP loopback），**不是真实 Netty 场景**；`buildPacket` RawPayload 接收侧 codec 仍缺。
  - **客户端运行期矩阵未建立**：客户端进服后的交互/渲染运行期矩阵尚未建立；round12 仅跑专用服务端 23 个真实样本（无玩家进服交互），样本级行为探针 N/A，L3 仅系统级门禁（kernel_gate + conformance）；`success` 仅表示服务端 `Done` 且无样本失败链，**不代表客户端渲染或交互已验证**。
  - **API 长尾与语义缺口**：Architectury 仅 starter slice（19 个 shim + 55 断言），事件总线桥接（`EventHandler.init()` 为空操作）、网络入站分发到接收器、注册表 staged→landing 回调回放及其余 API 面均未接，且无真实 1.21.1 Forge 渠道样本对照；Bookshelf 自定义 `Ingredient` 因 vanilla `Ingredient` 为 final/private 无法继承，仅表面建模；Forge 能量（`IEnergyStorage` / `EnergyStorage` / `EmptyEnergyStorage`）无存档/网络同步/第三方能量桥接，世界级 capability 查询语义不完整；`FluidUtil` 无世界或方块实体查询（`getFluidHandler(Level, BlockPos, Direction)`）、无 `tryPickUpFluid`/`tryPlaceFluid`/方块替换链路/桶音效/逐栈能力副本；`ItemStackHandler` 仅 standalone NBT 快照回填，无玩家背包 `ITEM_HANDLER` 查找与 `giveItemToPlayer` 溢出收纳；`EventBusEngine` / `IEventListenerFactory` 插件式 ASM 装配未建（shim 用反射 / MethodHandle），`Event.getListenerList()` / `ListenerList` 内部注册表未暴露，`@HasResult` 不跨监听器合并，异常后派发策略与真实 eventbus 不同（shim 单监听器隔离继续派发），`shutdown()`/`start()` 状态机未挂接 FML 生命周期；其余形状桩/未接触发点（`RegisterClientCommandsEvent`、`ModList`/`ModContainer` SPI 占位、`RegisterEvent.getForgeRegistry()` 为 null、`AttachCapabilitiesEvent` 通用派发不完整、`ScreenEvent.Opening`/`GatherComponents` 回写限制）见 `docs/FORGE_COMPAT.md` §7.2–§7.5。
  - **样本口径与客户端专属入口**：`CoordinatesDisplay` 未在代码中被显式标为 client-only skip；round12 的 skipped 归类（场景 B）依赖失败链归因（`ClientOnlyClassGuard.clientOnlyFailureReason`）与 BoxLib `ClientUtils.getConfigFolder()` 配置目录回退，而非静态 client-only 标记（静态「引用即跳过」会误伤 `dynamic-fps` 类混合模组）；`ClientUtils.getClient()` 真实客户端实例仍未提供。`BuildGuide` / `outerjardemo` / `wthit` 3 个 success 样本 `constructed=false`，说明入口构造未被生命周期标记确认（`level1_constructed` 16/23）；`Bookshelf` 日志仍保留其自身 mixin quarantine / accessor `IllegalClassLoadError` 非阻塞告警。
  - **JarJar / AT / 其他**：`outerjardemo` 仅验证到进世界（`constructed=false`），JarJar 嵌套路径边界待更多真实样本；`AccessTransformer` 的 `parseAt` 已接 `AtSrgMapper`，但 `private`/`private-f` 只读不宽化、无映射 SRG 条目无法命中（仅日志提示）。

## 25. 2026-12-20 晚 Forge 残余收尾（round13）

> 触发：继续做 Forge 剩余 / 残留任务（`docs/FORGE_COMPAT.md` §7.8、HANDOVER §24.4）。本轮只做纯 shim / compat 的残余收尾，**未重跑 Tier B 矩阵与 conformance**（矩阵口径仍为 round12）。

### 25.1 本轮落地（3 条工作流，+50 条自测断言）

- **物品 / 背包（W2-12 余项）**：
  - 新增 `forge-shim/src/net/minecraftforge/items/wrapper/InvWrapper.java`（`Container` ↔ `IItemHandlerModifiable`：模拟/提交、同栈先补、槽位上限与溢出返回、越界校验、`setChanged`）与 `PlayerMainInvWrapper.java`（仅 36 个主背包槽，不含盔甲/副手；另有包内 `Inventory` 构造供自测，公共构造为 `(Player)`）。
  - `forge-shim/src/net/minecraftforge/items/ItemHandlerHelper.java`：`giveItemToPlayer(Player, ItemStack[, int])` 由 no-op 改为实装——优先玩家对象上已 attach 的 `ITEM_HANDLER` provider，否则回退 `PlayerMainInvWrapper`，`insertItemStacked` 后残留走 `player.drop(remainder, false)`。
  - 自测 `PlatformForgeFluidItemHandlerSelfTest` 158 → 192（H 段 23 条：包装器插入/抽取/模拟/上限/越界、`PlayerMainInvWrapper` 36 槽、Unsafe 分配 `ServerPlayer` + 注入 `Inventory` 的 `giveItemToPlayer` 无溢出路径与 attached provider 优先路径；I 段 11 条：世界级查询）。
- **世界级 capability 查询（W2-12 余项）**：
  - `forge-shim/src/net/minecraftforge/impl/CapabilityAttachBridge.java`：新增 `resolveAt(Object level, Object pos, Capability<T>, Direction)`（反射 `level.getBlockEntity(BlockPos)` → 对象级 `resolve`；空参/缺方法/抛异常均降级 empty 并隔离）。
  - `src/main/java/dev/puzzle/compat/CapabilityMethodCompat.java`：仅对 `Level` 追加 3 参 `getCapability(Capability, BlockPos, Direction)` 注入（委托 `resolveAt`，描述符常量 `GET_CAPABILITY_AT_DESC`）；2 参注入行为不变、幂等。
  - `forge-shim/src/net/minecraftforge/fluids/FluidUtil.java`：`getFluidHandler(Level, BlockPos, Direction)` 走 `resolveAt`；`interactWithFluidHandler(player, hand, level, pos, side)` 解析位置处理器后委托裸处理器重载。
  - 自测 `PlatformForgeFamilyAttachmentSelfTest` 122 → 128（Level 字节码注入含 2 参 + 3 参、幂等、Entity 不注入 3 参、`resolveAt` 签名）。
- **Architectury common 事件桥（W2-2 余项）**：
  - 新增 `neoforge-shim/src/dev/architectury/event/events/common/LifecycleEvent.java`、`PlayerEvent.java`、`TickEvent.java`（字段与嵌套监听器接口按 `architectury-13.0.8-neoforge.jar` javap 对齐）。
  - `neoforge-shim/src/dev/architectury/event/EventHandler.java`：`init()` 由 no-op 改为幂等订阅 `MinecraftForge.EVENT_BUS`，映射 Forge `ServerAboutToStart/Starting/Started/Stopping/StoppedEvent`、`ServerTickEvent`、`LevelTickEvent`（仅 `ServerLevel`）、`PlayerTickEvent`、`PlayerLoggedIn/OutEvent` 到 Architectury `LifecycleEvent`（服务器五态）/ `TickEvent`（`SERVER_*`、`SERVER_LEVEL_*`、`PLAYER_*`）/ `PlayerEvent`（`PLAYER_JOIN/QUIT`）。
  - 自测 `ArchitecturySupportSelfTest` 55 → 65（init 幂等不重复订阅、生命周期三态与启停、server tick、player tick、join/quit 带 `ServerPlayer` 引用）。
- **文档核对（不改代码）**：`javap -c eventbus-6.2.33.jar net.minecraftforge.eventbus.EventBus#post` 确认真实总线按序调用监听器后只返回 `isCanceled()`，不调用 `hasResult()` / `getResult()` —— `@HasResult` 跨监听器合并本就不存在，撤销 §7.8 该条；`RegisterEvent.getForgeRegistry()` 现已返回非空视图、`ModContainer.getModInfo()/getOwningFile()` 已返回快照记录，§7.8 旧表述一并更正。

### 25.2 门禁

- `./build.sh` → **EXIT 0**
- `./tools/kernel_gate.sh` → **EXIT 0，961 → 1011 checks / 0 failed**（分项：pipeline 36、patch-rules 35、mapping 44、family 169、at-srg 34、registry 108、attachment 128、network 44、payload-channel 41、config 33、config-socket 13、reload-listeners 4、fluid-item-handler 192、eventbus-semantics 28、architectury-support 65、client-only-guard 14、bookshelf-shim 23）
- `./pdt audit` → **EXIT 0，0 problems**
- `./pdt issues --fail-on P0`：P0=0；仍读到 `run-test/crash-reports/` 里 2 条 2026-12-18 历史 CrashReport（P1，本轮之前即存在，未清理、无新增）。
- 未跑：Tier B 矩阵（本轮无加载器/进服路径改动）、conformance。

### 25.3 改动文件

| 文件 | 类别 |
|---|---|
| `forge-shim/src/net/minecraftforge/items/wrapper/InvWrapper.java` | 新增 |
| `forge-shim/src/net/minecraftforge/items/wrapper/PlayerMainInvWrapper.java` | 新增 |
| `forge-shim/src/net/minecraftforge/items/ItemHandlerHelper.java` | 修改（`giveItemToPlayer` 实装） |
| `forge-shim/src/net/minecraftforge/impl/CapabilityAttachBridge.java` | 修改（`resolveAt`） |
| `forge-shim/src/net/minecraftforge/fluids/FluidUtil.java` | 修改（世界查询 + 交互） |
| `src/main/java/dev/puzzle/compat/CapabilityMethodCompat.java` | 修改（Level 3 参注入） |
| `neoforge-shim/src/dev/architectury/event/EventHandler.java` | 修改（common 桥） |
| `neoforge-shim/src/dev/architectury/event/EventFactory.java` | 修改（javadoc） |
| `neoforge-shim/src/dev/architectury/event/events/common/{LifecycleEvent,PlayerEvent,TickEvent}.java` | 新增 |
| `tools/kernel_selftest/PlatformForgeFluidItemHandlerSelfTest.java` / `PlatformForgeFamilyAttachmentSelfTest.java` / `ArchitecturySupportSelfTest.java` | 修改（+50 断言） |
| `docs/FORGE_COMPAT.md`（§7.8）/ `docs/HANDOVER.md`（§25） | 文档 |

### 25.4 残余缺口与诚实限制（round13 后，与 FORGE_COMPAT §7.8 对齐）

- **真实玩家进服交互 / 真实 Netty 管线未验证**；网络与配置同步自测仍是家族中性 loopback TCP，不是真实 Netty 场景。
- **客户端运行期矩阵未建立**；round12 仅专用服务端 23 样本，`success` 不代表客户端渲染或交互已验证。
- **Architectury（32 shim 类 / 65 断言）**：common 事件桥只覆盖生命周期五态、服务器/服务器 level/玩家 tick、`PLAYER_JOIN/QUIT`；其余 common 事件（命令、聊天、方块、实体、交互、爆炸、战利品、区块数据）、客户端事件、其余 `PlayerEvent` 字段未声明/未桥接；`SERVER_LEVEL_LOAD/UNLOAD/SAVE` 与 `SETUP` 字段已声明但不自动发布；`EventFactory.attachToForge*`、网络入站分发到接收器、注册表 staged→landing 回调回放未接。
- **能量**：仅内存与 NBT 往返，无存档/网络同步/第三方桥接；世界级查询已接 block entity 路径，但无 chunk/世界级 provider、无 `IForgeBlockGetter`，3 参注入仅字节码级验证（未在真实世界实跑）。
- **FluidUtil**：容器↔tank 子集 + 世界查询 + 交互委托；`tryPickUpFluid`/`tryPlaceFluid`/方块替换/`destroyBlockOnFluidPlacement`/桶音效/逐栈能力副本未接；`interactWithFluidHandler` 玩家背包仍只走手持栈。
- **物品/背包**：`InvWrapper`/`PlayerMainInvWrapper`/`giveItemToPlayer` 实装；玩家对象不会自动挂 `ITEM_HANDLER`（仅在 mod 自行 attach provider 时命中）；`InvWrapper` 无 `INBTSerializable`；`PlayerMainInvWrapper` 不广播容器菜单/不发 `PlayerContainerEvent`；溢出 `player.drop` 路径未在真实服务端实跑；`ItemStackHandler` 仍只有 NBT 快照回填。
- **EventBus**：`@HasResult` 跨监听器合并已证伪并撤销；`EventBusEngine`/`IEventListenerFactory` ASM 装配、`Event.getListenerList()`/`ListenerList`、真实异常策略（回调后重抛，shim 默认隔离继续）、`shutdown()/start()` FML 生命周期挂接仍缺。
- **其他形状桩**：`RegisterClientCommandsEvent`、`AttachCapabilitiesEvent` 通用派发、`ScreenEvent.Opening`/`GatherComponents` 回写；`ModList.getModFiles()/getModFileById()/getAllScanData()/forEachModFile()/applyForEachModFile()` 仍为形状桩，`getMods()` 返回 `List<ModContainer>`。
- **样本口径 / JarJar / AT**：同 §24.4（`CoordinatesDisplay` 靠失败链归因跳过、`ClientUtils.getClient()` 未提供、3 个 success 样本 `constructed=false`；AT `private`/`private-f` 不宽化、无映射 SRG 仅日志）。

## 26. 2026-12-21 Forge 残余收尾第二轮（round14 + round15，PR #18 增量）

### 26.1 基线与提交

- 分支 `longtail/forge-r13`（fork `Xmfjuejing-1145/Minecraft-Puzzle`，PR #18 → `SodiumMC:main` @ `094d312`）。
- 起点 `9216b65`（round13 三提交 `bb9f506` / `c7fc317` / `9216b65`，见 §25）；本轮两批增量：
  - **round14**（合并提交 `ff966dc`）：`8e79a30` 14-A Architectury 事件桥扩展（32 files, +3317/−159）→ `e167900` 14-B FluidUtil / 物品（13 files, +1097/−33）→ `ff966dc` 14-C EventBus / ModList（13 files, +959/−81）；14-D 为真实运行期验证，无仓库改动。
  - **round15**（合并提交 `2d464b6`）：`de1a6c6` 15-A Architectury 残余（27 files, +2390/−20）+ `a90bc9e` 自测扩到 187 断言 → `8a6a6ca` 15-B FluidUtil / 物品残余（6 files, +729/−20）→ `2d464b6` 15-C EventBus / ModList 残余（10 files, +666/−28）；15-D 为真实 Netty / 运行期验证，无仓库改动。
- 每条线在独立 worktree（`E:\Minecraft-Puzzle-wt\r13-{a-arch,b-fluid,c-eventbus,d-e2e}`、`r15-{a-arch,b-fluid,c-eventbus,d-netty}`）完成，分报告与证据在 `E:\_puzzle-scratch\r14\`、`E:\_puzzle-scratch\r15\`；均未触碰 `tools/kernel_gate.sh` 与本文件 / `docs/FORGE_COMPAT.md`（文档由主线在本节整合）。
- 本轮累计（相对 `9216b65`）：85 files，+9131 / −294（不含本节文档提交）；全部新增 / 修改 Java 文件为 Apache-2.0 + `WIP / experimental` 头。

### 26.2 验证结果（合并树 `2d464b6` 实跑）

- `./build.sh` → EXIT 0
- `./tools/kernel_gate.sh` → EXIT 0，**1291 checks / 0 failed**：
  - suite 合计 1197：`patch-rules` 35、`event-bridge` 40、`stub-tracker` 10、`platform-forge-family` 186、`at-srg` 34、`registry` 108、`attachment` 138、`network` 44、`payload-channel` 41、`config` 33、`config-socket` 13、`reload-listeners` 4、`fluid-item-handler` 250、`eventbus-semantics` 51、`architectury-support` 187、`bookshelf-shim` 23；
  - 另 `kernel-pipeline` 36、`kernel-mapping` 44、`client-only-guard` 14。
  - 对比 round13 基线（1011）：architectury-support 65 → 187（+122）、fluid-item-handler 192 → 250（+58）、attachment 128 → 138（+10）、eventbus-semantics 28 → 51（+23）、family 169 → 186（+17），其余不变。
- `./pdt audit` → EXIT 0，problems 0（92 tools / 1303 java / 218 compat）。
- 运行期（14-D / 15-D，未改仓库代码）：
  - Conformance Tier A 9/9 PASS；23 个专用服务端样本复跑 `entered_world` 23/23、success 17、skipped 6、failed 0（与 round12 逐项一致）。
  - 真实玩家进服登录 + 进入世界：**已验证**（两独立 JVM、真实 loopback TCP）。
  - 真实 MC Netty：收件人路由 `PLAYER`/`ALL`/`TRACKING_CHUNK`/`DIMENSION` 实测收达，`EXCEPT` 选路已跑（单玩家 `recipients=0`），`TRACKING_ENTITY` 未能观测第二追踪者；已注册类型的接收侧 codec 实测解码到达；Fabric `PayloadChannel` 与 Forge `SimpleChannel` C2S 实测到达，NeoForge / Architectury 回包未跑通（6 份日志计数 0）；在线模式认证**阻塞**（无 access token）。
  - 客户端矩阵：5/6 客户端样本干净进世界（`CoordinatesDisplay` 缺 boxlib `Renderer3D` 抛 `NoClassDefFoundError`）；`chat` / `open_creative` / `pick` / `setblock` 已验证，`place`/`use` 落到副手槽位 36 未被快捷栏扫描而未覆盖，`attack` / 开箱 / 快捷键未覆盖；3 张 854×480 非黑 PNG 截图，无像素差分基线。
- 未跑：Tier B 在线拉取（Modrinth CDN 超时、7 个 slug 无 1.21.1 Forge 构建）、`./pdt issues --fail-on P0` 在本轮代码树重跑。

### 26.3 改动摘要

- **14-A Architectury 事件桥扩展**（32 files）：`EventFactory` 按 13.0.8 语义重写（Guava `AbstractInvocationHandler`+`Proxy` fan-out、result / compound 首个 interrupt 短路否则 `pass()`、varargs 非空数组抛 `"array must be empty!"`）；`EventHandler.init()` 幂等订阅 `MinecraftForge.EVENT_BUS`（Server 生命周期、server / level / player tick、`PlayerLoggedIn/Out`、`RegisterCommands`、`BlockEvent.Break/EntityPlace`、`LivingDeath/Hurt`、`LootTableLoad`、`PlayerInteract` 四项）；`PlayerEvent` 补齐 15 字段；新增 common 事件（Block / Chat / Chunk / CommandPerform / CommandRegistration / Entity / Explosion / Interaction / Lightning / Loot）、客户端事件（`ClientLifecycleEvent` / `ClientTickEvent` / `ClientPlayerEvent` / `ClientGuiEvent` + `ClientEventHandler`）、ScreenAccess / Value 支撑类型；`SETUP` 经 `FMLCommonSetupEvent` 自动发布；`SERVER_LEVEL_*` 反射订阅 `LevelEvent$Load/$Unload/$Save`；`NetworkManager` typed payload 入站 + `NetworkChannel.register` 绑定接收器；`VanillaBackedRegistrar` pending listener + `LandingReplay`。
- **14-B FluidUtil / 物品**（13 files）：`FluidUtil.tryPickUpFluid` / `tryPlaceFluid`（两重载）/ `destroyBlockOnFluidPlacement` / `playBucketSound` + `SoundAction(s)` + `BlockFluidHandler` / `BucketPickupHandlerWrapper` / `LiquidContainerBlockFluidHandler`；`FluidType` 音效 / 放置 / 汽化钩子；`CapabilityAttachBridge.onEntity` 对 `Player` 自动挂兜底 `ITEM_HANDLER`（`PlayerItemHandlerProvider`）；`InvWrapper implements INBTSerializable<CompoundTag>`；`PlayerMainInvWrapper.insertItem` 服务端广播容器菜单 / 客户端 `setPopTime`；`giveItemToPlayer` 溢出 drop 自测实跑。
- **14-C EventBus / ModList**（13 files）：`IEventBusEngine` / `IEventListenerFactory` / `EventBusEngine` / `ListenerList` / `ReflectionListenerFactory` / `NamedEventListener` / `EventListenerHelper`；`Event.getListenerList()`；`ModList.getModFiles()/getModFileById()/getAllScanData()` 轻量快照并接通 `forEachModFile/applyForEachModFile`。
- **15-A Architectury 残余**（27 files + 自测）：新增 18 个 Forge 事件 / 管线类（`ServerChatEvent`、`CommandEvent`、`LevelEvent` Load/Unload/Save、`ExplosionEvent` Start/Detonate、`ChunkDataEvent` Save/Load、`EntityJoinLevelEvent`、`EntityEnterSectionEvent`、`EntityStruckByLightningEvent`、`FinalizeSpawnEvent`、`AnimalTameEvent`、`AdvancementEvent`、`ItemEntityPickupEvent`、`ItemTossEvent`、`PlayerContainerEvent`、`ClientStartedEvent`、`ClientStoppingEvent`、`ContainerScreenEvent`）；改 `BlockEvent`、`PlayerEvent`、`CustomizeGuiOverlayEvent`；改 `EventHandler` / `ClientEventHandler` / `EventFactory`、新增 `EventFactoryImpl`；`NetworkManager` 补 raw-buffer codec、buffer 双向 flow、live registryAccess 解析；`VanillaBackedRegistrar` 对 staged 未落地条目返回 null；`ArchitecturySupportSelfTest` 扩到 187 断言。
- **15-B FluidUtil / 物品残余**（6 files）：`FluidType` 静态注册表 + `forStack` + `isVaporizedOnPlacement` 真实逻辑 + `onVaporize` 守卫 + `defaultType` public + `defaultSound` 对 `FLUID_VAPORIZE` 返回 `FIRE_EXTINGUISH`；`FluidStack.getFluidType`；`FluidUtil.interactWithFluidHandler` 空手回退 `ITEM_HANDLER` 背包扫描 + `IItemHandlerModifiable` 写回；`BucketPickupHandlerWrapper.readBucketContent(Item)` 反射读取；自测新增 5 个 section（含 `InMemoryLevel` 真实 `Level` 写入 / 汽化 / 音效 / 真桶反射 / 主手 + 副手 + 背包回退）。
- **15-C EventBus / ModList 残余**（10 files）：`ASMClassLoader` + `AsmListenerFactory`（ASM 生成 `IEventListener` 包装类）；`EventBus` 默认工厂切 ASM、异常策略改为上报后重抛中止派发；`EventBusEngine` 按 ASM 包装类返回标志 2；`ModContainer` / `ModList` 补齐 forgespi 访问器形状 + `scanModClass` 反射填充注解 / 类集合；`ForgeLifecycleDriver` 新增 `shutdownModBuses()/resumeModBuses()` 并在 `FMLLoadCompleteEvent` 后挂接；`ForgeLoaderSupport` 构造后调用扫描填充。

### 26.4 残余缺口与诚实限制（round14 / round15 后，与 FORGE_COMPAT §7.8 对齐）

- **真实运行期**：在线模式认证阻塞（无 access token）；`TRACKING_ENTITY` 对第二追踪者的投递未观测；raw-buffer 未知 id fallback 未演练；NeoForge `NeoForgePayloads` / Architectury 回包 C2S/S2C 在真实 Netty 未跑通；客户端矩阵 1 个 `CoordinatesDisplay` 缺 boxlib `Renderer3D` 崩溃、`place` / `use` / `attack` / 开箱 / 快捷键未覆盖、无多 mod 客户端矩阵与逐帧 / 像素差分基线；Tier B 在线拉取未恢复。
- **Architectury**：仍只声明形状、无自动转发（可手动 invoker）的事件：`ChatEvent.*`、`CommandPerformEvent.EVENT`、`BlockEvent.FALLING_LAND`、`EntityEvent.LIVING_CHECK_SPAWN/ADD/ENTER_SECTION/ANIMAL_TAME`、`InteractionEvent.FARMLAND_TRAMPLE`、`ExplosionEvent.*`、`ChunkEvent.*`、`LightningEvent.STRIKE`、其余 14 个 `PlayerEvent` 字段、`CLIENT_STARTED/STOPPING/CLIENT_LEVEL_LOAD`、`DEBUG_TEXT_*` / `RENDER_CONTAINER_*`；`SERVER_LEVEL_*` 反射钩子只实测了类缺失安全跳过 + 手动 invoker；`EventFactory.attachToForge*` 形状桩；raw-buffer receiver 无入站 codec；`registryAccess()` 无头进程走 `BuiltInRegistries` 回退；物品注册表 landing 回放未实跑（以 `minecraft:sound_event` 验证），`get(id)` 对未落地条目仍回退 vanilla 默认；客户端桥只在 headless 进程显式 `init()` 验证。
- **FluidUtil / 物品**：世界写入 / 方块替换 / `destroyBlockOnFluidPlacement` / 汽化 / 桶音效只在 `InMemoryLevel`（unsafeAllocate）实跑，未对真实服务端 `Level` 实跑；`FluidType` 注册表是进程内静态 Map 非 Forge deferred register；流体 tag 汽化未建模；自定义 `Fluid` 子类以 `Fluids.LAVA` 代测；不发布 `PlayerContainerEvent`；`ItemStackHandler` 仍只有 NBT 快照；复杂组件 NBT 未单独覆盖。
- **EventBus / ModList**：无 ModLauncher 全局类转换管线（包装类在专用 `ASMClassLoader` 本地 define）；子类 / 访问转换器未落地；源文件启动器 `MemoryClassLoader` 与包装类加载器跨运行时包，非 public 订阅者回退反射（ASM 包装类仍生成并缓存）；真实 forgespi 接口本体不在类路径，仅访问器形状对齐；扫描数据来自已加载类反射，非 jar 字节码；`resumeModBuses()` 仅自测 / 恢复用；`ListenerList` 未建模 `Cache` 复制写与 phase 追踪。
- **样本口径 / JarJar / AT**：同 §24.4 / §25.4（`CoordinatesDisplay` 靠失败链归因跳过、`ClientUtils.getClient()` 未提供、3 个 success 样本 `constructed=false`；AT `private` / `private-f` 不宽化、无映射 SRG 仅日志）。

<!-- Minecraft Puzzle — Copyright (C) 2026 OMS Work! — AGPL-3.0-or-later + commercial license (see COMMERCIAL.md). WIP / incomplete. -->

# Minecraft Puzzle 交接文档

> ⚠️ **未完成（WIP）/ 实验性**：Minecraft Puzzle 仍是早期开发版本，功能不完整、已知问题很多，**请勿用于日常游玩**。
> 本文档最初更新于 2026-12-15 20:05（Round 22 进行中），后续进展见 §10（客户端离屏）与 §11（2026-12-17 PDT 通用化）；记录现状、最近改动、未决问题、调试手段与踩坑，供后续开发者无缝接手。

## 0. 一句话现状

- **项目**：Minecraft Puzzle —— 从零实现的 Minecraft 1.21.1 独立模组加载器，原生承载 Fabric / Forge / NeoForge 与自有格式 **PulMod（`.PulMod`）**；**不修改模组文件**（mods 字节级只读，靠运行时 ASM/AT/AW/compat 适配）。
- **许可/版权**：AGPL-3.0-or-later + 商业双许可（`LICENSE` / `COMMERCIAL.md` / `NOTICE.md`），版权 **OMS Work!**；所有源码文件头带 AGPL + WIP 标注，请保持。
- **仓库**：https://github.com/SodiumMC/Puzzle （本地 `/Users/e4mc/Documents/Puzzle`，分支 `main`，跟踪 `origin/main`）。
  - 远端地址：`origin https://github.com/SodiumMC/Puzzle.git`。本交接文档与当前全部改动已随本次提交推送；后续开发请按正常 `git pull --rebase` / `git push` 流程协作。
- **当前阶段**：Round 22「数据包可加载 / NeoForge ingredient 兼容」进行中。Round 21 的枚举扩展时序、ModConfigSpec、DataFix null guard 等修复保留在此前提交中。
- **当前构建状态**：2026-12-15 20:05 使用 JDK 21 执行 `./build.sh` **EXIT=0**（仅 4 个 unchecked 警告）。
- **最近一次真机验证（未含最后几项修复）**：带 `-Dpuzzle.packs.data=true` 的 devkit 世界加载仍会在数据包解析阶段中止；致命错误已从早先的 `NoClassDefFoundError: net/neoforged/neoforge/common/crafting/CompoundIngredient` 变为 Create 序列装配的 `IndexOutOfBoundsException: Index 0 out of bounds for length 0`（`SequencedRecipe.initFromSequencedAssembly(SequencedRecipe.java:49)`，包装后的加工配方物品 ingredient 列表为空）。详细见 §5。
- **最近一次可玩基线（Round 21，无数据包开关）**：r22 进世界 + 创造栏 + 放置 `create:cogwheel` **SUCCESS**；17 监听失败 / 2 订阅失败。后续改动后尚未重跑该项回归。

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
- Logo 重新设计为极简像素风：`docs/logo/` 下更新浅/深色 SVG+PNG、透明 `puzzle-mark.png`/favicon、`puzzle-logo-preview.png`，`make_logo.py` 重写，删除旧版多套 PNG 素材；README Logo 说明同步更新。新增 `docs/media/fonts/`（Monocraft.ttf、Cubic_11.ttf，供后续文档/素材使用；当前 `make_logo.py` 不引用它们，Logo 所需 Minecrafter 字体仍从 cdnfonts 运行时下载）。
- `README.md` 增加 `docs/HANDOVER.md` 开发者入口链接。

## 2. 环境 / 常用命令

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
- 禁止删除/改掉 AGPL + WIP 头与 `LICENSE`/`COMMERCIAL.md`/`NOTICE.md` 版权（OMS Work!）。
- 不要并发跑 devkit（共享 `/tmp/puzzle-devkit` 与 `session.log`，并发会互相覆盖日志/抢存档锁 → 看似“卡标题/无输出”）。先清理残留进程再启动。
- 不要把 `build/`、`run-test/`、`logs/`、`dist/`、`matrix/` 提交进 git（`.gitignore` 已覆盖大部分；`puzzle.jar`/`plus-shim.jar` 也在 gitignore）。
- `matrix/`、`run-*/logs/` 等为生成物不入库；临时测试文件在 `/tmp`（如 `/tmp/patch-test`、`/tmp/logo/`、`/tmp/puzzle-devkit/session.log`），不在仓库内。
- 用户偏好：少烧额度、批量修一批再跑一次验证、每步汇报；界面/结果要诚实（WIP 声明）。

## 7. 关键文件 / 目录索引

- `README.md`、`docs/HANDOVER.md`（本文档）、`docs/ARCHITECTURE.md`、`docs/MATRIX.md`、`docs/PROGRESS.md`、`docs/ROADMAP.md`、`docs/COMPATIBILITY.md`、`docs/PDT.md`、`docs/SCL.md`、`docs/afdian/*`、`docs/logo/*`、`docs/media/fonts/*`。
- 入口：`src/main/java/dev/puzzle/launch/Launch.java`、`src/main/java/dev/puzzle/boot/{Bootstrap,GameClassLoader,ModLoaderImpl,ModBootstrap,EnumExtensionLoader}.java`、`src/main/java/dev/puzzle/boot/plan/*`。
- 平台适配：`src/main/java/dev/puzzle/adapter/{fabric,neoforge,forge,nativeformat}/*`。
- 补丁/桥：`src/main/java/dev/puzzle/compat/*`（`CompatPatches.java` 集中注册；本轮涉及 `ItemCodecCompat`、`NeoForgeVanillaMembersCompat`、`StaticAccessorBridge`）、`neoforge-shim/src/**`、`fabric-api-shim/src/**`、`plus-shim/src/**`。
- ingredient 相关重点：
  - `neoforge-shim/src/net/neoforged/neoforge/common/crafting/`（物品 ingredient 实现 + `IngredientBridge`）
  - `neoforge-shim/src/net/neoforged/neoforge/fluids/crafting/`（流体 ingredient 实现）
  - `neoforge-shim/src/net/neoforged/neoforge/common/NeoForgeMod.java`（内置类型注册）
  - `neoforge-shim/src/net/neoforged/neoforge/registries/NeoForgeRegistries.java`、`DeferredHolder.java`
  - `neoforge-shim/src/dev/puzzle/bridge/NonNullListBridge.java` + `src/main/java/dev/puzzle/compat/NeoForgeVanillaMembersCompat.java`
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

> 相关提交（已推送到 `SodiumMC/Minecraft-Puzzle` `main`）：`8ffb3b7`、`c335842`。

- **配置注册**：`LaunchPlanner` 遍历 `classpath.nested()`，读取嵌套 Fabric mod 的 `fabric.mod.json`，按客户端/服务端环境过滤后把 mixin 配置加入 `LaunchPlan`；`fabric-transfer-api-v1.mixins.json` 等嵌套配置已能生效。Fabric API 跳过开关改为 `puzzle.mixins.skipFabricApi`（默认 `false`）。
- **隔离与容错**：`MixinEngine` 按配置准备，单个 mixin 应用失败时通过 `findFailingMixin` / `quarantineMixin` 移除该 mixin 并重试，其余 mixin 继续应用；冲突类异常（如 `@Redirect` 优先级冲突、其他 mod 合并方法后注入点失效）不再拖垮整个类。`GameClassLoader` 将当前 loader 传给 `MixinTransformer` 与 `MixinInterfaceStage`。
- **接口 / accessor mixin**：`MixinInterfaceRegistry` 只把 accessor mixin（全部方法均为 `@Accessor`/`@Invoker`）自身接口加入贡献，普通接口 mixin 只贡献父接口；`MixinEngine.engineOn()` 时禁用旧的 `MixinAccessorInjection`、`MixinInterfaceInjection`、`MixinInterfaceStage` 预注入，避免双重应用和 `cannot overwrite method` / `ClassCircularityError`。
- **Fabric refmap 动态改写**：`FabricMixinSupport.rewriteRuntimeMixinSelectors` 在运行时解析 refmap 选择器；`shapePreserving` 仅在 `Lowner;` 前缀时剥离 owner，保留 `method_xxx(L...;)V` 完整描述符（修复 Architectury `LivingDeathInvoker` 的 `Invalid name: )V`）；`@Accessor`/`@Invoker` 先按目标类的 intermediary owner 映射，再回退全局映射及 owner+descriptor 查找（修复 Moonlight `PoiTypeAccessor` 的 `comp_815` 歧义）。改动 `FabricRemapper.PIPELINE_VERSION` 到 `45` 以刷新缓存的重映射 jar。
- **NeoForge shim**：`BaseFlowingFluid` 补回 `Properties.block(Supplier)` 保存、`block()` 与 `createLegacyBlock(FluidState)`，`Source`/`Flowing` 委托父类；修复 Aeronautics `LevititeBlendNeoForge` 的 `AbstractMethodError`。`FluidInteractionRegistry` 增加 `INTERACTIONS` 字段供 Create accessor 使用。
- **服务端 95-mod 验证（`puzzle-server-mixin18.log`，使用 `run-mixed-mods-noap` 43 jar，排除 Android ARM64 原生库补丁 `sable-android-patch.jar`）**：到达 `Done (27.861s)!`；`LivingDeathInvoker`、`PoiTypeAccessor` 等 accessor/refmap 失败已消失。剩余约 13 个 mixin 被单个隔离，主因是真实 mod 冲突（如 Sable 合并 `Entity.getInBlockState` 后 Lithium 的 `INVOKE_ASSIGN` 注入点失效、C2ME 与 Lithium 的 `@Redirect` 优先级冲突），属预期隔离而非引擎崩溃。
- **未决**：服务端 `Done` 后关闭阶段仍出现 Fabric API 模块版本/签名不一致（`AbstractNetworkAddon.<init>(GlobalReceiverRegistry, String)` 的 `NoSuchMethodError`、`ServerLifecycleEvents.BEFORE_SAVE` 的 `NoSuchFieldError`）；完整 95-mod 包在 Windows 上仍会被 `sable-android-patch.jar` 的 Android ARM64 原生库拖崩，属包内平台问题，未改动原始 mods 目录。
- **遗留待清理**：`MixinEngine` 中仍有 `recreateTransformer`、`skipBrokenPlugins`、`accessorFromFailure`、`loadWithFallback`、`bindLabels` 等旧辅助/死代码，以及 `MixinTransformer` 的调试打印。

## 15. 2026-12-18 Forge API 层最小闭环（M4.1）与主类兼容修复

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

## 16. 2026-12-18 Forge 真实模组验证：Mouse Tweaks 2.26（客户端延迟构造 + ScreenEvent）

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

## 17. 2026-12-18 Forge 兼容第二批：EventBus 语义、配置层、客户端输入与五模组矩阵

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

## 18. 2026-12-18 Forge 兼容第三批：事件桥主体、渲染期事件、客户端构造时序对齐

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

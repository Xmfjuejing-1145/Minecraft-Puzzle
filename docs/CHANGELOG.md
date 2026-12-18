# Changelog

> ⚠️ **未完成（WIP）/ 实验性**：Minecraft Puzzle 仍是早期开发中的原型，功能不完整、已知问题较多，请勿用于日常游玩。以下为开发过程快照，部分数字/结论已过期；最新状态见 README 与 docs/MATRIX.md。

> ⚠️ **未完成（WIP）/ 实验性**：Minecraft Puzzle 仍处于早期开发阶段，功能不完整、存在大量已知问题，**请勿用于日常游玩**。本文档描述开发中状态，可能随时变化。

## 未发布（Unreleased）

### Forge API 层最小闭环（M4.1）

- `ForgeAdapter`：完整读取 `META-INF/mods.toml`（`modLoader` / `[[mods]]` / `[[dependencies.x]]` / `[[mixins]]`），扫描 `@Mod`、`@Mod.EventBusSubscriber`（`modid` / `bus` / client-only）与 `@OnlyIn(Dist.CLIENT)`；`modLoader` 非 javafml/lowcodefml 时明确拒绝。Forge 50+ 运行时即 Mojmap，1.21.1 Forge 模组无需重映射。
- 新增 `forge-shim/`：`net.minecraftforge.eventbus.api`（`IEventBus` / `EventBus` / `Event` / `@SubscribeEvent` …，`addListener(Consumer)` 用 TypeResolver 还原事件类型）、`net.minecraftforge.fml`（`@Mod`、`ModContainer`、`ModList`、`FMLJavaModLoadingContext`）、FML 生命周期事件、服务器生命周期事件、`ForgeRegistries` / `IForgeRegistry` / `DeferredRegister` / `RegistryObject` / `RegisterEvent`。
- 加载链路：`GameClassLoader` 把 `net.minecraftforge.` 纳入 local-first；`ModLoaderImpl` 对 `Platform.FORGE` 走 `ForgeLoaderSupport`（每模组独立事件总线、构造器注入 `IEventBus` / `ModContainer` / `FMLJavaModLoadingContext` / `Dist`、`@Mod.EventBusSubscriber` 静态订阅）；`RegistryBootstrapBridge` 驱动 `ForgeRegisterEventDriver` 与 `ForgeLifecycleDriver`；`FabricLifecycleHooks` 把服务器生命周期转发到 `MinecraftForge.EVENT_BUS`；`Bootstrap.fireClientSetup` 触发 `FMLClientSetupEvent`。
- 新增 `forge-demo/`（`modId=forgedemo`）：`DeferredRegister` 注册物品 + `FMLCommonSetupEvent` / `FMLLoadCompleteEvent` 模组总线监听 + `MinecraftForge.EVENT_BUS` 监听 `ServerStartedEvent`，在服务端与客户端离屏冒烟中均验证通过（0 ERROR）。
- `Launch`：客户端主类替换新增 `cpw.mods.bootstraplauncher.` / `cpw.mods.modlauncher.` 前缀，NeoForge/Forge 合并版版本 json 可直接启动不再需要改 `mainClass`。

### Forge 真实模组兼容：Mouse Tweaks 2.26（首个真实样本）

- `ForgeAdapter`：读取 `META-INF/MANIFEST.MF`（折行展开）把 `MixinConfigs` 并入 mixin 配置列表；顶层标量只取首个 `[[block]]` 之前；支持未加引号的 `clientSideOnly=true`；`${file.jarVersion}` 用 `Implementation-Version` 替换（缺省 `0.0NONE`）。
- `clientSideOnly` 模组：服务端清空入口点与 mixin 并输出 warning；客户端延迟到 `Minecraft.<init>` 的 `ClientInit` → `ModLoaderImpl.initializeClient()` 再构造，订阅者合并为 `clientSubscriber` 同批注册，构造后由 `ForgeLifecycleDriver.fireLate(container)` 补发 FML 早段生命周期事件。
- 新增 `net.minecraftforge.client.event.ScreenEvent`（`MouseButtonPressed` / `MouseButtonReleased` / `MouseDragged` / `MouseScrolled` 及 Pre/Post，Pre 带 `@Cancelable`）；`Event.isCancelable()` 按 `@Cancelable` 注解自动判定；`MinecraftForge.registerConfigScreen(Function/BiFunction)` 接收配置屏工厂。
- 屏幕输入桥：新增 `ForgeScreenEvents` 与客户端 mixin `ForgeScreenInputMixin`（`AbstractContainerScreen`）、接口 mixin `ForgeContainerInputMixin`（`ContainerEventHandler`），`ThreadLocal` 防 `super` 嵌套重复派发，Pre 取消后不触发 Post；调试开关 `-Dpuzzle.debug.forge.screen=true`。
- 验证：Mouse Tweaks 2.26 服务端 `clientSideOnly -> skipped` + `Done (1.152s)!`；客户端离屏加载 mixin、生成 `run-test/config/MouseTweaks.cfg`、`fired late forge lifecycle events for mousetweaks`、`title screen reached at tick 35`，0 ERROR。
- 新增 `docs/FORGE_COMPAT.md`（兼容方案：现状、架构、API 分层 P0–P4、里程碑 F0–F5、风险与下一步）；`tools/pdt-go/audit.go` 的 `extraRoots` 加入 `forge-shim/src`。

## 0.1.0 — 首个可交付版本

### 加载与运行时

- 两阶段启动（`Launch` 安装/去混淆 → `Bootstrap` 类加载/模组），服务端与客户端均验证。
- Fabric 适配器：intermediary → Mojmap 重映射（内容寻址缓存）、注解/refmap/描述符/indy 重写、
  Access Widener v1/v2、Mixin 0.8.7 + MixinExtras。
- NeoForge 适配器与 shim：事件总线、`DeferredRegister`、动态注册表、config、loot、网络等。
- 运行时补丁管线统一为 `CompatPatches.apply`（类加载器与 Mixin 服务共用同一顺序）。
- 现代 JDK 诊断：启动打印运行时版本；类版本不匹配时输出 `JDK VERSION MISMATCH` 横幅与修复方式。

### 兼容性（模组矩阵，mixed 包）

- PulMod 原生模组格式：`.PulMod` 归档后缀（兼容旧 `.jar`），元数据 `META-INF/puzzle.mod.json`。
- 服务端 / 客户端：361 个模组加载，**0 失败**，`booted=True`。
- 参考镜像回归（RIR）：11/11 场景通过（含 `matrix-server` / `matrix-client` / `mod-integrity` / `world`）。
- 单机进入世界验证通过；模组文件只读（SHA-256 校验）。

### 已知限制

- Forge 仅识别与解释，不加载。
- 隔离项：`lithostitched`、`netherportalfix`（共有）；`BadOptimizations`、`embeddium`、
  `handcrafted`、`indium`（客户端）。
- 多人游戏连接仍不完整；单机进世界已验证。

### 工具

- `tools/mod_matrix.py`：混合加载器模组矩阵（服务端/客户端、隔离、报告）。
- `tools/reference_check.py`：RIR 场景、基线更新、挂起诊断。
- `tools/package.py`：生成 `dist/Puzzle-<version>/` 与 zip。

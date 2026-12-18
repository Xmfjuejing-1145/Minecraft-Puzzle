<!-- Minecraft Puzzle — Copyright (C) 2026 OMS Work! — AGPL-3.0-or-later + commercial license (see COMMERCIAL.md). WIP / incomplete. -->

# Forge 兼容方案（Minecraft 1.21.1 / Forge 52.x）

> 目标：在不修改任何模组 jar 的前提下，让 Puzzle 直接识别、加载并运行 1.21.1 的 javafml Forge 模组。
> 本文档基于 2026-12-18 仓库现状与真实 Forge 1.21.1 参考件（`forge-1.21.1-52.1.21`、`fmlcore/fmlloader/javafmllanguage 1.21.1-52.1.21`、`eventbus 6.2.33`、`forgespi 7.1.5`）整理；参考件只放在本机 `.puzzle-cache/forge-ref/`，不入库、不打包。

## 0. 结论先行

- **可行性**：Forge 50（1.20.6）起运行时改用 Mojang 官方映射，1.21.1 Forge 模组的字节码命名空间与 Puzzle 运行的 Mojmap 一致，**不需要重映射**——这是 Forge 能与 Fabric/NeoForge 同级原生承载的前提。
- **规模**：参考件里顶层 `net.minecraftforge.*` 类共 **849 个**（不含内部类；universal jar 2415 个条目），但启动一个 mod 真正会用到的核心面集中在 5 个包：`eventbus`、`fml`、`registries`、`event.*`、`common.*`。其余大多是客户端渲染辅助、数据生成器与 gametest，可以按需桩化。
- **策略**：不一次性复刻整个 Forge。**事件总线 + 注册表 + 生命周期 + 事件桥**四件套先行；shim 只提供 API 形状，不重复实现游戏逻辑，一律委托给已有的 NeoForge shim / compat / Fabric API shim。
- **当前进度**：F0 垂直切片已落地（`forge-demo` 全链路通过），并完成**首个真实 Forge 模组验收**——Mouse Tweaks 2.26 在离屏客户端加载运行到标题界面（`title screen reached at tick 35`），服务端识别 `clientSideOnly` 并安全跳过（`Done (1.152s)!`）；详见 §1.3。

## 1. 现状盘点（2026-12-18）

### 1.1 已有可复用基础设施

- 两阶段启动 `Launch → Bootstrap`、`GameClassLoader`（child-first 白名单 + 运行时 ASM 补丁）、自研 Mixin 引擎、AccessWidener/AT。
- NeoForge shim（`neoforge-shim/src`，523 个源文件）与 Fabric API shim（`fabric-api-shim/src`）：事件总线、生命周期驱动、注册表驱动、网络/能力/流体的既有实现。
- 注册与生命周期窗口：`RegistryBootstrapBridge` 挂在 `BuiltInRegistries.bootStrap()` 头尾；`RegisterEventDriver` / `LifecycleEventDriver` 已经稳定服务 95-mod 混合包。
- 1.21.1 Mojmap 游戏 jar（`run-test/.puzzle/game/minecraft-1.21.1-mojmap.jar`）与可用的 JDK 21 环境。

### 1.2 已落地改动

**F0 最小闭环**

| 位置 | 作用 |
|---|---|
| `src/main/java/dev/puzzle/adapter/forge/ForgeAdapter.java` | 解析 `META-INF/mods.toml`（`modLoader`、`[[mods]]`、`[[dependencies.*]]`、`[[mixins]]`）；全 jar 扫 `@Mod` / `@Mod.EventBusSubscriber` / `@OnlyIn`；识别 JarJar bundle |
| `forge-shim/src/net/minecraftforge/**`（43 个类） | `eventbus.api`（`Event` / `IEventBus` / `EventPriority` / `SubscribeEvent` / `GenericEvent` / `@Cancelable`）、`eventbus.EventBus`、`fml`（`@Mod`、`ModContainer`、`ModList`、`ModLoadingContext`、`FMLJavaModLoadingContext`、FML 生命周期事件、`ForgeLifecycleDriver`）、`registries`（`ForgeRegistries`、`IForgeRegistry`、`DeferredRegister`、`RegistryObject`、`RegisterEvent`、`ForgeRegisterEventDriver`）、`impl`（`ForgeLoaderSupport`、`ForgeEvents`、`ForgeScreenEvents`）、`common.MinecraftForge`、`client.event.ScreenEvent`、`event.server.*`、`api.distmarker.*` |
| `src/main/java/dev/puzzle/boot/ModLoaderImpl.java` | `FORGE` 分支：入口点交给 `ForgeLoaderSupport.instantiate`，订阅者交给 `ForgeLoaderSupport.registerSubscribers` |
| `src/main/java/dev/puzzle/compat/RegistryBootstrapBridge.java` | 启动窗口内调用 `ForgeRegisterEventDriver.fire()` 与 `ForgeLifecycleDriver.fire()` |
| `src/main/java/dev/puzzle/boot/Bootstrap.java` | 客户端初始化追加 `ForgeLifecycleDriver.postClientSetup()` |
| `fabric-api-shim/.../FabricLifecycleHooks.java` | 服务端生命周期事件同步投递到 `ForgeEvents`（`MinecraftForge.EVENT_BUS`） |
| `src/main/java/dev/puzzle/boot/GameClassLoader.java` | `localFirst` 白名单加入 `net.minecraftforge.`，保证 mod 与 shim 看到同一份类实例 |
| `build.sh` | `forge-shim/src` 与 Fabric/NeoForge shim 共同编译；新增 `forge-demo` 构建，产出 `run-test/mods/forgedemo.jar` |
| `forge-demo/` | 示例 Forge 模组：`mods.toml` + `@Mod` + `DeferredRegister` + MOD / FORGE 两类订阅者 |

**真实模组支持（Mouse Tweaks 驱动的第一批缺口）**

| 位置 | 作用 |
|---|---|
| `ForgeAdapter` | 读取 `META-INF/MANIFEST.MF`（折行展开），把 `MixinConfigs:` 并入 mixin 配置列表；顶层标量只取首个 `[[block]]` 之前；支持未加引号的 `clientSideOnly=true`；`${file.jarVersion}` 用 `Implementation-Version` 替换（缺省 `0.0NONE`） |
| `ForgeAdapter` + `ModLoaderImpl` | `clientSideOnly=true`：服务端清空入口点/mixin 并记 warning；客户端把 `@Mod` 类放入 `client` 入口点、订阅者合并为 `clientSubscriber`，延迟到 `Minecraft.<init>`（`ClientInit` → `ModLoaderImpl.initializeClient()`，此时 `Minecraft.getInstance()` 已可用）再构造并注册订阅者 |
| `ForgeLoaderSupport` + `ForgeLifecycleDriver.fireLate(container)` | 延迟构造完成后补发 FML 早段生命周期事件（`FMLCommonSetupEvent` → `InterModEnqueueEvent` → `InterModProcessEvent`） |
| `forge-shim/.../client/event/ScreenEvent.java` | `ScreenEvent` + `MouseInput` + `MouseButtonPressed` / `MouseButtonReleased` / `MouseDragged` / `MouseScrolled` 及各自 `Pre` / `Post`（`Pre` 标 `@Cancelable`，`MouseButtonPressed.Post` 带 `wasHandled()`） |
| `forge-shim/.../eventbus/api/Event.java` + `Cancelable.java` | `Event.isCancelable()` 通过 `ClassValue` 检测事件类是否带 `@Cancelable` |
| `forge-shim/.../impl/ForgeScreenEvents.java` | `mouseClickedPre/Post`、`mouseReleasedPre/Post`、`mouseDraggedPre/Post`、`mouseScrolledPre/Post`；`ThreadLocal ACTIVE` 防 `super` 嵌套重复派发，Pre 取消后不触发 Post；调试开关 `-Dpuzzle.debug.forge.screen=true` |
| `fabric-api-shim/.../ForgeScreenInputMixin.java`（`AbstractContainerScreen`）+ `ForgeContainerInputMixin.java`（接口 mixin `ContainerEventHandler`） | 在 1.21.1 原版鼠标输入入口注入 `ForgeScreenEvents`；`puzzle.mixins.json` 的 `client` 列表注册 |
| `forge-shim/.../common/MinecraftForge.java` | 新增 `registerConfigScreen(Function)` / `registerConfigScreen(BiFunction)`（`CONFIG_SCREENS`、`configScreenCount()`） |
| `tools/pdt-go/audit.go` | `extraRoots` 增加 `forge-shim/src`（本机无 Go 工具链，未本地构建验证） |

### 1.3 验证基线（2026-12-18）

- **`forge-demo` 服务端**（`run-test`）：`Done (3.559s)`；`[ForgeDemo] constructed` → `registered 2 Forge event subscriber class(es)` → `registered forgedemo:puzzle_forge_item` → `common setup, item present=true` → `load complete (MOD bus subscriber)` → `registry lookup=forgedemo:puzzle_forge_item` → `server started` + game-bus subscriber 触发；无异常。
- **`forge-demo` 客户端（离屏 `-Dpuzzle.offscreen=true`）**：`title screen reached at tick 37`；`FMLLoadCompleteEvent`、MOD 总线静态订阅者与注册表查询均正常。
- **真实模组 Mouse Tweaks 2.26（`MouseTweaks-forge-mc1.21-2.26.jar`，仅引用 13 个 Forge 类，旧式 `Manifest MixinConfigs`）**：
  - 服务端：`Forge mod mousetweaks is clientSideOnly -> skipped on server`、`loading Mouse Tweaks 2.26 (mousetweaks, Forge)` + `warning: clientSideOnly -> skipped on server`，随后 `Done (1.152s)!`，0 ERROR / 0 Exception。
  - 客户端离屏：`Forge mod mousetweaks -> client yalter.mousetweaks.forge.MouseTweaksForge (clientSideOnly)`；`ForgeContainerInputMixin` 成功注入 `ContainerEventHandler`、`ForgeScreenInputMixin` 成功注入 `AbstractContainerScreen`；模组自带 `mousetweaks.mixins.json:AbstractContainerScreenAccessor` 成功应用；`[Mouse Tweaks] Main.initialize()` → 生成 `run-test/config/MouseTweaks.cfg` → `fired late forge lifecycle events for mousetweaks` → `initialised mousetweaks` → `title screen reached at tick 35`，0 ERROR。
  - 已知无害告警：`mousetweaks.mixins.json` 声明 `compatibilityLevel: JAVA_17` 而类文件版本为 65（Java 21），Mixin 仅打印 WARN 并正常应用。
- **构建注意**：`./build.sh` 需设置 `PUZZLE_VERSION_JSON` 指向 1.21.1-NeoForge 版本 json（显式依赖 `authlib:6.0.54`）；不设时库去重会选到 `.minecraft/libraries` 里的 `authlib-7.0.63`（record 版 `GameProfile`，无 `getName()`），导致 neoforge-shim 的两处既有代码编译失败（与 Forge 改动无关）。

## 2. 目标与边界

**支持**

- Minecraft 1.21.1；Forge 51.x / 52.x（以 52.1.21 为参考基线）。
- `javafml` 元数据（`lowcodefml` 只识别不执行脚本）；`clientSideOnly=true`（客户端延迟构造，服务端跳过）。
- `META-INF/mods.toml` 与 `META-INF/jarjar/` 嵌套模组。
- `META-INF/MANIFEST.MF` 的 `MixinConfigs` 与 `mods.toml [[mixins]]` 声明的 Mixin 配置。
- `META-INF/accesstransformer.cfg`（现有 `AccessWidener` 读取器已能读取，需真实模组验证）。

**明确不做 / 暂不做**

- 1.20.4 及更早需要 SRG 重映射的 Forge 模组（字节码命名空间不匹配）。
- Kotlin for Forge / coremod / 自定义 `ITransformer` / 旧版 ASM 核心修改。
- 复刻 Forge 对原版类的全部补丁方法（`IForgeBlock`、`IForgeItemStack`、`IForgeEntity` 等扩展接口）——这属于 `compat/` 补丁面，必须由真实模组缺失驱动，逐项补齐。

## 3. 总体架构

```
mods/*.jar
  │
  ├─ ForgeAdapter ──► ModDescriptor(platform=FORGE, main / client / subscriber / subscriberClient
  │                       / clientSubscriber, depends, mixins, jar)
  │
  ├─ ModLoaderImpl.dispatch(FORGE)
  │     └─ ForgeLoaderSupport.instantiate(className, loader, modId)
  │           ├─ ModList/ModContainer：每个 mod 一个 net.minecraftforge.eventbus.EventBus
  │           ├─ FMLJavaModLoadingContext.push(context)  → 构造器注入 IEventBus / ModContainer / Dist / 无参
  │           └─ 构造器返回后 pop()，延迟构造的模组补发 ForgeLifecycleDriver.fireLate(container)
  │
  ├─ ModLoaderImpl.initializeClient()（Minecraft.<init> 内 ClientInit 触发）
  │     └─ 仅 clientSideOnly 模组：构造 @Mod、注册 clientSubscriber、补发 FML 早段事件
  │
  ├─ ForgeLoaderSupport.registerSubscribers(...)
  │     ├─ @Mod.EventBusSubscriber(bus = MOD)     → 该 mod 的 mod bus
  │     └─ @Mod.EventBusSubscriber(bus = FORGE，默认) → MinecraftForge.EVENT_BUS（共享游戏总线）
  │
  ├─ 注册表：BuiltInRegistries.bootStrap() 窗口
  │     ├─ NeoForge RegisterEventDriver → 既有 DeferredRegister 队列 + flushAll（Forge 的 DeferredRegister 也入此队列）
  │     └─ ForgeRegisterEventDriver → 按 rank 排序遍历 BuiltInRegistries，向所有 Forge mod bus post RegisterEvent
  │
  ├─ 生命周期：ForgeLifecycleDriver
  │     ├─ 公共：FMLCommonSetupEvent → InterModEnqueueEvent → InterModProcessEvent → [专用服] FMLDedicatedServerSetupEvent → FMLLoadCompleteEvent
  │     ├─ 客户端（Bootstrap.fireClientSetup）：FMLClientSetupEvent → FMLLoadCompleteEvent
  │     └─ fireLate(container)：给 Minecraft.<init> 后才构造的 clientSideOnly 模组补发早段事件
  │
  └─ 游戏事件：既有 Bridge / FabricLifecycleHooks → ForgeEvents → MinecraftForge.EVENT_BUS.post(...)
       屏幕输入：AbstractContainerScreen / ContainerEventHandler Mixin → ForgeScreenEvents → ScreenEvent.Mouse*
```

**关键决策**

1. **事件总线自研同步实现，不引入 Forge 的 eventbus jar**：真实 eventbus 依赖 ModLauncher service、模块系统与类字节码转换（`EventSubclassTransformer`），直接塞进 Puzzle 的类加载器只会增加不确定性。用 Jodah `TypeResolver`（`libs/typetools-0.6.3.jar`）解析 lambda 的泛型事件类型，与 NeoForge shim 的 `EventBus` 同思路。代价：`EventPriority` 排序、`receiveCanceled` 过滤、`Event.HasResult` 等语义要在 F1 补齐（`@Cancelable` 自动识别已落地）。
2. **注册走 NeoForge 统一队列**：Forge 的 `DeferredRegister` 内部委托给 `net.neoforged.neoforge.registries.DeferredRegister`，由已经验证过的 `flushAll` 在 `bootStrap` 窗口内落表；同时单独发 `RegisterEvent` 兼容直接监听注册事件的 mod。
3. **Forge 事件类自建 + 按需桥接**：`net.minecraftforge.event.*` 与 `net.neoforged.neoforge.event.*` 的类名、构造器、字段并不一致（例如 Forge 的 `TickEvent` 有 `Phase` 与 `ServerTickEvent` / `LevelTickEvent` / `PlayerTickEvent` 内部类），不能复用 NeoForge 事件类。做法是在 `ForgeEvents` 里加 `postXxx` 方法，在现有 Bridge 的触发点追加调用。
4. **类加载隔离**：`GameClassLoader.localFirst` 增加 `net.minecraftforge.` 前缀，防止父加载器里出现另一份 shim 类；`PlatformContextClassLoader.of(Platform.FORGE, ...)` 已有 `forge` 身份包装。
5. **Dist 枚举差异**：Forge 1.21.1 的 `net.minecraftforge.api.distmarker.Dist` 只有 `CLIENT` / `DEDICATED_SERVER`（NeoForge 是 `CLIENT` / `SERVER`），构造器注入按 Forge 的取值。
6. **配置桥**：`ForgeConfigSpec` 基于 NightConfig，与 NeoForge 的 `ModConfigSpec` 不是同一套 API。短期提供 `ModLoadingContext.registerConfig` 的可调用桩（`registerConfigScreen` 已可接收并计数），再评估桥到 NeoForge `ConfigSpecCompat`。
7. **`clientSideOnly` 延后构造**：真实 Forge 1.21.1 在 `Minecraft.<init>` 内由 `ClientModLoader` 调 `FMLClientSetup` 前的 `gatherAndInitializeMods` 构造模组；Puzzle 的 `bootStrap()` 窗口里 `Minecraft.instance` 尚为空，因此把 `clientSideOnly` 模组的构造推迟到 `ClientInit`（`Minecraft.<init>` 已给 `instance` 赋值、`reloadStateTracker.startReload` 之前）。

## 4. API 分层与优先级

| 层级 | 目标 | 代表 API | 状态 |
|---|---|---|---|
| P0 启动链 | 能被识别、实例化、跑完生命周期 | `mods.toml`、`@Mod`、`FMLJavaModLoadingContext`、`IEventBus` / `addListener(Consumer)`、`@SubscribeEvent`、`FML*Event`、`ModList` / `ModContainer`、`Dist`、`clientSideOnly`、`Manifest MixinConfigs` | ✅ 已覆盖（真实模组 Mouse Tweaks 验证）；细节缺口见 F1 |
| P1 注册与通用 API | 能注册内容、查注册表、不崩 | `DeferredRegister`（`createOptional` / `makeRegistry` / `RegistryHolder`）、`RegistryObject.create(...)`、`IForgeRegistry` 全量方法、`RegisterEvent.getForgeRegistry()`、`DistExecutor`、`ModLoadingContext.registerConfig` / `registerConfigScreen` / `ForgeConfigSpec`、`InterModComms`、`ObfuscationReflectionHelper`、`FMLEnvironment` / `FMLPaths` | ◐ 部分 |
| P2 通用事件 | 常见玩法 mod 的监听器能收到事件并运行 | `TickEvent.*`、`PlayerEvent.*`、`Living*Event`、`BlockEvent.BreakEvent / PlaceEvent`、`PlayerInteractEvent.*`、`BuildCreativeModeTabContentsEvent`、`LootTableLoadEvent`、`AttachCapabilitiesEvent`、`RegisterCommandsEvent`、`TagsUpdatedEvent` | ✗ 仅 `event.server.*` 5 个 |
| P3 扩展面 | 物品 / 方块 / 流体 / 能力 / 网络 / 客户端渲染 | `ScreenEvent`（✅ Mouse 系列）、`IItemHandler` / `ItemStackHandler` / `ItemHandlerHelper`、`FluidStack` / `FluidType` / `FluidUtil`、`Capability` / `RegisterCapabilitiesEvent` / `ForgeCapabilities`、`SimpleChannel` / `NetworkRegistry`、`client.event.*` 其余、`client.model.*`、`RenderGuiOverlayEvent` / `RenderLevelStageEvent` | ◐ 仅 Mouse Tweaks 所需子集 |
| P4 工具 / 数据 | datagen、loot modifier、world modifier、gametest、permission | `common.data.*`、`common.loot.*`、`common.world.*`、`server.permission.*`、`gametest.*` | ✗ 低优先级，按需桩化 |

参考件包规模（顶层类，不含内部类）：`event/entity` 70、`fml/loading` 63、`client/model` 63、`client/event` 52、`common/util` 32、`fml` 31、`common/extensions` 31、`common` 30、`common/crafting` 26、`registries` 25、`event` 23、`network` 20、`eventbus` 16。

## 5. 里程碑与验收

### F0 垂直切片（已完成）

- 验收：`forge-demo` 在 `run-test` 服务端 + 离屏客户端全链路日志（见 §1.3）。

### F1 运行时 API 补齐（进行中）

1. **EventBus 语义**：`EventPriority` 排序（`HIGHEST → LOWEST`，`MONITOR` 最后）与 `@SubscribeEvent(priority=...)` 生效；`@Cancelable` 自动识别（✅ 已做）；`receiveCanceled` 过滤；`Event.HasResult` 接口；`BusBuilder`；`unregister` 至少记录可移除的监听器句柄。
2. **FML API 补齐**：`ModLoadingContext.registerConfig / registerDisplayTest / extension()`；`ModContainer` 实现 `IModInfo` 常用方法（版本、显示名）；`ModList.getMods()` 返回 `IModInfo` 列表、`isLoaded`、`size`、`getModFileById` 桩；`FMLEnvironment` / `FMLPaths`（`FMLPaths.CONFIGDIR.get()` 等）/ `FMLLoader` / `LogicalSide`；`DistExecutor`；`InterModComms`。
3. **ForgeAdapter 完善**：
   - ✅ `${file.jarVersion}` 替换（`Implementation-Version`，缺省 `0.0NONE`）。
   - ✅ 顶层标量只取第一个 `[[...]]` 之前的内容。
   - ✅ `MixinConfigs` 从 `META-INF/MANIFEST.MF` 读取并展开折行。
   - ✅ `clientSideOnly` 识别。
   - `[[mods]]` 支持多个 mod 条目（多 mod jar），过滤内置依赖（`forge` / `minecraft` / `java`）后再记录 depends。
   - JarJar bundle 只注册容器 + 递归发现嵌套 mod（已有），补 `${file.jarVersion}` 与 nested 路径处理验证。
4. **默认容器修复**：`registerSubscribers` 先于 `instantiate` 时会给容器留一份空 bus，`instantiate` 需先补 bus 再构造；目前实现已处理，补日志与测试。
5. `net.minecraftforge.common.ForgeMod` 最小桩与 `net.minecraftforge.common.util.*` 常用类（`FakePlayerFactory` 等），按真实模组需求增补。

### F2 事件桥 + 配置（1–2 天）

- 建一份 `ForgeEvents` 桥接清单并在现有 Fabric/NeoForge Bridge 触发点追加调用：
  - 服务端：`Server*`（✅ 已接）、`TickEvent.ServerTickEvent` / `LevelTickEvent` / `PlayerTickEvent`、`RegisterCommandsEvent`、`PlayerEvent.PlayerLoggedInEvent` / `PlayerLoggedOutEvent`、`LivingDeathEvent`、`LivingDamageEvent` / `LivingHurtEvent`、`BlockEvent.BreakEvent` / `PlaceEvent`、`PlayerInteractEvent.*`、`BuildCreativeModeTabContentsEvent`、`TagsUpdatedEvent`。
  - 每个事件类按真实 Forge 1.21.1 的字段/构造器对齐（用 `javap` 对参考件核对）。
- `ForgeConfigSpec`：先支持 `Builder.define / defineInRange / defineList / comment / translation / push / pop / build / configure` + `ModLoadingContext.registerConfig`，把 `ForgeConfigSpec` 的首层值读出来交给 NeoForge 的 `ModConfigSpec` / `ConfigTracker`（或提供可读写的内存配置，保证 mod 启动不 NRE）。Mouse Tweaks 自带简易配置未走 `ForgeConfigSpec`，仍需新模组驱动。

### F3 客户端事件与渲染（2–3 天）

- `client.event.*` 常用事件（`RegisterKeyMappingsEvent`、`RegisterMenuScreensEvent`、`RegisterColorHandlersEvent`、`EntityRenderersEvent`、`RegisterClientReloadListenersEvent`、`RegisterParticleProvidersEvent`、`RenderLevelStageEvent`…）复刻类形状，并在 `ClientRegistrationDriver` / 现有 NeoForge 客户端事件桥处追加 `MinecraftForge.EVENT_BUS.post(...)`。
- `ScreenEvent` 其余子类（`Opening` / `Init` / `Render` / `RenderInventoryBackground` / `KeyPressed` / `KeyReleased` / `CharacterTyped` / `MouseButtonInput` 等）按真实模组补齐；现有 Mouse 四类（Pressed / Released / Dragged / Scrolled）已在离屏客户端中确认 Mixin 注入成功（事件实际派发路径待带交互的测试确认）。
- 客户端生命周期已有 `ForgeLifecycleDriver.postClientSetup()` 钩子；补 `FMLClientSetupEvent.enqueueWork` 的线程语义验证。
- 客户端注册表事件（`RegisterClientExtensionsEvent` 等）按真实模组缺口补齐。

### F4 能力 / 网络 / 流体 / 物品（按真实模组缺口驱动）

- 薄桥优先：Forge `Capability` / `ICapabilityProvider` 对齐 NeoForge `net.neoforged.neoforge.capabilities` 的现有实现；`SimpleChannel` / `NetworkRegistry` 对齐现有 NeoForge payload 桥；`IItemHandler` / `ItemStackHandler` 可先独立实现；`FluidStack` / `FluidUtil` 转接 NeoForge 流体现有类。
- 每个新增类都先由真实模组报错触发，不做“预防性大而全”。

### F5 真实 Forge 模组回归矩阵

- 已建立 `matrix/forge/mods`，首个样本 **Mouse Tweaks 2.26** 已验证（见 §1.3）。
- 继续从 Modrinth 1.21.1 Forge 分类抽样轻量模组（AppleSkin、Controlling、Jade、Patchouli、FerriteCore 等）加入 `matrix/forge/mods`。
- 每轮走 `build.sh → 服务端 → 离屏客户端 → ./pdt issues --fail-on P0 → ./pdt audit`（本机无 Go 时用 `javap`/日志堆栈人工统计缺失类）。注：`tools/pdt-go/audit.go` 已把 `forge-shim/src` 加入 `extraRoots`，需在有 Go 工具链环境重建 `./pdt` 后生效。
- 每个模组记录：能识别 / 能实例化 / 生命周期走完 / 进服无异常 / 可交互。

## 6. 风险与坑

1. **Forge 与 NeoForge 事件类不能机械复用**：包名相近，字段/内部类不同；必须按真实 jar 的 `javap` 签名逐个建类，避免“类存在但方法签名对不上”的 `NoSuchMethodError`。
2. **默认总线差异**：Forge `@Mod.EventBusSubscriber` 默认 `Bus.FORGE`（共享游戏总线），NeoForge 默认 `Bus.GAME`；订阅者路由时注意 `modid` 属性为空时归属扫描到它的 mod。
3. **构造器注入上下文**：`FMLJavaModLoadingContext.get()` 依赖 ThreadLocal push/pop；如果 mod 在静态初始化器或别的线程里取上下文会拿到 fallback 容器；真实 Forge 还支持 `@Mod` 构造器参数 `IEventBus` / `ModContainer` / `Dist` / `FMLJavaModLoadingContext`，需要逐一对齐。
4. **`DeferredRegister.register(bus)` 目前是 no-op**：真实 Forge 是在 bus 上监听 `RegisterEvent` 并在事件里注册；当前实现依赖统一 `flushAll` 时机，只适用于启动窗口内的静态注册。动态注册 / 数据包阶段的延迟注册暂不支持，F1 需补监听逻辑或写清限制。
5. **双 shim 同名类**：`neoforge-shim/src/net/minecraftforge/fml/config/ModConfig.java` 已存在（服务 Fabric 的 ForgeConfigAPIPort 路径）；forge-shim 不能再建同名 `ModConfig`，新增 `net.minecraftforge.*` 类前先确认 neoforge-shim 是否已有。依赖方向只能是 forge-shim → neoforge-shim。
6. **原版类补丁面**：真实 mod 常直接调用 `stack.getCapability(...)`、`level.getCapability(...)`、`IForgeBlock` 扩展方法、`ForgeHooks.*`。这些要靠 `compat/` 的运行时补丁或桥接，类级 `pdt missing` 扫不出来，需要日志堆栈 + 方法级扫描。
7. **Mixin**：Forge 1.21.1 的 mixin 配置可来自 `mods.toml [[mixins]]`、`META-INF/MANIFEST.MF` 的 `MixinConfigs` 等（均已支持）；Mouse Tweaks 的 `mousetweaks.mixins.json` 声明 `JAVA_17` 而类版本 65，只产生无害 WARN；接口 mixin 注入 `ContainerEventHandler` 默认方法在 Sponge Mixin 0.8.7 + Puzzle 自研 MixinService 下已实测成功。
8. **启动扫描成本**：`ForgeAdapter.findModClasses` 会读取 jar 内全部 class 的注解头，大型 Forge jar（>30MB）会拉长发现阶段；必要时按包名/缓存优化。
9. **`clientSideOnly` 时序**：只靠 `Minecraft.<init>` 的 `ClientInit` 才构造模组；若模组构造里访问的客户端对象早于该钩子初始化，可能 NPE，需要按真实模组日志再提前钩子。服务端永远跳过 `clientSideOnly` 模组的 mixin 与入口点。
10. **构建环境**：本机 `.minecraft/libraries` 混有多个 authlib 版本，`./build.sh` 不设 `PUZZLE_VERSION_JSON` 会选到 `authlib-7.0.63` 导致 neoforge-shim 编译失败；这是环境问题，不属于 Forge 兼容改动。
11. **只读与许可**：禁止改 mods jar；`forge-shim/**` 每个源文件保留 AGPL-3.0-or-later + WIP 头；参考件不提交。

## 7. 下一步（按顺序）

1. 在有 Go 工具链环境跑 `go build` 更新 `./pdt` 并执行 `./pdt audit`，确认 `audit.go` 新增的 `forge-shim/src` 扫描通过。
2. 给 `forge-demo` 增加 F1 验收点：带优先级的监听器、`@Cancelable` 自建事件、`DeferredRegister.createOptional`、`DistExecutor`，用同一套服务端 + 离屏客户端脚本验证。
3. ForgeAdapter / EventBus 剩余项：`receiveCanceled` / `Event.HasResult` / `BusBuilder`、多 mod jar 条目、`ModList` `IModInfo`。
4. F1.2 常用 FML API 类（`FMLEnvironment` / `FMLPaths` / `DistExecutor` / `InterModComms`）；然后进入 F2 事件桥与 `ForgeConfigSpec`。
5. 下载第二批真实 1.21.1 Forge 轻量模组进 `matrix/forge/mods`，按缺失类/堆栈 TopN 推进 F2/F3/F4（如 AppleSkin → `RegisterColorHandlersEvent` / `RenderGuiOverlayEvent`，Controlling → `ScreenEvent` 其余子类 / `RegisterKeyMappingsEvent`）。
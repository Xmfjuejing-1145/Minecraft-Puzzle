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

### Forge 兼容第二批：EventBus 语义、配置层、客户端输入与五模组矩阵

- **EventBus**：监听器带 `priority` / `receiveCanceled` / owner，按 `HIGHEST → ... → MONITOR` 派发；事件取消后仅 `receiveCanceled=true` 的监听器继续；`@SubscribeEvent` 属性生效；`unregister(Object)` 按 owner 移除；新增 `BusBuilder` / `IEventExceptionHandler`。
- **FML API**：新增 `DistExecutor`（SafeSupplier/SafeRunnable/SafeCallable/SafeReferent）、`InterModComms`、`IExtensionPoint.DisplayTest`、`LogicalSide`、`FMLEnvironment`、`FMLPaths`、`FMLConfig`、`FMLLoader`、`IConfigSpec`、`ModConfigEvent`、`ForgeConfigSpec`（NightConfig 3.8.1）与 `ModLoadingContext.registerConfig / registerExtensionPoint`；`ForgeLifecycleDriver` 加载 `config/<modid>-<type>.toml` 并投递 `ModConfigEvent`。
- **ForgeConfigSpec**：`Builder.define / defineInRange / defineList / comment / translation / push / pop / build / configure` 与 Boolean/Int/Double/ConfigValue 齐全；`ModLoadingContext.registerExtensionPoint` 支持 `ConfigScreenHandler.ConfigScreenFactory`。
- **客户端输入与网络**：新增 `InputEvent`（`Key`、`MouseButton.Pre/Post`）、`ClientPlayerNetworkEvent`（`LoggingIn/LoggingOut/Clone`）、`KeyModifier`、`IKeyConflictContext`、`KeyConflictContext`、`ForgeInputEvents`；新增 mixin `ForgeKeyboardHandlerMixin`（`KeyboardHandler`）、`ForgeMouseHandlerMixin`（`MouseHandler`），`ClientPacketListenerMixin` 投递登录/登出；`ClientTickBridge` 驱动 `TickEvent.ClientTickEvent.Pre/Post`。
- **ScreenEvent 键盘**：`ScreenEvent.KeyPressed / KeyReleased` Pre/Post；Post 取消按键算 handled；新增 `ForgeScreenKeyMixin`（`Screen`），`ForgeContainerInputMixin` 增加 `keyReleased` 注入。
- **客户端事件/API**：新增 `RegisterKeyMappingsEvent`（`ForgeLifecycleDriver.postClientSetup()` 开头发出，委托 NeoForge 注册事件）、`TickEvent`（1.21.1 完整形状）、`ConfigScreenHandler`、`RenderTooltipEvent.GatherComponents`、`CustomizeGuiOverlayEvent.Chat`、`BuildCreativeModeTabContentsEvent`、`MutableHashedLinkedMap`；后三类目前仅类形状、暂无触发桥。
- **ModList / ModContainer / ForgeAdapter**：`ModList` 增加 `getModObjectById` / `getModContainerByObject` / `forEachModContainer` / `forEachModInOrder` / `applyForEachModContainer`；`ModContainer` 增加 `getMod / setMod / getNamespace` 与元数据；`ForgeAdapter` 支持一个 jar 多个 `[[mods]]` 条目并过滤内置依赖（`forge` / `minecraft` / `java`）。
- **KeyMappingCompat**：同时补 NeoForge 与 Forge（`net/minecraftforge/client/settings/IKeyConflictContext` + `KeyModifier`）两套 KeyMapping 构造描述符，修复 DayCount 的 `NoSuchMethodError`。
- **forge-demo F1 验收**：新增 `PriorityDemoEvent` / `CancelableDemoEvent` / `UnregisterDemoEvent`，服务端日志验证优先级顺序、`receiveCanceled`、注销与 `DistExecutor`。
- **真实模组矩阵**：`MouseTweaks-forge-mc1.21-2.26`、`guiscalekeys-forge-1.21.1-1.0.0.1`、`tagtooltips-forge-1.21.1-1.2.0`、`1.21.1-macrokeybinds-1.3.1`、`DayCount-1.6.2-Forge-mc1.21` 五个模组离屏客户端全部加载并注册五个按键、读取 DayCount 配置到 `Loading daycount client config`、`title screen reached at tick 35`，0 ERROR；服务端 `tagtooltips` / `mousetweaks` 按 `clientSideOnly` 跳过，`Done (1.121s)!`。`CoordinatesDisplay-forge-13.2.0` 依赖外置 BoxLib，暂移出独立矩阵。
- **文档**：`docs/FORGE_COMPAT.md` 更新 F1–F3 状态、API 分层与下一步；`docs/COMPATIBILITY.md`、`docs/HANDOVER.md` §17 同步。

### Forge 兼容第三批：事件桥主体、渲染期事件、客户端构造时序对齐

- **EventBus**：新增 `HasResult` 接口与 `Event.Result { DENY, DEFAULT, ALLOW }`，`Event.hasResult()` 按接口判定。
- **服务端事件桥**：`TickEvent.ServerTickEvent` / `LevelTickEvent` / `PlayerTickEvent`（Pre/Post，逐层逐玩家）、`PlayerEvent.PlayerLoggedInEvent` / `PlayerLoggedOutEvent`（`PlayerList` 补丁）、`LivingHurtEvent` / `LivingDeathEvent`（`LivingEntity.hurt` 补丁，改量与取消生效）、`BlockEvent.BreakEvent`（`ServerPlayerGameMode.useItemOn` 补丁，取消即拒绝破坏）、`RegisterCommandsEvent`、`TagsUpdatedEvent`，新增 `EntityEvent` / `LivingEvent` / `PlayerInteractEvent` 类层次。
- **客户端**：`RenderTooltipEvent.GatherComponents` 真正触发（`ItemStack.getTooltipLines` 注入，vanilla `Component` 与 `Either<FormattedText, TooltipComponent>` 双向转换）、`CustomizeGuiOverlayEvent.Chat`（`ChatComponent.render` 偏移生效）、`ScreenEvent.Init.Post`（`Screen.init` RETURN）；新增 `ForgeClientEvents` 与 `RegisterClientCommandsEvent` 形状类。
- **创造模式标签页**：`BuildCreativeModeTabContentsEvent` 真正触发（`accept(ItemStack/ItemLike/Supplier)`），无监听器时零影响。
- **客户端构造时序**：改为**客户端侧所有 Forge 模组统一延迟到 `Minecraft.<init>`（`ClientInit`）构造**，对齐真实 Forge `ClientModLoader` 时序（CoordinatesDisplay 的 `Minecraft.getInstance()` NPE 因此消除）；构造后补发 `RegisterEvent` 与 `DeferredRegister.flushAll`。专用服务端保持 bootstrap 期构造。
- **vanilla 侧补方法**：`BucketItem.getFluid()`、`EntityType.getTags()` 通过运行时补丁提供（Forge 用 AT 加的方法）；新增 `ForgeMod` 最小桩与 `ObfuscationReflectionHelper`。
- **验证**：服务端 6 个 Forge 模组加载 `Done (1.328s)!`，事件桥实跑 `[ForgeDemo] commands registering` / `tags updated` / `level tick` / `server tick`；离屏客户端六模组 + BoxLib 全部构造、13 个按键注册、`title screen reached at tick 37`、0 ERROR；`[ForgeDemo] screen init post` / `tooltip gather fired` / `tooltip probe lines=1` 证明渲染期事件确有派发。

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

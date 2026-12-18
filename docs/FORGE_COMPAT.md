<!-- Minecraft Puzzle — Copyright (C) 2026 OMS Work! — AGPL-3.0-or-later + commercial license (see COMMERCIAL.md). WIP / incomplete. -->

# Forge 兼容方案（Minecraft 1.21.1 / Forge 52.x）

> 目标：在不修改任何模组 jar 的前提下，让 Puzzle 直接识别、加载并运行 1.21.1 的 javafml Forge 模组。
> 本文档基于 2026-12-18 仓库现状与真实 Forge 1.21.1 参考件（`forge-1.21.1-52.1.21`、`fmlcore/fmlloader/javafmllanguage 1.21.1-52.1.21`、`eventbus 6.2.33`、`forgespi 7.1.5`）整理；参考件只放在本机 `.puzzle-cache/forge-ref/`，不入库、不打包。

## 0. 结论先行

- **可行性**：Forge 50（1.20.6）起运行时改用 Mojang 官方映射，1.21.1 Forge 模组的字节码命名空间与 Puzzle 运行的 Mojmap 一致，**不需要重映射**——这是 Forge 能与 Fabric/NeoForge 同级原生承载的前提。
- **规模**：参考件里顶层 `net.minecraftforge.*` 类共 **849 个**（不含内部类；universal jar 2415 个条目），但启动一个 mod 真正会用到的核心面集中在 5 个包：`eventbus`、`fml`、`registries`、`event.*`、`common.*`。其余大多是客户端渲染辅助、数据生成器与 gametest，可以按需桩化。
- **策略**：不一次性复刻整个 Forge。**事件总线 + 注册表 + 生命周期 + 事件桥**四件套先行；shim 只提供 API 形状，不重复实现游戏逻辑，一律委托给已有的 NeoForge shim / compat / Fabric API shim。
- **当前进度**：F0/F1 基本完成，F2 核心（配置 + 客户端输入/网络事件）与 F3 首批（键盘/鼠标/Tick/按键注册）已落地。五个真实 1.21.1 Forge 模组（Mouse Tweaks 2.26、GuiScaleKeys、TagTooltips、MacroKeybinds、DayCount）在离屏客户端矩阵中全部加载并注册按键到标题界面（`title screen reached at tick 35`，0 ERROR）；服务端 `clientSideOnly` 模组安全跳过（`Done (1.121s)!`）；详见 §1.3。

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

**F1 / F2 第二批（五个真实模组驱动）**

| 位置 | 作用 |
|---|---|
| `forge-shim/.../eventbus/EventBus.java`、`api/BusBuilder.java`、`api/IEventExceptionHandler.java` | 监听器带 `priority` / `receiveCanceled` / owner：按 `HIGHEST → HIGH → NORMAL → LOW → LOWEST → MONITOR` 派发，取消后仅 `receiveCanceled=true` 的监听器继续；`@SubscribeEvent` 的优先级/取消属性生效；`unregister(Object)` 按 owner 移除；`BusBuilder` 与异常处理器桩 |
| `forge-shim/.../fml/`（`DistExecutor`、`InterModComms`、`IExtensionPoint`、`LogicalSide`、`loading/*`） | `DistExecutor` 的 SafeSupplier/SafeRunnable/SafeCallable/SafeReferent；`InterModComms`（`IMCMessage`）；`IExtensionPoint.DisplayTest`；`FMLEnvironment` / `FMLPaths`（基于 `-Dpuzzle.gameDir`）/ `FMLConfig` / `FMLLoader` |
| `forge-shim/.../common/ForgeConfigSpec.java`、`impl/ForgeConfigRegistry.java`、`fml/event/config/ModConfigEvent.java` | 基于 NightConfig 3.8.1 的 `ForgeConfigSpec`（Builder / ConfigValue / BooleanValue / IntValue / DoubleValue 等）；`ModLoadingContext.registerConfig` 登记；`ForgeLifecycleDriver` 加载 `config/<modid>-<type>.toml` 并投递 `ModConfigEvent.Loading/Reloading` |
| `forge-shim/.../client/event/InputEvent.java`、`ClientPlayerNetworkEvent.java`、`client/settings/KeyModifier.java`、`IKeyConflictContext.java`、`KeyConflictContext.java`、`impl/ForgeInputEvents.java` | 键盘 `InputEvent.Key`、`InputEvent.MouseButton.Pre/Post`；`ClientPlayerNetworkEvent.LoggingIn/LoggingOut/Clone`；按键冲突上下文与修饰键；新增 mixin `ForgeKeyboardHandlerMixin`（`KeyboardHandler`）、`ForgeMouseHandlerMixin`（`MouseHandler`），`ClientPacketListenerMixin` 投递登录/登出 |
| `forge-shim/.../event/TickEvent.java`、`client/event/RegisterKeyMappingsEvent.java`、`client/ConfigScreenHandler.java`、`client/event/RenderTooltipEvent.java`、`client/event/CustomizeGuiOverlayEvent.java`、`event/BuildCreativeModeTabContentsEvent.java`、`common/util/MutableHashedLinkedMap.java` | 完整 1.21.1 `TickEvent` 形状（Client/Server/Level/Player/RenderTick + Pre/Post + Type/Phase）；`RegisterKeyMappingsEvent`（委托 NeoForge 注册事件）；`ConfigScreenHandler`（`ConfigScreenFactory` 两种构造）；后三类仅类形状（暂无触发桥） |
| `fabric-api-shim/.../lifecycle/ClientTickBridge.java`、`compat/TickEventsCompat.java` | 客户端 `Minecraft` 构造时注入 `ClientTickBridge.pre/postClientTick`，转发 NeoForge `TickEventBridge` 与 `TickEvent.ClientTickEvent.Pre/Post` |
| `forge-shim/.../client/event/ScreenEvent.java`、`impl/ForgeScreenEvents.java`、`ForgeScreenKeyMixin.java`、`ForgeContainerInputMixin.java` | 新增 `KeyPressed` / `KeyReleased` Pre/Post；Post 取消使按键计为 handled（handled=true 时清理 ACTIVE、不派发 Post）；`Screen.keyPressed` 与 `ContainerEventHandler.keyReleased` 注入 |
| `forge-shim/.../fml/ModList.java`、`ModContainer.java`、`impl/ForgeLoaderSupport.java` | `ModList` 增加 `getModObjectById` / `getModContainerByObject` / `forEachModContainer` / `forEachModInOrder` / `applyForEachModContainer`；`ModContainer` 增加 `getMod` / `setMod` / `getNamespace` 与元数据；`ModList` 等支持真实模组的对象查询 |
| `ForgeLifecycleDriver.postClientSetup()` | 先发 `RegisterKeyMappingsEvent(Minecraft.getInstance().options)`，再发 `FMLClientSetupEvent` / `FMLLoadCompleteEvent` |
| `src/main/java/dev/puzzle/adapter/forge/ForgeAdapter.java` | 支持一个 jar 内多个 `[[mods]]` 条目；依赖记录时过滤内置依赖（`forge` / `minecraft` / `java`） |
| `src/main/java/dev/puzzle/compat/KeyMappingCompat.java` | 同时补 NeoForge 与 Forge（`net/minecraftforge/client/settings/IKeyConflictContext` + `KeyModifier`）两套 `KeyMapping` 构造描述符，`NoSuchMethodError` 消除 |
| `forge-demo/` | 新增 `PriorityDemoEvent` / `CancelableDemoEvent` / `UnregisterDemoEvent` 与 `ForgeDemo` F1 验收（优先级、取消、receiveCanceled、注销、DistExecutor） |

**F2/F3 第三批（事件桥主体 + 渲染桥 + vanilla 侧补方法）**

| 位置 | 作用 |
|---|---|
| `forge-shim/.../eventbus/api/HasResult.java`、`Event.java` | `Event.Result { DENY, DEFAULT, ALLOW }` 与 `HasResult` 接口，`Event.hasResult()` 按接口判定 |
| `forge-shim/.../event/TickEvent.java` + `impl/ForgeEvents.java` | `ServerTickEvent` / `LevelTickEvent`（逐 `ServerLevel`）/ `PlayerTickEvent`（逐玩家）Pre/Post 真正触发 |
| `forge-shim/.../event/entity/living/*`、`event/entity/player/*`、`event/level/BlockEvent.java`、`event/EntityEvent.java` | `LivingEvent` / `LivingHurtEvent` / `LivingDeathEvent`、`PlayerEvent.PlayerLoggedInEvent` / `PlayerLoggedOutEvent`、`PlayerInteractEvent`、`BlockEvent.BreakEvent` |
| `forge-shim/.../event/RegisterCommandsEvent.java`、`event/TagsUpdatedEvent.java` | 命令注册与标签重载事件，已接触发点 |
| `src/main/java/dev/puzzle/compat/GameEventCompat.java` | 在 `ServerPlayerGameMode.useItemOn` 注入 `BlockEvent.BreakEvent`（取消即拒绝破坏并回调 `Exp` 掉落）；`LivingEntity.hurt` 注入 `LivingHurtEvent`（改量/取消生效）与 `LivingDeathEvent` |
| `src/main/java/dev/puzzle/compat/ForgePlayerEventCompat.java` | `PlayerList.placeNewPlayer` / `remove` 注入登录/登出事件（Fabric shim 无 `ServerPlayConnectionEvents`，直接补丁原版入口） |
| `src/main/java/dev/puzzle/compat/ForgeCommandsCompat.java`、`ForgeTagsUpdatedCompat.java` | 命令注册阶段与标签更新阶段投递 `RegisterCommandsEvent` / `TagsUpdatedEvent` |
| `fabric-api-shim/.../ForgeItemStackTooltipMixin.java`、`ForgeChatComponentMixin.java`、`ForgeScreenInitMixin.java` | `ItemStack.getTooltipLines` → `RenderTooltipEvent.GatherComponents`（vanilla `Component` 与 `Either<FormattedText, TooltipComponent>` 互转）；`ChatComponent.render` → `CustomizeGuiOverlayEvent.Chat`（`posX/posY` 生效）；`Screen.init` RETURN → `ScreenEvent.Init.Post` |
| `forge-shim/.../impl/ForgeClientEvents.java`、`impl/ForgeCreativeTabDriver.java`、`event/BuildCreativeModeTabContentsEvent.java` | 客户端事件桥入口；创造模式标签页内容事件真正触发（`accept(ItemStack/ItemLike/Supplier)`，无监听器时零影响） |
| `forge-shim/.../client/event/RegisterClientCommandsEvent.java` | 客户端命令注册事件（BoxLib 依赖），已保形状 |
| `src/main/java/dev/puzzle/compat/BucketItemFluidCompat.java`、`EntityTypeGetTagsCompat.java` | Forge 给 vanilla 类加的方法：`BucketItem.getFluid()`（读私有 `content`）、`EntityType.getTags()`（`wrapAsHolder(this).tags()`），均为运行时补丁 |
| `src/main/java/dev/puzzle/boot/ModLoaderImpl.java` | **客户端侧所有 Forge 模组统一延迟到 `ClientInit` 构造**（对齐真实 Forge 的 `ClientModLoader` 时序）；构造后补发 `RegisterEvent`（`fireForLateBuses`）与 `DeferredRegister.flushAll` |
| `forge-shim/.../common/ForgeMod.java`、`utility/ObfuscationReflectionHelper.java` | `ForgeMod` 最小桩、`ObfuscationReflectionHelper`（`findField/getPrivateValue/setPrivateValue`） |

### 1.3 验证基线（2026-12-18）

- **`forge-demo` 服务端**（`run-test`）：`Done (3.559s)`；`[ForgeDemo] constructed` → `registered 2 Forge event subscriber class(es)` → `registered forgedemo:puzzle_forge_item` → `common setup, item present=true` → `load complete (MOD bus subscriber)` → `registry lookup=forgedemo:puzzle_forge_item` → `server started` + game-bus subscriber 触发；无异常。
- **`forge-demo` 客户端（离屏 `-Dpuzzle.offscreen=true`）**：`title screen reached at tick 37`；`FMLLoadCompleteEvent`、MOD 总线静态订阅者与注册表查询均正常。
- **真实模组 Mouse Tweaks 2.26（`MouseTweaks-forge-mc1.21-2.26.jar`，仅引用 13 个 Forge 类，旧式 `Manifest MixinConfigs`）**：
  - 服务端：`Forge mod mousetweaks is clientSideOnly -> skipped on server`、`loading Mouse Tweaks 2.26 (mousetweaks, Forge)` + `warning: clientSideOnly -> skipped on server`，随后 `Done (1.152s)!`，0 ERROR / 0 Exception。
  - 客户端离屏：`Forge mod mousetweaks -> client yalter.mousetweaks.forge.MouseTweaksForge (clientSideOnly)`；`ForgeContainerInputMixin` 成功注入 `ContainerEventHandler`、`ForgeScreenInputMixin` 成功注入 `AbstractContainerScreen`；模组自带 `mousetweaks.mixins.json:AbstractContainerScreenAccessor` 成功应用；`[Mouse Tweaks] Main.initialize()` → 生成 `run-test/config/MouseTweaks.cfg` → `fired late forge lifecycle events for mousetweaks` → `initialised mousetweaks` → `title screen reached at tick 35`，0 ERROR。
  - 已知无害告警：`mousetweaks.mixins.json` 声明 `compatibilityLevel: JAVA_17` 而类文件版本为 65（Java 21），Mixin 仅打印 WARN 并正常应用。
- **五个真实模组离屏客户端矩阵**（`MouseTweaks-forge-mc1.21-2.26`、`guiscalekeys-forge-1.21.1-1.0.0.1`、`tagtooltips-forge-1.21.1-1.2.0`、`1.21.1-macrokeybinds-1.3.1`、`DayCount-1.6.2-Forge-mc1.21`，均放 `matrix/forge/mods`）：
  - 五个模组全部识别并加载：DayCount 配置 `accepted Forge config daycount-client.toml` → `loaded Forge config daycount-client.toml for daycount (CLIENT, corrections=12)` → `Loading daycount client config`（证明 `ModConfigEvent` 已触发）；`subscribers of daycount: [MainConfig]`、`registered 4 Forge event subscriber class(es)`。
  - 按键注册（`RegisterKeyMappingsEvent`）：`key.daycount.day_count`、`key.guiscalekeys.decrease_scale` / `increase_scale`、`key.com.thomas7520.macrokeybinds.openoptions.desc`、`key.tagtooltips.show_tag_tooltip` 均输出 `forge key mapping registered`。
  - 注入：`ForgeScreenKeyMixin` → `Screen`、`ForgeContainerInputMixin` → `ContainerEventHandler`、`ForgeScreenInputMixin` → `AbstractContainerScreen`、`ForgeKeyboardHandlerMixin` → `KeyboardHandler`、`ForgeMouseHandlerMixin` → `MouseHandler`；`title screen reached at tick 35`，0 ERROR / 0 Exception。
  - 服务端：`tagtooltips` 与 `mousetweaks` 输出 `clientSideOnly -> skipped on server`，`macrokeybinds` / `daycount` / `guiscalekeys` 正常加载，`Done (1.121s)!`，0 ERROR。
- **`forge-demo` F1 验收**：服务端日志 `[ForgeDemo] priority HIGHEST handler ran` → `priority LOWEST handler ran` → `cancelable handler cancels event` → `cancelable listener (receiveCanceled=true) still received canceled event` → `unregistered listener received first post` → `DistExecutor client branch executed`。
- **已知缺口 / 不再是问题**：
  - `DayCount` 原先的 `NoSuchMethodError: KeyMapping.<init>(String, IKeyConflictContext, Type, int, String)` 已通过 `KeyMappingCompat` 补 Forge 描述符解决。
  - `CoordinatesDisplay-forge-13.2.0.jar` 依赖外置库 BoxLib（`dev.boxadactle.boxlib.gui.config.BOptionScreen`），作为非独立样本移出当前矩阵；需另补 BoxLib 后再纳入。
  - `mousetweaks.mixins.json` 声明 `compatibilityLevel: JAVA_17` 仅打印无害 Mixin WARN；三个 demo 模型缺失 `FileNotFoundException` WARN 与 `EntityModelLayerImpl` 探针提示为既有现象。
- **第三批（六个真实模组 + BoxLib，2026-12-18）**：
  - 服务端（`macrokeybinds` / `daycount` / `guiscalekeys` / `boxlib` / `coordinatesdisplay` / `forgedemo`，`clientSideOnly` 的 `mousetweaks` / `tagtooltips` 跳过）：`Done (1.328s)!`；事件桥实跑 `[ForgeDemo] commands registering`、`[ForgeDemo] tags updated`、`[ForgeDemo] level tick`、`[ForgeDemo] server tick`。
  - 离屏客户端：六个真实模组全部构造（`fired late forge lifecycle events for <mod>`），`RegisterKeyMappingsEvent` 注册 **13** 个按键（含 CoordinatesDisplay 的 8 个 `key.coordinatesdisplay.*`），新 mixin `ForgeItemStackTooltipMixin` / `ForgeChatComponentMixin` / `ForgeScreenInitMixin` 全部注入，`title screen reached at tick 37`，**0 ERROR / 0 Exception**。
  - 新增事件实测：`[ForgeDemo] screen init post (RealmsNotificationsScreen)` / `(TitleScreen)`、`[ForgeDemo] tooltip gather fired (no crash)`、`tooltip probe lines=1`（`RenderTooltipEvent.GatherComponents` 与 `ScreenEvent.Init.Post` 确有派发）。
  - `CoordinatesDisplay` 由 BoxLib 支撑后不再 NPE，配置屏扩展点与按键全部就绪；**它没有声明 `clientSideOnly`，专用服务端构造期访问 `Minecraft` 实例仍会失败**（Puzzle 记录 `mod coordinatesdisplay failed ...` 并继续启动，不致命；真实 Forge 也不会让这类模组跑在专用服务端）。
  - 已知限制：`PlayerTickEvent` 尚未在「有玩家进服」场景实测（离屏客户端不进世界、专用服务端无玩家）；`RegisterClientCommandsEvent` 仅保形状无触发桥；`BuildCreativeModeTabContentsEvent` 的刷新路径只在进服后触发（无头矩阵无法覆盖）。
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
| P0 启动链 | 能被识别、实例化、跑完生命周期 | `mods.toml`、`@Mod`、`FMLJavaModLoadingContext`、`IEventBus` / `addListener(Consumer)`、`@SubscribeEvent`、`FML*Event`、`ModList` / `ModContainer`、`Dist`、`clientSideOnly`、`Manifest MixinConfigs` | ✅ 已覆盖（Mouse Tweaks、TagTooltips、DayCount 等 5 个真实模组验证） |
| P1 注册与通用 API | 能注册内容、查注册表、不崩 | `DeferredRegister`（`createOptional` / `makeRegistry` / `RegistryHolder`）、`RegistryObject.create(...)`、`IForgeRegistry` 全量方法、`RegisterEvent.getForgeRegistry()`、`DistExecutor`、`ModLoadingContext.registerConfig` / `registerConfigScreen` / `ForgeConfigSpec`、`InterModComms`、`ObfuscationReflectionHelper`、`FMLEnvironment` / `FMLPaths` | ◐ 配置（ForgeConfigSpec + TOML + ModConfigEvent）、DistExecutor、InterModComms、FMLPaths/Environment 已落地；`DeferredRegister` 注册事件语义、ObfuscationReflectionHelper 待补 |
| P2 通用事件 | 常见玩法 mod 的监听器能收到事件并运行 | `TickEvent.*`、`PlayerEvent.*`、`Living*Event`、`BlockEvent.BreakEvent / PlaceEvent`、`PlayerInteractEvent.*`、`BuildCreativeModeTabContentsEvent`、`LootTableLoadEvent`、`AttachCapabilitiesEvent`、`RegisterCommandsEvent`、`TagsUpdatedEvent` | ◐ `Server/Level/PlayerTickEvent`、`PlayerLoggedIn/Out`、`LivingHurt/Death`、`BlockEvent.BreakEvent`、`RegisterCommandsEvent`、`TagsUpdatedEvent`、`BuildCreativeModeTabContentsEvent` 已接；`PlayerInteractEvent` 已建类、`PlaceEvent`/`LootTableLoadEvent`/`AttachCapabilitiesEvent` ✗ |
| P3 扩展面 | 物品 / 方块 / 流体 / 能力 / 网络 / 客户端渲染 | `ScreenEvent`（Mouse + Key + Init）、`IItemHandler` / `ItemStackHandler` / `ItemHandlerHelper`、`FluidStack` / `FluidType` / `FluidUtil`、`Capability` / `RegisterCapabilitiesEvent` / `ForgeCapabilities`、`SimpleChannel` / `NetworkRegistry`、`client.event.*` 其余、`client.model.*`、`RenderGuiOverlayEvent` / `RenderLevelStageEvent` | ◐ `ScreenEvent`（鼠标/键盘/Init）、`RenderTooltipEvent.GatherComponents`、`CustomizeGuiOverlayEvent.Chat`、`RegisterKeyMappingsEvent`、`InputEvent`、`ClientPlayerNetworkEvent` 已接；能力/网络/流体与渲染阶段事件 ✗ |
| P4 工具 / 数据 | datagen、loot modifier、world modifier、gametest、permission | `common.data.*`、`common.loot.*`、`common.world.*`、`server.permission.*`、`gametest.*` | ✗ 低优先级，按需桩化 |

参考件包规模（顶层类，不含内部类）：`event/entity` 70、`fml/loading` 63、`client/model` 63、`client/event` 52、`common/util` 32、`fml` 31、`common/extensions` 31、`common` 30、`common/crafting` 26、`registries` 25、`event` 23、`network` 20、`eventbus` 16。

## 5. 里程碑与验收

### F0 垂直切片（已完成）

- 验收：`forge-demo` 在 `run-test` 服务端 + 离屏客户端全链路日志（见 §1.3）。

### F1 运行时 API 补齐（基本完成）

1. **EventBus 语义**：✅ `EventPriority` 排序（`HIGHEST → ... → MONITOR`）与 `@SubscribeEvent(priority=...)` 生效；✅ `@Cancelable` 自动识别；✅ `receiveCanceled` 过滤；✅ `unregister(Object)` 按 owner 移除；✅ `BusBuilder` / `IEventExceptionHandler`。`Event.HasResult` 待做。
2. **FML API 补齐**：✅ `ModLoadingContext.registerConfig / registerExtensionPoint`；✅ `ModContainer` 元数据与 `getMod/setMod/getNamespace`；✅ `ModList` `getModObjectById` / `forEachModContainer` 等查询；✅ `FMLEnvironment` / `FMLPaths` / `FMLConfig` / `FMLLoader` / `LogicalSide`；✅ `DistExecutor`；✅ `InterModComms`；✅ `IExtensionPoint.DisplayTest`。
3. **ForgeAdapter 完善**：
   - ✅ `${file.jarVersion}` 替换（`Implementation-Version`，缺省 `0.0NONE`）。
   - ✅ 顶层标量只取第一个 `[[...]]` 之前的内容。
   - ✅ `MixinConfigs` 从 `META-INF/MANIFEST.MF` 读取并展开折行。
   - ✅ `clientSideOnly` 识别。
   - ✅ `[[mods]]` 支持一个 jar 内多个 mod 条目，依赖记录过滤内置依赖（`forge` / `minecraft` / `java`）。
   - JarJar bundle 只注册容器 + 递归发现嵌套 mod（已有），补 `${file.jarVersion}` 与 nested 路径处理验证。
4. **默认容器修复**：`registerSubscribers` 先于 `instantiate` 时会给容器留一份空 bus，`instantiate` 先补 bus 再构造；`container.setMod(instance)` 已写入。
5. `net.minecraftforge.common.ForgeMod` 最小桩与 `net.minecraftforge.common.util.*` 常用类（`FakePlayerFactory` 等），按真实模组需求增补。

### F2 事件桥 + 配置（主体完成）

- 已接桥：✅ 服务端 `Server*`、✅ `TickEvent.ClientTickEvent` / `ServerTickEvent` / `LevelTickEvent` / `PlayerTickEvent`（Pre/Post）、✅ `InputEvent.Key` / `InputEvent.MouseButton`、✅ `ClientPlayerNetworkEvent.LoggingIn/LoggingOut`、✅ `PlayerEvent.PlayerLoggedInEvent/PlayerLoggedOutEvent`、✅ `LivingHurtEvent` / `LivingDeathEvent`、✅ `BlockEvent.BreakEvent`、✅ `RegisterCommandsEvent`、✅ `TagsUpdatedEvent`、✅ `BuildCreativeModeTabContentsEvent`。
- 待补：`BlockEvent.PlaceEvent`、`PlayerInteractEvent` 触发点、`LootTableLoadEvent`、`AttachCapabilitiesEvent`、`RegisterCommandsEvent` 之外的命令类事件。
- `ForgeConfigSpec`：✅ 见 F1；DayCount 的 `daycount-client.toml` 已实测读取并触发 `ModConfigEvent`。

### F3 客户端事件与渲染（主体完成）

- ✅ `RegisterKeyMappingsEvent`、`ScreenEvent`（鼠标四类 + `KeyPressed/KeyReleased` + `Init.Post`）、`InputEvent` Key/MouseButton、`ClientPlayerNetworkEvent`、`TickEvent.ClientTickEvent`、`ConfigScreenHandler`。
- ✅ **渲染期事件已真正派发**：`RenderTooltipEvent.GatherComponents`（`ItemStack.getTooltipLines` 注入，vanilla `Component` ↔ `Either<FormattedText, TooltipComponent>` 双向转换）、`CustomizeGuiOverlayEvent.Chat`（`ChatComponent.render` 偏移生效）。
- 待补：`ScreenEvent.Opening / Render`、`RegisterMenuScreensEvent`、`RegisterColorHandlersEvent`、`EntityRenderersEvent`、`RegisterClientReloadListenersEvent`、`RegisterParticleProvidersEvent`、`RenderLevelStageEvent`、`RenderGuiOverlayEvent`、`RegisterClientCommandsEvent` 触发桥。
- `FMLClientSetupEvent.enqueueWork` 仍为同步执行。

### F4 能力 / 网络 / 流体 / 物品（按真实模组缺口驱动）

- 薄桥优先：Forge `Capability` / `ICapabilityProvider` 对齐 NeoForge `net.neoforged.neoforge.capabilities` 的现有实现；`SimpleChannel` / `NetworkRegistry` 对齐现有 NeoForge payload 桥；`IItemHandler` / `ItemStackHandler` 可先独立实现；`FluidStack` / `FluidUtil` 转接 NeoForge 流体现有类。
- 每个新增类都先由真实模组报错触发，不做“预防性大而全”。

### F5 真实 Forge 模组回归矩阵

- 已建立 `matrix/forge/mods`，已验证 **Mouse Tweaks 2.26**、**GuiScaleKeys 1.0.0.1**、**TagTooltips 1.2.0**、**MacroKeybinds 1.3.1**、**DayCount 1.6.2**、**CoordinatesDisplay 13.2.0 + BoxLib 14.4.2** 六个样本（见 §1.3）。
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
2. 用「有玩家进服」的场景补测 `PlayerTickEvent`、`PlayerInteractEvent`、`BlockEvent.PlaceEvent`、`BuildCreativeModeTabContentsEvent` 的刷新路径（当前只有无头矩阵，覆盖不到）。
3. F1 余项：`DeferredRegister.register(bus)` 的显式监听语义、`Event.HasResult` 之外的 `Event.getResult` 细节对齐、`net.minecraftforge.common.ForgeMod` 桩按真实模组需求扩展。
4. F2 余项：`LivingDamageEvent`、`LootTableLoadEvent`、`AttachCapabilitiesEvent`、`BlockEvent.PlaceEvent`、`PlayerInteractEvent` 触发点。
5. F3/F4 按真实模组缺口推进：`ScreenEvent.Render` / `RegisterMenuScreensEvent` / `RegisterColorHandlersEvent` / `EntityRenderersEvent` / `RenderGuiOverlayEvent`；能力（`Capability`/`IItemHandler`）、网络（`SimpleChannel`）、流体三块仍为空白，需第二批模组（AppleSkin、Controlling、Jade 等）驱动。
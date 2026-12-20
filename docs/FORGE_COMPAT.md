<!-- Minecraft Puzzle — Copyright (C) 2026 OMS Work! — AGPL-3.0-or-later + commercial license (see COMMERCIAL.md). WIP / incomplete. -->

# Forge 兼容方案（Minecraft 1.21.1 / Forge 52.x）

> 目标：在不修改任何模组 jar 的前提下，让 Puzzle 直接识别、加载并运行 1.21.1 的 javafml Forge 模组。
> 本文档基于 2026-12-18 仓库现状与真实 Forge 1.21.1 参考件（`forge-1.21.1-52.1.21`、`fmlcore/fmlloader/javafmllanguage 1.21.1-52.1.21`、`eventbus 6.2.33`、`forgespi 7.1.5`）整理；参考件只放在本机 `.puzzle-cache/forge-ref/`，不入库、不打包。

## 0. 结论先行

- **可行性**：Forge 50（1.20.6）起运行时改用 Mojang 官方映射，1.21.1 Forge 模组的字节码命名空间与 Puzzle 运行的 Mojmap 一致，**不需要重映射**——这是 Forge 能与 Fabric/NeoForge 同级原生承载的前提。
- **规模**：参考件里顶层 `net.minecraftforge.*` 类共 **849 个**（不含内部类；universal jar 2415 个条目），但启动一个 mod 真正会用到的核心面集中在 5 个包：`eventbus`、`fml`、`registries`、`event.*`、`common.*`。其余大多是客户端渲染辅助、数据生成器与 gametest，可以按需桩化。
- **策略**：不一次性复刻整个 Forge。**事件总线 + 注册表 + 生命周期 + 事件桥**四件套先行；shim 只提供 API 形状，不重复实现游戏逻辑，一律委托给已有的 NeoForge shim / compat / Fabric API shim。
- **当前进度**：F0/F1 基本完成，F2 核心（配置 + 客户端输入/网络事件）与 F3 首批（键盘/鼠标/Tick/按键注册）已落地；第四批补齐服务端玩法事件形状、客户端 `ScreenEvent.Opening/Render` 接桥、总线结果语义与 `enqueueWork`/`DeferredRegister` 注册语义；第五批把颜色/粒子/菜单屏/实体渲染器/重载监听事件 post 到各 Forge mod bus，并接 `EntityInteract`/`EntityInteractSpecific`/`LeftClickBlock`/`LootTableLoadEvent` 触发点，补齐总线取消语义。六个真实 1.21.1 Forge 模组（Mouse Tweaks 2.26、GuiScaleKeys、TagTooltips、MacroKeybinds、DayCount、CoordinatesDisplay + BoxLib）在离屏客户端矩阵中全部加载并注册 13 个按键到标题界面（`title screen reached at tick 41`，0 ERROR）；服务端 `clientSideOnly` 模组安全跳过（`Done (1.361s)!`）；详见 §1.3。

**第六轮（P5 / Tier B）现状更新（2026-12-19）**：本轮未改平台默认行为、未删活跃旧代码。新增 [ADR-0005](adr/0005-platform-semantics-and-version-following.md)（平台语义差异表 + 版本跟随策略）、[兼容开关台账](COMPAT_SWITCHES.md)、[贡献指南](../CONTRIBUTING.md)、[P5 退役规划](P5_CLEANUP_PLAN.md)。Tier B 隔离服务端矩阵共 18 个样本（9 个 Modrinth 下载 + 9 个本地仓样本）：**9 个**构造/注册成功并随服务端进入世界，**4 个**构造失败（缺 MezzConfig API、Bookshelf 库、BoxLib GUI 类、Forge `PlayerXpEvent$PickupXp` 载荷），**5 个**客户端专属服务端跳过；原始 §8.3 目标中 7 个在 Modrinth 无 Forge 1.21.1 渠道（仅 neoforge/fabric/quilt 标签）。明细见 [docs/round6/tier-b-report.md](round6/tier-b-report.md)。

**第八轮（round8：P5 清理第一批 + 缺口补齐六工作流）现状更新（2026-12-19）**：两批工作先后落地并整合为 PR #7 当前 head，详见 [docs/round8/README.md](round8/README.md)。（1）P5 清理第一批：删除阶段 D 旧注册表回退路径与 `puzzle.platform.family.registry` 开关，Forge `DeferredRegister`/`RegistryObject`/`RegisterEvent`/`ForgeRegisterEventDriver` 只有 family `RegistryService` STAGED→land→freeze 一条路径；E/F/G 旧 shim 与其余 P5 候选项按门槛保留。（2）缺口补齐六工作流：能力侧补 `ICapabilitySerializable`/`INBTSerializable` 契约与附件序列化/loopback 同步、Entity/BlockEntity/ItemStack/Level 运行期 `getCapability(Capability, Direction)` graft、对象摘除/invalidate 监听、`AttachCapabilitiesEvent` 泛型监听过滤（attachment 自测 62→100）；网络侧补跨进程 TCP 传输 + 分侧派发 + 版本握手（network 自测 20→32，**真实 MC Netty 连接仍未桥接**）；资源/配置侧补 `ResourceManager` 数据包回读 + `AddReloadListenerEvent` + COMMON/CLIENT/SERVER 配置档（config 自测 22）；事件侧补 `BlockEvent.EntityPlaceEvent`/`EntityMultiPlaceEvent` 触发、`ScreenEvent.Opening#setNewScreen` 回写、`ClientPacketListenerMixin` shadow 修复、`@HasResult`/`enqueueWork` 语义（family 160→169）；Tier B 补 `PlayerXpEvent`（clumps 修复：18 样本进世界 18/18，ok 10 / 客户端跳过 5 / 失败 3）；P3 自研原生注入器落地（仅 HEAD 真实注入 + @Shadow/@Accessor/@Invoker，其余注解族未支持）。整合门禁 **546 checks / 0 failed**（registry 108）、conformance **8/8 PASS**。

**最终 Forge 长尾块收尾（round10 → round12，2026-12-20）**：在 `forge-compat-p4-round6` 上完成 3 轮 Forge-only 集成与 Tier B 23 样本矩阵复测。（1）`round11`（集成树 `longtail/forge-integration-3` @ `6b38d8b`）合入 W2-13、W3-2、W2-9b 后矩阵 `tier_b_round11_forge`：进世界 22/23，success 16 / skipped 5 / failed 2（enchdesc、jei、asteorbar、wthit 转为 success；余 CoordinatesDisplay、Bookshelf）。（2）`round12`（最终集成树 `longtail/forge-integration-4`）合入上一轮 5 条分支全部提交：W2-2 Architectury 13.x starter（19 个 shim + 55 断言）、W2-13b payload handler 协议/`addMain` 入站排队/`NetworkProtocol.buildPacket`/跨端频道握手（payload-channel 18→41）、W2-15 Bookshelf 21.1.60 service/registry/ingredient（23 断言）、W3-3 `ClientOnlyClassGuard` 失败链归因 + `ForgeLoaderSupport` 客户端专属入口跳过 + `BoxLibClientCompat` 配置目录回退（client-only-guard 11→14）、W2-16 能量/FluidUtil/ItemStackHandler NBT + side-aware config-sync socket（fluid-item-handler 106→158、config-socket 13）。最终门禁：`./build.sh` EXIT 0；`./tools/kernel_gate.sh` **961 checks / 0 failed**；conformance **8/8 PASS**（端口 27404）；`pdt issues --fail-on P0` P0=0；`pdt audit` 0 problems（86 tools / 1223 java / 221 compat）。最终矩阵 `tier_b_round12_forge` 实测与样本名单见 §7.6 与 `conformance/matrix-report.json`；逐条实现/限制证据见 `docs/longtail/forge-*-evidence.md`，收尾结论见 `docs/LONGTAIL_PLAN.md` §8。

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
| **第四批·服务端玩法**：`event/entity/living/LivingDamageEvent.java`、`event/LootTableLoadEvent.java`、`event/AttachCapabilitiesEvent.java`、`event/level/BlockEvent.java`（`EntityPlaceEvent` / `EntityMultiPlaceEvent`）、`event/entity/player/PlayerInteractEvent.java`（`EntityInteractSpecific` / `EntityInteract` / `RightClickEmpty` / `LeftClickBlock` + `Action`）、`common/util/BlockSnapshot.java`、`common/capabilities/ICapabilityProvider.java` | `LivingDamageEvent` 已接桥（`hurt` 头部与 `LivingHurtEvent` 并列，改量/取消回写）；其余为类形状，触发点未接 |
| **第四批·客户端屏幕/渲染**：`client/event/ScreenEvent.java`（`Opening`、`Render.Pre/Post`）、`impl/ForgeClientEvents.java`、`fabric-api-shim/.../ForgeScreenOpenMixin.java`、`ForgeScreenRenderMixin.java`；`client/event/RegisterMenuScreensEvent.java`、`RegisterColorHandlersEvent.java`、`EntityRenderersEvent.java`、`RenderGuiOverlayEvent.java`、`RenderLevelStageEvent.java`、`RegisterClientReloadListenersEvent.java`、`RegisterParticleProvidersEvent.java` | `Opening` / `Render.Pre/Post` 已接桥（两个新 mixin 登记 `puzzle.mixins.json` client 列表）；后七个为委托 NeoForge shim 的形状桩，尚未 post 到 Forge mod bus |
| **第四批·总线/生命周期/注册**：`eventbus/api/Event.java`（内嵌 `@HasResult` 注解、父类链识别）、`eventbus/EventBus.java`、`fml/event/lifecycle/ParallelDispatchEvent.java`、`registries/DeferredRegister.java`、`registries/RegisterEvent.java`、`fml/ModContainer.java`、`fml/ModLoadingContext.java`、`fml/event/config/ModConfigEvent.java`、`fml/ModLoadingStage.java`、`fml/config/IConfigEvent.java` | `@Cancelable`/`@HasResult` 父类链识别；`enqueueWork` 入客户端任务队列；`DeferredRegister.register(bus)` 监听 `RegisterEvent` 逐条注册；容器/上下文/配置事件补状态与扩展点 |

**第五批（客户端注册派发 + 玩法交互/战利品触发点 + 总线取消语义）**

| 位置 | 作用 |
|---|---|
| `forge-shim/.../fml/event/lifecycle/ForgeLifecycleDriver.java` | `postClientSetup()` 在 `RegisterKeyMappingsEvent` 之后、`FMLClientSetupEvent` 之前，经既有 `postEventEach` 逐 Forge mod bus 派发 9 类客户端注册事件：`RegisterColorHandlersEvent.Block/Item/ColorResolvers`、`RegisterParticleProvidersEvent`、`RegisterMenuScreensEvent`、`EntityRenderersEvent.RegisterLayerDefinitions/RegisterRenderers/AddLayers`、`RegisterClientReloadListenersEvent`；`Minecraft` 实例与私有字段（`itemColors`、`particleEngine`）反射读取全部 null 安全，专用服务端/测试容忍空注册表 |
| `src/main/java/dev/puzzle/compat/ForgePlayInteractCompat.java` | 字节码补丁：`Player#interactOn` 头部投递 `EntityInteract`；`Entity#interactAt` / `ArmorStand#interactAt` 头部投递 `EntityInteractSpecific`。布尔取消钩子 + 固定 `InteractionResult.FAIL` 返回；沿用 `PlayerInteractEventCompat` 的 `ClassWriter(0)` + 显式 `F_SAME` 帧，不新增局部（既有 `FrameSafeWriter` + COMPUTE_FRAMES 包络不接纳新局部，会触发帧计算 `NegativeArraySizeException`） |
| `src/main/java/dev/puzzle/compat/ForgePlayLeftClickCompat.java` | 字节码补丁：`ServerPlayerGameMode#handleBlockBreakAction` 头部投递 `LeftClickBlock`（START/STOP/ABORT 挖掘路由）；布尔钩子 `IFEQ` + `RETURN`，无新局部 |
| `src/main/java/dev/puzzle/compat/ForgePlayLootTableCompat.java` | 字节码补丁：`LootDataType#deserialize` 每个 `ARETURN` 前把 `Optional` 交给桥（`onLoadLootTable`），取消返回空可选、模组替换 `setTable` 后回写；无分支跳转、无新局部 |
| `src/main/java/dev/puzzle/compat/CompatPatches.java` | 三个新 stage 登记进 `stages` 列表，按类名匹配顺序参与运行时补丁 |
| `forge-shim/.../eventbus/api/Event.java`、`eventbus/EventBus.java` | `setCanceled` 对不可取消事件抛 `UnsupportedOperationException`（携带事件类规范名）；MONITOR 相位之后取消抛 `IllegalStateException`；总线按优先级单调盖戳 `phase`（`seenPhase` 判定）；`setPhase` 拒 null、回溯到更早/等相位抛 `IllegalArgumentException` |
| `forge-shim/.../fml/ModList.java` | 补 5 个 forgespi 形状桩：`getModFiles` / `getModFileById` / `getAllScanData` / `forEachModFile` / `applyForEachModFile`（spi 类型未建模，返回空列表/空流/null/no-op，javap 核对签名） |
| `forge-shim/.../registries/RegisterEvent.java` | `getForgeRegistry()` 保留 null 占位并补阻塞说明：真实 `ForgeRegistry` 拥有条目生命周期/回调/快照/委托持有者/标签管理，shim 仅暴露 vanilla 后备读写视图，过早返回包装会绕过簿记 |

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
- **rebase 复验（上游 `main` `fd86407` 之上，2026-12-18 晚）**：与上游 `f278e7d`（MixinExtras locals / descriptor refmap / engine bootstrap 修复）合并后重新构建，无回归。服务端 `Done (1.236s)!`，0 ERROR；离屏客户端六模组 + BoxLib 全部构造，13 个按键注册，`title screen reached at tick 45`，0 ERROR。对外贡献：draft PR `SodiumMC/Minecraft-Puzzle#4`（fork 分支 `forge-compat-1.21.1`）。
- **第四批（六模组 + BoxLib，2026-12-18 晚）**：统一构建 EXIT=0。服务端六模组 + BoxLib `Done (1.188s)!`，0 ERROR；唯一异常链为 `CoordinatesDisplay` 专用服务端访问 `Minecraft` 实例的已知 NPE（§7.6，非致命，Puzzle 记录并继续）。离屏客户端六模组 + BoxLib 全部构造，13 个按键注册，新 mixin `ForgeScreenOpenMixin` → `Minecraft`、`ForgeScreenRenderMixin` → `Screen` 均成功注入，`title screen reached at tick 35`，0 ERROR；F1 验收（HIGHEST→LOWEST、取消、`receiveCanceled`、注销、DistExecutor）、DayCount 配置读取、`tooltip gather fired` / `tooltip probe lines=1` 均无回归。
- **第五批（六模组 + BoxLib，2026-12-18 晚）**：统一构建 EXIT=0（仅既有 `DataPackRegistryDriver` Unsafe 告警，非错误）。服务端六模组 + BoxLib `Done (1.361s)!`，0 ERROR；唯一异常链仍为 `CoordinatesDisplay` 专用服务端 NPE（§7.6，不变）。三个新 compat 补丁均在加载期干净落表：`forge entity interaction events wired into net.minecraft.world.entity.Entity / player.Player / decoration.ArmorStand`、`forge LeftClickBlock event wired into ServerPlayerGameMode`、`forge LootTableLoadEvent wired into LootDataType`；无 `VerifyError` / `NegativeArraySizeException` / `NoClassDef` / `NoSuchMethod` / `NoSuchField`。离屏客户端六模组 + BoxLib 全部构造，`forge client registration events posted (colors/particles/menus/renderers/reload listeners)`，实体渲染器事件按模组逐家派发，13 个按键注册；F1 探针（HIGHEST/LOWEST 优先级、取消、`receiveCanceled=true` 仍收到取消事件、注销监听者首帖后不再收到、DistExecutor 客户端分支）全部在跑；`title screen reached at tick 41`，0 ERROR / 0 校验与链接错误。
  - **语义决策（已定）**：`EntityInteract` / `EntityInteractSpecific` / `LeftClickBlock` 维持布尔取消 + 固定 `FAIL` 返回，不接事件的更细 `cancellationResult`（自定义取消结果）三态映射；理由：仓内已验证 ASM 包络不接纳新局部，动态结果需保留 invoke 引用（实测 COMPUTE_FRAMES 抛 `NegativeArraySizeException`），且矩阵无监听器使用该结果；口径与既有 `RightClickItem/RightClickBlock` 一致。后续有真实模组依赖自定义取消结果时再补。
- **构建注意**：`./build.sh` 需设置 `PUZZLE_VERSION_JSON` 指向 1.21.1-NeoForge 版本 json（显式依赖 `authlib:6.0.54`）；不设时库去重会选到 `.minecraft/libraries` 里的 `authlib-7.0.63`（record 版 `GameProfile`，无 `getName()`），导致 neoforge-shim 的两处既有代码编译失败（与 Forge 改动无关）。

## 2. 目标与边界

**支持**

- Minecraft 1.21.1；Forge 51.x / 52.x（以 52.1.21 为参考基线）。
- `javafml` 元数据（`lowcodefml` 只识别不执行脚本）；`clientSideOnly=true`（客户端延迟构造，服务端跳过）。
- `META-INF/mods.toml` 与 `META-INF/jarjar/` 嵌套模组。
- `META-INF/MANIFEST.MF` 的 `MixinConfigs` 与 `mods.toml [[mixins]]` 声明的 Mixin 配置。
- `META-INF/accesstransformer.cfg`：`AccessWidener.scan` 读取、`parseAt` 解析后由 `AccessWidenerTransformer` 在 ACCESS 阶段应用（另有 opt-in 家族桥 `AccessTransformerBridge` → `AccessChangeTransformer`）。**注意**：`parseAt` 按 Mojmap 名直接匹配、没有 SRG→Mojmap 映射；真实 Forge 1.21.1 模组的 AT 仍常写 SRG 名（`run-test/mods` 的 Controlling `m_338442_()V # refreshEntry`、NoChatReports `f_337426_ #list` 即如此），目前会静默失效——见 `docs/LOADER_FEATURES.md` §5.2。

**明确不做 / 暂不做**

- 1.20.4 及更早需要 SRG 重映射的 Forge 模组（字节码命名空间不匹配）。
- Kotlin for Forge / coremod / 自定义 `ITransformer` / 旧版 ASM 核心修改（扩展机制现状与落地路径见 `docs/LOADER_FEATURES.md` §5.3 / §5.5）。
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
| P1 注册与通用 API | 能注册内容、查注册表、不崩 | `DeferredRegister`（`createOptional` / `makeRegistry` / `RegistryHolder`）、`RegistryObject.create(...)`、`IForgeRegistry` 全量方法、`RegisterEvent.getForgeRegistry()`、`DistExecutor`、`ModLoadingContext.registerConfig` / `registerConfigScreen` / `ForgeConfigSpec`、`InterModComms`、`ObfuscationReflectionHelper`、`FMLEnvironment` / `FMLPaths` | ◐ 配置（ForgeConfigSpec + TOML + ModConfigEvent）、DistExecutor、InterModComms、FMLPaths/Environment、ObfuscationReflectionHelper、`DeferredRegister.register(bus)` 的 `RegisterEvent` 监听已落地；`createOptional`/`makeRegistry`/`RegistryHolder`、`RegistryObject.create`、`IForgeRegistry` 全量方法、`RegisterEvent.getForgeRegistry()` 待补 |
| P2 通用事件 | 常见玩法 mod 的监听器能收到事件并运行 | `TickEvent.*`、`PlayerEvent.*`、`Living*Event`、`BlockEvent.BreakEvent / PlaceEvent`、`PlayerInteractEvent.*`、`BuildCreativeModeTabContentsEvent`、`LootTableLoadEvent`、`AttachCapabilitiesEvent`、`RegisterCommandsEvent`、`TagsUpdatedEvent` | ◐ `Server/Level/PlayerTickEvent`、`PlayerLoggedIn/Out`、`LivingHurt/Death`、`LivingDamageEvent`、`BlockEvent.BreakEvent`、`RegisterCommandsEvent`、`TagsUpdatedEvent`、`BuildCreativeModeTabContentsEvent`、`PlayerInteractEvent.EntityInteract/EntityInteractSpecific/LeftClickBlock`、`LootTableLoadEvent` 已接；`PlayerInteractEvent.RightClickEmpty`、`BlockEvent.EntityPlaceEvent`/`EntityMultiPlaceEvent`、`AttachCapabilitiesEvent` 为类形状、触发点未接；交互事件取消结果按决策固定 `FAIL`，不接 `cancellationResult` 三态映射 |
| P3 扩展面 | 物品 / 方块 / 流体 / 能力 / 网络 / 客户端渲染 | `ScreenEvent`（Mouse + Key + Init + Opening + Render）、`IItemHandler` / `ItemStackHandler` / `ItemHandlerHelper`、`FluidStack` / `FluidType` / `FluidUtil`、`Capability` / `RegisterCapabilitiesEvent` / `ForgeCapabilities`、`SimpleChannel` / `NetworkRegistry`、`client.event.*` 其余、`client.model.*`、`RenderGuiOverlayEvent` / `RenderLevelStageEvent` | ◐ `ScreenEvent`（鼠标/键盘/Init/Opening/Render.Pre/Post）、`RenderTooltipEvent.GatherComponents`、`CustomizeGuiOverlayEvent.Chat`、`RegisterKeyMappingsEvent`、`InputEvent`、`ClientPlayerNetworkEvent` 已接；`RegisterMenuScreensEvent`/`RegisterColorHandlersEvent`/`EntityRenderersEvent`/`RegisterClientReloadListenersEvent`/`RegisterParticleProvidersEvent` 第五批起已 post 到各 Forge mod bus；覆盖层/关卡渲染/客户端命令注册事件仍为形状桩；能力/网络/流体 ✗ |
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

- 已接桥：✅ 服务端 `Server*`、✅ `TickEvent.ClientTickEvent` / `ServerTickEvent` / `LevelTickEvent` / `PlayerTickEvent`（Pre/Post）、✅ `InputEvent.Key` / `InputEvent.MouseButton`、✅ `ClientPlayerNetworkEvent.LoggingIn/LoggingOut`、✅ `PlayerEvent.PlayerLoggedInEvent/PlayerLoggedOutEvent`、✅ `LivingHurtEvent` / `LivingDeathEvent` / `LivingDamageEvent`、✅ `BlockEvent.BreakEvent`、✅ `RegisterCommandsEvent`、✅ `TagsUpdatedEvent`、✅ `BuildCreativeModeTabContentsEvent`、✅ `PlayerInteractEvent.EntityInteract` / `EntityInteractSpecific` / `LeftClickBlock`（第五批补丁触发点，布尔取消 + 固定 `FAIL`）、✅ `LootTableLoadEvent`（第五批补丁触发点）。
- 待补：`AttachCapabilitiesEvent`、`PlayerInteractEvent.RightClickEmpty`、`BlockEvent.EntityPlaceEvent`/`EntityMultiPlaceEvent`、`RegisterCommandsEvent` 之外的命令类事件；交互事件 `cancellationResult` 三态映射按决策不接。
- `ForgeConfigSpec`：✅ 见 F1；DayCount 的 `daycount-client.toml` 已实测读取并触发 `ModConfigEvent`。

### F3 客户端事件与渲染（主体完成）

- ✅ `RegisterKeyMappingsEvent`、`ScreenEvent`（鼠标四类 + `KeyPressed/KeyReleased` + `Init.Post`）、`InputEvent` Key/MouseButton、`ClientPlayerNetworkEvent`、`TickEvent.ClientTickEvent`、`ConfigScreenHandler`。
- ✅ **渲染期事件已真正派发**：`RenderTooltipEvent.GatherComponents`（`ItemStack.getTooltipLines` 注入，vanilla `Component` ↔ `Either<FormattedText, TooltipComponent>` 双向转换）、`CustomizeGuiOverlayEvent.Chat`（`ChatComponent.render` 偏移生效）。
- ✅ **客户端注册事件已 post 到 Forge mod bus**（第五批 `postClientSetup`）：`RegisterMenuScreensEvent`、`RegisterColorHandlersEvent.Block/Item/ColorResolvers`、`EntityRenderersEvent.RegisterLayerDefinitions/RegisterRenderers/AddLayers`、`RegisterClientReloadListenersEvent`、`RegisterParticleProvidersEvent`。
- 待补：`RenderLevelStageEvent`、`RenderGuiOverlayEvent`、`RegisterClientCommandsEvent` 触发桥。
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
4. **`DeferredRegister.register(bus)` 已补 `RegisterEvent` 监听**：第四批起按注册表过滤逐条在 `RegisterEvent` 内注册，统一 `flushAll` 启动窗口仍兜底；动态注册 / 数据包阶段的延迟注册暂不支持，注册表冻结后触发 `Registry.register` 会抛 `IllegalStateException`（既有行为）。
5. **双 shim 同名类**：`neoforge-shim/src/net/minecraftforge/fml/config/ModConfig.java` 已存在（服务 Fabric 的 ForgeConfigAPIPort 路径）；forge-shim 不能再建同名 `ModConfig`，新增 `net.minecraftforge.*` 类前先确认 neoforge-shim 是否已有。依赖方向只能是 forge-shim → neoforge-shim。
6. **原版类补丁面**：真实 mod 常直接调用 `stack.getCapability(...)`、`level.getCapability(...)`、`IForgeBlock` 扩展方法、`ForgeHooks.*`。这些要靠 `compat/` 的运行时补丁或桥接，类级 `pdt missing` 扫不出来，需要日志堆栈 + 方法级扫描。
7. **Mixin**：Forge 1.21.1 的 mixin 配置可来自 `mods.toml [[mixins]]`、`META-INF/MANIFEST.MF` 的 `MixinConfigs` 等（均已支持）；Mouse Tweaks 的 `mousetweaks.mixins.json` 声明 `JAVA_17` 而类版本 65，只产生无害 WARN；接口 mixin 注入 `ContainerEventHandler` 默认方法在 Sponge Mixin 0.8.7 + Puzzle 自研 MixinService 下已实测成功。
8. **启动扫描成本**：`ForgeAdapter.findModClasses` 会读取 jar 内全部 class 的注解头，大型 Forge jar（>30MB）会拉长发现阶段；必要时按包名/缓存优化。
9. **`clientSideOnly` 时序**：只靠 `Minecraft.<init>` 的 `ClientInit` 才构造模组；若模组构造里访问的客户端对象早于该钩子初始化，可能 NPE，需要按真实模组日志再提前钩子。服务端永远跳过 `clientSideOnly` 模组的 mixin 与入口点。
10. **构建环境**：本机 `.minecraft/libraries` 混有多个 authlib 版本，`./build.sh` 不设 `PUZZLE_VERSION_JSON` 会选到 `authlib-7.0.63` 导致 neoforge-shim 编译失败；这是环境问题，不属于 Forge 兼容改动。
11. **只读与许可**：禁止改 mods jar；`forge-shim/**` 每个源文件保留 AGPL-3.0-or-later + WIP 头；参考件不提交。

## 7. 剩余缺口清单（截至 PR #4）

> 状态口径：✅ 已落地并实测；◐ 类形状/桩已就位但未接触发桥或语义不全；✗ 尚未实现。所有新增类仍遵循「真实模组报错触发、不做预防性大而全」。
>
> **round8（2026-12-19）进展注记**（逐项细节与诚实限制见 [round8/forge-events.md](round8/forge-events.md)、[round8/e-capability.md](round8/e-capability.md)、[round8/f-network.md](round8/f-network.md)、[round8/tier-b.md](round8/tier-b.md)）：`RightClickEmpty` 既有补丁链已核对完整；`EntityPlaceEvent`/`EntityMultiPlaceEvent` 已接放置触发点（`ForgePlayBlockPlaceCompat`，取消即 `FAIL`，运行期进服放置未实测）；`ScreenEvent.Opening` 替换经 `@ModifyVariable` 回写；`ClientPacketListenerMixin` shadow 字段问题已修；`GatherComponents` 右侧组件可保留读回但未进渲染列表；`@HasResult` 跨监听器不合并、`enqueueWork` 语义经自测确认；`RegisterClientCommandsEvent` 仍为形状桩；`PlayerXpEvent` 已补（`PickupXp` 触发点接上，取消尚不否决经验值）；§7.1 的「真实玩家进服/交互」运行期场景仍未覆盖；§7.4 能力/网络/流体已不再是整块空白（见各 round8 文档，真实 MC 连接/流体物品处理仍缺）。
>
> **长尾攻坚方案（2026-12-19）**：§7.1 进服场景与 §7.4 网络的解决路径见 [LONGTAIL_PLAN.md](LONGTAIL_PLAN.md)（§4 / §3）；网络侧现状为入站桥只接 Fabric + NeoForge payload，Forge `SimpleChannel` 不在 `handleCustomPayload` 派发链里。
>
> **round10（2026-12-19，forge-matrix 基线 `2719738`）注记**：Forge-only 子集矩阵复跑 23 个真实样本（Tier B 18 + 第二批 5），隔离服务端目录、端口 27700+、单样本超时 120s。门禁：`./build.sh` EXIT 0、`./tools/kernel_gate.sh` EXIT 0、conformance 8/8 PASS、`./pdt issues --fail-on P0` EXIT 0（无样本日志喂入，0 P0）、`./pdt audit` 0 problems。本轮实测：进世界 22/23，success 12、skipped 5（专用服务端 `clientSideOnly` 跳过）、failed 6。失败样本的缺失符号均取自本轮日志（明细见 §7.6 与 [LONGTAIL_FORGE_W0.md](LONGTAIL_FORGE_W0.md)）。本轮未改动 `src/main`、forge-shim、fabric-api-shim、neoforge-shim 或客户端主线代码。
>
> **round11（2026-12-20，集成树 `longtail/forge-integration-3` @ `6b38d8b`）**：合入 W2-13（payload channel 形状/自测）、W3-2（客户端专属类加载降级 + `ClientOnlyClassGuard` 初始版 + 6 个 accessor 跳过）、W2-9b（EventBus shutdown/start、type guard、异常回调、派发快照）。门禁 792 checks / 0 failed、conformance 8/8、pdt 0；矩阵 `tier_b_round11_forge`：进世界 22/23，success 16 / skipped 5 / failed 2（enchdesc、jei、asteorbar、wthit 修复；余 CoordinatesDisplay、Bookshelf）。
>
> **round12（2026-12-20，最终集成树 `longtail/forge-integration-4`）**：合入 W2-2/W2-13b/W2-15/W3-3/W2-16 全部提交，门禁 961 checks / 0 failed、conformance 8/8、pdt 0；矩阵 `tier_b_round12_forge` 为最终证据（实测汇总与样本名单见 §7.6）。

### 7.1 进服场景未覆盖（无头矩阵测不到，需联机/进世界环境补测）

| 缺口 | 现状 | 阻塞原因 / 备注 |
|---|---|---|
| `PlayerTickEvent`（逐玩家 Pre/Post） | ◐ 类已建、服务端 `playerTickPre/Post` 已挂 | 离屏客户端不进世界、专用服务端无玩家，未实测 |
| `PlayerInteractEvent`（`EntityInteractSpecific` / `EntityInteract` / `RightClickEmpty` / `LeftClickBlock`） | ◐ `EntityInteract` / `EntityInteractSpecific` / `LeftClickBlock` 第五批已接补丁触发点（布尔取消 + 固定 `FAIL`，`cancellationResult` 三态映射按决策不接，见 §1.3）；`RightClickEmpty` 未接 | 需玩家持手与方块/实体交互场景；离屏矩阵测不到真实交互 |
| `BlockEvent.EntityPlaceEvent` / `EntityMultiPlaceEvent`（与 `BreakEvent` 对称） | ◐ 类 + `BlockSnapshot` 形状已建，无触发点 | 核对 52.1.21 universal 后确认 1.21.1 无 `BlockEvent.PlaceEvent`；同属进服后交互 |
| `BuildCreativeModeTabContentsEvent` 刷新路径 | ◐ 事件已触发（`ForgeCreativeTabDriver`） | 刷新被 `client.level != null` 门控，进服后路径未验证 |
| `ClientPacketListenerMixin` 的 `@Shadow minecraft/connection` | ◐ | 进世界路径报 field not located，无头矩阵不触发该 mixin |

### 7.2 仅有形状桩 / 桥接不完整

| 缺口 | 现状 | 备注 |
|---|---|---|
| `RegisterClientCommandsEvent` | ◐ 类形状（BoxLib 依赖） | vanilla 无客户端命令注册阶段，未接触发桥 |
| `RenderTooltipEvent.GatherComponents` 回写 | ◐ 已派发、`tooltip probe lines=1` | `Either.right` 侧 `TooltipComponent` 不回写进 tooltip 列表（无干净 vanilla 路径，维持现状） |
| `CustomizeGuiOverlayEvent.Chat` | ◐ `ChatComponent.render` 已注入 | 标题屏阶段 Chat 覆盖层不渲染，偏移未在真实 HUD 场景验证 |
| `FMLClientSetupEvent.enqueueWork` | ◐ 已入客户端任务队列 | 渲染线程/服务端内联；非渲染线程阻塞 `get()` 且首 tick 未排空时有挂起风险；future 异常 `completeExceptionally` |
| `Event.getResult` / `@HasResult` 语义 | ◐ 内嵌 `@HasResult` 注解、父类链 `ClassValue` 识别、`Result` 初始 `DEFAULT`；`setCanceled` 对不可取消事件抛 `UnsupportedOperationException`、MONITOR 后抛 `IllegalStateException` 已镜像 | 总线不跨监听器合并 DENY/ALLOW（消费方读 `getResult()` 裁决） |
| `ScreenEvent.Opening` 屏幕替换回写 | ◐ 已接桥，取消路径可用 | HEAD 注入无法改写传入形参，监听器 `setNewScreen` 的替换当前不生效 |

### 7.3 事件类缺失或未接触发点

- **F2 服务端/玩法**：`LivingDamageEvent` ✅ 已接桥（`hurt` 头部，改量/取消回写；真实 Forge 在 `actuallyHurt` 后触发，时序差异已记 javadoc）；`LootTableLoadEvent` ✅ 第五批已接桥（`LootDataType#deserialize` 每返回前交桥，取消丢弃/替换回写）；`EntityInteract` / `EntityInteractSpecific` / `LeftClickBlock` ✅ 第五批已接补丁触发点（布尔取消 + 固定 `FAIL`，`cancellationResult` 三态映射按决策不接）；`AttachCapabilitiesEvent`、`BlockEvent.EntityPlaceEvent` 为类形状、加载期/创建期派发未接。
- **F3 客户端渲染/界面**：`ScreenEvent.Opening` / `ScreenEvent.Render.Pre/Post` ✅ 已接桥（两个新 mixin）；`RegisterMenuScreensEvent`、`RegisterColorHandlersEvent`、`EntityRenderersEvent`、`RegisterClientReloadListenersEvent`、`RegisterParticleProvidersEvent` 第五批起已在 `postClientSetup` 内 post 到各 Forge mod bus；`RenderGuiOverlayEvent`、`RenderLevelStageEvent` 仍为委托 NeoForge shim 的形状桩；颜色/粒子/实体渲染器/重载监听事件到各 Forge mod bus 的派发已实测落表。

### 7.4 能力 / 网络 / 流体 / 物品处理（Forge-only 子集已落地，完整语义仍缺）

> 状态：round8 起不再是「整块空白」；round11/round12 继续补齐能力、网络 handler、流体容器与物品 NBT，但仍未接真实 MC Netty / 世界级流体查询。逐条证据见 `docs/longtail/`。

- **能力**：`CapabilityAttachBridge` + 附件序列化/loopback 同步/对象级解析已落地；W2-16 新增 `net.minecraftforge.energy.IEnergyStorage` / `EnergyStorage` / `EmptyEnergyStorage` 与 `ForgeCapabilities.ENERGY` token（receive/extract 按容量与限额封顶、canReceive/canExtract、IntTag NBT 往返），并接入 `CapabilityAttachBridge`。**仍缺**：能量存盘/网络同步/第三方能量桥接；世界级 capability 查询的完整语义。
- **网络**：`SimpleChannel`/`NetworkRegistry`/`PacketDistributor` 形状在；W2-4b 补 `ChannelBuilder`/`Channel`（含 `VersionTest`）；W2-13b 在 forge-shim/family payload 层新增 handler 协议（`SimplePacket`/`PayloadHandlerProtocol`/`PayloadHandlerFlow`）、`addMain` 入站 `InboundDispatcher` 排队、`NetworkProtocol.buildPacket` 两重载、每连接远端频道 id/版本握手与按方向 `VersionTest` 判定、`SocketTransport` 本地 TCP loopback 往返自测；旧整数 id `ChannelService` 保留兜底。**仍缺**：真实 MC Netty custom-payload 管线挂载（loopback TCP 不是 Netty）、`buildPacket` RawPayload 接收侧 codec、`PacketDistributor` 真实收件人路由（PLAYER/ALL/EXCEPT/TRACKING/CHUNK/DIMENSION）、真实登录/配置阶段握手拒绝；`ClientPayloadCompat`/`ServerPayloadCompat` 入站链的 Forge `SimpleChannel` 真连接派发仍未完成。五步落地方案见 `docs/LONGTAIL_PLAN.md` §3。
- **流体**：`FluidStack` / `FluidType` / `FluidUtil` 已存在；W2-16 补 `FluidUtil` 容器↔tank 子集：`tryFillContainer`/`tryEmptyContainer` 先模拟再提交、`AndStow` 变体堆叠产出容器、`interactWithFluidHandler(player, hand, handler)` 先灌入后倒空、`getFilledBucket` 水→`WATER_BUCKET`/熔岩→`LAVA_BUCKET`/空→`EMPTY`/带 tag/自定义流体回退通用 `BUCKET`。**仍缺**：`getFluidHandler(Level, BlockPos, Direction)` 世界/方块实体查询、`tryPickUpFluid`/`tryPlaceFluid`、方块替换链路、桶音效、per-stack 能力副本。
- **物品处理**：`IItemHandler` / `ItemStackHandler` / `ItemHandlerHelper` 已存在；W2-16 补 `ItemStackHandler` standalone NBT 快照回填（先清残留槽，`ItemStack.parseOptional(registries, ...)` 恢复身份/数量/`DataComponents.DAMAGE`；selftest 验证残留槽被丢弃）。**仍缺**：玩家背包 `ITEM_HANDLER` 查找与 `giveItemToPlayer` 溢出收纳。
- **长尾 API 形状（真实样本驱动）**：W2-15 补 Bookshelf 21.1.60 `Services`/`CachedSupplier`/`ConditionType`/`IPlatformHelper`/`DeferredRegister.RegistryHolder`/`ForgeRegistries.INGREDIENT_SERIALIZERS` 等 40 文件，Bookshelf 样本由 round11 未进世界推进到进入世界；W2-2 补 Architectury 13.x starter（`event/`、`networking/`、`registry/registries/`、`utils/` 19 个 shim）。**仍缺**：Architectury 事件总线桥接、网络入站接收器分发、注册表暂存→落地回调、其余 Architectury 面；Bookshelf 自定义 `Ingredient` 因 vanilla `Ingredient` final/private 无法继承，仅表面建模。
- **客户端专属入口守卫 / BoxLib 回退**：W3-3 补 `ClientOnlyClassGuard.clientOnlyFailureReason(Throwable)` 失败链归因、`ForgeLoaderSupport.instantiate` 将客户端专属失败归类为专用服务端跳过、`GameClassLoader.findClass` 收窄预期 degrade 诊断、`BoxLibClientCompat` 把 `ClientUtils.getConfigFolder()` 指到服务端 `config` 目录。**仍缺**：`ClientUtils.getClient()` 真实客户端实例（窗口/键盘/当前屏幕等不可用）；场景 B 中 CoordinatesDisplay 未被显式标为 client-only skip（静态引用即跳过会误伤 `dynamic-fps` 类混合模组）。

> round10 复测锚点（历史）：第二批样本里 `asteorbar` 仍缺 `net.minecraftforge.network.ChannelBuilder`、`Bookshelf` 仍缺 `net.minecraftforge.event.village.VillagerTradesEvent`；这些形状已由 W2-4b 补齐，round11/12 的最终归因见 §7.6。

### 7.5 注册、生命周期与 EventBus 语义余项

- **EventBus 语义（W2-9b，round11 已合入；28 条自测）**：`EventBus.shutdown()`/`start()` 与 `BusBuilder.startShutdown()` 生效（关闭态 `post` 返回 false 且不派发，`start()` 恢复；未挂接 FML 启动/关闭时序，仅状态机可被调用）；`BusBuilder.checkTypesOnDispatch()` + `markerType(Class)` 类型守卫（非接口 marker 抛 `IllegalArgumentException("Cannot specify a class marker type")`，派发前非 marker 实例抛 `IllegalArgumentException`）；`IEventExceptionHandler.handleException` 收到真实 bus/event/监听器数组/下标/throwable（consumer 与反射注解两条路径）；每次 `post` 取监听器快照，派发中途增删不影响当前 post；`@Cancelable` 沿父类链识别有自测断言。**仍缺**：`EventBusEngine`/`IEventListenerFactory` 插件式 ASM 装配未建（shim 用反射/MethodHandle）；异常后派发策略与真实 eventbus 不同（参考件重抛中止派发，shim 保持单监听器隔离继续派发，由桥接层 try/catch 保游戏循环）；`Event.getListenerList()`/`ListenerList` 内部册册未暴露；总线不跨监听器合并 DENY/ALLOW。
- **注册与生命周期**：`DeferredRegister.register(bus)` 已补 `RegisterEvent` 监听并保留 `flushAll` 兜底；W2-15 为 Bookshelf 增 `DeferredRegister.RegistryHolder<V>` + 内存 `MemoryRegistry` 与 `ForgeRegistries.INGREDIENT_SERIALIZERS`/`Keys.INGREDIENT_SERIALIZERS`。**仍缺**：动态注册 / 数据包阶段延迟注册；`RegisterEvent.getForgeRegistry()` 仍为 null 占位；Bookshelf `Ingredient` final/private 无法继承，`AbstractIngredient` 仅表面建模。
- **配置同步（W2-16）**：`ConfigSyncService` additive 增加 `endpoint(side)`/`attachTransport(transport, side)`/`hasTransport(side)`/`resolveSide()`；自测用真实 TCP loopback 双端跑 S2C 快照往返，经 `QueueInboundDispatcher` 验证入站先入队、drain 在调用线程执行，断言 origin=socket/side=CLIENT/direction=SERVER_TO_CLIENT/快照键值完好；旧 loopback 队列/codec/applicator 未改。**仍缺**：真实 MC Netty 传输、按玩家路由。
- `ModList` spi 依赖方法（`getModFiles` / `getModFileById` / `getAllScanData` / `forEachModFile` / `applyForEachModFile`）第五批补为形状桩（空列表/空流/null/no-op，spi 类型未建模）；`ModContainer` 的 `getModInfo` / `getOwningFile` 仍为 null 占位。
- `net.minecraftforge.common.ForgeMod` 桩与 `common.util.*` 常用类（`FakePlayerFactory` 等）：当前矩阵 7 个 Forge jar 常量池对 `net/minecraftforge/common/util/**` 引用数为 0，按「真实模组报错触发」原则未预防性补。
- 真实总线 `EventBusEngine` 插件式装配与 shutdown/start 挂接 FML 生命周期未建；`Event.setCanceled` 对不可取消事件抛 `UnsupportedOperationException`、MONITOR 后抛 `IllegalStateException`、`setPhase` 回溯/拒 null 第五批已镜像。
- **Architectury 13.x starter（W2-2）**：新增 `event/`、`networking/`、`registry/registries/`、`utils/` 19 个 shim 与 `Platform` 的 Forge-like 判定（55 条 `architectury-support` 自测）；**仍缺**：Forge 事件总线桥接（`EventHandler.init()` 为空操作）、网络入站分发到 Architectury 接收器、注册表 staged→landing 回调回放、Architectury 其余面（item/block/entity/renderer/keymappings/lifecycle/player/tick/chat/command 等）、`EnvExecutor` Dist 重载与 `GameInstance.getClient` 客户端链路占位；无真实 1.21.1 Forge 渠道 Architectury 样本对照，仅对齐 13.x/Forge 1.21.1。
- JarJar bundle：容器注册与嵌套 mod 发现已有，`${file.jarVersion}` 替换与 nested 路径处理待真实 JarJar 样本验证；`accesstransformer.cfg` 读取器可用，但 `parseAt` 无 SRG→Mojmap 映射，真实模组 AT 的 SRG 名（`m_`/`f_`）会静默空转，待补映射（见 `docs/LOADER_FEATURES.md` §5.2）。

### 7.6 模组级已知缺陷

- `CoordinatesDisplay` 未声明 `clientSideOnly`：专用服务端构造期访问 `Minecraft` 实例 NPE（BoxLib `ClientUtils.getClient().gameDirectory`）。Puzzle 记录 `mod coordinatesdisplay failed ...` 后继续启动，不致命；真实 Forge 同样无法让这类模组跑专用服务端。后续可在适配层按入口/类引用推断客户端归属，或在文档中明确归类为客户端模组。**round12 收口**：W3-3 补 `ClientOnlyClassGuard.clientOnlyFailureReason` 失败链归因、`ForgeLoaderSupport` 客户端专属入口跳过与 `BoxLibClientCompat` 配置目录回退；round12 中 CoordinatesDisplay 以 skipped 归类且无 mod 失败（日志仍保留 client-only degrade/entrypoint skipped 行），BoxLib 单独场景无异常；`ClientUtils.getClient()` 真实实例仍未提供，§7.6 其余限制保持。

**round10（2026-12-19）实测失败样本与缺失符号**（专用服务端、样本 jar 只读；归因取自本轮 `server.log`，未补充外置前置库）：

| 样本 | 状态 | 本轮日志缺失符号 / 失败链 |
|---|---|---|
| `CoordinatesDisplay-forge-13.2.0` | failed（已进世界） | `java.lang.NoClassDefFoundError: dev/boxadactle/boxlib/gui/config/BOptionScreen`（BoxLib GUI 类未随样本提供）；`ClassNotFoundException: dev.boxadactle.boxlib.gui.config.BOptionScreen` |
| `enchdesc-forge-1.21.1-21.1.11` | failed（已进世界） | `NoClassDefFoundError: net/darkhax/bookshelf/common/api/service/Services`（Bookshelf Services）；`ClassNotFoundException: net.darkhax.bookshelf.common.api.service.Services` |
| `jei-1.21.1-forge-19.76.1.484` | failed（已进世界） | `NoClassDefFoundError: net/mezzdev/config/api/Configs`（MezzConfig API）；`ClassNotFoundException: net.mezzdev.config.api.Configs` |
| `asteorbar-forge-1.21.1-1.5.3` | failed（已进世界） | `NoClassDefFoundError: net/minecraftforge/network/ChannelBuilder`（Forge 网络频道构造）；`ClassNotFoundException: net.minecraftforge.network.ChannelBuilder` |
| `Bookshelf-forge-1.21.1-21.1.60` | failed（未进世界） | `NoClassDefFoundError: net/minecraftforge/event/village/VillagerTradesEvent`（Forge 村民交易事件）；`ClassNotFoundException: net.minecraftforge.event.village.VillagerTradesEvent`；另有 Bookshelf 自身 accessor mixin `IllegalClassLoadError` 链（次要） |
| `wthit-1.21.1-forge-12.11.0` | failed（已进世界） | `ClassNotFoundException: net/minecraftforge/common/ForgeTier`（Forge 品级）；附带 wthit 自身 accessor mixin `IllegalClassLoadError` 链（次要） |

**round10 跳过样本（专用服务端 `clientSideOnly`，未构造入口点/mixin）**：`Controlling-forge-1.21.1-19.0.7`、`DayCount-1.6.2-Forge-mc1.21`、`entityculling-forge-1.12.3-mc1.21.1`、`MouseTweaks-forge-mc1.21-2.26`、`tagtooltips-forge-1.21.1-1.2.0`。

**round10 成功样本（识别 + 构造/生命周期 + 进世界，详见矩阵报告 `tier_b_round10_forge`）**：`1.21.1-macrokeybinds-1.3.1`、`BetterF3-11.0.3-Forge-1.21.1`、`Boxlib-forge-14.4.2`、`cloth-config-15.0.166-forge`、`Clumps-forge-1.21.1-19.0.0.1`、`dynamic-fps-3.11.4+minecraft-1.21.0-forge`、`guiscalekeys-forge-1.21.1-1.0.0.1`、`NoChatReports-FORGE-1.21.1-v2.9.1`、`Searchables-forge-1.21.1-1.0.2`、`shulkerboxtooltip-forge-5.1.9+1.21.1`、`BuildGuide-1.21-0.4.9`、`outerjardemo.jar`。

> 口径备注：`BuildGuide-1.21-0.4.9` 在本 harness 内被识别为 Fabric 重映射样本，进世界但未由生命周期标记确认入口点构造；`outerjardemo` 为 outer-jar/JarJar 探针样本，同样 `constructed=false`。两者计入 success 仅表示服务端 `Done` 且无样本级失败链，不代表客户端功能或入口构造已验证。

**round11（2026-12-20，集成树 `longtail/forge-integration-3` @ `6b38d8b`，`tier_b_round11_forge`）**

- 汇总：样本 23，`entered_world` 22/23，success 16，skipped 5，failed 2。
- success 16：`1.21.1-macrokeybinds-1.3.1`、`BetterF3-11.0.3-Forge-1.21.1`、`Boxlib-forge-14.4.2`、`cloth-config-15.0.166-forge`、`Clumps-forge-1.21.1-19.0.0.1`、`dynamic-fps-3.11.4+minecraft-1.21.0-forge`、`enchdesc-forge-1.21.1-21.1.11`、`guiscalekeys-forge-1.21.1-1.0.0.1`、`jei-1.21.1-forge-19.76.1.484`、`NoChatReports-FORGE-1.21.1-v2.9.1`、`Searchables-forge-1.21.1-1.0.2`、`shulkerboxtooltip-forge-5.1.9+1.21.1`、`asteorbar-forge-1.21.1-1.5.3`、`BuildGuide-1.21-0.4.9`、`outerjardemo`、`wthit-1.21.1-forge-12.11.0`。
- skipped 5（`clientSideOnly`）：`Controlling-forge-1.21.1-19.0.7`、`DayCount-1.6.2-Forge-mc1.21`、`entityculling-forge-1.12.3-mc1.21.1`、`MouseTweaks-forge-mc1.21-2.26`、`tagtooltips-forge-1.21.1-1.2.0`。
- failed 2：`CoordinatesDisplay-forge-13.2.0`（已进世界；日志有 `degrade client-only class ...ConfigScreen ... Screen is absent`，但仍出现 `mod coordinatesdisplay failed ... NoClassDefFoundError ConfigScreen`，矩阵判 failed）；`Bookshelf-forge-1.21.1-21.1.60`（未进世界；`NoSuchFieldError: Services does not have member field CachedSupplier CONTENT_PROVIDERS`）。
- 相比 round10：`enchdesc`、`jei`、`asteorbar`、`wthit` 由 failed 转 success；failed 6→2。

**round12（2026-12-20，最终集成树 `longtail/forge-integration-4`，`tier_b_round12_forge`，最终证据）**

- 汇总：样本 23，**`entered_world` 23/23**，**success 17**，**skipped 6**，**failed 0**。
- success 17：`1.21.1-macrokeybinds-1.3.1`、`BetterF3-11.0.3-Forge-1.21.1`、`Boxlib-forge-14.4.2`、`cloth-config-15.0.166-forge`、`Clumps-forge-1.21.1-19.0.0.1`、`dynamic-fps-3.11.4+minecraft-1.21.0-forge`、`enchdesc-forge-1.21.1-21.1.11`、`guiscalekeys-forge-1.21.1-1.0.0.1`、`jei-1.21.1-forge-19.76.1.484`、`NoChatReports-FORGE-1.21.1-v2.9.1`、`Searchables-forge-1.21.1-1.0.2`、`shulkerboxtooltip-forge-5.1.9+1.21.1`、`asteorbar-forge-1.21.1-1.5.3`、`Bookshelf-forge-1.21.1-21.1.60`、`BuildGuide-1.21-0.4.9`、`outerjardemo`、`wthit-1.21.1-forge-12.11.0`。
- skipped 6：`Controlling-forge-1.21.1-19.0.7`、`DayCount-1.6.2-Forge-mc1.21`、`entityculling-forge-1.12.3-mc1.21.1`、`MouseTweaks-forge-mc1.21-2.26`、`tagtooltips-forge-1.21.1-1.2.0`（以上 5 个为专用服务端 `clientSideOnly` 跳过）；`CoordinatesDisplay-forge-13.2.0`（harness 依 skip 行归类为 skipped：日志含 `degrade client-only class ...ConfigScreen ... Screen is absent` 与 `forge mod coordinatesdisplay client-only entrypoint ... skipped on dedicated server: client-only type .../Screen`；`constructed=true`、`entered_world=true`、无 `mod failed`/无异常堆栈，`Done (5.137s)!`；语义是客户端专属入口在专用服务端被跳过，而非样本失败）。
- failed 0：无样本级失败链。
- 相比 round11：`CoordinatesDisplay` failed→skipped，`Bookshelf` failed→success；其余 21 个样本状态一致。`Bookshelf` 最终日志：`[Puzzle] initialised bookshelf`、`Loaded 1290 recipes`/`Loaded 1399 advancements`、`Done`，`constructed=true`、`entered_world=true`、无 `mod_fail_lines`；日志仍保留 Bookshelf 自身 `patch.loot.MixinLootPool @Shadow CONDITIONAL_CODEC` 被 quarantine 跳过与 accessor mixin `IllegalClassLoadError` 告警（非阻塞，见 `docs/longtail/forge-w2-15-evidence.md` §6）。
- 口径备注：round12 只跑专用服务端 23 样本（无玩家进服交互）；L3 样本级探针 N/A，仅系统级 kernel_gate 961 checks + conformance 8/8；`success` 不代表客户端渲染/交互已验证；`BuildGuide`、`outerjardemo` 的 `constructed=false` 口径同 round10。harness 说明：首次全量运行时旧 runner 把 sponge `[mixin/FATAL]` 横幅误当进程级 fatal 早停，导致 Bookshelf 一次假阴性；修正 runner 致命判断后**完整重跑 23 样本**得到本结果（`E:\_puzzle-scratch\int4\matrix_final.log`）。

### 7.7 验证与工具链

1. 在有 Go 工具链的环境 `go build` 更新 `./pdt`，确认 `audit.go` 新增的 `forge-shim/src` 扫描通过（`tools/pdt-go/audit.go`，本机无 Go 链未本地重建）。
2. 用「有玩家进服」的环境补测 §7.1 全部事件，并走 `build.sh → 服务端 → 离屏客户端 → 进世界 → ./pdt issues --fail-on P0 → ./pdt audit` 全链路。
3. 第二批抽样轻量模组（AppleSkin、Controlling、Jade、Patchouli、FerriteCore 等）加入 `matrix/forge/mods/`，每个记录：能识别 / 能实例化 / 生命周期走完 / 进服无异常 / 可交互。
4. 每轮复测记录按键注册数、标题屏 tick、ERROR/Exception 计数，更新 §1.3 基线。

### 7.8 残余缺口与诚实限制（Forge 收尾汇总）

> 汇总口径（与 `docs/HANDOVER.md` §24.4 / §25.4 对齐）：以下为 Forge 长尾块收尾后仍存在的缺口与诚实限制，实测基线见 §7.6 / §7.7 与 `conformance/matrix-report.json`。round12 为专用服务端 23 样本矩阵（`entered_world` 23/23、success 17、skipped 6、failed 0）；round13（2026-12-20 晚）只做了纯 shim / compat 的残余收尾（物品背包包装器与 `giveItemToPlayer`、世界级 capability 查询、Architectury common 事件桥、`@HasResult` 误报澄清），**未重跑 Tier B 矩阵**，矩阵口径仍为 round12；这些限制不因门禁全绿而消失。

- **真实玩家进服交互 / 真实网络管线未验证**：真实玩家进服交互、真实 MC Netty 完整管线、真实收件人路由（`PLAYER` / `ALL` / `EXCEPT` / `TRACKING` / `CHUNK` / `DIMENSION`）、登录握手全路径仍未验证；网络与配置同步自测走的是家族中性 `SocketTransport` loopback TCP 往返（`ConfigSyncService` 亦为本地 TCP loopback），**不是真实 Netty 场景**。
- **客户端运行期矩阵未建立**：客户端进服后的交互/渲染运行期矩阵尚未建立；round12 仅跑专用服务端 23 个真实样本（无玩家进服交互），样本级行为探针 N/A，L3 仅系统级门禁（kernel_gate + conformance）；`success` 仅表示服务端 `Done` 且无样本失败链，**不代表客户端渲染或交互已验证**。
- **API 长尾与语义缺口**：
  - Architectury（round13 后：32 个 shim 类 + 65 断言）：starter slice + common 事件桥已接——`EventHandler.init()` 幂等订阅 Forge 家族总线，把 `ServerAboutToStart/Starting/Started/Stopping/Stopped`、`ServerTickEvent`、`LevelTickEvent`（仅 `ServerLevel`）、`PlayerTickEvent`、`PlayerLoggedIn/OutEvent` 分别转发到 `LifecycleEvent`（服务器五态）、`TickEvent`（`SERVER_PRE/POST`、`SERVER_LEVEL_PRE/POST`、`PLAYER_PRE/POST`）、`PlayerEvent`（`PLAYER_JOIN/QUIT`）；字段与嵌套监听器接口按 `architectury-13.0.8-neoforge.jar` javap 对齐。**残余**：其余 common 事件（`CommandRegistrationEvent`、`CommandPerformEvent`、`ChatEvent`、`BlockEvent`、`EntityEvent`、`InteractionEvent`、`ExplosionEvent`、`LootEvent`、`ChunkEvent`）、客户端专用事件（`ClientLifecycleEvent`、`ClientTickEvent`、`ClientPlayerEvent`、GUI/渲染）、其余 `PlayerEvent` 字段（`PLAYER_RESPAWN`、`PLAYER_ADVANCEMENT`、`PLAYER_CLONE`、`CRAFT_ITEM`、`SMELT_ITEM`、`PICKUP_ITEM_PRE/POST`、`CHANGE_DIMENSION`、`DROP_ITEM`、`OPEN_MENU`、`CLOSE_MENU`、`FILL_BUCKET`、`ATTACK_ENTITY`）未声明/未桥接；`LifecycleEvent.SERVER_LEVEL_LOAD/UNLOAD/SAVE` 与 `SETUP` 字段已声明但不自动发布；`EventFactory.attachToForge*` 仍为形状桩；网络入站分发到 Architectury 接收器、注册表 staged→landing 回调回放未接；无真实 1.21.1 Forge 渠道样本对照。
  - Bookshelf 自定义 `Ingredient` 因 vanilla `Ingredient` 为 final/private 无法继承，仅表面建模；`AbstractIngredient` 同样仅表面覆盖。
  - Forge 能量（`IEnergyStorage` / `EnergyStorage` / `EmptyEnergyStorage`）仅内存与 NBT 往返，无存档/网络同步/第三方能量桥接。世界级 capability 查询（round13）已接 block entity 路径：`CapabilityAttachBridge.resolveAt(level, pos, cap, side)` 反射调用 `level.getBlockEntity(BlockPos)` 后按对象级 `resolve` 解析，`CapabilityMethodCompat` 只在 `Level` 上追加 3 参 `getCapability(Capability, BlockPos, Direction)` 注入（2 参注入不变，非 Level 根不注入 3 参）；**残余**：无 chunk / 世界级 provider 解析，`BlockGetter` / `LevelReader` 静态类型调用仍缺 `IForgeBlockGetter` 扩展接口，3 参注入只做了字节码级验证（真实世界内的 `getBlockEntity` 运行路径未在真实服务端/客户端实跑）。
  - `FluidUtil`（round13 后）：容器↔tank 子集 + 世界查询——`getFluidHandler(Level, BlockPos, Direction)` 走 `resolveAt(..., FLUID_HANDLER, side)`，`interactWithFluidHandler(player, hand, level, pos, side)` 先解析位置处理器再委托裸处理器重载。**残余**：`tryPickUpFluid` / `tryPlaceFluid`（世界内倒流体、替换/破坏方块）、`destroyBlockOnFluidPlacement`、桶装灌装/倒出音效、逐栈能力副本未接；`interactWithFluidHandler` 的玩家背包查找仍只走手持栈（不经玩家 `ITEM_HANDLER`）。
  - 物品/背包（round13 后）：新增 `net.minecraftforge.items.wrapper.InvWrapper`（`Container` ↔ `IItemHandlerModifiable`：模拟/提交、先补同栈、槽位上限与溢出返回、越界校验、`setChanged`）与 `PlayerMainInvWrapper`（仅 36 个主背包槽，不含盔甲/副手）；`ItemHandlerHelper.giveItemToPlayer` 实装——优先玩家对象上已 attach 的 `ITEM_HANDLER` provider，否则回退 `PlayerMainInvWrapper`，`insertItemStacked` 后残留经 `player.drop(remainder, false)` 丢弃。**残余**：玩家对象不会自动挂 `ITEM_HANDLER` 能力（`player.getCapability(ITEM_HANDLER)` 仅在 mod 自行 attach provider 时命中）；`InvWrapper` 未实现 `INBTSerializable<CompoundTag>`；`PlayerMainInvWrapper` 变更只 `setChanged()`，不广播容器菜单、不发 `PlayerContainerEvent`；`giveItemToPlayer` 溢出丢弃路径未在真实服务端实跑（自测只覆盖无溢出路径 + attached provider 路径）；`ItemStackHandler` 仍只有 standalone NBT 快照回填。
  - EventBus 语义（round13 核对）：**`@HasResult`「跨监听器合并不存在」**——用 `javap -c` 对照 `eventbus-6.2.33.jar` 的 `EventBus.post`，真实总线按优先级顺序调用监听器后只返回 `isCanceled()`，全程不调用 `hasResult()` / `getResult()`，结果由消费方读 `getResult()` 自行裁决；shim 行为与之一致，原「不跨监听器合并」条目撤销。**残余**：`EventBusEngine` / `IEventListenerFactory` 插件式 ASM 装配未建（shim 用反射 / MethodHandle）；`Event.getListenerList()` / `ListenerList` 内部注册表未暴露；异常后派发策略与真实 eventbus 不同（真实总线 catch → `exceptionHandler.handleException` → **重抛**；shim 默认单监听器隔离继续派发，已接 `setExceptionHandler` 时回调）；`shutdown()`/`start()` 状态机未挂接 FML 生命周期。
  - 其他形状桩 / 未接触发点：`RegisterClientCommandsEvent`、`AttachCapabilitiesEvent` 通用派发不完整、`ScreenEvent.Opening` / `GatherComponents` 回写限制等，逐项见 §7.2–§7.5。`RegisterEvent.getForgeRegistry()` 已返回非空 `IForgeRegistry` 视图（读走 vanilla + family staged/landed，写走 family 服务、冻结后拒绝）；`ModContainer.getModInfo()` / `getOwningFile()` 返回轻量快照记录（非 forgespi `IModInfo` / `IModFileInfo` 实例）；`ModList.getModFiles()` / `getModFileById()` / `getAllScanData()` / `forEachModFile()` / `applyForEachModFile()` 仍为形状桩（forgespi `IModInfo` / `IModFileInfo` / `IModFile` 类型未建模，`getMods()` 返回 `List<ModContainer>` 而非 `List<IModInfo>`）。
- **样本口径与客户端专属入口**：`CoordinatesDisplay` 未在代码中被显式标为 client-only skip；round12 的 skipped 归类（场景 B）依赖失败链归因（`ClientOnlyClassGuard.clientOnlyFailureReason`）与 BoxLib `ClientUtils.getConfigFolder()` 配置目录回退，而非静态 client-only 标记（静态「引用即跳过」会误伤 `dynamic-fps` 类混合模组）；`ClientUtils.getClient()` 真实客户端实例仍未提供。`BuildGuide` / `outerjardemo` / `wthit` 3 个 success 样本 `constructed=false`，说明入口构造未被生命周期标记确认（`level1_constructed` 16/23）；`Bookshelf` 日志仍保留其自身 mixin quarantine / accessor `IllegalClassLoadError` 非阻塞告警。
- **JarJar / AT / 其他**：`outerjardemo` 仅验证到进世界（`constructed=false`），JarJar 嵌套路径边界待更多真实样本；`AccessTransformer` 的 `parseAt` 已接 `AtSrgMapper`，但 `private`/`private-f` 只读不宽化、无映射 SRG 条目无法命中（仅日志提示）。

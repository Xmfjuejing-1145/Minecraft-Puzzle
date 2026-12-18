# 路线图

> ⚠️ **未完成（WIP）/ 实验性**：Minecraft Puzzle 仍处于早期开发阶段，功能不完整、存在大量已知问题，**请勿用于日常游玩**。本文档描述开发中状态，可能随时变化。

## M0 — 内核（已完成）

- [x] 安装解析、去混淆、签名剥离、内容寻址缓存
- [x] 双进程启动与可靠工作目录
- [x] 精确集合的子优先类加载器
- [x] 适配器 SPI + 并行发现 + 失败隔离
- [x] 原生格式 PulMod：`.PulMod` 归档 + `puzzle.mod.json` 元数据
- [x] 服务端实测到 `Done`

## M1 — Mixin（最高优先级）

没有 mixin，绝大多数真实模组只是"被加载"而不会真正生效。

- [ ] 在游戏主类之前启动 SpongePowered Mixin，接管类提供者
- [ ] 模组元数据支持 `mixins` 列表（三个生态的字段都要映射到统一表示）
- [ ] Fabric 侧：解析 refmap，把 Yarn 名注解改写成 Mojmap（旧原型 `PolyLoader` 里已有可复用的实现）
- [ ] Access widener → access transformer
- [ ] 验收：一个 `@Inject` 模组能改到原版方法

## M2 — Fabric API 层

- [ ] `net.fabricmc.loader.api` 补全（`ModContainer` / `ModMetadata` / `MappingResolver`）
- [ ] 模块优先级：lifecycle-events → registry-sync → networking → rendering → key-binding
- [ ] 事件桥接到 Minecraft Puzzle 自己的 `EventBus`（而不是直接暴露 MC 内部）
- [ ] 验收：AppleSkin 这类依赖少量 API 的模组能完整初始化

## M3 — NeoForge API 层

- [ ] `net.neoforged.bus.api` 事件总线
- [ ] `DeferredRegister` + 注册事件
- [ ] 数据组件 / Capability 替代
- [ ] 网络 payload 注册
- [ ] 验收：一个只做注册与事件的 NeoForge 模组能加载

## M4 — Forge API 层

在 M3 的基础上处理 Forge 的补丁差异与 SRG 历史问题。工作量最大、优先级最低。

- [x] Forge 50+（1.20.6 起）运行时即用 Mojmap：1.21.1 Forge 模组**无需重映射**，只需元数据翻译 + shim
- [x] `mods.toml` 解析（javafml / `[[mods]]` / `[[dependencies.x]]` / `[[mixins]]`）+ `@Mod` / `@Mod.EventBusSubscriber` / `@OnlyIn` 扫描
- [x] `net.minecraftforge.eventbus.api` 事件总线（`IEventBus` / `EventBus` / `@SubscribeEvent` / `addListener(Consumer)` 用 TypeResolver 还原事件类型）
- [x] 每模组事件总线（`FMLJavaModLoadingContext` / `ModList` / `ModContainer`）+ 共享游戏总线 `MinecraftForge.EVENT_BUS`
- [x] `DeferredRegister` / `RegistryObject` / `ForgeRegistries` + `RegisterEvent` 驱动
- [x] FML 生命周期事件（`FMLCommonSetupEvent` / `FMLClientSetupEvent` / `FMLDedicatedServerSetupEvent` / `InterModEnqueueEvent` / `InterModProcessEvent` / `FMLLoadCompleteEvent`）
- [x] 服务器生命周期事件（`ServerAboutToStart` / `ServerStarting` / `ServerStarted` / `ServerStopping` / `ServerStopped`）桥接到 `MinecraftForge.EVENT_BUS`
- [ ] Capability / 网络（`SimpleChannel`）/ 配置（`ForgeConfigSpec`）/ 数据组件 / 事件结果与可取消语义的完整还原
- [ ] 验收（下一阶段）：一个真实小型 Forge 模组（非 demo）能完整初始化

## M5 — 客户端与性能

- [ ] 客户端启动验证（资源索引、natives、窗口）
- [ ] 类索引与重映射的增量缓存
- [ ] 启动耗时预算：< 150 ms（不含 JVM 与游戏自身）
- [ ] 崩溃报告标注"哪个模组的哪一步"

## 明确不做

- 让一个适配器同时兼容三个生态的 API（必然互相污染）
- 修改用户的 mods 目录或原版 jar（只写 `.puzzle/` 缓存）


---

## 状态（2026-12-18，0.1.0）

| 里程碑 | 状态 |
|---|---|
| M0 内核（安装解析、去混淆、类加载、适配器、PulMod 原生格式） | ✅ |
| M1 Mixin（原生 + Fabric，含 refmap 改写） | ✅ |
| M2 Fabric：loader / 入口点 / lifecycle 事件 / 网络注册 | ✅（网络为空实现） |
| M2 Fabric：内嵌 jar（JiJ） | ✅ |
| M2 Fabric：registry | ✅（初始化移入 bootstrap 窗口） |
| M2 Fabric：渲染 / 按键模块 | ❌ |
| M3 NeoForge：`@Mod` / 事件总线 / DeferredRegister | ✅ |
| M3 NeoForge：数据组件、网络 payload、能力 | ❌ |
| M4 Forge：`mods.toml` / `@Mod` / 事件总线 / DeferredRegister / RegisterEvent / FML 生命周期 | ✅（最小闭环 M4.1） |
| M4 Forge：Capability / 网络 / Config / 真实模组验收 | ❌ |
| 客户端启动 | ✅（macOS arm64，到主菜单；Windows x64 离屏到标题界面） |
| 内嵌 jar / access widener | ❌ |

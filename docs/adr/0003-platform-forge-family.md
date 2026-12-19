# ADR-0003：platform-forge-family 起步骨架（P4 第一波，行为零变化）

- 状态：已接受（2026-12-19，P4 起步）
  - 后续进展（2026-12-19，P4 第二波）：阶段 B（AT → ACCESS 阶段 transformer）、阶段 C（双总线事件分发语义）、
    阶段 H（`ForgeProfile`/`NeoForgeProfile`/`PlatformProfiles`）已落地，见 [ADR-0004](0004-forge-family-dispatch-and-access.md)。
    其中事件优先级语义按 Forge 约定修正为 **higher runs first**（本 ADR 骨架期 Javadoc 的 “lower runs first” 为占位说明）。
- 适用范围：`src/main/java/dev/puzzle/platform/forge/family/**`（Forge 系共享内核骨架）；`tools/kernel_selftest/PlatformForgeFamilySelfTest.java`
- 依据：《Forge 块路线纠正与重构方案》§3.1 / §3.3 / §3.5 / §4.1 / §5 P4 / §8.1
- 关联：[ADR-0001](0001-kernel-invariants.md) 六条不变量（I1 内核零平台/原版类型；I2 变换只在管线内；I4 平台总线由适配器自实现）；[ADR-0002](0002-mixin-engine.md) Mixin 引擎决策门

## 1. 背景

方案 §3.1 把 Forge 系拆成共享内核 `platform-forge-family` 与两个配置档 `platform-forge` /
`platform-neoforge`；§5 P4 要求"先 Forge 后 NeoForge"，按优先顺序落地运行时契约：
合成成员注入 → AT → 生命周期阶段与双总线 → 注册表（暂存 + 冻结）→ capability/附件 → 网络 →
配置/资源包等外围，每个契约配对应探针 mod 并纳入 CI。

当前仓库里 Forge 适配仍是旧路径：`dev.puzzle.adapter.forge.ForgeAdapter`（mods.toml 解析 +
`@Mod`/`@EventBusSubscriber` 扫描）与 `dev.puzzle.compat.*`（按类名做字节码改写），经
`CompatPatches` 注册进管线。P4 起步波次的目标是**先把共享内核的契约骨架立起来**，与旧路径并存，
不被默认启动链路调用，不改旧行为；后续波次再按 Strangler 方式逐层替换。

## 2. 决策

### 2.1 包与模块映射

| 方案模块 | 本仓库落点 | 状态 |
|---|---|---|
| `platform-forge-family`（Forge/NeoForge 共享内核） | `dev.puzzle.platform.forge.family` | ✅ P4 起步骨架（本 ADR） |
| `platform-forge`（Forge 配置档） | 待建（建议 `dev.puzzle.platform.forge`） | ⏳ P4 后续 |
| `platform-neoforge`（NeoForge 配置档） | 待建（建议 `dev.puzzle.platform.neoforge`） | ⏳ P4 收尾 |

### 2.2 并存与零行为变化约束

- 新模块**不**向 `dev.puzzle.kernel.spi.PlatformAdapters` 注册；`ForgePlatformFamily`
  实现 `PlatformAdapter` 仅为 SPI 契约对齐，启动链路只认既有适配器。
- 不修改、不删除 `dev.puzzle.adapter.forge.**`、`dev.puzzle.compat.**`、`forge-shim/**` 的
  既有行为；本波次没有任何启动路径会调用新模块的类。
- 新模块源码不出现 `net.minecraft.*` / `net.minecraftforge.*` / `net.neoforged.*` /
  `net.fabricmc.*` / `dev.architectury.*` 编译期依赖，也不调用 `defineClass`（I1/I2 精神外延）。
- 规则只引用内核 `dev.puzzle.kernel.patch.PatchRules`，**不重复实现规则**；字节码改写仍由
  kernel-patch / 管线负责。

### 2.3 本波次交付的契约骨架

| 契约 | 类型 | 职责（骨架级） | 后续波次接线 |
|---|---|---|---|
| `ForgePlatformFamily` | 版本线描述符 | 锁定 MC 1.21.1 / Forge 52.x / JDK 21；`registryMode=STAGED`；`matches(platformId)`；SPI 默认阶段顺序 | 配置档（Forge / NeoForge）继承或引用本描述符；opt-in 装配进 `PlatformAdapters` |
| `bridge.SyntheticMemberBridge` | 合成成员注入桥接 | 把 `PatchRules` 的规则、transformer、提供成员、归因 manifest 转发给 Forge 运行时；查询/覆盖判定不自带规则 | 替换 `compat.*` 合成成员注入；链接审计缺口清单逐条转为规则 |
| `bridge.AccessTransformerBridge` | AT 桥接接口 | 解析 Forge AT 语法行（访问级别 + owner + 成员 + 描述符），产出不可变 `AtEntry` 列表与诊断；访问级别映射 JVM flag | ACCESS 阶段 transformer 消费变更表；与 AW 合并到同一访问变更表 |
| `lifecycle.LifecyclePhase` | 生命周期阶段枚举 | CONSTRUCT → REGISTRY → LOAD → SETUP → COMPLETE；顺序/先后判定 | 接 FML 阶段与 mod bus 生命周期事件派发 |
| `lifecycle.BusKind` / `EventBus` / `DualBus` | 双总线骨架 | mod bus（生命周期事件）/ game bus（玩法事件）；处理器登记、优先级、可取消标记；冻结后拒登记；阶段单向推进；两总线互不转订 | 接反射事件分发；优先级排序、取消传播、返回值语义；`@Mod.EventBusSubscriber` 扫描结果投递 |
| `registry.RegistryService<T>` | 注册表冻结模型 | STAGED 暂存；窗口内 `register`；`freeze()` 生成不可变快照；窗口外写入抛 `IllegalStateException`；按 key/id 查找；冻结幂等 | 委托 `DeferredRegister` / `RegistryObject` / `RegisterEvent`；接入注册表窗口状态机 |

### 2.4 自测

`tools/kernel_selftest/PlatformForgeFamilySelfTest.java`（与既有 `kernel_selftest` 同风格，
单文件源码模式运行），覆盖：描述符版本锁定与 STAGED 时序、桥接与 kernel-patch 规则一致性（无自有规则 id）、
AT 解析/诊断/不可变、双总线隔离与冻结拒登记、阶段单向推进、注册表暂存/快照/冻结拒写。

运行命令（Windows，JDK 21）：

```
java -cp build/classes;libs/* tools/kernel_selftest/PlatformForgeFamilySelfTest.java
```

私有编译目录 `build_verify_p4/` 仅用于本波次验证，结束前删除；不运行 `./build.sh`、
`tools/kernel_gate.sh`。

## 3. P4 迁移清单（按方案 §4.1 优先顺序）

> 验收基线：方案 §4.1 DoD——未改动的探针 mod 可直接调用原版类上的补丁成员、读写 AT 放宽的私有成员、
> Mixin/MixinExtras 生效、走完 mod bus 生命周期、`DeferredRegister` 物品进入世界、capability 挂载、
> 网络包收发；Tier B 首批 8 个真实 mod 至少 6 个可启动并进入世界（§8.3）。

### 阶段 A：合成成员注入（桥接契约落地）

- [ ] 链接审计缺口（`linkage-report.json` 的 `patch-rule` 类）逐条转为 `kernel.patch` 声明规则，
      经 `SyntheticMemberBridge` 暴露给 Forge 运行时；每条规则带 id/版本/归因。
- [ ] 优先"注入接口 + default 方法"路径（`Entity#getCapability` 类调用兼容）；需要真实字段/枚举
      扩展时再插字段、克隆枚举常量（`IExtensibleEnum` 语义）。
- [ ] 探针 mod：`probe-linkage`（调用原版类上的补丁成员）。
- [ ] 旧 `compat.*` 合成成员类按规则覆盖情况逐个退役，保留一个版本周期兼容开关（P5）。

### 阶段 B：AccessTransformer / AccessWidener

- [ ] AT 解析结果接入 ACCESS 阶段 transformer，产出统一访问变更表；Forge AT 与 Fabric AW 各自
      解析后落到同一表（方案 §3.3）。
- [ ] 探针 mod：`probe-at`（AT 放宽的私有成员读写）。
- [ ] 变更表纳入管线归因报告与 dump。

### 阶段 C：生命周期阶段与双总线

- [ ] FML 阶段映射到 `LifecyclePhase`；mod bus 生命周期事件按阶段派发；game bus 承载玩法事件，
      优先级/可取消/返回值语义补齐。
- [ ] `@Mod.EventBusSubscriber` 扫描结果按 mod id 投递到对应总线；总线之间不做硬映射（I4）。
- [ ] 探针 mod：`probe-lifecycle`（mod bus 阶段顺序）。

### 阶段 D：注册表（暂存 + 冻结）

- [ ] `DeferredRegister` / `RegistryObject` 委托 `RegistryService`（STAGED），不再自建第二套注册表；
      RegisterEvent 驱动批量落地；冻结后窗口外写入直接抛错。
- [ ] 探针 mod：`probe-registry`（DeferredRegister + 冻结）。

### 阶段 E：能力 / 附件

- [ ] capability 落到 `AttachmentService` 抽象之上；`RegisterCapabilitiesEvent` 接 mod bus。
- [ ] 探针 mod：`probe-capability`（能力挂载）。

### 阶段 F：网络

- [ ] SimpleChannel / payload registrar 落到 `ChannelService` 之上。
- [ ] 探针 mod：`probe-network`（SimpleChannel 收发）。

### 阶段 G：配置 / 资源包等外围

- [ ] 数据包 / 资源包加载、配置规范接入；探针 mod：`probe-resource`。
- [ ] Tier A 探针集（§8.2）全部纳入 CI；Tier B 首批 8 个真实 mod 回归矩阵（§8.3）。

### 阶段 H：NeoForge 配置档

- [ ] 共享内核复制/下沉到 `platform-neoforge` 配置档（21.1.x 线），版本差异做成配置而非硬编码。
- [ ] Forge 线 DoD 全绿后再启动 NeoForge 回归。

## 4. 边界门禁结果（本波次实测）

- `python tools/check_boundaries.py`：**PASS（I1/I2）**，violations=0；advisory 均为既有
  kernel→compat/aw/mixin 引用（ADR-0001 已登记，逐步清零），新模块未引入新的 advisory。
- 新包 `dev.puzzle.platform.forge.family` 源码扫描：无平台/原版类型 import，无 `defineClass` 调用。
- 私有编译 `build_verify_p4/`：javac 21 退出码 0；自测 **65 passed / 0 failed**，退出码 0。

## 5. 未完成项（移交后续波次）

1. `platform-forge` / `platform-neoforge` 配置档包尚未建立；家族描述符未接入 `PlatformAdapters`
   （刻意 opt-in，待阶段 A–D 契约落地后再装配）。
2. 事件反射分发、优先级排序、取消传播与返回值语义未实现；当前 `EventBus` 只保证登记/冻结/隔离契约。
3. AT 变更表尚未接 ACCESS 阶段 transformer；本波次只有解析与数据模型。
4. `RegistryService` 未接 `DeferredRegister`/`RegistryObject`/`RegisterEvent`；内核侧
   lifecycle/registry 原语仍在 `compat` 桥与 shim 内（ADR-0001 模块映射表 ⏳ 项）。
5. 探针 mod 集（Tier A）与真实 mod 回归矩阵（Tier B）未建；链接审计缺口清单尚未逐条转为规则。
6. Mixin 决策门（P3）结论未在本波次落地；新模块不依赖任何 Mixin 引擎。

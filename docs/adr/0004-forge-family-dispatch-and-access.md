# ADR-0004：Forge 系事件分发语义、AT 接入 ACCESS 阶段、Forge/NeoForge 配置档（P4 阶段 B/C/H）

- 状态：已接受（2026-12-19，P4 第二波）
- 适用范围：`dev.puzzle.platform.forge.family.**`、`dev.puzzle.platform.forge.ForgeProfile`、
  `dev.puzzle.platform.neoforge.NeoForgeProfile`、`dev.puzzle.platform.PlatformProfiles`、
  `dev.puzzle.boot.GameClassLoader`（opt-in 接线）、`dev.puzzle.boot.Bootstrap`（opt-in 装配）、
  `tools/kernel_selftest/PlatformForgeFamilySelfTest.java`、`tools/conformance.py`
- 依据：《Forge 块路线纠正与重构方案》§3.3 / §3.4 / §3.5 / §4.1 / §5 P4；[ADR-0001](0001-kernel-invariants.md)；
  [ADR-0003](0003-platform-forge-family.md) §3 迁移清单阶段 B/C/H
- 前置：ADR-0003 的 P4 骨架（描述符、SyntheticMemberBridge、AccessTransformerBridge 解析、
  DualBus/EventBus 登记、RegistryService）

## 1. 背景

ADR-0003 交付了 `platform-forge-family` 骨架并列出阶段 A–H 迁移清单。本波次落地其中三项
数据/控制面契约（全部保持**默认关闭、opt-in 开启、默认启动链路零行为变化**）：

- 阶段 B：AT 解析结果接入 ACCESS 阶段 transformer，产出统一访问变更表；
- 阶段 C：双总线反射事件分发、优先级排序、取消传播、返回值语义、生命周期阶段事件；
- 阶段 H：`platform-forge` / `platform-neoforge` 配置档包（版本差异数据化）与装配入口。

同时解锁 `tools/conformance.py run`（此前因 Windows 仅探测到 WSL bash 而 SKIP）。

## 2. 决策

### 2.1 事件模型与分发语义（阶段 C）

新增/升级（均在 `dev.puzzle.platform.forge.family.lifecycle`，零平台类型 import）：

| 类型 | 作用 |
|---|---|
| `EventPriority` | `HIGHEST(200) → HIGH(100) → NORMAL(0) → LOW(-100) → LOWEST(-200) → MONITOR(-300)`，声明顺序即分发顺序；`nearest(int)` 映射整型优先级 |
| `Event` | 平台无关事件基类：`isCancelable/setCanceled`、`hasResult/getResult/setResult(Result{DENY,DEFAULT,ALLOW})`；非法调用抛 `UnsupportedOperationException`（对齐 Forge `Event` 契约） |
| `Subscribe` | 族内注解（`priority` + `receiveCancelled`），形状对齐 Forge `@SubscribeEvent` |
| `LifecyclePhaseEvent` | `previous/current` 阶段迁移事件，由 `DualBus.advanceTo` 在 **mod bus** 上派发 |
| `EventBus` | 登记 + `post(Event)` 分发（见下） |
| `DualBus` | `advanceTo` 在阶段切换后向 mod bus 派发 `LifecyclePhaseEvent`（仅 mod bus，I4） |

`EventBus.post(Event)` 语义（对齐 Forge EventBus 6.x 对外契约）：

1. **类型匹配**：按事件类继承链（父类 + 所有接口）的全限定名与简单名匹配处理器登记时的类型 token；
2. **优先级**：整数 `priority` **从高到低**执行（HIGHEST 最先、MONITOR 最后）；同优先级按注册顺序稳定排序。
   > 更正：ADR-0003 骨架期 Javadoc 写的 “lower runs first” 只是占位说明；本波次按 Forge 约定改为 **higher runs first**，
   > 并以 `EventPriority.weight()` 与之互通。原有 65 项自测无排序断言，不受影响。
3. **取消传播**：事件一旦被取消，只有 `receiveCancelled=true` 的处理器继续收到；
4. **异常隔离**：单个处理器抛出的异常交给 `setExceptionHandler`（缺省打印；`-Dpuzzle.debug.events` 时打栈），
   不影响后续处理器；
5. **返回值**：`post` 返回事件最终是否被取消（`IEventBus.post` 语义）；
6. **反射登记**：`registerAnnotated(Object)` 扫描实例方法（忽略 static）、`registerAnnotatedClass(Class)` 扫描静态方法；
   识别的注解按**全限定名**匹配：本包 `Subscribe`、`net.minecraftforge.eventbus.api.SubscribeEvent`、
   `net.neoforged.bus.api.SubscribeEvent`（不引入编译期平台依赖）；`priority` 支持枚举或整数，
   `receiveCancelled/receiveCanceled` 两种拼写均可；单参且参数类型非 `Object`；实例/静态注解均通过反射调用；
7. **注销**：`unregister(subscriber)` 按身份移除并保持其余处理器注册顺序；
8. **冻结**：`freeze()` 后拒绝一切新登记（含注解扫描入口），已登记处理器仍可分发。

### 2.2 AT 统一访问变更表 + ACCESS 阶段 transformer（阶段 B）

- `AccessTransformerBridge` 扩展为真实 Forge `accesstransformer.cfg` 语法：
  - 行尾 `#` 注释；`-f`（移除 final）/ `+f`（加 final）后缀（如 `public-f`、`protected-f`、`private-f`）；
  - 方法/构造器同时支持 `name()` 紧凑 token（`getSprite()L...;`、`<init>()V`）与 `name descriptor` 两段式；
  - `AtEntry` 增加 `removeFinal()/addFinal()` 两个分量（保留旧 5 参构造器）；`isClassEntry()/isMethodEntry()`。
  - **只放宽、不收窄**：`private`/`default` 目标不会降低既有访问级别；但 `private-f`/`protected-f` 的 `-f`
    仍会移除 `ACC_FINAL`（与 Forge 语义一致；旧 `AccessWidener.parseAt` 会整行忽略 `private-f`，这是 opt-in 路径的
    有意差异，见 §4 风险）。
- 新增 `bridge.AccessChangeTable`：不可变、线程安全、可重放的统一访问变更表
  （类级 widen/removeFinal/addFinal；字段按名字；方法按 `name+desc`）；`fromAtLines/fromParseResult/builder`；
  `targets()` 不可变、`rulesFor()` 返回不可变 `OwnerRules`（含 `MemberChange`）。
- 新增 `bridge.AccessChangeTransformer implements ClassTransformer`：
  - 归因：`stage=ACCESS / priority=100 / owner=platform:forge-family / name=access-transformer`；
  - 在内核 `AccessWidenerTransformer`（ACCESS/0）之后、MIXIN 之前运行（由 `TransformPipeline` 自动排序/归因/dump）；
  - 仅对表内类生效（`appliesTo` 支持点分与内部名），ASM `ClassWriter(0)` 改写类/字段/方法访问标志与 `ACC_FINAL`；
    无变化时原样返回同一 `byte[]`；幂等；异常吞掉回退原字节（与旧 AW 行为一致）；
  - 类级条目只放宽类本身（与旧 `parseAt` 行为一致），不隐式放宽全部成员。
- 新增 `family.FamilyRuntime`（opt-in 门面）：
  - `-Dpuzzle.platform.family.access=true` → `GameClassLoader` 在 `postGenerate` 管线挂入 `AccessChangeTransformer`；
  - `-Dpuzzle.platform.family.at.file=<path>[;...]` → 追加 AT 文件（平台路径分隔符分隔，缺失/不可读只报告不抛错）；
  - 规则来源：内置 `/dev/puzzle/aw/neoforge.accesstransformer.cfg`（561 条 AT 行 → 352 类 / 558 条有效规则）
    + 追加文件；解析诊断打印但不中断。
  - **默认关闭**，未设属性时 `GameClassLoader` 与原行为逐字节一致。

### 2.3 Forge / NeoForge 配置档（阶段 H）

- `family.FamilyProfileSpec`（record，非空校验、AT 资源必须为绝对 classpath 路径）：
  `id / displayName / apiPackage / loaderVersionLine / descriptorFile / subscribeAnnotation / atResource`。
- `family.FamilyProfile implements PlatformAdapter`：委托 `ForgePlatformFamily` 的 STAGED 语义与 MC 1.21.1 锁线；
  `registryMode()=STAGED`、`pipelineStages()` 取 SPI 默认、`defaultTransformers()` 返回配置档 AT 资源构建的
  `AccessChangeTransformer`（平台自有规则）。
- `dev.puzzle.platform.forge.ForgeProfile`：`forge` / `net.minecraftforge` / `52.x` / `META-INF/mods.toml` /
  `net.minecraftforge.eventbus.api.SubscribeEvent`。
- `dev.puzzle.platform.neoforge.NeoForgeProfile`：`neoforge` / `net.neoforged` / `21.1.x` /
  `META-INF/neoforge.mods.toml` / `net.neoforged.bus.api.SubscribeEvent`。
- `dev.puzzle.platform.PlatformProfiles`：opt-in 装配——`-Dpuzzle.platform.family.profiles=true` 时
  `Bootstrap`（发现模组、发布 `puzzle.platform` 之后）调用 `registerIfEnabled()` 把两个配置档描述符注册进
  `PlatformAdapters`（按 id 覆盖 `AdapterRegistry` 静态块先前登记的内核视图 `ForgeAdapter`/`NeoForgeAdapter`；
  `AdapterRegistry` 的 `ModAdapter` 发现与装配流程不变，仍走旧 `ForgeAdapter`/`NeoForgeAdapter` 路径）。
  默认不注册：`PlatformAdapters.byId("forge")/("neoforge")` 保持原样。

### 2.4 conformance 运行期解锁（`tools/conformance.py`）

- `_find_git_bash()`：Windows 上依次探测 `PUZZLE_BASH` → `which bash`（排除 `System32\bash.exe` WSL 桩）→
  `C:\Program Files\Git\bin\bash.exe` / `...\usr\bin\bash.exe` / `D:\Git\bin\bash.exe` / `E:\Git\bin\bash.exe`；
- `cmd_run` 支持环境变量 `PUZZLE_VERSION_JSON` / `PUZZLE_META` → 追加 `--version-json` / `--libraries-dir`；
  bash 命令用 `shlex.quote` 且路径正斜杠化（兼容中文/空格路径）；
- 结束（成功或超时）时 `_kill_windows_tree()`：`taskkill /PID <pid> /T /F` + PowerShell 兜底按
  `*conformance*build*game*` 命令行清理残留 JVM/bash（MSYS 进程树在 Windows 上不可靠）；
- `run` 记录新增 `probeLines` / `failureLines`，明确 `pass` 只表示探针服务端启动到 `Done (`。

## 3. 验证（本机实测）

| 项 | 命令 | 结果 |
|---|---|---|
| 全量构建 | `./build.sh`（JDK 21 + Git Bash + `PUZZLE_META`） | **BUILD_EXIT=0**（`build_round5.log`） |
| 全量门禁 | `./tools/kernel_gate.sh` | **GATE_EXIT=0**（`kernel_gate_round5.log`）：边界 I1/I2 PASS（files=34, violations=0, advisories=13 未新增）；`KernelPipelineSelfTest` 36/0；`PatchRulesSelfTest` 35/0；`KernelMappingSelfTest` 44/0；`PlatformForgeFamilySelfTest` **160/0**（原 65 + 新增 95，合计 275 checks / 0 failures） |
| 服务端烟测（默认） | `./puzzle --target server --mods run-test/mods-rebase`（timeout 45） | `Done (1.249s)!`，`ERROR` 计数 **0**；upstream Mixin 0.8.7 实际 `Mixing RegistryRegisterMixin/MinecraftServer*Mixin/PayloadCodecMixin`（`server_round5.log`） |
| 服务端烟测（opt-in） | 同上 + `JAVA_TOOL_OPTIONS="-Dpuzzle.platform.family.access=true -Dpuzzle.platform.family.profiles=true"` | `ERROR` **0**，`Done (1.259s)!`；打印 `profiles registered`、`access transformer: 561 AT entries, 352 classes, 558 effective rules`；`family AT applied` 3 个类（`Item`/`LootPool`/`DebugLevelSource`）（`server_round5_optin.log`） |
| conformance 运行期 | `python tools/conformance.py run --timeout 75` + `report` | **RUN_EXIT=0，run: pass**；8 个探针 jar 全部被服务端加载，`Done (8.103s)`（`conformance_run.log`）。探针输出：`probe-at/capability/lifecycle/linkage/network(SimpleChannel[probe-network:main])/registry(item present=true resolved=probe-registry:probe_item)/resource(packType=SERVER_DATA)` 构造成功，`probe-lifecycle` common setup → load complete → server started；**probe-mixin 注入失败**（见下）。运行后无残留进程。 |

**诚实性说明**

- `PlatformForgeFamilySelfTest` 的字节码用例作用于 ASM 合成类 `test/Target`，验证访问标志改写与幂等；
  `FamilyRuntime.accessTransformer()` 只验证内置 AT 解析与 `appliesTo`，真实类上的应用仅通过 opt-in 服务端烟测
  的 3 个类（`Item`/`LootPool`/`DebugLevelSource`）间接验证，未逐个断言字节差异。
- `probe-mixin` 的真实注入失败：`@At("CONSTANT")` 的 `Player::conformance$zeroConstant` 与 `ExtrasProbeMixin`
  对 `Player::getScore()I` 的 `@ModifyExpressionValue`（`@WrapOperation` 同类）合并冲突——
  `InvalidInjectionException: ... cannot inject into Player::getScore()I merged by ExtrasProbeMixin`，
  随后 `ExtrasProbeMixin` 0/1 注入失败、MixinTransformer 按既有策略隔离跳过该配置。这属于上游 Mixin 对
  **真实注入语义**（多 mixin 合并/注入点匹配）的探针用例问题，也是“P3 真实注入差分未完成”的直接证据；
  本轮未修改探针 mixin。
- `run: pass` 不等于 8 项契约断言 PASS：`probe-mixin` 失败已记入 `report.json` 的 `failureLines`，其余探针只证明
  “构造/注册/生命周期钩子被调用”。

## 4. 风险与已知差异

1. `private-f`/`protected-f` 在 opt-in AT 路径会移除 `ACC_FINAL`（Forge 语义）；旧 `AccessWidener.parseAt` 忽略这些行。
   目前 opt-in 默认关闭，两者并存不影响默认运行；切默认前需用真实 mod 回归确认。
2. 类级 AT 条目只放宽类自身（与旧 `parseAt` 一致）；Forge 若对整类条目有“同时放宽成员”的语义，需要后续核对。
3. `FamilyProfile.defaultTransformers()` 只在被装配时才会被消费；当前 opt-in 的 AT 接线在 `GameClassLoader`
   直接用 `FamilyRuntime.accessTransformer()`（含追加 AT 文件），与配置档表分开构建（同一内置资源）。
4. 事件分发未实现 Forge 的 phase stamp（`MONITOR` 阶段修改取消状态的异常）与泛型事件过滤；`Event` 为族内模型，
   与 `forge-shim` 的 `net.minecraftforge.eventbus.api.Event` 尚未统一，旧路径未切换。
5. conformance `run` 的 pass 判定仍只看 `Done (`，需要后续为每个探针补退出码/断言协议。

## 5. 遗留清单（截至第五轮）

| 项 | 状态 | 说明 |
|---|---|---|
| P4 阶段 A 合成成员注入 | 部分 | 5 条 PatchRule 已数据化并覆盖链接审计 8 项；旧 `compat.*` 未退役、`Entity#getCapability` 类接口注入未做 |
| P4 阶段 B AT → ACCESS | **已落地（opt-in）** | 表/transformer/接线/自测完成；尚未默认替换 `AccessWidener.parseAt` |
| P4 阶段 C 双总线分发 | **已落地（库内）** | 语义/反射/自测完成；未替换 `forge-shim` 的 `EventBus` 与 `@Mod.EventBusSubscriber` 扫描路径 |
| P4 阶段 D 注册表委托 | 未做 | `DeferredRegister`/`RegistryObject`/`RegisterEvent` 尚未委托 `RegistryService` |
| P4 阶段 E/F/G 能力/网络/外围 | 未做 | capability/AttachmentService、ChannelService、资源包/配置未动 |
| P4 阶段 H 配置档 | **已落地（描述符 + opt-in 装配）** | 未驱动真实生命周期 |
| P3 真实注入差分 | 未完成 | `probe-mixin` 失败暴露真实注入点合并问题；G4 仍是 passthrough 对比 |
| P5 清理 + 贡献指南 | 未做 | 旧 shim/兼容开关未删 |
| Tier B 真实 mod 矩阵 | 未完成 | 下载超时/多数无 1.21.1 Forge 渠道；本地 14 个仅清单 |
| conformance 运行期 | **已解锁** | `run: pass`（服务端启动）；逐探针断言与 `--boot` 矩阵待做 |
| PR #4 正文更新 / 维护者回复 | 待用户确认 | GitHub connector 交互确认表单未提交（沿用第四轮状态） |
| fork push | **已推送** | 提交 `d0a3048` 已推送至 `origin/forge-compat-1.21.1`（PR #4 自动更新 head） |
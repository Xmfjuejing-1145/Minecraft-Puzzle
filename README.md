# Minecraft Puzzle

**一个从零实现的 Minecraft 1.21.1 模组加载器**，在内核里原生承载 Fabric / NeoForge / Forge / PulMod 四种模组格式，不修改模组文件。

仓库：<https://github.com/SodiumMC/Minecraft-Puzzle> · 许可：AGPL-3.0-or-later + 商业双许可（Copyright (C) 2026 OMS Work!）· 状态：**未完成（WIP）/ 实验性**

> ⚠️ **未完成（Work in Progress）/ 实验性项目 —— 请勿用于日常游玩。**
> 当前版本为 0.1.0 开发快照，功能不完整，真实整合包仍有已知失败项；详见 [发布说明](docs/RELEASE.md) 与 [兼容性报告](docs/COMPATIBILITY.md)。

## 当前状态

```
Modrinth 抽样矩阵（361 模组混装）：服务端 361 loaded / 0 failed / booted；客户端 361 loaded / 0 failed / booted
44 mod 真实混合包（NeoForge + Fabric）：服务端 P0=0 / P1=0；客户端离屏启动可进入标题界面
197 模组单机：可进入世界并运行 Create 内容（部分模组客户端事件与渲染兼容仍在完善）
RIR 参考镜像：11/11 PASS；`./pdt audit`：problems 0
```

- 模组文件全程只读（SHA-256 校验），不打包、不分发任何模组或游戏文件。
- JDK 21+；安装、构建、验证与已知限制见 [docs/RELEASE.md](docs/RELEASE.md)。

## 近期已完成

- **PDT Go 重写**：`tools/pdt-go/` 单二进制替代 Python 脚本；`doctor` 做环境预检；`issues` 支持 Minecraft 日志/crash report/Java 异常/javac 与 Go 编译错误/Python traceback/shell 报错/通用日志的 P0/P1/P2 分类、按 side/mod/资源聚合、`--log -` 与 `--json/--md/--fail-on`；`audit` 覆盖 compat/Go/Shell/Python/失效工具引用；`missing` / `matrix` 支持直接复用 `run-mixed` 并输出详细扫描告警；`status --json` 汇总问题、audit、缺失 API、发布包与最新日志；`check.sh` 已接入 `pdt audit` 与最新日志 P0 门禁。
- **混合包服务端兼容**：DataFixer 缺失 choice 日志静默、缺失标签警告降级、`ExtendPoiTypesEvent` 合并 POI 状态、Fabric `ServerEntityWorldChangeEvents` 派发、`SimplePreparableReloadListener` 挂载 `ContextAwareReloadListener`。
- **Access Widener**：修复无条件“未应用”误报与重复注册，补全 `extendable` / `mutable` 隐含 accessible 语义。
- **客户端离屏与初始化链**：新增 `-Dpuzzle.offscreen=true` 隐藏窗口模式；`ClientInit` 改在 `Minecraft.<init>` 初始资源重载前执行，修复客户端入口点/渲染器事件/SpriteSources 不触发；客户端主类兼容 Fabric/NeoForge 版本 JSON。
- **客户端资源与模型兼容**：新增 `ModelRotationCompat` 处理新版模型旋转格式与任意单轴角度；补齐 `ModelProperty` / `ModelData` / `SimpleModelState` / `ConcatenatedListView`；修复 FramedBlocks 自定义图集源、tracks 车轮模型、CreateBigCannons 重载监听器强转与 Create `TableClothModel` 兼容问题。

> 客户端目前仍有已知残留项：Veil 自定义注册表与 `veil:camera` 着色器 buffer 缺失、部分客户端事件/API（如 `ItemBlockRenderTypes.setRenderLayer`、`KeyMapping` 扩展构造器、HBM 渲染状态字段）尚未完全对齐。

## 快速开始

```bash
./build.sh
./puzzle --game-dir run-test --mods run-test/mods --accept-eula -- --nogui
```

### 跨平台（macOS / Linux / Windows）

`build.sh`、`puzzle`、`check.sh`、`pdt` 共用 `tools/shell/portable.sh`，三个平台的差异由它统一处理：
classpath 分隔符、POSIX ↔ 原生路径、`javac` 的 32KB 命令行上限（大 classpath 走 `@argfile`）、
JDK 自动探测，以及启动器 `libraries/` 里多版本共存时的按版本 json 精确取库。

Windows 上用 Git Bash（MSYS2 / Cygwin 亦可），不需要改脚本：

```bash
# PowerShell 里调用 Git 自带的 bash（路径按自己的仓库位置替换）
& 'C:\Program Files\Git\bin\bash.exe' -lc 'cd /d/dev/Project/SodiumMC/Puzzle && JAVA_HOME=/d/dev/Runtime/Lang/Java/Temurin/21 ./build.sh'
```

| 环境变量 | 作用 |
|---|---|
| `JAVA_HOME` / `PUZZLE_JAVA_HOME` | 指定 JDK 21+（构建优先用恰好 21，与作者环境一致） |
| `PUZZLE_JDK_ROOTS` | 额外的 JDK 扫描根目录，`:` 分隔（如 `/d/dev/Runtime/Lang/Java`） |
| `PUZZLE_META` | 启动器 meta 目录（默认按平台猜 Modrinth App 的 `meta`） |
| `PUZZLE_VERSION_JSON` | 明确指定版本 json；meta 下有多个版本时用它锁定 |
| `PUZZLE_GAME_DIR` | 读取 `<game-dir>/.puzzle/libraries` 里 Puzzle 自己下载的库，默认 `run-test` |
| `PUZZLE_PYTHON` | 指定 Python 3 解释器（`check.sh` 等辅助脚本用；PDT 已改为 Go，不再依赖 Python） |

```bash
./puzzle --target client --game-dir run-client -- --username Dev   # 客户端
JAVA_TOOL_OPTIONS="-Dpuzzle.offscreen=true" ./puzzle --target client ... # 离屏隐藏窗口验证
./puzzle --jvm-args "-Xmx4G" ...                                   # 透传 JVM 参数
PUZZLE_META=/path/to/meta ./puzzle ...                            # 指定启动器元数据
```

首次构建需要去混淆后的 1.21.1 游戏 jar，详见 [docs/RELEASE.md](docs/RELEASE.md)。仓库不包含游戏本体、模组或测试数据。

## PulMod 原生模组格式

Minecraft Puzzle 的原生模组格式叫 **PulMod**，归档后缀为 **`.PulMod`**（兼容旧 `.jar`）；内部元数据文件为 `META-INF/puzzle.mod.json`。

```json
{
  "id": "demo",
  "version": "1.0.0",
  "name": "Puzzle Demo",
  "entrypoints": { "main": ["dev.puzzle.demo.DemoMod"] },
  "depends": { "puzzle": ">=0.1.0" }
}
```

Fabric / NeoForge 模组直接放入 `mods/` 即可；Forge 模组已支持最小闭环加载（`mods.toml` + `@Mod` + 事件总线 + `DeferredRegister` / `RegisterEvent` + FML 生命周期与服务器事件），完整 Forge API 仍在补齐中。

## 架构

两阶段启动：`Launch`（安装解析、去混淆、启动子进程）→ `Bootstrap`（类加载、模组加载、生命周期）。
模组经 `ModAdapter`（Native / Fabric / NeoForge / Forge）统一翻译为 `ModDescriptor`，由内核调度。
详见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

## 文档

- [交接文档](docs/HANDOVER.md)：开发状态、环境、调试方式、未决问题
- [架构说明](docs/ARCHITECTURE.md)
- [验收与实测](docs/ACCEPTANCE.md)
- [兼容性报告](docs/COMPATIBILITY.md)
- [发布说明](docs/RELEASE.md)
- [开发工具 PDT](docs/PDT.md) / [自动化验证 Reference Image](docs/REFERENCE.md)
- [进度记录](docs/PROGRESS.md) / [模组矩阵](docs/MATRIX.md)

## 许可

**Copyright (C) 2026 OMS Work!**

Minecraft Puzzle 采用 **AGPL-3.0-or-later + 商业双许可**：

- 开源许可：[GNU Affero General Public License v3.0](LICENSE)。分发或通过网络提供服务时，须按 AGPL-3.0 公开对应源码并保留版权/许可声明。
- 商业许可：闭源/专有/商业场景需另行取得授权，条款见 [COMMERCIAL.md](COMMERCIAL.md)。
- `libs/` 下第三方库遵循各自许可，见 [NOTICE.md](NOTICE.md)。
- 项目与 Mojang / Microsoft 无任何关联，需要自备正版 Minecraft 1.21.1。

支持开发（自愿赞助，不改变许可）：<https://ifdian.net/a/PuzzleMC>

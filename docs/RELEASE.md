# Minecraft Puzzle 0.1.0 — 发布说明与运行指南

> ⚠️ **未完成（WIP）/ 实验性**：Minecraft Puzzle 仍处于早期开发阶段，功能不完整、存在大量已知问题，**请勿用于日常游玩**。本文档描述开发中状态，可能随时变化。

Minecraft Puzzle 是一个从零实现的 Minecraft 1.21.1 模组加载器：内核原生承载 Fabric / NeoForge
模组与自有 PulMod 格式（`.PulMod`，兼容旧 `.jar`），不依赖官方加载器，也不修改模组文件。

## 运行要求

- Minecraft 1.21.1（服务端或客户端）。
- JDK 21 起步（`build.sh` 与启动器默认使用 21）。
- 首次运行会生成去混淆的游戏 jar（约 4–8 秒，之后走缓存）。
- 某个模组需要更高 Java 版本时，日志会打印 `JDK VERSION MISMATCH`；
  安装新 JDK 后用 `PUZZLE_JAVA_HOME=/path/to/jdk ./puzzle`（或
  `JAVA_HOME=... python3 tools/mod_matrix.py pack ...`）指定运行时。

## 构建

```bash
./build.sh          # 构建 build/puzzle.jar 与 run-test/mods 下的示例模组
./check.sh          # 构建 + 跑 RIR 基线
```

## 快速启动

```bash
./puzzle --target server --game-dir run-test --accept-eula
./puzzle --target client --game-dir run-test
```

模组放入游戏的 `mods/` 目录（Fabric `.jar`、NeoForge `.jar`、PulMod `.PulMod` 均可）。

## 生态矩阵验证

```bash
python3 tools/mod_matrix.py pack --loader mixed            # 服务端
python3 tools/mod_matrix.py pack --loader mixed --client   # 客户端
```

矩阵结果写入 `matrix/pack-server.json` / `matrix/pack-client.json`；
隔离清单在 `matrix/quarantine*.txt`。

当前矩阵结果（2026-12-15 开发快照；`matrix/` 测试数据不随仓库分发，需用 `tools/mod_matrix.py` 自行生成）：

| | loaded | failed | booted |
|---|---|---|---|
| 服务端 | 361 | 0 | ✅ |
| 客户端 | 361 | 0 | ✅ |

> ⚠️ 这些数字只说明"抽样矩阵能启动"，**不代表 Minecraft Puzzle 已经做好**。真实整合包（197 模组）真机冒烟仍存在
> 4 个模组初始化失败、21 项事件监听失败、2 项订阅失败（详见 README「已知问题 / 未完成」）。

## 参考镜像回归（RIR）

```bash
python3 tools/reference_check.py --only matrix-server,matrix-client,mod-integrity,world
```

RIR 目前 11/11 场景通过（含服务端/客户端矩阵、单机进世界、`mod-integrity`、`mod-duplicates` 等；`matrix/` 数据需自行生成）。
`mod-integrity` 会对 `matrix/mods/**/*.jar` 做 SHA-256 校验，确认模组文件未被修改。

## 已知限制（开发中，未完成）

- **Forge** 已进入最小闭环（M4.1）：`mods.toml`（javafml）解析、`@Mod` 构造、每模组事件总线、`DeferredRegister` / `RegisterEvent`、FML 生命周期与服务器事件；面向真实整合包的 Forge API（网络、Capability、Config、数据组件等）仍未实现。
- 真实整合包（197 模组）真机冒烟：4 个模组初始化失败（balm、moonlight、mousetweaks、modernfix）、
  21 项事件监听失败（xaero/OPAC 服务端数据、TerraBlender 生物群系、部分渲染/物品渲染事件等）、
  2 项事件订阅失败；部分模组内容因此不可用。
- Mixin 引擎为自研有限实现：不少 mod 的 mixin 未命中或只部分生效，大量行为靠运行时 compat 兜底。
- 多人游戏连接仍不完整；单机进世界已验证。
- 只验证了 Minecraft 1.21.1 + JDK 21+；其它版本/环境未支持。
- 未做：版本区间与依赖冲突解决、配置系统、崩溃归因、长时间稳定性测试。
- 矩阵测试数据（`matrix/`）不随仓库分发；历史隔离项与排查记录见 `docs/MATRIX.md`。

## 产物

- `build/puzzle.jar`：加载器本体；
- `puzzle`：启动脚本（默认 JDK 21，可覆盖）；
- `libs/`：运行时依赖；
- `docs/`：架构、兼容性、矩阵、RIR 文档；
- `demo-mod/`：示例模组（demo / mixin / Fabric / NeoForge）。
- `LICENSE` / `COMMERCIAL.md` / `NOTICE.md`：AGPL-3.0-or-later + 商业双许可与第三方声明（Copyright (C) 2026 OMS Work!）。


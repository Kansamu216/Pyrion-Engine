# 接手与贡献

先记录 `git rev-parse --short HEAD`，用 `git status --short` 确认已有改动。准备 JDK 21 ，使用仓库自带的 Gradle Wrapper，从仓库根目录运行命令。只改核心逻辑可从第一条开始，无需游戏或宿主工程。

## 选择构建范围

| 命令 | 范围与产物 |
| --- | --- |
| `.\gradlew.bat -PcoreOnly bundle` | 检查 boss、effects、instances。核心包合并 boss 和 effects，输出到 `build/distribution/core/`。 |
| `.\gradlew.bat bundle` | 增加 minecraft 适配层（Minecraft 1.21.1、NeoForge 21.1.268），输出到 `build/distribution/runtime/`。 |
| `.\gradlew.bat -PcoreOnly :instances:build` | 单独构建实验性实例库，产物在 `instances/build/libs/`。 |

两种 `bundle` 都依赖 `check`，另附源码包和独立 OpenGL 包，均不打入 instances 或 bridge。渲染与探针使用 LWJGL 3.3.3，由 Gradle 从 Maven Central 解析。

**Kinetics 客户端**仅在传入 `createApi` 且省略 `coreOnly` 时启用。按[依赖目录说明](bridge/README.md)准备 Create 6.0.11-346（内含 Flywheel 1.0.7）、Iris 1.8.12 和 Sodium 0.6.13。将下列占位符替换为绝对目录。

```sh
.\gradlew.bat "-PcreateApi=<Create 依赖目录>" "-PshaderApi=<光影依赖目录>" build bundle :bridge:build :bridge:benchClasses
```

客户端 JAR 位于 `bridge/build/libs/`，内嵌从 Create 提取的 Flywheel。玩家可不装 Create。`benchClasses` 只编译开发基准，不会启动客户端。

## 独立任务与验收

建议每个 PR 聚焦一个可复现的问题。通用逻辑留在核心，游戏类型和第三方钩子放在对应适配层。可从以下任务选一个切入。

| 模块 | 示例任务 | 如何验证 |
| --- | --- | --- |
| boss | 检查 `AttackWindow` 起止边界 | 运行 `.\gradlew.bat -PcoreOnly :boss:build`，补充边界前、当帧、后一帧的输入与预期。当前没有专用测试。 |
| effects | 修正动作插值并给 `MotionCheck` 增加断言 | `.\gradlew.bat -PcoreOnly :effects:verifyMotion`。需要视频时另跑 `:effects:showcase`，需 OpenGL 和 FFmpeg。 |
| minecraft | 为刚性顶点变换补回归用例 | 扩展 `RigidQuadsCheck`，运行 `.\gradlew.bat :minecraft:verifyRigidQuads`。 |
| instances | 检查转子批量绘制 | 在 OpenGL 环境运行 `.\gradlew.bat -PcoreOnly :instances:probeGpu`。回放 PYR1 时用 `:instances:probeSkin` 并传 `-PskinDir` 指定样本目录。 |
| bridge | 排查光影热切换后缺件 | 沿用上方两个目录参数运行 `:bridge:runClient`，记录切换前后画面及后端。另装 Iris Flywheel Compat 时确认 Kinetics 让出后端。 |

`check` 自动运行 `verifyMotion`，启用 minecraft 时还运行 `verifyRigidQuads`。GPU 探针、视频和客户端需另跑。检查 Create 转子适配时，沿用 Kinetics 构建参数运行 `:instances:probeCreate`。

## 公开范围与 PR 交接

- 提交可公开的源码、测试、GLSL 和模板，沿用各模块的 `glsl/`、`templates/` 布局。保留[项目许可](LICENSE)及[上游许可](bridge/src/main/templates/META-INF/licenses/iris-flywheel-compat.txt)和出处。
- 工坊场景、宿主模型、存档、光影包和第三方 JAR 自行准备。不要提交这些文件、构建产物、密钥或本机路径。尽量用最小合成输入复现。
- PR 写明基线提交、模块、复现步骤、预期与实际结果、接口影响和回退办法。列出执行命令、结果及未测项。性能改动固定场景、视角和宿主版本，附显卡、分辨率、光影版本、平均 FPS 与 P99 帧耗时。

## 维护与发布交接

1. 维护者按影响范围复跑构建和回归用例。升级 Create 时核对内嵌 Flywheel 的坐标、版本范围和许可，检查成品 JAR 中的元数据及资源。
2. Engine 版本取自 [gradle.properties](gradle.properties)。Kinetics 独立版本需同步 [bridge/build.gradle](bridge/build.gradle) 与 [模组元数据](bridge/src/main/templates/META-INF/neoforge.mods.toml)。同版本避免覆盖不同内容的产物。
3. 向发布负责人交接已验证的提交、产物清单、兼容范围和已知限制。由负责人更新[变更记录](CHANGELOG.md)与下载入口，按组件使用 `v<版本>` 或 `kinetics-v<版本>` 标签，注明源码预发布或提供的可安装 JAR。

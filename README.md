# Pyrion Engine

**源码预发布 0.2.0-alpha.3** · Kinetics 0.3.0-alpha.5 · Java 21 · Minecraft 1.21.1 · NeoForge 21.1.268 · [版本说明](CHANGELOG.md)

| 模块 | 职责 | 边界 |
| --- | --- | --- |
| [boss](boss/src/main/java/dev/kansamu/boss/) | 动作混合、支撑脚、时间轴、判定几何、选招和攻击记忆 | 仅 Java，具体首领策略和玩家输入留在宿主 |
| [effects](effects/) | 像素材质、图元、曲线、预算、画质、分批提交与离屏 OpenGL | 核心无游戏依赖，离屏单独打包 |
| [minecraft](minecraft/src/main/java/dev/kansamu/fx/minecraft/) | 顶点捕获、材质提交、着色器注册和资源重载 | 不依赖本体、Create 或 Flywheel |
| [instances](instances/) | GPU 旋转实例、Create 数据适配 | 保留在离屏测试和独立工厂基准 |
| [bridge](bridge/README.md) | Pyrion Kinetics 0.3.0-alpha.5，Iris 实例化后端与千台工厂实测 | 可选客户端模组，内置 Flywheel 1.0.7，Create 可选，已有 irisflw 时自动让出 |

## 开发构建

使用 JDK 21 和 Gradle 9.2.1。首次构建需下载依赖。核心库与完整运行库分开输出，二者按需选择。

```sh
gradle -PcoreOnly build bundle
gradle build bundle
```

核心库输出到 `build/distribution/core/`。带 NeoForge 适配的库输出到 `build/distribution/runtime/`。OpenGL 离屏后端单独打包。宿主需要自行接入这些库，直接放进 mods 目录不会启用首领或特效。

[Kinetics 构建说明与测试](bridge/README.md)列出了额外依赖和光影数据。只开发引擎时可以跳过该模块。

## 发布范围

本次提供 Java、GLSL、程序配置模板、构建脚本、许可及文档。着色器程序在构建时映射到运行时路径。游戏模型、贴图、语言包、场景、光影包和二进制产物均不包含在内。

[漂泊之森本体](https://github.com/Kansamu216/Wandering-Woods-Pyrion)维护具体模型、玩法与工坊适配。[Pyrion Combat](https://github.com/Kansamu216/Pyrion-Combat)维护玩家战斗操作。

本项目采用 [MIT 许可](LICENSE)。Kinetics 中的适配代码保留 [Iris Flywheel Compat 的 MIT 许可](bridge/src/main/templates/META-INF/licenses/iris-flywheel-compat.txt)。

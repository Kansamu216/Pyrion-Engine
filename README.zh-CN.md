# Pyrion Engine

[下载 Kinetics Beta 1](https://github.com/Kansamu216/Pyrion-Engine/releases/tag/kinetics-v0.3.0-beta.1) · [更新日志](CHANGELOG.md) · [English](README.md)

Pyrion Engine 负责[漂泊之森：燃素](https://github.com/Kansamu216/Wandering-Woods-Pyrion)的首领动作、攻击时序和像素特效。主模组已包含运行库。

**Pyrion Kinetics** 是可选的客户端渲染附属。开启 Iris 光影后，使用 Flywheel 的机械仍可通过实例化渲染。

## 安装

Minecraft Java 1.21.1 · Java 21 · NeoForge 21.1.268 起，限 21.1.x。

仅将 **pyrion-kinetics-0.3.0-beta.1.jar** 放进客户端的 `mods`。无需安装漂泊之森或战斗附属。

| 使用场景 | 安装方式 |
| --- | --- |
| 没装机械动力 | Kinetics 已内置 Flywheel 1.0.7。 |
| 已装机械动力 | 使用 Create 6.0.11。两者都自带 Flywheel，无需单独安装。 |
| 开启光影 | 加装 Iris 和 Sodium。Beta 1 测试使用 Iris 1.8.12 和 Sodium 0.6.13。 |
| 已装 Iris Flywheel Compat | 由原插件管理渲染后端，Kinetics 会自动让出。 |

## 开发

`boss` 和 `effects` 负责动作、命中范围与像素特效。`minecraft` 和 `instances` 负责渲染接入与 GPU 变换。Kinetics 位于 `bridge`。

运行 `./gradlew clean build` 构建引擎。构建并检查 Kinetics 时，运行 `./gradlew :bridge:build :bridge:check -PcreateApi=<机械动力目录> -PshaderApi=<光影模组目录>`，分别指定存放 Create 6.0.11-346 和上述 Iris、Sodium 的目录。成品位于 `bridge/build/libs`。

[贡献指南](CONTRIBUTING.md) · [Kinetics 测试](bridge/README.md) · [代码许可](LICENSE) · [Iris Flywheel Compat 许可](bridge/src/main/templates/META-INF/licenses/iris-flywheel-compat.txt)

# Pyrion Engine · Kinetics

[English](README.md) | 简体中文

Kinetics 是面向玩家的客户端渲染组件，让使用飞轮（Flywheel）的机械在开启 Iris 光影时也能使用实例化渲染。

**[下载 pyrion-kinetics-0.3.0-alpha.5.jar](https://github.com/Kansamu216/Pyrion-Engine/releases/download/kinetics-v0.3.0-alpha.5/pyrion-kinetics-0.3.0-alpha.5.jar)** · [版本说明](https://github.com/Kansamu216/Pyrion-Engine/releases/tag/kinetics-v0.3.0-alpha.5)

Minecraft Java 1.21.1 · NeoForge 21.1.268 起（21.1.x）· Java 21

## 安装

**只放进客户端的 `mods`。** 无需 [WWP 本体](https://github.com/Kansamu216/Wandering-Woods-Pyrion)、[Combat](https://github.com/Kansamu216/Pyrion-Combat) 或机械动力。升级时移除旧版 Kinetics。

## 飞轮和机械动力怎么装？

| 使用场景 | 安装方式 |
| --- | --- |
| 没有机械动力 | Kinetics 自带 Flywheel 1.0.7，直接安装即可。 |
| 已装机械动力 | 搭配 Create 6.0.11。实测的 6.0.11-346 同样内置飞轮，NeoForge 只加载一份，无需另装。 |
| 开启光影 | 配合 Iris 和 Sodium 使用。若已安装 Iris Flywheel Compat，Kinetics 会让出渲染后端。 |

[构建与测试](bridge/README.md) · [MIT 许可](LICENSE) · [Iris Flywheel Compat 许可](bridge/src/main/templates/META-INF/licenses/iris-flywheel-compat.txt)

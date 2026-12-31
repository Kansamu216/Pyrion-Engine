# Pyrion Engine

[Download Kinetics Beta 1](https://github.com/Kansamu216/Pyrion-Engine/releases/tag/kinetics-v0.3.0-beta.1) · [Changelog](CHANGELOG.md) · [简体中文](README.zh-CN.md)

Pyrion Engine handles boss animation, attack timing and pixel effects in [Wandering Woods: Pyrion](https://github.com/Kansamu216/Wandering-Woods-Pyrion). The main mod includes the engine runtime.

**Pyrion Kinetics** is the optional client mod in this repository. It keeps Flywheel instancing active on machines when you turn on Iris shaders.

## Install

Minecraft Java 1.21.1 · Java 21 · NeoForge 21.1.268 or later in the 21.1.x series.

Put **pyrion-kinetics-0.3.0-beta.1.jar** in the **client** `mods` folder only. Kinetics runs independently of Wandering Woods and Pyrion Combat.

| Setup | What to install |
| --- | --- |
| Without Create | Kinetics includes Flywheel 1.0.7. |
| With Create | Use Create 6.0.11. Both mods bundle Flywheel, so skip the separate download. |
| With shaders | Add Iris and Sodium. Beta 1 was tested with Iris 1.8.12 and Sodium 0.6.13. |
| With Iris Flywheel Compat | That mod keeps control of the rendering backend. Kinetics steps aside. |

## Development

The `boss` and `effects` modules define motion, hit geometry and pixel effects. The `minecraft` and `instances` modules handle rendering and GPU transforms. Kinetics lives in `bridge`.

Run `./gradlew clean build` for the engine. To build and check Kinetics, run `./gradlew :bridge:build :bridge:check -PcreateApi=<create-dir> -PshaderApi=<shader-dir>` with local directories containing Create 6.0.11-346 and the Iris and Sodium versions above. Find the JAR in `bridge/build/libs`.

[Contributing](CONTRIBUTING.md) · [Kinetics tests](bridge/README.md) · [Code · MIT](LICENSE) · [Iris Flywheel Compat notices](bridge/src/main/templates/META-INF/licenses/iris-flywheel-compat.txt)

# Pyrion Engine

Pyrion Engine is a Java 21 runtime for boss motion, pixel-styled effects,
instance rendering, and Minecraft 1.21.1 / NeoForge 21.1.x integration.

This repository also provides **Pyrion Kinetics**, an optional client mod that
keeps Flywheel-powered machines instanced when Iris shaders are enabled.

## Download

- [Kinetics release](https://github.com/Kansamu216/Pyrion-Engine/releases/tag/kinetics-v0.3.0-beta.1)
- [Kinetics JAR](https://github.com/Kansamu216/Pyrion-Engine/releases/download/kinetics-v0.3.0-beta.1/pyrion-kinetics-0.3.0-beta.1.jar)

## Installation

Kinetics is client-side only. Put the JAR in the client `mods` folder.

| Setup | Required installation |
| --- | --- |
| No Create | Install Kinetics. It supplies the compatible Flywheel path. |
| With Create | Use Create 6.0.11 for NeoForge 1.21.1. Do not add a second Flywheel copy. |
| With Iris | Install Iris and Sodium. Kinetics provides the compatible backend. |
| With Iris Flywheel Compat | Kinetics yields when the existing compat layer owns the backend. |

Kinetics does not require Wandering Woods: Pyrion or Pyrion Combat.

## Engine modules

| Module | Purpose |
| --- | --- |
| `boss` | Motion blending, timelines, attack selection, hit geometry, and attack memory |
| `effects` | Pixel materials, curves, effect budgets, batching, and OpenGL probes |
| `minecraft` | Minecraft rendering hooks, resources, and shader integration |
| `instances` | GPU transforms and Create data adapters |
| `bridge` | Kinetics, Iris compatibility, and factory benchmarks |

The engine libraries are used by the main mod build. Players only install the
Kinetics client JAR when they need the separate Flywheel and Iris compatibility
path.

## Build

```powershell
.\gradlew.bat clean build
```

For Kinetics, add `-PcreateApi=<directory>` and `-PshaderApi=<directory>` to the Gradle command and run `:bridge:check`. The first directory supplies Create 6.0.11-346. The second supplies Iris 1.8.12 and Sodium 0.6.13 for 1.21.1. The client JAR is in `bridge/build/libs`.

## License

- Source code: [MIT](LICENSE)
- Iris Flywheel Compat notices:
  [bridge/src/main/templates/META-INF/licenses/iris-flywheel-compat.txt](bridge/src/main/templates/META-INF/licenses/iris-flywheel-compat.txt)

中文说明请参阅 [README.zh-CN.md](README.zh-CN.md)。

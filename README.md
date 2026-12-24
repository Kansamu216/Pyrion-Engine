# Pyrion Engine · Kinetics

English | [简体中文](README.zh-CN.md)

Pyrion Engine is a Java 21 engine for boss animation, effects and rendering, built for Minecraft 1.21.1 and NeoForge. This repository also hosts **Pyrion Kinetics**, a client-side add-on that keeps Flywheel-powered machines instanced while Iris shaders are enabled.

## Pyrion Kinetics

**Download [pyrion-kinetics-0.3.0-alpha.5.jar](https://github.com/Kansamu216/Pyrion-Engine/releases/download/kinetics-v0.3.0-alpha.5/pyrion-kinetics-0.3.0-alpha.5.jar)** · [Release notes](https://github.com/Kansamu216/Pyrion-Engine/releases/tag/kinetics-v0.3.0-alpha.5)

Minecraft Java 1.21.1 · NeoForge 21.1.268+ (21.1.x) · Java 21 · Client-side only

Kinetics provides an Iris-compatible instancing backend for Flywheel, so machines and moving contraptions can stay GPU-instanced with shaders enabled.

### Installation

Install Kinetics in the client's `mods` folder only. It does not require [Wandering Woods: Pyrion](https://github.com/Kansamu216/Wandering-Woods-Pyrion), [Pyrion Combat](https://github.com/Kansamu216/Pyrion-Combat) or Create. Remove the previous Kinetics version when upgrading.

| Setup | How to install |
| --- | --- |
| No Create | Kinetics includes Flywheel 1.0.7. Install Kinetics by itself. |
| With Create | Use Create 6.0.11. The tested 6.0.11-346 build also includes Flywheel; NeoForge loads a single copy. |
| With shaders | Install Iris and Sodium. If Iris Flywheel Compat is already installed, Kinetics automatically yields the rendering backend. |

## Pyrion Engine

The engine libraries are embedded in Wandering Woods: Pyrion. Do not install them as mods.

| Module | Role |
| --- | --- |
| [boss](boss/) | Motion blending, foot planting, timelines, hit geometry, attack selection and attack memory. |
| [effects](effects/) | Pixel materials, primitives, curves, budgets, quality levels, batching and offscreen OpenGL. |
| [minecraft](minecraft/) | Vertex capture, material submission, shader registration and resource reload. |
| [instances](instances/) | GPU-transform instances and Create data adapters. |
| [bridge](bridge/) | Pyrion Kinetics, the Iris instancing backend and factory benchmarks. |

Build and test instructions are in [CONTRIBUTING.md](CONTRIBUTING.md) (Chinese). Kinetics internals and benchmarks are described in [bridge/README.md](bridge/README.md) (Chinese).

[Changelog](CHANGELOG.md) · [Contributing (Chinese)](CONTRIBUTING.md) · [MIT License](LICENSE) · [Iris Flywheel Compat license](bridge/src/main/templates/META-INF/licenses/iris-flywheel-compat.txt)

# Pyrion Engine and Kinetics changelog

## [Pyrion Kinetics 0.3.0 Beta 1](https://github.com/Kansamu216/Pyrion-Engine/releases/tag/kinetics-v0.3.0-beta.1)

- Added shared frame tracking for the main view and Iris shadows.
- Tracked lighting and machine instance updates within each frame.
- Added diagnostics for missing shader sources and failed shader links.

We checked client startup with Create 6.0.11, Iris 1.8.12 and Sodium 0.6.13. The frame tracking tests and JAR checks passed.

## Engine 0.2.0 Alpha 3 and Kinetics 0.3.0 Alpha 4

The first standalone source release included the Java 21 engine and the optional Kinetics client module.

- Added boss motion blending, foot placement, attack timing, hit detection, pixel effects and offscreen rendering.
- Used Flywheel 1.0.7 from Create 6.0.11-346 and deferred to Iris Flywheel Compat when installed.
- Reduced repeated bindings, limited lighting uploads to changed ranges and cleared parser caches on reload.
- Verified builds for the engine, NeoForge runtime, Kinetics and benchmark tools. The compatibility code retains its upstream MIT license and credits.

### Alpha benchmarks

A moving camera followed a route through a 1,000-machine workshop at 1080p on an RTX 4070 SUPER. These results apply to the Alpha builds only.

| Shader pack | Iris Flywheel Compat 2.4.0 | Kinetics Alpha 4 |
| --- | ---: | ---: |
| BSL | 110.3 FPS | 132.6 FPS |
| MakeUp | 115.8 FPS | 155.6 FPS |
| Complementary | 115.1 FPS | 154.2 FPS |

Photon initially showed similar average FPS and worse P99 frame times. A second run changed both the host and launch order, so the improvement was inconclusive. Only Complementary ran for 630 seconds. Memory use over longer sessions, chunk unloading and shader switching still needed testing.

[Benchmark setup and results](https://github.com/Kansamu216/Pyrion-Engine/blob/v0.2.0-alpha.3/bridge/README.md) · [Original Alpha notes in Chinese](https://github.com/Kansamu216/Pyrion-Engine/blob/c101d18/CHANGELOG.md)

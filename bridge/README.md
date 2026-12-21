# Pyrion Kinetics 0.3.0-alpha.4

Minecraft 1.21.1，NeoForge 21.1.268。客户端在启用 Iris 光影时通过 Flywheel 提交实例。保留 Create 自带的 Flywheel。检测到 Iris Flywheel Compat 时让出后端，独立测试时只安装一种适配。

## 从源码构建

将以下依赖放入本地目录，使用绝对路径指定两个目录。基准使用的版本如下。

```text
create-api/
  create-1.21.1-6.0.11-346.jar
  maven/dev/engine-room/flywheel/flywheel-neoforge-1.21.1/1.0.7/flywheel-neoforge-1.21.1-1.0.7.jar
shader-api/
  iris-neoforge-1.8.12+mc1.21.1.jar
  sodium-neoforge-0.6.13+mc1.21.1.jar
```

在引擎根目录运行下列命令。Gradle 会从 Create 和 Iris 中提取编译所需的嵌套依赖。

```sh
gradle -PcreateApi=/path/to/create-api -PshaderApi=/path/to/shader-api build bundle :bridge:build :bridge:benchClasses
```

客户端模组输出到 `bridge/build/libs/`。基准代码位于 `src/bench/`，仅在开发时使用。工坊场景、美术资源与第三方依赖需要自行准备。

## 千台工坊移动视角

2026-12-21，RTX 4070 SUPER，1920×1080，13 区块，FOV 68。两端使用相同宿主版本、固定日照和 42 秒旁观视角路线。504 台工坊锻造设备与 504 台 Create 压机组成主线，另含传送带、蒸汽机和移动结构。其余动画机械在展示线近景抽查。每行是一组对比，P99 为帧耗时第 99 百分位，越小越好。

| 光影 | 原插件平均 FPS | Kinetics 平均 FPS | P99 毫秒，原插件 → Kinetics |
| --- | ---: | ---: | ---: |
| BSL v10.1.10 | 110.3 | 132.6 | 14.57 → 12.27 |
| Photon v1.4 首轮 | 122.7 | 123.0 | 13.54 → 15.28 |
| MakeUp Ultra Fast 9.6b | 115.8 | 155.6 | 13.86 → 10.55 |
| Complementary Reimagined r5.10.1 | 115.1 | 154.2 | 14.23 → 10.78 |
| Photon v1.4 复测 | 121.0 | 149.4 | 13.31 → 11.04 |

最后两组加入了本体侧具体机械优化，Photon 复测同时交换了启动顺序。首轮慢帧增加的原因仍待复查。对照插件 2.4.0 报告缺少 accesstransformer.cfg，已确认其后端激活。运动相位未锁定，近景抽查未发现明显缺件，阴影精度仍需单独验证。

Complementary 连跑 15 圈共 630 秒，平均 166.05 FPS，P99 为 9.686 毫秒。104,612 帧中 19 帧超过 16.67 毫秒，未见超过 33.33 毫秒的帧。首尾一分钟进程工作集均值约 2,707 → 2,743 MiB，回收后堆约 1,000 → 959 MiB。本轮测试无法排除小时级缓慢泄漏。

## 第三方代码

着色器转换、访问器、材质、网格适配、Create 钩子与部分 GLSL 移植自 [Iris Flywheel Compat](https://github.com/leon-o/iris-flw-compat/tree/7fda97ddadfa62cd79d1e1c00ee06a36957028e2) 的 2.3.0 源码，保留[上游 MIT 许可](src/main/templates/META-INF/licenses/iris-flywheel-compat.txt)。对照实测采用其 2.4.0 发行包。

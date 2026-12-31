# Pyrion Kinetics 0.3.0 Beta 1

- Updated how Iris tracks frames across the main and shadow passes.
- Revised how workshop machines upload instance data to the GPU.
- The client JAR includes Flywheel 1.0.7.

# Pyrion Engine 0.2.0-alpha.3 · Kinetics 0.3.0-alpha.4

首次独立源码预发布。主引擎是 Java 21 开发库，Kinetics 是可选的客户端适配模块。两者在同一提交中分别标注版本。本次提供源码和版本说明，未附可安装的 JAR、游戏素材、第三方模组或光影包。

- 独立维护首领动作混合、脚步支撑、攻击时间轴和判定几何，以及像素化特效、离屏渲染、刚性顶点与实例化实验。
- Kinetics 沿用 Create 6.0.11-346 自带的 Flywheel 1.0.7。检测到 Iris Flywheel Compat 时自动让出后端。
- 减少连续绘制的重复绑定，按变更区间更新光照，重载时清理解析器缓存，并按分配容量统计实例镜像。
- 通过引擎核心、NeoForge 运行库、Kinetics 与基准场景代码的构建验证。第三方适配源码保留上游 MIT 许可和出处。

## 实测范围

RTX 4070 SUPER，1080p，千台工坊移动视角。与 Iris Flywheel Compat 2.4.0 对照，BSL 从 110.3 提升到 132.6 FPS，MakeUp 从 115.8 到 155.6 FPS，Complementary 从 115.1 到 154.2 FPS。Photon 首轮平均帧率持平且 P99 变差，调整宿主并交换启动顺序后复测改善，仍需控制变量复验。

仅 Complementary 连续测试了 630 秒。长时间内存趋势、跨区块卸载和光影热切换仍需验证。工坊模型及宿主侧优化归主模组维护。详见[测试条件与复测结果](https://github.com/Kansamu216/Pyrion-Engine/blob/v0.2.0-alpha.3/bridge/README.md)。

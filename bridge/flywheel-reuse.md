# Flywheel 1.0.7 复用记录

2026-12-21 核对 Minecraft 1.21.1、NeoForge 及 Create 6.0.11-346。引擎核心保持独立，宿主的可选适配负责工坊和首领刚性部件。bridge 继续做后端诊断。

## 源码与许可

以 [Create Maven 的 1.0.7 发布目录](https://maven.createmod.net/dev/engine-room/flywheel/flywheel-neoforge-1.21.1/1.0.7/) 内的 `flywheel-neoforge-1.21.1-1.0.7` 为准。已分别比对官方 SHA-256 和本地文件。

| 文件 | SHA-256 |
| --- | --- |
| -sources.jar | `117f5ebaaa8adb0c46d7c4981878316a0e48fa0e024ca94f688f763382b6d54d` |
| .jar | `f39dc02ef899c17937ad50baf61a50a658c1c3b5d1c1a7216f6b902cc4c051cf` |

两个包的 `META-INF/LICENSE.md` 都是 MIT，署名为 Copyright (c) 2021-2024 Jozufozu。该版本许可允许修改和分发，复制源码或分发实质性部分时需保留相应版权及许可声明。上游开发分支署名可能变化。其他依赖、兼容模组和光影包单独核对。宿主本轮调用已安装库，仅编译时引用，未复制上游实现或打包第二份 Flywheel。调研用源码保存在本地 build/research/flywheel-1.0.7/src.jar。

## 已采用的接口

以下类名相对 `dev.engine_room.flywheel`。宿主入口为 `RenderBackend.FlywheelBinding`。无 Flywheel 时继续普通绘制，后端是否可用每个世界单独检查。

| 上游入口 | 宿主决定 | 失效条件 |
| --- | --- | --- |
| lib.visual.util.SmartRecycler 与 InstanceRecycler | BossVisual 每帧 resetCount，按模型 get，每帧结束 discardExtra，卸载 delete。按需更新亮度和姿态 | 复用时可能带有旧值。不可见或改走合批时仍需结束空帧。键以 equals 比较，使用缓存的稳定模型，避免按帧生成新键 |
| api.instance.Instancer.stealInstance | MachineVisual 在同一槽位的模型变化时转移现有 TRANSFORMED 实例。保持光照、姿态和破坏裂纹使用的句柄 | 同一 Visual、同一后端和类型，已删除的实例不可迁移。切换后端时重建 Visual。槽位减少时仍显式 delete |
| lib.util.RendererReloadCache 与 lib.model.Models.block | 沿用现有自定义网格与方块模型缓存 | 渲染器重载后重新获取模型。避免静态保留过期实例 |

## 2026-12-21 关节树与缓冲更新实验

宿主 tools/renderlab 的 RigVisual 只替换锻造傀儡的双腿。每侧六个刚性实例，髋、膝、踝、销轴和靴子的顺序对照 ForgeRig.leg。InstanceTree.translateAndRotate 会将平移除以 16，宿主根矩阵已经缩放。适配器需要提前乘回 16，保留网格和旋转。rig18 缺脚由此产生，后续两场姿态最大误差小于 0.00004。

1.0.7 的 updateInstances 强制从根向子级传播，updateInstancesStatic 假定外部矩阵恒定。节点的旋转、缩放和位置写入都会标记变化。锻造傀儡的骨盆随步态平移和旋转，祖先变化时必须更新后代，不能在移动中忽略根矩阵。普通实例化已经按矩阵相等性过滤重复提交。

InstancedInstancer.updateBuffer 在需要扩容时重写整个缓冲，否则 writeChanged 按连续置位段处理，边界受实例数限制。rig19 和 rig20 预热时每 11 帧从当前模型组读取一次 changed，每帧约 56 个实例、33 段，两种组织方式接近。该指标观察更新前的标记，无法替代上传字节计数或 GPU 计时。Iris 下整场平均 FPS 为普通实例化 342.9，双腿关节树 335.7，原合批 512.2，预烘焙合批 539.8。只在宿主光影 AUTO 中采用预烘焙合批，保留每帧原骨架求解。详见宿主 docs/modules/engine.md。

## 后续候选

- 下次试验 `lib.model.part.InstanceTree` 时优先使用外部矩阵稳定、只有末端局部活动的机械臂。在根矩阵改变、重新定位或重载后强制更新全树。程序化形变、攻击时间轴和碰撞仍由 Pyrion 负责。
- `lib.util.RecyclingPoseStack` 可以复用临时姿态。本机 Sodium 0.6.13 已带有 PoseStack 缓存混入。先测不装 Sodium 时的分配量，严禁跨 pop 保存临时姿态引用。
- `backend.engine.instancing.InstancedInstancer.writeChanged` 合并连续变化区间。Pyrion 提交前只标记确实变化的实例，让后端处理缓冲更新。需要针对新负载采集每帧写入量和耗时再判断收益。
- `backend.engine.indirect.IndirectDrawManager` 使用深度金字塔与计算剔除，`StagingBuffer` 负责暂存和上传。这些类与内部环境、管线及资源释放耦合，正式绘制保留给当前后端。光影实测使用 irisflw:iris_instancing，不能把 indirect 路径的能力直接计入光影收益。
- 双灵的水浪、水刃和水柱仍走独立的像素图集与透明绘制。实例复用没有解决半透明排序、雾衰减或阴影叠加。下一步宜对不透明重复部件和透明图元分开采样。

## 回归

宿主的 tools/renderlab 通过 force 和 plain 两类场次验证。预热期间用临时 Effect 试验按模型重排、缩减、空帧、恢复、销毁及跨模型迁移，测量前释放。仅测试源集按 1.0.7 的 InstanceHandleImpl 核查实例归属和删除状态，升级版本时应重新检查这项断言。生产适配只依赖公开 api 和 lib。具体场景和数据见宿主 docs/modules/engine.md。

# Pyrion Engine · Kinetics 0.3.0-alpha.5

用于 Minecraft 1.21.1、NeoForge 21.1.268、内置 Flywheel 1.0.7。Create 可选，联测版本 6.0.11-346。本轮实测用 Iris 1.8.12、Sodium 0.6.13，以及 Complementary、BSL、Photon 和 MakeUp。主引擎 0.2.0-alpha.3 和游戏本体不需要替换。客户端适配在 bridge 单独构建。

## 使用

- 无需另装 Flywheel。使用光影时与 Iris、Sodium 一起安装 bridge/build/libs/pyrion-kinetics-0.3.0-alpha.5.jar。不要重复安装旧版 Link。测试 Pyrion 独立后端时不装 Iris Flywheel Compat。
- 在 Flywheel 设置为 DEFAULT 的情况下，开光影进世界后用 /pyrionrender 核对 pyrion:iris_instancing。无光影时通过 Flywheel 的支持检查回到其普通后端。手动选择 off 不会被强制覆盖。
- 已安装 irisflw 时，IrisGate 跳过兼容 Mixin，FlywheelLink 跳过后端注册，保持原插件负责实例化。实测为 irisflw:iris_instancing。卸下该模组并重启即可单独测试 Pyrion。flywheel:off 表示没有实例化加速。

## 0.3.0-alpha.5 移动场景

[SectionUpload](src/main/java/dev/kansamu/link/iris/backend/SectionUpload.java) 在本后端渲染线程读取 Flywheel 已完成采光的变更集合。容量相同、变化不超过三分之一且最多 32 段时合并连续区段，提交后再清位。初次分配、扩容和密集变化仍由 Flywheel 上传。原有 LUT 更新和释放路径保持不变。实例镜像按容量增减统计，光影编译器销毁时清理 ProgramSet 解析缓存。

使用 bench/tour-packs.ps1 离线复跑前准备固定版本的 BSL、Photon 和 MakeUp，校验 Modrinth 文件 SHA-512。完整工程内的 tools/renderlab/README.md 说明如何启动。保留 Create 自带的 Flywheel，每端单独运行。基线用 Iris Flywheel Compat 2.4.0，测试端仅装本桥接包。工坊模型、采样器和场景位于完整工程，单独换桥接包不会更新模型。

RTX 4070 SUPER，1080p，13 区块，首圈 42 秒。BSL 110.3 → 132.6 FPS，MakeUp 115.8 → 155.6，Complementary 115.1 → 154.2，Photon 首轮 122.7 → 123.0，后者的 P99 从 13.54 上升到 15.28 ms。Complementary 持续 630 秒的全程 166.05 FPS，P99 9.686 ms，104612 帧中 19 帧超过 16.67 ms，稀疏光照上传累计节约 8270640 字节。首尾一分钟平均进程工作集 2707 → 2743 MiB，Flywheel 记录的 GPU 缓冲均值约 2.23 MiB。工作集存在小幅增长，尚无小时级结论。详细对照和 Photon 复测见完整工程 build/renderlab/factory-tour/index.html。

## 实现和来源

[注册与诊断](src/main/java/dev/kansamu/link/FlywheelLink.java) 在注册表冻结前接入 [PyrionBackend](src/main/java/dev/kansamu/link/iris/backend/PyrionBackend.java)。后端优先级 1500。[WorkshopDraws](src/main/java/dev/kansamu/link/iris/backend/WorkshopDraws.java) 使用 Flywheel 原有的实例、灯光和引擎。按材质维护两个绘制队列，按需创建透明缓冲，资源归每个世界所有。网格字节数以池类型决定，避免影响其他后端。阴影阶段只在 Pyrion 生效时调度。绘制遇到无效程序时触发 Flywheel 回退，撤销本层的程序引用。

着色器拼接、Iris 的材质与程序访问、扩展顶点、Create 适配和 GLSL 基于 [Iris Flywheel Compat 的 NeoForge 源码](https://github.com/leon-o/iris-flw-compat/tree/7fda97ddadfa62cd79d1e1c00ee06a36957028e2) 移植，保留[上游 MIT 许可](src/main/resources/META-INF/licenses/iris-flywheel-compat.txt)。该提交的 gradle.properties 为 2.3.0，实测对照为原插件发行包 2.4.0。详情另见 [Flywheel 复用记录](flywheel-reuse.md)。不嵌套第三方 JAR，不包含原插件入口、独立配置页面、替换棋盘格纹理及可选的 Flywheel 副本。

## 构建

在 Pyrion-Engine 根目录运行。编译只引用 Create 及其中的 Flywheel 和 Ponder、本地 Iris 及其解析器和 Sodium。光影 API 目录默认 build/p1-packs/mods，可用 -PshaderApi 指定。bench/packs.ps1 是本地对照组工具，会额外准备原插件作基线。

```powershell
$api='D:\Minecraft-1.21.1-Mod\.gradle\pyrion-api'
.\gradlew.bat --offline "-PcreateApi=$api" :bridge:build :bridge:benchClasses
.\bench\profile.ps1
```

profile.ps1 新建独立测试目录，默认只复制 Iris、Sodium 和 Pyrion，可用 -WithCompat 增加原插件。旧版 bench/factory.ps1 的 shader 与 verifyOff 场次会显式选择 flywheel:off。实际有无兼容层的对照在宿主 tools/renderlab 中运行。

## 1,008 台设备与移动结构

0.3.0-alpha.3 在 [InstanceStream](src/main/java/dev/kansamu/link/iris/backend/InstanceStream.java) 中复用每组实例的 CPU 数据副本及纹理缓冲绑定。沿用 Flywheel 的删除压缩与变更标志，只改写变更项。间隔不超过 256 字节的片段合并上传。扩容重建完整副本，删除时回收 CPU 与 GPU 资源。主画面与阴影各自只在相邻、同材质、同实例类型、同环境的绘制间复用程序绑定，单独更新顶点偏移，保留绘制顺序。不同通道与移动结构不共用矩阵。

同一台 RTX 4070 SUPER、1080p、ULTRA、实体阴影、13 区块。504 台锻造台与 504 台冲压机搭配 24 条传送带、12 台蒸汽机、6 组旋转结构。原插件两场 192.8 FPS，P99 9.409 毫秒。新版两场 241.4 FPS，P99 6.785 毫秒。旧版一场 179.0 FPS。固定镜头与场景限制了结论的适用范围。见宿主 build/renderlab/millxpyrion02/captures/works.html。

新版 9,000 帧内部计数中，3,716,580 段变更合并成 525,049 次上传，多传约 8.4% 字节。阴影绘制 462,442 次，绑定 399,442 次。未单独测量每项优化的帧率贡献。完整数据在 works.json 的 streams 中。

## 0.3.0-alpha.2 历史记录 · 240 台设备实测

2026-12-21，RTX 4070 SUPER，1080p，ULTRA，实体阴影，固定机位。原插件两场 307.5 FPS，Pyrion 两场 304.4 FPS。无兼容层 30.9 FPS。共存一场选原插件 290.3 FPS。实测包 SHA-256 为 680698B0F80847FEA2CC1BCAD3AE2735B5F819ED5166229C8BE0C1B8C967C56E。宿主 build/renderlab/millpyrion22/captures/iris.html 包含近景和重载后全景。

测试范围为固定工坊与一次资源重载。移动结构、蓝图、透明材质、多光影切换、失效着色器、无 Iris 环境及其他 GPU 需另测。与其他插件共存时注意原插件自己的 accesstransformer.cfg 缺失日志，本轮未阻断其绘制。


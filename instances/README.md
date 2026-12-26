# 机械动力实例化渲染实验

## 当前进度

本地目标为 Create 6.0.11-346 随附的 Flywheel 1.0.7。P1 已在 [工厂基准](../bridge/README.md) 中实测自研绘制、光影回退和混合着色器。正式客户端优先保留 Flywheel 的实例化和光影适配，自研绘制保留在实验源集中。

- [CreateRotors](src/bridge/java/dev/kansamu/instances/CreateRotors.java) 实现 Flywheel 的 Instancer 和 InstanceHandle。渲染工作线程完成后再调用 drain。重复变更合并，支持隐藏、恢复、同一引擎内的分组转移和删除。
- [CreateRotor](src/bridge/java/dev/kansamu/instances/CreateRotor.java) 从 Create 的 RotatingInstance 读取位置、轴、初始方向、转速、相位、颜色、光照和覆盖层。
- [RotorBatch](src/main/java/dev/kansamu/instances/RotorBatch.java) 为每个网格和材质组保存连续的 64 字节记录。删除用末尾实例补位。每个批次由一个 GPU 缓冲消费，连续修改按区间合并。切换上下文后重建 RotorDraw 并重新上传。
- [RotorDraw](src/main/java/dev/kansamu/instances/RotorDraw.java) 使用 OpenGL 3.3 的实例化索引绘制。[顶点着色器](src/main/resources/dev/kansamu/instances/rotor.vert) 采样绝对时间，持续旋转不需要逐帧重写变换。调用方持有着色器、目标、相机和材质状态。

## 已验证的范围

从根目录运行 README 中的 probeGpu 与 probeCreate。日志在 build/checks/gpu.log。测试加载实际 Create 与 Flywheel 类，离线构造实例，未启动游戏注册表。每个实例使用同一张矩形网格和纯色片元。64 × 64 个实例，1024 × 1024 离屏缓冲。读回检查每个位置在 0 度、90 度及移除重排后的覆盖和颜色。主路径每帧一次提交，初始实例数据 262144 字节，匀速阶段增量上传 0 字节。位置调整、删除补位和单个新增各上传 64 字节。

计时预热 80 帧，再采 300 帧。离屏指标包含一次绘制和 glFinish 的等待。它不含 Minecraft 的可见性、区块、材质和逻辑工作。游戏性能请看独立工厂基准。

## 游戏接入与验收

1. 检查本地 Backend.REGISTRY、Engine、VisualizationContext 和 InstancerProvider。先接传动轴和小齿轮的真实模型、索引和材质。只有完全支持的模型交给自研路径。未支持的实例、嵌入空间和材质保留原后端。破坏动画、移动结构、模型重载、世界退出和切换光影要分别验收，尤其注意无重复和无丢失。
2. 本地 Flywheel 1.0.7 的 Backends 对 instancing 和 indirect 均查询 ShadersModHelper.isShaderPackInUse。单独记录当前实际后端、光影状态、阴影阶段与回退次数。兼容模组可能改变选择，不能只看安装列表。原后端不可用时，不为少数模型全局开启可视化，以免其他机器的普通绘制被跳过。
3. 先核对方块图集 UV、光照、雾、法线、覆盖层和损坏纹理，再接 Iris 的主画面与阴影。主画面视锥以外的物件仍可能在视野内投影。未知光影路径保持原有渲染，禁止通过静默删阴影获得对比优势。
4. 在同一存档副本固定相机轨迹、分辨率、视距、材质包和机器转速。传动轴、小齿轮、混合工厂、移动结构分组，按 64、256、1024、4096 档递增。对照原有后端、光影回退和自研路径。分别记录 CPU 和 GPU 帧时间、P50/P95/P99、显存、提交数、上传字节和服务端 MSPT，区分机器逻辑和渲染瓶颈。以相同画质、无丢件且结果可重复为前提报告收益。

测试源码见 [GpuProbe](src/probe/java/dev/kansamu/instances/GpuProbe.java) 和 [CreateProbe](src/compat/java/dev/kansamu/instances/CreateProbe.java)。新接入的场景需要单列证据，不能用离屏测试代替。

## GPU 刚性骨骼蒙皮探针

[SkinProbe](src/probe/java/dev/kansamu/instances/SkinProbe.java) 与 [SkinFrame](src/probe/java/dev/kansamu/instances/SkinFrame.java) 只属于 `probe` 源集。使用 JDK 21、已有 LWJGL 3.3.3 缓存和隐藏的 GLFW OpenGL 3.3 Core 上下文。从引擎根目录用 PowerShell 执行以下命令。

```powershell
Set-Location D:/Pyrion-Engine
.\gradlew.bat --offline -PcoreOnly :instances:probeSkin "-PskinDir=D:/Minecraft-1.21.1-Mod/build/renderlab/gpufight01/captures"
```

目录仅扫描第一层，按文件名字典序回放，建议帧号补零。也可以把最后一个参数换成 `--args="D:/captures/001.skin D:/captures/008.skin"` 来指定一个或多个文件及顺序。相对路径基于 `instances`。任务仅读取输入，向控制台逐帧报告结果。

### 帧格式与验证

每个文件是一帧，按 Java DataOutputStream 大端读取。文件头为 int 0x50595231、int 骨骼数。每根骨骼依次写 JOML 列主序 mat4 的 16 个 float、列主序 mat3 的 9 个 float、int 顶点数，再写该骨骼的全部顶点。每个顶点依次存本地位置、本地法线、期望世界位置、期望单位法线，共 12 个 float。允许单根骨骼没有顶点，整帧至少需要一个顶点。输入须为有限数值，变换后的法线应非零。

顶点按所属骨骼赋整数索引，权重固定为 1。一次 GL_POINTS 绘制，关闭光栅化，顶点着色器计算 `(mat4 * vec4(position, 1)).xyz` 和 `normalize(mat3 * normal)`。参考值留在 CPU，最后一次绘制的变换反馈按每顶点 24 字节读回。最大分量绝对误差阈值为位置 1e-4、法线 1e-5，大世界坐标需留意浮点舍入。超差或 GPU 输出非有限值时打印该帧首个失败顶点和骨骼的零基索引、参考值与实际值，全部帧比较完成后任务失败。格式或 GL 错误会直接中止。

### 计时和上传量

- 每份输入预热 16 次，再对同一份数据用 GL_TIME_ELAPSED 计时 64 次，输出单次绘制的 GPU P50、P95（微秒）。范围仅含蒙皮绘制和变换反馈写入，不含解析、上传、回读、CPU 校验、光栅化或游戏其他工作。结果不能代表游戏整帧耗时或帧率提升。
- `paletteUploadBytes` 每帧每骨骼 112 字节。RGBA32F 纹理缓冲中 mat4 占 4 个 texel，mat3 每列补齐成 4 个 float，共占 3 个 texel。单帧骨骼数上限为 GL_MAX_TEXTURE_BUFFER_SIZE 除以 7 向下取整。
- `meshUploadBytes` 首帧和本地属性或骨骼索引有变化时每顶点上传 28 字节。相邻帧的顶点缓冲逐字节相同时复用，上传量为 0。抽样间隔和文件顺序会影响这个结果。
- `totalUploadBytes` 为以上两项的和，只计每个输入帧提交给 OpenGL 的有效载荷。预热和测量期间不重复上传。该指标不含反馈缓冲分配、GPU 写入、回读或驱动内部流量。

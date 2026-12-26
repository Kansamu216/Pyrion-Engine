# Pyrion FX 独立特效引擎

核心使用 Java 21。离屏后端使用 LWJGL 3.3.3、OpenGL 3.2 和 GLSL 150。演示程序在单独的 JVM 中创建隐藏图形上下文，输出给 FFmpeg 编码，使用结束后关闭 GLFW。游戏适配在同一工程的 minecraft 子模块。当前在 Windows x64 验证。

## 构建与演示

在引擎根目录使用 Gradle 9.2.1 和 JDK 21。首次运行会从 Maven Central 解析 LWJGL。将 FFmpeg 加入 PATH，或用 -Pencoder 指定可执行文件的路径。

```powershell
.\gradlew.bat -PcoreOnly build bundle
.\gradlew.bat -PcoreOnly :effects:showcase "-Pmovie=D:/preview.mp4"
```

不指定输出位置时写入 effects/build/showcase.mp4。编码会覆盖指定的同名文件。核心和离屏包位于 build/distribution/core。运行后端仍需 LWJGL 及本机动态库。示例代码在 effects/src/demo 下。

## 像素材质

```powershell
.\gradlew.bat -PcoreOnly :effects:showcase -PfxStyle=PIXEL "-Pmovie=D:/preview-pixel.mp4"
```

在构造 FxFields 时传入第三个参数 FxFields.Style.PIXEL 即可启用。独立示例的默认值和双参数构造函数沿用 FLOW。两种风格共用时间轴。像素只覆盖特效表面，保留每帧的位置插值。shard 可在像素模式绘制成组提交的六面体水花。

使用自定义后端时，将 Paint.shaderId() 原样写入 UV1.x，phase 写入 UV1.y，clock 和 erosion 写入 UV2。像素平面的 UV0 以局部方块为单位。着色器从打包属性中解析半径、角度和溶解量。32 格及以上的半径、带非零抬升的平面和具有内孔的预警会沿用 FLOW 的带状曲面。

## 使用方式

1. 以同一单位把预警、命中、释放和结束时间交给 FxPulse。FxGesture 取样输出转身幅度、带符号的发力值和发光强度。FxTrack 支持不等间隔关键帧和连续切线。角度反向和过冲由作者显式指定。
2. 用 FxEmitter 复现粒子的出生时刻和年龄。FxFields 将圆盘、扇区、刃面、浪环、柱面、三维光带与星芒组成批次。按帧重置 FxBudget，按完整图元申请额度。独立后端每帧最多提交 1536 个四边形。
3. FxOffscreen.record 接受投影函数并写入顶点。归一化横纵坐标在 -1 到 1 之间，纵轴朝下。视线方向深度在 -32 到 32 之间，越靠近观察者越大。composite 使用场景深度进行遮挡，再把光层叠加到 RGB 缓冲。场景底图由调用者提供。
4. 当作游戏引擎插件时，由宿主提供相机、顶点提交和深度缓冲。独立后端只用于离屏输出，在游戏进程中不要创建或关闭第二个 GLFW 上下文。

当前材质支持局部加法光效、边缘抗锯齿、流动噪声和溶解。尚未加入全屏 Bloom 或屏幕空间折射。独立演示不包含游戏模型、世界、攻击结算和音效。

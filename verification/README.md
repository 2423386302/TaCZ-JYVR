# 验证代码

此目录保存交互状态、弹药流转、碰撞、枪械模型、动画和倍镜渲染相关的独立回归检查。

- `*Regression.java`：相应模块的回归检查。
- `CollisionPerformance.java`：合成碰撞数据的性能检查。
- `export_mesh_fixtures.py` 与 `mesh-fixtures.txt`：模型测试数据导出及数据文件。
- `ScopeGLContext.c`：OpenGL 检查所需的本地上下文支持。
- `ParseJava.java`：Java 源码解析检查工具。

这些检查未统一接入 Gradle 的 `test` 任务。部分检查需要额外的 Java classpath、模型资源或 OpenGL 本地库；不能将普通 `gradlew build` 成功等同于本目录所有检查均已执行。

0.2.0 相关检查可在 Windows/JDK 17 中执行 `./verification/run-shot-regressions.ps1`；加 `-OpenGL` 可运行实际着色器和双眼像素隔离检查。后者读取 Gradle 缓存中的 LWJGL 3.3.1 依赖并创建隐藏窗口。`ShotContextRegression` 使用最小类型替身验证状态作用域，不测试 Minecraft 类加载或 Mixin 应用。

合成几何、状态机及离屏 OpenGL 检查不能替代游戏内头显跟踪、双眼显示、手柄操作、第三方光影和多人联调。运行输出不提交到仓库。

0.2.2 增加 `DualScopeRegression`（双手画面发布）、`OffhandAnimationRegression`（执行真实默认/沙漠之鹰 Lua 脚本，记录动画轨道）和 `check-bullet-render.py`（使用最小 Minecraft 类型替身和 JOML 执行实际子弹渲染类）。脚本需要 JDK 17、Python 3 及构建下载的 LuaJ/JOML 依赖。OpenGL 检查新增小亮点单峰验证，防止稀疏模糊制造分离的弹道重影。这些检查也已加入 `run-shot-regressions.ps1`。

0.3.0 新增 `./verification/run-gun-pose-regressions.ps1`，使用 JDK 17，先构建实际主源码并导出 Gradle runtime classpath，再运行：

- `GunPoseRegression`：随机双手姿态、世界缩放、枪口与瞄具汇合、握持方框边界、武器分类及散射规则。
- `GunPosePacketRegression`：实际 FriendlyByteBuf 编解码与无效数据拒绝。
- `GunAnchorsRegression`：随包 55 把枪的实际 BedrockGunModel / AnimationController，枪口节点、静态持枪动画的手掌换算以及读取后动画状态恢复。

以上三项不启动游戏。Vivecraft 原生交互模块签名与优先级参考 [1.3.15 的 InteractModule 源码](https://github.com/Vivecraft/VivecraftMod/blob/9a2c7eca36eb331f2d0bb2fc364144585a5aed6d/common/src/main/java/org/vivecraft/api/client/InteractModule.java)。没有执行实体服务器的网络联调或真实手柄交互测试。

0.3.1 在 `run-gun-pose-regressions.ps1` 中增加 `VRMirrorRegression`，使用实际手位消息编解码和姿态变换检查镜像坐标及双持角色选择。另运行 `python verification/check-mirrored-server.py`，该脚本以最小环境替身编译并执行实际 `VRServer` 和 `VRInput` 源码：验证两手装填/拉栓/抛壳、弹药守恒、无效操作拒绝、独立冷却选择、原生交互代理以及临时扳机角色。替身不提供真实世界、Forge 事件分发或 VR 硬件；测试通过不能等同游戏联调完成。

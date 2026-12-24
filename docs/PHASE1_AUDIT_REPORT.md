# 阶段一：项目全面检查报告

日期：2026-12-24 · 分支：`dev/starshack-2.0` · 基线：`14019a0`
范围：433 个 Java 文件 / 约 63,000 行（module 150 文件 31.6k 行为主体）

## 检查结论

项目整体架构健康，**无高危问题**。核心基础设施（模块生命周期、脚本信任门、配置原子加载、本地 Socket 鉴权）设计合格，编译验证通过（Java 17 跑 Gradle + Java 8 toolchain，Forge 1.8.9 + Mixin 0.8.5 注解处理正常）。

## 问题清单（按严重程度）

### 中危（2 项，本次已修复）

1. **`SocketBridge.setModuleState` 反射优先级错误**（`socket/SocketBridge.java:381-403`）
   - 现象：外部 GUI 通过 `SET_MODULE` 开启模块时优先反射 `setEnabled(boolean)`，而 `Module.setEnabled` 只改标志位——不调用 `onEnable()`、不注册 Forge 事件总线。模块显示"已启用"但功能实际未激活（如 KillAura 不会攻击）。
   - 修复：删除 `setEnabled` 优先路径，直接走 `enable()/disable()`（完整生命周期），失败才降级。

2. **`ProfileManager` 配置编码依赖平台默认值**（`utility/profile/ProfileManager.java:95,203,546`）
   - 现象：`FileWriter/FileReader` 使用平台默认编码（中文 Windows 为 GBK），文本设置含中文时跨机器迁移配置会乱码。
   - 修复：改用 NIO `Files.newBufferedWriter/Reader` 显式 UTF-8；读取端保留对旧文件的容错。

### 低危（3 项，记录备查）

3. `Stars.java` 中 `scriptManager.loadScripts()` 在 init 与首次进世界各调用一次——已验证幂等（fileName→SHA-256 缓存跳过未变更脚本），属预期设计，无需修改。
4. `ProfileManager.loadProfile` 循环内 `if (!file.exists()) return` 粒度过粗——文件列表刚来自同一目录，实际影响可忽略。
5. 9 处 mixin `@Overwrite` 缺 javadoc 注释 → 编译警告（`MixinMovementInputFromOptions`、`MixinEntity`、`MixinEntityLivingBase`、`MixinEntityPlayer`、`MixinEntityPlayerSP`、`MixinBlock`），纯风格问题。

## 各维度检查明细

| 维度 | 结论 |
|---|---|
| 项目结构 | 12 包分层清晰：module(150)/utility(50)/script(60)/mixin(60)/clickgui(24)/command(20)/socket(2)/event(38)/font(8)/helper(4)/keystroke(6)/lag(10) |
| 依赖 | mixin 0.7.11 + Java-WebSocket 1.6.0 + slf4j 2.0.13，shadow relocation 完整，无版本冲突 |
| 异常处理 | 38 处 printStackTrace 均带用户提示或忽略语义，无空吞；`SocketBridge` 关闭路径 `ignored` 合理 |
| 模块生命周期 | enable/disable 对称（EVENT_BUS register/unregister + onEnable/onDisable + 通知/声音），`canBeEnabled` 溶断、按键异常自愈置 0 |
| 配置读写 | 三段式原子加载（先全禁→bind/hidden/settings→再启用）；旧配置迁移（JumpReset→Velocity、AutoBlock→KillAura）完善；默认 profile 自愈 |
| 线程池 | 全 daemon 线程；SocketBridge 有界 acceptor + pending 上限 256；`Thread.sleep` 仅存在于后台线程（RawInput 轮询、脚本 sleep 有线程守卫） |
| 网络功能 | SocketBridge 仅绑 127.0.0.1 + SecureRandom token + 常量时间比较 + MAX_CLIENTS=4；脚本远程下载 HTTPS-only + 5 层深度 + 1MB/5MB 限制 + 逐 URL 确认 |
| Java 8 / Forge 1.8.9 兼容 | 编译通过；无 Java 9+ API 误用（脚本 API 面向用户编译时同约束） |

## 重复代码备注（留给阶段四）

HUD 位置保存/恢复在 `ProfileManager` 中有 4 段相似的 `instanceof` + posX/posY/relPosX/relPosY 读写分支（HUD、TargetHUD、PotionHUD、HideWindow）。建议阶段四 HUD 2.0 时抽取 `Positionable` 接口统一处理。

## 执行记录

- 中危 #1 修复：`SocketBridge.setModuleState` 改为直接走完整生命周期
- 中危 #2 修复：`ProfileManager` 保存/读取改 UTF-8（写入 UTF-8；读取先按 UTF-8，IOException 回退平台编码以兼容旧 GBK 配置）
- 编译验证 + 独立提交（见 git log）

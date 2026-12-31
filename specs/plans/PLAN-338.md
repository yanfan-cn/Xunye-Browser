# PLAN-338 分层水平推进与 Debug 验包

2026-12-27 · [SPEC-338](../features/SPEC-338.md) · [LOG-338](../logs/LOG-338.md)

## 基线与合同

仓库 main / 1b9ae7d，开工前 git status --short 共 592 项，含图标、底栏、Cimoc、版本和构建逻辑改动。已记录原有变更文件校验值。项目为 upstream/Xunye，JDK 21、Android SDK build-tools 37.0.0。上次 LOG-334 记录 1791 项单测中 18 项在 API 26 上失败，Lint 有 191 个错误、533 个警告，已读取原 XML 用于逐项对照。336、337 尚未构建。前包 2.9.6-beta / 338，当前待打 2.9.7-beta / 339。无本次真机授权。

SettingsActivity、ReplaceRuleActivity 和 MainNavGraph 有重复或失效的缩放、淡变，BookshelfScreen 的文件夹使用 480 毫秒缩放。SlideOverlaySceneStrategy 保留主壳底层，手势和退出目前各有独立计时。主壳含常驻网页，标签页和独立窗口有自己的过渡。只改绘制、转场时序及相关测试文档。沿用既有 NavKey、回调、导航栈和玻璃判定，进度仅驻内存，无新依赖或持久化字段。

## 实施步骤

1. TC1 / AC1 在 NavMotion 集中 280/240 毫秒、FastOutSlowIn、全宽前景和 1/5 背景位移、轻暗效果与安全模式。设置和替换规则内部 NavDisplay、阅读列表文件夹和主图使用同一组进退规则。确保返回时子页在上、内容有底色、无缩放，保留重复打开和编辑退出行为。
2. TC2 / AC1、AC2 统一主导航普通页面、网页及 SlideOverlay 的时序。按页面是否包含实时网页、玻璃和专有转场选择安全路径。原生上级随前景进度移动，保护页面只移动前景，标签等专用层不叠加。跟手进度限幅，取消回位，完成沿剩余距离退出一次，保留原返回开关、场景复用和防抖。
3. TC3 / AC2、AC3 在 MainScreen、BrowserHomeTabScreen 和 PhoneTabTransition 等现有入口统一适用节奏。保留同级手势与底栏、标签测量与隐私降级、平板净读方向、搜索与听书的专用形变和独立窗口。更新 docs/UI设计文档.md、动画安全表及相关说明。
4. TC4 / AC1 至 AC4 更新 NavMotion 和相关回归测试，覆盖前后景进退和中间帧、安全路径、手势取消与完成、重入及原行为。自查变更，创建 Log，执行下述验证，逐次补记结果。若前序未编译改动阻塞本次出包，仅修复保证已批准行为所必需的编译问题，记录证据后复验。

## 首轮验证后的修正

TC2、TC4 的转场测试首轮未捕获中间帧，改用独立帧时钟驱动真实 NavDisplay，逐帧检查位置、复位和回调。底栏玻璃回归在按压截帧时抛出软件画布不支持 RuntimeShader。补查 ui/animation/InteractiveHighlight.kt 的绘制能力分支，仅在软件画布用相同位置、半径及颜色的径向渐变，硬件路径和交互不变。保留原像素与交互断言，按相同命令复测。复查中断进入时跟手起点、主题背景及清理时机。

第二次回归中，第三方玻璃库的 HighlightNode 也在软件画布触发相同限制。将软件兼容分支收敛在 FloatingBottomBar.kt 的两个纯装饰层，按原胶囊形状绘制底色和指示色。还原本轮对通用 InteractiveHighlight 的试改，避免影响其他界面。继续使用原底栏测试，并用稳定的显示尺寸和真实绘制帧校验导航。

操作者询问出包进度后，定向检查通过即先执行下列 assemble 和验包，随后执行全量测试和 Lint，以便尽早提供安装包。两次 Gradle 调用串行执行，不改任务和版本规则。后续全量检查会读取自动递增后的下一版本配置，测试结论单列。

## 验证与回退

- 根目录 git diff --check、git status --short，定向 rg 复核旧缩放、玻璃与快照边界，比较原变更内容及正式版版本校验值。
- 在 upstream/Xunye 使用 `.\gradlew.bat --offline --no-configuration-cache --max-workers=2 --console=plain`，按顺序追加以下参数，日志存放 app/build/check-338。
  - `:app:compileAlohaDebugKotlin :app:testAlohaDebugUnitTest --tests "*NavMotion*Test" --tests "*SlideOverlay*Test" --tests "*SettingsNavigation*Test" --tests "*MainNavigator*Test" --tests "*BrowserTab*Test" --tests "*FloatingBottomBar*Test" --tests "*WebManga*Test" verifyConfigArchitecture --continue`
  - `:app:testAlohaDebugUnitTest :app:lintAlohaDebug --continue`，比对前序报告，处理本次引入的问题，不改检查基线。
  - `:app:assembleAlohaDebug`。使用 SDK 37.0.0 的 `aapt2 dump badging`、`apksigner verify --verbose`、PowerShell Get-FileHash 核实命名包与原包、Debug ID、版本递增和签名。
- 不操作设备。待真机在手机与平板、填充和液态玻璃下核对设置多级返回、阅读列表文件夹进退、从网页和我的打开书签或历史、连续返回及取消、标签隐私降级、同级切换与底栏、平板净读和来源形变。自动化不能代替这部分验证。
- 回退仅反向撤销本次改动块，保留同文件旧修改及用户数据。版本遵循原成功打包规则，不倒退版本，不更换签名。

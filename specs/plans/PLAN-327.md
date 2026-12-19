# PLAN-327 对应 SPEC-327
2026-12-17 main 1cd1c27，git status -sb 含 324–326 改动。真机 API35 2.9.0-beta，5 轮进出 225 帧 21 卡顿，录屏见快照被全屏裁切。百度主文档 paint ok，正文仍显示正在加载。
1. TC1 PhoneTabTransition 以宿主实际窗口位置、当前标签 id、非无痕快照、卡片矩形计算裁切与位移；进入可打断，PredictiveBackHandler 进度驱动，取消恢复，缺图回退。避免变换网页或玻璃树。核对快照采集时序。
2. TC2 手机主页使用标签层位移，点全部关闭按分段保留锁定并激活主页，单张关闭沿原路径。单测锁定、分段、回退。
3. TC3 ADB 只在本机分析当前页的加载标志、资源状态及异常，必要时做站点兼容修复。页面停滞时提供重试，保证恢复后显示内容。敏感参数和正文不入日志。禁止绕过站点访问控制。
4. TC4 upstream/Xunye 下 .\gradlew.bat :app:testAlohaDebugUnitTest --tests "*BrowserTab*" --tests "*BrowserPageHealth*" :app:assembleAlohaDebug --no-configuration-cache --continue，按需复跑。adb install -r，adb shell dumpsys gfxinfo com.xunye.app.debug，截图和 UI 树核对，避免删除用户标签。apksigner verify、git diff --check。仅回退本轮差异，未验证项记 LOG-327。

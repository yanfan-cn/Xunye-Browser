# PLAN-324 对应 SPEC-324
2026-12-17 main 1cd1c27，git status -sb 干净、领先 1。JDK21，adb devices 空，app/version.properties 2.8.9/331。LOG-323 构建通过，LOG-301 黑屏恢复未装机验证。
1. TC1 BrowserConfigScreen 接本地持久布尔（缺省 false），手机底栏长按复用主页动作，平板隐藏。核对短按、开关重启、标签保留。
2. TC2/5 AboutSocialLinks 枚举及 AboutScreen 内开新地址，删除设置回调，MyScreen 接独立 Compose 更新页，复用朗读背景与内开导航。四语资源，逐项核对 URL、版本、主题、返回。
3. TC3 无痕脚本 Proxy ownKeys 漏不可配置 length，修复枚举与方法，检查 systemWv 文档起始兼容，失败时不开放共享存储。Node 实跑存储断言，真机对比两个站点及普通登录态。
4. TC4 BrowserSessionScreen 及双端回调按主框架有效 URL 处理错误，保留已有回退，限制空白自动重载（现每完成即重置），失败态只在当前会话内存，导航时清除。断网重试、正常/子资源/空白回归。
5. TC6 在 upstream/Xunye 用 .\gradlew.bat :app:compileSystemWvDebugKotlin :app:testAlohaDebugUnitTest --tests "*Browser*Probe*" :app:assembleAlohaDebug --no-configuration-cache --continue，按需拆分，git diff --check、资源检查、Get-FileHash、adb devices，设备缺失标未验证。回退仅撤本次差异，忽略遗留布尔，无数据迁移。
验证补充：发现本机 Android 14 Pixel_8 支持 ARM 转译，尝试 emulator -avd Pixel_8 -read-only -no-window -no-snapshot，adb install -r、界面检查，结束关闭临时实例。补跑 --tests "*AboutSocialLinksTest"。
操作者后续指定不使用模拟器，取消模拟器验证，只做编译、定向测试和 Aloha Debug APK 检查。

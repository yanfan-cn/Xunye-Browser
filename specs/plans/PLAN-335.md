# PLAN-335 巡页本地增量调试
对应 SPEC-335，已确认。main 1b9ae7d，已有 471 项改动，全部保留。上次 Debug 2.9.5，下一次 338，ADB 37 暂无设备。JDK 21。
1. TC1/AC1 在根目录新增两个批处理入口与 tools 脚本，使用 upstream/Xunye 的 gradlew.bat :app:compileAlohaDebugKotlin 或 :app:packageAlohaDebug --max-workers=4 --build-cache。只读 output-metadata.json，验证包名、变体与文件。保留现有 assemble 和签名。
2. TC2/AC2 单设备锁定序列号，先查询 pm path，已有包尝试 adb install -r --fastdeploy，兼容性问题改普通覆盖。拒绝降级、卸载、清数据。检查启动结果。模拟无设备、多设备、首次、差异成功、回退和拒绝场景。无手机时真机留待实测。
3. TC3/AC3 连续运行两次 -BuildOnly，核对任务与耗时、版本哈希，快速检查、git diff --check、脚本单测、检查 APK。工具不改 App 源码，Android 全套 lint 和仪器测试不能验证脚本逻辑，采用入口集成测试。回退仅移除新增脚本。记录 LOG-335。
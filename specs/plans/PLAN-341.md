# PLAN-341 默认 Aloha Debug 编译、回归和验包

2026-12-28 · [SPEC-341](../features/SPEC-341.md) · [LOG-341](../logs/LOG-341.md)

## 基线及数据合同

main / 1b9ae7d，复述前后 git status --short 均为 664 项，已有差异哈希一致。根目录 git diff --check 通过。工程 upstream/Xunye 使用 JDK 21、Gradle 9.8.0、Android SDK build-tools 37.0.0，已有工具和本机缓存。上次成包为 2.9.7-beta（339）。app/version.properties 当前为 2.9.8（340）。app/version-release.properties 的 SHA-256 为 E7446C4593373CBF0B267424B0BC74FD01A919DF171EF9CA36FD291D765C3090。

既有报告为 LOG-338 全量单测 1798 项中 18 项受 API 26 与最低 API 28 限制失败，check-339/targeted2.log 搜索交互 114 项中 1 项失败。原 Lint XML 为 191 个错误、533 个警告、19 条提示，已在内存保存各项标识、文件和消息。B1 之前仅静态验证。无真机验收授权。

## 步骤

1. TC1 / AC1 在 upstream/Xunye 留存既有检查基线，准备 app/build/check-341 作为诊断目录。创建 Log 后开始验证。优先用已有离线缓存，统一命令前缀为 .\gradlew.bat --offline --no-configuration-cache --max-workers=2 --console=plain。执行 node tools/check-web-reading.cjs 和以下 Gradle 检查，各自留存结果。
   - :app:compileAlohaDebugKotlin :app:testAlohaDebugUnitTest --tests "io.legado.app.browser.reader.*" --tests "*DefaultMangaReaderSessionTest" --tests "*MangaReaderInteractionTest" --tests "*BrowserSearch*Test" --tests "*BrowserPull*Test" --tests "*BrowserScroll*Test" --tests "*BrowserNtp*Test" verifyConfigArchitecture --continue
   - :app:lintAlohaDebug。对比旧报告，区分新增项及已有问题。
   - 遇编译阻塞或 B1 回归，按证据仅修改必要的对应代码或测试，保留功能、数据和无痕边界，不调整基线或删减断言。重复失败步骤及必要的完整定向集合。遇环境限制先诊断并用可用工具恢复，记录命令和变更。
2. TC2 / AC2 在上面的检查之外单独执行 :app:assembleAlohaDebug，避免既有无关检查失败干扰打包版本规则。检查真实任务结果、文件时间及 output-metadata.json。用 aapt2 dump badging、aapt2 dump xmltree、apksigner verify --verbose、Get-FileHash 及 Python zipfile 核验包名 com.xunye.app.debug、2.9.8-beta / 340、调试标识、隔离服务、arm64、签名及 ZIP 完整性。确认巡页2.9.8-beta.apk 与 app-aloha-debug.apk 内容相同。失败不手动进位，成功不重复打包。
3. TC3 / AC3 在根目录执行 git diff --check，按工作区哈希和两份版本文件核实增量，补全 Log。无安装、真机和外部发布。新动态阅读、完整目录、无痕及机型显示保留为后续设备验收项。

只回退本轮产生的必要修复，保留旧包、已有变更和用户数据。不手动回拨成功构建产生的版本号，不更改正式版签名。

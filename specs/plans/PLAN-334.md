# PLAN-334 功能图标矢量化

2026-12-27 · 对应 SPEC-334。已获本次确认。工作区 main 1b9ae7d，git status -sb 有 101 个既有变更，保留全部，特别是 SPEC-333 新增的 BrowserSessionControls.kt 只替换图标构造。保留当前构建脚本和版本规则。Debug 下一版本 2.9.6-beta/338，Release 1.6/15。JDK 21、SDK 37、Python 3.12、fontTools 4.63.0 已有。内层 AGENTS 的旧构建名称按 SPEC-326 采用 Aloha。现有测试记录 app/build/check-333/full3.log 为 1786 项中 18 项失败，均为 Android 26 加载最低 28 的测试包问题。

## 证据及方案

- 与 LOG-332 的 Aloha 1.5 校验值一致，aapt2 确认 font/material_symbols_outlined 指向 res/It.ttf，和源码 SHA-256 同为 5ca6cdf74da4018e8a7687995c9e392b1a7ec49588fade2be3a97a2a06dd3262。SymbolIcon、ShortCuts 都用 drawText 绘制英文，异常回退可能显示原文。关闭字形替换的内存检查显示 home 的宽度达到图标槽的四倍。另有 6 个独立名称仅出现在视频相关界面。233 个名称含 RTL，两个 FILL 状态均有非空轮廓，坐标单位 960，上升 1056、下降 -96。
- TC1/AC1、3 将现有 TTF 原样移到工程工具目录供离线生成与来源复核，随资源保留第三方说明。Python fontTools 只作维护工具，无构建或运行期依赖。通过字体 GSUB 表还原名字对应的轮廓，固定轴，按 960 × 960 视口将 Y 轴翻转。空心和实心轮廓相同时共用资源。生成标准 24dp VectorDrawable XML，保留可重复生成和检查方式。保持单一图标目录、静态 R.drawable 引用。缺字、映射错误或过期资源应被检查发现。同步 UI 规范及有直接引用的预览工具输入路径。
- TC2/AC1、2 保持 AppIcon、SymbolIcon、Icon 的调用契约。统一 Symbols 条目和外部直接构造，保留原方向配对。Compose 使用 painterResource 加载，沿用着色、布局约束、无障碍角色和描述。四项快捷方式在原尺寸位图和圆角底上用相同的矢量资源着色绘制。保留原路由、注册时机和深浅色判定。不更改网站图标、封面或启动资源。
- TC3/AC2、3 增加 Robolectric 绘制测试，检查首页、我的、方向键、填充态、着色及桌面快捷图标。脚本逐项比对源轮廓和矢量目录，确认无遗漏和文本绘制残留。验证现有图标之外的页面差异仅为图标引用。
- TC4/AC4 先回填 LOG-334，再在 upstream/Xunye 执行脚本 --check、:app:compileAlohaDebugKotlin、:app:testAlohaDebugUnitTest（定向后按需全量）、:app:lintAlohaDebug、verifyConfigArchitecture，单独 :app:assembleAlohaDebug。使用 .\gradlew.bat --no-configuration-cache --max-workers=2 --console=plain 与本机缓存。核验 APK、版本和矢量内容，git diff --check。结果按本次和既有问题区分。无真机、systemWv、Release 或发布操作。按本轮差异回退，原字体可复位，无数据迁移。

# PLAN-337 移除漫画站点适配，保留通用阅读

2026-12-27 · SPEC-337 Ready。由当前操作者转述上级批准方案 A。分支 main，基线 1b9ae7d。开工前 git status --short 有 485 项变更，含 app/build.gradle.kts、BrowserSessionScreen.kt 及未跟踪的 WebChapterLoader.kt。前两项只做局部修改，保留原工作区与 SPEC-336 底栏改动。原版两个专用测试依赖将被移除的解析器。依操作者要求本轮不运行 Gradle、测试或安装，依赖可用性、编译及设备行为未验证。Debug 下次 339 / 2.9.7-beta，不改版本文件。

## 现场与方案

BrowserSessionScreen 在进入时加载、联网刷新规则，网页漫画先尝试 Java 适配和 JSON，再走 collectMangaLight、discoverToc。WebMangaChapterLoader 还从书籍及章节变量恢复专用路径。WebMangaBookFactory 直接删除同键 Book 和目录，BookChapter 的键包含 URL，索引也有唯一性约束。旧缓存路径依赖书名、书键、章节标题与索引。改为完全使用现有通用流程，保留同键旧行和缓存。无新增依赖、表结构、新存储或迁移。

1. TC1 / AC1 删除 app 下 com/haleydu/cimoc、其专用的 Hex 和 JChineseConvertor、browser/manga/cimoc、assets/cimoc、专用测试、WebMangaChapterLoader。清理 tools 下对应移植、修补脚本、SourceManager 片段、三份专用 javac 失败输出与 i18n 豁免。Fastjson 1.2.83 仅这些解析器使用，从 app/build.gradle.kts 去掉直接依赖。检查没有其他消费者，保留共享库及其余 Java。
2. TC2 / AC2 在 BrowserSessionScreen 删除规则初始化、联网刷新和两条分流，保留通用抽取、目录发现、原网页、取消及本地化失败反馈。WebChapterHttpFetcher.TocChapter 仅需标题和 URL。WebMangaBookFactory 去掉受信图片和解析器变量，复用过滤结果选封面，无有效图片则在写库前失败。MangaChapterPageLoader 保留先查缓存，缺失时仅对网页漫画调用 fetchMangaChapterHtml，成功才写缓存，失败用已有空内容提示。保留相邻章通用预取、小说和本地阅读。
3. TC3 / AC3 书键继续由系列地址或当前页计算。在 Room 事务内按现有规则归一化章节地址，保持已有行、书名、封面、变量及进度，只追加未见 URL，沿用原索引之后的顺序并按需更新条数。新书仍从当前章第一页起读。当前章节非空缓存不重写。旧规则文件和旧变量不再读取解析，不清理。系列地址改变时不跨书猜测合并。
4. TC4 / AC3 用现有手机和内存平板阅读路由传递打开目标。旧书另选章节时，仅在应用内部网页漫画键后附 #chapter=非负索引，MangaReaderDataRepository.openBook 在查库前识别完整 browsesth-manga:// 加 16 位十六进制键及有效参数。验证书籍来源和范围，异章从第 1 页显示，同章保留页码，普通书键沿用原逻辑。数据库、书架、进度和缓存只用原键。实际阅读仍按原会话保存进度。抽取本身不得因目录缩短或重排而改写进度。
5. TC5 / AC1 至 AC4 增补网页漫画合并、定位、边界及失败回归用例，更新 docs/产品与开发决策基线.md，保留历史规格和审批。写 LOG-337 后运行 git diff --check、git status --short、rg -i 'cimoc|haleydu|fastjson|adapterPath|trustedImages|sourceBaseUrl|WebMangaChapterLoader' upstream/Xunye tools 并复核资源、引用、Java 清单、目录与进度写入、既有改动和版本文件摘要。

后续获准构建时在 upstream/Xunye 执行 .\gradlew.bat :app:compileAlohaDebugKotlin :app:compileAlohaDebugJavaWithJavac :app:testAlohaDebugUnitTest verifyConfigArchitecture，再执行 .\gradlew.bat :app:lintAlohaDebug 和单独的 .\gradlew.bat :app:assembleAlohaDebug，检查 APK 内容。实机验证普通网页、无图、重复/短目录、曾经适配的网站与旧缓存、上下章、阅读列表恢复、手机和平板、小说和本地漫画。既有失败单列。本轮不执行这些操作。

回退仅反向应用本次增删和配置、文档、测试的局部差异。无需恢复数据库、删除文件缓存或更改内核与签名。

## TC4 静态复查补充

首次复查发现平板切换标签或手机重建页面时会再次发出原打开请求。为满足同一 AC3，修正临时参数的有效期。附带打开时已保存的章节和页码（#chapter=N&from=I.P），只在当前进度仍匹配且目标有效时应用。TabletEmbeddedReaderHost 用原书键复用漫画阅读器，继续把完整请求传给阅读入口。补充进度改变及参数不完整的边界用例。仅在应用现有内部入口传值，无持久化格式变化。复查后重新记录并执行静态检查。

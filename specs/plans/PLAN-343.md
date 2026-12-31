# PLAN-343 资讯来源和阅读目录

Ready · 2026-12-29 · AO · [SPEC-343](../features/SPEC-343.md) · [LOG-343](../logs/LOG-343.md)

## 基线及证据

- main / 1b9ae7d，git status --short 初始 687 项，已记录初始工作区文件摘要。既有改动含 340、342 等，保留。本机 JDK 21、SDK、Gradle 缓存与主机 ADB 可用，已识别 V2157A 一台，用户稍后打开网页。LOG-341 记录 Aloha 2.9.8-beta / 340 构建通过、净读和漫画 133 项通过，搜索联想一个既有失败及全量 Lint 存量问题。342 只有静态检查。境外网络曾超时或限流，设备现场和在线源仍待验。
- 上游 app/src/main/java/io/legado/app。browser/engine/BrowserNtpNews.kt:37–80 固定五家，124–228 按来源翻页并按 flags 缓存。BrowserNtpPrefs.kt:43–60 五个默认 true 的布尔键。App.kt:417 无页面上下文的预取。ui/browser/BrowserNtpScreen.kt:331、438、484、1477、1724 控制显示与应用，当前筛选只有来源。
- BrowserSessionScreen 的净读和漫画分别取当前 DOM 后进入 WebReaderSession，afterFirstPage:55、WebPublicPages.catalog:43、verified:79、WebSerial、WebBookStore 负责发现、取回、验同书和更新，最终需由两种阅读器会话刷新。上轮脚本检查未证明手机上这些步骤都可达。

## 单一实施方案及数据合同

1. AC1–3 新增公开订阅路由，保留原五家无兴趣时的请求。稳定来源 ID，政治、财经、科技枚举，语言地区、手选状态与集合确定缓存身份。旧五键任一存在视为手选，其余旧项按原默认解释。独立兴趣集，应用时一次提交，恢复默认清手选。按界面语言选初始组，在普通主页生命周期内加载。海外按栏目使用限定 HTTPS 地址、隔离 cookie、限制资源与时长，验证域名及署名。无综合兜底，无新增权限。共用弹窗、四语资源、隐私文案及 UI 和调研说明同步。
2. AC4–5 在资讯变更完成后，先采集旧版 V2157A 调试应用前台状态与用户样本结果。逐段定位 DOM 提示、静态/动态取页、去重、校验、持久化和两阅读器 UI 问题，按实际证据最小修正、增加失败输入回归；迭代时记录诊断和复测。复用 SPEC-340 合同、公开同站校验和限制。不清旧书、进度或任何应用数据。只记录公开样本及必要状态，调试不收集个人历史、Cookie、正文或口令。
3. AC6 同步必要文案、隐私、规范和测试，持续追加日志。按第二次变更仅静态验证，不构建、安装、进位、发布、提交或完整 Lint。

## 2026-12-29 范围修订

操作者确认扩展后已先更新 SPEC-343。步骤 1 和 TC1 改为四组 20 项。沿用五家综合源，兴趣非空时只从经核对的新浪公开栏目读取同栏目报道链接。BBC 英文与卫报按有明确对应的分栏订阅，Google 和 MSN 按地区合并主题检索，MSN 必须核实域名。Yahoo 和没有匹配的源跳过。路由表决定界面提示与实际请求，限制并发和每路资源，展开兴趣时保持筛选可滚动。增加专题和来源交叉、空组合、多选、英文及繁中查询、无综合降级的回归检查。其余步骤、上级批准和限制不变。

## 2026-12-29 仅旧版复现与目录误拦

最新确认取代旧打包计划。V2157A 的现有 2.9.8-beta / 340《全职剑修》87 话目录为 6/7，三个占位标题，公开详情 116–135 话，加载更多的外层 div 在内部 button 前被误点。百度《武炼巅峰》第一章原站可见多章，读者 1/1，广告开关从关到开后目录消失，已恢复关并刷新。网站使用通用 popup 容器，静态正文无可用章节锚点。

1. AC7 复用 BrowserShieldJs 的页面内广告处理。将可能是工具的浮层和明确广告分开，识别目录、读者菜单和层级关系，防止先隐藏空载容器再也无法显示。保留 URL 拦截、明确广告和自定义隐藏，不按域名豁免。
2. AC4、5 修 WebReaderRenderService.MORE 错点与动态等待，优先真实控件，不增加页面、点击和资源上限。检查脚本加载和快照。修 WebTocDiscoverJs、WebSerial、WebPublicPages、WebReaderSession 的同站链接证据、分页、当前章和补全，未验证内容不落库。无可用公开地址保留原站，不访问私有数据。仅按故障需要调整共用入口。
3. TC6 对照 V2157A 旧包百度广告开关，node 执行生产脚本测试，覆盖目录容器、广告、外层包按钮、无网址、同站与动态页。用 python -B - 结合公开页面核对链接与范围，补 Kotlin 回归用例，复查工程资源、四语键、版本和 git diff --check。新代码不打包，手机端复测和 Kotlin 运行均留待后续授权。

### TC2 补充证据

公开的如漫画更多按钮由站点脚本绑定，站点自行提交 POST，隔离页只允许 GET。修正按钮后仍保留该限制。按原网页选章路径，在 BrowserSessionScreen、WebTocDiscoverJs、WebChapterHttpFetcher 中复用普通同标签中刚展开的章节列表。只读 DOM，最多暂存一份有界目录证据，仅在当前章确实属于该目录且同源同作品时使用。不注入桥、不拦截手势、不代理 POST、不获取站点私有接口、不借用登录。无痕关闭，离开标签即失效。直接打开单章不承诺全部补齐。用已公开的目录和按钮结构、错误来源和不同书数据验证。

## 验证及回退

- TC1（AC1–3）路由、地区、主题组合、不支持项、仿冒 MSN、署名、旧键及空选迁移、取消与恢复默认、缓存隔离和普通/无痕入口。以本地固定样本断言并尝试公开源，分别记录可达性。
- TC2（AC4–5）运行 node tools/check-web-reading.cjs，覆盖多站列表、分页与动态、同站同书，静态复查旧目录与进度。TC3（AC1–6）原 Gradle 编译、单测、打包和产物检查按最新指令暂缓，改用 Kotlin PSI 语法解析、XML 和脚本检查。
- TC4（AC4–7）adb devices -l、adb shell dumpsys package com.xunye.app.debug、adb exec-out uiautomator dump /dev/tty、adb shell input tap，只验证既有旧版。TC5（全项）git diff --check、git status --short、基线对照、四语键和文档复核，明确网络、设备、站点未验项。
- 回退按本任务文件和差异逐块还原，不覆盖旧工作区。旧键解释兼容，保留旧 APK，不降级设备或回写版本。

## 2026-12-29 后续 Debug 交付步骤

AC8、9 取代前述 TC3 暂缓部分，不恢复安装。main 1b9ae7d、git status --short 700 项，摘要已保留。旧包 2.9.8-beta / 340，SHA-256 8B3232AC90BE64E0CF282A06083208ADF7149F95683D87BC729C1794B82454B9。正式版本文件 E7446C4593373CBF0B267424B0BC74FD01A919DF171EF9CA36FD291D765C3090。已有失败见基线，当前 12 组脚本通过。JDK 21、SDK 37.0.0、Gradle 9.8.0 缓存就绪。

1. 在 upstream/Xunye 以 New-Item、Copy-Item 留存旧包与元数据到 app/build/check-343，追加日志。TC7 运行 .\gradlew.bat --offline --no-configuration-cache --max-workers=2 --console=plain :app:compileAlohaDebugKotlin :app:testAlohaDebugUnitTest --tests "*BrowserNtp*Test" --tests "*BrowserAdRulesTest" --tests "io.legado.app.browser.reader.*" --tests "*DefaultMangaReaderSessionTest" --tests "*MangaReaderInteractionTest" --tests "*MangaReaderMenuTest" --tests "*MangaSettingsMappingTest" --tests "*EyeProtectionTest" verifyConfigArchitecture --continue。编译或新增回归按错误定位，只改相关代码及测试，保留断言，重复验证。命令输出保留在诊断目录。
2. TC8 单独用上述 Gradle 前缀执行 :app:assembleAlohaDebug，无排除参数，无 Lint。成功后不重复打包。核验 output-metadata.json、aapt2 dump badging、aapt2 dump xmltree、apksigner verify --verbose --print-certs、Get-FileHash、python zipfile CRC 和关键代码。核实两份版本文件及 git diff --check。保留旧包与当前签名，不回拨版本，不安装。

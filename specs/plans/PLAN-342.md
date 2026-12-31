# PLAN-342 主页资讯与漫画阅读控件

Ready · AO · 2026-12-29 · [SPEC-342](../features/SPEC-342.md) · [LOG-342](../logs/LOG-342.md)

## 基线和边界

继承 SPEC-342 的完整复述与范围。2026-12-29 “确认，按 A 居中独立弹窗执行”，无红色事项，无需求变化。git branch --show-current 为 main，git rev-parse --short HEAD 为 1b9ae7d。git status --short 原有 667 项，已在内存留存各路径状态和哈希，含主页、偏好、渐变、测试及文档。当前待打包版本 2.9.9 / 341。上次 LOG-341 记录定向测试 1 项搜索交互失败，Lint 191 个既有错误。本次不构建、不安装，无法实际验证 Kotlin 编译、Android 交互和真机效果。沿用现有依赖和两种尺寸的 Compose 宿主，未发现本地 legado 专项技能文件，按仓库约束及组件源码执行。

以下位置相对 upstream/Xunye/app/src/main/java/io/legado/app，行号取修改前。按步骤先建立回归断言，再修改相应实现。

## 步骤与数据约定

1. TC1 / AC1。ui/browser/BrowserNtpScreen.kt:710–743 和 1394 以主页和卡片窗口坐标及实测顶栏高度为输入。删除默认底色渐变，资讯开启且可见时仅画资讯渐变。BrowserUiTokens.kt:61–67 将强度改为顶栏下沿减卡片上沿再除以 48dp，限制为 0 至 1，未定位时为 0。底部及横屏侧边 MainScreen.kt:793–823 保持原值。更新 BrowserNtpNewsScrimTest 覆盖正、反向和边界。
2. TC2 / AC2。base/BaseComposeActivity.kt:83–102 在手机独立漫画和平板宿主已统一滤色。复用 ui/book/read/EyeProtection.kt 的实际生效计算、ReadBookContract.kt:336 的状态与 sheet/EyeProtectionConfigSheet.kt:29，抽出 ReadStyleDelegate.kt:464–493 的主题映射、点按切换规则共用。ui/book/manga 下在 MangaReaderContract、MangaReaderViewModel 接入已有 ThemeSettingsGateway，初值、订阅与按字段更新均沿用原值，不写漫画独立设置。MangaReaderOverlays.kt:584–724 的底栏加眼睛图标、选中反馈和长按，MangaReaderScreen 展示共用面板。保留原有漫画调色和自动阅读暂停逻辑，不增加滤镜。测试共享开关、跟随、定时、强度和实际控件。
3. TC3 / AC3。MangaReaderOverlays.kt:234–250、317–407 统一为单个刷新控制，复用 MangaReaderViewModel.kt:173 当前章重试。去掉 MangaSettingsPanel.kt:664、MangaReaderSheets.kt:38 及对应界面状态、事件、冗余菜单和引用。保留底层旧配置字段和所有图片操作。核对两种历史偏好以及刷新事件的唯一性。
4. TC4 / AC4。BrowserNtpScreen.kt:323、427–518、1417、1539、1807 处将贴底菜单替换为项目 AppAlertDialog 的居中可滚动多选窗口，提交前保持独立草稿。BrowserNtpPrefs.kt:43–66 沿用原五个键和默认全选，以 BrowserNtpNews.SourceFlags 一次读取与一次编辑保存，BrowserNtpNews.kt:97 的启动预取走同一入口。仅对改变后的已应用组合加载，取消或丢弃旧刷新、翻页任务的迟到结果，保留总开关、无痕、滚动记忆及原缓存策略。全不选不发请求，给出可恢复的空态。补交互与偏好回归用例。
5. TC5 / AC5。依据平台公开说明、条款及只读 RSS 抽查，在 docs 下整理海外与分类调研，区分供稿和取用、栏目与客户端过滤、地区与语言、联网限制。只交付建议，不引入新联网、密钥或数据存储。
6. TC6 / AC6。同步 docs/UI设计文档.md，新增文案落在 values、values-zh、values-zh-rTW、values-zh-rHK 的 strings_x_browser_a.xml 等对应资源，尽量复用现有文案。保留签名、版本、内核、宪章、检查基线与无关改动。

## 验证与回退

实施后先建 Log 再核验并回填。git diff --check，使用 python -B - 解析资源、核对全部变更的哈希差异、静态引用、状态和边界条件。若缓存工具可用，使用本地 Kotlin PSI 仅解析语法，不编译。已在调研时用官方网页及 curl.exe 只读 GET 比对公开栏目，分列返回、限流和超时。仅静态核对新增测试，不启动 Gradle、Lint 或设备。

待以后获准构建时执行 Aloha Debug 定向测试，覆盖渐变、资讯来源弹窗、护眼与漫画菜单及设置。手机和平板人工验证滚动、旋转、深浅色、玻璃、无痕、弱网和筛选返回，检查漫画顶栏、底栏及与净读联动。按本次差异逐块撤回，不还原原有改动，偏好键和格式向旧版本兼容。

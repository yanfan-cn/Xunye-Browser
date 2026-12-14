# PLAN-323：彻底移除书源功能

对应 Spec：[`../features/SPEC-323.md`](../features/SPEC-323.md)

## 1. 现状证据

- 基线：`main` @ `a923be0`，工作区干净；`version.properties` 2.8.8 / code 330，`version-release.properties` 1.5 / 14。
- 书源引用：150 个 Kotlin 文件；可整块删除 81 个文件约 18,800 行；release 1.4 中 810 个书源类 = 715,680 B dex 代码。
- 不依赖书源的主路径：浏览器小说/漫画（`WebArticleBookFactory`、`WebMangaBookFactory`、`WebChapterHttpFetcher`）、本地书（`LocalBook`/`EpubFile`/`MobiFile`）、封面网页提取（`WebArticleExtractJs`、`WebMangaImageFilter.pickCoverUrl`）、封面规则（`BookCover.searchCover`）。
- 依赖书源必须一起删：书源管理/编辑/调试/搜索/换源/校验/登录/变量、`WebBook`、`BookSource` 数据层、搜索/发现/首页模块、缓存与书架管理中的缓存/批量换源、备份书源项、Web 书源页与 API、书源深链与文件识别。
- 数据库：Room v107，`book_sources`、`book_sources_part`、`searchBooks`；本任务不删表不删数据，只升版。

## 2. 方案（唯一方案）

按“数据保留、代码清空、入口移除、非书源功能不动”的边界分五步：

1. 删除书源专属代码与资源（UI、数据、引擎、服务、API、Web 页面、资产、字符串）；
2. 拆除共享文件中的书源分支，保证本地书/网页书/RSS/TTS/备份/Web 服务仍可编译运行；
3. 数据库升到 108，新增空迁移，保留 `book_sources`、`book_sources_part`、`searchBooks` 原表；
4. 旧书源书降级：保留书籍与缓存，打开时提示已移除书源，不崩溃；
5. 构建 Aloha debug，记录体积、测试与未验证项。

## 3. 数据合同

- 输入：既有数据库（v107 及更旧）与用户文件（书籍缓存、备份）。
- 输出：v108 数据库，表结构与数据不减少；`book_sources`/`book_sources_part`/`searchBooks` 原样保留但代码不再访问。
- 迁移：`MIGRATION_107_108` 为空操作；不执行 DROP/ALTER/DELETE。
- 旧书源书：`books` 行保留（含 `origin`/`originName`）；`bookSource` 解析结果为空；正文读取优先缓存，缓存缺失时显示“加载正文失败 / 本版本已移除书源”。
- 兼容：`browsesth://web-novel`、`browsesth://web-manga`、`loc_book` 等伪来源逻辑不变。

## 4. 改动范围

> 实施偏差（2026-12-14，详见 LOG-323 §5）：为“不删数据、零迁移风险”，`BookSource`/`BookSourcePart`/`SearchBook` 实体与 DAO 保留、数据库版本不变；为修复本机 Glide KSP 与 KSP2 的全量构建冲突，移除了无代码引用的 `glide-svg`/`glide-okhttp`/`glide-recyclerview` 依赖；`assets/web/vue` 旧构建产物因 pnpm 构建脚本审批受限未重建。

删除（整块）：

- `ui/book/source/**`、`ui/book/search/**`、`ui/book/changesource/**`、`ui/main/explore/**`、`ui/main/homepage/**`、`ui/widget/components/changeSource/**`、`ui/book/conflict/**`、`ui/association/AddToBookshelfDialog.kt`、`ui/book/changecover/ChangeCoverViewModel.kt`
- `model/webBook/**`、`model/Debug.kt`、`model/cache/**` 与 `CacheBookService`、`BookSourceCheckService`、`api/controller/BookSourceController.kt`、`web/socket/BookSourceDebugWebSocket.kt`
- `data/entities/BookSource.kt`、`BookSourcePart.kt`、`SearchBook.kt`、`data/dao/BookSourceDao.kt`、`SearchBookDao.kt`、`data/repository/{BookSource*,SearchRepository,ExploreRepository,ChangeSource*,CheckSource*}`、`domain/gateway/{BookSearch,BookSource*,ChangeSource*,CheckSource*,ExploreBooks}*`、`domain/usecase/{SearchBooks,ChangeBookSource,ChangeSourceSearch,ExploreBooks,ExploreKindUi,AddBook,ImportBookshelf,BookSourceCheck*,ResolveBookshelfConflict,FindBookshelfConflict,RefreshToc,GetChapterContent,BookMigration}*`
- `assets/defaultData/bookSources.json`、`assets/web/help/md/SourceMBookHelp.md`、`modules/web/src/{views/SourceEditor.vue,pages/source/**,router/sourceRouter.ts,components/Source*,config/*Source*,store/sourceStore.ts,utils/souce.ts}` 及其构建产物中的书源入口。

修改（共享文件）：

- `AppDatabase`/`DatabaseMigrations`/`di/*Module`：去实体与绑定、v108 空迁移。
- `MainNavKey/NavGraph/Navigator/MainIntent/MainActivity/MainScreen`：去书源/搜索/发现路由与入口；分享搜索改浏览器。
- `BookshelfScreen/ViewModel`：去搜索跳转、添加网址、导入书架、更新目录/下拉刷新、书架管理中的缓存与批量换源；保留筛选、分组、多选删除、导出。
- `BookInfoViewModel/Screen/Sheets`：去换源/登录/变量/购买/日志/目录地址/刷新详情/书源行；旧书源书提示。
- `ReadBook*`/`ReadBookScreen`/`ReaderBookSheet`/`ReaderMoreActionsSheet`/`ReadConfig*`：去书源下拉、换源、自动换源、刷新章节菜单；旧书源书提示。
- `MangaReader*`：去换源；旧书源漫画提示。
- `ChangeCoverSheet`：去书源搜索，保留网页封面/内置/相册/自定义。
- `Backup/Restore/BackupConfig/ImportOldData/FileAssociation/OnLineImport`：去书源项与分支。
- `KtorServer` 与 `modules/web`：去书源 API/页面；保留书架/RSS/传书。
- `SourceLogin*`：保留 RSS 登录，删除 BookSource 类型使用。
- 四语 `strings*.xml`、`arrays.xml`：删除书源专属键；保留共享键。
- `docs/产品与开发决策基线.md`、`docs/UI设计文档.md`：同步“已删除”事实。

## 5. 执行步骤

1. 记录基线（分支、HEAD、git status、现有 APK 体积）。
2. 删除上述专属文件与 Web 书源页；删除书源资产。
3. 改数据层/DI/导航/路由，补 v108 空迁移。
4. 改书架/详情/阅读器/漫画/封面/备份/导入导出/分享/Web 服务，保证非书源路径可编译。
5. 删除四语书源字符串与无用资源；同步文档。
6. `:app:compileAlohaDebugKotlin` 循环修复至通过。
7. `testAlohaDebugUnitTest`（或最小相关集）、`git diff --check`。
8. `assembleAlohaDebug`，记录 APK 路径、字节数、SHA-256 与前后差异。
9. 回填 LOG-323，列出未验证项（真机、release 体积）。

## 6. 验证命令

```powershell
git status --short
.\gradlew.bat :app:compileAlohaDebugKotlin
.\gradlew.bat :app:testAlohaDebugUnitTest --continue
git diff --check
.\gradlew.bat :app:assembleAlohaDebug
```

APK 体积对比：

```powershell
Get-Item upstream\Xunye\app\build\outputs\apk\aloha\debug\巡页2.8.7-beta.apk,<新包> | Select-Object Name,Length
```

## 7. 回退

- 代码回退：`git revert` 本次提交或恢复删除文件。
- 数据：本任务不改表、不删数据，升级后可用旧版本直接覆盖安装（同签名同包名）。
- 若构建失败且无法在范围内修复：保留已删除文件清单，回退到 `a923be0`，在 LOG 记录失败原因。

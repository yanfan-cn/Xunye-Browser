# PLAN-333 巡页工程修复

关联 SPEC-333。2026-12-26，main 1b9ae7d，git status -sb 干净。只有根和 upstream/Xunye 的 AGENTS.md，子工程描述中的旧 App 任务、包名以 SPEC-326 和决策基线为准。子工程引用的 Compose review skill 本地缺失，按仓库边界和已有代码审查。JDK21，SDK37，Debug 2.9.6-beta/338，Release 1.6/15，wrapper 与根同哈希，两份 AAR 本机有、Git 无。前次只读 JUnitCore 53 项失败 6，LOG-323 全量 35 失败；Lint XML 881 解析失败。上次内存实证退出无痕转普通、清历史仍可继续。无真机、真实云盘测试授权。

## 顺序、合同和回退

0. 在 upstream/Xunye 运行 Aloha 全量基线并记录失败分组。先复现或追溯错误分支，按切片补测试和实施。使用现有 Gradle 缓存，必要时改用本机具备依赖的缓存和离线构建，标准输出写入忽略目录。
1. TC1/2 标签管理器用独立标签身份进无痕，主页确认框与四语资源，B 复用关闭逻辑，确认时清掉全部无痕会话、保留普通列表并选空主页。Holder、持久化、历史与地址记录按真实会话判断；导航和预览拒绝无痕写入、恢复。历史时间戳包含下界，清继续浏览记录和已显示提示；只用浏览引擎缓存 API 或明确的缓存目录，避免遍历资料目录，后台 I/O、主线程内核操作，失败向上传递。
2. TC3 备份目标 local/webdav/both，按选项串行写入，临时文件及可恢复替换，同名写失败保留旧包，网络检查和失败传播，成功后再更新时间，本地不上传。正常备份配置、旧数据导入/恢复和 Vue 源码及打包资产移除书源，保留 DB 表与 RSS 等功能。验证异常与选项，测试用内存或临时目录。
3. TC4 网页小说从 BookHelp 缓存未命中时复用 WebChapterHttpFetcher，普通及挂起路径一致，按书/章绑定异步结果、区分失败与旧书源提示。覆盖含图、缓存及非网页分流。
4. TC5 同一保留会话重新绑定当前 UI 回调，解绑防误清，页面完成时按最新宿主注入，拆分 BrowserSessionScreen 中界面组件、页面及会话职责。保持布局与动画；测试挂载、重挂、导航、释放和菜单。
5. TC6 使用仓库已有 Wrapper 和固定来源与哈希的依赖准备机制，补 README 与必要构建入口校正；构建逻辑按任务和产物元数据定位，安全复制，构建成功后单次原子更新版本，失败不改。保持签名。测试干净检出准备、版本失败和成功、其他变体隔离。
6. TC7 逐类修复全量断言与实现、Android 测试环境、损坏基线以及本次发现的阻塞检查的存量错误。禁止跳过失败、弱化断言、批量隐藏 Lint 项。补验证脚本或夹具、同步直接受影响文档。持续记录 LOG-333。回退限各步骤新增与修改的文件，保留旧数据格式、无迁移；不改宪章、既有签名与发布产物。

## 验证

- 在 upstream/Xunye 用 .\gradlew.bat :app:testAlohaDebugUnitTest --continue --no-configuration-cache --max-workers=2 --console=plain，按需先 --tests 定向，再全量，解析 XML；.\gradlew.bat :app:compileAlohaDebugKotlin :app:lintAlohaDebug verifyConfigArchitecture --continue --no-configuration-cache，分开运行亦可。
- pnpm --dir modules/web install --frozen-lockfile --ignore-scripts，pnpm --dir modules/web build 或等价 type-check/build-only；比对 dist 后同步 assets/web/vue。检查书源路由、RSS、静态页面和压缩包内容。工具类脚本与语言资源检查按实际入口执行。
- .\gradlew.bat :app:assembleAlohaDebug --dry-run --no-configuration-cache、故意无效任务组合及 .\gradlew.bat :app:assembleAlohaDebug --no-configuration-cache 核对进位，Get-FileHash、apksigner verify、aapt 或打包元数据核查；git diff --check、git status。用临时目录模拟依赖准备和目标冲突。仅对 Aloha 运行构建。真机、线上云盘、Release 与 systemWv 未运行如实标明。

# PLAN-344 手机主页、平板漫画和 Aloha Release

Ready · 2026-12-30 · AO · [SPEC-344](../features/SPEC-344.md) · [LOG-344](../logs/LOG-344.md)

## 基线

沿用 SPEC-344 最终复述与确认，无其他变更。git branch --show-current 为 main，git rev-parse --short HEAD 为 1b9ae7d，git status --short 初始 700 项，已在内存保留状态和摘要。LOG-343 上轮定向 188 项通过，LOG-341 的搜索交互测试和全量 Lint 有既有失败，不将二者计为已通过。本机 JDK 21、Gradle Wrapper、SDK build-tools 37.0.0 可用。Release 1.6/15，Debug 3.0.0/342。配置无生产签名属性，现存 1.5 为单个 Android Debug 证书的 v2 签名包。本轮按 A 本地构建，不操作设备。以下 Kotlin 行号为 upstream/Xunye/app/src/main/java/io/legado/app 修改前的位置。

## 实施步骤

1. TC1 / AC1。ui/main/home/BrowserHomeTabScreen.kt:451,760 已区分平板与手机。ui/browser/BrowserNtpScreen.kt:328,640–668,815,1321 以当前方向、平板布局及有效资讯可见性共同控制绘制和卡片定位。保留 BrowserUiTokens 的 48dp 公式，切换时失效旧坐标。ui/main/MainScreen.kt:787–828 删除侧边渐变，只让竖屏绘制原底栏遮罩。补布局组合和往返边界测试。
2. TC2 / AC2。BrowserNtpScreen.kt:551–583 将浅色图标意图作为浅背景传入，base/StatusBarAppearance.kt:78 属于 BaseActivity 的窗口，主窗口实际继承 BaseComposeActivity.kt:139–152。改为手机竖屏可见主页随分页生命周期在 MainActivity 当前窗口设置系统栏，离开时交回主题，避免搜索、标签、网页及其他页面受影响。结合现有壁纸色板、图片加载结果顶部小范围亮度、壁纸遮色与资讯渐显，重用对比度计算，不新增请求、缓存或屏幕截图。覆盖深浅、无图、滚动、旋转和恢复。沿用显示偏好。
3. TC3 / AC3。BrowserHomeTabScreen.kt:231–238,309–323 将漫画固定隐藏顶栏的判断与小说偏好分离，联动可见性与占位。TabletBrowserChrome.kt:201 与 TabletEmbeddedReaderHost.kt:44 已标记平板宿主并预留状态栏，ui/book/manga/MangaReaderOverlays.kt:185–217,348–359 只补未消费安全区，独立宿主自己适配。底栏用父级分配宽度，保留居中及底部安全边距，平板不重复扣水平内边距。以实际生产逻辑替代旧的自证式判断，补宿主、宽度和菜单回归。
4. TC4 / AC4。ui/config/browserConfig/BrowserConfigScreen.kt:214–220 省去可空 description，四套 strings_x_settings.xml:24 移除旧说明，核对标题和绑定。同步 docs/UI设计文档.md。以上先补对应回归再修改，尽量保留原行尾和差异。
5. TC5 / AC5。先建 Log，后执行下列验证。在 app/build/check-344 留存 1.5 副本、原输出信息、执行日志和必要报告。失败先定位，仅处理本轮问题与构建阻塞，不降低检查。若离线确有缺件，改用同一命令去掉 --offline 拉取原依赖。

## 验证和回退

工作目录 upstream/Xunye，代码以定向 Debug 测试编译和 Release 实际编译做类型检查，无独立完整 Lint，保留正式构建自身检查。测试变体不打包。静态执行 python -B - 解析资源、引用、版本与包内容，git diff --check，对照初始清单。执行命令如下。

```powershell
.\gradlew.bat --offline --no-configuration-cache --max-workers=2 --console=plain :app:testAlohaDebugUnitTest --tests "*BrowserNtp*Test" --tests "*TabletBrowserLayoutTest" --tests "*TabletReaderChromeVisibilityTest" --tests "*TabletStatusBarInsetPolicyTest" --tests "*NtpWallpaper*Test" --tests "*MangaReaderMenuTest" --tests "*MangaReaderInteractionTest" --tests "*MangaSettingsMappingTest" --tests "*BrowserSearchSuggestTest" --tests "*BrowserOmniboxSuggestTest" --tests "*BrowserChromePrefsFormFactorTest" verifyConfigArchitecture --continue
.\gradlew.bat --offline --no-configuration-cache --max-workers=2 --console=plain :app:assembleAlohaRelease
```

不排除任务。核对 output-metadata.json 和自动进位。对未签名原包及单独签名的本地副本用 aapt2 dump badging、zipalign -c -p 4、Get-FileHash -Algorithm SHA256、Python zipfile.testzip 检查。以 apksigner sign --ks <本机默认调试库> --out <测试副本> <未签名包> 本地签名，通过 apksigner verify --verbose --print-certs 对比 1.5，证书不一致不交付为覆盖包。保留 1.5。不得记录密钥内容。

本轮不运行 adb、不安装。待设备验收时，手机竖屏切换深浅壁纸、关闭状态栏及资讯、滑入滑出资讯、切到网页或其他分页、旋转检查顶栏与侧栏。平板横竖屏打开漫画，显示/收起菜单，检查两种底栏及设置宽度、状态栏间距、退出恢复和小说独立全屏偏好。回退限本轮增量，保留无关改动及旧 APK，不手工重置版本、不提交。

## TC6、TC7 / AC6、AC7 追加同版 systemWv · 2026-12-30 · Ready

已按 SPEC-344 追加范围确认。本次基线 main / 1b9ae7d，git status --short 709 项，留存路径与摘要。Aloha 上轮定向 116 项通过，尚未验证本次 systemWv。app/build.gradle.kts:49–82、205–212、432–510 按显式任务读正式版本、附加 -systemwv、成功只拷贝目标变体并推进。当前 1.7/16，Debug 3.0.0/342。按 SPEC-326、LOG-332 和当前授权只补系统版。上游旧说明的 app 变体与包名已过期，使用实际 Gradle 配置。

1. 在 upstream/Xunye/app/build/check-344/systemwv 保存旧版 1.5 systemWv、旧构建原件、元数据与版本文件。核对旧签名及 Aloha 文件摘要，确认无同名新包。创建追加日志。
2. TC6 临时只将 app/version-release.properties 调至 1.6/15。执行 `.\gradlew.bat --offline --no-configuration-cache --max-workers=2 --console=plain :app:assembleSystemWvRelease`，含 Release 实际编译、R8、lintVital、打包。若离线缺件则使用原依赖联网重试。失败或成功均核对版本后按备份恢复原 1.7/16 文件，保留 1.5 命名包，不覆盖外部修改。若有本变体编译阻塞，先定位并按范围处理。无源码变更不额外跑单测、全量 Lint 或重建 Aloha。
3. TC7 以 output-metadata.json、aapt2 dump badging / xmltree、zipalign -c -p 4、python -B - 的 ZIP CRC 与逐项 SHA-256 检查系统版渠道、版本、ABI、最低系统及签名前后内容。以 apksigner sign --ks <本机调试库> --out <本地测试包> <未签名原包> 单独签名，apksigner verify --verbose --print-certs 核验 v2 和新旧证书。Get-FileHash 对比既有文件与版本，git diff --check 并对比原工作区。仅本地交付，无真机运行或覆盖安装验收。

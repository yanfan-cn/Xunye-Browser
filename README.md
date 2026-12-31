# 巡页Xunye

<p align="center">
  <img src="docs/readme-shots/xunye.png" alt="巡页Xunye 应用图标" width="160" />
</p>

<p align="center">
  <b>简体中文</b> | <a href="README.zh-TW.md">繁體中文</a> | <a href="README.en.md">English</a>
</p>

巡页是Android **浏览器 + 阅读器**：在应用内打开网页，一键净读去噪后的小说正文、图文或漫画，嗅探到视频时用净视原生播放；并支持网页/净读翻译与可配置的 AI 助手。书签、历史、下载与阅读列表默认留在本机，可选 WebDAV/本地备份。

- **ABI**：仅 arm64-v8a
- **系统要求**
  - **Aloha 版**（捆绑 Chromium 150）：**Android 10+**（API 29）。
  - **systemWv版**（使用系统 WebView）：**Android 8+**。体积更小，无捆绑 Chromium，部分功能取决于系统Webview版本是否支持。
  - **systemWv 版运行在 Android 8 上的限制：本地翻译引擎Bergamot需要 Android 9+**，设置中会隐藏该选项并改为在线翻译。
- **版本**：Debug 见 `upstream/Xunye/app/version.properties`；Release 见 `version-release.properties`。最新正式版为 **1.4**，可在 [Releases](https://github.com/yanfan-cn/xunye/releases) 下载APK。

## 实机截图

### 手机

| 主页浅色 | 主页深色 |
| --- | --- |
| ![主页浅色](docs/readme-shots/phone/home-light.jpg) | ![主页深色](docs/readme-shots/phone/home-dark.jpg) |

| 网页浏览 | 标签页 | 收藏 |
| --- | --- | --- |
| ![网页浏览](docs/readme-shots/phone/browsing.jpg) | ![标签页](docs/readme-shots/phone/tabs.jpg) | ![收藏](docs/readme-shots/phone/bookmarks.jpg) |

| 工具箱 | 阅读列表 | 阅读记录 |
| --- | --- | --- |
| ![工具箱](docs/readme-shots/phone/toolbox.jpg) | ![阅读列表](docs/readme-shots/phone/reading-list.jpg) | ![阅读记录](docs/readme-shots/phone/reading-history.jpg) |

| 净读竖屏滚动 | 净读设置 | 净读更多设置 |
| --- | --- | --- |
| ![净读竖屏滚动](docs/readme-shots/phone/jingdu-scroll.jpg) | ![净读设置](docs/readme-shots/phone/jingdu-settings.jpg) | ![净读更多设置](docs/readme-shots/phone/jingdu-more-settings.jpg) |

| 净视横屏播放 |
| --- |
| ![净视横屏播放](docs/readme-shots/phone/jingshi-landscape.jpg) |

### 平板电脑

| 横屏浅色 | 横屏深色 |
| --- | --- |
| ![横屏浅色模式](docs/readme-shots/tablet/landscape-light.jpg) | ![横屏深色模式](docs/readme-shots/tablet/landscape-dark.jpg) |

| 净读横屏双栏 | 阅读列表 |
| --- | --- |
| ![净读横屏双栏](docs/readme-shots/tablet/jingdu-landscape-dual.jpg) | ![阅读列表](docs/readme-shots/tablet/reading-list.jpg) |

| 工具箱 | 听书播放器 | 设置页 |
| --- | --- | --- |
| ![工具箱](docs/readme-shots/tablet/toolbox.jpg) | ![听书播放器](docs/readme-shots/tablet/tts-player.jpg) | ![设置页](docs/readme-shots/tablet/settings.jpg) |

## 技术底座

| 能力 | 技术来源 |
| --- | --- |
| 净读 | 基于 **Legado with MD3** 开发。网页抽取后进入其原生小说 / 漫画阅读器。 |
| 净视 | 基于 **ExoMedia**（Media3）开发的原生播放。 |
| Aloha 版（推荐） | 源自 **Aloha Core**（捆绑 Chromium）；需 **Android 10+**。 |
| systemWv版 | `systemWv` flavor 走系统 WebView。
| 翻译 | 默认本机 **Bergamot**（Foxlet）；可选 Google 或应用内已配置 AI。 |
| AI 助手 | 用户自备 API / 模型配置；对话与书架、目录、笔记等本地能力衔接。 |

## 主要功能

### 浏览器

- 多标签，可恢复上次浏览的页面。新标签页提供搜索与地址、快捷书签，也可放阅读列表卡片和壁纸。
- 书签、历史、下载；用户代理可在手机与电脑之间切换；支持 Force Dark、护眼、无痕、页内查找和字体缩放。
- 净化包括内置广告规则拦截、阻止弹窗、可选阻止唤起其它应用，以及点选屏蔽。请求拦截和净读的正文抽取是两层能力。
- 桌面快捷方式：收藏、新建标签、扫一扫、阅读列表。
  
### 净读

智能识别正文，滤除广告、弹窗、导航与无关模块，进入沉浸式阅读器。

- 三种模式：文本、图文混合、图片（漫画）。
- 短按进入净读并自动判断模式；长按可选手动模式、极致净化等。
- 可设为手动、自动识别，或按站点自动进入。无痕浏览不会自动进入净读。
- 字号、字体、行距、背景、翻页方式与护眼主题都可调，进度自动记住。
- 读过的内容进入阅读列表，支持封面、分组与本地导入。
- 双击图片可全屏查看：支持双指缩放；可打开「全部照片」浏览本页缩略图。

### 朗读（净读内才能启用）
- 系统与在线音色，支持多角色朗读；语速、停顿、定时都可调。
- 朗读胶囊可在应用内悬浮，授权后还能显示在桌面和其他应用上。
- 锁屏、切后台继续播放。

### 净视

嗅探到可播放的视频之后，用原生播放器观看。入口是**净视胶囊**，可以收成悬浮球。

- 支持全屏、画中画、倍速、手势、DLNA 投屏和下载；站点提供多档清晰度时可以切换。
- 净读正文里的视频缩略图可以一键进入净视。
- 「听视频」：锁屏或切到其他应用后继续听声音。
- 加密、需要鉴权，或只锁在网页播放器里的流，不一定能被嗅探到。效果因站点而异。

### 网页净化
- 广告拦截、弹窗拦截、阻止网页随意跳转或唤起其他应用。
- 首创多选屏蔽广告，一次选择适用于相同域名下其他网页。

### 专为平板大屏适配 
- 媲美桌面端浏览器的操作体验。
- 朗读播放器左封面、右正文，边听边看。
- 设置页左右双栏：左侧选分类，右侧直接调，少走回头路。
- 平板横屏净读默认双页排版，接近纸质书；每个标签独立记住自己的阅读进度，可选净读模式下保留浏览器顶栏，方便切换网页。
- 折叠屏展开自动切换平板布局、合上回到手机布局，网页会话不丢失。

### 翻译与 AI 助手
- 网页内一键翻译/还原 
- 净读全文翻译，外文长篇也能顺畅读 
- 默认本机翻译引擎，也可切换在线引擎或自己配置的 AI 
- AI 助手可查阅读列表、看目录、读已缓存章节，总结章节、梳理人物关系与世界观，搜索笔记与书签 • 也能续写、改写、润色；支持联网搜索与一般问答。
注：模型与密钥由用户自行配置

### 阅读列表与本地数据

阅读列表、阅读界面设置、备份与恢复都在本机完成。可以备份至本地/WebDAV，也可以选用局域网 Web 服务。

## 本机构建与安装（Windows）

在仓库根目录打开 PowerShell。使用 JDK 21、Android SDK 37，将 ANDROID_HOME 指向本机 SDK。Gradle Wrapper 随仓库提供，首次运行需联网下载 Gradle 和 Maven 依赖。

```powershell
Set-Location .\upstream\Xunye
.\tools\prepare-android.ps1
.\gradlew.bat :app:assembleAlohaDebug
```

准备脚本下载并校验 [Aloha Core 150.0.7871.46](https://github.com/AlohaBrowser/aloha-core/releases/tag/aloha-core-150.0.7871.46) 和 [Foxlet 0.5.0](https://github.com/yinvoke/foxlet-translate/releases/tag/v0.5.0)。已有这两个 AAR 时可用 `.\tools\prepare-android.ps1 -FromDirectory D:\android-libs` 离线复制。已有文件校验失败时脚本会停止，保留原件。遇到 KSP `different roots` 错误时将 GRADLE_USER_HOME 设在与工程相同的盘符。

请明确指定需要的 assemble 变体。构建成功后，在对应的 `app/build/outputs/apk/` 子目录生成带版本名的 APK，并更新下一次使用的版本。同名内容冲突会停止，未签包单独标为 `-unsigned`。

- 默认产品（Aloha / Chromium）：`assembleAlohaDebug` 或 `assembleAlohaRelease`（需 **Android 10+**）。**日常默认只编译、验证和构建这一版。** 操作者明确要求时才编译、验证或打包 systemWv。
- 无 Aloha 正式版（系统 WebView）：按需构建 `assembleSystemWvDebug` / `assembleSystemWvRelease`（**Android 8+**；Android 8 上禁用 Bergamot，翻译会回退在线）；仅在明确需要时构建，但每次改动都要保证 `compileSystemWvDebugKotlin` 通过。
- 
## 下载

从 [Releases](https://github.com/yanfan-cn/xunye/releases) 下载（仅 arm64-v8a，两包同版本号、同签名）：

- [`xunye-1.4.apk`](https://github.com/yanfan-cn/xunye/releases/download/v1.4/xunye-1.4.apk)（Aloha，约 143 MB）
- [`xunye-1.4-systemwv.apk`](https://github.com/yanfan-cn/xunye/releases/download/v1.4/xunye-1.4-systemwv.apk)（systemWv，约 36 MB）

## 开源许可

整体遵循 **GNU GPL-3.0**（及上游项目要求）。发行物另含 Chromium 等第三方组件，各按其自身许可证提供。详见应用内「开源许可」与 `upstream/Xunye/app/src/main/assets/LICENSE.md`。

## 免责声明（摘要）

巡页提供本地浏览与阅读辅助能力，不运营第三方内容库，也不替用户托管网页内容。用户自行访问的网站由用户设备直接发起网络请求；请遵守当地法律法规与站点服务条款。完整条款见应用内「用户隐私与协议」「免责声明」（`privacyPolicy.md` / `disclaimer.md`）。

## 开发文档入口

| 文档 | 说明 |
| --- | --- |
| [`specs/CONSTITUTION.md`](specs/CONSTITUTION.md) | 开发宪章（不可由 Agent 自行修改） |
| [`AGENTS.md`](AGENTS.md) | Agent 开工入口 |
| [`docs/产品与开发决策基线.md`](docs/产品与开发决策基线.md) | 产品与技术决策基线 |
| [`specs/AO_README.md`](specs/AO_README.md) | Spec / Plan / Log 流程说明 |
| [`docs/会话状态交接.md`](docs/会话状态交接.md) | 跨会话状态交接 |

### 开发流程

```text
复述确认 → SPEC-XXX → PLAN-XXX → 实施 → LOG-XXX → 验证交付
```

功能三件套同号：`specs/features/SPEC-XXX.md`、`specs/plans/PLAN-XXX.md`、`specs/logs/LOG-XXX.md`。

## 状态

产品代码在 `upstream/Xunye` 持续迭代；需求与验收以 `specs/` 与 `docs/` 为准。

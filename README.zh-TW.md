# 巡頁Xunye

<p align="center">
  <img src="docs/readme-shots/xunye.png" alt="巡頁Xunye 應用圖示" width="160" />
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <b>繁體中文</b> | <a href="README.en.md">English</a>
</p>

巡頁是Android **瀏覽器 + 閱讀器**：在應用內開啟網頁，一鍵淨讀去噪後的小說正文、圖文或漫畫，嗅探到影片時用淨視原生播放；並支援網頁/淨讀翻譯與可配置的 AI 助手。書籤、歷史、下載與閱讀列表預設留在本機，可選 WebDAV/本地備份。

- **ABI**：僅 arm64-v8a
- **系統要求**
  - **Aloha 版**（捆綁 Chromium 150）：**Android 10+**（API 29）。
  - **systemWv版**（使用系統 WebView）：**Android 8+**。體積更小，無捆綁 Chromium，部分功能取決於系統Webview版本是否支援。
  - **systemWv 版執行於 Android 8 上的限制：本地翻譯引擎Bergamot需要 Android 9+**，設定中會隱藏該選項並改為線上翻譯。
- **版本**：Debug 見 `upstream/Xunye/app/version.properties`；Release 見 `version-release.properties`。最新正式版為 **1.4**，可在 [Releases](https://github.com/yanfan-cn/xunye/releases) 下載APK。

## 實機截圖

### 手機

| 主頁淺色 | 主頁深色 |
| --- | --- |
| ![主頁淺色](docs/readme-shots/phone/home-light.jpg) | ![主頁深色](docs/readme-shots/phone/home-dark.jpg) |

| 網頁瀏覽 | 分頁 | 收藏 |
| --- | --- | --- |
| ![網頁瀏覽](docs/readme-shots/phone/browsing.jpg) | ![分頁](docs/readme-shots/phone/tabs.jpg) | ![收藏](docs/readme-shots/phone/bookmarks.jpg) |

| 工具箱 | 閱讀列表 | 閱讀記錄 |
| --- | --- | --- |
| ![工具箱](docs/readme-shots/phone/toolbox.jpg) | ![閱讀列表](docs/readme-shots/phone/reading-list.jpg) | ![閱讀記錄](docs/readme-shots/phone/reading-history.jpg) |

| 淨讀直向捲動 | 淨讀設定 | 淨讀更多設定 |
| --- | --- | --- |
| ![淨讀直向捲動](docs/readme-shots/phone/jingdu-scroll.jpg) | ![淨讀設定](docs/readme-shots/phone/jingdu-settings.jpg) | ![淨讀更多設定](docs/readme-shots/phone/jingdu-more-settings.jpg) |

| 淨視橫向播放 |
| --- |
| ![淨視橫向播放](docs/readme-shots/phone/jingshi-landscape.jpg) |

### 平板電腦

| 橫向淺色 | 橫向深色 |
| --- | --- |
| ![橫向淺色模式](docs/readme-shots/tablet/landscape-light.jpg) | ![橫向深色模式](docs/readme-shots/tablet/landscape-dark.jpg) |

| 淨讀橫向雙欄 | 閱讀列表 |
| --- | --- |
| ![淨讀橫向雙欄](docs/readme-shots/tablet/jingdu-landscape-dual.jpg) | ![閱讀列表](docs/readme-shots/tablet/reading-list.jpg) |

| 工具箱 | 聽書播放器 | 設定頁 |
| --- | --- | --- |
| ![工具箱](docs/readme-shots/tablet/toolbox.jpg) | ![聽書播放器](docs/readme-shots/tablet/tts-player.jpg) | ![設定頁](docs/readme-shots/tablet/settings.jpg) |

## 技術底座

| 能力 | 技術來源 |
| --- | --- |
| 淨讀 | 基於 **Legado with MD3** 開發。網頁抽取後進入其原生小說 / 漫畫閱讀器。 |
| 淨視 | 基於 **ExoMedia**（Media3）開發的原生播放。 |
| Aloha 版（推薦） | 源自 **Aloha Core**（捆綁 Chromium）；需 **Android 10+**。 |
| systemWv版 | `systemWv` flavor 走系統 WebView。
| 翻譯 | 預設本機 **Bergamot**（Foxlet）；可選 Google 或應用內已配置 AI。 |
| AI 助手 | 使用者自備 API / 模型配置；對話與書架、目錄、筆記等本地能力銜接。 |

## 主要功能

### 瀏覽器

- 多分頁，可恢復上次瀏覽的頁面。新分頁提供搜尋與地址、快捷書籤，也可放閱讀列表卡片和桌布。
- 書籤、歷史、下載；使用者代理可在手機與電腦之間切換；支援 Force Dark、護眼、無痕、頁內尋找和字型縮放。
- 淨化包括內建廣告規則攔截、阻止彈窗、可選阻止喚起其它應用，以及點選遮蔽。請求攔截和淨讀的正文抽取是兩層能力。
- 桌面快捷方式：收藏、新建分頁、掃一掃、閱讀列表。
  
### 淨讀

智慧識別正文，濾除廣告、彈窗、導航與無關模組，進入沉浸式閱讀器。

- 三種模式：文字、圖文混合、圖片（漫畫）。
- 短按進入淨讀並自動判斷模式；長按可選手動模式、極致淨化等。
- 可設為手動、自動識別，或按站點自動進入。無痕瀏覽不會自動進入淨讀。
- 字級、字型、行距、背景、翻頁方式與護眼主題都可調，進度自動記住。
- 讀過的內容進入閱讀列表，支援封面、分組與本地匯入。
- 雙擊圖片可全螢幕檢視：支援雙指縮放；可開啟「全部照片」瀏覽本頁縮圖。

### 朗讀（淨讀內才能啟用）
- 系統與線上音色，支援多角色朗讀；語速、停頓、定時都可調。
- 朗讀膠囊可在應用內懸浮，授權後還能顯示在桌面和其他應用上。
- 鎖屏、切換到背景繼續播放。

### 淨視

嗅探到可播放的影片之後，用原生播放器觀看。入口是**淨視膠囊**，可以收成懸浮球。

- 支援全螢幕、畫中畫、倍速、手勢、DLNA 投屏和下載；站點提供多檔清晰度時可以切換。
- 淨讀正文裡的影片縮圖可以一鍵進入淨視。
- 「聽影片」：鎖屏或切到其他應用後繼續聽聲音。
- 加密、需要鑑權，或只鎖在網頁播放器裡的流，不一定能被嗅探到。效果因站點而異。

### 網頁淨化
- 廣告攔截、彈窗攔截、阻止網頁隨意跳轉或喚起其他應用。
- 首創多選遮蔽廣告，一次選擇適用於相同域名下其他網頁。

### 專為平板大螢幕適配 
- 媲美桌面端瀏覽器的操作體驗。
- 朗讀播放器左封面、右正文，邊聽邊看。
- 設定頁左右雙欄：左側選分類，右側直接調，少走回頭路。
- 平板橫向淨讀預設雙頁版面，接近紙質書；每個分頁獨立記住自己的閱讀進度，可選淨讀模式下保留瀏覽器頂欄，方便切換網頁。
- 摺疊螢幕展開自動切換平板版面配置、合上回到手機版面配置，網頁工作階段不丟失。

### 翻譯與 AI 助手
- 網頁內一鍵翻譯/還原 
- 淨讀全文翻譯，外文長篇也能順暢讀 
- 預設本機翻譯引擎，也可切換線上引擎或自己配置的 AI 
- AI 助手可查閱讀列表、看目錄、讀已快取章節，總結章節、梳理人物關係與世界觀，搜尋筆記與書籤 • 也能續寫、改寫、潤色；支援連網搜尋與一般問答。
注：模型與金鑰由使用者自行配置

### 閱讀列表與本地資料

閱讀列表、閱讀介面設定、備份與恢復都在本機完成。可以備份至本地/WebDAV，也可以選用區域網路 Web 服務。

## 本機建置與安裝（Windows）

工程與 Gradle 家目錄須在同一磁碟，避免 KSP `different roots`：

```powershell
$env:GRADLE_USER_HOME = "D:\cursor\.gradle-home"
cd D:\cursor\Xunye\upstream\Xunye
.\gradlew.bat :app:assembleAlohaDebug
```

- 預設產品（Aloha / Chromium）：`assembleAlohaDebug` 或 `assembleAlohaRelease`（需 **Android 10+**）。**預設只建置這一版。**
- 無 Aloha 正式版（系統 WebView）：按需建置 `assembleSystemWvDebug` / `assembleSystemWvRelease`（**Android 8+**；Android 8 上禁用 Bergamot，翻譯會退回線上）；僅在明確需要時建置，但每次改動都要保證 `compileSystemWvDebugKotlin` 通過。
- 
## 下載

從 [Releases](https://github.com/yanfan-cn/xunye/releases) 下載（僅 arm64-v8a，兩包同版本號、同簽名）：

- [`xunye-1.4.apk`](https://github.com/yanfan-cn/xunye/releases/download/v1.4/xunye-1.4.apk)（Aloha，約 143 MB）
- [`xunye-1.4-systemwv.apk`](https://github.com/yanfan-cn/xunye/releases/download/v1.4/xunye-1.4-systemwv.apk)（systemWv，約 36 MB）

## 開源許可

整體遵循 **GNU GPL-3.0**（及上游專案要求）。發行物另含 Chromium 等第三方元件，各按其自身許可證提供。詳見應用內「開源許可」與 `upstream/Xunye/app/src/main/assets/LICENSE.md`。

## 免責宣告（摘要）

巡頁提供本地瀏覽與閱讀輔助能力，不運營第三方內容庫，也不替使用者託管網頁內容。使用者自行造訪的網站由使用者裝置直接發起網路請求；請遵守當地法律法規與站點服務條款。完整條款見應用內「使用者隱私與協議」「免責宣告」（`privacyPolicy.md` / `disclaimer.md`）。

## 開發文件入口

| 文件 | 說明 |
| --- | --- |
| [`specs/CONSTITUTION.md`](specs/CONSTITUTION.md) | 開發憲章（不可由 Agent 自行修改） |
| [`AGENTS.md`](AGENTS.md) | Agent 開工入口 |
| [`docs/产品与开发决策基线.md`](docs/产品与开发决策基线.md) | 產品與技術決策基線 |
| [`specs/AO_README.md`](specs/AO_README.md) | Spec / Plan / Log 流程說明 |
| [`docs/会话状态交接.md`](docs/会话状态交接.md) | 跨會話狀態交接 |

### 開發流程

```text
複述確認 → SPEC-XXX → PLAN-XXX → 實施 → LOG-XXX → 驗證交付
```

功能三件套同號：`specs/features/SPEC-XXX.md`、`specs/plans/PLAN-XXX.md`、`specs/logs/LOG-XXX.md`。

## 狀態

產品程式碼在 `upstream/Xunye` 持續迭代；需求與驗收以 `specs/` 與 `docs/` 為準。

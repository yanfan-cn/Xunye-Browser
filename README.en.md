# Xunye

<p align="center">
  <img src="docs/readme-shots/xunye.png" alt="Xunye app icon" width="160" />
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.zh-TW.md">繁體中文</a> | <b>English</b>
</p>

Xunye is an Android **browser + reader**: open web pages inside the app, strip away the noise with one tap and read novels, articles with images, or comics in Reader mode, and play sniffed videos natively with Video capsule. It also supports page and Reader mode translation plus a configurable AI assistant. Bookmarks, history, downloads, and your reading list stay on your device by default, with optional WebDAV or local backup.

- **ABI**: arm64-v8a only
- **System requirements**
  - **Aloha build** (bundled Chromium 150): **Android 10+** (API 29).
  - **systemWv build** (uses the system WebView): **Android 8+**. Smaller download, no bundled Chromium; some features depend on the system WebView version.
  - **systemWv on Android 8: the local Bergamot translation engine requires Android 9+**. The option is hidden in Settings and online translation is used instead.
- **Version**: Debug is defined in `upstream/Xunye/app/version.properties`; release in `version-release.properties`. The latest stable release is **1.4**, available from [Releases](https://github.com/yanfan-cn/xunye/releases).

## Screenshots

### Phone

| Home, light | Home, dark |
| --- | --- |
| ![Home, light](docs/readme-shots/phone/home-light.jpg) | ![Home, dark](docs/readme-shots/phone/home-dark.jpg) |

| Web page | Tabs | Bookmarks |
| --- | --- | --- |
| ![Web page](docs/readme-shots/phone/browsing.jpg) | ![Tabs](docs/readme-shots/phone/tabs.jpg) | ![Bookmarks](docs/readme-shots/phone/bookmarks.jpg) |

| Toolbox | Reading list | Reading history |
| --- | --- | --- |
| ![Toolbox](docs/readme-shots/phone/toolbox.jpg) | ![Reading list](docs/readme-shots/phone/reading-list.jpg) | ![Reading history](docs/readme-shots/phone/reading-history.jpg) |

| Reader mode, vertical scroll | Reader settings | More reader settings |
| --- | --- | --- |
| ![Reader mode, vertical scroll](docs/readme-shots/phone/jingdu-scroll.jpg) | ![Reader settings](docs/readme-shots/phone/jingdu-settings.jpg) | ![More reader settings](docs/readme-shots/phone/jingdu-more-settings.jpg) |

| Video capsule, landscape playback |
| --- |
| ![Video capsule, landscape playback](docs/readme-shots/phone/jingshi-landscape.jpg) |

### Tablet

| Landscape, light | Landscape, dark |
| --- | --- |
| ![Landscape, light mode](docs/readme-shots/tablet/landscape-light.jpg) | ![Landscape, dark mode](docs/readme-shots/tablet/landscape-dark.jpg) |

| Reader mode, landscape two-column | Reading list |
| --- | --- |
| ![Reader mode, landscape two-column](docs/readme-shots/tablet/jingdu-landscape-dual.jpg) | ![Reading list](docs/readme-shots/tablet/reading-list.jpg) |

| Toolbox | Read-aloud player | Settings |
| --- | --- | --- |
| ![Toolbox](docs/readme-shots/tablet/toolbox.jpg) | ![Read-aloud player](docs/readme-shots/tablet/tts-player.jpg) | ![Settings](docs/readme-shots/tablet/settings.jpg) |

## Tech stack

| Capability | Built on |
| --- | --- |
| Reader mode | Built on **Legado with MD3**. Extracted pages open in its native novel / comic reader. |
| Video capsule | Native playback built on **ExoMedia** (Media3). |
| Aloha build (recommended) | Based on **Aloha Core** (bundled Chromium); requires **Android 10+**. |
| systemWv build | The `systemWv` flavor uses the system WebView.
| Translation | Local **Bergamot** (Foxlet) by default; Google or a configured in-app AI can be selected. |
| AI assistant | Bring your own API / model configuration; conversations link to the bookshelf, table of contents, notes, and other local features. |

## Features

### Browser

- Multiple tabs, with restore of the last session. The new-tab page offers search and address entry, quick bookmarks, and optional reading-list cards and wallpapers.
- Bookmarks, history, downloads; switch the user agent between desktop and mobile; Force Dark, eye care, incognito, in-page find, and font scaling.
- Cleaning covers built-in ad filter rules, popup blocking, optional blocking of app launches, and tap-to-block elements. Request blocking and Reader mode extraction are two separate layers.
- Home screen shortcuts: bookmarks, new tab, scan, reading list.
  
### Reader mode

Detects the main article, filters out ads, popups, navigation, and unrelated modules, and opens an immersive reader.

- Three modes: text, text with images, and images (comics).
- Short press enters Reader mode and picks the mode automatically; long press offers manual modes, aggressive cleaning, and more.
- Can be set to manual, automatic, or per-site auto entry. Incognito browsing never enters Reader mode automatically.
- Font size, typeface, line spacing, background, page-turn style, and eye-care themes are all adjustable; progress is remembered automatically.
- Content you have read lands in the reading list, with covers, groups, and local import.
- Double-tap an image for full screen viewing: pinch to zoom, or open "All photos" to browse this page's thumbnails.

### Read aloud (available inside Reader mode)
- System and online voices, with multi-role narration; speed, pauses, and a timer are adjustable.
- The read-aloud capsule floats inside the app and, once permitted, can also appear on the home screen and in other apps.
- Playback continues on the lock screen and in the background.

### Video capsule

Once a playable video is sniffed, watch it in a native player. The entry point is the **Video capsule**, which can collapse into a floating ball.

- Full screen, picture-in-picture, speed control, gestures, DLNA casting, and downloads; switch quality when the site offers several levels.
- Video thumbnails inside Reader mode open the Video capsule in one tap.
- "Listen to video": keep the audio playing after locking the screen or switching to another app.
- Encrypted or authenticated streams, or streams locked inside a web player, may not be sniffed. Results vary by site.

### Page cleaning
- Ad blocking, popup blocking, and blocking of unwanted redirects or app launches.
- Multi-select blocking: pick several ads once and the choice applies to other pages on the same domain.

### Built for tablets 
- A browsing experience on par with desktop browsers.
- Read-aloud player with the cover on the left and the text on the right, so you can listen and read at once.
- Settings uses two columns: categories on the left, controls on the right, with fewer back-and-forth trips.
- Reader mode on landscape tablets defaults to a two-page layout, close to a paper book; each tab remembers its own progress, and the browser top bar can stay visible in Reader mode to make switching pages easier.
- Foldables switch to the tablet layout when unfolded and back to the phone layout when folded, without losing the web session.

### Translation and AI assistant
- One-tap translate / restore on any page 
- Full-text translation in Reader mode, so long foreign articles read smoothly 
- Local translation engine by default; switch to an online engine or your own configured AI 
- The AI assistant can search the reading list, view the table of contents, read cached chapters, summarize chapters, map character relationships and worldbuilding, and search notes and bookmarks • It can also continue, rewrite, and polish text, with web search and general Q&A.
Note: models and API keys are configured by the user.

### Reading list and local data

The reading list, reader settings, backup, and restore all happen on your device. Back up locally or to WebDAV, or use the LAN web service.

## Building and installing locally (Windows)

The project and the Gradle home directory must be on the same drive to avoid KSP `different roots`:

```powershell
$env:GRADLE_USER_HOME = "D:\cursor\.gradle-home"
cd D:\cursor\Xunye\upstream\Xunye
.\gradlew.bat :app:assembleAlohaDebug
```

- Default product (Aloha / Chromium): `assembleAlohaDebug` or `assembleAlohaRelease` (requires **Android 10+**). **Only this build is produced by default.**
- Non-Aloha stable build (system WebView): build `assembleSystemWvDebug` / `assembleSystemWvRelease` on demand (**Android 8+**; Bergamot is disabled on Android 8 and translation falls back to online); build only when clearly needed, but every change must keep `compileSystemWvDebugKotlin` passing.
- 
## Download

Download from [Releases](https://github.com/yanfan-cn/xunye/releases) (arm64-v8a only; both packages share the same version and signature):

- [`xunye-1.4.apk`](https://github.com/yanfan-cn/xunye/releases/download/v1.4/xunye-1.4.apk) (Aloha, about 143 MB)
- [`xunye-1.4-systemwv.apk`](https://github.com/yanfan-cn/xunye/releases/download/v1.4/xunye-1.4-systemwv.apk) (systemWv, about 36 MB)

## License

Released under **GNU GPL-3.0** as a whole (plus upstream requirements). Distributed builds also include third-party components such as Chromium, each under its own license. See "Open source licenses" in the app and `upstream/Xunye/app/src/main/assets/LICENSE.md`.

## Disclaimer (summary)

Xunye provides local browsing and reading assistance. It does not operate a third-party content library and does not host web content on users' behalf. Sites you visit are requested directly by your device; please follow local laws and regulations and each site's terms of service. Full terms are available in the app under "User privacy and agreement" and "Disclaimer" (`privacyPolicy.md` / `disclaimer.md`).

## Developer docs

| Document | Description |
| --- | --- |
| [`specs/CONSTITUTION.md`](specs/CONSTITUTION.md) | Development charter (Agents must not modify it) |
| [`AGENTS.md`](AGENTS.md) | Agent entry point |
| [`docs/产品与开发决策基线.md`](docs/产品与开发决策基线.md) | Product and technical decision baseline |
| [`specs/AO_README.md`](specs/AO_README.md) | Spec / Plan / Log workflow |
| [`docs/会话状态交接.md`](docs/会话状态交接.md) | Cross-session state handoff |

### Development workflow

```text
Restate and confirm → SPEC-XXX → PLAN-XXX → Implement → LOG-XXX → Verify and deliver
```

Each feature uses one number for all three documents: `specs/features/SPEC-XXX.md`, `specs/plans/PLAN-XXX.md`, and `specs/logs/LOG-XXX.md`.

## Status

Product code lives in `upstream/Xunye` and keeps evolving; requirements and acceptance follow `specs/` and `docs/`.

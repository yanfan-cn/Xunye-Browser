package io.legado.app.ui.browser

import io.legado.app.browser.engine.BrowserUa

data class BrowserSessionActions(
    val goBack: () -> Unit,
    val goForward: () -> Unit,
    val reload: () -> Unit,
    /** SPEC-163 */
    val backHistoryItems: () -> List<io.legado.app.browser.engine.BrowserNavHistory.Item> = { emptyList() },
    val forwardHistoryItems: () -> List<io.legado.app.browser.engine.BrowserNavHistory.Item> = { emptyList() },
    val goHistoryOffset: (Int) -> Unit = {},
    val scrollToTop: () -> Unit = {},
    val openReader: () -> Unit,
    val loadUrl: (String) -> Unit = {},
    /** SPEC-025: tablet toolbox helpers. */
    val currentPageUrl: () -> String = { "" },
    val currentPageTitle: () -> String = { "" },
    val addBookmark: () -> Unit = {},
    val copyCurrentUrl: () -> Unit = {},
    val startPickMode: () -> Unit = {},
    /** SPEC-058/064 */
    val shareCurrentPage: () -> Unit = {},
    val saveCurrentPage: () -> Unit = {},
    val openDownloads: () -> Unit = {},
    /** SPEC-107: live AwSettings from tablet toolbox. */
    val applyWebContentDarkMode: (String) -> Unit = {},
    val applyTextZoom: (Int) -> Unit = {},
    val injectAdShield: () -> Unit = {},
    /** SPEC-119 */
    val applyUserAgentAndReload: (BrowserUa.Mode) -> Unit = {},
    val openFindInPage: () -> Unit = {},
    /** SPEC-136 */
    val videoCapsuleAvailable: () -> Boolean = { false },
    val openVideoCapsule: () -> Unit = {},
    /** SPEC-120 */
    val applyForcePageZoom: (Boolean) -> Unit = {},
    val applyPrivacySettings: () -> Unit = {},
    /** SPEC-111: tablet reader long-press menu. */
    val readerAutoOpenEnabled: () -> Boolean = { false },
    val setReaderAutoOpen: (Boolean) -> Unit = {},
    /** SPEC-220: 「极致净化」同设置页偏好。 */
    val extremePurgeEnabled: () -> Boolean = { true },
    val setExtremePurge: (Boolean) -> Unit = {},
    val openReaderText: () -> Unit = {},
    val openReaderImage: () -> Unit = {},
    val openReaderMixed: () -> Unit = {},
    /** SPEC-251: in-page translate (tablet omnibox). */
    val translatePage: () -> Unit = {},
    /** SPEC-254: tablet omnibox shows translate only when page needs it. */
    val pageNeedsTranslate: Boolean = false,
    /** SPEC-262: page currently showing in-page translation (keep omnibox key for restore). */
    val pageTranslated: Boolean = false,
    /** SPEC-259: current URL bookmarked (toolbox + tablet omnibox toggle). */
    val pageBookmarked: Boolean = false,
)

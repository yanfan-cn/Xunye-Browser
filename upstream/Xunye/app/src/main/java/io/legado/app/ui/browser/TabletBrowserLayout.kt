package io.legado.app.ui.browser

import android.content.res.Configuration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.ui.theme.ChromeSurfaceStyle

/**
 * SPEC-036: tablet chrome rules kept as pure functions for tests.
 * SPEC-133: phone landscape NTP / nav helpers live here too (shared browser layout).
 */
object TabletBrowserLayout {

    /**
     * SPEC-214 ②: tablet function-bar liquid glass stays **off** (even omnibox/净读).
     * 2.1.3/2.1.4 tombstones: RenderThread DirtyStack overflow with NTP + any chrome glass.
     * Phone chrome glass unchanged. [style] kept for call-site compatibility / future gate.
     */
    @Suppress("UNUSED_PARAMETER")
    fun tabletFunctionBarUsesLiquidGlass(style: ChromeSurfaceStyle): Boolean = false

    /**
     * SPEC-214 ② / SPEC-111: tablet toolbox always solid fills (glass+NTP/chrome overflows HWUI).
     */
    @Suppress("UNUSED_PARAMETER")
    fun tabletToolboxUsesSolidSurfaces(style: ChromeSurfaceStyle): Boolean = true


    fun isPhonePortrait(isTablet: Boolean, orientation: Int): Boolean =
        !isTablet && orientation == Configuration.ORIENTATION_PORTRAIT

    // Manga owns the full page. The fullscreen preference belongs to the novel reader.
    internal fun readerHidesBrowserChrome(kind: TabletEmbeddedReaderKind?, hideInNovel: Boolean): Boolean =
        when (kind) {
            TabletEmbeddedReaderKind.Manga -> true
            TabletEmbeddedReaderKind.Novel -> hideInNovel
            null -> false
        }

    /** SPEC-133/160: phone NTP content width — landscape ~58% (fine-tune), portrait full. */
    fun phoneNtpContentWidthFraction(landscape: Boolean): Float =
        if (landscape) 0.58f else 1f

    /** SPEC-133: phone home nav moves to the end (right in LTR) in landscape. */
    fun phoneHomeNavAtEnd(isTablet: Boolean, landscape: Boolean): Boolean =
        !isTablet && landscape

    /**
     * SPEC-108: history / bookmarks / downloads side drawers use half width
     * in both orientations for a stable foldable + tablet layout.
     */
    @Suppress("UNUSED_PARAMETER")
    fun sidePanelWidthFraction(portrait: Boolean): Float = 0.5f

    /**
     * SPEC-289: tablet floating panels use 40% of the long edge, so portrait and
     * landscape get the same physical width (e.g. 1280 long edge → 512dp).
     */
    const val TabletPanelWidthFraction = 0.4f

    fun tabletPanelWidthDp(screenWidthDp: Int, screenHeightDp: Int): Dp =
        (maxOf(screenWidthDp, screenHeightDp) * TabletPanelWidthFraction).dp

    /** SPEC-290: tablet omnibox suggestion panel = 70% of screen width, centered. */
    const val TabletOmniboxSuggestWidthFraction = 0.70f

    /** SPEC-289: tablet browser chrome body = tab strip 40dp + function bar 54dp. */
    val TabletChromeBodyHeight: Dp = 40.dp + BrowserUiTokens.TopBarHeight

    /** SPEC-289: "My" panel starts 16dp below visible browser chrome, else below status bar. */
    fun myPanelTopInsetDp(chromeVisible: Boolean): Dp =
        if (chromeVisible) TabletChromeBodyHeight else 0.dp

    /**
     * SPEC-126: tablet never finger-swipes between bookshelf / browser home / My
     * (chrome entry buttons still animateScrollToPage).
     * SPEC-189 R3: the NTP reading-list row keeps its own horizontal leftovers.
     * Do not park the pager from a touch flag — that recomposes the pager a frame
     * late and makes in-card flicks both janky and able to change pages.
     */
    /**
     * SPEC-221: also park while phone NTP search overlay is open
     * (same as session — do not swipe to 阅读列表 / 我的).
     */
    @Suppress("UNUSED_PARAMETER")
    fun pagerUserScrollEnabled(
        isTablet: Boolean,
        onBrowserHome: Boolean,
        sessionActive: Boolean,
        phoneNtpSearchActive: Boolean = false,
    ): Boolean = when {
        isTablet -> false
        sessionActive -> false
        phoneNtpSearchActive -> false
        else -> true
    }

    fun omniboxShouldRestoreOnFocusLost(
        wasFocused: Boolean,
        nowFocused: Boolean,
        submitting: Boolean,
    ): Boolean = wasFocused && !nowFocused && !submitting

    /**
     * SPEC-060: tablet never shows page header (time/battery/etc.).
     * Phone keeps legacy headerMode semantics.
     */
    fun headerVisible(
        headerMode: Int,
        hideStatusBar: Boolean,
        isTablet: Boolean,
    ): Boolean {
        if (isTablet) return false
        return when (headerMode) {
            1 -> true
            2 -> false
            else -> hideStatusBar
        }
    }

    /**
     * SPEC-060: tablet hides body chapter title block.
     * SPEC-203: [forceShow] 净读临时书强制显示正文章节标题（覆盖 titleMode 与平板隐藏）。
     */
    fun showBodyTitle(
        isTablet: Boolean,
        titleMode: Int,
        isVolume: Boolean,
        textEmpty: Boolean,
        forceShow: Boolean = false,
    ): Boolean {
        if (forceShow) return true
        if (isTablet) return false
        return titleMode != 2 || isVolume || textEmpty
    }

    /** SPEC-060: tablet clears configured top content padding. */
    fun bodyPaddingTopDp(isTablet: Boolean, configuredDp: Int): Int =
        if (isTablet) 0 else configuredDp

    /** SPEC-168: tablet omnibox and 净读 capsule. The bar row stays 54dp. */
    const val TabletOmniboxHeightDp = 40

    /** SPEC-168: phone web omnibox and 净读 (landscape combined top bar). */
    const val PhoneWebOmniboxHeightDp = 36

    /** SPEC-168: phone web icon slot. Smaller than the omnibox so the field keeps width. */
    const val PhoneWebIconSlotDp = 32

    /** SPEC-168: gap between neighboring chrome controls. */
    const val ChromeItemGapDp = 8

    /**
     * SPEC-169: phone portrait restores 1.7.0 top+bottom bars;
     * landscape keeps SPEC-168 single top bar.
     */
    fun phoneUsesSplitWebChrome(portrait: Boolean): Boolean = portrait

    fun tabletFunctionBarOrder(): List<String> = listOf(
        "back",
        "forward",
        "refresh",
        "my",
        "reading_list",
        "omnibox",
        "bookmarks",
        "history",
        "toolbox",
        "reader",
    )

    /** SPEC-169: top bar when split (portrait) or combined (landscape). */
    fun phoneWebTopBarOrder(splitChrome: Boolean): List<String> =
        if (splitChrome) {
            listOf("home", "omnibox", "refresh")
        } else {
            listOf(
                "home", "back", "forward", "refresh", "omnibox",
                "toolbox", "tabs", "reader",
            )
        }

    /** SPEC-169: bottom function bar only when split; empty when combined. */
    fun phoneWebBottomBarOrder(splitChrome: Boolean): List<String> =
        if (splitChrome) {
            listOf("back", "forward", "toolbox", "tabs", "reader")
        } else {
            emptyList()
        }

    /** SPEC-168 landscape / combined order (compat). */
    fun phoneWebChromeOrder(): List<String> = phoneWebTopBarOrder(splitChrome = false)

    /** SPEC-170: landscape combined top bar 净读 FAB. */
    const val PhoneLandscapeReaderFabDp = 32

    /** SPEC-182 R2: phone landscape toolbox side card — half the screen width. */
    const val PhoneLandscapeToolboxWidthFraction = 0.5f

    /** SPEC-182: tabs page columns — phone landscape 3, portrait 2 (tablet stays 4). */
    fun phoneTabsColumns(landscape: Boolean): Int = if (landscape) 3 else 2

    /** SPEC-182: thumbnail aspect matches screen w/h on tablets and phone landscape. */
    fun thumbMatchesScreenAspect(isTablet: Boolean, landscape: Boolean): Boolean =
        isTablet || landscape

    /** SPEC-170: tablet NTP scroll content top shift (home menu stays put). */
    const val TabletNtpContentShiftDownDp = 90

    /** SPEC-170: phone landscape toolbox/tabs use tablet-like side/overlay. */
    fun phoneUsesTabletLikePanels(landscape: Boolean): Boolean = landscape

    /** SPEC-170: hide NTP wordmark logo on phone landscape. */
    fun phoneNtpShowWordmarkLogo(landscape: Boolean, dailyWallpaper: Boolean): Boolean =
        !landscape && !dailyWallpaper
}

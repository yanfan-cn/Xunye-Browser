package io.legado.app.browser.engine

import android.view.View
import java.util.concurrent.atomic.AtomicReference

/** UI callbacks belong to one mount, while the native client can outlive many mounts. */
class BrowserPageCallbacks(
    val incognito: Boolean = false,
    val onStatus: (String) -> Unit = {},
    val onNavigationOverride: ((String) -> Unit)? = null,
    val onPageFinishedExtra: ((String, String) -> Unit)? = null,
    /** SPEC-094: document title as soon as Chromium reports it (tabs grid label). */
    val onTitleChanged: ((String, String) -> Unit)? = null,
    /** SPEC-023: omnibox sync as soon as navigation starts. */
    val onUrlChanged: ((String) -> Unit)? = null,
    val onProgress: ((Int) -> Unit)? = null,
    val onMainFrameLoadStarted: (() -> Unit)? = null,
    /** Return true if URL handled (cancel load). */
    val onOverrideUrl: ((String) -> Boolean)? = null,
    val isAdBlockEnabled: () -> Boolean = { true },
    val isPopupBlockEnabled: () -> Boolean = { true },
    val isExternalBlockEnabled: () -> Boolean = { true },
    val onExternalBlocked: ((String) -> Unit)? = null,
    /**
     * SPEC-156/268: custom-scheme / intent:// — host may show chooser (gesture +
     * resolvable) or silently follow browser_fallback_url. Second arg is user gesture.
     */
    val onExternalAppOpen: ((String, Boolean) -> Unit)? = null,
    val onPopupBlocked: (() -> Unit)? = null,
    val onConsoleBlockPick: ((String) -> Unit)? = null,
    /** SPEC-134: when true, block all URL navigations (pick-to-block mode). */
    val isPickModeActive: () -> Boolean = { false },
    val onScrollDirection: ((String) -> Unit)? = null,
    /** SPEC-279/280: position + velocity for scroll memory and the fast-scroll handle. */
    val onScrollMetrics: ((BrowserScrollMetrics) -> Unit)? = null,
    val userAgentProvider: () -> String = { BrowserUa.MOBILE },
    /** SPEC-058: page-triggered downloads. */
    val onDownloadRequested: ((
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String,
        contentLength: Long,
    ) -> Unit)? = null,
    /**
     * SPEC-095: main-frame load error. Return true if the host handled it
     * (e.g. HTTPS→HTTP fallback) so the default error snack is skipped.
     */
    val onMainFrameError: ((url: String, netError: Int, description: String) -> Boolean)? = null,
    /** SPEC-131/222: HTML5 custom fullscreen view (flavor-agnostic callback). */
    val customViewShowHandler: ((View, BrowserCustomViewCallback) -> Unit)? = null,
    val customViewHideHandler: (() -> Unit)? = null,
    /** SPEC-132: playable stream sniffed (HLS / media URL). */
    val onPlayableMedia: ((
        url: String,
        headersRaw: String,
        documentUrl: String,
        isHls: Boolean,
    ) -> Unit)? = null,
    /**
     * SPEC-188: in-page HTML5 play/pause/destroy for media notification + leave-to-stop.
     * playing=true on play; false on pause; null on destroy.
     */
    val onPageMediaState: ((
        playing: Boolean?,
        mediaUrl: String,
        documentUrl: String,
        durationSec: Double,
        isAudioOnly: Boolean,
    ) -> Unit)? = null,
)

internal class BrowserPageBinding {
    private val detached = BrowserPageCallbacks(incognito = true)
    private val target = AtomicReference(detached)
    val current: BrowserPageCallbacks get() = target.get()

    fun bind(callbacks: BrowserPageCallbacks) {
        target.set(callbacks)
    }

    fun unbind(callbacks: BrowserPageCallbacks) {
        // An old AndroidView may be disposed after the host has already been reattached.
        target.compareAndSet(callbacks, detached)
    }
}

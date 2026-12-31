package io.legado.app.ui.browser

import io.legado.app.browser.engine.AwContentsHostView
import io.legado.app.browser.engine.BrowserAwContentsClient
import io.legado.app.browser.engine.BrowserContextMenuJs
import io.legado.app.browser.engine.BrowserVideoOfferBus

/** These hooks are attached to the document and must be reinstalled after navigation. */
internal fun AwContentsHostView.installSessionPageHooks() {
    evaluateJavaScript(BrowserAwContentsClient.SCROLL_HOOK_JS, null)
    evaluateJavaScript(BrowserAwContentsClient.VIDEO_HOOK_JS, null)
    evaluateJavaScript(BrowserVideoOfferBus.RESCAN_JS, null)
    evaluateJavaScript(BrowserContextMenuJs.HOOK_JS, null)
}

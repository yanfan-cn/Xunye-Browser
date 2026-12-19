package io.legado.app.browser.engine

/** The retained browser client delivers events to the current screen only. */
internal class BrowserContextMenuBinding {
    private class Listener(val onNavigation: () -> Unit, val onHit: (String) -> Unit)

    private var listener: Listener? = null

    fun bind(onNavigation: () -> Unit, onHit: (String) -> Unit): () -> Unit {
        val binding = Listener(onNavigation, onHit)
        listener = binding
        return { if (listener === binding) listener = null }
    }

    fun deliver(json: String) {
        listener?.onHit?.invoke(json)
    }

    fun onPageStarted() {
        listener?.onNavigation?.invoke()
    }
}

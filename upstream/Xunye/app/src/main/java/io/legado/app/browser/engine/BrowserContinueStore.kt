package io.legado.app.browser.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * SPEC-296: remember the last non-incognito web page for the home-page
 * "continue browsing" banner.
 *
 * This is deliberately separate from [BrowserTabPersist]: restoring tabs is off by
 * default now, so the old tab snapshot cannot carry the last page. Only URL/title/
 * timestamp stay on this device; nothing is uploaded. Incognito pages clear it.
 */
object BrowserContinueStore {
    private const val PREFS = "browsesth_browser_continue"
    private const val KEY_URL = "last_url"
    private const val KEY_TITLE = "last_title"
    private const val KEY_SAVED_AT = "last_saved_at"

    data class LastPage(val url: String, val title: String)

    @Volatile
    private var appContext: Context? = null

    /** One offer per process; the banner calls [consumeOffer] only when it may show. */
    @Volatile
    private var offerConsumed = false

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private val clearGeneration = MutableStateFlow(0L)
    val clears = clearGeneration.asStateFlow()

    @Synchronized
    fun record(url: String?, title: String?, incognito: Boolean) {
        if (incognito) {
            clear()
            return
        }
        val usable = url?.trim().orEmpty()
        if (usable.isBlank() ||
            !(usable.startsWith("http://") || usable.startsWith("https://"))
        ) {
            clear()
            return
        }
        val prefs = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return
        prefs.edit()
            .putString(KEY_URL, usable)
            .putString(KEY_TITLE, title?.trim().orEmpty().take(MAX_TITLE))
            .putLong(KEY_SAVED_AT, System.currentTimeMillis())
            .apply()
    }

    fun clear() = clearInRange(0L)

    @Synchronized
    fun clearInRange(sinceMs: Long, context: Context? = appContext) {
        val prefs = context?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return
        if (prefs.getLong(KEY_SAVED_AT, 0L) < sinceMs) return
        prefs.edit().clear().apply()
        clearGeneration.value++
    }

    fun lastPage(): LastPage? {
        val prefs = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return null
        val url = prefs.getString(KEY_URL, null)?.trim().orEmpty()
        if (url.isBlank() ||
            !(url.startsWith("http://") || url.startsWith("https://"))
        ) {
            return null
        }
        return LastPage(url, prefs.getString(KEY_TITLE, "").orEmpty())
    }

    /**
     * Returns the last page at most once per app process. If the first home visit is
     * incognito the caller must not call this, so a later normal home can still offer it.
     */
    fun consumeOffer(): LastPage? {
        if (offerConsumed) return null
        offerConsumed = true
        return lastPage()
    }

    private const val MAX_TITLE = 512
}

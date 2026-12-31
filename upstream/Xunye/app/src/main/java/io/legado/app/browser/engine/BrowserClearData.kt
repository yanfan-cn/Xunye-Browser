package io.legado.app.browser.engine

import android.content.Context
import androidx.annotation.StringRes
import io.legado.app.R
import kotlinx.coroutines.withContext
import android.util.Log
import io.legado.app.help.LifecycleHelp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.json.JSONArray

/** SPEC-082: time range for clear-browsing-data. */
enum class BrowserClearTimeRange(val storage: String, @StringRes val labelRes: Int) {
    LastHour("1h", R.string.x_browser_clear_range_hour),
    LastDay("24h", R.string.x_browser_clear_range_day),
    LastWeek("7d", R.string.x_browser_clear_range_week),
    LastFourWeeks("4w", R.string.x_browser_clear_range_four_weeks),
    AllTime("all", R.string.x_browser_clear_range_all),
    ;

    fun sinceMs(now: Long = System.currentTimeMillis()): Long = when (this) {
        LastHour -> now - 60L * 60 * 1000
        LastDay -> now - 24L * 60 * 60 * 1000
        LastWeek -> now - 7L * 24 * 60 * 60 * 1000
        LastFourWeeks -> now - 28L * 24 * 60 * 60 * 1000
        AllTime -> 0L
    }

    companion object {
        fun fromStorage(value: String?): BrowserClearTimeRange =
            entries.firstOrNull { it.storage == value } ?: LastHour
    }
}

enum class BrowserClearCategory(val storage: String) {
    History("history"),
    Cookies("cookies"),
    Cache("cache"),
    Tabs("tabs"),
    Passwords("passwords"),
    Autofill("autofill"),
    SiteSettings("site_settings"),
}

class BrowserClearDataPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var clearOnExit: Boolean
        get() = prefs.getBoolean(KEY_CLEAR_ON_EXIT, false)
        set(value) = prefs.edit().putBoolean(KEY_CLEAR_ON_EXIT, value).apply()

    var timeRange: BrowserClearTimeRange
        get() = BrowserClearTimeRange.fromStorage(prefs.getString(KEY_TIME_RANGE, null))
        set(value) = prefs.edit().putString(KEY_TIME_RANGE, value.storage).apply()

    fun isSelected(category: BrowserClearCategory): Boolean =
        prefs.getBoolean(keyOf(category), defaultSelected(category))

    fun setSelected(category: BrowserClearCategory, selected: Boolean) {
        prefs.edit().putBoolean(keyOf(category), selected).apply()
    }

    fun selectedCategories(): Set<BrowserClearCategory> =
        BrowserClearCategory.entries.filter { isSelected(it) }.toSet()

    private fun keyOf(category: BrowserClearCategory) = "sel_${category.storage}"

    private fun defaultSelected(category: BrowserClearCategory): Boolean = when (category) {
        BrowserClearCategory.History,
        BrowserClearCategory.Cookies,
        BrowserClearCategory.Cache,
        -> true
        else -> false
    }

    companion object {
        private const val PREFS = "browsesth_clear_browsing_data"
        private const val KEY_CLEAR_ON_EXIT = "clear_on_exit"
        private const val KEY_TIME_RANGE = "time_range"
    }
}

object BrowserClearDataHelper {
    private const val TAG = "BrowserClearData"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    suspend fun clear(
        context: Context,
        categories: Set<BrowserClearCategory>,
        range: BrowserClearTimeRange,
    ) {
        withContext(Dispatchers.IO) { clearSelected(context.applicationContext, categories, range) }
    }

    fun summaryHistory(context: Context, range: BrowserClearTimeRange): String {
        val n = BrowseStore(context).historyCountInRange(range.sinceMs())
        return if (n <= 0) context.getString(R.string.x_browser_clear_none) else context.getString(R.string.x_browser_clear_count_records, n)
    }

    fun summaryCookies(context: Context): String = context.getString(R.string.x_browser_clear_cookies_summary)

    fun summaryCache(context: Context): String = context.getString(R.string.x_browser_clear_cache_summary)

    fun summaryTabs(context: Context): String {
        val n = BrowserTabManager.tabs.value.size
        return context.getString(R.string.x_browser_clear_tabs_count, n)
    }

    fun summaryPasswords(context: Context, range: BrowserClearTimeRange): String {
        val n = BrowserPasswordStore(context).countInRange(range.sinceMs())
        return if (n <= 0) context.getString(R.string.x_browser_clear_none) else context.getString(R.string.x_browser_clear_count_items, n)
    }

    fun summaryAutofill(context: Context, range: BrowserClearTimeRange): String {
        val n = BrowserAutofillStore(context).countInRange(range.sinceMs())
        return if (n <= 0) context.getString(R.string.x_browser_clear_none) else context.getString(R.string.x_browser_clear_count_items, n)
    }

    fun summarySiteSettings(context: Context, range: BrowserClearTimeRange): String {
        val n = BrowserSiteSettingsStore(context).countInRange(range.sinceMs())
        return if (n <= 0) context.getString(R.string.x_browser_clear_none) else context.getString(R.string.x_browser_clear_count_items, n)
    }

    fun installClearOnExit(appContext: Context) {
        val app = appContext.applicationContext
        scope.launch {
            var wasVisible = false
            LifecycleHelp.appVisible.collect { visible ->
                if (wasVisible && !visible) {
                    val prefs = BrowserClearDataPrefs(app)
                    if (prefs.clearOnExit) {
                        val cats = prefs.selectedCategories()
                        if (cats.isNotEmpty()) {
                            runCatching { clear(app, cats, prefs.timeRange) }
                                .onFailure { Log.w(TAG, "clearOnExit failed: ${it.message}") }
                        }
                    }
                }
                wasVisible = visible
            }
        }
    }

    private suspend fun clearSelected(
        context: Context,
        categories: Set<BrowserClearCategory>,
        range: BrowserClearTimeRange,
    ) {
        val since = range.sinceMs()
        if (BrowserClearCategory.History in categories) {
            BrowseStore(context).clearHistoryInRange(since)
            // SPEC-177: search queries clear with browsing history.
            BrowserSearchHistoryStore(context).clearInRange(since)
            BrowserContinueStore.clearInRange(since, context)
        }
        if (BrowserClearCategory.Passwords in categories) {
            clearJsonByAt(context, "browsesth_browser_passwords", since)
        }
        if (BrowserClearCategory.Autofill in categories) {
            clearJsonByAt(context, "browsesth_browser_autofill", since)
        }
        if (BrowserClearCategory.SiteSettings in categories) {
            clearJsonByAt(context, "browsesth_browser_site_settings", since)
        }
        if (BrowserClearCategory.Cache in categories) {
            withContext(Dispatchers.Main.immediate) { BrowserSessionHolder.clearHttpCache(context) }
        }
        if (BrowserClearCategory.Cookies in categories) {
            withContext(Dispatchers.Main.immediate) { BrowserCookies.removeAllCookies() }
        }
        if (BrowserClearCategory.Tabs in categories) {
            withContext(Dispatchers.Main.immediate) {
                // SPEC-282: clearing browsing data is a privacy wipe, so locks do not
                // preserve tabs here.
                BrowserTabManager.closeAll(keepLocked = false)
            }
        }
    }

    private fun clearJsonByAt(context: Context, prefsName: String, sinceMs: Long) {
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val raw = prefs.getString("items", "[]") ?: "[]"
        try {
            val arr = JSONArray(raw)
            if (sinceMs <= 0L) {
                prefs.edit().putString("items", "[]").apply()
                return
            }
            val kept = JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optLong("at") < sinceMs) kept.put(o)
            }
            prefs.edit().putString("items", kept.toString()).apply()
        } catch (t: Throwable) {
            throw IllegalStateException("Cannot clear $prefsName", t)
        }
    }
}

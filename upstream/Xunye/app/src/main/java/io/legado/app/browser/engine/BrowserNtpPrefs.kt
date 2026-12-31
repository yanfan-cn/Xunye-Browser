package io.legado.app.browser.engine

import android.content.Context
import android.content.SharedPreferences

/**
 * NTP prefs: search engine, theme override.
 * Incognito cookie/context helpers: [BrowserIncognitoRuntime] (flavor-specific).
 */
class BrowserNtpPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var searchEngineId: String
        // SPEC-072: default Baidu when unset.
        get() = prefs.getString(KEY_ENGINE, BrowserSearchEngine.Baidu.id)
            ?: BrowserSearchEngine.Baidu.id
        set(value) {
            prefs.edit().putString(KEY_ENGINE, value).apply()
        }

    /** follow | light | dark */
    var ntpThemeMode: String
        get() = prefs.getString(KEY_THEME, "follow") ?: "follow"
        set(value) {
            prefs.edit().putString(KEY_THEME, value).apply()
        }

    /** SPEC-040: show bookshelf card on NTP. */
    var showBookshelfCard: Boolean
        get() = prefs.getBoolean(KEY_SHOW_BOOKSHELF, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_BOOKSHELF, value).apply()

    /** SPEC-040: show shortcut grid on NTP. */
    var showShortcutGrid: Boolean
        get() = prefs.getBoolean(KEY_SHOW_SHORTCUTS, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_SHORTCUTS, value).apply()

    /** SPEC-084: NTP news feed master switch (default on). */
    var newsFeedEnabled: Boolean
        get() = prefs.getBoolean(KEY_NEWS_FEED, true)
        set(value) = prefs.edit().putBoolean(KEY_NEWS_FEED, value).apply()

    // Older versions wrote the five booleans only after an explicit source selection.
    private val resources = context.resources

    var newsSources: BrowserNtpNews.SourceFlags
        get() {
            val edition = BrowserNtpNews.Edition.forLocale(resources.configuration.locales[0] ?: java.util.Locale.getDefault())
            val topics = prefs.getStringSet(KEY_NEWS_TOPICS, emptySet()).orEmpty()
            val saved = prefs.getStringSet(KEY_NEWS_SOURCES, null)
            val flags = when {
                saved != null -> BrowserNtpNews.SourceFlags.fromIds(saved)
                LEGACY_NEWS_KEYS.any(prefs::contains) -> BrowserNtpNews.SourceFlags.fromIds(
                    LEGACY_NEWS_KEYS.filter { prefs.getBoolean(it, true) }.map { it.removePrefix("news_source_") },
                )
                else -> BrowserNtpNews.SourceFlags.defaults(edition)
            }
            return flags.copy(
                edition = edition,
                topics = BrowserNtpNews.Topic.entries.filterTo(mutableSetOf()) { it.id in topics },
            )
        }
        set(value) {
            prefs.edit().apply {
                if (value.automatic) {
                    remove(KEY_NEWS_SOURCES)
                    LEGACY_NEWS_KEYS.forEach { remove(it) }
                } else {
                    putStringSet(KEY_NEWS_SOURCES, value.sources.mapTo(mutableSetOf()) { it.id })
                }
                putStringSet(KEY_NEWS_TOPICS, value.topics.mapTo(mutableSetOf()) { it.id })
            }.apply()
        }

    /** SPEC-177: show recent search queries on phone fullscreen search (default on). */
    var showSearchHistory: Boolean
        get() = prefs.getBoolean(KEY_SHOW_SEARCH_HISTORY, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_SEARCH_HISTORY, value).apply()

    var onlineSuggestions: Boolean
        get() = prefs.getBoolean(KEY_ONLINE_SUGGESTIONS, true)
        set(value) = prefs.edit().putBoolean(KEY_ONLINE_SUGGESTIONS, value).apply()

    /** The tablet field, page and settings can all stay mounted at the same time. */
    internal fun observeSearch(onChange: () -> Unit): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_ENGINE || key == KEY_ONLINE_SUGGESTIONS || key == null) onChange()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun searchEngine(): BrowserSearchEngine = BrowserSearchEngine.fromId(searchEngineId)

    companion object {
        const val PREFS_NAME = "browsesth_ntp_prefs"
        private const val PREFS = PREFS_NAME
        private const val KEY_ENGINE = "search_engine"
        /** Public for [io.legado.app.ui.browser.BrowserTheme] preference listener. */
        const val KEY_THEME = "ntp_theme"
        private const val KEY_SHOW_BOOKSHELF = "show_bookshelf_card"
        private const val KEY_SHOW_SHORTCUTS = "show_shortcut_grid"
        private const val KEY_NEWS_FEED = "news_feed_enabled"
        private const val KEY_NEWS_SINA = "news_source_sina"
        private const val KEY_NEWS_NETEASE = "news_source_netease"
        private const val KEY_NEWS_TENCENT = "news_source_tencent"
        private const val KEY_NEWS_BBC_ZH = "news_source_bbc_zh"
        private const val KEY_NEWS_SSPAI = "news_source_sspai"
        private val LEGACY_NEWS_KEYS = listOf(
            KEY_NEWS_SINA, KEY_NEWS_NETEASE, KEY_NEWS_TENCENT, KEY_NEWS_BBC_ZH, KEY_NEWS_SSPAI,
        )
        private const val KEY_NEWS_SOURCES = "news_sources"
        private const val KEY_NEWS_TOPICS = "news_topics"
        private const val KEY_ONLINE_SUGGESTIONS = "online_search_suggestions"
        private const val KEY_SHOW_SEARCH_HISTORY = "show_search_history"
        const val INCOGNITO_CONTEXT = "browsesth_incognito"

        fun activateCookieJar(incognito: Boolean) =
            BrowserIncognitoRuntime.activateCookieJar(incognito)

        fun clearIncognitoData() = BrowserIncognitoRuntime.clearIncognitoData()
    }
}

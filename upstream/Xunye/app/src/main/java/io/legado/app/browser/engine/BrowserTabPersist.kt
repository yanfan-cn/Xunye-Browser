package io.legado.app.browser.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * SPEC-122: persist open tabs across process death when restore-on-launch is enabled.
 */
object BrowserTabPersist {
    private const val PREFS = "browsesth_browser_tabs"
    private const val KEY_TABS = "tabs_json"
    private const val KEY_ACTIVE = "active_id"

    fun save(context: Context, tabs: List<BrowserTab>, activeId: String) {
        // SPEC-302: 无痕标签永不落盘 —— 关掉 App 就不该在下次启动出现。
        val persistable = tabs.filterNot { it.incognito }
        if (persistable.isEmpty()) {
            clear(context)
            return
        }
        val arr = JSONArray()
        persistable.forEach { tab ->
            // SPEC-278: never let unbounded user text reach SharedPreferences.
            arr.put(
                JSONObject()
                    .put("id", tab.id)
                    .put("url", BrowserInputLimits.usablePersistedUrl(tab.url) ?: JSONObject.NULL)
                    .put("title", clampText(tab.title))
                    .put("incognito", tab.incognito)
                    .put(
                        "omniboxLabel",
                        BrowserInputLimits.clampPersistedLabel(tab.omniboxLabel) ?: JSONObject.NULL,
                    )
                    .put("showHome", tab.showHome)
                    .put("locked", tab.locked),
            )
        }
        // SPEC-302: active 指向无痕标签时回退到第一个常规标签，避免下次启动找不到。
        val persistedActive = activeId.takeIf { id -> persistable.any { it.id == id } }
            ?: persistable.first().id
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TABS, arr.toString())
            .putString(KEY_ACTIVE, persistedActive)
            .apply()
    }

    fun load(context: Context): Pair<List<BrowserTab>, String>? {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TABS, null) ?: return null
        if (raw.isBlank()) return null
        return try {
            val arr = JSONArray(raw)
            if (arr.length() == 0) return null
            val tabs = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    if (o.optBoolean("incognito", false)) continue
                    add(
                        BrowserTab(
                            id = o.getString("id"),
                            // SPEC-278: drop a poisoned URL (oversized / multi-line) so a
                            // bad paste can never be replayed into loadUrl on launch.
                            url = BrowserInputLimits.usablePersistedUrl(
                                o.optString("url").takeIf {
                                    it.isNotBlank() && it != "null"
                                },
                            ),
                            title = clampText(o.optString("title")),
                            incognito = false,
                            omniboxLabel = BrowserInputLimits.clampPersistedLabel(
                                o.optString("omniboxLabel").takeIf {
                                    it.isNotBlank() && it != "null"
                                },
                            ),
                            showHome = o.optBoolean("showHome", o.optString("url").isBlank()),
                            locked = o.optBoolean("locked", false),
                        ),
                    )
                }
            }
            if (tabs.isEmpty()) return null
            val active = prefs.getString(KEY_ACTIVE, null)
                ?.takeIf { id -> tabs.any { it.id == id } }
                ?: tabs.first().id
            tabs to active
        } catch (_: Throwable) {
            null
        }
    }

    fun clear(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }

    /** SPEC-278: titles are display-only and bounded like labels. */
    private fun clampText(text: String?): String =
        (text ?: "").let {
            if (it.length <= BrowserInputLimits.MAX_PERSISTED_LABEL_CHARS) {
                it
            } else {
                it.substring(0, BrowserInputLimits.MAX_PERSISTED_LABEL_CHARS)
            }
        }
}

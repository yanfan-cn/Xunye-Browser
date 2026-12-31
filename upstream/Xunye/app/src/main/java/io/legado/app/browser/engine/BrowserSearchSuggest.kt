package io.legado.app.browser.engine

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import java.net.URLEncoder

/**
 * SPEC-175: suggestion URLs and response parsing for the selected search engine.
 * Parsing never throws; an unrecognized body is an empty list.
 */
object BrowserSearchSuggest {
    const val REMOTE_LIMIT = 8

    // Never treat an address, an e-mail, a URI fragment or a long paste as a search prefix.
    internal fun searchTerm(input: String): String? {
        val q = input.trim()
        if (q.length !in 1..128 || q.any { it.isISOControl() }) return null
        if (q.any { it in ".。．/\\@:#?&=%" } || q.equals("localhost", ignoreCase = true)) return null
        return q
    }

    fun suggestUrl(engine: BrowserSearchEngine, query: String): String? {
        val q = searchTerm(query) ?: return null
        val encoded = URLEncoder.encode(q, Charsets.UTF_8.name())
        return when (engine) {
            BrowserSearchEngine.Baidu ->
                "https://suggestion.baidu.com/su?wd=$encoded&action=opensearch&ie=utf-8"
            BrowserSearchEngine.Bing ->
                "https://api.bing.com/qsonhs.aspx?q=$encoded"
            BrowserSearchEngine.Google ->
                "https://suggestqueries.google.com/complete/search?client=firefox&q=$encoded"
            BrowserSearchEngine.Sogou ->
                "https://www.sogou.com/suggnew/ajajjson?type=json&key=$encoded"
            BrowserSearchEngine.Douyin ->
                "https://www.douyin.com/aweme/v1/web/search/sug/?keyword=$encoded&source=aweme_video"
            BrowserSearchEngine.So360 ->
                "https://sug.so.360.cn/suggest?word=$encoded&encodein=utf-8&encodeout=utf-8"
        }
    }

    fun parse(body: String): List<String> {
        val raw = body.trim()
        if (raw.isEmpty() || raw.startsWith("<")) return emptyList()
        val payload = extractJson(raw)
        val parsed = payload?.let { runCatching { JsonParser.parseString(it) }.getOrNull() }
        val fromTree = parsed?.let { readElement(it) }.orEmpty()
        return cap(fromTree)
    }

    private fun cap(items: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        val out = ArrayList<String>(REMOTE_LIMIT)
        for (item in items) {
            val text = item.trim()
            if (text.length !in 1..128 || text.any { it.isISOControl() } || !seen.add(text.lowercase())) continue
            out.add(text)
            if (out.size >= REMOTE_LIMIT) break
        }
        return out
    }

    private fun extractJson(raw: String): String? {
        val start = raw.indexOfFirst { it == '{' || it == '[' }
        val end = raw.indexOfLast { it == '}' || it == ']' }
        if (start < 0 || end <= start) return null
        return raw.substring(start, end + 1)
    }

    private fun readElement(el: JsonElement, depth: Int = 0): List<String> {
        if (depth > 4) return emptyList()
        if (el.isJsonArray) {
            val arr = el.asJsonArray
            if (arr.size() >= 2 && arr[1].isJsonArray) {
                return stringsOf(arr[1].asJsonArray)
            }
            return stringsOf(arr)
        }
        if (!el.isJsonObject) return emptyList()
        val obj = el.asJsonObject
        // Bing returns suggestion groups in AS.Results[].Suggests[].Txt.
        val groups = obj.get("AS")?.takeIf { it.isJsonObject }?.asJsonObject?.get("Results")
        if (groups != null && groups.isJsonArray) {
            return groups.asJsonArray.flatMap { group ->
                val words = group.takeIf { it.isJsonObject }?.asJsonObject?.get("Suggests")
                if (words != null && words.isJsonArray) wordsOf(words.asJsonArray) else emptyList()
            }
        }
        obj.get("s")?.takeIf { it.isJsonArray }?.let { return stringsOf(it.asJsonArray) }
        obj.get("result")?.takeIf { it.isJsonArray }?.let { return wordsOf(it.asJsonArray) }
        obj.get("sug_list")?.takeIf { it.isJsonArray }?.let { return wordsOf(it.asJsonArray) }
        val data = obj.get("data")
        if (data != null && data.isJsonArray) return wordsOf(data.asJsonArray)
        if (data != null && data.isJsonObject) return readElement(data, depth + 1)
        return emptyList()
    }

    private fun stringsOf(arr: JsonArray): List<String> {
        val out = ArrayList<String>(arr.size())
        for (el in arr) {
            if (el.isJsonPrimitive && el.asJsonPrimitive.isString) out.add(el.asString)
        }
        return out
    }

    private fun wordsOf(arr: JsonArray): List<String> {
        val out = ArrayList<String>(arr.size())
        for (el in arr) {
            if (el.isJsonPrimitive && el.asJsonPrimitive.isString) {
                out.add(el.asString)
                continue
            }
            if (!el.isJsonObject) continue
            val obj = el.asJsonObject
            val text = listOf("word", "content", "keyword", "sug", "Txt").firstNotNullOfOrNull { key ->
                obj.get(key)
                    ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
                    ?.asString
            }
            if (!text.isNullOrBlank()) out.add(text)
        }
        return out
    }
}

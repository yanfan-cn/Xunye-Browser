package io.legado.app.browser.reader

import io.legado.app.browser.reader.WebChapterHttpFetcher.TocChapter
import io.legado.app.browser.reader.WebChapterHttpFetcher.TocResult
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Document

/** Same evidence rules for the visible DOM, public HTML and the disposable renderer. */
internal object WebSerial {
    data class Link(val title: String, val url: String, val scoped: Boolean = false, val hint: String = "")
    private val chapter = Regex("""^(?:第\s*[\d零〇一二三四五六七八九十百千万兩两]+\s*[章節节回話话集卷篇部]|(?:chapter|episode|ch\.?|ep\.?|话)\s*#?\s*\d+|#?\d+(?:[.、:：\s\-（(]|$)|番外|序章|后记|後記|尾声|终章)""", RegexOption.IGNORE_CASE)
    private val reject = Regex("""公告|通知|更新说明|请假|休刊|求票|广告|最新[章话話回]|开始阅|開始閱|继续阅|展开|更多|倒序|正序|登录|登入|购买|付费|解锁|验证码|收藏|下载|推荐|上一页|下一页|返回|目录|目錄|首页|末页""")
    private val catalog = Regex("""^(?:(?:返回|回到|查看|全部|回|章节|本书|作品|漫画|小说)?(?:目[录錄]|目次|章[节節]列表|详情|詳情|章节|全部章节)|contents|chapter list|catalog|index|toc)$""", RegexOption.IGNORE_CASE)
    private val previous = Regex("""(?:上[一個个]?|前一)[章回话話集节節篇]|prev(?:ious)?\s*(?:chapter|episode)""", RegexOption.IGNORE_CASE)
    private val next = Regex("""(?:下[一個个]?|后一)[章回话話集节節篇]|next\s*(?:chapter|episode)""", RegexOption.IGNORE_CASE)
    private val more = Regex("""^(?:下一[页頁]|下[页頁]|next page|next|下页[>»]+|[>»]+|更多章[节節]|下一卷|第.{1,8}卷|第\d+[页頁])$""", RegexOption.IGNORE_CASE)
    private val number = Regex("""^(?:第\s*|(?:chapter|episode|ch\.?|ep\.?)\s*#?|#)?(\d{1,8})""", RegexOption.IGNORE_CASE)
    private val tracking = Regex("""(?i)utm_.*|spm|fbclid|gclid""")
    private val workParam = Regex("""(?i)(?:book|novel|comic|manga|series|title|work)_?(?:id|no)?|bid|gid""")
    private val route = Regex("""(?i)^(?:[!/]|(?:chapter|episode|page|read|ch)[=:/_-]|\d+$)""")
    private val cleanup = Regex("""^[\s«‹<《〈←☰]+|[\s»›>》〉→]+$""")

    fun key(url: String): String {
        val parsed = url.trim().toHttpUrlOrNull() ?: return url.trim()
        val builder = parsed.newBuilder()
        parsed.queryParameterNames.filter { tracking.matches(it) }.forEach { builder.removeAllQueryParameters(it) }
        if (!route.containsMatchIn(parsed.fragment.orEmpty())) builder.fragment(null)
        builder.encodedPath(parsed.encodedPath.trimEnd('/').ifEmpty { "/" })
        return builder.build().toString()
    }

    fun sameOrigin(base: String, url: String): Boolean {
        val a = base.toHttpUrlOrNull() ?: return false
        val b = url.toHttpUrlOrNull() ?: return false
        return a.host == b.host && a.scheme == b.scheme && a.port == b.port &&
            a.username.isEmpty() && a.password.isEmpty() && b.username.isEmpty() && b.password.isEmpty()
    }

    private fun workParams(url: HttpUrl) =
        url.queryParameterNames.filter { workParam.matches(it) }.associateWith { url.queryParameter(it) }

    fun compatible(base: String, target: String): Boolean {
        if (!sameOrigin(base, target)) return false
        val a = workParams(base.toHttpUrlOrNull() ?: return false)
        val b = workParams(target.toHttpUrlOrNull() ?: return false)
        return a.none { (k, v) -> k in b && b[k] != v }
    }

    private fun parent(url: String): String? {
        val u = url.toHttpUrlOrNull() ?: return null
        val params = workParams(u)
        val builder = u.newBuilder().query(null).fragment(null)
        if (params.isNotEmpty()) {
            params.toSortedMap().forEach { (k, v) -> builder.addQueryParameter(k, v) }
        } else {
            if (!u.fragment.isNullOrBlank() || u.querySize > 0) return null
            val dir = u.encodedPath.trimEnd('/').substringBeforeLast('/')
            if (dir.isEmpty() || dir.lowercase() in genericPaths) return null
            builder.encodedPath(dir)
        }
        return builder.build().toString()
    }

    fun hasCommonWork(page: String, directory: String): Boolean =
        parent(key(page)) == key(directory) && compatible(page, directory)

    private val genericPaths = setOf("/read", "/book", "/books", "/chapter", "/chapters", "/comic", "/novel", "/novels", "/manga",
        "/wiki", "/view", "/detail", "/index.html", "/index.php", "/catalog", "/catalogue", "/directory", "/toc")

    /** The directory alone may be one generic path shared by an entire site. */
    private val volumePath = Regex("""(?i)/(?:vol(?:ume)?|part|book|v)[_-]?\d+$""")
    fun related(left: String, right: String): Boolean {
        if (!compatible(left, right)) return false
        val a = parent(left)
        val b = parent(right)
        return a == null || b == null || a == b || a.startsWith("$b/") || b.startsWith("$a/") ||
            (volumePath.containsMatchIn(a) && volumePath.containsMatchIn(b) &&
                a.substringBeforeLast('/') == b.substringBeforeLast('/'))
    }

    fun links(doc: Document): List<Link> = doc.select("a[href],[data-url],[data-href],[data-link],option[value],link[rel=index],link[rel=contents]").asSequence()
        .take(6500).mapNotNull { a ->
            val path = a.parents().take(6).joinToString(" ") { it.id() + " " + it.className() }
            if (excluded.containsMatchIn(path) || a.parents().any { it.tagName() == "aside" }) return@mapNotNull null
            val attr = when {
                a.hasAttr("data-url") -> "data-url"
                a.hasAttr("data-href") -> "data-href"
                a.hasAttr("data-link") -> "data-link"
                a.hasAttr("href") -> "href"
                else -> "value"
            }
            val raw = a.attr(attr).trim()
            if (raw.isBlank() || (raw.startsWith("#") && !raw.startsWith("#/") && !raw.startsWith("#!"))) return@mapNotNull null
            val label = a.text().ifBlank { a.attr("aria-label") }.ifBlank { a.attr("title") }
                .ifBlank { if (a.tagName() == "link") a.attr("rel") else a.selectFirst("img[alt]")?.attr("alt").orEmpty() }
            // A numeric data-link is meaningful for chapter navigation on a numeric route.
            // Numeric option values and ordinary data IDs do not establish a URL.
            if (attr != "href" && raw.all { it.isDigit() }) {
                val page = doc.location().toHttpUrlOrNull()
                val numericPath = page?.pathSegments?.lastOrNull()?.toLongOrNull() != null
                if (attr == "value" || !numericPath ||
                    !(previous.containsMatchIn(label) || next.containsMatchIn(label))) return@mapNotNull null
            }
            val href = a.absUrl(attr)
            if (label.length !in 1..150 || href.length !in 1..2048) return@mapNotNull null
            val hint = listOf(a.attr("title"), a.attr("aria-label"), a.attr("rel"))
                .filter { it.isNotBlank() }.distinct().joinToString(" ")
            Link(label, href, listPath.containsMatchIn(path), hint)
        }.toList()

    private val excluded = Regex("""(?i)recommend|related|advert|\bads?\b|rank|comment""")
    private val listPath = Regex("""(?i)chap(?:ter)?[-_]?list|catalog|list-chapter|\bchapters\b|episode-list|\bvol(?:ume)?\b|\blist\b|listmain|dirlist|mulu""")

    fun inspect(url: String, title: String, input: List<Link>, directory: Boolean = false): TocResult {
        val current = key(url)
        val family = parent(current)
        val rows = ArrayList<Link>()
        val pages = linkedSetOf<String>()
        var prev = ""
        var after = ""
        var hint = ""
        var nextPage = ""
        for (link in input) {
            if (!compatible(url, link.url)) continue
            val dest = key(link.url)
            val text = link.title.trim().replace(cleanup, "")
            if (text.isEmpty() && !directory) continue
            val nav = "$text ${link.hint}".trim()
            if (directory && text.isNotEmpty() && text.all { it.isDigit() } &&
                Regex("""(?i)(?:[?&](?:page|p|page_no)=|/page/)\d+""").containsMatchIn(dest)) {
                if (dest != current) pages += link.url
                continue
            }
            if (dest != current) {
                when {
                    previous.containsMatchIn(nav) -> {
                        if (prev.isEmpty() && related(url, link.url)) prev = link.url
                        continue
                    }
                    next.containsMatchIn(nav) -> {
                        if (after.isEmpty() && related(url, link.url)) after = link.url
                        continue
                    }
                    more.matches(text) || directory && more.matches(link.hint.trim()) -> {
                        if (directory) pages += link.url
                        else if (text.matches(Regex("下一?[页頁]|next page", RegexOption.IGNORE_CASE))) nextPage = link.url
                        continue
                    }
                    catalog.matches(text.replace(" ", "")) || catalog.matches(text) || catalog.matches(link.hint.trim()) -> {
                        val u = dest.toHttpUrlOrNull() ?: continue
                        if (u.querySize > 0 || u.fragment != null || u.encodedPath != "/" && u.encodedPath.lowercase() !in genericPaths) {
                            hint = link.url
                        }
                        continue
                    }
                    family != null && dest == family -> { if (hint.isEmpty()) hint = link.url; continue }
                }
            }
            if (text.isBlank() || reject.containsMatchIn(text) || previous.containsMatchIn(text) || next.containsMatchIn(text)) continue
            if (link.scoped || chapter.containsMatchIn(text)) rows += link.copy(title = text.take(100))
        }
        val scoped = rows.filter { it.scoped }
        val candidates = if (scoped.size >= 2) scoped else rows
        val filtered = candidates.distinctBy { key(it.url) }.take(6000)
        val groups = filtered.groupBy { parent(it.url) }
        val best = when {
            scoped.size >= 2 -> filtered
            else -> groups[family]?.takeIf { family != null && it.size >= 2 }
                ?: groups[current]?.takeIf { directory && it.size >= 2 }
                ?: groups.values.maxByOrNull { it.size }?.takeIf { it.size >= 2 } ?: filtered
        }
        val chapters = ordered(best.map { TocChapter(it.title, it.url) })
        val serial = prev.isNotBlank() || after.isNotBlank() || chapters.any { key(it.url) == current }
        val identity = when {
            hint.isNotBlank() -> key(hint)
            serial && family != null && (listOf(prev, after).any { parent(it) == family } ||
                chapters.count { parent(it.url) == family } >= 2) -> family
            else -> current
        }
        val result = when {
            directory || chapters.any { key(it.url) == current } -> chapters
            else -> {
                // Some sites show the current row as plain text. Only fill that gap
                // between the two real, adjacent navigation targets from this page.
                val left = key(prev)
                val right = key(after)
                val index = if (prev.isNotBlank() && after.isNotBlank() && left != right) {
                    chapters.indexOfFirst { key(it.url) == left }
                } else -1
                if (index >= 0 && chapters.getOrNull(index + 1)?.let { key(it.url) } == right &&
                    chapters.all { related(url, it.url) }) {
                    chapters.toMutableList().apply { add(index + 1, TocChapter(title, url)) }
                } else buildList {
                    if (prev.isNotEmpty()) add(TocChapter("", prev))
                    add(TocChapter(title, url))
                    if (after.isNotEmpty()) add(TocChapter("", after))
                }
            }
        }
        return TocResult(identity, result.distinctBy { key(it.url) }, prev, after, hint,
            nextPage.takeUnless { it == after || it == hint }.orEmpty(), pages.take(8))
    }

    private fun ordinal(title: String): Int? {
        number.find(title)?.let { return it.groupValues[1].toIntOrNull() }
        val digits = "零一二三四五六七八九"
        val chinese = Regex("""^第([〇零一二三四五六七八九十百千两]+)[章回话話節节集]""").find(title) ?: return null
        var n = 0
        var value = 0
        for (c in chinese.groupValues[1].replace('〇', '零').replace('两', '二')) {
            val unit = when (c) { '千' -> 1000; '百' -> 100; '十' -> 10; else -> 0 }
            if (unit > 0) {
                value += n.coerceAtLeast(1) * unit
                n = 0
            } else n = n * 10 + digits.indexOf(c)
        }
        return value + n
    }

    /** A site may paginate newest first, even though each individual page was normalized. */
    fun combine(lists: List<List<TocChapter>>): List<TocChapter> {
        val parts = lists.filter { it.isNotEmpty() }
        val starts = parts.mapNotNull { page ->
            page.firstNotNullOfOrNull { ordinal(it.title) }
        }
        val reverse = starts.zipWithNext { a, b -> b.compareTo(a) }.sum() < 0
        return ordered((if (reverse) parts.asReversed() else parts).flatten())
    }

    /** Reverse the site's order as a unit. Keep volume resets, specials and upper/lower parts. */
    fun ordered(rows: List<TocChapter>): List<TocChapter> {
        val unique = rows.distinctBy { key(it.url) }
        val values = unique.mapNotNull { ordinal(it.title) }
        val direction = values.zipWithNext { a, b -> b.compareTo(a) }.sum()
        val sorted = (if (direction < 0) unique.asReversed() else unique).toMutableList()
        // A two-link chapter may have no numeric direction signal at all.
        for (i in 1 until sorted.size) {
            val a = sorted[i - 1].title.replace(" ", "")
            val b = sorted[i].title.replace(" ", "")
            if (a.endsWith("下）") || a.endsWith("下)")) {
                if (a.replace("下）", "上）").replace("下)", "上)") == b) {
                    java.util.Collections.swap(sorted, i - 1, i)
                }
            }
        }
        return sorted
    }
}

package io.legado.app.browser.engine

/**
 * SPEC-282: one-shot blank page watchdog. It only decides whether an already
 * finished http(s) page is empty enough to justify a single automatic reload.
 */
object BrowserPageHealth {
    // Only report an empty, settled document. Do not use URLs supplied by page console messages.
    val BLANK_PROBE_JS = """
        (function(){
          if(document.visibilityState!=='visible'||document.readyState!=='complete')return false;
          var b=document.body;
          return !!b && !(b.innerText||'').trim() &&
            !b.querySelector('img,video,audio,canvas,svg,iframe,input,button,object,embed,[role=button]');
        })()
    """.trimIndent()

    fun isBaiduDetail(url: String): Boolean = runCatching {
        val page = java.net.URI(url)
        page.host.equals("m.baidu.com", ignoreCase = true) && page.path == "/tcx" &&
            page.rawQuery.orEmpty().split('&').contains("page=detail")
    }.getOrDefault(false)

    // A completed shell can still be waiting for the site's lazy content loader.
    val DETAIL_PROBE_JS = """
        (function(){
          if(location.hostname!=='m.baidu.com'||location.pathname!=='/tcx'||
             document.visibilityState!=='visible'||document.readyState!=='complete')return false;
          var text=(document.body.innerText||'').trim();
          return text.length<100 && text.indexOf('正在加载')!==-1 &&
            !document.querySelector('video,canvas,article p');
        })()
    """.trimIndent()

    fun isEligibleUrl(url: String?): Boolean {
        val value = url?.trim().orEmpty()
        if (!value.startsWith("http://") && !value.startsWith("https://")) return false
        if (value == "about:blank") return false
        return true
    }

    fun matchesPage(url: String?, active: String): Boolean =
        isEligibleUrl(url) && (active.isBlank() ||
            url?.substringBefore('#') == active.substringBefore('#'))

    /** True only once per URL; the caller owns the last-retried value. */
    fun shouldAutoReload(url: String?, lastRetriedUrl: String?): Boolean {
        if (!isEligibleUrl(url)) return false
        return url != lastRetriedUrl
    }
}

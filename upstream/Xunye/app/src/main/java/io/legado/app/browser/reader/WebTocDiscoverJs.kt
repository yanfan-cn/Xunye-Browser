package io.legado.app.browser.reader

/** Read-only evidence. Both the live page and downloaded HTML go through WebSerial. */
object WebTocDiscoverJs {
    const val HAS_DIRECTORY = """(function(){
      return !!document.querySelector('.chaplist-box,.chapter-list,.chapter_list,#chapterList,#chapter-list,.catalog,.catalogue,.list-chapter,.chapters,.comic-chapters,.episode-list,.listmain,.dirlist,.mulu,#mulu,#list dd,[class*="catalog__list"]');
    })()"""

    val SCRIPT = """
        (function(){
          const links = [];
          const excluded = 'aside,.recommend,.recommendations,[class*="recommend"],.related,.advert,.ads,.ad,.rank,.comment,.comments';
          const catalog = '.chapter-list,.chapter_list,#chapterList,.catalog,.catalogue,.list-chapter,.chapters,.comic-chapters,.episode-list,#chapter-list,.chaplist-box,.volume,.vol,#list,.listmain,.dirlist,.mulu,#mulu,[class*="chapter-list"],[class*="chapter_list"],[class*="catalog"]';
          const text = el => ((el && (el.innerText || el.textContent)) || '').replace(/\s+/g,' ').trim();
          const directory = false;
          let size = 0;
          for (const a of document.querySelectorAll('a[href],[data-url],[data-href],[data-link],option[value],link[rel="index"],link[rel="contents"]')) {
            if (a.closest(excluded)) continue;
            const scoped = !!a.closest(catalog);
            if (directory && !scoped) continue;
            const raw = a.getAttribute('data-url') || a.getAttribute('data-href') ||
              a.getAttribute('data-link') || a.getAttribute('href') || a.getAttribute('value');
            if (!raw || /^\s*(?:javascript:|data:|mailto:|#(?![!/]))/i.test(raw)) continue;
            let u;
            try { u = new URL(raw,document.baseURI); } catch(e) { continue; }
            if (u.origin !== location.origin || u.href.length > 2048 || u.username || u.password) continue;
            const label = text(a) || a.getAttribute('aria-label') || a.title ||
              (a.tagName === 'LINK' ? a.rel : '') || (a.querySelector('img[alt]') || {}).alt || '';
            if (!label || label.length>150) continue;
            if (!a.getAttribute('href') && /^\s*\d+\s*$/.test(raw)) {
              if (a.tagName === 'OPTION' || !/\/\d+$/.test(location.pathname) ||
                  !/(?:上[一個个]?|前一|下[一個个]?|后一)[章回话話集节節篇]|(?:prev(?:ious)?|next)\s*(?:chapter|episode)/i.test(label)) continue;
            }
            const hint = [...new Set([a.title,a.getAttribute('aria-label'),a.rel].filter(Boolean))].join(' ').slice(0,80);
            links.push([label,u.href,scoped,hint]);
            size += u.href.length + label.length + hint.length;
            if (links.length>=6000 || size>1300000) break;
          }
          const strip = document.querySelector('.readerContainer,.main_img,.comic-reader,.manga-reader,#readerarea,.chapter-images');
          const pendingStrip = !!strip && (strip.querySelectorAll('img').length < 3 ||
            !!strip.querySelector('img:not([src]),img[src*="loading"],img[src*="placeholder"]'));
          const chapterButtons = !!document.querySelector('.catalog__item,.chapter-list button,.chapter_list button,[class*="chapter-item"],[class*="catalog-item"]');
          return JSON.stringify({current:location.href,title:text(document.querySelector('h1')) || document.title,links,pendingStrip,chapterButtons});
        })();
    """.trimIndent()

    val DIRECTORY_SCRIPT = SCRIPT.replace("const directory = false;", "const directory = true;")
}

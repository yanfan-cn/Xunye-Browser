package io.legado.app.browser.reader

/** Prefer an actual page strip to text in menus, recommendations and comments. */
object WebPageAnalyzeJs {
    val SCRIPT = """
        (function(){
          const strip = '.readerContainer,.main_img,.comic-page,.comic-reader,.manga-reader,.reading-content,#comicContent,#comicimg,#manga-reading,#readerarea,.chapter-images,.chapter-content-images,.viewer-img,.wt_viewer';
          const excluded = 'aside,nav,footer,.ad,.ads,.advert,[class*="recommend"],.related,.rank,.comments,.comment,.avatar,.banner';
          const text = el => ((el && (el.innerText || el.textContent)) || '').replace(/\s+/g,' ').trim();
          const title = text(document.querySelector('h1')) || document.title || '';
          const reader = document.querySelector(strip);
          const main = reader || document.querySelector('#chaptercontent,.chapter-content,.novel-content,article,main') || document.body;
          const textLen = text(main).length;
          const images = [], seen = new Set();
          for (const img of document.querySelectorAll('img')) {
            if (reader && !img.closest(strip) || img.closest(excluded)) continue;
            const lazy = ['data-original','data-src','data-lazy-src','data-url','data-echo','data-lazy','data-actualsrc']
              .map(k=>img.getAttribute(k)).find(s=>s && !/^(?:data:|blob:)/.test(s));
            const raw = lazy || img.currentSrc || img.getAttribute('src');
            if (!raw) continue;
            let u;
            try { u = new URL(raw,document.baseURI); } catch(e) { continue; }
            if (!/^https?:$/.test(u.protocol) || u.username || u.password || seen.has(u.href) ||
                /favicon|\/icons?\/|sprite|emoji|avatar|badge|logo[._/]|loading\.|spinner|pixel\.|1x1|blank\.|spacer|placeholder|banner|\/ads?\//i.test(u.href)) continue;
            const w = Number(img.getAttribute('width')) || img.naturalWidth || img.width || 0;
            const h = Number(img.getAttribute('height')) || img.naturalHeight || img.height || 0;
            const valid = Math.min(w,h)>=240 && (Math.min(w,h)>=480 || Math.max(w,h)/Math.min(w,h)<3.5);
            if (!valid && !(reader && (lazy || !w || !h))) continue;
            seen.add(u.href);
            images.push({url:u.href,w:valid?w:0,h:valid?h:0,strip:!!reader});
            if (images.length>=400) break;
          }
          const toc = document.querySelector('.chaplist-box,.chapter-list,.chapter_list,#chapterList,.catalog,.mulu');
          let kind = 'unknown';
          if (reader && (images.length || textLen<200)) kind='manga';
          else if (!toc || document.querySelector('article,#chaptercontent,.novel-content,.chapter-content')) {
            if (textLen>=200) kind='novel';
            else if (images.length>=3 || images.length && textLen<80) kind='manga';
          }
          return JSON.stringify({kind,title,images,textLen,imgCount:images.length,current:location.href});
        })();
    """.trimIndent()
}

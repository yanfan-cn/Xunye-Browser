package io.legado.app.browser.engine

import java.net.URLDecoder
import java.util.Locale

/**
 * SPEC-279/280: page scroll telemetry + restore helpers shared by both browser flavors.
 *
 * The page posts one console line per animation-frame scroll sample (about 30fps):
 * `BROWSESTH_SCROLLSTATE:{y}|{max}|{velocity}|{urlEncodedHref}|{leaving}|{blocksPull}`.
 * Using `location.href` from the page (not the client's last URL) keeps the
 * memory keyed to the document that actually scrolled, even while a new load
 * is already committing.
 */
object BrowserScrollBridge {

    const val STATE_PREFIX = "BROWSESTH_SCROLLSTATE:"

    /** CSS px/second; below this a slow reading scroll must not show the handle. */
    const val FAST_SCROLL_PX_PER_SEC = 1200

    /** Keep correcting after images grow the document, but only this long. */
    const val RESTORE_WINDOW_MS = 2400L

    /** Hide the handle after this much idle time (dragging keeps it visible). */
    const val HIDE_AFTER_MS = 5000L

    private const val MAX_STATE_CHARS = 16_384

    fun parse(payload: String): BrowserScrollMetrics? {
        if (payload.length > MAX_STATE_CHARS) return null
        val parts = payload.split('|')
        if (parts.size < 4) return null
        val y = parts[0].trim().toIntOrNull() ?: return null
        val max = parts[1].trim().toIntOrNull() ?: return null
        val velocity = parts[2].trim().toIntOrNull() ?: 0
        val href = runCatching {
            URLDecoder.decode(parts[3], Charsets.UTF_8.name())
        }.getOrNull()?.trim().orEmpty()
        if (href.isEmpty()) return null
        if (!href.startsWith("http://") && !href.startsWith("https://")) return null
        return BrowserScrollMetrics(
            url = href,
            y = y.coerceAtLeast(0),
            max = max.coerceAtLeast(0),
            velocity = velocity.coerceIn(-100_000, 100_000),
            leaving = parts.getOrNull(4)?.trim() == "1",
            blocksPull = parts.getOrNull(5)?.trim() == "1",
        )
    }

    /** Injectable hook. Safe to call again after same-document navigations. */
    val HOOK_JS: String = """
        (function(){
          if(window.__xunyeScrollBridge){
            try{window.__xunyeScrollBridge.report(false);}catch(e){}
            return;
          }
          try{if('scrollRestoration' in history)history.scrollRestoration='manual';}catch(e){}
          function now(){return (window.performance&&performance.now)?performance.now():Date.now();}
          function docEl(){return document.scrollingElement||document.documentElement||document.body;}
          function pickBox(){
            var de=docEl();
            var winMax=de?(de.scrollHeight-(window.innerHeight||0)):0;
            if(winMax>8)return {el:null,win:true,max:winMax};
            var best=null,bestMax=0;
            var nodes=document.body?document.body.querySelectorAll('*'):[];
            var limit=Math.min(nodes.length,500);
            for(var i=0;i<limit;i++){
              var e=nodes[i];
              if(!e||e.clientHeight<40)continue;
              var m=e.scrollHeight-e.clientHeight;
              if(m<=bestMax)continue;
              var st=null;
              try{st=window.getComputedStyle(e);}catch(x){continue;}
              var oy=st.overflowY;
              if(oy==='auto'||oy==='scroll'||oy==='overlay'){best=e;bestMax=m;}
            }
            if(best)return {el:best,win:false,max:bestMax};
            return {el:null,win:true,max:winMax>0?winMax:0};
          }
          var box=null,lastY=0,lastDir='',lastSample=null,lastPaint=0,rafId=0,stopTimer=null;
          var lastHref='',lastHrefEncoded='',boxHref='';
          function currentBox(force){
            // Do not rescan the DOM on a timer: on a heavy page that scan is a
            // visible hitch. Rescan only on first use, explicit reset, or URL change.
            var h='';
            try{h=location.href||'';}catch(e){}
            if(force||!box||h!==boxHref){box=pickBox();boxHref=h;}
            return box;
          }
          function readY(b){
            try{
              if(b.win)return window.scrollY||0;
              return b.el?b.el.scrollTop:0;
            }catch(e){box=null;return 0;}
          }
          function report(leaving,blocksPull){
            var b=currentBox(false);
            var y=Math.round(readY(b));
            var m=Math.round(b.max||0);
            if(m<0)m=0;
            var t=now();
            var v=0;
            if(lastSample&&t-lastSample.t>=16&&t-lastSample.t<=400){
              v=Math.round((y-lastSample.y)*1000/(t-lastSample.t));
            }
            lastSample={t:t,y:y};
            var href='';
            try{href=location.href||'';}catch(e){}
            if(!href)return;
            if(href!==lastHref){
              lastHref=href;
              lastHrefEncoded=encodeURIComponent(href);
            }
            console.log('BROWSESTH_SCROLLSTATE:'+y+'|'+m+'|'+v+'|'+lastHrefEncoded+'|'+(leaving?1:0)+(blocksPull?'|1':''));
          }
          function scheduleReport(){
            if(rafId)return;
            rafId=requestAnimationFrame(function(t){
              rafId=0;
              if(t-lastPaint>=32){
                lastPaint=t;
                report(false);
              }else{
                scheduleReport();
              }
            });
          }
          function scrollToFraction(f){
            f=Number(f);
            if(!isFinite(f))return;
            f=Math.max(0,Math.min(1,f));
            var b=currentBox(false);
            var y=Math.round((b.max||0)*f);
            try{
              if(b.win)window.scrollTo(0,y);else if(b.el)b.el.scrollTop=y;
            }catch(e){box=null;}
          }
          function onScroll(){
            var b=currentBox(false);
            var y=readY(b);
            var d=y-lastY;
            if(d>24&&lastDir!=='down'){lastDir='down';console.log('BROWSESTH_SCROLL:down');}
            else if(d<-24&&lastDir!=='up'){lastDir='up';console.log('BROWSESTH_SCROLL:up');}
            if(Math.abs(d)>2)lastY=y;
            scheduleReport();
            if(stopTimer)clearTimeout(stopTimer);
            stopTimer=setTimeout(function(){report(false);},120);
          }
          // Observe only. An inner scroller, editor or site with its own overscroll
          // policy can veto this drag. A page message can never initiate a reload.
          window.addEventListener('touchstart',function(event){
            if(event.touches.length!==1)return;
            if((window.scrollY||0)>0 || readY(currentBox(false))>0){
              report(false,true);return;
            }
            for(var el=event.target;el&&el.nodeType===1;el=el.parentElement){
              var style=window.getComputedStyle(el);
              if(el.isContentEditable || /^(INPUT|TEXTAREA|SELECT|VIDEO)$/.test(el.tagName) ||
                 style.overscrollBehaviorY==='contain' || style.overscrollBehaviorY==='none' ||
                 style.touchAction==='none' || style.touchAction==='pan-x' ||
                 (el.scrollTop>0 && /^(auto|scroll|overlay)$/.test(style.overflowY))){
                report(false,true);return;
              }
            }
          },{passive:true,capture:true});
          window.addEventListener('scroll',onScroll,{passive:true});
          document.addEventListener('scroll',function(event){
            if(box && !box.win && event.target===box.el)onScroll();
          },{passive:true,capture:true});
          window.addEventListener('pagehide',function(){report(true);},true);
          document.addEventListener('visibilitychange',function(){
            if(document.visibilityState==='hidden')report(true);
          },true);
          window.addEventListener('pageshow',function(){
            var b=currentBox(true);lastY=readY(b);lastSample=null;lastPaint=0;
          },true);
          window.addEventListener('resize',function(){box=null;},{passive:true});
          window.__xunyeScrollBridge={report:report,scrollToFraction:scrollToFraction};
        })();
    """.trimIndent()

    /** Restore a recorded position, waiting for lazy content but yielding to the user. */
    fun restoreScript(scrollY: Int): String {
        val target = scrollY.coerceAtLeast(0)
        return """
            (function(){
              var target=$target,cancelled=false,box=null,boxAt=0,timer=0;
              var deadline=Date.now()+${RESTORE_WINDOW_MS};
              try{if('scrollRestoration' in history)history.scrollRestoration='manual';}catch(e){}
              function cancel(){cancelled=true;if(timer){clearTimeout(timer);timer=0;}}
              window.addEventListener('touchstart',cancel,{passive:true,once:true});
              window.addEventListener('wheel',cancel,{passive:true,once:true});
              window.addEventListener('keydown',cancel,{once:true});
              function docEl(){return document.scrollingElement||document.documentElement||document.body;}
              function pickBox(){
                var de=docEl();
                var winMax=de?(de.scrollHeight-(window.innerHeight||0)):0;
                if(winMax>8)return {el:null,win:true,max:winMax};
                var best=null,bestMax=0;
                var nodes=document.body?document.body.querySelectorAll('*'):[];
                var limit=Math.min(nodes.length,500);
                for(var i=0;i<limit;i++){
                  var e=nodes[i];
                  if(!e||e.clientHeight<40)continue;
                  var m=e.scrollHeight-e.clientHeight;
                  if(m<=bestMax)continue;
                  var st=null;
                  try{st=window.getComputedStyle(e);}catch(x){continue;}
                  var oy=st.overflowY;
                  if(oy==='auto'||oy==='scroll'||oy==='overlay'){best=e;bestMax=m;}
                }
                if(best)return {el:best,win:false,max:bestMax};
                return {el:null,win:true,max:winMax>0?winMax:0};
              }
              function current(force){
                var t=Date.now();
                if(force||!box||t-boxAt>1200){box=pickBox();boxAt=t;}
                return box;
              }
              function maxNow(b){
                try{
                  if(b.win){var de=docEl();return Math.max(0,(de?de.scrollHeight:0)-(window.innerHeight||0));}
                  return b.el?Math.max(0,b.el.scrollHeight-b.el.clientHeight):0;
                }catch(e){box=null;return 0;}
              }
              function readY(b){
                try{return b.win?(window.scrollY||0):(b.el?b.el.scrollTop:0);}catch(e){box=null;return 0;}
              }
              function schedule(){
                if(cancelled||timer)return;
                var left=deadline-Date.now();
                if(left<=0)return;
                timer=setTimeout(function(){timer=0;tick();},Math.min(100,left));
              }
              function tick(){
                if(cancelled)return;
                var b=current(false);
                var max=maxNow(b);
                var y=readY(b);
                // SPEC-279 R3: never write 0 while the document height is still
                // unknown. A transient max=0 used to fight the kernel's own restore.
                if(target>0 && max>8 && Math.abs(y-target)>3){
                  try{
                    var want=Math.min(target,max);
                    if(b.win)window.scrollTo(0,want);else if(b.el)b.el.scrollTop=want;
                  }catch(e){box=null;}
                }
                if(Date.now()<deadline){
                  schedule();
                }else{
                  try{if(window.__xunyeScrollBridge)window.__xunyeScrollBridge.report(false);}catch(e){}
                }
              }
              window.addEventListener('scroll',function(){if(!cancelled)schedule();},{passive:true});
              window.addEventListener('pageshow',function(){if(!cancelled)schedule();},true);
              tick();
            })();
        """.trimIndent()
    }

    /** Drag mapping for the fast-scroll handle (0f..1f). */
    fun scrollToFractionScript(fraction: Float): String {
        val value = String.format(Locale.US, "%.5f", fraction.coerceIn(0f, 1f))
        return """
            (function(){
              var f=$value;
              var bridge=window.__xunyeScrollBridge;
              if(bridge&&typeof bridge.scrollToFraction==='function'){
                bridge.scrollToFraction(f);return;
              }
              var box=null;
              function docEl(){return document.scrollingElement||document.documentElement||document.body;}
              function pickBox(){
                var de=docEl();
                var winMax=de?(de.scrollHeight-(window.innerHeight||0)):0;
                if(winMax>8)return {el:null,win:true,max:winMax};
                var best=null,bestMax=0;
                var nodes=document.body?document.body.querySelectorAll('*'):[];
                var limit=Math.min(nodes.length,500);
                for(var i=0;i<limit;i++){
                  var e=nodes[i];
                  if(!e||e.clientHeight<40)continue;
                  var m=e.scrollHeight-e.clientHeight;
                  if(m<=bestMax)continue;
                  var st=null;
                  try{st=window.getComputedStyle(e);}catch(x){continue;}
                  var oy=st.overflowY;
                  if(oy==='auto'||oy==='scroll'||oy==='overlay'){best=e;bestMax=m;}
                }
                if(best)return {el:best,win:false,max:bestMax};
                return {el:null,win:true,max:winMax>0?winMax:0};
              }
              box=pickBox();
              var y=Math.round((box.max||0)*f);
              try{
                if(box.win)window.scrollTo(0,y);else if(box.el)box.el.scrollTop=y;
              }catch(e){}
            })();
        """.trimIndent()
    }
}

data class BrowserScrollMetrics(
    val url: String,
    val y: Int,
    val max: Int,
    val velocity: Int,
    val leaving: Boolean,
    val blocksPull: Boolean = false,
) {
    val fraction: Float
        get() = if (max <= 0) 0f else (y.toFloat() / max).coerceIn(0f, 1f)
}

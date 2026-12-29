package com.aomdwn.browser

import org.json.JSONArray
import org.json.JSONObject

data class MediaItem(val kind: String, val url: String, val label: String, val size: Long)

object MediaSniffer {
    const val JS = """
(function(){
  function abs(u){ try { return new URL(u, document.baseURI).href } catch(e){ return u } }

  function scan(){
    var out = [];
    // Pages often embed the real media in a same-origin iframe (viewers, previews), so scan those too.
    var docs = [document];
    try {
      document.querySelectorAll('iframe').forEach(function(f){
        try { if (f.contentDocument) docs.push(f.contentDocument); } catch(e){}
      });
    } catch(e){}
    function each(sel, fn){ docs.forEach(function(d){ try { d.querySelectorAll(sel).forEach(fn); } catch(e){} }); }
    function add(kind, url, label, size){ if(!url) return; if(url.indexOf('data:')===0) return; out.push({kind:kind,url:abs(url),label:label||'',size:size||0}); }

    each('video, source', function(v){
      if (v.tagName === 'VIDEO') {
        add('video', v.currentSrc || v.src, (v.title||document.title||'').slice(0,60), 0);
        try { v.querySelectorAll('source').forEach(function(s){ add('video', s.src, '', 0); }); } catch(e){}
      } else {
        var t = (v.type||'').toLowerCase();
        if (t.indexOf('video') >= 0) add('video', v.src, '', 0);
        else if (t.indexOf('audio') >= 0) add('audio', v.src, '', 0);
      }
    });
    each('audio', function(a){ add('audio', a.currentSrc || a.src, '', 0); });
    each('a[href]', function(a){
      var h = a.href.toLowerCase();
      if (/\.(mp4|m3u8|mp3|m4a|webm|mkv|pdf|zip|apk|jpg|jpeg|png|gif|webp)(\?|$)/.test(h)) {
        var kind = /\.(mp3|m4a)(\?|$)/.test(h) ? 'audio' : /\.(jpg|jpeg|png|gif|webp)(\?|$)/.test(h) ? 'image' : /\.(pdf|zip|apk)(\?|$)/.test(h) ? 'file' : 'video';
        add(kind, h, a.textContent ? a.textContent.trim().slice(0,60) : '', 0);
      }
    });
    var imgs = [];
    docs.forEach(function(d){ try { d.querySelectorAll('img').forEach(function(i){ imgs.push(i); }); } catch(e){} });
    var big = 0;
    imgs.forEach(function(im){
      if (im.naturalWidth >= 400 && big < 20) { add('image', im.currentSrc || im.src, im.alt||'', 0); big++; }
    });
    var seen = {}, uniq = [];
    out.forEach(function(o){ if(!seen[o.url]){ seen[o.url]=1; uniq.push(o); } });
    if (window.AOMDWN && window.AOMDWN.onMedia) window.AOMDWN.onMedia(JSON.stringify(uniq.slice(0,60)));
  }

  window.__aomScan = scan;
  scan();

  // Pages that inject their content after load (viewers, previews) need a second look:
  // watch the DOM and rescan, debounced, instead of scanning once.
  try {
    if (!window.__aomObserver) {
      var timer = null;
      window.__aomObserver = new MutationObserver(function(){
        if (timer) clearTimeout(timer);
        timer = setTimeout(function(){ try { scan(); } catch(e){} }, 1000);
      });
      window.__aomObserver.observe(document.documentElement, {childList:true, subtree:true});
    }
  } catch(e){}
})();
"""

    fun parse(json: String): List<MediaItem> {
        val list = ArrayList<MediaItem>()
        runCatching {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o: JSONObject = arr.getJSONObject(i)
                list.add(MediaItem(o.optString("kind", "file"), o.optString("url"), o.optString("label"), o.optLong("size", 0)))
            }
        }
        return list
    }
}

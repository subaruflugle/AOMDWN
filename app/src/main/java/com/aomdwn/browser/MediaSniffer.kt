package com.aomdwn.browser

import org.json.JSONArray
import org.json.JSONObject

data class MediaItem(val kind: String, val url: String, val label: String, val size: Long)

object MediaSniffer {
    const val JS = """
(function(){
  function abs(u, base){ try { return new URL(u, base || document.baseURI).href } catch(e){ return u } }

  function scan(){
    var out = [];
    // Pages often embed the real media in a same-origin iframe (viewers, previews), so scan those too.
    var docs = [document];
    try {
      document.querySelectorAll('iframe').forEach(function(f){
        try { if (f.contentDocument) docs.push(f.contentDocument); } catch(e){}
      });
    } catch(e){}
    function each(sel, fn){ docs.forEach(function(d){ try { d.querySelectorAll(sel).forEach(function(el){ fn(el, d); }); } catch(e){} }); }
    function add(kind, url, label, size, base){ if(!url) return; if(url.indexOf('data:')===0) return; out.push({kind:kind,url:abs(url, base),label:label||'',size:size||0}); }

    each('video, source', function(v, d){
      var base = d.baseURI;
      if (v.tagName === 'VIDEO') {
        add('video', v.currentSrc || v.src, (v.title||document.title||'').slice(0,60), 0, base);
        try { v.querySelectorAll('source').forEach(function(s){ add('video', s.src, '', 0, base); }); } catch(e){}
      } else {
        var t = (v.type||'').toLowerCase();
        if (t.indexOf('video') >= 0) add('video', v.src, '', 0, base);
        else if (t.indexOf('audio') >= 0) add('audio', v.src, '', 0, base);
      }
    });
    each('audio', function(a, d){ add('audio', a.currentSrc || a.src, '', 0, d.baseURI); });
    each('a[href]', function(a, d){
      var raw = a.href || '';
      var h = raw.toLowerCase();
      if (!/\.(mp4|m3u8|mp3|m4a|webm|mkv|pdf|zip|apk|jpg|jpeg|png|gif|webp)(\?|$)/.test(h)) return;
      var kind = /\.(mp3|m4a)(\?|$)/.test(h) ? 'audio' : /\.(jpg|jpeg|png|gif|webp)(\?|$)/.test(h) ? 'image' : /\.(pdf|zip|apk)(\?|$)/.test(h) ? 'file' : 'video';
      var label = a.textContent ? a.textContent.trim().slice(0,60) : '';
      // A wiki "File:" link ends with the file's own name but it is a description page, not the
      // file. For images take the real <img> next to it (no redirect, real Content-Length); for
      // everything else ask Special:FilePath, which redirects to the file itself.
      if (/\/wiki\/[^\/]*(File|Image|Datei|Fichier|ملف):/i.test(raw)) {
        if (kind === 'image') {
          var scope = a.closest('figure') || a.parentElement;
          var im = scope ? scope.querySelector('img') : null;
          var src = im ? (im.currentSrc || im.getAttribute('src')) : '';
          if (src) { add('image', src, label, 0, d.baseURI); return; }
        }
        var parts = raw.split('/wiki/');
        var name = parts.length > 1 ? parts[1] : '';
        name = name.substring(name.indexOf(':') + 1);
        if (name) add(kind, parts[0] + '/wiki/Special:FilePath/' + name, label, 0, d.baseURI);
        return;
      }
      add(kind, a.getAttribute('href') || raw, label, 0, d.baseURI);
    });
    var imgs = [];
    docs.forEach(function(d){ try { d.querySelectorAll('img').forEach(function(i){ imgs.push([i, d.baseURI]); }); } catch(e){} });
    var big = 0;
    // Decoration is not a download: logos, icons, avatars, spacers and small thumbnails are skipped,
    // so a page with nothing but chrome does not light up the floating button.
    function junk(im){
      try {
        var src = im.currentSrc || im.getAttribute('src') || '';
        if (/\.svg(\?|$)/i.test(src)) return true;
        if (im.closest('header, nav, footer, aside, [role="banner"], [role="navigation"], [class*="logo"], [class*="avatar"], [class*="icon"], [class*="sprite"], [class*="badge"], [class*="emoji"]')) return true;
        var w = im.naturalWidth, h = im.naturalHeight;
        if (w < 200 || h < 120) return true;
        if (w * h < 200000) return true;
        return false;
      } catch(e){ return true; }
    }
    imgs.forEach(function(pair){
      var im = pair[0];
      var inFig = false;
      try { inFig = !!(im.closest('figure') || im.closest('.thumb') || im.closest('.thumbinner')); } catch(e){}
      if (junk(im)) return;
      var ok = inFig ? (im.naturalWidth >= 300) : (im.naturalWidth >= 700 && im.naturalHeight >= 400);
      if (ok && big < 20) { add('image', im.currentSrc || im.getAttribute('src'), im.alt||'', 0, pair[1]); big++; }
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

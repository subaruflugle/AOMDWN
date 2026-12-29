package com.aomdwn.browser

import org.json.JSONArray
import org.json.JSONObject

data class MediaItem(val kind: String, val url: String, val label: String, val size: Long)

object MediaSniffer {
    const val JS = """
(function(){
  function abs(u){ try { return new URL(u, document.baseURI).href } catch(e){ return u } }
  var out = [];
  function add(kind, url, label, size){ if(!url) return; if(url.indexOf('data:')===0) return; out.push({kind:kind,url:abs(url),label:label||'',size:size||0}); }
  document.querySelectorAll('video, source').forEach(function(v){
    if (v.tagName === 'VIDEO') {
      add('video', v.currentSrc || v.src, (v.title||document.title||'').slice(0,60), 0);
      v.querySelectorAll('source').forEach(function(s){ add('video', s.src, '', 0); });
    } else {
      var t = (v.type||'').toLowerCase();
      if (t.indexOf('video') >= 0) add('video', v.src, '', 0);
      else if (t.indexOf('audio') >= 0) add('audio', v.src, '', 0);
    }
  });
  document.querySelectorAll('audio').forEach(function(a){ add('audio', a.currentSrc || a.src, '', 0); });
  document.querySelectorAll('a[href]').forEach(function(a){
    var h = a.href.toLowerCase();
    if (/\.(mp4|m3u8|mp3|m4a|webm|mkv|pdf|zip|apk|jpg|jpeg|png|gif|webp)(\?|$)/.test(h)) {
      var kind = /\.(mp3|m4a)(\?|$)/.test(h) ? 'audio' : /\.(jpg|jpeg|png|gif|webp)(\?|$)/.test(h) ? 'image' : /\.(pdf|zip|apk)(\?|$)/.test(h) ? 'file' : 'video';
      add(kind, h, a.textContent ? a.textContent.trim().slice(0,60) : '', 0);
    }
  });
  var imgs = document.querySelectorAll('img');
  var big = 0;
  imgs.forEach(function(im){
    if (im.naturalWidth >= 400 && big < 20) { add('image', im.currentSrc || im.src, im.alt||'', 0); big++; }
  });
  var seen = {}, uniq = [];
  out.forEach(function(o){ if(!seen[o.url]){ seen[o.url]=1; uniq.push(o); } });
  if (window.AOMDWN && window.AOMDWN.onMedia) window.AOMDWN.onMedia(JSON.stringify(uniq.slice(0,60)));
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

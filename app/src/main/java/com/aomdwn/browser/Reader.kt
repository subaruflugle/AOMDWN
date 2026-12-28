package com.aomdwn.browser

/** Pulls the article out of the page (title + main text) for reader mode. */
object Reader {
    const val JS = """
(function(){
  function textLen(el){ return (el.innerText || '').trim().length; }
  var best = null, bestScore = 0;
  var nodes = document.querySelectorAll('article, main, [role=main], div, section');
  for (var i = 0; i < nodes.length; i++) {
    var el = nodes[i];
    var ps = el.querySelectorAll('p');
    if (ps.length < 3) continue;
    var score = 0;
    for (var j = 0; j < ps.length; j++) score += (ps[j].innerText || '').trim().length;
    var linkLen = 0;
    var as = el.querySelectorAll('a');
    for (var k = 0; k < as.length; k++) linkLen += (as[k].innerText || '').length;
    score = score - linkLen * 0.6;
    if (score > bestScore) { bestScore = score; best = el; }
  }
  var title = document.title || '';
  var h1 = document.querySelector('h1');
  if (h1 && h1.innerText) title = h1.innerText.trim();
  var html = best ? best.innerHTML : (document.body ? document.body.innerHTML : '');
  if (window.AOMDWN && window.AOMDWN.onReader) window.AOMDWN.onReader(JSON.stringify({title: title, html: html}));
})();
"""

    fun page(title: String, html: String, night: Boolean, fontPct: Int, readerLabel: String = ""): String {
        val bg = if (night) "#0B0B0C" else "#FFFFFF"
        val fg = if (night) "#EDEDED" else "#111111"
        val dim = if (night) "#9A9A9A" else "#6B6B6B"
        val size = 15.0 * fontPct / 100.0
        return """<!doctype html><html lang="ar" dir="auto"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
html,body{background:$bg;color:$fg;margin:0;padding:0}
.wrap{padding:18px 20px 60px;max-width:760px;margin:0 auto}
h1{font-size:${size + 6}px;line-height:1.6;margin:0 0 6px}
.meta{color:$dim;font-size:12px;margin-bottom:18px}
p{font-size:${size}px;line-height:2;margin:0 0 16px;text-align:justify}
img,video,iframe{max-width:100%;height:auto;border-radius:10px;margin:10px 0}
figure{margin:14px 0}
a{color:$fg}
pre,code{white-space:pre-wrap;word-break:break-word;font-size:${size - 2}px}
blockquote{border-inline-start:3px solid $dim;margin:12px 0;padding:0 12px;color:$dim}
</style></head><body><div class="wrap"><h1>${escape(title)}</h1>
<div class="meta">$readerLabel</div>$html</div></body></html>"""
    }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}

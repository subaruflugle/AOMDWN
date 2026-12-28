package com.aomdwn.browser

/** Forces a dark theme on sites that don't have one. */
object DarkMode {
    const val JS = """
(function(){
  if (window.__aomdwnDark) return;
  window.__aomdwnDark = true;
  var css = 'html{background:#0e0e0f !important}' +
    'body,div,article,section,main,header,footer,nav,aside,ul,ol,li,table,tr,td,th,form{' +
    'background-color:#0e0e0f !important;color:#e6e6e6 !important;border-color:#2c2c2e !important}' +
    'p,span,a,h1,h2,h3,h4,h5,h6,li,td,th,strong,em,blockquote,label,input,textarea,select,button{' +
    'color:#e6e6e6 !important}' +
    'a{color:#9fd0ff !important}' +
    'img,video,picture,svg,canvas{filter:brightness(.86) contrast(1.02)}' +
    'input,textarea,select,button{background-color:#171718 !important;border:1px solid #2c2c2e !important}';
  var s = document.createElement('style');
  s.id = '__aomdwn_dark';
  s.textContent = css;
  (document.head || document.documentElement).appendChild(s);
})();
"""
}

package com.ousis.browser.web

object JsScripts {
    const val COSMETIC_ADBLOCK = """
        (function(){
            if (document.getElementById('ousis-adblock-css')) return;
            var s = document.createElement('style');
            s.id = 'ousis-adblock-css';
            s.textContent = '[class*="ad-banner"],[class*="adsbygoogle"],[id^="google_ads_"],iframe[src*="doubleclick"],iframe[src*="googlesyndication"]{display:none !important;}';
            document.head && document.head.appendChild(s);
        })();
    """

    const val SCAN_ALL_MEDIA = """
        (function(){
            var out = [], seen = {};
            function add(url, type){
                if(!url || url.indexOf('http') !== 0 || seen[url]) return;
                seen[url] = true;
                var name = url.split('?')[0].split('/').pop() || type;
                out.push({url: url, type: type, name: name});
            }
            document.querySelectorAll('img').forEach(function(el){
                var u = el.currentSrc || el.src || '';
                var t = u.toLowerCase().indexOf('.gif') >= 0 ? 'gif' : 'image';
                add(u, t);
            });
            document.querySelectorAll('video').forEach(function(el){
                add(el.currentSrc || el.src || '', 'video');
                el.querySelectorAll('source').forEach(function(s){ add(s.src || '', 'video'); });
            });
            document.querySelectorAll('audio').forEach(function(el){
                add(el.currentSrc || el.src || '', 'audio');
                el.querySelectorAll('source').forEach(function(s){ add(s.src || '', 'audio'); });
            });
            document.querySelectorAll('a[href],link[href]').forEach(function(el){
                var h = el.href || '';
                var l = h.toLowerCase();
                if(l.indexOf('.pdf') >= 0) add(h, 'pdf');
                else if(l.match(/\.(ttf|otf|woff2?)(\?|$)/)) add(h, 'font');
                else if(l.match(/\.(mp3|wav|ogg|m4a|flac)(\?|$)/)) add(h, 'audio');
                else if(l.match(/\.(mp4|webm|mov|mkv)(\?|$)/)) add(h, 'video');
                else if(l.match(/\.gif(\?|$)/)) add(h, 'gif');
            });
            window.OusisBridge.onMediaScanned(JSON.stringify(out));
        })();
    """

    const val DETECT_VIDEO = """
        (function(){
            var vs = document.querySelectorAll('video');
            for (var i = 0; i < vs.length; i++) {
                var u = vs[i].currentSrc || vs[i].src || '';
                if (u.indexOf('http') === 0) { window.OusisBridge.onVideoDetected(u); return; }
                var s = vs[i].querySelector('source');
                if (s && s.src && s.src.indexOf('http') === 0) { window.OusisBridge.onVideoDetected(s.src); return; }
            }
            window.OusisBridge.onVideoDetected('');
        })();
    """

    const val INSPECTOR_ENABLE = """
        (function(){
            if (window.__ousisInspectorOn) return;
            window.__ousisInspectorOn = true;
            window.__ousisLastEl = null;
            window.__ousisClickHandler = function(e){
                e.preventDefault(); e.stopPropagation();
                var el = e.target;
                if (window.__ousisLastEl) window.__ousisLastEl.style.outline = '';
                el.style.outline = '3px solid #1769FF';
                window.__ousisLastEl = el;
                var cs = window.getComputedStyle(el);
                var css = 'color: ' + cs.color + '; background: ' + cs.backgroundColor +
                    '; font-size: ' + cs.fontSize + '; font-weight: ' + cs.fontWeight +
                    '; padding: ' + cs.padding + '; border-radius: ' + cs.borderRadius + ';';
                window.OusisBridge.onElementInspected(el.tagName.toLowerCase(), (el.outerHTML || '').substring(0, 5000), css);
            };
            document.addEventListener('click', window.__ousisClickHandler, true);
        })();
    """

    const val INSPECTOR_DISABLE = """
        (function(){
            if (!window.__ousisInspectorOn) return;
            window.__ousisInspectorOn = false;
            if (window.__ousisLastEl) { window.__ousisLastEl.style.outline = ''; window.__ousisLastEl = null; }
            document.removeEventListener('click', window.__ousisClickHandler, true);
        })();
    """

    const val GET_PAGE_SOURCE = """
        (function(){
            var src = document.documentElement ? document.documentElement.outerHTML : '';
            window.OusisBridge.onPageSource(src.substring(0, 30000));
        })();
    """

    const val GET_PAGE_TEXT = """
        (function(){
            var txt = document.body ? document.body.innerText : '';
            window.OusisBridge.onPageText(txt.substring(0, 3500));
        })();
    """
}

package com.ousis.browser.web

object JsScripts {
    const val COSMETIC_ADBLOCK = """
        (function(){
            if (document.getElementById('ousis-adblock-css')) return;
            var s = document.createElement('style');
            s.id = 'ousis-adblock-css';
            s.textContent = '[class*="ad-banner"],[class*="adsbygoogle"],[id^="google_ads_"],iframe[src*="doubleclick"],iframe[src*="googlesyndication"],[class*="cookie-banner"],[id*="cookie-consent"]{display:none !important;}';
            document.head && document.head.appendChild(s);
        })();
    """

    fun buildCustomCssScript(selectors: List<String>): String {
        if (selectors.isEmpty()) return ""
        val css = selectors.joinToString(",") { it.replace("'", "\\'") } + "{display:none !important;}"
        return """
            (function(){
                var s = document.getElementById('ousis-custom-block');
                if (!s) { s = document.createElement('style'); s.id = 'ousis-custom-block'; (document.head || document.documentElement).appendChild(s); }
                s.textContent = '$css';
            })();
        """.trimIndent()
    }

    const val FORCE_DARK_ON = """
        (function(){
            if (document.getElementById('ousis-force-dark')) return;
            var s = document.createElement('style');
            s.id = 'ousis-force-dark';
            s.textContent = 'html{filter:invert(0.92) hue-rotate(180deg) !important;background:#111 !important;} img,video,canvas,picture,svg,iframe{filter:invert(1) hue-rotate(180deg) !important;}';
            (document.head || document.documentElement).appendChild(s);
        })();
    """

    const val FORCE_DARK_OFF = """
        (function(){
            var s = document.getElementById('ousis-force-dark');
            if (s) s.remove();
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

    const val BLOCK_ELEMENT_ENABLE = """
        (function(){
            if (window.__ousisBlockerOn) return;
            window.__ousisBlockerOn = true;
            window.__ousisBlockHandler = function(e){
                e.preventDefault(); e.stopPropagation();
                var el = e.target;
                if (!el || el === document.body || el === document.documentElement) return;
                var sel = '';
                if (el.id) {
                    sel = '#' + el.id.replace(/[^a-zA-Z0-9_-]/g, '');
                } else if (el.className && typeof el.className === 'string') {
                    var cls = el.className.trim().split(/\s+/).filter(function(c){ return c && c.indexOf(':') < 0; }).slice(0, 2);
                    if (cls.length) sel = el.tagName.toLowerCase() + '.' + cls.join('.');
                }
                if (!sel) sel = el.tagName.toLowerCase();
                el.style.setProperty('display', 'none', 'important');
                window.OusisBridge.onElementBlocked(sel);
            };
            document.addEventListener('click', window.__ousisBlockHandler, true);
        })();
    """

    const val BLOCK_ELEMENT_DISABLE = """
        (function(){
            if (!window.__ousisBlockerOn) return;
            window.__ousisBlockerOn = false;
            document.removeEventListener('click', window.__ousisBlockHandler, true);
        })();
    """

    const val READER_MODE_EXTRACT = """
        (function(){
            var title = document.title || '';
            var article = document.querySelector('article, main, [role="main"]') || document.body;
            var clone = article.cloneNode(true);
            clone.querySelectorAll('script,style,nav,header,footer,aside,iframe,form,button,.ads,.ad,[class*="banner"],[class*="popup"]').forEach(function(n){ n.remove(); });
            var html = clone.innerHTML || '';
            var payload = JSON.stringify({title: title, html: html.substring(0, 45000)});
            window.OusisBridge.onReaderReady(payload);
        })();
    """

    const val GET_PAGE_METADATA = """
        (function(){
            function meta(sel){ var m = document.querySelector(sel); return m ? (m.content || m.href || '') : ''; }
            var data = {
                title: document.title || '',
                description: meta('meta[name="description"]') || meta('meta[property="og:description"]'),
                ogImage: meta('meta[property="og:image"]'),
                canonical: meta('link[rel="canonical"]') || location.href,
                links: document.querySelectorAll('a[href]').length,
                images: document.querySelectorAll('img').length,
                scripts: document.querySelectorAll('script').length
            };
            window.OusisBridge.onMetadataReady(JSON.stringify(data));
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

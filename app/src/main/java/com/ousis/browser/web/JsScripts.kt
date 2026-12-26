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

    const val EXTRACT_IMAGES = """
        (function(){
            var urls = [];
            var seen = {};
            var imgs = document.querySelectorAll('img');
            for (var i = 0; i < imgs.length; i++) {
                var src = imgs[i].currentSrc || imgs[i].src || '';
                if (src && src.indexOf('http') === 0 && !seen[src]) {
                    seen[src] = true;
                    urls.push(src);
                }
            }
            window.OusisBridge.onImagesExtracted(JSON.stringify(urls));
        })();
    """

    const val DETECT_VIDEO = """
        (function(){
            var videos = document.querySelectorAll('video');
            for (var i = 0; i < videos.length; i++) {
                var src = videos[i].currentSrc || videos[i].src;
                if (src && src.indexOf('http') === 0) {
                    window.OusisBridge.onVideoDetected(src);
                    return;
                }
                var source = videos[i].querySelector('source');
                if (source && source.src && source.src.indexOf('http') === 0) {
                    window.OusisBridge.onVideoDetected(source.src);
                    return;
                }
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
                e.preventDefault();
                e.stopPropagation();
                var el = e.target;
                if (window.__ousisLastEl) window.__ousisLastEl.style.outline = '';
                el.style.outline = '3px solid #1769FF';
                window.__ousisLastEl = el;
                var cs = window.getComputedStyle(el);
                var cssSummary = 'color: ' + cs.color + '; background: ' + cs.backgroundColor +
                    '; font-size: ' + cs.fontSize + '; font-weight: ' + cs.fontWeight +
                    '; padding: ' + cs.padding + '; margin: ' + cs.margin +
                    '; border-radius: ' + cs.borderRadius + '; display: ' + cs.display + ';';
                var html = (el.outerHTML || '').substring(0, 6000);
                window.OusisBridge.onElementInspected(el.tagName.toLowerCase(), html, cssSummary);
            };
            document.addEventListener('click', window.__ousisClickHandler, true);
        })();
    """

    const val INSPECTOR_DISABLE = """
        (function(){
            if (!window.__ousisInspectorOn) return;
            window.__ousisInspectorOn = false;
            if (window.__ousisLastEl) {
                window.__ousisLastEl.style.outline = '';
                window.__ousisLastEl = null;
            }
            document.removeEventListener('click', window.__ousisClickHandler, true);
        })();
    """

    const val GET_PAGE_SOURCE = """
        (function(){
            var src = document.documentElement ? document.documentElement.outerHTML : '';
            window.OusisBridge.onPageSource(src.substring(0, 25000));
        })();
    """
}

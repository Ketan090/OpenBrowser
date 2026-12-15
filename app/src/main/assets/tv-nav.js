/*
 * Openbrowser remote-control navigation.
 *
 * Injected into every page. It gives pages a visible D-pad focus ring and
 * spatial movement between links, buttons, fields and players, because most
 * websites assume a mouse or touch screen. It also exposes the tiny __obVideo
 * helper the native fullscreen controls use.
 *
 * It is deliberately dependency-free and defensive: every lookup is guarded so
 * a broken page can never stop the remote from working.
 */
(function () {
    if (window.__obNavReady) return;
    window.__obNavReady = true;

    var FOCUS_CLASS = 'ob-focus';
    var SELECTOR = [
        'a[href]',
        'button',
        'input:not([type=hidden])',
        'select',
        'textarea',
        'summary',
        'video[controls]',
        'audio[controls]',
        '[role=button]',
        '[role=link]',
        '[role=tab]',
        '[role=menuitem]',
        '[tabindex]:not([tabindex="-1"])'
    ].join(',');

    var current = null;
    var editable = null;

    function installStyle() {
        if (document.getElementById('ob-nav-style')) return;
        var style = document.createElement('style');
        style.id = 'ob-nav-style';
        style.textContent =
            '.' + FOCUS_CLASS + '{outline:3px solid #8B5CF6 !important;' +
            'outline-offset:3px !important;' +
            'box-shadow:0 0 0 6px rgba(124,92,255,0.30) !important;' +
            'border-radius:6px !important;}' +
            'html{scroll-padding-top:84px;scroll-padding-bottom:40px;}' +
            '@media (prefers-reduced-motion: reduce){html{scroll-behavior:auto;}}';
        (document.head || document.documentElement).appendChild(style);
    }

    function isVisible(el) {
        if (!el || !el.getBoundingClientRect) return false;
        var r = el.getBoundingClientRect();
        if (r.width < 3 || r.height < 3) return false;
        var s = window.getComputedStyle(el);
        if (!s) return false;
        if (s.visibility === 'hidden' || s.display === 'none') return false;
        if (parseFloat(s.opacity) === 0) return false;
        if (el.getAttribute('aria-hidden') === 'true') return false;
        return true;
    }

    function candidates() {
        var all;
        try {
            all = document.querySelectorAll(SELECTOR);
        } catch (e) {
            return [];
        }
        var out = [];
        for (var i = 0; i < all.length && out.length < 500; i++) {
            var el = all[i];
            if (el.disabled) continue;
            if (el.closest && el.closest('.ob-ignore')) continue;
            if (isVisible(el)) out.push(el);
        }
        return out;
    }

    function box(el) {
        var r = el.getBoundingClientRect();
        return {
            x: r.left + r.width / 2,
            y: r.top + r.height / 2,
            w: r.width,
            h: r.height
        };
    }

    function nearestToViewport() {
        var list = candidates();
        if (!list.length) return null;
        var vx = window.innerWidth / 2;
        var vy = window.innerHeight / 2;
        var best = null;
        var bestDistance = Infinity;
        for (var i = 0; i < list.length; i++) {
            var c = box(list[i]);
            var dx = c.x - vx;
            var dy = c.y - vy;
            var d = dx * dx + dy * dy;
            if (d < bestDistance) {
                bestDistance = d;
                best = list[i];
            }
        }
        return best;
    }

    function nextInDirection(dir) {
        var list = candidates();
        if (!list.length) return null;
        var from = (current && list.indexOf(current) >= 0) ? current : nearestToViewport();
        if (!from) return list[0];
        var a = box(from);
        var best = null;
        var bestScore = Infinity;
        for (var i = 0; i < list.length; i++) {
            var el = list[i];
            if (el === from) continue;
            var b = box(el);
            var dx = b.x - a.x;
            var dy = b.y - a.y;
            var primary;
            var secondary;
            if (dir === 'left') {
                if (dx > -8) continue;
                primary = -dx;
                secondary = Math.abs(dy);
            } else if (dir === 'right') {
                if (dx < 8) continue;
                primary = dx;
                secondary = Math.abs(dy);
            } else if (dir === 'up') {
                if (dy > -8) continue;
                primary = -dy;
                secondary = Math.abs(dx);
            } else {
                if (dy < 8) continue;
                primary = dy;
                secondary = Math.abs(dx);
            }
            // Prefer elements roughly in the same row/column, then the closest.
            var score = primary + secondary * 2.0;
            if (score < bestScore) {
                bestScore = score;
                best = el;
            }
        }
        return best;
    }

    function highlight(el, scroll) {
        if (current && current !== el) {
            try { current.classList.remove(FOCUS_CLASS); } catch (e) { }
        }
        current = el;
        if (!el) return;
        try { el.classList.add(FOCUS_CLASS); } catch (e) { }
        if (scroll !== false) {
            try {
                el.scrollIntoView({block: 'center', inline: 'nearest', behavior: 'smooth'});
            } catch (e) {
                try { el.scrollIntoView(); } catch (ignored) { }
            }
        }
    }

    function isEditable(el) {
        if (!el) return false;
        var tag = el.tagName;
        return tag === 'INPUT' || tag === 'TEXTAREA' || el.isContentEditable === true;
    }

    function openKeyboardFor(el) {
        editable = el;
        var initial = '';
        try {
            if (el.isContentEditable) initial = el.textContent || '';
            else if (typeof el.value === 'string') initial = el.value;
        } catch (e) { }
        if (window.OpenBrowser && window.OpenBrowser.openKeyboard) {
            window.OpenBrowser.openKeyboard(initial);
        }
    }

    function activate(el) {
        if (!el) return;
        if (isEditable(el)) {
            openKeyboardFor(el);
            return;
        }
        try { el.click(); } catch (e) { }
    }

    window.__obSetText = function (text) {
        var el = editable;
        if (!el) return;
        if (el.isContentEditable) {
            el.textContent = text;
        } else {
            el.value = text;
        }
        try { el.dispatchEvent(new Event('input', {bubbles: true})); } catch (e) { }
        try { el.dispatchEvent(new Event('change', {bubbles: true})); } catch (e) { }
        if (el.tagName === 'INPUT') {
            var type = (el.getAttribute('type') || '').toLowerCase();
            var name = (el.getAttribute('name') || '').toLowerCase();
            var isSearch = type === 'search' ||
                name.indexOf('q') === 0 ||
                name.indexOf('query') >= 0 ||
                name.indexOf('search') >= 0;
            if (isSearch && el.form) {
                try {
                    if (el.form.requestSubmit) el.form.requestSubmit();
                    else el.form.submit();
                } catch (e) { }
            }
        }
        editable = null;
    };

    function scrollPage(dir) {
        var h = window.innerHeight || 720;
        var w = window.innerWidth || 1280;
        if (dir === 'down') {
            window.scrollBy(0, h * 0.72);
        } else if (dir === 'up') {
            if ((window.scrollY || 0) <= 4) {
                if (window.OpenBrowser && window.OpenBrowser.reachTop) {
                    window.OpenBrowser.reachTop();
                }
            } else {
                window.scrollBy(0, -h * 0.72);
            }
        } else if (dir === 'left') {
            window.scrollBy(-w * 0.6, 0);
        } else {
            window.scrollBy(w * 0.6, 0);
        }
    }

    // Called from the native side so the remote works even if the WebView
    // swallows the raw key events before they reach the page.
    window.__obNav = function (dir) {
        var next = nextInDirection(dir);
        if (next) highlight(next);
        else scrollPage(dir);
    };

    window.__obActivate = function () {
        if (current) { activate(current); return; }
        var first = nearestToViewport();
        if (!first) return;
        highlight(first, false);
        activate(first);
    };

    // Called when the native toolbar takes focus, so the page does not show a
    // second focus ring behind the address bar.
    window.__obClearFocus = function () {
        if (current) {
            try { current.classList.remove(FOCUS_CLASS); } catch (e) { }
        }
        current = null;
        editable = null;
        try {
            var active = document.activeElement;
            if (active && active !== document.body && active.blur) active.blur();
        } catch (e) { }
    };

    window.__obLinkOptions = function () {
        var el = current && current.closest ? current.closest('a[href]') : null;
        if (el && window.OpenBrowser && window.OpenBrowser.linkOptions) {
            window.OpenBrowser.linkOptions(el.href);
        }
    };

    document.addEventListener('keydown', function (e) {
        if (e.defaultPrevented) return;
        var key = e.key;
        var dir = null;
        if (key === 'ArrowLeft') dir = 'left';
        else if (key === 'ArrowRight') dir = 'right';
        else if (key === 'ArrowUp') dir = 'up';
        else if (key === 'ArrowDown') dir = 'down';

        if (dir) {
            e.preventDefault();
            e.stopPropagation();
            var next = nextInDirection(dir);
            if (next) highlight(next);
            else scrollPage(dir);
            return;
        }

        if (key === 'Enter' || key === ' ' || key === 'Spacebar') {
            // Space on a page with no control should still scroll.
            if (!current && key !== 'Enter') return;
            if (!current) {
                var first = nearestToViewport();
                if (!first) return;
                highlight(first, false);
            }
            e.preventDefault();
            e.stopPropagation();
            activate(current);
        }
    }, true);

    document.addEventListener('contextmenu', function (e) {
        var target = e.target;
        var link = target && target.closest ? target.closest('a[href]') : null;
        if (link && window.OpenBrowser && window.OpenBrowser.linkOptions) {
            e.preventDefault();
            window.OpenBrowser.linkOptions(link.href);
        }
    }, true);

    // Recover if a page re-renders and removes the highlighted element.
    window.setInterval(function () {
        if (current && (!document.body || !document.body.contains(current))) {
            current = null;
        }
    }, 1500);

    function findVideo() {
        var list;
        try {
            list = Array.prototype.slice.call(document.querySelectorAll('video'));
        } catch (e) {
            return null;
        }
        if (!list.length) return null;
        for (var i = 0; i < list.length; i++) {
            if (isVisible(list[i]) && !list[i].paused) return list[i];
        }
        for (var j = 0; j < list.length; j++) {
            if (isVisible(list[j])) return list[j];
        }
        return list[0];
    }

    window.__obVideo = function (action, arg) {
        var v = findVideo();
        if (!v) return null;
        try {
            if (action === 'toggle') {
                if (v.paused) v.play(); else v.pause();
            } else if (action === 'play') {
                v.play();
            } else if (action === 'pause') {
                v.pause();
            } else if (action === 'seek') {
                var limit = isFinite(v.duration) ? v.duration : 1e9;
                v.currentTime = Math.max(0, Math.min(limit, v.currentTime + (arg || 0)));
            } else if (action === 'state') {
                return {
                    playing: !v.paused,
                    current: v.currentTime || 0,
                    duration: isFinite(v.duration) ? v.duration : 0
                };
            }
        } catch (e) {
            return null;
        }
        return null;
    };

    document.addEventListener('play', function (e) {
        if (e.target && e.target.tagName === 'VIDEO' &&
            window.OpenBrowser && window.OpenBrowser.videoPlaying) {
            window.OpenBrowser.videoPlaying();
        }
    }, true);

    document.addEventListener('error', function (e) {
        if (e.target && e.target.tagName === 'VIDEO' &&
            window.OpenBrowser && window.OpenBrowser.videoError) {
            window.OpenBrowser.videoError();
        }
    }, true);

    // ---- hide sticky site headers, reveal near the top edge (Zen-style) ----
    var headerStyle = null;

    function ensureHeaderStyle() {
        if (!document.head) return;
        if (headerStyle && headerStyle.parentNode === document.head) return;
        headerStyle = document.createElement('style');
        headerStyle.id = '__ob_header_style';
        headerStyle.textContent =
            'html.ob-hide-headers .ob-topbar{transform:translateY(-115%)!important;' +
            'opacity:0!important;pointer-events:none!important;' +
            'transition:transform .18s ease,opacity .18s ease!important}' +
            'html.ob-hide-headers.ob-header-peek .ob-topbar{transform:none!important;' +
            'opacity:1!important;pointer-events:auto!important}';
        document.head.appendChild(headerStyle);
    }

    function scanHeaders() {
        var vw = window.innerWidth || 1;
        var vh = window.innerHeight || 1;
        var nodes = document.querySelectorAll(
            'header,nav,[role="banner"],[class*="header" i],[id*="header" i],' +
            '[class*="navbar" i],[id*="navbar" i],[class*="topbar" i],[id*="topbar" i]'
        );
        for (var i = 0; i < nodes.length; i++) {
            var el = nodes[i];
            if (el === document.body || el === document.documentElement) continue;
            var rect = el.getBoundingClientRect();
            if (rect.height === 0 || rect.width < vw * 0.4) continue;
            if (rect.height > vh * 0.3) continue;
            var cs = window.getComputedStyle(el);
            if (cs.position !== 'fixed' && cs.position !== 'sticky') continue;
            if (rect.top > 12) continue;
            el.classList.add('ob-topbar');
        }
    }

    window.__obSetHideHeaders = function (on) {
        ensureHeaderStyle();
        document.documentElement.classList[on ? 'add' : 'remove']('ob-hide-headers');
        if (on) {
            scanHeaders();
            setTimeout(scanHeaders, 800);
            setTimeout(scanHeaders, 2000);
        }
    };

    window.__obPeekHeaders = function (show) {
        document.documentElement.classList[show ? 'add' : 'remove']('ob-header-peek');
    };

    window.addEventListener('mousemove', function (e) {
        if (!document.documentElement.classList.contains('ob-hide-headers')) return;
        if (e.clientY < 48) {
            document.documentElement.classList.add('ob-header-peek');
        } else if (e.clientY > 130) {
            document.documentElement.classList.remove('ob-header-peek');
        }
    }, { passive: true });

    // D-pad users scroll instead of moving a pointer, so bring the site header
    // back whenever the page reaches the top and tuck it away on the way down.
    window.addEventListener('scroll', function () {
        if (!document.documentElement.classList.contains('ob-hide-headers')) return;
        var y = window.scrollY || document.documentElement.scrollTop || 0;
        if (y <= 8) {
            document.documentElement.classList.add('ob-header-peek');
        } else if (y > 96) {
            document.documentElement.classList.remove('ob-header-peek');
        }
    }, { passive: true });

    // ------------------------------------------------------------- reader mode
    // A local, dependency-free readability pass: pick the densest article
    // container, strip site chrome, and lay the text out in a calm column that
    // the existing D-pad navigation can scroll and link-walk.
    var readerNode = null;
    var readerOriginalTitle = null;

    function stripNode(root) {
        var junk = root.querySelectorAll(
            'script,style,noscript,iframe,form,button,input,select,textarea,nav,header,footer,aside,' +
            'svg,video,audio,canvas,object,embed,[aria-hidden="true"],[role="navigation"],[role="banner"],' +
            '[role="complementary"],.ad,.ads,.advert,.advertisement,.share,.sharing,.social,.comments,' +
            '#comments,.newsletter,.subscribe,.related,.promo,.cookie,.breadcrumb'
        );
        for (var i = junk.length - 1; i >= 0; i--) {
            var n = junk[i];
            if (n.parentNode) n.parentNode.removeChild(n);
        }
        var imgs = root.querySelectorAll('img');
        for (var j = 0; j < imgs.length; j++) {
            var im = imgs[j];
            var lazy = im.getAttribute('data-src') || im.getAttribute('data-lazy-src') || im.getAttribute('data-original');
            if (lazy) im.setAttribute('src', lazy);
            im.removeAttribute('srcset');
            im.removeAttribute('sizes');
            im.removeAttribute('loading');
            im.setAttribute('referrerpolicy', 'no-referrer');
        }
    }

    function textWeight(el) {
        if (!el) return 0;
        var t = (el.innerText || el.textContent || '');
        var as = el.getElementsByTagName('a');
        var links = 0;
        for (var i = 0; i < as.length; i++) links += (as[i].innerText || '').length;
        return t.length - links * 1.5;
    }

    function pickArticle() {
        var best = null, bestScore = 0;
        var list = document.querySelectorAll(
            'article,main,[role="main"],.post,.entry-content,.article-body,.article,.post-content,#content'
        );
        for (var i = 0; i < list.length; i++) {
            var s = textWeight(list[i]);
            if (s > bestScore) { bestScore = s; best = list[i]; }
        }
        return (!best || bestScore < 500) ? document.body : best;
    }

    function readerCss(dark) {
        var bg = dark ? '#0e1016' : '#fbfbfd';
        var fg = dark ? '#e8eaf2' : '#16181d';
        var dim = dark ? '#a3a8b8' : '#5b6070';
        var line = dark ? '#252a36' : '#e6e7ee';
        var acc = dark ? '#9d92ff' : '#5b4bd6';
        return '' +
            'html{background:' + bg + ' !important;}' +
            'body.ob-reader-mode{background:' + bg + ' !important;color:' + fg + ' !important;}' +
            'body.ob-reader-mode>*:not(#ob-reader){display:none !important;}' +
            '#ob-reader{position:relative;max-width:720px;margin:0 auto;padding:56px 28px 120px;' +
            'font-family:Georgia,"Noto Serif",serif;font-size:21px;line-height:1.75;color:' + fg + ';' +
            'background:' + bg + ';}' +
            '#ob-reader *{max-width:100%;box-sizing:border-box;}' +
            '#ob-reader .ob-reader-top{font-family:-apple-system,"Segoe UI",Roboto,sans-serif;font-size:14px;' +
            'letter-spacing:.14em;text-transform:uppercase;color:' + dim + ';margin-bottom:18px;display:flex;' +
            'justify-content:space-between;align-items:center;gap:16px;}' +
            '#ob-reader h1,#ob-reader h2,#ob-reader h3,#ob-reader h4{font-family:-apple-system,"Segoe UI",Roboto,sans-serif;' +
            'line-height:1.25;margin:1.5em 0 .55em;color:' + fg + ';}' +
            '#ob-reader h1{font-size:2.05em;letter-spacing:-.01em;margin-top:.35em;}' +
            '#ob-reader h2{font-size:1.45em;}' +
            '#ob-reader h3{font-size:1.18em;}' +
            '#ob-reader p{margin:0 0 1.15em;}' +
            '#ob-reader a{color:' + acc + ';text-decoration:underline;text-underline-offset:3px;}' +
            '#ob-reader img,#ob-reader video{display:block;height:auto;margin:1.6em auto;border-radius:14px;}' +
            '#ob-reader figure{margin:1.6em 0;}' +
            '#ob-reader figcaption{font-family:sans-serif;font-size:.78em;color:' + dim + ';text-align:center;}' +
            '#ob-reader blockquote{margin:1.4em 0;padding:.2em 0 .2em 1.1em;border-left:3px solid ' + line + ';color:' + dim + ';}' +
            '#ob-reader pre,#ob-reader code{font-family:ui-monospace,Consolas,monospace;font-size:.86em;}' +
            '#ob-reader pre{padding:16px;border-radius:12px;background:' + (dark ? '#171b25' : '#f1f2f8') + ';overflow:auto;}' +
            '#ob-reader hr{border:0;border-top:1px solid ' + line + ';margin:2.4em 0;}' +
            '#ob-reader table{width:100%;border-collapse:collapse;font-size:.85em;}' +
            '#ob-reader td,#ob-reader th{border-bottom:1px solid ' + line + ';padding:8px;text-align:left;}' +
            '#ob-reader .ob-reader-close{position:fixed;top:22px;right:22px;z-index:2147483647;' +
            'font-family:-apple-system,"Segoe UI",Roboto,sans-serif;font-size:16px;font-weight:600;color:#fff;' +
            'background:#6d5efc;border:0;border-radius:999px;padding:12px 22px;cursor:pointer;' +
            'box-shadow:0 8px 24px rgba(20,18,60,.28);}' +
            '#ob-reader .ob-reader-close:focus{outline:3px solid #a99dff;outline-offset:3px;}';
    }

    function closeReader(notify) {
        if (!readerNode) return;
        try {
            document.body.classList.remove('ob-reader-mode');
            if (readerNode.parentNode) readerNode.parentNode.removeChild(readerNode);
            var st = document.getElementById('ob-reader-style');
            if (st && st.parentNode) st.parentNode.removeChild(st);
            if (readerOriginalTitle !== null) document.title = readerOriginalTitle;
        } catch (e) { }
        readerNode = null;
        readerOriginalTitle = null;
        if (notify !== false && window.OpenBrowser && window.OpenBrowser.readerState) {
            try { window.OpenBrowser.readerState(false); } catch (e) { }
        }
    }

    window.__obReaderClose = function () { closeReader(true); };

    window.__obReader = function (dark) {
        if (readerNode) { closeReader(true); return false; }
        var source = pickArticle();
        if (!source) return false;
        var clone;
        try {
            clone = source.cloneNode(true);
            stripNode(clone);
        } catch (e) { return false; }
        var text = (clone.innerText || clone.textContent || '').trim();
        if (text.length < 220) return false;

        var overlay = document.createElement('div');
        overlay.id = 'ob-reader';
        var top = document.createElement('div');
        top.className = 'ob-reader-top';
        var brand = document.createElement('span');
        brand.textContent = 'Reader · Openbrowser';
        var exit = document.createElement('button');
        exit.className = 'ob-reader-close';
        exit.type = 'button';
        exit.textContent = 'Exit reader';
        exit.addEventListener('click', function (e) { e.preventDefault(); closeReader(true); });
        top.appendChild(brand);
        top.appendChild(exit);
        overlay.appendChild(top);

        var heading = clone.querySelector('h1');
        if (heading) {
            overlay.appendChild(heading);
        } else {
            var h1 = document.createElement('h1');
            h1.textContent = document.title || '';
            overlay.appendChild(h1);
        }
        while (clone.firstChild) {
            var child = clone.firstChild;
            clone.removeChild(child);
            if (child.nodeType === 1 && /^H1$/i.test(child.tagName)) continue;
            overlay.appendChild(child);
        }

        var style = document.createElement('style');
        style.id = 'ob-reader-style';
        style.textContent = readerCss(!!dark);

        readerOriginalTitle = document.title;
        document.body.appendChild(style);
        document.body.appendChild(overlay);
        document.body.classList.add('ob-reader-mode');
        readerNode = overlay;
        try { window.scrollTo(0, 0); } catch (e) { }
        if (window.OpenBrowser && window.OpenBrowser.readerState) {
            try { window.OpenBrowser.readerState(true); } catch (e) { }
        }
        return true;
    };

    installStyle();
})();

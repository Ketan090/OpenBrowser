package tv.openbrowser.browser

import android.graphics.Color
import tv.openbrowser.core.Urls
import tv.openbrowser.data.Bookmark
import tv.openbrowser.data.Shortcut
import java.util.Locale

/**
 * The internal start page. It is generated from the user's own favourites and
 * bookmarks, uses no network resources and follows the active theme. Links are
 * ordinary anchors so the D-pad navigation script can move through them like
 * any other page.
 */
object StartPage {

    fun html(
        shortcuts: List<Shortcut>,
        bookmarks: List<Bookmark>,
        incognito: Boolean,
        dark: Boolean
    ): String {
        val tiles = StringBuilder()
        shortcuts.forEach { tiles.append(tile(it.title, it.url, it.accent)) }
        bookmarks.take(12).forEach { tiles.append(tile(it.title, it.url, accentFor(it.url))) }

        val badge = if (incognito) {
            "<div class=\"badge\">Incognito session · history and cookies are cleared when you leave</div>"
        } else {
            ""
        }

        val body = if (tiles.isEmpty()) {
            "<p class=\"empty\">Add a favourite on the home screen and it will appear here.</p>"
        } else {
            "<div class=\"grid\">$tiles</div>"
        }

        val themeClass = if (dark) " class=\"dark\"" else ""
        val modeLabel = if (dark) "Dark mode" else "Light mode"

        return """
            <!doctype html>
            <html lang="en">
            <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>Openbrowser</title>
            <style>
            :root{
              color-scheme:light;
              --bg1:#F8F9FE;--bg2:#EDE9FE;
              --logo-in:#F8F9FE;
              --text:#15182B;--muted:#5A6178;--dim:#8B91A6;
              --card:#FFFFFF;--card-border:#E2E6F1;--card-hover:#F3F0FF;
              --shadow:0 18px 44px rgba(31,24,80,.10);
              --badge-bg:rgba(109,74,255,.10);--badge-text:#5B3DF0;
              --search:#FFFFFF;--search-border:#E2E6F1;
              --ring:#6D4AFF;
            }
            body.dark{
              color-scheme:dark;
              --bg1:#070A1C;--bg2:#0B0820;
              --logo-in:#0A0B1E;
              --text:#F5F7FF;--muted:#9AA3C0;--dim:#6B7492;
              --card:rgba(20,26,51,.88);--card-border:#232B4A;--card-hover:#1F274A;
              --shadow:0 18px 44px rgba(0,0,0,.45);
              --badge-bg:rgba(124,92,255,.16);--badge-text:#C4B5FD;
              --search:#0E1428;--search-border:#252E4F;
              --ring:#A78BFA;
            }
            *{box-sizing:border-box}
            body{margin:0;min-height:100vh;color:var(--text);
              font-family:Roboto,"Segoe UI",system-ui,sans-serif;
              background:
                radial-gradient(ellipse at 92% -8%,rgba(124,92,255,.20),transparent 52%),
                radial-gradient(ellipse at -6% 108%,rgba(59,130,246,.16),transparent 50%),
                linear-gradient(155deg,var(--bg1),var(--bg2));}
            .shell{max-width:1160px;margin:0 auto;padding:16px 44px 22px}
            .hero{text-align:center}
            .logo{width:64px;height:64px;border-radius:50%;margin:0 auto 9px;
              display:flex;align-items:center;justify-content:center;
              background:linear-gradient(135deg,#8B5CF6,#3B82F6);
              box-shadow:0 12px 24px rgba(109,74,255,.30)}
            .logo-in{width:39px;height:39px;border-radius:50%;background:var(--logo-in)}
            h1{font-size:34px;margin:0;font-weight:700;letter-spacing:-.025em}
            .sub{color:var(--muted);font-size:15px;margin-top:2px}
            .searchbar{display:flex;align-items:center;gap:14px;max-width:780px;margin:16px auto 0;
              height:56px;padding:0 8px 0 20px;background:var(--search);
              border:1px solid var(--search-border);border-radius:999px;box-shadow:var(--shadow);
              text-decoration:none;color:var(--muted);font-size:17px}
            .searchbar .q{flex:1;min-width:0;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
            .searchbar .go{width:40px;height:40px;border-radius:50%;flex:none;
              background:linear-gradient(135deg,#8B5CF6,#3B82F6);display:flex;
              align-items:center;justify-content:center}
            .quickhead{display:flex;align-items:center;justify-content:space-between;
              max-width:960px;margin:18px auto 9px}
            h2{font-size:19px;margin:0;font-weight:700;letter-spacing:-.01em}
            .seeall{color:var(--muted);text-decoration:none;font-size:14px;padding:6px 4px}
            .seeall:hover{color:var(--ring)}
            .grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(150px,1fr));
              gap:12px;max-width:960px;margin:0 auto}
            a.tile{display:block;padding:13px 10px 10px;border-radius:18px;text-align:center;
              background:var(--card);border:1px solid var(--card-border);color:var(--text);
              text-decoration:none;box-shadow:var(--shadow);transition:transform .12s ease,border-color .12s ease}
            a.tile:hover{border-color:var(--ring);transform:translateY(-2px)}
            .dot{width:44px;height:44px;border-radius:50%;margin:0 auto 7px;display:flex;
              align-items:center;justify-content:center;font-weight:700;font-size:19px;color:#fff}
            .name{display:block;font-size:14px;font-weight:600;white-space:nowrap;
              overflow:hidden;text-overflow:ellipsis}
            .host{display:block;font-size:10.5px;color:var(--muted);white-space:nowrap;
              overflow:hidden;text-overflow:ellipsis;margin-top:2px}
            .empty{color:var(--muted);font-size:14px;text-align:center;max-width:960px;margin:0 auto}
            .badge{display:inline-block;padding:5px 13px;border-radius:100px;
              background:var(--badge-bg);color:var(--badge-text);font-size:12px;margin-top:10px}
            .foot{display:flex;align-items:center;justify-content:space-between;gap:16px;
              max-width:960px;margin:16px auto 0}
            .pill{display:inline-flex;align-items:center;gap:8px;padding:9px 16px;border-radius:100px;
              background:var(--card);border:1px solid var(--card-border);color:var(--muted);
              font-size:13px;box-shadow:var(--shadow)}
            .pill b{color:var(--text);font-weight:600}
            a:focus-visible,button:focus-visible{outline:3px solid var(--ring);outline-offset:3px}
            </style>
            </head>
            <body$themeClass>
            <div class="shell">
              <div class="hero">
                <div class="logo"><span class="logo-in"></span></div>
                <h1>Openbrowser</h1>
                <div class="sub">Browse. Discover. Explore.</div>
                <a class="searchbar" href="#" onclick="if(window.OpenBrowser&amp;&amp;OpenBrowser.openKeyboard){OpenBrowser.openKeyboard('');}return false;">
                  <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">
                    <circle cx="11" cy="11" r="7"/><path d="M20 20l-3.5-3.5"/>
                  </svg>
                  <span class="q">Search or enter a website</span>
                  <span class="go">
                    <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                      <path d="M5 12h13"/><path d="M12 5l7 7-7 7"/>
                    </svg>
                  </span>
                </a>
                $badge
              </div>
              <div class="quickhead">
                <h2>Quick access</h2>
                <a class="seeall" href="openbrowser://bookmarks">See all &rsaquo;</a>
              </div>
              $body
              <div class="foot">
                <div class="pill">
                  <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
                    <circle cx="12" cy="12" r="5"/><path d="M12 1v3M12 20v3M1 12h3M20 12h3M4.2 4.2l2.1 2.1M17.7 17.7l2.1 2.1M19.8 4.2l-2.1 2.1M6.3 17.7l-2.1 2.1"/>
                  </svg>
                  <b>$modeLabel</b>
                </div>
                <div class="pill">
                  <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
                    <path d="M12 2l8 3v6c0 5-3.4 9.4-8 11-4.6-1.6-8-6-8-11V5l8-3z"/>
                    <path d="M9 12l2 2 4-4"/>
                  </svg>
                  Safe Browsing enabled
                </div>
              </div>
            </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun tile(title: String, url: String, accent: Int): String {
        val name = escape(title.ifBlank { Urls.host(url) })
        val host = escape(Urls.host(url))
        val letter = escape(name.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "•")
        val start = hex(accent)
        val end = hex(blend(accent, Color.BLACK, 0.32f))
        return "<a class=\"tile\" href=\"${escapeAttr(url)}\">" +
            "<span class=\"dot\" style=\"background:linear-gradient(135deg,$start,$end)\">$letter</span>" +
            "<span class=\"name\">$name</span>" +
            "<span class=\"host\">$host</span></a>"
    }

    private fun accentFor(url: String): Int {
        val palette = intArrayOf(
            Color.rgb(124, 92, 255),
            Color.rgb(59, 130, 246),
            Color.rgb(34, 211, 238),
            Color.rgb(236, 72, 153),
            Color.rgb(245, 158, 11),
            Color.rgb(74, 222, 128)
        )
        return palette[(url.hashCode() and Int.MAX_VALUE) % palette.size]
    }

    private fun blend(from: Int, to: Int, fraction: Float): Int {
        val f = fraction.coerceIn(0f, 1f)
        fun channel(a: Int, b: Int) = (a + (b - a) * f).toInt().coerceIn(0, 255)
        return Color.rgb(
            channel(Color.red(from), Color.red(to)),
            channel(Color.green(from), Color.green(to)),
            channel(Color.blue(from), Color.blue(to))
        )
    }

    private fun hex(color: Int): String =
        String.format(Locale.US, "#%06X", color and 0xFFFFFF)

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun escapeAttr(value: String): String = escape(value)
}

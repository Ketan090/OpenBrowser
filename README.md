# Openbrowser

A lightweight, open-source web browser for Android TV and Google TV, built for
10-foot screens and remote controls. Native Kotlin views, the system WebView,
SQLite and DownloadManager — no Electron, no bundled Chromium, no telemetry.

**Author:** Ketan Kishor Mahajan
**Version:** 1.2.0
**License:** GPL-3.0-or-later
**Repository:** https://github.com/Ketan090/OpenBrowser

---

## Why it exists

Most TV browsers are either phone browsers stretched onto a television or
locked-down portals. Openbrowser is a real browser with a TV-first interface:
large focus targets, spatial D-pad navigation inside web pages, the TV's own
keyboard, and a memory policy designed for 2 GB TV boxes.

Target devices include low-cost Android TV platforms such as the Realtek
RTD2875 (2 GB RAM, 4× Cortex-A55) and RTD2851 (2 GB RAM, Mali-G31 MP2), as well
as 1.5 GB HD TVs. The app avoids heavy dependencies and keeps at most one live
WebView on low-RAM devices.

## Screenshots

All captures are from the signed release build, driven only with a remote
(D-pad, OK, Back, Menu).

| Home, light | Browser | Start page |
| --- | --- | --- |
| ![Home](docs/screenshots/home-light.png) | ![Browser](docs/screenshots/browser-google.png) | ![Start page](docs/screenshots/start-page.png) |

| Menu | Settings, Display | Mouse pointer |
| --- | --- | --- |
| ![Menu](docs/screenshots/menu-light.png) | ![Settings light](docs/screenshots/settings-display.png) | ![Pointer](docs/screenshots/pointer.png) |

## What's new in 1.2.0

- **Accent colours and wallpapers** under Settings › Display, layered over any
  theme and applied to the whole app immediately.
- **Custom search engine**: pick *Custom* and enter any query URL containing
  `%s` (for example `https://example.com/search?q=%s`).
- **Per-site settings**: from the browser menu, override desktop mode and text
  zoom for the current host, or reset it to the app defaults.
- **Reader mode** (experimental): extracts an article into a calm column with a
  large typeface; exit with Back or the menu.

## Features

### Home
- Clock, date, Wi-Fi status and a large search / URL bar.
- Voice search through the device speech recogniser.
- Favourites with add, remove and reorder; seeded with YouTube, Google,
  Netflix, Disney+, Amazon and an Add Site tile.
- Recent pages and a sidebar for Home, Bookmarks, History, Downloads,
  Incognito and Settings, hidden behind a hamburger button until opened.

### Browsing
- Real WebView browsing with URL and search resolution, HTTPS-first for
  scheme-less addresses.
- Back, forward, stop / reload, progress bar and native error panel.
- Tabs with a tab switcher, recently closed tabs, and LRU eviction of live
  WebViews (1 on low-RAM devices, 3 otherwise). Inactive tabs keep their URL
  and title and reload when selected.
- Desktop / mobile user-agent toggle, text zoom, find in page, share, copy
  link, page info and open in new tab.
- Per-site overrides: desktop mode and zoom can be set for one host without
  changing the rest; *Site settings* in the menu, plus a one-tap reset.
- Reader mode (experimental) turns an article into a single readable column;
  Back or the menu returns the page to normal.
- Popup handling with a block-by-default policy for non-user-initiated popups.
- Site permission prompts for camera, microphone and location; file chooser
  support for uploads.
- Full screen: hides the browser header and system bars; the header returns
  when the page reaches the top or the pointer moves to the top edge.
- Hide website headers: detects fixed and sticky site navigation and slides it
  out of the way, revealing it again near the top edge.
- Mouse pointer: a remote-driven cursor. D-pad moves it, OK clicks, Back exits.

### Video
- HTML5 fullscreen video through `onShowCustomView`.
- Native fullscreen controls: play / pause, seek back 10 s, seek forward 10 s,
  exit. Media keys on the remote are handled too.
- Hardware acceleration is on. Playback inside DRM-protected services depends
  on the device's Widevine level and its WebView build; Openbrowser does not
  add or bypass DRM.
- Video errors are reported without crashing the tab.

### Privacy
- Incognito mode with no history, no cache, no downloads, and cookies and site
  data cleared on exit. See the honest limitations below.
- One-tap clearing of history, cookies, cache, form data and site storage.
- Curated tracker-host blocklist applied to subresources.
- Safe Browsing delegated to the WebView engine (Android 8+).
- Permission prompts for camera, microphone and location.
- No analytics, no accounts, no first-party network calls. Nothing sensitive
  is written to logcat.

### Downloads
- System DownloadManager with progress, size, completed and failed states.
- Cancel, retry, open and clear-finished actions.
- Only downloads started by Openbrowser are listed.

### Settings
- Search engine (Google, DuckDuckGo, Bing, Brave, Startpage, or a custom query
  URL containing `%s`), homepage, theme (Light, Midnight, Aurora, AMOLED),
  desktop mode, default zoom.
- Display: accent colour, wallpaper, full screen and website header hiding.
- Tracker blocking, HTTPS-first, popup blocking, history saving, voice search.
- Text fields open the TV's own keyboard app; Openbrowser does not draw one.
- Clear browsing data, downloads, about, licenses and source link.

## Remote control map

| Context | Key | Action |
| --- | --- | --- |
| Home / lists | D-pad | Move focus |
| Home / lists | OK / Enter | Activate |
| Home / lists | Back | Leave screen / close panel |
| Browser toolbar | Down | Move focus into the page |
| Page | D-pad | Spatial focus between links, buttons and fields |
| Page, at top | Up | Return to the address bar |
| Page | OK on a text field | Open the TV's keyboard app |
| Page | Long-press OK on a link | Link options |
| Browser | Menu | Open the browser menu (also reveals the header in full screen) |
| Mouse pointer | D-pad | Move the cursor |
| Mouse pointer | OK / Enter | Click |
| Mouse pointer | Back | Turn the pointer off |
| Full screen | Pointer at the top edge | Reveal the browser header |
| Video fullscreen | OK | Activate the focused control |
| Video fullscreen | Left / Right | Move between rewind, play and forward |
| Video fullscreen | Media play / pause | Toggle playback |
| Video fullscreen | Back | Exit fullscreen |
| Anywhere | Back | Close overlay → exit fullscreen → page history → close tab → leave |

## Requirements

- Android 6.0 (API 23) or newer; Android TV / Google TV recommended.
- An up-to-date Android System WebView.
- For building: JDK 17, Android SDK Platform 33, Build Tools 33.x.
- Gradle 8.4 is provided through the wrapper.

## Build

```bash
# Debug APK (applicationId tv.openbrowser.debug)
./gradlew assembleDebug

# Release APK (signed when keystore.properties is present)
./gradlew assembleRelease
```

On Windows use `gradlew.bat`.

Outputs:

```
app/build/outputs/apk/debug/app-debug.apk
app/build/outputs/apk/release/app-release.apk
```

A signed, tested build is checked in at `releases/Openbrowser-1.2.0-release.apk`.

### Signing

Create `keystore.properties` in the repository root (it is gitignored):

```properties
storeFile=../signing/openbrowser-release.jks
storePassword=...
keyAlias=openbrowser
keyPassword=...
```

The release build reads it automatically. Without the file Gradle produces an
unsigned release APK. Keep the keystore and passwords safe: Android requires
the same key for every future update of an installed app.

## Install on a TV

```bash
adb connect <tv-ip>:5555
adb install -r app/build/outputs/apk/release/app-release.apk
```

Or copy the APK to the TV and open it with a file manager / Downloader app.
The TV launcher entry uses `LEANBACK_LAUNCHER`; a normal `LAUNCHER` entry is
also present so the app can be started on phones and emulators during
development.

## Privacy model and honest limitations

- **Incognito is best-effort.** Android WebView has one process-wide cookie
  jar. Openbrowser disables cookies and cache during an incognito session and
  clears cookies, WebStorage and form data when it ends, but a normal browsing
  session running at the same time shares that jar. Openbrowser clears it on
  exit, which also signs the user out of normal sites. This is documented in
  the app rather than hidden.
- **Tracker blocking is a curated host list**, not a full EasyList engine. It
  blocks known analytics and ad hosts on subresources; it is not a guarantee.
- **DRM playback is device-dependent.** Widevine L1/L3 availability, codec
  support and WebView version decide whether a service plays. No DRM claims
  are made.
- **Netflix, Prime Video, Disney+ and similar services block every embedded
  browser.** Android WebView cannot play protected (EME/Widevine) video, so
  those sites show "Update required" by design. Openbrowser detects that a
  normal website works and offers *Open in another app* from the menu so the
  TV's native streaming app can take over.
- **The web engine is the system WebView.** Openbrowser uses Android System
  WebView (the updatable Chromium component), not its own engine. It strips the
  `wv` user-agent token so sites see a normal Chrome client, and Settings ›
  About shows the exact engine version and warns when it is older than
  Chrome 120. Update *Android System WebView* from the Play Store on the TV to
  get the newest web platform; without that update very new sites can still
  refuse to run.
- **Safe Browsing** is the WebView engine's built-in feature where available.
  Openbrowser does not ship its own malware database.
- **No extensions, no sync, no accounts.**
- **JavaScript is required** for the D-pad navigation helper and for most
  modern sites. It is always enabled; there is no per-site JS switch.
- **HTTP is allowed** because many TV portals are still plain HTTP. HTTPS-first
  upgrades scheme-less addresses but never rewrites an explicitly typed
  `http://` URL.
- **File uploads** use the system file picker; TV devices without a picker
  show a clear message.

## Architecture

```
app/src/main/java/tv/openbrowser/
  core/        AppSettings, SiteSettings, Url parsing, palettes
  data/        SQLite helpers, bookmark/history/shortcut repositories, favicons
  downloads/   DownloadManager repository and store
  home/        Home screen, favourites, recents
  browser/     BrowserActivity, WebView clients, JS bridge, start page
  library/     Bookmarks / History / Downloads screen
  settings/    Settings and licenses screens
  ui/          Custom views: focus cards, gradient background, sidebar,
               keyboard overlay, dialogs, shared activity base
app/src/main/assets/
  tv-nav.js          injected D-pad focus and video helper
  tracker_hosts.txt  audited tracker host list
```

Key decisions:

- **Native views, not Compose.** Smaller APK, faster cold start, lower RAM.
- **No Room, no OkHttp, no image library.** Plain `SQLiteOpenHelper`, the
  system WebView and DownloadManager keep the method count and memory low.
- **Custom focus rendering.** `FocusCardView` draws its own surface and focus
  ring, so no drawable state lists or elevation shadows are needed.
- **LRU WebView eviction.** A TV box with 2 GB RAM cannot keep many Chromium
  renderers alive; inactive tabs are destroyed and restored from their URL.
- **D-pad navigation inside pages.** `tv-nav.js` adds a visible focus ring and
  spatial movement to ordinary websites, and bridges text fields to the native
  keyboard.

## Performance

Measured on the development emulator (Pixel 6 Pro, API 33, x86_64). Real
low-end TV hardware was not available in this environment; the app is designed
for it (single live WebView on low-RAM devices, no heavy dependencies), but
these numbers are not TV numbers.

| Metric | Result |
| --- | --- |
| Debug APK size | 2.58 MB (2,580,698 bytes) |
| Release APK size | 431 KB (441,696 bytes) |
| Cold start, home screen | 1.27 s median (1.22–1.38 s) |
| Home screen memory (PSS) | 28.3 MB |
| Browser with one page (PSS) | 70.9 MB |

Method: `adb shell am start -W` (three force-stopped runs, median) and
`adb shell dumpsys meminfo` on the signed release build. The debug APK is
larger because it is unminified and carries debug metadata.

## Testing

- Emulator: Pixel 6 Pro API 33, driven entirely with `adb shell input keyevent`
  (D-pad, OK, Back, Menu) to prove no touch is required.
- Pages exercised: the generated start page, Google, YouTube, a news site, a
  video page and an intentionally unreachable host (error panel).
- Release build checked with `apksigner verify`, installed as `tv.openbrowser`,
  and re-tested: home, real page load, tab strip, menu, theme Light → Midnight
  → Light, the hamburger sidebar, the device keyboard, full screen with header
  reveal, website header hiding and the mouse pointer.
- 1.2.0 additions were driven the same way: accent Blue and wallpaper Blush
  applied live; a custom search URL turned a query into
  `example.com/search?q=reader+test`; per-site desktop mode switched the user
  agent on `httpbin.org/user-agent` from Mobile to X11, per-site 150 % zoom
  enlarged the page, and *Reset this site* restored both.
- Real TV testing is still required on the target Realtek boxes; report issues
  with the device model, WebView version and steps.

## Contributing

Bug reports and patches are welcome. Keep the dependency list minimal, keep
every control reachable with a D-pad, and do not add telemetry. By contributing
you agree to license your work under GPL-3.0-or-later.

## License

Copyright (C) 2026 Ketan Kishor Mahajan.

Openbrowser is free software: you can redistribute it and/or modify it under
the terms of the GNU General Public License as published by the Free Software
Foundation, either version 3 of the License, or (at your option) any later
version. See `LICENSE` and `COPYRIGHT`. Third-party notices are in
`THIRD_PARTY.md`.

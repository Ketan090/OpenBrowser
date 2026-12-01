# Third-party components

Openbrowser itself is licensed under GPL-3.0-or-later (see `LICENSE` and
`COPYRIGHT`). It bundles or links the following components. No component
collects analytics, advertising identifiers, or telemetry.

| Component | Version | License | Copyright |
| --- | --- | --- | --- |
| AndroidX Core KTX | 1.10.1 | Apache License 2.0 | The Android Open Source Project |
| AndroidX RecyclerView | 1.3.1 | Apache License 2.0 | The Android Open Source Project |
| Kotlin standard library | 1.9.22 | Apache License 2.0 | JetBrains s.r.o. and Kotlin contributors |
| Kotlin Coroutines (core + Android) | 1.7.3 | Apache License 2.0 | JetBrains s.r.o. and contributors |
| Android System WebView | device-provided | Chromium BSD-style licenses | The Chromium project and contributors |

## Platform components

* **Android System WebView** renders pages. It is supplied and updated by the
  device or Play Store; Openbrowser does not bundle a browser engine.
* **DownloadManager** performs downloads. It is part of Android.
* **SQLite** stores bookmarks, history and favourites. It is part of Android.
* **SpeechRecognizer** powers voice search when the device provides a speech
  service. It is part of Android / Google app.
* The vector icons in `app/src/main/res/drawable` were drawn for this project
  and are covered by the project license.

## Full license texts

* Apache License 2.0: <https://www.apache.org/licenses/LICENSE-2.0>
* GNU General Public License v3.0: see `LICENSE` in this repository.
* Chromium licenses: <https://www.chromium.org/Home/chromium-security/>
  and the WebView "Licenses" screen on the device.

If you distribute a modified APK, keep the GPL notices and make the
corresponding source available as required by GPL-3.0.

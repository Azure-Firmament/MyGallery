# MyGallery — Offline Photo Gallery for Android

A native Kotlin/Jetpack Compose Android gallery project based on the supplied design prototype and build prompt. It uses local image files, stores app preferences on-device, and retains the supplied MyGallery branding.

## Build and install

The debug build is available as a separate APK. The source project can be opened in Android Studio with a current Android SDK installed (API 35 or newer). To rebuild, run `./gradlew assembleDebug`; the project targets Android 8.0 (API 26) and newer. On first launch, grant the requested All files access for full folder scanning and file operations. Limited image access can be used for browsing when that special permission is declined, but file mutations require All files access.

The project was compiled and assembled successfully in the sandbox, and Android Lint completed with warnings (no build errors). The APK was not installed on a physical device or emulator here.

No `INTERNET` permission is declared. WorkManager contributes platform scheduling permissions, including `ACCESS_NETWORK_STATE`, but the app does not request Internet access or perform network requests. The user-provided `IconandSplashScreen.zip` is preserved unchanged in the project root; the source SVGs/PNGs, HTML prototype, and Markdown prompt are retained alongside it.

## Current scope and known simplifications

Implemented: local image scanning with hidden/`.nomedia` exclusion, date-grouped photo grids, album browsing and sorting, selection actions, sharing, viewer/info, local move/copy/rename, app-private Bin with restore/permanent delete and 30-day purge scheduling, theme/zoom preferences, storage permission flow, and the supplied app icon and splash artwork.

Some detailed prototype behaviors remain simplified or incomplete: swipe paging between the root tabs, album drag-and-drop manual reordering, the fast-scroll thumb/date bubble, animated crumple/restore transitions, full gesture-perfect continuous pinch sizing, and actual collage/slideshow/GIF output. The supplied Markdown attachment ends after section 10.5 even though it references later sections; those later details were taken from the HTML prototype where available.

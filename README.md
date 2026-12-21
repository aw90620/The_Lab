# The Wolf

Android app for six-week hybrid programmes (Hybrid ATHX, Full Body Hybrid) with Macros v2 nutrition. Spec: `docs/BUILD_PLAN.md`.

## Build
GitHub Actions builds a signed APK on every push to `main` and attaches it to a GitHub Release on every `v*` tag.
No Android Studio needed. To build locally you need the Android SDK and Gradle 8.11+: `gradle :app:assembleRelease`.

## One-time setup (Phase 0)
1. Run `scripts/make-keystore.sh` once (needs `keytool` from any JDK). Keep `release.keystore` and `signing.properties` somewhere safe outside the repo; they are git-ignored.
2. In the repo: Settings → Secrets and variables → Actions → New repository secret, four times:
   `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
3. Push to `main`. Every push builds and publishes a release `v<VERSION>.<build number>` (VERSION file holds the base, e.g. 1.0) with the APK attached under Releases.

## Install on the phone
Open the Releases page in the phone's browser, download the `.apk`, tap it, and allow the browser to install unknown apps when asked. Updates install over the top and keep your data, because every build is signed with the same key.

### If direct installs are blocked
Android is phasing in developer verification. If the phone refuses the APK:
- **ADB over USB:** enable Developer options → USB debugging, then on a computer with platform-tools: `adb install -r HybridSix-x.y.z.apk`.
- **Advanced flow:** Settings → Security → the one-time "install from unverified developers" flow (name varies by phone), then install as normal.
- **Limited-distribution account:** register a free hobbyist developer account and add the phone's device ID.

## Using the app
- **Train**: today's session. Tick a set to fill in the target and start the rest timer.
- **Fuel**: today's macros by day type, the meal split and a food log.
- **Run**: heart-rate bands, the run progression and the 5 km test.
- **Progress**: sessions, estimated 1RM, bodyweight against the target, and the Sunday check-in with its suggestions.
- **Setup**: every number the app uses, plus Excel export, backup and restore (including a backup from the Six Week Hybrid Log web app).

Back up weekly from Setup → Save backup file. Uninstalling the app wipes its data.

## Layout
- `engine/` pure Kotlin calculations + unit tests (every rule in the plan lives here)
- `app/` Jetpack Compose UI, Room, DataStore
- `docs/` the plan and source files

## iPhone (web app)
The same programme as a web app, in `web/`, deployed to GitHub Pages: open the site in Safari, tap Share → **Add to Home Screen**. It runs full screen and offline, stores logs in the browser, and exports the same Excel file and backups (Android backups restore into it and vice versa). Enable Pages once: repo Settings → Pages → Source: **GitHub Actions**.

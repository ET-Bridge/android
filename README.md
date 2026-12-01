<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" height="96" alt="ETBridge logo">
</p>

<h1 align="center">ETBridge for Android</h1>

<p align="center">
  A fast, native Android client for the ETLab student portal — attendance with bunk-margin maths,
  live timetable, marks, assignments and more, built with Kotlin and Jetpack Compose.
</p>

<p align="center">
  <a href="https://github.com/ET-Bridge/android/releases/latest"><b>⬇ Download the latest APK</b></a>
  ·
  <a href="https://etbridge.nimd.me">Web app</a>
  ·
  <a href="https://github.com/ET-Bridge/webapp">Web app source</a>
</p>

<p align="center">
  <img src="docs/screenshots/dashboard-dark.png" width="200" alt="Dashboard (dark)">
  <img src="docs/screenshots/dashboard-light.png" width="200" alt="Dashboard (light)">
  <img src="docs/screenshots/academics.png" width="200" alt="Academics">
</p>
<p align="center">
  <img src="docs/screenshots/analysis.png" width="200" alt="Academic analysis">
  <img src="docs/screenshots/campus.png" width="200" alt="Campus">
  <img src="docs/screenshots/login.png" width="200" alt="Login">
</p>
<p align="center"><sub>Screenshots use the built-in demo account; all names are fictional.</sub></p>

---

## Contents

- [Features](#features)
- [Install](#install)
- [Updating](#updating)
- [Privacy & security](#privacy--security)
- [Building from source](#building-from-source)
- [Project structure](#project-structure)
- [Release signing](#release-signing)
- [Performance tooling](#performance-tooling)
- [Contributing](#contributing)
- [License & disclaimer](#license--disclaimer)

## Features

**Attendance**
- Per-subject attendance with an animated ring, and the exact number of hours you can **bunk** or must
  **attend** to stay above your target (75% by default, adjustable in Settings)
- *What if…* slider: see your percentage if you skip or attend the next N hours
- Calendar view of every day's attendance, and per-subject class history (absent / present / duty
  leave) with the topics covered in each class
- **Duty leaves from ETLab**: every request ETLab has on record with its dates, hour numbers and
  status, plus the duty-leave hours ETLab credited to each subject (also shown on the subject screen)
- **Duty leave projection**: log approved duty leaves hour by hour and see projected attendance
  immediately; once ETLab records the same date and hour, the entry moves to *Now in ETLab*. Logged
  leaves stay on your phone only — they are never sent to ETLab or your college. The Duty leaves
  screen keeps the two sources apart: *ETLab · official* in green, *Self-reported* separately.
- **Split courses** (a course taught as separate theory and lab batches) show ETLab's combined total
  plus each part's own attended/total hours, as ETLab's app does

**Daily use**
- Live "happening now / up next" class card with a progress bar through the current period
- Week strip + swipeable day-by-day timetable with substitutions, special classes and holidays
- Upcoming series exams and published marks with the class average, filtered by the exam names your
  college uses (Series 1, 2, 3, retests…); assignments (open / submitted / marked) with attachment
  download and online submission where your college allows it
- **Results**, as in ETLab's own app: *Internals* (internal marks per subject) and *University* (SGPA,
  CGPA, credits, grades and attendance per course), for every semester you've been in
- Study materials, faculty directory (call / email), courses with syllabus
  coverage, academic analysis (CGPA, SGPA trend, courses at risk), KTU activity points, fees, surveys,
  notices and circulars

**Native extras**
- Home-screen widgets: *Next class* and *Attendance overview*
- Background sync every 4 hours, with optional notifications when a subject drops below your target,
  when new notices/marks appear, and 10 minutes before each class
- Optional **app lock** (fingerprint, face or screen lock); on Android 13+ app content is also hidden in the recents screen
- Material You colours that follow your wallpaper, plus dark/light themes
- Works offline from the last sync; demo mode to try everything without an account

## Install

ETBridge is distributed as an APK on the [Releases page](https://github.com/ET-Bridge/android/releases).
It needs **Android 8.0 or newer**.

1. On your phone, open the [latest release](https://github.com/ET-Bridge/android/releases/latest) and
   download `ETBridge-vX.Y.Z.apk`.
2. Open the downloaded file. Android will ask you to allow installs from your browser or file manager
   ("Install unknown apps") — allow it for that app only.
3. Tap **Install**, then open ETBridge, pick your college and sign in with your ETLab username and
   password — or tap **Explore the demo**.

> **Verify the download (optional).** Each release lists the APK's SHA-256 checksum and the signing
> certificate fingerprint. On a computer: `sha256sum ETBridge-vX.Y.Z.apk`, and
> `apksigner verify --print-certs ETBridge-vX.Y.Z.apk` should show the certificate SHA-256 digest
> `30:57:B1:31:90:59:14:91:F4:5E:50:47:9F:B2:29:D0:43:E1:59:EA:0E:F7:B1:DA:FC:AD:35:49:FB:38:4B:D9`.

## Updating

From 1.2.0 on, ETBridge updates itself: when a new release is out it shows an **Update available**
dialog (*What's new* lists the changes). Tap **Install** and it downloads the APK from GitHub
Releases with a progress bar and hands it to Android's installer. You can also check from
*Settings → Check for updates*, or from **Check for updates** on the sign-in screen.

If signing in fails with an error that isn't a wrong password or a lost connection (for example
because ETLab changed its login), ETBridge checks for an update straight away and offers it on the
sign-in screen. After five wrong passwords in a row, sign-in pauses briefly (30 s, doubling).

- The first time, Android asks you to allow ETBridge to **Install unknown apps**. After that each
  update needs one confirmation, and on Android 12+ usually none.
- Before installing, the app checks the download's SHA-256 and that it's signed with the same key
  as the installed app. Android enforces the key check as well.
- *Later* hides the prompt for a day and *Skip this version* hides it until the next release. If a
  release says older versions no longer work (for example after an ETLab API change), the prompt
  can't be dismissed.

You can still update by hand: download the newer APK from Releases and install it over the
existing app. Your login and data are kept. Every official release is signed with the same key, so
Android accepts it as an update.

If Android says the app *conflicts with an existing package*, the installed copy was signed with a
different key (for example a build you made yourself). Uninstall it first; note that this deletes
locally logged duty leaves.

## Privacy & security

- **No ETBridge server.** The app talks directly to ETLab's official student API
  (`api2.students.etlab.app`). Your credentials and data never pass through anyone else.
- To keep working if ETLab moves its API again, the app occasionally downloads
  `https://etbridge.nimd.me/etlab-endpoints.json`, a public file naming ETLab's current API host.
  That request carries no token, username or other personal data, and the app only accepts
  `etlab.app` hosts from it.
- To check for updates, the app downloads `https://etbridge.nimd.me/android-update.json` (at most
  twice a day) and, only if you tap *Install*, the APK from GitHub Releases. Neither request carries
  any personal data.
- Your session token is encrypted with an AES-256 key held in the **Android Keystore**; cached ETLab
  data lives in the app's private storage so the app works offline.
- App backups are disabled, so nothing is copied to cloud backups. **Signing out deletes** the
  session, the cache and logged duty leaves.
- Feedback you choose to send (from *More → Something missing or wrong?*) is delivered through
  Web3Forms along with your institute code and username so problems can be reproduced.

## Building from source

Requirements: the Android SDK (platform 37, build-tools) and an internet connection. You don't need
a local JDK with `javac` — Gradle downloads JDK 21 for itself via the Foojay toolchain resolver.

```bash
git clone https://github.com/ET-Bridge/android.git
cd android
echo "sdk.dir=$HOME/Android/Sdk" > local.properties   # path to your Android SDK

./gradlew :app:assembleDebug      # debug APK  → app/build/outputs/apk/debug/
./gradlew :app:assembleRelease    # release APK (minified) → app/build/outputs/apk/release/
./gradlew :app:bundleRelease      # Play Store bundle → app/build/outputs/bundle/release/
./gradlew test                    # unit tests (attendance maths, parsers, reconciliation…)
./gradlew :app:installDebug       # install on a connected device
```

Without a `keystore.properties` file, release builds are signed with the debug key, so anyone can
build and test them (see [Release signing](#release-signing)).

`core/model` contains an opt-in test that decodes real ETLab responses. Save responses as
`<endpoint>.json` in a private folder (never commit them — they contain personal data) and run
`ETLAB_FIXTURES=/path/to/folder ./gradlew :core:model:test`.

## Project structure

| Module | Contents |
|---|---|
| `core/model` | Lenient kotlinx.serialization models of ETLab payloads and formatting helpers |
| `core/domain` | Pure-Kotlin logic: bunk-margin maths, duty-leave projection and reconciliation, schedule, subject history |
| `core/data` | Ktor/OkHttp API client, Room cache (stale-while-revalidate, 4 h), encrypted session, demo data, downloads/uploads |
| `core/designsystem` | Theme (Material You + brand fallback), motion specs and shared components |
| `app` | Screens, navigation, widgets (Glance), background sync and notifications (WorkManager), app lock |
| `baselineprofile` | Baseline Profile generator and Macrobenchmark startup/scroll benchmarks |

**Sync and cache.** `EtlabRepository.refreshAll` runs in the repository's own coroutine scope, so a
sync started from a screen survives that screen being recreated; concurrent calls wait for the
running sync instead of starting another. Each payload is cached in Room under a key from
`EtlabData`. When a model gains fields that older cached rows lack, version its key (e.g.
`attendance_v2`): a missing core entry (profile or attendance) makes the app sync on the next launch.

Tech: Kotlin 2.4, Jetpack Compose (Material 3), Hilt, Ktor, Room, DataStore + Tink, WorkManager,
Glance, Coil 3. `minSdk 26`, `targetSdk 36`.

The attendance maths matches the web app:

```
can miss    = ⌊ P / t − T ⌋              (when P / T ≥ t)
must attend = ⌈ (t·T − P) / (1 − t) ⌉    (when P / T < t)
P = hours present, T = hours conducted, t = target (0.75 by default)
```

## Release signing

Official releases are signed with the project's release key. Signing settings are read from
`keystore.properties` in the project root (git-ignored); copy `keystore.properties.example` and fill
in your keystore path and passwords. **Never commit the keystore or its passwords**, and keep a
backup: without the original key, no future release can install over existing copies.

To publish a new version:

1. Bump `versionCode` (must increase every release) and `versionName` in `app/build.gradle.kts`.
2. Add a `## [X.Y.Z]` section to `CHANGELOG.md`, run `./gradlew test`, and commit.
3. `scripts/release.sh` builds the signed APK, tags `vX.Y.Z`, creates the GitHub release with
   `ETBridge-vX.Y.Z.apk` and its SHA-256, downloads the uploaded asset to check its hash, and only then
   writes `../webapp/public/android-update.json` (the in-app updater's manifest). Needs an
   authenticated [`gh`](https://cli.github.com/). Add `--min-supported <versionCode>` to force older
   versions to update.
4. Review the generated `notes` in `android-update.json` (short lines shown under *What's new*),
   then commit and push the webapp. Users are notified once Cloudflare Pages deploys it.

Builds without `keystore.properties` (debug-key builds) have the self-updater turned off, because
an update signed with the release key couldn't install over them anyway.

## Performance tooling

`baselineprofile` holds a demo-mode user journey shared by:

- `BaselineProfileGenerator` — `./gradlew :app:generateBaselineProfile`
- `StartupBenchmark` / `ScrollBenchmark` — `./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest`

These builds install as a separate package (`me.nimd.etbridge.bench`), so they never replace or wipe
a real install on the device. Known limitation: Android 17 (API 37) builds currently record no runtime
profile and lack the tracing Macrobenchmark needs — use an API 33–36 device or emulator.

## Contributing

Bug reports and pull requests are welcome. Please don't attach screenshots or logs that show real
student data; demo mode reproduces most screens.

## License & disclaimer

Released under the [MIT License](LICENSE).

ETBridge is an independent, community-built open-source project. It is **not affiliated with,
endorsed by or connected to ETLab or Etuwa Concepts**. All product names and trademarks belong to
their respective owners.

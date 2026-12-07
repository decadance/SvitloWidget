# Світлограф · Svitlograf

[Українська](#українська) · [English](#english) · [What this fork changes](#what-this-fork-changes) · [Tech stack](#tech-stack) · [Codebase](#codebase) · [Build](#build)

A fork of [decadance/SvitloWidget](https://github.com/decadance/SvitloWidget). The design and the features are
the original author's. The fork rebuilds the app on Compose Multiplatform, adds an iOS app with the same features,
and keeps up with upstream releases (currently 1.5.1).

| Android | | |
|---|---|---|
| <img src="docs/screenshots/android-app.png" width="260" alt="Android app"> | <img src="docs/screenshots/android-looks.png" width="260" alt="Android widget looks"> | <img src="docs/screenshots/android-widget.png" width="260" alt="Android widget"> |
| **iOS** | | |
| <img src="docs/screenshots/ios-app.png" width="260" alt="iOS app"> | <img src="docs/screenshots/ios-widgets.png" width="260" alt="iOS widgets"> | <img src="docs/screenshots/ios-live-activity.png" width="260" alt="iOS Lock Screen with a Live Activity"> |

---

## Українська

Віджет і застосунок із графіком стабілізаційних відключень світла для вашого регіону та черги. Android та iOS.

**Що вміє**

- Показує, чи є зараз світло, і веде живий відлік до найближчого вимкнення або увімкнення.
- Малює графік на сьогодні й завтра з позначкою «зараз».
- Фактичний стан світла з каналу СвітлоБота поруч із графіком; попереджає, коли факт розходиться з графіком. Канал обирається на мапі СвітлоБота, посиланням або через «Поділитися» з Telegram.
- Підтримує всі регіони, що є в джерелі даних: обираєте регіон і чергу в застосунку.
- Кілька адрес (дім, робота, батьки): кожен віджет показує свою, сповіщення налаштовуються окремо.
- Вигляд віджета на будь-який смак: 15 варіантів Material 3 для розмірів від 1×1 до 4×3 і класичний віджет. Свій вигляд можна обрати для кожного віджета.
- Живий відлік до вимкнення та до появи світла: на Android сповіщення (з чипом у рядку стану на Android 16), на iOS Live Activity на екрані блокування та в Dynamic Island.
- Надсилає сповіщення, коли вийшов графік на завтра або змінився сьогоднішній.
- Нагадує за 5–60 хвилин до вимкнення.
- Попереджає про екстрені відключення, коли графіки не діють.
- Ярлики на іконці застосунку: адреси зі станом світла, оновлення, мапа СвітлоБота.
- Світла й темна тема. Android: кольори Material You зі шпалер (Android 12+), дизайн Material 3 Expressive. iOS: Liquid Glass на iOS 26.
- Українська та англійська мови, вибір мови в застосунку.
- Оновлення прямо в застосунку (Android, версія з GitHub).

**Тільки на iOS**

- Віджети трьох розмірів (малий, середній, великий) і два віджети для екрана блокування.
- Команди для Siri, Spotlight і кнопки дії: оновити графік, відкрити мапу.

**Встановлення**

Android:

1. Завантажте APK зі сторінки [Releases](https://github.com/decadance/SvitloWidget/releases) основного репозиторію. Далі застосунок оновлюватиметься сам.
2. Відкрийте застосунок, оберіть регіон і чергу. Ще адреси додаються кнопкою «Додати адресу».
3. Дозвольте сповіщення, точні нагадування й роботу у фоні (на Xiaomi/MIUI це обов'язково).
4. Додайте віджет на робочий стіл і оберіть, яку адресу він показує. Змінити адресу чи вигляд віджета: довге натискання → «Налаштувати».

iOS: готової збірки в App Store поки немає. Зберіть застосунок із сирців (див. [Build](#build)).

**Звідки дані**

Графіки беруться з відкритого проєкту [UA-power-outages-monitor](https://github.com/chaichuk/UA-power-outages-monitor), який кожні ~5 хвилин збирає їх із сайтів ДТЕК, YASNO та обленерго. Застосунок перевіряє його раз на 15 хвилин на Android і так часто, як дозволяє iOS, на iPhone (близько 7 КБ трафіку). Фактичний стан береться з публічного Telegram-каналу СвітлоБота, який ви обрали для адреси. Якщо джерело відстане, час оновлення на віджеті стане з позначкою ⚠. У разі сумнівів звіряйтеся з офіційним сайтом або ботом свого обленерго.

**Обмеження**

- Коли телефон довго лежить без діла, система може відкладати фонові перевірки, тож сповіщення про новий графік інколи приходить із запізненням. Нагадування перед вимкненням на Android прив'язані до точного будильника, на iOS це заплановані локальні сповіщення.
- На iOS Live Activity оновлюється, лише коли система дає застосунку час (без push-сервера).
- Під час екстрених відключень графіки не діють.

---

## English

A home-screen widget and app with the rolling power outage schedule for your region and group in Ukraine. Android and iOS.

**Features**

- Shows whether the power is on right now, with a live countdown to the next switch.
- Draws today's and tomorrow's schedule with a "now" marker.
- Actual power state from a SvitloBot channel next to the schedule, with a warning when it differs from the schedule. Pick the channel on the SvitloBot map, paste its link or share it from Telegram.
- Works for every region in the data source: pick your region and group in the app.
- Several addresses (home, work, parents): each widget shows its own, with separate notification settings.
- A widget for every taste: 15 Material 3 looks for sizes from 1×1 to 4×3, plus the classic widget. Each widget can have its own look.
- Live countdown to the outage and to power coming back: a notification on Android (with a status bar chip on Android 16), a Live Activity on the iOS Lock Screen and in the Dynamic Island.
- Notifies you when tomorrow's schedule is published or today's changes.
- Reminds you 5–60 minutes before an outage.
- Warns about emergency outages, when schedules don't apply.
- App icon shortcuts: addresses with their power state, Refresh, SvitloBot map.
- Light and dark themes. Android: Material You colours from your wallpaper (Android 12+), Material 3 Expressive design. iOS: Liquid Glass on iOS 26.
- Ukrainian and English, with an in-app language switch.
- In-app updates (Android, GitHub build).

**iOS only**

- Home Screen widgets in three sizes (Small, Medium, Large) and two Lock Screen widgets.
- Siri, Spotlight and Action button commands: refresh the schedule, open the map.

**Install**

Android:

1. Download the APK from [Releases](https://github.com/decadance/SvitloWidget/releases) of the main repository. After that the app updates itself.
2. Open the app and choose your region and group. Add more with "Add address".
3. Allow notifications, exact reminders and background work (required on Xiaomi/MIUI).
4. Add the widget to your home screen and pick which address it shows. To change the address or the look later: long-press → "Reconfigure".

iOS: there is no App Store build yet. Build the app from source (see [Build](#build)).

**Data source**

Schedules come from the open [UA-power-outages-monitor](https://github.com/chaichuk/UA-power-outages-monitor) project, which collects them from DTEK, YASNO and regional oblenergo websites every ~5 minutes. The app checks it every 15 minutes on Android and as often as iOS allows on iPhone (about 7 KB per check). The actual state comes from the public SvitloBot Telegram channel you picked for an address. If the source falls behind, the widget marks the update time with ⚠. When in doubt, check your provider's official site or bot.

**Limitations**

- When the phone sits idle, the system may defer background checks, so a new-schedule notification can arrive late. Pre-outage reminders use exact alarms on Android and scheduled local notifications on iOS.
- On iOS a Live Activity updates only when the system gives the app time (there is no push server).
- During emergency outages schedules don't apply.

---

## What this fork changes

When forked, the app was one Android module: about a dozen large Kotlin files in one package, the app screens in XML
views with Material Components, and the widget built from RemoteViews and XML layouts. The fork changed it step by
step, one ticket per step:

| Ticket | Change |
|---|---|
| [SV-1](../../issues/1) | Dependency and plugin versions moved to a Gradle version catalog |
| [SV-4](../../issues/4) | App UI rewritten from XML views to Jetpack Compose: one activity, Navigation 3 |
| [SV-5](../../issues/5) | Splash screen fixed |
| [SV-8](../../issues/8) | Codebase tidied up: packages by responsibility, small single-purpose files, one composable per file with previews, detekt without suppressions |
| [SV-9](../../issues/9) | Home-screen widget rewritten from RemoteViews + XML to Jetpack Compose Glance, with previews that render in Android Studio |
| [SV-3](../../issues/3) | Project split into three modules for Compose Multiplatform: `:shared` (logic), `:sharedUi` (screens), `:app` (Android); MVVM with multiplatform ViewModels |
| [SV-10](../../issues/10) | Upstream 1.2.2 and 1.3.0 ported (SvitloBot actual state) |
| [SV-11](../../issues/11) | iOS app: native SwiftUI shell with Liquid Glass around the shared Compose screens, WidgetKit widget, Share extension |
| [SV-12](../../issues/12) | Upstream 1.4.0–1.5.1 ported (live countdown, shortcuts, Material 3 widget looks) |
| [SV-14](../../issues/14) | iOS brought to Android 1.5.1: widget looks, Lock Screen widgets, Live Activity, quick actions, App Shortcuts |

Upstream releases come in as real `git merge`s of `upstream/main`, with each change ported into the new structure,
so the next sync only brings new work. Users see the same app as upstream: same screens, texts, looks and data.

---

## Tech stack

| | Android | iOS |
|---|---|---|
| Language | Kotlin 2.5 | Kotlin (shared code) + Swift (shell, widgets, extensions) |
| App UI | Compose Multiplatform 1.13, Material 3 Expressive | The same shared Compose screens; interactive controls are native SwiftUI views (Liquid Glass on iOS 26) |
| Navigation | Navigation 3 | SwiftUI `NavigationStack` |
| Widgets | Jetpack Compose Glance 1.2 | WidgetKit (SwiftUI), App Intents |
| Live countdown | Ongoing notification, `ProgressStyle` on Android 16 | ActivityKit Live Activity, Dynamic Island |
| Background work | WorkManager (15 min), exact alarms | `BGTaskScheduler`, local notifications |
| Networking | `HttpURLConnection` | `NSURLSession` |
| Storage | multiplatform-settings over SharedPreferences, feed JSON file | multiplatform-settings over `NSUserDefaults` in an App Group, feed JSON in the group container |
| Minimum OS | Android 8.0 (API 26), target API 37 | iOS 18, Liquid Glass on iOS 26 |

Shared by both: kotlinx-coroutines, kotlinx-datetime (all schedule math in Kyiv time), kotlinx-serialization-json
(tree API), JetBrains lifecycle ViewModel, Compose resources (uk + en strings, icons).

Build and quality: Gradle 9.6, AGP 9.5 with built-in Kotlin, version catalog (`gradle/libs.versions.toml`); XcodeGen
for the iOS project. detekt and Android lint; tests with JUnit, Robolectric (including PNG renders of the widget and
the screens), `kotlin.test` for the shared modules and Swift Testing for iOS. GitHub Actions runs detekt, the tests and
the Android builds.

---

## Codebase

```
                     :app (Android)              iosApp (Xcode: app, widget, Share extension)
                         │                          │ SvitlografUi.framework (app)
                         │                          │ SvitlografCore.framework (widget, Share)
                         ▼                          ▼
:sharedUi   Compose Multiplatform: screens, components, theme, strings and icons
                         │
                         ▼
:shared     Kotlin Multiplatform, no UI: models, schedule math, feed and SvitloBot parsing,
            storage, sync, ViewModels and UI state, notification and live countdown planning
```

**`:shared`** (`shared/src/commonMain/kotlin/app/svitlograf/`) is the single source of truth for both platforms.

| Package | What's in it |
|---|---|
| `model/` | Places, regions, schedules, SvitloBot channel state, widget size classes and looks |
| `schedule/` | `FeedParser`, `ChannelParser`, `PowerSnapshot` (power now, next switch, today and tomorrow) |
| `storage/` | `PreferenceStorage`, `FeedStorage`, `WidgetStorage` |
| `sync/` | `FeedFetcher`, `ChannelFetcher`, `ChannelChecker`: download the feed and read SvitloBot channels |
| `alert/` | What to announce and when: `ScheduleAnnouncer`, `ReminderPlanner`, `LivePlanner` |
| `ui/` | `MainViewModel`, `WidgetConfigViewModel`, UI state and effects, `StatusState` (what a status view shows), the app shortcut plan |

Platform code sits next to it: `androidMain` (HTTP fetchers, storage factories) and `appleMain` (`NSURLSession`
fetchers, App Group storage and the facades Swift calls: `AppleSync`, `AppleStatus`, `AppleLooks`, `AppleLive`).

**`:sharedUi`** (`sharedUi/src/commonMain/kotlin/app/svitlograf/ui/`) holds the screens (`main/`, `widgetconfig/`,
`channelmap/`), the theme, about 45 components in `component/` (one per file, each with light and dark previews) and
preview fakes in `preview/`. Controls that should look native on iOS (buttons, switches, chips, text fields, pickers) are
`expect` composables: the Android `actual` is Material 3, the iOS `actual` is a SwiftUI view hosted inside the Compose
layout. `iosMain` also has the screen's view controller and the in-app language handling.

**`:app`** (`app/src/main/java/app/svitlograf/`) is everything Android-only:

| Package | What's in it |
|---|---|
| root | `MainActivity`, `WidgetConfigActivity`, the widget receivers, `AlarmReceiver`, `SyncWorker` (class names stay put: launchers and WorkManager store them) |
| `widget/` | The Glance widget: `SvitlografWidget`, its state, layout planner, timeline painter, the 15 looks in `ui/look/` |
| `sync/` | `FeedSynchronizer` (fetch → announce → SvitloBot → widgets and alarms), `SyncScheduler` |
| `alarm/`, `notification/` | Exact alarms, notification channels, the live countdown notification |
| `shortcut/`, `update/`, `localization/` | App icon shortcuts, self-updates (GitHub flavor), per-app language |
| `ui/` | The Android side of the screens: navigation, the SvitloBot map WebView, the `MainPlatform`/`MainHost` implementations |

Two flavors: `github` (sideloaded APK with self-updates) and `play` (Google Play, no self-updates, stricter permissions).

**`iosApp/`** is the Xcode project, generated by XcodeGen from `project.yml`:

| Folder | What's in it |
|---|---|
| `App/` | SwiftUI shell: navigation, the hosted Compose screen, the native SwiftUI controls (`Components/`), map, quick actions, Live Activity control |
| `Shared/` | Code built into the app and its extensions: status views, the widget looks (`Looks/`), sync, notifications, localization |
| `Widget/` | WidgetKit extension: Home Screen and Lock Screen widgets, per-widget address and look, the Live Activity UI (`Live/`) |
| `Intents/` | App Intents: refresh, hide the live countdown, Live Activity attributes |
| `Share/` | Share extension: take a SvitloBot channel link shared from Telegram |
| `Tests/` | Swift Testing tests |

**How it fits together**

- `commonMain` uses no Android or Java APIs. What a platform must supply goes through a small interface (`MainPlatform`
  for the ViewModel, `MainHost` for the screen) or `expect`/`actual`.
- MVVM: a ViewModel exposes a UI state and one-off effects. Every screen is split into a public composable that gathers
  dependencies and a private `*Content` that renders plain data, so previews run on fakes.
- The widget on both platforms, the app's status card and the notifications are computed by the same Kotlin code; the
  Glance and SwiftUI views only draw the result.
- WidgetKit widgets and Live Activities have to be SwiftUI, so they are native. Everything else in the iOS app is shared.

[`AGENTS.md`](AGENTS.md) is the full developer handoff: how sync, widgets, languages and notifications work, the code
style and the release checklist.

---

## Build

### Android

Requires JDK 25 (the Gradle daemon JVM; auto-provisioned by Gradle) and the Android SDK (compileSdk 37.1).

| Flavor | For | Differences |
|---|---|---|
| `github` | sideloaded APK | Self-updates from the Mac mini, `USE_EXACT_ALARM`, direct battery-exemption request |
| `play` | Google Play (AAB) | No self-updates, exact alarms only if the user allows them, battery settings list instead of the direct request |

```sh
./gradlew detekt                                                     # static analysis
./gradlew testGithubDebugUnitTest testPlayDebugUnitTest              # app tests + renders in app/build/renders/<flavor>
./gradlew :shared:testAndroidHostTest :sharedUi:testAndroidHostTest  # shared module tests
./gradlew assembleGithubRelease                                      # APK for sideloading / updates
./gradlew bundlePlayRelease                                          # AAB for Google Play
```

Release signing reads `keystore.properties` (see `keystore.properties.example`). Without it the release build is signed with the debug key. The keystore is not in the repository.

### iOS

Requires macOS with Xcode 27 and [XcodeGen](https://github.com/yonaskolb/XcodeGen) (`brew install xcodegen`). The Xcode
build compiles the Kotlin frameworks through Gradle (`iosApp/scripts/build-kotlin.sh`), so the JDK is needed too.

```sh
cd iosApp && xcodegen generate   # after changing files or project.yml; the .xcodeproj is git-ignored
open Svitlograf.xcodeproj         # run the Svitlograf scheme on a simulator or device
```

To run on a device, put your team in the git-ignored `iosApp/Config/Local.xcconfig` (`DEVELOPMENT_TEAM = …`). No team ID or
certificate is committed.

## Updates (GitHub build)

Same scheme as Sleep Hub: the Mac mini serves `latest.json`, the APKs and the privacy page from `~/services/updates/svitlograf`, published through the existing Cloudflare tunnel at `https://beta.decadance.me/svitlograf/`. The app checks every ~6 hours and when opened, shows "Version X is available", downloads the APK, checks size and SHA-256 and opens the system installer.

```sh
./gradlew assembleGithubRelease   # after bumping versionCode/versionName in app/build.gradle.kts
scripts/publish-update.sh app/build/outputs/apk/github/release/app-github-release.apk release/1.1.0.json
```

The script refuses Play builds and APKs signed with any key other than the release key. Run it on the Mac mini itself with `SVITLO_UPDATES_HOST=local`.

## Google Play

Store listing text, graphics and Play Console answers: [`docs/play/listing.md`](docs/play/listing.md).

Min Android 8.0 (API 26), target Android 17 (API 37). Package: `app.svitlograf`.

## License

[MIT](LICENSE). Schedule data belongs to its sources and is not covered by this license.

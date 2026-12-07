# Svitlograf (Світлограф): project handoff

Android home-screen widget with Ukraine's rolling power-outage schedule for a chosen region and group. Ukrainian and English UI, light/dark Material 3 Expressive, several addresses, notifications, and self-updates for the sideloaded build.

- Repo: https://github.com/decadance/SvitloWidget (public, MIT, owner `decadance`)
- Package / applicationId: `app.svitlograf`
- Current release: **1.5.1** (versionCode **12**), published 2026-12-06, tag `v1.5.1` = `main` @ `d21999d` (GitHub release; update feed serves 1.5.1; Play closed testing Alpha: 1.5.1 sent for review)
- Update feed (live): https://beta.decadance.me/svitlograf/latest.json
- Privacy policy (live): https://beta.decadance.me/svitlograf/privacy.html (contact: viodance@gmail.com)
- Google Play: account `decadance-dev`, app `app.svitlograf` in closed testing (track Alpha, 1.5.1 / 12 in review, 1.4.0 / 10 before it; 12 testers joined, the 14-day test before production access is running). Release notes in Play are uk only (`<uk>` tag).

---

## 1. Rules from the owner (read first)

1. **Never commit, push, tag, create a release or publish an update without the owner's explicit OK.** Prepare everything, show the diff/test results, then wait.
2. Tests must pass on **both** flavors before anything is proposed for merge (see §4).
3. Every user-facing string exists in **both** `values/strings.xml` (en) and `values-uk/strings.xml` (uk). Ukrainian is the primary language.
4. Minimal code comments, short commit messages and release notes. No verbose AI-style text.
5. Shell commands must work in zsh on macOS (the owner's main machine). `scripts/publish-update.sh` also has to keep working from Git Bash on Windows.
6. Never ask the owner to paste passwords or keys into chat. Never commit `keystore.properties`, `*.keystore`, `*.jks` (already in `.gitignore`).
7. Replies to the owner are in Russian; repo docs, code, commit messages are in English; release notes are uk + en.

---

## 2. Repository layout

```
settings.gradle.kts             Three modules: :app → :sharedUi → :shared
shared/                         Kotlin Multiplatform, no Compose: android, iosArm64/iosSimulatorArm64, watchosArm64/watchosSimulatorArm64
  src/commonMain/kotlin/        model/ (incl. the SvitloBot types ChannelLink, ChannelPage, ChannelState, GroupMatch), schedule/ (kotlinx-datetime,
                                kotlinx-serialization-json tree API; FeedParser, ChannelParser), storage/ (PreferenceStorage
                                over multiplatform-settings, FeedStorage over FeedFile), sync/ (FeedFetcher, ChannelFetcher + ChannelChecker),
                                localization/AppLanguage, ui/ (UiClock, MainViewModel + MainUiState/MainEffect/MainPlatform,
                                WidgetConfigViewModel, state classes such as ChannelSectionState/ChannelStatus),
                                alert/ (ScheduleAnnouncer, ReminderPlanner, Announcement, PlannedReminder: the notification logic
                                Android and iOS share; LivePhase + LivePlanner: the live countdown's phases and who has one),
                                model/ also has WidgetSizeClass, WidgetLook, WidgetLooks (the 7 size classes and their looks),
                                storage/WidgetStorage (`PreferenceStorage.widgets`: look keys, preset seeding, published previews),
                                alert/LiveCountdownState (one live countdown as plain values for iOS Live Activities),
                                ui/main/AppShortcut + AppShortcutPlan (the icon's shortcut menu: addresses with state, then Refresh and Map; Android and iOS share it),
                                ui/component/LiveDebugState + WidgetPreviewState, ui/status/ (StatusState + StatusTimeline: what a status view shows),
                                sync/ChannelAttacher
  src/androidMain/kotlin/       PreferenceStorage(ctx), FeedStorage(ctx) factories, HttpFeedFetcher, HttpChannelFetcher, Region.android.kt
  src/appleMain/kotlin/         UrlSessionFeedFetcher, UrlSessionChannelFetcher (NSURLSession), Region.apple.kt, PreferenceStorage/FeedStorage(groupId)
                                factories (App Group), apple/ (AppGroup, AppleSync, AppleStatus, AppleWidgetFamily, AppleLooks, AppleLive, AppleShortcuts: the facades Swift calls)
  src/commonTest/kotlin/        Pure tests (kotlin.test, MapSettings); run as :shared:testAndroidHostTest
sharedUi/                       Compose Multiplatform UI: android, iosArm64/iosSimulatorArm64 (Compose has no watchOS)
  src/commonMain/kotlin/        theme/, ui/component/ (one composable per file with previews), screens (MainScreen, WidgetConfigScreen,
                                ChannelMapScreen in ui/channelmap/), ui/preview/ (fakes), MainHost, LocalWidgetPreview, Labels
  src/commonMain/composeResources/  values + values-uk strings, drawable/ icons; `Res` class in app.svitlograf.sharedui.resources
  src/androidMain/, iosMain/    expect/actual pieces: SvitlografTheme colours, NotificationPermissionRequest, the 14 expect components
                                (ui/component/*.android.kt = the Material 3 code; iosMain ui/component/*.ios.kt = native islands),
                                iosMain ui/island/ (NativeComponents, IslandSizing, NativeIsland, specs, WidgetPreviewIsland) and ui/main/
                                (mainViewController, AppShell, AppInbox, AppLocale, IosMainHost/Platform)
  src/androidHostTest/kotlin/   ComposeStringsTest (en/uk parity of the Compose strings)
iosApp/                         iOS app, xcodegen project (`project.yml`; the `.xcodeproj` is generated and git-ignored)
  App/                          SwiftUI shell: SvitlografApp, AppModel, AppShellBridge, RootView, ComposeScreen, MapScreen, Components/
                                (NativeComponentFactory + one SwiftUI view per island)
  Shared/                       compiled into app, widget and share: L10n, Localizable.xcstrings, Status/ (status views), Kotlin/
                                (SyncCoordinator, NoticePoster, ReminderScheduler, Kotlin bridges), Share/ (share sheet UI + model);
                                Looks/ (the WidgetKit look views, one per look; the app's pager previews draw the same ones) is not in Share
  Intents/                      compiled into app and widget, never into Share: RefreshIntent, HideLiveIntent, LiveCountdownAttributes,
                                LiveCountdownPresentation
  Widget/ Share/                WidgetKit extension (small/medium/large + lock circle/rectangle, per-widget address and look, interactive
                                refresh, Live Activity in Widget/Live), Share extension
  Tests/                        Swift Testing tests, hosted in the app (64)
app/build.gradle.kts            versionCode/versionName, flavors, R8, signing
gradle/libs.versions.toml       Version catalog: dependency and plugin versions
app/proguard-rules.pro          R8 keep rule for SyncWorker
config/detekt/detekt.yml        detekt overrides on top of the default rules
app/src/main/java/app/svitlograf/   Packages by type; names are nouns (models) and actors (*Storage, *Scheduler, *Updater, *ViewModel)
  MainActivity, WidgetConfigActivity, Widget (GlanceAppWidgetReceiver), AlarmReceiver, SyncWorker,
  WidgetPresets.kt (WidgetCountdown, WidgetDial, WidgetShape, WidgetRing, WidgetPill, WidgetColumn, WidgetBar, WidgetGlance:
                                the picker's ready-made widgets, `Widget` subclasses; their names are in the manifest and in
                                users' launchers, never rename them)
                                Android components stay in the root package: launchers, widget_info.xml and WorkManager
                                store these class names, so never move or rename them
  sync/                         FeedSynchronizer (fetch → announce → SvitloBot channels → widgets + alarms), ChangeAnnouncer (schedule/emergency
                                notifications), SyncScheduler (WorkManager, 15 min)
  alarm/                        AlarmScheduler: exact alarms for widget ticks and pre-outage reminders
  notification/                 Notifier (channels; new/changed schedule, reminder, emergency, update available, live), LiveCountdown
                                (posts/removes the live notifications, Hide), LiveNotification (builder, ProgressStyle on Android 16)
  shortcut/                     AppShortcuts (the app icon's dynamic shortcuts), ShortcutIcons (Material You adaptive icons)
  localization/                 AppLanguage (:shared: SYSTEM/UKRAINIAN/ENGLISH + tag), LanguageManager (selected/select/applyDefault),
                                Context.localized() / withLanguage(language) / locale() / language(), Place.displayName(ctx)
  update/                       UpdateManager (latest.json, download, size + SHA-256 check),
                                UpdateInstaller (interface each flavor's ApkInstaller implements)
  widget/                       SvitlografWidget (GlanceAppWidget), WidgetUpdater, WidgetData (incl. language),
                                WidgetPlan, WidgetTexts, UpcomingRow, WidgetState + parts (WidgetHeaderState, BadgeState,
                                FactState, CountdownState, UpcomingState), WidgetColors/WidgetColor (colour roles),
                                CountdownViews (Chronometer RemoteViews), WidgetClicks (Glance tap actions),
                                WidgetPreviewPublisher (the picker's generated previews, Android 15+), WidgetPreset (the 8 presets: size class +
                                look index, receiver, seeding), WidgetPinPreview (the "Add widget?" dialog's preview), TimerStyle (countdown layouts),
                                WidgetFont (Google Sans / Google Sans Text typefaces by weight), DeviceFont (layout/: the launcher font's size ratio)
    look/                       The Material 3 looks' state: LookState (texts, fitted sizes, masks, timer), LookTexts, LookTimer, TextFitter
                                (fits text to a width with TextPaint), MaskPainter (bars/rings/progress as ALPHA_8 masks)
    ui/                         Glance composables, one per file with Light/Dark previews: WidgetScreen, WidgetTheme,
                                WidgetHeader, CountdownPill, BigCountdown, PowerTimeline, UpcomingList, UpcomingListRow, PowerBadge, PowerIcon,
                                RefreshButton
      look/                     One Glance composable per look (CompactLook dispatches by `LookState.look`): ShapeLook, RingLook, TimeLook, ...
    layout/                     WidgetLayoutPlanner, WidgetSize, WidgetContent, WidgetLayout
    timeline/                   TimelinePainter (ALPHA_8 bars), TimelineContent, TimelineStyle, TimelineLayers
  ui/                           Android side of the UI; the screens, components, theme and fakes live in :sharedUi
    component/                  WidgetPreview (the Glance widget as RemoteViews in an AndroidView, with previews),
                                ChannelMap (the SvitloBot map in a WebView; a placeholder in previews)
    channelmap/                 ChannelMapClient (WebViewClient: keeps the map on svitlobot.in.ua, catches the t.me link)
    navigation/                 MainDestination, ChannelMapDestination (Navigation 3 keys), ChannelMapNavigator (opens the map,
                                carries the picked channel back)
    system/                     SystemActions (settings intents, pin widget)
    main/                       AndroidMainHost (MainHost: ViewModel factory, system screens), AndroidMainPlatform
                                (MainPlatform: services, WorkManager, alarms, updates), MainEffectHandler (APK installer, promotion settings)
    preview/                    Fakes for the Glance and WidgetPreview previews: WidgetDataFakes, WidgetStateFakes,
                                WidgetColorsFakes (light/dark), WidgetPreviewFrame, PlatformViewsContext
app/src/github/                 update/ApkInstaller.kt (FileProvider + system installer), extra permissions
app/src/play/                   update/ApkInstaller.kt no-op (no self-updates)
app/src/main/res/layout/        widget_countdown*.xml (the widgets' Chronometer in four styles: RemoteViews can't set typeface, weight or shadow),
                                widget_preview.xml and widget_preview_<preset>.xml (picker previews on 12–14; the only other layouts);
                                the UI is otherwise Compose/Glance
app/src/main/res/drawable/      ic_* icons, shape_* widget backgrounds filled with @color roles; drawable-nodpi/widget_preview.png
                                is the picker preview on 8–11 (WidgetData.demo rendered at sdk 30, 250×160 dp xxhdpi, light, uk)
app/src/main/res/xml/           widget_info.xml (min resize 40×40 dp) and widget_info_<preset>.xml, locales_config.xml
app/src/test/                   Robolectric tests + resources/sample.json (real feed snapshot) and svitlobot_channel.html (real t.me/s markup); SharedStringsTest keeps the strings both resource sets use identical
release/<version>.json          Update notes {"uk": "...", "en": "..."} for each version
scripts/publish-update.sh       Publishes a signed GitHub-flavor APK to the update server
web/privacy.html                Privacy policy, deployed next to latest.json by the publish script
docs/play/                      Play listing text, icon 512, feature graphic, 9:16 screenshots
docs/screenshots/               README screenshots
.github/workflows/build.yml     CI: tests on both flavors, debug APK, Play AAB, renders as artifacts
keystore.properties.example     Template for local signing config
```

---

## 3. How it works

**Data source.** `FeedFetcher.SOURCE_URL` (`:shared`, `sync/FeedFetcher.kt`):
`https://raw.githubusercontent.com/chaichuk/UA-power-outages-monitor/main/artifacts/last-message.json`
(an open project that scrapes DTEK, YASNO and oblenergo sites every ~5 min). Format: `regions[]` with `cpu` (region id, e.g. `odeska-oblast`), `name_ua`, `name_en`, `emergency` (bool), `schedule[group][YYYY-MM-DD]["HH:MM"]` where `1` = power on, anything else = off, 48 half-hour slots. Parsed by `FeedParser`. ~7 KB per check.

**Sync.** `SyncWorker` runs every 15 min (network required) via WorkManager unique work `"sync"`; `SyncScheduler.now()` for a manual/expedited refresh. The worker calls `FeedSynchronizer.sync()`: `HttpFeedFetcher` (the Android `FeedFetcher`; Apple targets have `UrlSessionFeedFetcher` on NSURLSession, no Ktor) downloads the feed, then `ChangeAnnouncer` (with `ScheduleChangeDetector`) compares old vs new schedule per followed schedule (`FollowedSchedule`: addresses sharing a region + group) and fires "new schedule for tomorrow" / "today's schedule changed" notifications. After that `ChannelChecker.checkAll()` reads each distinct SvitloBot channel once (see **SvitloBot** below), then the widgets and alarms are refreshed. If the source falls behind, the widget marks the update time with ⚠.

**Time.** All schedule math is in Kyiv wall-clock time (`ScheduleCalculator.KYIV`); `ScheduleCalculator.millisBetween` handles the DST switch night. Groups sort naturally via `GroupComparator` (1.1, 1.2 … 10.1). `PowerSnapshot.build(region, group, now)` gives the current power state, next switch and today/tomorrow `DaySlots`.

**Addresses.** `Place` objects, stored by `PreferenceStorage` as a JSON list in prefs key `places`; each widget id maps to a place id. One widget per address, several widgets can show the same one. Notification settings are per address.

**Alarms.** `AlarmScheduler.reschedule()` sets exact alarms (received by `AlarmReceiver`) that tick the widget at each switch moment and fire reminders N minutes (5–60, user setting) before an outage. GitHub flavor uses `USE_EXACT_ALARM`; Play flavor uses `SCHEDULE_EXACT_ALARM` only if the user allows it (`AlarmScheduler.canScheduleExact()`).

**Widget rendering.** Jetpack Compose Glance. The receiver `Widget` (`GlanceAppWidgetReceiver`) hosts `SvitlografWidget` (`SizeMode.Exact`: one composition per size the launcher reports, read with `LocalSize`). `WidgetData` is pure data for one render: place, region, `manyPlaces`, `fetchedAt`, `language` (the `AppLanguage` picked in the app) and the clocks; `WidgetData.from(prefs, place, region, language, now)` builds it, `WidgetData.load(ctx, widgetId)` reads it for a placed widget.
- Updates go through `WidgetUpdater`: `updateAll(ctx, pending?)`, `update(ctx, widgetId | widgetIds, pending?)` (receivers pass `goAsync()`), `suspend updateAllNow(ctx)` for callers already in the background (`FeedSynchronizer`). Each bumps `WidgetUpdater.REVISION` in the widget's Glance state, then calls the shared `SvitlografWidget`'s `update`. `provideGlance` loads the data inside the composition, `remember(currentState(REVISION))`, because an update during a live session only recomposes. `Widget.onUpdate` calls `super`, then `WidgetUpdater.update`, so a running session reloads its data.
- `WidgetScreen(data, clicks)` builds `WidgetState.create(ctx, data, widthDp, heightDp)` (applies `context.withLanguage(data.language)`; holds finished strings and the timeline masks) and `WidgetColors.load(ctx, GlanceTheme.colors)` (the state remembered on the data and size), then `WidgetTheme(colors) { WidgetScreenContent(state, clicks) }`. Components in `widget/ui/` read colours from `LocalWidgetColors` and only render: choices by state (text sizes, paddings, colour roles) are made in `WidgetState` and `WidgetColors`.
- `WidgetPlan.create(ctx, data, size: WidgetSize)` works out the render: the `PowerSnapshot`, the texts (`WidgetTexts`), the upcoming-outage rows (`UpcomingRow`, at most 9) and the layout. `WidgetState` picks the parts to show from it.
- Colours reach the launcher as resources, so Material You and day/night recolour the widget without an update, as the old XML did. `WidgetColors` gives each role a `WidgetColor(provider)`: on 31+ the Material You roles take Glance theme roles (`w_on_surface` → `onSurface`, `w_on_surface_variant` → `onSurfaceVariant`, `w_pill` → `secondaryContainer`, `w_on_pill` → `onSecondaryContainer`, `w_track` → `surfaceVariant`, whose dark tone is neutral2_700, not our 800); static roles (`power_*`, `w_error`, on-containers) and every role below 31 are `ColorProvider(day, night)` from our resources. Backgrounds (surface, rows, pill, refresh circle, badge, dot) are `shape_*` drawables whose `<solid>` is the `@color` role, never tinted at runtime; the countdown's colour is `@color/w_on_pill` in its layout.
- The countdown is a `Chronometer` (`CountdownViews`, `layout/widget_countdown.xml`) embedded with `AndroidRemoteViews`; Glance has none.
- `WidgetClicks` (`open` / `refresh` Glance actions) is created apart from the UI; null `clicks` leaves the widget untappable (previews).
- `WidgetLayoutPlanner.choose(size: WidgetSize, content: WidgetContent)` picks the `WidgetLayout` for the current size: mini (status + next switch time), pill-only, medium (bars + intervals), tall (bars + "Upcoming outages" list, thicker bars, bigger status). The interval lines carry the day's power total ("Today: 03:30–10:30 · power 13 h") and stay above the list while they fit: all, then today's only, then none. Per-size layouts on Android 12+ (upstream 1.2.2's RemoteViews map for Samsung clipping) come from `SizeMode.Exact`, so nothing extra is needed. Narrow widths use a shorter countdown label and hide refresh/badge. `WidgetContent` carries the wrapped line counts of the interval texts and emergency banner, measured with `StaticLayout` in `WidgetPlan` at `WidgetPlan.LINE_TEXT_SP` (the size `WidgetScreen` draws them at), so nothing gets clipped at large font scales.
- Picker preview, by API level. 35+: Glance generated previews, per provider (base widget and 8 presets). `SvitlografWidget(preset).providePreview` renders `WidgetScreen(WidgetData.forPicker(ctx, preset), clicks = null)`: the selected address's real schedule, the demo (`WidgetData.demo`: power on at 10:00, off at 14:00, `demo = true` drops the fetch time and the chronometer) when it has none; a preset's look replaces the app's at its size and its `previewSizeMode` is the size class's preview size. `WidgetPreviewPublisher.refresh(ctx, pending?)` walks the providers: each is published with `setWidgetPreviews` when the launcher has none, nothing was stored, or its `signature` (build `versionCode.lastUpdateTime`, address, group, language, power, today/tomorrow day signatures, app looks) changed: at once for a new build, else at most every 20 min (`MIN_GAP_MS`); the published signature and time are kept per provider in `preview_sig<key>` / `preview_at<key>` (`WidgetStorage`; key "" is the base widget, "_WidgetDial" etc. the presets). Triggers: `MainActivity` create/pause, language change, `FeedSynchronizer.sync`, `Widget.onEnabled`, `MY_PACKAGE_REPLACED` / `LOCALE_CHANGED`. 31–34: `layout/widget_preview.xml` and `widget_preview_<preset>.xml` (static, `@color/w_*`, system language). 26–30: `previewImage` PNG. The "Add widget?" dialog shows the real widget: `WidgetPinPreview.create` (Glance `GlanceRemoteViews`) is passed as `EXTRA_APPWIDGET_PREVIEW` by `pinWidget`.
- **Widget looks and presets (1.5.0).** On Android 12+ `WidgetSizeClass.of(w, h)` maps the widget size to S11, S21, S12, S22, S41, S42 or S43 (4×3 and up) and each class offers looks (`WidgetLook`): 15 Material 3 looks drawn by the Glance composables in `widget/ui/look/` from a `LookState` (`LookState.create(ctx, data, w, h)`; null for the classic choices and below 12), plus the classic widget (CLASSIC at 4×1 and 4×2, COUNTDOWN_PILL and BIG_COUNTDOWN at 4×3+; BIG_COUNTDOWN is the classic widget with `BigCountdown`, 44sp, instead of the pill). Texts are fitted in code with `TextFitter` (a Glance box can't autosize); bars and rings are `MaskPainter` ALPHA_8 masks. Choices are stored with upstream's keys (do not change them): app-wide `look_<key>`, per widget `ws_<id>_<key>` (legacy `ws_<id>_big` for S43), `ws_<id>_seeded`; `WidgetData.looks` holds the resolved ones. A preset widget (`WidgetPresets.kt`, one provider each with `widget_info_<preset>.xml`, `WidgetPreset` gives its class and look) takes its look on first load (`WidgetPreset.seed`); all providers share one `SvitlografWidget` class (a placed widget's preset comes from its provider info) and `WidgetUpdater.updateAllNow` walks `AppWidgetManager` ids of every `WidgetPreset.receivers`. The pin callback (`Widget.ACTION_PINNED` with `EXTRA_SIZE`, `EXTRA_LOOK`) binds the address and sets the look. In the app, `WidgetLooksCard` (chips, pager, "Add to home screen") sets the app look (`MainViewModel.setLook`) and `WidgetConfigScreen` picks per-widget looks (select an address, pick looks, "Done").
- **Live countdown (1.4.0).** Opt-in switch under Reminders (`PreferenceStorage.liveCountdown`, key `live_updates`). `LivePlanner.countdowns` (`:shared`) lists the followed schedules (with reminders on, not in emergency) whose outage is within the reminder lead time (`LivePhase.Before`) or under way (`During`), skipping the one the user hid (`live_dismissed_<key>`). `LiveCountdown.refresh` (sync, alarms, app resume, the switch) posts one ongoing notification per schedule on channel `live_countdown` (IMPORTANCE_DEFAULT, silent: a LOW channel is hidden on the lock screen) and cancels ended ones (`live_id_list`; was the string set `live_ids`). Android 16 shows a `ProgressStyle` track and requests the status bar chip (36.1+); below 36 it is a BigText. "Hide" or a swipe goes to `AlarmReceiver` (`LiveCountdown.ACTION_DISMISS`). While one is shown the widget tick also runs every 5 min. It doesn't replace the plain reminder. Debug builds show a debug card with fake outages (`debug_outage`), ignored in release.
- **App shortcuts (1.4.0).** `AppShortcuts.update` publishes up to 4 dynamic shortcuts off the main thread (addresses with their state, Refresh, SvitloBot map), only when their signature (`shortcuts_sig`) changed. Refresh/map reach `MainActivity` as `AppShortcut` values that `MainScreen` carries out.
- The timeline is drawn by `TimelinePainter(TimelineContent, TimelineStyle).paint()` as ALPHA_8 mask bitmaps (`TimelineLayers`), shown by `PowerTimeline` as `Image`s tinted with the theme colours, so light/dark and Material You work without redrawing. `TimelinePainter.heightDp()` is what the planner reserves for it.

**SvitloBot (actual state, 1.3.0).** Each address may have `channel` (`Place.channel`, a public SvitloBot Telegram channel). SvitloBot closed its map API to third-party apps on 2026-12-01 (svitlobot.in.ua/api), so `ChannelChecker` (`:shared`, `sync/`) reads Telegram's public web preview `https://t.me/s/<channel>` (~20 latest posts) through a `ChannelFetcher` (`HttpChannelFetcher` on Android, `UrlSessionChannelFetcher` on Apple) during every sync, one request per distinct channel. `ChannelParser` (`schedule/`) parses "🔴/🟢 HH:MM Світло зникло/з'явилося" posts (the time in the text is Kyiv time; the `<time datetime>` is UTC) and the daily "Розклад: на сьогодні, DD.MM.YYYY" post; `GroupMatch.find` compares its intervals with every group in the feed to find the channel's region/group and `GroupMatch.pick` prefers the address's own. The result is a `ChannelState` stored by `PreferenceStorage` in prefs `sb_<channel>` as JSON (the format of upstream 1.3.0); a failed read keeps the last state and only notes the error; an older-than-1 h state is not current (`ChannelState.FRESH_MS`). The widget shows "· факт: є 2 год" next to the status (`FactState`, `WidgetTexts.fact()`), red with ⚠ when it differs from the schedule, "· факт: ?" when stale. The channel is picked on the map (`ChannelMapDestination`: `ChannelMapScreen` in `:sharedUi` with a `map` slot that `:app` fills with `ChannelMap`, a WebView on svitlobot.in.ua/map whose t.me link tap `ChannelMapClient` intercepts), by pasting a link into `ChannelSection` (in `PlaceSection`), or with Android Share from Telegram (`ACTION_SEND` on `MainActivity`). `MainViewModel.attachChannel/checkChannel/removeChannel` store and read it; an address without a schedule adopts the channel's region/group. Test fixture: `app/src/test/resources/svitlobot_channel.html` (real markup; `ChannelPageTest`, `ChannelCheckerTest` in `:app`, the pure tests in `:shared` commonTest). If Telegram changes the preview markup, `ChannelParser.posts` breaks first. `-Pproto` on a debug build installs `app.svitlograf.proto` next to the real app for trying prototypes on the owner's phone (`./gradlew assembleGithubDebug -Pproto`).

**Language.** `AppLanguage` lists the choices (`SYSTEM`, `UKRAINIAN`, `ENGLISH`) with their stored tag; `AppLanguage.ofTexts(language)` maps a language code to the language the texts are shown in (Ukrainian, otherwise English). `LanguageManager.selected(ctx)` reads the pick and `LanguageManager.select(ctx, language)` stores it and applies it through `AppCompatDelegate.setApplicationLocales`. On Android 13+ the per-app language lives in `LocaleManager`; below 13 in prefs key `language`. Activities get it from AppCompat, but receivers/workers/widget do **not**, so background code must localize its context explicitly (this was the 1.2.0 bug: the widget switched to the system language after a resize): notifications use `context.localized()` (`Notifier.dayLabel`/`describe` are the Context-bound formatting); the widget carries the language in `WidgetData.language` and `WidgetState.create` applies it with `Context.withLanguage(language)`, which asks no system service, so previews can render it. `Context.language()` gives the texts' language tag. In Compose, read the language from `LocalLocale.current` (e.g. `AppLanguage.ofTexts(LocalLocale.current.language)`) and strings with Compose resources' `stringResource(Res.string.…)`, so the UI follows the in-app switch without recreating the activity. Compose resources look strings up in `Locale.getDefault()`, which `LanguageManager.applyDefault(configuration)` keeps at the activity's language (called by `MainActivity` and `WidgetConfigActivity` in `onCreate` and, for `MainActivity`, on every configuration change before the views are told). The widget and notifications keep Android resources and `localized()`/`withLanguage()`; `app_name`, `group_lower` and `place_default` exist in both resource sets (`SharedStringsTest` keeps them identical).

**Shared vs platform code.** `commonMain` of `:shared` and `:sharedUi` has no Android or Java APIs (`android.*`, `androidx.core/appcompat/work/glance/activity`, `java.*`, `org.json`, `R`, `BuildConfig`). What a platform must supply goes through a small interface (`MainPlatform` for the ViewModel, `MainHost` for the screen, the `LocalWidgetPreview` slot for the Glance widget preview) or `expect`/`actual` in `<Type>.android.kt` / `<Type>.apple.kt` / `<Type>.ios.kt` next to the common type. Android code builds the common classes through factories named like the type: `PreferenceStorage(ctx)` (SharedPreferences `svitlograf`; the pre-1.3 `reminder_codes` string set migrates once to the string `reminder_code_list`) and `FeedStorage(ctx)` (`files/feed.json`, one process-wide parse cache). Time is kotlinx-datetime (Kyiv `TimeZone`); `:app` keeps java.time only where it does wall-clock arithmetic for alarms and converts at the boundary. JSON is read with the kotlinx-serialization-json tree API (no `@Serializable` models), leniently, as org.json was.

**App UI.** Compose only, in `:sharedUi` (Compose Multiplatform). `MainActivity` hosts a Navigation 3 `NavDisplay` with two entries, `MainDestination` → `MainScreen(AndroidMainHost(activity, mapNavigator))` and `ChannelMapDestination` → `ChannelMapScreen(onBack) { ChannelMap(…) }`, and provides `LocalWidgetPreview` (the Glance `WidgetPreview`); `WidgetConfigActivity` sets `WidgetConfigScreen(createViewModel, onDone)` directly. Each screen is split in two: the public composable gathers the dependencies (activity, ViewModel, effects) and a private `*Content` renders pure data:
- `MainScreen(host)` gets `MainViewModel` from `host.createViewModel()`, collects `MainUiState`, hands `MainEffect`s to `host.handle` (`AndroidMainHost` → `MainEffectHandler`: install permission, `ApkInstaller.install`, the promotion settings; on Android `MainScreen` shows the update/link messages as snackbars (`MainHost.usesSnackbars`), iOS keeps native alerts), runs `NotificationPermissionRequest`, and calls `MainScreenContent(state, actions)` with a `MainActionRouter(viewModel, host)`, which sends each action to the ViewModel or to the host (`pinWidget`, `allow(permission)`, `openPrivacy`, implemented with the `ui/system` intents). `MainHost` also has `channelLinks` (a `Flow<String>` that `MainScreen` collects into `viewModel.attachChannel`) and `openMap()`: the links picked on the map and shared to the app go through one activity-owned `Channel<String>` (`ChannelMapNavigator.channelLinks`); `ACTION_SEND` is handled only when `savedInstanceState == null` (like the address extra) and in `onNewIntent`. `MainViewModel(prefs, feedStorage, platform: MainPlatform, channels: ChannelChecker)` is a plain multiplatform ViewModel; `AndroidMainPlatform` backs it with system services, WorkManager, alarms and `UpdateManager`.
- `WidgetConfigScreen(createViewModel, onDone)` gets `WidgetConfigViewModel` and calls `WidgetConfigScreenContent(state, onChoose, onNew)`.
- Actions are interfaces with no-op defaults, so previews override nothing: `MainActions` extends `PlaceEditorActions` extends `PlaceSectionActions`.
- `MainUiState.widget` is the selected address's `WidgetPreviewState` (a plain class: a new instance per refresh rebuilds the preview; `WidgetData.of(preview)` turns it into the Glance data); `MainUiState.placeEditor` (`PlaceEditorState`: `places`, `canAdd`, `showDelete`, `widget`, `section` = `MainUiState.placeSection`) feeds `PlaceEditor(state, actions)`.
- `PlaceEditor` shows the widget through `LocalWidgetPreview` (previews and platforms without widgets get a same-size placeholder). In `:app`, `WidgetPreview(data, modifier)` renders the widget itself: `GlanceRemoteViews().compose(ctx, DpSize(width, 260.dp)) { WidgetScreen(data, clicks) }`, applied in an `AndroidView` and rebuilt when the data, width or app language changes; taps work as on the home screen. Under `LocalInspectionMode` nothing is composed and a same-size placeholder is shown, so Android Studio previews render.

**Flavors.**

| | `github` | `play` |
|---|---|---|
| Distribution | sideloaded APK (GitHub Releases + self-update) | Google Play AAB |
| `UPDATES_URL` | `https://beta.decadance.me/svitlograf` | empty → updates off |
| Extra permissions | `REQUEST_INSTALL_PACKAGES`, `USE_EXACT_ALARM`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, FileProvider | none of these |
| `ApkInstaller` (`UpdateInstaller`) | FileProvider + system installer | no-op, never installs |
| Battery (`requestBatteryExemption()`) | direct exemption request | opens battery settings list |

### iOS app (SV-11, SV-14)

- Two static Kotlin frameworks: `SvitlografUi` (`:sharedUi`, exports `:shared`; only the app links it) and `SvitlografCore`
  (`:shared`; the widget and the Share extension link it). Swift files compiled into several targets start with
  `#if SVITLOGRAF_UI import SvitlografUi #else import SvitlografCore #endif`; the app defines `SVITLOGRAF_UI`.
- The shell is native: a SwiftUI `NavigationStack` (solid nav bar, glass refresh button on iOS 26) over the shared Compose settings
  screen (`MainViewController`), a pushed native map (`WKWebView`, same rules as `ChannelMapClient`), native alerts and an
  `SFSafariViewController` privacy page. Compose layouts are shared; every interactive component is an `expect` in
  `sharedUi/ui/component`: the Android actual is the Material 3 code, the iOS actual is a SwiftUI island (`NativeIsland` over
  `UIKitViewController`, `placedAsOverlay = true`, one island per control or per row/group of buttons, height reported by SwiftUI).
  `UpdateCard`, `WidgetConfigScreen`, `WidgetPlaceCard`, `PowerBadge` and `ChannelMapScreen` stay Android-only or common: iOS has no
  in-app updates, so `MainUiState.update` is always null there.
- iOS 26 gets Liquid Glass from system controls; iOS 18 gets the bordered styles. Every glass API sits behind
  `#available(iOS 26, *)` and `GlassSupport.forcesFallback`; a DEBUG launch argument `-forceLegacyGlass YES` makes the app and the
  Share sheet take the iOS 18 look on iOS 26.
- Data: App Group `group.app.svitlograf`. `AppGroup` (appleMain) holds one `NSUserDefaults` suite instance per process and the
  `feed.json` file in the group container. The widget builds its timeline in Kotlin (`AppleStatus.timeline`), so one source of truth
  feeds the app card, the widget and the notifications; the refresh button runs `AppleSync` in the widget process.
- Language: Compose texts come from Compose resources, native islands get their texts from Kotlin as strings, and Swift-built texts
  (widget, notifications, share sheet, map, alerts) come from `Shared/Localizable.xcstrings` through `L10n(languageTag:)`, which
  loads `<lang>.lproj` explicitly from the stored in-app language (`PreferenceStorage.language`). Compose resources read
  `NSLocale.preferredLanguages`, which follows a runtime write to `AppleLanguages`: `AppLocale.select` writes it on a switch and
  rebuilds the Compose screen (`key()`, so the scroll position resets), and `AppLocale.restore()` writes the stored tag again before
  the first composition, because a reinstall or another process can leave the two apart. "System" (empty tag) leaves `AppleLanguages`
  alone, so a per-app language set in iOS Settings keeps working. The looks' names in the widget's Edit menu, the App Shortcut
  phrases and the gallery name are read by the system, so they follow the system language, like the gallery.
- Notifications are local: `SyncCoordinator.sync()` (app open, refresh button, `BGAppRefreshTask`, widget refresh) fetches, posts
  schedule/emergency notices (`NoticePoster`), reschedules up to 64 reminders (`ReminderScheduler`) and reloads widgets
  (`SyncCoordinator.reloadWidgets()` is the only `WidgetCenter` call; Kotlin never calls WidgetKit).
- Looks (SV-14): the shared "Widget look" section is on for iOS. The platform names its sizes: `MainPlatform.lookSizes` (Android: all 7;
  iOS: one per `AppleWidgetFamily`: Small = S22, Medium = S42, Large = S43, Lock circle = S11, Lock rectangle = S21) and
  `WidgetSizeClass.pickerLabel()` (expect). The size chips (`SizeChipRow`) and the "Add to home screen" button (`AddToHomeButton`) are
  expects; on iOS "Add" shows a help that names the size (no pin API). The preview of a look is a non-interactive native island
  (`WidgetPreviewIsland` → `LookPreviewView`): it draws the real WidgetKit look view and scales it in SwiftUI to the stage Compose
  measured. The looks are SwiftUI views in `Shared/Looks/` (`LookView` picks by `LookKind`), fed by `StatusState` (`NextSwitch.sinceMs`
  gives the ring's progress). A widget's look: its own choice (five `LookOption` parameters of `SelectPlaceIntent`, one per family; the
  Edit menu shows only its family's, through `Switch(.widgetFamily)`; default "Same as in the app"), else the app's look, resolved in
  Kotlin (`AppleLooks.resolve`, `WidgetLooks.override`; the app look is stored with upstream's keys). No preset widget kinds. Supported
  families: systemSmall/Medium/Large, accessoryCircular/Rectangular; 1×2 and 4×1 have no iOS family.
- Live countdown (SV-14): a Live Activity per followed schedule (`LiveCountdownAttributes`; Lock Screen + Dynamic Island,
  `Widget/Live`). `LivePlanner` decides what runs; `AppleLive.countdowns` serves it as `LiveCountdownState`; `LiveActivities.refresh()`
  reconciles the running activities through the pure `LiveCountdownPlan` (end, update, start). It runs on every `rescheduleReminders()`
  (sync, resume, reminder and language changes), `refreshLive()` (the debug card, the switch) and from the intents. There is no push
  (owner's choice): an activity changes only when the app gets time. The Before→During crossing needs no push: `staleDate` is the
  outage start and the view shows the outage once `isStale` is true. At the outage's end the activity shows 0:00 until the app next
  runs; the 8-hour system limit applies; the reminder notification stays the guaranteed alert. "Hide" is `HideLiveIntent`
  (`LiveActivityIntent`, runs in the app) and records `liveDismissed`; an activity the user swiped away isn't restarted for the same
  outage (`live_started` in `UserDefaults.standard` keeps the outage start per schedule). `RefreshIntent` is also a
  `LiveActivityIntent`, so the widget's refresh runs in the app and can update activities. The status-bar-chip permission maps to the
  Live Activities switch (`canPromoteLive`).
- Quick actions (SV-14): the app icon's menu (`QuickActions`: each configured address with its state, then Refresh and Map) is built
  from the shared `AppShortcutPlan`, like Android's `AppShortcuts`. It is republished on `reloadWidgets()` and when the app goes to
  the background. A tap goes through `AppInbox` (`openPlace`, `shortcut(AppShortcut)` behind `IosMainHost.shortcuts`, buffered until
  the screen collects). App Shortcuts (Siri, Spotlight, Action button): `RefreshIntent` and `OpenMapIntent`.
- Debug helpers (DEBUG builds only): `-resetSeen YES` empties the stored seen days and the etag so the next sync announces everything
  as new; `-forceLegacyGlass YES` (above); a DEBUG log line `pending reminders: N of M planned` (`os.Logger`, subsystem
  `app.svitlograf`, read it with `log show --info`).

---

## 4. Build and test

Requirements: JDK 25 for the Gradle daemon (`gradle/gradle-daemon-jvm.properties`, generated by `updateDaemonJvm`; Gradle auto-provisions it via foojay, CI uses JDK 25), Android SDK with compileSdk **37.1** (Compose 1.13 needs it), Gradle wrapper **9.6.0**, AGP **9.5.3** with built-in Kotlin; the Kotlin Compose and serialization compiler plugins in the catalog (`kotlin = 2.5.0`) must match the Kotlin version Gradle resolves for AGP (AGP 9.5.3 declares KGP 2.2.10 and is upgraded to 2.5.0 by the catalog plugins; check with `./gradlew :app:buildEnvironment`). Java source/target level stays 17. minSdk 26, targetSdk 37. Dependencies: WorkManager 2.12.0, AppCompat 1.8.0 (per-app language below Android 13), core-splashscreen 1.2.0, Compose BOM 2026.12.00 (Material 3 Expressive, `:app` and the Glance widget), Compose Multiplatform 1.13.0 (`:sharedUi`: runtime, foundation, ui, material3, resources, JetBrains lifecycle 2.11.0), Navigation 3, Glance 1.2.0 (appwidget, preview; appwidget-preview in debug only), kotlinx-serialization 1.13.0 (json tree API), kotlinx-datetime 0.8.0, kotlinx-coroutines 1.11.0, multiplatform-settings 1.3.0; no Ktor, no kotlinx-io (the Apple fetcher uses NSURLSession); Material Components is not used; tests: Robolectric 4.18.1, JUnit 4, kotlin-test.

Static analysis is detekt 1.23.8 with `buildUponDefaultConfig` and the project overrides in `config/detekt/detekt.yml` (Compose naming, 100-char lines, guard-clause returns). CI runs `./gradlew detekt` before the tests; run it locally before proposing changes. Fix findings by refactoring, never by loosening the config or adding `@Suppress` (see §5).

All dependency and plugin versions live in `gradle/libs.versions.toml`; build files use `libs.*` and `alias(libs.plugins.*)`. Bump versions there.

```sh
./gradlew testGithubDebugUnitTest testPlayDebugUnitTest   # all :app tests, both flavors (217 tests per flavor)
./gradlew :shared:testAndroidHostTest :sharedUi:testAndroidHostTest   # pure tests of the KMP modules (193 + 3)
./gradlew lintGithubRelease                                 # must stay at 0 errors
./gradlew :shared:lint :sharedUi:lint                      # lint of the KMP modules' main sources, must stay at 0 errors
./gradlew detekt                                            # static analysis, must pass (config/detekt/detekt.yml)
./gradlew assembleGithubDebug -Pproto                       # debug build as app.svitlograf.proto, installs next to the real app
./gradlew assembleGithubRelease                             # signed APK for GitHub/updates (~2.8 MB)
./gradlew bundlePlayRelease                                 # AAB for Google Play
```

- Outputs: `app/build/outputs/apk/github/release/app-github-release.apk`, `app/build/outputs/bundle/playRelease/`.
- Robolectric downloads its android-all jars from `maven-central.storage-download.googleapis.com` (set in `app/build.gradle.kts`); the first test run needs network.
- `GalleryTest` (uk + en, light + dark, plus an sdk 30 pass) and `RenderTest` write PNG renders of the widget at many sizes to `app/build/renders/` (`RenderTest` also renders the app screens, with the schedule clock pinned, to `app/build/renders/<flavor>/`). Look at them after any UI change. Both use the test helper `widget/WidgetRender.inflate(ctx, data, widthDp, heightDp)`: the Glance widget composed with `GlanceRemoteViews` and applied into a view.
- `WidgetLayoutPlannerTest` sweeps widths 180/250/340/420 dp × heights 80–520 dp at font scale 1.0 and 1.3 and asserts the composed widget's content height (measured with an unspecified height) fits. Any widget layout change must keep it green.
- Quick compile check of both flavors: `./gradlew :app:compileGithubDebugUnitTestKotlin :app:compilePlayDebugUnitTestKotlin`.
- Lint: `lintGithubRelease` analyses `:app` only. The KMP modules apply the standalone `com.android.lint` plugin (catalog `android-lint`, same version as AGP), which gives them `lint` tasks for their main Android sources; run `:shared:lint :sharedUi:lint` too. (The Android-KMP library plugin alone has only `lintAnalyzeAndroidHostTest`, which sees host tests only.) CI does not run lint. Fix findings, no baselines.
- Apple targets compile on macOS only (Kotlin/Native needs Xcode tools; CI on Linux skips them through `kotlin.native.ignoreDisabledTargets=true`): `./gradlew :shared:compileKotlinIosSimulatorArm64 :shared:compileKotlinWatchosSimulatorArm64 :sharedUi:compileKotlinIosSimulatorArm64` (also the `…IosArm64` / `…WatchosArm64` variants), and `:shared:linkDebugFrameworkIosSimulatorArm64 :sharedUi:linkDebugFrameworkIosSimulatorArm64` (+ `…IosArm64`) for the two frameworks. `:shared` has 193 host tests, `:sharedUi` 3.
- iOS (macOS, Xcode 27.2, `xcodegen` 2.46, iOS 18.0 deployment target):
  ```sh
  cd iosApp && xcodegen generate        # after any change of files or project.yml
  xcodebuild -project iosApp/Svitlograf.xcodeproj -scheme Svitlograf \
    -destination 'platform=iOS Simulator,id=<udid>' -derivedDataPath iosApp/build/dd build   # or test (64 Swift tests)
  ```
  Use a simulator of your own per ticket (`xcrun simctl create "SV-14 iPhone 17 Pro" "iPhone 17 Pro" com.apple.CoreSimulator.SimRuntime.iOS-26-1`,
  then its UDID): two sessions on one device share the app container.
  The Xcode build runs Gradle (`scripts/build-kotlin.sh`: `embedAndSignAppleFrameworkForXcode` for `:sharedUi` in the app, `:shared` in the
  extensions); the scheme builds serially so two Gradle runs never overlap. No team ID or certificate is committed; a personal
  `DEVELOPMENT_TEAM` goes in the git-ignored `iosApp/Config/Local.xcconfig`. Release builds exclude the x86_64 simulator architecture.

---

## 5. Code style

The owner reviews strictly. `ui/main/MainScreen.kt` is hand-formatted by the owner and is the reference for formatting.

**Structure**
1. A Compose screen file holds at most 2 `@Composable` functions plus its `@Preview`s. Every other composable goes to `ui/component/`, one per file, the file named after it.
2. Every component in `ui/component/` has private `@Preview`s in its own file with realistic fake data, wrapped in `SvitlografTheme`: the Light + Dark pair `@Preview(name = "Light")` / `@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)` (in common code `androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES`, never `android.content.res.Configuration`), named `<Composable><State>Preview` (e.g. `PlaceSectionNoFeedPreview`).
3. No trivial components: a 1–3 line composable (one styled `Text`) is inlined at its call sites. Extract a component only when it has real structure or behavior.
4. Dumb UI: composables hold no data (no hardcoded option lists, language tags, reminder choices). Data comes from the model/domain layer through the UI state; components render what they get and report events.
5. No fakes or helpers in composable files: they hold only composables and `@Preview`s. Preview fake data lives in `ui/preview/`; mapping/helper functions belong in the ViewModel, the UI state or their own type.
6. Member order in every class/object/file: companion object, public vals, public funs, protected, then private (private vals, then private funs). Mind init order: a public val initialized from a private val declared below it is null at runtime; use constructor properties, `by lazy` or getters.
7. Never `@Suppress` complexity rules (`LongParameterList`, `CyclomaticComplexMethod`, …) and never loosen `config/detekt/detekt.yml`; avoid other suppressions too (`MagicNumber`, `ReturnCount`, `TooGenericExceptionCaught`). Refactor instead: parameter objects, small classes, short functions, named constants, specific exception types.
8. No tiny helper-only files: put helpers in the type that owns them. Prefer platform APIs over home-made ones.
9. Meaningful names: no `p`, `r`, `v`, `sp`, `vm`, `w`, `h`, `val (s, iv)` etc. (`ctx` for a Context and `x`/`y` for coordinates are fine).
10. Inside functions, group statements by meaning and separate the groups with one blank line. Comments only where they explain *why*; keep useful KDoc.
11. Every `@Preview` must render in Android Studio (layoutlib): no system services, storage (`PreferenceStorage`, `FeedStorage`, `LanguageManager`) or ViewModel on a preview's path. Code that needs them is guarded (e.g. `LocalInspectionMode` in `WidgetPreview`) or kept out of the previewed composable.
12. A composable that needs dependencies (activity, ViewModel, system services) is split in two: a public function that gathers them and a private `XContent(...)` that takes only pure data plus event lambdas/actions. Previews call `XContent` (e.g. `MainScreen(host)` → `MainScreenContent(state, actions)`, `WidgetConfigScreen(createViewModel, onDone)` → `WidgetConfigScreenContent(state, onChoose, onNew)`).

**Compose resources.** Strings are read with `stringResource(Res.string.x)` and icons with `painterResource(Res.drawable.x)` (`Res` from `app.svitlograf.sharedui.resources`). Every Compose string exists in `composeResources/values` and `values-uk` (`ComposeStringsTest` checks keys and placeholders); write apostrophes plainly (no `\'`) and `%` as `%`: Compose resources only replace `%N$s` / `%N$d` and don't unescape `%%`.

**Formatting**
- Line width 100 (Android Studio's Kotlin default).
- A call that doesn't fit on one line is chopped down: exactly one argument per line, nested calls too.
- `Modifier` chains with 2+ calls: `Modifier` on its own line, each `.call()` on its own line below. A single call stays inline.
- In a call with named arguments, pass `modifier = …` last (before the trailing lambda), never as a leading or middle positional argument. A call whose only argument is the modifier may keep it positional.
- Bare literals whose meaning isn't obvious (numbers, strings, booleans) are passed as named arguments, one per line: `Release(versionCode = 99, versionName = "1.3.0", …)`, not `Release(99, "1.3.0", …)`.
- One blank line between every pair of sibling components in a Compose layout body, including after a leading `Text`.

---

## 6. Signing (critical)

- Release signing reads `keystore.properties` in the repo root (format in `keystore.properties.example`: `storeFile`, `storePassword`, `keyAlias=svitlo`, `keyPassword`). Without it the release build silently falls back to the **debug** key.
- The keystore is **not** in git. The owner keeps `svitlograf.keystore` + `keystore.properties` privately; place them at `app/svitlograf.keystore` and `./keystore.properties`.
- Release certificate SHA-256: `70e55de55644bdea02fe57a7841bdbdabfbce1dac05b3535c9dcf895e4470d32`
- Every GitHub-flavor APK **must** be signed with this key, otherwise installed apps cannot update (Android rejects a different signature). Check with:
  ```sh
  "$ANDROID_HOME"/build-tools/<ver>/apksigner verify --print-certs app/build/outputs/apk/github/release/app-github-release.apk
  ```
- For Google Play, use Play App Signing; this key can be the upload key.

---

## 7. Update system (GitHub flavor)

**Server.** The owner's Mac mini M4 serves static files from `~/services/updates/svitlograf/` (same setup as his Sleep Hub app). They are exposed through his existing Cloudflare tunnel at `https://beta.decadance.me/svitlograf/`. Files there:
```
latest.json
svitlograf-<versionName>.apk     (last 3 kept, older removed by the script)
privacy.html
```

**Manifest `latest.json`:**
```json
{
  "versionCode": 6,
  "versionName": "1.2.0",
  "file": "svitlograf-1.2.0.apk",
  "bytes": 5573954,
  "sha256": "f1599dda4e329c96852a4aadcb9c4a54082643002295eb6fc5a5257cb70bb0a8",
  "notes": { "uk": "…", "en": "…" },
  "publishedAt": "2026-11-26T…+00:00"
}
```
`file` must match `[A-Za-z0-9._-]+\.apk`. `notes` needs at least `en`.

**Client (`update/UpdateManager.kt`).**
- Background: `SyncWorker` calls `UpdateManager.checkInBackground()`, which checks at most every 6 h and posts one "update available" notification per version.
- Foreground: the app checks when opened (if the last check was more than 30 min ago) and shows an update card with the notes in the app language.
- Download goes to `cacheDir/updates/<file>.part`, then size and SHA-256 are verified, then `MainViewModel` emits `MainEffect.Install` and `MainEffectHandler` hands the file to `ApkInstaller.install()`, which opens the system installer through FileProvider authority `app.svitlograf.updates`. Android asks once for "install unknown apps" permission (`ApkInstaller.canInstall()` / `openInstallPermission()`).
- An update is offered only when `versionCode` in the feed is greater than the installed one.

**Publishing (`scripts/publish-update.sh`).**
```sh
scripts/publish-update.sh app/build/outputs/apk/github/release/app-github-release.apk release/1.2.0.json
```
- What it checks: reads versionCode/versionName with `aapt2`; refuses Play builds (no `REQUEST_INSTALL_PACKAGES`); refuses APKs not signed with the release key; refuses if `web/privacy.html` still has the `CONTACT_EMAIL` placeholder.
- What it does: builds `latest.json`, uploads APK → manifest → privacy.html as `.part` files, then atomically renames them and prunes old APKs.
- Defaults: `SVITLO_UPDATES_HOST=decadance@192.168.1.251` (LAN SSH), `SVITLO_UPDATES_KEY=~/.ssh/id_ed25519_macmini`. On the Mac mini itself run with `SVITLO_UPDATES_HOST=local`.
- Needs: Android SDK build-tools (finds `ANDROID_HOME` or the usual paths), Python 3.
- Verify after publishing:
  ```sh
  curl -s https://beta.decadance.me/svitlograf/latest.json
  curl -sI https://beta.decadance.me/svitlograf/svitlograf-<ver>.apk
  ```

---

## 8. Release checklist

1. Bump `versionCode` (+1) and `versionName` in `app/build.gradle.kts`.
2. Add `release/<versionName>.json` with short uk/en notes (1–2 sentences each, user-facing).
3. Run tests on both flavors and lint; look at the renders in `app/build/renders/` if the widget changed.
4. Build `assembleGithubRelease` (and `bundlePlayRelease` if Play is involved); verify the signing certificate.
5. **Ask the owner for OK** with a test summary and the APK.
6. After OK: commit to `main`, push, run `publish-update.sh`, check `latest.json` is live.
7. Create a GitHub release: tag `v<versionName>` on `main`, title `Svitlograf <versionName>`. Body: a **Українська** section, then an **English** section, each ending with "Version 1.1.0+ updates itself; otherwise install `svitlograf-<ver>.apk` below". Attach the APK renamed to `svitlograf-<versionName>.apk`, mark it as Latest.
8. Download the release asset back and compare its SHA-256 with the published one. Once a wrong APK was attached to a release by mistake, so this step is not optional.

---

## 9. Known pitfalls

- **Glance 1.2.0**: `ColorProvider(@ColorRes)`, `ResourceColorProvider` and `DynamicThemeColorProviders` are restricted (lint error) and custom providers are ignored for text. The only public resource-backed providers are `GlanceTheme.colors` roles (31+: launcher-resolved; below 31 Glance's fallbacks differ from ours, so `WidgetColors` uses our pairs there); never bake colour ints for a Material You role. Backgrounds: a `shape_*` drawable with an `@color` `<solid>`; `cornerRadius` works only on 31+. A Row/Column/Box renders at most 10 children (the upcoming list stops at 9 rows). `AndroidRemoteViews` needs `wrapContentSize()`, or on 31+ it fills its container.
- RemoteViews can set a TextView's size, colour and gravity but not its typeface, weight or shadow, so the countdown has one layout per upstream weight (`TimerStyle`: `widget_countdown.xml` semibold, `_medium`, `_regular`, `_shadow`); don't add more without that reason. The only other layouts are the picker's `widget_preview*.xml`.
- The looks' masks (`MaskPainter` bitmaps: bars, rings, progress) were missing in the generated picker previews on an API 36 emulator (vectors and texts render; the same looks render fully in the app and the pin dialog). Upstream builds its generated previews from RemoteViews with `setImageViewBitmap` masks too and passes them to the same `setWidgetPreview`, so this is parity, not a regression. Unresolved: whether the platform drops bitmaps in generated previews; static `prev_*` vector drawables would be the fallback.
- Preview RemoteViews are composed off the main thread (`WidgetPreview.kt`, `Dispatchers.Default`): a screen with ~20 look previews (the configure screen) stalled input and could ANR when composed on main. A paused Robolectric looper's `idle()` doesn't wait for that, so UI tests use `settle()` (`ComposeCapture.kt`: sleeps and advances the looper). A preview's countdown base is derived from its own `now` (`WidgetData.of`), because a pager page may be composed long after its state.
- A placed widget's look comes from its portrait size class (`WidgetScreen` reads `LocalAppWidgetOptions`, `OPTION_APPWIDGET_MIN_WIDTH`/`MAX_HEIGHT`, as upstream), not from each size Glance draws, so rotating or unfolding doesn't change the look; the options follow a resize inside a running session, so it needs no data reload (don't store the size class in `WidgetData`).
- A Glance `Row`/`Column` takes at most 10 children and Glance `Text` has no autosize or shadow (the No background look's text is plain white): fit sizes in code.
- A notification channel's importance can't be raised after creation, so a change needs a new channel id (`live` became `live_countdown`).
- The launcher inflates views without a font of their own in its DeviceDefault font (Google Sans on Pixels), which is taller and wider: `DeviceFont.scale` multiplies the planner's font scale and `TextLineCounter` measures with that typeface.
- Fonts (upstream 1.5.0): Google Sans where the system has it (Pixels), Roboto at the same weight elsewhere. The app's type scale (`typography()` in `SvitlografTheme.android.kt`: `google-sans` for display/headline/title/label, `google-sans-text` for body, via `DeviceFontFamilyName`), the countdown and picker-preview layouts (`android:fontFamily` + `textFontWeight`), and the timeline and `TextFitter` (`WidgetFont`) name the families. Glance texts keep the launcher's font (Google Sans Text on Pixels): Glance's `fontFamily` is a `TypefaceSpan`, which drops the weight its `fontWeight` span sets, so don't add one to a medium text. iOS keeps the system font.
- Widget texts must come from the app-language context (`ctx.withLanguage(data.language)`), also the ones a layout used to hold (headers, "Today"/"Tomorrow").
- Generated previews are rate-limited (~2 `setWidgetPreviews` calls an hour per provider; a failed call returns `SET_WIDGET_PREVIEWS_RESULT_RATE_LIMITED`): publish only through `WidgetPreviewPublisher`, which skips current previews and retries on the next trigger. A new build republishes at once, other changes after 20 minutes. Keep `layout/widget_preview*.xml` and `widget_preview.png` in step with `WidgetData.demo`.
- `GlanceAppWidget.update()` during a live session (~45 s) doesn't rerun `provideGlance`: always update through `WidgetUpdater`, which bumps `REVISION`. `Widget.onUpdate` calls `super`, then `WidgetUpdater.update`, so a running session reloads its data.
- Glance `@Preview` has no `name`/`uiMode` and renders notnight: each state has `…LightPreview`/`…DarkPreview` functions with `WidgetColorsFakes`, whose `fixed` colours also tint the `shape_*` drawables and the countdown (`WidgetColor.drawableTint`); no actions, storage or `WidgetColors.load` on a preview's path.
- Robolectric tests that trigger a Glance update need `WorkManagerTestInitHelper.initializeTestWorkManager` first.
- Widget, notifications, receivers and workers must never use the raw context for texts, or the language falls back to the system one: notifications use `context.localized()`, the widget renders in `WidgetData.language` via `Context.withLanguage`.
- Text in the widget must not wrap unexpectedly at large font scales: keep `maxLines` on single-line texts, measure multi-line text with `StaticLayout`, update `WidgetLayoutPlanner` and its test together.
- Never put the same class or file facade in two modules: moved files keep their packages (`app.svitlograf.*`), so a leftover copy in `:app` clashes with the one in `:shared`/`:sharedUi`. Move with `git mv`.
- Kotlin/Native Apple targets only build on macOS; `kotlin.native.ignoreDisabledTargets=true` keeps Linux CI (JDK 25) green. Keep Ktor and kotlinx-io out of the project: Apple networking is `UrlSessionFeedFetcher`.
- `:sharedUi` previews show a same-size placeholder instead of the Glance widget (`LocalWidgetPreview` default); only `:app`'s own previews render the widget.
- `WebView` JavaScript is enabled only in `ChannelMapClient.enableJavaScript` (`@SuppressLint("SetJavaScriptEnabled")`: the map is a fixed, trusted page); the client lets only svitlobot.in.ua load.
- Keep the `play` flavor free of `REQUEST_INSTALL_PACKAGES`, `USE_EXACT_ALARM` and the direct battery request; Play policy rejects them for this kind of app.
- Schedule edge cases already covered by `RegressionTest`: no schedule published for today, switching back to a group (no false "new schedule"), DST night countdown, emergency mode.
- The data source is a third-party repo. If its JSON format changes, `FeedParser` and `sample.json` need updating; the app must never crash on bad input (it keeps the last good cache).
- The release build uses R8 code and resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`, `app/proguard-rules.pro`), and disables AAB language splitting (`bundle.language.enableSplit = false`) so the in-app language switcher works on Google Play installs.
- The main-screen widget preview (`ui/component/WidgetPreview`, fed by `MainUiState.widget`) is Glance-composed RemoteViews applied with the application context inside `AndroidView`; the AppCompat inflater swaps in views RemoteViews cannot drive.
- The language switch relies on `configChanges=locale|layoutDirection` plus `decorView.dispatchConfigurationChanged` below Android 13; never `recreate()` or re-key content on the locale (loses scroll and text state).
- `WidgetConfigActivity` is the widget picker: a separate AppCompat activity (AppCompat applies the in-app language below Android 13) hosting `WidgetConfigScreen`, with `Theme.Svitlograf.Config` (no splash), `taskAffinity=""` and `excludeFromRecents`. Keep its component name: `widget_info.xml` and placed widgets point to it. It must not run main-app side effects (channels, sync); `MainActivity` has no config mode.
- Splash: only `MainActivity` has it. Its manifest theme is `Theme.Svitlograf.Starting` (core-splashscreen, `icon_bg` background, `ic_splash`), and `installSplashScreen()` must run before `enableEdgeToEdge()` and `super.onCreate` (it swaps to `Theme.Svitlograf`; without it AppCompat throws). `ic_splash` is `ic_launcher_fg` scaled 0.9 to fit the 72-unit splash circle: change both together (`SplashTest` checks the fit).
- iOS: Compose has no scroll awareness of native islands, so keep one island per control or per row of buttons (a `FlowRow` of islands
  stacks and overlaps on the first layout) and size them from SwiftUI (`IslandSizing.report(height:)`, read in composition). A native
  text field scrolls itself above the keyboard (`NativeTextField`, `BringIntoViewRequester`). `placedAsOverlay = false` would cut an opaque
  white hole under each island, and the Compose view must ignore only the bottom safe area, or islands draw over the nav bar.
- iOS: `GlassEffectContainer` around a custom `Layout` (button rows) made it lay out against its first child's width; the button rows
  do not use it. A glass button hugs its label, so the width goes on the label.
- iOS: Kotlin exports `() -> Unit` as `() -> Void` and clashes with SwiftUI names (`ButtonRole`; qualify as `SvitlografUi.ButtonRole`).
  Factory functions are lowerCamel (`mainViewController`): detekt's `FunctionNaming` allows no capitalised non-composable function.
- iOS widget memory: Kotlin adds under 1 MB in a Swift-only comparison on the simulator (22 MB spike baseline), but the real widget showed
  about 38 MB `phys_footprint` (Debug, simulator, large widget). Check a device before release; the fallback is an app-written snapshot.
- iOS widget gallery name and description are `LocalizedStringKey`s and follow the system language, not the in-app one (WidgetKit reads
  them once); the widgets themselves follow the stored in-app language.
- iOS reminders differ from Android's alarms in one rule: a reminder whose time has already passed (the lead time started before a sync saw the outage) is not shown. Android fires it 2 s after rescheduling and records `lastReminded` when it fires; iOS can't know when a local notification was shown, so a late one would be scheduled again at every sync. `ReminderPlanner.upcoming` documents it.
- iOS debug flags (`-resetSeen YES`, `-forceLegacyGlass YES`) apply to that launch only: the app rewrites `-forceLegacyGlass` into the App Group at every start (false when the argument is absent), so the fallback look never sticks.
- iOS: the Kotlin enum `AppShortcut` clashes with `AppIntents.AppShortcut` in Swift files that import both: write `SvitlografUi.AppShortcut`.
- iOS: Compose `graphicsLayer` doesn't scale an interop (`UIKitViewController`) view; the look preview scales the SwiftUI view to the stage
  instead. A native island inside the look pager must be `NativeIsland(interactive = false)`, or it eats the swipes.
- iOS: a Live Activity can only be started in the foreground or from a `LiveActivityIntent`; elsewhere `Activity.request` throws (logged,
  category `live`, and the outage isn't recorded as started). A `Text(timerInterval:)` or `ProgressView(timerInterval:)` range whose
  lower bound is past the upper one crashes: every one in the Live Activity is clamped.
- iOS: `Intents/` is compiled into the app and the widget, never into the Share extension; the looks' refresh button uses `RefreshIntent`, so the share target
  excludes `Shared/Looks/` and `Kotlin/LookKind+Kotlin.swift` in `project.yml`.
- iOS: Compose resources read `NSLocale.preferredLanguages`, and `AppleLanguages` is re-synced from the stored tag at launch
  (`AppLocale.restore()`); without it a stale `AppleLanguages` shows Compose texts in the system language while the islands follow the
  app's. The in-app language overrides a per-app language chosen in iOS Settings, unless it is "System". Cold-start check: set the app to
  Ukrainian, then `D=$(xcrun simctl get_app_container <udid> app.svitlograf data); xcrun simctl spawn <udid> defaults delete "$D/Library/Preferences/app.svitlograf" AppleLanguages`
  (the app's domain lives in its data container), relaunch: Compose texts stay Ukrainian and `defaults read` of the same file shows `(uk)` again.
- iOS: `BGTaskScheduler` is unavailable on the simulator (submit fails, logged and ignored), so the background refresh can't be tested
  there; the foreground paths run the same `SyncCoordinator.sync()`.
- iOS 18: Xcode 27.2 offers no iOS 18 simulator runtime, so the iOS 18 look is checked at compile time (deployment target 18.0, Debug and
  Release builds) and visually through `-forceLegacyGlass YES` on iOS 26, not on an iOS 18 runtime.
- Simulator runs: two agents using the same simulator and bundle id interfere (they share the app container); use separate devices.
- Android renders (`app/build/renders`) differ by about 1-2k pixels between runs of identical code; compare against a baseline with a
  tolerance, not byte for byte.
- Multiple agents (Antigravity and Claude) share this file (`CLAUDE.md` points here). Always `git pull` before starting work and update the current release / version history after publishing.

---

## 10. Open items / ideas

- Google Play publication: listing text, graphics and 9:16 screenshots are in `docs/play/`. Account `decadance-dev` is awaiting ID verification; next steps: confirm phone, upload `app-play-release.aab` with Play App Signing key export (`pepk.jar` from `app/svitlograf.keystore` for seamless upgrade), fill Data safety/App content forms, run 12-tester 14-day closed test.
- Optional: move the update server to GitHub Releases as a fallback if the Mac mini or the tunnel is offline (currently the app silently keeps the installed version).

## 11. Version history

| Version | Code | What changed |
|---|---|---|
| 1.0 | 1 | First release: widget, region/group, notifications, uk/en, light/dark |
| 1.1.0 | 2 | Several addresses, in-app updates from the Mac mini, Play flavor |
| 1.1.1 | 3 | Interval line in shorter widgets (no git tag) |
| 1.1.2 | 4 | Tomorrow's bar fits shorter widgets |
| 1.1.3 | 5 | Code-review fixes: false "new schedule", DST countdown, no-schedule text |
| 1.2.0 | 6 | Layouts for any widget size, app language kept in background |
| 1.2.1 | 7 | Android optimizations: R8 shrinking (~3x smaller APK), lazy timeline bitmaps, faster parser, reliability fixes |
| 1.2.2 | 8 | Power hours per day in the interval lines, interval lines kept on tall widgets, per-size layouts on Android 12+ (Samsung clipping) |
| 1.3.0 | 9 | Actual power state from a SvitloBot channel (map picker, link, share from Telegram), shown next to the schedule on the widget |
| 1.4.0 | 10 | Live countdown notification (status bar chip, lock screen/AOD, progress), app icon shortcuts with state colours, generated widget previews, Pixel widget clipping fix |
| 1.5.0 | 11 | Material 3 widget looks for every size, ready-made widgets in the picker, look picker in the app (with "Add to home screen") and per widget |
| 1.5.1 | 12 | Screen no longer jumps when picking a widget look; widget headers follow the app language |

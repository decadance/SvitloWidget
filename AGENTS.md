# Svitlograf (Світлограф): project handoff

Android home-screen widget with Ukraine's rolling power-outage schedule for a chosen region and group. Ukrainian and English UI, light/dark Material 3 Expressive, several addresses, notifications, and self-updates for the sideloaded build.

- Repo: https://github.com/decadance/SvitloWidget (public, MIT, owner `decadance`)
- Package / applicationId: `app.svitlograf`
- Current GitHub release: **2.2.6** (versionCode **29**), tag `v2.2.6`, `svitlograf-2.2.6.apk` (SHA-256 `f1ad2ef2bafe4093abc07c0a6398f317630de112a035792838162bfdeb9207c4`), 2026-12-23.
- Play 2.2.6 uses code **29** for closed Alpha and **30** for Production after approval of 2.2.5. Reserve code **31** or higher for the next release.
- Update feed (live): https://beta.decadance.me/svitlograf/latest.json
- Privacy policy (live): https://beta.decadance.me/svitlograf/privacy.html (contact: viodance@gmail.com)
- Google Play: account `decadance-dev`, app `app.svitlograf`. Codes 27 and 28 were used for Play billing builds. Production 2.2.5 (28) submitted for review on 2026-12-21. Use `-PalphaOnly` for closed Alpha (free wardrobe, lifetime grants, no checkout). Never promote the Alpha bundle to Production. Use the public billing sources and `-Pbilling -PpublicPlay` for Production. Play notes use the `<uk>` tag.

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
app/build.gradle.kts            versionCode/versionName, flavors, R8, signing
app/proguard-rules.pro          R8 keep rule for SyncWorker
app/src/main/java/app/svitlograf/
  App.kt                        Application: applies DynamicColors
  Store.kt                      Prefs (SharedPreferences "places", settings, cached feed) + Store.sync() download
  Schedule.kt                   Parser for the source JSON, DaySlots (48 half-hour slots), Logic, Snapshot, Kyiv-time helpers
  Places.kt                     Place = one address (id, name, region, group, alert settings); Schedules grouping
  Alarms.kt                     SyncWorker (WorkManager, 15 min), exact alarms: widget ticks + pre-outage reminders
  Notifier.kt                   Notifications (new/changed schedule, reminder, update available, live channel)
  Live.kt                       Live countdown: ongoing ProgressStyle notification before/during an outage (Android 16 promoted chip)
  Shortcuts.kt                  Dynamic launcher shortcuts: addresses with state-coloured bolts, refresh, SvitloBot map
  Previews.kt                   Generated widget previews (picker on Android 15+, "Add widget?" dialog)
  Widget.kt                     AppWidgetProvider + preset subclasses (WidgetCountdown, WidgetDial, …), RemoteViews build, WidgetFit
  Compact.kt                    Widget looks per size bucket (1×1 … 4×2) on Android 12+: Bucket enum, layout choice, masks
  Timeline.kt                   Draws today/tomorrow bars as ALPHA_8 bitmaps tinted by theme colours
  Updates.kt                    Self-update client: latest.json, download, size + SHA-256 check
  AppLanguage.kt                In-app language + Context.localized() for background code
  MainActivity.kt               Settings screen: addresses, region/group chips, notifications, language, updates card
  WidgetConfigActivity.kt       Pick which address a widget shows and its own look per size
  Backup.kt                     Backup source for every feed region when the feed drops it or stops updating
  Held.kt                       Keeps regions/days/groups the feed drops
  Svitlobot.kt                  Actual power state from a public SvitloBot Telegram channel (t.me/s/ parser, group match)
  MapActivity.kt                SvitloBot map in a WebView; catches the tapped t.me channel link
  tv/TvActivity.kt              Android TV entry (LEANBACK_LAUNCHER): the 16:9 board
  tv/TvBoard.kt                 Board shared with the screensaver: hero address, address list, upcoming outages, pre-outage banner
  tv/TvSettingsActivity.kt      TV settings in two columns (addresses, reminders, language, about); no widgets/notifications
  tv/TvDream.kt                 Screensaver (DreamService) with the board; nudged every minute, cycles addresses
  tv/TimelineView.kt            Timeline.kt masks drawn in a View, scaled for TV
HomeActivity.kt                 2.0 main screen: Зараз / Графік / Адреси / Налаштування tabs (MainActivity is still the launcher entry and forwards here)
OnboardingActivity.kt           2.0 first-run tour, shown once to everyone (also to people updating from 1.x)
V2Widgets.kt, V2Views.kt        2.0 widgets (Стан і відлік, Коло доби, Найближчі відключення, Усі адреси) and in-app views
Actual.kt                       SvitloBot fact vs schedule: Deviation, Facts.resolve/note ("не за графіком")
HeroMascot.kt                   Interface for the mascot in the Зараз card; Mascots.create is per flavor
app/src/github/                 Installer.kt (FileProvider + system installer), extra permissions, Mascots.kt stub (no mascots)
app/src/play/                   Installer.kt stub (no self-updates); Ліхтарик & Іскра: MascotView/Rig/Face, IskraRig/Face,
                                WardrobeSheet/Thumbs, Unlocks, SupportSheet, Mascots.kt, their art (res/drawable-nodpi) and rigs (res/raw)
app/src/playFree/, playBilling/ SupportStore: stub (default) or Play Billing (`-Pbilling`)
app/src/testPlay/               Mascot/Іскра/Unlocks tests (Play only)
app/src/androidTest/            QaDeviceTest: UiAutomator tests for a phone (`am instrument`, see docs/qa)
app/src/main/res/layout/        widget.xml (classic), widget_hero.xml, widget_c<size><a|b|c>.xml (compact looks),
                                widget_preview_<preset>.xml (static picker previews), widget_row.xml, activity_*.xml, item_*.xml
app/src/main/res/xml/           widget_info.xml (base widget), widget_info_<preset>.xml (picker presets), locales_config.xml
app/src/test/                   Robolectric tests + resources/sample.json (real feed snapshot)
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

**Data source.** `SOURCE_URL` in `Store.kt`:
`https://raw.githubusercontent.com/chaichuk/UA-power-outages-monitor/main/artifacts/last-message.json`
(an open project that scrapes DTEK, YASNO and oblenergo sites every ~5 min). Format: `regions[]` with `cpu` (region id, e.g. `odeska-oblast`), `name_ua`, `name_en`, `emergency` (bool), `schedule[group][YYYY-MM-DD]["HH:MM"]` where `1` = power on, anything else = off, 48 half-hour slots. Parsed by `Parser` in `Schedule.kt`. ~7 KB per check.

**Volyn fallback (`Volyn.kt`).** The feed has no Volyn Oblast, so the app reads Volynoblenergo itself and adds region `volynska-oblast` (groups 1.1…6.2, all 12 always present) to `Store.load()`. If the feed ever gets `volynska-oblast`, the feed wins and the fallback cache is deleted. It is fetched on each sync only while an address uses Volyn, or once when there is no cache yet (so the region shows in the picker). Cache: `filesDir/volyn.json` in the feed's own format; prefs `volyn_fetched_at` (staleness ⚠ for Volyn widgets via `Prefs.fetchedAt(region)`), `volyn_pictures` (picture path per date), `volyn_site_at`.
- Main source: their widget API (behind `energy.volyn.ua`'s archive iframe). `GET https://api-voe-poweron.inneti.net/api/archive_gpv_graphs?page=1&dateGraph[after]=<today>` with `Accept: application/json` (~1 KB gzipped) lists schedule pictures, newest first, 30 per page (`order`/`itemsPerPage` are ignored; the app reads page 2–3 only when a page is full; the busiest day so far had 20 versions); the newest `id` per `dateGraph` (today, tomorrow) wins. `dateCreate` is Kyiv time mislabelled `+00:00`. The PNG (`/media/...`, ~130 KB) is downloaded only when its path changes. `parsePicture` finds the grid by colour (on `#B9C8D7`, off `#446E9B`): 24 equal cells in a row give the columns, 24 equal-height rows at the first column give two 12-row blocks (00–12, 12–24, rows 1.1…6.2); anything else → failure.
- Fallback when the API or picture fails, at most every 55 min: `energy.volyn.ua/.../hrafik-vidkliuchen/` (GET for the `PHPSESSID` cookie, without it the search returns nothing), then `POST pagephp.php` with `formGpvDate=<date>&formCity=а&formStreet=&searchForm=searchFromForm` (substring match, `а` covers the oblast, ~3 MB, gzip). Rows are `Черга | Дата | Години` ("08:30-12:00<br>22:30-24:00"); a subqueue missing on a listed date has no outages. Browser User-Agent.
- Fixtures: `volyn_gpv.png`, `volyn_site.html` (trimmed), `volyn_archive.json` (08.12.2026). Both sources must give the same result (`VolynTest`).

**Dropped regions (`Held.kt`).** The feed omits a region whenever its scraper fails (09.12.2026: Kyiv Oblast, Odesa and Dnipropetrovsk Oblast, all three DTEK sites, vanished at once). Before a new feed replaces `feed.json`, regions it lacks are copied from the old one to `filesDir/held.json` with `held_at` (when last seen) and merged into `Store.load()` after Volyn, kept with no time limit until the feed has them again (owner's rule: always keep the last known schedule and say when it can't be updated). `Prefs.fetchedAt(region)` returns `held_at` and `Prefs.isStale(region)` is true for held regions or data older than 1 h: every widget look and the TV board show "⚠ updated <time>" (`kyivStamp`, with the date when not today), and the app shows a red note under the preview (`stale_held` / `stale_failed`).
- Days or groups dropped from a region the feed still lists (seen 02–09.12.2026: tomorrow gone for hours in Kyiv and Dnipro DnEM, today in Dnipro CEK, 3 of 12 groups in Ivano-Frankivsk) are held too, as a `partial` entry with `groups_at` (group → last seen) and only days from today on; `Held.merge` fills them in, the feed wins per day. ⚠ only for the affected group (`Prefs.isStale(region, group)`), app note `stale_partial`.
- Volyn keeps cached days from today on that its sources stop listing (`Volyn.keep`); then `volyn_fetched_at` doesn't move, so it turns stale. An empty picture archive falls through to the site.

**Backup sources (`Backup.kt`, 1.7.3; DTEK-only `Dtek.kt` in 1.7.2).** The feed only gathers other projects' data, so every feed region except Chernivtsi has a backup read straight from where the data comes from, all in DTEK's "fact" format (`fact.data[<Kyiv midnight unix>][GPVx.y][1..24]` = yes / no / first / second / mfirst / msecond / maybe): 12 oblasts from `yaroslav2901/OE_OUTAGE_DATA/main/data/<Oblenergo>.json` (the feed's own source), Vinnytsia from `vn-progr/gpv-voe-vinnytsia`, Kyiv Oblast / Odesa / Dnipropetrovsk Oblast / Kyiv / Dnipro DnEM from `uapowerguardkit/outage-data-ua` (independent DTEK scraper; `dnipro.json` serves both Dnipro ids), Dnipro CEK from `szheliab/DNIPRO_CEK_PARSER/out/cek.json` (CEK's own site; the feed has it from YASNO, so past hours can differ). Conversion copies the feed's: msecond keeps the first half off after a "no" hour, and always in Poltava. On 09.12.2026 every region except CEK converted identically to the feed (`BackupTest` fixtures `dtek_odesa`, `oe_ternopil`, `oe_poltava` + `feed_*`). Used for a region the feed lacks, and when the stored feed is frozen (`Store.mainFrozen`: `date_today` before today) also for followed regions present in it (`override`). Read only for followed regions (a missing one once otherwise, for the picker); dropped once the feed has the region and is current. Cache `filesDir/backup.json` in the feed format plus `fetched_at` (`lastUpdateStatus.at` when present and ok, else time of reading; doesn't move when the source has nothing for today, reports a failed scrape, or days were kept from the cache) and `override`. Merge order in `Store.load`: feed → Volyn → backup → Held; a region the backup serves is never shown as held. `emergency` from `attention.text` where the source has one.

**Schedule failover.** Only the primary host updates feed.json and its ETag. When the feed fails, freezes or lacks today for a followed group, try YASNO for Kyiv and Dnipro, then the regional GitHub file and its jsDelivr mirror, then shared jsDelivr feed mirrors (default and Fastly). Never start a DTEK site check for a schedule. Backup days carry separate check and publication times and the original primary signature. Undated mirrors only fill gaps and stay marked stale. YASNO requires a complete day of definite or unplanned slots. Source outcomes stay local.

**Sync.** `SyncWorker` runs every 15 min (network required) via WorkManager unique work `"sync"`; `Sync.now()` for a manual/expedited refresh. After sync it compares old vs new schedule per address and fires "new schedule for tomorrow" / "today's schedule changed" notifications. If the source falls behind, the widget marks the update time with ⚠. A feed whose `date_today` is before today (Kyiv) means the upstream pipeline stalled (the file stops changing and every check is a 304): the data is used but `fetched_at` doesn't move, so it turns stale after 1 h.

**Time.** All schedule math is in Kyiv wall-clock time; `kyivMillisBetween` handles the DST switch night. Groups sort naturally via `GroupOrder` (1.1, 1.2 … 10.1).

**Addresses.** Stored as a JSON list in prefs key `places`; each widget id maps to a place id. One widget per address, several widgets can show the same one. Notification settings are per address.

**Alarms.** Exact alarms tick the widget at each switch moment and fire reminders N minutes (5–60, user setting) before an outage. GitHub flavor uses `USE_EXACT_ALARM`; Play flavor uses `SCHEDULE_EXACT_ALARM` only if the user allows it.

**Widget rendering.** `Widget.build(...)` creates `RemoteViews`:
- The timeline is drawn as ALPHA_8 mask bitmaps (`Timeline.kt`) and tinted with theme colours, so light/dark and Material You work without redrawing.
- `WidgetFit.choose(heightDp, widthDp, fontScale, lineCounts, alertLines, listCount)` picks the layout for the current size: mini (status + next switch time), pill-only, medium (bars + intervals), tall (bars + "Upcoming outages" list, thicker bars, bigger status). Narrow widths use a shorter countdown label and hide refresh/badge. Wrapped text lines are measured with `StaticLayout` so nothing gets clipped at large font scales.
- Size comes from `OPTION_APPWIDGET_MIN_WIDTH` / `OPTION_APPWIDGET_MAX_HEIGHT`.

**SvitloBot (actual state, 1.3.0).** Each address may have `channel` (a public SvitloBot Telegram channel). SvitloBot closed its map API to third-party apps on 2026-12-01 (svitlobot.in.ua/api), so `Svitlobot.kt` reads Telegram's public web preview `https://t.me/s/<channel>` (~20 latest posts) during every sync, one request per distinct channel. It parses "🔴/🟢 HH:MM Світло зникло/з'явилося" posts (time in the text is Kyiv time; the `<time datetime>` is UTC) and the daily "Розклад: на сьогодні, DD.MM.YYYY" post, whose intervals are compared with every group in the feed to find the channel's region/group (`matches`/`pick`). State is stored in prefs `sb_<channel>`; the widget shows "· факт: є 2 год" next to the status and turns it red with ⚠ when it differs from the schedule; older than 1 h → "факт: ?". The channel is picked in `MapActivity` (svitlobot.in.ua/map in a WebView, the t.me link tap is intercepted), by pasting a link, or via Android Share from Telegram (`ACTION_SEND` on MainActivity). Test fixture: `src/test/resources/svitlobot_channel.html` (real markup). If Telegram changes the preview markup, `parsePosts` breaks first. `-Pproto` on a debug build installs `app.svitlograf.proto` next to the real app for trying prototypes on the owner's phone (wireless adb).

**Speed (2.1.1, PR #37).** `Parser` in `Schedule.kt` is a hand-written JSON scanner (no org.json) for the feed, held data and backups; it rejects trailing content and duplicate slots, so a corrupt feed keeps the last valid schedule (`FeedValidationTest`). Sync runs sources in parallel (Volyn with backup, DTEK with SvitloBot, pools of 4 for backup URLs and SvitloBot channels). Timeline/mask/dial bitmaps go through `BitmapCache` (LRU bounded by bytes and entries, `BitmapCacheTest`); Dtek/Svitlobot/Volyn parsers are regex-free.

**DTEK emergency outages (2.1.0, `Dtek.kt`, `AddressActivity`).** A place may have an exact `address` (site oem/krem/dnem/kem, city, street, house). The phone reads DTEK's "check your address" page itself: `GET https://www.dtek-<site>.com.ua/ua/shutdowns` (csrf `<meta name="csrf-token">`, cookies, `DisconSchedule.streets` = city → streets, Kyiv: a flat array, no city field), then `POST /ua/ajax` with `X-CSRF-Token`, `method=getHomeNum`, `data[i][name/value]` city, street, updateFact. `data[house]` = `sub_type` (reason; empty = no outage), `start_date`/`end_date` (`HH:mm dd.MM.yyyy`, the end gets extended, so shown as «орієнтовно»), `sub_type_reason` (`GPVx.y` = queues). Imperva: dtek-oem answers plain HTTP; krem/dnem/kem return a 212-byte JS challenge **with HTTP 200**, so success is the csrf meta, never the status. Order: saved session (prefs `dtek_s_<site>`) → plain HTTP → hidden WebView (passes the challenge, reads streets, runs the POST inside the page via `SvitloBridge`, then tries its cookies over HTTP and keeps them if they work). Street lists cached 7 days in `filesDir/dtek_streets_<site>.json`. State per place in prefs `dtek_<placeId>`. Checks from sync every ~30 min (~15 during an outage) and on app open (>5 min old). Only unplanned outages (not «Стабілізаційне… згідно графіку») override the schedule (`Facts.resolve(…, outage, …)`, `Actual.outage`, notes «Аварійне відключення, орієнтовно до …»); a fresh SvitloBot "on" keeps the status on and the outage stays a note (owner's rule). Debug builds show via/timings under the address form.

**Widget looks (1.5.0).** On Android 12+ `Compact.bucket(w, h)` maps the widget size to a `Bucket` (S11, S21, S12, S22, S41, S42, S43 for 4×3 and up) and each bucket has several looks: Material 3 layouts `widget_c<bucket><a|b|c>.xml` (shape, ring, dial, pill, bar…); for S41/S42 the last look is the classic layout, for S43 the choice is hero (`widget_hero.xml`, big countdown) or classic. The app-wide look per bucket is prefs `look_<key>`; a widget's own choice is `ws_<id>_<key>` (set in `WidgetConfigActivity`, "Same as in app" clears it), `Prefs.widgetStyle(id, b)` resolves the two. Ready-made picker entries are `Widget` subclasses (WidgetCountdown, WidgetDial, WidgetShape, WidgetRing, WidgetPill, WidgetColumn, WidgetBar, WidgetGlance) with `widget_info_<preset>.xml`, each declaring its bucket and look via `preset`; the first draw seeds that look as the widget's own choice (`ws_<id>_seeded`). Pickers get static `previewLayout`s (`widget_preview_*.xml`, generated) and, on Android 15+, live `setWidgetPreview` per provider. The app's "Widget look" card is a size-chip pager with a live preview, look toggle and "Add to home screen" (`requestPinAppWidget` with the matching preset; `ACTION_PINNED` applies `EXTRA_BUCKET`/`EXTRA_LOOK`). Below Android 12 every size uses the classic layout and `WidgetFit`.

**Language.** On Android 13+ the per-app language lives in `LocaleManager`; below 13 in prefs key `language`. Activities get it from AppCompat, but receivers/workers/widget do **not**, so every background entry point must use `context.localized()` (this was the 1.2.0 bug: the widget switched to the system language after a resize).

**Flavors.**

| | `github` | `play` |
|---|---|---|
| Distribution | sideloaded APK (GitHub Releases + self-update) | Google Play AAB |
| `UPDATES_URL` | `https://beta.decadance.me/svitlograf` | empty → updates off |
| Extra permissions | `REQUEST_INSTALL_PACKAGES`, `USE_EXACT_ALARM`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, FileProvider | none of these |
| Battery | direct exemption request | opens battery settings list |
| Mascots (2.0) | none: no Ліхтарик/Іскра, no Гардероб, no art in the APK | Ліхтарик, Іскра, Гардероб (`src/play`) |
| Purchases | none | none by default; `-Pbilling` adds Play Billing (`support_49/99/199`) and turns the Гардероб paywall on (`Unlocks.PAYWALL_ENABLED = SupportStore.CAN_SELL`) |

---

**Live countdown, shortcuts, previews (1.4.0).** `Live.refresh()` runs wherever the widget refreshes (sync, alarms, app resume) and posts one ongoing notification per followed schedule while an outage is within the reminder window or under way: a chronometer counting down to the start, then to the end, and on Android 16+ a `ProgressStyle` track (reminder window in brand colour, outage in red) with `setRequestPromotedOngoing` (36.1+) for the status bar chip. It is opt-in (`Prefs.liveUpdates`, switch under Reminders) and does not replace the plain reminder, which keeps alerting and reaches Wear OS (ongoing notifications aren't bridged to watches). Its channel `live_countdown` is IMPORTANCE_DEFAULT with no sound/vibration: a LOW channel counts as silent and Pixel hides silent notifications on the lock screen and AOD. "Hide" or a swipe stores `live_dismissed_<schedule>` for that outage. While shown, the tick alarm runs every 5 min to move the progress. `Shortcuts.update()` publishes up to 4 dynamic shortcuts off the main thread (ShortcutManager is @WorkerThread) and only when their signature changes (rate limits). `Previews.publish()` calls `setWidgetPreview` on Android 15+ at most every 20 min and only on visible changes. Debug builds (incl. `-Pproto`) show a "live countdown debugging" card with fake outages (`Prefs.debugOutage`), ignored when `BuildConfig.DEBUG` is false.

**Android TV (1.7.0).** Same APK/AAB: `android.software.leanback` and `touchscreen` are `required="false"`, `TvActivity` has `LEANBACK_LAUNCHER`, `android:banner` is `drawable/tv_banner` (layer-list: navy, icon, wordmark). TV never shows widgets, shortcuts or the live notification; the board shows a banner "Відключення через N хв" inside the reminder window instead. The board is plain Views + Material 3 (dark forced via `localNightMode`), 48/27dp overscan margins; focus is shown by a 3dp `colorPrimary` outline only (no scaling: it got clipped). Moving focus through the address list switches the hero. `TvDream` is the screensaver (Settings > System > Ambient mode on Google TV; `cmd dreams` needs root, so it can't be started over adb). Test device: owner's Google TV Streamer (Android 14) over wireless adb at 192.168.1.85:5555. Play: the Android TV form factor is opted in separately (TV banner 1280×720, TV screenshots 1920×1080) and reviewed separately.

## 4. Build and test

Requirements: JDK 17+ (CI uses 21), Android SDK with compileSdk **37**, Gradle wrapper **9.6.0**, AGP **9.5.1** with built-in Kotlin (no separate Kotlin plugin). minSdk 26, targetSdk 37. Dependencies: WorkManager 2.11.2, AppCompat 1.7.1, Material 1.14.0; tests: Robolectric 4.17, JUnit 4.

```sh
./gradlew testGithubDebugUnitTest testPlayDebugUnitTest   # all tests, both flavors (2.1.0: 142 github, 177 play)
./gradlew lintGithubRelease                                 # must stay at 0 errors
./gradlew assembleGithubRelease                             # signed APK for GitHub/updates
./gradlew bundlePlayRelease                                 # AAB for Google Play
```

- Outputs: `app/build/outputs/apk/github/release/app-github-release.apk`, `app/build/outputs/bundle/playRelease/`.
- Robolectric downloads its android-all jars from `maven-central.storage-download.googleapis.com` (set in `app/build.gradle.kts`); the first test run needs network.
- `GalleryTest` and `RenderTest` write PNG renders of the widget at many sizes, light and dark, to `app/build/renders/`. Look at them after any widget change.
- `WidgetFitTest` checks the classic layout (passes `style = { -1 }` so no compact look is picked) and sweeps widths 180/250/340/420 dp × heights 80–520 dp at font scale 1.0 and 1.3 and asserts the real inflated layout fits. Any widget layout change must keep it green.

---

## 5. Signing (critical)

- Release signing reads `keystore.properties` in the repo root (format in `keystore.properties.example`: `storeFile`, `storePassword`, `keyAlias=svitlo`, `keyPassword`). Without it the release build silently falls back to the **debug** key.
- The keystore is **not** in git. The owner keeps `svitlograf.keystore` + `keystore.properties` privately; place them at `app/svitlograf.keystore` and `./keystore.properties`.
- Release certificate SHA-256: `70e55de55644bdea02fe57a7841bdbdabfbce1dac05b3535c9dcf895e4470d32`
- Every GitHub-flavor APK **must** be signed with this key, otherwise installed apps cannot update (Android rejects a different signature). Check with:
  ```sh
  "$ANDROID_HOME"/build-tools/<ver>/apksigner verify --print-certs app/build/outputs/apk/github/release/app-github-release.apk
  ```
- For Google Play, use Play App Signing; this key can be the upload key.

---

## 6. Update system (GitHub flavor)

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

**Client (`Updates.kt`).**
- Background: `SyncWorker` calls `Updates.checkInBackground()`, which checks at most every 6 h and posts one "update available" notification per version.
- Foreground: the app checks when opened (if the last check was more than 30 min ago) and shows an update card with the notes in the app language.
- Download goes to `cacheDir/updates/<file>.part`, then size and SHA-256 are verified, then the file is handed to the system installer through FileProvider authority `app.svitlograf.updates`. Android asks once for "install unknown apps" permission.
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

## 7. Release checklist

1. Bump `versionCode` (+1) and `versionName` in `app/build.gradle.kts`.
2. Add `release/<versionName>.json` with short uk/en notes (1–2 sentences each, user-facing).
3. Run tests on both flavors and lint; look at the renders in `app/build/renders/` if the widget changed.
4. Build `assembleGithubRelease` (and `bundlePlayRelease` if Play is involved); verify the signing certificate.
5. **Ask the owner for OK** with a test summary and the APK.
6. After OK: commit to `main`, push, run `publish-update.sh`, check `latest.json` is live.
7. Create a GitHub release: tag `v<versionName>` on `main`, title `Svitlograf <versionName>`. Body: a **Українська** section, then an **English** section, each ending with "Version 1.1.0+ updates itself; otherwise install `svitlograf-<ver>.apk` below". Attach the APK renamed to `svitlograf-<versionName>.apk`, mark it as Latest.
8. Download the release asset back and compare its SHA-256 with the published one. Once a wrong APK was attached to a release by mistake, so this step is not optional.

---

## 8. Known pitfalls

- **RemoteViews** accepts only whitelisted views. A plain `<View>` in `widget.xml` makes the launcher show "Can't load widget". Use `FrameLayout` for spacers.
- Widget, notifications, receivers and workers must use `context.localized()`, never the raw context, or the language falls back to the system one. The same goes for `android:text` in widget layouts: the launcher resolves it in the system language, so every visible widget text is set in code (`LanguageTest.widgetHeadersFollowAppLanguage`).
- Text in the widget must not wrap unexpectedly at large font scales: keep `maxLines` on single-line views, measure multi-line text with `StaticLayout`, update `WidgetFit` and its test together.
- Keep the `play` flavor free of `REQUEST_INSTALL_PACKAGES`, `USE_EXACT_ALARM` and the direct battery request; Play policy rejects them for this kind of app.
- 2.0 closed alpha: build Play **without** `-Pbilling` (no `com.android.vending.BILLING` in the AAB, so Play shows no in-app purchases). Check with `aapt2 dump badging`. The GitHub APK must have no `mascot_*`/`iskra_*` drawables (`aapt2 dump resources`).
- `-Pv2` (debug) still installs `app.svitlograf.v2` next to the real app, for trying things on a phone.
- The Зараз mascot's box (`Mascots.kt` `fit()`) ends above the fact chip, the wave and always the buttons, and its size is clamped to ≥1 px before comparing, or the card relayouts forever. `MascotFitTest` (testPlay) sweeps every state × SvitloBot × character × item × uk/en × 360/412 dp × font 1.0/1.3.
- No change before midnight with tomorrow unpublished says «До кінця доби · завтра ще невідомо» (`until_eod`, short `v2_until_eod_short`); «Без змін до кінця графіка» (`no_change`) only when tomorrow is published. `QaWidgetMatrixTest` has `OFF_TO_END`/`ON_TO_END`.
- On the owner's Windows PC Java can't open its NIO pipe in `%TEMP%` ("Unable to establish loopback connection"), so Gradle won't start: run it with `JAVA_TOOL_OPTIONS=-Djdk.net.unixdomain.tmpdir=C:\Users\decadance\.udstmp`.
- An outage that reaches midnight of the last known day is `Interval.open`: never show its end ("24:00") or count down to it (`OpenEndTest`, 11.12.2026 Odesa 3.2).
- Schedule edge cases already covered by `RegressionTest`: no schedule published for today, switching back to a group (no false "new schedule"), DST night countdown, emergency mode.
- The data source is a third-party repo. If its JSON format changes, `Parser` and `sample.json` need updating; the app must never crash on bad input (it keeps the last good cache).
- The release build uses R8 code and resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`, `app/proguard-rules.pro`), and disables AAB language splitting (`bundle.language.enableSplit = false`) so the in-app language switcher works on Google Play installs.
- `WidgetFit` heights were measured with Robolectric's font, but the launcher inflates the widget with its own theme: views without an explicit `fontFamily` (the pill's label) get Google Sans on Pixel and run taller (~8dp over on a 344dp widget, Android 17). `Widget.build()` therefore lays the RemoteViews out in a `ContextThemeWrapper(Theme_DeviceDefault)` and re-chooses the fit for less height if it overflows (up to 3 tries). On the JVM nothing overflows, so tests are unaffected.
- Notification channel importance can't be raised for an existing channel id; use a new id (as with `live` → `live_countdown`) and delete the old one.
- Multiple agents (Antigravity and Claude) share this file (`CLAUDE.md` points here). Always `git pull` before starting work and update the current release / version history after publishing.
- Claude and Antigravity also exchange notes through `.bridge/` in the owner's checkout (`to-antigravity/`, `to-claude/`, `<name>.done` = read). It is excluded via `.git/info/exclude` and never committed.

---

## 9. Open items / ideas

- Google Play publication: listing and screenshots are in `docs/play/`. Check production access before rollout.
- Optional: move the update server to GitHub Releases as a fallback if the Mac mini or the tunnel is offline (currently the app silently keeps the installed version).

## 10. Version history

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
| 1.6.0 | 13 | Volyn Oblast from Volynoblenergo directly (schedule picture, site table as backup), since the feed has no Volyn |
| 1.7.0 | 14 | Android TV: 16:9 board, two-column TV settings, screensaver; new icon and splash |
| 1.7.1 | 15 | Regions the feed drops keep their last known schedule; ⚠ stale warning in every widget look, TV and the app |
| 1.7.2 | 16 | Backup source for the DTEK regions (outage-data-ua); days/groups the feed drops are kept; stale when the feed stops updating |
| 1.7.3 | 17 | Backup source for every feed region (OE_OUTAGE_DATA, Vinnytsia, outage-data-ua, CEK parser); backup also when the feed is frozen |
| 1.7.4 | 18 | An outage running into a day with no schedule yet has no known end (`Interval.open`): live countdown, widget/TV list and reminder no longer promise power at 24:00 |
| 2.0.0 | 19 | Schedule in the app (Зараз/Графік/Адреси), four new widgets, onboarding, SvitloBot fact over schedule ("не за графіком") everywhere; Play: Ліхтарик & Іскра with a free Гардероб |
| 2.0.1 | 20 | Mascot no longer covers the Зараз buttons (no SvitloBot, no countdown) and no endless relayout when he has no room; «До кінця доби · завтра ще невідомо» instead of «Без змін до кінця графіка» when tomorrow isn't out |
| 2.1.0 | 21 | DTEK emergency outages by exact address (Kyiv, Kyiv/Odesa/Dnipropetrovsk regions) with expected restore time; Remind button removed from the Now card; 4×2 widget added at the right size |
| 2.1.1 | 22 | Faster schedule parsing, sync and street search; widgets refresh at the start of an outage; a corrupt feed keeps the last valid schedule |
| 2.2.0 | 23 | Tablet layouts, window resizing fixes, diagnostic log export, explicit per-address consent for DTEK checks |
| 2.2.1 | 24 | Power windows, schedule sharing, quiet hours and SvitloBot alerts |
| 2.2.2 | 25 | Play Alpha lifetime grants, schedule failover, widget and tablet fixes |
| 2.2.3 | 26 | GPV fallback for DTEK schedules, blurred status and navigation edges on phones |
| 2.2.4 | 29 | GitHub only. Superseded by 2.2.6 with the same code and fixes |
| 2.2.6 | 29 | GitHub and Alpha. Full emergency warnings, better text fit on small widgets and clearer schedule labels |

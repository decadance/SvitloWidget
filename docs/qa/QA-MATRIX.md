# Світлограф 2.0 — QA matrix

What the 2.0 build has, and what checks each part. Legend: **JVM** = plain unit test, **RB** = Robolectric (runs on PC, no phone),
**DEV** = instrumented test on the Pixel (`QaDeviceTest`), **CRAWL** = scripted tap-through and monkey run on the Pixel, **MAN** = by hand only.

## States (rows of every widget/screen check)

| # | State | How it is made in tests |
|---|---|---|
| S1 | Power on by schedule, fact agrees | sample feed, ON slot + fresh fact `on` |
| S2 | Power off by schedule, fact agrees | OFF slot + fresh fact `off` |
| S3 | **On, off schedule** (schedule off, SvitloBot on) | OFF slot + fresh fact `on` |
| S4 | **Off, off schedule** (schedule on, SvitloBot off) | ON slot + fresh fact `off` |
| S5 | Fact stale (> 40 min) → schedule only | fact checked 90 min ago |
| S6 | No fact / no channel | no `sb_*` entry |
| S7 | Schedule not published for today | date outside the feed |
| S8 | Address not set up | place without region/group |
| S9 | Emergency outages (region flag) | region `emergency = true` |
| S10 | Several addresses | 2 places (Дім, Робота), different groups |
| S11 | Midnight / open end of day / tomorrow | `LogicTest`, `WidgetFitTest`, timeline tests |
| S12 | DST change in Kyiv | `RegressionTest.countdownSurvivesTheClockChange` |

Languages: **uk**, **en** (both in every RB sweep). Theme: light and dark (CRAWL toggles, DEV round trip). Font scale 1.0 and 1.3 (`WidgetFitTest`).
Flavors: **github** and **play** (the whole unit suite runs on both). Paywall: `PAYWALL_ENABLED` false (alpha) and true (`UnlocksTest`).

## Widgets

| Widget | Looks × sizes | Checks |
|---|---|---|
| Classic (`Widget`) | big countdown, pill; 4×3+ and Android 8–11 sizes | RB `QaWidgetMatrixTest` (S1–S9 × uk/en × 15 sizes), `WidgetFitTest`, `RenderTest` PNGs |
| Compact 1×1 | 3 looks | RB matrix |
| Compact 2×1 | 3 looks | RB matrix |
| Compact 1×2 | 2 looks | RB matrix |
| Compact 2×2 | 3 looks | RB matrix |
| Compact 4×1 / 4×2 | 2 looks + classic | RB matrix |
| 2.0 Статус | one look, all sizes ≥ 180×80 | RB matrix, `offScheduleIsShownByEveryWidget` |
| 2.0 Циферблат (day) | ≥ 90×90 | RB matrix |
| 2.0 Найближчі (next) | ≥ 180×110 | RB matrix |
| 2.0 Адреси (places) | ≥ 180×70, 1–2 columns | RB matrix |
| Pinning from the app | every look | DEV `pinWidgetReachesTheSystemDialog` (to the launcher dialog), MAN: finishing the pin |
| Real launcher fonts | Google Sans on Pixel | MAN / CRAWL screenshots (Robolectric uses Roboto) |

The matrix test lays every render out at its exact size and fails on text that is cut, pushed outside the widget or
ellipsized (except place names and other free text). It saves one PNG per finding kind in `app/build/qa/png`.

## App screens and controls

| Screen | Controls | Checks |
|---|---|---|
| Зараз | address chips, hero card, remind toggle, share, mascot → Гардероб, dial today/tomorrow, «Весь графік», refresh, «Додати віджет», permission rows | RB `QaScreensTest` (tap everything, S1/S2/S5/S6/S8, uk+en), DEV `everyTabOpens` |
| Графік | today/tomorrow, day view, off-schedule hatch + chip | RB crawl, DEV `scheduleTodayAndTomorrow` |
| Адреси | cards (tap → Зараз), ⋮ menu (edit/delete), FAB add | RB crawl, DEV `newAddressThatIsLeftEmptyIsRemoved` |
| Налаштування | theme, language, minutes before, toggles, mascot on/off, tour, widgets, about, debug panel | RB crawl (incl. recreate on theme/language), DEV `settingsThemeRoundTrip` |
| Гардероб (sheet) | character switch, slot tabs, tiles, reset, close | RB crawl (sheet taps), DEV `wardrobeOpensWearsAndCloses`, `UnlocksTest` |
| Підтримати (sheet) | 3 tiers, restore | hidden in alpha (`closedAlphaShipsWithoutPaywall`) |
| Адреса (MainActivity place) | region, groups, reminders, SvitloBot check/map/remove | RB crawl |
| Віджети (MainActivity widgets) | sizes, looks, add to home screen | RB crawl, DEV pin |
| Про застосунок | updates, privacy, debug outage buttons | RB crawl |
| Налаштування віджета | address list, new address, done | RB crawl |
| Тур (onboarding) | language, next, skip | RB `onboardingWalksThrough`, DEV `tourWalksThrough` |
| ТВ board / TV settings | refresh, settings, rows | RB crawl |
| Live notification | before/during, off-schedule title | JVM `LiveTest`, MAN on the phone |
| Mascot mood | fact beats schedule | JVM `FactsTest`, `MascotMoodTest` |

## Data and logic

| Area | Tests |
|---|---|
| Schedule parsing, intervals, next change | `LogicTest`, `VolynTest`, `PlacesTest` |
| SvitloBot: links, posts, events, schedules, broken pages | `SvitlobotTest`, `SvitlobotEdgeTest` |
| Fact vs schedule (4 combinations + stale + missing) | `FactsTest` |
| Backups, updates, language | `BackupTest`, `UpdatesTest`, `UpdateServerTest`, `LanguageTest` |
| Mascots (rig, render, moods) | `MascotRigTest`, `MascotRenderTest`, `IskraRigTest`, `IskraRenderTest`, `MascotMoodTest`, `GalleryTest` |
| Paywall flag | `UnlocksTest` |

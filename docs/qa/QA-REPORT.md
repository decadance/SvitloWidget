# Світлограф 2.0: QA regression report

Build: `D:\dev\svitlograf-rig`, debug `-Pv2` (app.svitlograf.v2), flavors github and play. Nothing committed.
What is checked and by which test: [QA-MATRIX.md](QA-MATRIX.md).

## Automated tests

| | Before | After |
|---|---|---|
| Unit + Robolectric tests (each flavor) | 130 | 148 |
| Widget renders checked for cut text | — | ~1,500 per run (every widget, look, 15 sizes, 8 states, uk+en) |
| Taps in the screen crawl | — | ~850 per run (every screen, sheet and dialog, 5 states, uk+en) |
| On-device UI tests (`QaDeviceTest`) | 0 | 7 (all pass on the Pixel) |

New test files:
- `QaWidgetMatrixTest`: the widget matrix, plus a check that every widget shows off-schedule states.
- `QaScreensTest`: the screen crawl. It covers home tabs in every state and both languages, the unconfigured app with no data, the address/widgets/about screens, widget setup, the tour, the TV screens and the wardrobe sheet.
- `SvitlobotEdgeTest`: odd and broken SvitloBot posts and pages.
- `FactsTest`: fact vs schedule, all 4 combinations, plus stale and missing facts.
- `QaDeviceTest` (androidTest): tabs, schedule, wardrobe, adding an empty address, theme, pinning a widget up to the launcher dialog, and the tour. It saves and restores the app's settings around each test.

Run them:
- PC: `.\gradlew.bat -Pv2 testGithubDebugUnitTest testPlayDebugUnitTest`. Reports: `app/build/qa/*.txt`; pictures of each finding: `app/build/qa/png`.
- Phone: `.\gradlew.bat -Pv2 assemblePlayDebug assemblePlayDebugAndroidTest`, install both APKs, then `adb shell am instrument -w app.svitlograf.v2.test/androidx.test.runner.AndroidJUnitRunner`.

## Bugs found and fixed

| # | Sev | Where | Bug | Fix |
|---|---|---|---|---|
| 1 | P2 | 2.0 «Найближчі» widget | With no schedule published for today, it said «Сьогодні відключень більше немає». | Now says «графік не опубліковано». |
| 2 | P2 | SvitloBot schedule parser | An overnight range («22:00 - 02:00») was dropped completely. | That day's part now runs to 24:00. |
| 3 | P2 | Classic widget, off schedule | The red «⚠ факт: є» warning contradicted a status that already follows the fact. | Neutral «· не за графіком». |
| 4 | P2 | All widgets, off schedule | The long «Не за графіком: мало бути вимкнено до …» was cut on 4×1/4×2. | Three lengths by width: full / «мало бути вимкнено до 18:00» / «не за графіком». |
| 5 | P3 | 2.0 Статус | «Світла немає» became «С…» next to the fact chip on 2-column cards. | Chip only from 260dp; status shrinks to fit. |
| 6 | P3 | 2.0 Статус, ~1 row high | The countdown was pushed below the card. | Hidden under 110dp; the «Увімкнуть о …» line stays. |
| 7 | P3 | 2.0 Циферблат, small | The countdown was cut («2:2…») by fixed 34dp side margins. | Margins follow the dial; the label shrinks, or hides if it can't fit. |
| 8 | P3 | 2.0 «Найближчі» | «Сьогодні відключень більше немає» was cut to «Сьогодні». | Two lines, smaller on narrow widgets. |
| 9 | P3 | 2.0 «Найближчі» 2×2 | The last row was cut (row height estimate 54dp). | 60dp. |
| 10 | P3 | Compact 2×1, 2×2 tile, 4×2 ring | «Світла немає» ended in «…». | Status shrinks to fit; the ring look says «до 10:30». |
| 11 | P3 | Compact 2×1, narrow | Countdown cut («6:50:»). | «до 10:30» is dropped there; the countdown stays. |
| 12 | P3 | Compact looks | «Графік на сьогодні не опубліковано» was cut everywhere. | «графік не опубліковано» (the status already says «Немає графіка»). |
| 13 | P3 | All widgets, not set up | «Налаштуйте віджет» ended in «…» in most looks. | «Не налаштовано» / «Not set up». |
| 14 | P3 | Гардероб (found on the Pixel) | The character switch showed «Ліхта…»: its buttons share the width by weight inside a wrap_content group. | The switch is 260dp wide. |

## Known, not fixed (P3, smallest sizes only)

These are listed in `QaWidgetMatrixTest.KNOWN`; anything new fails the test.
- 1×2 and 2×2 looks, no schedule or not set up: the second line can be cut by a few dp.
- 2.0 Статус and «Найближчі» at 2 columns, not set up: «Натисніть, щоб обрати регіон і чергу» wraps and is cut.
- Glance 2×1: the two-line «Вимкнуть / о 03:30» is reported as wider than it draws. This is a measurement false positive.
- The classic header's «· факт: є 2 год» ends in «…» beside a long status. This is by design (the fact line is secondary).

Robolectric draws with Roboto; the Pixel launcher uses Google Sans, which runs ~5% wider. The on-device screenshots below are the final check.

## On the device (Pixel 9 Pro XL, Android 16, play-debug `-Pv2`)

Before the run I saved the v2 app's data (`backup/v2-data-before-qa.tar`). After the run I put it back and compared every file: identical.

| Check | Result |
|---|---|
| `QaDeviceTest`, 7 UI tests | **7/7 pass**. The tour test failed twice first; both were problems in the test itself (a stale UI handle, and the wrong expected screen after a tour started on its own). |
| Screen crawl (`device_crawl.py`), every clickable on all 4 tabs, re-opening the tab after each tap | 44 taps, 0 crashes, the app never lost focus. Screenshots: `device/crawl/` |
| Monkey: 5,000 events, seed `20261212`, only inside app.svitlograf.v2, no system keys or pulls | finished, **0 crashes, 0 ANRs**, nothing in the crash log (`device/monkey.txt`) |
| Screenshots of the UI tests | `device/qa/` (tabs, schedule, wardrobe, pin dialog, settings, tour) |

I removed one crawl screenshot because a personal notification banner was in it. I took no screenshots of the home screen, which has the owner's own apps on it.

## Left to check by hand

- Finishing a widget pin on the home screen and resizing it on the launcher.
- The live notification on the lock screen and in the status bar chip (Android 16).
- Real SvitloBot transitions (power goes off/on while the app is open).
- Google Play billing with the paywall flag on (release only).

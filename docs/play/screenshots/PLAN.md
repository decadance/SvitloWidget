# Google Play screenshot plan

Use a separate branch, `codex/play-screenshots`, from the integrated release candidate. Leave existing exports and any Console draft intact until the new set is approved.

## 1. Art direction and two pilots

Build two Ukrainian phone slides first. Compare a daylight scene with a warm cream background against a navy evening scene with a pool of light. Keep the UI large and use the existing Ліхтарик and Іскра artwork at the edge of the composition. A small recurring prop, such as a mug or a power bank, connects the scenes. Keep warnings calm. Avoid jokes about emergencies, false certainty and invented app controls.

Use the first two rows below for the pilot. Compare at store thumbnail size. A reader should see the next change or understand how the widget works before reading the caption. Select a direction before producing the rest.

## 2. Capture real states

Extend StoreScreensTest.kt in the screenshot branch. Fix the Kyiv clock, locale, theme and sample feed. Keep the countdown, dial, bars and alerts consistent across frames. Render real widgets and notifications. Use fictional addresses, offline fixtures and a clean launcher. Hide debug tools and remove private data. Separate source captures from captions and mascot artwork so translations can be adjusted independently.

## 3. Phone storyboard

| # | Ukrainian | English | Scene |
|---|---|---|---|
| 1 | Встигну зварити каву? | Time for coffee? | Now, power on, visible countdown. Іскра has her mug. |
| 2 | Коли повернеться світло? | When is power due back? | Home screen, power off, big countdown and a dial. Ліхтарик lights the corner. |
| 3 | Коли запустити пралку? | Time for a wash? | Show a real two-hour window in the schedule. |
| 4 | Час зарядити павербанк | Time to charge up | Real reminder before an outage. Show the matching time on the status bar. |
| 5 | А в батьків є світло? | Power at Mum and Dad’s? | Compare home and family, clearly mark schedule versus actual state. |
| 6 | Що каже СвітлоБот? | What does SvitloBot say? | A fresh public channel report differs from the schedule. Show its timestamp. |
| 7 | Аварія в будинку? | Local outage? | DTEK status in a supported region. Keep the estimate qualified. |
| 8 | Що вдягнемо сьогодні? | What shall we wear? | Show the actual wardrobe and a free outfit. Preserve locks on premium items if enabled. |

## 4. Localize and adapt

Finish Ukrainian first, then typeset US English separately. Preserve 1296 × 2304 phone exports. Use four native scenes per tablet size at 1440 × 2560 and 2560 × 1440. Show the rail, two columns, schedule and address comparison. Capture the TV board at 1920 × 1080 with real focus and readable margins. Do not stretch a phone capture onto another device.

## 5. Review and handoff

Compare contact sheets at thumbnail and full size. Check both languages, system bars, contrast, source labels, timing, clipping, product availability and [Play asset guidance](https://support.google.com/googleplay/android-developer/answer/9866151?hl=en). Produce numbered exports, localized alt text and a list of replaced files. Get owner approval before uploading. After launch, test a widget-first opening against the coffee scene while keeping the remaining slides unchanged.

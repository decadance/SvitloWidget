# Google Play listing

Copy into Play Console → Grow → Store presence → Main store listing. Default language: Ukrainian (uk-UA), translation: English (en-US).

Graphics: `icon-512.png`, `feature-graphic-1024x500.png`, and 1080×1920 (9:16) phone screenshots in `screenshots/uk/` and `screenshots/en/` (built by `screenshots/make_slides.py` from raw device shots).

## uk-UA

**Назва (≤30):** Світлограф: графік відключень

**Короткий опис (≤80):** Віджети графіка відключень: живий відлік, факт світла, сповіщення

**Повний опис:**

Світлограф показує на робочому столі, чи є зараз світло за вашою адресою і скільки лишилося до вимкнення чи увімкнення.

ВІДЖЕТИ НА БУДЬ-ЯКИЙ СМАК
• Від 1×1 до 4×3: великий відлік, кільце доби, пігулка, шкала, колонка та інші вигляди в стилі Material 3
• Обирайте вигляд для кожного розміру в застосунку або окремо для кожного віджета
• Готові віджети одразу у виборі віджетів Android
• Кольори з ваших шпалер, світла й темна тема

ЗАВЖДИ ВЧАСНО
• Живий відлік у сповіщенні, на заблокованому екрані й у рядку стану (Android 16+)
• Нагадування за 5–60 хвилин до вимкнення, також на годиннику
• Сповіщення, коли вийшов графік на завтра або змінився сьогоднішній
• Попередження про екстрені відключення

ГРАФІК І ФАКТ
• Графік на сьогодні й завтра з позначкою «зараз»
• Фактичний стан світла з публічного Telegram-каналу СвітлоБота поруч із графіком: одразу видно, якщо світло зникло не за графіком
• Кілька адрес: дім, робота, батьки, для кожної свій віджет і ярлик на іконці застосунку
• Усі регіони України, де публікують графіки черг

Без реклами, акаунтів і збору даних. Українська та англійська мови.

Графіки беруться з відкритого проєкту UA-power-outages-monitor, який збирає дані ДТЕК, YASNO та обленерго. Світлограф не пов'язаний із ДТЕК, YASNO, обленерго, Укренерго чи СвітлоБотом. Під час екстрених відключень графіки не діють, тож у разі сумнівів звіряйтеся з офіційним джерелом.


## en-US

**Title (≤30):** Svitlograf: outage schedule

**Short description (≤80):** Power outage widgets: live countdown, actual power state, alerts

**Full description:**

Svitlograf shows on your home screen whether the power is on at your address right now, and how long until it goes off or comes back.

WIDGETS FOR EVERY TASTE
• From 1×1 to 4×3: big countdown, day ring, pill, timeline bar, column and more, in Material 3 style
• Pick a look for each size in the app, or a separate one for each widget
• Ready-made widgets right in the Android widget picker
• Colours from your wallpaper, light and dark themes

ALWAYS ON TIME
• Live countdown in a notification, on the lock screen and in the status bar (Android 16+)
• Reminders 5–60 minutes before an outage, on your watch too
• Notifications when tomorrow's schedule is published or today's changes
• Emergency outage warnings

SCHEDULE AND REALITY
• Today's and tomorrow's schedule with a "now" marker
• Actual power state from a public SvitloBot Telegram channel next to the schedule, so you see at once when the power went off off-schedule
• Several addresses: home, work, parents, each with its own widget and app icon shortcut
• Every Ukrainian region that publishes group schedules

No ads, no accounts, no data collection. Ukrainian and English.

Schedules come from the open UA-power-outages-monitor project, which collects DTEK, YASNO and oblenergo data. Svitlograf is not affiliated with DTEK, YASNO, the oblenergos, Ukrenergo or SvitloBot. Schedules don't apply during emergency outages, so check the official source when in doubt.

## Play Console forms

- **Privacy policy URL:** https://beta.decadance.me/svitlograf/privacy.html (published by `scripts/publish-update.sh`)
- **App access:** all functionality available without special access
- **Ads:** no
- **Content rating:** questionnaire → category "Utility", no objectionable content
- **Target audience:** 18+ (avoids the Families policy; nothing in the app is for children)
- **Data safety:** no data collected, no data shared; data is encrypted in transit (HTTPS)
- **Government apps:** not a government app; the disclaimer above covers the source
- **Category:** Tools (or Weather)
- **Permissions:** `SCHEDULE_EXACT_ALARM` is user-granted, no declaration form needed. The Play build has no `USE_EXACT_ALARM`, `REQUEST_INSTALL_PACKAGES` or `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.

# Google Play screenshots

The locale folders contain JPEG screenshots rendered from Play Android views with synthetic schedules and fictional place labels. Use uk for uk-UA and en for en-US. Upload in numeric order. Phone images include localized captions. The widget gallery and live reminder use real RemoteViews on a neutral background. The last two examples use a synthetic channel and a local DTEK fixture. No addresses or channels are queried for these examples.

| Directory | Size | Images per locale |
|---|---|---|
| phone | 1296 × 2304 | 7 |
| tablet7 | 1440 × 2560 | 4 |
| tablet10 | 2560 × 1440 | 4 |
| tv | 1920 × 1080 | 1 |

To regenerate from a clean checkout, copy StoreScreensTest.kt to app/src/testPlay/java/app/svitlograf/ temporarily. Run `./gradlew testPlayDebugUnitTest --tests '*StoreScreensTest' --rerun-tasks`. Review app/build/play-shots before replacing the four directories here. Remove the temporary test copy afterwards. The capture uses native Robolectric graphics on API 34, the current Kyiv time and the Play UI with the debug-only mascot row hidden. Check layout and scrolling if the time, fonts or UI change.

[Google Play asset requirements](https://support.google.com/googleplay/android-developer/answer/9866151)

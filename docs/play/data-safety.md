# Play Data safety review · Svitlograf 2.2.1 (24)

Prepared for app.svitlograf, 20 December 2026. Version 2.1.1 also checks DTEK. The form applies across distributed versions and regions.

## Console preview checked 20 December 2026

| Question | Preview / review | Basis |
|---|---|---|
| Collects and shares | Yes | All four types below are optional. Third-party retention is unknown, so none are marked ephemeral. |
| Address | App functionality | DTEK receives the street and sometimes town. Background checks continue while the address is saved. |
| Device or other IDs | Functionality, security and analytics | Session, anti-abuse and potential analytics identifiers. |
| Web browsing history | Analytics | Page views within embedded sites. The app has no access to general browser history. |
| Approximate location | Analytics | Potential IP-based geography from embedded pages. The app does not request GPS. |
| Encryption in transit | Yes | The reviewed requests use HTTPS. Check live subrequests on Android before submission. |
| Account creation | No accounts | No sign-in, no account deletion URL. |
| Can users request deletion of collected data? | No verified server-side deletion process | Local removal stops checks. It does not erase third-party server logs. Do not promise automatic deletion within 90 days. |

## Data flow evidence

- AddressActivity requires an explicit opt-in before loading DTEK. After opt-in, AddressActivity.pickStreet queries the selected street as soon as it is chosen, before saving. Dtek.form sends street, city where supported and a request timestamp. The building is matched locally. Dtek.syncAll and onOpen repeat the lookup for saved addresses with consent. Older addresses default to paused. Withdrawal retains the local address and stops future checks. The app may use the operator's WebView, session cookies and anti-bot services.
- Store, Backup and Volyn fetch public schedules. Region-specific paths may indicate a region of interest. Volyn's search uses a constant substring. No GPS or user-entered building number is included in those requests.
- Svitlobot loads a selected public channel path from Telegram. MapActivity embeds the SvitloBot map. A channel name identifies public content, not a Telegram login. No private messages or contact list are accessed.
- HomeActivity.share hands a place label, region, group and schedule to the Android share sheet. AppLog.share passes diagnostic text (device model, OS, app version, display metrics, stack traces) only after a separate user action. No automatic crash upload or developer analytics endpoint. Treat these as explicit user-directed exports. Version 2.2.1 omits exception messages and thread names and filters legacy reports before sharing.
- Version 2.2.1 opts out of Android Auto Backup and excludes app storage from cloud and device transfer rules. Older builds allowed Android backup. No billing, advertising SDK, analytics SDK or advertising ID permission in this build.

## Android 16 emulator check, 19 December 2026

Play Debug 2.2.0 (23), WebView 133.0.6943.137. MapActivity loaded over HTTPS with third-party cookies disabled. The first-party cookie names included _ga and _ga_PC1FSZ5FDN. Resource timing confirmed a Google Analytics /g/collect page_view request with a client identifier. Other resources included Google Tag Manager, Cloudflare, unpkg, OpenFreeMap and the SvitloBot API. Approximate location remains an inference from [GA4 geographic processing](https://support.google.com/analytics/answer/12017362?hl=en). Server retention and receipt were not measured.

Dtek.web returned street data for OEM, KREM, DNEM and KEM. The cookie sets included visid_incap_* and incap_ses_*, with no _ga observed. The WebView filters other hosts. Earlier HTTP header checks showed visitor cookies lasting about one year. No personal address was entered. This test covered street discovery, not a saved-address sync. Volyn uses PHPSESSID outside WebView.

The 2.2.0 [policy](https://beta.decadance.me/svitlograf/privacy.html) was deployed separately.

## Release review

The signed-in Play Console preview listed all four types as both collected and shared. Collection was optional for each. The preview showed encrypted transport and the policy URL above. No answers were changed or submitted. The 2.2.0 WebView observations above remain relevant to older distributed builds. Opening an operator link from onboarding uses the external browser without adding the selected address.

Deploy the revised policy with the release. Earlier backups are not erased by this change. The app has no server-side deletion endpoint.

[Google Play Data safety definitions](https://support.google.com/googleplay/android-developer/answer/10787469?hl=en) · [User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311?hl=en)

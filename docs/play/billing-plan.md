# Play billing and lifetime Alpha access

## Launch condition

Every prior Google Play Alpha user gets all current and future paid features permanently, at no charge. No payment method, support prompt or repeat purchase should be required. Keep sales disabled until this works on a clean install and a second device. Do not promote the unrestricted Alpha binary as the paid public release.

## Current behavior

- The default Play build grants everything to every installation. It records no per-account Alpha membership. Android backup is disabled in 2.2.1. A local preference, install date or build number cannot restore that grant after uninstall.
- With `-Pbilling`, ten Lantern items and four Iskra items are free. Any of `support_49`, `support_99`, `support_199` unlocks both complete wardrobes including future outfits. These are alternatives for the same benefit. Their identifiers do not set Play prices.
- A full successful inventory replaces both paid and Alpha cache flags. Failed queries preserve offline access. Incremental events cannot revoke an existing grant. Checkout rechecks inventory and uses localized Play prices only. Pending orders block checkout across all tiers.
- Merchant registration was submitted. Bank verification is pending. No real purchase or payout has been tested.

## Alpha recovery via Google Play

1. Include every invited Alpha address, regardless of installation. Reconcile historical invitation lists, groups and former testers privately. Provide free recovery for missed participants. Confirm coverage before enabling sales.
2. Create the separate non-consumable one-time product `alpha_lifetime` in Play Console with an active compatible buy option. Never include it in the sale catalog. Coordinate the first BILLING-enabled upload with the shared 2.2.2 (25) release. Do not reserve 25 for an independent upload. Play Console currently blocks product creation until a bundle declaring BILLING is uploaded. Use `./gradlew -PalphaOnly bundlePlayRelease` for the migration build. It queries and acknowledges grants on resume, keeps the whole wardrobe free and disables checkout. Never promote this build to production. Deploy a billing-capable internal build and verify that the account can redeem, restore and acknowledge the grant before distribution. The previous default Alpha build lacks Billing and cannot acknowledge purchases. After redemption, open the billing-capable build promptly.
3. Generate [one-time promo codes](https://developer.android.com/google/play/billing/promo) and record the deadline. Play allows up to 500 per app per quarter across one-time products. Redemption expires, the redeemed non-consumable does not. Test a single link first.
4. Store the approved recipients and codes outside the checkout. Prepare two UTF-8 single-column CSVs with headers email and code. Run `python3 scripts/alpha_promos.py recipients.csv codes.csv YYYY-MM-DD private-output` from a private working directory using the absolute script path. The deadline must match Play Console. Keep the generated assignment file private. Never regenerate assignments for a reminder. Reuse the original link for the same recipient. Keep unused codes and recovery history separately.
5. The script only creates local email drafts. Review before authorizing individual Gmail delivery. Never send a common list, expose links to other recipients or post codes to Git. A link can be forwarded and redeemed by the first account that claims it. Track delivery separately from redemption. For a lost account or expired unused code, recheck eligibility before issuing a replacement.

## Remaining billing work

- Decide between one permanent wardrobe product and three optional support amounts. Confirm actual localized prices, active buy options and countries before creating products. Do not sell the same unlock twice.
- Complete bank verification. Owner reports a single developer account (decadance-dev). Review [15% enrollment](https://support.google.com/googleplay/android-developer/answer/10632485) separately, including associated developer accounts and terms. Obtain owner approval for changes in Play Console.
- Verify purchase tokens on a trusted backend, retry failed acknowledgements beyond foreground checks, and test refunds, pending payments, interrupted checkout and account changes. Do not consume permanent unlocks.
- Use a billing-enabled internal test bundle, separate license testers, and updated store copy. Do not promote it until the acceptance matrix passes.

## Acceptance tests

| Case | Expected |
|---|---|
| Alpha update, reinstall, new phone, track exit | All paid features, no checkout or upsell, same eligible account |
| Former tester missing from the current list | Verified free recovery, no purchase required |
| Public fresh install | Both mascots, ten and four free items, all core features |
| Successful test purchase | Both wardrobes unlock, price matches Play, no duplicate sale |
| Pending, cancelled, declined, interrupted | No premature grant or success message, pending purchase resumes correctly |
| External promo redemption, process death | Restore on resume and retry acknowledgement |
| Offline, refund, account switch | No loss on network error, no cross-account grants, lifetime survives unrelated refunds |
| GitHub and default Play | No billing permission or purchase UI |

Run `./gradlew -Pbilling testPlayDebugUnitTest --tests '*UnlocksTest' --tests '*SupportAccessTest' assemblePlayDebug` for a local check. Use [license testers and Play Billing Lab](https://developer.android.com/google/play/billing/test/setup) for checkout. Regular track testers can be charged. Follow the [one-time purchase lifecycle](https://developer.android.com/google/play/billing/lifecycle/one-time) and [billing integration guide](https://developer.android.com/google/play/billing/integrate). Local tests cannot confirm merchant setup, cross-device restoration or purchases.

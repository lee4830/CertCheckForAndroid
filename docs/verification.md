# Verification ledger

Plan: docs/superpowers/plans/2026-12-01-certcheck.md

- User selected native Android and explicitly delegated implementation details and execution.
- Fresh empty repository cloned into this task's work directory, isolated from other projects.
- Initial tests failed on absent Endpoint/expiry/TLS/UI/store implementation.
- Core parsing/expiry/wildcard tests then passed.
- Test harness changed to AndroidX because SDK 36.1 excludes the old android.test API.
- TLS fixture generated with UTC timezone for reproducible exact expiry assertion.
- Instrumentation storage/tab/rotation tests passed (3 tests before review regression added).
- Independent code review found stale visible expiry status; regression and fix tracked below.
- Release signing key is private and external to Git; expired.p12 is a public test-only fixture.

Final validation results are recorded after the signed release has been built and installed.

## Final checks — 2026-12-01 KST

- `testDebugUnitTest`: 6 tests passed, including expired local TLS certificate retrieval and zero application bytes.
- `connectedDebugAndroidTest`: 4 tests passed on Pixel 7 / Android 12 API 31 emulator.
- Expiry-boundary regression reproduced before fix and passed after fix. Refresh occurs on resume and at validity/day boundaries. Excludes infinite sentinel delays to prevent Handler timestamp overflow.
- `lintDebug`, `lintRelease`: zero errors. Warnings concern pinned non-latest tooling/dependencies, the intentionally scoped inspection trust manager, and icon resource qualifiers.
- `assembleRelease`: passed; 3072-bit RSA signature verified with apksigner (APK v2).
- Signed release installed and launched in emulator. Live google.com:443 lookup returned certificate expiry, matching SAN and trusted chain. Favorite and history entry observed in UI.
- UI screenshots inspected; no clipping at default emulator font scale.
- Independent review: one P2 stale-status finding fixed; no other important findings.
- Physical devices and other Android versions were not tested in this session.
- Live expired.badssl.com:443 lookup showed the 2015 expiry and a failed trust chain, while still displaying certificate metadata.
- Live nonexistent .invalid domain showed a readable DNS failure; failed lookup remained available as a history result.
- Source pushed to main and v1.0.0 published with installable APK and SHA256SUMS.txt.
- Downloaded the public Release APK and compared it byte-for-byte with the tested local APK: identical.
- APK SHA-256: a84c8a3a65856e4554e2403d83f5464df8651a6a21e784b658e75a77165f7ee7.

## v1.0.1 — 2026-12-02 KST

- Regressions first reproduced on v1.0.0: IME submitted automatically, cancellation button absent, favorite removed before confirmation.
- Unit/TLS suite: 6 passed. Device suite: 7 passed (13 total), including new IME/clear, cancel-across-rotation with late completion, and all three removal confirmation paths.
- `lintDebug`, `lintRelease`, `assembleRelease`: passed (zero lint errors; existing warnings remain).
- Independent diff review found no important regressions; cancellation generation invalidates stale callbacks before socket close.
- Signed with the original 3072-bit RSA release key; certificate SHA-256 unchanged: 34c63ff3cdab0d673350d4a72245b95a05e44b3404a5f85e6fd0a9983c834e9d.
- Installed v1.0.0, saved a favorite/history entry, then `adb install -r` v1.0.1 succeeded; both records remained visible.
- Release UI verified for X controls, explicit lookup label, and favorite removal confirmation. Android 12 emulator only; no physical device test.
- Published v1.0.1 and downloaded the public APK: byte-for-byte identical to the tested build. SHA-256: 98c76e3d3b4bc7f4d7c69d3462376077c6d1f7574e3122cdce1e420dd96fe5cc.

## v1.1.0 — 2026-12-02 KST

- Full unit/TLS suite: 9 passed. Complete device suite: 16 passed on Android 12 API31 and 16 passed on Android 14 API34.
- Calendar-day boundaries (31/30/16/15/4/3/1/0/-1) and timezone behavior tested. Alert stage dedupe, failed delivery retry, renewal reset, legacy metadata/cache migration and full certificate storage tested.
- Real notification posted by a worker using a cached certificate after connection failure; verified dedupe, opt-out cancellation and single periodic request. Android notification posting/cancellation is asynchronous; tests wait for observable OS state.
- Android 14 manual flow: opt-in displayed POST_NOTIFICATIONS prompt; denial left preference off; subsequent grant enabled preference. Screenshots recorded.
- Favorite nickname persistence, top-right star/bell, all removal confirmations, full report clipboard copy, and previous input/cancel/rotation behaviors verified.
- Review caught stale notifications after renewal and stale favorite expiry after history deletion. Both reproduced, corrected, and regression-tested. Renewal cancellation is serialized with delivery; visible favorites refresh from their own snapshots.
- Legacy favorites migrate their most recent successful certificate before history deletion, preserving existing expiry data. Separate regression added and passed.
- `lintDebug`, `lintRelease`, `assembleRelease`: passed, zero errors; known dependency-version/custom-trust-manager warnings remain.
- Existing signing certificate verified unchanged. Installed v1.0.1, looked up google.com and saved it; updated in place to signed v1.1.0. Favorite, certificate expiry and history remained available.
- Signed release: edited nickname to Google, enabled global/per-favorite alerts, performed live TLS requery and opened/copied full details. UI screenshots visually inspected.
- No physical device testing. Periodic delivery follows Android scheduling and may be deferred; not an exact-time alarm. Force-stop requires reopening app.
- Published v1.1.0 and downloaded its public APK; byte-for-byte identical to the signed build. SHA-256: 67d143a7390f54fb5905329d0c4c60bb8bf8add117115f161c22fb8c88dc5f01.

## v1.1.1 — 2026-12-02 KST

- Reproduced both regressions before the fix: editing replaced the ScrollView; legacy order was oldest first.
- Favorites retain the same scroll container and restore the first surviving visible card offset before drawing, including coalesced edits, variable-height cards above the viewport, insertions and removals.
- Newly added favorites prepend; edits retain order. Existing ascending order reverses once, with migration flag and array stored atomically. Metadata survives migration and reload.
- Unit/TLS suite: 9 passed. Full Android 14 API34 device suite: 18 passed after final changes.
- Debug/release lint and signed release build passed; release lint has zero errors and 12 existing warnings.
- Independent review found no additional material regressions; atomic migration refinement applied.
- Original release signing certificate verified unchanged. In-place Android 12 API31 upgrade from v1.1.0 to v1.1.1 (code 4) succeeded; Google favorite, nickname, cached certificate and enabled alerts remained visible.
- Physical devices were not tested.
- APK SHA-256: 8b557900f1a4c58f6e06cc4c76141abfc0dc8559708c46322b1471381913f092.
- Published v1.1.1; downloaded the public release APK and confirmed it is byte-for-byte identical to the tested signed build.

## v1.1.2 — 2026-12-02 KST

- Individual and bulk history deletion tested for confirmation, cancellation and preservation of favorites.
- Explicit favorite add/remove labels replace ambiguous saved labels. Existing favorite removal confirmation remains covered.
- Lookup action is outside scrolling content at upper right; existing cancel/rotation tests pass with toolbar action.
- Full unit suite: 9 passed. Android 14 API34 device suite: 20 passed. Debug/release lint and signed build passed.
- Independent review found no material regressions.
- Android 12 API31 in-place upgrade from v1.1.1 succeeded with original signing key. Fixed toolbar layout visually inspected. No physical device test.
- APK SHA-256: 49289e262c6e809d0581a2220b2d58e548e87be613759d24080273d1e5ac76b0.

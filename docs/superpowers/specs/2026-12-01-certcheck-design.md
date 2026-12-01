# CertCheck Android design

User chose a native Android app and delegated details and execution. Deliver source to
lee4830/CertCheckForAndroid and a signed installable APK in GitHub Releases.

Kotlin, platform Views, minimum Android 8.0 (API 26), target API 36. Korean-first UI.
Three bottom tabs: Check, Favorites, History. Teal shield/check adaptive launcher icon.
No account, backend, analytics, background monitoring, or subscription.

Check accepts DNS/IDN host or IP and explicit port (default 443). Direct TLS only,
not STARTTLS. Show leaf certificate expiry/local timezone, exact expired state,
remaining whole days, issuer, subject, validity start, SHA-256, protocol, hostname
match and platform chain trust separately. An inspection-only trust manager may
observe invalid certificates; it never sends application data or authenticates.
A failed trust or hostname match must never appear as a trusted certificate.

Favorites deduplicate normalized host+port, support remove and recheck. History
records successes/failures newest first, max 200, persists locally; delete one/all
with confirmation for clear-all. Inspection results survive rotation and tabs.
Stored data excluded from Android backup. Network work off main thread, bounded
by a 15-second overall deadline, with loading and readable errors.

Approaches considered: native Kotlin (chosen by user), Flutter (unneeded cross-platform
layer). Builder choices: platform Views to reduce dependencies, private JSON preferences
for small local collections, dedicated per-release signing key retained outside Git.

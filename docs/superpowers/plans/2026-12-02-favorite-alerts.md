# Favorite alerts and complete certificate details

User authorized feature implementation, source push and signed release; details remain delegated.

## Design
Kotlin native Views, API26 minimum. Fourth Settings tab. App notifications default off;
Android 13+ asks POST_NOTIFICATIONS only after opt-in; denied/blocked permissions remain visible
and link to system settings. Favorite bell defaults off. Global and per-favorite switches are
both required. Right-aligned filled star opens existing removal confirmation. Optional nickname
is independent of normalized host+port identity, max80 characters.

WorkManager uniquely schedules a six-hour periodic worker per enabled favorite (first check
immediate). Workers re-read current preferences, use a 15-second TLS deadline and retain latest
successful cert separately from history. Offline checks use explicitly labelled cached results.
Calendar days in device timezone select nearest 30/15/3-day stage, including today; dates before
today do not alert. Delayed workers catch up to the most urgent stage, not three simultaneous
alerts. Dedupe by certificate SHA256+expiry and stage, renewed certificate resets stages.
Notification tap opens favorites; disabling/removing cancels work and visible notification.
Scheduling is deferred by Android power/network policy, not an exact-time alarm.

Existing favorite JSON migrates without losing endpoints; legacy records default to no nickname,
no alerts. All compound persistence operations share a process lock to prevent UI/worker races.
Full details include lookup metadata, all supplied chain certificates, parsed X509 fields,
SANs, signature/public-key info, fingerprints, extensions and full PEM; scrollable selectable
text and copy-all button. Old records explain that new fields require a fresh lookup.

## Tasks and checks
- [x] Add regression tests for calendar boundaries/timezones, stage dedupe/renewal, legacy store
migration, concurrent-safe updates, nickname/alert persistence, complete detail/PEM formatting.
- [x] Implement persistence, alert policy, formatter; run unit/device checks.
- [x] Implement worker/channel/permissions/settings and favorite icons/nicknames/detail-copy UI.
- [x] Test API31 plus API34 permission grant/deny, real notifications, dedupe and worker scheduling.
- [x] Independent review, full test/lint/build, upgrade signed APK preserving data.
- [x] Push and publish v1.1.0, verify downloaded checksum.

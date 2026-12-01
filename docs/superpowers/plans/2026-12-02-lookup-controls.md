# Lookup controls implementation plan

User explicitly requested all four changes and authorized build, push, and Release publication; earlier delegated implementation details.

- [x] Add device regression tests: IME does not query, clear both fields persists across tabs/rotation, cancel held TLS request ignores late completion, all favorite removal paths require confirmation (cancel preserves, delete removes).
- [x] Observe regression failures, then implement native input rows with accessible X buttons, IME next/done without submit, generation-guarded controller cancellation and common removal dialog.
- [x] Run full unit/device suite and lint; review changes and inspect emulator UI.
- [x] Increment to 1.0.1/versionCode 2, sign with existing private key, verify upgrade install and signature.
- [ ] Push source, publish v1.0.1 APK/checksum and verify downloaded bytes.

Decisions: explicitly labelled lookup/recheck buttons remain available in their respective screens. Editing, clearing, keyboard actions and viewing saved results never initiate network requests. Cancelled lookups are not added to history. Empty port keeps the existing default-443 behavior. Confirmation affects favorites only; history deletion behavior stays as requested previously.

# CertCheck Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox syntax for tracking.

**Goal:** Deliver native certificate inspection, favorites/history and signed APK release.
**Architecture:** Pure Kotlin Endpoint/CertificateInspector + retained CheckController;
LocalStore owns persistence; MainActivity renders three native tabs.
**Tech Stack:** Kotlin, AGP 9.2.1, Gradle 9.4.1, JUnit4, platform Android Views.
**Spec:** docs/superpowers/specs/2026-12-01-certcheck-design.md

## Global Constraints
- API 26 minimum, target 36, Korean-first, no backend.
- Never conflate expiry with certificate trust; direct TLS only.
- Signing materials never committed or attached to public release.

## Review Focus
- Invalid ports and URL/path input rejected or normalized unambiguously (Task 1).
- Expired/self-signed and wrong-host certificates still inspectable but flagged (Task 1).
- Exact expiry boundary and sub-day validity displayed accurately (Task 1).
- Favorites unique by host+port and persist after process restart (Task 2).
- Rotation, failed requests and history deletion don't lose or resurrect data (Task 2).

### Task 1: TLS engine and build
Files: build.gradle.kts, app/build.gradle.kts, Endpoint.kt, CertificateInspector.kt,
app/src/test/java/com/lee4830/certcheck/CoreTest.kt.
Interfaces: Endpoint.parse(host, port); CertificateInspector.inspect(endpoint): Inspection.
- [x] Write behavioral tests for parsing, expiry, hostname and local TLS inspection.
- [x] Run testDebugUnitTest, observe missing implementation failures.
- [x] Implement normalizer and inspection with independent chain/hostname status.
- [x] Run testDebugUnitTest; expect all pass. Commit.

### Task 2: Native application
Files: MainActivity.kt, LocalStore.kt, CheckController.kt, drawable/ and mipmap/ resources;
app/src/androidTest/java/com/lee4830/certcheck/AppTest.kt.
Interfaces: LocalStore favorites/history operations; controller attaches UI callback and
retains in-flight work across configuration changes with a 15-second deadline.
- [x] Add instrumentation tests for persistence, deduplication, deletion and launch flow.
- [x] Run connectedDebugAndroidTest; observe missing application failures.
- [x] Build three-tab UI, input validation, status cards, navigation and icons.
- [x] Run unit/instrumentation tests and lint; inspect emulator screenshots. Commit.

### Task 3: Distribution
Files: README.md, scripts/build-release.sh, release notes.
- [x] Generate private local signing key; build release and verify signature.
- [x] Review whole implementation; fix material findings and rerun checks.
- [x] Install release APK in emulator, verify launch and lookup/favorite/history.
- [ ] Push main, tag v1.0.0, publish GitHub Release with APK and SHA256.
- [ ] Verify remote commit, release assets and downloaded APK checksum.

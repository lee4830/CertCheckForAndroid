#!/usr/bin/env bash
set -euo pipefail
: "${CERTCHECK_KEYSTORE:?Set CERTCHECK_KEYSTORE to an absolute path outside the repository}"
: "${CERTCHECK_STORE_PASSWORD:?Set CERTCHECK_STORE_PASSWORD}"
: "${CERTCHECK_KEY_PASSWORD:?Set CERTCHECK_KEY_PASSWORD}"
cd "$(dirname "$0")/.."
./gradlew testDebugUnitTest lintRelease assembleRelease

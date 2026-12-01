# CertCheck for Android

도메인과 포트로 TLS 인증서 만료일을 확인하는 Kotlin 네이티브 안드로이드 앱입니다.

## 화면

<img src="docs/screenshots/home.png" width="230" alt="조회 화면"> <img src="docs/screenshots/result.png" width="230" alt="인증서 결과"> <img src="docs/screenshots/favorites.png" width="230" alt="즐겨찾기"> <img src="docs/screenshots/history.png" width="230" alt="조회 기록">

## 설치

[최신 Release](https://github.com/lee4830/CertCheckForAndroid/releases/latest)에서
`CertCheck-v1.0.1.apk`를 내려받아 설치하세요. Android 8.0 이상을 지원합니다.
필요한 경우 APK를 여는 브라우저/파일 앱의 **출처를 알 수 없는 앱 설치**를 허용합니다.

## 기능

- 도메인·IPv4·IPv6·국제화 도메인과 포트 입력 (기본값 443)
- 인증서 만료일, 남은 일수, 유효 시작일, 발급 대상·기관, TLS 버전, SHA-256 표시
- 만료/30일 이내 만료/유효 상태와 **체인 신뢰·도메인 일치**를 별도 표시
- 만료·자체서명·도메인 불일치 인증서도 메타데이터를 조회하고 경고 표시
- 도메인+포트별 즐겨찾기, 재조회 및 삭제
- 최근 200건의 성공·실패 기록, 결과 상세, 개별/전체 삭제
- 조회 버튼을 눌렀을 때만 실행 (키보드 완료/엔터로 조회하지 않음)
- 조회 중 취소, 취소한 요청은 기록에 저장하지 않음
- 즐겨찾기 제거 시 확인 팝업 (조회 결과·즐겨찾기·기록 화면 모두 적용)
- 주소·포트 입력란 우측 × 버튼으로 전체 지우기 (빈 포트는 기본값 443)
- 조회 중 회전 지원, 15초 전체 시간 제한, 한국어 UI
- 방패와 체크 표시를 조합한 adaptive 앱 아이콘

즐겨찾기와 기록은 기기의 앱 저장소에 보관합니다. 로그인, 광고, 분석 SDK,
백엔드가 없으며 서버와 직접 TLS 연결합니다. 앱 데이터 삭제/앱 제거 시 저장 정보도
삭제됩니다. 앱이 요구하는 권한은 인터넷 연결뿐입니다.

## 인증서 판정 범위

이 앱은 **인증서 검사 도구**입니다. 잘못된 인증서도 확인할 수 있도록 해당 TLS 소켓만
검사용 TrustManager를 사용합니다. Android 기본 TrustManager의 체인 검증 결과를
기록하고 SAN의 도메인/IP 일치를 독립적으로 확인합니다. HTTP 요청, 로그인 정보 등
애플리케이션 데이터는 전송하지 않습니다. 시스템 전역 TLS 설정을 변경하지 않습니다.

만료일은 서버가 제공한 leaf 인증서 기준이며 기기 시간대와 시간으로 표시합니다.
남은 일수는 24시간 단위로 내림하고, 1일 미만은 별도 표시합니다. 저장된 신뢰 결과는
조회 당시 결과입니다. 최신 상태를 확인하려면 다시 조회하세요. 인증서 폐기 여부
(OCSP/CRL) 확인이나 전체 서버 보안 진단은 제공하지 않습니다. SMTP 등의 STARTTLS와
클라이언트 인증서가 필요한 mTLS 서비스는 지원하지 않습니다.

## 개발 및 테스트

- JDK 17 이상 (본 배포는 Android Studio JBR 25로 빌드)
- Android SDK Platform 36.1, Build Tools 36.0.0 이상
- Gradle Wrapper 9.4.1 / Android Gradle Plugin 9.2.1 (내장 Kotlin)
- `local.properties`에 `sdk.dir=/path/to/Android/sdk` 또는 `ANDROID_HOME` 설정

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
# 에뮬레이터 또는 USB 디바이스를 연결한 뒤
./gradlew connectedDebugAndroidTest
```

테스트는 입력값 검증, 정확한 만료 경계, wildcard/SAN 매칭, 실제 로컬 TLS 서버의
만료된 자체서명 인증서 검사, 애플리케이션 데이터 미전송, 로컬 저장·중복 방지·삭제,
화면 이동과 회전을 다룹니다. `app/src/test/resources/expired.p12`는 **공개 테스트 전용**
인증서와 키이며 비밀번호는 `test-password`입니다. 앱 서명용 키가 아닙니다.

## Release 빌드

최초 배포의 서명키와 비밀번호는 저장소 밖에 보관하며 GitHub에 업로드하지 않습니다.
업데이트를 설치하려면 같은 서명키를 사용하고 `versionCode`를 증가시켜야 합니다.
키를 잃으면 기존 설치에 덮어쓰는 업데이트를 만들 수 없으므로 안전하게 백업하세요.

```sh
export CERTCHECK_KEYSTORE=/secure/path/certcheck-release.p12
export CERTCHECK_STORE_PASSWORD='<private password>'
export CERTCHECK_KEY_PASSWORD='<private password>'
./scripts/build-release.sh
```

서명 별칭: `certcheck`. 결과: `app/build/outputs/apk/release/app-release.apk`.
비밀번호를 소스, 공개 이슈 또는 Release 첨부 파일에 넣지 마세요.

## 구조

- `Endpoint.kt`: 입력값 정규화, 만료 상태, DNS wildcard 매칭
- `CertificateInspector.kt`: TLS 연결·검사, 플랫폼 신뢰와 SAN 검사
- `CheckController.kt`: 비동기 조회, 전체 시간 제한, 화면 회전 상태 유지
- `LocalStore.kt`: 즐겨찾기와 제한된 조회 기록 저장
- `MainActivity.kt`: 네이티브 조회·즐겨찾기·기록 화면

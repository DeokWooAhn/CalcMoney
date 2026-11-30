---
name: release-deploy
description: 릴리스, 배포, 버전 관리, CI/CD 워크플로, Firebase Functions 배포 작업 시 사용.
---

# 릴리스 / 배포 규칙

상세 문서: `docs/continuous-deployment.md` — 여기 요약과 다르면 그쪽이 정답.

## 앱 릴리스 흐름 (자동)

1. `master`에 머지
2. `android-v*` 태그 push (예: `android-v1.2.0`)
3. `.github/workflows/android-ci.yml`이 Maestro smoke E2E(`e2e_smoke`) 통과 후 서명된 AAB 빌드 → Play **internal** 트랙 자동 업로드.
   smoke가 실패하면 AAB 빌드와 업로드가 멈춘다
4. 프로덕션 승급 전 실기기 확인: 태그 커밋의 debug 빌드로 `release` Flow, 내부 테스트판은 손으로 확인
   (`docs/continuous-deployment.md`의 "릴리스 전 실기기 확인"). 내부 테스트판에 Maestro를 돌리지 말 것 — 실제 광고가 뜬다

- `versionCode = 10000 + GITHUB_RUN_NUMBER`, `versionName = 태그에서 android-v 제거` — **절대 손으로 versionCode를 올리지 말 것**
- 패키지명은 `com.ahn.calcmoney` 고정 (Play Console 등록명)
- Firebase App Distribution 배포는 `workflow_dispatch` 수동 트리거 (`distribute_debug` 입력). 이것도 `e2e_smoke` 통과가 조건

## iOS 릴리스 흐름 (TestFlight까지 자동)

1. `master`에 머지
2. `ios-v*` 태그 push (예: `ios-v1.0.2`)
3. `.github/workflows/ios-ci.yml`의 `testflight` job이 `lint`·`test`·`e2e_smoke` 통과 후 서명된 Release를 Archive → App Store Connect(TestFlight) 업로드
4. TestFlight 실기기 확인 → 버전 페이지·릴리스 노트·빌드 선택·심사 제출·출시는 App Store Connect에서 손으로 (`store-assets/app-store-ko/app-store-connect.md`)

- `MARKETING_VERSION = 태그에서 ios-v 제거`, `CURRENT_PROJECT_VERSION = 실행 번호.재시도 번호` — **앱 타깃의 두 값을 릴리스마다 손으로 고치지 말 것**(로컬 기본값일 뿐)
- 서명은 배포 인증서(.p12)+App Store 프로파일 시크릿으로 수동 서명. 앱 타깃 Release의 서명 설정은 `ios/CalcMoney/Config/Release.xcconfig`에 있고 CI가 `Signing.xcconfig`로 덮어쓴다. **서명 값을 타깃 빌드 설정이나 `xcodebuild` 인자로 넣지 말 것**(이유와 시크릿 목록, 인증서 1년 갱신은 `docs/continuous-deployment.md`의 "iOS — TestFlight 배포")
- 시크릿을 처음 넣었거나 바꿨으면 수동 실행(`release_version` 입력, `upload_testflight` 끔)으로 Archive만 먼저 확인

## CI 파이프라인 (PR → master)

`detekt` → baseline 비교(`:app:dependencyGuard`, `:app:manifestShield`) → `test`(+ Kover 리포트) → `lintDebug` → `assembleDebug` → `koverVerifyUnit` 순서. PR 올리기 전 로컬에서 동일하게 검증:

```bash
./gradlew detekt :app:dependencyGuard :app:manifestShield test :app:assembleDebug :koverVerifyUnit
```

커버리지가 루트 `build.gradle.kts`의 하한(`minBound`) 아래로 떨어지면 `build` job이 실패하고, 그러면 `e2e_smoke`와 태그 릴리스·Play 업로드도 막힌다.

`build` 다음에 `e2e_smoke` job이 debug APK를 에뮬레이터에 설치해 Maestro `smoke` Flow를 돌린다.
문서·Functions·iOS만 바꾼 PR은 `e2e_changes` job이 건너뛰게 한다. 규칙은 `.claude/skills/maestro/SKILL.md`,
상세는 `docs/continuous-deployment.md`의 "Android E2E 스모크 테스트".

## 릴리스 빌드에 필요한 시크릿 (GitHub Secrets)

- 키스토어: `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`
- AdMob: `ADMOB_APP_ID`, `ADMOB_EXCHANGE_BANNER_ID`, `ADMOB_FAVORITE_BANNER_ID`, `ADMOB_SETTINGS_BANNER_ID`, `ADMOB_CALCULATOR_INTERSTITIAL_ID`
- Play 업로드: `PLAY_SERVICE_ACCOUNT_JSON` / Firebase: `FIREBASE_SERVICE_ACCOUNT`
- iOS: `IOS_DIST_CERT_P12_BASE64`, `IOS_DIST_CERT_PASSWORD`, `IOS_APPSTORE_PROFILE_BASE64`, `ASC_API_KEY_P8_BASE64`, `ASC_API_KEY_ID`, `ASC_API_ISSUER_ID`, `IOS_ADMOB_*` 5개(Android `ADMOB_*`와 다른 AdMob 앱)

이 시크릿 검증 로직(`adMobValueStrict` 등)이 `app/build.gradle.kts`·`presentation/build.gradle.kts`에 있어서, 로컬에서 Release/build/bundle 계열 태스크를 돌리면 즉시 `error()`로 실패한다.

## Firebase Functions / Firestore 배포

- `master`에 push 시 `functions/**`, `firebase.json`, `firestore.rules`, `.firebaserc` 변경이 있으면 `.github/workflows/firebase-deploy.yml`이 자동 배포 (프로젝트 `calculator-money-6ebb9`)
- Functions는 plain JS(Node 22, CommonJS), lint는 `node --check`뿐 — 문법 외 검증 없음
- 스케줄 함수 2개(`syncExchangeRates` 11:10 KST, `retrySyncExchangeRates` 12:30 KST)가 ExchangeRate-API(`/latest/KRW`)를 호출해 `exchangeRates/latest` 한 문서에 씀. 변환 로직은 Firebase 없이 검증할 수 있게 `functions/exchangeRates.js`로 분리돼 있음. `status` 필드: `FRESH`/`STALE`/`ERROR`
- API 키는 Firebase secret: `firebase functions:secrets:set EXCHANGE_RATE_API_KEY` — **이 secret이 없으면 배포가 실패한다.** 새 환경에서는 머지 전에 먼저 등록할 것
- **자동 배포가 403으로 실패하면** 배포 계정 권한부터 볼 것. `FIREBASE_SERVICE_ACCOUNT`는 `github-firebase-deploy` 계정의 키여야 하고(`firebase-adminsdk-…` 키 아님), 필요한 IAM 역할 4개와 Cloud Billing API 사용 설정은 `docs/continuous-deployment.md`의 "배포용 서비스 계정" 참조
- `EXCHANGE_RATE_API_KEY` 값을 바꾸면 함수가 이전 버전에 고정돼 있으므로 `firebase deploy --only functions`로 다시 배포해야 반영됨
- `firestore.rules`: `exchangeRates/latest`만 읽기 공개, 쓰기는 전부 거부 — 앱에서 Firestore 쓰기 코드를 추가하면 동작하지 않음

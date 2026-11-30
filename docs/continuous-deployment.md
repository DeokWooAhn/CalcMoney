# 지속적 배포

이 저장소는 Android 앱(루트의 Gradle 모듈)과 iOS 앱(`ios/`)을 함께 담고 있습니다. 워크플로는 경로 기준으로 분리되어 있어, 한쪽 플랫폼 변경이 다른 쪽 파이프라인을 실행시키지 않습니다.

| 워크플로 | 러너 | 실행 범위 |
| --- | --- | --- |
| `android-ci.yml` | `ubuntu-latest` | `ios/**` **밖을** 건드린 PR, `master`로의 모든 푸시, `android-v*` 태그 |
| `ios-ci.yml` | `macos-26` (`testflight`만 `xcode-27`) | `ios/**`·`.maestro/**`를 건드린 PR과 `master` 푸시, `ios-v*` 태그 |
| `firebase-deploy.yml` | `ubuntu-latest` | `functions/**`, `firebase.json`, `firestore.rules`, `.firebaserc`를 건드린 `master` 푸시 |

릴리스 태그는 플랫폼별로 접두사를 붙입니다. Play 스토어는 `android-v*`, App Store(TestFlight)는 `ios-v*`입니다. 접두사 없는 `v*` 태그는 더 이상 아무 것도 트리거하지 않으며, `android-v` 도입 이전의 `v1.0.1` 태그는 이력 보존용으로만 남겨 둡니다.

## Android — Google Play 내부 테스트 배포

`android-v`로 시작하는 태그를 푸시하면 서명된 AAB를 빌드해 Google Play 내부 테스트 트랙에 업로드합니다. 서명 빌드(`release_bundle`)는 Maestro smoke E2E(`e2e_smoke`)가 통과해야 시작하므로, smoke가 실패하면 AAB 빌드와 Play 업로드가 모두 멈춥니다. 수동 실행(`workflow_dispatch`)의 릴리스 빌드와 Firebase App Distribution 배포도 같은 조건입니다.

```bash
git tag android-v1.0.2
git push origin android-v1.0.2
```

GitHub Actions 실행 번호를 `10000 + 실행 번호` 규칙으로 변환해 Android `versionCode`로 사용하므로, 자동 릴리스는 항상 이전보다 높은 버전 코드를 갖습니다. 태그 이름에서 앞의 `android-v`를 뺀 값이 `versionName`이 됩니다.

태그를 푸시하기 전에 다음 저장소 시크릿을 등록해야 합니다.

- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`
- `ADMOB_APP_ID`
- `ADMOB_EXCHANGE_BANNER_ID`
- `ADMOB_FAVORITE_BANNER_ID`
- `ADMOB_SETTINGS_BANNER_ID`
- `ADMOB_CALCULATOR_INTERSTITIAL_ID`: 계산기를 떠날 때 보여 주는 전면 광고 단위 ID입니다.
- `PLAY_SERVICE_ACCOUNT_JSON`: Play Console의 API 액세스 페이지에 등록되어 있고, 내부 테스트 트랙에 앱을 릴리스할 권한을 가진 서비스 계정의 JSON 키입니다.

앱은 Play Console에 한 번 생성해 두어야 하며, 패키지명은 `com.ahn.calcmoney`로 고정입니다.

## Android 의존성·Manifest baseline

라이브러리 버전을 한 줄만 올려도 함께 따라오는 의존성, 권한, exported 컴포넌트를 저장소에 커밋한 텍스트 파일(baseline)과 비교합니다. `android-ci.yml`의 `build` job이 정적 분석 바로 뒤에 `:app:dependencyGuard`와 `:app:manifestShield`를 돌립니다.

- **dependency-guard**: 출시 앱의 런타임 의존성 목록을 `app/dependencies/releaseRuntimeClasspath.txt`와 비교합니다.
- **manifest-shield**: release Merged Manifest의 권한(`uses-permission-sdk-23` 포함)과 exported 컴포넌트(권한으로 보호된 것 포함)를 `app/manifestShield/releaseAndroidManifest.txt`와 비교합니다. 어느 라이브러리가 넣었는지는 같은 폴더의 `.sources.txt`에 남습니다.
- **실패하면**: 의도한 변경이면 `./gradlew :app:dependencyGuardBaseline :app:manifestShieldBaseline`으로 baseline을 다시 만들어 같은 PR에 커밋합니다. 리뷰어는 baseline diff로 무엇이 바뀌었는지 봅니다. 모르는 변경이면 어떤 라이브러리가 넣었는지부터 찾습니다. 새 권한이 광고 ID나 데이터 보안처럼 Play Console에 신고해야 하는 항목인지도 확인합니다.
- 두 플러그인은 baseline 파일이 없으면 새로 만들고 통과합니다. 그래서 CI는 검사 전에 `git ls-files --error-unmatch`로 세 baseline 파일이 커밋돼 있는지 먼저 확인합니다.
- CI는 baseline을 자동으로 고치지 않습니다. 두 태스크 이름에는 `Release`가 없어 로컬에서도 릴리스 시크릿 없이 돕니다.

## Android 단위 테스트 커버리지 (Kover)

`android-ci.yml`의 `build` job이 단위 테스트와 함께 Kover 병합 리포트(`:koverXmlReportUnit`, `:koverHtmlReportUnit`)를 만들고, 마지막 단계에서 `:koverVerifyUnit`으로 하한을 검사합니다.

- **측정 범위**: `domain`(jvm)·`data`·`presentation`(debug)의 단위 테스트를 루트에서 병합합니다. `:app`은 테스트가 없는 Hilt 조립 모듈이라 뺍니다. Hilt·Room·Compose 생성 코드, DI 모듈, Room entity, `MainActivity`·광고·테마, `@Composable` 함수는 제외합니다.
- **결과 확인**: 실행 요약(Job Summary)에 전체 라인 커버리지가 찍히고, 상세 리포트는 `coverage-reports` 아티팩트의 `htmlUnit/index.html`에 있습니다.
- **하한**: 루트 `build.gradle.kts`의 `minBound`. 도입 시점(2026-10) 기준선 77.08%에서 2%p 남짓 낮춘 75%로 시작했습니다. 커버리지가 오르면 하한도 따라 올립니다.
- **실패하면**: `build` job이 실패하므로 `e2e_smoke`가 돌지 않고, 태그 릴리스의 AAB 빌드와 Play 업로드, App Distribution 배포도 멈춥니다.

## Android E2E 스모크 테스트 (Maestro)

`android-ci.yml`의 `e2e_smoke` job이 `build`가 만든 debug APK를 에뮬레이터(API 34, `google_apis`, x86_64)에 설치하고 `.maestro/`에서 `smoke` 태그가 붙은 Flow를 돌립니다. 시크릿은 필요 없습니다.

- **실행 범위**: PR이면 `e2e_changes` job이 바뀐 파일을 보고 정합니다. `docs/`, `functions/`, `store-assets/`, `ios/`, `.claude/`, `*.md`, Firebase 설정 파일만 바꾼 PR은 건너뜁니다. 그 밖의 파일이 하나라도 바뀌면 돌립니다. `master` 푸시와 태그, 수동 실행에서는 항상 돌립니다.
- **돌리는 Flow**: `smoke`만 돌립니다. 고정 환율 smoke는 12 USD→12,000.00 KRW와 AUD 즐겨찾기 탭 반영을 외부 서버 없이 확인합니다. `release` Flow는 Firestore에서 환율을 받아야 해서 CI에서는 돌리지 않습니다.
- **버전 고정**: Maestro는 job의 `MAESTRO_VERSION`으로 고정합니다. 설치 스크립트가 이 환경 변수를 읽습니다.
- **에뮬레이터 캐시**: 처음 실행할 때 AVD와 부팅 스냅샷을 만들어 `actions/cache`에 저장하고, 다음 실행부터는 스냅샷에서 바로 띄웁니다. 스냅샷은 부팅 직후가 아니라 밀린 작업(dexopt 등)이 끝나고 부하가 내려간 뒤에 찍습니다(`.github/scripts/emulator-settle.sh`). `API_LEVEL`이나 `AVD_CACHE_VERSION`을 바꾸면 캐시 키가 바뀌어 새로 만듭니다. 에뮬레이터는 `EMULATOR_BUILD`로 빌드를 고정하고 그 값도 키에 들어갑니다. 고정하지 않으면 android-emulator-runner가 실행마다 최신 에뮬레이터를 받아, 버전이 바뀐 날부터 예전 스냅샷을 쓸 수 없어 처음부터 부팅하고 부팅 직후 런처 ANR 창이 Flow를 덮습니다(2026-11-23). 에뮬레이터를 올릴 때는 `EMULATOR_BUILD`만 바꾸면 스냅샷도 새로 만듭니다. 캐시는 만든 브랜치에서만 다시 쓰이고 태그는 master 캐시를 씁니다. 그래서 키가 바뀐 뒤 첫 master 실행이 캐시를 만들기 전에는 태그 실행도 스냅샷부터 만듭니다(몇 분 더 걸림). 코어 수·RAM(`EMULATOR_CORES`, `EMULATOR_RAM_SIZE`)이나 스냅샷 만드는 방법을 바꿀 때는 `AVD_CACHE_VERSION`을 올리세요.
- **테스트 전 준비**: 스냅샷에서 뜬 뒤에도 패키지 매니저가 응답하고 부하가 내려갈 때까지 기다리고, 같은 패키지를 지우고 APK를 설치한 뒤 앱을 한 번 띄워 첫 실행 비용을 미리 치릅니다(`.github/scripts/maestro-smoke.sh`).
- **실패했을 때**: `maestro-smoke-results` artifact에 JUnit 리포트(`report.xml`), 실패 시점 스크린샷, Maestro 로그, 테스트 동안의 `logcat.txt`가 들어 있습니다.

Flow 작성 규칙과 로컬 실행 방법은 `.claude/skills/maestro/SKILL.md`를 따릅니다.

## 릴리스 전 실기기 확인

CI는 `smoke`만 돌리고, Firestore가 필요한 `release` Flow(환율 표시, 즐겨찾기 추가)는 돌리지 않습니다. 내부 테스트 트랙을 프로덕션으로 올리기 전에 실기기에서 아래를 확인합니다.

### 1. 태그 커밋의 debug 빌드로 `release` Flow 돌리기

debug 빌드는 테스트 광고를 쓰고 `UI_TESTING` 인자로 광고 동의 창을 끌 수 있어서, 자동화로 돌려도 안전합니다.

```bash
git switch --detach android-v1.0.2
./gradlew :app:assembleDebug
adb -s <serial> install -r app/build/outputs/apk/debug/app-debug.apk
maestro --device <serial> test .maestro --include-tags=release -e APP_ID=com.ahn.calcmoney
```

- 기기에 Play 스토어판(또는 내부 테스트판)이 깔려 있으면 서명이 달라 설치되지 않습니다. 지우면 그 기기의 앱 데이터(즐겨찾기, 계산 기록)가 사라지니 개인 기기라면 먼저 확인하세요.
- Flow는 `clearState`로 앱 데이터를 매번 지웁니다.
- Firestore가 App Check를 강제하면 기기의 디버그 토큰이 Firebase 콘솔에 등록돼 있어야 합니다.
- iOS 코드도 바뀌었다면 시뮬레이터에서 같은 Flow를 `-e APP_ID=com.deokwooahn.calcmoney`로 돌립니다.

### 2. 내부 테스트판을 직접 써 보기

1번은 debug 빌드라 R8 난독화, Play Integrity(App Check), 실제 광고 단위를 검증하지 못합니다. Play 스토어에서 내부 테스트판을 받아 환율이 뜨는지, 통화를 바꾸고 즐겨찾기를 추가할 수 있는지, 광고 배너가 뜨는지 손으로 확인합니다.

- 내부 테스트판에는 Maestro를 돌리지 않습니다. 릴리스 빌드는 `UI_TESTING`을 무시해서 실제 광고가 뜨고, 자동화가 만든 노출은 AdMob 무효 트래픽이 됩니다. 꼭 돌려야 한다면 먼저 AdMob 콘솔에서 그 기기를 테스트 기기로 등록하세요.
- 확인이 끝나면 Play Console에서 내부 테스트 릴리스를 프로덕션으로 승급합니다.

## iOS 지속적 통합

`ios/CalcMoney/CalcMoney.xcodeproj`가 **아니라** `ios/CalcMoney.xcworkspace`를 열어야 합니다. 워크스페이스가 앱 프로젝트와 로컬 패키지 3개를 함께 묶습니다. 프로젝트만 열어도 앱 빌드와 실행은 되지만, 패키지 테스트 타깃이 테스트 플랜에서 보이지 않습니다.

`ios-ci.yml`의 검증 job 세 개(`lint`, `test`, `e2e_smoke`)는 모두 `macos-26`에서 실행됩니다. 시뮬레이터를 대상으로 하므로 시크릿이나 서명이 필요 없습니다. 서명이 필요한 `testflight` job은 아래 "iOS — TestFlight 배포"에 있습니다.

### `lint`

| 도구 | 버전 | 설정 파일 | 명령 |
| --- | --- | --- | --- |
| SwiftFormat | 러너 이미지에 기본 설치됨 | `ios/.swiftformat` | `swiftformat --lint .` |
| SwiftLint | 워크플로의 `SWIFTLINT_VERSION`으로 고정 | `ios/.swiftlint.yml` | `swiftlint lint --strict` |

SwiftLint는 러너 이미지에 없어서 워크플로가 고정된 버전의 `portable_swiftlint.zip`을 내려받습니다. 버전을 고정하지 않으면 새 규칙이 추가된 SwiftLint 릴리스가 나올 때 코드 변경 없이 CI가 깨집니다. SwiftFormat은 기본 설치되어 있어서 고정하지 *않았습니다*. 러너 이미지가 올라가면 동작이 바뀔 수 있으니, 문제가 생기면 같은 방식으로 고정하세요.

`--strict`는 경고를 오류로 승격시키므로 트리를 항상 깨끗하게 유지해야 합니다. 규칙을 전역으로 약화시키는 대신 두 곳만 인라인 예외로 기록해 두었습니다. `XCTestCase`의 class var 오버라이드에 대한 `static_over_final_class`, 그리고 `CalculateExpressionUseCase`의 재귀 하향 파서에 대한 `function_body_length`입니다.

푸시 전에 두 가지를 로컬에서 실행하세요.

```bash
cd ios && swiftformat --lint . && swiftlint lint --strict
```

### `test`

`analyze`가 먼저 실행되며 `SWIFT_TREAT_WARNINGS_AS_ERRORS=YES`와 `GCC_TREAT_WARNINGS_AS_ERRORS=YES`가 적용됩니다. Xcode의 정적 분석기는 clang 분석기라서 순수 Swift 코드에서는 사실상 아무것도 잡아내지 못합니다. 실제로 이 단계를 게이트 역할을 하게 만드는 것은 경고를 오류로 승격시키는 이 설정입니다.

테스트는 `ios/CalcMoney/CalcMoney.xctestplan` 하나로 한 번에 실행되며, 테스트 타깃 5개(`CalcMoneyTests`, `CalcMoneyUITests`, `DomainTests`, `DataTests`, `PresentationTests`)를 모두 포함합니다. 이 플랜은 반드시 워크스페이스를 통해 실행해야 합니다. 프로젝트만으로 실행하면 패키지 타깃 3개가 아무 경고 없이 플랜에서 빠집니다.

테스트 플랜에서 UI 테스트 2개를 스킵합니다. `CalcMoneyUITests/testLaunchPerformance`와 `CalcMoneyUITestsLaunchTests/testLaunch`로, 둘 다 앱을 다섯 번 재실행하는 `measure` 블록이라 공유 러너에서는 느리고 불안정합니다.

### `e2e_smoke`

Android `e2e_smoke`와 같은 `.maestro/` smoke Flow를 iPhone 17 Pro 시뮬레이터(최신 iOS)에서 돌립니다. Debug 앱을 빌드해 설치하고 `.github/scripts/maestro-ios-smoke.sh`로 실행하며, 결과와 앱 로그는 `ios-maestro-smoke-results` artifact에 남습니다. 네트워크가 필요한 `release` Flow는 돌리지 않습니다.

- Maestro는 Android와 같은 `MAESTRO_VERSION`으로 고정합니다.
- 첫 Flow에서 Maestro가 시뮬레이터에 XCTest 드라이버를 설치하므로 `MAESTRO_DRIVER_STARTUP_TIMEOUT`을 넉넉히 둡니다.
- `testflight` job이 이 job을 `needs`로 기다립니다. smoke가 실패하면 `ios-v*` 태그의 Archive와 업로드도 멈춥니다(Android `release_bundle`과 같은 관문).

러너는 `macos-latest`가 아니라 `macos-26`으로 고정했습니다. 로컬 패키지가 `swift-tools-version: 6.2`를 선언하고 `.defaultIsolation(MainActor.self)`를 사용하는데, 둘 다 Xcode 26 이상을 요구합니다. `macos-15` 이미지는 Xcode 16.x를 담고 있어서 빌드할 수 없습니다.

## iOS — TestFlight 배포

`ios-v`로 시작하는 태그를 푸시하면 `ios-ci.yml`의 `testflight` job이 서명된 Release를 Archive해 App Store Connect(TestFlight)에 올립니다. `lint`·`test`·`e2e_smoke`가 모두 통과해야 시작합니다.

```bash
git tag ios-v1.0.2
git push origin ios-v1.0.2
```

- **버전**: 태그에서 `ios-v`를 뺀 값이 `MARKETING_VERSION`이 됩니다. 정수를 점으로 이어 세 개까지 씁니다(App Store 규칙).
- **빌드 번호**: `실행 번호.재시도 번호`(예: `140.1`)가 `CURRENT_PROJECT_VERSION`이 됩니다. 실패한 job을 재실행해도 번호가 겹치지 않습니다. 앱 타깃의 `CURRENT_PROJECT_VERSION`·`MARKETING_VERSION`은 로컬 빌드의 기본값일 뿐이라 릴리스마다 고치지 않습니다(Android `DEFAULT_VERSION_CODE`와 같음).
- **올린 뒤**: 버전 페이지 만들기, 릴리스 노트, 빌드 선택, 심사 제출, 출시는 App Store Connect에서 손으로 합니다. 순서는 `store-assets/app-store-ko/app-store-connect.md`.
- **러너와 Xcode**: 이 job만 `xcode-27` 이미지에서 `DEVELOPER_DIR`로 Xcode 27.1을 고정해 돕니다. 1.0.0·1.0.1을 로컬에서 올린 Xcode와 같은 빌드(27A9275)입니다. `macos-26` 기본 Xcode 26.6(Swift 6.3.3)은 Release 최적화 중 `SideEffectBus` deinit에서 컴파일러가 죽습니다(2026-11-30 확인, Debug 빌드는 정상). 검증 job 세 개는 `macos-26` 그대로라, 테스트와 출시 빌드의 Xcode가 다릅니다. 검증 job도 Xcode 27로 옮기면 이 job과 맞출 수 있습니다.
- **dSYM**: 앱 타깃의 "Crashlytics dSYM Upload" 단계가 Archive 중에 Crashlytics로 올리고, App Store Connect에도 함께 올라갑니다(`uploadSymbols`).
- **수동 실행**: Actions에서 `release_version`을 넣으면 같은 job이 돕니다. `upload_testflight`를 끄면 Archive와 IPA 내보내기만 하고 올리지 않습니다. 시크릿을 처음 넣었거나 인증서를 바꿨을 때 먼저 이렇게 확인합니다. IPA는 artifact로 남기지 않습니다(공개 저장소).

  ```bash
  gh workflow run ios-ci.yml --ref master -f release_version=1.0.2 -f upload_testflight=false
  ```

### 서명 방식

배포 인증서(`.p12`)와 App Store 프로파일을 시크릿으로 받아 수동 서명합니다. fastlane은 쓰지 않습니다.

- 로컬 Xcode Archive는 자동 서명 그대로입니다. 앱 타깃 Release의 `CODE_SIGN_STYLE`·`DEVELOPMENT_TEAM`은 타깃 빌드 설정이 아니라 `ios/CalcMoney/Config/Release.xcconfig`에 있고, CI는 git이 무시하는 `Signing.xcconfig`(견본 `Signing.example.xcconfig`)를 만들어 수동 서명으로 덮어씁니다.
- 서명 값을 `xcodebuild` 인자로 넘기지 않습니다. Firebase 같은 SPM 패키지 타깃까지 번져 "does not support provisioning profiles"로 빌드가 깨집니다. 같은 이유로 서명 값을 앱 타깃 빌드 설정에 다시 넣지 않습니다. 타깃 설정이 xcconfig보다 우선해 CI가 덮어쓸 수 없게 됩니다.
- 인증서는 job마다 새로 만드는 임시 키체인에 넣고 job 끝에 지웁니다.

### 시크릿

| 시크릿 | 값 |
| --- | --- |
| `IOS_DIST_CERT_P12_BASE64` | Apple Distribution 인증서와 개인 키를 내보낸 `.p12`의 base64 |
| `IOS_DIST_CERT_PASSWORD` | `.p12`를 내보낼 때 정한 비밀번호 |
| `IOS_APPSTORE_PROFILE_BASE64` | `com.deokwooahn.calcmoney`의 App Store 배포 프로파일(`.mobileprovision`)의 base64 |
| `ASC_API_KEY_P8_BASE64` | App Store Connect API 팀 키(`AuthKey_….p8`)의 base64. 업로드할 때만 씁니다 |
| `ASC_API_KEY_ID` | 그 키의 ID |
| `ASC_API_ISSUER_ID` | App Store Connect API 페이지의 발급자(Issuer) ID |
| `IOS_ADMOB_APP_ID` | iOS AdMob 앱 ID. 로컬 `AdMob.xcconfig`의 `GAD_APPLICATION_IDENTIFIER` |
| `IOS_ADMOB_EXCHANGE_BANNER_ID`, `IOS_ADMOB_FAVORITE_BANNER_ID`, `IOS_ADMOB_SETTINGS_BANNER_ID`, `IOS_ADMOB_CALCULATOR_INTERSTITIAL_ID` | iOS 광고 단위 ID. 로컬 `AdMob.xcconfig`의 같은 이름(`IOS_` 뺀) 값 |

iOS AdMob 앱은 Android와 다른 앱이라 Android의 `ADMOB_*` 시크릿을 같이 쓰지 않습니다. 값이 비었거나 테스트 ID면 앱 타깃의 "Check AdMob IDs" 단계가 Archive를 멈춥니다.

### 처음 한 번 준비

1. **배포 인증서**: Xcode → Settings → Accounts → 팀 → Manage Certificates에서 `+` → Apple Distribution. 목록에서 그 인증서를 오른쪽 클릭 → Export Certificate로 `.p12`를 비밀번호와 함께 저장합니다. Xcode 자동 서명이 만든 "클라우드 관리" 인증서는 개인 키가 Apple 쪽에 있어 내보낼 수 없습니다.
2. **프로파일**: [Apple Developer → Profiles](https://developer.apple.com/account/resources/profiles/list)에서 `+` → App Store Connect → App ID `com.deokwooahn.calcmoney` → 1의 인증서를 골라 만들고 내려받습니다. App ID에 App Attest가 켜져 있어 프로파일에도 들어갑니다.
3. **API 키**: App Store Connect → 사용자 및 액세스 → 통합 → App Store Connect API → 팀 키에서 만듭니다. 역할은 빌드를 올릴 수 있는 가장 좁은 것(개발자)으로 시작하고, 업로드가 권한 오류로 거부되면 앱 관리자로 올립니다. `.p8`은 한 번만 내려받을 수 있습니다.
4. **시크릿 등록**: 저장소 루트에서 실행합니다. 비밀번호는 `gh`가 묻는 칸에 직접 입력합니다.

   ```bash
   base64 -i ~/Downloads/<인증서>.p12 | gh secret set IOS_DIST_CERT_P12_BASE64
   gh secret set IOS_DIST_CERT_PASSWORD
   base64 -i ~/Downloads/<프로파일>.mobileprovision | gh secret set IOS_APPSTORE_PROFILE_BASE64
   base64 -i ~/Downloads/AuthKey_<키 ID>.p8 | gh secret set ASC_API_KEY_P8_BASE64
   gh secret set ASC_API_KEY_ID --body '<키 ID>'
   gh secret set ASC_API_ISSUER_ID --body '<발급자 ID>'
   for name in GAD_APPLICATION_IDENTIFIER ADMOB_EXCHANGE_BANNER_ID ADMOB_FAVORITE_BANNER_ID ADMOB_SETTINGS_BANNER_ID ADMOB_CALCULATOR_INTERSTITIAL_ID; do
     secret="IOS_$name"; [ "$name" = GAD_APPLICATION_IDENTIFIER ] && secret=IOS_ADMOB_APP_ID
     sed -n "s/^$name *= *//p" ios/CalcMoney/Config/AdMob.xcconfig | tr -d '[:space:]' | gh secret set "$secret"
   done
   ```

   등록한 뒤 내려받은 `.p12`·`.p8`·프로파일은 지웁니다(키체인과 Apple 사이트에 남아 있습니다).
5. **확인**: 위 수동 실행(`upload_testflight=false`)으로 Archive와 서명을 확인한 뒤 태그를 푸시합니다.

### 갱신

배포 인증서와 프로파일은 1년마다 만료됩니다. 인증서를 새로 만들면 프로파일도 다시 만들어야 하니 `IOS_DIST_CERT_*`와 `IOS_APPSTORE_PROFILE_BASE64`를 함께 바꿉니다. API 키는 만료되지 않지만, 바꾸면 세 `ASC_*` 시크릿을 같이 바꿉니다.

## Firebase 배포

`master`에 병합된 변경 중 `functions/**`, `firebase.json`, `firestore.rules`, `.firebaserc`에 해당하는 것이 있으면 Firebase Functions와 Firestore 규칙이 자동 배포됩니다.

저장소 시크릿을 하나 더 추가해야 합니다.

- `FIREBASE_SERVICE_ACCOUNT`: `calculator-money-6ebb9` Firebase 프로젝트에 배포할 권한을 가진 서비스 계정의 JSON 키입니다.

워크플로는 잠금 파일 기준으로 Functions 의존성을 설치하고, `functions/index.js`와 `functions/exchangeRates.js`를 검사한 뒤 Firebase CLI로 배포합니다. Actions 탭에서 수동으로 실행할 수도 있습니다.

### 배포용 서비스 계정

배포 전용 서비스 계정 `github-firebase-deploy@calculator-money-6ebb9.iam.gserviceaccount.com`을 씁니다. 이 계정에 [IAM](https://console.cloud.google.com/iam-admin/iam?project=calculator-money-6ebb9)에서 아래 역할을 줍니다.

| 역할 | 필요한 이유 |
| --- | --- |
| Firebase Develop Admin (`roles/firebase.developAdmin`) | Firebase 프로젝트 정보(`adminSdkConfig`) 조회, 함수·Firestore 규칙 배포 |
| Service Account User (`roles/iam.serviceAccountUser`) | 함수를 실행 계정(`881712070348-compute@developer.gserviceaccount.com`)으로 배포 |
| Secret Manager Admin (`roles/secretmanager.admin`) | 함수에 `EXCHANGE_RATE_API_KEY` 접근 권한 연결 |
| Cloud Scheduler Admin (`roles/cloudscheduler.admin`) | 11:10·12:30 예약 작업 생성·수정 |

프로젝트에서 **Cloud Billing API**(`cloudbilling.googleapis.com`)가 켜져 있어야 합니다. Firebase CLI가 배포 전에 결제 상태를 확인하는데, 꺼져 있으면 직접 켜려다가 `Permissions denied enabling cloudbilling.googleapis.com`으로 실패합니다. 배포 계정에 API를 켜는 권한을 주는 대신 [콘솔](https://console.cloud.google.com/apis/library/cloudbilling.googleapis.com?project=calculator-money-6ebb9)에서 한 번 켜 둡니다.

키를 새로 발급하거나 교체할 때 주의할 점:

- **반드시 위 배포 계정의 키**를 씁니다. Firebase 콘솔의 "새 비공개 키 생성"으로 받는 `firebase-adminsdk-…` 계정의 키는 앱 서버용 권한만 있어서, 배포하면 `adminSdkConfig`에서 403으로 실패합니다.
- 키는 콘솔의 서비스 계정 → 키 → 키 추가 → JSON으로 만들고, 아래처럼 시크릿을 바꾼 뒤 내려받은 파일은 지웁니다.

  ```bash
  gh secret set FIREBASE_SERVICE_ACCOUNT --repo DeokWooAhn/CalcMoney < ~/Downloads/<키-파일>.json
  ```

- 교체한 뒤 쓰지 않는 예전 키는 서비스 계정의 키 탭에서 지웁니다.

### 함수에서 쓰는 Firebase secret

환율 API 키는 GitHub이 아니라 Firebase(Secret Manager)의 `EXCHANGE_RATE_API_KEY`에 둡니다.

- 배포된 함수는 배포 시점의 secret **버전에 고정**됩니다. 값을 바꾼 뒤에는 `firebase deploy --only functions`로 다시 배포해야 반영됩니다.
- 값을 입력할 때 프롬프트에 붙여넣으면 터미널에 따라 두 번 들어가거나 줄바꿈이 섞일 수 있습니다. 키를 클립보드에 복사한 뒤 아래 명령을 **복사하지 말고 직접 실행**합니다. 명령을 복사하면 클립보드의 키가 명령어로 덮어써집니다.

  ```bash
  pbpaste | tr -d '[:space:]' | firebase functions:secrets:set EXCHANGE_RATE_API_KEY --project calculator-money-6ebb9 --data-file=-
  ```

- 키가 틀리면 함수는 실패해도 이전 환율을 유지하고 정상 종료하므로, Cloud Scheduler에는 "성공"으로 보입니다. 실제 결과는 Firestore `exchangeRates/latest`의 `status`(`FRESH`/`STALE`/`ERROR`)와 `lastError`로 확인합니다.

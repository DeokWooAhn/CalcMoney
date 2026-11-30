---
name: ios-ci
description: iOS 린트(SwiftLint/SwiftFormat), 빌드, CI 워크플로 작업 시 사용. ios-v* 태그의 TestFlight 업로드 job 포함(릴리스 절차는 release-deploy 스킬).
---

# iOS 린트 / 빌드 / CI 규칙

CI(`.github/workflows/ios-ci.yml`)는 lint + test + 시뮬레이터 Maestro smoke(`e2e_smoke`)를 돌리고, `ios-v*` 태그면 세 job이 통과한 뒤 `testflight` job이 서명된 Release를 Archive해 TestFlight에 올린다(App Store 심사 제출·출시는 손으로). 이 스킬은 린트·빌드·CI를 다루고, 릴리스 절차와 시크릿은 `release-deploy` 스킬과 `docs/continuous-deployment.md`의 "iOS — TestFlight 배포"에 있다.

## 로컬 검증 명령 (모두 `ios/`에서 실행)

```bash
swiftformat --lint .        # 포맷 검사 (CI와 동일)
swiftformat .                # 실제로 포맷 적용하고 싶을 때
swiftlint lint --strict     # 린트, 경고도 실패로 취급
xcodebuild analyze \
  -workspace CalcMoney.xcworkspace -scheme CalcMoney \
  -destination 'platform=iOS Simulator,name=iPhone 17 Pro,OS=latest'
xcodebuild test \
  -workspace CalcMoney.xcworkspace -scheme CalcMoney -testPlan CalcMoney \
  -destination 'platform=iOS Simulator,name=iPhone 17 Pro,OS=latest'
```

PR 올리기 전 위 4개를 순서대로 로컬에서 통과시킬 것 — CI 파이프라인(`lint` job → `test` job)과 동일한 순서.

## CI 관련 주의사항 (Gotchas)

- **`runs-on: macos-26` 고정, `macos-latest` 아님.** `Package.swift`들이 `swift-tools-version: 6.2`와 `.defaultIsolation(MainActor.self)`를 쓰는데, 이건 Xcode 26 이상이 있어야 빌드된다. `macos-latest`는 이미지 전환기에 조용히 바뀔 수 있어서 버전을 고정해둔 것 — 낮추지 말 것.
- **예외: `testflight` job은 `runs-on: xcode-27` + `DEVELOPER_DIR`(Xcode 27.1).** macos-26 기본 Xcode 26.6(Swift 6.3.3)이 Release 최적화(`EarlyPerfInliner`) 중 Presentation `SideEffectBus` deinit에서 컴파일러 크래시를 낸다(2026-11-30). Debug 빌드만 하는 검증 job에서는 드러나지 않으니, 릴리스 Xcode를 바꿀 때는 Release Archive로 확인한다.
- **SwiftLint 버전도 고정** (`SWIFTLINT_VERSION: 0.65.0`, `ios-ci.yml`). 러너 이미지에 SwiftLint가 기본 포함되어 있지 않아서 매번 다운로드하는데, 버전을 안 박으면 새 규칙이 추가될 때 코드 변경 없이 CI가 깨질 수 있다.
- **SwiftFormat 버전도 고정** (`SWIFTFORMAT_VERSION: 0.62.1`, `ios-ci.yml`). 러너 이미지에도 SwiftFormat이 있지만 이미지 갱신 때 함께 올라간다. 0.63.1로 올라가며 수식어 순서 기본값(`nonisolated` 위치)이 바뀌어, 코드를 안 바꾼 파일이 CI에서만 실패한 적이 있다. 그래서 릴리스 바이너리를 내려받고 `swiftformat --version`이 고정 버전과 같은지 확인한 뒤 검사한다.
- **로컬 도구도 CI와 같은 버전을 쓴다.** 버전이 다르면 로컬과 CI의 검사 결과가 갈린다. Homebrew로 설치했다면 `brew pin swiftlint swiftformat`으로 자동 업그레이드를 막는다. 새로 설치할 때 Homebrew 최신판이 고정 버전과 다르면 GitHub 릴리스의 `swiftformat.zip`(바이너리 하나)을 받아 PATH에 둔다. 버전을 올릴 때는 `ios-ci.yml` 값과 로컬을 함께 올리고 `swiftformat --lint .` 결과를 같은 PR에서 정리한다.
- **경고→오류 승격은 `xcodebuild` 커맨드라인 인자로 넘기지 않는다.** `SWIFT_TREAT_WARNINGS_AS_ERRORS = YES`는 `CalcMoney.xcodeproj`의 프로젝트 레벨 빌드 설정에 있음(커밋 `4199252`). 커맨드라인으로 넘기면 Firebase·GoogleMobileAds 같은 SPM 의존성 타깃까지 전파되고, 그 패키지들이 쓰는 `-suppress-warnings`와 충돌해서 컴파일이 깨진다. 새로 경고 억제를 추가하고 싶으면 반드시 프로젝트 설정 쪽에서.
- **워크스페이스로만 테스트를 실행할 것.** `CalcMoney.xctestplan` 하나가 앱 타깃 2개(`CalcMoneyTests`, `CalcMoneyUITests`) + 패키지 테스트 3개(`DomainTests`, `DataTests`, `PresentationTests`)를 전부 포함하는데, `.xcodeproj`만 열면 패키지 테스트가 test plan에서 해석되지 않고 빠진다.
- **앱 타깃 Release의 서명 설정(`CODE_SIGN_STYLE`·`DEVELOPMENT_TEAM`)은 `Config/Release.xcconfig`에 있다.** Xcode의 Signing & Capabilities에서 Release 서명을 바꾸면 타깃 빌드 설정에 다시 써져 CI의 `Signing.xcconfig` 덮어쓰기가 먹지 않는다. 바꿨으면 타깃 설정에서 지우고 xcconfig로 옮긴다. 서명 값을 `xcodebuild` 인자로 넘기면 SPM 패키지 타깃까지 번져 "does not support provisioning profiles"로 깨진다.
- `.swiftlint.yml`은 레포 루트가 아니라 `ios/.swiftlint.yml`에 있음. CodeRabbit 설정(`.coderabbit.yaml`)도 `config_file: ios/.swiftlint.yml`로 명시적으로 경로를 지정해둠 — 새 도구를 추가할 때 이 경로 기준을 유지할 것.

## 앱 Info.plist 값이 있는 곳

앱 타깃은 `GENERATE_INFOPLIST_FILE = YES`라, 빌드된 앱의 Info.plist는 `ios/CalcMoney/Info.plist`와 앱 타깃 빌드 설정의 `INFOPLIST_KEY_*`를 Xcode가 합쳐 만든다.

- **빌드 설정(`project.pbxproj`의 앱 타깃 Debug·Release)에 있는 것**
  - 홈 화면 이름: `INFOPLIST_KEY_CFBundleDisplayName`(언어별 값이 없을 때의 기본값). 언어별 값은 `CalcMoney/InfoPlist.xcstrings`
  - ATT 동의 창 문구: `INFOPLIST_KEY_NSUserTrackingUsageDescription`. 언어별 값은 같은 `InfoPlist.xcstrings`
  - 수출 규정 답: `INFOPLIST_KEY_ITSAppUsesNonExemptEncryption = NO`. 업로드할 때마다 묻지 않게 미리 답해 둔다
- **`Info.plist` 파일에 있는 것**: 지원 언어(`CFBundleLocalizations`: ko, en), AdMob 앱 ID(`GADApplicationIdentifier`)와 광고 단위 ID 4개(`AdMob*ID`). AdMob 값은 `$(…)` 변수라 실제 값은 빌드 설정에서 온다(Debug는 Google 테스트 ID, Release는 git이 무시하는 `Config/AdMob.xcconfig`).
- **개발 지역(`CFBundleDevelopmentRegion`)은 프로젝트의 `developmentRegion = en`에서 온다.** 기기 언어가 한국어도 영어도 아니면 앱이 영어로 보인다. `Info.plist`에 `ko`를 적어 둔 적이 있지만 Xcode가 만드는 값이 덮어써 효과가 없었다(1.0.0 빌드부터 `en`).
- **Xcode가 `Info.plist`를 다시 저장하면 주석을 지우고 키를 알파벳순으로 정렬한다.** 설명은 `Info.plist`가 아니라 이 스킬에 둔다. `InfoPlist.xcstrings`에는 Xcode가 빌드하면서 찾은 키(`CFBundleName` 등)를 자동으로 더한다.

## 린트/포맷 설정에서 의도적으로 다른 부분 (기본값이 아니라고 "고치지" 말 것)

- `disabled_rules: [trailing_comma]` — Swift 6 트레일링 콤마를 코드 전반(Package.swift 포함)에서 쓰기 때문에 의도적으로 끔
- `identifier_name`/`type_name`의 `validates_start_with_lowercase: off` — 한국어 식별자(테스트 함수명)에는 대소문자 개념이 없어서 끔
- `--test-case-name-format preserve` (swiftformat) — 한국어+언더스코어 테스트 이름을 raw identifier로 바꾸지 않도록
- `--ranges no-space` — `startPos..<pos`처럼 공백 없는 레인지 표기가 이 코드베이스(재귀 하강 파서)의 관례
- `--disable wrapIfStatementBodies`, `--disable wrapLoopBodies`, `--disable wrapPropertyBodies` — 한 줄짜리 `if`/computed property가 의도적으로 많음 (파서 코드, `var id: String { rawValue }` 같은 것들)

## 외부 SPM 의존성 추가 시

- `Package.swift` 변경 시 `Package.resolved`도 함께 커밋 (Android `libs.versions.toml` lockfile 개념과 동일하게 취급)
- 의존 방향 재확인: Domain은 아무것도 의존하면 안 되고, Data/Presentation은 Domain에만 의존. 새 패키지를 추가하면서 Presentation이 Data를 의존하게 만들면 즉시 아키텍처 위반
- 라이선스·유지보수 상태·앱 크기 영향을 PR 설명에 남길 것 (CodeRabbit도 이 항목을 요구하도록 설정돼 있음)

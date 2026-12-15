# 친구에게 추천하기는 스토어 링크가 아니라 기기별로 스토어를 고르는 안내 페이지 하나를 공유한다

- 정한 날: 2026-12-15
- 근거: 2026-12-15 대화(Android에서 공유한 링크로는 아이폰 사용자가 설치할 수 없다), `feature/universal-app-share-link`
- 적용: Android `AppRecommendation.kt`의 `APP_SHARE_URL`, iOS `AppShareLink.url`, 페이지 `docs/app/index.html`(GitHub Pages)

## 규칙

- 두 앱 모두 `https://deokwooahn.github.io/CalcMoney/app/?utm_source=app_share` 하나를 공유한다. Play·App Store 링크를 직접 보내지 않는다.
- 페이지는 iPhone·iPad를 App Store로, Android를 Play 스토어로 보낸다. 기기를 모르거나(데스크톱) 자동 이동이 막히면 두 스토어 버튼을 보여 준다.
- Android는 `intent://…#Intent;scheme=market;package=com.android.vending;S.browser_fallback_url=…` 주소로 Play 스토어 앱을 연다. `utm_source`는 Play 설치 referrer로 넘긴다(형식이 맞는 값만).
- 페이지에 방문 기록·측정 스크립트를 넣지 않는다. 넣으면 앱 개인정보 신고와 개인정보처리방침을 다시 봐야 한다.
- 스토어 주소(패키지 이름, App Store 앱 ID `6828736184`)가 바뀌면 앱이 아니라 이 페이지를 고친다.

## 이유

- 한국은 아이폰과 Android 사용자가 섞여 있다. Play 링크를 아이폰에서, App Store 링크를 Android에서 열면 웹 페이지만 보이고 설치할 수 없었다.
- Firebase Dynamic Links는 2025-08-25에 종료됐다. AppsFlyer OneLink 같은 외부 서비스는 이 앱 규모에 비해 의존성과 개인정보 신고 부담이 크다.
  이미 개인정보처리방침을 GitHub Pages(`master`의 `docs/`)로 서비스하고 있어 비용·의존성 없이 페이지를 둘 수 있다.
- 카카오톡 같은 인앱 브라우저는 https Play 주소를 앱 안에서 웹 페이지로 열 수 있다. `intent://` 주소는 Play 스토어 앱을 직접 열도록 요청한다(실기기 카카오톡 확인 전).
- 이미 설치된 앱의 옛 버전은 계속 스토어 링크를 직접 공유한다. 새 링크는 이 변경이 들어간 버전부터 쓴다.

## 확인 방법

- 페이지는 `master`에 머지된 뒤 GitHub Pages에 올라간다. 그 뒤 카카오톡 대화방에 링크를 보내 미리보기 카드(제목·아이콘)를 확인하고, 아이폰과 Android 실기기에서 링크를 눌러 각 스토어 앱이 열리는지 본다.
- 카카오톡은 링크 미리보기를 캐시한다. 페이지의 OG 태그를 고친 뒤 미리보기가 그대로면 카카오 개발자 사이트의 공유 디버거에서 캐시를 지우면 다시 읽힌다.

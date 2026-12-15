import Foundation

/// 설정의 "친구에게 추천하기"가 공유하는 링크 (Android `APP_SHARE_URL`과 같은 주소)
///
/// 받는 사람의 기기를 보고 App Store나 Play 스토어로 보내는 안내 페이지(`docs/app/index.html`)다.
/// 받는 사람이 Android를 써도 설치할 수 있게 App Store 링크를 직접 보내지 않는다(`docs/decisions/app-share-link.md`).
/// `utm_source`는 페이지가 Play 설치 referrer로 넘긴다.
enum AppShareLink {
    static let url: URL = {
        guard let url = URL(string: "https://deokwooahn.github.io/CalcMoney/app/?utm_source=app_share") else {
            preconditionFailure("AppShareLink.url 상수가 올바른 URL이 아니다")
        }
        return url
    }()
}

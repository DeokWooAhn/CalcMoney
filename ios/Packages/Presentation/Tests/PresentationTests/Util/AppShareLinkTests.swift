import Foundation
import Testing
@testable import Presentation

@Suite("AppShareLink")
struct AppShareLinkTests {
    @Test("받는 사람의 기기에 맞는 스토어로 보내는 안내 페이지를 가리킨다")
    func 안내_페이지를_가리킨다() {
        let components = URLComponents(url: AppShareLink.url, resolvingAgainstBaseURL: false)

        #expect(components?.scheme == "https")
        #expect(components?.host == "deokwooahn.github.io")
        #expect(components?.path == "/CalcMoney/app/")
    }

    @Test("공유 유입을 구분하는 UTM을 붙인다")
    func 공유_유입_UTM을_붙인다() {
        let components = URLComponents(url: AppShareLink.url, resolvingAgainstBaseURL: false)

        #expect(components?.queryItems == [URLQueryItem(name: "utm_source", value: "app_share")])
    }
}

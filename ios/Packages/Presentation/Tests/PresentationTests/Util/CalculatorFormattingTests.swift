import SwiftUI
import Testing
@testable import Presentation

@Suite("CalculatorFormatting")
struct CalculatorFormattingTests {
    @Test("소수 둘째 자리 금액은 정수부에만 세 자리마다 쉼표를 넣는다", arguments: [
        ("1343.87", "1,343.87"),
        ("1000000.00", "1,000,000.00"),
        ("12000.00", "12,000.00"),
    ])
    func 금액에_천_단위_쉼표를_넣는다(input: String, expected: String) {
        #expect(CalculatorFormatting.formatWithCommas(input) == expected)
    }

    @Test("천 미만 금액과 빈 금액 대신 쓰는 0은 그대로 둔다", arguments: ["999.99", "0", ""])
    func 천_미만_금액은_그대로_둔다(input: String) {
        #expect(CalculatorFormatting.formatWithCommas(input) == input)
    }

    @Test("지수 표기 결과의 부호에는 연산자 색과 줄바꿈 힌트를 넣지 않는다", arguments: [
        ("1.2193263111E+17×2", "1.2193263111E+17\u{200B}×2", "×"),
        ("2.5000000000E-11+1", "2.5000000000E-11\u{200B}+1", "+"),
    ])
    func 지수_부호는_연산자로_칠하지_않는다(input: String, expectedText: String, coloredOperator: String) {
        let attributed = CalculatorFormatting.attributedExpression(input, operatorColor: .orange)
        let colored = attributed.runs
            .filter { $0.foregroundColor != nil }
            .map { String(attributed[$0.range].characters) }

        #expect(String(attributed.characters) == expectedText)
        #expect(colored == [coloredOperator])
    }
}

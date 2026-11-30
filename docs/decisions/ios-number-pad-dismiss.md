# iOS 숫자 키패드는 바깥 탭과 스크롤로 내리고, 내리기 버튼은 두지 않는다

- 정한 날: 2026-11-30
- 근거: 2026-11-30 대화(즐겨찾기 화면에서 키보드를 내릴 수 없다는 불편), `feature/ios-keyboard-dismiss`
- 적용: iOS 환율·즐겨찾기 화면의 금액 입력(`ExchangeInputContainer`). Android는 시스템 내비게이션 바의 키로 내리므로 해당하지 않는다.

## 규칙

- 입력 칸 밖을 탭하면 키보드를 내린다. 스크롤로 내리는 기존 동작(`.scrollDismissesKeyboard`)도 둔다.
- 키보드 위나 안에 "완료"·내리기 버튼을 두지 않는다. 시험해 보고 뺀 것들이다.
  - SwiftUI `.toolbar(placement: .keyboard)`: iOS 26에서 키보드와 떨어진 유리 버튼으로 떠서 어색했다.
  - IQKeyboardManager 모양의 막대(`inputAccessoryView`에 폭 전체 막대 + "완료"): 직접 구현해 봤지만 이것도 어색해 뺐다.
    IQKeyboardManager 의존성은 들이지 않았다.
  - 시스템 키보드 대신 직접 만든 키패드(`inputView`), 리턴 키가 있는 `.numbersAndPunctuation` 키보드: 검토만 하고 고르지 않았다.

## 이유

- iPhone `.decimalPad`에는 리턴·내리기 키가 없고, 앱은 시스템 키보드에 키를 더할 수 없다.
- 즐겨찾기가 적으면 목록이 스크롤되지 않아 스크롤로 내리는 방법만으로는 키보드를 내릴 수 없었다.
- 바깥 탭은 ScrollView 위에서도 받아야 해서 SwiftUI 제스처가 아니라 창(UIWindow)의 탭 인식기로 구현했다.
- 버튼을 다시 검토한다면 알아 둘 사실(2026-11-30 iPhone 17 Pro 시뮬레이터, iOS 26.0): SwiftUI `TextField`는 편집을 시작할 때
  크기 0인 자체 `inputAccessoryView`를 미리 끼운다. accessory가 비어 있을 때만 붙이면 아무것도 붙지 않는다.

## 코드

- `ios/Packages/Presentation/Sources/Presentation/Util/KeyboardDismissOnTap.swift`(`dismissesKeyboardOnOutsideTap()`)

## 확인 방법

- 즐겨찾기·환율 화면에서 금액 칸을 누른 뒤, 빈 곳(스크롤 영역 포함)을 탭하면 내려가는지, 입력 칸을 다시 탭하면 유지되는지 본다.

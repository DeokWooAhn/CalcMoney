import SwiftUI
import UIKit

extension View {
    /// 입력 칸 밖을 탭하면 키보드를 내린다.
    ///
    /// SwiftUI 탭 제스처는 즐겨찾기 카드 목록 같은 ScrollView 위의 탭을 받지 못하고,
    /// 화면 전체에 걸면 입력 칸을 다시 탭해 커서를 옮길 때도 키보드가 내려간다.
    /// 그래서 창(UIWindow)에 탭 인식기를 달고, 입력 칸 안의 탭만 빼고 받는다.
    /// 다른 터치를 막지 않으므로 키보드가 떠 있는 채로 버튼을 누르면 키보드가 내려가면서 버튼도 눌린다.
    /// 이 뷰가 창에 붙어 있는 동안만 인식기가 있다.
    func dismissesKeyboardOnOutsideTap() -> some View {
        background {
            KeyboardDismissTapInstaller()
                .frame(width: 0, height: 0)
                .accessibilityHidden(true)
        }
    }
}

private struct KeyboardDismissTapInstaller: UIViewRepresentable {
    func makeUIView(context _: Context) -> KeyboardDismissTapInstallerView {
        KeyboardDismissTapInstallerView()
    }

    func updateUIView(_: KeyboardDismissTapInstallerView, context _: Context) {}

    static func dismantleUIView(_ uiView: KeyboardDismissTapInstallerView, coordinator _: ()) {
        uiView.uninstall()
    }
}

private final class KeyboardDismissTapInstallerView: UIView, UIGestureRecognizerDelegate {
    private weak var installedWindow: UIWindow?

    private lazy var recognizer: UITapGestureRecognizer = {
        let recognizer = UITapGestureRecognizer(target: self, action: #selector(handleTap))
        // 버튼·목록 같은 원래 터치는 그대로 전달한다.
        recognizer.cancelsTouchesInView = false
        recognizer.delegate = self
        return recognizer
    }()

    override init(frame: CGRect) {
        super.init(frame: frame)
        isUserInteractionEnabled = false
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    override func didMoveToWindow() {
        super.didMoveToWindow()
        uninstall()
        guard let window else { return }
        window.addGestureRecognizer(recognizer)
        installedWindow = window
    }

    func uninstall() {
        installedWindow?.removeGestureRecognizer(recognizer)
        installedWindow = nil
    }

    @objc private func handleTap() {
        installedWindow?.endEditing(true)
    }

    func gestureRecognizer(_: UIGestureRecognizer, shouldReceive touch: UITouch) -> Bool {
        !Self.isInsideTextInput(touch.view)
    }

    func gestureRecognizer(
        _: UIGestureRecognizer,
        shouldRecognizeSimultaneouslyWith _: UIGestureRecognizer,
    ) -> Bool {
        true
    }

    private static func isInsideTextInput(_ view: UIView?) -> Bool {
        var current = view
        while let candidate = current {
            if candidate is UITextField || candidate is UITextView { return true }
            current = candidate.superview
        }
        return false
    }
}

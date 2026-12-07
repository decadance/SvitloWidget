import SwiftUI
import WebKit

/// The SvitloBot map. It keeps the user on svitlobot.in.ua and catches the tapped channel's t.me
/// link instead of opening Telegram, like the Android `ChannelMapClient`.
struct MapWebView: UIViewRepresentable {
    static let mapAddress = "https://svitlobot.in.ua/map"

    let onChannel: (String) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(onChannel: onChannel)
    }

    func makeUIView(context: Context) -> WKWebView {
        let webView = WKWebView(frame: .zero, configuration: WKWebViewConfiguration())

        webView.navigationDelegate = context.coordinator

        if let url = URL(string: Self.mapAddress) {
            webView.load(URLRequest(url: url))
        }

        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {}

    final class Coordinator: NSObject, WKNavigationDelegate {
        private static let mapHost = "svitlobot.in.ua"
        private static let telegramHosts: Set<String> = ["t.me", "telegram.me"]

        private let onChannel: (String) -> Void

        init(onChannel: @escaping (String) -> Void) {
            self.onChannel = onChannel
        }

        func webView(
            _ webView: WKWebView,
            decidePolicyFor navigationAction: WKNavigationAction
        ) async -> WKNavigationActionPolicy {
            let url = navigationAction.request.url
            let host = url?.host?.lowercased() ?? ""

            if Self.telegramHosts.contains(host) {
                if let address = url?.absoluteString { onChannel(address) }

                return .cancel
            }

            let ownPage = host == Self.mapHost || host.hasSuffix(".\(Self.mapHost)")
            let isMainFrame = navigationAction.targetFrame?.isMainFrame ?? true

            return isMainFrame && !ownPage && !host.isEmpty ? .cancel : .allow
        }
    }
}

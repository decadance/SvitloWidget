import Foundation
import UniformTypeIdentifiers

/// The text the Share extension was given: shared URLs and text, joined.
enum SharedText {
    static func collect(from items: [NSExtensionItem]) async -> String {
        var parts: [String] = []

        for item in items {
            if let text = item.attributedContentText?.string { parts.append(text) }

            for provider in item.attachments ?? [] {
                if let text = await text(of: provider) { parts.append(text) }
            }
        }

        return parts.joined(separator: " ")
    }

    private static func text(of provider: NSItemProvider) async -> String? {
        if provider.hasItemConformingToTypeIdentifier(UTType.url.identifier) {
            let url = try? await provider.loadItem(forTypeIdentifier: UTType.url.identifier) as? URL

            return url?.absoluteString
        }

        if provider.hasItemConformingToTypeIdentifier(UTType.plainText.identifier) {
            let text = try? await provider.loadItem(forTypeIdentifier: UTType.plainText.identifier)

            return text as? String
        }

        return nil
    }
}

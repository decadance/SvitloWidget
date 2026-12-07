import Foundation
import Testing

@testable import Svitlograf

struct LocalizationTests {
    private static let specifier = try? NSRegularExpression(pattern: "%(\\d+\\$)?[@dlfs]|%ld")

    private func strings(_ language: String) throws -> [String: String] {
        let path = try #require(Bundle.main.path(forResource: language, ofType: "lproj"))
        let file = path + "/Localizable.strings"

        return try #require(NSDictionary(contentsOfFile: file) as? [String: String])
    }

    private func specifiers(in text: String) -> Int {
        Self.specifier?.numberOfMatches(in: text, range: NSRange(text.startIndex..., in: text)) ?? 0
    }

    @Test func bothLanguagesHaveTheSameKeys() throws {
        let english = try strings("en")
        let ukrainian = try strings("uk")

        #expect(Set(english.keys) == Set(ukrainian.keys))
        #expect(!english.isEmpty)
    }

    @Test func eachKeyHasTheSameNumberOfSpecifiers() throws {
        let english = try strings("en")
        let ukrainian = try strings("uk")

        for (key, text) in english {
            #expect(specifiers(in: text) == specifiers(in: ukrainian[key] ?? ""), "\(key)")
        }
    }

    @Test func noValueEqualsItsKey() throws {
        for language in ["en", "uk"] {
            for (key, text) in try strings(language) {
                #expect(text != key, "\(language): \(key)")
            }
        }
    }
}

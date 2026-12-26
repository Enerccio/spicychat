import Foundation
import Testing
import UniformTypeIdentifiers
@testable import SpicyApp

@MainActor struct ClipboardTests {
    private func provider(_ type: UTType, _ data: Data, name: String? = nil) -> NSItemProvider {
        let provider = NSItemProvider()
        provider.suggestedName = name
        provider.registerDataRepresentation(forTypeIdentifier: type.identifier, visibility: .all) { done in
            done(data, nil)
            return nil
        }
        return provider
    }

    @Test func imagesAndNamedFilesAreTakenAndWordsAreNot() {
        let items = Clipboard.items([provider(.png, Data([1])), provider(.utf8PlainText, Data("hello".utf8)), provider(.pdf, Data([2]), name: "Tides")])
        #expect(items.map(\.name) == ["Photo", "Tides.pdf"])
        #expect(items.map(\.image) == [true, false])
    }

    @Test func aCopiedFileIsRead() async throws {
        let item = try #require(Clipboard.items([provider(.plainText, Data("at six".utf8), name: "tides.txt")]).first)
        let copy = try await item.copy()
        defer { try? FileManager.default.removeItem(at: copy) }
        #expect(item.name == "tides.txt")
        #expect(try String(contentsOf: copy, encoding: .utf8) == "at six")
    }
}

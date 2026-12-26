import Foundation
import UniformTypeIdentifiers

/// The images and files that were copied to the clipboard.
enum Clipboard {
    struct Item {
        let provider: NSItemProvider
        let type: String
        let name: String
        let image: Bool

        /// Copies it to a temporary file: the clipboard gives it only for the length of the call.
        @MainActor func copy() async throws -> URL {
            let ending = image ? "." + (UTType(type)?.preferredFilenameExtension ?? "img") : ""
            return try await withCheckedThrowingContinuation { done in
                _ = provider.loadFileRepresentation(forTypeIdentifier: type) { file, error in
                    guard let file else {
                        done.resume(throwing: error ?? CocoaError(.fileReadUnknown))
                        return
                    }
                    let copy = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ending)
                    do {
                        try FileManager.default.copyItem(at: file, to: copy)
                        done.resume(returning: copy)
                    } catch {
                        done.resume(throwing: error)
                    }
                }
            }
        }
    }

    /// An image counts always, anything else only when it has the name of a file: copied words have none.
    static func items(_ providers: [NSItemProvider]) -> [Item] {
        providers.compactMap { provider in
            let types = provider.registeredTypeIdentifiers
            if let type = types.first(where: { UTType($0)?.conforms(to: .image) == true && UTType($0)?.conforms(to: .svg) != true }) {
                return Item(provider: provider, type: type, name: "Photo", image: true)
            }
            guard let name = provider.suggestedName, !name.isEmpty,
                  let type = types.first(where: { UTType($0)?.conforms(to: .data) == true && UTType($0)?.conforms(to: .url) != true }) else { return nil }
            let ending = UTType(type)?.preferredFilenameExtension
            let whole = (name as NSString).pathExtension.isEmpty && ending != nil ? name + "." + ending! : name
            return Item(provider: provider, type: type, name: whole, image: false)
        }
    }
}

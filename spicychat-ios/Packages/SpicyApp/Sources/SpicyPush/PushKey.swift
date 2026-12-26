import CryptoKit
import Foundation
import Security

/// Where the key of this phone's pushes is kept: the Keychain, in the group the app and its notification extension share.
public struct PushKeyStore: Sendable {
    private let service: String

    public init(service: String = "spicychat.push") {
        self.service = service
    }

    private var query: [String: Any] {
        [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service, kSecAttrAccount as String: "key"]
    }

    /// The key, nil when there is none.
    public func load() -> Data? {
        var search = query
        search[kSecReturnData as String] = true
        search[kSecMatchLimit as String] = kSecMatchLimitOne
        var item: CFTypeRef?
        guard SecItemCopyMatching(search as CFDictionary, &item) == errSecSuccess else { return nil }
        return item as? Data
    }

    /// The key, made the first time. Nil when the Keychain refuses it.
    public func loadOrMake() -> Data? {
        if let key = load() { return key }
        let key = SymmetricKey(size: .bits256).withUnsafeBytes { Data($0) }
        var add = query
        add[kSecValueData as String] = key
        // a push comes while the phone is locked
        add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        return SecItemAdd(add as CFDictionary, nil) == errSecSuccess ? key : nil
    }

    public func forget() {
        SecItemDelete(query as CFDictionary)
    }
}

/// What a push says, which only this phone can read.
public struct PushWords: Codable, Equatable, Sendable {
    public let title: String
    public let body: String

    public init(title: String, body: String) {
        self.title = title
        self.body = body
    }

    /// Decrypts the field `text` of a push (AES-256-GCM: nonce, text and tag in one, in Base64); nil when it is of another key.
    public static func open(_ text: String, key: Data) -> PushWords? {
        guard let sealed = Data(base64Encoded: text), let box = try? AES.GCM.SealedBox(combined: sealed),
              let words = try? AES.GCM.open(box, using: SymmetricKey(data: key)) else { return nil }
        return try? JSONDecoder().decode(PushWords.self, from: words)
    }
}

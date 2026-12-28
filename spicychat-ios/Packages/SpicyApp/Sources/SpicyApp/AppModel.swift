import Foundation
import JoiKit
import Observation
import SpicyPush
#if canImport(UIKit)
import UIKit
import UserNotifications
#endif

/// The top of the app: which server, the pairing, the first page and which chat is open.
@MainActor @Observable
public final class AppModel {
    public enum Phase {
        /// Asks for the server's address.
        case setup
        case working(String)
        /// The user approves this code in the server's page.
        case pairing(DeviceAuthorization)
        /// The server is on plain http: the user is warned first.
        case unencrypted(String)
        case ready
    }

    /// Where the user is: groups and chats, the deepest last.
    public enum Place: Hashable, Sendable {
        case group(String)
        case chat(String)
    }

    public private(set) var phase: Phase = .setup
    public var serverText: String
    public var error: String?
    public private(set) var overview: Overview?
    public var path: [Place] = [] {
        didSet { if path != oldValue { opened = path.last.flatMap { if case .chat(let id) = $0 { id } else { nil } } } }
    }
    /// The chat in front.
    public private(set) var opened: String?
    public private(set) var push: PushState?
    /// Whether a chat in front has sounds.
    public var sounds: Bool {
        didSet { defaults.set(sounds, forKey: Sounds.key) }
    }

    public private(set) var api: (any SpicyAPI)?
    private let defaults: UserDefaults
    private let store: any CredentialStore
    private let keys: PushKeyStore
    private let transport: any HTTPTransport
    private var task: Task<Void, Never>?
    private var offer: String?
    private var unencryptedAnswer: CheckedContinuation<Bool, Never>?
    private var chats: [String: ChatModel] = [:]
    /// The chat of a notification that was tapped before the app was connected.
    private var wanted: String?
    private var deviceToken: String?

    public init(defaults: UserDefaults = .standard, store: any CredentialStore = KeychainCredentialStore(service: "spicychat"), keys: PushKeyStore = PushKeyStore(),
                transport: any HTTPTransport = URLSessionTransport()) {
        self.defaults = defaults
        self.store = store
        self.keys = keys
        self.transport = transport
        serverText = defaults.string(forKey: Keys.server) ?? ""
        sounds = defaults.object(forKey: Sounds.key) as? Bool ?? true
    }

    private enum Keys {
        static let server = "spicychat.server"
        /// The server the credentials were made by: they are sent to no other.
        static let credentialsServer = "spicychat.credentialsServer"
    }

    // MARK: connecting

    public func launch() {
        guard !serverText.isEmpty, defaults.string(forKey: Keys.server) != nil else { return }
        connect()
    }

    public func connect() {
        stop()
        offer = nil
        task = Task { await run() }
    }

    /// The app was opened by the QR code of the server's page *Pair a device*: `spicychat://pair?server=...&offer=...`.
    public func open(_ url: URL) {
        guard let pairing = Self.pairing(from: url) else { return }
        forget()
        serverText = pairing.server.absoluteString
        offer = pairing.offer
        task = Task { await run() }
    }

    static func pairing(from url: URL) -> (server: URL, offer: String)? {
        guard url.scheme?.lowercased() == "spicychat", url.host() == "pair",
              let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems,
              let server = items.first(where: { $0.name == "server" })?.value.flatMap(Self.url),
              let offer = items.first(where: { $0.name == "offer" })?.value,
              !offer.isEmpty, offer.allSatisfy({ $0.isLetter || $0.isNumber || $0 == "-" || $0 == "_" }) else { return nil }
        return (server, offer)
    }

    public func cancel() {
        stop()
        phase = .setup
    }

    public func pairUnencrypted() {
        unencryptedAnswer?.resume(returning: true)
        unencryptedAnswer = nil
    }

    private func stop() {
        task?.cancel()
        task = nil
        unencryptedAnswer?.resume(returning: false)
        unencryptedAnswer = nil
    }

    /// Ends the pairing on this phone; the server is told not to push to it any more.
    public func signOut() {
        let api = api
        forget()
        Task { try? await api?.unregister() }
    }

    private func forget() {
        stop()
        store.save(Credentials())
        keys.forget()
        defaults.removeObject(forKey: Keys.server)
        defaults.removeObject(forKey: Keys.credentialsServer)
        api = nil
        overview = nil
        push = nil
        chats = [:]
        path = []
        phase = .setup
        setBadge(0)
    }

    private static let loopback: Set<String> = ["localhost", "127.0.0.1", "::1"]

    /// Whether what is sent to the server can be read on the way.
    static func unencrypted(_ server: URL) -> Bool {
        server.scheme?.lowercased() == "http" && !loopback.contains(server.host()?.lowercased() ?? "")
    }

    /// `chat.example.com` is `https://chat.example.com`; an address with its scheme is taken as it is.
    static func url(_ text: String) -> URL? {
        var text = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return nil }
        if !text.contains("://") { text = "https://" + text }
        guard let url = URL(string: text), url.host() != nil, ["http", "https"].contains(url.scheme) else { return nil }
        return url
    }

    static var deviceName: String {
        #if os(iOS)
        UIDevice.current.model
        #else
        "Mac"
        #endif
    }

    private func run() async {
        error = nil
        guard let server = Self.url(serverText) else {
            error = "That is not an address of a server."
            phase = .setup
            return
        }
        phase = .working("Connecting to \(server.host() ?? server.absoluteString)")
        if defaults.string(forKey: Keys.credentialsServer) != server.absoluteString {
            store.save(Credentials())
        }
        let client = ServerClient(server: server, store: store, transport: transport, clientID: "spicychat-ios", clientName: "SpicyChat on \(Self.deviceName)")
        do {
            let info = try await client.info()
            if await !client.signedIn {
                guard info.auth.methods.contains(.oauth) else {
                    throw ServerError(status: 0, code: "no_pairing", message: "This server does not let phones be paired.")
                }
                if Self.unencrypted(server) {
                    phase = .unencrypted(server.host() ?? server.absoluteString)
                    let pair = await withCheckedContinuation { self.unencryptedAnswer = $0 }
                    guard pair, !Task.isCancelled else { return }
                }
                // an offer is used once: the server's page approves the phone by it
                let offer = self.offer
                self.offer = nil
                let grant = try await client.startDeviceGrant(offer: offer)
                phase = offer == nil ? .pairing(grant) : .working("Pairing with \(server.host() ?? server.absoluteString)")
                try await client.waitForApproval(grant, askAtOnce: offer != nil)
                defaults.set(server.absoluteString, forKey: Keys.credentialsServer)
            }
            phase = .working("Signing in")
            let api = SpicyServer(client: client)
            let overview = try await api.overview()
            try Task.checkCancellation()
            defaults.set(server.absoluteString, forKey: Keys.server)
            enter(api, overview)
            await follow(api)
        } catch is CancellationError {
        } catch {
            guard !Task.isCancelled else { return }
            self.error = describe(error)
            phase = .setup
        }
    }

    func enter(_ api: any SpicyAPI, _ overview: Overview) {
        self.api = api
        show(overview)
        phase = .ready
        if let wanted {
            self.wanted = nil
            openChat(wanted)
        }
        Task { await checkPushes() }
    }

    /// Follows what the personas write, for the numbers of the first page.
    private func follow(_ api: any SpicyAPI) async {
        await Live.run(api, "events") { await self.refresh() } event: { event in
            if event.name == "message" { Task { await self.refresh() } }
        }
        if !Task.isCancelled, case .ready = phase, store.load().authorization == nil {
            error = "The pairing ended. Pair the phone again."
            phase = .setup
        }
    }

    public func refresh() async {
        guard let api, let overview = try? await api.overview() else { return }
        show(overview)
    }

    private func show(_ overview: Overview) {
        self.overview = overview
        setBadge(overview.personas.reduce(0) { $0 + $1.unread } + overview.groupChats.reduce(0) { $0 + $1.unread })
    }

    // MARK: groups and chats

    public func groups(in parent: String?) -> [GroupTile] {
        overview?.groups.filter { $0.parent == parent } ?? []
    }

    public func personas(in group: String?) -> [PersonaTile] {
        overview?.personas.filter { $0.group == group } ?? []
    }

    public func groupChats(in group: String?) -> [GroupChatTile] {
        overview?.groupChats.filter { $0.group == group } ?? []
    }

    public func group(_ id: String) -> GroupTile? {
        overview?.groups.first { $0.id == id }
    }

    /// Who and what is in a group, in a few words.
    public func contents(of group: String) -> String {
        let names = groups(in: group).map(\.name) + personas(in: group).map(\.name) + groupChats(in: group).map(\.name)
        return names.isEmpty ? "Empty" : names.joined(separator: ", ")
    }

    /// How many messages wait in a group and all groups in it.
    public func unread(in group: String) -> Int {
        var count = personas(in: group).reduce(0) { $0 + $1.unread } + groupChats(in: group).reduce(0) { $0 + $1.unread }
        for child in groups(in: group) { count += unread(in: child.id) }
        return count
    }

    public func open(_ persona: PersonaTile, profile: String? = nil) async {
        guard let api else { return }
        do {
            let chat = try await api.open(persona: persona.id, profile: profile)
            _ = model(chat.id, chat)
            if case .chat = path.last { path.removeLast() }
            path.append(.chat(chat.id))
        } catch is CancellationError {
        } catch {
            self.error = describe(error)
        }
    }

    /// Opens a chat by its id: a group chat, or that of a notification.
    public func openChat(_ id: String) {
        guard api != nil else {
            wanted = id
            return
        }
        if opened == id { return }
        if case .chat = path.last { path.removeLast() }
        path.append(.chat(id))
    }

    public func model(_ id: String, _ chat: Chat? = nil) -> ChatModel? {
        if let model = chats[id] { return model }
        guard let api else { return nil }
        let model = ChatModel(id: id, chat: chat, api: api)
        model.onSound = { [weak self] in if self?.sounds == true { Sounds.play($0) } }
        model.onSeen = { [weak self] in Task { await self?.refresh() } }
        chats[id] = model
        return model
    }

    // MARK: notifications

    /// Asks the server whether it tells phones, then iOS whether the app may show notifications and for the token of this phone. The settings
    /// ask again: the server or iOS may have been set up since.
    public func checkPushes() async {
        guard let api else { return }
        push = try? await api.push()
        #if canImport(UIKit)
        guard push?.offered == true else { return }
        let allowed = (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])) ?? false
        if allowed { UIApplication.shared.registerForRemoteNotifications() }
        #endif
    }

    /// iOS gave the token of this phone.
    public func got(deviceToken: Data) async {
        self.deviceToken = deviceToken.map { String(format: "%02x", $0) }.joined()
        await register(replies: push?.replies ?? true, wakes: push?.wakes ?? true)
    }

    /// What this phone is told of.
    public func register(replies: Bool, wakes: Bool) async {
        guard let api, let deviceToken else { return }
        guard let key = keys.loadOrMake() else {
            error = "The Keychain refused the key of the notifications."
            return
        }
        #if DEBUG
        let environment = "sandbox"
        #else
        let environment = "production"
        #endif
        do {
            push = try await api.register(PushRegistration(token: deviceToken, key: key.base64EncodedString(), environment: environment, replies: replies, wakes: wakes))
        } catch is CancellationError {
        } catch {
            self.error = describe(error)
        }
    }

    public var canChoosePushes: Bool { deviceToken != nil && push?.offered == true }

    private func setBadge(_ count: Int) {
        #if canImport(UIKit)
        UNUserNotificationCenter.current().setBadgeCount(count)
        #endif
    }
}

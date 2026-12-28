import Foundation
import JoiKit

/// The calls of the server the app uses, so that tests have none of the network.
public protocol SpicyAPI: Sendable {
    func overview() async throws -> Overview
    func open(persona: String, profile: String?) async throws -> Chat
    func chat(_ id: String) async throws -> Chat
    func entries(_ chat: String, before: String?) async throws -> TalkPage
    func say(_ chat: String, _ say: Say) async throws
    /// A call that answers nothing: `stop`, `hush`, `seen`, `talk`.
    func act(_ chat: String, _ what: String) async throws
    func undo(_ chat: String) async throws -> TakenBack
    func after(_ chat: String, exchange: String) async throws -> Int
    func rollBack(_ chat: String, to exchange: String) async throws -> TakenBack
    /// The last reply is taken back, and she writes it anew.
    func regenerate(_ chat: String, exchange: String) async throws
    func answer(_ chat: String, exchange: String, accepted: Bool) async throws
    func react(_ chat: String, _ reaction: React) async throws
    func perform(_ chat: String, _ act: Act) async throws
    func speak(_ chat: String, member: String) async throws
    func wakes(_ chat: String) async throws -> WakeTimes
    func setWakes(_ chat: String, _ times: WakeTimes) async throws -> WakeTimes
    func uploadImage(joi: String, file: URL) async throws -> String
    func uploadFile(_ file: URL, name: String) async throws -> String
    func downloadFile(_ chat: String, _ file: TalkFile) async throws -> URL
    func picture(_ id: String) async throws -> Data
    func image(_ id: String) async throws -> Data
    func push() async throws -> PushState
    func register(_ registration: PushRegistration) async throws -> PushState
    func unregister() async throws
    /// The animations chosen for a persona, nil for none.
    func animations(joi: String) async throws -> JoiAnimations?
    /// Where her body is loaded from.
    var bodies: any BodySource { get }
    /// `events`, `chats/{id}/events` or `chats/{id}/video`.
    func events(_ path: String) async throws -> AsyncThrowingStream<ServerEvent, any Error>
}

public struct SpicyServer: SpicyAPI {
    static let api = JoiProtocolInfo.api
    public let client: ServerClient

    public init(client: ServerClient) {
        self.client = client
    }

    private func path(_ chat: String, _ rest: String = "") -> String {
        Self.api + "/chats/" + client.escaped(chat) + rest
    }

    public func overview() async throws -> Overview {
        try await client.get(Self.api + "/overview")
    }

    public func open(persona: String, profile: String?) async throws -> Chat {
        try await client.call("POST", Self.api + "/personas/" + client.escaped(persona) + "/chat", body: OpenChat(profile: profile))
    }

    public func chat(_ id: String) async throws -> Chat {
        try await client.get(path(id))
    }

    public func entries(_ chat: String, before: String?) async throws -> TalkPage {
        try await client.get(path(chat, "/entries") + (before.map { "?before=" + client.escaped($0) } ?? ""))
    }

    public func say(_ chat: String, _ say: Say) async throws {
        let _: Ok = try await client.call("POST", path(chat, "/say"), body: say)
    }

    public func act(_ chat: String, _ what: String) async throws {
        let _: Ok = try await client.call("POST", path(chat, "/" + what))
    }

    public func undo(_ chat: String) async throws -> TakenBack {
        try await client.call("POST", path(chat, "/undo"))
    }

    public func after(_ chat: String, exchange: String) async throws -> Int {
        let back: TakenBack = try await client.get(path(chat, "/after/" + client.escaped(exchange)))
        return back.count
    }

    public func rollBack(_ chat: String, to exchange: String) async throws -> TakenBack {
        try await client.call("POST", path(chat, "/rollback"), body: RollBack(exchange: exchange))
    }

    public func regenerate(_ chat: String, exchange: String) async throws {
        let _: Ok = try await client.call("POST", path(chat, "/regenerate"), body: RollBack(exchange: exchange))
    }

    public func answer(_ chat: String, exchange: String, accepted: Bool) async throws {
        let _: Ok = try await client.call("POST", path(chat, "/answer"), body: InvitationAnswer(exchange: exchange, accepted: accepted))
    }

    public func perform(_ chat: String, _ act: Act) async throws {
        let _: Ok = try await client.call("POST", path(chat, "/act"), body: act)
    }

    public func react(_ chat: String, _ reaction: React) async throws {
        let _: Ok = try await client.call("POST", path(chat, "/react"), body: reaction)
    }

    public func speak(_ chat: String, member: String) async throws {
        let _: Ok = try await client.call("POST", path(chat, "/speak"), body: NextSpeaker(member: member))
    }

    public func wakes(_ chat: String) async throws -> WakeTimes {
        try await client.get(path(chat, "/wakes"))
    }

    public func setWakes(_ chat: String, _ times: WakeTimes) async throws -> WakeTimes {
        try await client.call("PUT", path(chat, "/wakes"), body: times)
    }

    public func uploadImage(joi: String, file: URL) async throws -> String {
        try await client.uploadImage(joi, file: file).id
    }

    public func uploadFile(_ file: URL, name: String) async throws -> String {
        let uploaded: Uploaded = try await client.upload(Self.api + "/uploads?name=" + client.escaped(name), file: file)
        return uploaded.id
    }

    public func downloadFile(_ chat: String, _ file: TalkFile) async throws -> URL {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent("files/" + UUID().uuidString)
        let target = folder.appendingPathComponent(ServerClient.safeName(file.name))
        try await client.file(path(chat, "/files/" + client.escaped(file.id)), to: target)
        return target
    }

    public func picture(_ id: String) async throws -> Data {
        try await kept(id, Self.api + "/pictures/" + client.escaped(id))
    }

    public func image(_ id: String) async throws -> Data {
        if let file = Self.pictureFile(id) { return try await kept(file.id, path(file.chat, "/files/" + client.escaped(file.id))) }
        return try await kept(id, Self.api + "/images/" + client.escaped(id))
    }

    /// The id a picture among the files of a chat is shown by, beside those the user sent.
    static func pictureID(_ chat: String, _ file: TalkFile) -> String { "file:" + chat + "/" + file.id }

    static func pictureFile(_ id: String) -> (chat: String, id: String)? {
        guard id.hasPrefix("file:"), let slash = id.firstIndex(of: "/") else { return nil }
        return (String(id[id.index(id.startIndex, offsetBy: 5)..<slash]), String(id[id.index(after: slash)...]))
    }

    /// A picture never changes under its id: it is downloaded once.
    private func kept(_ id: String, _ path: String) async throws -> Data {
        let name = id.filter { $0.isLetter || $0.isNumber || $0 == "-" }
        let file = Self.pictures.appendingPathComponent(name)
        if let data = try? Data(contentsOf: file), !data.isEmpty { return data }
        try await client.file(path, to: file)
        return try Data(contentsOf: file)
    }

    static var pictures: URL {
        (FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first ?? FileManager.default.temporaryDirectory)
            .appendingPathComponent("spicychat-pictures")
    }

    public func push() async throws -> PushState {
        try await client.get(Self.api + "/push")
    }

    public func register(_ registration: PushRegistration) async throws -> PushState {
        try await client.call("PUT", Self.api + "/push", body: registration)
    }

    public func unregister() async throws {
        let _: PushState = try await client.call("DELETE", Self.api + "/push")
    }

    public func animations(joi: String) async throws -> JoiAnimations? {
        try await client.joi(joi).animations
    }

    public var bodies: any BodySource { client }

    public func events(_ path: String) async throws -> AsyncThrowingStream<ServerEvent, any Error> {
        try await client.events(Self.api + "/" + path)
    }
}

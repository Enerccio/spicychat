import Foundation
import JoiKit
@testable import SpicyApp

/// A server of the tests: it remembers what it was asked, and its streams say what a test tells them to.
final class FakeAPI: SpicyAPI, @unchecked Sendable {
    private let lock = NSLock()
    private var said: [String] = []
    private var streams: [String: AsyncThrowingStream<ServerEvent, any Error>.Continuation] = [:]
    private var pages: [TalkPage]
    var failSay: ServerError?
    var says: [Say] = []
    var overviewNow = Overview(groups: [], personas: [], groupChats: [], profiles: [])
    var wakeTimes = WakeTimes(on: false, shortest: 120, longest: 720, quietFrom: 1320, quietTo: 480, most: 3)

    init(_ pages: TalkPage...) {
        self.pages = pages
    }

    var calls: [String] { lock.withLock { said } }

    private func note(_ call: String) {
        lock.withLock { said.append(call) }
    }

    func send(_ path: String, _ name: String, _ data: some Encodable) {
        let json = try! JoiJSON.makeEncoder().encode(data)
        _ = lock.withLock { streams[path] }?.yield(ServerEvent(name: name, data: json))
    }

    func cut(_ path: String) {
        lock.withLock { streams.removeValue(forKey: path) }?.finish()
    }

    func isOpen(_ path: String) -> Bool { lock.withLock { streams[path] != nil } }

    func events(_ path: String) async throws -> AsyncThrowingStream<ServerEvent, any Error> {
        note("events \(path)")
        return AsyncThrowingStream { continuation in lock.withLock { streams[path] = continuation } }
    }

    func overview() async throws -> Overview { overviewNow }

    func open(persona: String, profile: String?) async throws -> Chat {
        note("open \(persona) \(profile ?? "-")")
        return made("c-" + persona)
    }

    func chat(_ id: String) async throws -> Chat { made(id) }

    private func made(_ id: String) -> Chat {
        Chat(id: id, kind: "private", title: "Mira", profile: Profile(id: "p", name: "Alex", preferred: true), members: [], images: true, video: true, busy: false)
    }

    func entries(_ chat: String, before: String?) async throws -> TalkPage {
        note("entries \(before ?? "-")")
        return lock.withLock { pages.count > 1 ? pages.removeFirst() : pages[0] }
    }

    func say(_ chat: String, _ say: Say) async throws {
        if let failSay { throw failSay }
        lock.withLock { says.append(say) }
    }

    func act(_ chat: String, _ what: String) async throws { note(what) }
    func undo(_ chat: String) async throws -> TakenBack { TakenBack(count: 1, text: "my words") }
    func after(_ chat: String, exchange: String) async throws -> Int { 2 }
    func rollBack(_ chat: String, to exchange: String) async throws -> TakenBack {
        note("rollback \(exchange)")
        return TakenBack(count: 2)
    }
    func regenerate(_ chat: String, exchange: String) async throws { note("regenerate \(exchange)") }
    func answer(_ chat: String, exchange: String, accepted: Bool) async throws { note("answer \(exchange) \(accepted)") }
    func react(_ chat: String, _ reaction: React) async throws { note("react \(reaction.exchange) \(reaction.emoji ?? "-")") }
    func perform(_ chat: String, _ act: Act) async throws { note("act \(act.action) \(act.arguments?.joined(separator: "|") ?? "?")") }
    func speak(_ chat: String, member: String) async throws { note("speak \(member)") }
    func wakes(_ chat: String) async throws -> WakeTimes { wakeTimes }
    func setWakes(_ chat: String, _ times: WakeTimes) async throws -> WakeTimes { times }
    func uploadImage(joi: String, file: URL) async throws -> String { "image" }
    func uploadFile(_ file: URL, name: String) async throws -> String {
        note("upload \(name)")
        return "file"
    }
    func downloadFile(_ chat: String, _ file: TalkFile) async throws -> URL { URL(fileURLWithPath: "/dev/null") }
    func picture(_ id: String) async throws -> Data { Data() }
    func image(_ id: String) async throws -> Data { Data() }
    func push() async throws -> PushState { PushState(offered: false, registered: false, replies: true, wakes: true) }
    func register(_ registration: PushRegistration) async throws -> PushState { PushState(offered: true, registered: true, replies: true, wakes: true) }
    func unregister() async throws {}
    func animations(joi: String) async throws -> JoiAnimations? { nil }
    var bodies: any BodySource { NoBody() }

    struct NoBody: BodySource {
        func body(_ joi: String) async throws -> BodyInfo? { nil }
        func download(_ file: Download, into cache: URL) async throws -> URL { throw CancellationError() }
    }
}

@MainActor func until(_ what: () -> Bool) async throws {
    for _ in 0..<500 {
        if what() { return }
        try await Task.sleep(for: .milliseconds(10))
    }
    throw ServerError(status: 0, code: "late", message: "It did not come in time")
}

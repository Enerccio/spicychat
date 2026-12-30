import Foundation
import JoiKit
import Observation

/// A chat on the screen, private or group: what was said, who has the word, and what the user does in it.
@MainActor @Observable
public final class ChatModel: Identifiable {
    /// Somebody who has the word.
    public struct Turn: Identifiable, Equatable {
        public let id: String
        public let name: String
        public let picture: String?
        /// What the user said and did that is answered.
        public var said: [TalkEntry]
        /// What came of the reply so far; "Typing…" while there is none.
        public var text = ""
    }

    /// A file or an image that goes with the next message.
    public struct Attachment: Identifiable, Equatable {
        public let id = UUID()
        public let file: URL
        public let name: String
        public let image: Bool
        /// Its id at the server once it is there.
        var uploaded: String?
    }

    public static let maxFiles = 10
    public static let maxImages = 4

    public nonisolated let id: String
    public private(set) var chat: Chat?
    public private(set) var entries: [TalkEntry] = []
    public private(set) var turns: [Turn] = []
    public private(set) var busy = false
    public private(set) var more = false
    public private(set) var loadingEarlier = false
    public private(set) var sending = false
    /// The stream of the server stands.
    public private(set) var online = false
    public var error: String?
    public var text = ""
    public private(set) var attachments: [Attachment] = []
    /// The action that asks for something before it is done, with what is entered so far.
    public var asking: ChatDeed?
    public var entered: [String] = []
    /// Asks before what came after an exchange is taken back.
    public var asked: (exchange: String, count: Int)?

    @ObservationIgnored let api: any SpicyAPI
    /// Told when the messages were seen: the numbers of the first page are other ones.
    @ObservationIgnored var onSeen: () -> Void = {}
    /// Told when something was sent, and when a persona wrote while the page is in front.
    @ObservationIgnored var onSound: (Sounds.Effect) -> Void = { _ in }
    /// She speaks in a video chat: no sounds beside that.
    @ObservationIgnored var speaks = false
    @ObservationIgnored private var seeing: Task<Void, Never>?
    @ObservationIgnored private var following = 0
    /// The page is in front: what comes is read by that.
    @ObservationIgnored var visible = false

    public init(id: String, chat: Chat? = nil, api: any SpicyAPI) {
        self.id = id
        self.chat = chat
        self.api = api
    }

    public var title: String { chat?.title ?? "" }
    public var isGroup: Bool { chat?.kind == "group" }

    /// Follows the chat until the task is cancelled.
    public func follow() async {
        following += 1
        let mine = following
        await Live.run(api, "chats/\(id)/events") {
            await self.reload()
            // what was under way before may be over: the stream tells who writes now
            self.turns = []
            self.online = true
        } lost: {
            // a later one follows already
            guard mine == self.following else { return }
            self.online = false
            self.turns = []
            self.busy = false
        } event: { self.take($0) }
    }

    /// Reads the last page anew.
    public func reload() async {
        do {
            let page = try await api.entries(id, before: nil)
            chat = page.chat
            entries = page.entries
            more = page.more
            busy = page.chat.busy
            seen()
        } catch is CancellationError {
        } catch {
            show(error)
        }
    }

    public func loadEarlier() async {
        guard more, !loadingEarlier, let first = entries.first(where: { $0.exchange != nil })?.exchange else { return }
        loadingEarlier = true
        defer { loadingEarlier = false }
        do {
            let page = try await api.entries(id, before: first)
            // the chat was read anew meanwhile
            guard entries.first(where: { $0.exchange != nil })?.exchange == first else { return }
            entries = page.entries + entries
            more = page.more
        } catch is CancellationError {
        } catch {
            show(error)
        }
    }

    func take(_ event: ServerEvent) {
        do {
            switch event.name {
            case "busy":
                busy = try event.decode(Busy.self).busy
                if !busy { turns = [] }
            case "typing":
                let typing = try event.decode(Typing.self)
                busy = true
                turns.removeAll { $0.id == typing.turn }
                turns.append(Turn(id: typing.turn, name: typing.name, picture: typing.picture, said: [typing.said].compactMap(\.self) + (typing.more ?? [])))
            case "text":
                let piece = try event.decode(TalkText.self)
                if let index = turns.firstIndex(where: { $0.id == piece.turn }) { turns[index].text += piece.delta }
            case "entries":
                let new = try event.decode(TalkEntries.self)
                if let turn = new.turn { turns.removeAll { $0.id == turn } }
                let ids = Set(new.entries.map(\.id))
                let known = Set(entries.map(\.id))
                if new.entries.contains(where: { $0.kind == "persona" && !known.contains($0.id) }) { sound(.received) }
                entries.removeAll { ids.contains($0.id) }
                entries += new.entries
                if !isGroup, turns.isEmpty { busy = false }
                if !new.entries.isEmpty { seen() }
            case "reactions":
                let new = try event.decode(TalkReactions.self)
                if let index = entries.firstIndex(where: { $0.id == new.entry }) { entries[index].reactions = new.reactions }
            case "failed":
                let failed = try event.decode(TalkFailed.self)
                if let words = failed.text, !words.isEmpty { text = text.isEmpty ? words : words + "\n" + text }
                if let message = failed.message { error = message }
            case "reload":
                turns = []
                Task { await reload() }
            default:
                break
            }
        } catch {
            NSLog("spicychat: the event %@ could not be read: %@", event.name, String(describing: error))
        }
    }

    /// The user has read what is there, when the page is in front.
    public func seen() {
        guard visible, seeing == nil else { return }
        seeing = Task {
            // several lines at once are one call
            try? await Task.sleep(for: .milliseconds(300))
            seeing = nil
            guard visible else { return }
            try? await api.act(id, "seen")
            onSeen()
        }
    }

    // MARK: what the user does

    public var canSend: Bool {
        let empty = text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        return !sending && !(empty && (attachments.isEmpty || forced != nil))
    }

    public func attach(_ file: URL, name: String, image: Bool) {
        let count = attachments.count(where: { $0.image == image })
        guard count < (image ? Self.maxImages : Self.maxFiles) else {
            error = image ? "At most \(Self.maxImages) images go with a message." : "At most \(Self.maxFiles) files go with a message."
            try? FileManager.default.removeItem(at: file)
            return
        }
        attachments.append(Attachment(file: file, name: name, image: image))
    }

    public func remove(_ attachment: Attachment) {
        attachments.removeAll { $0.id == attachment.id }
        try? FileManager.default.removeItem(at: attachment.file)
    }

    public func send() async {
        guard canSend, let chat else { return }
        sending = true
        defer { sending = false }
        let words = text.trimmingCharacters(in: .whitespacesAndNewlines)
        do {
            // what is uploaded already stays so when a later step fails
            for index in attachments.indices where attachments[index].uploaded == nil {
                let item = attachments[index]
                let uploaded: String
                if item.image {
                    // images belong to a persona of the core: in a group chat any member's will do
                    let joi: String
                    if let own = chat.joi {
                        joi = own
                    } else {
                        joi = try await anyMember(chat)
                    }
                    let prepared = (try? ImagePreparer.prepare(item.file)) ?? item.file
                    defer { if prepared != item.file { try? FileManager.default.removeItem(at: prepared) } }
                    uploaded = try await api.uploadImage(joi: joi, file: prepared)
                } else {
                    uploaded = try await api.uploadFile(item.file, name: item.name)
                }
                guard let now = attachments.firstIndex(where: { $0.id == item.id }) else { continue }
                attachments[now].uploaded = uploaded
            }
            let going = attachments
            text = ""
            attachments = []
            do {
                try await api.say(id, Say(text: words, images: going.filter(\.image).compactMap(\.uploaded), files: going.filter { !$0.image }.compactMap(\.uploaded)))
                sound(.sent)
                going.forEach { try? FileManager.default.removeItem(at: $0.file) }
            } catch {
                text = text.isEmpty ? words : words + "\n" + text
                attachments = going + attachments
                throw error
            }
        } catch is CancellationError {
        } catch {
            show(error)
        }
    }

    private func anyMember(_ chat: Chat) async throws -> String {
        let overview = try await api.overview()
        guard let persona = chat.members.first?.persona, let tile = overview.personas.first(where: { $0.id == persona }) else {
            throw ServerError(status: 0, code: "nobody", message: "Nobody is in the chat.")
        }
        return tile.joi
    }

    /// Does something and shows what went wrong.
    public func run(_ work: @escaping @MainActor (any SpicyAPI, String) async throws -> Void) {
        Task {
            do {
                try await work(api, id)
            } catch is CancellationError {
            } catch {
                show(error)
            }
        }
    }

    public func stop() {
        run { api, id in try await api.act(id, "stop") }
    }

    /// Takes back the user's last words, which are in the field again.
    public func undo() {
        run { api, id in
            let back = try await api.undo(id)
            guard back.count > 0 else {
                self.error = "There is nothing to take back."
                return
            }
            if let words = back.text, !words.isEmpty { self.text = self.text.isEmpty ? words : words + "\n" + self.text }
        }
    }

    /// What can be done instead of writing.
    public var deeds: [ChatDeed] { chat?.actions ?? [] }

    /// The entries with a request that waits for the user, the newest first: nothing was said or done since.
    var open: [TalkEntry] {
        guard turns.allSatisfy(\.said.isEmpty) else { return [] }
        return entries.reversed().prefix { $0.kind != "user" && $0.kind != "action" }.filter { $0.request != nil }
    }

    public func isOpen(_ entry: TalkEntry) -> Bool {
        entry.request != nil && open.contains { $0.id == entry.id }
    }

    /// The request whose answer the next message is, before anything else can be done.
    public var forced: TalkRequest? { open.lazy.compactMap(\.request).first { $0.answer == "text" } }

    /// Says yes or no to what a persona asks.
    public func answer(_ entry: TalkEntry, _ yes: Bool) {
        guard let exchange = entry.exchange else { return }
        run { api, id in
            try await api.answer(id, exchange: exchange, accepted: yes)
            self.sound(.sent)
        }
    }

    /// Does the action a persona asks for.
    public func grant(_ request: TalkRequest) {
        guard let deed = deeds.first(where: { $0.id == request.action }) else {
            error = "This chat no longer has the action."
            return
        }
        begin(deed, request.values ?? [])
    }

    /// Does the action, or asks first for what goes into it.
    public func begin(_ deed: ChatDeed, _ proposed: [String] = []) {
        if deed.asked.isEmpty {
            perform(deed)
        } else {
            entered = deed.asked.indices.map { proposed.indices.contains($0) ? proposed[$0] : "" }
            asking = deed
        }
    }

    /// Does one of the actions, with what the user entered when it asks for something.
    public func perform(_ deed: ChatDeed, _ entered: [String] = []) {
        let values = entered.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
        guard values.count == deed.asked.count, !values.contains("") else { return }
        run { api, id in
            try await api.perform(id, Act(action: deed.id, argument: values.count == 1 ? values[0] : nil, arguments: values))
            self.sound(.sent)
        }
    }

    /// The emojis that are offered.
    public static let reactions = ["👍", "❤️", "😂", "😮", "😢", "😡", "🔥", "🎉"]

    /// Whether the entry can be tagged: a persona said it, and the medium of the chat has reactions.
    public func canReact(to entry: TalkEntry) -> Bool {
        chat?.reactions == true && entry.kind == "persona" && entry.exchange != nil
    }

    /// Tags what a persona said; nil takes the emoji back.
    public func react(to entry: TalkEntry, with emoji: String?) {
        guard let exchange = entry.exchange else { return }
        run { api, id in try await api.react(id, React(exchange: exchange, emoji: emoji)) }
    }

    /// Whether she can write it anew: it is the last thing that was said, and nobody answers.
    public func canRegenerate(_ entry: TalkEntry) -> Bool {
        guard !busy, entry.kind == "persona", entry.exchange != nil else { return false }
        return entries.last { ["user", "action", "persona"].contains($0.kind) }?.id == entry.id
    }

    /// Takes the last reply back, and she writes it anew.
    public func regenerate(_ entry: TalkEntry) {
        guard canRegenerate(entry), let exchange = entry.exchange else { return }
        run { api, id in try await api.regenerate(id, exchange: exchange) }
    }

    public func askRollBack(to exchange: String) {
        run { api, id in
            let count = try await api.after(id, exchange: exchange)
            if count == 0 {
                self.error = "Nothing comes after it."
            } else {
                self.asked = (exchange, count)
            }
        }
    }

    public func rollBack() {
        guard let asked else { return }
        self.asked = nil
        run { api, id in _ = try await api.rollBack(id, to: asked.exchange) }
    }

    private func sound(_ effect: Sounds.Effect) {
        if visible, !speaks { onSound(effect) }
    }

    private func show(_ error: any Error) {
        self.error = describe(error)
    }
}

extension ChatDeed {
    /// The names of what the user is asked for. A server that does not name them asks for one thing.
    var asked: [String] { arguments ?? (argument ? [""] : []) }
}

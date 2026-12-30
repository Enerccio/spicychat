import CryptoKit
import Foundation
import JoiKit
import SpicyPush
import Testing
@testable import SpicyApp

private func entry(_ id: String, _ kind: String = "persona", _ text: String = "Hi", exchange: String? = nil) -> TalkEntry {
    TalkEntry(id: id, exchange: exchange ?? id, kind: kind, text: text, images: [], files: [])
}

private func page(_ entries: [TalkEntry], more: Bool = false) -> TalkPage {
    TalkPage(chat: Chat(id: "c", kind: "private", title: "Mira", joi: "j", profile: Profile(id: "p", name: "Alex", preferred: true), members: [], images: true, video: false, busy: false),
             entries: entries, more: more)
}

@MainActor @Suite struct ChatModelTests {
    private let path = "chats/c/events"

    private func following(_ api: FakeAPI) async throws -> (ChatModel, Task<Void, Never>) {
        let model = ChatModel(id: "c", api: api)
        let task = Task { await model.follow() }
        try await until { model.online }
        return (model, task)
    }

    @Test func aReplyIsTypedAndThenStands() async throws {
        let api = FakeAPI(page([entry("a")]))
        let (model, task) = try await following(api)
        defer { task.cancel() }
        api.send(path, "typing", Typing(turn: "t", name: "Mira", said: entry("t", "user", "Hello")))
        try await until { model.turns.count == 1 }
        #expect(model.busy && model.turns[0].text.isEmpty && model.turns[0].said.map(\.text) == ["Hello"])
        api.send(path, "text", TalkText(turn: "t", delta: "The st"))
        api.send(path, "text", TalkText(turn: "t", delta: "orm"))
        try await until { model.turns.first?.text == "The storm" }
        api.send(path, "entries", TalkEntries(turn: "t", entries: [entry("b.user", "user", "Hello", exchange: "b"), entry("b")]))
        try await until { model.turns.isEmpty }
        #expect(model.entries.map(\.id) == ["a", "b.user", "b"])
        #expect(!model.busy)
    }

    @Test func whatIsSentAndWhatComesIsHeard() async throws {
        let api = FakeAPI(page([entry("a")]))
        let (model, task) = try await following(api)
        defer { task.cancel() }
        var heard: [Sounds.Effect] = []
        model.onSound = { heard.append($0) }
        api.send(path, "entries", TalkEntries(turn: nil, entries: [entry("b")]))
        try await until { model.entries.count == 2 }
        #expect(heard.isEmpty, "nobody looks at the chat")
        model.visible = true
        model.text = "Hello"
        await model.send()
        #expect(heard == [.sent])
        api.send(path, "entries", TalkEntries(turn: nil, entries: [entry("c.user", "user", "Hello", exchange: "c"), entry("c")]))
        try await until { model.entries.count == 4 }
        #expect(heard == [.sent, .received])
        api.send(path, "entries", TalkEntries(turn: nil, entries: [entry("c")]))
        api.send(path, "entries", TalkEntries(turn: nil, entries: [entry("d.user", "user", "Bye", exchange: "d")]))
        try await until { model.entries.count == 5 }
        #expect(heard == [.sent, .received], "not for what was there, nor for the user's own")
        model.speaks = true
        api.send(path, "entries", TalkEntries(turn: nil, entries: [entry("e")]))
        try await until { model.entries.count == 6 }
        #expect(heard == [.sent, .received])
    }

    @Test func theSoundsAreAChoice() {
        let defaults = UserDefaults(suiteName: "spicychat-test-" + UUID().uuidString)!
        let app = AppModel(defaults: defaults, store: MemoryCredentialStore())
        #expect(app.sounds)
        app.sounds = false
        #expect(!AppModel(defaults: defaults, store: MemoryCredentialStore()).sounds)
    }

    @Test func aTurnThatWasStoppedLeavesNothing() async throws {
        let api = FakeAPI(page([]))
        let (model, task) = try await following(api)
        defer { task.cancel() }
        api.send(path, "typing", Typing(turn: "t", name: "Mira"))
        api.send(path, "entries", TalkEntries(turn: "t", entries: []))
        api.send(path, "failed", TalkFailed(message: nil, text: "Hello"))
        try await until { model.text == "Hello" }
        #expect(model.turns.isEmpty && !model.busy && model.error == nil)
    }

    @Test func afterALostConnectionTheChatIsReadAnew() async throws {
        let api = FakeAPI(page([entry("a")]), page([entry("a"), entry("b")]))
        let (model, task) = try await following(api)
        defer { task.cancel() }
        api.cut(path)
        try await until { model.entries.count == 2 }
        #expect(api.calls.filter { $0 == "events \(path)" }.count == 2)
    }

    @Test func whatEndedWhileTheAppWasAwayIsNotShownAsGoingOn() async throws {
        let api = FakeAPI(page([entry("a")]), page([entry("a"), entry("b.user", "user", "Hello", exchange: "b"), entry("b")]))
        let (model, task) = try await following(api)
        api.send(path, "typing", Typing(turn: "t", name: "Mira", said: entry("t", "user", "Hello")))
        try await until { model.turns.count == 1 && model.busy }
        // the app goes to the background
        task.cancel()
        try await until { !model.online }
        #expect(model.turns.isEmpty && !model.busy)
        // and is back: she has answered meanwhile, and nothing more is told of that turn
        let again = Task { await model.follow() }
        defer { again.cancel() }
        try await until { model.online }
        #expect(model.entries.map(\.id) == ["a", "b.user", "b"])
        #expect(model.turns.isEmpty && !model.busy)
        // one that is under way is told of anew
        api.send(path, "busy", Busy(busy: true))
        api.send(path, "typing", Typing(turn: "u", name: "Mira", said: entry("u", "user", "And now?")))
        api.send(path, "text", TalkText(turn: "u", delta: "Now I"))
        try await until { model.turns.first?.text == "Now I" }
        #expect(model.turns.count == 1 && model.busy)
    }

    @Test func aReplyIsTaggedWhereTheMediumHasIt() async throws {
        var first = page([entry("a.user", "user", exchange: "a"), entry("a"), entry("b")])
        let api = FakeAPI(first)
        let (model, task) = try await following(api)
        defer { task.cancel() }
        #expect(!model.canReact(to: model.entries[1]))
        first.chat.reactions = true
        let other = FakeAPI(first)
        let (tagging, second) = try await following(other)
        defer { second.cancel() }
        #expect(tagging.canReact(to: tagging.entries[1]) && !tagging.canReact(to: tagging.entries[0]))
        tagging.react(to: tagging.entries[1], with: "🔥")
        tagging.react(to: tagging.entries[2], with: nil)
        try await until { other.calls.contains("react a 🔥") && other.calls.contains("react b -") }
        other.send(path, "reactions", TalkReactions(entry: "a", reactions: [TalkReaction(name: "Alex", emoji: "🔥", mine: true)]))
        try await until { tagging.entries[1].reactions?.first?.emoji == "🔥" }
        #expect(tagging.entries.map(\.id) == ["a.user", "a", "b"])
    }

    @Test func olderOnesComeBefore() async throws {
        let api = FakeAPI(page([entry("c.user", "user", exchange: "c"), entry("c")], more: true), page([entry("b")]))
        let (model, task) = try await following(api)
        defer { task.cancel() }
        await model.loadEarlier()
        #expect(model.entries.map(\.id) == ["b", "c.user", "c"])
        #expect(!model.more)
        #expect(api.calls.contains("entries c"))
    }

    @Test func whatCouldNotBeSentIsBackInTheField() async throws {
        let api = FakeAPI(page([]))
        let (model, task) = try await following(api)
        defer { task.cancel() }
        let file = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try Data("x".utf8).write(to: file)
        model.text = " Hello "
        model.attach(file, name: "notes.txt", image: false)
        api.failSay = ServerError(status: 409, code: "no_model", message: "She has no model")
        await model.send()
        #expect(model.text == "Hello" && model.attachments.count == 1 && model.error == "She has no model")
        api.failSay = nil
        await model.send()
        #expect(api.says == [Say(text: "Hello", images: [], files: ["file"])])
        #expect(api.calls.filter { $0 == "upload notes.txt" }.count == 1)
        #expect(model.text.isEmpty && model.attachments.isEmpty && !FileManager.default.fileExists(atPath: file.path))
    }

    @Test func anActionIsDoneAndWhatWasSaidMeanwhileStandsWithIt() async throws {
        var first = page([])
        first.chat.actions = [ChatDeed(id: "tip", name: "Tip", argument: true), ChatDeed(id: "wave", name: "Wave", argument: false),
                              ChatDeed(id: "gift", name: "Gift", argument: true, arguments: ["Amount", "Message"])]
        let api = FakeAPI(first)
        let (model, task) = try await following(api)
        defer { task.cancel() }
        #expect(model.deeds.map(\.name) == ["Tip", "Wave", "Gift"])
        model.perform(model.deeds[0], [" "])
        model.perform(model.deeds[0], [" 50 "])
        model.perform(model.deeds[1])
        model.perform(model.deeds[2], ["5", " "])
        model.perform(model.deeds[2], ["5", "For you"])
        try await until { api.calls.contains("act tip 50") && api.calls.contains("act wave ") && api.calls.contains("act gift 5|For you") }
        #expect(api.calls.filter { $0.hasPrefix("act tip") }.count == 1)
        #expect(api.calls.filter { $0.hasPrefix("act gift") }.count == 1)
        api.send(path, "typing", Typing(turn: "t", name: "Mira", said: entry("t", "user", "Hello")))
        try await until { model.turns.count == 1 }
        // the reply is dropped, and all of it asked anew
        api.send(path, "entries", TalkEntries(turn: "t", entries: []))
        api.send(path, "typing", Typing(turn: "u", name: "Mira", said: entry("u", "user", "Hello"), more: [entry("u.1", "action", "You sent 50 credits")]))
        try await until { model.turns.first?.said.map(\.kind) == ["user", "action"] }
        #expect(model.turns.count == 1 && model.entries.isEmpty && model.busy)
    }

    @Test func aRequestWaitsUntilSomethingIsSaid() throws {
        func asks(_ id: String, _ request: TalkRequest) -> TalkEntry {
            var asking = entry(id, "persona", "", exchange: id)
            asking.request = request
            return asking
        }
        let model = ChatModel(id: "c", api: FakeAPI())
        let cash = asks("e2", TalkRequest(text: "Send me 250$", answer: "action", action: "tip", actionName: "Tip", values: ["250"]))
        let truth = asks("e3", TalkRequest(text: "The truth", answer: "text", field: "Your answer"))
        func come(_ entries: [TalkEntry]) throws {
            model.take(ServerEvent(name: "entries", data: try JSONEncoder().encode(TalkEntries(turn: nil, entries: entries))))
        }
        try come([entry("e1", "user", "Hello"), cash])
        #expect(model.isOpen(cash))
        #expect(model.forced == nil)
        model.begin(ChatDeed(id: "tip", name: "Tip", argument: true, arguments: ["Amount", "Message"]), cash.request?.values ?? [])
        #expect(model.entered == ["250", ""])
        #expect(model.asking?.id == "tip")
        try come([truth])
        #expect(model.isOpen(cash) && model.isOpen(truth))
        #expect(model.forced?.field == "Your answer")
        try come([entry("e4", "user", "At home")])
        #expect(!model.isOpen(cash) && !model.isOpen(truth))
        #expect(model.forced == nil)
    }

    @Test func undoAndRollBack() async throws {
        let api = FakeAPI(page([entry("a")]))
        let (model, task) = try await following(api)
        defer { task.cancel() }
        model.undo()
        try await until { model.text == "my words" }
        model.askRollBack(to: "a")
        try await until { model.asked?.count == 2 }
        model.rollBack()
        try await until { api.calls.contains("rollback a") }
    }

    @Test func onlyTheLastReplyIsWrittenAnew() async throws {
        let api = FakeAPI(page([entry("a"), entry("b", "user", "Hello"), entry("c"), entry("d", "silent", "")]))
        let (model, task) = try await following(api)
        defer { task.cancel() }
        #expect(model.entries.map(model.canRegenerate) == [false, false, true, false])
        model.regenerate(model.entries[0])
        model.regenerate(model.entries[2])
        try await until { api.calls.contains("regenerate c") }
        #expect(!api.calls.contains("regenerate a"))
        api.send(path, "typing", Typing(turn: "t", name: "Mira"))
        try await until { model.busy }
        #expect(!model.canRegenerate(model.entries[2]))
    }

    @Test func onlyAPageInFrontIsRead() async throws {
        let api = FakeAPI(page([entry("a")]))
        let (model, task) = try await following(api)
        defer { task.cancel() }
        try await Task.sleep(for: .milliseconds(400))
        #expect(!api.calls.contains("seen"))
        model.visible = true
        model.seen()
        try await until { api.calls.contains("seen") }
    }
}

@MainActor @Suite struct BodyDirectorTests {
    @Test func aGestureGoesBackToWhatShePlayed() {
        var played: [String] = []
        let director = BodyDirector { played.append(($0 ?? "rest") + ($1 ? "" : "!")) }
        director.start(idle: ["idle"], talking: ["talk"], stance: nil)
        director.gesture("wave")
        director.talks()
        director.animationEnded()
        director.waits()
        #expect(played == ["idle", "wave!", "talk", "idle"])
        director.hold("sit")
        director.gesture("wave")
        director.talks()
        director.hold(nil)
        #expect(played == ["idle", "wave!", "talk", "idle", "sit", "talk"])
    }
}

@MainActor @Suite struct AppModelTests {
    @Test func aPairingLinkIsRead() {
        #expect(AppModel.pairing(from: URL(string: "spicychat://pair?server=http%3A%2F%2F192.168.1.2%3A8100&offer=ab-c_1")!)?.server.absoluteString == "http://192.168.1.2:8100")
        #expect(AppModel.pairing(from: URL(string: "joi://pair?server=http%3A%2F%2Fa&offer=x")!) == nil)
        #expect(AppModel.pairing(from: URL(string: "spicychat://pair?server=http%3A%2F%2Fa&offer=a%20b")!) == nil)
        #expect(AppModel.unencrypted(URL(string: "http://192.168.1.2")!) && !AppModel.unencrypted(URL(string: "http://127.0.0.1:8100")!))
    }

    @Test func aNotificationOpensItsChatOnceTheAppIsConnected() async throws {
        let defaults = UserDefaults(suiteName: "spicychat-test-" + UUID().uuidString)!
        let app = AppModel(defaults: defaults, store: MemoryCredentialStore())
        app.openChat("c")
        #expect(app.path.isEmpty)
        let api = FakeAPI(page([]))
        app.enter(api, api.overviewNow)
        #expect(app.path == [.chat("c")] && app.opened == "c")
        app.openChat("d")
        #expect(app.path == [.chat("d")])
    }

    @Test func unreadIsCountedThroughTheGroups() {
        let app = AppModel(defaults: UserDefaults(suiteName: "spicychat-test-" + UUID().uuidString)!, store: MemoryCredentialStore())
        app.enter(FakeAPI(page([])), Overview(groups: [GroupTile(id: "a", name: "A"), GroupTile(id: "b", name: "B", parent: "a")],
                                             personas: [PersonaTile(id: "m", joi: "j", name: "Mira", about: "", group: "b", unread: 2)],
                                             groupChats: [GroupChatTile(id: "g", name: "Storm", group: "a", members: [], unread: 1)], profiles: []))
        #expect(app.unread(in: "a") == 3 && app.unread(in: "b") == 2)
        #expect(app.groups(in: nil).map(\.id) == ["a"])
    }
}

@Suite struct VoiceTests {
    @Test func aVoiceMessageHasWordsToCopyAndALength() throws {
        let said = try JSONDecoder().decode([TalkFile].self, from: Data(#"[{"id":"a","name":"voice-1.mp3","image":false,"voice":"The lamp is lit."},{"id":"b","name":"b.txt"}]"#.utf8))
        #expect(said.map(\.voice) == ["The lamp is lit.", nil])
        let entry = TalkEntry(id: "m", kind: "persona", text: "", images: [], files: said)
        #expect(entry.words == "The lamp is lit.")
    }

    @MainActor @Test func playsPausesAndEnds() throws {
        // half a second of silence, 8 kHz, 8 bits
        func number(_ value: UInt32) -> Data { withUnsafeBytes(of: value.littleEndian) { Data($0) } }
        var wav = Data("RIFF".utf8) + number(4036) + Data("WAVEfmt ".utf8) + number(16)
        wav += Data([1, 0, 1, 0]) + number(8000) + number(8000) + Data([1, 0, 8, 0]) + Data("data".utf8) + number(4000)
        wav += Data(repeating: 128, count: 4000)
        #expect(VoicePlayer.duration(wav) == 0.5)
        #expect(VoicePlayer.duration(Data()) == nil)
        #expect(VoicePlayer.loudness(wav, bars: 4) == [0, 0, 0, 0] && VoicePlayer.loudness(Data(), bars: 4) == nil)
        // loud in the second quarter, half as loud in the last
        var said = wav
        for index in 1000..<2000 { said[44 + index] = index % 2 == 0 ? 228 : 28 }
        for index in 3000..<4000 { said[44 + index] = index % 2 == 0 ? 178 : 78 }
        let loud = VoicePlayer.loudness(said, bars: 4) ?? []
        #expect(loud.count == 4 && loud[0] < 0.01 && loud[1] == 1 && loud[2] < 0.01 && abs(loud[3] - 0.5) < 0.02)
        #expect(VoicePlayer.clock(75.4) == "1:15")
        let player = VoicePlayer()
        try player.toggle("a", wav)
        #expect(player.current == "a")
        player.seek("a", to: 0.25)
        #expect(player.position("a") > 0.2 && player.position("b") == 0)
        try player.toggle("b", wav)
        #expect(player.current == "b" && player.position("a") == 0)
        player.stop()
        #expect(player.current == nil && !player.playing)
    }
}

@Suite struct PushWordsTests {
    /// Sealed by the server (`PushCipher`), with the key 0, 1, 2, ... 31.
    @Test func opensWhatTheServerSealed() {
        let sealed = "e9Un0Iytbd45eH0gY2vbJlNnkk1av6HKN+5lIQzpnequJWy7ZlJu6km+qkeQRx89geVDp2i93WZNhXj3cD+39DtyN20ycm0mq3XbE00ygl7UFO/GBRA3ws1Rann5ypGuRPiCFM8V+HUz8JM="
        #expect(PushWords.open(sealed, key: Data(0..<32)) == PushWords(title: "Mira · Storm night", body: "Příliš žluťoučký \"kůň\" 🌩"))
    }

    @Test func onlyTheKeyOfThePhoneOpensThem() throws {
        let key = SymmetricKey(size: .bits256)
        let sealed = try AES.GCM.seal(Data(#"{"title":"Mira","body":"The storm is over."}"#.utf8), using: key).combined!.base64EncodedString()
        #expect(PushWords.open(sealed, key: key.withUnsafeBytes { Data($0) }) == PushWords(title: "Mira", body: "The storm is over."))
        #expect(PushWords.open(sealed, key: Data(repeating: 1, count: 32)) == nil)
        #expect(PushWords.open("nonsense", key: Data(repeating: 1, count: 32)) == nil)
    }
}

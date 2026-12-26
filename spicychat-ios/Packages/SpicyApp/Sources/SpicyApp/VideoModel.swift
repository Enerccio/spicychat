import Foundation
import JoiKit
import Observation

/// The video chat of a private chat: her body, what it does, and her voice. While `follow` runs, the server speaks her replies into it.
@MainActor @Observable
public final class VideoModel {
    public let avatar: AvatarModel
    /// She has a voice.
    public private(set) var aloud = false
    public private(set) var speaking = false
    public var muted = false {
        didSet { if muted { speech.stop() } }
    }

    @ObservationIgnored private let api: any SpicyAPI
    @ObservationIgnored private let chat: String
    @ObservationIgnored private let joi: String
    @ObservationIgnored private let speech = SpeechPlayer()
    @ObservationIgnored private var director: BodyDirector!
    @ObservationIgnored private var roles: JoiAnimations?
    @ObservationIgnored private var stance: String?

    public init(chat: String, joi: String, api: any SpicyAPI, page: URL?) {
        self.chat = chat
        self.joi = joi
        self.api = api
        avatar = AvatarModel(page: page)
        let bridge = avatar.bridge
        director = BodyDirector { [weak bridge] animation, loop in bridge?.play(animation, loop: loop) }
        bridge.onEnded = { [weak self] in self?.director.animationEnded() }
        bridge.onShown = { [weak self] in self?.begin() }
        speech.onQueued = { [weak bridge] number, chunk in bridge?.speech(number, chunk) }
        speech.onStarted = { [weak self, weak bridge] number in
            bridge?.speechStarted(number)
            self?.speaking = true
            self?.director.talks()
        }
        speech.onStopped = { [weak self, weak bridge] in
            bridge?.speechStopped()
            self?.speaking = false
            self?.director.waits()
        }
    }

    /// Shows her until the task is cancelled.
    public func follow() async {
        roles = try? await api.animations(joi: joi)
        avatar.load(from: api.bodies, joi: joi)
        await Live.run(api, "chats/\(chat)/video") {} event: { self.take($0) }
        speech.stop()
    }

    private func begin() {
        director.start(idle: roles?.idle ?? [], talking: roles?.talking ?? [], stance: held(stance))
    }

    /// The stance, when the body she is in has it.
    private func held(_ animation: String?) -> String? {
        animation.flatMap { avatar.bridge.has($0) ? $0 : nil }
    }

    func take(_ event: ServerEvent) {
        do {
            switch event.name {
            case "open":
                let open = try event.decode(VideoOpen.self)
                aloud = open.aloud
                stance = open.stance
                director.hold(held(stance))
            case "face":
                let face = try event.decode(VideoFace.self)
                avatar.bridge.setMood(face.expression == nil && face.eyes == nil ? nil : MoodState(mood: "face", expression: face.expression, weight: face.weight, eyes: face.eyes))
            case "express":
                let shown = try event.decode(VideoExpression.self)
                avatar.bridge.showExpression(ShowExpression(expression: shown.expression, weight: shown.weight, seconds: shown.seconds))
            case "animate":
                if let animation = try event.decode(VideoAnimation.self).animation, avatar.bridge.has(animation) { director.gesture(animation) }
            case "stance":
                stance = try event.decode(VideoAnimation.self).animation
                director.hold(held(stance))
            case "body":
                avatar.load(from: api.bodies, joi: joi)
            case "voice":
                let voice = try event.decode(VideoVoice.self)
                if !muted, let data = Data(base64Encoded: voice.data) { speech.enqueue(AudioChunk(index: 0, text: "", mimeType: voice.mimeType, data: data)) }
            default:
                break
            }
        } catch {
            NSLog("spicychat: the event %@ could not be read: %@", event.name, String(describing: error))
        }
    }

    /// She is quiet at once: the user talks, or stopped her.
    public func hush() {
        speech.stop()
    }
}

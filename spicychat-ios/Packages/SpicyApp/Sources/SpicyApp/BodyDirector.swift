import Foundation

/// What her body does as a video chat goes on, as the server's page does it: she waits (one of the idle animations, another each time),
/// speaks (one of the talking ones), makes a gesture of her choice once, or holds a stance in place of all of them.
@MainActor final class BodyDirector {
    /// Plays an animation, nil for her rest pose.
    private let play: (_ animation: String?, _ loop: Bool) -> Void
    private var idle: [String] = []
    private var talk: [String] = []
    private var stance: String?
    private(set) var talking = false
    private var gesturing = false
    private var current: String?
    private var lastIdle: String?
    private var lastTalking: String?

    init(play: @escaping (_ animation: String?, _ loop: Bool) -> Void) {
        self.play = play
    }

    func start(idle: [String], talking: [String], stance: String?) {
        self.idle = idle
        talk = talking
        self.stance = stance
        self.talking = false
        gesturing = false
        current = nil
        go(anew: true)
    }

    func talks() {
        guard !talking else { return }
        talking = true
        go(anew: false)
    }

    func waits() {
        guard talking else { return }
        talking = false
        go(anew: false)
    }

    func hold(_ animation: String?) {
        guard animation != stance else { return }
        stance = animation
        gesturing = false
        go(anew: true)
    }

    func gesture(_ animation: String) {
        guard stance == nil else { return }
        gesturing = true
        play(animation, false)
    }

    func animationEnded() {
        guard gesturing else { return }
        gesturing = false
        play(current, true)
    }

    private func go(anew: Bool) {
        let next: String?
        if let stance {
            next = stance
        } else if talking, !talk.isEmpty {
            next = Self.pick(talk, lastTalking)
            lastTalking = next
        } else if talking {
            // without one for it she goes on as she stands
            next = current
        } else {
            next = Self.pick(idle, lastIdle)
            lastIdle = next
        }
        let same = next == current
        current = next
        if !gesturing, anew || !same { play(next, true) }
    }

    private static func pick(_ animations: [String], _ last: String?) -> String? {
        animations.count < 2 ? animations.first : animations.filter { $0 != last }.randomElement()
    }
}

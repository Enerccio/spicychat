import AVFoundation
import Foundation
import Observation

/// Plays the voice messages of the personas, one at a time.
@MainActor @Observable final class VoicePlayer: NSObject, AVAudioPlayerDelegate {
    static let shared = VoicePlayer()

    /// The one that plays or is paused.
    private(set) var current: String?
    private(set) var playing = false
    private var player: AVAudioPlayer?

    /// Plays the message, pauses it, or goes on with it.
    func toggle(_ id: String, _ audio: Data) throws {
        if current == id, let player {
            if playing {
                player.pause()
                playing = false
                release()
            } else {
                start(player)
            }
            return
        }
        let next = try AVAudioPlayer(data: audio)
        next.delegate = self
        player?.stop()
        player = next
        current = id
        start(next)
    }

    func stop() {
        guard let player else { return }
        player.stop()
        forget()
    }

    /// How far the message is, in seconds.
    func position(_ id: String) -> TimeInterval {
        current == id ? player?.currentTime ?? 0 : 0
    }

    func seek(_ id: String, to seconds: TimeInterval) {
        if current == id { player?.currentTime = seconds }
    }

    static func duration(_ audio: Data) -> TimeInterval? {
        (try? AVAudioPlayer(data: audio))?.duration
    }

    /// How loud each part of the message is, from 0 to 1 for the loudest; nil when it is no audio.
    nonisolated static func loudness(_ audio: Data, bars: Int) -> [Float]? {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent("voice-" + UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: file) }
        guard (try? audio.write(to: file)) != nil, let sound = try? AVAudioFile(forReading: file), sound.length > 0,
              let piece = AVAudioPCMBuffer(pcmFormat: sound.processingFormat, frameCapacity: 16_384) else { return nil }
        var sums = [Float](repeating: 0, count: bars)
        var counts = [Float](repeating: 0, count: bars)
        var frame = 0
        while (try? sound.read(into: piece)) != nil, piece.frameLength > 0, let samples = piece.floatChannelData?[0] {
            for index in 0..<Int(piece.frameLength) {
                let bar = min(bars - 1, frame * bars / Int(sound.length))
                sums[bar] += samples[index] * samples[index]
                counts[bar] += 1
                frame += 1
            }
        }
        let parts = zip(sums, counts).map { $1 > 0 ? ($0 / $1).squareRoot() : 0 }
        let most = parts.max() ?? 0
        return parts.map { most > 0 ? $0 / most : 0 }
    }

    static func clock(_ seconds: TimeInterval) -> String {
        let whole = Int(max(0, seconds).rounded())
        return "\(whole / 60):" + String(format: "%02d", whole % 60)
    }

    private func start(_ player: AVAudioPlayer) {
        #if os(iOS)
        // heard also when the phone is silent: the user asked for it
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .spokenAudio)
        try? AVAudioSession.sharedInstance().setActive(true)
        #endif
        playing = player.play()
    }

    private func forget() {
        player = nil
        current = nil
        playing = false
        release()
    }

    /// Music of another app goes on.
    private func release() {
        #if os(iOS)
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        #endif
    }

    /// Called on a thread of AVFoundation's.
    nonisolated func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) {
        let ended = ObjectIdentifier(player)
        Task { @MainActor in
            if let now = self.player, ObjectIdentifier(now) == ended { self.forget() }
        }
    }
}

extension TalkEntry {
    /// What is written in it and said in its voice messages.
    var words: String {
        ([text] + files.compactMap(\.voice)).filter { !$0.isEmpty }.joined(separator: "\n")
    }
}

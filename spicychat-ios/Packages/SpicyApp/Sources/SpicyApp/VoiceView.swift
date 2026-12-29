#if os(iOS)
import SwiftUI

/// A voice message in a bubble: play and pause, how far it is, and the words when the user opens them.
struct VoiceView: View {
    let id: String
    let words: String
    let api: any SpicyAPI
    @State private var audio: Data?
    @State private var duration: TimeInterval = 0
    @State private var failed = false
    @State private var text = false
    private var player: VoicePlayer { .shared }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 10) {
                Button { play() } label: {
                    Image(systemName: failed ? "exclamationmark.arrow.circlepath" : playing ? "pause.circle.fill" : "play.circle.fill").font(.system(size: 34))
                }
                .disabled(audio == nil && !failed)
                .accessibilityLabel(failed ? "Load the voice message again" : playing ? "Pause" : "Play the voice message")
                TimelineView(.animation(minimumInterval: 0.1, paused: !playing)) { _ in
                    let position = player.position(id)
                    HStack(spacing: 8) {
                        Slider(value: Binding { min(position, duration) } set: { player.seek(id, to: $0) }, in: 0...max(duration, 0.1))
                            .disabled(player.current != id).accessibilityLabel("Position")
                        Text(VoicePlayer.clock(player.current == id ? position : duration)).font(.caption.monospacedDigit()).foregroundStyle(.secondary)
                    }
                }
            }
            .frame(width: 230)
            Button(text ? "Hide the text" : "Show as text") { text.toggle() }.font(.caption)
            if text { Text(words).textSelection(.enabled) }
        }
        .buttonStyle(.borderless)
        .task { await load() }
    }

    private var playing: Bool { player.current == id && player.playing }

    private func play() {
        guard let audio else {
            Task { await load() }
            return
        }
        do { try player.toggle(id, audio) } catch { failed = true }
    }

    private func load() async {
        guard audio == nil else { return }
        failed = false
        guard let data = try? await api.image(id), let seconds = VoicePlayer.duration(data) else {
            failed = !Task.isCancelled
            return
        }
        duration = seconds
        audio = data
    }
}
#endif

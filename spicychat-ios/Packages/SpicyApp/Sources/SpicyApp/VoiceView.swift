#if os(iOS)
import SwiftUI

/// A voice message in a bubble: a play button, the loudness of the message as bars that fill while it plays, and the words when the user opens them.
struct VoiceView: View {
    private static let bars = 32

    let id: String
    let words: String
    let api: any SpicyAPI
    @State private var loudness = [Float](repeating: 0, count: bars)
    @State private var audio: Data?
    @State private var duration: TimeInterval = 0
    @State private var failed = false
    @State private var text = false
    private var player: VoicePlayer { .shared }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 10) {
                Button { play() } label: {
                    Image(systemName: failed ? "arrow.clockwise" : playing ? "pause.fill" : "play.fill").font(.system(size: 20)).foregroundStyle(.white)
                        .frame(width: 46, height: 46).background(Color.accentColor, in: .circle)
                }
                .disabled(audio == nil && !failed)
                .accessibilityLabel(failed ? "Load the voice message again" : playing ? "Pause" : "Play the voice message")
                TimelineView(.animation(minimumInterval: 0.05, paused: !playing)) { _ in
                    let position = player.position(id)
                    HStack(spacing: 8) {
                        wave(position)
                        Text(VoicePlayer.clock(player.current == id ? position : duration)).font(.caption.monospacedDigit()).foregroundStyle(.secondary)
                    }
                }
            }
            .frame(width: 240)
            Button(text ? "Hide the text" : "Show as text") { text.toggle() }.font(.caption)
            if text { Text(words).textSelection(.enabled) }
        }
        .buttonStyle(.borderless)
        .task { await load() }
    }

    /// A tap goes to that place, and plays from there when it did not play yet. No drag: it would hold back the scrolling of the chat.
    private func wave(_ position: TimeInterval) -> some View {
        GeometryReader { space in
            HStack(spacing: 2) {
                ForEach(0..<Self.bars, id: \.self) { bar in
                    Capsule().fill(duration > 0 && Double(bar) < position / duration * Double(Self.bars) ? AnyShapeStyle(Color.accentColor) : AnyShapeStyle(.secondary.opacity(0.6)))
                        .frame(height: 4 + CGFloat(loudness[bar]) * (space.size.height - 4))
                }
            }
            .frame(maxHeight: .infinity)
            .contentShape(.rect)
            .onTapGesture { place in
                if player.current != id { play() }
                go(to: place.x / space.size.width)
            }
        }
        .frame(height: 36)
        .accessibilityElement().accessibilityLabel("Position").accessibilityValue(VoicePlayer.clock(position))
        .accessibilityAdjustableAction { player.seek(id, to: min(max(0, position + ($0 == .increment ? 2 : -2)), duration)) }
    }

    private func go(to share: CGFloat) {
        player.seek(id, to: min(max(0, share), 0.99) * duration)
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
        let bars = Self.bars
        if let known = await Task.detached(operation: { VoicePlayer.loudness(data, bars: bars) }).value { loudness = known }
    }
}
#endif

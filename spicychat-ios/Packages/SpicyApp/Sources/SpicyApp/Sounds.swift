import Foundation
#if os(iOS)
import AudioToolbox
#endif

/// The sounds of a chat that is in front: those of a messenger, which iOS has. They are silent when the phone is.
@MainActor enum Sounds {
    enum Effect {
        case sent, received
    }

    static let key = "spicychat.sounds"

    static func play(_ effect: Effect) {
        #if os(iOS)
        AudioServicesPlaySystemSound(effect == .sent ? 1004 : 1003)
        #endif
    }
}

import SpicyApp
import SwiftUI

@main
struct SpicyChatApp: App {
    @UIApplicationDelegateAdaptor private var delegate: AppDelegate

    var body: some Scene {
        WindowGroup { RootView(app: delegate.app) }
    }
}

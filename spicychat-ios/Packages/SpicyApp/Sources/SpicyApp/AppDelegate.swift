#if os(iOS)
import SwiftUI
import UserNotifications

/// What iOS tells the app about its notifications.
@MainActor public final class AppDelegate: NSObject, UIApplicationDelegate, @preconcurrency UNUserNotificationCenterDelegate {
    public let app = AppModel()

    public func application(_ application: UIApplication, didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        app.launch()
        return true
    }

    public func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken token: Data) {
        Task { await app.got(deviceToken: token) }
    }

    public func application(_ application: UIApplication, didFailToRegisterForRemoteNotificationsWithError error: any Error) {
        NSLog("spicychat: no token for notifications: %@", error.localizedDescription)
    }

    // iOS calls these on the main thread and stops the app when they are not completed there, as their async forms are not

    /// The app is in front: the chat that is open needs no banner.
    public func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification,
                                       withCompletionHandler done: @escaping (UNNotificationPresentationOptions) -> Void) {
        let chat = notification.request.content.userInfo["chat"] as? String
        done(chat != nil && chat == app.opened ? [] : [.banner, .list, .sound, .badge])
    }

    public func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse, withCompletionHandler done: @escaping () -> Void) {
        if let chat = response.notification.request.content.userInfo["chat"] as? String { app.openChat(chat) }
        done()
    }
}
#endif

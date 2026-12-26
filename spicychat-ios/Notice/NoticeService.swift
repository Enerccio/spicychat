import SpicyPush
import UserNotifications

/// Puts who wrote and the words into a push before iOS shows it: they come encrypted with a key only this phone has. Without the key the push stays as it came.
final class NoticeService: UNNotificationServiceExtension {
    override func didReceive(_ request: UNNotificationRequest, withContentHandler handler: @escaping (UNNotificationContent) -> Void) {
        guard let content = request.content.mutableCopy() as? UNMutableNotificationContent, let text = content.userInfo["text"] as? String,
              let key = PushKeyStore().load(), let words = PushWords.open(text, key: key) else {
            handler(request.content)
            return
        }
        content.title = words.title
        if !words.body.isEmpty { content.body = words.body }
        handler(content)
    }
}

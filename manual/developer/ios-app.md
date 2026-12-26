# The iOS app

`spicychat-ios` is a SwiftUI app for iPhone (iOS 17, Swift 6). It is a client of the [HTTP API](api.md) and keeps nothing but its pairing.

| Part | What it is |
|---|---|
| `joi-core/ios` (JoiKit) | shared by applications on the core: the core's protocol, pairing and refreshing of tokens, event streams, the body files and the view that draws them, the speech player, images made smaller |
| `joi-core/renderer` | the page that draws her body, shown in a web view |
| `Packages/SpicyApp`, target `SpicyApp` | the app: `SpicyAPI` and the generated `SpicyProtocol`, the models, the views, `BodyDirector` |
| `Packages/SpicyApp`, target `SpicyPush` | the key of the phone and the reading of a push, also used by the extension |
| `App`, `Notice` | the shell and the notification service extension |
| `project.yml` | the Xcode project as XcodeGen reads it; the `.xcodeproj` is not in Git |

- **`AppModel`** has the connection, the first page and the stream of news. A link `spicychat://pair?server=…&offer=…` starts the pairing.
- **`ChatModel`** has one open chat: it follows its stream and loads the lines that changed. **`VideoModel`** follows the video stream, loads the body and plays the speech.
- **Pushes:** the app makes a key, keeps it in the Keychain group it shares with the extension, and sends it with Apple's token. `NoticeService` puts name and words into the notification. When it cannot, "New message" stays.

## Build

Needs Xcode, XcodeGen and npm.

```sh
tools/build_ios.sh                                     # for the Simulator, prints the path of the .app
(cd spicychat-ios/Packages/SpicyApp && swift test)     # the tests, on the Mac
(cd joi-core/ios && swift test)
SPICYCHAT_IOS_TEAM=<team id> SPICYCHAT_IOS_DEVICE=<name or UDID> tools/build_ios.sh --device
```

`--device` signs, installs and starts the app on a phone. It has to be paired with the Mac, in developer mode. `--skip-page` leaves out building the page of her body.

## Try pushes

Pushes from Apple need a signed app, a phone and the key of the team. The Simulator shows a push from a file, but does not run the extension for it, so it shows "New message":

```sh
xcrun simctl push booted io.github.enerccio.spicychat push.apns
```

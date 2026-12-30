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
- **`ChatModel`** has one open chat: it follows its stream and loads the lines that changed. iOS ends the stream in the background: each new one reads the entries again and forgets who was writing, and the server tells of the replies that are still under way (`ChatService.unanswered`; one that is stored and only being spoken is not). **`VideoModel`** follows the video stream, loads the body and plays the speech.
- **`Sounds`** plays the system's sounds for a sent and a received message, when `AppModel.sounds` is on. `ChatModel.onSound` says when; a chat whose video chat is open (`speaks`) is silent.
- **`VoicePlayer`** plays the voice messages, one at a time, and has their loudness for the bars. **`VoiceView`** is one of them in a chat: a file of a message with `voice`, the words. It stops when the chat closes or a video chat opens.
- **`Clipboard`** finds the images and files among what was copied. Something with no file name that is not an image counts as words, which the text field pastes itself.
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

## TestFlight

```sh
tools/testflight_ios.sh                        # a signed .ipa in spicychat-ios/build/testflight/export, nothing is uploaded
tools/testflight_ios.sh --no-build --upload    # sends that build to App Store Connect
```

- **Signing** is automatic. Xcode has to be signed in to the Apple ID of the team; it registers the two identifiers (`io.github.enerccio.spicychat`, with pushes, and `io.github.enerccio.spicychat.notice`), makes the
  profiles and signs with the certificate Apple keeps for the team. With several teams in Xcode, `SPICYCHAT_IOS_TEAM` names one.
- **Version:** `MARKETING_VERSION` of `project.yml`. The build number is the date and a counter. An upload writes it to `CURRENT_PROJECT_VERSION`, to be committed.
- **Pushes** of such a build go through Apple's production server, those of `build_ios.sh --device` through the sandbox. The app tells the server which.
- **Once, by hand in App Store Connect:** the app with the first identifier, and in its TestFlight tab a group of internal testers with automatic distribution.
- `App/PrivacyInfo.xcprivacy` names the system calls Apple wants a reason for: only `UserDefaults`, for the app's settings. Another one of Apple's list has to be added there.

## Try pushes

Pushes from Apple need a signed app, a phone and the key of the team. The Simulator shows a push from a file, but does not run the extension for it, so it shows "New message":

```sh
xcrun simctl push booted io.github.enerccio.spicychat push.apns
```

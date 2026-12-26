// swift-tools-version: 6.0
import PackageDescription

// The code of the iOS app: the models and the SwiftUI views. The Xcode project is only a shell around `RootView`, so it builds and is tested on the Mac.
let package = Package(
    name: "SpicyApp",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [
        .library(name: "SpicyApp", targets: ["SpicyApp"]),
        // what the notification service extension needs, which has little memory
        .library(name: "SpicyPush", targets: ["SpicyPush"]),
    ],
    dependencies: [
        .package(name: "JoiKit", path: "../../../joi-core/ios"),
    ],
    targets: [
        .target(name: "SpicyPush"),
        .target(name: "SpicyApp", dependencies: ["SpicyPush", .product(name: "JoiKit", package: "JoiKit")]),
        .testTarget(name: "SpicyAppTests", dependencies: ["SpicyApp", "SpicyPush"]),
    ]
)

// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "PhoneGpsCore",
    platforms: [.iOS(.v16), .macOS(.v13)],
    products: [.library(name: "PhoneGpsCore", targets: ["PhoneGpsCore"])],
    targets: [
        .target(name: "PhoneGpsCore"),
        .testTarget(name: "PhoneGpsCoreTests", dependencies: ["PhoneGpsCore"])
    ]
)

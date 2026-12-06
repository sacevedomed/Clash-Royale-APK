// swift-tools-version:5.9
import PackageDescription

let package = Package(
    name: "RoyaleCore",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [
        .library(name: "RoyaleCore", targets: ["RoyaleCore"])
    ],
    targets: [
        .target(name: "RoyaleCore"),
        .testTarget(name: "RoyaleCoreTests", dependencies: ["RoyaleCore"])
    ]
)

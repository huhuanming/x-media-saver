// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "PlumeMac",
    platforms: [
        .macOS(.v13)
    ],
    products: [
        .library(name: "PlumeCore", targets: ["PlumeCore"]),
        .executable(name: "Plume", targets: ["PlumeApp"])
    ],
    targets: [
        .target(
            name: "PlumeCore",
            path: "Sources/PlumeCore"
        ),
        .executableTarget(
            name: "PlumeApp",
            dependencies: ["PlumeCore"],
            path: "Sources/PlumeApp"
        ),
        .testTarget(
            name: "PlumeCoreTests",
            dependencies: ["PlumeCore"],
            path: "Tests/PlumeCoreTests"
        )
    ]
)

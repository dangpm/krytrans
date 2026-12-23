// swift-tools-version: 6.0
import PackageDescription
let package = Package(
    name: "KryTrans",
    platforms: [.macOS("15.0")],
    targets: [.executableTarget(name: "KryTrans", path: "Sources/KryTrans")],
    swiftLanguageModes: [.v5]
)

// swift-tools-version:5.9
import PackageDescription

// The sources that lean on nothing of Expo, for their tests alone: the apps take the pod
let package = Package(
  name: "C975LFilm",
  platforms: [.iOS("16.4")],
  products: [.library(name: "C975LFilm", targets: ["C975LFilm"])],
  targets: [
    .target(name: "C975LFilm", path: "Sources"),
    .testTarget(name: "C975LFilmTests", dependencies: ["C975LFilm"], path: "Tests", resources: [.copy("tone.m4a")])
  ]
)

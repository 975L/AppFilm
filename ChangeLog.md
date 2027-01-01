# Changelog

## v1.0.7

CI action up to date

- CI action bumped: codeql-action v4.39.7 (01/01/2027)

## v1.0.6

License headers and dependencies up to date

- Development dependencies: security advisories fixed within their ranges (30/12/2026)
- License header on every source file, Kotlin and Swift included (30/12/2026)
- Dependencies: patched versions forced on those `npm audit` reported (30/12/2026)

## v1.0.5

CI no longer failing on an outage of Codacy

- CI: upload of the coverage to Codacy no longer blocking (26/12/2026)

## v1.0.4

Ways to support the package in the README

- README: star, issue and sponsor, as in the README of the bundles (25/12/2026)

## v1.0.3

Publication on npm once the CI of main is green

- Publication waiting for the CI of `main` on the same commit instead of testing on its own (25/12/2026)

## v1.0.2

Version of the Android module read in package.json, first version on npm

- Android module: version read in `package.json` instead of written a second time (25/12/2026)

## v1.0.1

Busy encoder waited for longer, first version on npm

- `film`: busy encoder waited for up to 60 seconds instead of 10, with an error of its own on iPhone when it takes too long (25/12/2026)
- Tests on the iPhone simulator started once it has finished booting (25/12/2026)

## v1.0.0

Films made on the phone by the c975L mobile apps

- `film`: MP4 as long as its music, each of its images drawn from a list of pictures, rectangles, circles, curves and texts (25/12/2026)
- `film`: encoding by the phone's own encoder, MediaCodec on Android and AVAssetWriter on iOS, the AAC music copied as it is (25/12/2026)
- `film`: music whose first packet stands before zero kept on Android (25/12/2026)
- `film`: progress told, film stopped on demand, no file left by a film stopped or failed (25/12/2026)
- `film`: width of a text in a font of the app or of the phone (25/12/2026)
- `testing`: stub of the phone writing films, to run an app's films with `node --test` (25/12/2026)
- Skill for the coding agents of the apps, shipped in the package and checked by a test (25/12/2026)
- Publication on npm once the tests on an emulator and a simulator have passed (25/12/2026)

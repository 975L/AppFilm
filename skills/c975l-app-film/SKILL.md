---
name: c975l-app-film
description: "Use this skill when making a video file on the phone in an Expo / React Native app that installs @c975l/app-film. Covers the drawings of each image, the music, the progress, the cancellation, the builds that cannot make a film, and the stub of the phone for the tests. Trigger on any import of @c975l/app-film, or before adding FFmpeg, a WebView or a server to make an MP4."
---

# c975L AppFilm

> An MP4 made by the phone itself, from images the app describes and a music it holds. The app keeps what its film shows, its music and its words.

**Package:** `@c975l/app-film`

**Key source paths** (relative to the root of the repository; the package ships them compiled, in `dist/`, with their types):
`src/film.ts`, `testing/index.ts`, `testing/stubs/expo.ts`; the native code is in `android/` and `ios/`

**Related documentation:** this package's `README.md` is the reference, with the values of each drawing.

**Related skills:** `c975l-app-core` in `@c975l/app-core`, for the test tools.

## Rules an agent must keep

- Ask `canFilm()` before offering a film: a build of the app older than the native module cannot make one, and `makeFilm()` throws there. An update over the air does not bring the module.
- Read the answer of `makeFilm()`: `true` for a film made, `false` for one stopped by its `signal`. A failure throws, and leaves no file either.
- Give a music kept under its extension, such as `music.m4a`: iOS reads none without it. The film lasts as long as the music, there is no other duration to give.
- Create the folder of `output` beforehand, and give files of the phone, never an address of the web.
- Keep both sides even once multiplied by `scale`: the encoder refuses odd ones.
- Keep `frame` fast and free of any effect: it is called for each image, thirty times a second of film. Read, load and measure beforehand, `textWidth()` included when it does not change.
- Write the drawings in their order, the background first: each covers the ones before.
- Write colours as `#RRGGBB`, and use `alpha` for the transparency.
- Make one film at a time, with the screen open: iOS stops the encoder of an app sent to the background. Tell the user to stay.

## Tests

- Spread `stubs` in the `installStubs()` of `@c975l/app-core/testing`, then play the phone with `film` and bring it back with `resetFilm()` before each test:

```ts
import { film, resetFilm } from "@c975l/app-film/testing/stubs/expo";
```

- Test each ending the app shows: made, stopped, failed, and the build that cannot (`film.installed` at `false`).
- The stub proves nothing about the encoding: play the film on a real Android phone and on an iPhone.

## Never do

- Edit `node_modules/@c975l/app-film/`: correct the package, publish it, then update the app.
- Name in the app's `package.json` a version npm does not serve yet.

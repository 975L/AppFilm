# AppFilm

[![GitHub](https://img.shields.io/github/license/975L/AppFilm)](https://github.com/975L/AppFilm/blob/main/LICENSE)
[![npm version](https://img.shields.io/npm/v/@c975l/app-film)](https://www.npmjs.com/package/@c975l/app-film)
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/975L/AppFilm/badge)](https://scorecard.dev/viewer/?uri=github.com/975L/AppFilm)
[![Codacy Grade](https://app.codacy.com/project/badge/Grade/0b5eb045d00f4944ba4d4cad66e3bbe4)](https://app.codacy.com/gh/975L/AppFilm/dashboard)
[![Codacy Coverage](https://app.codacy.com/project/badge/Coverage/0b5eb045d00f4944ba4d4cad66e3bbe4)](https://app.codacy.com/gh/975L/AppFilm/dashboard)

<p align="center"><img src="https://raw.githubusercontent.com/975L/AppFilm/main/.github/images/AppFilm.png" alt="AppFilm" width="640"></p>

**Films made on the phone by the c975L mobile apps, built with Expo and React Native.**

> **TL;DR** — AppFilm writes an MP4 from images your app describes and a music it holds. The images are drawn and encoded by the phone itself, MediaCodec on Android and AVAssetWriter on iOS: no server, no WebView, no FFmpeg. The app keeps what its film shows, its music and its words.

## What you get

- An MP4, H.264 and AAC, that any phone plays and shares
- Images described by your app: pictures, rectangles, circles, curves and texts
- A film as long as its music, copied without encoding it again
- Progress told, and a film stopped on demand
- No file left by a film stopped or failed
- A phone played by your tests, without a phone

## Quick start

```bash
npm install @c975l/app-film
```

Then follow the full [installation](#installation) section below.

## For AI agents

- **Skills**, read straight from `node_modules/@c975l/app-film/skills/` by a coding agent (see [AI agent skills](#ai-agent-skills)):
  - [c975l-app-film](skills/c975l-app-film/SKILL.md) — a film from its drawings to its file, as named in the sources, and the mistakes an agent makes about the build, the music and the screen kept open

## Reference

> **For developers** — `makeFilm()` takes the size, the music, the output and `frame`, which says what the image of a second shows. `canFilm()` says whether this build of the app holds the native module.

### Contents

- **Setup** — [modules](#modules) · [installation](#installation)
- **Using it** — [a film](#a-film) · [drawings](#drawings)
- **Quality** — [tests](#tests) · [AI agent skills](#ai-agent-skills) · [development](#development) · [license](#license)

> [!TIP]
> If this package **helps you save development time**:
>
> - [**star** it on GitHub](https://github.com/975L/AppFilm) — helps others find it
> - [**open an issue**](https://github.com/975L/AppFilm/issues/new) to share how you use it — genuinely useful feedback
>
> And if you'd like to support the work directly, the **Sponsor** button at the top of the GitHub page is there for that. Thank you!

---

## Modules

| Module | Role | Native module to install |
| --- | --- | --- |
| `@c975l/app-film/film` | A film from drawings and a music, the width of a text | its own, shipped in the package |
| `@c975l/app-film/testing` | Stub of the phone writing films, for `node --test` | none |

## Installation

```bash
npm install @c975l/app-film
```

The package holds a native module: the app has to be built again, an update over the air is not enough. A build made before it says so by `canFilm()`.

## A film

```ts
import { canFilm, makeFilm } from "@c975l/app-film/film";

const made = await makeFilm({
  width: 540,
  height: 960,
  scale: 2,
  bitrate: 3e6,
  music: "file:///…/music.m4a",
  output: "file:///…/film.mp4",
  frame: (second, duration) => [
    { type: "image", uri: "file:///…/background.png", x: 0, y: 0, width: 540, height: 960 },
    { type: "circle", x: 540 * (second / duration), y: 480, radius: 9, color: "#C0392B", stroke: { color: "#FFFFFF", width: 2 } },
    { type: "text", x: 270, y: 80, text: "My film", size: 24, weight: 600, color: "#222222", align: "center", maxWidth: 500 },
  ],
  onProgress: (share) => console.log(share),
  signal: controller.signal,
});
```

- `width` and `height` are the units of the drawings, `scale` the pixels of each: the film above is 1080 by 1920. Both sides in pixels must be even
- `rate` is the number of images a second, 30 by default
- `music` is an AAC file (`.m4a`), copied as it is. **The film lasts as long as it does**
- `music` and `output` are files of the phone, told by address or by path; the folder of `output` exists already
- `frame` says what the image of a second shows, drawn in order over white. It is called once for each image, in order
- `onProgress` tells the share done, from 0 to 1
- `signal` stops the film once `aborted`

`makeFilm()` answers `true`, or `false` when the signal stopped it, and throws when the phone cannot make the film. A film stopped or failed leaves no file. One film is made at a time, with the app on screen: the phone is kept awake meanwhile, and iOS stops the encoder of an app sent to the background.

### Drawings

| Type | Values |
| --- | --- |
| `image` | `uri`, `x`, `y`, `width`, `height` |
| `rect` | `x`, `y`, `width`, `height`, `color` |
| `circle` | `x`, `y`, `radius`, `color`, `stroke` |
| `curve` | `from`, `control`, `to`, `stroke` |
| `text` | `x`, `y`, `text`, `size`, `color`, `weight`, `font`, `align`, `maxWidth`, `stroke` |

- Colours are written `#RRGGBB`, and any drawing takes an `alpha` from 0 to 1
- `stroke` is `{ color, width }`; behind a text, it is its outline
- `y` of a text is the line it stands on, `align` is `left` or `center`, and `maxWidth` narrows a text too long
- `font` is the name of a font of the app, the phone's own without it

The music is a local AAC file kept under its extension, such as `music.m4a`: iOS reads none without it.

`textWidth(text, { size, weight, font })` measures a text beforehand, in the same units.

## Tests

Spread `stubs` in the `installStubs()` of [AppCore](https://github.com/975L/AppCore), in the file given to `--import`:

```ts
import { installStubs } from "@c975l/app-core/testing";
import { stubs } from "@c975l/app-film/testing";

installStubs({ ...stubs });
```

The stub stands for the `expo` module. A test then plays the phone:

```ts
import { film, resetFilm } from "@c975l/app-film/testing/stubs/expo";

film.duration = 30;
film.failing = "finish";
// … then film.images holds what each image shows, and film.steps what the phone was asked
```

## AI agent skills

The package ships a skill of its own, `skills/c975l-app-film/SKILL.md`, written for the coding agent of the app installing this package rather than for someone modifying it. Point your agent at it:

```text
node_modules/@c975l/app-film/skills/
```

Nothing is copied into your project: the file follows the package at each `npm update`. A user of Claude Code wanting it to load by itself symlinks it into their own skills directory:

```bash
ln -s ../../node_modules/@c975l/app-film/skills/c975l-app-film .claude/skills/c975l-app-film
```

`tests/skills.test.ts` keeps the file and this README honest: every module, export, function and path they quote is checked against the sources.

## Development

```bash
npm install
npm run qa
```

`qa` runs, in order, as GitHub does on each push:

| Script | Checks |
| --- | --- |
| `audit-deps` | Known vulnerabilities of the dependencies |
| `format` | Prettier; `format-fix` rewrites the files |
| `lint` | ESLint: Yoda conditions, complexity, length of the functions |
| `lint-types` | ESLint with the types: unsafe values, forgotten promises, conditions that never change |
| `types` | TypeScript, in strict mode |
| `coverage` | The tests, with their coverage thresholds |
| `build` | The compiled package, in `dist/` |
| `pack-check` | publint: the published archive and its exports |

The native code is tested by GitHub alone, which needs neither Android Studio nor Xcode here: a film is made then read again on an Android emulator and on an iPhone simulator, and the module is compiled in a throwaway app. The drawing and the encoding use nothing of Expo, so these tests run without it. A version is published on npm only once they have passed.

The package ships compiled JavaScript with its types, as Node does not run TypeScript from `node_modules`. To try a version in an app before it is published, run `npm pack`, then `npm install --no-save` with the archive in the app.

## License

[MIT](LICENSE)

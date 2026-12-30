/*
 * (c) 2026: 975L <contact@975l.com>
 * (c) 2026: Laurent Marquet <laurent.marquet@laposte.net>
 *
 * This source file is subject to the MIT license that is bundled
 * with this source code in the file LICENSE.
 */

import assert from "node:assert/strict";
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { test } from "node:test";
import { fileURLToPath } from "node:url";

import packageJson from "../package.json" with { type: "json" };
import { stubs } from "../testing/index.ts";

// Every module the package leans on has its stub, or an app's tests would load the native one
test("ships a stub for each peer dependency", () => {
  const files = readdirSync(new URL("../testing/stubs", import.meta.url)).map((file) => file.replace(".ts", ""));

  assert.deepEqual([...files].sort(), Object.keys(packageJson.peerDependencies).sort());
  assert.deepEqual(Object.keys(stubs).sort(), files.sort());
  Object.values(stubs).forEach((url) => assert.ok(existsSync(fileURLToPath(url)), url));
});

// A module imported without being declared would be missing in an app that does not have it by chance
test("declares every module it imports", () => {
  const folder = new URL("../src/", import.meta.url);
  const sources = readdirSync(folder).map((file) => readFileSync(new URL(file, folder), "utf8"));
  const imported = sources.flatMap((source) => [...source.matchAll(/(?:from |import\()"([^."][^"]*)"/g)].map((match) => match[1]));

  assert.deepEqual(
    [...new Set(imported)].filter((name) => !(name in packageJson.peerDependencies)),
    [],
  );
});

// What an app imports is what the build writes: the paths of the package lead to a source
test("exports paths that exist", () => {
  const root = new URL("../", import.meta.url);
  for (const target of Object.values(packageJson.exports).filter((path) => path.startsWith("./dist/"))) {
    const source = target.replace("./dist/", "").replace(/\*?\.js$/, target.includes("*") ? "" : ".ts");
    assert.ok(existsSync(new URL(source, root)), target);
  }
});

// A push writes the version in package.json alone: a copy of it elsewhere would stay behind
test("gives the Android module the version of the package", () => {
  const gradle = readFileSync(new URL("../android/build.gradle", import.meta.url), "utf8");

  assert.match(gradle, /^version = .*file\('\.\.\/package\.json'\)\)\.version$/m);
  assert.match(gradle, /versionName project\.version/);
});

// A name changed on one side alone would leave the app without its module, at run time only
test("names the native module alike everywhere", () => {
  const read = (path: string) => readFileSync(new URL(`../${path}`, import.meta.url), "utf8");
  const { apple, android } = JSON.parse(read("expo-module.config.json"));

  assert.match(read("src/film.ts"), /requireOptionalNativeModule<NativeFilm>\("C975LFilm"\)/);
  assert.match(read(`ios/${apple.modules[0]}.swift`), new RegExp(`class ${apple.modules[0]}: Module[^]*Name\\("C975LFilm"\\)`));
  assert.match(read(`android/src/main/java/${android.modules[0].replaceAll(".", "/")}.kt`), /Name\("C975LFilm"\)/);
});

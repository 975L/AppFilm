/*
 * (c) 2026: 975L <contact@975l.com>
 * (c) 2026: Laurent Marquet <laurent.marquet@laposte.net>
 *
 * This source file is subject to the MIT license that is bundled
 * with this source code in the file LICENSE.
 */

import assert from "node:assert/strict";
import { beforeEach, test } from "node:test";

import type { Film } from "../src/film.ts";
import { film, resetFilm } from "../testing/stubs/expo.ts";

const { canFilm, makeFilm, textWidth } = await import("../src/film.ts");

// A film of coloured images, whose rules a test changes
const order = (changes: Partial<Film> = {}): Film => ({
  width: 540,
  height: 960,
  scale: 2,
  bitrate: 3e6,
  music: "file:///music.m4a",
  output: "file:///film.mp4",
  frame: () => [{ type: "rect", x: 0, y: 0, width: 540, height: 960, color: "#FFFFFF" }],
  ...changes,
});

beforeEach(resetFilm);

test("makes as many images as the music lasts", async () => {
  film.duration = 1.55;
  const seconds: number[] = [];
  const frame: Film["frame"] = (second, duration) => {
    assert.equal(duration, 1.55);
    seconds.push(second);

    return [{ type: "circle", x: second, y: 1, radius: 2, color: "#000000" }];
  };

  assert.equal(await makeFilm(order({ frame })), true);
  assert.equal(film.images.length, 46);
  assert.deepEqual(film.images[45], [{ type: "circle", x: 1.5, y: 1, radius: 2, color: "#000000" }]);
  assert.equal(seconds[30], 1);
  assert.deepEqual(film.steps, ["start", "append", "append", "append", "append", "finish"]);
});

test("asks the phone for pixels", async () => {
  await makeFilm(order());

  assert.deepEqual(film.order, {
    width: 1080,
    height: 1920,
    scale: 2,
    rate: 30,
    bitrate: 3e6,
    music: "file:///music.m4a",
    output: "file:///film.mp4",
  });
});

test("tells the share done", async () => {
  const shares: number[] = [];
  await makeFilm(order({ onProgress: (share) => shares.push(share) }));

  assert.deepEqual(shares, [0, 0.5, 1]);
});

test("stops when asked, even on the last images", async () => {
  for (const stop of [0, 0.5]) {
    resetFilm();
    const signal = { aborted: false };
    const onProgress = (share: number) => {
      signal.aborted ||= stop === share;
    };

    assert.equal(await makeFilm(order({ signal, onProgress })), false);
    assert.equal(film.steps.at(-1), "cancel");
    assert.equal(film.steps.includes("finish"), false);
  }
});

test("leaves nothing behind a failure, whatever the step", async () => {
  for (const failing of ["start", "append", "finish"]) {
    resetFilm();
    film.failing = failing;

    await assert.rejects(makeFilm(order()), { message: `The phone failed to ${failing}` });
    assert.equal(film.steps.at(-1), "cancel");
  }
  resetFilm();
  await assert.rejects(
    makeFilm(
      order({
        frame: () => {
          throw new Error("No image");
        },
      }),
    ),
    { message: "No image" },
  );
  assert.equal(film.steps.at(-1), "cancel");
});

test("refuses a music too short for one image", async () => {
  film.duration = 0.01;

  await assert.rejects(makeFilm(order()), /too short/);
});

test("makes one film at a time, then another", async () => {
  const first = makeFilm(order());

  await assert.rejects(makeFilm(order()), /already/);
  assert.equal(await first, true);
  assert.equal(await makeFilm(order()), true);
});

test("measures a text", () => {
  assert.equal(textWidth("abcd", { size: 10 }), 20);
});

test("tells a build without the native module", async () => {
  assert.equal(canFilm(), true);
  film.installed = false;
  const old: typeof import("../src/film.ts") = await import(`../src/film.ts?${"old"}`);

  assert.equal(old.canFilm(), false);
  assert.throws(() => old.textWidth("a", { size: 10 }), /cannot make a film/);
  await assert.rejects(old.makeFilm(order()), /cannot make a film/);
});

/*
 * (c) 2026: 975L <contact@975l.com>
 * (c) 2026: Laurent Marquet <laurent.marquet@laposte.net>
 *
 * This source file is subject to the MIT license that is bundled
 * with this source code in the file LICENSE.
 */

type Order = { width: number; height: number; scale: number; rate: number; bitrate: number; music: string; output: string };

// The phone a test plays: the length of its music, the step that fails, whether the build holds the module, and what it was asked
export const film: {
  installed: boolean;
  duration: number;
  failing: string | null;
  order: Order | null;
  images: Record<string, unknown>[][];
  steps: string[];
} = {
  installed: true,
  duration: 1,
  failing: null,
  order: null,
  images: [],
  steps: [],
};

// Brings the phone back to its first state
export function resetFilm(): void {
  Object.assign(film, { installed: true, duration: 1, failing: null, order: null, images: [], steps: [] });
}

// Notes a step, or fails on the one the test chose
async function step(name: string): Promise<void> {
  film.steps.push(name);
  if (name === film.failing) {
    throw new Error(`The phone failed to ${name}`);
  }
}

const phone = {
  start: async (order: string) => {
    film.order = JSON.parse(order);
    film.images = [];
    await step("start");

    return film.duration;
  },
  append: async (images: string) => {
    await step("append");
    film.images.push(...JSON.parse(images));
  },
  finish: () => step("finish"),
  cancel: () => step("cancel"),
  // Every letter half as wide as the text is high
  textWidth: (text: string, size: number) => (text.length * size) / 2,
};

// Expo's own way to a native module, null for one the build does not hold
export function requireOptionalNativeModule(name: string): typeof phone | null {
  return "C975LFilm" === name && film.installed ? phone : null;
}

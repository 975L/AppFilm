/*
 * (c) 2026: 975L <contact@975l.com>
 * (c) 2026: Laurent Marquet <laurent.marquet@laposte.net>
 *
 * This source file is subject to the MIT license that is bundled
 * with this source code in the file LICENSE.
 */

import { requireOptionalNativeModule } from "expo";

export type Point = { x: number; y: number };

// What an image is made of, drawn in order: colours as #RRGGBB, sizes in the units of the film, "y" of a text being the line it stands on
export type Drawing = { alpha?: number } & (
  | { type: "image"; uri: string; x: number; y: number; width: number; height: number }
  | { type: "rect"; x: number; y: number; width: number; height: number; color: string }
  | { type: "circle"; x: number; y: number; radius: number; color: string; stroke?: Stroke }
  | { type: "curve"; from: Point; control: Point; to: Point; stroke: Stroke }
  | {
      type: "text";
      x: number;
      y: number;
      text: string;
      size: number;
      color: string;
      weight?: Weight;
      font?: string;
      align?: "left" | "center";
      maxWidth?: number;
      stroke?: Stroke;
    }
);
export type Stroke = { color: string; width: number };
export type Weight = 400 | 500 | 600 | 700;

// A film as long as its music: "width" by "height" units, each "scale" pixels wide, "frame" telling what the image of a second shows
export type Film = {
  width: number;
  height: number;
  scale?: number;
  rate?: number;
  bitrate: number;
  music: string;
  output: string;
  frame: (second: number, duration: number) => Drawing[];
  onProgress?: (share: number) => void;
  signal?: { readonly aborted: boolean };
};

// What the phone does, orders and images crossing as JSON
type NativeFilm = {
  start: (order: string) => Promise<number>;
  append: (images: string) => Promise<void>;
  finish: () => Promise<void>;
  cancel: () => Promise<void>;
  textWidth: (text: string, size: number, weight: number, font: string | null) => number;
};

// How many images cross at once, the app getting its turn in between
const batch = 15;

const native = requireOptionalNativeModule<NativeFilm>("C975LFilm");

let making = false;

// Whether this build of the app can make a film, false for one older than the native module
export function canFilm(): boolean {
  return null !== native;
}

// How wide a text is, in the units of its size
export function textWidth(text: string, { size, weight = 400, font }: { size: number; weight?: Weight; font?: string }): number {
  return known().textWidth(text, size, weight, font ?? null);
}

// Makes the film on the phone, one at a time, false when the signal stopped it; whatever stops it leaves no file
export async function makeFilm({
  width,
  height,
  scale = 1,
  rate = 30,
  bitrate,
  music,
  output,
  frame,
  onProgress,
  signal,
}: Film): Promise<boolean> {
  const phone = known();
  if (making) {
    throw new Error("A film is already being made");
  }
  making = true;
  try {
    const duration = await phone.start(
      JSON.stringify({ width: Math.round(width * scale), height: Math.round(height * scale), scale, rate, bitrate, music, output }),
    );
    const count = Math.floor(duration * rate);
    if (1 > count) {
      throw new Error("The music is too short for a film");
    }
    for (let done = 0; done < count; done += batch) {
      if (signal?.aborted) {
        await phone.cancel();

        return false;
      }
      onProgress?.(done / count);
      const images = Array.from({ length: Math.min(batch, count - done) }, (_, rank) => frame((done + rank) / rate, duration));
      await phone.append(JSON.stringify(images));
    }
    if (signal?.aborted) {
      await phone.cancel();

      return false;
    }
    await phone.finish();
    onProgress?.(1);

    return true;
  } catch (error) {
    // The first failure is the one to tell
    await phone.cancel().catch(() => {});
    throw error;
  } finally {
    making = false;
  }
}

// The native module, missing from a build older than it
function known(): NativeFilm {
  if (null === native) {
    throw new Error("This build of the app cannot make a film");
  }

  return native;
}

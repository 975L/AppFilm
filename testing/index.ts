// The stubs are read as sources in this repository, compiled once installed
const extension = import.meta.url.endsWith(".ts") ? "ts" : "js";

// The stub of the phone writing films, to spread in AppCore's installStubs() (module name => file URL)
export const stubs: Record<string, string> = {
  expo: new URL(`./stubs/expo.${extension}`, import.meta.url).href,
};

// @ts-check
// Shipped app version, shown in Settings -> About and in the update toast.
// Keep equal to the APP_VERSION copy in ../../sw.js (version-parity.test.js
// fails on drift) and bump both on every Pages deploy together with
// website/hugo.toml.
export const APP_VERSION = "6.4.0";

/**
 * Read the version out of a service worker's source text. The worker cannot
 * import ES modules, so it carries its own copy of the constant and this is
 * the one place that knows how to read it.
 * @param {string} source
 * @returns {string|null}
 */
export function parseSwVersion(source) {
  const match = /const APP_VERSION = "([^"]+)";/.exec(source);
  return match ? match[1] : null;
}

// @ts-check
/**
 * Parse JSON read from a file. Windows editors save UTF-8 with a byte order mark, which
 * JSON.parse rejects, so a leading one is dropped first. Mirrors `withoutByteOrderMark` in
 * Android's export/JsonText.kt.
 * @param {string} text
 * @returns {any}
 */
export function parseJsonText(text) {
  return JSON.parse(text.charCodeAt(0) === 0xfeff ? text.slice(1) : text);
}

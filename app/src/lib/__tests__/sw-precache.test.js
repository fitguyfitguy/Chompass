// Offline-shell proof (product-review A13): every module the app loads
// statically must be precached by sw.js, or an offline reload fails the module
// graph and shows the generic load-failed screen.
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join, relative, resolve, sep } from "node:path";

const APP_ROOT = fileURLToPath(new URL("../../../", import.meta.url));
const SW_PATH = join(APP_ROOT, "sw.js");

function shellAssets() {
  // Strip line comments first: the array carries prose that could contain
  // quotes, and only real entries are double-quoted strings.
  const source = readFileSync(SW_PATH, "utf8").replace(/^\s*\/\/.*$/gm, "");
  const block = source.match(/const SHELL_ASSETS = \[([\s\S]*?)\];/);
  assert.ok(block, "sw.js declares a SHELL_ASSETS array");
  return new Set([...block[1].matchAll(/"([^"]+)"/g)].map((m) => m[1]));
}

// Static imports only: `import x from "./y.js"`, `import "./y.js"`, and
// `export ... from "./y.js"`. Dynamic `import("./y.js")` is deliberately not
// matched (it is fetched on demand and runtime-cached).
const STATIC_IMPORT = /(?:from|import)\s+["'](\.\.?\/[^"']+)["']/g;

function toShellKey(absPath) {
  return "./" + relative(APP_ROOT, absPath).split(sep).join("/");
}

function walkStaticImports(entryAbs) {
  const seen = new Set();
  const queue = [entryAbs];
  while (queue.length > 0) {
    const file = queue.pop();
    if (seen.has(file)) continue;
    seen.add(file);
    const source = readFileSync(file, "utf8");
    for (const match of source.matchAll(STATIC_IMPORT)) {
      const spec = match[1];
      if (!spec.endsWith(".js")) continue;
      queue.push(resolve(dirname(file), spec));
    }
  }
  return seen;
}

test("everyStaticallyImportedModuleIsPrecached", () => {
  const assets = shellAssets();
  // Walk from the entry point and from every precached module: a module that
  // is itself precached must not pull in an uncached dependency.
  const entries = [
    join(APP_ROOT, "src", "app.js"),
    ...[...assets].filter((key) => key.endsWith(".js")).map((key) => join(APP_ROOT, key)),
  ];
  const reachable = new Set();
  for (const entry of entries) {
    for (const file of walkStaticImports(entry)) reachable.add(file);
  }
  const missing = [...reachable]
    .map(toShellKey)
    .filter((key) => !assets.has(key))
    .sort();
  assert.deepEqual(missing, [], "modules missing from SHELL_ASSETS");
});

test("everyPrecachedScriptExists", () => {
  const missing = [...shellAssets()]
    .filter((key) => key.endsWith(".js"))
    .filter((key) => {
      try {
        readFileSync(join(APP_ROOT, key));
        return false;
      } catch {
        return true;
      }
    })
    .sort();
  assert.deepEqual(missing, [], "SHELL_ASSETS entries with no file on disk");
});

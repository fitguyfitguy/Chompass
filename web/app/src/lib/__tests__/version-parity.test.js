import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const sw = readFileSync(new URL("../../../sw.js", import.meta.url), "utf8");

test("shellCache_nameIsVersioned", () => {
  assert.match(sw, /const CACHE_NAME = "chompass-shell-v\d+";/);
});

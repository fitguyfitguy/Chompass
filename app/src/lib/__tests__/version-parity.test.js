import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { APP_VERSION } from "../version.js";

const sw = readFileSync(new URL("../../../sw.js", import.meta.url), "utf8");

test("appVersion_matchesServiceWorkerCopy", () => {
  const match = sw.match(/const APP_VERSION = "([^"]+)";/);
  assert.ok(match);
  assert.equal(match[1], APP_VERSION);
});

test("shellCache_nameIsVersioned", () => {
  assert.match(sw, /const CACHE_NAME = "chompass-shell-v\d+";/);
});

import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { APP_VERSION, parseSwVersion } from "../version.js";

const sw = readFileSync(new URL("../../../sw.js", import.meta.url), "utf8");

test("parseSwVersion_readsTheWorkerConstant", () => {
  assert.equal(parseSwVersion('const CACHE_NAME = "chompass-shell-v9";\nconst APP_VERSION = "6.3.2";'), "6.3.2");
});

test("parseSwVersion_returnsNullWhenAbsent", () => {
  assert.equal(parseSwVersion('const CACHE_NAME = "chompass-shell-v9";'), null);
});

test("parseSwVersion_readsTheShippedWorker", () => {
  assert.equal(parseSwVersion(sw), APP_VERSION);
});

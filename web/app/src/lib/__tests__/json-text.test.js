// @ts-check
import test from "node:test";
import assert from "node:assert/strict";
import { parseJsonText } from "../json-text.js";

test("parseJsonText drops a leading byte order mark", () => {
  assert.deepEqual(parseJsonText('\uFEFF{"export":{"app":"Chompass"}}'), { export: { app: "Chompass" } });
});

test("parseJsonText leaves the rest to JSON.parse", () => {
  assert.deepEqual(parseJsonText('{"calories":500.0}'), { calories: 500 });
  assert.throws(() => parseJsonText("\uFEFF{not json"), SyntaxError);
});

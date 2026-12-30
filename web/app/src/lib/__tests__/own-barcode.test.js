// @ts-check
// Codeberg #237: a scan opens the user's own food for that code.
import { test } from "node:test";
import assert from "node:assert/strict";
import { outdatedBarcodeRows, ownFoodFrom, toPrefill } from "../saved-meals.js";
import { sameProductCode } from "../chompass-core/barcode-code.js";
import { foodEntryFromSyncWire, foodEntryToSyncWire, keepLocalBarcode } from "../chompass-core/sync-format.js";

const CODE = "4006381333931";

/** @returns {any} */
const food = (/** @type {string} */ name, /** @type {Record<string, any>} */ extra = {}) => ({
  id: name + (extra.date ?? ""),
  name,
  calories: 100,
  date: "2026-08-01",
  time: "12:00",
  barcode: CODE,
  ...extra,
});

test("the newest food tied to the code is opened", () => {
  const rows = [food("Old rice"), food("Rice", { date: "2026-08-02" }), food("Soup", { date: "2026-08-03", barcode: null })];
  assert.equal(ownFoodFrom(rows, [], CODE)?.name, "Rice");
  assert.equal(ownFoodFrom(rows, [], "96385074"), null);
});

test("a favorite of the food supplies the serving", () => {
  const own = ownFoodFrom([food("Rice", { calories: 300 })], [food("rice ", { calories: 120, barcode: null })], CODE);
  assert.equal(own?.calories, 120);
  assert.equal(own?.barcode, CODE);
});

test("a database product is not an own food", () => {
  const product = food("Bar", { barcode: null, productMetadata: { barcode: CODE } });
  assert.equal(ownFoodFrom([product], [], CODE), null);
});

test("reviewing the food again keeps the code", () => {
  assert.equal(toPrefill(food("Rice")).barcode, CODE);
});

test("a new code replaces the old one and leaves the food that had it", () => {
  const rows = [food("Rice"), food("rice", { barcode: "96385074" }), food("Beans", { barcode: "96385074" }), food("Soup", { barcode: null })];
  const names = (/** @type {any[]} */ list) => list.map((r) => `${r.name} ${r.barcode}`);
  assert.deepEqual(names(outdatedBarcodeRows(rows, ["rice"], "96385074")), [`Rice ${CODE}`, "Beans 96385074"]);
  assert.deepEqual(names(outdatedBarcodeRows(rows, ["rice"], null)), [`Rice ${CODE}`, "rice 96385074"]);
});

test("UPC-A and its EAN-13 form are one product", () => {
  assert.ok(sameProductCode("036000291452", "0036000291452"));
  assert.ok(!sameProductCode("036000291452", CODE));
  assert.ok(!sameProductCode("", ""));
});

test("sync tells a missing code from a removed one", () => {
  const wire = foodEntryToSyncWire(food("Rice"), "2026-08-01T12:00:00Z");
  assert.equal(foodEntryFromSyncWire(wire).barcode, CODE);
  const { barcode: _dropped, ...oldWire } = wire;
  assert.equal(keepLocalBarcode(foodEntryFromSyncWire(oldWire), food("Rice")).barcode, CODE);
  assert.equal(keepLocalBarcode(foodEntryFromSyncWire({ ...wire, barcode: null }), food("Rice")).barcode, null);
});

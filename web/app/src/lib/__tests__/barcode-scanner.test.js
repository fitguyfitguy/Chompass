// @ts-check
import { test } from "node:test";
import assert from "node:assert/strict";

// The component module defines its custom element at import time; node tests
// run without a DOM, so stub the two globals it touches and exercise the pure
// not-found status builder (the anchor assembly in renderNotFoundStatus is
// six lines of DOM on top of this data).
globalThis.HTMLElement = class HTMLElement {};
globalThis.customElements = { define() {} };

const { barcodePrefill, notFoundStatus, ownFoodHash } = await import("../../components/barcode-scanner.js");

test("notFoundStatus_linksThePinnedOffAddForm", () => {
  const nf = notFoundStatus("4999999999996");
  assert.equal(
    nf.linkHref,
    "https://world.openfoodfacts.org/cgi/product.pl?code=4999999999996"
  );
  assert.equal(nf.linkText, "Add to Open Food Facts");
  assert.ok(nf.text.includes("No product found for 4999999999996"));
});

test("notFoundStatus_encodesUntrustedDecodedText", () => {
  const nf = notFoundStatus('12"&/<script>');
  assert.equal(
    nf.linkHref,
    "https://world.openfoodfacts.org/cgi/product.pl?code=12%22%26%2F%3Cscript%3E"
  );
});

test("notFoundStatus_manualEntryKeepsTheCode", () => {
  assert.equal(notFoundStatus("4006381333931", "2026-08-01").manualHref, "#/entry/new?date=2026-08-01&barcode=4006381333931");
  assert.equal(notFoundStatus("junk", "2026-08-01").manualHref, "#/entry/new?date=2026-08-01");
});

test("ownFoodHash_survivesSpecialCharacters", () => {
  const params = new URLSearchParams(ownFoodHash("2026-08-01", { name: "50% & more" }).split("?")[1]);
  assert.equal(JSON.parse(params.get("prefill") ?? "").name, "50% & more");
  assert.equal(params.get("fromSaved"), "1");
});

test("barcodePrefill_leavesTheMealSlotToTheReview", () => {
  const prefill = barcodePrefill({ name: "Oat drink", calories: 130, mealType: "snack" });
  assert.deepEqual(prefill, { name: "Oat drink", calories: 130, source: "barcode" });
});

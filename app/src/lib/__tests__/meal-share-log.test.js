// @ts-check
import { test } from "node:test";
import assert from "node:assert/strict";

// The component module defines its custom element at import time; node tests
// run without a DOM, so stub the globals it touches and exercise the pure
// meal-share → FoodEntry mapping.
globalThis.HTMLElement = class HTMLElement {};
globalThis.customElements = { define() {} };

const { mealShareToFoodEntry } = await import("../../components/add-meal-view.js");

const appPrefs = {};

test("mealShareToFoodEntry_keepsServingUnitsAndConstituents", () => {
  const m = {
    name: "Oats",
    calories: 350,
    proteinG: 12,
    carbsG: 60,
    fatG: 6,
    quantityG: 80,
    mealType: "breakfast",
    note: "with milk",
    servingUnitOptions: [{ unit: "bowl", gramsPerUnit: 80, quantity: 1 }],
    selectedServingUnit: "bowl",
    selectedServingQuantity: 1,
    constituents: [
      { name: "Oats", calories: 300, proteinG: 10, carbsG: 54, fatG: 5, servingSizeGrams: 80 },
    ],
  };
  const entry = mealShareToFoodEntry(m, appPrefs, "2026-12-12", "08:15");
  assert.deepEqual(entry.servingUnitOptions, m.servingUnitOptions);
  assert.equal(entry.selectedServingUnit, "bowl");
  assert.equal(entry.selectedServingQuantity, 1);
  assert.deepEqual(entry.constituents, m.constituents);
  assert.equal(entry.date, "2026-12-12");
  assert.equal(entry.time, "08:15");
  assert.equal(entry.mealType, "breakfast");
  assert.equal(entry.source, "manual");
  assert.equal(entry.note, "with milk");
});

test("mealShareToFoodEntry_absentServingFieldsBecomeNull", () => {
  const m = { name: "Apple", calories: 95, proteinG: 0, carbsG: 25, fatG: 0, mealType: "snack" };
  const entry = mealShareToFoodEntry(m, appPrefs, "2026-12-12", "10:00");
  assert.equal(entry.servingUnitOptions, null);
  assert.equal(entry.selectedServingUnit, null);
  assert.equal(entry.selectedServingQuantity, null);
  assert.equal(entry.constituents, null);
});

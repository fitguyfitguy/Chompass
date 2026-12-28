// @ts-check
import { test } from "node:test";
import assert from "node:assert/strict";
import { hasUsableEnergy } from "../ai/food-analyze.js";

// Same cases as Android FoodJsonParserTest.
test("a reply without usable calories is rejected", () => {
  assert.equal(hasUsableEnergy({ proteinG: 5, carbsG: 27, fatG: 3 }), false);
  assert.equal(hasUsableEnergy({ calories: null, proteinG: 5 }), false);
  assert.equal(hasUsableEnergy({ calories: "150 kcal", proteinG: 5 }), false);
  assert.equal(hasUsableEnergy({ calories: 150 }), false);
});

test("an explicit zero and a single missing macro are accepted", () => {
  assert.equal(hasUsableEnergy({ calories: 0 }), true);
  assert.equal(hasUsableEnergy({ calories: "150", proteinG: 5, carbsG: 27 }), true);
});

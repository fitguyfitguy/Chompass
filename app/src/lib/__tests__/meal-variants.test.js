// @ts-check
import { test } from "node:test";
import assert from "node:assert/strict";
import { foodAsConstituent, freeVariantName, mealFamilyKey, mixChanged, splitMealName, toppingSuggestions, variantName } from "../meal-variants.js";
import { recipeAsFood } from "../recipes.js";

/** @returns {any} */
const row = (name, calories = 100, grams = 50) => ({
  name, calories, proteinG: 1, carbsG: 2, fatG: 3, servingSizeGrams: grams, servingUnitOptions: [],
});
/** @returns {any} */
const entry = (name, date, rows, time = "08:00") => ({ name, date, time, constituents: rows });
const withToppings = (base, toppings) => `${base} with ${toppings}`;

test("mealFamilyKey_isConservative", () => {
  assert.equal(mealFamilyKey("Porridge with berries"), "porridge");
  assert.equal(mealFamilyKey(" PORRIDGE mit Honig und Banane"), "porridge");
  assert.equal(mealFamilyKey("Porridge bread"), "porridge bread");
  assert.equal(mealFamilyKey("Chocolate porridge"), "chocolate porridge");
  assert.equal(mealFamilyKey("With love"), "with love");
  assert.deepEqual(splitMealName("Oats with nuts, honey and milk").toppings, ["nuts", "honey", "milk"]);
});

test("toppingSuggestions_rankByFrequencyThenRecency_withLastUsedValues", () => {
  const history = [
    entry("Porridge with banana", "2026-12-03", [row("Oats"), row("banana", 90, 100)]),
    entry("Porridge", "2026-12-10", [row("Oats"), row("Banana", 105, 120)]),
    entry("Porridge mit Honig", "2026-12-05", [row("Oats"), row("Honey", 60, 0)]),
    entry("Porridge with nuts", "2026-12-06", [row("Oats"), row("Nuts")]),
    entry("Porridge bread", "2026-12-07", [row("Butter")]),
  ];
  const out = toppingSuggestions(history, { name: "Porridge with berries", constituents: [row("oats"), row("Berries")] });
  assert.deepEqual(out.map((r) => r.name), ["Banana", "Nuts", "Honey"]);
  assert.equal(out[0].calories, 105);
  assert.equal(out[0].servingSizeGrams, 120);
  assert.equal(out[2].servingSizeGrams, 0);
});

test("toppingSuggestions_countAnIngredientOncePerEntry_andSkipTheBaseRow", () => {
  const history = [
    entry("Porridge with a", "2026-12-01", [row("Porridge"), row("A"), row("A"), row("A")]),
    entry("Porridge with b", "2026-12-02", [row("Porridge"), row("B")]),
    entry("Porridge with b", "2026-12-03", [row("B")]),
  ];
  assert.deepEqual(toppingSuggestions(history, { name: "Porridge" }).map((r) => r.name), ["B", "A"]);
  assert.deepEqual(toppingSuggestions(history, { name: "Porridge" }, 1).map((r) => r.name), ["B"]);
});

test("variantName_isBasePlusToppings", () => {
  const berries = { name: "Porridge with berries, honey", constituents: [row("Oats"), row("Mixed berries"), row("Honey")] };
  assert.equal(variantName(berries, berries.constituents, withToppings), "Porridge with berries, honey");
  assert.equal(variantName(berries, [row("Oats"), row("Honey"), row("Banana")], withToppings), "Porridge with honey, Banana");
  assert.equal(variantName(berries, [row("Oats")], withToppings), "Porridge");
  const plain = { name: "Porridge", constituents: [] };
  assert.equal(variantName(plain, [row("Porridge"), row("Banana")], withToppings), "Porridge with Banana");
  const german = { name: "Porridge mit Beeren", constituents: [row("Beeren")] };
  assert.equal(variantName(german, [row("Banane")], withToppings), "Porridge mit Banane");
});

test("foodAsConstituent_copiesAndKeepsUnknownWeight", () => {
  const units = [{ unit: "piece", gramsPerUnit: 120, quantity: 1 }];
  const out = foodAsConstituent({ name: " Banana ", calories: 104.6, proteinG: 1, carbsG: 27, fatG: 0, quantityG: null, fiberG: 3, servingUnitOptions: units });
  assert.equal(out.name, "Banana");
  assert.equal(out.calories, 105);
  assert.equal(out.servingSizeGrams, 0);
  assert.equal(out.fiberG, 3);
  assert.notEqual(out.servingUnitOptions?.[0], units[0]);
});

test("recipeAsFood_turnsIngredientsIntoABreakdown", () => {
  /** @type {any} */
  const recipe = {
    id: "r", name: "Bowl", mealType: "lunch", createdAt: "",
    ingredients: [
      { id: "1", name: "Rice", baseCalories: 100, baseProteinG: 2, baseCarbsG: 20, baseFatG: 1, quantityScale: 2, baseQuantityG: 80, baseMicros: { fiberG: 1 } },
      { id: "2", name: "Egg", baseCalories: 70, baseProteinG: 6, baseCarbsG: 0, baseFatG: 5, baseQuantityG: 50 },
    ],
  };
  const food = /** @type {any} */ (recipeAsFood(recipe));
  assert.equal(food.calories, 270);
  assert.equal(food.quantityG, 210);
  assert.equal(food.fiberG, 2);
  assert.equal(food.microsCompositionSignature, "egg@238|rice@762");
  assert.deepEqual(food.constituents.map((c) => [c.name, c.servingSizeGrams]), [["Rice", 160], ["Egg", 50]]);
  recipe.ingredients[1].baseQuantityG = null;
  assert.equal(/** @type {any} */ (recipeAsFood(recipe)).quantityG, null);
});

test("every catalog's variant name splits back into base and topping", async () => {
  const { readdirSync } = await import("node:fs");
  const dir = new URL("../i18n/catalogs/", import.meta.url);
  let checked = 0;
  for (const file of readdirSync(dir).filter((f) => f.endsWith(".js"))) {
    const mod = await import(new URL(file, dir).href);
    const catalog = mod.default ?? Object.values(mod)[0];
    const pattern = catalog["entry.variant.name"];
    if (!pattern) continue;
    checked += 1;
    const name = pattern.replace("{base}", "Porridge").replace("{toppings}", "Banana");
    const { base, toppings } = splitMealName(name);
    assert.deepEqual([file, base, toppings], [file, "Porridge", ["Banana"]]);
  }
  assert.ok(checked >= 2);
});

test("copySuffix_keepsTheFamily", () => {
  assert.equal(mealFamilyKey("Porridge (2)"), "porridge");
  assert.deepEqual(splitMealName("Porridge with berries (3)").toppings, ["berries"]);
  const second = { name: "Porridge (2)", constituents: [row("Oats")] };
  assert.equal(variantName(second, [row("Oats"), row("Banana")], withToppings), "Porridge with Banana");
  assert.equal(variantName(second, second.constituents, withToppings), "Porridge (2)");
  const history = [entry("Porridge (2) with nuts", "2026-12-02", [row("Porridge (2)"), row("Nuts")])];
  assert.deepEqual(toppingSuggestions(history, { name: "Porridge" }).map((r) => r.name), ["Nuts"]);
});

test("freeVariantName_numbersATakenName", () => {
  const original = { name: "Porridge", constituents: [row("Oats"), row("Milk")] };
  const rows = [row("Oats")];
  const saved = [original, entry("Porridge (2)", "2026-12-01", [row("Oats"), row("Nuts")])];
  assert.equal(freeVariantName("Porridge", original, original.constituents, saved), "Porridge");
  assert.equal(freeVariantName(" ", original, rows, []), "Porridge (2)");
  assert.equal(freeVariantName("PORRIDGE", original, rows, saved), "PORRIDGE (3)");
  assert.equal(freeVariantName("Porridge (2)", original, rows, saved), "Porridge (3)");
  // The same mix under that name is that variant again, whatever its amounts.
  saved.push(entry("Porridge (3)", "2026-12-02", [row("oats", 300, 90)]));
  assert.equal(freeVariantName("Porridge", original, rows, saved), "Porridge (3)");
  // Two foods share the name: both must match.
  saved.push(entry("Porridge (3)", "2026-12-02", []));
  assert.equal(freeVariantName("Porridge", original, rows, saved), "Porridge (4)");
});

test("mixChanged_comparesNamesAndAmounts", () => {
  const meal = { name: "Porridge", constituents: [row("Oats", 230, 60), row("Honey", 60, 0)] };
  assert.equal(mixChanged(meal, [row("Honey", 60, 0), row("Oats", 231, 60.01)]), false);
  assert.equal(mixChanged(meal, [row("Oats", 230, 60)]), true);
  assert.equal(mixChanged(meal, [row("Oats", 345, 90), row("Honey", 60, 0)]), true);
  assert.equal(mixChanged(meal, [row("Oats", 230, 60), row("Honey", 90, 0)]), true);
  const plain = { name: "Porridge", calories: 400, quantityG: 300, constituents: [] };
  assert.equal(mixChanged(plain, []), false);
  assert.equal(mixChanged(plain, [row("Porridge", 400, 300)]), false);
  assert.equal(mixChanged(plain, [row("Porridge", 400, 300), row("Banana")]), true);
});

test("toppingSuggestions_ignorePlannedMeals", () => {
  const meal = { name: "Porridge", constituents: [row("Oats")] };
  const later = entry("Porridge with banana", "2026-12-01", [row("Oats"), row("Banana")]);
  assert.deepEqual(toppingSuggestions([later], meal).map((s) => s.name), ["Banana"]);
  assert.deepEqual(toppingSuggestions([{ ...later, planned: true }], meal), []);
});

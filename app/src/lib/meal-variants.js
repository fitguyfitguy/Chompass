// @ts-check
/**
 * "Change a saved food": meal families, topping suggestions from the local
 * diary and the default name of the changed meal. Pure, no network, no AI.
 */
import { ALL_MICRO_KEYS } from "./home-nutrients.js";
import { hasNutrition } from "./chompass-core/constituents.js";
import { eaten } from "./chompass-core/models.js";

/** @typedef {import('./chompass-core/models.js').FoodConstituent} FoodConstituent */

/**
 * Words that separate a base meal from its toppings in a name, in the app's
 * languages. Must cover entry.variant.name in every catalog. Android twin:
 * WITH_WORDS in MealFamily.kt.
 */
const CONNECTORS = ["with", "w/", "mit", "avec", "con", "com", "met", "cu", "z", "с", "مع", "+"];

const CONNECTOR_PATTERN = CONNECTORS.map((word) => word.replace("+", "\\+")).join("|");

/** "Porridge (2)": a numbered copy, still the same meal family. */
const COPY_SUFFIX = /\s+\(\d+\)$/;

/** Suggestion chips shown under the ingredient list. */
export const MAX_TOPPING_SUGGESTIONS = 6;

/** @param {string|null|undefined} name */
function nameKey(name) {
  return String(name ?? "").trim().toLowerCase();
}

/**
 * Split "Porridge with berries, honey" into base, connector and toppings. A
 * name without a connector is all base.
 * @param {string|null|undefined} name
 * @returns {{base: string, connector: string|null, toppings: string[]}}
 */
export function splitMealName(name) {
  const trimmed = String(name ?? "").trim().replace(COPY_SUFFIX, "");
  const match = trimmed.match(new RegExp(`^(.+?)\\s+(${CONNECTOR_PATTERN})\\s+(.+)$`, "iu"));
  if (!match) return { base: trimmed, connector: null, toppings: [] };
  return {
    base: match[1].replace(COPY_SUFFIX, ""),
    connector: match[2],
    toppings: match[3]
      .split(/\s*[,&+]\s*|\s+(?:and|und)\s+/iu)
      .map((part) => part.trim())
      .filter(Boolean),
  };
}

/** @param {string|null|undefined} name */
export function mealFamilyKey(name) {
  return nameKey(splitMealName(name).base);
}

/**
 * A food as one ingredient row, copied. Weight 0 means "unknown".
 * @param {Record<string, any>} food
 * @returns {FoodConstituent}
 */
export function foodAsConstituent(food) {
  /** @type {FoodConstituent} */
  const row = {
    name: String(food.name ?? "").trim(),
    calories: Math.round(Number(food.calories) || 0),
    proteinG: Number(food.proteinG) || 0,
    carbsG: Number(food.carbsG) || 0,
    fatG: Number(food.fatG) || 0,
    servingSizeGrams: Math.max(0, Number(food.quantityG) || 0),
    emoji: food.emoji ?? null,
    servingUnitOptions: (food.servingUnitOptions ?? []).map((u) => ({ ...u })),
    selectedServingUnit: food.selectedServingUnit ?? null,
    selectedServingQuantity: Number(food.quantityG) > 0 ? (food.selectedServingQuantity ?? null) : null,
  };
  for (const key of ALL_MICRO_KEYS) row[key] = food[key] ?? null;
  return row;
}

/**
 * Rows to change for a meal. A food without a breakdown becomes row 1 itself,
 * and so does one whose rows only list names: its totals exist only on the meal.
 * @param {FoodConstituent[]} rows
 * @param {FoodConstituent} base the food as one row
 * @returns {FoodConstituent[]}
 */
export function seedBaseRow(rows, base) {
  if (!rows.length) return [base];
  if (rows.some(hasNutrition) || !hasNutrition(base)) return rows;
  // The listed rows own the weight, so the base leaves it unknown.
  return [{ ...base, servingSizeGrams: 0, selectedServingUnit: null, selectedServingQuantity: null }, ...rows];
}

/** Comparable ingredient name: lowercase words, no punctuation. @param {string|null|undefined} name */
function ingredientKey(name) {
  return String(name ?? "").toLowerCase().replace(/[^\p{L}\p{N}]+/gu, " ").trim();
}

/** @param {FoodConstituent[]|null|undefined} rows */
const named = (rows) => (rows ?? []).filter((row) => nameKey(row.name));

/** Same amount, give or take the rounding of a rescaled row. @param {FoodConstituent} a @param {FoodConstituent} b */
function sameAmount(a, b) {
  const near = (x, y, floor) => Math.abs(x - y) <= Math.max(floor, 0.01 * Math.max(x, y));
  return near(a.servingSizeGrams, b.servingSizeGrams, 0.1) && near(a.calories, b.calories, 2);
}

/** @param {FoodConstituent[]} a @param {FoodConstituent[]} b */
function sameRows(a, b) {
  const open = [...b];
  return (
    a.length === b.length &&
    a.every((row) => {
      const at = open.findIndex((other) => ingredientKey(other.name) === ingredientKey(row.name) && sameAmount(row, other));
      if (at >= 0) open.splice(at, 1);
      return at >= 0;
    })
  );
}

/**
 * True once an ingredient or an amount differs from the saved meal. Eating a
 * larger or smaller portion of the same mix is not a change.
 * @param {Record<string, any>} original
 * @param {FoodConstituent[]} rows current rows at the original's serving
 */
export function mixChanged(original, rows) {
  const before = named(original.constituents);
  const now = named(rows);
  return !sameRows(now, before) && !sameRows(now, seedBaseRow(before, foodAsConstituent(original)));
}

/**
 * The wished name, or a numbered copy when it belongs to another mix. Foods
 * share an identity by name and the newest entry becomes the one-tap template,
 * so a changed mix under the original's name would replace it. A name already
 * used for the same ingredients is that variant again. Twin of Android's
 * freeVariantName.
 * @param {string} desired
 * @param {Record<string, any>} original
 * @param {FoodConstituent[]} rows current rows at the original's serving
 * @param {Record<string, any>[]} saved saved foods
 */
export function freeVariantName(desired, original, rows, saved) {
  const name = desired.trim() || String(original.name ?? "").trim();
  const originalKey = nameKey(original.name);
  const changed = mixChanged(original, rows);
  /** @param {FoodConstituent[]} list */
  const mixOf = (list) => [...new Set(named(list).map((row) => ingredientKey(row.name)))].sort().join("|");
  const mix = mixOf(rows);
  /** @param {string} candidate */
  const free = (candidate) => {
    const key = nameKey(candidate);
    if (key === originalKey) return !changed;
    return saved.every((food) => nameKey(food.name) !== key || (mix !== "" && mixOf(food.constituents) === mix));
  };
  if (free(name)) return name;
  const stem = name.replace(COPY_SUFFIX, "");
  let n = 2;
  while (!free(`${stem} (${n})`)) n += 1;
  return `${stem} (${n})`;
}

/**
 * Ingredients of earlier entries in the same meal family that the current mix
 * lacks: most frequent first, then most recent. Each row carries its last-used
 * amount and nutrition.
 * @param {import('./chompass-core/models.js').FoodEntry[]} history
 * @param {{name: string, constituents?: FoodConstituent[]|null}} meal
 * @param {number} [limit]
 * @returns {FoodConstituent[]}
 */
export function toppingSuggestions(history, meal, limit = MAX_TOPPING_SUGGESTIONS) {
  history = eaten(history); // a plan is not a used topping yet
  const family = mealFamilyKey(meal.name);
  if (!family) return [];
  // The base itself can be a row (first ingredient added to a plain food).
  const present = new Set([family, ...(meal.constituents ?? []).map((c) => nameKey(c.name))]);
  /** @type {Map<string, {row: FoodConstituent, count: number, last: string}>} */
  const found = new Map();
  for (const entry of history) {
    if (!entry.constituents?.length || mealFamilyKey(entry.name) !== family) continue;
    const at = `${entry.date}T${entry.time}`;
    const seen = new Set();
    for (const row of entry.constituents) {
      const key = nameKey(row.name);
      if (!key || present.has(key) || seen.has(key) || key.replace(COPY_SUFFIX, "") === family) continue;
      seen.add(key);
      const prev = found.get(key);
      if (!prev) found.set(key, { row, count: 1, last: at });
      else {
        prev.count += 1;
        if (at > prev.last) {
          prev.last = at;
          prev.row = row;
        }
      }
    }
  }
  return [...found.values()]
    .sort((a, b) => b.count - a.count || b.last.localeCompare(a.last))
    .slice(0, limit)
    .map(({ row }) => ({
      ...row,
      servingUnitOptions: (row.servingUnitOptions ?? []).map((u) => ({ ...u })),
    }));
}

/**
 * Default name of a changed meal: base plus the toppings still in it and the
 * ones just added. An unchanged mix keeps the original name.
 * @param {{name: string, constituents?: FoodConstituent[]|null}} original
 * @param {FoodConstituent[]} rows current mix
 * @param {(base: string, toppings: string) => string} format localized "{base} with {toppings}"
 */
export function variantName(original, rows, format) {
  const { base, connector, toppings } = splitMealName(original.name);
  const before = new Map(
    (original.constituents ?? []).filter((c) => nameKey(c.name)).map((c) => [nameKey(c.name), c.name.trim()]),
  );
  const now = new Map(rows.filter((c) => nameKey(c.name)).map((c) => [nameKey(c.name), c.name.trim()]));
  const removed = [...before.keys()].filter((key) => !now.has(key));
  // The food itself becomes row 1 when it had no breakdown: not a topping.
  const added = [...now].filter(([key]) => !before.has(key) && key !== nameKey(original.name)).map(([, name]) => name);
  if (!removed.length && !added.length) return String(original.name ?? "").trim();
  const kept = toppings.filter((topping) => {
    const key = nameKey(topping);
    return !removed.some((gone) => gone.includes(key) || key.includes(gone)) && !added.some((a) => nameKey(a) === key);
  });
  const all = [...kept, ...added].join(", ");
  if (!all) return base;
  return connector ? `${base} ${connector} ${all}` : format(base, all);
}

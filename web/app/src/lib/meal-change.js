// @ts-check
/**
 * Totals of a saved meal while its ingredients change. Web twin of
 * MealChange.total / totalMicros in Android's MealChange.kt.
 */
import { ALL_MICRO_KEYS } from "./home-nutrients.js";

/** @typedef {import('./chompass-core/models.js').FoodConstituent} FoodConstituent */
/** @typedef {{rows: FoodConstituent[], totals: Record<string, any>}} ChangeBaseline */

/**
 * Marks the rows the meal started with. A symbol follows a row through copies
 * and scaling, but never reaches JSON or IndexedDB.
 */
const ORIGINAL = Symbol("original ingredient");

/**
 * @param {FoodConstituent[]} rows
 * @returns {FoodConstituent[]}
 */
export function markOriginals(rows) {
  return rows.map((row) => ({ ...row, [ORIGINAL]: true }));
}

/** @param {number} value */
const round1 = (value) => Math.round(value * 10) / 10;

/**
 * Meal values after the change: the current rows, plus the part of the saved
 * total its rows never explained (recipe-level nutrition, recalculated totals,
 * nutrients known only for the whole meal). That part shrinks and grows with
 * the original rows.
 * @param {ChangeBaseline} baseline original rows and totals, before any change
 * @param {FoodConstituent[]} rows current named rows, at the same serving scale
 * @returns {Record<string, number|null>}
 */
export function changedTotals(baseline, rows) {
  /** @param {FoodConstituent[]} list @param {string} key */
  const sum = (list, key) => list.reduce((total, row) => total + (Number(row[key]) || 0), 0);
  const left = rows.filter((row) => row[ORIGINAL]);
  const before = sum(baseline.rows, "calories");
  const share = !left.length ? 0 : before > 0 ? sum(left, "calories") / before : 1;
  /** @param {string} key */
  const total = (key) =>
    Math.max(0, ((Number(baseline.totals[key]) || 0) - sum(baseline.rows, key)) * share + sum(rows, key));

  /** @type {Record<string, number|null>} */
  const out = {
    calories: Math.round(total("calories")),
    proteinG: round1(total("proteinG")),
    carbsG: round1(total("carbsG")),
    fatG: round1(total("fatG")),
  };
  for (const key of ALL_MICRO_KEYS) {
    const known = baseline.totals[key] != null || rows.some((row) => row[key] != null);
    out[key] = known ? round1(total(key)) : null;
  }
  return out;
}

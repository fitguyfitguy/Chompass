// @ts-check
/**
 * Serializer/validator for the diary JSON export shape, byte-for-byte
 * compatible with android/app/src/main/java/app/chompass/export/
 * DiaryExporter.kt and DiaryImporter.kt. Items also carry an additive
 * `timestamp` UTC instant, authoritative for entry time, with day date +
 * time kept as the writer-zone rendering (Codeberg #122).
 */

import { microOrNull } from "./constituents.js";

export const DIARY_FORMAT_VERSION = "1.6";

/** Versions accepted on import. Exports stamp [DIARY_FORMAT_VERSION] (photo refs round-trip through imports but exports stay photo-free). */
export const DIARY_IMPORT_VERSIONS = new Set(["1.0", "1.1", "1.2", "1.3", "1.4", "1.5", "1.6", "1.7"]);

/** @param {number} n */
function pad2(n) {
  return String(n).padStart(2, "0");
}

/**
 * #122: wall clock in the writer's zone → UTC instant string; null when
 * undated. Mirrors the sync-format helpers (same semantics, kept local so
 * the diary wire has no sync dependency).
 * @param {string} date
 * @param {string} time
 */
function instantFromWallClock(date, time) {
  if (!date || !time) return null;
  const parsed = new Date(`${date}T${time}:00`);
  return Number.isNaN(parsed.getTime()) ? null : parsed.toISOString();
}

/**
 * #122: UTC instant → wall clock in the reading device's zone; null when the
 * field is absent or unparsable (legacy items fall back to day date + time).
 * @param {unknown} raw
 * @returns {{ date: string, time: string }|null}
 */
function wallClockFromInstant(raw) {
  if (typeof raw !== "string" || !raw.trim()) return null;
  const parsed = new Date(raw);
  if (Number.isNaN(parsed.getTime())) return null;
  return {
    date: `${parsed.getFullYear()}-${pad2(parsed.getMonth() + 1)}-${pad2(parsed.getDate())}`,
    time: `${pad2(parsed.getHours())}:${pad2(parsed.getMinutes())}`,
  };
}

/** Micronutrient wire-key <-> model-field pairs, in ItemDto declaration order. */
export const MICRO_FIELDS = [
  ["sugar_g", "sugarG"],
  ["added_sugar_g", "addedSugarG"],
  ["fiber_g", "fiberG"],
  ["saturated_fat_g", "saturatedFatG"],
  ["monounsaturated_fat_g", "monounsaturatedFatG"],
  ["polyunsaturated_fat_g", "polyunsaturatedFatG"],
  ["cholesterol_mg", "cholesterolMg"],
  ["sodium_mg", "sodiumMg"],
  ["potassium_mg", "potassiumMg"],
  ["trans_fat_g", "transFatG"],
  ["calcium_mg", "calciumMg"],
  ["iron_mg", "ironMg"],
  ["magnesium_mg", "magnesiumMg"],
  ["zinc_mg", "zincMg"],
  ["vitamin_a_mcg", "vitaminAMcg"],
  ["vitamin_c_mg", "vitaminCMg"],
  ["vitamin_d_mcg", "vitaminDMcg"],
  ["vitamin_b12_mcg", "vitaminB12Mcg"],
  ["vitamin_e_mg", "vitaminEMg"],
  ["vitamin_k_mcg", "vitaminKMcg"],
  ["folate_mcg", "folateMcg"],
  ["omega3_g", "omega3G"],
  ["caffeine_mg", "caffeineMg"],
];

const SOURCE_TO_WIRE = {
  manual: "manually_edited",
  grounded: "grounded",
  barcode: "barcode",
  ai_estimated: "ai_estimated",
};

/** Import: anything unrecognized falls back to text-input equivalent, matching DiaryImporter.parseSource. */
const WIRE_TO_SOURCE = {
  manually_edited: "manual",
  barcode: "barcode",
  grounded: "grounded",
};

function round1(n) {
  if (n == null) return null;
  return Math.round(n * 10) / 10;
}

/** @param {import('./models.js').Grounding} g */
function groundingToWire(g) {
  if (!g) return null;
  return {
    source_kind: g.sourceKind,
    source_id: g.sourceId ?? null,
    source_name: g.sourceName ?? null,
    dataset_version: g.datasetVersion ?? null,
    identity_confirmed: !!g.identityConfirmed,
    portion_confirmed: !!g.portionConfirmed,
    user_corrected: !!g.userCorrected,
    identity_evidence: g.identityEvidence ?? null,
    portion_evidence: g.portionEvidence ?? null,
    validation_notes: g.validationNotes ?? null,
    components: (g.components ?? null) && g.components.map((c) => ({
      name: c.name,
      grams: c.grams,
      source_kind: c.sourceKind,
      source_id: c.sourceId ?? null,
      source_name: c.sourceName ?? null,
      matched_by: c.matchedBy ?? null,
    })),
  };
}

/** @param {any} w */
function groundingFromWire(w) {
  if (!w) return null;
  return {
    sourceKind: w.source_kind,
    sourceId: w.source_id ?? null,
    sourceName: w.source_name ?? null,
    datasetVersion: w.dataset_version ?? null,
    identityConfirmed: !!w.identity_confirmed,
    portionConfirmed: !!w.portion_confirmed,
    userCorrected: !!w.user_corrected,
    identityEvidence: w.identity_evidence ?? null,
    portionEvidence: w.portion_evidence ?? null,
    validationNotes: w.validation_notes ?? null,
    components: (w.components ?? null) && w.components.map((c) => ({
      name: c.name,
      grams: c.grams,
      sourceKind: c.source_kind,
      sourceId: c.source_id ?? null,
      sourceName: c.source_name ?? null,
      matchedBy: c.matched_by ?? null,
    })),
  };
}

/** @param {import('./models.js').ServingUnitOption[]} options */
function servingUnitsToWire(options) {
  if (!options?.length) return [];
  return options.map((o) => ({
    unit: o.unit,
    grams_per_unit: round1(o.gramsPerUnit),
    quantity: o.quantity != null ? round1(o.quantity) : null,
  }));
}

/** @param {any} arr */
function servingUnitsFromWire(arr) {
  if (!Array.isArray(arr)) return [];
  /** @type {import('./models.js').ServingUnitOption[]} */
  const out = [];
  for (const o of arr) {
    const unit = String(o?.unit ?? "").trim();
    const grams = Number(o?.grams_per_unit);
    if (!unit || !(grams > 0)) continue;
    out.push({
      unit,
      gramsPerUnit: grams,
      quantity: o?.quantity != null ? Number(o.quantity) : null,
    });
  }
  return out;
}

/** @param {import('./models.js').FoodConstituent[]} rows */
function constituentsToWire(rows) {
  if (!rows?.length) return [];
  return rows.map((c) => {
    /** @type {Record<string, unknown>} */
    const wire = {
      name: c.name,
      calories: Math.round(c.calories),
      protein_g: round1(c.proteinG),
      carbs_g: round1(c.carbsG),
      fat_g: round1(c.fatG),
      quantity_g: round1(c.servingSizeGrams),
      emoji: c.emoji ?? null,
      serving_unit_options: servingUnitsToWire(c.servingUnitOptions ?? []),
      selected_serving_unit: c.selectedServingUnit ?? null,
      selected_serving_quantity: c.selectedServingQuantity != null ? round1(c.selectedServingQuantity) : null,
    };
    for (const [wireKey, modelKey] of MICRO_FIELDS) {
      wire[wireKey] = round1(c[modelKey] ?? null);
    }
    return wire;
  });
}

/** @param {any} arr */
function constituentsFromWire(arr) {
  if (!Array.isArray(arr)) return [];
  /** @type {import('./models.js').FoodConstituent[]} */
  const out = [];
  for (const c of arr) {
    const name = String(c?.name ?? "").trim();
    if (!name) continue;
    const row = {
      name,
      calories: Math.round(Number(c.calories) || 0),
      proteinG: Number(c.protein_g) || 0,
      carbsG: Number(c.carbs_g) || 0,
      fatG: Number(c.fat_g) || 0,
      servingSizeGrams: Number(c.quantity_g) || 0,
      emoji: c.emoji ?? null,
      servingUnitOptions: servingUnitsFromWire(c.serving_unit_options),
      selectedServingUnit: c.selected_serving_unit ?? null,
      selectedServingQuantity: c.selected_serving_quantity != null ? Number(c.selected_serving_quantity) : null,
    };
    for (const [wireKey, modelKey] of MICRO_FIELDS) {
      // Android InputSanitizer.micro parity: Number-coerce (string micros in
      // hand-edited docs) and clamp instead of passing raw wire values through.
      row[modelKey] = microOrNull(c[wireKey]);
    }
    out.push(row);
  }
  return out;
}

/** @param {import('./models.js').FoodEntry} item */
function itemToWire(item) {
  const wire = {
    name: item.name,
    quantity_g: item.quantityG ?? null,
    calories: Math.round(item.calories),
    protein_g: round1(item.proteinG),
    carbs_g: round1(item.carbsG),
    fat_g: round1(item.fatG),
  };
  for (const [wireKey, modelKey] of MICRO_FIELDS) {
    wire[wireKey] = round1(item[modelKey] ?? null);
  }
  wire.time = item.time;
  // #122: additive UTC instant, authoritative for entry time (omitted when
  // undated); day date + time stay for readers that predate it.
  const instant = instantFromWallClock(item.date, item.time);
  if (instant) wire.timestamp = instant;
  wire.source = SOURCE_TO_WIRE[item.source] ?? "ai_estimated";
  wire.note = item.note ?? null;
  wire.grounding = groundingToWire(item.grounding ?? null);
  wire.serving_unit_options = servingUnitsToWire(item.servingUnitOptions ?? []);
  wire.selected_serving_unit = item.selectedServingUnit ?? null;
  wire.selected_serving_quantity = item.selectedServingQuantity != null ? round1(item.selectedServingQuantity) : null;
  wire.constituents = constituentsToWire(item.constituents ?? []);
  wire.barcode = item.barcode ?? null;
  return wire;
}

/**
 * @param {any} wire
 * @param {string} date
 * @param {string} mealType
 * @returns {import('./models.js').FoodEntry}
 */
function itemFromWire(wire, date, mealType, idGen) {
  // #122: the timestamp instant wins; day date + item time are the legacy
  // fallback (writer-zone wall clock, no offset), kept for 1.7-and-older docs.
  const instant = wallClockFromInstant(wire.timestamp);
  const entry = {
    id: idGen(),
    name: wire.name,
    quantityG: wire.quantity_g ?? null,
    calories: wire.calories,
    proteinG: wire.protein_g,
    carbsG: wire.carbs_g,
    fatG: wire.fat_g,
    mealType,
    date: instant?.date ?? date,
    time: instant?.time ?? normalizeDiaryTime(wire.time),
    source: WIRE_TO_SOURCE[wire.source] ?? "ai_estimated",
    note: wire.note ?? null,
    grounding: groundingFromWire(wire.grounding ?? null),
    servingUnitOptions: servingUnitsFromWire(wire.serving_unit_options),
    selectedServingUnit: wire.selected_serving_unit ?? null,
    selectedServingQuantity: wire.selected_serving_quantity != null ? Number(wire.selected_serving_quantity) : null,
    constituents: constituentsFromWire(wire.constituents),
    barcode: String(wire.barcode ?? "").trim() || null,
  };
  // Diary 1.7 photo refs ride through to the stored record so they survive a
  // web import and keep flowing through sync; web exports stay photo-free.
  if (Array.isArray(wire.photos)) {
    const refs = wire.photos
      .map((r) => String(r ?? "").trim())
      .filter((r) => r.startsWith("photos/") && r.length > "photos/".length);
    if (refs.length) entry.photos = refs;
  }
  for (const [wireKey, modelKey] of MICRO_FIELDS) {
    entry[modelKey] = wire[wireKey] ?? null;
  }
  return entry;
}

const MEAL_TYPES = ["breakfast", "lunch", "dinner", "snack"];

/**
 * Serialize a day-grouped set of food entries + targets into the diary
 * export document shape (1.6: adds per-day `untracked` / `untracked_kcal`).
 * @param {{ entries: import('./models.js').FoodEntry[], targets?: Record<string, {calories: number, proteinG: number, carbsG: number, fatG: number}>, dateRange: {start: string, end: string}, notes?: Array<{date: string, text: string}>, mealCatalog?: unknown, untrackedDays?: Array<string|{date: string, kcal?: number|null}> }} arg
 */
export function exportDiary({ entries, targets = {}, dateRange, notes = [], mealCatalog = null, untrackedDays = [] }) {
  const byDate = new Map();
  for (const e of entries) {
    if (!byDate.has(e.date)) byDate.set(e.date, []);
    byDate.get(e.date).push(e);
  }
  const noteByDate = new Map(notes.map((n) => [n.date, n.text]));
  const untrackedByDate = new Map();
  for (const row of untrackedDays) {
    const date = typeof row === "string" ? row : row.date;
    if (!date) continue;
    untrackedByDate.set(date, typeof row === "string" ? null : (row.kcal ?? null));
  }
  const allDates = [...new Set([...byDate.keys(), ...noteByDate.keys(), ...untrackedByDate.keys()])].sort();

  const days = allDates.map((date) => {
    const dayEntries = byDate.get(date) ?? [];
    const totals = dayEntries.reduce(
      (acc, e) => {
        acc.calories += e.calories;
        acc.protein_g += e.proteinG;
        acc.carbs_g += e.carbsG;
        acc.fat_g += e.fatG;
        return acc;
      },
      { calories: 0, protein_g: 0, carbs_g: 0, fat_g: 0 }
    );
    totals.calories = Math.round(totals.calories);
    totals.protein_g = round1(totals.protein_g);
    totals.carbs_g = round1(totals.carbs_g);
    totals.fat_g = round1(totals.fat_g);

    const target = targets[date] ?? { calories: 0, proteinG: 0, carbsG: 0, fatG: 0 };
    const targetWire = {
      calories: Math.round(target.calories),
      protein_g: round1(target.proteinG),
      carbs_g: round1(target.carbsG),
      fat_g: round1(target.fatG),
    };
    const remaining = {
      calories: targetWire.calories - totals.calories,
      protein_g: round1(targetWire.protein_g - totals.protein_g),
      carbs_g: round1(targetWire.carbs_g - totals.carbs_g),
      fat_g: round1(targetWire.fat_g - totals.fat_g),
    };

    const mealOrder = [];
    for (const e of dayEntries) {
      if (e.mealType && !mealOrder.includes(e.mealType)) mealOrder.push(e.mealType);
    }
    const ordered = MEAL_TYPES.filter((t) => mealOrder.includes(t))
      .concat(mealOrder.filter((t) => !MEAL_TYPES.includes(t)));
    const meals = ordered.map((type) => ({
      type,
      items: dayEntries.filter((e) => e.mealType === type).map(itemToWire),
    }));

    const day = { date, totals, targets: targetWire, remaining, meals, note: noteByDate.get(date) ?? null };
    if (untrackedByDate.has(date)) {
      day.untracked = true;
      const kcal = untrackedByDate.get(date);
      if (kcal != null) day.untracked_kcal = kcal;
    }
    return day;
  });

  return {
    export: {
      app: "Chompass",
      format_version: DIARY_FORMAT_VERSION,
      date_range: dateRange,
      ...(mealCatalog ? { meal_catalog: mealCatalog } : {}),
    },
    days,
  };
}

/** Thrown when a document fails the app/format_version gate on import. */
export class UnsupportedFormatError extends Error {}

/**
 * Import leniency for hand-edited files, the same as DiaryImporter on Android:
 * `2026-8-5` is read as `2026-08-05`. Other shapes come back as received.
 * @param {string} raw
 * @returns {string}
 */
export function normalizeDiaryDate(raw) {
  if (typeof raw !== "string") return raw;
  const m = /^(\d{4})-(\d{1,2})-(\d{1,2})$/.exec(raw.trim());
  return m ? `${m[1]}-${pad2(Number(m[2]))}-${pad2(Number(m[3]))}` : raw;
}

/**
 * `7:05`, `7:05:30` and `7:05:30.25` are read with a two-digit hour; other
 * shapes come back as received.
 * @param {string} raw
 * @returns {string}
 */
export function normalizeDiaryTime(raw) {
  if (typeof raw !== "string") return raw;
  const trimmed = raw.trim();
  return /^\d:\d{2}(?::\d{2}(?:\.\d+)?)?$/.test(trimmed) ? `0${trimmed}` : raw;
}

/**
 * Parse a diary export document into flat FoodEntry records.
 * @param {any} doc
 * @param {() => string} [idGen] defaults to crypto.randomUUID
 * @returns {import('./models.js').FoodEntry[]}
 */
export function importDiary(doc, idGen = () => crypto.randomUUID()) {
  const exp = doc?.export;
  if (!exp || typeof exp.app !== "string") throw new UnsupportedFormatError("missing export.app");
  const app = exp.app.trim().toLowerCase();
  if (app !== "chompass" && app !== "nofud" && app !== "fud ai") throw new UnsupportedFormatError(`unrecognized app "${exp.app}"`);
  if (!DIARY_IMPORT_VERSIONS.has(exp.format_version)) {
    throw new UnsupportedFormatError(`unsupported format_version "${exp.format_version}" (need 1.0 through 1.7)`);
  }

  /** @type {import('./models.js').FoodEntry[]} */
  const entries = [];
  for (const day of doc.days ?? []) {
    for (const meal of day.meals ?? []) {
      for (const item of meal.items ?? []) {
        entries.push(itemFromWire(item, normalizeDiaryDate(day.date), meal.type, idGen));
      }
    }
  }
  return entries;
}

/**
 * @param {any} doc
 * @returns {{ dates: string[], kcalByDate: Record<string, number> }}
 */
export function importDiaryUntracked(doc) {
  /** @type {string[]} */
  const dates = [];
  /** @type {Record<string, number>} */
  const kcalByDate = {};
  for (const day of doc?.days ?? []) {
    if (day?.untracked === true && typeof day.date === "string") {
      const date = normalizeDiaryDate(day.date);
      dates.push(date);
      if (typeof day.untracked_kcal === "number" && day.untracked_kcal >= 0) {
        kcalByDate[date] = day.untracked_kcal;
      }
    }
  }
  return { dates, kcalByDate };
}

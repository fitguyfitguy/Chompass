// @ts-check
/**
 * Serializer/validator for the sync-1.3 JSON document (1.2 adds the day-
 * granular `daily_notes` array, Codeberg #58a, and the optional per-day
 * `goal_journal` array, Codeberg #60; 1.3 adds per-constituent micros,
 * Codeberg #86; 1.4 adds optional content-addressed food photo refs,
 * Codeberg #122 — stamped only when refs are present; food rows also carry
 * an additive `timestamp` UTC instant, authoritative for entry time, with
 * date/time kept as the writer-zone rendering). Compatible with
 * android/.../export/SyncDocument.kt. Imports also accept 1.0/1.1/1.2.
 */
import { goalJournalIdFor } from "./macro-plan.js";
import { microOrNull } from "./constituents.js";
import { compareUpdatedAt } from "./sync-merge.js";

export const SYNC_FORMAT_VERSION = "1.3";
export const SYNC_KIND = "sync";
export const SYNC_IMPORT_VERSIONS = new Set(["1.0", "1.1", "1.2", "1.3", "1.4", "1.5"]);

/** Sync 1.4 stamp: emitted iff any exported food/favorite row carries photo refs (Codeberg #122). */
export const SYNC_PHOTOS_VERSION = "1.4";

/** Sync 1.5 stamp: emitted iff the doc carries scale-composition rows (supersedes 1.4). */
export const SYNC_COMPOSITION_VERSION = "1.5";

const FAVORITE_KEY_PREFIX = "favorite:";

/**
 * Key of a row in the revision map. A favorite starred on Android keeps the id
 * of its diary row, so it needs its own key: with a shared one, deleting the
 * diary row also deleted the favorite. Mirrors Android SyncDocument.revisionKey.
 * @param {string} id @param {string} [kind]
 */
export function revisionKey(id, kind) {
  return kind === "favorite" ? FAVORITE_KEY_PREFIX + id : id;
}

/**
 * Moves favorites stored under a plain row id to their own key. A live one also
 * stands in for the diary row whose revision it had overwritten.
 * @param {Record<string, { updatedAt: string, deletedAt?: string|null, kind?: string }>} stored
 */
export function separateFavoriteRevisions(stored) {
  /** @type {typeof stored} */
  const out = {};
  for (const [key, rev] of Object.entries(stored)) {
    if (rev.kind !== "favorite" || key.startsWith(FAVORITE_KEY_PREFIX)) {
      out[key] = rev;
      continue;
    }
    const ownKey = revisionKey(key, "favorite");
    if (!(ownKey in stored)) out[ownKey] = rev;
    if (!rev.deletedAt) out[key] = { ...rev, kind: "food" };
  }
  return out;
}

/** @param {number} n */
function pad2(n) {
  return String(n).padStart(2, "0");
}

/**
 * #122: wall clock in the writer's zone → UTC instant string; null when
 * undated. `Date` parses offset-less date-time strings in the local zone,
 * mirroring Android's `atZone(device zone)` write-side rendering.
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
 * field is absent or unparsable (legacy rows fall back to wire date/time).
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

/** @param {import('./models.js').Grounding|null|undefined} g */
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

const MICRO_FIELDS = [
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

const WIRE_TO_SOURCE = {
  manually_edited: "manual",
  barcode: "barcode",
  grounded: "grounded",
  ai_estimated: "ai_estimated",
};

const MEASUREMENT_FIELDS = [
  ["neck_cm", "neckCm"],
  ["waist_cm", "waistCm"],
  ["hips_cm", "hipsCm"],
  ["chest_cm", "chestCm"],
  ["upper_arm_cm", "upperArmCm"],
  ["thigh_cm", "thighCm"],
  ["calf_cm", "calfCm"],
  ["wrist_cm", "wristCm"],
];

/** Scale-composition wire keys (sync 1.5). The rating is unitless, so it is not a mass. */
const COMPOSITION_FIELDS = [
  ["bone_mass_kg", "boneMassKg"],
  ["total_body_water_kg", "totalBodyWaterKg"],
  ["muscle_mass_kg", "muscleMassKg"],
  ["lean_mass_kg", "leanMassKg"],
  ["visceral_fat_rating", "visceralFatRating"],
];

/** @param {string} wireKey @param {number|null} value */
function compositionWireValue(wireKey, value) {
  if (value == null) return null;
  return wireKey === "visceral_fat_rating" ? round1(value) : round2(value);
}

function round1(n) {
  if (n == null) return null;
  return Math.round(n * 10) / 10;
}

function round2(n) {
  if (n == null) return null;
  return Math.round(n * 100) / 100;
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

/**
 * @param {import('./models.js').FoodEntry} item
 * @param {string} updatedAt
 * @param {string|null} [deletedAt]
 */
export function foodEntryToSyncWire(item, updatedAt, deletedAt = null) {
  /** @type {Record<string, any>} */
  const wire = {
    id: item.id,
    updated_at: updatedAt,
    deleted_at: deletedAt,
    name: item.name,
    emoji: item.emoji ?? null,
    date: item.date,
    time: item.time,
    meal_type: item.mealType,
    quantity_g: item.quantityG ?? null,
    calories: Math.round(item.calories),
    protein_g: round1(item.proteinG),
    carbs_g: round1(item.carbsG),
    fat_g: round1(item.fatG),
    source: SOURCE_TO_WIRE[item.source] ?? "ai_estimated",
    note: item.note ?? null,
    recipe_log_id: item.recipeLogId ?? null,
    // Always written: only an explicit false tells other devices a plan was logged.
    planned: !!item.planned,
    // Always written too: an explicit null clears the code.
    barcode: item.barcode ?? null,
    grounding: groundingToWire(item.grounding ?? null),
    serving_unit_options: servingUnitsToWire(item.servingUnitOptions ?? []),
    selected_serving_unit: item.selectedServingUnit ?? null,
    selected_serving_quantity: item.selectedServingQuantity != null ? round1(item.selectedServingQuantity) : null,
    constituents: constituentsToWire(item.constituents ?? []),
  };
  // #122: additive UTC instant, authoritative for entry time; date/time stay
  // for readers that predate it (omitted when undated).
  const instant = instantFromWallClock(item.date, item.time);
  if (instant) wire.timestamp = instant;
  // Sync 1.4 photo refs: omitted when empty (photo-less rows stay byte-compatible with 1.3).
  if (Array.isArray(item.photos) && item.photos.length) wire.photos = item.photos;
  for (const [wireKey, modelKey] of MICRO_FIELDS) {
    wire[wireKey] = round1(item[modelKey] ?? null);
  }
  return wire;
}

/**
 * A row written by an older version says nothing about `planned`; the local
 * plan stays. Mirrors Android `reattachLocalFields`.
 * @param {import('./models.js').FoodEntry} entry
 * @param {import('./models.js').FoodEntry|undefined} local
 */
export function keepLocalPlan(entry, local) {
  return entry.planned === undefined && local?.planned ? { ...entry, planned: true } : entry;
}

/**
 * Same rule for `barcode`: a row from an older version keeps the local code,
 * an explicit null removes it.
 * @param {import('./models.js').FoodEntry} entry
 * @param {import('./models.js').FoodEntry|undefined} local
 */
export function keepLocalBarcode(entry, local) {
  return entry.barcode === undefined && local?.barcode ? { ...entry, barcode: local.barcode } : entry;
}

/**
 * Sync 1.4 photo refs: content-addressed `photos/<16hex>.jpg` strings.
 * @param {any} arr
 */
function photosFromWire(arr) {
  if (!Array.isArray(arr)) return [];
  return arr
    .map((r) => String(r ?? "").trim())
    .filter((r) => r.startsWith("photos/") && r.length > "photos/".length);
}

/**
 * @param {any} wire
 * @returns {import('./models.js').FoodEntry}
 */
export function foodEntryFromSyncWire(wire) {
  // #122: the timestamp instant wins; wire date/time are the legacy fallback
  // (writer-zone wall clock, no offset), kept for 1.4-and-older docs.
  const instant = wallClockFromInstant(wire.timestamp);
  /** @type {import('./models.js').FoodEntry} */
  const entry = {
    id: String(wire.id),
    name: String(wire.name ?? ""),
    emoji: wire.emoji ?? null,
    quantityG: wire.quantity_g ?? null,
    calories: Number(wire.calories) || 0,
    proteinG: Number(wire.protein_g) || 0,
    carbsG: Number(wire.carbs_g) || 0,
    fatG: Number(wire.fat_g) || 0,
    mealType: wire.meal_type || "snack",
    date: instant?.date ?? String(wire.date ?? ""),
    time: instant?.time ?? String(wire.time ?? "12:00"),
    source: WIRE_TO_SOURCE[wire.source] ?? "ai_estimated",
    note: wire.note ?? null,
    recipeLogId: wire.recipe_log_id ?? null,
    grounding: groundingFromWire(wire.grounding ?? null),
    servingUnitOptions: servingUnitsFromWire(wire.serving_unit_options),
    selectedServingUnit: wire.selected_serving_unit ?? null,
    selectedServingQuantity: wire.selected_serving_quantity != null ? Number(wire.selected_serving_quantity) : null,
    constituents: constituentsFromWire(wire.constituents),
    photos: photosFromWire(wire.photos),
  };
  // Absent when an older version wrote the row, see keepLocalPlan.
  if (typeof wire.planned === "boolean") entry.planned = wire.planned;
  if (wire.barcode !== undefined) entry.barcode = String(wire.barcode ?? "").trim() || null;
  for (const [wireKey, modelKey] of MICRO_FIELDS) {
    entry[modelKey] = wire[wireKey] ?? null;
  }
  return entry;
}

/**
 * @param {{
 *   foodEntries?: import('./models.js').FoodEntry[],
 *   favorites?: import('./models.js').FoodEntry[],
 *   weights?: import('./models.js').WeightEntry[],
 *   bodyFat?: import('./models.js').BodyFatEntry[],
 *   measurements?: import('./models.js').BodyMeasurement[],
 *   bodyComposition?: import('./models.js').BodyCompositionEntry[],
 *   water?: import('./models.js').WaterEntry[],
 *   dailyNotes?: import('./models.js').DailyNote[],
 *   nicotine?: import('./models.js').NicotineEntry[],
 *   caffeine?: import('./models.js').CaffeineEntry[],
 *   recipes?: import('./models.js').Recipe[],
 *   goalJournal?: import('./macro-plan.js').GoalJournalEntry[],
 *   profile?: { updatedAt: string, deletedAt?: string|null, payload: object }|null,
 *   prefs?: { updatedAt: string, deletedAt?: string|null, payload: object }|null,
 *   revisions?: Record<string, { updatedAt: string, deletedAt?: string|null }>,
 *   generatedAt?: string,
 * }} input
 */
export function exportSyncDocument(input) {
  const revisions = input.revisions ?? {};
  const generatedAt = input.generatedAt ?? new Date().toISOString();

  /** @param {string} id @param {string} fallback */
  const metaFor = (id, fallback) => {
    const rev = revisions[id];
    return {
      updated_at: rev?.updatedAt ?? fallback,
      deleted_at: rev?.deletedAt ?? null,
    };
  };

  const foodWire = (/** @type {import('./models.js').FoodEntry} */ e, kind = "food") => {
    const meta = metaFor(revisionKey(e.id, kind), `${e.date}T${e.time}:00Z`);
    return foodEntryToSyncWire(e, meta.updated_at, meta.deleted_at);
  };

  /** @type {any[]} */
  const foodEntries = (input.foodEntries ?? []).map((e) => foodWire(e));
  // Tombstones ride along via appendTombstones (typed stubs) after export;
  // the old loop here only ever continued.

  return {
    export: {
      app: "Chompass",
      kind: SYNC_KIND,
      // 1.4 only when photo refs are actually in the doc — older clients accept
      // at most 1.3, so a 1.4 stamp without photos would lock them out. 1.5 iff
      // scale-composition rows ride along (it supersedes 1.4).
      format_version:
        (input.bodyComposition ?? []).length > 0
          ? SYNC_COMPOSITION_VERSION
          : (input.foodEntries ?? []).some((/** @type {any} */ e) => e.photos?.length) ||
            (input.favorites ?? []).some((/** @type {any} */ e) => e.photos?.length)
          ? SYNC_PHOTOS_VERSION
          : SYNC_FORMAT_VERSION,
      generated_at: generatedAt,
    },
    food_entries: foodEntries,
    favorites: (input.favorites ?? []).map((e) => foodWire(e, "favorite")),
    weights: (input.weights ?? []).map((w) => {
      const meta = metaFor(w.id, w.date);
      return {
        id: w.id,
        updated_at: meta.updated_at,
        deleted_at: meta.deleted_at,
        date: w.date,
        weight_kg: round2(w.weightKg),
      };
    }),
    body_fat: (input.bodyFat ?? []).map((b) => {
      const meta = metaFor(b.id, b.date);
      return {
        id: b.id,
        updated_at: meta.updated_at,
        deleted_at: meta.deleted_at,
        date: b.date,
        body_fat_percent: round1(b.bodyFatPercent * 100),
      };
    }),
    measurements: (input.measurements ?? []).map((m) => {
      const meta = metaFor(m.id, m.date);
      /** @type {Record<string, any>} */
      const wire = {
        id: m.id,
        updated_at: meta.updated_at,
        deleted_at: meta.deleted_at,
        date: m.date,
      };
      for (const [wireKey, modelKey] of MEASUREMENT_FIELDS) {
        wire[wireKey] = round1(m[modelKey] ?? null);
      }
      return wire;
    }),
    body_composition: (input.bodyComposition ?? []).map((c) => {
      const meta = metaFor(c.id, c.date);
      /** @type {Record<string, any>} */
      const wire = {
        id: c.id,
        updated_at: meta.updated_at,
        deleted_at: meta.deleted_at,
        date: c.date,
      };
      for (const [wireKey, modelKey] of COMPOSITION_FIELDS) {
        wire[wireKey] = compositionWireValue(wireKey, c[modelKey] ?? null);
      }
      return wire;
    }),
    water: (input.water ?? []).map((w) => {
      const meta = metaFor(w.id, `${w.date}T00:00:00Z`);
      return {
        id: w.id,
        updated_at: meta.updated_at,
        deleted_at: meta.deleted_at,
        date: w.date,
        amount_ml: Math.round(w.amountMl),
      };
    }),
    daily_notes: (input.dailyNotes ?? []).map((n) => {
      const meta = metaFor(n.id, `${n.date}T00:00:00Z`);
      return {
        id: n.id,
        updated_at: meta.updated_at,
        deleted_at: meta.deleted_at,
        date: n.date,
        text: n.text,
      };
    }),
    nicotine_entries: (input.nicotine ?? []).map((n) => {
      const meta = metaFor(n.id, `${n.date}T00:00:00Z`);
      return {
        id: n.id,
        updated_at: meta.updated_at,
        deleted_at: meta.deleted_at,
        date: n.date,
        kind: n.kind ?? "cigarette",
        count: Math.max(1, Math.round(n.count ?? 1)),
        mg: n.mg != null && n.mg > 0 ? round1(n.mg) : null,
      };
    }),
    caffeine_entries: (input.caffeine ?? []).map((c) => {
      const meta = metaFor(c.id, `${c.date}T00:00:00Z`);
      return {
        id: c.id,
        updated_at: meta.updated_at,
        deleted_at: meta.deleted_at,
        date: c.date,
        kind: c.kind ?? "coffee",
        mg: Math.max(0, round1(c.mg ?? 0)),
      };
    }),
    recipes: (input.recipes ?? []).map((r) => {
      const meta = metaFor(r.id, r.createdAt);
      return {
        id: r.id,
        updated_at: meta.updated_at,
        deleted_at: meta.deleted_at,
        name: r.name,
        meal_type: r.mealType,
        created_at: r.createdAt,
        source: r.source ?? null,
        nutrition_calories: r.nutritionCalories ?? null,
        nutrition_protein_g: r.nutritionProtein ?? null,
        nutrition_carbs_g: r.nutritionCarbs ?? null,
        nutrition_fat_g: r.nutritionFat ?? null,
        nutrition_fiber_g: r.nutritionFiber ?? null,
        nutrition_sugar_g: r.nutritionSugar ?? null,
        nutrition_sodium_mg: r.nutritionSodium ?? null,
        notes: r.notes ?? null,
        ingredients: (r.ingredients ?? []).map((ing) => ({
          id: ing.id,
          name: ing.name,
          base_calories: Math.round(ing.baseCalories),
          base_protein_g: round1(ing.baseProteinG),
          base_carbs_g: round1(ing.baseCarbsG),
          base_fat_g: round1(ing.baseFatG),
          quantity_scale: ing.quantityScale ?? 1,
          base_fiber_g: round1(ing.baseFiberG ?? null),
          base_sugar_g: round1(ing.baseSugarG ?? null),
          base_sodium_mg: round1(ing.baseSodiumMg ?? null),
          base_quantity_g: round1(ing.baseQuantityG ?? null),
        })),
      };
    }),
    goal_journal: (input.goalJournal ?? []).map((e) => {
      const id = goalJournalIdFor(e.date);
      const meta = metaFor(id, new Date(e.updatedAtMillis ?? 0).toISOString());
      return {
        id,
        updated_at: meta.updated_at,
        deleted_at: meta.deleted_at,
        date: e.date,
        calories: Math.round(e.calories ?? 0),
        protein_g: Math.round(e.proteinG ?? 0),
        carbs_g: Math.round(e.carbsG ?? 0),
        fat_g: Math.round(e.fatG ?? 0),
        profile_id: e.profileId ?? null,
        profile_name: e.profileName ?? null,
        source: String(e.source ?? "PLAN").toLowerCase(),
      };
    }),
    profile: input.profile
      ? {
          updated_at: input.profile.updatedAt,
          deleted_at: input.profile.deletedAt ?? null,
          payload: input.profile.payload ?? {},
        }
      : null,
    prefs: input.prefs
      ? {
          updated_at: input.prefs.updatedAt,
          deleted_at: input.prefs.deletedAt ?? null,
          payload: input.prefs.payload ?? {},
        }
      : null,
  };
}

/**
 * Append typed tombstone stubs for ids present in revisions but missing from live lists.
 * Call after exportSyncDocument when revisions may contain deletes.
 * @param {any} doc
 * @param {Record<string, { updatedAt: string, deletedAt?: string|null, kind?: string }>} revisions
 */
export function appendTombstones(doc, revisions) {
  const buckets = {
    food: "food_entries",
    favorite: "favorites",
    weight: "weights",
    bodyfat: "body_fat",
    measure: "measurements",
    composition: "body_composition",
    water: "water",
    daily_note: "daily_notes",
    nicotine: "nicotine_entries",
    caffeine: "caffeine_entries",
    recipe: "recipes",
    goal_journal: "goal_journal",
  };
  // Index each touched bucket by id once. The old some()+find() per deleted
  // revision was O(live x deleted), about 1.3 s for 20k x 20k.
  /** @type {Map<string, Map<string, any>>} */
  const byIdByBucket = new Map();
  for (const [mapKey, rev] of Object.entries(revisions)) {
    if (!rev.deletedAt) continue;
    const id = mapKey.startsWith(FAVORITE_KEY_PREFIX) ? mapKey.slice(FAVORITE_KEY_PREFIX.length) : mapKey;
    const key = buckets[/** @type {keyof typeof buckets} */ (rev.kind ?? "food")] ?? "food_entries";
    const list = doc[key] ?? (doc[key] = []);
    let byId = byIdByBucket.get(key);
    if (!byId) {
      byId = new Map();
      for (const row of list) {
        if (row?.id && !byId.has(row.id)) byId.set(row.id, row);
      }
      byIdByBucket.set(key, byId);
    }
    const existing = byId.get(id);
    if (existing) {
      existing.updated_at = rev.updatedAt;
      existing.deleted_at = rev.deletedAt;
      continue;
    }
    const stub = { id, updated_at: rev.updatedAt, deleted_at: rev.deletedAt };
    list.push(stub);
    byId.set(id, stub);
  }
  return doc;
}

/**
 * A live row of a file that a merge would drop, because this device deleted it
 * at the same or a newer time.
 * @param {string} listKey @param {any} row
 * @param {Record<string, { updatedAt: string, deletedAt?: string|null }>} revisions
 */
function isDeletedSince(listKey, row, revisions) {
  if (!row?.id || row.deleted_at) return false;
  const rev = revisions[revisionKey(row.id, listKey === "favorites" ? "favorite" : undefined)];
  return !!rev?.deletedAt && compareUpdatedAt(row.updated_at ?? "", rev.updatedAt) <= 0;
}

/**
 * Mirrors Android SyncDocument.countRowsDeletedSince.
 * @param {any} doc @param {Record<string, { updatedAt: string, deletedAt?: string|null }>} revisions
 * @returns {number}
 */
export function countRowsDeletedSince(doc, revisions) {
  let count = 0;
  for (const [key, rows] of Object.entries(doc)) {
    if (Array.isArray(rows)) count += rows.filter((row) => isDeletedSince(key, row, revisions)).length;
  }
  return count;
}

/**
 * Copy of `doc` with those rows stamped `now`, so that they win the merge.
 * Mirrors Android SyncDocument.reviveDeletedRows.
 * @param {any} doc @param {Record<string, { updatedAt: string, deletedAt?: string|null }>} revisions
 * @param {string} now
 */
export function reviveDeletedRows(doc, revisions, now) {
  /** @type {any} */
  const out = { ...doc };
  for (const [key, rows] of Object.entries(doc)) {
    if (!Array.isArray(rows)) continue;
    out[key] = rows.map((row) => (isDeletedSince(key, row, revisions) ? { ...row, updated_at: now } : row));
  }
  return out;
}

export class UnsupportedSyncFormatError extends Error {}

/**
 * Validate and return a sync document (pass-through after gate checks).
 * @param {any} doc
 */
export function parseSyncDocument(doc) {
  if (!doc || typeof doc !== "object") {
    throw new UnsupportedSyncFormatError("Not a JSON object");
  }
  const exp = doc.export;
  if (!exp || typeof exp !== "object") {
    throw new UnsupportedSyncFormatError("Missing export header");
  }
  const app = String(exp.app ?? "").trim().toLowerCase();
  if (app !== "chompass" && app !== "nofud" && app !== "fud ai") {
    throw new UnsupportedSyncFormatError(`Unsupported app: ${exp.app}`);
  }
  if (exp.kind !== SYNC_KIND) {
    throw new UnsupportedSyncFormatError(`Unsupported kind: ${exp.kind}`);
  }
  if (!SYNC_IMPORT_VERSIONS.has(exp.format_version)) {
    throw new UnsupportedSyncFormatError(`Unsupported format_version: ${exp.format_version}`);
  }
  // pre-1.2 remotes have no nicotine/caffeine/daily-notes arrays at all; each
  // must default to [] (Android's parser is lenient the same way). goal_journal
  // (#60) rides the same optional-array rule: old docs parse with [].
  const OPTIONAL_ARRAYS = new Set([
    "nicotine_entries", "caffeine_entries", "daily_notes", "goal_journal", "body_composition",
  ]);
  for (const key of [
    "food_entries",
    "favorites",
    "weights",
    "body_fat",
    "measurements",
    "body_composition",
    "water",
    "daily_notes",
    "nicotine_entries",
    "caffeine_entries",
    "recipes",
    "goal_journal",
  ]) {
    if (!Array.isArray(doc[key])) {
      if (OPTIONAL_ARRAYS.has(key)) {
        doc[key] = [];
      } else {
        throw new UnsupportedSyncFormatError(`Missing array: ${key}`);
      }
    }
  }
  return doc;
}

/**
 * Convert sync food wires (live only) to FoodEntry models.
 * @param {any[]} wires
 */
export function liveFoodEntriesFromSync(wires) {
  return wires
    .filter((w) => w && w.id && !w.deleted_at)
    .map((w) => foodEntryFromSyncWire(w));
}

/**
 * @param {any[]} wires
 * @returns {import('./models.js').WeightEntry[]}
 */
export function liveWeightsFromSync(wires) {
  return wires
    .filter((w) => w && w.id && !w.deleted_at)
    .map((w) => ({
      id: String(w.id),
      date: String(w.date),
      weightKg: Number(w.weight_kg) || 0,
    }));
}

/**
 * @param {any[]} wires
 * @returns {import('./models.js').BodyFatEntry[]}
 */
export function liveBodyFatFromSync(wires) {
  return wires
    .filter((w) => w && w.id && !w.deleted_at)
    .map((w) => ({
      id: String(w.id),
      date: String(w.date),
      bodyFatPercent: (Number(w.body_fat_percent) || 0) / 100,
    }));
}

/**
 * @param {any[]} wires
 * @returns {import('./models.js').BodyMeasurement[]}
 */
export function liveMeasurementsFromSync(wires) {
  return wires
    .filter((w) => w && w.id && !w.deleted_at)
    .map((w) => {
      /** @type {import('./models.js').BodyMeasurement} */
      const m = { id: String(w.id), date: String(w.date) };
      for (const [wireKey, modelKey] of MEASUREMENT_FIELDS) {
        m[modelKey] = w[wireKey] ?? null;
      }
      return m;
    });
}

/**
 * @param {any[]} wires
 * @returns {import('./models.js').BodyCompositionEntry[]}
 */
export function liveBodyCompositionFromSync(wires) {
  return (wires ?? [])
    .filter((w) => w && w.id && !w.deleted_at)
    .map((w) => {
      /** @type {import('./models.js').BodyCompositionEntry} */
      const c = { id: String(w.id), date: String(w.date) };
      for (const [wireKey, modelKey] of COMPOSITION_FIELDS) {
        const value = w[wireKey];
        c[modelKey] = typeof value === "number" && Number.isFinite(value) ? value : null;
      }
      return c;
    });
}

/**
 * @param {any[]} wires
 * @returns {import('./models.js').WaterEntry[]}
 */
export function liveWaterFromSync(wires) {
  return wires
    .filter((w) => w && w.id && !w.deleted_at)
    .map((w) => ({
      id: String(w.id),
      date: String(w.date).slice(0, 10),
      amountMl: Number(w.amount_ml) || 0,
    }));
}

/**
 * @param {any[]} wires
 * @returns {import('./models.js').DailyNote[]}
 */
export function liveDailyNotesFromSync(wires) {
  return wires
    .filter((w) => w && w.id && !w.deleted_at)
    .map((w) => ({
      id: String(w.id),
      date: String(w.date).slice(0, 10),
      text: String(w.text ?? ""),
    }));
}

/**
 * @param {any[]} wires
 * @returns {import('./models.js').NicotineEntry[]}
 */
export function liveNicotineFromSync(wires) {
  return wires
    .filter((w) => w && w.id && !w.deleted_at)
    .map((w) => ({
      id: String(w.id),
      date: String(w.date).slice(0, 10),
      kind: String(w.kind ?? "cigarette"),
      count: Math.max(1, Number(w.count) || 1),
      mg: w.mg != null ? Number(w.mg) : null,
    }));
}

/**
 * @param {any[]} wires
 * @returns {import('./models.js').CaffeineEntry[]}
 */
export function liveCaffeineFromSync(wires) {
  return wires
    .filter((w) => w && w.id && !w.deleted_at)
    .map((w) => ({
      id: String(w.id),
      date: String(w.date).slice(0, 10),
      kind: String(w.kind ?? "coffee"),
      mg: Math.max(0, Number(w.mg) || 0),
    }));
}

/**
 * Goal-journal wire rows (#60) -> model entries. `updated_at` (ISO instant)
 * becomes updatedAtMillis so mergeJournal can do per-day LWW. Phase 5 wires
 * the store apply; this keeps the wire conversion in core next to the others.
 * @param {any[]} wires
 * @returns {import('./macro-plan.js').GoalJournalEntry[]}
 */
export function liveGoalJournalFromSync(wires) {
  return wires
    .filter((w) => w && w.id && !w.deleted_at && w.date)
    .map((w) => ({
      date: String(w.date).slice(0, 10),
      calories: Math.round(Number(w.calories) || 0),
      proteinG: Math.round(Number(w.protein_g) || 0),
      carbsG: Math.round(Number(w.carbs_g) || 0),
      fatG: Math.round(Number(w.fat_g) || 0),
      profileId: w.profile_id ?? null,
      profileName: w.profile_name ?? null,
      updatedAtMillis: Math.max(0, Date.parse(String(w.updated_at ?? "")) || 0),
      source: /** @type {"PLAN"|"MANUAL_SWITCH"|"OVERRIDE"|"GAP_FILL"} */ (
        ["PLAN", "MANUAL_SWITCH", "OVERRIDE", "GAP_FILL"].includes(String(w.source ?? "").toUpperCase())
          ? String(w.source).toUpperCase()
          : "PLAN"
      ),
    }));
}

/**
 * @param {any[]} wires
 * @returns {import('./models.js').Recipe[]}
 */
export function liveRecipesFromSync(wires) {
  return wires
    .filter((w) => w && w.id && !w.deleted_at)
    .map((w) => ({
      id: String(w.id),
      name: String(w.name ?? ""),
      mealType: w.meal_type || "snack",
      createdAt: String(w.created_at ?? w.updated_at ?? new Date().toISOString()),
      source: w.source ?? null,
      nutritionCalories: w.nutrition_calories ?? null,
      nutritionProtein: w.nutrition_protein_g ?? null,
      nutritionCarbs: w.nutrition_carbs_g ?? null,
      nutritionFat: w.nutrition_fat_g ?? null,
      nutritionFiber: w.nutrition_fiber_g ?? null,
      nutritionSugar: w.nutrition_sugar_g ?? null,
      nutritionSodium: w.nutrition_sodium_mg ?? null,
      notes: w.notes ?? null,
      ingredients: (w.ingredients ?? []).map((/** @type {any} */ ing) => ({
        id: String(ing.id ?? crypto.randomUUID()),
        name: String(ing.name ?? ""),
        baseCalories: Number(ing.base_calories) || 0,
        baseProteinG: Number(ing.base_protein_g) || 0,
        baseCarbsG: Number(ing.base_carbs_g) || 0,
        baseFatG: Number(ing.base_fat_g) || 0,
        quantityScale: Number(ing.quantity_scale) || 1,
        baseFiberG: ing.base_fiber_g ?? null,
        baseSugarG: ing.base_sugar_g ?? null,
        baseSodiumMg: ing.base_sodium_mg ?? null,
        baseQuantityG: ing.base_quantity_g ?? null,
      })),
    }));
}

/**
 * The recipe wire carries only macros, fiber, sugar and sodium per ingredient.
 * Keep this device's other nutrients, or every sync strips them. Fields that
 * are on the wire always come from `recipe`. Mirrors Android SyncRepository.
 * @param {any} recipe
 * @param {any} [local]
 */
export function reattachRecipeFields(recipe, local) {
  if (!local) return recipe;
  const byId = new Map((local.ingredients ?? []).map((/** @type {any} */ ing) => [ing.id, ing]));
  return {
    ...recipe,
    ingredients: recipe.ingredients.map((/** @type {any} */ wire) => {
      const own = byId.get(wire.id);
      if (!own) return wire;
      return {
        ...wire,
        // Android does not send the ingredient weight.
        baseQuantityG: wire.baseQuantityG ?? own.baseQuantityG ?? null,
        ...(own.baseMicros && {
          baseMicros: { ...own.baseMicros, fiberG: wire.baseFiberG, sugarG: wire.baseSugarG, sodiumMg: wire.baseSodiumMg },
        }),
      };
    }),
  };
}

// @ts-check
import { test } from "node:test";
import assert from "node:assert/strict";
import { importDiary, importDiaryUntracked, exportDiary, DIARY_FORMAT_VERSION, DIARY_IMPORT_VERSIONS, UnsupportedFormatError } from "../diary-format.js";
import { loadParityFixture } from "../../parity-fixtures.js";

let seq = 0;
const idGen = () => `test-id-${seq++}`;

test("Android custom-meal diary fixture imports (parity)", () => {
  const entries = importDiary(loadParityFixture("diary-custom-meal.json"), () => "fixed-id");
  assert.equal(entries.length, 1);
  assert.equal(entries[0].name, "Comida plate");
  assert.equal(entries[0].calories, 500);
  assert.equal(entries[0].mealType, "c_ab12cd34");
});

test("imports the parity diary fixture without throwing", () => {
  const doc = loadParityFixture("diary-sample.json");
  assert.ok(DIARY_IMPORT_VERSIONS.has(doc.export.format_version));
  const entries = importDiary(doc, idGen);
  assert.ok(entries.length > 0);
  for (const e of entries) {
    assert.equal(typeof e.name, "string");
    assert.equal(typeof e.calories, "number");
    assert.ok(["breakfast", "lunch", "dinner", "snack"].includes(e.mealType));
  }
  const lunch = entries.find((e) => e.name === "Sample Lunch Item 1");
  assert.ok(lunch);
  assert.equal(lunch.selectedServingUnit, "bowl");
  assert.equal(lunch.constituents?.length, 3);
  assert.equal(lunch.constituents?.[0].selectedServingUnit, "piece");
  assert.equal(lunch.constituents?.[0].servingUnitOptions?.[0].gramsPerUnit, 110);
  const breakfast = entries.find((e) => e.name === "Sample Breakfast Item 1");
  assert.ok(breakfast);
  assert.equal(breakfast.caffeineMg, 95);
  const dinner = entries.find((e) => e.name === "Sample Dinner Item 1");
  assert.deepEqual(dinner?.constituents, []);
  assert.equal(dinner?.selectedServingUnit, "cup");
});

test("round-trips totals for parity diary fixture days", () => {
  const doc = loadParityFixture("diary-sample.json");
  const entries = importDiary(doc, idGen);
  const targets = {};
  for (const day of doc.days) {
    targets[day.date] = {
      calories: day.targets.calories,
      proteinG: day.targets.protein_g,
      carbsG: day.targets.carbs_g,
      fatG: day.targets.fat_g,
    };
  }
  const dateRange = doc.export.date_range;
  const notes = doc.days
    .filter((d) => d.note != null)
    .map((d) => ({ date: d.date, text: d.note }));
  const untrackedDays = doc.days
    .filter((d) => d.untracked === true)
    .map((d) => ({ date: d.date, kcal: d.untracked_kcal ?? null }));
  const reExported = exportDiary({ entries, targets, dateRange, notes, untrackedDays });

  // The fixture day carries the #58a note; it must survive the round trip.
  const noted = reExported.days.find((d) => d.date === "2026-04-27");
  assert.equal(noted?.note, "First day back on plan; dinner portion was generous.");

  assert.equal(reExported.export.app, "Chompass");
  assert.equal(reExported.export.format_version, DIARY_FORMAT_VERSION);
  assert.equal(reExported.days.length, doc.days.length);

  // Totals are re-derived by summing item macros; tolerate a single 0.1 step.
  const close = (a, b, tol = 0.11) => Math.abs(a - b) <= tol;

  for (let i = 0; i < doc.days.length; i++) {
    const original = doc.days[i];
    const roundTripped = reExported.days.find((d) => d.date === original.date);
    assert.ok(roundTripped, `missing round-tripped day ${original.date}`);
    assert.equal(roundTripped.totals.calories, original.totals.calories);
    assert.ok(close(roundTripped.totals.protein_g, original.totals.protein_g), `protein drift on ${original.date}`);
    assert.ok(close(roundTripped.totals.carbs_g, original.totals.carbs_g), `carbs drift on ${original.date}`);
    assert.ok(close(roundTripped.totals.fat_g, original.totals.fat_g), `fat drift on ${original.date}`);
  }
});

test("exportDiary emits note-only days and day notes", () => {
  const doc = exportDiary({
    entries: [
      {
        id: "e1",
        name: "Oats",
        date: "2026-08-03",
        time: "08:00",
        mealType: "breakfast",
        calories: 300,
        proteinG: 10,
        carbsG: 50,
        fatG: 5,
        quantityG: 100,
        source: "manual",
        fiberG: 4,
        note: null,
        servingUnitOptions: [],
        constituents: [],
        grounding: null,
      },
    ],
    targets: {},
    dateRange: { start: "2026-08-03", end: "2026-08-04" },
    notes: [
      { date: "2026-08-03", text: "Felt great after breakfast." },
      { date: "2026-08-04", text: "Rest day, no food logged." },
    ],
  });
  assert.equal(doc.export.format_version, DIARY_FORMAT_VERSION);
  assert.equal(doc.days.length, 2);
  const foodDay = doc.days.find((d) => d.date === "2026-08-03");
  assert.equal(foodDay?.note, "Felt great after breakfast.");
  assert.equal(foodDay?.meals.length, 1);
  const noteOnly = doc.days.find((d) => d.date === "2026-08-04");
  assert.equal(noteOnly?.note, "Rest day, no food logged.");
  assert.equal(noteOnly?.meals.length, 0);
  assert.equal(noteOnly?.totals.calories, 0);
});

test("importDiary ignores day notes and still imports food", () => {
  const doc = exportDiary({
    entries: [
      {
        id: "e1",
        name: "Oats",
        date: "2026-08-03",
        time: "08:00",
        mealType: "breakfast",
        calories: 300,
        proteinG: 10,
        carbsG: 50,
        fatG: 5,
        quantityG: 100,
        source: "manual",
        fiberG: 4,
        note: null,
        servingUnitOptions: [],
        constituents: [],
        grounding: null,
      },
    ],
    targets: {},
    dateRange: { start: "2026-08-03", end: "2026-08-03" },
    notes: [{ date: "2026-08-03", text: "Journal text." }],
  });
  const entries = importDiary(doc, idGen);
  assert.equal(entries.length, 1);
  assert.equal(entries[0].name, "Oats");
});

test("one-digit day dates and item times import as ISO dates (matches Android)", () => {
  const doc = {
    export: { app: "Chompass", format_version: "1.6" },
    days: [{
      date: "2026-8-5",
      meals: [{
        type: "breakfast",
        items: [
          { name: "Oats", calories: 100, proteinG: 10, carbsG: 5, fatG: 2, time: "7:05" },
          { name: "Tea", calories: 2, proteinG: 0, carbsG: 0, fatG: 0, time: "19:30:15.250" },
          { name: "Malt", calories: 0, proteinG: 0, carbsG: 0, fatG: 0, time: "7:5" },
        ],
      }],
    }],
  };
  const entries = importDiary(doc, () => "fixed-id");
  assert.deepEqual(entries.map((e) => [e.date, e.time]), [["2026-08-05", "07:05"], ["2026-08-05", "19:30:15.250"], ["2026-08-05", "7:5"]]);
});

test("untracked day dates are read the same way", () => {
  const untracked = importDiaryUntracked({ days: [{ date: "2026-8-5", untracked: true, untracked_kcal: 300 }] });
  assert.deepEqual(untracked, { dates: ["2026-08-05"], kcalByDate: { "2026-08-05": 300 } });
});

test("diary items carry an additive timestamp instant, import prefers it (#122)", () => {
  const doc = exportDiary({
    entries: [
      {
        id: "e1", name: "Oats", date: "2026-07-24", time: "08:00", mealType: "breakfast",
        calories: 300, proteinG: 10, carbsG: 50, fatG: 5, quantityG: 100, source: "manual",
        fiberG: 4, note: null, servingUnitOptions: [], constituents: [], grounding: null,
      },
    ],
    targets: {},
    dateRange: { start: "2026-07-24", end: "2026-07-24" },
  });
  // Write side: wall clock in the local zone → UTC instant beside time.
  assert.equal(doc.days[0].meals[0].items[0].timestamp, new Date("2026-07-24T08:00:00").toISOString());

  // Import side: the instant wins over a stale wall clock and re-renders in
  // the reading device's zone; the day bucket follows the instant.
  const hostile = structuredClone(doc);
  const item = hostile.days[0].meals[0].items[0];
  item.time = "12:00";
  item.timestamp = "2026-10-31T00:00:00Z";
  const placed = importDiary(hostile, idGen)[0];
  const instant = new Date("2026-10-31T00:00:00Z");
  const p = (n) => String(n).padStart(2, "0");
  assert.equal(placed.date, `${instant.getFullYear()}-${p(instant.getMonth() + 1)}-${p(instant.getDate())}`);
  assert.equal(placed.time, `${p(instant.getHours())}:${p(instant.getMinutes())}`);

  // Legacy items without the instant keep wall-clock placement.
  const legacy = structuredClone(hostile);
  delete legacy.days[0].meals[0].items[0].timestamp;
  const fallback = importDiary(legacy, idGen)[0];
  assert.equal(fallback.date, hostile.days[0].date);
  assert.equal(fallback.time, "12:00");

  // Round-trip: import → export preserves the instant (string precision may
  // differ: toISOString emits milliseconds).
  const reexported = exportDiary({ entries: [placed], targets: {}, dateRange: { start: placed.date, end: placed.date } });
  assert.equal(Date.parse(reexported.days[0].meals[0].items[0].timestamp), Date.parse("2026-10-31T00:00:00Z"));
});

test("grounding field passes through import->export untouched when present", () => {
  const doc = {
    export: { app: "nofud", format_version: DIARY_FORMAT_VERSION, date_range: { start: "2026-01-01", end: "2026-01-01" } },
    days: [{
      date: "2026-01-01",
      totals: { calories: 100, protein_g: 1, carbs_g: 1, fat_g: 1 },
      targets: { calories: 100, protein_g: 1, carbs_g: 1, fat_g: 1 },
      remaining: { calories: 0, protein_g: 0, carbs_g: 0, fat_g: 0 },
      meals: [{
        type: "breakfast",
        items: [{
          name: "Test Item", quantity_g: 50, calories: 100,
          protein_g: 1, carbs_g: 1, fat_g: 1,
          sugar_g: null, added_sugar_g: null, fiber_g: null, saturated_fat_g: null,
          monounsaturated_fat_g: null, polyunsaturated_fat_g: null, cholesterol_mg: null,
          sodium_mg: null, potassium_mg: null, trans_fat_g: null, calcium_mg: null,
          iron_mg: null, magnesium_mg: null, zinc_mg: null, vitamin_a_mcg: null,
          vitamin_c_mg: null, vitamin_d_mcg: null, vitamin_b12_mcg: null, vitamin_e_mg: null,
          vitamin_k_mcg: null, folate_mcg: null, omega3_g: null,
          time: "12:00", source: "barcode", note: null,
          grounding: {
            source_kind: "openFoodFacts", source_id: "123", source_name: "Test Brand",
            dataset_version: null, identity_confirmed: true, portion_confirmed: false,
            user_corrected: false, identity_evidence: null, portion_evidence: null,
            validation_notes: null, components: null,
          },
        }],
      }],
    }],
  };

  const entries = importDiary(doc, idGen);
  assert.equal(entries[0].grounding.sourceKind, "openFoodFacts");
  assert.equal(entries[0].grounding.sourceId, "123");

  const reExported = exportDiary({
    entries,
    targets: { "2026-01-01": { calories: 100, proteinG: 1, carbsG: 1, fatG: 1 } },
    dateRange: { start: "2026-01-01", end: "2026-01-01" },
  });
  const roundTripped = reExported.days[0].meals[0].items[0];
  assert.deepEqual(roundTripped.grounding, doc.days[0].meals[0].items[0].grounding);
});

test("rejects unsupported format_version", () => {
  const doc = { export: { app: "nofud", format_version: "0.9" }, days: [] };
  assert.throws(() => importDiary(doc), /format_version/);
});

test("accepts legacy format_version 1.0 macros-only", () => {
  const doc = {
    export: { app: "Fud AI", format_version: "1.0", date_range: { start: "2026-01-01", end: "2026-01-01" } },
    days: [{
      date: "2026-01-01",
      totals: { calories: 100, protein_g: 10, carbs_g: 5, fat_g: 2 },
      targets: { calories: 2000, protein_g: 150, carbs_g: 200, fat_g: 60 },
      remaining: { calories: 1900, protein_g: 140, carbs_g: 195, fat_g: 58 },
      meals: [{
        type: "breakfast",
        items: [{
          name: "Oats", quantity_g: 80, calories: 100,
          protein_g: 10, carbs_g: 5, fat_g: 2,
          time: "08:00", source: "manually_edited", note: null,
        }],
      }],
    }],
  };
  const entries = importDiary(doc, idGen);
  assert.equal(entries.length, 1);
  assert.equal(entries[0].name, "Oats");
  assert.equal(entries[0].calories, 100);
  assert.equal(entries[0].proteinG, 10);
  assert.equal(entries[0].mealType, "breakfast");
});

test("accepts legacy format_version 1.1 with micros", () => {
  const doc = {
    export: { app: "NoFUD", format_version: "1.1", date_range: { start: "2026-07-20", end: "2026-07-20" } },
    days: [{
      date: "2026-07-20",
      totals: { calories: 200, protein_g: 22, carbs_g: 0, fat_g: 12 },
      targets: { calories: 2000, protein_g: 150, carbs_g: 200, fat_g: 60 },
      remaining: { calories: 1800, protein_g: 128, carbs_g: 200, fat_g: 48 },
      meals: [{
        type: "lunch",
        items: [{
          name: "Salmon", quantity_g: 150, calories: 200,
          protein_g: 22, carbs_g: 0, fat_g: 12,
          sugar_g: null, added_sugar_g: null, fiber_g: 1.2, saturated_fat_g: null,
          monounsaturated_fat_g: null, polyunsaturated_fat_g: null, cholesterol_mg: null,
          sodium_mg: null, potassium_mg: null, trans_fat_g: null, calcium_mg: null,
          iron_mg: null, magnesium_mg: null, zinc_mg: null, vitamin_a_mcg: null,
          vitamin_c_mg: null, vitamin_d_mcg: null, vitamin_b12_mcg: null, vitamin_e_mg: null,
          vitamin_k_mcg: null, folate_mcg: null, omega3_g: null,
          time: "12:30", source: "ai_estimated", note: null,
        }],
      }],
    }],
  };
  const entries = importDiary(doc, idGen);
  assert.equal(entries.length, 1);
  assert.equal(entries[0].name, "Salmon");
  assert.equal(entries[0].fiberG, 1.2);
  assert.deepEqual(entries[0].constituents, []);
});

test("round-trips constituents and serving units", () => {
  const doc = {
    export: { app: "Chompass", format_version: DIARY_FORMAT_VERSION, date_range: { start: "2026-01-02", end: "2026-01-02" } },
    days: [{
      date: "2026-01-02",
      totals: { calories: 500, protein_g: 40, carbs_g: 30, fat_g: 20 },
      targets: { calories: 2000, protein_g: 150, carbs_g: 200, fat_g: 60 },
      remaining: { calories: 1500, protein_g: 110, carbs_g: 170, fat_g: 40 },
      meals: [{
        type: "lunch",
        items: [{
          name: "Bowl", quantity_g: 400, calories: 500,
          protein_g: 40, carbs_g: 30, fat_g: 20,
          sugar_g: null, added_sugar_g: null, fiber_g: null, saturated_fat_g: null,
          monounsaturated_fat_g: null, polyunsaturated_fat_g: null, cholesterol_mg: null,
          sodium_mg: null, potassium_mg: null, trans_fat_g: null, calcium_mg: null,
          iron_mg: null, magnesium_mg: null, zinc_mg: null, vitamin_a_mcg: null,
          vitamin_c_mg: null, vitamin_d_mcg: null, vitamin_b12_mcg: null, vitamin_e_mg: null,
          vitamin_k_mcg: null, folate_mcg: null, omega3_g: null,
          time: "12:00", source: "manually_edited", note: null, grounding: null,
          serving_unit_options: [{ unit: "bowl", grams_per_unit: 400, quantity: 1 }],
          selected_serving_unit: "bowl",
          selected_serving_quantity: 1,
          constituents: [
            {
              name: "A", calories: 300, protein_g: 30, carbs_g: 10, fat_g: 15, quantity_g: 200,
              emoji: null,
              serving_unit_options: [{ unit: "piece", grams_per_unit: 100, quantity: 2 }],
              selected_serving_unit: "piece",
              selected_serving_quantity: 2,
              sugar_g: 2.34, added_sugar_g: null, fiber_g: 1.8, saturated_fat_g: null,
              monounsaturated_fat_g: null, polyunsaturated_fat_g: null, cholesterol_mg: 50,
              sodium_mg: null, potassium_mg: null, trans_fat_g: null, calcium_mg: null,
              iron_mg: null, magnesium_mg: null, zinc_mg: null, vitamin_a_mcg: null,
              vitamin_c_mcg: null, vitamin_d_mcg: null, vitamin_b12_mcg: null, vitamin_e_mg: null,
              vitamin_k_mcg: null, folate_mcg: null, omega3_g: null, caffeine_mg: 5,
            },
            {
              name: "B", calories: 200, protein_g: 10, carbs_g: 20, fat_g: 5, quantity_g: 200,
              emoji: null, serving_unit_options: [], selected_serving_unit: null, selected_serving_quantity: null,
            },
          ],
        }],
      }],
    }],
  };
  const entries = importDiary(doc, idGen);
  const reExported = exportDiary({
    entries,
    targets: { "2026-01-02": { calories: 2000, proteinG: 150, carbsG: 200, fatG: 60 } },
    dateRange: { start: "2026-01-02", end: "2026-01-02" },
  });
  const item = reExported.days[0].meals[0].items[0];
  assert.equal(item.selected_serving_unit, "bowl");
  assert.equal(item.serving_unit_options[0].grams_per_unit, 400);
  assert.equal(item.constituents.length, 2);
  assert.equal(item.constituents[0].selected_serving_unit, "piece");
  assert.equal(item.constituents[0].serving_unit_options[0].grams_per_unit, 100);
  // Constituent micros round-trip (diary 1.5); nulls stay null.
  assert.equal(entries[0].constituents[0].sugarG, 2.34);
  assert.equal(entries[0].constituents[0].fiberG, 1.8);
  assert.equal(entries[0].constituents[0].cholesterolMg, 50);
  assert.equal(entries[0].constituents[0].caffeineMg, 5);
  assert.equal(entries[0].constituents[0].ironMg, null);
  assert.equal(item.constituents[0].sugar_g, 2.3);
  assert.equal(item.constituents[0].fiber_g, 1.8);
  assert.equal(item.constituents[0].caffeine_mg, 5);
  assert.equal(item.constituents[0].iron_mg, null);
  assert.equal(item.constituents[1].sugar_g, null);
  assert.equal(item.constituents[1].caffeine_mg, null);
});

test("diary 1.7 accepted, newer rejected", () => {
  assert.equal(DIARY_FORMAT_VERSION, "1.6");
  for (const v of ["1.0", "1.1", "1.2", "1.3", "1.4", "1.5", "1.6", "1.7"]) {
    assert.ok(DIARY_IMPORT_VERSIONS.has(v), v);
  }
  const doc = { export: { app: "Chompass", format_version: "1.8" }, days: [] };
  assert.throws(() => importDiary(doc), UnsupportedFormatError);
});

test("diary 1.7 photo refs round-trip into records, exports stay photo-free", () => {
  const doc = {
    export: { app: "Chompass", format_version: "1.7", date_range: { start: "2026-01-02", end: "2026-01-02" } },
    days: [{
      date: "2026-01-02",
      totals: { calories: 500, protein_g: 40, carbs_g: 30, fat_g: 20 },
      targets: { calories: 500, protein_g: 40, carbs_g: 30, fat_g: 20 },
      remaining: { calories: 0, protein_g: 0, carbs_g: 0, fat_g: 0 },
      meals: [{
        type: "lunch",
        items: [
          {
            name: "Photo Salad", calories: 300, protein_g: 10, carbs_g: 20, fat_g: 15,
            time: "12:00", source: "ai_estimated", note: null,
            photos: ["photos/0123456789abcdef.jpg", "  ", "not-a-ref"],
          },
          { name: "Plain Rice", calories: 200, protein_g: 4, carbs_g: 45, fat_g: 1, time: "12:05", source: "manually_edited" },
        ],
      }],
    }],
  };
  const entries = importDiary(doc, idGen);
  const salad = entries.find((e) => e.name === "Photo Salad");
  assert.deepEqual(salad?.photos, ["photos/0123456789abcdef.jpg"]);
  const rice = entries.find((e) => e.name === "Plain Rice");
  assert.equal(rice?.photos, undefined);

  // Web exports remain photo-free (version stays 1.6, no photos key).
  const reExported = exportDiary({
    entries,
    dateRange: doc.export.date_range,
  });
  assert.equal(reExported.export.format_version, DIARY_FORMAT_VERSION);
  for (const day of reExported.days) {
    for (const meal of day.meals) {
      for (const item of meal.items) {
        assert.equal(item.photos, undefined);
      }
    }
  }
});

test("accepts NoFUD app stamp with current format", () => {
  const doc = {
    export: { app: "NoFUD", format_version: DIARY_FORMAT_VERSION, date_range: { start: "2026-07-20", end: "2026-07-20" } },
    days: [{
      date: "2026-07-20",
      totals: { calories: 200, protein_g: 22, carbs_g: 0, fat_g: 12 },
      targets: { calories: 2000, protein_g: 150, carbs_g: 200, fat_g: 60 },
      remaining: { calories: 1800, protein_g: 128, carbs_g: 200, fat_g: 48 },
      meals: [{
        type: "lunch",
        items: [{
          name: "Salmon", quantity_g: 150, calories: 200,
          protein_g: 22, carbs_g: 0, fat_g: 12,
          sugar_g: null, added_sugar_g: null, fiber_g: 1.2, saturated_fat_g: null,
          monounsaturated_fat_g: null, polyunsaturated_fat_g: null, cholesterol_mg: null,
          sodium_mg: null, potassium_mg: null, trans_fat_g: null, calcium_mg: null,
          iron_mg: null, magnesium_mg: null, zinc_mg: null, vitamin_a_mcg: null,
          vitamin_c_mg: null, vitamin_d_mcg: null, vitamin_b12_mcg: null, vitamin_e_mg: null,
          vitamin_k_mcg: null, folate_mcg: null, omega3_g: null,
          time: "12:30", source: "ai_estimated", note: null,
          serving_unit_options: [], selected_serving_unit: null, selected_serving_quantity: null,
          constituents: [],
        }],
      }],
    }],
  };
  const entries = importDiary(doc, idGen);
  assert.equal(entries.length, 1);
  assert.equal(entries[0].name, "Salmon");
  assert.equal(entries[0].fiberG, 1.2);
});

test("accepts app value case-insensitively", () => {
  const doc = { export: { app: "Fud AI", format_version: DIARY_FORMAT_VERSION, date_range: {} }, days: [] };
  assert.doesNotThrow(() => importDiary(doc));
});

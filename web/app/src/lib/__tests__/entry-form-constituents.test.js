// @ts-check
import { test } from "node:test";
import assert from "node:assert/strict";

// Drives the real EntryForm methods with a fake form: just enough DOM for the
// nutrition inputs, the FormData read and the scale refresh.
globalThis.HTMLElement = /** @type {any} */ (class HTMLElement {});
globalThis.customElements = /** @type {any} */ ({ define() {} });
globalThis.FormData = /** @type {any} */ (
  class {
    constructor(form) {
      this.fields = form.fields;
    }
    get(name) {
      return this.fields[name] ?? null;
    }
  }
);

const { EntryForm } = await import("../../components/entry-form.js");
const { ALL_MICRO_KEYS } = await import("../home-nutrients.js");
const { toPrefill } = await import("../saved-meals.js");

const { readFileSync } = await import("node:fs");
const LABEL = JSON.parse(readFileSync(new URL("../../../../../testdata/parity/label-entry.json", import.meta.url), "utf8"));

const NUTRITION = ["calories", "proteinG", "carbsG", "fatG", ...ALL_MICRO_KEYS];

function row(name, grams, calories, extra = {}) {
  return {
    name,
    calories,
    proteinG: 1.234,
    carbsG: 10.456,
    fatG: 2.345,
    servingSizeGrams: grams,
    emoji: null,
    servingUnitOptions: [],
    selectedServingUnit: "g",
    selectedServingQuantity: grams || null,
    ...extra,
  };
}

function porridge(extra = {}) {
  return {
    id: "p1",
    name: "Porridge",
    mealType: "breakfast",
    date: "2026-12-01",
    time: "08:00",
    source: "manual",
    quantityG: 333.3,
    calories: 401,
    proteinG: 12.3456,
    carbsG: 60.789,
    fatG: 9.8765,
    fiberG: 7.6543,
    vitaminCMg: 1.23456,
    servingUnitOptions: [],
    selectedServingUnit: "g",
    selectedServingQuantity: 333.3,
    constituents: [row("Oats", 60, 230), row("Berries", 273.3, 171)],
    ...extra,
  };
}

/** @param {any} entry @param {{fresh?: boolean, change?: boolean, prefs?: any}} [opts] */
function mountForm(entry, opts = {}) {
  const form = /** @type {any} */ (Object.create(EntryForm.prototype));
  form.date = "2026-12-01";
  form.existing = opts.fresh ? null : entry;
  form.prefill = opts.fresh ? entry : null;
  form.nutritionLocked = false;
  form._appPrefs = opts.prefs ?? {};
  form.constituents = [];
  form.render = () => form.applyScaleToNutritionFields();
  const inputs = Object.fromEntries(NUTRITION.map((name) => [name, { name, value: "" }]));
  const formEl = { fields: { name: entry.name, mealType: "breakfast", time: "08:00", note: "" } };
  form.querySelector = (selector) => {
    if (selector === "form") return formEl;
    const named = selector.match(/^\[name="(.+)"\]$/);
    return named ? (inputs[named[1]] ?? null) : null;
  };
  form.querySelectorAll = (selector) => (selector === "[data-nutrition]" ? Object.values(inputs) : []);
  if (opts.change) form.startVariant();
  form.initServingState(entry);
  form.applyScaleToNutritionFields();
  return { form, inputs, fields: formEl.fields };
}

test("savingAnUntouchedEntry_keepsIngredientsAndExactValues", () => {
  const source = porridge();
  const { form } = mountForm(source);
  const saved = form.buildEntryFromForm();
  assert.deepEqual(saved.constituents.map((c) => c.name), ["Oats", "Berries"]);
  assert.equal(saved.calories, 401);
  assert.equal(saved.proteinG, 12.3456);
  assert.equal(saved.vitaminCMg, 1.23456);
});

test("barcode_isKeptRemovedOrLeftOffAChangedMeal", () => {
  const source = { ...porridge(), barcode: "4006381333931" };
  const { form } = mountForm(source);
  assert.equal(form.buildEntryFromForm().barcode, "4006381333931");
  assert.match(form.renderBarcodeRow(), /data-barcode-remove/);
  form.barcode = null;
  assert.equal(form.buildEntryFromForm().barcode, null);
  assert.match(form.renderBarcodeRow(), /data-barcode-input/);
  assert.doesNotMatch(form.renderBarcodeRow(), /data-barcode-remove/);

  const review = mountForm(source, { fresh: true }).form;
  assert.match(review.renderBarcodeRow(), /4006381333931/);
  assert.doesNotMatch(review.renderBarcodeRow(), /data-barcode-remove/);

  assert.equal(mountForm(source, { fresh: true, change: true }).form.ownBarcode, null);
});

/** Empty new-entry form in label mode, with the fixture's values typed in. */
function mountLabel() {
  const { form, inputs } = mountForm({ name: "Spread" }, { fresh: true });
  form.blankStart = true;
  form.per100g = true;
  form.servingReady = false;
  form.initServingState({ name: "Spread" });
  form.applyScaleToNutritionFields();
  for (const [key, wire] of [["calories", "calories"], ["proteinG", "protein_g"], ["sugarG", "sugar_g"]]) {
    inputs[key].value = String(LABEL.per_100g[wire]);
    form.onNutritionEdit(inputs[key]);
  }
  form.setLabelWeight("serving", String(LABEL.serving_weight_g));
  form.setLabelWeight("package", String(LABEL.package_weight_g));
  return { form, inputs };
}

test("labelEntry_savesTheAmountEaten", () => {
  for (const c of LABEL.cases) {
    const { form, inputs } = mountLabel();
    form.selectedServingUnit = c.unit;
    form.applyQuantityText(String(c.quantity));
    assert.equal(Number(inputs.calories.value), LABEL.per_100g.calories, "the fields keep the label values");
    const saved = form.buildEntryFromForm();
    assert.equal(saved.quantityG, c.grams, c.unit);
    assert.equal(saved.calories, c.calories, c.unit);
    assert.ok(Math.abs(saved.proteinG - c.protein_g) < 1e-9, c.unit);
    assert.ok(Math.abs(saved.sugarG - c.sugar_g) < 1e-9, c.unit);
    assert.deepEqual(saved.servingUnitOptions.map((o) => [o.unit, o.gramsPerUnit]), [["serving", 12.5], ["package", 200]]);
  }
});

test("labelEntry_switchingTheModeKeepsTheTypedValues", () => {
  const { form, inputs } = mountLabel();
  form.selectedServingUnit = "serving";
  form.applyQuantityText("1");
  form.setPer100g(false);
  form.applyScaleToNutritionFields();
  assert.equal(Number(inputs.calories.value), 552);
  assert.equal(form.buildEntryFromForm().calories, 552);
  form.setPer100g(true);
  assert.equal(form.buildEntryFromForm().calories, 69);
});

test("labelEntry_clearingTheSelectedWeightKeepsTheAmountInGrams", () => {
  const { form } = mountLabel();
  form.selectedServingUnit = "serving";
  form.applyQuantityText("2");
  form.setLabelWeight("serving", "");
  assert.equal(form.selectedServingUnit, "g");
  assert.equal(form.quantityText, "25");
});

test("savingAfterAPortionChange_keepsIngredients", () => {
  for (const prefs of [{}, { energyUnit: "kj" }]) {
    const { form } = mountForm(porridge(), { prefs });
    form.applyQuantityText("111.7");
    const saved = form.buildEntryFromForm();
    assert.equal(saved.constituents.length, 2);
    assert.ok(Math.abs(saved.proteinG - (12.3456 * 111.7) / 333.3) < 1e-9);
  }
});

test("aRealNutritionEdit_dropsTheBreakdown", () => {
  const { form, inputs } = mountForm(porridge());
  inputs.proteinG.value = "20";
  const saved = form.buildEntryFromForm();
  assert.equal(saved.proteinG, 20);
  assert.equal(saved.fatG, 9.8765);
  assert.deepEqual(saved.constituents, []);
});

test("clearingAnOptionalValue_isAnEdit", () => {
  const { form, inputs } = mountForm(porridge());
  inputs.vitaminCMg.value = "";
  const saved = form.buildEntryFromForm();
  assert.equal(saved.vitaminCMg, null);
});

test("saving_keepsRowsWithUnknownGrams", () => {
  const { form } = mountForm(porridge({ constituents: [row("Oats", 60, 230), row("Honey", 0, 60)] }));
  const saved = form.buildEntryFromForm();
  assert.deepEqual(saved.constituents.map((c) => c.name), ["Oats", "Honey"]);
});

test("toPrefill_copiesTheBreakdownDeeply", () => {
  const source = /** @type {any} */ (
    porridge({
      emoji: "🥣",
      microsCompositionSignature: "berries@820|oats@180",
      constituents: [row("Milk", 200, 90, { servingUnitOptions: [{ unit: "cup", gramsPerUnit: 240, quantity: 0.8 }] })],
    })
  );
  const prefill = /** @type {any} */ (toPrefill(source));
  assert.deepEqual(prefill.constituents, source.constituents);
  assert.equal(prefill.microsCompositionSignature, "berries@820|oats@180");
  assert.equal(prefill.emoji, "🥣");
  prefill.constituents[0].calories = 1;
  prefill.constituents[0].servingUnitOptions[0].unit = "bowl";
  assert.equal(source.constituents[0].calories, 90);
  assert.equal(source.constituents[0].servingUnitOptions[0].unit, "cup");
});

test("toPrefill_leavesTimeAndMealToTheReview", () => {
  const prefill = /** @type {any} */ (toPrefill(/** @type {any} */ (porridge())));
  assert.equal(prefill.time, undefined);
  assert.equal(prefill.mealType, undefined);
});

test("firstIngredient_addsToAFoodWithoutBreakdown", () => {
  const { form } = mountForm(porridge({ constituents: [], quantityG: 300, selectedServingQuantity: 300 }), { fresh: true });
  form.addConstituent(row("Banana", 120, 105));
  assert.deepEqual(form.constituents.map((c) => c.name), ["Porridge", "Banana"]);
  assert.equal(form.baseNutrition.calories, 506);
  assert.equal(form.currentServingGrams(), 420);
});

test("firstIngredient_unknownFoodWeightStaysUnknown", () => {
  const { form } = mountForm(
    porridge({ constituents: [], quantityG: null, selectedServingQuantity: null }),
    { fresh: true },
  );
  form.addConstituent(row("Banana", 120, 105));
  assert.equal(form.constituents[0].servingSizeGrams, 0);
  assert.equal(form.baseNutrition.calories, 506);
  assert.equal(form.currentServingGrams(), 100);
});

test("unknownGramsRow_countsAndSurvivesEditing", () => {
  const { form } = mountForm(
    porridge({ quantityG: 300, selectedServingQuantity: 300, constituents: [row("Oats", 60, 230), row("Honey", 0, 60)] }),
  );
  form.addConstituent(row("Banana", 120, 105));
  assert.equal(form.baseNutrition.calories, 395);
  assert.equal(form.currentServingGrams(), 300);
  form.applyQuantityText("150");
  const saved = form.buildEntryFromForm();
  assert.equal(saved.constituents.length, 3);
  assert.equal(saved.constituents[1].calories, 30);
  // Giving the row a weight keeps its nutrition.
  form.onConstituentQuantityChange(1, "20");
  assert.equal(form.displayConstituents()[1].calories, 30);
  assert.equal(form.displayConstituents()[1].servingSizeGrams, 20);
});

test("portionButtons_areRelativeToTheOriginalEstimate", () => {
  const { form } = mountForm(porridge({ quantityG: 400, selectedServingQuantity: 400, calories: 400, photoEstimate: true }), { fresh: true });
  assert.equal(form.portion, 1);
  form.setPortion(0.5);
  form.setPortion(1.5);
  assert.equal(form.currentServingGrams(), 600);
  assert.equal(form.quantityText, "600");
  form.setPortion(1);
  assert.equal(form.buildEntryFromForm().calories, 400);
  form.applyQuantityText("200");
  assert.equal(form.portion, null);
  form.setPortion(2);
  assert.equal(form.currentServingGrams(), 800);
  // The marker is for the review only and never reaches the diary.
  assert.equal("photoEstimate" in form.buildEntryFromForm(), false);
});

test("changedMeal_proposesANameUntilTheUserEditsIt", () => {
  const source = porridge({ quantityG: 160, selectedServingQuantity: 160, constituents: [row("Oats", 60, 230), row("Berries", 100, 50)] });
  const { form, fields } = mountForm(toPrefill(/** @type {any} */ (source)), { fresh: true });
  form.startVariant();
  form.applyConstituentRows(form.displayConstituents().filter((c) => c.name !== "Berries"));
  fields.name = form.prefill.name;
  form.addConstituent(row("Banana", 120, 105));
  assert.equal(form.prefill.name, "Porridge with Banana");
  fields.name = "My bowl";
  form.addConstituent(row("Honey", 0, 60));
  assert.equal(form.prefill.name, "My bowl");
  const saved = form.buildEntryFromForm();
  assert.equal(saved.calories, 395);
  assert.equal(saved.quantityG, 180);
  assert.notEqual(saved.id, source.id);
  assert.deepEqual(source.constituents.map((c) => c.name), ["Oats", "Berries"]);
});

test("editingAnEntry_keepsFieldsTheFormDoesNotKnow", () => {
  const { form } = mountForm(porridge({ futureField: { a: 1 }, recipeLogId: "log-1" }));
  const saved = form.buildEntryFromForm();
  assert.deepEqual(saved.futureField, { a: 1 });
  assert.equal(saved.recipeLogId, "log-1");
  assert.equal(saved.id, "p1");
});

/** Change mode on a saved food. */
const mountChange = (entry) => mountForm(toPrefill(/** @type {any} */ (entry)), { fresh: true, change: true });
const without = (form, name) => form.applyConstituentRows(form.displayConstituents().filter((c) => c.name !== name));
const oatsAndMilk = (extra = {}) =>
  porridge({ quantityG: 300, selectedServingQuantity: 300, calories: 520, constituents: [row("Oats", 100, 300), row("Milk", 200, 100)], ...extra });

test("change_keepsTheTotalItsRowsDoNotExplain", () => {
  const { form } = mountChange(oatsAndMilk());
  form.addConstituent(row("Banana", 120, 105));
  assert.equal(form.baseNutrition.calories, 625);
  // The unexplained 120 kcal follow the original rows that are left: 3/4 of them.
  without(form, "Milk");
  assert.equal(form.baseNutrition.calories, 495);
  without(form, "Banana");
  assert.equal(form.baseNutrition.calories, 390);
  form.addConstituent(row("Milk", 200, 100));
  assert.equal(form.baseNutrition.calories, 490);
});

test("change_scalesTheUnexplainedPartWithAmountAndPortion", () => {
  const { form } = mountChange(oatsAndMilk());
  form.onConstituentQuantityChange(0, "50");
  assert.equal(form.baseNutrition.calories, 325);
  const half = mountChange(oatsAndMilk()).form;
  half.applyQuantityText("150");
  half.addConstituent(row("Banana", 120, 105));
  assert.equal(half.buildEntryFromForm().calories, 365);
});

test("change_onAPlainFoodAddsAndRemoves", () => {
  const { form } = mountChange(oatsAndMilk({ constituents: [] }));
  form.addConstituent(row("Banana", 120, 105));
  assert.equal(form.baseNutrition.calories, 625);
  without(form, "Banana");
  assert.equal(form.baseNutrition.calories, 520);
});

test("change_sumsRowMicrosAndLeavesNoStaleNote", () => {
  const { form } = mountChange(
    oatsAndMilk({
      sodiumMg: 500,
      potassiumMg: 80,
      microsCompositionSignature: "old",
      constituents: [row("Oats", 100, 300, { sodiumMg: 100 }), row("Milk", 200, 100, { sodiumMg: 360 })],
    }),
  );
  form.onConstituentQuantityChange(1, "100");
  // 500 - 460 = 40 unexplained, 350 of 400 kcal left: 35. Rows: 100 + 180.
  assert.equal(form.baseNutrition.sodiumMg, 315);
  without(form, "Milk");
  const saved = form.buildEntryFromForm();
  assert.equal(saved.sodiumMg, 130);
  assert.equal(saved.potassiumMg, 60);
  assert.equal(saved.microsCompositionSignature, "oats@1000");
});

test("unknownWeight_isNotSavedAsAWeight", () => {
  const stored = porridge({
    quantityG: null, name: "Banana", constituents: [], selectedServingUnit: null, selectedServingQuantity: null,
  });
  const { form } = mountForm(stored);
  assert.equal(form.quantityText, "");
  form.captureFormIntoSource();
  const saved = form.buildEntryFromForm();
  assert.equal(saved.quantityG, null);
  assert.equal(saved.selectedServingQuantity, null);
  assert.deepEqual(saved.servingUnitOptions, []);
  assert.equal(saved.calories, 401);
});

test("unknownWeight_firstAmountIsTheWeightNotAScale", () => {
  const { form } = mountForm(porridge({ quantityG: null, constituents: [], selectedServingUnit: null, selectedServingQuantity: null }));
  for (const text of ["2", "25", "250"]) form.applyQuantityText(text);
  const saved = form.buildEntryFromForm();
  assert.equal(saved.quantityG, 250);
  assert.equal(saved.selectedServingQuantity, 250);
  assert.equal(saved.calories, 401);
});

test("unknownWeight_storedUnitQuantityAndPortionSurvive", () => {
  const { form } = mountForm(
    porridge({
      quantityG: null, constituents: [], selectedServingUnit: "bowl", selectedServingQuantity: 1,
      servingUnitOptions: [{ unit: "bowl", gramsPerUnit: 300, quantity: null }],
    }),
  );
  const saved = form.buildEntryFromForm();
  assert.equal(saved.selectedServingUnit, "bowl");
  assert.equal(saved.selectedServingQuantity, 1);
  assert.deepEqual(saved.servingUnitOptions, [{ unit: "bowl", gramsPerUnit: 300, quantity: null }]);
});

test("changedRecipeWithoutWeights_staysWithoutWeight", () => {
  const recipe = porridge({
    quantityG: null, selectedServingUnit: null, selectedServingQuantity: null, calories: 290,
    constituents: [row("Oats", 0, 230), row("Honey", 0, 60)],
  });
  const { form } = mountChange(recipe);
  form.addConstituent(row("Banana", 120, 105));
  let saved = form.buildEntryFromForm();
  assert.equal(saved.quantityG, null);
  assert.equal(saved.calories, 395);
  form.onConstituentQuantityChange(0, "60");
  form.onConstituentQuantityChange(1, "20");
  saved = form.buildEntryFromForm();
  assert.equal(saved.quantityG, 200);
  assert.equal(saved.calories, 395);
});

test("changedMeal_neverTakesTheNameOfAnotherMix", async () => {
  const source = oatsAndMilk();
  const { form, fields } = mountChange(source);
  form.history = [];
  form.savedFoods = [source, porridge({ name: "Lunch", constituents: [row("Rice", 100, 130)] })];
  assert.equal((await form.entryToLog()).name, "Porridge");
  without(form, "Milk");
  assert.equal(form.prefill.name, "Porridge (2)");
  fields.name = "porridge";
  assert.equal((await form.entryToLog()).name, "porridge (2)");
  fields.name = "Lunch";
  assert.equal((await form.entryToLog()).name, "Lunch (2)");
  fields.name = "My bowl";
  assert.equal((await form.entryToLog()).name, "My bowl");
});

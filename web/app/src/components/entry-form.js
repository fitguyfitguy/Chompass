// @ts-check
import { captureRerender } from "../lib/ui/rerender.js";
import { foodEntries, prefs } from "../lib/db.js";
import { subpageBar, bindSubpageBack } from "../lib/ui/subpage.js";
import { deleteEntryWithUndo } from "../lib/ui/entry-undo.js";
import { openIngredientPicker } from "../lib/ui/ingredient-picker.js";
import { foodAsConstituent, freeVariantName, seedBaseRow, toppingSuggestions, variantName } from "../lib/meal-variants.js";
import { changedTotals, markOriginals } from "../lib/meal-change.js";
import { listRecipes, recipeAsFood } from "../lib/recipes.js";
import { guessMealTypeFromPrefs } from "../lib/meal-schedule.js";
import { duplicatedForLogging, recentTemplatesFrom, toggleFavorite, isFavorite, listFavorites, updateFavorite, upsertFavorite, favoriteNameTaken, favoriteKey, moveBarcode, ownFoodForBarcode } from "../lib/saved-meals.js";
import { normalizeBarcodeCode } from "../lib/chompass-core/barcode-code.js";
import {
  withLabelWeights,
  ensureServingUnits,
  pickerOptions,
  optionMatching,
  isGramUnit,
  parseQuantity,
  formatQuantity,
  formatGramsDisplay,
  scaleNutrition,
  heuristicOptions,
  normalizedOptions,
  displayUnit,
  optionId,
  applyQuantityInput,
  isQuantityExpression,
} from "../lib/chompass-core/serving-units.js";
import {
  scaleAllConstituents,
  commitConstituentDisplayEdit,
  scaleConstituent,
  hasNutrition,
} from "../lib/chompass-core/constituents.js";
import { microsCompositionSignature, microsStaleFor } from "../lib/chompass-core/micros-composition.js";
import { gapReport, fillMissingFrom } from "../lib/chompass-core/entry-gaps.js";
import { FILL_GAPS_ENABLED } from "../lib/fill-gaps.js";
import {
  ALL_MICRO_KEYS,
  NUTRITION_DETAIL_MICROS,
  nutrientGoal,
  nutritionGoalPercent,
} from "../lib/home-nutrients.js";
import { ANALYSIS_PHASE, isAbortError } from "../lib/ai/analysis-phase.js";
// The real AI request stack (food-analyze, key-storage, correct-diff) is
// imported dynamically in onCorrectWithAi — the demo hero's review sheet
// never triggers it. See demo/demo-main.js.
import { progressiveCardHtml } from "../lib/ui/analyze-overlay.js";
import { t, formatNumber } from "../lib/i18n/index.js";
import { energyQuantity, energyToKcal, energyUnitFromPrefs, energyUnitLabel } from "../lib/energy-format.js";

function culinaryUnitLabels() {
  return {
    cup: [t("unit.cup"), t("unit.cup_plural")],
    tbsp: [t("unit.tbsp"), t("unit.tbsp")],
    tsp: [t("unit.tsp"), t("unit.tsp")],
  };
}
import {
  addToProgressiveMeal,
  hasProgressiveMealItems,
} from "../lib/progressive-meal.js";
import { escapeHtml, escapeAttr } from "../lib/ui/html.js";
import { todayIso } from "../lib/date.js";

/**
 * Collapsible Open Food Facts product-information card for barcode entries
 * (package size, scores, allergens, labels, ingredients + attribution).
 * Rows mirror the Android FoodProductMetadataCard.
 * @param {Record<string, any>} meta
 */
function offDetailsCard(meta) {
  /** @param {string} key @param {string} value */
  const row = (key, value) =>
    `<div class="entry-off-row"><span>${escapeHtml(t(key))}</span><strong>${escapeHtml(value)}</strong></div>`;
  const rows = [
    meta.barcode ? row("product.barcode", String(meta.barcode)) : "",
    meta.packageQuantity ? row("product.package", String(meta.packageQuantity)) : "",
    meta.nutriScore ? row("product.nutriScore", String(meta.nutriScore)) : "",
    meta.novaGroup != null ? row("product.novaGroup", String(meta.novaGroup)) : "",
    meta.ecoScore ? row("product.ecoScore", String(meta.ecoScore)) : "",
    meta.allergens?.length ? row("product.allergens", meta.allergens.join(", ")) : "",
    meta.traces?.length ? row("product.mayContain", meta.traces.join(", ")) : "",
    meta.labels?.length ? row("product.labels", meta.labels.join(", ")) : "",
    meta.categories?.length ? row("product.categories", meta.categories.join(", ")) : "",
  ].join("");
  return `
    <details class="micros-details entry-off-details">
      <summary>${escapeHtml(t("product.information"))}</summary>
      <div class="entry-off-card">
        ${rows}
        ${
          meta.ingredientsText
            ? `<div class="entry-off-ingredients"><span>${escapeHtml(t("product.ingredientLabel"))}</span><p>${escapeHtml(meta.ingredientsText)}</p></div>`
            : ""
        }
        <a class="entry-off-attribution" href="https://world.openfoodfacts.org/product/${encodeURIComponent(String(meta.barcode ?? ""))}" target="_blank" rel="noopener noreferrer">${escapeHtml(t("product.attribution"))}</a>
      </div>
    </details>`;
}

const MICRO_FIELDS = [
  ["sugarG", "entry.micro.sugar_g"],
  ["addedSugarG", "entry.micro.added_sugar_g"],
  ["saturatedFatG", "entry.micro.sat_fat_g"],
  ["monounsaturatedFatG", "entry.micro.mono_fat_g"],
  ["polyunsaturatedFatG", "entry.micro.poly_fat_g"],
  ["transFatG", "entry.micro.trans_fat_g"],
  ["cholesterolMg", "entry.micro.cholesterol_mg"],
  ["sodiumMg", "entry.micro.sodium_mg"],
  ["potassiumMg", "entry.micro.potassium_mg"],
  ["calciumMg", "entry.micro.calcium_mg"],
  ["ironMg", "entry.micro.iron_mg"],
  ["magnesiumMg", "entry.micro.magnesium_mg"],
  ["zincMg", "entry.micro.zinc_mg"],
  ["vitaminAMcg", "entry.micro.vitamin_a_mcg"],
  ["vitaminCMg", "entry.micro.vitamin_c_mg"],
  ["vitaminDMcg", "entry.micro.vitamin_d_mcg"],
  ["vitaminB12Mcg", "entry.micro.vitamin_b12_mcg"],
  ["vitaminEMg", "entry.micro.vitamin_e_mg"],
  ["vitaminKMcg", "entry.micro.vitamin_k_mcg"],
  ["folateMcg", "entry.micro.folate_mcg"],
  ["omega3G", "entry.micro.omega3_g"],
  ["caffeineMg", "entry.micro.caffeine_mg"],
];

const NUTRITION_KEYS = ["calories", "proteinG", "carbsG", "fatG", "fiberG", ...ALL_MICRO_KEYS.filter((k) => k !== "fiberG")];

/** Portions offered for a photo estimate, relative to the original estimate. */
const PORTIONS = [
  { factor: 0.5, label: "½" },
  { factor: 0.75, label: "¾" },
  { factor: 1, label: "1" },
  { factor: 1.5, label: "1½" },
  { factor: 2, label: "2" },
];

/**
 * Text a nutrition input shows for a stored value. Shared by rendering and
 * edit detection, so rounding for display never counts as an edit.
 * @param {string} key
 * @param {number|null|undefined} value scaled model value
 * @param {"kcal"|"kj"} energyUnit
 */
function nutritionText(key, value, energyUnit) {
  if (value == null) return "";
  if (key === "calories") return String(Math.round(energyQuantity(Math.round(Number(value)), energyUnit)));
  return formatQuantity(Number(value));
}

/** AI mode pins handed to the NEXT mounted EntryForm (diary ⋮ Fill missing
 * opens the edit sheet with Fill preselected). The router recreates the
 * element per navigation, so the pin rides on a one-shot module handoff. */
let aiModePinHandoff = null;

/** @param {"fill"|"reanalyze"|"recalculate"} mode */
export function pinEntryAiMode(mode) {
  aiModePinHandoff = mode;
}

function consumeEntryAiPin() {
  const mode = aiModePinHandoff;
  aiModePinHandoff = null;
  return mode;
}

/** Display labels for an entry's missing macro + micro fields (scan line). */
function missingFieldLabels(gaps) {
  const macroLabels = {
    calories: t("diary.calories"),
    proteinG: t("day_types.protein_g"),
    carbsG: t("day_types.carbs_g"),
    fatG: t("day_types.fat_g"),
  };
  const labels = gaps.missingMacros.map((m) => macroLabels[m]);
  const microSet = new Set(gaps.missingMicros);
  const microLabels = [];
  for (const [modelKey, labelKey] of MICRO_FIELDS) {
    if (microSet.has(modelKey)) microLabels.push(t(labelKey));
  }
  // Canonical ItemDto micro order puts fiber third (after sugar/added sugar).
  if (microSet.has("fiberG")) microLabels.splice(2, 0, t("entry.fiber_g"));
  labels.push(...microLabels);
  return labels.join(", ");
}

/** Manual food entry review/edit form. Also the landing spot for AI/barcode
 * prefill — those flows populate the same fields; the user always confirms
 * before save (never auto-committed). Section order mirrors Android FoodResultSheet. */
export class EntryForm extends HTMLElement {
  connectedCallback() {
    const params = new URLSearchParams(location.hash.split("?")[1] ?? "");
    this.date = params.get("date") ?? todayIso();
    this.fromSaved = params.get("fromSaved") === "1";
    /** Code from a scan no database knew, or null once removed here; undefined = as stored.
     * @type {string|null|undefined} */
    this.barcode = normalizeBarcodeCode(params.get("barcode") ?? "") ?? undefined;
    // Codeberg #66: #/entry/favorite/<id> edits a stored favorite (saved-foods
    // library) instead of a diary row. Parsed first so the plain entry regex
    // doesn't swallow "favorite/<id>" as an entry id.
    this.favoriteId = location.hash.match(/#\/entry\/favorite\/([^/?]+)/)?.[1] ?? null;
    this.favoriteMode = Boolean(this.favoriteId);
    this.entryId = this.favoriteId
      ? null
      : (location.hash.match(/#\/entry\/([^/?]+)/)?.[1] ?? null);
    this.existing = null;
    /** @type {Record<string, any>|null} */
    this.prefill = null;
    /** Changing a saved food: the original mix and the name we last proposed.
     * @type {{original: {name: string, constituents: import('../lib/chompass-core/models.js').FoodConstituent[]} & Record<string, any>, autoName: string}|null} */
    this.variant = null;
    /** Rows and totals the change started from, at the base serving.
     * @type {import('../lib/meal-change.js').ChangeBaseline|null} */
    this.changeBase = null;
    /** Saved foods whose names a changed meal must not take over.
     * @type {Record<string, any>[]|null} */
    this.savedFoods = null;
    /** @type {import('../lib/chompass-core/models.js').FoodEntry[]|null} */
    this.history = null;
    /** Chosen photo portion; null after a manual amount edit. @type {number|null} */
    this.portion = 1;
    this.nameError = "";
    this.nutritionLocked = false;
    /** @type {Record<string, number|null>|null} */
    this.baseNutrition = null;
    this.baseGrams = 100;
    /** @type {import('../lib/chompass-core/serving-units.js').ServingUnitOption[]} */
    this.servingUnitOptions = [];
    this.selectedServingUnit = "g";
    this.quantityText = "100";
    this.servingReady = false;
    /** @type {import('../lib/chompass-core/models.js').FoodConstituent[]} */
    this.constituents = [];
    this.constituentsExpanded = false;
    this.correctNote = "";
    this.correcting = false;
    /** @type {string|null} */
    this.correctPhase = null;
    /** @type {import('../lib/ai/partial-json.js').PartialFoodEstimate|null} */
    this.correctPartial = null;
    /** @type {{label: string, before: string, after: string}[]} */
    this.correctDiff = [];
    this.correctError = "";
    /** @type {AbortController|null} */
    this.correctAbort = null;
    /** Smart-default override consumed from pinEntryAiMode; a user pill tap
     * re-pins it for this instance. */
    this.pinnedAiMode = consumeEntryAiPin();
    const prefillRaw = params.get("prefill");
    if (prefillRaw && (!this.entryId || this.entryId === "new")) {
      try {
        // URLSearchParams already decodes. A second decodeURIComponent throws
        // URIError on OFF metadata (percent bytes in traces/image URLs) and
        // the form opens empty.
        this.prefill = JSON.parse(prefillRaw);
        this.nutritionLocked = Boolean(this.prefill?.source && this.prefill.source !== "manual");
      } catch {
        this.prefill = null;
      }
    }
    this.blankStart = !this.prefill && (!this.entryId || this.entryId === "new") && !this.favoriteMode;
    /** Label entry (#236): the nutrition fields hold values per 100 g, whatever the amount. */
    this.per100g = this.blankStart && this.barcode !== undefined;
    if (this.prefill && params.get("change") === "1") this.startVariant();
    this.render();
  }

  /** Change mode: remember the saved food before the form edits the prefill. */
  startVariant() {
    const name = String(this.prefill?.name ?? "").trim();
    this.variant = {
      original: { ...this.prefill, name, constituents: cloneConstituents(this.prefill?.constituents) },
      autoName: name,
    };
  }

  /** Diary history and saved foods, for suggestions and free names. */
  async loadChangeContext() {
    if (!this.variant || (this.history && this.savedFoods)) return;
    const [history, favorites, recipes] = await Promise.all([foodEntries.all(), listFavorites(), listRecipes()]);
    this.history = history;
    this.savedFoods = [
      ...recentTemplatesFrom(history, Number.POSITIVE_INFINITY),
      ...favorites,
      ...recipes.map(recipeAsFood),
    ];
  }

  disconnectedCallback() {
    this._picker?.close();
    this._picker = null;
  }

  /** The entry under review: a stored row, or a prefill not saved yet. */
  get draft() {
    return this.existing ?? this.prefill;
  }

  /** Code a scan finds this food by. A changed meal is another food and has none. */
  get ownBarcode() {
    if (this.variant) return null;
    return this.barcode === undefined ? (this.draft?.barcode ?? null) : this.barcode;
  }

  renderBarcodeRow() {
    const code = this.ownBarcode;
    // A review logs a copy: changing the code there would leave the saved food as it was.
    const editable = !this.variant && (this.existing || this.barcode !== undefined);
    if (!editable) {
      if (!code) return "";
      return `
      <div class="entry-off-row" data-barcode-row>
        <span>${escapeHtml(t("product.barcode"))}</span> <strong>${escapeHtml(code)}</strong>
      </div>`;
    }
    // A product from Open Food Facts shows its code on the product card.
    if (!code && this.existing?.productMetadata?.barcode) return "";
    return `
      <div class="field" data-barcode-row>
        <label for="ownBarcode">${escapeHtml(t("product.barcode"))}</label>
        <input id="ownBarcode" type="text" inputmode="numeric" autocomplete="off" value="${escapeAttr(code ?? "")}" data-barcode-input />
        <p class="entry-photo-estimate" data-barcode-note hidden></p>
        <div class="btn-row">
          <button type="button" class="btn btn--ghost btn--sm" data-barcode-scan>${escapeHtml(t("entry.barcode_scan"))}</button>
          ${code ? `<button type="button" class="btn btn--ghost btn--sm" data-barcode-remove>${escapeHtml(t("entry.barcode_remove"))}</button>` : ""}
        </div>
      </div>`;
  }

  /** Redraw only the barcode row, so typed values elsewhere stay. */
  replaceBarcodeRow() {
    const row = this.querySelector("[data-barcode-row]");
    if (!row) return;
    row.outerHTML = this.renderBarcodeRow();
    this.bindBarcodeHandlers();
  }

  bindBarcodeHandlers() {
    const input = /** @type {HTMLInputElement|null} */ (this.querySelector("[data-barcode-input]"));
    if (!input) return;
    input.addEventListener("change", () => {
      const text = input.value.trim();
      const code = text ? normalizeBarcodeCode(text) : null;
      // Saving checks the form's validity, so a wrong code cannot get lost silently.
      input.setCustomValidity(text && !code ? t("entry.barcode_invalid") : "");
      if (text && !code) {
        input.reportValidity();
        return;
      }
      this.barcode = code;
      this.replaceBarcodeRow();
    });
    this.querySelector("[data-barcode-remove]")?.addEventListener("click", () => {
      this.barcode = null;
      this.replaceBarcodeRow();
    });
    this.querySelector("[data-barcode-scan]")?.addEventListener("click", () => void this.scanBarcode());
    void this.showBarcodeOwner();
  }

  /** Says which other food has the code now; saving moves it (see moveBarcode). */
  async showBarcodeOwner() {
    const code = this.ownBarcode;
    if (!code) return;
    const owner = await ownFoodForBarcode(code);
    const note = /** @type {HTMLElement|null} */ (this.querySelector("[data-barcode-note]"));
    if (!note || !owner || code !== this.ownBarcode) return;
    if (this.existing && (owner.id === this.existing.id || favoriteKey(owner) === favoriteKey(this.existing))) return;
    note.textContent = t("entry.barcode_moves", { name: owner.name });
    note.hidden = false;
  }

  /** The scanner in a dialog on top of the form, so nothing typed is lost. */
  async scanBarcode() {
    await import("./barcode-scanner.js");
    const dialog = document.createElement("dialog");
    dialog.className = "barcode-dialog";
    const scanner = /** @type {any} */ (document.createElement("barcode-scanner"));
    scanner.onPick = (/** @type {string|null} */ code) => {
      dialog.close();
      if (!code) return;
      this.barcode = code;
      this.replaceBarcodeRow();
    };
    dialog.addEventListener("close", () => dialog.remove());
    dialog.append(scanner);
    // Not inside this form: the scanner has a form of its own.
    this.append(dialog);
    dialog.showModal();
  }

  /** @param {Record<string, any>} next */
  setDraft(next) {
    if (this.existing) this.existing = /** @type {any} */ (next);
    else this.prefill = next;
  }

  /**
   * Snapshot base nutrition + serving state from a source entry/prefill.
   * @param {Record<string, any>} e
   */
  initServingState(e) {
    const ensured = ensureServingUnits({
      name: e.name,
      quantityG: e.quantityG,
      servingUnitOptions: e.servingUnitOptions,
      selectedServingUnit: e.selectedServingUnit,
      selectedServingQuantity: e.selectedServingQuantity,
    });
    this.servingUnitOptions = ensured.servingUnitOptions;
    this.selectedServingUnit = ensured.selectedServingUnit;
    this.baseGrams = ensured.quantityG > 0 ? ensured.quantityG : 100;
    // No stored weight: the amount field stays empty and the 100 g base is only
    // internal. The blank manual form shows 100 g as its default instead.
    this.gramsAssumed = !(Number(e.quantityG) > 0) && !this.blankStart;
    this.storedAmount = {
      quantityG: null,
      servingUnitOptions: e.servingUnitOptions ?? [],
      selectedServingUnit: e.selectedServingUnit ?? null,
      selectedServingQuantity: e.selectedServingQuantity ?? null,
    };
    this.portion = 1;
    this.quantityText = this.gramsAssumed
      ? ""
      : formatQuantity(
          ensured.selectedServingQuantity != null && ensured.selectedServingQuantity > 0
            ? ensured.selectedServingQuantity
            : this.baseGrams / (optionMatching(this.selectedServingUnit, this.servingUnitOptions).gramsPerUnit || 1),
        );
    this.weightWasUnknown = this.gramsAssumed;
    // Committed resolved serving grams — the source of truth that relative
    // edits / expressions resolve against (mirrors Android servingGrams).
    this.servingGrams = this.baseGrams;
    /** @type {Record<string, number|null>} */
    const base = {
      calories: Number(e.calories ?? 0),
      proteinG: Number(e.proteinG ?? 0),
      carbsG: Number(e.carbsG ?? 0),
      fatG: Number(e.fatG ?? 0),
      fiberG: e.fiberG == null || e.fiberG === "" ? null : Number(e.fiberG),
    };
    for (const key of ALL_MICRO_KEYS) {
      if (key === "fiberG") continue;
      const v = e[key];
      base[key] = v == null || v === "" ? null : Number(v);
    }
    this.baseNutrition = base;
    this.constituents = cloneConstituents(e.constituents);
    if (this.variant) {
      this.constituents = markOriginals(this.constituents);
      this.changeBase = { rows: this.constituents.filter((c) => c.name?.trim()), totals: { ...base } };
    }
    if (this.constituents.length > 0) this.constituentsExpanded = true;
    this.servingReady = true;
  }

  /** Display-space constituent rows (scaled to current serving). */
  displayConstituents() {
    return scaleAllConstituents(this.constituents, this.currentScale());
  }

  currentServingGrams() {
    // Committed resolved grams (updated on every quantity edit) are the
    // source of truth; the fallback only covers the pre-initialisation state.
    if (this.servingGrams != null && this.servingGrams > 0) return this.servingGrams;
    const option = optionMatching(this.selectedServingUnit, this.servingUnitOptions);
    const qty = parseQuantity(this.quantityText);
    if (qty == null || qty <= 0) return this.baseGrams;
    return qty * option.gramsPerUnit;
  }

  /**
   * Resolve the current quantity text against the committed serving grams:
   * deltas and expressions use the committed value as their base; plain
   * numbers parse as-is. Mirrors Android ServingUnitOption.applyDeltaInput.
   * @returns {number|null}
   */
  resolvedQuantity() {
    const option = optionMatching(this.selectedServingUnit, this.servingUnitOptions);
    const known = this.gramsAssumed ? 0 : this.servingGrams;
    const current = option.gramsPerUnit > 0 ? known / option.gramsPerUnit : known;
    return applyQuantityInput(this.quantityText, current);
  }

  /**
   * Apply a quantity-text edit: resolve against the committed grams, commit
   * the resolved grams, refresh scale fields and the "=" preview. Deltas and
   * expressions stay visible while typing and commit on blur (Android
   * collapses deltas immediately; the PWA keeps them visible for parity of
   * expression UX and to avoid mid-typing collapse swallowing digits).
   * @param {string} text
   * @returns {number|null}
   */
  applyQuantityText(text) {
    this.quantityText = text;
    if (this.portion != null) {
      this.portion = null;
      this.querySelectorAll("[data-portion]").forEach((btn) => btn.setAttribute("aria-pressed", "false"));
    }
    const resolved = this.resolvedQuantity();
    if (resolved != null && resolved > 0) {
      this.gramsAssumed = false;
      const option = optionMatching(this.selectedServingUnit, this.servingUnitOptions);
      this.servingGrams = resolved * option.gramsPerUnit;
      // The first weight of a food without one describes its nutrition as it
      // stands; there was no real amount to scale from.
      if (this.weightWasUnknown) this.baseGrams = this.servingGrams;
    }
    this.applyScaleToNutritionFields();
    this.updateQuantityPreview();
    return resolved;
  }

  /**
   * Portion of the original photo estimate. baseGrams is that estimate (kept
   * current by ingredient edits), so repeated taps never add up.
   * @param {number} factor
   */
  setPortion(factor) {
    this.servingGrams = this.baseGrams * factor;
    this.quantityText = this.amountText(this.servingGrams);
    this.portion = factor;
    this.captureFormIntoSource();
    this.render();
  }

  /** Amount field text for a weight; empty while the weight is unknown. @param {number} grams */
  amountText(grams) {
    if (this.gramsAssumed) return "";
    const option = optionMatching(this.selectedServingUnit, this.servingUnitOptions);
    return formatQuantity(option.gramsPerUnit > 0 ? grams / option.gramsPerUnit : grams);
  }

  /** Live "= result" hint for pending deltas / expressions. */
  updateQuantityPreview() {
    const el = /** @type {HTMLElement|null} */ (this.querySelector("[data-qty-result]"));
    if (!el) return;
    const isDelta = /^[+\-−]/.test(this.quantityText.trim());
    const resolved = this.resolvedQuantity();
    if ((isQuantityExpression(this.quantityText) || isDelta) && resolved != null && resolved > 0) {
      el.textContent = `= ${formatQuantity(resolved)}`;
      el.hidden = false;
    } else {
      el.hidden = true;
    }
  }

  /** Collapse a pending delta / expression to its resolved number on blur. */
  commitQuantityExpression(qtyInput) {
    const isDelta = /^[+\-−]/.test(this.quantityText.trim());
    if (!isQuantityExpression(this.quantityText) && !isDelta) return;
    const resolved = this.resolvedQuantity();
    if (resolved == null || resolved <= 0) return;
    const formatted = formatQuantity(resolved);
    if (formatted === this.quantityText.trim()) return;
    this.quantityText = formatted;
    if (qtyInput) qtyInput.value = formatted;
    this.applyScaleToNutritionFields();
    this.updateQuantityPreview();
  }

  currentScale() {
    return this.baseGrams > 0 ? this.currentServingGrams() / this.baseGrams : 1;
  }

  /** Factor from the stored base to the values the nutrition fields show. */
  nutritionScale() {
    return this.per100g ? 100 / this.baseGrams : this.currentScale();
  }

  /** Changes what the typed values stand for; the values themselves stay. @param {boolean} on */
  setPer100g(on) {
    if (this.per100g === on) return;
    const before = this.nutritionScale();
    this.per100g = on;
    const factor = before / this.nutritionScale();
    for (const [key, value] of Object.entries(this.baseNutrition ?? {})) {
      if (value != null) /** @type {any} */ (this.baseNutrition)[key] = value * factor;
    }
  }

  /**
   * Weight of a serving or package from the label. @param {"serving"|"package"} unit
   * @param {string} text
   */
  setLabelWeight(unit, text) {
    const weight = parseQuantity(text);
    const grams = this.currentServingGrams();
    const rest = this.servingUnitOptions.filter((o) => optionId(o) !== unit);
    const other = (/** @type {string} */ id) => rest.find((o) => optionId(o) === id)?.gramsPerUnit ?? null;
    this.servingUnitOptions = withLabelWeights(
      rest,
      unit === "serving" ? weight : other("serving"),
      unit === "package" ? weight : other("package"),
    );
    if (this.selectedServingUnit !== unit) return;
    const qty = parseQuantity(this.quantityText);
    if (weight != null && weight > 0 && qty != null) {
      this.servingGrams = qty * weight;
    } else {
      this.selectedServingUnit = "g";
      this.quantityText = this.amountText(grams);
    }
  }

  renderLabelMode() {
    if (!this.blankStart) return "";
    const segment = (/** @type {boolean} */ on, /** @type {string} */ key) =>
      `<button type="button" class="metric-toggle__segment${this.per100g === on ? " is-active" : ""}" data-per-100g="${on}" aria-pressed="${this.per100g === on}">${escapeHtml(t(key))}</button>`;
    return `
          <div class="metric-toggle" role="group" aria-label="${escapeAttr(t("entry.nutrition"))}">
            ${segment(false, "entry.values_amount")}
            ${segment(true, "entry.values_per_100g")}
          </div>`;
  }

  renderLabelWeights() {
    if (!this.per100g) return "";
    const field = (/** @type {string} */ unit, /** @type {string} */ key) => {
      const grams = this.servingUnitOptions.find((o) => optionId(o) === unit)?.gramsPerUnit;
      return `
            <div class="field">
              <label for="weight-${unit}">${escapeHtml(t(key))}</label>
              <input id="weight-${unit}" type="text" inputmode="decimal" autocomplete="off" data-label-weight="${unit}" value="${grams ? escapeAttr(formatQuantity(grams)) : ""}" />
            </div>`;
    };
    return `
          <div class="field-row">${field("serving", "entry.serving_weight")}${field("package", "entry.package_weight")}
          </div>`;
  }

  /** What gets logged, since the fields show values per 100 g. */
  labelResultText() {
    if (!this.per100g) return "";
    const unit = energyUnitFromPrefs(this._appPrefs);
    const { calories } = scaleNutrition(this.baseNutrition ?? {}, this.currentScale());
    return t("entry.label_result", {
      energy: `${formatNumber(energyQuantity(calories ?? 0, unit))} ${energyUnitLabel(unit)}`,
      grams: formatNumber(Number(formatGramsDisplay(this.currentServingGrams())), { maximumFractionDigits: 2 }),
    });
  }

  async render() {
    const rr = captureRerender(this);
    if (this.entryId && this.entryId !== "new" && !this.existing) {
      const all = await foodEntries.byDate(this.date);
      this.existing = all.find((e) => e.id === this.entryId) ?? null;
    }
    if (this.favoriteId && !this.existing) {
      this.existing = (await listFavorites()).find((f) => f.id === this.favoriteId) ?? null;
    }
    await this.loadChangeContext();
    const appPrefs = await prefs.load();
    this._appPrefs = appPrefs;
    const e = this.existing ?? this.prefill ?? {};
    if (!this.servingReady) this.initServingState(e);

    const defaultMeal = e.mealType || guessMealTypeFromPrefs(appPrefs);
    const isNew = !this.existing;
    const title = this.favoriteMode
      ? t("entry.title_edit_saved_food")
      : this.existing
        ? t("entry.title_edit_entry")
        : this.prefill
          ? t("entry.title_review_food")
          : t("entry.title_log_food");
    const progressiveActive = !this.existing && hasProgressiveMealItems();
    const primaryLabel = this.existing
      ? t("action.save")
      : progressiveActive
        ? t("progressive_meal.add_to_meal")
        : t("action.log");
    const fav = this.existing ? await isFavorite(this.existing) : false;
    const scaled = scaleNutrition(/** @type {Record<string, unknown>} */ (this.baseNutrition ?? {}), this.nutritionScale());
    const lockAttr = this.nutritionLocked ? "readonly" : "";
    const lockClass = this.nutritionLocked ? "is-locked" : "";
    const picker = pickerOptions(this.servingUnitOptions);
    const selectedOption = optionMatching(this.selectedServingUnit, this.servingUnitOptions);
    const qtyNum = parseQuantity(this.quantityText);
    const showTotal = !this.gramsAssumed && !isGramUnit(selectedOption);
    const servingGrams = this.currentServingGrams();
    // App-generated "serving" unit (OFF barcode / AI fallback) is English in the
    // model; display the localized label(s) instead (unit.serving / _plural).
    const servingLabel = t("unit.serving");
    const servingPluralLabel = t("unit.serving_plural");
    const packageLabel = t("unit.package");
    const packagePluralLabel = t("unit.package_plural");
    const offMeta = e.productMetadata ?? null;
    const energyUnit = energyUnitFromPrefs(appPrefs);
    /** @param {string} key */
    const shown = (key) => nutritionText(key, scaled[key], energyUnit);
    const constituentsHtml = this.renderConstituentsSection(appPrefs.optionalNutrientGoals);

    this.innerHTML = `
      ${subpageBar(title, { backHref: "#/home" })}
      ${
        this.fromSaved && !this.favoriteMode
          ? `<p style="color:var(--muted);font-size:0.85rem;margin:0 1rem 0.75rem;">${escapeHtml(t("entry.saved_meal_review_hint"))}</p>`
          : ""
      }
      <form class="entry-form entry-form--review" novalidate>
        <section class="entry-section">
          <h2 class="entry-section__title">${escapeHtml(t("entry.food_details"))}</h2>
          <div class="field">
            <label for="name">${escapeHtml(t("entry.constituents.name"))}</label>
            <input id="name" name="name" required value="${e.name ? escapeAttr(e.name) : ""}" />
          </div>
          ${this.nameError ? `<p class="entry-form__error" role="alert">${escapeHtml(this.nameError)}</p>` : ""}
          ${
            e.note && isNew
              ? `<p class="entry-ai-note">${escapeHtml(String(e.note))}</p>`
              : ""
          }
          ${
            offMeta?.imageUrl
              ? `<a class="entry-off-thumb-link" href="https://world.openfoodfacts.org/product/${encodeURIComponent(String(offMeta.barcode ?? ""))}" target="_blank" rel="noopener noreferrer"><img class="entry-off-thumb" src="${escapeAttr(offMeta.imageUrl)}" alt="${escapeAttr(t("product.attribution"))}" loading="lazy" onerror="this.closest('a') ? this.closest('a').remove() : this.remove()"></a>`
              : ""
          }
          ${offMeta?.hasDisplayDetails ? offDetailsCard(offMeta) : ""}
          ${this.renderBarcodeRow()}
        </section>

        ${this.variant ? constituentsHtml : ""}

        <section class="entry-section entry-section--serving">
          <h2 class="entry-section__title">${escapeHtml(t("entry.serving"))}</h2>
          ${e.photoEstimate && isNew ? this.renderPortions() : ""}
          ${this.renderLabelWeights()}
          <div class="serving-quantity-card" data-serving-card>
            <div class="serving-quantity-card__row">
              <span class="serving-quantity-card__label">${escapeHtml(t("entry.constituents.quantity"))}</span>
              <div class="serving-quantity-card__controls">
                <input
                  id="servingQuantity"
                  name="servingQuantity"
                  class="serving-quantity-card__qty"
                  type="text"
                  inputmode="decimal"
                  autocomplete="off"
                  value="${escapeAttr(this.quantityText)}"
                  aria-label="${escapeAttr(t("entry.serving_quantity_aria"))}"
                />
                <select id="servingUnit" name="servingUnit" class="serving-quantity-card__unit" aria-label="${escapeAttr(t("entry.serving_unit_aria"))}">
                  ${picker
                    .map((opt) => {
                      const id = optionId(opt);
                      const label = displayUnit(opt, id === this.selectedServingUnit ? qtyNum : null, servingLabel, servingPluralLabel, packageLabel, packagePluralLabel, culinaryUnitLabels());
                      return `<option value="${escapeAttr(id)}" ${id === this.selectedServingUnit ? "selected" : ""}>${escapeHtml(label)}</option>`;
                    })
                    .join("")}
                </select>
              </div>
            </div>
            <div class="serving-quantity-card__calc">
              ${["+", "-", "×", "÷"]
                .map(
                  (op) =>
                    `<button type="button" class="serving-quantity-card__op" data-qty-op="${op}" aria-label="${escapeAttr(t("entry.insert_op_aria", { op }))}">${op}</button>`
                )
                .join("")}
              <span class="serving-quantity-card__result" data-qty-result hidden></span>
            </div>
            ${
              showTotal
                ? `<div class="serving-quantity-card__total">
                     <span>${escapeHtml(t("entry.total"))}</span>
                     <span data-serving-total>~${formatGramsDisplay(servingGrams)} g</span>
                   </div>`
                : ""
            }
          </div>
          <input type="hidden" name="quantityG" id="quantityG" value="${this.gramsAssumed ? "" : servingGrams}" />
        </section>

        <section class="entry-section ${lockClass}">
          <div class="entry-section__head">
            <h2 class="entry-section__title">${escapeHtml(t("entry.nutrition"))}</h2>
            ${
              `<button type="button" class="btn btn--ghost btn--sm" data-toggle-lock>${escapeHtml(this.nutritionLocked ? t("entry.unlock") : t("entry.lock"))}</button>`
            }
          </div>
          ${this.renderLabelMode()}
          <div class="field-row">
            <div class="field">
              <label for="calories">${escapeHtml(t("diary.calories"))} (${escapeHtml(energyUnitLabel(energyUnit))})</label>
              <input id="calories" name="calories" type="number" min="0" required value="${shown("calories")}" ${lockAttr} data-nutrition />
            </div>
            <div class="field">
              <label for="proteinG">${escapeHtml(t("day_types.protein_g"))}</label>
              <input id="proteinG" name="proteinG" type="number" min="0" step="any" value="${shown("proteinG")}" ${lockAttr} data-nutrition />
            </div>
          </div>
          <div class="field-row">
            <div class="field">
              <label for="carbsG">${escapeHtml(t("day_types.carbs_g"))}</label>
              <input id="carbsG" name="carbsG" type="number" min="0" step="any" value="${shown("carbsG")}" ${lockAttr} data-nutrition />
            </div>
            <div class="field">
              <label for="fatG">${escapeHtml(t("day_types.fat_g"))}</label>
              <input id="fatG" name="fatG" type="number" min="0" step="any" value="${shown("fatG")}" ${lockAttr} data-nutrition />
            </div>
            <div class="field">
              <label for="fiberG">${escapeHtml(t("entry.fiber_g"))}</label>
              <input id="fiberG" name="fiberG" type="number" min="0" step="any" value="${shown("fiberG")}" ${lockAttr} data-nutrition />
            </div>
          </div>
          ${this.per100g ? `<p class="entry-photo-estimate" data-label-result>${escapeHtml(this.labelResultText())}</p>` : ""}
        </section>

        ${this.variant ? "" : constituentsHtml}

        <details class="micros-details">
          <summary>${escapeHtml(t("entry.more_nutrition"))}</summary>
          <div class="field-row field-row--micros">
            ${MICRO_FIELDS.map(([key, label]) => {
              return `
              <div class="field">
                <label for="${key}">${t(label)}</label>
                <input id="${key}" name="${key}" type="number" min="0" step="any" value="${shown(key)}" ${lockAttr} data-nutrition />
              </div>`;
            }).join("")}
          </div>
        </details>

        <section class="entry-section">
          <h2 class="entry-section__title">${escapeHtml(t("progressive_meal.meal_label"))}</h2>
          <div class="field-row">
            <div class="field">
              <label for="mealType">${escapeHtml(t("entry.meal_type"))}</label>
              <select id="mealType" name="mealType">
                ${["breakfast", "lunch", "dinner", "snack"]
                  .map((m) => `<option value="${m}" ${defaultMeal === m ? "selected" : ""}>${escapeHtml(t(`meal.${m}`))}</option>`)
                  .join("")}
              </select>
            </div>
            ${
              this.favoriteMode
                ? ""
                : `<div class="field">
              <label for="time">${escapeHtml(t("entry.time"))}</label>
              <input id="time" name="time" type="time" value="${e.time ?? nowHm()}" />
            </div>`
            }
          </div>
          <div class="field">
            <label for="note">${escapeHtml(t("entry.note_optional"))}</label>
            <textarea id="note" name="note" rows="2">${e.note && !isNew ? escapeHtml(String(e.note)) : isNew && e.note ? "" : e.note ?? ""}</textarea>
          </div>
        </section>

        ${!this.favoriteMode && !this.blankStart ? this.renderCorrectSection() : ""}

        ${
          this.existing && !this.favoriteMode
            ? `<button type="button" class="btn btn--ghost" data-action="favorite">${escapeHtml(fav ? t("entry.unfavorite") : t("entry.favorite"))}</button>`
            : ""
        }
        ${
          this.favoriteMode
            ? `<button type="button" class="btn btn--ghost" data-action="favorite">${escapeHtml(t("entry.remove_from_favorites"))}</button>`
            : ""
        }
        ${this.existing && !this.favoriteMode ? `<button type="button" class="btn btn--danger" data-action="delete">${escapeHtml(t("action.delete"))}</button>` : ""}
        <div class="subpage-cta btn-row">
          <button type="submit" class="btn btn--primary" ${this.correcting ? "disabled" : ""}>${primaryLabel}</button>
          ${
            !this.existing
              ? `<button type="button" class="btn btn--ghost" data-action="progressive-next" ${this.correcting ? "disabled" : ""}>${escapeHtml(t("progressive_meal.add_next"))}</button>`
              : ""
          }
          ${
            // A fresh barcode review can be saved straight to favorites
            // without a diary row. Not for search hits, photo/text analysis,
            // saved-meal relogs, or an in-progress progressive meal.
            !this.existing && !this.favoriteMode && this.prefill?.source === "barcode" && !hasProgressiveMealItems()
              ? `<button type="button" class="btn btn--ghost" data-action="save-favorite" ${this.correcting ? "disabled" : ""}>${escapeHtml(t("entry.save_to_favorites"))}</button>`
              : ""
          }
          <button type="button" class="btn btn--ghost" data-action="cancel">${escapeHtml(t("action.cancel"))}</button>
        </div>
      </form>
    `;

    bindSubpageBack(this, "#/home");
    this.bindServingHandlers();
    this.bindConstituentHandlers();
    this.bindCorrectHandlers();
    this.querySelector("form")?.addEventListener("submit", (ev) => this.onSubmit(ev));
    this.querySelector('[data-action="cancel"]')?.addEventListener("click", () => {
      location.hash = "#/home";
    });
    this.querySelector('[data-action="progressive-next"]')?.addEventListener("click", () => {
      void this.commitToProgressiveMeal({ resumeCapture: true });
    });
    this.querySelector('[data-action="save-favorite"]')?.addEventListener("click", async () => {
      // Favorites only — no diary row, no toggleFavorite (a second tap
      // would delete). buildEntryFromForm returns null while a nutrition
      // field is invalid; stay on the form then.
      const entry = this.buildEntryFromForm();
      if (!entry) return;
      await upsertFavorite(entry);
      location.hash = "#/home";
    });
    this.querySelector('[data-action="delete"]')?.addEventListener("click", () => this.onDelete());
    this.querySelector('[data-action="favorite"]')?.addEventListener("click", async () => {
      if (!this.existing) return;
      await toggleFavorite(this.existing);
      if (this.favoriteMode) {
        // Library edit: removing the saved food ends the edit.
        location.hash = "#/home";
        return;
      }
      this.servingReady = false;
      this.render();
    });
    this.querySelector("[data-toggle-lock]")?.addEventListener("click", () => {
      this.captureFormIntoSource();
      this.nutritionLocked = !this.nutritionLocked;
      this.servingReady = true;
      this.render();
    });
    rr.restore();
  }

  renderPortions() {
    return `
      <p class="entry-photo-estimate">${escapeHtml(t("entry.photo_estimate"))}</p>
      <div class="entry-portions" role="group" aria-label="${escapeAttr(t("entry.portion_aria"))}">
        ${PORTIONS.map(
          ({ factor, label }) =>
            `<button type="button" class="chip" data-portion="${factor}" aria-pressed="${this.portion === factor}">${label}</button>`,
        ).join("")}
      </div>`;
  }

  /** Topping chips from earlier meals of the same family (change mode only). */
  renderSuggestions() {
    if (!this.variant || !this.history) return "";
    this.suggestions = toppingSuggestions(this.history, {
      name: this.variant.original.name,
      constituents: this.constituents,
    });
    if (!this.suggestions.length) return "";
    return `
      <div class="entry-suggestions" role="group" aria-label="${escapeAttr(t("entry.variant.suggestions"))}">
        <p class="field-hint">${escapeHtml(t("entry.variant.suggestions"))}</p>
        <div class="chip-row">
          ${this.suggestions
            .map((row, i) => {
              const grams = row.servingSizeGrams > 0 ? ` · ${formatGramsDisplay(row.servingSizeGrams)} g` : "";
              return `<button type="button" class="chip" data-suggestion="${i}">+ ${escapeHtml(row.name)}${grams}</button>`;
            })
            .join("")}
        </div>
      </div>`;
  }

  renderConstituentsSection(optionalGoals) {
    const rows = this.displayConstituents();
    const addButton = `
      <button type="button" class="btn btn--ghost btn--sm" data-constituent-add>
        ${escapeHtml(t("entry.constituents.add"))}
      </button>`;
    if (!rows.length) {
      return `
        <section class="entry-section entry-section--constituents">
          ${this.renderSuggestions()}
          ${addButton}
        </section>`;
    }
    const expanded = this.constituentsExpanded;
    const storedSignature =
      this.existing?.microsCompositionSignature ?? this.prefill?.microsCompositionSignature ?? null;
    const stale = microsStaleFor(storedSignature, this.constituents);
    return `
      <section class="entry-section entry-section--constituents">
        <button type="button" class="entry-constituents__toggle" data-constituents-toggle aria-expanded="${expanded}">
          <span class="entry-constituents__chevron" aria-hidden="true">${expanded ? "▾" : "▸"}</span>
          <span>${escapeHtml(t("entry.constituents.count", { count: rows.length }))}</span>
        </button>
        ${
          expanded
            ? `<div class="entry-constituents__list">
                 ${this.renderSuggestions()}
                 ${stale ? `<p class="entry-constituents__stale" role="note">${escapeHtml(t("entry.constituents.stale_note"))}</p>` : ""}
                 ${rows.map((row, index) => this.renderConstituentRow(row, index, optionalGoals)).join("")}
                 ${addButton}
               </div>`
            : ""
        }
      </section>
    `;
  }

  /**
   * @param {import('../lib/chompass-core/models.js').FoodConstituent} row
   * @param {number} index
   * @param {import('../lib/db.js').OptionalNutrientGoals|null|undefined} optionalGoals
   */
  renderConstituentRow(row, index, optionalGoals) {
    const unit = energyUnitFromPrefs(this._appPrefs);
    const ensured = ensureServingUnits({
      name: row.name || t("entry.constituents.item_fallback"),
      quantityG: row.servingSizeGrams,
      servingUnitOptions: row.servingUnitOptions,
      selectedServingUnit: row.selectedServingUnit,
      selectedServingQuantity: row.selectedServingQuantity,
    });
    const picker = pickerOptions(ensured.servingUnitOptions);
    const unitId = ensured.selectedServingUnit;
    const option = optionMatching(unitId, ensured.servingUnitOptions);
    const qty =
      ensured.selectedServingQuantity != null && ensured.selectedServingQuantity > 0
        ? ensured.selectedServingQuantity
        : option.gramsPerUnit > 0
          ? row.servingSizeGrams / option.gramsPerUnit
          : row.servingSizeGrams;
    // Unknown weight: leave the amount empty instead of inventing one.
    const weightKnown = row.servingSizeGrams > 0;
    const qtyText = weightKnown ? formatQuantity(qty) : "";
    const showTotal = weightKnown && !isGramUnit(option);
    // App-generated "serving" unit (OFF barcode / AI fallback) is English in the
    // model; display the localized label(s) instead (unit.serving / _plural).
    const servingLabel = t("unit.serving");
    const servingPluralLabel = t("unit.serving_plural");
    const packageLabel = t("unit.package");
    const packagePluralLabel = t("unit.package_plural");
    return `
      <div class="entry-constituent-card" data-constituent-index="${index}">
        <div class="entry-constituent-card__head">
          ${row.emoji ? `<span class="entry-constituent-card__emoji" aria-hidden="true">${escapeHtml(row.emoji)}</span>` : ""}
          <div class="field entry-constituent-card__name">
            <label class="visually-hidden" for="constituent-name-${index}">${escapeHtml(t("entry.constituents.name"))}</label>
            <input
              id="constituent-name-${index}"
              type="text"
              value="${escapeAttr(row.name || "")}"
              placeholder="${escapeAttr(t("entry.constituents.item_fallback"))}"
              data-constituent-name
            />
          </div>
          <button type="button" class="btn btn--ghost btn--sm" data-constituent-remove aria-label="${escapeAttr(t("entry.constituents.remove"))}">×</button>
        </div>
        <div class="serving-quantity-card serving-quantity-card--nested">
          <div class="serving-quantity-card__row">
            <span class="serving-quantity-card__label">${escapeHtml(t("entry.constituents.quantity"))}</span>
            <div class="serving-quantity-card__controls">
              <input
                class="serving-quantity-card__qty"
                type="text"
                inputmode="decimal"
                autocomplete="off"
                value="${escapeAttr(qtyText)}"
                aria-label="${escapeAttr(t("entry.constituents.quantity"))}"
                data-constituent-qty
              />
              <select class="serving-quantity-card__unit" aria-label="${escapeAttr(t("entry.constituents.unit"))}" data-constituent-unit>
                ${picker
                  .map((opt) => {
                    const id = optionId(opt);
                    const label = displayUnit(opt, id === unitId ? qty : null, servingLabel, servingPluralLabel, packageLabel, packagePluralLabel, culinaryUnitLabels());
                    return `<option value="${escapeAttr(id)}" ${id === unitId ? "selected" : ""}>${escapeHtml(label)}</option>`;
                  })
                  .join("")}
              </select>
            </div>
          </div>
          ${
            showTotal
              ? `<div class="serving-quantity-card__total">
                   <span>${escapeHtml(t("entry.total"))}</span>
                   <span>~${formatGramsDisplay(row.servingSizeGrams)} g</span>
                 </div>`
              : ""
          }
        </div>
        <p class="entry-constituent-card__macros" data-constituent-macros>
          ${escapeHtml(
            t("entry.constituents.macros", {
              calories: formatNumber(energyQuantity(Math.round(row.calories), unit)),
              unit: energyUnitLabel(unit),
              protein: formatQuantity(row.proteinG),
              carbs: formatQuantity(row.carbsG),
              fat: formatQuantity(row.fatG),
            }),
          )}
        </p>
        ${this.renderConstituentMicros(row, optionalGoals)}
      </div>
    `;
  }

  /**
   * Read-only "detailed nutrition" block for a constituent row: each present
   * micro as "Label value unit (pct%)" vs the user's daily goal (Codeberg #86).
   * @param {import('../lib/chompass-core/models.js').FoodConstituent} row
   * @param {import('../lib/db.js').OptionalNutrientGoals|null|undefined} optionalGoals
   */
  renderConstituentMicros(row, optionalGoals) {
    const present = NUTRITION_DETAIL_MICROS
      .map((def) => ({ def, value: /** @type {Record<string, unknown>} */ (row)[def.key] }))
      .filter((m) => m.value != null);
    if (!present.length) return "";
    const items = present
      .map(({ def, value }) => {
        const goal = nutrientGoal(def.key, null, optionalGoals);
        const percent = nutritionGoalPercent(/** @type {number} */ (value), goal);
        return `
          <li>
            <span>${escapeHtml(def.label)}</span>
            <span>${formatQuantity(/** @type {number} */ (value))} ${escapeHtml(def.unit)}</span>
            <span class="entry-constituent-card__micro-goal">${percent != null ? `(${percent}%)` : ""}</span>
          </li>`;
      })
      .join("");
    return `
      <details class="entry-constituent-card__micros">
        <summary>${escapeHtml(t("diary.detailed_nutrition"))}</summary>
        <ul>${items}</ul>
      </details>
    `;
  }

  bindConstituentHandlers() {
    this.querySelector("[data-constituents-toggle]")?.addEventListener("click", () => {
      this.captureFormIntoSource();
      this.constituentsExpanded = !this.constituentsExpanded;
      this.render();
    });
    this.querySelector("[data-constituent-add]")?.addEventListener("click", () => {
      void this.openAddIngredient();
    });
    this.querySelectorAll("[data-suggestion]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const row = this.suggestions?.[Number(btn.getAttribute("data-suggestion"))];
        if (row) this.addConstituent(row);
      });
    });
    this.querySelectorAll("[data-constituent-index]").forEach((card) => {
      const index = Number(card.getAttribute("data-constituent-index"));
      const nameInput = /** @type {HTMLInputElement|null} */ (card.querySelector("[data-constituent-name]"));
      const qtyInput = /** @type {HTMLInputElement|null} */ (card.querySelector("[data-constituent-qty]"));
      const unitSelect = /** @type {HTMLSelectElement|null} */ (card.querySelector("[data-constituent-unit]"));
      const removeBtn = card.querySelector("[data-constituent-remove]");

      nameInput?.addEventListener("change", () => {
        const display = this.displayConstituents();
        if (!display[index]) return;
        display[index] = { ...display[index], name: nameInput.value };
        this.applyConstituentRows(display);
      });
      qtyInput?.addEventListener("change", () => {
        this.onConstituentQuantityChange(index, qtyInput.value);
      });
      unitSelect?.addEventListener("change", () => {
        this.onConstituentUnitChange(index, unitSelect.value);
      });
      removeBtn?.addEventListener("click", () => {
        const display = this.displayConstituents();
        display.splice(index, 1);
        this.applyConstituentRows(display);
      });
    });
  }

  async openAddIngredient() {
    const picker = await openIngredientPicker({
      unit: energyUnitFromPrefs(this._appPrefs),
      onPick: (row) => this.addConstituent(row),
      onManual: () =>
        this.addConstituent({
          name: "",
          calories: 0,
          proteinG: 0,
          carbsG: 0,
          fatG: 0,
          servingSizeGrams: 50,
          emoji: null,
          servingUnitOptions: [],
          selectedServingUnit: "g",
          selectedServingQuantity: 50,
        }),
    });
    // Left the form while the food list was loading.
    if (this.isConnected) this._picker = picker;
    else picker.close();
  }

  /**
   * Add one ingredient. A food without a breakdown first becomes row 1 itself,
   * so the new ingredient adds to the meal instead of replacing it.
   * @param {import('../lib/chompass-core/models.js').FoodConstituent} row
   */
  addConstituent(row) {
    this.captureFormIntoSource();
    let rows = this.displayConstituents();
    const base = rows.some(hasNutrition) ? null : this.foodAsFirstRow();
    if (base) {
      rows = seedBaseRow(rows, base);
      if (this.variant) {
        // The meal as it stands is the new starting point of the change.
        rows = markOriginals(rows);
        this.changeBase = {
          rows: scaleAllConstituents(rows.filter((c) => c.name?.trim()), 1 / this.currentScale()),
          totals: { ...this.baseNutrition },
        };
      }
    }
    this.applyConstituentRows([...rows, row]);
  }

  /** Current totals and weight as an ingredient; null for a still empty form. */
  foodAsFirstRow() {
    const draft = this.draft;
    if (!draft) return null;
    const row = foodAsConstituent({ ...draft, quantityG: this.gramsAssumed ? null : this.currentServingGrams() });
    if (!row.name && !this.blankStart) row.name = t("entry.fallback_name");
    const empty = !row.calories && !row.proteinG && !row.carbsG && !row.fatG;
    if (!row.name || (this.blankStart && empty)) return null;
    // The stored vitamins and minerals describe the food before this change.
    if (ALL_MICRO_KEYS.some((key) => row[key] != null)) {
      draft.microsCompositionSignature = microsCompositionSignature([row]);
    }
    return row;
  }

  /**
   * @param {number} index
   * @param {string} text
   */
  onConstituentQuantityChange(index, text) {
    const display = this.displayConstituents();
    const row = display[index];
    if (!row) return;
    const ensured = ensureServingUnits({
      name: row.name,
      quantityG: row.servingSizeGrams,
      servingUnitOptions: row.servingUnitOptions,
      selectedServingUnit: row.selectedServingUnit,
      selectedServingQuantity: row.selectedServingQuantity,
    });
    const option = optionMatching(ensured.selectedServingUnit, ensured.servingUnitOptions);
    const qty = parseQuantity(text);
    if (qty == null || qty <= 0) return;
    const grams = qty * option.gramsPerUnit;
    const factor = row.servingSizeGrams > 0 ? grams / row.servingSizeGrams : 1;
    display[index] = {
      // Vitamins and minerals follow the amount like the macros.
      ...scaleConstituent(row, factor),
      servingSizeGrams: grams,
      selectedServingUnit: option.unit,
      selectedServingQuantity: qty,
      servingUnitOptions: ensured.servingUnitOptions,
    };
    this.applyConstituentRows(display);
  }

  /**
   * @param {number} index
   * @param {string} unitId
   */
  onConstituentUnitChange(index, unitId) {
    const display = this.displayConstituents();
    const row = display[index];
    if (!row) return;
    const ensured = ensureServingUnits({
      name: row.name,
      quantityG: row.servingSizeGrams,
      servingUnitOptions: row.servingUnitOptions,
      selectedServingUnit: row.selectedServingUnit,
      selectedServingQuantity: row.selectedServingQuantity,
    });
    const option = optionMatching(unitId, ensured.servingUnitOptions);
    const qty = option.gramsPerUnit > 0 ? row.servingSizeGrams / option.gramsPerUnit : row.servingSizeGrams;
    display[index] = {
      ...row,
      selectedServingUnit: option.unit,
      selectedServingQuantity: qty > 0 ? qty : null,
      servingUnitOptions: ensured.servingUnitOptions,
    };
    this.applyConstituentRows(display);
  }

  /**
   * Rebase meal totals from display-space constituent edits.
   * @param {import('../lib/chompass-core/models.js').FoodConstituent[]} displayRows
   */
  applyConstituentRows(displayRows) {
    this.captureFormIntoSource();
    const scale = this.currentScale();
    const { bases, baseAggregate, displaySum, baseSum, gramsKnown } =
      commitConstituentDisplayEdit(displayRows, scale);
    this.constituents = bases;
    if (baseAggregate) {
      this.baseNutrition = {
        ...(this.baseNutrition || {}),
        calories: baseAggregate.calories,
        proteinG: baseAggregate.proteinG,
        carbsG: baseAggregate.carbsG,
        fatG: baseAggregate.fatG,
      };
      if (gramsKnown) {
        this.baseGrams = baseSum > 0 ? baseSum : this.baseGrams;
        this.servingGrams = displaySum;
        this.gramsAssumed = false;
        this.weightWasUnknown = false;
        this.quantityText = this.amountText(displaySum);
      }
    } else if (bases.length === 0) {
      this.constituentsExpanded = false;
    }
    const named = bases.filter((c) => c.name?.trim());
    if (this.variant && this.changeBase && named.length) {
      this.baseNutrition = { ...this.baseNutrition, ...changedTotals(this.changeBase, named) };
      // The vitamins and minerals were just recomputed for this mix.
      if (this.prefill) this.prefill.microsCompositionSignature = microsCompositionSignature(bases);
    }
    if (bases.length > 0) this.constituentsExpanded = true;
    this.proposeVariantName();
    this.servingReady = true;
    this.render();
  }

  /** Keep the changed meal's name in step with its toppings until the user edits it. */
  proposeVariantName() {
    if (!this.variant || !this.prefill || this.prefill.name !== this.variant.autoName) return;
    const wished = variantName(this.variant.original, this.constituents, (base, toppings) =>
      t("entry.variant.name", { base, toppings }),
    );
    this.variant.autoName = freeVariantName(wished, this.variant.original, this.constituents, this.savedFoods ?? []);
    this.prefill.name = this.variant.autoName;
  }

  renderCorrectSection() {
    // Master AI-features gate (Codeberg #20): off = the whole section stays
    // hidden, like the Android edit sheet.
    if (this._appPrefs?.aiFeaturesEnabled === false) return "";
    const gaps = this.existing ? gapReport(this.existing) : null;
    const fillAvailable = FILL_GAPS_ENABLED && (gaps?.hasGaps ?? false);
    // Smart default recomputes per render (gaps → Fill); a pill tap pins.
    let mode = this.pinnedAiMode ?? (fillAvailable ? "fill" : "reanalyze");
    if (mode === "fill" && !fillAvailable) mode = "reanalyze";

    const pill = (value, labelKey) =>
      `<button type="button" class="metric-toggle__segment${mode === value ? " is-active" : ""}" data-ai-mode="${value}" aria-pressed="${mode === value}">${escapeHtml(t(labelKey))}</button>`;
    const pillsHtml = `
      <div class="metric-toggle" role="group" aria-label="${escapeAttr(t("entry.correct_title"))}">
        ${fillAvailable ? pill("fill", "entry.ai.mode_fill") : ""}
        ${pill("reanalyze", "entry.ai.mode_reanalyze")}
        ${pill("recalculate", "entry.ai.mode_recalculate")}
      </div>`;
    // Before the first save only the note-driven correction applies.
    if (!this.existing) mode = "reanalyze";

    const scanLineHtml =
      gaps?.hasGaps && fillAvailable
        ? `<p class="field-hint">${escapeHtml(t("entry.ai.missing_line", { labels: missingFieldLabels(gaps) }))}</p>`
        : "";

    const diffHtml =
      this.correctDiff.length > 0
        ? `<div class="entry-correct-diff card">
             <strong>${escapeHtml(t("entry.correct_diff_title"))}</strong>
             <ul>${this.correctDiff
               .map((row) => `<li><span>${escapeHtml(row.label)}</span>: ${escapeHtml(row.before)} → ${escapeHtml(row.after)}</li>`)
               .join("")}</ul>
             ${this.existing ? `<p class="entry-correct-diff__hint">${escapeHtml(t("entry.correct_diff_hint"))}</p>` : ""}
           </div>`
        : "";
    const progressHtml = this.correcting
      ? this.correctPartial?.hasAnyField
        ? progressiveCardHtml(this.correctPartial)
        : `<p class="entry-correct-status" role="status">${escapeHtml(
            this.correctPhase === ANALYSIS_PHASE.CALLING_AI
              ? t("analysis.phase.calling_ai")
              : this.correctPhase === ANALYSIS_PHASE.PARSING
                ? t("analysis.phase.parsing")
                : t("entry.correcting")
          )}</p>`
      : "";
    const noteDriven = mode === "reanalyze";
    const modeBodyHtml = noteDriven
      ? `
        <p class="field-hint">${escapeHtml(t("entry.correct_hint_ingredients"))}</p>
        <label class="field-label" for="correct-note">${escapeHtml(t("entry.correct_prompt"))}</label>
        <textarea id="correct-note" rows="3" ${this.correcting ? "disabled" : ""} placeholder="${escapeAttr(t("entry.correct_note_placeholder"))}">${escapeHtml(this.correctNote)}</textarea>
        <button type="button" class="btn btn--primary" data-action="correct" ${this.correcting || !this.correctNote.trim() ? "disabled" : ""}>
          ${escapeHtml(this.correcting ? t("entry.correcting") : t("entry.correct_action"))}
        </button>`
      : mode === "recalculate"
        ? `
        <p class="field-hint">${escapeHtml(t("entry.ai.mode_recalculate_hint"))}</p>
        <button type="button" class="btn btn--primary" data-action="recalculate" ${this.correcting ? "disabled" : ""}>
          ${escapeHtml(this.correcting ? t("entry.correcting") : t("entry.ai.mode_recalculate"))}
        </button>`
        : `
        <button type="button" class="btn btn--primary" data-action="fill-ai" ${this.correcting ? "disabled" : ""}>
          ${escapeHtml(this.correcting ? t("entry.correcting") : t("entry.ai.mode_fill"))}
        </button>`;
    const open =
      this.correcting || this.correctDiff.length > 0 || this.correctError || (noteDriven && this.correctNote.trim())
        ? " open"
        : "";
    return `
      <details class="entry-section entry-correct"${open}>
        <summary class="entry-section__title">${escapeHtml(t("entry.correct_title"))}</summary>
        ${this.existing ? pillsHtml : ""}
        ${scanLineHtml}
        ${modeBodyHtml}
        ${progressHtml}
        ${this.correctError ? `<p class="entry-correct-error">${escapeHtml(this.correctError)}</p>` : ""}
        ${diffHtml}
      </details>
    `;
  }

  bindCorrectHandlers() {
    for (const pill of this.querySelectorAll("[data-ai-mode]")) {
      pill.addEventListener("click", () => {
        this.captureFormIntoSource();
        const mode = pill.getAttribute("data-ai-mode");
        this.pinnedAiMode = /** @type {"fill"|"reanalyze"|"recalculate"} */ (mode);
        this.render();
      });
    }
    const noteEl = /** @type {HTMLTextAreaElement|null} */ (this.querySelector("#correct-note"));
    noteEl?.addEventListener("input", () => {
      this.correctNote = noteEl.value;
      this.correctDiff = [];
      const btn = /** @type {HTMLButtonElement|null} */ (this.querySelector('[data-action="correct"]'));
      if (btn) btn.disabled = this.correcting || !this.correctNote.trim();
    });
    this.querySelector('[data-action="correct"]')?.addEventListener("click", () => this.onCorrectWithAi());
    this.querySelector('[data-action="fill-ai"]')?.addEventListener("click", () => this.onFillWithAi());
    this.querySelector('[data-action="recalculate"]')?.addEventListener("click", () => this.onRecalculateWithAi());
  }

  /**
   * Resolve the configured provider for AI actions (correct / fill): picks
   * the primary provider, redirects to Settings when none is configured, and
   * surfaces a key error. Null = caller must stop.
   */
  async resolveAiProvider() {
    const { listConfiguredProviders, loadProviderKey } = await import(
      "../lib/ai/key-storage.js"
    );
    const providers = await listConfiguredProviders();
    if (!providers.length && !this.existing) {
      // Going to Settings would throw the unsaved review away.
      this.correctError = t("entry.error_key_missing");
      this.render();
      return null;
    }
    if (!providers.length) {
      location.hash = "#/settings?section=ai";
      return null;
    }
    const appPrefs = await prefs.load();
    /** @type {import('../lib/ai/key-storage.js').ProviderId} */
    let providerId = /** @type {import('../lib/ai/key-storage.js').ProviderId} */ (providers[0]);
    if (
      appPrefs.primaryAiProvider &&
      providers.includes(/** @type {import('../lib/ai/key-storage.js').ProviderId} */ (appPrefs.primaryAiProvider))
    ) {
      providerId = /** @type {import('../lib/ai/key-storage.js').ProviderId} */ (appPrefs.primaryAiProvider);
    }
    const config = await loadProviderKey(providerId);
    if (!config) {
      this.correctError = t("entry.error_key_missing");
      this.render();
      return null;
    }
    return { providerId, config };
  }

  async onCorrectWithAi() {
    if (this.favoriteMode || this.correcting) return;
    const note = this.correctNote.trim();
    if (!note) return;
    this.captureFormIntoSource();
    const draft = this.buildEntryFromForm();
    if (!draft || !this.draft) return;
    const before = { ...this.draft };

    const resolved = await this.resolveAiProvider();
    if (!resolved) return;

    this.correctAbort?.abort();
    const ac = new AbortController();
    this.correctAbort = ac;
    this.correcting = true;
    this.correctError = "";
    this.correctDiff = [];
    this.correctPartial = null;
    this.correctPhase = ANALYSIS_PHASE.PREPARING;
    this.render();

    try {
      const { analyzeFoodEntry, correctionUserText } = await import("../lib/ai/food-analyze.js");
      const { buildCorrectDiff } = await import("../lib/ai/correct-diff.js");
      const estimate = await analyzeFoodEntry({
        providerId: /** @type {any} */ (resolved.providerId),
        config: resolved.config,
        text: correctionUserText(draft, note),
        signal: ac.signal,
        onPhase: (phase) => {
          this.correctPhase = phase;
          this.render();
        },
        onPartial: (partial) => {
          this.correctPartial = partial;
          this.correctPhase = ANALYSIS_PHASE.CALLING_AI;
          this.render();
        },
      });
      if (ac.signal.aborted) return;

      this.setDraft({
        ...this.draft,
        ...estimate,
        id: before.id,
        date: before.date,
        time: before.time,
        source: before.source || "ai_estimated",
        ...(this.existing ? { note } : { note: estimate.note ?? before.note, mealType: before.mealType }),
      });
      this.servingReady = false;
      this.initServingState(this.draft);
      this.nutritionLocked = true;
      this.correctDiff = buildCorrectDiff(before, this.draft);
      this.correcting = false;
      this.correctPhase = null;
      this.correctPartial = null;
      this.render();
    } catch (err) {
      if (isAbortError(err) || ac.signal.aborted) {
        this.correcting = false;
        this.correctPhase = null;
        return;
      }
      this.correctError = err instanceof Error ? err.message : String(err);
      this.correcting = false;
      this.correctPhase = null;
      this.correctPartial = null;
      this.render();
    }
  }

  /**
   * Fill-missing run (Android edit-sheet Fill mode parity): the AI estimates
   * ONLY the fields the current draft is missing; the merge writes empty
   * fields exclusively, so saved values can never be overwritten.
   */
  async onFillWithAi() {
    if (!this.existing || this.correcting) return;
    this.captureFormIntoSource();
    const before = { ...this.existing };

    const resolved = await this.resolveAiProvider();
    if (!resolved) return;

    this.correctAbort?.abort();
    const ac = new AbortController();
    this.correctAbort = ac;
    this.correcting = true;
    this.correctError = "";
    this.correctDiff = [];
    this.correctPartial = null;
    this.correctPhase = ANALYSIS_PHASE.PREPARING;
    this.render();

    const draft = this.buildEntryFromForm() ?? before;

    try {
      const { fillFoodEntry } = await import("../lib/ai/food-analyze.js");
      const { buildCorrectDiff } = await import("../lib/ai/correct-diff.js");
      const estimate = await fillFoodEntry({
        providerId: resolved.providerId,
        config: resolved.config,
        entry: draft,
        signal: ac.signal,
        onPhase: (phase) => {
          this.correctPhase = phase;
          this.render();
        },
        onPartial: (partial) => {
          this.correctPartial = partial;
          this.correctPhase = ANALYSIS_PHASE.CALLING_AI;
          this.render();
        },
      });
      if (ac.signal.aborted) return;

      const merged = fillMissingFrom(before, estimate);
      this.existing = {
        ...merged,
        id: before.id,
        date: before.date,
        time: before.time,
        note: before.note,
        source: before.source || "ai_estimated",
      };
      this.servingReady = false;
      this.initServingState(this.existing);
      this.nutritionLocked = true;
      this.correctDiff = buildCorrectDiff(before, this.existing);
      this.correcting = false;
      this.correctPhase = null;
      this.correctPartial = null;
      this.render();
    } catch (err) {
      if (isAbortError(err) || ac.signal.aborted) {
        this.correcting = false;
        this.correctPhase = null;
        return;
      }
      this.correctError = err instanceof Error ? err.message : String(err);
      this.correcting = false;
      this.correctPhase = null;
      this.correctPartial = null;
      this.render();
    }
  }

  /**
   * Recalculate run (Android RECALCULATE parity): a fresh AI estimate of
   * the totals over the CURRENT form state — the snapshot the save path
   * would commit. Applies macros + micros only; the edited name, serving,
   * and ingredient mix stay untouched. The diff card shows the change.
   */
  async onRecalculateWithAi() {
    if (!this.existing || this.correcting) return;
    this.captureFormIntoSource();
    const before = { ...this.existing };

    const resolved = await this.resolveAiProvider();
    if (!resolved) return;

    this.correctAbort?.abort();
    const ac = new AbortController();
    this.correctAbort = ac;
    this.correcting = true;
    this.correctError = "";
    this.correctDiff = [];
    this.correctPartial = null;
    this.correctPhase = ANALYSIS_PHASE.PREPARING;
    this.render();

    const draft = this.buildEntryFromForm() ?? before;

    try {
      const { reestimateEntry } = await import("../lib/ai/food-analyze.js");
      const { buildCorrectDiff } = await import("../lib/ai/correct-diff.js");
      const estimate = await reestimateEntry({
        providerId: resolved.providerId,
        config: resolved.config,
        entry: draft,
        signal: ac.signal,
        onPhase: (phase) => {
          this.correctPhase = phase;
          this.render();
        },
        onPartial: (partial) => {
          this.correctPartial = partial;
          this.correctPhase = ANALYSIS_PHASE.CALLING_AI;
          this.render();
        },
      });
      if (ac.signal.aborted) return;

      this.existing = {
        ...this.existing,
        calories: estimate.calories,
        proteinG: estimate.proteinG,
        carbsG: estimate.carbsG,
        fatG: estimate.fatG,
        ...Object.fromEntries(ALL_MICRO_KEYS.map((key) => [key, estimate[key] ?? null])),
        id: this.existing.id,
        date: this.existing.date,
        time: this.existing.time,
      };
      this.servingReady = false;
      this.initServingState(this.existing);
      this.nutritionLocked = true;
      this.correctDiff = buildCorrectDiff(before, this.existing);
      this.correcting = false;
      this.correctPhase = null;
      this.correctPartial = null;
      this.render();
    } catch (err) {
      if (isAbortError(err) || ac.signal.aborted) {
        this.correcting = false;
        this.correctPhase = null;
        return;
      }
      this.correctError = err instanceof Error ? err.message : String(err);
      this.correcting = false;
      this.correctPhase = null;
      this.correctPartial = null;
      this.render();
    }
  }

  bindServingHandlers() {
    const qtyInput = /** @type {HTMLInputElement|null} */ (this.querySelector("#servingQuantity"));
    const unitSelect = /** @type {HTMLSelectElement|null} */ (this.querySelector("#servingUnit"));
    const nameInput = /** @type {HTMLInputElement|null} */ (this.querySelector("#name"));

    qtyInput?.addEventListener("input", () => {
      this.applyQuantityText(qtyInput.value);
    });

    qtyInput?.addEventListener("focusout", () => this.commitQuantityExpression(qtyInput));

    for (const chip of this.querySelectorAll("[data-qty-op]")) {
      chip.addEventListener("click", () => {
        const op = /** @type {string} */ (chip.getAttribute("data-qty-op"));
        const next = this.quantityText + op;
        this.applyQuantityText(next);
        if (qtyInput) {
          qtyInput.value = next;
          qtyInput.focus();
        }
      });
    }

    unitSelect?.addEventListener("change", () => {
      const grams = this.currentServingGrams();
      const wasGrams = this.selectedServingUnit === "g";
      this.selectedServingUnit = unitSelect.value;
      if (this.per100g && wasGrams) {
        // From "100 g" to servings means one serving, not eight.
        this.quantityText = "1";
        this.servingGrams = optionMatching(this.selectedServingUnit, this.servingUnitOptions).gramsPerUnit;
      } else {
        this.quantityText = this.amountText(grams);
      }
      if (qtyInput) qtyInput.value = this.quantityText;
      // Re-render so unit labels / total row update
      this.captureFormIntoSource();
      this.render();
    });

    for (const btn of this.querySelectorAll("[data-per-100g]")) {
      btn.addEventListener("click", () => {
        this.setPer100g(btn.getAttribute("data-per-100g") === "true");
        this.captureFormIntoSource();
        this.render();
      });
    }
    for (const input of this.querySelectorAll("[data-label-weight]")) {
      input.addEventListener("change", () => {
        this.setLabelWeight(
          /** @type {"serving"|"package"} */ (input.getAttribute("data-label-weight")),
          /** @type {HTMLInputElement} */ (input).value,
        );
        this.captureFormIntoSource();
        this.render();
      });
    }

    nameInput?.addEventListener("blur", () => {
      const name = nameInput.value.trim();
      if (!name) return;
      const grams = this.currentServingGrams();
      const heur = heuristicOptions(name, grams);
      if (heur.length === 0) return;
      const merged = normalizedOptions([...this.servingUnitOptions, ...heur], grams);
      const before = JSON.stringify(this.servingUnitOptions.map(optionId));
      const after = JSON.stringify(merged.map(optionId));
      if (before === after) return;
      this.servingUnitOptions = merged;
      this.captureFormIntoSource();
      this.render();
    });

    for (const input of this.querySelectorAll("[data-nutrition]")) {
      input.addEventListener("change", () => {
        const hadRows = this.constituents.length > 0;
        this.onNutritionEdit(/** @type {HTMLInputElement} */ (input));
        const resultEl = this.querySelector("[data-label-result]");
        if (resultEl) resultEl.textContent = this.labelResultText();
        if (hadRows && !this.constituents.length) this.replaceConstituentsSection();
      });
    }
    this.bindBarcodeHandlers();
    this.querySelectorAll("[data-portion]").forEach((btn) => {
      btn.addEventListener("click", () => this.setPortion(Number(btn.getAttribute("data-portion"))));
    });
  }

  /** Redraw only the ingredient list, so focus stays in the edited field. */
  replaceConstituentsSection() {
    const section = this.querySelector(".entry-section--constituents");
    if (!section) return;
    section.outerHTML = this.renderConstituentsSection(this._appPrefs?.optionalNutrientGoals);
    this.bindConstituentHandlers();
  }

  /**
   * When unlocked, user edits display values → write back into base / scale.
   * Saving runs this for every field, so a value that still reads as the form
   * wrote it is left alone: its rounding must not count as an edit.
   */
  onNutritionEdit(input) {
    if (this.nutritionLocked || !this.baseNutrition) return;
    const key = input.name;
    if (!NUTRITION_KEYS.includes(key) && key !== "fiberG") return;
    const raw = input.value.trim();
    const current = nutritionText(
      key,
      scaleNutrition(this.baseNutrition, this.nutritionScale())[key],
      energyUnitFromPrefs(this._appPrefs),
    );
    if (raw === current || (raw !== "" && current !== "" && Number(raw) === Number(current))) return;
    if (this.constituents.length) {
      // Manual top-level edits invalidate the constituent breakdown.
      this.constituents = [];
    }
    const scale = Math.max(this.nutritionScale(), 0.0001);
    if (raw === "") {
      this.baseNutrition[key] = null;
      return;
    }
    const displayed = Number(raw);
    if (!Number.isFinite(displayed)) return;
    if (key === "calories") {
      const unit = energyUnitFromPrefs(this._appPrefs);
      this.baseNutrition.calories = Math.round(energyToKcal(displayed, unit) / scale);
    } else {
      this.baseNutrition[key] = displayed / scale;
    }
  }

  applyScaleToNutritionFields() {
    const unit = energyUnitFromPrefs(this._appPrefs);
    const scale = this.currentScale();
    const scaled = scaleNutrition(this.baseNutrition, this.nutritionScale());
    const grams = this.currentServingGrams();
    const hidden = /** @type {HTMLInputElement|null} */ (this.querySelector("#quantityG"));
    if (hidden) hidden.value = this.gramsAssumed ? "" : String(grams);
    const totalEl = this.querySelector("[data-serving-total]");
    if (totalEl) totalEl.textContent = `~${formatGramsDisplay(grams)} g`;
    const resultEl = this.querySelector("[data-label-result]");
    if (resultEl) resultEl.textContent = this.labelResultText();

    for (const key of ["calories", "proteinG", "carbsG", "fatG", "fiberG", ...MICRO_FIELDS.map(([k]) => k)]) {
      const el = /** @type {HTMLInputElement|null} */ (this.querySelector(`[name="${key}"]`));
      if (el) el.value = nutritionText(key, scaled[key], unit);
    }

    const scaledRows = scaleAllConstituents(this.constituents, scale);
    this.querySelectorAll("[data-constituent-index]").forEach((card) => {
      const index = Number(card.getAttribute("data-constituent-index"));
      const row = scaledRows[index];
      if (!row) return;
      const macros = card.querySelector("[data-constituent-macros]");
      if (macros) {
        macros.textContent = t("entry.constituents.macros", {
          calories: formatNumber(energyQuantity(Math.round(row.calories), unit)),
          unit: energyUnitLabel(unit),
          protein: formatQuantity(row.proteinG),
          carbs: formatQuantity(row.carbsG),
          fat: formatQuantity(row.fatG),
        });
      }
    });
  }

  /** Preserve in-progress form values into existing/prefill for re-render. */
  captureFormIntoSource() {
    const form = /** @type {HTMLFormElement|null} */ (this.querySelector("form"));
    if (!form) return;
    const fd = new FormData(form);
    /** @type {Record<string, any>} */
    const target = this.existing ?? this.prefill ?? (this.prefill = {});
    target.name = String(fd.get("name") || target.name || "");
    target.mealType = String(fd.get("mealType") || target.mealType || "snack");
    target.time = String(fd.get("time") || target.time || nowHm());
    target.note = fd.get("note") ? String(fd.get("note")) : target.note ?? null;
    target.quantityG = this.currentServingGrams();
    target.servingUnitOptions = this.servingUnitOptions;
    target.selectedServingUnit = this.selectedServingUnit;
    const resolvedQty = this.resolvedQuantity();
    target.selectedServingQuantity = resolvedQty != null && resolvedQty > 0 ? resolvedQty : null;
    if (this.gramsAssumed) Object.assign(target, this.storedAmount);
    target.constituents = scaleAllConstituents(this.constituents, this.currentScale());
    if (this.baseNutrition) {
      const scaled = scaleNutrition(this.baseNutrition, this.currentScale());
      Object.assign(target, scaled);
    }
    if (!this.existing && !this.prefill) this.prefill = target;
  }

  /**
   * Build a FoodEntry snapshot from the current review form (does not persist).
   * @returns {import('../lib/chompass-core/models.js').FoodEntry|null}
   */
  buildEntryFromForm() {
    const form = /** @type {HTMLFormElement|null} */ (this.querySelector("form"));
    if (!form) return null;
    for (const input of this.querySelectorAll("[data-nutrition]")) {
      this.onNutritionEdit(/** @type {HTMLInputElement} */ (input));
    }
    const fd = new FormData(form);
    const scale = this.currentScale();
    const scaled = scaleNutrition(/** @type {Record<string, unknown>} */ (this.baseNutrition ?? {}), scale);
    const servingGrams = this.currentServingGrams();
    const qty = this.resolvedQuantity();
    const constituents = scaleAllConstituents(this.constituents, scale).filter(
      (c) => c.name.trim(),
    );

    /** @type {import('../lib/chompass-core/models.js').FoodEntry} */
    const entry = {
      // Keep fields this form does not know (synced or added later).
      ...(this.existing ?? {}),
      id: this.existing?.id ?? crypto.randomUUID(),
      name: String(fd.get("name") || "").trim() || "Food",
      mealType: /** @type {any} */ (fd.get("mealType")),
      date: this.date,
      time: this.favoriteMode
        ? (this.existing?.time ?? nowHm())
        : String(fd.get("time") || nowHm()),
      quantityG: servingGrams > 0 ? Math.round(servingGrams * 10) / 10 : null,
      servingUnitOptions: this.servingUnitOptions,
      selectedServingUnit: this.selectedServingUnit,
      selectedServingQuantity: qty != null && qty > 0 ? qty : null,
      constituents,
      calories: Number(scaled.calories ?? 0),
      proteinG: Number(scaled.proteinG ?? 0),
      carbsG: Number(scaled.carbsG ?? 0),
      fatG: Number(scaled.fatG ?? 0),
      fiberG: scaled.fiberG,
      source: this.existing?.source ?? this.prefill?.source ?? "manual",
      note: fd.get("note") ? String(fd.get("note")) : this.prefill?.note ?? null,
      emoji: this.draft?.emoji ?? null,
      grounding: this.existing?.grounding ?? null,
      planned: !!this.existing?.planned,
      barcode: this.ownBarcode,
      productMetadata: this.existing?.productMetadata ?? this.prefill?.productMetadata ?? null,
      microsCompositionSignature:
        this.existing?.microsCompositionSignature ?? this.prefill?.microsCompositionSignature ?? null,
    };
    for (const key of ALL_MICRO_KEYS) {
      if (key === "fiberG") continue;
      entry[key] = scaled[key] ?? null;
    }
    // Weight still unknown: write back what was stored, not the form's 100 g.
    if (this.gramsAssumed) Object.assign(entry, this.storedAmount);
    // A saved or recent food under review (it carries its source id) is a copy.
    if (!this.existing && (this.fromSaved || this.prefill?.id)) {
      return duplicatedForLogging(entry, entry.date, entry.time, entry.mealType);
    }
    return entry;
  }

  /**
   * The entry to log. A changed meal gets a name of its own here, whether the
   * name was proposed or typed, so it cannot replace another saved food.
   */
  async entryToLog() {
    const entry = this.buildEntryFromForm();
    if (!entry || !this.variant) return entry;
    await this.loadChangeContext();
    return {
      ...entry,
      name: freeVariantName(entry.name, this.variant.original, this.constituents, this.savedFoods ?? []),
    };
  }

  /**
   * @param {{ resumeCapture: boolean }} opts
   */
  async commitToProgressiveMeal(opts) {
    if (this.existing || this.correcting) return;
    const entry = await this.entryToLog();
    if (!entry) return;
    addToProgressiveMeal({
      analysis: entry,
      mealType: entry.mealType,
      source: entry.source,
      selectedServingUnit: entry.selectedServingUnit ?? null,
      selectedServingQuantity: entry.selectedServingQuantity ?? null,
      resumeCapture: opts.resumeCapture,
    });
    if (opts.resumeCapture) {
      location.hash = "#/home";
      // DiaryView opens the Add Food sheet via consumeResumeProgressiveCapture.
    } else {
      location.hash = "#/home";
    }
  }

  /**
   * Submit-time check for the `novalidate` form (Codeberg #181): native
   * validation refuses to submit when an invalid control sits in a collapsed
   * <details> it cannot focus, so Save did nothing. Open those sections
   * first, then let the browser report and focus the first invalid control.
   * @returns {boolean} false when the form is invalid
   */
  reportInvalidFields() {
    const form = /** @type {HTMLFormElement|null} */ (this.querySelector("form"));
    if (!form) return true;
    for (const el of form.querySelectorAll("input, select, textarea")) {
      const control = /** @type {HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement} */ (el);
      if (!control.willValidate || control.validity.valid) continue;
      for (let p = control.parentElement; p; p = p.parentElement) {
        if (p instanceof HTMLDetailsElement) p.open = true;
      }
    }
    return form.reportValidity();
  }

  async onSubmit(ev) {
    ev.preventDefault();
    if (!this.reportInvalidFields()) return;
    if (!this.existing && hasProgressiveMealItems()) {
      await this.commitToProgressiveMeal({ resumeCapture: false });
      return;
    }
    const entry = await this.entryToLog();
    if (!entry) return;
    if (this.favoriteMode) {
      // Codeberg #66: the name is the identity key shared with diary rows and
      // other favorites — a taken name blocks the library save (Android parity).
      if (await favoriteNameTaken(entry.name, this.favoriteId)) {
        this.captureFormIntoSource();
        this.nameError = t("entry.error_name_taken");
        this.servingReady = true;
        this.render();
        return;
      }
      if ((this.existing?.barcode ?? null) !== (entry.barcode ?? null)) await moveBarcode(entry);
      await updateFavorite(entry);
      location.hash = "#/home";
      return;
    }
    if ((this.existing?.barcode ?? null) !== (entry.barcode ?? null)) await moveBarcode(entry);
    await foodEntries.put(entry);
    location.hash = "#/home";
  }

  async onDelete() {
    if (!this.existing) return;
    // this.existing holds unsaved form edits; Undo must bring back the stored row.
    const stored = (await foodEntries.byDate(this.date)).find((e) => e.id === this.existing?.id);
    if (stored) await deleteEntryWithUndo(stored);
    location.hash = "#/home";
  }
}

function nowHm() {
  const d = new Date();
  return `${String(d.getHours()).padStart(2, "0")}:${String(d.getMinutes()).padStart(2, "0")}`;
}

/**
 * @param {import('../lib/chompass-core/models.js').FoodConstituent[]|null|undefined} list
 * @returns {import('../lib/chompass-core/models.js').FoodConstituent[]}
 */
function cloneConstituents(list) {
  if (!Array.isArray(list)) return [];
  return list.map((c) => ({
    ...c,
    servingUnitOptions: Array.isArray(c.servingUnitOptions)
      ? c.servingUnitOptions.map((u) => ({ ...u }))
      : [],
  }));
}

customElements.define("entry-form", EntryForm);

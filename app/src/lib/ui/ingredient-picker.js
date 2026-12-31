// @ts-check
/** "Add ingredient" sheet: search the saved foods, or add an empty row. */
import { openSheet } from "./sheet.js";
import { escapeAttr, escapeHtml } from "./html.js";
import { t } from "../i18n/index.js";
import { formatEnergy } from "../energy-format.js";
import { favoriteKey, filterHistoryTemplates, historyTemplates, listFavorites } from "../saved-meals.js";
import { foodAsConstituent } from "../meal-variants.js";

const MAX_ROWS = 60;

/**
 * @param {{
 *   unit: "kcal"|"kj",
 *   onPick: (row: import('../chompass-core/models.js').FoodConstituent) => void,
 *   onManual: () => void,
 * }} opts
 */
export async function openIngredientPicker(opts) {
  const [favorites, history] = await Promise.all([listFavorites(), historyTemplates()]);
  const keys = new Set(favorites.map(favoriteKey));
  const foods = [...favorites, ...history.filter((e) => !keys.has(favoriteKey(e)))];
  /** @type {typeof foods} */
  let shown = [];

  const sheet = openSheet({
    title: t("entry.constituents.add"),
    body: `
      <div class="ingredient-picker">
        <button type="button" class="btn btn--ghost" data-manual>${escapeHtml(t("entry.constituents.add_manual"))}</button>
        <input type="search" class="saved-meals-search" data-search
          placeholder="${escapeAttr(t("saved_meals.search_placeholder"))}" aria-label="${escapeAttr(t("saved_meals.search_placeholder"))}" />
        <div data-list></div>
      </div>`,
  });
  const list = /** @type {HTMLElement} */ (sheet.body.querySelector("[data-list]"));
  const search = /** @type {HTMLInputElement} */ (sheet.body.querySelector("[data-search]"));

  const paint = () => {
    shown = filterHistoryTemplates(foods, search.value).slice(0, MAX_ROWS);
    list.innerHTML = shown.length
      ? `<div class="recents-list sheet-recents">${shown
          .map((e, i) => {
            const grams = e.quantityG != null && e.quantityG > 0 ? ` · ${Math.round(e.quantityG)} g` : "";
            return `<button type="button" data-pick="${i}"><strong>${escapeHtml(e.name)}</strong><br/>
              <span class="recents-meta">${formatEnergy(Math.round(e.calories), opts.unit)}${grams}</span></button>`;
          })
          .join("")}</div>`
      : `<p class="empty-state">${escapeHtml(t("diary.nothing"))}</p>`;
  };
  paint();

  search.addEventListener("input", paint);
  list.addEventListener("click", (ev) => {
    const btn = /** @type {HTMLElement} */ (ev.target).closest("[data-pick]");
    const food = btn ? shown[Number(btn.getAttribute("data-pick"))] : null;
    if (!food) return;
    sheet.close();
    opts.onPick(foodAsConstituent(food));
  });
  sheet.body.querySelector("[data-manual]")?.addEventListener("click", () => {
    sheet.close();
    opts.onManual();
  });
  return sheet;
}

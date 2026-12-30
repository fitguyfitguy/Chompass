// @ts-check
/**
 * Saved Meals helpers — Recents / Frequent / Favorites, mirroring Android
 * FoodRepository recentFoodTemplates / frequentFoodGroups / toggleFavorite.
 */
import { foodEntries, favorites as favoritesStore } from "./db.js";
import { localIsoDate } from "./date.js";
import { eaten } from "./chompass-core/models.js";
import { normalizeBarcodeCode, sameProductCode } from "./chompass-core/barcode-code.js";

/** @param {import('./chompass-core/models.js').FoodEntry | {name?: string}} entry */
export function favoriteKey(entry) {
  return String(entry.name ?? "")
    .trim()
    .toLowerCase();
}

// One shared base-sensitivity collator for name sorts. Passing options to
// String.localeCompare constructs a new Intl.Collator per comparison, which
// dominated frequentGroupsFrom on a 90-day window (~6 ms for 364 entries).
let baseCollator = null;
/** @param {string} a @param {string} b */
function compareNamesBase(a, b) {
  baseCollator ??= new Intl.Collator(undefined, { sensitivity: "base" });
  return baseCollator.compare(a, b);
}

/**
 * The one place that turns an existing food into a new diary row: chip re-log,
 * Change, saved-meal review, duplicate and copy from day.
 * @param {import('./chompass-core/models.js').FoodEntry} entry
 * @param {string} [date]
 * @param {string} [time]
 * @param {string} [mealType]
 */
export function duplicatedForLogging(entry, date, time, mealType) {
  const now = new Date();
  const hm = `${String(now.getHours()).padStart(2, "0")}:${String(now.getMinutes()).padStart(2, "0")}`;
  return {
    ...entry,
    id: crypto.randomUUID(),
    date: date ?? entry.date,
    time: time ?? hm,
    mealType: mealType ?? entry.mealType,
    recipeLogId: null,
    planned: false,
  };
}

/**
 * Log now: the plan becomes eaten food at the current date and time, same id.
 * Mirrors Android `confirmPlannedEntry`.
 * @param {import('./chompass-core/models.js').FoodEntry} entry
 * @param {Date} [now]
 * @returns {import('./chompass-core/models.js').FoodEntry}
 */
export function loggedPlan(entry, now = new Date()) {
  return {
    ...entry,
    date: localIsoDate(now),
    time: `${String(now.getHours()).padStart(2, "0")}:${String(now.getMinutes()).padStart(2, "0")}`,
    planned: false,
  };
}

/**
 * @param {import('./chompass-core/models.js').FoodEntry[]} entries
 * @param {number} days
 */
function entriesInWindow(entries, days) {
  const cutoff = Date.now() - days * 86400000;
  return entries.filter((e) => {
    const ts = Date.parse(`${e.date}T${e.time || "12:00"}`);
    return !Number.isNaN(ts) && ts >= cutoff;
  });
}

/**
 * Local ISO date at the entriesInWindow cutoff instant. Entries on/after
 * this date are a superset of the exact window (entriesInWindow still
 * applies the precise timestamp filter), so an index range query on the
 * date can replace cloning the whole diary for windowed reads.
 * @param {number} days
 * @returns {string}
 */
function windowCutoffIsoDate(days) {
  const d = new Date(Date.now() - days * 86400000);
  const mm = String(d.getMonth() + 1).padStart(2, "0");
  const dd = String(d.getDate()).padStart(2, "0");
  return `${d.getFullYear()}-${mm}-${dd}`;
}

/**
 * @param {number} days
 * @returns {Promise<import('./chompass-core/models.js').FoodEntry[]>}
 */
async function entriesInWindowFromStore(days) {
  const iso = windowCutoffIsoDate(days);
  const rows = await foodEntries.since(iso);
  const cutoff = Date.now() - days * 86400000;
  // Rows after the boundary date are in-window by date alone, the same
  // result entriesInWindow's timestamp check gives for well-formed times.
  // Only the boundary date (and malformed times anywhere) needs the parse.
  return rows.filter((e) => {
    if (e.date > iso && /^\d{2}:\d{2}(:\d{2}(\.\d+)?)?$/.test(e.time || "12:00")) return true;
    const ts = Date.parse(`${e.date}T${e.time || "12:00"}`);
    return !Number.isNaN(ts) && ts >= cutoff;
  });
}

/**
 * Newest-first templates, one per favoriteKey.
 * @param {import('./chompass-core/models.js').FoodEntry[]} entries
 * @param {number} [limit]
 */
export function recentTemplatesFrom(entries, limit = 50) {
  const seen = new Set();
  /** @type {import('./chompass-core/models.js').FoodEntry[]} */
  const out = [];
  entries
    .slice()
    .sort((a, b) => `${b.date}T${b.time}`.localeCompare(`${a.date}T${a.time}`))
    .forEach((e) => {
      const key = favoriteKey(e);
      if (!key || seen.has(key)) return;
      seen.add(key);
      out.push(e);
    });
  return out.slice(0, limit);
}

/**
 * Newest-first templates, one per favoriteKey, within `days`.
 * @param {number} [days]
 * @param {number} [limit]
 */
export async function recentFoodTemplates(days = 30, limit = 50) {
  return recentTemplatesFrom(await entriesInWindowFromStore(days), limit);
}

/**
 * All-time diary collapse (newest row per favoriteKey) for Saved Meals Recents.
 * @returns {Promise<import('./chompass-core/models.js').FoodEntry[]>}
 */
export async function historyTemplates() {
  return recentTemplatesFrom(await foodEntries.all(), Number.POSITIVE_INFINITY);
}

/**
 * Substring, case-insensitive name match. Blank query returns `list` as-is.
 * @param {import('./chompass-core/models.js').FoodEntry[]} list
 * @param {string} query
 */
export function filterHistoryTemplates(list, query) {
  const q = String(query ?? "").trim().toLowerCase();
  if (!q) return list;
  return list.filter((e) => e.name.toLowerCase().includes(q));
}

/**
 * Recents display order. `list` is already unique-by-favoriteKey.
 * Filter first, then sort.
 * @param {import('./chompass-core/models.js').FoodEntry[]} list
 * @param {"recent"|"name"|"size"} [sort]
 */
export function sortHistoryTemplates(list, sort = "recent") {
  const copy = list.slice();
  if (sort === "name") {
    return copy.sort((a, b) => compareNamesBase(a.name, b.name));
  }
  if (sort === "size") {
    return copy.sort(
      (a, b) =>
        (b.calories ?? 0) - (a.calories ?? 0) ||
        compareNamesBase(a.name, b.name),
    );
  }
  return copy.sort((a, b) => `${b.date}T${b.time}`.localeCompare(`${a.date}T${a.time}`));
}

/**
 * @param {import('./chompass-core/models.js').FoodEntry[]} entries
 * @returns {{template: import('./chompass-core/models.js').FoodEntry, count: number}[]}
 */
export function frequentGroupsFrom(entries) {
  /** @type {Map<string, {count: number, template: import('./chompass-core/models.js').FoodEntry}>} */
  const aggregates = new Map();
  for (const e of entries) {
    const key = favoriteKey(e);
    if (!key) continue;
    const existing = aggregates.get(key);
    if (!existing) {
      aggregates.set(key, { count: 1, template: e });
    } else {
      const newer = `${e.date}T${e.time}`.localeCompare(`${existing.template.date}T${existing.template.time}`) > 0;
      aggregates.set(key, {
        count: existing.count + 1,
        template: newer ? e : existing.template,
      });
    }
  }
  return [...aggregates.values()].sort(
    (a, b) => b.count - a.count || compareNamesBase(a.template.name, b.template.name)
  );
}

/**
 * @param {number} [days]
 * @returns {Promise<{template: import('./chompass-core/models.js').FoodEntry, count: number}[]>}
 */
export async function frequentFoodGroups(days = 90) {
  return frequentGroupsFrom(await entriesInWindowFromStore(days));
}

const USUAL_MIN_LOGS = 3;
const USUAL_WINDOW_MINUTES = 90;

/**
 * Foods logged at least 3 times within 90 minutes of this time of day, most
 * often first. Empty when there is no habit yet.
 * @param {import('./chompass-core/models.js').FoodEntry[]} entries last 30 days
 * @param {Date} now
 */
export function usualAroundNow(entries, now) {
  const minuteNow = now.getHours() * 60 + now.getMinutes();
  const near = eaten(entries).filter((e) => {
    const [h, m] = String(e.time ?? "").split(":").map(Number);
    if (!Number.isFinite(h) || !Number.isFinite(m)) return false;
    // Rows planned for a future day are not logs yet.
    if (Date.parse(`${e.date}T${e.time}`) > now.getTime()) return false;
    const gap = Math.abs(h * 60 + m - minuteNow);
    return Math.min(gap, 1440 - gap) <= USUAL_WINDOW_MINUTES;
  });
  const newest = new Map(recentTemplatesFrom(entries, Number.POSITIVE_INFINITY).map((e) => [favoriteKey(e), e]));
  return frequentGroupsFrom(near)
    .filter((g) => g.count >= USUAL_MIN_LOGS)
    .map((g) => newest.get(favoriteKey(g.template)) ?? g.template);
}

/**
 * Two hub rows from already-windowed diary snapshots. Recents are newest
 * first and unique by favoriteKey; frequents are count-desc (then name)
 * and skip keys already shown in recents. With `now`, foods usually logged
 * around this time lead the recents.
 * @param {import('./chompass-core/models.js').FoodEntry[]} recentWindow
 * @param {import('./chompass-core/models.js').FoodEntry[]} frequentWindow
 * @param {number} [perRow]
 * @param {Date|null} [now]
 * @returns {{recents: import('./chompass-core/models.js').FoodEntry[], frequents: import('./chompass-core/models.js').FoodEntry[]}}
 */
export function quickRelogRowsFrom(recentWindow, frequentWindow, perRow = 10, now = null) {
  const usual = now ? usualAroundNow(recentWindow, now) : [];
  const usualKeys = new Set(usual.map(favoriteKey));
  const recents = [
    ...usual,
    ...recentTemplatesFrom(recentWindow, perRow + usual.length).filter((e) => !usualKeys.has(favoriteKey(e))),
  ].slice(0, perRow);
  const recentKeys = new Set(recents.map(favoriteKey).filter(Boolean));
  const frequents = frequentGroupsFrom(frequentWindow)
    .filter((g) => {
      const key = favoriteKey(g.template);
      return key && !recentKeys.has(key);
    })
    .slice(0, perRow)
    .map((g) => g.template);
  return { recents, frequents };
}

/**
 * Hub chips: recents (30 days) then frequents (90 days), one diary decode.
 * @param {number} [perRow]
 * @returns {Promise<{recents: import('./chompass-core/models.js').FoodEntry[], frequents: import('./chompass-core/models.js').FoodEntry[]}>}
 */
export async function quickRelogRows(perRow = 10) {
  // One 90-day index read serves both windows (the 30-day set is a subset).
  const frequentWindow = await entriesInWindowFromStore(90);
  const recentWindow = entriesInWindow(frequentWindow, 30);
  return quickRelogRowsFrom(recentWindow, frequentWindow, perRow, new Date());
}

export async function listFavorites() {
  return favoritesStore.all();
}

/**
 * Pure update normalization for a stored favorite (Codeberg #66, Android
 * FoodRepository.updateFavorite parity): the id stays as passed so the sync
 * LWW chain survives renames (which change favoriteKey), and recipeLogId is
 * normalized to null — a favorite is a standalone saved food.
 * @param {import('./chompass-core/models.js').FoodEntry} entry
 * @returns {import('./chompass-core/models.js').FoodEntry}
 */
export function normalizedFavoriteUpdate(entry) {
  return { ...entry, recipeLogId: null };
}

/**
 * Update a stored favorite in place (Codeberg #66): favorites are a
 * permanently editable saved-foods library. Same id → IndexedDB put replaces
 * the row; the caller has already checked the name is not taken.
 * @param {import('./chompass-core/models.js').FoodEntry} entry
 * @returns {Promise<import('./chompass-core/models.js').FoodEntry>}
 */
export async function updateFavorite(entry) {
  const copy = normalizedFavoriteUpdate(entry);
  await favoritesStore.put(copy);
  return copy;
}

/**
 * Pure insert-or-replace plan for [upsertFavorite] (Android
 * FoodRepository.upsertFavorite parity): the same [favoriteKey] replaces in
 * place keeping the stored id (recipeLogId normalized to null); a new key
 * appends with the entry's own id. Never removes — saving the same product
 * twice must not delete anything.
 * @param {import('./chompass-core/models.js').FoodEntry[]} list current favorites
 * @param {import('./chompass-core/models.js').FoodEntry} entry entry to store
 * @returns {{ next: import('./chompass-core/models.js').FoodEntry[], stored: import('./chompass-core/models.js').FoodEntry, inserted: boolean }}
 */
export function favoriteUpsertPlan(list, entry) {
  const idx = list.findIndex((f) => favoriteKey(f) === favoriteKey(entry));
  if (idx >= 0) {
    const stored = normalizedFavoriteUpdate({ ...entry, id: list[idx].id });
    const next = list.slice();
    next[idx] = stored;
    return { next, stored, inserted: false };
  }
  const stored = normalizedFavoriteUpdate({ ...entry });
  return { next: [...list, stored], stored, inserted: true };
}

/**
 * Insert-or-replace a favorite by favoriteKey without writing a diary row
 * A fresh barcode review can be saved straight to favorites. A
 * replace keeps the stored favorite's id (sync LWW chain survives), a new
 * key appends a new id; `favorites.put` touches the sync revision either
 * way. Never removes — callers own removal via [toggleFavorite].
 * @param {import('./chompass-core/models.js').FoodEntry} entry
 * @returns {Promise<import('./chompass-core/models.js').FoodEntry>} the stored favorite
 */
export async function upsertFavorite(entry) {
  if (!favoriteKey(entry)) return entry;
  const list = await favoritesStore.all();
  const { stored } = favoriteUpsertPlan(list, entry);
  await favoritesStore.put(stored);
  return stored;
}

/**
 * Pure rename-collision check (Android FoodRepository.favoriteRenameBlocklist
 * parity): true when [name] identifies any diary row or any favorite other
 * than the one being renamed — the name is the identity key, so a taken name
 * blocks the save instead of silently forking identities.
 * @param {string} name
 * @param {import('./chompass-core/models.js').FoodEntry[]} diary
 * @param {import('./chompass-core/models.js').FoodEntry[]} favorites
 * @param {string|null} [selfId] id of the favorite being renamed (own key allowed)
 */
export function favoriteNameTakenFrom(name, diary, favorites, selfId = null) {
  const key = favoriteKey({ name });
  if (!key) return false;
  return (
    diary.some((e) => favoriteKey(e) === key) ||
    favorites.some((f) => f.id !== selfId && favoriteKey(f) === key)
  );
}

/**
 * @param {string} name
 * @param {string|null} [selfId]
 * @returns {Promise<boolean>}
 */
export async function favoriteNameTaken(name, selfId = null) {
  return favoriteNameTakenFrom(name, await foodEntries.all(), await favoritesStore.all(), selfId);
}

/** @param {import('./chompass-core/models.js').FoodEntry} entry */
export async function isFavorite(entry) {
  const key = favoriteKey(entry);
  const list = await favoritesStore.all();
  return list.some((f) => favoriteKey(f) === key);
}

/**
 * Toggle favorite by favoriteKey — stores a full FoodEntry copy.
 * @param {import('./chompass-core/models.js').FoodEntry} entry
 * @returns {Promise<boolean>} true if now favorited
 */
export async function toggleFavorite(entry) {
  const key = favoriteKey(entry);
  if (!key) return false;
  const list = await favoritesStore.all();
  const idx = list.findIndex((f) => favoriteKey(f) === key);
  if (idx >= 0) {
    await favoritesStore.delete(list[idx].id);
    return false;
  }
  const copy = {
    ...entry,
    id: crypto.randomUUID(),
    recipeLogId: null,
    planned: false,
  };
  await favoritesStore.put(copy);
  return true;
}

/**
 * The food a scan of [code] opens: the newest row tied to that code, or the
 * favorite of the same food. Mirrors Android `ownFoodForBarcode`.
 * @param {import('./chompass-core/models.js').FoodEntry[]} entries
 * @param {import('./chompass-core/models.js').FoodEntry[]} favorites
 * @param {string} code normalized code
 * @returns {import('./chompass-core/models.js').FoodEntry|null}
 */
export function ownFoodFrom(entries, favorites, code) {
  const at = (/** @type {import('./chompass-core/models.js').FoodEntry} */ e) => `${e.date ?? ""}T${e.time ?? ""}`;
  const newest = [...entries, ...favorites]
    .filter((e) => e.barcode && sameProductCode(e.barcode, code))
    .reduce((/** @type {any} */ best, e) => (!best || at(e) > at(best) ? e : best), null);
  if (!newest) return null;
  const favorite = favorites.find((f) => favoriteKey(f) === favoriteKey(newest));
  return favorite ? { ...favorite, barcode: newest.barcode } : newest;
}

/** @param {string} raw scanned text */
export async function ownFoodForBarcode(raw) {
  const code = normalizeBarcodeCode(raw);
  return code ? ownFoodFrom(await foodEntries.all(), await favoritesStore.all(), code) : null;
}

/**
 * Rows that lose their barcode when a food (all its [foodKeys]) gets [code]:
 * its own rows with an older code, and other foods that had [code]. Each log
 * carries the code, so one row alone would leave the next scan unchanged.
 * Mirrors Android `FoodRepository.moveBarcode`.
 * @param {import('./chompass-core/models.js').FoodEntry[]} rows
 * @param {string[]} foodKeys
 * @param {string|null} code
 */
export function outdatedBarcodeRows(rows, foodKeys, code) {
  return rows.filter(
    (r) => r.barcode && foodKeys.includes(favoriteKey(r)) !== Boolean(code && sameProductCode(r.barcode, code)),
  );
}

/**
 * Call before saving [entry] with a changed barcode; [entry] itself is saved by the caller.
 * @param {import('./chompass-core/models.js').FoodEntry} entry
 */
export async function moveBarcode(entry) {
  const [entries, favorites] = await Promise.all([foodEntries.all(), favoritesStore.all()]);
  const stored = [...entries, ...favorites].find((e) => e.id === entry.id);
  const keys = [favoriteKey(entry), favoriteKey(stored ?? entry)];
  const code = entry.barcode ?? null;
  for (const e of outdatedBarcodeRows(entries, keys, code)) await foodEntries.put({ ...e, barcode: null });
  for (const f of outdatedBarcodeRows(favorites, keys, code)) await favoritesStore.put({ ...f, barcode: null });
}

/**
 * Prefill shape used by entry-form / analyze recents. Leaves out the old time
 * and meal so the review defaults to now, like a one-tap re-log.
 * @param {import('./chompass-core/models.js').FoodEntry} e
 * @returns {import('./chompass-core/models.js').FoodEntry}
 */
export function toPrefill(e) {
  const source = /** @type {Record<string, any>} */ (e);
  const out = /** @type {import('./chompass-core/models.js').FoodEntry} */ ({
    id: e.id,
    name: e.name,
    calories: e.calories,
    proteinG: e.proteinG,
    carbsG: e.carbsG,
    fatG: e.fatG,
    quantityG: e.quantityG ?? null,
    servingUnitOptions: e.servingUnitOptions ?? [],
    selectedServingUnit: e.selectedServingUnit ?? null,
    selectedServingQuantity: e.selectedServingQuantity ?? null,
    constituents: structuredClone(e.constituents ?? []),
    microsCompositionSignature: source.microsCompositionSignature ?? null,
    emoji: source.emoji ?? null,
    productMetadata: source.productMetadata ?? null,
    date: e.date,
    source: e.source ?? "manual",
    note: e.note ?? null,
    grounding: e.grounding ?? null,
    barcode: e.barcode ?? null,
    recipeLogId: null,
  });
  for (const key of [
    "sugarG",
    "addedSugarG",
    "fiberG",
    "saturatedFatG",
    "monounsaturatedFatG",
    "polyunsaturatedFatG",
    "cholesterolMg",
    "sodiumMg",
    "potassiumMg",
    "transFatG",
    "calciumMg",
    "ironMg",
    "magnesiumMg",
    "zincMg",
    "vitaminAMcg",
    "vitaminCMg",
    "vitaminDMcg",
    "vitaminB12Mcg",
    "vitaminEMg",
    "vitaminKMcg",
    "folateMcg",
    "omega3G",
    "caffeineMg",
  ]) {
    out[key] = e[key] ?? null;
  }
  return out;
}

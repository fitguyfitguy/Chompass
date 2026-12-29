// @ts-check
/** Diary changes that offer Undo instead of asking first. */
import { foodEntries } from "../db.js";
import { t } from "../i18n/index.js";
import { showUndoToast } from "./toast.js";

/** Undo can outlive the view that started it, so refresh the one on screen. */
function refreshDiary() {
  const view = /** @type {any} */ (document.querySelector("diary-view"));
  view?.render?.();
}

/**
 * Delete a diary row and offer Undo.
 * @param {import('../chompass-core/models.js').FoodEntry} entry the stored row
 */
export async function deleteEntryWithUndo(entry) {
  await foodEntries.delete(entry.id);
  refreshDiary();
  showUndoToast(t("toast.deleted"), async () => {
    await foodEntries.put(entry);
    refreshDiary();
  });
}

/**
 * Store a one-tap re-log and offer Undo.
 * @param {import('../chompass-core/models.js').FoodEntry} entry
 */
export async function logEntryWithUndo(entry) {
  await foodEntries.put(entry);
  refreshDiary();
  showUndoToast(t("toast.logged", { name: entry.name }), async () => {
    await foodEntries.delete(entry.id);
    refreshDiary();
  });
}

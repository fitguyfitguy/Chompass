// @ts-check
import { openDB, Store } from "../../vendor/idb.js";
import {
  DEFAULT_OPTIONAL_NUTRIENT_GOALS,
  DEFAULT_HOME_TOP,
  DEFAULT_FOOD_CHIPS,
  DEFAULT_NUTRIENT_CARD_COUNT,
  DEFAULT_AVERAGES_SELECTION,
  ANDROID_PREF_DEFAULTS,
  migrateLegacyCaffeineLimit,
} from "./home-nutrients.js";
import { goalJournalIdFor } from "./chompass-core/macro-plan.js";
import { revisionKey, separateFavoriteRevisions } from "./chompass-core/sync-format.js";

// Marketing hero (web/app/demo.html) runs the real app shell against a throwaway
// database (window.CHOMPASS_DEMO is set by demo.html before this module evaluates).
// Never seed demo data over real user data.
const DB_NAME =
  typeof window !== "undefined" && /** @type {any} */ (window).CHOMPASS_DEMO
    ? "chompass-pwa-demo"
    : "chompass-pwa";
const DB_VERSION = 9;

/** @type {Promise<IDBDatabase>|null} */
let dbPromise = null;

function openChompassDb() {
  return openDB(DB_NAME, DB_VERSION, (db, oldVersion) => {
    if (oldVersion < 1) {
      db.createObjectStore("foodEntries", { keyPath: "id" }).createIndex("date", "date");
      db.createObjectStore("weights", { keyPath: "id" }).createIndex("date", "date");
      db.createObjectStore("bodyFat", { keyPath: "id" }).createIndex("date", "date");
      db.createObjectStore("measurements", { keyPath: "id" }).createIndex("date", "date");
      db.createObjectStore("water", { keyPath: "id" }).createIndex("date", "date");
      db.createObjectStore("profile", { keyPath: "id" });
      db.createObjectStore("keys", { keyPath: "id" });
    }
    if (oldVersion < 2) {
      if (!db.objectStoreNames.contains("prefs")) db.createObjectStore("prefs", { keyPath: "id" });
      if (!db.objectStoreNames.contains("chat")) db.createObjectStore("chat", { keyPath: "id" });
    }
    if (oldVersion < 3) {
      if (!db.objectStoreNames.contains("favorites")) db.createObjectStore("favorites", { keyPath: "id" });
      if (!db.objectStoreNames.contains("recipes")) db.createObjectStore("recipes", { keyPath: "id" });
    }
    if (oldVersion < 4) {
      if (!db.objectStoreNames.contains("dailyNotes")) {
        db.createObjectStore("dailyNotes", { keyPath: "id" }).createIndex("date", "date");
      }
      if (!db.objectStoreNames.contains("nicotine")) db.createObjectStore("nicotine", { keyPath: "id" }).createIndex("date", "date");
    }
    // Nicotine tracker landed after daily notes on the same DB version 4 (both
    // used v4 in their feature branches); devices already on v4 would skip the
    // upgrade block, so the nicotine store gets its own version bump.
    if (oldVersion < 5) {
      if (!db.objectStoreNames.contains("nicotine")) db.createObjectStore("nicotine", { keyPath: "id" }).createIndex("date", "date");
    }
    // Caffeine tracker (device-pass revision): own store, own version bump.
    if (oldVersion < 6) {
      if (!db.objectStoreNames.contains("caffeine")) db.createObjectStore("caffeine", { keyPath: "id" }).createIndex("date", "date");
    }
    // Per-day goal journal (Codeberg #60): entries keyed by ISO date, with the
    // deterministic per-day sync id (goalJournalIdFor) as `id` for sync merges.
    if (oldVersion < 7) {
      if (!db.objectStoreNames.contains("goalJournal")) {
        db.createObjectStore("goalJournal", { keyPath: "date" }).createIndex("date", "date");
      }
    }
    // Untracked days (#106): 5.2.0 shipped the store consumers without the
    // store or a version bump, so installs upgrading from v7 threw
    // NotFoundError on Home (#112). Own version bump, same pattern as
    // nicotine/caffeine above.
    if (oldVersion < 8) {
      if (!db.objectStoreNames.contains("untrackedDays")) {
        db.createObjectStore("untrackedDays", { keyPath: "date" }).createIndex("date", "date");
      }
    }
    // Scale composition metrics (bone / water / muscle / lean / visceral): own
    // store + own version bump, same pattern as the trackers above.
    if (oldVersion < 9) {
      if (!db.objectStoreNames.contains("bodyComposition")) {
        db.createObjectStore("bodyComposition", { keyPath: "id" }).createIndex("date", "date");
      }
    }
  });
}

async function db() {
  if (!dbPromise) dbPromise = openChompassDb();
  return dbPromise;
}

/** @param {string} storeName */
async function store(storeName) {
  return new Store(await db(), storeName);
}

/**
 * Raw access to a single object store's Store wrapper (bulk demo seeding,
 * diagnostics). Prefer the typed collections above in app code.
 * @param {string} storeName
 */
export async function rawStore(storeName) {
  return store(storeName);
}

/** @type {number} */
let revisionHooksSuppressed = 0;

/**
 * Suppress sync revision touch/tombstone while applying a merged sync document.
 * @template T
 * @param {() => Promise<T>} fn
 * @returns {Promise<T>}
 */
export async function withRevisionHooksSuppressed(fn) {
  revisionHooksSuppressed += 1;
  try {
    return await fn();
  } finally {
    revisionHooksSuppressed -= 1;
  }
}

/**
 * @param {string} id
 * @param {string} kind
 */
/**
 * Sync revisions live in one in-memory map, persisted to prefs in a single
 * debounced write. The old path loaded prefs, cloned the whole revisions
 * map, and saved it back on every record write, so a bulk import cost
 * O(records^2) in cloning (2000 puts took ~8 s at 2000 revisions).
 * @type {Record<string, { updatedAt: string, deletedAt?: string|null, kind?: string }> | null}
 */
let syncRevisionsCache = null;
/** @type {Promise<Record<string, { updatedAt: string, deletedAt?: string|null, kind?: string }>> | null} */
let syncRevisionsLoadPromise = null;
let syncRevisionsDirty = false;
/** @type {ReturnType<typeof setTimeout> | null} */
let syncRevisionsTimer = null;
/**
 * Keys changed locally since the last successful flush. A flush overlays only
 * these onto the map currently in prefs, so a stale tab cannot overwrite
 * another tab's touches with its outdated snapshot of the whole map.
 * @type {Set<string>}
 */
let syncRevisionsDirtyKeys = new Set();
/** Whole-map replace pending (setSyncRevisions): flush saves the cache as-is. */
let syncRevisionsReplaceAll = false;
/** Serializes flushes within this tab so saves never overtake each other. */
let syncRevisionsFlushChain = Promise.resolve();

async function ensureSyncRevisionsCache() {
  if (syncRevisionsCache) return syncRevisionsCache;
  if (!syncRevisionsLoadPromise) {
    syncRevisionsLoadPromise = (async () => {
      const p = await prefs.load();
      syncRevisionsCache = separateFavoriteRevisions(p.syncRevisions ?? {});
      return syncRevisionsCache;
    })();
  }
  return syncRevisionsLoadPromise;
}

/** Current sync revisions, including touches not yet flushed to prefs. */
export async function getSyncRevisions() {
  return ensureSyncRevisionsCache();
}

/** Replace the whole revision map (sync apply) and persist it now. */
export async function setSyncRevisions(revisions) {
  if (syncRevisionsTimer) {
    clearTimeout(syncRevisionsTimer);
    syncRevisionsTimer = null;
  }
  syncRevisionsCache = { ...revisions };
  syncRevisionsLoadPromise = Promise.resolve(syncRevisionsCache);
  syncRevisionsDirtyKeys = new Set(Object.keys(revisions));
  syncRevisionsReplaceAll = true;
  syncRevisionsDirty = true;
  await flushSyncRevisions();
}

/** Persist pending revision touches. No-op when nothing changed. */
export function flushSyncRevisions() {
  const run = () => flushSyncRevisionsOnce();
  const result = syncRevisionsFlushChain.then(run, run);
  syncRevisionsFlushChain = result.then(
    () => undefined,
    () => undefined,
  );
  return result;
}

async function flushSyncRevisionsOnce() {
  if (!syncRevisionsCache || !syncRevisionsDirty) return;
  const cache = syncRevisionsCache;
  const replaceAll = syncRevisionsReplaceAll;
  const snapshot = new Map(Object.entries(cache));
  const dirtyKeys = [...syncRevisionsDirtyKeys];
  const dirtyValues = new Map(dirtyKeys.map((id) => [id, cache[id]]));
  /** @type {Record<string, { updatedAt: string, deletedAt?: string|null, kind?: string }>} */
  let toSave;
  if (replaceAll) {
    toSave = { ...cache };
  } else {
    const p = await prefs.load();
    toSave = separateFavoriteRevisions(p.syncRevisions ?? {});
    for (const [id, rev] of dirtyValues) toSave[id] = rev;
  }
  await prefs.save({ syncRevisions: toSave });
  // Flags clear only after the save resolves. A rejected save keeps the dirty
  // keys, so the next touch or flush retries instead of dropping tombstones.
  // If the cache was replaced wholesale during the save, the newer replace
  // owns the flags and its own queued flush persists it.
  if (syncRevisionsCache !== cache) return;
  for (const id of dirtyKeys) {
    if (cache[id] === dirtyValues.get(id)) syncRevisionsDirtyKeys.delete(id);
  }
  if (replaceAll) syncRevisionsReplaceAll = false;
  if (!replaceAll) {
    // Adopt the merged map (this tab's dirty keys over the latest prefs, so
    // other tabs' touches included) without clobbering touches made while
    // the save was in flight: those hold newer value objects.
    for (const [id, rev] of Object.entries(toSave)) {
      if (cache[id] === undefined || cache[id] === snapshot.get(id)) cache[id] = rev;
    }
    for (const [id, rev] of snapshot) {
      if (!(id in toSave) && cache[id] === rev) delete cache[id];
    }
  }
  syncRevisionsDirty = syncRevisionsReplaceAll || syncRevisionsDirtyKeys.size > 0;
}

/** Reload from prefs after another tab may have flushed, when locally clean. */
async function reloadSyncRevisionsIfClean() {
  const cache = syncRevisionsCache;
  if (!cache || syncRevisionsDirty || syncRevisionsReplaceAll) return;
  const p = await prefs.load();
  if (syncRevisionsCache !== cache || syncRevisionsDirty || syncRevisionsReplaceAll) return;
  syncRevisionsCache = separateFavoriteRevisions(p.syncRevisions ?? {});
  syncRevisionsLoadPromise = Promise.resolve(syncRevisionsCache);
}

// Flush pending touches when the tab hides, so a quick close cannot lose them.
if (typeof document !== "undefined") {
  document.addEventListener("visibilitychange", () => {
    if (document.visibilityState === "hidden") {
      flushSyncRevisions().catch(() => {});
    } else if (document.visibilityState === "visible") {
      reloadSyncRevisionsIfClean().catch(() => {});
    }
  });
}

function scheduleSyncRevisionsFlush() {
  if (syncRevisionsTimer) clearTimeout(syncRevisionsTimer);
  syncRevisionsTimer = setTimeout(() => {
    syncRevisionsTimer = null;
    flushSyncRevisions().catch(() => {});
  }, 250);
}

/**
 * @param {string} id
 * @param {string} kind
 * @param {boolean} deleted
 */
async function recordRevision(id, kind, deleted) {
  const revisions = await ensureSyncRevisionsCache();
  const now = new Date().toISOString();
  const key = revisionKey(id, kind);
  revisions[key] = { updatedAt: now, deletedAt: deleted ? now : null, kind };
  syncRevisionsDirty = true;
  syncRevisionsDirtyKeys.add(key);
  if (deleted) {
    // A tombstone reaches prefs at once, ahead of the debounce kept for live
    // touches. A kill inside the debounce window would lose it, and nothing
    // can backfill a lost tombstone.
    await flushSyncRevisions().catch(() => {
      scheduleSyncRevisionsFlush();
    });
  } else {
    scheduleSyncRevisionsFlush();
  }
}

/**
 * @param {string} id
 * @param {string} kind
 */
async function touchRevision(id, kind) {
  if (revisionHooksSuppressed > 0 || !id) return;
  await recordRevision(id, kind, false);
}

/**
 * @param {string} id
 * @param {string} kind
 */
async function tombstoneRevision(id, kind) {
  if (revisionHooksSuppressed > 0 || !id) return;
  await recordRevision(id, kind, true);
}

/** Touch a revision outside the collection hooks (sync.js entry points). */
export async function touchSyncRevision(id, kind = "food") {
  if (!id) return;
  await recordRevision(id, kind, false);
}

/** Tombstone a revision outside the collection hooks (sync.js entry points). */
export async function tombstoneSyncRevision(id, kind = "food") {
  if (!id) return;
  await recordRevision(id, kind, true);
}

export const foodEntries = {
  /** @param {import('./chompass-core/models.js').FoodEntry} entry */
  async put(entry) {
    const result = await (await store("foodEntries")).put(entry);
    await touchRevision(entry.id, "food");
    return result;
  },
  /** @param {string} id */
  async delete(id) {
    const result = await (await store("foodEntries")).delete(id);
    await tombstoneRevision(id, "food");
    return result;
  },
  /** @param {string} date ISO "YYYY-MM-DD" */
  async byDate(date) {
    return (await store("foodEntries")).getAllFromIndex("date", date);
  },
  /**
   * Entries with date >= isoDate (ISO "YYYY-MM-DD") via the date index, so
   * windowed queries clone only the window, not the whole diary. The bound
   * compares stored ISO strings, which the app writes as timestamps that
   * order like the local dates the old full scan parsed. A stored date
   * string that is not ISO would compare lexicographically instead.
   * @param {string} isoDate
   */
  async since(isoDate) {
    return (await store("foodEntries")).getAllFromIndex(
      "date",
      IDBKeyRange.lowerBound(isoDate),
    );
  },
  async all() {
    return (await store("foodEntries")).getAll();
  },
  async clear() {
    return (await store("foodEntries")).clear();
  },
};

export const favorites = {
  /** @param {import('./chompass-core/models.js').FoodEntry} entry */
  async put(entry) {
    const result = await (await store("favorites")).put(entry);
    await touchRevision(entry.id, "favorite");
    return result;
  },
  /** @param {string} id */
  async delete(id) {
    const result = await (await store("favorites")).delete(id);
    await tombstoneRevision(id, "favorite");
    return result;
  },
  async all() {
    return (await store("favorites")).getAll();
  },
  async clear() {
    return (await store("favorites")).clear();
  },
};

export const recipes = {
  /** @param {import('./chompass-core/models.js').Recipe} recipe */
  async put(recipe) {
    const result = await (await store("recipes")).put(recipe);
    await touchRevision(recipe.id, "recipe");
    return result;
  },
  /** @param {string} id */
  async delete(id) {
    const result = await (await store("recipes")).delete(id);
    await tombstoneRevision(id, "recipe");
    return result;
  },
  async all() {
    return (await store("recipes")).getAll();
  },
  /** @param {string} id */
  async get(id) {
    return (await store("recipes")).get(id);
  },
  async clear() {
    return (await store("recipes")).clear();
  },
};

export const weights = {
  async put(entry) {
    const result = await (await store("weights")).put(entry);
    await touchRevision(entry.id, "weight");
    return result;
  },
  async delete(id) {
    const result = await (await store("weights")).delete(id);
    await tombstoneRevision(id, "weight");
    return result;
  },
  async all() {
    return (await store("weights")).getAll();
  },
  async clear() {
    return (await store("weights")).clear();
  },
};

export const bodyFat = {
  async put(entry) {
    const result = await (await store("bodyFat")).put(entry);
    await touchRevision(entry.id, "bodyfat");
    return result;
  },
  async delete(id) {
    const result = await (await store("bodyFat")).delete(id);
    await tombstoneRevision(id, "bodyfat");
    return result;
  },
  async all() {
    return (await store("bodyFat")).getAll();
  },
  async clear() {
    return (await store("bodyFat")).clear();
  },
};

export const measurements = {
  async put(entry) {
    const result = await (await store("measurements")).put(entry);
    await touchRevision(entry.id, "measure");
    return result;
  },
  async delete(id) {
    const result = await (await store("measurements")).delete(id);
    await tombstoneRevision(id, "measure");
    return result;
  },
  async all() {
    return (await store("measurements")).getAll();
  },
  async clear() {
    return (await store("measurements")).clear();
  },
};

export const bodyComposition = {
  /** @param {import("./chompass-core/models.js").BodyCompositionEntry} entry */
  async put(entry) {
    const result = await (await store("bodyComposition")).put(entry);
    await touchRevision(entry.id, "composition");
    return result;
  },
  async delete(id) {
    const result = await (await store("bodyComposition")).delete(id);
    await tombstoneRevision(id, "composition");
    return result;
  },
  async all() {
    return (await store("bodyComposition")).getAll();
  },
  async clear() {
    return (await store("bodyComposition")).clear();
  },
};

export const water = {
  async put(entry) {
    const result = await (await store("water")).put(entry);
    await touchRevision(entry.id, "water");
    return result;
  },
  async delete(id) {
    const result = await (await store("water")).delete(id);
    await tombstoneRevision(id, "water");
    return result;
  },
  /** @param {string} date */
  async byDate(date) {
    return (await store("water")).getAllFromIndex("date", date);
  },
  async all() {
    return (await store("water")).getAll();
  },
  async clear() {
    return (await store("water")).clear();
  },
};

export const nicotine = {
  /** @param {import("./chompass-core/models.js").NicotineEntry} entry */
  async put(entry) {
    const result = await (await store("nicotine")).put(entry);
    await touchRevision(entry.id, "nicotine");
    return result;
  },
  async delete(id) {
    const result = await (await store("nicotine")).delete(id);
    await tombstoneRevision(id, "nicotine");
    return result;
  },
  /** @param {string} date */
  async byDate(date) {
    return (await store("nicotine")).getAllFromIndex("date", date);
  },
  async all() {
    return (await store("nicotine")).getAll();
  },
  async clear() {
    return (await store("nicotine")).clear();
  },
};

export const caffeine = {
  /** @param {import("./chompass-core/models.js").CaffeineEntry} entry */
  async put(entry) {
    const result = await (await store("caffeine")).put(entry);
    await touchRevision(entry.id, "caffeine");
    return result;
  },
  async delete(id) {
    const result = await (await store("caffeine")).delete(id);
    await tombstoneRevision(id, "caffeine");
    return result;
  },
  /** @param {string} date */
  async byDate(date) {
    return (await store("caffeine")).getAllFromIndex("date", date);
  },
  async all() {
    return (await store("caffeine")).getAll();
  },
  async clear() {
    return (await store("caffeine")).clear();
  },
};

export const dailyNotes = {
  /** @param {import('./chompass-core/models.js').DailyNote} note */
  async put(note) {
    const result = await (await store("dailyNotes")).put(note);
    await touchRevision(note.id, "daily_note");
    return result;
  },
  async delete(id) {
    const result = await (await store("dailyNotes")).delete(id);
    await tombstoneRevision(id, "daily_note");
    return result;
  },
  /** @param {string} date */
  async byDate(date) {
    return (await store("dailyNotes")).getAllFromIndex("date", date);
  },
  async all() {
    return (await store("dailyNotes")).getAll();
  },
  async clear() {
    return (await store("dailyNotes")).clear();
  },
};

/** Per-day goal journal (Codeberg #60). Entries carry both `date` (key)
 *  and the deterministic per-day sync id (goalJournalIdFor) for merges. */
export const goalJournal = {
  /** @param {import('./chompass-core/macro-plan.js').GoalJournalEntry & { id?: string }} entry */
  async put(entry) {
    const result = await (await store("goalJournal")).put(entry);
    await touchRevision(entry.id ?? entry.date, "goal_journal");
    return result;
  },
  async delete(id) {
    const result = await (await store("goalJournal")).delete(id);
    await tombstoneRevision(id, "goal_journal");
    return result;
  },
  /** @returns {Promise<import('./chompass-core/macro-plan.js').GoalJournalEntry[]>} */
  async all() {
    return (await store("goalJournal")).getAll();
  },
  /**
   * Entries with date >= isoDate via the date index (windowed reads).
   * @param {string} isoDate
   * @returns {Promise<import('./chompass-core/macro-plan.js').GoalJournalEntry[]>}
   */
  async since(isoDate) {
    return (await store("goalJournal")).getAllFromIndex(
      "date",
      IDBKeyRange.lowerBound(isoDate),
    );
  },
  async clear() {
    return (await store("goalJournal")).clear();
  },
};

/** Per-day "not tracked" flags (#106). Rows carry the ISO `date` key and an
 *  optional rough `kcal` the user keeps for their own record. */
export const untrackedDays = {
  /** @param {{ date: string, kcal?: number|null }} row */
  async put(row) {
    return (await store("untrackedDays")).put(row);
  },
  /** @param {string} date */
  async delete(date) {
    return (await store("untrackedDays")).delete(date);
  },
  /** @returns {Promise<Array<{ date: string, kcal?: number|null }>>} */
  async all() {
    return (await store("untrackedDays")).getAll();
  },
  /** @param {string} date @returns {Promise<Array<{ date: string, kcal?: number|null }>>} */
  async byDate(date) {
    return (await store("untrackedDays")).getAllFromIndex("date", date);
  },
  async clear() {
    return (await store("untrackedDays")).clear();
  },
};

const PROFILE_ID = "singleton";
const PREFS_ID = "singleton";
const CHAT_ID = "singleton";

export const profile = {
  /** @param {import('./chompass-core/models.js').UserProfile} p */
  async save(p) {
    return (await store("profile")).put({ id: PROFILE_ID, ...p });
  },
  /** @returns {Promise<import('./chompass-core/models.js').UserProfile|undefined>} */
  async load() {
    return (await store("profile")).get(PROFILE_ID);
  },
  async clear() {
    return (await store("profile")).delete(PROFILE_ID);
  },
};

/**
 * @typedef {Object} OptionalNutrientGoals
 * @property {number|null} [sugarG]
 * @property {number|null} [addedSugarG]
 * @property {number|null} [fiberG]
 * @property {number|null} [saturatedFatG]
 * @property {number|null} [cholesterolMg]
 * @property {number|null} [sodiumMg]
 * @property {number|null} [potassiumMg]
 * @property {number|null} [transFatG]
 * @property {number|null} [calciumMg]
 * @property {number|null} [ironMg]
 * @property {number|null} [magnesiumMg]
 * @property {number|null} [zincMg]
 * @property {number|null} [vitaminAMcg]
 * @property {number|null} [vitaminCMg]
 * @property {number|null} [vitaminDMcg]
 * @property {number|null} [vitaminB12Mcg]
 * @property {number|null} [vitaminEMg]
 * @property {number|null} [vitaminKMcg]
 * @property {number|null} [folateMcg]
 * @property {number|null} [omega3G]
 * @property {number|null} [caffeineMg]
 */

/** @typedef {Object} AppPrefs
 * @property {boolean} [onboardingComplete]
 * @property {"system"|"light"|"dark"} [theme]
 * @property {string} [accent]
 * @property {"kg"|"lb"} [weightUnit]
 * @property {"cm"|"in"} [heightUnit]
 * @property {"kcal"|"kj"} [energyUnit] Display-only energy unit (Codeberg #100); storage stays kcal, never synced
 * @property {boolean} [showWater]
 * @property {boolean} [showNicotine]
 * @property {number} [nicotineDailyLimit]
 * @property {boolean} [showCaffeine]
 * @property {number} [caffeineDailyLimitMg] Legacy alias of `optionalNutrientGoals.caffeineMg` (pre-WS5); migrated once and never written again
 * @property {boolean} [showNotes]
 * @property {boolean} [coachTabEnabled] Hide the coach tab (Android parity; default true)
 * @property {boolean} [aiFeaturesEnabled] Master AI-features switch; off = no data to any LLM provider (default true)
 * @property {boolean} [allowInsecureHttp] Opt-in to send API keys over plain http:// to non-loopback custom endpoints (default false)
 * @property {"static"|"add_active"} [calorieGaugeMode]
 * @property {boolean} [calorieGaugeFullCredit] Add Active only: stack today's measured burn on the full goal instead of the sedentary split (off by default; Android parity)
 * @property {number} [waterGoalMl]
 * @property {boolean} [adaptiveGoals]
 * @property {"RECENTS"|"FREQUENT"|"FAVORITES"|"RECIPES"} [lastSavedMealsSegment]
 * @property {"recent"|"name"|"size"} [lastSavedMealsSort]
 * @property {boolean} [weekStartsOnMonday]
 * @property {"monday"|"sunday"|"saturday"} [weekStartDay]
 * @property {number} [mealBreakfastStart]
 * @property {number} [mealLunchStart]
 * @property {number} [mealDinnerStart]
 * @property {number} [mealSnackStart]
 * @property {{version?: number, meals?: Array<{id: string, label?: string, startMinutes?: number|null, enabled?: boolean}>}|null} [mealCatalog]
 * @property {number} [homeNutrientCardCount]
 * @property {string[]} [homeTopNutrients]
 * @property {string[]} [foodLogMacroChips]
 * @property {string[]} [caffeineQuickKinds] Diary caffeine +1 chips (unset = coffee/tea/energy)
 * @property {string[]} [nicotineQuickKinds] Diary nicotine +1 chips (unset = cigarette/vape/pouch)
 * @property {OptionalNutrientGoals} [optionalNutrientGoals]
 * @property {string} [userContext]
 * @property {boolean} [aiFallbackEnabled]
 * @property {string} [fallbackAiProvider]
 * @property {string} [fallbackAiModel]
 * @property {string} [primaryAiProvider]
 * @property {string} [openrouterReasoningEffort] "auto"|"low"|"medium"|"high" — OpenRouter thinking budget (auto = omit param)
 * @property {boolean} [mealConstituentsEnabled] Ask AI for optional meal ingredient rows (default true)
 * @property {boolean} [fillMissingRemindersEnabled] Show the fill-missing Home banner (default true)
 * @property {"gramsOnly"|"heuristic"|"aiCall"} [servingUnitInferenceMode] How to fill non-gram units when AI omits them
 * @property {Array<{id: string, date: string, name: string, calories: number}>} [manualActiveEntries] Local-only active burn logs
 * @property {boolean} [showFasting] Optional local-only intermittent-fasting timer (off by default)
 * @property {number} [fastingGoalHours] Goal fast length in hours; 16 by default (16:8 protocol), 0 = no goal
 * @property {number} [fastingEatHours] Eating-window length in hours; 8 by default (16:8 protocol), 0 = not configured
 * @property {boolean} [fastingAutoWindows] Auto-cycle: fast starts when the eating window closes, ends at the goal
 * @property {number} [fastingStartHour] Daily fast-start clock hour (0-23, default 20)
 * @property {number} [fastingStartMinute] Daily fast-start clock minute (0-59)
 * @property {boolean} [fastingAutoStarted] The running fast was started by the auto-cycle (no manual buttons)
 * @property {number|null} [fastingStartedAt] Epoch millis the running fast started; null = idle
 * @property {number|null} [fastingLastEndedAt] Epoch millis the last completed fast ended
 * @property {number|null} [fastingLastFastStartedAt] Epoch millis the last completed fast started
 * @property {boolean} [fastingGoalNotified] One-shot goal latch (alarm fire)
 * @property {string} [speechLang] BCP-47 tag for Web Speech (browser STT)
 * @property {string} [uiLang] UI locale id from locales.json (empty = auto-detect browser)
 * @property {string} [progressDefaultRangeId] Settings default Progress range (1W…All)
 * @property {boolean} [progressNutrientAverages] Progress nutrient averages (off by default)
 * @property {string[]} [progressNutrientAveragesSelection] Which non-macro nutrients Progress averages (#75)
 * @property {boolean} [progressShowGoalRule] Show the goal line in the Progress weight chart (on by default)
 * @property {string[]} [progressHiddenTrackedItems] Tracker rows hidden on Progress (#154)

 * @property {string} [progressRangeId] Last Progress range chip selection (unset until first pick)
 * @property {Record<string, { updatedAt: string, deletedAt?: string|null, kind?: string }>} [syncRevisions]
 * @property {{ url?: string, username?: string, password?: string, etag?: string|null, lastSyncAt?: string|null, autoSync?: boolean, autoSyncDay?: string|null }} [webdav]
 */

export const DEFAULT_PREFS = /** @type {AppPrefs} */ ({
  onboardingComplete: false,
  theme: "system",
  accent: "plum",
  weightUnit: "kg",
  heightUnit: "cm",
  energyUnit: "kcal",
  showWater: ANDROID_PREF_DEFAULTS.showWater,
  showNicotine: ANDROID_PREF_DEFAULTS.showNicotine,
  nicotineDailyLimit: ANDROID_PREF_DEFAULTS.nicotineDailyLimit,
  showCaffeine: ANDROID_PREF_DEFAULTS.showCaffeine,
  showNotes: ANDROID_PREF_DEFAULTS.showNotes,
  coachTabEnabled: true,
  aiFeaturesEnabled: true,
  allowInsecureHttp: ANDROID_PREF_DEFAULTS.allowInsecureHttp,
  calorieGaugeMode: "static",
  calorieGaugeFullCredit: false,
  waterGoalMl: ANDROID_PREF_DEFAULTS.waterGoalMl,
  adaptiveGoals: false,
  lastSavedMealsSegment: "RECENTS",
  lastSavedMealsSort: "recent",
  weekStartsOnMonday: true,
  weekStartDay: "monday",
  mealBreakfastStart: 5 * 60,
  mealLunchStart: 11 * 60,
  mealDinnerStart: 15 * 60,
  mealSnackStart: 21 * 60,
  mealCatalog: null,
  homeNutrientCardCount: DEFAULT_NUTRIENT_CARD_COUNT,
  homeTopNutrients: [...DEFAULT_HOME_TOP],
  foodLogMacroChips: [...DEFAULT_FOOD_CHIPS],
  optionalNutrientGoals: { ...DEFAULT_OPTIONAL_NUTRIENT_GOALS },
  userContext: "",
  aiFallbackEnabled: ANDROID_PREF_DEFAULTS.aiFallbackEnabled,
  fallbackAiProvider: ANDROID_PREF_DEFAULTS.fallbackAiProvider,
  fallbackAiModel: ANDROID_PREF_DEFAULTS.fallbackAiModel,
  primaryAiProvider: "gemini",
  openrouterReasoningEffort: ANDROID_PREF_DEFAULTS.openrouterReasoningEffort,
  mealConstituentsEnabled: true,
  fillMissingRemindersEnabled: true,
  servingUnitInferenceMode: "gramsOnly",
  manualActiveEntries: [],
  showFasting: false,
  fastingGoalHours: 16,
  fastingEatHours: 8,
  fastingAutoWindows: true,
  fastingStartHour: 20,
  fastingStartMinute: 0,
  fastingAutoStarted: false,
  fastingStartedAt: null,
  fastingLastEndedAt: null,
  fastingLastFastStartedAt: null,
  fastingGoalNotified: false,
  speechLang: "",
  uiLang: "",
  progressNutrientAverages: false,
  progressDefaultRangeId: "1W",
  progressNutrientAveragesSelection: DEFAULT_AVERAGES_SELECTION,
  progressShowGoalRule: true,
  progressHiddenTrackedItems: [],


});

export const prefs = {
  /** @returns {Promise<AppPrefs>} */
  async load() {
    const row = await (await store("prefs")).get(PREFS_ID);
    if (!row) return { ...DEFAULT_PREFS, optionalNutrientGoals: { ...DEFAULT_OPTIONAL_NUTRIENT_GOALS } };
    const { id: _id, ...rest } = row;
    const merged = { ...DEFAULT_PREFS, ...rest };
    merged.optionalNutrientGoals = {
      ...DEFAULT_OPTIONAL_NUTRIENT_GOALS,
      ...(rest.optionalNutrientGoals || {}),
    };
    // WS5 one-time migration: the tracker's legacy daily-limit pref
    // (caffeineDailyLimitMg) was an alias of optionalNutrientGoals.caffeineMg
    // and the two could disagree. A customized legacy value wins once over the
    // still-default goal, then the key is dropped and never written again —
    // the Goals & Nutrition caffeine goal is the single daily-max knob.
    const migrated = migrateLegacyCaffeineLimit(merged.optionalNutrientGoals, rest.caffeineDailyLimitMg);
    if (migrated !== merged.optionalNutrientGoals) {
      merged.optionalNutrientGoals = migrated;
      const clean = { ...merged };
      delete clean.caffeineDailyLimitMg;
      await (await store("prefs")).put({ id: PREFS_ID, ...clean });
    }
    delete merged.caffeineDailyLimitMg;
    return merged;
  },
  /** @param {Partial<AppPrefs>} patch */
  async save(patch) {
    const current = await this.load();
    const next = { ...current, ...patch };
    if (patch.optionalNutrientGoals) {
      next.optionalNutrientGoals = {
        ...DEFAULT_OPTIONAL_NUTRIENT_GOALS,
        ...current.optionalNutrientGoals,
        ...patch.optionalNutrientGoals,
      };
    }
    return (await store("prefs")).put({ id: PREFS_ID, ...next });
  },
};

export const chat = {
  async load() {
    const row = await (await store("chat")).get(CHAT_ID);
    return row?.messages ?? [];
  },
  /** @param {any[]} messages */
  async save(messages) {
    return (await store("chat")).put({ id: CHAT_ID, messages });
  },
  async clear() {
    return (await store("chat")).delete(CHAT_ID);
  },
};

/** Encrypted BYOK provider keys — see key-storage.js for the crypto. */
export const keys = {
  async put(record) {
    return (await store("keys")).put(record);
  },
  async get(id) {
    return (await store("keys")).get(id);
  },
  async delete(id) {
    return (await store("keys")).delete(id);
  },
  async all() {
    return (await store("keys")).getAll();
  },
  async clear() {
    return (await store("keys")).clear();
  },
};

export async function clearAllUserData() {
  if (syncRevisionsTimer) {
    clearTimeout(syncRevisionsTimer);
    syncRevisionsTimer = null;
  }
  syncRevisionsCache = {};
  syncRevisionsLoadPromise = Promise.resolve(syncRevisionsCache);
  syncRevisionsDirty = false;
  syncRevisionsDirtyKeys = new Set();
  syncRevisionsReplaceAll = false;
  await Promise.all([
    foodEntries.clear(),
    untrackedDays.clear(),
    favorites.clear(),
    recipes.clear(),
    weights.clear(),
    bodyFat.clear(),
    measurements.clear(),
    water.clear(),
    nicotine.clear(),
    caffeine.clear(),
    dailyNotes.clear(),
    bodyComposition.clear(),
    goalJournal.clear(),
    profile.clear(),
    chat.clear(),
    keys.clear(),
  ]);
  await prefs.save({ onboardingComplete: false, syncRevisions: {}, webdav: undefined });
}

/**
 * Diary-only reset (#207): clears the tracking history but keeps the profile,
 * prefs, keys, chat, and recipes. Before clearing, the saved-food index
 * (newest diary row per food identity) is snapshotted into favorites under
 * fresh ids, so custom foods the user never favorited survive. Cleared rows get
 * tombstones under their existing sync kinds, so a later sync deletes them on
 * peers instead of resurrecting them. Kept rows keep their live revisions.
 */
export async function resetDiaryData() {
  /** @type {Array<[any, string]>} */
  const diaryStores = [
    [foodEntries, "food"],
    [weights, "weight"],
    [bodyFat, "bodyfat"],
    [measurements, "measure"],
    [bodyComposition, "composition"],
    [water, "water"],
    [nicotine, "nicotine"],
    [caffeine, "caffeine"],
    [dailyNotes, "daily_note"],
    [goalJournal, "goal_journal"],
  ];
  // Snapshot saved foods into favorites first, so their live favorite
  // revisions are part of the map installed below.
  const favoriteKeys = new Set(
    (await favorites.all()).map((e) => String(e.name ?? "").trim().toLowerCase()),
  );
  const templates = new Map();
  const diaryFoods = await foodEntries.all();
  diaryFoods
    .slice()
    .sort((a, b) => `${b.date}T${b.time || ""}`.localeCompare(`${a.date}T${a.time || ""}`))
    .forEach((entry) => {
      const key = String(entry.name ?? "").trim().toLowerCase();
      if (key && !favoriteKeys.has(key) && !templates.has(key)) templates.set(key, entry);
    });
  for (const entry of templates.values()) {
    await favorites.put({ ...entry, id: crypto.randomUUID(), recipeLogId: null, planned: false });
  }
  const revisions = { ...(await getSyncRevisions()) };
  const now = new Date().toISOString();
  for (const [collection, kind] of diaryStores) {
    for (const row of await collection.all()) {
      const id = row.id ?? (kind === "goal_journal" ? goalJournalIdFor(row.date) : row.date);
      if (id) revisions[id] = { updatedAt: now, deletedAt: now, kind };
    }
  }
  await Promise.all([
    ...diaryStores.map(([collection]) => collection.clear()),
    untrackedDays.clear(),
  ]);
  await setSyncRevisions(revisions);
  await prefs.save({ manualActiveEntries: [] });
}

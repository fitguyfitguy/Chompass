// @ts-check
/**
 * Last-write-wins merge for Chompass sync-1.0 documents.
 * Pure functions — no I/O. Mirrors android/.../export/SyncMerge.kt.
 */

/**
 * @typedef {{ id: string, updated_at: string, deleted_at?: string|null }} SyncMeta
 */

/**
 * Compare ISO-8601 (or any lexicographically ordered) timestamps.
 * Returns negative if a < b, 0 if equal, positive if a > b.
 * @param {string} a
 * @param {string} b
 */
export function compareUpdatedAt(a, b) {
  if (a === b) return 0;
  return a < b ? -1 : 1;
}

/**
 * Pick the winning record for one id. Tombstones are records with deleted_at set.
 * Tie-break: prefer the side that has a deleted_at when updated_at equal (delete wins),
 * otherwise prefer `remote` so a pull-then-merge prefers the server copy on ties.
 * @template {SyncMeta} T
 * @param {T|undefined} local
 * @param {T|undefined} remote
 * @returns {T|undefined}
 */
export function pickNewer(local, remote) {
  if (!local) return remote;
  if (!remote) return local;
  const cmp = compareUpdatedAt(local.updated_at, remote.updated_at);
  if (cmp < 0) return remote;
  if (cmp > 0) return local;
  const localDeleted = !!local.deleted_at;
  const remoteDeleted = !!remote.deleted_at;
  if (localDeleted !== remoteDeleted) return remoteDeleted ? remote : local;
  return remote;
}

/**
 * Merge two id-keyed record arrays by LWW.
 * @template {SyncMeta} T
 * @param {T[]} local
 * @param {T[]} remote
 * @returns {T[]}
 */
export function mergeRecordLists(local, remote) {
  /** @type {Map<string, T>} */
  const byId = new Map();
  for (const row of local) {
    if (!row?.id) continue;
    byId.set(row.id, row);
  }
  for (const row of remote) {
    if (!row?.id) continue;
    const winner = pickNewer(byId.get(row.id), row);
    if (winner) byId.set(row.id, winner);
  }
  return [...byId.values()].sort((a, b) => a.id.localeCompare(b.id));
}

/**
 * Merge rows by id (LWW) and then collapse live rows that share a dedupe key —
 * weights: identical (date, weight_kg) written under different ids. Keeps the
 * newest updated_at; on a tie prefers the remote row, mirroring pickNewer.
 * Tombstoned rows carry no date/value and pass through untouched so deletes
 * still propagate. Replaces mergeRecordLists for the weights key.
 * @template {SyncMeta} T
 * @param {T[]} local
 * @param {T[]} remote
 * @param {(row: T) => string} keyOf
 * @returns {T[]}
 */
export function dedupeRecordLists(local, remote, keyOf) {
  const merged = mergeRecordLists(local, remote);
  // A merged row came from remote when the remote side holds the same id with
  // the same updated_at (pickNewer breaks equal-timestamp ties toward remote).
  /** @type {Map<string, string>} */
  const remoteUpdatedAt = new Map();
  for (const row of remote) {
    if (row?.id) remoteUpdatedAt.set(row.id, row.updated_at);
  }
  /** @type {Map<string, T>} */
  const byKey = new Map();
  /** @type {Map<string, boolean>} */
  const winnerRemote = new Map();
  for (const row of merged) {
    if (row.deleted_at) continue; // tombstones pass through
    const key = keyOf(row);
    if (!key) continue;
    const existing = byKey.get(key);
    const rowIsRemote = remoteUpdatedAt.get(row.id) === row.updated_at;
    if (!existing) {
      byKey.set(key, row);
      winnerRemote.set(key, rowIsRemote);
    } else {
      const cmp = compareUpdatedAt(existing.updated_at, row.updated_at);
      if (cmp < 0 || (cmp === 0 && rowIsRemote && !winnerRemote.get(key))) {
        byKey.set(key, row);
        winnerRemote.set(key, rowIsRemote);
      }
    }
  }
  const tombstones = merged.filter((row) => row.deleted_at);
  return [...tombstones, ...byKey.values()].sort((a, b) => a.id.localeCompare(b.id));
}

/**
 * Dedupe key for weight rows: date + canonical weight value. The value is
 * parsed to a number and re-stringified so the Android wire form ("80.0") and
 * the PWA form ("80") collapse to the same key. Blank when there is no usable
 * date/value (tombstones are skipped by the caller anyway).
 * @param {SyncMeta & { date?: string; weight_kg?: number|string }} row
 * @returns {string}
 */
function weightDedupeKey(row) {
  if (!row.date) return "";
  const weight = Number(row.weight_kg);
  if (!Number.isFinite(weight)) return "";
  return `${row.date}|${weight}`;
}

/**
 * Merge singleton envelope objects (profile / prefs).
 * @param {{ updated_at: string, deleted_at?: string|null, payload?: object }|null|undefined} local
 * @param {{ updated_at: string, deleted_at?: string|null, payload?: object }|null|undefined} remote
 */
export function mergeSingleton(local, remote) {
  if (!local) return remote ?? null;
  if (!remote) return local;
  return pickNewer(
    /** @type {SyncMeta & {payload?: object}} */ ({ id: "_", ...local }),
    /** @type {SyncMeta & {payload?: object}} */ ({ id: "_", ...remote }),
  );
}

const LIST_KEYS = [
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
];

/**
 * Version stamp for a merged document, mirroring SyncDocument.mergeRawDocuments:
 * 1.5 iff composition rows survive, else 1.4 iff photo refs do, else 1.3.
 * @param {any} doc
 * @returns {string}
 */
function mergedFormatVersion(doc) {
  if ((doc.body_composition ?? []).length > 0) return "1.5";
  const hasPhotos = [...(doc.food_entries ?? []), ...(doc.favorites ?? [])].some(
    (/** @type {any} */ row) => Array.isArray(row?.photos) && row.photos.length > 0,
  );
  return hasPhotos ? "1.4" : "1.3";
}

/**
 * Versions up to 6.6.4 left `planned` out, so other devices hold the same
 * revision of a plan as eaten food. When two copies of one revision disagree,
 * the plan is right: logging it makes a newer revision. Mirrors Android
 * `SyncDocument.keepPlans`.
 * @param {any[]} merged
 * @param {any[]} sources
 */
function keepPlans(merged, sources) {
  const revision = (/** @type {any} */ row) => `${row.id}|${row.updated_at}`;
  const plans = new Set(sources.filter((r) => r?.planned === true && !r.deleted_at).map(revision));
  return merged.map((r) => (plans.has(revision(r)) && !r.deleted_at ? { ...r, planned: true } : r));
}

/**
 * Merge two sync documents into one. Export metadata comes from `remote`
 * when present, else `local`, with generated_at refreshed by the caller if desired.
 * @param {any} local
 * @param {any} remote
 */
export function mergeSyncDocuments(local, remote) {
  if (!local) return remote;
  if (!remote) return local;
  /** @type {Record<string, any>} */
  const out = {
    export: {
      ...(remote.export ?? local.export ?? {}),
      app: "Chompass",
      kind: "sync",
    },
  };
  for (const key of LIST_KEYS) {
    out[key] =
      key === "weights"
        ? dedupeRecordLists(local[key] ?? [], remote[key] ?? [], weightDedupeKey)
        : mergeRecordLists(local[key] ?? [], remote[key] ?? []);
  }
  out.food_entries = keepPlans(out.food_entries, [...(local.food_entries ?? []), ...(remote.food_entries ?? [])]);
  out.export.format_version = mergedFormatVersion(out);
  const profile = mergeSingleton(local.profile, remote.profile);
  const prefs = mergeSingleton(local.prefs, remote.prefs);
  out.profile = profile
    ? { updated_at: profile.updated_at, deleted_at: profile.deleted_at ?? null, payload: profile.payload ?? {} }
    : null;
  out.prefs = prefs
    ? { updated_at: prefs.updated_at, deleted_at: prefs.deleted_at ?? null, payload: prefs.payload ?? {} }
    : null;
  return out;
}

/**
 * Drop tombstoned rows for applying to a live local store.
 * @template {SyncMeta} T
 * @param {T[]} rows
 * @returns {{ live: T[], deletedIds: string[] }}
 */
export function partitionLiveAndDeleted(rows) {
  /** @type {T[]} */
  const live = [];
  /** @type {string[]} */
  const deletedIds = [];
  for (const row of rows) {
    if (row.deleted_at) deletedIds.push(row.id);
    else live.push(row);
  }
  return { live, deletedIds };
}

// @ts-check
// Codeberg #112: 5.2.0 shipped the `untrackedDays` store consumers (db.js) without
// `createObjectStore` or a version bump, so every install upgrading from DB v7 threw
// `NotFoundError: Failed to execute 'transaction' on 'IDBDatabase'` and Home stayed
// blank. Regression: open the database at v7 first (pre-hotfix install), reopen with
// the real upgrade chain, and require the store to exist and serve reads/writes.
import { describe, it } from "node:test";
import assert from "node:assert/strict";
import {
  untrackedDays,
  bodyComposition,
  dailyNotes,
  clearAllUserData,
  resetDiaryData,
  withRevisionHooksSuppressed,
  foodEntries,
  favorites,
  recipes,
  weights,
  profile,
  getSyncRevisions,
  touchSyncRevision,
  goalJournal,
} from "../db.js";
import { buildLocalSyncDocument, countDeletedSince, importAndMergeSyncDocument } from "../sync.js";
import { goalJournalIdFor } from "../chompass-core/macro-plan.js";

/**
 * Minimal in-memory IndexedDB covering exactly what vendor/idb.js uses: open with
 * versioned upgrade (upgradeneeded before success, like the browser), objectStoreNames
 * .contains, createObjectStore/createIndex, and transaction()/objectStore() where a
 * missing store throws NotFoundError — the browser semantics that made the bug visible.
 */
function installFakeIndexedDb() {
  /** @type {Map<string, {version: number, stores: Map<string, {keyPath: string, rows: Map<string, any>}>}>} */
  const databases = new Map();

  /** @param {any} result */
  function makeRequest(result) {
    const req = { result, onsuccess: null, onerror: null };
    queueMicrotask(() => req.onsuccess?.({ target: req }));
    return req;
  }

  globalThis.indexedDB = /** @type {any} */ ({
    /** @param {string} name @param {number} version */
    open(name, version) {
      const existing = databases.get(name);
      const oldVersion = existing ? existing.version : 0;
      if (!existing) databases.set(name, { version, stores: new Map() });
      else existing.version = version;
      const record = databases.get(name);

      const storeNames = new Set(record.stores.keys());
      const db = {
        objectStoreNames: { contains: (/** @type {string} */ n) => storeNames.has(n) },
        /** @param {string} n @param {{keyPath: string}} options */
        createObjectStore(n, options) {
          const store = { keyPath: options.keyPath, rows: new Map() };
          record.stores.set(n, store);
          storeNames.add(n);
          return {
            /** @param {string} indexName @param {string} keyPath */
            createIndex(indexName, keyPath) {
              void indexName;
              void keyPath;
              return this;
            },
          };
        },
        /** Browser throws synchronously when a transaction names a missing store. */
        transaction(n) {
          if (!storeNames.has(n)) {
            const err = new Error(
              "Failed to execute 'transaction' on 'IDBDatabase': One of the specified object stores was not found.",
            );
            err.name = "NotFoundError";
            throw err;
          }
          const tx = { oncomplete: null, onerror: null, onabort: null };
          tx.objectStore = () => ({
            /** @param {any} value */
            put(value) {
              record.stores.get(n).rows.set(value[record.stores.get(n).keyPath], value);
            },
            /** @param {string} key */
            delete(key) {
              record.stores.get(n).rows.delete(key);
            },
            /** @param {string} key */
            get(key) {
              return makeRequest(record.stores.get(n).rows.get(key));
            },
            getAll() {
              return makeRequest([...record.stores.get(n).rows.values()]);
            },
            clear() {
              record.stores.get(n).rows.clear();
            },
          });
          queueMicrotask(() => tx.oncomplete?.({ target: tx }));
          return tx;
        },
      };

      const req = {
        result: db,
        onsuccess: null,
        onerror: null,
        onupgradeneeded: null,
      };
      queueMicrotask(() => {
        if (version > oldVersion) {
          req.onupgradeneeded?.({ target: req, oldVersion, newVersion: version });
        }
        req.onsuccess?.({ target: req });
      });
      return req;
    },
  });
  return databases;
}

/** @param {number} version @returns {Promise<void>} */
function openBaseline(version) {
  return new Promise((resolve, reject) => {
    const req = globalThis.indexedDB.open("chompass-pwa", version);
    req.onupgradeneeded = (/** @type {any} */ event) => {
      // Stand-in for the pre-hotfix v1-7 history: the on-disk version and the
      // missing untrackedDays store are what this test is about, but the stores
      // a real v7 install carries must exist too — later cases clear and read
      // them through the same memoized connection.
      const db = event.target.result;
      db.createObjectStore("foodEntries", { keyPath: "id" }).createIndex("date", "date");
      db.createObjectStore("weights", { keyPath: "id" }).createIndex("date", "date");
      db.createObjectStore("bodyFat", { keyPath: "id" }).createIndex("date", "date");
      db.createObjectStore("measurements", { keyPath: "id" }).createIndex("date", "date");
      db.createObjectStore("water", { keyPath: "id" }).createIndex("date", "date");
      db.createObjectStore("profile", { keyPath: "id" });
      db.createObjectStore("keys", { keyPath: "id" });
      db.createObjectStore("prefs", { keyPath: "id" });
      db.createObjectStore("chat", { keyPath: "id" });
      db.createObjectStore("favorites", { keyPath: "id" });
      db.createObjectStore("recipes", { keyPath: "id" });
      db.createObjectStore("dailyNotes", { keyPath: "id" }).createIndex("date", "date");
      db.createObjectStore("nicotine", { keyPath: "id" }).createIndex("date", "date");
      db.createObjectStore("caffeine", { keyPath: "id" }).createIndex("date", "date");
      db.createObjectStore("goalJournal", { keyPath: "date" }).createIndex("date", "date");
    };
    req.onsuccess = () => resolve();
    req.onerror = () => reject(req.error);
  });
}

describe("db upgrade chain (#112)", () => {
  it("creates untrackedDays when upgrading a v7 database and serves reads/writes", async () => {
    const databases = installFakeIndexedDb();

    // Simulate a 5.2.0-era install: database at version 7, no untrackedDays store.
    await openBaseline(7);
    assert.equal(databases.get("chompass-pwa").version, 7);
    assert.equal(databases.get("chompass-pwa").stores.has("untrackedDays"), false);

    // Pre-fix, this threw NotFoundError on Home/diary renders.
    assert.deepEqual(await untrackedDays.all(), []);
    // The exact version keeps climbing with every new store (v9 added
    // bodyComposition); the invariant here is that the open() upgrade chain ran
    // past v7 and created the missing store.
    assert.ok(databases.get("chompass-pwa").version >= 8);
    assert.equal(databases.get("chompass-pwa").stores.has("untrackedDays"), true);

    const row = { date: "2026-09-25", kcal: null };
    await untrackedDays.put(row);
    assert.deepEqual(await untrackedDays.all(), [row]);
    await untrackedDays.delete("2026-09-25");
    assert.deepEqual(await untrackedDays.all(), []);

    // The same upgrade chain also lands v9's scale-composition store, which reads
    // empty and serves writes (db.js memoizes the connection, so one open covers
    // every version bump in this process).
    assert.equal(databases.get("chompass-pwa").stores.has("bodyComposition"), true);
    assert.deepEqual(await bodyComposition.all(), []);
    const comp = { id: "66666666-6666-4666-8666-666666666666", date: "2026-10-29T07:05:00.000Z", leanMassKg: 64.5 };
    // Revision hooks read the `prefs` store, which the pre-v8 baseline never had;
    // suppression keeps this test on the store contract it is about.
    await withRevisionHooksSuppressed(async () => {
      await bodyComposition.put(comp);
      assert.deepEqual(await bodyComposition.all(), [comp]);
      await bodyComposition.delete(comp.id);
      assert.deepEqual(await bodyComposition.all(), []);
    });
  });

  it("clearAllUserData clears daily notes and body composition", async () => {
    installFakeIndexedDb();
    await withRevisionHooksSuppressed(async () => {
      await dailyNotes.put({ id: "n1", date: "2026-01-01", text: "x" });
      await bodyComposition.put({ id: "c1", date: "2026-01-01T00:00:00Z", boneMassKg: 3.2 });
    });
    assert.equal((await dailyNotes.all()).length, 1);
    assert.equal((await bodyComposition.all()).length, 1);

    await clearAllUserData();

    assert.equal((await dailyNotes.all()).length, 0);
    assert.equal((await bodyComposition.all()).length, 0);
  });

  it("resetDiaryData clears diary stores, keeps profile/recipes, and snapshots saved foods into favorites", async () => {
    installFakeIndexedDb();
    await withRevisionHooksSuppressed(async () => {
      await foodEntries.put({ id: "f1", date: "2026-01-01", time: "12:00", name: "Apple" });
      await foodEntries.put({ id: "f2", date: "2026-01-02", time: "12:00", name: "Apple" });
      await foodEntries.put({ id: "f3", date: "2026-01-01", time: "08:00", name: "My Stew" });
      await weights.put({ id: "w1", date: "2026-01-01T00:00:00Z", weightKg: 80 });
      await dailyNotes.put({ id: "n1", date: "2026-01-01", text: "x" });
      await goalJournal.put({ date: "2026-01-03", calories: 2000, proteinG: 100, carbsG: 200, fatG: 70 });
      await favorites.put({ id: "fav1", date: "2025-12-01", time: "12:00", name: "Soup" });
      await recipes.put({ id: "r1", name: "Stew" });
      await profile.save({ weightKg: 80 });
    });
    await untrackedDays.put({ date: "2026-01-02", kcal: null });
    await touchSyncRevision("f2", "food");
    await touchSyncRevision("fav1", "favorite");

    await resetDiaryData();

    assert.equal((await foodEntries.all()).length, 0);
    assert.equal((await weights.all()).length, 0);
    assert.equal((await dailyNotes.all()).length, 0);
    assert.equal((await untrackedDays.all()).length, 0);
    assert.equal((await recipes.all()).length, 1);
    assert.equal((await profile.load())?.weightKg, 80);

    // Saved-food snapshot: Apple (newest row f2) and My Stew join the
    // pre-existing Soup favorite, under fresh ids.
    const favs = await favorites.all();
    assert.deepEqual(favs.map((f) => f.name).sort(), ["Apple", "My Stew", "Soup"]);
    assert.ok(favs.every((f) => f.id !== "f1" && f.id !== "f2" && f.id !== "f3"));

    const revisions = await getSyncRevisions();
    assert.ok(revisions["f2"]?.deletedAt, "diary row tombstoned");
    assert.equal(revisions["favorite:fav1"]?.deletedAt, null, "kept favorite stays live");
    const promoted = favs.find((f) => f.name === "Apple");
    assert.equal(revisions[`favorite:${promoted?.id}`]?.kind, "favorite");
    assert.equal(revisions[`favorite:${promoted?.id}`]?.deletedAt, null);
    // An id-less goal journal row tombstones under its deterministic sync id.
    const journalId = goalJournalIdFor("2026-01-03");
    assert.equal(revisions[journalId]?.kind, "goal_journal");
    assert.ok(revisions[journalId]?.deletedAt);
    assert.equal((await goalJournal.all()).length, 0);
  });

  it("a sync file restores the entries a diary reset deleted, when asked to", async () => {
    installFakeIndexedDb();
    await clearAllUserData();
    await foodEntries.put({ id: "r1", date: "2026-01-02", time: "12:00", name: "Lentils", calories: 300, protein: 20, carbs: 40, fat: 5 });
    await weights.put({ id: "r2", date: "2026-01-02T07:00:00.000Z", weightKg: 80 });
    const file = JSON.parse(JSON.stringify(await buildLocalSyncDocument()));
    assert.equal(await countDeletedSince(file), 0);

    await resetDiaryData();
    assert.equal(await countDeletedSince(file), 2);

    await importAndMergeSyncDocument(structuredClone(file));
    assert.equal((await foodEntries.all()).length, 0, "a plain import keeps them deleted");

    await importAndMergeSyncDocument(structuredClone(file), { restoreDeleted: true });
    assert.deepEqual((await foodEntries.all()).map((e) => [e.id, e.name, e.calories]), [["r1", "Lentils", 300]]);
    assert.deepEqual((await weights.all()).map((e) => [e.id, e.weightKg]), [["r2", 80]]);
    const revisions = await getSyncRevisions();
    assert.equal(revisions.r1.deletedAt, null);
    assert.equal(revisions.r2.deletedAt, null);
    assert.equal(await countDeletedSince(file), 0);
  });
});

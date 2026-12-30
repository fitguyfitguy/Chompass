# Wire-format contracts (Android ↔ PWA)

Versioned JSON Schemas for cross-app interchange. Fixtures in
[`testdata/parity/`](../testdata/parity/) must validate against these.

| Schema | Format | Consumers |
|--------|--------|-----------|
| [`diary-1.6.schema.json`](diary-1.6.schema.json) | Diary export `format_version` **1.6** | `DiaryExporter` / `DiaryImporter`, `web/.../diary-format.js` |
| [`diary-1.5.schema.json`](diary-1.5.schema.json) | Diary export **1.5** (legacy; still accepted on import) | same |
| [`diary-1.4.schema.json`](diary-1.4.schema.json) | Diary export **1.4** (legacy; still accepted on import) | same |
| [`diary-1.3.schema.json`](diary-1.3.schema.json) | Diary export `format_version` **1.3** (legacy; still accepted on import) | same |
| [`diary-1.2.schema.json`](diary-1.2.schema.json) | Diary export **1.2** (legacy; still accepted on import) | same |
| [`diary-1.1.schema.json`](diary-1.1.schema.json) | Diary export **1.1** (legacy; still accepted on import) | same |
| [`body-metrics-1.0.schema.json`](body-metrics-1.0.schema.json) | Body metrics `kind=body_metrics` **1.0** | `BodyMetricsExporter` / `BodyMetricsImporter`, `body-metrics-format.js` |
| [`meal-share-v3.schema.json`](meal-share-v3.schema.json) | Meal share payload `v` **3** | `MealShare.kt`, `web/.../meal-share.js` |
| [`meal-share-v2.schema.json`](meal-share-v2.schema.json) | Meal share **v2** (legacy; still accepted on import) | same |
| [`meal-share-v1.schema.json`](meal-share-v1.schema.json) | Meal share `v` **1** (legacy; still accepted on import) | same |
| [`sync-1.3.schema.json`](sync-1.3.schema.json) | User-hosted sync `kind=sync` **1.3** | `SyncDocument` / `SyncRepository`, `web/.../sync-format.js` |
| [`sync-1.2.schema.json`](sync-1.2.schema.json) | Sync **1.2** (legacy; still accepted on import) | same |
| [`sync-1.1.schema.json`](sync-1.1.schema.json) | Sync **1.1** (legacy; still accepted on import) | same |
| [`sync-1.0.schema.json`](sync-1.0.schema.json) | Sync **1.0** (legacy; still accepted on import) | same |

## Additive recipe notes (sync recipe record, no version bump)

Recipe records in sync 1.3+ may carry an optional `notes` string-or-null
(free-text cooking notes, Codeberg #200). It rides the existing recipe
record like `source` and the recipe-level nutrition fields, so no format
version changes. Older parsers ignore the unknown key. The property is
declared in the 1.3, 1.4, and 1.5 schemas.

## Additive planned flag (sync food record, no version bump)

Food records in sync 1.3+ carry `planned` (boolean): `true` is a planned meal
that does not count as eaten, `false` an eaten one. Writers always emit it. A
record without it comes from an older version (up to 6.6.4) and leaves the
reader's own flag as it is. If two copies with the same `updated_at` disagree,
`true` wins. The property is declared in the 1.3, 1.4, and 1.5 schemas. Diary
export and meal-share do not carry it.

## Additive own barcode (diary item, sync food and favorite record, no version bump)

`barcode` (string or null) is the product code the user tied to a food
(Codeberg #237). A scan opens that food without a lookup. Sync writers always
emit it: `null` clears the code, while a record without the key comes from an
older version and leaves the reader's own code as it is. Meal-share does not
carry it.

## New in diary 1.5 / sync 1.3 / meal-share v3

Optional per-constituent micronutrients on each `constituents[]` row
(Codeberg #86). AI analysis requests 22 micros per row (no caffeine);
the wire mirrors the item-level set (23 keys). Diary & sync use the
unit-suffixed snake_case names (`sugar_g` … `caffeine_mg`); meal-share
uses the camelCase short names (`sugar` … `caffeine`), omitted when
null. Rows without micros stay exactly as in 1.4.

## New in diary 1.3 / sync 1.2

Day-level journaling (Codeberg #58a):

| Diary / sync | Purpose |
|--------------|---------|
| `days[].note` (diary) | Optional free-text note for the day (`null` when absent) |
| `daily_notes[]` (sync) | One record per day: `{id, updated_at, deleted_at?, date, text}`. Id is deterministic from the date (day count since 1970-01-01 in the low 48 bits), so merges collapse to last-write-wins per day |
| `caffeine_mg` (diary/sync items) | Optional caffeine in mg on each food item (Codeberg #55); `caffeine` in meal-share |

Tracker `kind` fields (`nicotine_entries[].kind`, `caffeine_entries[].kind`) are
free strings. Builtins use the storage keys (`cigarette`…`other`,
`coffee`…`other`); Android's preset catalogs (#55 follow-up) additionally
generate opaque `t_…` ids that round-trip verbatim. Clients without a matching
preset degrade unknown ids to their localized `other` kind (mg/count stay).

## New in diary 1.2 / sync 1.1 / meal-share v2

Item / food-record fields (diary & sync use **snake_case**; meal-share keeps **camelCase**):

| Diary / sync | Meal-share | Purpose |
|--------------|------------|---------|
| `serving_unit_options` | `servingUnitOptions` | `[{unit, grams_per_unit\|gramsPerUnit, quantity?}]`: enough to reconstruct grams |
| `selected_serving_unit` | `selectedServingUnit` | Active non-gram unit id |
| `selected_serving_quantity` | `selectedServingQuantity` | Quantity in that unit |
| `constituents` | `constituents` | Embedded multi-row meal breakdown on **one** diary entry (not separate rows). Empty `[]` = indivisible food. |

Constituent rows carry macros + `quantity_g` / `servingSizeGrams`, optional emoji, and the same serving-unit trio.

Schemas are a **structural / version** guard (`format_version` / `v` consts, required roots).
Root `additionalProperties: true` is intentional: clients may carry non-interchange
fields without breaking the other app. Field completeness is enforced by **strict
importers** plus **goldens** under `testdata/parity/`, not by locking every property
in the schema.

Bump the version constant **and** add a new schema file when the wire shape
changes. Run `devenv tasks run release:check-parity` (or
`./scripts/check_parity.sh`) before releasing.

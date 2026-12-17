// @ts-check
import { test } from "node:test";
import assert from "node:assert/strict";
import { averageWeightByDay } from "../weight-trend.js";

// Pin the zone so the assertion also holds under `npm test` (TZ=UTC); the
// dedicated gate runs this file with TZ=America/Sao_Paulo.
process.env.TZ = "America/Sao_Paulo";

test("averageWeightByDay_bucketsByLocalCalendarDay", () => {
  // 2026-01-01T02:30:00Z is 2025-12-31 23:30 in America/Sao_Paulo (UTC-3):
  // the weigh-in belongs to the local day the user logged it on.
  const daily = averageWeightByDay([{ date: "2026-01-01T02:30:00Z", weightKg: 80 }]);
  assert.deepEqual(daily, [{ date: "2025-12-31", valueKg: 80 }]);
});

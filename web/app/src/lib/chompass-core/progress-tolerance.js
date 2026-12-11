// @ts-check

/**
 * Fixed ±10% display band around a target (#206). Display only, no goal math.
 * Mirrors ProgressAdherence.kt toleranceBand/toleranceStatus on Android.
 */
export const TARGET_TOLERANCE_PCT = 10;

/**
 * The ±10% band around `goal` as [low, high], or null when there is no
 * positive finite goal to band.
 * @param {number} goal
 * @returns {[number, number]|null}
 */
export function toleranceBand(goal) {
  if (!(goal > 0) || !Number.isFinite(goal)) return null;
  const delta = (goal * TARGET_TOLERANCE_PCT) / 100;
  return [goal - delta, goal + delta];
}

/**
 * Where `current` sits against the ±10% band around `goal`. Boundaries count
 * as within. Null when `goal` is not positive and finite, or `current` is not
 * finite: no band to judge against.
 * @param {number} current
 * @param {number} goal
 * @returns {"under"|"within"|"over"|null}
 */
export function toleranceStatus(current, goal) {
  const band = toleranceBand(goal);
  if (!band || !Number.isFinite(current)) return null;
  const eps = goal * 1e-9;
  if (current < band[0] - eps) return "under";
  if (current > band[1] + eps) return "over";
  return "within";
}

// @ts-check
import { describe, it } from "node:test";
import assert from "node:assert/strict";
import { toleranceBand, toleranceStatus } from "../progress-tolerance.js";

describe("toleranceBand", () => {
  it("is ten percent around the goal", () => {
    assert.deepEqual(toleranceBand(2000), [1800, 2200]);
  });

  it("is null without a positive finite goal", () => {
    assert.equal(toleranceBand(0), null);
    assert.equal(toleranceBand(-5), null);
    assert.equal(toleranceBand(Number.NaN), null);
  });
});

describe("toleranceStatus", () => {
  it("classifies boundaries as within", () => {
    assert.equal(toleranceStatus(89.9, 100), "under");
    assert.equal(toleranceStatus(90, 100), "within");
    assert.equal(toleranceStatus(100, 100), "within");
    assert.equal(toleranceStatus(110, 100), "within");
    assert.equal(toleranceStatus(110.1, 100), "over");
    assert.equal(toleranceStatus(0, 100), "under");
  });

  it("is null without a band or a finite current", () => {
    assert.equal(toleranceStatus(100, 0), null);
    assert.equal(toleranceStatus(Number.NaN, 100), null);
  });
});

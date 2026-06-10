import { describe, expect, it } from "vitest";
import fixture from "../../../../shared/test-vectors/uncertainty-cases.json";
import {
  calculateBatch,
  calculateDirect,
  calculateIndirect,
  calculateRegression,
  convertUnit,
  type QuantityType
} from "../lib/uncertainty";

const tolerance = fixture.tolerance;

function closeTo(actual: number, expected: number) {
  expect(actual).toBeCloseTo(expected, Math.ceil(Math.abs(Math.log10(tolerance))));
}

describe("uncertainty core", () => {
  it("converts units", () => {
    closeTo(convertUnit(0.5, "mm", "cm", "length"), 0.05);
    closeTo(convertUnit(30, "°C", "K", "temperature"), 303.15);
    closeTo(convertUnit(180, "deg", "rad", "angle"), Math.PI);
  });

  it("calculates direct measurement fixture", () => {
    const direct = fixture.directMeasurement;
    const result = calculateDirect({
      symbol: direct.symbol,
      quantityType: direct.quantityType as QuantityType,
      displayUnit: direct.displayUnit,
      coverageFactor: direct.coverageFactor,
      instrumentError: direct.instrumentError.value,
      instrumentErrorUnit: direct.instrumentError.unit,
      data: direct.data
    });

    closeTo(result.mean, direct.expected.mean);
    closeTo(result.standardDeviation, direct.expected.standardDeviation);
    closeTo(result.typeA, direct.expected.typeA);
    closeTo(result.typeB, direct.expected.typeB);
    closeTo(result.combinedStandardUncertainty, direct.expected.combinedStandardUncertainty);
    closeTo(result.expandedUncertainty, direct.expected.expandedUncertainty);
    closeTo(result.relativeExpandedUncertainty, direct.expected.relativeExpandedUncertainty);
  });

  it("calculates indirect measurement fixture", () => {
    const indirect = fixture.indirectMeasurement;
    const result = calculateIndirect({
      symbol: indirect.symbol,
      formula: indirect.formula,
      coverageFactor: indirect.coverageFactor,
      variables: indirect.variables
    });

    closeTo(result.value, indirect.expected.value);
    closeTo(result.combinedStandardUncertainty, indirect.expected.combinedStandardUncertainty);
    closeTo(result.expandedUncertainty, indirect.expected.expandedUncertainty);
    closeTo(result.relativeExpandedUncertainty, indirect.expected.relativeExpandedUncertainty);
  });

  it("calculates batch fixture", () => {
    const batch = fixture.batchCalculation;
    const result = calculateBatch(batch.formula, batch.variables, batch.constants, batch.rows);

    expect(result.validCount).toBe(batch.expected.validCount);
    result.rows.forEach((row, index) => {
      const expected = batch.expected.values[index];
      if (expected == null) {
        expect(row.value).toBeNull();
        expect(row.error).toContain("缺少变量");
      } else {
        closeTo(row.value ?? Number.NaN, expected);
      }
    });
    closeTo(result.mean, batch.expected.mean);
    closeTo(result.standardDeviation, batch.expected.standardDeviation);
    closeTo(result.typeA, batch.expected.typeA);
  });

  it("calculates regression fixture", () => {
    const regression = fixture.regression;
    const result = calculateRegression(regression.x, regression.y);

    expect(result).not.toBeNull();
    closeTo(result?.slope ?? Number.NaN, regression.expected.slope);
    closeTo(result?.intercept ?? Number.NaN, regression.expected.intercept);
    closeTo(result?.r2 ?? Number.NaN, regression.expected.r2);
  });
});

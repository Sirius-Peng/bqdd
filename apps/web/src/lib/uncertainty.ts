import { compile } from "mathjs";

export type QuantityType =
  | "dimensionless"
  | "length"
  | "mass"
  | "time"
  | "current"
  | "voltage"
  | "temperature"
  | "angle";

export interface DataPoint {
  value: number;
  unit: string;
}

export interface DirectMeasurementInput {
  symbol: string;
  quantityType: QuantityType;
  displayUnit: string;
  instrumentError: number;
  instrumentErrorUnit: string;
  coverageFactor: number;
  data: DataPoint[];
}

export interface DirectMeasurementResult {
  symbol: string;
  quantityType: QuantityType;
  unit: string;
  dataCount: number;
  mean: number;
  standardDeviation: number;
  typeA: number;
  typeB: number;
  combinedStandardUncertainty: number;
  expandedUncertainty: number;
  relativeExpandedUncertainty: number;
  dataSeries: number[];
}

export interface IndirectVariable {
  name: string;
  value: number;
  standardUncertainty: number;
}

export interface IndirectMeasurementInput {
  symbol: string;
  formula: string;
  coverageFactor: number;
  variables: IndirectVariable[];
}

export interface IndirectMeasurementResult {
  symbol: string;
  formula: string;
  value: number;
  combinedStandardUncertainty: number;
  expandedUncertainty: number;
  relativeExpandedUncertainty: number;
}

export interface BatchRowResult {
  rowIndex: number;
  value: number | null;
  error: string | null;
}

export interface BatchCalculationResult {
  rows: BatchRowResult[];
  validCount: number;
  mean: number;
  standardDeviation: number;
  typeA: number;
}

export interface RegressionResult {
  slope: number;
  intercept: number;
  r2: number;
}

export const quantityLabels: Record<QuantityType, string> = {
  dimensionless: "无量纲",
  length: "长度",
  mass: "质量",
  time: "时间",
  current: "电流",
  voltage: "电压",
  temperature: "温度",
  angle: "角度"
};

export const unitsByQuantity: Record<QuantityType, string[]> = {
  dimensionless: [""],
  length: ["nm", "µm", "mm", "cm", "dm", "m", "km"],
  mass: ["µg", "mg", "g", "kg"],
  time: ["µs", "ms", "s", "min", "h"],
  current: ["µA", "mA", "A"],
  voltage: ["µV", "mV", "V", "kV"],
  temperature: ["°C", "K"],
  angle: ["rad", "deg"]
};

export const instrumentPresets = [
  { id: "custom", label: "自定义", errorValue: 0, errorUnit: "" },
  { id: "ruler", label: "直尺", errorValue: 0.5, errorUnit: "mm" },
  { id: "vernier", label: "游标卡尺", errorValue: 0.02, errorUnit: "mm" },
  { id: "micrometer", label: "千分尺", errorValue: 0.001, errorUnit: "mm" },
  { id: "scale", label: "电子秤", errorValue: 0.1, errorUnit: "g" },
  { id: "stopwatch", label: "秒表", errorValue: 0.1, errorUnit: "s" },
  { id: "multimeter", label: "万用表", errorValue: 0.01, errorUnit: "V" },
  { id: "thermometer", label: "温度计", errorValue: 0.5, errorUnit: "°C" },
  { id: "protractor", label: "量角器", errorValue: 1.0, errorUnit: "deg" }
] as const;

const unitFactors: Partial<Record<QuantityType, Record<string, number>>> = {
  dimensionless: { "": 1 },
  length: { nm: 1e-9, "µm": 1e-6, mm: 1e-3, cm: 1e-2, dm: 1e-1, m: 1, km: 1e3 },
  mass: { "µg": 1e-9, mg: 1e-6, g: 1e-3, kg: 1 },
  time: { "µs": 1e-6, ms: 1e-3, s: 1, min: 60, h: 3600 },
  current: { "µA": 1e-6, mA: 1e-3, A: 1 },
  voltage: { "µV": 1e-6, mV: 1e-3, V: 1, kV: 1e3 },
  angle: { rad: 1, deg: Math.PI / 180 }
};

const reservedSymbols = new Set([
  "sin",
  "cos",
  "tan",
  "asin",
  "acos",
  "atan",
  "sinh",
  "cosh",
  "tanh",
  "sqrt",
  "cbrt",
  "abs",
  "log",
  "log10",
  "log2",
  "ln",
  "exp",
  "floor",
  "ceil",
  "round",
  "pi",
  "e",
  "min",
  "max"
]);

interface CompiledFormula {
  evaluate(scope: Record<string, number>): unknown;
}

const compiledFormulaCache = new Map<string, CompiledFormula>();

export function convertUnit(value: number, fromUnit: string, toUnit: string, quantityType: QuantityType): number {
  if (fromUnit === toUnit) return value;
  if (quantityType === "temperature") {
    const kelvin = fromUnit === "°C" ? value + 273.15 : value;
    return toUnit === "°C" ? kelvin - 273.15 : kelvin;
  }

  const factors = unitFactors[quantityType];
  const from = factors?.[fromUnit];
  const to = factors?.[toUnit];
  if (!from || !to) return value;
  return (value * from) / to;
}

export function extractSymbols(formula: string): string[] {
  const symbols = formula.match(/[A-Za-z_][A-Za-z0-9_]*/g) ?? [];
  return Array.from(new Set(symbols.filter((symbol) => !reservedSymbols.has(symbol))));
}

export function evaluateFormula(formula: string, context: Record<string, number>): number {
  let compiled = compiledFormulaCache.get(formula);
  if (!compiled) {
    compiled = compile(formula) as CompiledFormula;
    compiledFormulaCache.set(formula, compiled);
  }
  const result = compiled.evaluate(context);
  if (typeof result !== "number" || !Number.isFinite(result)) {
    throw new Error("公式结果不是有效数字");
  }
  return result;
}

export function sampleStandardDeviation(values: number[], mean: number): number {
  if (values.length <= 1) return 0;
  const squared = values.reduce((sum, value) => sum + (value - mean) ** 2, 0);
  return Math.sqrt(squared / (values.length - 1));
}

export function calculateDirect(input: DirectMeasurementInput): DirectMeasurementResult {
  const symbol = input.symbol.trim();
  if (!symbol) throw new Error("符号不能为空");
  const dataSeries = input.data
    .filter((point) => Number.isFinite(point.value))
    .map((point) => convertUnit(point.value, point.unit, input.displayUnit, input.quantityType));

  if (dataSeries.length === 0) throw new Error("没有有效数据");

  const mean = dataSeries.reduce((sum, value) => sum + value, 0) / dataSeries.length;
  const standardDeviation = sampleStandardDeviation(dataSeries, mean);
  const typeA = dataSeries.length > 1 ? standardDeviation / Math.sqrt(dataSeries.length) : 0;
  const convertedError = convertUnit(
    input.instrumentError,
    input.instrumentErrorUnit,
    input.displayUnit,
    input.quantityType
  );
  const typeB = convertedError / Math.sqrt(3);
  const combinedStandardUncertainty = Math.sqrt(typeA ** 2 + typeB ** 2);
  const expandedUncertainty = input.coverageFactor * combinedStandardUncertainty;
  const relativeExpandedUncertainty = mean === 0 ? 0 : Math.abs(expandedUncertainty / mean);

  return {
    symbol,
    quantityType: input.quantityType,
    unit: input.displayUnit,
    dataCount: dataSeries.length,
    mean,
    standardDeviation,
    typeA,
    typeB,
    combinedStandardUncertainty,
    expandedUncertainty,
    relativeExpandedUncertainty,
    dataSeries
  };
}

export function calculateIndirect(input: IndirectMeasurementInput): IndirectMeasurementResult {
  const symbol = input.symbol.trim();
  const formula = input.formula.trim();
  if (!symbol) throw new Error("符号不能为空");
  if (!formula) throw new Error("公式不能为空");

  const scope = Object.fromEntries(input.variables.map((variable) => [variable.name, variable.value]));
  const value = evaluateFormula(formula, scope);
  let sum = 0;

  for (const variable of input.variables) {
    const h = Math.max(Math.abs(variable.value) * 1e-4, 1e-6);
    const plus = { ...scope, [variable.name]: variable.value + h };
    const minus = { ...scope, [variable.name]: variable.value - h };
    const derivative = (evaluateFormula(formula, plus) - evaluateFormula(formula, minus)) / (2 * h);
    sum += (derivative * variable.standardUncertainty) ** 2;
  }

  const combinedStandardUncertainty = Math.sqrt(sum);
  const expandedUncertainty = input.coverageFactor * combinedStandardUncertainty;
  const relativeExpandedUncertainty = value === 0 ? 0 : Math.abs(expandedUncertainty / value);

  return {
    symbol,
    formula,
    value,
    combinedStandardUncertainty,
    expandedUncertainty,
    relativeExpandedUncertainty
  };
}

export function calculateBatch(
  formula: string,
  variables: string[],
  constants: Record<string, number>,
  rows: Array<Record<string, number | null>>
): BatchCalculationResult {
  const results: BatchRowResult[] = [];
  const validValues: number[] = [];

  rows.forEach((row, index) => {
    const missing = variables.filter((name) => row[name] == null);
    if (missing.length > 0) {
      results.push({ rowIndex: index + 1, value: null, error: `缺少变量: ${missing.join(", ")}` });
      return;
    }

    try {
      const context = { ...constants, ...(row as Record<string, number>) };
      const value = evaluateFormula(formula, context);
      validValues.push(value);
      results.push({ rowIndex: index + 1, value, error: null });
    } catch (error) {
      results.push({
        rowIndex: index + 1,
        value: null,
        error: error instanceof Error ? error.message : "计算错误"
      });
    }
  });

  const mean = validValues.length ? validValues.reduce((sum, value) => sum + value, 0) / validValues.length : 0;
  const standardDeviation = sampleStandardDeviation(validValues, mean);
  const typeA = validValues.length ? standardDeviation / Math.sqrt(validValues.length) : 0;

  return {
    rows: results,
    validCount: validValues.length,
    mean,
    standardDeviation,
    typeA
  };
}

export function calculateRegression(xValues: number[], yValues: number[]): RegressionResult | null {
  const pairs = xValues
    .map((x, index) => [x, yValues[index]] as const)
    .filter(([x, y]) => Number.isFinite(x) && Number.isFinite(y));
  if (pairs.length < 2) return null;

  const n = pairs.length;
  const sumX = pairs.reduce((sum, [x]) => sum + x, 0);
  const sumY = pairs.reduce((sum, [, y]) => sum + y, 0);
  const sumXY = pairs.reduce((sum, [x, y]) => sum + x * y, 0);
  const sumX2 = pairs.reduce((sum, [x]) => sum + x * x, 0);
  const denominator = n * sumX2 - sumX * sumX;
  if (denominator === 0) return null;

  const slope = (n * sumXY - sumX * sumY) / denominator;
  const intercept = (sumY - slope * sumX) / n;
  const meanY = sumY / n;
  const ssTotal = pairs.reduce((sum, [, y]) => sum + (y - meanY) ** 2, 0);
  const ssResidual = pairs.reduce((sum, [x, y]) => sum + (y - (slope * x + intercept)) ** 2, 0);
  const r2 = ssTotal === 0 ? 1 : 1 - ssResidual / ssTotal;

  return { slope, intercept, r2 };
}

export function formatNumber(value: number, digits = 6): string {
  if (!Number.isFinite(value)) return "—";
  return new Intl.NumberFormat("zh-CN", {
    maximumFractionDigits: digits
  }).format(value);
}

export function formatPercent(value: number): string {
  return `${(value * 100).toFixed(2)}%`;
}

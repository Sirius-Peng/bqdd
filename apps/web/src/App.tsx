import { useMemo, useState } from "react";
import {
  Calculator,
  ClipboardCopy,
  Download,
  LineChart,
  Plus,
  Ruler,
  Sigma,
  Table2,
  Trash2
} from "lucide-react";
import {
  calculateBatch,
  calculateDirect,
  calculateIndirect,
  calculateRegression,
  extractSymbols,
  formatNumber,
  formatPercent,
  instrumentPresets,
  quantityLabels,
  unitsByQuantity,
  type BatchCalculationResult,
  type DataPoint,
  type DirectMeasurementResult,
  type IndirectMeasurementResult,
  type IndirectVariable,
  type QuantityType,
  type RegressionResult
} from "./lib/uncertainty";

type Tab = "direct" | "indirect" | "batch";

interface DirectFormState {
  symbol: string;
  quantityType: QuantityType;
  displayUnit: string;
  instrumentPreset: string;
  instrumentError: string;
  instrumentErrorUnit: string;
  coverageFactor: string;
  data: Array<DataPoint & { id: number; valueText: string }>;
}

interface IndirectFormState {
  symbol: string;
  formula: string;
  coverageFactor: string;
  variables: Array<IndirectVariable & { id: number; valueText: string; uncertaintyText: string }>;
}

interface BatchRowState {
  id: number;
  values: Record<string, string>;
}

interface BatchFormState {
  formula: string;
  constants: Array<{ id: number; name: string; valueText: string }>;
  variables: string[];
  rows: BatchRowState[];
}

const initialDirect: DirectFormState = {
  symbol: "L",
  quantityType: "length",
  displayUnit: "cm",
  instrumentPreset: "ruler",
  instrumentError: "0.5",
  instrumentErrorUnit: "mm",
  coverageFactor: "2",
  data: [
    { id: 1, value: 10.0, valueText: "10.0", unit: "cm" },
    { id: 2, value: 10.1, valueText: "10.1", unit: "cm" },
    { id: 3, value: 9.9, valueText: "9.9", unit: "cm" }
  ]
};

const initialIndirect: IndirectFormState = {
  symbol: "A",
  formula: "L * W",
  coverageFactor: "2",
  variables: [
    { id: 1, name: "L", value: 2, valueText: "2", standardUncertainty: 0.053851648, uncertaintyText: "0.053851648" },
    { id: 2, name: "W", value: 3, valueText: "3", standardUncertainty: 0.053851648, uncertaintyText: "0.053851648" }
  ]
};

const initialBatch: BatchFormState = {
  formula: "a + b + c",
  constants: [{ id: 1, name: "c", valueText: "1.5" }],
  variables: ["a", "b"],
  rows: [
    { id: 1, values: { a: "1.0", b: "2.0" } },
    { id: 2, values: { a: "4.0", b: "" } },
    { id: 3, values: { a: "2.5", b: "3.5" } }
  ]
};

function parseNumberInput(value: string): number {
  const trimmed = value.trim();
  return trimmed ? Number(trimmed) : Number.NaN;
}

function App() {
  const [activeTab, setActiveTab] = useState<Tab>("direct");
  const [direct, setDirect] = useState(initialDirect);
  const [indirect, setIndirect] = useState(initialIndirect);
  const [batch, setBatch] = useState(initialBatch);
  const [message, setMessage] = useState("已载入示例数据，可直接计算。");
  const [results, setResults] = useState<{
    direct?: DirectMeasurementResult;
    indirect?: IndirectMeasurementResult;
    batch?: BatchCalculationResult;
    regression?: RegressionResult | null;
  }>({});

  const plotData = useMemo(() => {
    const directSeries = results.direct?.dataSeries ?? [];
    const yValues = directSeries.map((value, index) => value + (index - 1) * 0.08);
    return {
      x: directSeries,
      y: yValues,
      regression: directSeries.length > 1 ? calculateRegression(directSeries, yValues) : null
    };
  }, [results.direct]);

  function runAllCalculations() {
    try {
      const directResult = calculateDirect({
        symbol: direct.symbol,
        quantityType: direct.quantityType,
        displayUnit: direct.displayUnit,
        coverageFactor: Number(direct.coverageFactor) || 2,
        instrumentError: Number(direct.instrumentError) || 0,
        instrumentErrorUnit: direct.instrumentErrorUnit,
        data: direct.data.map((point) => ({
          value: parseNumberInput(point.valueText),
          unit: point.unit
        }))
      });

      const indirectResult = calculateIndirect({
        symbol: indirect.symbol,
        formula: indirect.formula,
        coverageFactor: Number(indirect.coverageFactor) || 2,
        variables: indirect.variables.map((variable) => ({
          name: variable.name.trim(),
          value: parseNumberInput(variable.valueText),
          standardUncertainty: parseNumberInput(variable.uncertaintyText)
        }))
      });

      const constants = Object.fromEntries(
        batch.constants
          .filter((constant) => constant.name.trim())
          .map((constant) => [constant.name.trim(), parseNumberInput(constant.valueText)])
      );
      const batchResult = calculateBatch(
        batch.formula,
        batch.variables,
        constants,
        batch.rows.map((row) =>
          Object.fromEntries(batch.variables.map((name) => [name, row.values[name] === "" ? null : Number(row.values[name])]))
        )
      );

      setResults({
        direct: directResult,
        indirect: indirectResult,
        batch: batchResult,
        regression: calculateRegression(plotData.x, plotData.y)
      });
      setMessage("计算完成，结果已更新。");
    } catch (error) {
      setMessage(error instanceof Error ? error.message : "计算失败");
    }
  }

  function syncIndirectVariablesFromFormula() {
    const nextSymbols = extractSymbols(indirect.formula);
    setIndirect((current) => ({
      ...current,
      variables: nextSymbols.map((name, index) => {
        const existing = current.variables.find((variable) => variable.name === name);
        return (
          existing ?? {
            id: Date.now() + index,
            name,
            value: 0,
            valueText: "0",
            standardUncertainty: 0,
            uncertaintyText: "0"
          }
        );
      })
    }));
    setMessage(nextSymbols.length ? `识别到变量：${nextSymbols.join(", ")}` : "公式中没有可识别变量。");
  }

  function validateBatchFormula() {
    const constantNames = new Set(batch.constants.map((constant) => constant.name.trim()).filter(Boolean));
    const variables = extractSymbols(batch.formula).filter((symbol) => !constantNames.has(symbol));
    setBatch((current) => ({
      ...current,
      variables,
      rows: current.rows.map((row) => ({
        ...row,
        values: Object.fromEntries(variables.map((name) => [name, row.values[name] ?? ""]))
      }))
    }));
    setMessage(variables.length ? `批量变量：${variables.join(", ")}` : "公式已验证，但没有可变变量。");
  }

  async function copyResults() {
    const text = JSON.stringify(results, null, 2);
    try {
      if (!navigator.clipboard?.writeText) {
        setMessage("当前环境不支持剪贴板写入。");
        return;
      }
      await navigator.clipboard.writeText(text);
      setMessage("结果 JSON 已复制。");
    } catch (error) {
      const reason = error instanceof Error ? error.message : "权限被拒绝";
      setMessage(`复制失败：${reason}`);
    }
  }

  function exportResults() {
    const blob = new Blob([JSON.stringify(results, null, 2)], { type: "application/json" });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement("a");
    anchor.href = url;
    anchor.download = "uncertainty-results.json";
    anchor.click();
    setTimeout(() => URL.revokeObjectURL(url), 0);
  }

  return (
    <div className="app-shell">
      <aside className="side-nav" aria-label="模块导航">
        <div className="brand">
          <Calculator aria-hidden="true" />
          <span>不确定度</span>
        </div>
        <NavButton active={activeTab === "direct"} onClick={() => setActiveTab("direct")} icon={<Ruler />} label="直接测量" />
        <NavButton active={activeTab === "indirect"} onClick={() => setActiveTab("indirect")} icon={<Sigma />} label="间接测量" />
        <NavButton active={activeTab === "batch"} onClick={() => setActiveTab("batch")} icon={<Table2 />} label="批量计算" />
        <div className="nav-note">Web · iOS · Android 统一计算契约</div>
      </aside>

      <main className="workspace">
        <header className="toolbar">
          <div>
            <h1>不确定度计算器</h1>
            <p>{message}</p>
          </div>
          <div className="toolbar-actions">
            <button type="button" className="ghost-button" onClick={copyResults} title="复制结果">
              <ClipboardCopy size={18} />
              复制
            </button>
            <button type="button" className="ghost-button" onClick={exportResults} title="导出 JSON">
              <Download size={18} />
              导出
            </button>
            <button type="button" className="primary-button" onClick={runAllCalculations} data-testid="calculate-all">
              <Calculator size={18} />
              计算
            </button>
          </div>
        </header>

        <div className="content-grid">
          <section className="input-panel" aria-label="输入面板">
            {(activeTab === "direct" || activeTab === "indirect") && (
              <DirectPanel direct={direct} setDirect={setDirect} />
            )}
            {activeTab === "indirect" && (
              <IndirectPanel
                indirect={indirect}
                setIndirect={setIndirect}
                onParseVariables={syncIndirectVariablesFromFormula}
                directResult={results.direct}
              />
            )}
            {activeTab === "batch" && (
              <BatchPanel batch={batch} setBatch={setBatch} onValidate={validateBatchFormula} />
            )}
          </section>

          <aside className="result-panel" aria-label="结果面板">
            <ResultSummary direct={results.direct} indirect={results.indirect} batch={results.batch} />
            <ScatterPlot x={plotData.x} y={plotData.y} regression={plotData.regression} />
          </aside>
        </div>
      </main>
    </div>
  );
}

function NavButton({ active, icon, label, onClick }: { active: boolean; icon: React.ReactNode; label: string; onClick: () => void }) {
  return (
    <button type="button" className={`nav-button ${active ? "active" : ""}`} onClick={onClick}>
      {icon}
      <span>{label}</span>
    </button>
  );
}

function DirectPanel({ direct, setDirect }: { direct: DirectFormState; setDirect: React.Dispatch<React.SetStateAction<DirectFormState>> }) {
  const units = unitsByQuantity[direct.quantityType];

  function updateQuantity(quantityType: QuantityType) {
    const nextUnit = unitsByQuantity[quantityType][0] ?? "";
    setDirect((current) => ({
      ...current,
      quantityType,
      displayUnit: nextUnit,
      instrumentErrorUnit: nextUnit,
      data: current.data.map((point) => ({ ...point, unit: nextUnit }))
    }));
  }

  function applyPreset(presetId: string) {
    const preset = instrumentPresets.find((item) => item.id === presetId);
    setDirect((current) => ({
      ...current,
      instrumentPreset: presetId,
      instrumentError: preset ? String(preset.errorValue) : current.instrumentError,
      instrumentErrorUnit: preset?.errorUnit && units.includes(preset.errorUnit) ? preset.errorUnit : current.instrumentErrorUnit
    }));
  }

  return (
    <div className="panel-card">
      <div className="panel-heading">
        <div>
          <h2>直接测量</h2>
          <p>输入重复读数和仪器误差，计算 A/B 类与合成标准不确定度。</p>
        </div>
      </div>

      <div className="form-grid">
        <label>
          符号
          <input value={direct.symbol} onChange={(event) => setDirect({ ...direct, symbol: event.target.value })} />
        </label>
        <label>
          量纲
          <select value={direct.quantityType} onChange={(event) => updateQuantity(event.target.value as QuantityType)}>
            {(Object.keys(quantityLabels) as QuantityType[]).map((key) => (
              <option value={key} key={key}>
                {quantityLabels[key]}
              </option>
            ))}
          </select>
        </label>
        <label>
          显示单位
          <select value={direct.displayUnit} onChange={(event) => setDirect({ ...direct, displayUnit: event.target.value })}>
            {units.map((unit) => (
              <option value={unit} key={unit}>
                {unit || "无"}
              </option>
            ))}
          </select>
        </label>
        <label>
          覆盖因子 k
          <input value={direct.coverageFactor} onChange={(event) => setDirect({ ...direct, coverageFactor: event.target.value })} />
        </label>
        <label>
          仪器预设
          <select value={direct.instrumentPreset} onChange={(event) => applyPreset(event.target.value)}>
            {instrumentPresets.map((preset) => (
              <option value={preset.id} key={preset.id}>
                {preset.label}
              </option>
            ))}
          </select>
        </label>
        <label>
          仪器误差
          <span className="unit-input">
            <input value={direct.instrumentError} onChange={(event) => setDirect({ ...direct, instrumentError: event.target.value })} />
            <select
              value={direct.instrumentErrorUnit}
              onChange={(event) => setDirect({ ...direct, instrumentErrorUnit: event.target.value })}
            >
              {units.map((unit) => (
                <option value={unit} key={unit}>
                  {unit || "无"}
                </option>
              ))}
            </select>
          </span>
        </label>
      </div>

      <div className="table-toolbar">
        <h3>数据点</h3>
        <button
          type="button"
          className="small-button"
          onClick={() =>
            setDirect((current) => ({
              ...current,
              data: [...current.data, { id: Date.now(), value: 0, valueText: "", unit: current.displayUnit }]
            }))
          }
        >
          <Plus size={16} />
          添加
        </button>
      </div>

      <div className="data-table">
        <div className="data-row header">
          <span>#</span>
          <span>读数</span>
          <span>单位</span>
          <span>操作</span>
        </div>
        {direct.data.map((point, index) => (
          <div className="data-row" key={point.id}>
            <span>{index + 1}</span>
            <input
              aria-label={`数据 ${index + 1}`}
              value={point.valueText}
              onChange={(event) =>
                setDirect((current) => ({
                  ...current,
                  data: current.data.map((item) => (item.id === point.id ? { ...item, valueText: event.target.value } : item))
                }))
              }
            />
            <select
              value={point.unit}
              onChange={(event) =>
                setDirect((current) => ({
                  ...current,
                  data: current.data.map((item) => (item.id === point.id ? { ...item, unit: event.target.value } : item))
                }))
              }
            >
              {units.map((unit) => (
                <option value={unit} key={unit}>
                  {unit || "无"}
                </option>
              ))}
            </select>
            <button
              type="button"
              title="删除数据点"
              className="icon-button"
              onClick={() => setDirect((current) => ({ ...current, data: current.data.filter((item) => item.id !== point.id) }))}
            >
              <Trash2 size={16} />
            </button>
          </div>
        ))}
      </div>
    </div>
  );
}

function IndirectPanel({
  indirect,
  setIndirect,
  onParseVariables,
  directResult
}: {
  indirect: IndirectFormState;
  setIndirect: React.Dispatch<React.SetStateAction<IndirectFormState>>;
  onParseVariables: () => void;
  directResult?: DirectMeasurementResult;
}) {
  function importDirect() {
    if (!directResult) return;
    setIndirect((current) => ({
      ...current,
      variables: [
        ...current.variables.filter((variable) => variable.name !== directResult.symbol),
        {
          id: Date.now(),
          name: directResult.symbol,
          value: directResult.mean,
          valueText: String(directResult.mean),
          standardUncertainty: directResult.combinedStandardUncertainty,
          uncertaintyText: String(directResult.combinedStandardUncertainty)
        }
      ]
    }));
  }

  return (
    <div className="panel-card">
      <div className="panel-heading">
        <div>
          <h2>间接测量</h2>
          <p>按偏导数法传播各输入变量的标准不确定度。</p>
        </div>
      </div>
      <div className="form-grid">
        <label>
          结果符号
          <input value={indirect.symbol} onChange={(event) => setIndirect({ ...indirect, symbol: event.target.value })} />
        </label>
        <label className="wide">
          公式
          <input value={indirect.formula} onChange={(event) => setIndirect({ ...indirect, formula: event.target.value })} />
        </label>
        <label>
          覆盖因子 k
          <input value={indirect.coverageFactor} onChange={(event) => setIndirect({ ...indirect, coverageFactor: event.target.value })} />
        </label>
      </div>
      <div className="table-toolbar">
        <h3>变量</h3>
        <div className="inline-actions">
          <button type="button" className="small-button" onClick={onParseVariables}>
            <Sigma size={16} />
            解析
          </button>
          <button type="button" className="small-button" onClick={importDirect} disabled={!directResult}>
            <Plus size={16} />
            导入直接量
          </button>
        </div>
      </div>
      <div className="data-table indirect-table">
        <div className="data-row header">
          <span>变量</span>
          <span>值</span>
          <span>标准 u</span>
          <span>操作</span>
        </div>
        {indirect.variables.map((variable) => (
          <div className="data-row" key={variable.id}>
            <input
              value={variable.name}
              onChange={(event) =>
                setIndirect((current) => ({
                  ...current,
                  variables: current.variables.map((item) => (item.id === variable.id ? { ...item, name: event.target.value } : item))
                }))
              }
            />
            <input
              value={variable.valueText}
              onChange={(event) =>
                setIndirect((current) => ({
                  ...current,
                  variables: current.variables.map((item) =>
                    item.id === variable.id ? { ...item, valueText: event.target.value } : item
                  )
                }))
              }
            />
            <input
              value={variable.uncertaintyText}
              onChange={(event) =>
                setIndirect((current) => ({
                  ...current,
                  variables: current.variables.map((item) =>
                    item.id === variable.id ? { ...item, uncertaintyText: event.target.value } : item
                  )
                }))
              }
            />
            <button
              type="button"
              title="删除变量"
              className="icon-button"
              onClick={() =>
                setIndirect((current) => ({ ...current, variables: current.variables.filter((item) => item.id !== variable.id) }))
              }
            >
              <Trash2 size={16} />
            </button>
          </div>
        ))}
      </div>
    </div>
  );
}

function BatchPanel({
  batch,
  setBatch,
  onValidate
}: {
  batch: BatchFormState;
  setBatch: React.Dispatch<React.SetStateAction<BatchFormState>>;
  onValidate: () => void;
}) {
  return (
    <div className="panel-card">
      <div className="panel-heading">
        <div>
          <h2>批量计算</h2>
          <p>将公式应用到多行变量数据，并计算有效结果的 A 类不确定度。</p>
        </div>
      </div>
      <div className="form-grid">
        <label className="wide">
          批量公式
          <input value={batch.formula} onChange={(event) => setBatch({ ...batch, formula: event.target.value })} />
        </label>
        <button type="button" className="field-button" onClick={onValidate}>
          验证公式
        </button>
      </div>

      <div className="table-toolbar">
        <h3>常量</h3>
        <button
          type="button"
          className="small-button"
          onClick={() => setBatch((current) => ({ ...current, constants: [...current.constants, { id: Date.now(), name: "", valueText: "" }] }))}
        >
          <Plus size={16} />
          添加
        </button>
      </div>
      <div className="constant-grid">
        {batch.constants.map((constant) => (
          <div className="constant-row" key={constant.id}>
            <input
              aria-label="常量名"
              value={constant.name}
              onChange={(event) =>
                setBatch((current) => ({
                  ...current,
                  constants: current.constants.map((item) => (item.id === constant.id ? { ...item, name: event.target.value } : item))
                }))
              }
            />
            <input
              aria-label="常量值"
              value={constant.valueText}
              onChange={(event) =>
                setBatch((current) => ({
                  ...current,
                  constants: current.constants.map((item) => (item.id === constant.id ? { ...item, valueText: event.target.value } : item))
                }))
              }
            />
            <button
              type="button"
              title="删除常量"
              className="icon-button"
              onClick={() =>
                setBatch((current) => ({ ...current, constants: current.constants.filter((item) => item.id !== constant.id) }))
              }
            >
              <Trash2 size={16} />
            </button>
          </div>
        ))}
      </div>

      <div className="table-toolbar">
        <h3>变量数据</h3>
        <button
          type="button"
          className="small-button"
          onClick={() =>
            setBatch((current) => ({
              ...current,
              rows: [...current.rows, { id: Date.now(), values: Object.fromEntries(current.variables.map((name) => [name, ""])) }]
            }))
          }
        >
          <Plus size={16} />
          添加行
        </button>
      </div>
      <div className="data-table batch-table" style={{ "--batch-columns": batch.variables.length } as React.CSSProperties}>
        <div className="data-row header">
          <span>#</span>
          {batch.variables.map((name) => (
            <span key={name}>{name}</span>
          ))}
          <span>操作</span>
        </div>
        {batch.rows.map((row, index) => (
          <div className="data-row" key={row.id}>
            <span>{index + 1}</span>
            {batch.variables.map((name) => (
              <input
                aria-label={`${name} 第 ${index + 1} 行`}
                key={name}
                value={row.values[name] ?? ""}
                onChange={(event) =>
                  setBatch((current) => ({
                    ...current,
                    rows: current.rows.map((item) =>
                      item.id === row.id ? { ...item, values: { ...item.values, [name]: event.target.value } } : item
                    )
                  }))
                }
              />
            ))}
            <button
              type="button"
              title="删除行"
              className="icon-button"
              onClick={() => setBatch((current) => ({ ...current, rows: current.rows.filter((item) => item.id !== row.id) }))}
            >
              <Trash2 size={16} />
            </button>
          </div>
        ))}
      </div>
    </div>
  );
}

function ResultSummary({
  direct,
  indirect,
  batch
}: {
  direct?: DirectMeasurementResult;
  indirect?: IndirectMeasurementResult;
  batch?: BatchCalculationResult;
}) {
  return (
    <div className="panel-card result-card">
      <div className="panel-heading compact">
        <div>
          <h2>结果摘要</h2>
          <p>所有结果以标准不确定度 uc 和扩展不确定度 U 展示。</p>
        </div>
      </div>
      {direct ? (
        <div className="metric-list">
          <Metric label="均值" value={`${formatNumber(direct.mean)} ${direct.unit}`} testId="direct-mean" />
          <Metric label="A 类 uA" value={`${formatNumber(direct.typeA)} ${direct.unit}`} />
          <Metric label="B 类 uB" value={`${formatNumber(direct.typeB)} ${direct.unit}`} />
          <Metric label="合成标准不确定度 uc" value={`${formatNumber(direct.combinedStandardUncertainty)} ${direct.unit}`} />
          <Metric label="扩展不确定度 U" value={`${formatNumber(direct.expandedUncertainty)} ${direct.unit}`} />
          <Metric label="相对不确定度" value={formatPercent(direct.relativeExpandedUncertainty)} />
        </div>
      ) : (
        <div className="empty-state">点击计算后显示直接测量结果。</div>
      )}
      {indirect && (
        <div className="sub-result">
          <h3>{indirect.symbol} = {formatNumber(indirect.value)}</h3>
          <Metric label="间接 uc" value={formatNumber(indirect.combinedStandardUncertainty)} />
          <Metric label="间接 U" value={formatNumber(indirect.expandedUncertainty)} />
          <Metric label="相对 U" value={formatPercent(indirect.relativeExpandedUncertainty)} />
        </div>
      )}
      {batch && (
        <div className="sub-result">
          <h3>批量结果</h3>
          <Metric label="有效行" value={`${batch.validCount}`} />
          <Metric label="平均值" value={formatNumber(batch.mean)} />
          <Metric label="标准差" value={formatNumber(batch.standardDeviation)} />
          <Metric label="A 类 uA" value={formatNumber(batch.typeA)} />
        </div>
      )}
    </div>
  );
}

function Metric({ label, value, testId }: { label: string; value: string; testId?: string }) {
  return (
    <div className="metric">
      <span>{label}</span>
      <strong data-testid={testId}>{value}</strong>
    </div>
  );
}

function ScatterPlot({ x, y, regression }: { x: number[]; y: number[]; regression: RegressionResult | null }) {
  const width = 360;
  const height = 220;
  const padding = 34;
  const minX = Math.min(...x, 0);
  const maxX = Math.max(...x, 1);
  const minY = Math.min(...y, 0);
  const maxY = Math.max(...y, 1);
  const scaleX = (value: number) => padding + ((value - minX) / Math.max(maxX - minX, 1)) * (width - padding * 2);
  const scaleY = (value: number) => height - padding - ((value - minY) / Math.max(maxY - minY, 1)) * (height - padding * 2);
  const line = regression
    ? {
        x1: minX,
        y1: regression.slope * minX + regression.intercept,
        x2: maxX,
        y2: regression.slope * maxX + regression.intercept
      }
    : null;

  return (
    <div className="panel-card chart-card">
      <div className="chart-title">
        <span>
          <LineChart size={18} />
          回归图
        </span>
        {regression && <strong>R² {formatNumber(regression.r2, 4)}</strong>}
      </div>
      <svg viewBox={`0 0 ${width} ${height}`} role="img" aria-label="散点图与回归线">
        <rect x="0" y="0" width={width} height={height} rx="8" />
        <line x1={padding} y1={height - padding} x2={width - padding} y2={height - padding} className="axis" />
        <line x1={padding} y1={padding} x2={padding} y2={height - padding} className="axis" />
        {line && (
          <line
            x1={scaleX(line.x1)}
            y1={scaleY(line.y1)}
            x2={scaleX(line.x2)}
            y2={scaleY(line.y2)}
            className="regression-line"
          />
        )}
        {x.map((value, index) => (
          <circle cx={scaleX(value)} cy={scaleY(y[index])} r="5" key={`${value}-${index}`} />
        ))}
      </svg>
      {regression ? (
        <p>
          y = {formatNumber(regression.slope, 4)}x {regression.intercept < 0 ? "-" : "+"}{" "}
          {formatNumber(Math.abs(regression.intercept), 4)}
        </p>
      ) : (
        <p>至少两个数据点后显示回归线。</p>
      )}
    </div>
  );
}

export default App;

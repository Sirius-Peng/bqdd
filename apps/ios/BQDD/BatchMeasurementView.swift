import SwiftUI

struct BatchMeasurementView: View {
    struct ConstantRow: Identifiable, Equatable {
        let id = UUID()
        var name: String
        var valueText: String
    }

    struct VariableRow: Identifiable, Equatable {
        let id = UUID()
        var values: [String: String]
    }

    @State private var formula: String = "a + b + c"
    @State private var constants: [ConstantRow] = [
        ConstantRow(name: "c", valueText: "1.5")
    ]
    @State private var variables: [String] = ["a", "b"]
    @State private var rows: [VariableRow] = [
        VariableRow(values: ["a": "1.0", "b": "2.0"]),
        VariableRow(values: ["a": "4.0", "b": ""]),
        VariableRow(values: ["a": "2.5", "b": "3.5"])
    ]

    @State private var batchResult: BatchCalculationResult?
    @State private var xText: String = "1 2 3 4"
    @State private var yText: String = "2 4.1 5.9 8.2"
    @State private var regressionResult: RegressionResult?
    @State private var errorText: String?

    var body: some View {
        NavigationStack {
            Form {
                Section("批量公式") {
                    TextField("公式", text: $formula)
                        .accessibilityIdentifier("batch.formula")
                    Button("验证公式") {
                        validateFormula()
                    }
                    .accessibilityIdentifier("batch.validate")
                }

                Section("常量") {
                    ForEach($constants) { $constant in
                        HStack {
                            TextField("名称", text: $constant.name)
                            TextField("值", text: $constant.valueText)
                        }
                    }
                    .onDelete { constants.remove(atOffsets: $0) }

                    Button("添加常量") {
                        constants.append(ConstantRow(name: "", valueText: ""))
                    }
                }

                Section("变量数据") {
                    if variables.isEmpty {
                        Text("请先验证公式")
                            .foregroundStyle(.secondary)
                    } else {
                        ScrollView(.horizontal) {
                            Grid(alignment: .leading, horizontalSpacing: 10, verticalSpacing: 8) {
                                GridRow {
                                    Text("#").fontWeight(.semibold)
                                    ForEach(variables, id: \.self) { variable in
                                        Text(variable).fontWeight(.semibold)
                                    }
                                }
                                ForEach($rows) { $row in
                                    GridRow {
                                        Text("\((rows.firstIndex { $0.id == row.id } ?? 0) + 1)")
                                            .foregroundStyle(.secondary)
                                        ForEach(variables, id: \.self) { variable in
                                            TextField(variable, text: Binding(
                                                get: { row.values[variable, default: ""] },
                                                set: { row.values[variable] = $0 }
                                            ))
                                            .frame(width: 96)
                                        }
                                    }
                                }
                            }
                            .padding(.vertical, 4)
                        }
                    }

                    Button("添加数据行") {
                        rows.append(VariableRow(values: Dictionary(uniqueKeysWithValues: variables.map { ($0, "") })))
                    }
                    .disabled(variables.isEmpty)

                    Button("批量计算") {
                        calculateBatch()
                    }
                    .accessibilityIdentifier("batch.compute")
                    .disabled(variables.isEmpty)
                }

                if let batchResult {
                    Section("批量结果") {
                        ResultRow(title: "有效数据数", value: "\(batchResult.validCount)", valueIdentifier: "batch.validCount")
                        ResultRow(title: "平均值", value: NumberFormat.string(batchResult.mean), valueIdentifier: "batch.mean")
                        ResultRow(title: "标准差", value: NumberFormat.string(batchResult.standardDeviation))
                        ResultRow(title: "A 类不确定度", value: NumberFormat.string(batchResult.typeA))
                        ForEach(batchResult.rows) { row in
                            if let value = row.value {
                                ResultRow(title: "第 \(row.rowIndex) 行", value: NumberFormat.string(value))
                            } else {
                                ResultRow(title: "第 \(row.rowIndex) 行", value: row.error ?? "无效")
                            }
                        }
                    }
                }

                Section("线性回归") {
                    TextField("X 数据", text: $xText)
                        .font(.system(.body, design: .monospaced))
                        .accessibilityIdentifier("regression.x")
                    TextField("Y 数据", text: $yText)
                        .font(.system(.body, design: .monospaced))
                        .accessibilityIdentifier("regression.y")
                    Button("计算回归") {
                        calculateRegression()
                    }
                    .accessibilityIdentifier("regression.compute")
                }

                if let regressionResult {
                    Section("回归结果") {
                        ResultRow(title: "斜率", value: NumberFormat.string(regressionResult.slope), valueIdentifier: "regression.slope")
                        ResultRow(title: "截距", value: NumberFormat.string(regressionResult.intercept))
                        ResultRow(title: "R²", value: NumberFormat.string(regressionResult.r2))
                    }
                }

                if let errorText {
                    Section("错误") {
                        Text(errorText)
                            .foregroundStyle(.red)
                            .accessibilityIdentifier("batch.error")
                    }
                }
            }
            .navigationTitle("批量与回归")
        }
    }

    private func validateFormula() {
        let constantNames = Set(constants.map { $0.name.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty })
        let nextVariables = MeasurementMath.extractSymbols(formula: formula).filter { !constantNames.contains($0) }
        variables = nextVariables
        rows = rows.map { row in
            VariableRow(values: Dictionary(uniqueKeysWithValues: nextVariables.map { ($0, row.values[$0] ?? "") }))
        }
        errorText = nextVariables.isEmpty ? "公式已验证，但没有可变变量" : nil
    }

    private func calculateBatch() {
        let constantValues: [String: Double] = Dictionary(uniqueKeysWithValues: constants.compactMap { row in
            let name = row.name.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !name.isEmpty, let value = Double(row.valueText.trimmingCharacters(in: .whitespacesAndNewlines)) else {
                return nil
            }
            return (name, value)
        })

        let rowValues: [[String: Double?]] = rows.map { row in
            Dictionary(uniqueKeysWithValues: variables.map { variable in
                let raw = row.values[variable, default: ""].trimmingCharacters(in: .whitespacesAndNewlines)
                return (variable, raw.isEmpty ? nil : Double(raw))
            })
        }

        batchResult = MeasurementMath.batch(
            formula: formula,
            variables: variables,
            constants: constantValues,
            rows: rowValues
        )
        errorText = nil
    }

    private func calculateRegression() {
        let x = MeasurementMath.parseNumbers(from: xText)
        let y = MeasurementMath.parseNumbers(from: yText)
        regressionResult = MeasurementMath.regression(xValues: x, yValues: y)
        errorText = regressionResult == nil ? "至少需要两个有效点，且 X 不能全相同" : nil
    }
}

private struct ResultRow: View {
    let title: String
    let value: String
    var valueIdentifier: String? = nil

    var body: some View {
        HStack {
            Text(title)
            Spacer()
            resultValue
        }
    }

    @ViewBuilder
    private var resultValue: some View {
        if let valueIdentifier {
            valueText.accessibilityIdentifier(valueIdentifier)
        } else {
            valueText
        }
    }

    private var valueText: some View {
        Text(value)
            .foregroundStyle(.secondary)
            .multilineTextAlignment(.trailing)
            .textSelection(.enabled)
    }
}

#Preview {
    BatchMeasurementView()
}

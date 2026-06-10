import SwiftUI

struct DirectMeasurementView: View {
    @State private var symbol: String = "x"
    @State private var quantityType: QuantityType = .dimensionless
    @State private var unit: String = ""

    @State private var dataText: String = "1\n2\n3\n4\n5"
    @State private var instrumentErrorText: String = "0.0"
    @State private var instrumentErrorUnit: String = ""
    @State private var coverageFactorText: String = "2"

    @State private var result: DirectMeasurementResult?
    @State private var errorText: String?

    var body: some View {
        NavigationStack {
            Form {
                Section("输入") {
                    TextField("符号（例如 x）", text: $symbol)
                        .textInputAutocapitalization(.never)
                        .accessibilityIdentifier("direct.symbol")

                    Picker("量纲", selection: $quantityType) {
                        ForEach(QuantityType.allCases) { qt in
                            Text(qt.rawValue).tag(qt)
                        }
                    }
                    .onChange(of: quantityType) { newValue in
                        let first = newValue.units.first ?? ""
                        unit = first
                        instrumentErrorUnit = first
                    }

                    Picker("单位", selection: $unit) {
                        ForEach(quantityType.units, id: \.self) { u in
                            Text(u.isEmpty ? "无" : u).tag(u)
                        }
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        Text("数据（可用空格/逗号/换行分隔）")
                        TextEditor(text: $dataText)
                            .frame(minHeight: 120)
                            .font(.system(.body, design: .monospaced))
                            .accessibilityIdentifier("direct.data")
                    }

                    HStack {
                        TextField("仪器误差", text: $instrumentErrorText)
                            .keyboardType(.decimalPad)
                            .accessibilityIdentifier("direct.instrumentError")
                        Picker("", selection: $instrumentErrorUnit) {
                            ForEach(quantityType.units, id: \.self) { u in
                                Text(u.isEmpty ? "无" : u).tag(u)
                            }
                        }
                        .labelsHidden()
                        .frame(maxWidth: 140)
                    }

                    TextField("覆盖因子 k", text: $coverageFactorText)
                        .keyboardType(.decimalPad)
                        .accessibilityIdentifier("direct.k")

                    Button("计算") {
                        calculate()
                    }
                    .accessibilityIdentifier("direct.compute")
                }

                if let errorText {
                    Section("错误") {
                        Text(errorText)
                            .foregroundStyle(.red)
                            .accessibilityIdentifier("direct.error")
                    }
                }

                if let result {
                    Section("结果") {
                        ResultRow(title: "n", value: "\(result.dataCount)")
                        ResultRow(title: "均值", value: NumberFormat.string(result.mean), unit: result.unit, valueIdentifier: "direct.mean")
                        ResultRow(title: "样本标准差 s", value: NumberFormat.string(result.standardDeviation), unit: result.unit)
                        ResultRow(title: "A 类 uA", value: NumberFormat.string(result.typeA), unit: result.unit)
                        ResultRow(title: "B 类 uB", value: NumberFormat.string(result.typeB), unit: result.unit)
                        ResultRow(title: "合成标准不确定度 uc", value: NumberFormat.string(result.combinedStandardUncertainty), unit: result.unit, valueIdentifier: "direct.uc")
                        ResultRow(title: "扩展不确定度 U", value: NumberFormat.string(result.expandedUncertainty), unit: result.unit)
                        ResultRow(title: "相对扩展不确定度", value: NumberFormat.percent(result.relativeExpandedUncertainty))
                    }
                }
            }
            .navigationTitle("直接测量")
            .onAppear {
                if unit.isEmpty { unit = quantityType.units.first ?? "" }
                if instrumentErrorUnit.isEmpty { instrumentErrorUnit = unit }
            }
        }
    }

    private func calculate() {
        do {
            errorText = nil
            result = try MeasurementMath.direct(
                symbol: symbol,
                quantityType: quantityType,
                displayUnit: unit,
                dataText: dataText,
                instrumentErrorText: instrumentErrorText,
                instrumentErrorUnit: instrumentErrorUnit,
                coverageFactorText: coverageFactorText
            )
        } catch {
            result = nil
            errorText = error.localizedDescription
        }
    }
}

private struct ResultRow: View {
    let title: String
    let value: String
    var unit: String? = nil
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
        Text(unitText)
            .foregroundStyle(.secondary)
            .multilineTextAlignment(.trailing)
            .textSelection(.enabled)
    }

    private var unitText: String {
        guard let unit, !unit.isEmpty else { return value }
        return value + " " + unit
    }
}

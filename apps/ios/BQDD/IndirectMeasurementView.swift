import SwiftUI

struct IndirectMeasurementView: View {
    struct VarRow: Identifiable, Equatable {
        let id: UUID
        var name: String
        var valueText: String
        var uncertaintyText: String
    }

    @State private var symbol: String = "y"
    @State private var formula: String = "L * W"
    @State private var coverageFactorText: String = "2"

    @State private var variables: [VarRow] = [
        VarRow(id: UUID(), name: "L", valueText: "2", uncertaintyText: "0.053851648"),
        VarRow(id: UUID(), name: "W", valueText: "3", uncertaintyText: "0.053851648"),
    ]

    @State private var result: IndirectMeasurementResult?
    @State private var errorText: String?

    var body: some View {
        NavigationStack {
            Form {
                Section("输入") {
                    TextField("符号（例如 y）", text: $symbol)
                        .textInputAutocapitalization(.never)
                        .accessibilityIdentifier("indirect.symbol")

                    TextField("公式（例如 sqrt(x1^2+x2^2) ）", text: $formula)
                        .textInputAutocapitalization(.never)
                        .accessibilityIdentifier("indirect.formula")

                    Button("从公式解析变量") {
                        parseVariables()
                    }
                    .accessibilityIdentifier("indirect.parse")

                    TextField("覆盖因子 k", text: $coverageFactorText)
                        .keyboardType(.decimalPad)
                        .accessibilityIdentifier("indirect.k")
                }

                Section("变量（值与标准不确定度）") {
                    ForEach($variables) { $row in
                        VStack(alignment: .leading, spacing: 8) {
                            TextField("变量名", text: $row.name)
                                .textInputAutocapitalization(.never)
                            HStack {
                                TextField("值", text: $row.valueText)
                                    .keyboardType(.decimalPad)
                                TextField("u", text: $row.uncertaintyText)
                                    .keyboardType(.decimalPad)
                            }
                        }
                    }
                    .onDelete(perform: deleteRows)

                    Button("添加变量") {
                        variables.append(VarRow(id: UUID(), name: "x", valueText: "0", uncertaintyText: "0"))
                    }
                }

                Section {
                    Button("计算") {
                        calculate()
                    }
                    .accessibilityIdentifier("indirect.compute")
                }

                if let errorText {
                    Section("错误") {
                        Text(errorText)
                            .foregroundStyle(.red)
                            .accessibilityIdentifier("indirect.error")
                    }
                }

                if let result {
                    Section("结果") {
                        ResultRow(title: "值", value: NumberFormat.string(result.value), valueIdentifier: "indirect.value")
                        ResultRow(title: "合成标准不确定度 uc", value: NumberFormat.string(result.combinedStandardUncertainty), valueIdentifier: "indirect.uc")
                        ResultRow(title: "扩展不确定度 U", value: NumberFormat.string(result.expandedUncertainty))
                        ResultRow(title: "相对扩展不确定度", value: NumberFormat.percent(result.relativeExpandedUncertainty))
                    }
                }
            }
            .navigationTitle("间接测量")
            .toolbar {
                EditButton()
            }
        }
    }

    private func parseVariables() {
        let symbols = MeasurementMath.extractSymbols(formula: formula)
        guard !symbols.isEmpty else { return }
        var next: [VarRow] = []
        for s in symbols {
            if let existing = variables.first(where: { $0.name == s }) {
                next.append(existing)
            } else {
                next.append(VarRow(id: UUID(), name: s, valueText: "0", uncertaintyText: "0"))
            }
        }
        variables = next
    }

    private func deleteRows(at offsets: IndexSet) {
        variables.remove(atOffsets: offsets)
    }

    private func calculate() {
        do {
            errorText = nil
            let vs: [IndirectVariable] = try variables.map { row in
                let name = row.name.trimmingCharacters(in: .whitespacesAndNewlines)
                guard !name.isEmpty else { throw UncertaintyError.missingVariable("变量名为空") }
                guard let value = Double(row.valueText.trimmingCharacters(in: .whitespacesAndNewlines)) else {
                    throw UncertaintyError.invalidNumber(row.valueText)
                }
                guard let u = Double(row.uncertaintyText.trimmingCharacters(in: .whitespacesAndNewlines)) else {
                    throw UncertaintyError.invalidNumber(row.uncertaintyText)
                }
                return IndirectVariable(id: row.id, name: name, value: value, uncertainty: u)
            }
            result = try MeasurementMath.indirect(
                symbol: symbol,
                formula: formula,
                variables: vs,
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

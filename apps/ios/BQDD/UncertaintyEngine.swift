import Foundation

enum QuantityType: String, CaseIterable, Identifiable {
    case dimensionless = "无量纲"
    case length = "长度"
    case mass = "质量"
    case time = "时间"
    case current = "电流"
    case voltage = "电压"
    case angle = "角度"
    case temperature = "温度"

    var id: String { rawValue }

    var units: [String] {
        switch self {
        case .dimensionless: [""]
        case .length: ["nm", "µm", "mm", "cm", "dm", "m", "km"]
        case .mass: ["µg", "mg", "g", "kg"]
        case .time: ["µs", "ms", "s", "min", "h"]
        case .current: ["µA", "mA", "A"]
        case .voltage: ["µV", "mV", "V", "kV"]
        case .angle: ["rad", "deg"]
        case .temperature: ["°C", "K"]
        }
    }
}

struct DirectMeasurementResult: Equatable {
    let symbol: String
    let quantityType: QuantityType
    let unit: String
    let dataCount: Int
    let mean: Double
    let standardDeviation: Double
    let typeA: Double
    let typeB: Double
    let combinedStandardUncertainty: Double
    let expandedUncertainty: Double
    let relativeExpandedUncertainty: Double
    let dataSeries: [Double]
}

struct IndirectVariable: Identifiable, Equatable {
    let id: UUID
    var name: String
    var value: Double
    var uncertainty: Double
}

struct IndirectMeasurementResult: Equatable {
    let symbol: String
    let formula: String
    let value: Double
    let combinedStandardUncertainty: Double
    let expandedUncertainty: Double
    let relativeExpandedUncertainty: Double
}

struct RegressionResult: Equatable {
    let slope: Double
    let intercept: Double
    let r2: Double
}

struct BatchRowResult: Identifiable, Equatable {
    let id = UUID()
    let rowIndex: Int
    let value: Double?
    let error: String?
}

struct BatchCalculationResult: Equatable {
    let rows: [BatchRowResult]
    let validCount: Int
    let mean: Double
    let standardDeviation: Double
    let typeA: Double
}

enum UncertaintyError: LocalizedError {
    case emptySymbol
    case noData
    case invalidNumber(String)
    case invalidFormula(String)
    case missingVariable(String)

    var errorDescription: String? {
        switch self {
        case .emptySymbol: "符号不能为空"
        case .noData: "没有有效数据"
        case .invalidNumber(let s): "无效数字: \(s)"
        case .invalidFormula(let s): "公式错误: \(s)"
        case .missingVariable(let s): "缺少变量: \(s)"
        }
    }
}

enum MeasurementMath {
    static func parseNumbers(from text: String) -> [Double] {
        let separators = CharacterSet.whitespacesAndNewlines.union(.punctuationCharacters)
        return text
            .components(separatedBy: separators)
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
            .compactMap { Double($0) }
    }

    static func convertUnit(value: Double, from: String, to: String, quantityType: QuantityType) -> Double {
        if from == to { return value }
        switch quantityType {
        case .temperature:
            let baseK: Double
            switch from {
            case "°C": baseK = value + 273.15
            case "K": baseK = value
            default: baseK = value
            }
            switch to {
            case "°C": return baseK - 273.15
            case "K": return baseK
            default: return baseK
            }
        default:
            guard let fromFactor = factor(for: quantityType, unit: from),
                  let toFactor = factor(for: quantityType, unit: to) else { return value }
            return value * fromFactor / toFactor
        }
    }

    static func direct(
        symbol: String,
        quantityType: QuantityType,
        displayUnit: String,
        dataText: String,
        instrumentErrorText: String,
        instrumentErrorUnit: String,
        coverageFactorText: String
    ) throws -> DirectMeasurementResult {
        let trimmedSymbol = symbol.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedSymbol.isEmpty else { throw UncertaintyError.emptySymbol }

        let rawValues = parseNumbers(from: dataText)
        guard !rawValues.isEmpty else { throw UncertaintyError.noData }

        let normalizedValues = rawValues.map { convertUnit(value: $0, from: displayUnit, to: displayUnit, quantityType: quantityType) }
        let mean = normalizedValues.reduce(0.0, +) / Double(normalizedValues.count)
        let sd: Double = {
            guard normalizedValues.count > 1 else { return 0.0 }
            let sq = normalizedValues.reduce(0.0) { $0 + ($1 - mean) * ($1 - mean) }
            return (sq / Double(normalizedValues.count - 1)).squareRoot()
        }()

        let instrumentError = Double(instrumentErrorText.trimmingCharacters(in: .whitespacesAndNewlines)) ?? 0.0
        let convertedError = convertUnit(
            value: instrumentError,
            from: instrumentErrorUnit,
            to: displayUnit,
            quantityType: quantityType
        )

        let uA = normalizedValues.count > 1 ? sd / Double(normalizedValues.count).squareRoot() : 0.0
        let uB = convertedError / 3.0.squareRoot()
        let uc = (uA * uA + uB * uB).squareRoot()

        let k = Double(coverageFactorText.trimmingCharacters(in: .whitespacesAndNewlines)) ?? 2.0
        let U = k * uc
        let relU = mean == 0.0 ? 0.0 : abs(U / mean)

        return DirectMeasurementResult(
            symbol: trimmedSymbol,
            quantityType: quantityType,
            unit: displayUnit,
            dataCount: normalizedValues.count,
            mean: mean,
            standardDeviation: sd,
            typeA: uA,
            typeB: uB,
            combinedStandardUncertainty: uc,
            expandedUncertainty: U,
            relativeExpandedUncertainty: relU,
            dataSeries: normalizedValues
        )
    }

    static func extractSymbols(formula: String) -> [String] {
        let reserved: Set<String> = [
            "sin", "cos", "tan", "asin", "acos", "atan",
            "sind", "cosd", "tand", "asind", "acosd", "atand",
            "sinh", "cosh", "tanh",
            "sqrt", "cbrt", "abs", "log", "log10", "ln",
            "exp", "floor", "ceil", "round",
            "pi", "e", "min", "max", "deg2rad", "rad2deg"
        ]
        let regex = try? NSRegularExpression(pattern: "[A-Za-z_][A-Za-z0-9_]*")
        let range = NSRange(formula.startIndex..<formula.endIndex, in: formula)
        let matches = regex?.matches(in: formula, range: range) ?? []
        var seen = Set<String>()
        var out: [String] = []
        for m in matches {
            guard let r = Range(m.range, in: formula) else { continue }
            let s = String(formula[r])
            if reserved.contains(s) { continue }
            if seen.insert(s).inserted { out.append(s) }
        }
        return out
    }

    static func indirect(
        symbol: String,
        formula: String,
        variables: [IndirectVariable],
        coverageFactorText: String
    ) throws -> IndirectMeasurementResult {
        let trimmedSymbol = symbol.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedSymbol.isEmpty else { throw UncertaintyError.emptySymbol }
        let trimmedFormula = formula.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmedFormula.isEmpty else { throw UncertaintyError.invalidFormula("公式为空") }

        let parser = try ExpressionParser(expression: trimmedFormula)
        var scope: [String: Double] = ["pi": Double.pi, "e": exp(1.0)]
        for v in variables {
            scope[v.name] = v.value
        }

        let value = try parser.evaluate(scope)

        var sum = 0.0
        for v in variables {
            let base = v.value
            let h = max(abs(base) * 1e-4, 1e-6)
            var plus = scope
            var minus = scope
            plus[v.name] = base + h
            minus[v.name] = base - h
            let deriv = (try parser.evaluate(plus) - parser.evaluate(minus)) / (2.0 * h)
            sum += (deriv * v.uncertainty) * (deriv * v.uncertainty)
        }

        let uc = sum.squareRoot()
        let k = Double(coverageFactorText.trimmingCharacters(in: .whitespacesAndNewlines)) ?? 2.0
        let U = k * uc
        let relU = value == 0.0 ? 0.0 : abs(U / value)

        return IndirectMeasurementResult(
            symbol: trimmedSymbol,
            formula: trimmedFormula,
            value: value,
            combinedStandardUncertainty: uc,
            expandedUncertainty: U,
            relativeExpandedUncertainty: relU
        )
    }

    static func batch(
        formula: String,
        variables: [String],
        constants: [String: Double],
        rows: [[String: Double?]]
    ) -> BatchCalculationResult {
        var rowResults: [BatchRowResult] = []
        var validValues: [Double] = []

        for (index, row) in rows.enumerated() {
            let missing = variables.filter { (row[$0] ?? nil) == nil }
            if !missing.isEmpty {
                rowResults.append(BatchRowResult(rowIndex: index + 1, value: nil, error: "缺少变量: \(missing.joined(separator: ", "))"))
                continue
            }

            do {
                let parser = try ExpressionParser(expression: formula)
                var scope = constants
                for variable in variables {
                    if let value = row[variable] ?? nil {
                        scope[variable] = value
                    }
                }
                let value = try parser.evaluate(scope)
                validValues.append(value)
                rowResults.append(BatchRowResult(rowIndex: index + 1, value: value, error: nil))
            } catch {
                rowResults.append(BatchRowResult(rowIndex: index + 1, value: nil, error: error.localizedDescription))
            }
        }

        let mean = validValues.isEmpty ? 0.0 : validValues.reduce(0.0, +) / Double(validValues.count)
        let sd: Double = {
            guard validValues.count > 1 else { return 0.0 }
            let sq = validValues.reduce(0.0) { $0 + ($1 - mean) * ($1 - mean) }
            return (sq / Double(validValues.count - 1)).squareRoot()
        }()

        return BatchCalculationResult(
            rows: rowResults,
            validCount: validValues.count,
            mean: mean,
            standardDeviation: sd,
            typeA: validValues.isEmpty ? 0.0 : sd / Double(validValues.count).squareRoot()
        )
    }

    static func regression(xValues: [Double], yValues: [Double]) -> RegressionResult? {
        let pairs = zip(xValues, yValues).filter { $0.0.isFinite && $0.1.isFinite }
        guard pairs.count >= 2 else { return nil }

        let n = Double(pairs.count)
        let sumX = pairs.reduce(0.0) { $0 + $1.0 }
        let sumY = pairs.reduce(0.0) { $0 + $1.1 }
        let sumXY = pairs.reduce(0.0) { $0 + $1.0 * $1.1 }
        let sumX2 = pairs.reduce(0.0) { $0 + $1.0 * $1.0 }
        let denominator = n * sumX2 - sumX * sumX
        guard denominator != 0 else { return nil }

        let slope = (n * sumXY - sumX * sumY) / denominator
        let intercept = (sumY - slope * sumX) / n
        let meanY = sumY / n
        let ssTotal = pairs.reduce(0.0) { $0 + ($1.1 - meanY) * ($1.1 - meanY) }
        let ssResidual = pairs.reduce(0.0) { total, pair in
            let predicted = slope * pair.0 + intercept
            return total + (pair.1 - predicted) * (pair.1 - predicted)
        }
        let r2 = ssTotal == 0.0 ? 1.0 : 1.0 - (ssResidual / ssTotal)

        return RegressionResult(slope: slope, intercept: intercept, r2: r2)
    }

    private static func factor(for quantityType: QuantityType, unit: String) -> Double? {
        switch quantityType {
        case .length:
            return ["nm": 1e-9, "µm": 1e-6, "mm": 1e-3, "cm": 1e-2, "dm": 1e-1, "m": 1.0, "km": 1e3][unit]
        case .mass:
            return ["µg": 1e-9, "mg": 1e-6, "g": 1e-3, "kg": 1.0][unit]
        case .time:
            return ["µs": 1e-6, "ms": 1e-3, "s": 1.0, "min": 60.0, "h": 3600.0][unit]
        case .current:
            return ["µA": 1e-6, "mA": 1e-3, "A": 1.0][unit]
        case .voltage:
            return ["µV": 1e-6, "mV": 1e-3, "V": 1.0, "kV": 1e3][unit]
        case .angle:
            return ["rad": 1.0, "deg": Double.pi / 180.0][unit]
        case .dimensionless:
            return ["": 1.0][unit]
        case .temperature:
            return nil
        }
    }
}

struct ExpressionParser {
    enum Token: Equatable {
        case number(Double)
        case identifier(String)
        case function(String, Int)
        case op(String)
        case lparen
        case rparen
        case comma
    }

    enum ParseError: LocalizedError {
        case message(String)
        var errorDescription: String? {
            switch self {
            case .message(let s): s
            }
        }
    }

    private let rpn: [Token]

    init(expression: String) throws {
        let tokens = try Self.tokenize(expression)
        self.rpn = try Self.toRPN(tokens)
    }

    func evaluate(_ context: [String: Double]) throws -> Double {
        var stack: [Double] = []

        for t in rpn {
            switch t {
            case .number(let d):
                stack.append(d)
            case .identifier(let s):
                guard let v = context[s] else { throw ParseError.message("未知变量: \(s)") }
                stack.append(v)
            case .function(let name, let arity):
                guard stack.count >= arity else { throw ParseError.message("缺少函数参数: \(name)") }
                let start = stack.count - arity
                let args = Array(stack[start...])
                stack.removeSubrange(start...)
                stack.append(try Self.applyFunction(name: name, args: args))
            case .op(let op):
                if op == "u-" {
                    guard let a = stack.popLast() else { throw ParseError.message("缺少操作数") }
                    stack.append(-a)
                } else {
                    guard let b = stack.popLast(), let a = stack.popLast() else { throw ParseError.message("缺少操作数") }
                    stack.append(try Self.applyBinary(op: op, a: a, b: b))
                }
            case .lparen, .rparen, .comma:
                throw ParseError.message("表达式解析失败")
            }
        }

        if stack.count == 1, let v = stack.first, v.isFinite { return v }
        throw ParseError.message("表达式无法求值")
    }

    private static func tokenize(_ s: String) throws -> [Token] {
        var out: [Token] = []
        var i = s.startIndex
        func peek() -> Character? { i < s.endIndex ? s[i] : nil }
        func advance() { i = s.index(after: i) }

        while let c = peek() {
            if c.isWhitespace { advance(); continue }
            if c.isNumber || c == "." {
                var j = i
                var hasDot = false
                while j < s.endIndex {
                    let ch = s[j]
                    if ch.isNumber { j = s.index(after: j); continue }
                    if ch == ".", !hasDot { hasDot = true; j = s.index(after: j); continue }
                    if ch == "e" || ch == "E" {
                        j = s.index(after: j)
                        if j < s.endIndex, (s[j] == "+" || s[j] == "-") { j = s.index(after: j) }
                        continue
                    }
                    break
                }
                let raw = String(s[i..<j])
                guard let d = Double(raw) else { throw ParseError.message("无效数字: \(raw)") }
                out.append(.number(d))
                i = j
                continue
            }
            if c.isLetter || c == "_" {
                var j = i
                while j < s.endIndex {
                    let ch = s[j]
                    if ch.isLetter || ch.isNumber || ch == "_" {
                        j = s.index(after: j)
                    } else {
                        break
                    }
                }
                let name = String(s[i..<j])
                out.append(.identifier(name))
                i = j
                continue
            }

            switch c {
            case "+", "-", "*", "/", "^":
                out.append(.op(String(c)))
                advance()
            case "(":
                out.append(.lparen); advance()
            case ")":
                out.append(.rparen); advance()
            case ",":
                out.append(.comma); advance()
            default:
                throw ParseError.message("不支持的字符: \(c)")
            }
        }
        return out
    }

    private static func toRPN(_ tokens: [Token]) throws -> [Token] {
        var output: [Token] = []
        var ops: [Token] = []
        var functionArgCounts: [Int] = []

        func precedence(_ op: String) -> Int {
            switch op {
            case "u-": 4
            case "^": 3
            case "*", "/": 2
            case "+", "-": 1
            default: 0
            }
        }

        func isRightAssociative(_ op: String) -> Bool {
            op == "^" || op == "u-"
        }

        var prev: Token? = nil
        var i = 0
        while i < tokens.count {
            let t = tokens[i]
            switch t {
            case .number:
                output.append(t)
            case .identifier(let name):
                let isFunc = (i + 1 < tokens.count && tokens[i + 1] == .lparen && isFunction(name))
                if isFunc {
                    ops.append(.identifier(name))
                    functionArgCounts.append(0)
                } else {
                    output.append(.identifier(name))
                }
            case .op(let o0):
                let isUnary = (o0 == "-") && (prev == nil || prev == .lparen || prev == .comma || (prev != nil && {
                    if case .op = prev! { return true }
                    return false
                }()))
                let op = isUnary ? "u-" : o0
                while let last = ops.last {
                    if case .op(let o2) = last {
                        if (isRightAssociative(op) && precedence(op) < precedence(o2)) ||
                            (!isRightAssociative(op) && precedence(op) <= precedence(o2)) {
                            _ = ops.popLast()
                            output.append(.op(o2))
                            continue
                        }
                    }
                    break
                }
                ops.append(.op(op))
            case .lparen:
                ops.append(.lparen)
            case .comma:
                while let last = ops.last, last != .lparen {
                    _ = ops.popLast()
                    output.append(last)
                }
                guard !functionArgCounts.isEmpty else { throw ParseError.message("参数分隔符位置错误") }
                functionArgCounts[functionArgCounts.count - 1] += 1
            case .rparen:
                while let last = ops.last, last != .lparen {
                    _ = ops.popLast()
                    output.append(last)
                }
                guard ops.last == .lparen else { throw ParseError.message("括号不匹配") }
                _ = ops.popLast()
                if let last = ops.last, case .identifier(let fname) = last, isFunction(fname) {
                    _ = ops.popLast()
                    let argc = (functionArgCounts.popLast() ?? 0) + 1
                    output.append(.function(fname, argc))
                }
            case .function:
                throw ParseError.message("内部错误")
            }
            prev = t
            i += 1
        }

        while let last = ops.popLast() {
            if last == .lparen || last == .rparen { throw ParseError.message("括号不匹配") }
            if case .identifier(let fname) = last, isFunction(fname) {
                let argc = (functionArgCounts.popLast() ?? 0) + 1
                output.append(.function(fname, argc))
                continue
            }
            output.append(last)
        }

        return output
    }

    private static func isFunction(_ name: String) -> Bool {
        [
            "sin", "cos", "tan", "asin", "acos", "atan",
            "sind", "cosd", "tand", "asind", "acosd", "atand",
            "sinh", "cosh", "tanh",
            "sqrt", "cbrt", "abs", "ln", "log", "log10",
            "exp", "floor", "ceil", "round",
            "min", "max", "deg2rad", "rad2deg"
        ].contains(name)
    }

    private static func applyBinary(op: String, a: Double, b: Double) throws -> Double {
        switch op {
        case "+": a + b
        case "-": a - b
        case "*": a * b
        case "/": a / b
        case "^": pow(a, b)
        default: throw ParseError.message("未知操作符: \(op)")
        }
    }

    private static func applyFunction(name: String, args: [Double]) throws -> Double {
        switch name {
        case "sin": return sin(args[0])
        case "cos": return cos(args[0])
        case "tan": return tan(args[0])
        case "asin": return asin(args[0])
        case "acos": return acos(args[0])
        case "atan": return atan(args[0])
        case "sind": return sin(args[0] * Double.pi / 180.0)
        case "cosd": return cos(args[0] * Double.pi / 180.0)
        case "tand": return tan(args[0] * Double.pi / 180.0)
        case "asind": return asin(args[0]) * 180.0 / Double.pi
        case "acosd": return acos(args[0]) * 180.0 / Double.pi
        case "atand": return atan(args[0]) * 180.0 / Double.pi
        case "sinh": return sinh(args[0])
        case "cosh": return cosh(args[0])
        case "tanh": return tanh(args[0])
        case "sqrt": return args[0].squareRoot()
        case "cbrt": return cbrt(args[0])
        case "abs": return abs(args[0])
        case "ln": return log(args[0])
        case "log": return log(args[0])
        case "log10": return log10(args[0])
        case "exp": return exp(args[0])
        case "floor": return floor(args[0])
        case "ceil": return ceil(args[0])
        case "round": return args[0].rounded()
        case "min": return min(args[0], args[1])
        case "max": return max(args[0], args[1])
        case "deg2rad": return args[0] * Double.pi / 180.0
        case "rad2deg": return args[0] * 180.0 / Double.pi
        default: throw ParseError.message("未知函数: \(name)")
        }
    }
}

enum NumberFormat {
    static let formatter: NumberFormatter = {
        let f = NumberFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.numberStyle = .decimal
        f.maximumFractionDigits = 12
        f.minimumFractionDigits = 0
        f.usesGroupingSeparator = false
        return f
    }()

    static func string(_ value: Double) -> String {
        formatter.string(from: NSNumber(value: value)) ?? "\(value)"
    }

    static func percent(_ value: Double) -> String {
        string(value * 100.0) + "%"
    }
}

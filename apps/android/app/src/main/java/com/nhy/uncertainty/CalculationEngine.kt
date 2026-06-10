package com.nhy.uncertainty

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import net.objecthunter.exp4j.ExpressionBuilder

private val reservedNames = setOf(
    "sin", "cos", "tan", "asin", "acos", "atan",
    "sinh", "cosh", "tanh",
    "sqrt", "cbrt", "abs", "log", "log10", "log2", "ln",
    "exp", "floor", "ceil", "signum", "round",
    "pi", "e", "min", "max"
)

object MeasurementMath {
    fun convertUnit(
        value: Double,
        fromUnit: String,
        toUnit: String,
        quantityType: QuantityType,
    ): Double {
        if (fromUnit == toUnit) return value
        return when (quantityType) {
            QuantityType.TEMPERATURE -> {
                val base = when (fromUnit) {
                    "°C" -> value + 273.15
                    "K" -> value
                    else -> value
                }
                when (toUnit) {
                    "°C" -> base - 273.15
                    "K" -> base
                    else -> base
                }
            }

            else -> {
                val fromFactor = factorFor(quantityType, fromUnit) ?: return value
                val toFactor = factorFor(quantityType, toUnit) ?: return value
                value * fromFactor / toFactor
            }
        }
    }

    fun presetFor(instrumentType: InstrumentType, quantityType: QuantityType): InstrumentPreset? =
        when (instrumentType) {
            InstrumentType.CUSTOM -> null
            InstrumentType.RULER -> InstrumentPreset(0.5, "mm")
            InstrumentType.VERNIER -> InstrumentPreset(0.02, "mm")
            InstrumentType.MICROMETER -> InstrumentPreset(0.001, "mm")
            InstrumentType.SCALE -> InstrumentPreset(0.1, "g")
            InstrumentType.STOPWATCH -> InstrumentPreset(0.1, "s")
            InstrumentType.MULTIMETER -> {
                if (quantityType == QuantityType.VOLTAGE) InstrumentPreset(0.01, "V")
                else InstrumentPreset(0.01, "mA")
            }
            InstrumentType.THERMOMETER -> InstrumentPreset(0.5, "°C")
            InstrumentType.PROTRACTOR -> InstrumentPreset(1.0, "deg")
        }

    fun extractSymbols(formula: String): List<String> =
        Regex("[A-Za-z_][A-Za-z0-9_]*")
            .findAll(formula)
            .map { it.value }
            .filterNot { it in reservedNames }
            .distinct()
            .toList()

    fun evaluateFormula(formula: String, context: Map<String, Double>): Double {
        val expression = ExpressionBuilder(formula)
            .variables(context.keys)
            .build()
        context.forEach { (name, value) ->
            expression.setVariable(name, value)
        }
        return expression.evaluate()
    }

    fun calculateDirect(input: DirectMeasurementInput): DirectMeasurementResult? {
        val symbol = input.symbol.trim()
        if (symbol.isBlank()) return null

        val parsedPoints = input.dataPoints.mapNotNull { point ->
            val numericValue = point.value.toDoubleOrNull() ?: return@mapNotNull null
            point.unit to numericValue
        }
        if (parsedPoints.isEmpty()) return null

        val displayUnit = parsedPoints.first().first
        val normalizedValues = parsedPoints.map { (unit, value) ->
            convertUnit(value, unit, displayUnit, input.quantityType)
        }

        val mean = normalizedValues.average()
        val standardDeviation = if (normalizedValues.size > 1) {
            val squared = normalizedValues.sumOf { (it - mean).pow(2.0) }
            sqrt(squared / (normalizedValues.size - 1))
        } else {
            0.0
        }

        val instrumentError = input.instrumentError.toDoubleOrNull() ?: 0.0
        val convertedError = convertUnit(
            value = instrumentError,
            fromUnit = input.instrumentErrorUnit,
            toUnit = displayUnit,
            quantityType = input.quantityType,
        )
        val typeA = if (normalizedValues.size > 1) {
            standardDeviation / sqrt(normalizedValues.size.toDouble())
        } else {
            0.0
        }
        val typeB = convertedError / sqrt(3.0)
        val uncertainty = sqrt(typeA.pow(2.0) + typeB.pow(2.0))
        val coverageFactor = input.coverageFactor.toDoubleOrNull() ?: 2.0
        val expandedUncertainty = coverageFactor * uncertainty
        val relative = if (mean == 0.0) 0.0 else abs(uncertainty / mean)
        val relativeExpanded = if (mean == 0.0) 0.0 else abs(expandedUncertainty / mean)

        return DirectMeasurementResult(
            symbol = symbol,
            quantityType = input.quantityType,
            dataCount = normalizedValues.size,
            mean = mean,
            standardDeviation = standardDeviation,
            typeAUncertainty = typeA,
            typeBUncertainty = typeB,
            uncertainty = uncertainty,
            relativeUncertainty = relative,
            unit = displayUnit,
            dataSeries = normalizedValues,
            coverageFactor = coverageFactor,
            expandedUncertainty = expandedUncertainty,
            relativeExpandedUncertainty = relativeExpanded,
        )
    }

    fun calculateIndirect(
        input: IndirectMeasurementInput,
        directResults: List<DirectMeasurementResult>,
    ): IndirectMeasurementResult? {
        val symbol = input.symbol.trim()
        val formula = input.formula.trim()
        if (symbol.isBlank() || formula.isBlank()) return null

        val scope = directResults.associate { it.symbol to it.mean }
        val value = evaluateFormula(formula, scope)
        var uncertaintySquareSum = 0.0

        directResults.forEach { measurement ->
            val h = maxOf(abs(measurement.mean) * 1e-4, 1e-6)
            val plusScope = scope.toMutableMap().apply { this[measurement.symbol] = measurement.mean + h }
            val minusScope = scope.toMutableMap().apply { this[measurement.symbol] = measurement.mean - h }
            val derivative = (evaluateFormula(formula, plusScope) - evaluateFormula(formula, minusScope)) / (2 * h)
            uncertaintySquareSum += (derivative * measurement.uncertainty).pow(2.0)
        }

        val uncertainty = sqrt(uncertaintySquareSum)
        val coverageFactor = input.coverageFactor.toDoubleOrNull() ?: 2.0
        val expandedUncertainty = coverageFactor * uncertainty
        val relative = if (value == 0.0) 0.0 else abs(uncertainty / value)
        val relativeExpanded = if (value == 0.0) 0.0 else abs(expandedUncertainty / value)

        return IndirectMeasurementResult(
            symbol = symbol,
            formula = formula,
            value = value,
            uncertainty = uncertainty,
            relativeUncertainty = relative,
            unit = input.outputUnit,
            coverageFactor = coverageFactor,
            expandedUncertainty = expandedUncertainty,
            relativeExpandedUncertainty = relativeExpanded,
        )
    }

    fun calculateRegression(xValues: List<Double>, yValues: List<Double>): RegressionResult? {
        if (xValues.size < 2 || yValues.size < 2) return null
        val pairs = xValues.zip(yValues)
        if (pairs.size < 2) return null

        val n = pairs.size.toDouble()
        val sumX = pairs.sumOf { it.first }
        val sumY = pairs.sumOf { it.second }
        val sumXY = pairs.sumOf { it.first * it.second }
        val sumX2 = pairs.sumOf { it.first * it.first }
        val denominator = n * sumX2 - sumX * sumX
        if (denominator == 0.0) return null

        val slope = (n * sumXY - sumX * sumY) / denominator
        val intercept = (sumY - slope * sumX) / n
        val meanY = sumY / n
        val ssTotal = pairs.sumOf { (_, y) -> (y - meanY).pow(2.0) }
        val ssResidual = pairs.sumOf { (x, y) ->
            val predicted = slope * x + intercept
            (y - predicted).pow(2.0)
        }
        val r2 = if (ssTotal == 0.0) 1.0 else 1.0 - (ssResidual / ssTotal)

        return RegressionResult(slope, intercept, r2)
    }

    fun calculateBatch(
        formula: String,
        variables: List<String>,
        constants: Map<String, Double>,
        rows: List<Map<String, Double?>>,
    ): BatchCalculationResult {
        val results = mutableListOf<BatchRowResult>()
        val validValues = mutableListOf<Double>()

        rows.forEachIndexed { index, row ->
            val missing = variables.filter { row[it] == null }
            if (missing.isNotEmpty()) {
                results += BatchRowResult(
                    rowIndex = index + 1,
                    value = null,
                    error = "缺少变量: ${missing.joinToString(", ")}",
                )
            } else {
                runCatching {
                    val context = buildMap {
                        putAll(constants)
                        row.forEach { (key, value) ->
                            put(key, value ?: error("变量 ${key} 缺失"))
                        }
                    }
                    evaluateFormula(formula, context)
                }.onSuccess { value ->
                    if (value.isFinite()) {
                        validValues += value
                        results += BatchRowResult(index + 1, value, null)
                    } else {
                        results += BatchRowResult(index + 1, null, "计算结果无效")
                    }
                }.onFailure { error ->
                    results += BatchRowResult(index + 1, null, "计算错误: ${error.message}")
                }
            }
        }

        val mean = if (validValues.isEmpty()) 0.0 else validValues.average()
        val standardDeviation = if (validValues.size > 1) {
            val squared = validValues.sumOf { (it - mean).pow(2.0) }
            sqrt(squared / (validValues.size - 1))
        } else {
            0.0
        }

        return BatchCalculationResult(
            rows = results,
            validCount = validValues.size,
            mean = mean,
            standardDeviation = standardDeviation,
            uncertaintyA = if (validValues.isNotEmpty()) standardDeviation / sqrt(validValues.size.toDouble()) else 0.0,
        )
    }

    private fun factorFor(quantityType: QuantityType, unit: String): Double? =
        when (quantityType) {
            QuantityType.LENGTH -> mapOf("nm" to 1e-9, "µm" to 1e-6, "mm" to 1e-3, "cm" to 1e-2, "dm" to 1e-1, "m" to 1.0, "km" to 1e3)[unit]
            QuantityType.MASS -> mapOf("µg" to 1e-9, "mg" to 1e-6, "g" to 1e-3, "kg" to 1.0)[unit]
            QuantityType.TIME -> mapOf("µs" to 1e-6, "ms" to 1e-3, "s" to 1.0, "min" to 60.0, "h" to 3600.0)[unit]
            QuantityType.CURRENT -> mapOf("µA" to 1e-6, "mA" to 1e-3, "A" to 1.0)[unit]
            QuantityType.VOLTAGE -> mapOf("µV" to 1e-6, "mV" to 1e-3, "V" to 1.0, "kV" to 1e3)[unit]
            QuantityType.ANGLE -> mapOf("rad" to 1.0, "deg" to Math.PI / 180.0)[unit]
            QuantityType.DIMENSIONLESS -> mapOf("" to 1.0)[unit]
            QuantityType.TEMPERATURE -> null
        }
}

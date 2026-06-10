package com.nhy.uncertainty

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class QuantityType(val label: String, val baseUnit: String, val units: List<String>) {
    LENGTH("长度", "m", listOf("nm", "µm", "mm", "cm", "dm", "m", "km")),
    MASS("质量", "kg", listOf("µg", "mg", "g", "kg")),
    TIME("时间", "s", listOf("µs", "ms", "s", "min", "h")),
    CURRENT("电流", "A", listOf("µA", "mA", "A")),
    VOLTAGE("电压", "V", listOf("µV", "mV", "V", "kV")),
    TEMPERATURE("温度", "K", listOf("°C", "K")),
    ANGLE("角度", "rad", listOf("rad", "deg")),
    DIMENSIONLESS("无量纲", "", listOf(""));
}

enum class InstrumentType(val label: String) {
    CUSTOM("自定义"),
    RULER("直尺"),
    VERNIER("游标卡尺"),
    MICROMETER("千分尺"),
    SCALE("电子秤"),
    STOPWATCH("秒表"),
    MULTIMETER("万用表"),
    THERMOMETER("温度计"),
    PROTRACTOR("量角器");
}

data class InstrumentPreset(
    val errorValue: Double,
    val errorUnit: String,
)

class DataPointInput(
    initialValue: String,
    initialUnit: String,
) {
    var value by mutableStateOf(initialValue)
    var unit by mutableStateOf(initialUnit)
}

class DirectMeasurementInput(
    val id: Long,
) {
    var symbol by mutableStateOf("")
    var quantityType by mutableStateOf(QuantityType.LENGTH)
    var instrumentType by mutableStateOf(InstrumentType.CUSTOM)
    var instrumentError by mutableStateOf("0.5")
    var instrumentErrorUnit by mutableStateOf("mm")
    var coverageFactor by mutableStateOf("2")
    val dataPoints = mutableStateListOf(DataPointInput("", "m"))
}

class IndirectMeasurementInput(
    val id: Long,
) {
    var symbol by mutableStateOf("")
    var formula by mutableStateOf("")
    var quantityType by mutableStateOf(QuantityType.LENGTH)
    var outputUnit by mutableStateOf("m")
    var coverageFactor by mutableStateOf("2")
}

class ConstantInput(
    val id: Long,
    initialName: String,
    initialValue: String,
) {
    var name by mutableStateOf(initialName)
    var value by mutableStateOf(initialValue)
}

class VariableRowInput(
    val id: Long,
    symbols: List<String>,
) {
    val values = mutableStateMapOf<String, String>()

    init {
        symbols.forEach { symbol ->
            values[symbol] = ""
        }
    }

    fun syncSymbols(symbols: List<String>) {
        val currentKeys = values.keys.toSet()
        currentKeys.filterNot { it in symbols }.forEach(values::remove)
        symbols.filterNot { it in values }.forEach { values[it] = "" }
    }
}

data class DirectMeasurementResult(
    val symbol: String,
    val quantityType: QuantityType,
    val dataCount: Int,
    val mean: Double,
    val standardDeviation: Double,
    val typeAUncertainty: Double,
    val typeBUncertainty: Double,
    val uncertainty: Double,
    val relativeUncertainty: Double,
    val unit: String,
    val dataSeries: List<Double>,
    val coverageFactor: Double = 2.0,
    val expandedUncertainty: Double = uncertainty * coverageFactor,
    val relativeExpandedUncertainty: Double = relativeUncertainty * coverageFactor,
)

data class IndirectMeasurementResult(
    val symbol: String,
    val formula: String,
    val value: Double,
    val uncertainty: Double,
    val relativeUncertainty: Double,
    val unit: String,
    val coverageFactor: Double = 2.0,
    val expandedUncertainty: Double = uncertainty * coverageFactor,
    val relativeExpandedUncertainty: Double = relativeUncertainty * coverageFactor,
)

data class MeasurementResults(
    val direct: List<DirectMeasurementResult> = emptyList(),
    val indirect: List<IndirectMeasurementResult> = emptyList(),
) {
    val isEmpty: Boolean get() = direct.isEmpty() && indirect.isEmpty()
}

data class RegressionResult(
    val slope: Double,
    val intercept: Double,
    val r2: Double,
)

data class BatchRowResult(
    val rowIndex: Int,
    val value: Double?,
    val error: String?,
)

data class BatchCalculationResult(
    val rows: List<BatchRowResult>,
    val validCount: Int,
    val mean: Double,
    val standardDeviation: Double,
    val uncertaintyA: Double,
)

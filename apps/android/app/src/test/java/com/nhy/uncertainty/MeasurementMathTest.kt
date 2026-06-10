package com.nhy.uncertainty

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeasurementMathTest {
    @Test
    fun directMeasurementCalculation_matchesExpectedStatistics() {
        val input = DirectMeasurementInput(1L).apply {
            symbol = "L"
            quantityType = QuantityType.LENGTH
            instrumentError = "0.5"
            instrumentErrorUnit = "mm"
            coverageFactor = "2"
            dataPoints.clear()
            dataPoints += DataPointInput("10.0", "cm")
            dataPoints += DataPointInput("10.1", "cm")
            dataPoints += DataPointInput("9.9", "cm")
        }

        val result = MeasurementMath.calculateDirect(input)

        assertNotNull(result)
        assertEquals("L", result!!.symbol)
        assertEquals(3, result.dataCount)
        assertEquals(10.0, result.mean, 1e-9)
        assertEquals(0.1, result.standardDeviation, 1e-9)
        assertEquals(0.05773502691896237, result.typeAUncertainty, 1e-9)
        assertEquals(0.02886751345948129, result.typeBUncertainty, 1e-9)
        assertEquals(0.0645497224367901, result.uncertainty, 1e-9)
        assertEquals(0.1290994448735802, result.expandedUncertainty, 1e-9)
        assertEquals(0.012909944487358018, result.relativeExpandedUncertainty, 1e-9)
        assertEquals("cm", result.unit)
    }

    @Test
    fun indirectMeasurementCalculation_propagatesUncertainty() {
        val direct = listOf(
            DirectMeasurementResult(
                symbol = "L",
                quantityType = QuantityType.LENGTH,
                dataCount = 3,
                mean = 2.0,
                standardDeviation = 0.1,
                typeAUncertainty = 0.05,
                typeBUncertainty = 0.02,
                uncertainty = 0.053851648,
                relativeUncertainty = 0.0269,
                unit = "m",
                dataSeries = listOf(1.9, 2.0, 2.1),
            ),
            DirectMeasurementResult(
                symbol = "W",
                quantityType = QuantityType.LENGTH,
                dataCount = 3,
                mean = 3.0,
                standardDeviation = 0.1,
                typeAUncertainty = 0.05,
                typeBUncertainty = 0.02,
                uncertainty = 0.053851648,
                relativeUncertainty = 0.0179,
                unit = "m",
                dataSeries = listOf(2.9, 3.0, 3.1),
            ),
        )
        val input = IndirectMeasurementInput(2L).apply {
            symbol = "A"
            formula = "L*W"
            quantityType = QuantityType.DIMENSIONLESS
            outputUnit = "m²"
            coverageFactor = "2"
        }

        val result = MeasurementMath.calculateIndirect(input, direct)

        assertNotNull(result)
        assertEquals(6.0, result!!.value, 1e-6)
        assertEquals(0.1941648781322378, result.uncertainty, 1e-6)
        assertEquals(0.3883297562644756, result.expandedUncertainty, 1e-6)
        assertEquals(0.06472162604407926, result.relativeExpandedUncertainty, 1e-6)
    }

    @Test
    fun regressionCalculation_returnsReasonableSlopeAndFit() {
        val regression = MeasurementMath.calculateRegression(
            xValues = listOf(1.0, 2.0, 3.0, 4.0),
            yValues = listOf(2.0, 4.1, 5.9, 8.2),
        )

        assertNotNull(regression)
        assertEquals(2.04, regression!!.slope, 0.1)
        assertTrue(regression.r2 > 0.99)
    }

    @Test
    fun batchCalculation_reportsValidAndInvalidRows() {
        val result = MeasurementMath.calculateBatch(
            formula = "a+b+c",
            variables = listOf("a", "b"),
            constants = mapOf("c" to 1.5),
            rows = listOf(
                mapOf("a" to 1.0, "b" to 2.0),
                mapOf("a" to 4.0, "b" to null),
                mapOf("a" to 2.5, "b" to 3.5),
            ),
        )

        assertEquals(3, result.rows.size)
        assertEquals(2, result.validCount)
        assertEquals(null, result.rows[0].error)
        assertEquals(4.5, result.rows[0].value!!, 1e-9)
        assertTrue(result.rows[1].error!!.contains("缺少变量"))
        assertEquals(7.5, result.rows[2].value!!, 1e-9)
        assertEquals(6.0, result.mean, 1e-9)
        assertEquals(2.1213203435596424, result.standardDeviation, 1e-9)
        assertEquals(1.4999999999999998, result.uncertaintyA, 1e-9)
    }
}

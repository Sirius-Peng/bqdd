package com.nhy.uncertainty

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch

class UncertaintyViewModel : ViewModel() {
    val directMeasurements = mutableStateListOf<DirectMeasurementInput>()
    val indirectMeasurements = mutableStateListOf<IndirectMeasurementInput>()
    val constants = mutableStateListOf<ConstantInput>()
    val variableRows = mutableStateListOf<VariableRowInput>()

    var results by mutableStateOf(MeasurementResults())
        private set
    var batchFormula by mutableStateOf("")
    var validatedVariables by mutableStateOf<List<String>>(emptyList())
        private set
    var batchResult by mutableStateOf<BatchCalculationResult?>(null)
        private set
    var xAxisSymbol by mutableStateOf("")
    var yAxisSymbol by mutableStateOf("")
    var useRegression by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
        private set
    var importDialogVisible by mutableStateOf(false)
    val importSelections = mutableStateListOf<String>()

    init {
        addDirectMeasurement()
        addIndirectMeasurement()
    }

    fun consumeMessage() {
        message = null
    }

    fun addDirectMeasurement() {
        val input = DirectMeasurementInput(nextId())
        syncDirectUnits(input)
        directMeasurements += input
    }

    fun removeDirectMeasurement(id: Long) {
        if (directMeasurements.size == 1) return
        directMeasurements.removeAll { it.id == id }
    }

    fun addIndirectMeasurement() {
        val input = IndirectMeasurementInput(nextId())
        syncIndirectUnits(input)
        indirectMeasurements += input
    }

    fun removeIndirectMeasurement(id: Long) {
        if (indirectMeasurements.size == 1) return
        indirectMeasurements.removeAll { it.id == id }
    }

    fun updateDirectQuantity(input: DirectMeasurementInput, quantityType: QuantityType) {
        input.quantityType = quantityType
        syncDirectUnits(input)
        MeasurementMath.presetFor(input.instrumentType, quantityType)?.let {
            input.instrumentError = it.errorValue.toString()
            input.instrumentErrorUnit = normalizeUnit(quantityType, it.errorUnit)
        }
    }

    fun updateInstrument(input: DirectMeasurementInput, instrumentType: InstrumentType) {
        input.instrumentType = instrumentType
        MeasurementMath.presetFor(instrumentType, input.quantityType)?.let {
            input.instrumentError = it.errorValue.toString()
            input.instrumentErrorUnit = normalizeUnit(input.quantityType, it.errorUnit)
        }
    }

    fun addDataPoint(input: DirectMeasurementInput) {
        input.dataPoints += DataPointInput("", input.quantityType.baseUnit)
    }

    fun removeDataPoint(input: DirectMeasurementInput, row: DataPointInput) {
        if (input.dataPoints.size == 1) return
        input.dataPoints.remove(row)
    }

    fun updateIndirectQuantity(input: IndirectMeasurementInput, quantityType: QuantityType) {
        input.quantityType = quantityType
        syncIndirectUnits(input)
    }

    fun addConstant() {
        constants += ConstantInput(nextId(), "", "")
    }

    fun removeConstant(id: Long) {
        constants.removeAll { it.id == id }
        if (validatedVariables.isNotEmpty()) {
            validateBatchFormula()
        }
    }

    fun validateBatchFormula() {
        val formula = batchFormula.trim()
        if (formula.isBlank()) {
            message = "请输入计算公式"
            return
        }

        val constantNames = constants.mapNotNull { it.name.trim().ifBlank { null } }.toSet()
        validatedVariables = MeasurementMath.extractSymbols(formula).filterNot { it in constantNames }
        syncVariableRows()
        if (validatedVariables.isEmpty()) {
            message = "公式已验证，但没有可变变量"
        } else {
            message = "识别到变量：${validatedVariables.joinToString(", ")}"
        }
    }

    fun addVariableRow() {
        variableRows += VariableRowInput(nextId(), validatedVariables)
    }

    fun removeVariableRow(id: Long) {
        if (variableRows.size == 1) return
        variableRows.removeAll { it.id == id }
    }

    fun clearVariableRows() {
        variableRows.clear()
        if (validatedVariables.isNotEmpty()) {
            addVariableRow()
        }
    }

    fun showImportDialog() {
        if (validatedVariables.isEmpty()) {
            message = "请先验证公式"
            return
        }
        val importable = importableVariables()
        if (importable.isEmpty()) {
            message = "没有找到可导入的变量，请先计算结果或填写直接测量数据"
            return
        }
        importSelections.clear()
        importDialogVisible = true
    }

    fun importSelectedVariables() {
        val importable = importableVariables().filterKeys { it in importSelections }
        if (importable.isEmpty()) {
            importDialogVisible = false
            return
        }

        variableRows.clear()
        val rowCount = importable.values.maxOf { it.size }
        repeat(rowCount) {
            addVariableRow()
        }
        variableRows.forEachIndexed { index, row ->
            importable.forEach { (symbol, values) ->
                row.values[symbol] = values.getOrNull(index)?.toString().orEmpty()
            }
        }
        importDialogVisible = false
    }

    fun calculateResults() {
        val direct = directMeasurements.mapNotNull { input ->
            runCatching { MeasurementMath.calculateDirect(input) }
                .onFailure { message = "${input.symbol.ifBlank { "直接测量量" }} 计算失败：${it.message}" }
                .getOrNull()
        }

        val indirect = indirectMeasurements.mapNotNull { input ->
            runCatching { MeasurementMath.calculateIndirect(input, direct) }
                .onFailure { message = "${input.symbol.ifBlank { "间接测量量" }} 计算失败：${it.message}" }
                .getOrNull()
        }

        results = MeasurementResults(direct = direct, indirect = indirect)
        val symbols = availablePlotSymbols()
        if (xAxisSymbol !in symbols) xAxisSymbol = symbols.firstOrNull().orEmpty()
        if (yAxisSymbol !in symbols) yAxisSymbol = symbols.getOrNull(1) ?: symbols.firstOrNull().orEmpty()
    }

    fun calculateBatch() {
        val formula = batchFormula.trim()
        if (formula.isBlank()) {
            message = "请先输入并验证公式"
            return
        }
        if (validatedVariables.isEmpty()) {
            message = "没有变量可计算"
            return
        }

        val constantMap = buildMap<String, Double> {
            constants.forEach { constant ->
                val name = constant.name.trim()
                val value = constant.value.toDoubleOrNull()
                if (name.isNotBlank() && value != null) {
                    put(name, value)
                }
            }
        }

        val rows = variableRows.mapNotNull { row ->
            val mapped = validatedVariables.associateWith { symbol ->
                row.values[symbol]?.toDoubleOrNull()
            }
            if (mapped.values.any { it != null }) mapped else null
        }

        if (rows.isEmpty()) {
            message = "没有有效的数据行"
            return
        }

        batchResult = MeasurementMath.calculateBatch(
            formula = formula,
            variables = validatedVariables,
            constants = constantMap,
            rows = rows,
        )
    }

    fun availablePlotSymbols(): List<String> =
        buildList {
            results.direct.mapTo(this) { it.symbol }
            results.indirect.mapTo(this) { it.symbol }
            if (isEmpty()) {
                directMeasurements.mapNotNullTo(this) { it.symbol.trim().ifBlank { null } }
                indirectMeasurements.mapNotNullTo(this) { it.symbol.trim().ifBlank { null } }
            }
        }.distinct()

    fun seriesForSymbol(symbol: String): List<Double> {
        results.direct.firstOrNull { it.symbol == symbol }?.let { return it.dataSeries }
        results.indirect.firstOrNull { it.symbol == symbol }?.let { return listOf(it.value) }
        directMeasurements.firstOrNull { it.symbol.trim() == symbol }?.let { draft ->
            return MeasurementMath.calculateDirect(draft)?.dataSeries ?: emptyList()
        }
        return emptyList()
    }

    fun buildResultText(): String {
        if (results.isEmpty) return "暂无结果"
        return buildString {
            appendLine("科学测量数据处理结果")
            appendLine()
            results.direct.forEach { measurement ->
                appendLine("${measurement.symbol}（直接测量量）")
                appendLine("  平均值: ${formatDouble(measurement.mean)} ${measurement.unit}")
                appendLine("  合成标准不确定度 uc: ${formatDouble(measurement.uncertainty)} ${measurement.unit}")
                appendLine("  扩展不确定度 U(k=${formatDouble(measurement.coverageFactor)}): ±${formatDouble(measurement.expandedUncertainty)} ${measurement.unit}")
                appendLine("  相对扩展不确定度: ${formatPercent(measurement.relativeExpandedUncertainty)}")
                appendLine("  测量次数: ${measurement.dataCount}")
                appendLine("  标准差: ${formatDouble(measurement.standardDeviation)} ${measurement.unit}")
                appendLine("  A类不确定度: ${formatDouble(measurement.typeAUncertainty)} ${measurement.unit}")
                appendLine("  B类不确定度: ${formatDouble(measurement.typeBUncertainty)} ${measurement.unit}")
                appendLine()
            }
            results.indirect.forEach { measurement ->
                appendLine("${measurement.symbol}（间接测量量）")
                appendLine("  公式: ${measurement.formula}")
                appendLine("  结果: ${formatDouble(measurement.value)} ${measurement.unit}")
                appendLine("  合成标准不确定度 uc: ${formatDouble(measurement.uncertainty)} ${measurement.unit}")
                appendLine("  扩展不确定度 U(k=${formatDouble(measurement.coverageFactor)}): ±${formatDouble(measurement.expandedUncertainty)} ${measurement.unit}")
                appendLine("  相对扩展不确定度: ${formatPercent(measurement.relativeExpandedUncertainty)}")
                appendLine()
            }
        }
    }

    fun importableVariables(): Map<String, List<Double>> {
        val directMap = results.direct.associate { it.symbol to it.dataSeries }
        val directDraftMap = directMeasurements.mapNotNull { input ->
            val symbol = input.symbol.trim()
            if (symbol.isBlank()) return@mapNotNull null
            val values = MeasurementMath.calculateDirect(input)?.dataSeries.orEmpty()
            if (values.isNotEmpty()) symbol to values else null
        }.toMap()
        val indirectMap = results.indirect.associate { it.symbol to listOf(it.value) }
        return (directMap + directDraftMap + indirectMap).filterKeys { it in validatedVariables }
    }

    private fun syncVariableRows() {
        if (validatedVariables.isEmpty()) {
            variableRows.clear()
            batchResult = null
            return
        }
        if (variableRows.isEmpty()) {
            addVariableRow()
        } else {
            variableRows.forEach { it.syncSymbols(validatedVariables) }
        }
    }

    private fun syncDirectUnits(input: DirectMeasurementInput) {
        val defaultUnit = input.quantityType.baseUnit
        input.instrumentErrorUnit = normalizeUnit(input.quantityType, input.instrumentErrorUnit)
        input.dataPoints.forEach { point ->
            point.unit = normalizeUnit(input.quantityType, point.unit.ifBlank { defaultUnit })
        }
        if (input.dataPoints.isEmpty()) {
            input.dataPoints += DataPointInput("", defaultUnit)
        }
    }

    private fun syncIndirectUnits(input: IndirectMeasurementInput) {
        input.outputUnit = normalizeUnit(input.quantityType, input.outputUnit)
    }

    private fun normalizeUnit(quantityType: QuantityType, candidate: String): String =
        quantityType.units.firstOrNull { it == candidate } ?: quantityType.baseUnit

    private fun nextId(): Long = System.nanoTime()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UncertaintyApp(viewModel: UncertaintyViewModel = viewModel()) {
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    viewModel.message?.let { message ->
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeMessage()
        }
    }

    if (viewModel.importDialogVisible) {
        ImportVariablesDialog(
            options = viewModel.importableVariables(),
            selections = viewModel.importSelections,
            onDismiss = { viewModel.importDialogVisible = false },
            onConfirm = { viewModel.importSelectedVariables() },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("不确定度原生版") },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                SectionCard(title = "直接测量量", subtitle = "录入原始测量数据、物理量类型和仪器误差") {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        viewModel.directMeasurements.forEachIndexed { index, measurement ->
                            DirectMeasurementEditor(
                                index = index,
                                input = measurement,
                                onRemove = { viewModel.removeDirectMeasurement(measurement.id) },
                                onQuantityChange = { viewModel.updateDirectQuantity(measurement, it) },
                                onInstrumentChange = { viewModel.updateInstrument(measurement, it) },
                                onAddDataPoint = { viewModel.addDataPoint(measurement) },
                                onRemoveDataPoint = { row -> viewModel.removeDataPoint(measurement, row) },
                            )
                        }
                        OutlinedButton(onClick = viewModel::addDirectMeasurement) {
                            Text("添加测量量")
                        }
                    }
                }
            }

            item {
                SectionCard(title = "间接测量量", subtitle = "基于直接测量量均值进行公式计算与不确定度传播") {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        viewModel.indirectMeasurements.forEachIndexed { index, measurement ->
                            IndirectMeasurementEditor(
                                index = index,
                                input = measurement,
                                onRemove = { viewModel.removeIndirectMeasurement(measurement.id) },
                                onQuantityChange = { viewModel.updateIndirectQuantity(measurement, it) },
                            )
                        }
                        OutlinedButton(onClick = viewModel::addIndirectMeasurement) {
                            Text("添加间接量")
                        }
                    }
                }
            }

            item {
                SectionCard(title = "计算结果", subtitle = "统计直接测量量并生成间接量结果") {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        AdaptiveActionGroup {
                            Button(onClick = viewModel::calculateResults) {
                                Text("计算")
                            }
                            OutlinedButton(
                                onClick = {
                                    copyToClipboard(context, viewModel.buildResultText())
                                    scope.launch { snackbarHostState.showSnackbar("结果已复制到剪贴板") }
                                },
                                enabled = !viewModel.results.isEmpty,
                            ) {
                                Text("复制结果")
                            }
                        }

                        if (viewModel.results.isEmpty) {
                            Placeholder("点击“计算”生成原生结果卡片")
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                SummaryBanner(
                                    directCount = viewModel.results.direct.size,
                                    indirectCount = viewModel.results.indirect.size,
                                )
                                viewModel.results.direct.forEach { result ->
                                    ResultCard(
                                        title = result.symbol,
                                        badge = "直接测量量",
                                        lines = listOf(
                                            "平均值" to "${formatDouble(result.mean)} ${result.unit}",
                                            "合成标准不确定度 uc" to "${formatDouble(result.uncertainty)} ${result.unit}",
                                            "扩展不确定度 U" to "±${formatDouble(result.expandedUncertainty)} ${result.unit}",
                                            "相对扩展不确定度" to formatPercent(result.relativeExpandedUncertainty),
                                            "测量次数" to result.dataCount.toString(),
                                            "标准差" to "${formatDouble(result.standardDeviation)} ${result.unit}",
                                            "A类不确定度" to "${formatDouble(result.typeAUncertainty)} ${result.unit}",
                                            "B类不确定度" to "${formatDouble(result.typeBUncertainty)} ${result.unit}",
                                        ),
                                        relativeUncertainty = result.relativeExpandedUncertainty,
                                    )
                                }
                                viewModel.results.indirect.forEach { result ->
                                    ResultCard(
                                        title = result.symbol,
                                        badge = "间接测量量",
                                        lines = listOf(
                                            "计算公式" to result.formula,
                                            "计算结果" to "${formatDouble(result.value)} ${result.unit}",
                                            "合成标准不确定度 uc" to "${formatDouble(result.uncertainty)} ${result.unit}",
                                            "扩展不确定度 U" to "±${formatDouble(result.expandedUncertainty)} ${result.unit}",
                                            "相对扩展不确定度" to formatPercent(result.relativeExpandedUncertainty),
                                        ),
                                        relativeUncertainty = result.relativeExpandedUncertainty,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                val plotSymbols = viewModel.availablePlotSymbols()
                val xSeries = viewModel.seriesForSymbol(viewModel.xAxisSymbol)
                val ySeries = viewModel.seriesForSymbol(viewModel.yAxisSymbol)
                val pairCount = minOf(xSeries.size, ySeries.size)
                val plotX = xSeries.take(pairCount)
                val plotY = ySeries.take(pairCount)
                val regression = if (viewModel.useRegression) {
                    MeasurementMath.calculateRegression(plotX, plotY)
                } else {
                    null
                }

                SectionCard(title = "数据可视化", subtitle = "原生散点图与线性回归") {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (plotSymbols.isEmpty()) {
                            Placeholder("先计算结果或填写直接测量数据，再选择坐标轴")
                        } else {
                            DropdownField(
                                label = "X 轴",
                                value = viewModel.xAxisSymbol,
                                options = plotSymbols,
                                optionLabel = { it },
                                onSelect = { viewModel.xAxisSymbol = it },
                            )
                            DropdownField(
                                label = "Y 轴",
                                value = viewModel.yAxisSymbol,
                                options = plotSymbols,
                                optionLabel = { it },
                                onSelect = { viewModel.yAxisSymbol = it },
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("线性回归")
                                Switch(
                                    checked = viewModel.useRegression,
                                    onCheckedChange = { viewModel.useRegression = it },
                                )
                            }
                            if (pairCount == 0) {
                                Placeholder("当前坐标轴没有可绘制的数据点")
                            } else {
                                ScatterChart(
                                    xValues = plotX,
                                    yValues = plotY,
                                    xLabel = viewModel.xAxisSymbol,
                                    yLabel = viewModel.yAxisSymbol,
                                    regression = regression,
                                )
                                regression?.let {
                                    Text(
                                        text = "${viewModel.yAxisSymbol} = ${formatDouble(it.slope)} × ${viewModel.xAxisSymbol} + ${formatDouble(it.intercept)}    R² = ${formatDouble(it.r2)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(title = "批量计算", subtitle = "验证公式、录入变量表并批量求值") {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        OutlinedTextField(
                            value = viewModel.batchFormula,
                            onValueChange = { viewModel.batchFormula = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("计算公式") },
                            placeholder = { Text("(v2^2-v1^2)*L/(2*S*h)") },
                            singleLine = true,
                        )
                        AdaptiveActionGroup {
                            Button(onClick = viewModel::validateBatchFormula) {
                                Text("验证公式")
                            }
                            OutlinedButton(onClick = viewModel::calculateBatch, enabled = viewModel.validatedVariables.isNotEmpty()) {
                                Text("批量计算")
                            }
                        }

                        ConstantsEditor(
                            constants = viewModel.constants,
                            onAdd = viewModel::addConstant,
                            onRemove = viewModel::removeConstant,
                        )

                        if (viewModel.validatedVariables.isNotEmpty()) {
                            VariableTable(
                                symbols = viewModel.validatedVariables,
                                rows = viewModel.variableRows,
                                onAddRow = viewModel::addVariableRow,
                                onRemoveRow = viewModel::removeVariableRow,
                                onClearRows = viewModel::clearVariableRows,
                                onImport = viewModel::showImportDialog,
                            )
                        }

                        viewModel.batchResult?.let { result ->
                            BatchResultCard(result)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(containerColor = Color.White),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF5F6B7A))
            HorizontalDivider()
            content()
        }
    }
}

@Composable
private fun SummaryBanner(directCount: Int, indirectCount: Int) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF4A6FA5))
            .padding(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("计算完成", color = Color.White, fontWeight = FontWeight.Bold)
            Text("直接测量量 $directCount 个，间接测量量 $indirectCount 个", color = Color.White)
        }
    }
}

@Composable
private fun ResultCard(
    title: String,
    badge: String,
    lines: List<Pair<String, String>>,
    relativeUncertainty: Double,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(containerColor = Color(0xFFF9FBFF)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF4A6FA5))
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                AssistChip(onClick = {}, label = { Text(badge) })
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                lines.forEach { (label, value) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(label, color = Color(0xFF5F6B7A), modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(12.dp))
                        Text(value, textAlign = TextAlign.End, modifier = Modifier.weight(1.2f))
                    }
                }
                val fill = (relativeUncertainty * 300).coerceIn(0.0, 1.0)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE7ECF2)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fill.toFloat())
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF6C57)),
                    )
                }
            }
        }
    }
}

@Composable
private fun Placeholder(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFF3F6FA))
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, color = Color(0xFF7B8794), textAlign = TextAlign.Center)
    }
}

@Composable
private fun AdaptiveActionGroup(
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val compact = maxWidth < 520.dp
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content()
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun <T> DropdownField(
    label: String,
    value: T,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val displayValue = optionLabel(value).ifBlank { "请选择" }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF5F6B7A))
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(
                    text = displayValue,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Start,
                )
            }
            androidx.compose.material3.DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                options.forEach { option ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(optionLabel(option)) },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectMeasurementEditor(
    index: Int,
    input: DirectMeasurementInput,
    onRemove: () -> Unit,
    onQuantityChange: (QuantityType) -> Unit,
    onInstrumentChange: (InstrumentType) -> Unit,
    onAddDataPoint: () -> Unit,
    onRemoveDataPoint: (DataPointInput) -> Unit,
) {
    ElevatedCard(colors = CardDefaults.elevatedCardColors(containerColor = Color(0xFFF8FAFD))) {
        BoxWithConstraints {
            val compact = maxWidth < 520.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("测量量 ${index + 1}", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onRemove) { Text("删除") }
                }
                OutlinedTextField(
                    value = input.symbol,
                    onValueChange = { input.symbol = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("符号") },
                    singleLine = true,
                )
                DropdownField(
                    label = "物理量",
                    value = input.quantityType,
                    options = QuantityType.entries,
                    optionLabel = { it.label.ifEmpty { "无量纲" } },
                    onSelect = onQuantityChange,
                )
                DropdownField(
                    label = "测量仪器",
                    value = input.instrumentType,
                    options = InstrumentType.entries,
                    optionLabel = { it.label },
                    onSelect = onInstrumentChange,
                )
                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = input.instrumentError,
                            onValueChange = { input.instrumentError = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("仪器误差") },
                            keyboardOptions = KeyboardOptions.Default,
                            singleLine = true,
                        )
                        DropdownField(
                            label = "误差单位",
                            value = input.instrumentErrorUnit,
                            options = input.quantityType.units,
                            optionLabel = { if (it.isBlank()) "无单位" else it },
                            onSelect = { input.instrumentErrorUnit = it },
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                        OutlinedTextField(
                            value = input.instrumentError,
                            onValueChange = { input.instrumentError = it },
                            modifier = Modifier.weight(1f),
                            label = { Text("仪器误差") },
                            keyboardOptions = KeyboardOptions.Default,
                            singleLine = true,
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            DropdownField(
                                label = "误差单位",
                                value = input.instrumentErrorUnit,
                                options = input.quantityType.units,
                                optionLabel = { if (it.isBlank()) "无单位" else it },
                                onSelect = { input.instrumentErrorUnit = it },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = input.coverageFactor,
                    onValueChange = { input.coverageFactor = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("覆盖因子 k") },
                    keyboardOptions = KeyboardOptions.Default,
                    singleLine = true,
                )
                Text("数据点", fontWeight = FontWeight.Medium)
                input.dataPoints.forEachIndexed { rowIndex, row ->
                    if (compact) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = row.value,
                                onValueChange = { row.value = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("数据 ${rowIndex + 1}") },
                                singleLine = true,
                            )
                            DropdownField(
                                label = "单位",
                                value = row.unit,
                                options = input.quantityType.units,
                                optionLabel = { if (it.isBlank()) "无单位" else it },
                                onSelect = { row.unit = it },
                            )
                            TextButton(onClick = { onRemoveDataPoint(row) }) {
                                Text("删除该数据点")
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                            OutlinedTextField(
                                value = row.value,
                                onValueChange = { row.value = it },
                                modifier = Modifier.weight(1.3f),
                                label = { Text("数据 ${rowIndex + 1}") },
                                singleLine = true,
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                DropdownField(
                                    label = "单位",
                                    value = row.unit,
                                    options = input.quantityType.units,
                                    optionLabel = { if (it.isBlank()) "无单位" else it },
                                    onSelect = { row.unit = it },
                                )
                            }
                            TextButton(onClick = { onRemoveDataPoint(row) }) {
                                Text("删")
                            }
                        }
                    }
                }
                OutlinedButton(onClick = onAddDataPoint) {
                    Text("添加数据点")
                }
            }
        }
    }
}

@Composable
private fun IndirectMeasurementEditor(
    index: Int,
    input: IndirectMeasurementInput,
    onRemove: () -> Unit,
    onQuantityChange: (QuantityType) -> Unit,
) {
    ElevatedCard(colors = CardDefaults.elevatedCardColors(containerColor = Color(0xFFF8FAFD))) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("间接量 ${index + 1}", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onRemove) { Text("删除") }
            }
            OutlinedTextField(
                value = input.symbol,
                onValueChange = { input.symbol = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("符号") },
                singleLine = true,
            )
            OutlinedTextField(
                value = input.formula,
                onValueChange = { input.formula = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("公式") },
                placeholder = { Text("例如 L*W") },
                singleLine = true,
            )
            OutlinedTextField(
                value = input.coverageFactor,
                onValueChange = { input.coverageFactor = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("覆盖因子 k") },
                keyboardOptions = KeyboardOptions.Default,
                singleLine = true,
            )
            DropdownField(
                label = "物理量",
                value = input.quantityType,
                options = QuantityType.entries,
                optionLabel = { it.label.ifEmpty { "无量纲" } },
                onSelect = onQuantityChange,
            )
            DropdownField(
                label = "输出单位",
                value = input.outputUnit,
                options = input.quantityType.units,
                optionLabel = { if (it.isBlank()) "无单位" else it },
                onSelect = { input.outputUnit = it },
            )
        }
    }
}

@Composable
private fun ConstantsEditor(
    constants: List<ConstantInput>,
    onAdd: () -> Unit,
    onRemove: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("常量设置", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = onAdd) { Text("添加常量") }
        }
        if (constants.isEmpty()) {
            Placeholder("未设置常量时，公式中的所有符号都会视为变量")
        } else {
            constants.forEach { constant ->
                BoxWithConstraints {
                    val compact = maxWidth < 520.dp
                    if (compact) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = constant.name,
                                onValueChange = { constant.name = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("名称") },
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = constant.value,
                                onValueChange = { constant.value = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("值") },
                                singleLine = true,
                            )
                            TextButton(onClick = { onRemove(constant.id) }) {
                                Text("删除")
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                            OutlinedTextField(
                                value = constant.name,
                                onValueChange = { constant.name = it },
                                modifier = Modifier.weight(1f),
                                label = { Text("名称") },
                                singleLine = true,
                            )
                            OutlinedTextField(
                                value = constant.value,
                                onValueChange = { constant.value = it },
                                modifier = Modifier.weight(1f),
                                label = { Text("值") },
                                singleLine = true,
                            )
                            TextButton(onClick = { onRemove(constant.id) }) {
                                Text("删除")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VariableTable(
    symbols: List<String>,
    rows: List<VariableRowInput>,
    onAddRow: () -> Unit,
    onRemoveRow: (Long) -> Unit,
    onClearRows: () -> Unit,
    onImport: () -> Unit,
) {
    val horizontalScroll = rememberScrollState()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("变量数据", style = MaterialTheme.typography.titleMedium)
        AdaptiveActionGroup {
            OutlinedButton(onClick = onAddRow) { Text("添加数据行") }
            OutlinedButton(onClick = onImport) { Text("导入已有变量") }
            OutlinedButton(onClick = onClearRows) { Text("清空数据") }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(horizontalScroll)
                .border(1.dp, Color(0xFFD9E1EA), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TableHeaderCell("序号", 72.dp)
                symbols.forEach { symbol ->
                    TableHeaderCell(symbol, 150.dp)
                }
                TableHeaderCell("操作", 80.dp)
            }
            rows.forEachIndexed { index, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TableValueCell((index + 1).toString(), 72.dp)
                    symbols.forEach { symbol ->
                        OutlinedTextField(
                            value = row.values[symbol].orEmpty(),
                            onValueChange = { row.values[symbol] = it },
                            modifier = Modifier.width(150.dp),
                            singleLine = true,
                        )
                    }
                    TextButton(onClick = { onRemoveRow(row.id) }) {
                        Text("删除")
                    }
                }
            }
        }
    }
}

@Composable
private fun TableHeaderCell(text: String, width: androidx.compose.ui.unit.Dp) {
    Text(
        text = text,
        modifier = Modifier.width(width),
        fontWeight = FontWeight.SemiBold,
        color = Color(0xFF516072),
    )
}

@Composable
private fun TableValueCell(text: String, width: androidx.compose.ui.unit.Dp) {
    Text(text = text, modifier = Modifier.width(width))
}

@Composable
private fun BatchResultCard(result: BatchCalculationResult) {
    ElevatedCard(colors = CardDefaults.elevatedCardColors(containerColor = Color(0xFFF8FAFD))) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("批量结果", style = MaterialTheme.typography.titleMedium)
            result.rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("第 ${row.rowIndex} 行")
                    Text(
                        text = row.error ?: formatDouble(row.value ?: 0.0),
                        color = if (row.error == null) Color(0xFF1E824C) else Color(0xFFD24A43),
                        textAlign = TextAlign.End,
                    )
                }
            }
            HorizontalDivider()
            Text("有效数据数: ${result.validCount}")
            Text("平均值: ${formatDouble(result.mean)}")
            Text("标准差: ${formatDouble(result.standardDeviation)}")
            Text("不确定度(A类): ${formatDouble(result.uncertaintyA)}")
        }
    }
}

@Composable
private fun ImportVariablesDialog(
    options: Map<String, List<Double>>,
    selections: MutableList<String>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("导入选中项")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
        title = { Text("导入已有变量") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (symbol, values) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        FilterChip(
                            selected = symbol in selections,
                            onClick = {
                                if (symbol in selections) {
                                    selections.remove(symbol)
                                } else {
                                    selections.add(symbol)
                                }
                            },
                            label = { Text(symbol) },
                        )
                        Text(
                            values.joinToString(prefix = "[", postfix = "]") { formatDouble(it) },
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.End,
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun ScatterChart(
    xValues: List<Double>,
    yValues: List<Double>,
    xLabel: String,
    yLabel: String,
    regression: RegressionResult?,
) {
    val chartColor = Color(0xFF2F7AE5)
    val lineColor = Color(0xFFE4574F)
    val xMin = xValues.minOrNull() ?: 0.0
    val xMax = xValues.maxOrNull() ?: 1.0
    val yMin = yValues.minOrNull() ?: 0.0
    val yMax = yValues.maxOrNull() ?: 1.0
    val safeXRange = if (xMax == xMin) 1.0 else xMax - xMin
    val safeYRange = if (yMax == yMin) 1.0 else yMax - yMin

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AssistChip(onClick = {}, label = { Text(xLabel.ifBlank { "X" }) })
            AssistChip(onClick = {}, label = { Text(yLabel.ifBlank { "Y" }) })
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White)
                .border(1.dp, Color(0xFFD9E1EA), RoundedCornerShape(16.dp))
                .padding(12.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val left = 72f
                val right = size.width - 16f
                val top = 16f
                val bottom = size.height - 48f
                val width = right - left
                val height = bottom - top

                drawRect(
                    color = Color(0xFFF5F7FA),
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                )
                drawLine(Color(0xFF9AA8B6), Offset(left, bottom), Offset(right, bottom), strokeWidth = 2f)
                drawLine(Color(0xFF9AA8B6), Offset(left, top), Offset(left, bottom), strokeWidth = 2f)

                xValues.zip(yValues).forEach { (x, y) ->
                    val px = left + (((x - xMin) / safeXRange).toFloat() * width)
                    val py = bottom - (((y - yMin) / safeYRange).toFloat() * height)
                    drawCircle(color = chartColor, radius = 8f, center = Offset(px, py))
                }

                regression?.let {
                    val startY = it.slope * xMin + it.intercept
                    val endY = it.slope * xMax + it.intercept
                    val start = Offset(left, bottom - (((startY - yMin) / safeYRange).toFloat() * height))
                    val end = Offset(right, bottom - (((endY - yMin) / safeYRange).toFloat() * height))
                    drawLine(
                        color = lineColor,
                        start = start,
                        end = end,
                        strokeWidth = 4f,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
        Text("$xLabel: ${formatDouble(xMin)} .. ${formatDouble(xMax)}")
        Text("$yLabel: ${formatDouble(yMin)} .. ${formatDouble(yMax)}")
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("uncertainty-results", text))
}

private fun formatDouble(value: Double): String = "%,.6f".format(value)

private fun formatPercent(value: Double): String = "%.2f%%".format(value * 100)

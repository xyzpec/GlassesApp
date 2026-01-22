package com.example.simpleimuapp.components.chart

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.simpleimuapp.ui.theme.Gray600
import com.example.simpleimuapp.ui.theme.Gray800
import com.example.simpleimuapp.ui.theme.Red600
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import java.io.File

// Data models for visualization
data class SensorData(
    val quaternions: QuaternionData,
    val xyz: XYZData,
    val timeRange: String,
    val pointCount: Int,
    val sampleRate: String,
    val totalTime: Double
)

data class QuaternionData(
    val q0: List<Double>,
    val q1: List<Double>,
    val q2: List<Double>,
    val q3: List<Double>,
    val stats: List<String>
)

data class XYZData(
    val x: List<Double>,
    val y: List<Double>,
    val z: List<Double>,
    val magnitude: List<Double>,
    val stats: List<String>
)

// Chart line data
data class ChartLineData(
    val entries: List<Entry>,
    val label: String,
    val color: Int
)

// Control dot for chart visibility
@Composable
fun ControlDot(
    label: String,
    color: Int,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Color(color))
                .border(
                    width = 2.dp,
                    color = if (isSelected) Color(color) else Color.Gray.copy(alpha = 0.3f),
                    shape = CircleShape
                )
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.body2.copy(fontSize = 10.sp),
            color = if (isSelected) Color.Black else Color.Gray
        )
    }
}

// Chart card container
@Composable
fun ChartCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp),
        elevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = title,
                style = MaterialTheme.typography.body2.copy(fontSize = 11.sp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                content()
            }
        }
    }
}

// Single line chart view
@Composable
fun LineChartView(data: List<Entry>, label: String, color: Int) {
    AndroidView(
        factory = { context ->
            LineChart(context).apply {
                val dataSet = LineDataSet(data, label).apply {
                    setColor(color)
                    setDrawCircles(false)
                    lineWidth = 2f
                    setDrawValues(false)
                    setDrawFilled(false)
                }

                val lineData = LineData(dataSet)
                setData(lineData)

                description.isEnabled = false
                legend.isEnabled = false

                xAxis.apply {
                    setDrawGridLines(false)
                    setDrawAxisLine(false)
                    setDrawLabels(false)
                }

                axisLeft.apply {
                    setDrawGridLines(true)
                    setDrawAxisLine(false)
                    textSize = 10f
                }

                axisRight.isEnabled = false

                setTouchEnabled(true)
                setPinchZoom(true)
                setScaleEnabled(true)
            }
        },
        modifier = Modifier.fillMaxSize(),
        update = { chart ->
            val dataSet = LineDataSet(data, label).apply {
                setColor(color)
                setDrawCircles(false)
                lineWidth = 2f
                setDrawValues(false)
                setDrawFilled(false)
            }
            chart.data = LineData(dataSet)
            chart.invalidate()
        }
    )
}

// Multi-line chart view
@Composable
fun MultiLineChartView(lines: List<ChartLineData>) {
    AndroidView(
        factory = { context ->
            LineChart(context).apply {
                val dataSets = lines.map { line ->
                    LineDataSet(line.entries, line.label).apply {
                        setColor(line.color)
                        setDrawCircles(false)
                        lineWidth = 2f
                        setDrawValues(false)
                        setDrawFilled(false)
                    }
                }

                val lineData = LineData(dataSets)
                setData(lineData)

                description.isEnabled = false

                xAxis.apply {
                    setDrawGridLines(false)
                    setDrawAxisLine(false)
                    setDrawLabels(false)
                }

                axisLeft.apply {
                    setDrawGridLines(true)
                    setDrawAxisLine(false)
                    textSize = 10f
                }

                axisRight.isEnabled = false

                setTouchEnabled(true)
                setPinchZoom(true)
                setScaleEnabled(true)
            }
        },
        modifier = Modifier.fillMaxSize(),
        update = { chart ->
            val dataSets = lines.map { line ->
                LineDataSet(line.entries, line.label).apply {
                    setColor(line.color)
                    setDrawCircles(false)
                    lineWidth = 2f
                    setDrawValues(false)
                    setDrawFilled(false)
                }
            }
            chart.data = LineData(dataSets)
            chart.invalidate()
        }
    )
}

// Expanded chart view with controls
@Composable
fun ExpandedChartView(file: File) {
    // Simple implementation - load data synchronously for now
    var sensorData by remember { mutableStateOf<SensorData?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Load data when file changes
    LaunchedEffect(file) {
        try {
            isLoading = true
            errorMessage = null
            sensorData = loadCsvDataSync(file)
            isLoading = false
        } catch (e: Exception) {
            errorMessage = e.message
            isLoading = false
        }
    }

    // Chart visibility controls
    var showQ0 by remember { mutableStateOf(true) }
    var showQ1 by remember { mutableStateOf(true) }
    var showQ2 by remember { mutableStateOf(true) }
    var showQ3 by remember { mutableStateOf(true) }
    var showX by remember { mutableStateOf(true) }
    var showY by remember { mutableStateOf(true) }
    var showZ by remember { mutableStateOf(true) }
    var showMagnitude by remember { mutableStateOf(true) }

    when {
        isLoading -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        errorMessage != null -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("加载数据失败: $errorMessage", style = MaterialTheme.typography.body2)
            }
        }
        sensorData != null -> {
            val data = sensorData!!
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(0.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                // Statistics section
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier.padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("总点数(${data.pointCount}个)", style = MaterialTheme.typography.body2.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
                        Text("总时间(${String.format("%.1f", data.totalTime)}秒)", style = MaterialTheme.typography.body2)
                        Text("平均帧率(${data.sampleRate}个/秒)", style = MaterialTheme.typography.body2)
                    }
                }

                // Quaternion chart section
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("四元数数据", style = MaterialTheme.typography.body2.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))

                        // Control buttons for quaternion visibility
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ControlDot("q0", android.graphics.Color.BLUE, showQ0) { showQ0 = !showQ0 }
                            ControlDot("q1", android.graphics.Color.RED, showQ1) { showQ1 = !showQ1 }
                            ControlDot("q2", android.graphics.Color.GREEN, showQ2) { showQ2 = !showQ2 }
                            ControlDot("q3", android.graphics.Color.MAGENTA, showQ3) { showQ3 = !showQ3 }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    ChartCard("四元数数据") {
                        val lines = mutableListOf<ChartLineData>()
                        if (showQ0) lines.add(ChartLineData(data.quaternions.q0.mapIndexed { index, value ->
                            Entry(index.toFloat(), value.toFloat())
                        }, "q0", android.graphics.Color.BLUE))
                        if (showQ1) lines.add(ChartLineData(data.quaternions.q1.mapIndexed { index, value ->
                            Entry(index.toFloat(), value.toFloat())
                        }, "q1", android.graphics.Color.RED))
                        if (showQ2) lines.add(ChartLineData(data.quaternions.q2.mapIndexed { index, value ->
                            Entry(index.toFloat(), value.toFloat())
                        }, "q2", android.graphics.Color.GREEN))
                        if (showQ3) lines.add(ChartLineData(data.quaternions.q3.mapIndexed { index, value ->
                            Entry(index.toFloat(), value.toFloat())
                        }, "q3", android.graphics.Color.MAGENTA))

                        if (lines.isNotEmpty()) {
                            MultiLineChartView(lines = lines)
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .height(150.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("请至少选择一个四元数显示", style = MaterialTheme.typography.body2)
                            }
                        }
                    }
                }

                // XYZ data chart section
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("X, Y, Z 数据", style = MaterialTheme.typography.body2.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))

                        // Control buttons for XYZ visibility
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ControlDot("X", android.graphics.Color.CYAN, showX) { showX = !showX }
                            ControlDot("Y", android.graphics.Color.rgb(255, 165, 0), showY) { showY = !showY }
                            ControlDot("Z", android.graphics.Color.rgb(128, 0, 128), showZ) { showZ = !showZ }
                            ControlDot("幅值", android.graphics.Color.RED, showMagnitude) { showMagnitude = !showMagnitude }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    ChartCard("X, Y, Z 数据") {
                        val lines = mutableListOf<ChartLineData>()
                        if (showX) lines.add(ChartLineData(data.xyz.x.mapIndexed { index, value ->
                            Entry(index.toFloat(), value.toFloat())
                        }, "X", android.graphics.Color.CYAN))
                        if (showY) lines.add(ChartLineData(data.xyz.y.mapIndexed { index, value ->
                            Entry(index.toFloat(), value.toFloat())
                        }, "Y", android.graphics.Color.rgb(255, 165, 0)))
                        if (showZ) lines.add(ChartLineData(data.xyz.z.mapIndexed { index, value ->
                            Entry(index.toFloat(), value.toFloat())
                        }, "Z", android.graphics.Color.rgb(128, 0, 128)))
                        if (showMagnitude) lines.add(ChartLineData(data.xyz.magnitude.mapIndexed { index, value ->
                            Entry(index.toFloat(), value.toFloat())
                        }, "幅值", android.graphics.Color.RED))

                        if (lines.isNotEmpty()) {
                            MultiLineChartView(lines = lines)
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .height(150.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("请至少选择一个数据项显示", style = MaterialTheme.typography.body2)
                            }
                        }
                    }
                }
            }
        }
        else -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("暂无数据", style = MaterialTheme.typography.body2)
            }
        }
    }
}

// Synchronous CSV data loading function
private fun loadCsvDataSync(csvFile: File): SensorData {
    val lines = csvFile.readLines()
    if (lines.isEmpty()) throw Exception("文件为空")

    val data = mutableListOf<Map<String, String>>()

    // Skip header line
    for (i in 1 until lines.size) {
        val parts = lines[i].split(",")
        if (parts.size >= 8) {
            data.add(mapOf(
                "timestamp" to parts[0],
                "q0" to parts[1],
                "q1" to parts[2],
                "q2" to parts[3],
                "q3" to parts[4],
                "gyr_x" to parts[5],
                "gyr_y" to parts[6],
                "gyr_z" to parts[7]
            ))
        }
    }

    if (data.isEmpty()) throw Exception("没有有效数据")

    // Parse data
    val q0 = data.map { it["q0"]?.toDoubleOrNull() ?: 0.0 }
    val q1 = data.map { it["q1"]?.toDoubleOrNull() ?: 0.0 }
    val q2 = data.map { it["q2"]?.toDoubleOrNull() ?: 0.0 }
    val q3 = data.map { it["q3"]?.toDoubleOrNull() ?: 0.0 }
    val x = data.map { it["gyr_x"]?.toDoubleOrNull() ?: 0.0 }
    val y = data.map { it["gyr_y"]?.toDoubleOrNull() ?: 0.0 }
    val z = data.map { it["gyr_z"]?.toDoubleOrNull() ?: 0.0 }

    // Calculate magnitude
    val magnitude = x.zip(y).zip(z).map { (xy, z_val) ->
        val (x_val, y_val) = xy
        kotlin.math.sqrt(x_val * x_val + y_val * y_val + z_val * z_val)
    }

    // Calculate statistics
    val quatStats = listOf(
        "q0: 均值=%.6f, 范围=[%.6f, %.6f]".format(q0.average(), q0.minOrNull(), q0.maxOrNull()),
        "q1: 均值=%.6f, 范围=[%.6f, %.6f]".format(q1.average(), q1.minOrNull(), q1.maxOrNull()),
        "q2: 均值=%.6f, 范围=[%.6f, %.6f]".format(q2.average(), q2.minOrNull(), q2.maxOrNull()),
        "q3: 均值=%.6f, 范围=[%.6f, %.6f]".format(q3.average(), q3.minOrNull(), q3.maxOrNull())
    )

    val xyzStats = listOf(
        "X: 均值=%.2f, 范围=[%.2f, %.2f]".format(x.average(), x.minOrNull(), x.maxOrNull()),
        "Y: 均值=%.2f, 范围=[%.2f, %.2f]".format(y.average(), y.minOrNull(), y.maxOrNull()),
        "Z: 均值=%.2f, 范围=[%.2f, %.2f]".format(z.average(), z.minOrNull(), z.maxOrNull())
    )

    // Calculate total time
    val totalTime = if (data.size > 1) {
        try {
            val timestampFormat = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.getDefault())
            val firstTimestamp = data.first()["timestamp"] ?: ""
            val lastTimestamp = data.last()["timestamp"] ?: ""

            val firstDate = timestampFormat.parse(firstTimestamp)
            val lastDate = timestampFormat.parse(lastTimestamp)

            if (firstDate != null && lastDate != null) {
                (lastDate.time - firstDate.time) / 1000.0 // Convert milliseconds to seconds
            } else {
                1.0 // Default to 1 second if parsing fails
            }
        } catch (e: Exception) {
            1.0 // Default to 1 second if parsing fails
        }
    } else {
        1.0
    }

    // Time range
    val timeRange = if (data.isNotEmpty()) {
        "${data.first()["timestamp"]} - ${data.last()["timestamp"]}"
    } else "未知"

    return SensorData(
        quaternions = QuaternionData(q0, q1, q2, q3, quatStats),
        xyz = XYZData(x, y, z, magnitude, xyzStats),
        timeRange = timeRange,
        pointCount = data.size,
        sampleRate = "%.1f".format(if (totalTime > 0) data.size / totalTime else data.size.toDouble()),
        totalTime = totalTime
    )
}

@Composable
fun TxtPreviewView(file: File, onDismiss: () -> Unit = {}) {
    var fileContent by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Load text content when file changes
    LaunchedEffect(file) {
        try {
            isLoading = true
            errorMessage = null
            fileContent = file.readText()
            isLoading = false
        } catch (e: Exception) {
            errorMessage = e.message
            isLoading = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.8f),
            elevation = 8.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TXT文件预览: ${file.name}",
                        style = MaterialTheme.typography.h6,
                        fontWeight = FontWeight.Bold
                    )

                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "关闭",
                            tint = Gray600
                        )
                    }
                }

                // Content
                Box(modifier = Modifier.weight(1f)) {
                    when {
                        isLoading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                        errorMessage != null -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "加载文件失败",
                                        style = MaterialTheme.typography.body1,
                                        color = Red600
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = errorMessage ?: "未知错误",
                                        style = MaterialTheme.typography.body2,
                                        color = Gray600
                                    )
                                }
                            }
                        }
                        fileContent != null -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // File info
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "文件大小: ${file.length()} bytes",
                                        style = MaterialTheme.typography.body2,
                                        color = Gray600
                                    )
                                    Text(
                                        text = "行数: ${fileContent?.count { it == '\n' }?.plus(1) ?: 0}",
                                        style = MaterialTheme.typography.body2,
                                        color = Gray600
                                    )
                                }

                                // Text content
                                Text(
                                    text = fileContent!!,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(16.dp)
                                        .verticalScroll(rememberScrollState()),
                                    style = MaterialTheme.typography.body2.copy(
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                    ),
                                    color = Gray800
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

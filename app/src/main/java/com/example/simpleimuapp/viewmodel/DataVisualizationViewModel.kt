package com.example.simpleimuapp.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.simpleimuapp.components.chart.SensorData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class DataVisualizationViewModel : ViewModel() {

    private val _sensorData = MutableStateFlow<SensorData?>(null)
    val sensorData: StateFlow<SensorData?> = _sensorData.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun loadCsvData(csvFile: File) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                _errorMessage.value = null
                _sensorData.value = parseCsvData(csvFile)
                _isLoading.value = false
            } catch (e: Exception) {
                _errorMessage.value = e.message
                _isLoading.value = false
            }
        }
    }

    private suspend fun parseCsvData(csvFile: File): SensorData = withContext(Dispatchers.IO) {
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

        SensorData(
            quaternions = com.example.simpleimuapp.components.chart.QuaternionData(q0, q1, q2, q3, quatStats),
            xyz = com.example.simpleimuapp.components.chart.XYZData(x, y, z, magnitude, xyzStats),
            timeRange = timeRange,
            pointCount = data.size,
            sampleRate = "%.1f".format(if (totalTime > 0) data.size / totalTime else data.size.toDouble()),
            totalTime = totalTime
        )
    }
}




package com.example.simpleimuapp.components.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Environment
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.simpleimuapp.viewmodel.MainViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun CameraController(modifier: Modifier = Modifier, viewModel: MainViewModel) {
    val context = LocalContext.current
    val cameraManager = remember { CameraManager(context, viewModel) }

    // 设置CameraManager引用供ViewModel调用
    LaunchedEffect(cameraManager) {
        viewModel.setCameraManager(cameraManager)
        Log.d("CameraController", "CameraManager引用已设置到ViewModel")
    }

    val connectionStatus by cameraManager.connectionStatus.collectAsState()
    val isRecording by cameraManager.isRecording.collectAsState()
    val resultText by cameraManager.resultText.collectAsState()
    val isConnected by cameraManager.isConnected.collectAsState()

    // 全局UI锁定状态
    val isUILocked by viewModel.isUILocked.collectAsState()

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            // 状态显示
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = connectionStatus,
                    fontSize = 16.sp
                )
                Text(
                    text = resultText,
                    fontSize = 12.sp,
                    maxLines = 2
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 隐藏其他按钮，只保留Glasses按钮
            if (false) {
                // 按钮网格
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (isConnected) {
                                cameraManager.disconnect()
                            } else {
                                cameraManager.connect()
                            }
                        },
                        enabled = !isUILocked,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isConnected) "断开" else "连接")
                    }

                    Button(
                        onClick = { cameraManager.getCurrentPhoto() },
                        enabled = isConnected && !isUILocked,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("获取图片")
                    }

                    Button(
                        onClick = { cameraManager.startRecording() },
                        enabled = !isUILocked,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("开始录制")
                    }

                    Button(
                        onClick = { cameraManager.stopRecording() },
                        enabled = !isUILocked,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("停止录制")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // 隐藏查询历史按钮
            if (false) {
                Button(
                    onClick = { cameraManager.queryHistoricalImages() },
                    enabled = isConnected,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("查询历史")
                }
            }

            // Glasses按钮：连接ESP并开始录制，或停止录制
            Button(
                onClick = {
                    cameraManager.connectGlassesAndStartRecording()
                },
                enabled = !isUILocked,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isRecording) "停止录制" else "Glasses"
                )
            }
        }
    }
}

class CameraManager(private val context: Context, private val viewModel: MainViewModel) {

    // ESP32服务器连接信息
    private val ESP32_IP = "172.20.10.3"
    private val ESP32_PORT = 3333

    // 状态管理
    private val _connectionStatus = MutableStateFlow("未连接")
    val connectionStatus: StateFlow<String> = _connectionStatus

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording

    private val _resultText = MutableStateFlow("点击按钮开始操作")
    val resultText: StateFlow<String> = _resultText

    // 标记是否由Glasses按钮触发的连接，用于自动开始录制
    private var isGlassesConnection = false

    private var espSocket: Socket? = null

    // 时间戳输入（可通过参数传入）
    var startTimestamp = ""
    var endTimestamp = ""

    fun connect() {
        _resultText.value = "正在连接到ESP32服务器..."

        GlobalScope.launch(Dispatchers.IO) {
            try {
                Log.i("CameraManager", "尝试连接到ESP32服务器: $ESP32_IP:$ESP32_PORT")

                espSocket = Socket(ESP32_IP, ESP32_PORT)
                _isConnected.value = true

                Log.i("CameraManager", "成功连接到ESP32服务器")
                withContext(Dispatchers.Main) {
                    _connectionStatus.value = "已连接"
                    _resultText.value = "已连接到ESP32服务器"

                    // 如果是由Glasses按钮触发的连接，自动开始录制
                    if (isGlassesConnection) {
                        Log.i("CameraManager", "Auto-starting recording after Glasses connection")
                        startRecording()
                        isGlassesConnection = false // 重置标志
                    }
                }

            } catch (e: Exception) {
                Log.e("CameraManager", "连接ESP32服务器失败", e)
                withContext(Dispatchers.Main) {
                    _connectionStatus.value = "连接失败"
                    _resultText.value = "连接失败: ${e.message}"
                    isGlassesConnection = false // 重置Glasses连接标志
                }
                disconnect()
            }
        }
    }

    fun disconnect() {
        try {
            espSocket?.close()
            espSocket = null
            _isConnected.value = false
            Log.i("CameraManager", "已断开与ESP32服务器的连接")
            _connectionStatus.value = "未连接"
            _resultText.value = "已断开连接"
        } catch (e: IOException) {
            Log.e("CameraManager", "断开连接时出错", e)
        }
    }

    fun getCurrentPhoto() {
        if (!_isConnected.value) {
            _resultText.value = "ESP32未连接"
            return
        }

        _resultText.value = "正在请求摄像头图片..."

        GlobalScope.launch(Dispatchers.IO) {
            try {
                Log.i("CameraManager", "开始请求ESP32摄像头图片")

                // Clear any pending data in socket buffer before sending command
                Log.i("CameraManager", "Clearing socket buffer before requesting photo")
                try {
                    val inputStream = espSocket?.getInputStream()
                    var clearCount = 0
                    val dummyBuffer = ByteArray(256)
                    while (true) {
                        val available = inputStream?.available() ?: 0
                        if (available <= 0) break

                        val bytesRead = inputStream?.read(dummyBuffer, 0, minOf(available, dummyBuffer.size)) ?: -1
                        if (bytesRead <= 0) break
                        clearCount += bytesRead
                    }
                    if (clearCount > 0) {
                        Log.i("CameraManager", "Cleared $clearCount bytes from socket buffer")
                    }
                } catch (e: Exception) {
                    Log.w("CameraManager", "Error clearing socket buffer: ${e.message}")
                }

                // 发送"q"命令请求图片
                val commandData = "q1".toByteArray()
                espSocket?.getOutputStream()?.write(commandData)
                espSocket?.getOutputStream()?.flush()

                Log.i("CameraManager", "已发送'q'命令请求摄像头图片")

                withContext(Dispatchers.Main) {
                    _resultText.value = "图片请求发送成功，正在接收图片数据..."
                }

                // 接收ESP32的图片数据
                val imageData = receiveImageData()

                withContext(Dispatchers.Main) {
                    if (imageData != null && imageData.isNotEmpty()) {
                        try {
                            // JPEG → Bitmap
                            val options = BitmapFactory.Options().apply {
                                inPreferredConfig = Bitmap.Config.ARGB_8888
                                inDither = false
                            }

                            val bitmap = BitmapFactory.decodeByteArray(
                                imageData,
                                0,
                                imageData.size,
                                options
                            )

                            if (bitmap != null) {
                                // 保存图片到文件
                                saveImageToFile(imageData, "current_photo.jpg")
                                _resultText.value = "图片接收成功"
                                Log.i("CameraManager", "图片接收成功！大小: ${bitmap.width}x${bitmap.height}")

                                // 将图片数据发送给 AiDetectionCard 组件进行预览
                                viewModel.updateReceivedPhoto(bitmap)
                            } else {
                                _resultText.value = "图片接收失败"
                                Log.w("CameraManager", "图片解码失败")
                            }
                        } catch (e: Exception) {
                            _resultText.value = "图片接收失败"
                            Log.e("CameraManager", "图片处理失败", e)
                        }
                    } else {
                        _resultText.value = "图片接收失败"
                        Log.w("CameraManager", "图片接收失败：未收到数据")
                    }
                }

            } catch (e: Exception) {
                Log.e("CameraManager", "获取图片时出错", e)
                withContext(Dispatchers.Main) {
                    _resultText.value = "图片接收失败"
                }
            }
        }
    }

    fun startRecording() {
        if (!_isConnected.value) {
            _resultText.value = "ESP32未连接"
            return
        }

        _resultText.value = "正在开始录制..."

        GlobalScope.launch(Dispatchers.IO) {
            try {
                Log.i("CameraManager", "发送开始录制命令")

                val commandData = "s".toByteArray()
                espSocket?.getOutputStream()?.write(commandData)
                espSocket?.getOutputStream()?.flush()

                withContext(Dispatchers.Main) {
                    _isRecording.value = true
                    _resultText.value = "开始录制命令已发送"
                }

                Log.i("CameraManager", "开始录制命令执行完成")

            } catch (e: Exception) {
                Log.e("CameraManager", "开始录制时出错", e)
                withContext(Dispatchers.Main) {
                    _resultText.value = "开始录制失败: ${e.message}"
                }
            }
        }
    }

    fun stopRecording() {
        if (!_isConnected.value) {
            _resultText.value = "ESP32未连接"
            return
        }

        _resultText.value = "正在停止录制..."

        GlobalScope.launch(Dispatchers.IO) {
            try {
                Log.i("CameraManager", "发送停止录制命令")

                val commandData = "t".toByteArray()
                espSocket?.getOutputStream()?.write(commandData)
                espSocket?.getOutputStream()?.flush()

                withContext(Dispatchers.Main) {
                    _isRecording.value = false
                    _resultText.value = "停止录制命令已发送"
                }

                Log.i("CameraManager", "停止录制命令执行完成")

            } catch (e: Exception) {
                Log.e("CameraManager", "停止录制时出错", e)
                withContext(Dispatchers.Main) {
                    _resultText.value = "停止录制失败: ${e.message}"
                }
            }
        }
    }

    // Glasses按钮：连接ESP并开始录制，或停止录制
    fun connectGlassesAndStartRecording() {
        Log.i("CameraManager", "Glasses button pressed")

        // 检查ESP连接状态和录制状态
        if (_isConnected.value && _isRecording.value) {
            // ESP已连接且正在录制，停止录制
            Log.i("CameraManager", "ESP connected and recording, stopping recording")
            stopRecording()
        } else if (_isConnected.value) {
            // ESP已连接但未录制，开始录制
            Log.i("CameraManager", "ESP connected but not recording, starting recording")
            startRecording()
        } else {
            // ESP未连接，设置标志后连接ESP
            Log.i("CameraManager", "ESP not connected, connecting to ESP with auto-record flag")
            isGlassesConnection = true
            connect()
        }
    }

    fun queryHistoricalImages() {
        if (!_isConnected.value) {
            _resultText.value = "ESP32未连接"
            return
        }

        val timestampList: List<String>
        try {
            if (startTimestamp.isNotEmpty() && endTimestamp.isNotEmpty()) {
                timestampList = generateTimestampList(startTimestamp, endTimestamp)
                Log.i("CameraManager", "使用输入时间戳生成列表: $startTimestamp 到 $endTimestamp，共 ${timestampList.size} 个时间戳")
            } else {
                timestampList = listOf(
                    "0121015805000",
                    "0121015806000",
                    "0121015807000"
                )
                Log.i("CameraManager", "使用默认时间戳列表: ${timestampList.joinToString(", ")}")
            }
        } catch (e: IllegalArgumentException) {
            _resultText.value = "时间戳格式错误: ${e.message}"
            return
        }

        _resultText.value = "正在查询历史图片...\n时间戳列表: ${timestampList.joinToString(", ")}"

        // Clear any pending data in socket buffer before starting query
        Log.i("CameraManager", "Clearing socket buffer before starting historical images query")
        try {
            val inputStream = espSocket?.getInputStream()
            var clearCount = 0
            val dummyBuffer = ByteArray(256)
            while (true) {
                val available = inputStream?.available() ?: 0
                if (available <= 0) break

                val bytesRead = inputStream?.read(dummyBuffer, 0, minOf(available, dummyBuffer.size)) ?: -1
                if (bytesRead <= 0) break
                clearCount += bytesRead
            }
            if (clearCount > 0) {
                Log.i("CameraManager", "Cleared $clearCount bytes from socket buffer before query")
            }
        } catch (e: Exception) {
            Log.w("CameraManager", "Error clearing socket buffer before query: ${e.message}")
        }

        GlobalScope.launch(Dispatchers.IO) {
            try {
                val allImageFiles = mutableListOf<File>()
                var totalSavedCount = 0

                // 对每个时间戳依次查询
                for ((index, timestamp) in timestampList.withIndex()) {
                    try {
                        val espTimestamp = formatTimestampForESP(timestamp)
                        val command = "t=$espTimestamp"

                        withContext(Dispatchers.Main) {
                            _resultText.value = "正在查询历史图片...\n进度: ${index + 1}/${timestampList.size}\n当前时间戳: $timestamp"
                        }

                        Log.i("CameraManager", "发送历史图片查询命令 [${index + 1}/${timestampList.size}]: $command")

                        // Clear any pending data in socket buffer before sending t command
                        Log.i("CameraManager", "Clearing socket buffer before sending t command for timestamp: $timestamp")
                        try {
                            val inputStream = espSocket?.getInputStream()
                            var clearCount = 0
                            val dummyBuffer = ByteArray(256)
                            while (true) {
                                val available = inputStream?.available() ?: 0
                                if (available <= 0) break

                                val bytesRead = inputStream?.read(dummyBuffer, 0, minOf(available, dummyBuffer.size)) ?: -1
                                if (bytesRead <= 0) break
                                clearCount += bytesRead
                            }
                            if (clearCount > 0) {
                                Log.i("CameraManager", "Cleared $clearCount bytes from socket buffer before t command")
                            }
                        } catch (e: Exception) {
                            Log.w("CameraManager", "Error clearing socket buffer before t command: ${e.message}")
                        }

                        // 发送命令
                        val commandData = command.toByteArray()
                        espSocket?.getOutputStream()?.write(commandData)
                        espSocket?.getOutputStream()?.flush()

                        // 接收当前时间戳的图片
                        val timestampResult = receiveImagesForTimestamp(timestamp)
                        totalSavedCount += timestampResult.savedCount

                        // 添加图片到总列表
                        timestampResult.imageFiles?.let { allImageFiles.addAll(it) }

                        Log.i("CameraManager", "时间戳 $timestamp 查询完成，收到 ${timestampResult.savedCount} 张图片")
                    } catch (e: RuntimeException) {
                        if (e.message?.contains("连续超时") == true) {
                            Log.w("CameraManager", "检测到连续超时，停止处理剩余时间戳: ${e.message}")
                            withContext(Dispatchers.Main) {
                                _resultText.value = "查询失败"
                            }
                            break // 跳出for循环，停止处理剩余时间戳
                        } else {
                            // 其他RuntimeException，继续抛出
                            throw e
                        }
                    }
                }

                // 所有时间戳查询完成后，创建视频
                var videoCreated = false
                var videoFilename = ""
                if (allImageFiles.isNotEmpty()) {
                    val dynamicFps = if (timestampList.isNotEmpty()) {
                        (allImageFiles.size.toFloat() / timestampList.size.toFloat()).toInt().coerceAtLeast(1)
                    } else {
                        25
                    }

                    val earliestTimestamp = timestampList.first()
                    val latestTimestamp = timestampList.last()
                    videoFilename = "esp32_video_${earliestTimestamp}_${latestTimestamp}"

                    Log.i("CameraManager", "开始创建综合视频: $videoFilename，包含 ${allImageFiles.size} 张图片")
                    videoCreated = createVideoFromImages(allImageFiles, dynamicFps, videoFilename)
                }

                // 生成结果消息
                val message = if (totalSavedCount > 0) {
                    "查询成功"
                } else {
                    "查询失败"
                }

                withContext(Dispatchers.Main) {
                    _resultText.value = message
                }

            } catch (e: Exception) {
                Log.e("CameraManager", "查询历史图片时出错", e)
                withContext(Dispatchers.Main) {
                    _resultText.value = "查询失败"
                }
            }
        }
    }

    private fun receiveImageData(): ByteArray? {
        return try {
            val inputStream = espSocket?.getInputStream()

            Log.i("CameraManager", "开始接收ESP32图片数据...")

            espSocket?.soTimeout = 10000

            // 首先接收4字节的长度信息
            val lengthBuffer = ByteArray(4)
            var lengthReceived = 0
            while (lengthReceived < 4) {
                val bytesRead = inputStream?.read(lengthBuffer, lengthReceived, 4 - lengthReceived)
                if (bytesRead == null || bytesRead <= 0) {
                    Log.w("CameraManager", "读取图片长度时返回空或负值")
                    espSocket?.soTimeout = 0
                    return null
                }
                lengthReceived += bytesRead
            }

            // 解析图片长度（小端序）
            val imageLength = (lengthBuffer[0].toInt() and 0xFF) or
                             ((lengthBuffer[1].toInt() and 0xFF) shl 8) or
                             ((lengthBuffer[2].toInt() and 0xFF) shl 16) or
                             ((lengthBuffer[3].toInt() and 0xFF) shl 24)

            Log.i("CameraManager", "图片长度: ${imageLength} 字节")

            if (imageLength <= 0 || imageLength > 1024 * 1024) {
                Log.w("CameraManager", "图片长度无效: ${imageLength}")
                espSocket?.soTimeout = 0
                return null
            }

            // 接收图片数据
            val imageBuffer = ByteArray(imageLength)
            var totalReceived = 0

            while (totalReceived < imageLength) {
                try {
                    val bytesRead = inputStream?.read(imageBuffer, totalReceived, imageLength - totalReceived)
                    if (bytesRead == null || bytesRead <= 0) {
                        Log.w("CameraManager", "读取图片数据时返回空或负值")
                        break
                    }
                    totalReceived += bytesRead
                    Log.d("CameraManager", "已接收 ${totalReceived}/${imageLength} 字节图片数据")

                } catch (e: java.net.SocketTimeoutException) {
                    Log.w("CameraManager", "接收图片数据超时，停止接收")
                    break
                }
            }

            espSocket?.soTimeout = 0

            if (totalReceived == imageLength) {
                Log.i("CameraManager", "图片接收完成，共收到 ${totalReceived} 字节数据")
                imageBuffer
            } else {
                Log.w("CameraManager", "图片接收不完整，期望 ${imageLength} 字节，实际收到 ${totalReceived} 字节")
                null
            }

        } catch (e: Exception) {
            Log.e("CameraManager", "接收ESP32图片数据时出错", e)
            try {
                espSocket?.soTimeout = 0
            } catch (e2: Exception) {
                Log.e("CameraManager", "恢复socket超时设置失败", e2)
            }
            null
        }
    }

    private fun receiveTextResponse(): String? {
        return try {
            val inputStream = espSocket?.getInputStream()
            espSocket?.soTimeout = 5000

            val buffer = ByteArray(1024)
            val bytesRead = inputStream?.read(buffer)

            espSocket?.soTimeout = 0

            if (bytesRead != null && bytesRead > 0) {
                String(buffer, 0, bytesRead).trim()
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w("CameraManager", "接收文本响应时出错", e)
            null
        }
    }

    private fun receiveImagesForTimestamp(timestamp: String): TimestampQueryResult {
        var savedCount = 0
        var completionMessage: String? = null
        val cachedImageFiles = mutableListOf<File>()
        var consecutiveTimeoutCount = 0
        val maxConsecutiveTimeouts = 3

        try {
            val inputStream = espSocket?.getInputStream()
            espSocket?.soTimeout = 10000

            val cacheDir = File(context.cacheDir, "esp32_images_$timestamp")
            if (!cacheDir.exists()) {
                cacheDir.mkdirs()
            }

            Log.i("CameraManager", "开始接收时间戳 $timestamp 的图片文件到缓存...")

            var completionReceived = false
            var localTimeoutCount = 0
            val maxLocalTimeouts = 3

            while (!completionReceived) {
                try {
                    val imageData = receiveSingleImageFile()
                    if (imageData == null) {
                        Log.i("CameraManager", "没有更多图片了，尝试读取完成消息")
                        try {
                            completionMessage = receiveTextResponse()
                            if (completionMessage != null) {
                                Log.i("CameraManager", "收到完成消息: $completionMessage")
                                completionReceived = true
                                break
                            }
                        } catch (e: java.net.SocketTimeoutException) {
                            localTimeoutCount++
                            Log.w("CameraManager", "完成消息读取超时，本地超时次数: $localTimeoutCount/$maxLocalTimeouts")
                            if (localTimeoutCount >= maxLocalTimeouts) {
                                Log.w("CameraManager", "连续 $maxLocalTimeouts 次无法获取完成消息，放弃整个历史查询过程")
                                throw RuntimeException("连续超时 $maxLocalTimeouts 次，放弃历史查询")
                            }
                            Thread.sleep(1000)
                            continue
                        }
                    } else {
                        val filename = String.format("frame_%06d.jpg", savedCount)
                        val file = File(cacheDir, filename)

                        FileOutputStream(file).use { fos ->
                            fos.write(imageData)
                        }

                        cachedImageFiles.add(file)
                        savedCount++
                        Log.d("CameraManager", "缓存图片: ${file.name}")
                    }

                } catch (e: java.net.SocketTimeoutException) {
                    if (completionReceived) {
                        Log.i("CameraManager", "完成消息已收到，忽略超时")
                        break
                    } else {
                        consecutiveTimeoutCount++
                        Log.w("CameraManager", "图片接收超时，连续超时次数: $consecutiveTimeoutCount/$maxConsecutiveTimeouts")
                        if (consecutiveTimeoutCount >= maxConsecutiveTimeouts) {
                            throw RuntimeException("网络连续超时 $maxConsecutiveTimeouts 次，可能连接已断开")
                        }
                        Thread.sleep(1000)
                        continue
                    }
                } catch (e: Exception) {
                    Log.w("CameraManager", "接收图片时出错，可能已完成", e)
                    try {
                        completionMessage = receiveTextResponse()
                        if (completionMessage != null) {
                            Log.i("CameraManager", "收到完成消息: $completionMessage")
                            completionReceived = true
                        }
                    } catch (timeout: java.net.SocketTimeoutException) {
                        if (completionReceived) {
                            Log.i("CameraManager", "完成消息已收到，忽略超时")
                        } else {
                            throw timeout
                        }
                    }
                    break
                }
            }

            espSocket?.soTimeout = 0

        } catch (e: Exception) {
            Log.e("CameraManager", "接收图片时出错", e)
        }

        return TimestampQueryResult("", savedCount, completionMessage, cachedImageFiles.takeIf { it.isNotEmpty() })
    }

    private fun receiveSingleImageFile(): ByteArray? {
        return try {
            val inputStream = espSocket?.getInputStream()

            val lengthBuffer = ByteArray(4)
            var lengthReceived = 0
            while (lengthReceived < 4) {
                val bytesRead = inputStream?.read(lengthBuffer, lengthReceived, 4 - lengthReceived)
                if (bytesRead == null || bytesRead <= 0) {
                    return null
                }
                lengthReceived += bytesRead
            }

            val imageLength = (lengthBuffer[0].toInt() and 0xFF) or
                             ((lengthBuffer[1].toInt() and 0xFF) shl 8) or
                             ((lengthBuffer[2].toInt() and 0xFF) shl 16) or
                             ((lengthBuffer[3].toInt() and 0xFF) shl 24)

            Log.d("CameraManager", "接收图片文件，大小: ${imageLength} 字节")

            if (imageLength <= 0 || imageLength > 1024 * 1024) {
                Log.w("CameraManager", "图片长度无效: ${imageLength}")
                return null
            }

            val imageBuffer = ByteArray(imageLength)
            var totalReceived = 0

            while (totalReceived < imageLength) {
                val bytesRead = inputStream?.read(imageBuffer, totalReceived, imageLength - totalReceived)
                if (bytesRead == null || bytesRead <= 0) {
                    break
                }
                totalReceived += bytesRead
            }

            if (totalReceived == imageLength) {
                imageBuffer
            } else {
                Log.w("CameraManager", "图片接收不完整，期望 ${imageLength} 字节，实际收到 ${totalReceived} 字节")
                null
            }

        } catch (e: Exception) {
            Log.e("CameraManager", "接收单个图片文件时出错", e)
            null
        }
    }

    private fun generateTimestampList(startTimestamp: String, endTimestamp: String): List<String> {
        if (startTimestamp.length != 13 || endTimestamp.length != 13) {
            throw IllegalArgumentException("时间戳格式错误：需要13位数字 (MMDDHHMMSSsss)")
        }

        if (!startTimestamp.all { it.isDigit() } || !endTimestamp.all { it.isDigit() }) {
            throw IllegalArgumentException("时间戳只能包含数字")
        }

        val startMonth = startTimestamp.substring(0, 2).toInt()
        val startDay = startTimestamp.substring(2, 4).toInt()
        val startHour = startTimestamp.substring(4, 6).toInt()
        val startMinute = startTimestamp.substring(6, 8).toInt()
        val startSecond = startTimestamp.substring(8, 10).toInt()
        val startMillisecond = startTimestamp.substring(10, 13).toInt()

        val endMonth = endTimestamp.substring(0, 2).toInt()
        val endDay = endTimestamp.substring(2, 4).toInt()
        val endHour = endTimestamp.substring(4, 6).toInt()
        val endMinute = endTimestamp.substring(6, 8).toInt()
        val endSecond = endTimestamp.substring(8, 10).toInt()
        val endMillisecond = endTimestamp.substring(10, 13).toInt()

        if (startMonth < 1 || startMonth > 12 || endMonth < 1 || endMonth > 12) {
            throw IllegalArgumentException("月份必须在01-12之间")
        }
        if (startDay < 1 || startDay > 31 || endDay < 1 || endDay > 31) {
            throw IllegalArgumentException("日期必须在01-31之间")
        }
        if (startHour < 0 || startHour > 23 || endHour < 0 || endHour > 23) {
            throw IllegalArgumentException("小时必须在00-23之间")
        }
        if (startMinute < 0 || startMinute > 59 || endMinute < 0 || endMinute > 59) {
            throw IllegalArgumentException("分钟必须在00-59之间")
        }
        if (startSecond < 0 || startSecond > 59 || endSecond < 0 || endSecond > 59) {
            throw IllegalArgumentException("秒必须在00-59之间")
        }
        if (startMillisecond < 0 || startMillisecond > 999 || endMillisecond < 0 || endMillisecond > 999) {
            throw IllegalArgumentException("毫秒必须在000-999之间")
        }

        val timestampList = mutableListOf<String>()

        var currentSecond = startSecond
        var currentMinute = startMinute
        var currentHour = startHour
        var currentDay = startDay
        var currentMonth = startMonth

        while (true) {
            val timestamp = String.format("%02d%02d%02d%02d%02d000",
                currentMonth, currentDay, currentHour, currentMinute, currentSecond)
            timestampList.add(timestamp)

            if (currentMonth == endMonth && currentDay == endDay &&
                currentHour == endHour && currentMinute == endMinute && currentSecond == endSecond) {
                break
            }

            currentSecond++
            if (currentSecond > 59) {
                currentSecond = 0
                currentMinute++
                if (currentMinute > 59) {
                    currentMinute = 0
                    currentHour++
                    if (currentHour > 23) {
                        currentHour = 0
                        currentDay++
                        if (currentDay > 31) {
                            currentDay = 1
                            currentMonth++
                            if (currentMonth > 12) {
                                break
                            }
                        }
                    }
                }
            }
        }

        return timestampList
    }

    private fun formatTimestampForESP(timestamp: String): String {
        if (timestamp.length != 13) {
            throw IllegalArgumentException("时间戳长度必须为13位")
        }

        return String.format("%s-%s-%s-%s-%s-%s",
            timestamp.substring(0, 2),
            timestamp.substring(2, 4),
            timestamp.substring(4, 6),
            timestamp.substring(6, 8),
            timestamp.substring(8, 10),
            timestamp.substring(10, 13)
        )
    }

    private fun createVideoFromImages(imageFiles: List<File>, fps: Int, customFilename: String? = null): Boolean {
        if (imageFiles.isEmpty()) return false

        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var trackIndex = -1
        var muxerStarted = false
        var muxerStopped = false

        try {
            Log.i("CameraManager", "开始使用MediaCodec创建视频，${imageFiles.size}张图片，${fps}fps")

            val firstBitmap = BitmapFactory.decodeFile(imageFiles[0].absolutePath)
            val width = firstBitmap.width
            val height = firstBitmap.height
            firstBitmap.recycle()

            val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val videoDir = File(downloadDir, "video")
            if (!videoDir.exists()) {
                videoDir.mkdirs()
            }

            val videoFile = if (customFilename != null) {
                File(videoDir, "$customFilename.mp4")
            } else {
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                File(videoDir, "esp32_video_$timestamp.mp4")
            }

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar)
                setInteger(MediaFormat.KEY_BIT_RATE, 2000000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)

            muxer = MediaMuxer(videoFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val frameDuration = 1000000L / fps
            var presentationTimeUs = 0L

            for ((index, imageFile) in imageFiles.withIndex()) {
                Log.d("CameraManager", "编码第${index + 1}/${imageFiles.size}帧")

                val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath)
                if (bitmap == null) continue

                val yuvData = bitmapToNV12(bitmap)
                bitmap.recycle()

                val inputBufferIndex = codec.dequeueInputBuffer(10000)
                if (inputBufferIndex >= 0) {
                    val inputBuffer = codec.getInputBuffer(inputBufferIndex)
                    inputBuffer?.clear()
                    inputBuffer?.put(yuvData)

                    val flags = if (index == imageFiles.size - 1) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                    codec.queueInputBuffer(inputBufferIndex, 0, yuvData.size, presentationTimeUs, flags)
                    presentationTimeUs += frameDuration
                }

                var outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, 10000)
                while (outputBufferIndex >= 0) {
                    val outputBuffer = codec.getOutputBuffer(outputBufferIndex)

                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                        bufferInfo.size = 0
                    }

                    if (bufferInfo.size != 0) {
                        outputBuffer?.position(bufferInfo.offset)
                        outputBuffer?.limit(bufferInfo.offset + bufferInfo.size)

                        if (!muxerStarted) {
                            val mediaFormat = codec.outputFormat
                            trackIndex = muxer.addTrack(mediaFormat)
                            muxer.start()
                            muxerStarted = true
                        }

                        muxer.writeSampleData(trackIndex, outputBuffer!!, bufferInfo)
                    }

                    codec.releaseOutputBuffer(outputBufferIndex, false)

                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        break
                    }

                    outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, 10000)
                }
            }

            Log.i("CameraManager", "✅ MediaCodec视频创建成功: ${videoFile.absolutePath}")
            Log.i("CameraManager", "视频信息: ${imageFiles.size}帧, ${fps}fps, 大小: ${videoFile.length()} bytes")
            return true

        } catch (e: Exception) {
            Log.e("CameraManager", "创建视频失败", e)
            return false
        } finally {
            try {
                codec?.stop()
                codec?.release()
            } catch (e: Exception) {
                Log.w("CameraManager", "释放codec失败", e)
            }

            try {
                if (muxerStarted && !muxerStopped) {
                    muxer?.stop()
                    muxerStopped = true
                }
                muxer?.release()
            } catch (e: Exception) {
                Log.w("CameraManager", "释放muxer失败", e)
            }

            try {
                val cacheDir = imageFiles[0].parentFile
                cacheDir?.deleteRecursively()
                Log.d("CameraManager", "已清理缓存图片文件")
            } catch (e: Exception) {
                Log.w("CameraManager", "清理缓存文件失败", e)
            }
        }
    }

    private fun bitmapToNV12(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val argb = IntArray(width * height)
        bitmap.getPixels(argb, 0, width, 0, 0, width, height)

        val yuv = ByteArray(width * height * 3 / 2)
        var yIndex = 0
        var uvIndex = width * height

        for (j in 0 until height) {
            for (i in 0 until width) {
                val c = argb[j * width + i]

                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF

                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128

                yuv[yIndex++] = y.coerceIn(0, 255).toByte()

                if (j % 2 == 0 && i % 2 == 0) {
                    yuv[uvIndex++] = u.coerceIn(0, 255).toByte()
                    yuv[uvIndex++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
        return yuv
    }

    private fun saveImageToFile(imageData: ByteArray, filename: String) {
        try {
            val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val imgDir = File(downloadDir, "img")
            if (!imgDir.exists()) {
                imgDir.mkdirs()
            }

            val file = File(imgDir, filename)
            FileOutputStream(file).use { fos ->
                fos.write(imageData)
            }

            Log.i("CameraManager", "图片已保存到: ${file.absolutePath}")
        } catch (e: Exception) {
            Log.e("CameraManager", "保存图片失败", e)
        }
    }

    // 数据类
    private data class TimestampQueryResult(
        val timestamp: String,
        val savedCount: Int,
        val completionMessage: String?,
        val imageFiles: List<File>? = null
    )
}

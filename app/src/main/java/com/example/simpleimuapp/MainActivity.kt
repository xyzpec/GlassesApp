package com.example.simpleimuapp

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.unit.IntOffset
import androidx.core.app.ActivityCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.simpleimuapp.components.camera.CameraController
import com.example.simpleimuapp.components.chart.ExpandedChartView
import com.example.simpleimuapp.components.chart.TxtPreviewView
import com.example.simpleimuapp.components.file.*
import com.example.simpleimuapp.components.imu.GestureInference
import com.example.simpleimuapp.components.llm.AiDetectionCard
import com.example.simpleimuapp.components.navigation.FileNavigationBar
import com.example.simpleimuapp.components.navigation.PathDisplayBar
import com.example.simpleimuapp.components.dialog.FileManagementDialog
import com.example.simpleimuapp.ui.theme.*
import com.example.simpleimuapp.viewmodel.MainViewModel
import java.io.File
import java.util.*
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper



// Manufacturer data model for IMU sensor
data class ManufacturerData(
    var q0: Float = -1f,
    var q1: Float = -1f,
    var q2: Float = -1f,
    var q3: Float = -1f,
    var gyrX: Float = -1f,
    var gyrY: Float = -1f,
    var gyrZ: Float = -1f
) {
    fun updateFromBytes(data: ByteArray) {
        if (data.size >= 28) { // 7 floats * 4 bytes = 28 bytes
            try {
                val buffer = java.nio.ByteBuffer.wrap(data.sliceArray(0 until 28))
                    .order(java.nio.ByteOrder.LITTLE_ENDIAN)

                q0 = buffer.float.let { if (it.isNaN() || it.isInfinite()) -1f else it }
                q1 = buffer.float.let { if (it.isNaN() || it.isInfinite()) -1f else it }
                q2 = buffer.float.let { if (it.isNaN() || it.isInfinite()) -1f else it }
                q3 = buffer.float.let { if (it.isNaN() || it.isInfinite()) -1f else it }
                gyrX = buffer.float.let { if (it.isNaN() || it.isInfinite()) -1f else it }
                gyrY = buffer.float.let { if (it.isNaN() || it.isInfinite()) -1f else it }
                gyrZ = buffer.float.let { if (it.isNaN() || it.isInfinite()) -1f else it }
            } catch (e: Exception) {
                // If parsing fails, set all values to -1
                q0 = -1f
                q1 = -1f
                q2 = -1f
                q3 = -1f
                gyrX = -1f
                gyrY = -1f
                gyrZ = -1f
            }
        }
    }
}

// Extension function for Float formatting with safety checks
fun Float.format(digits: Int): String {
    return when {
        this.isNaN() -> "-1.000"
        this.isInfinite() -> if (this > 0) "999.999" else "-999.999"
        else -> "%.${digits}f".format(this)
    }
}



class MainActivity : ComponentActivity() {
    // ViewModel reference for callbacks
    private lateinit var mainViewModel: MainViewModel
    private lateinit var gestureInference: GestureInference

    private lateinit var inferenceThread: HandlerThread
    private lateinit var inferenceHandler: Handler
    private var lastRecognitionTime = 0L // 记录上次识别成功的时刻
    private var inferenceCounter = 0     // 推理降频计数器

    private var lastPacketTime = 0L
    private var packetCount = 0
    private var lastPerformanceLogTime = 0L  // 记录上次性能日志输出时间
    private val performanceMonitorHandler = Handler(Looper.getMainLooper())
    private val performanceMonitorRunnable = object : Runnable {
        override fun run() {
            val currentTime = System.currentTimeMillis()
        // 如果距离上次性能日志输出超过2秒(2000ms)，模拟重新订阅
        if (lastPerformanceLogTime > 0 && (currentTime - lastPerformanceLogTime) > 2000) {
                Log.w("PerformanceMonitor", "数据接收超时，自动重新订阅")
            runOnUiThread {
                // 模拟点击取消订阅
                if (mainViewModel.isSubscribedToManufacturer.value) {
                    unsubscribeFromManufacturerName()
                    mainViewModel.updateSubscriptionState(false)
                }
                // 延迟100ms后重新订阅
                performanceMonitorHandler.postDelayed({
                    if (!mainViewModel.isSubscribedToManufacturer.value) {
                        subscribeToManufacturerName()
                        mainViewModel.updateSubscriptionState(true)
                    }
                }, 100)
            }
            }
            // 每200ms检查一次
            performanceMonitorHandler.postDelayed(this, 200)
        }
    }



    private lateinit var bluetoothAdapter: BluetoothAdapter
    private var bluetoothLeScanner: BluetoothLeScanner? = null
    private var bluetoothGatt: BluetoothGatt? = null
    private var manufacturerNameCharacteristic: BluetoothGattCharacteristic? = null
    private var manufacturerNameDescriptor: BluetoothGattDescriptor? = null
    private var foundImuDevice: BluetoothDevice? = null

    private val manufacturerData = ManufacturerData()
    private val mainHandler = Handler(Looper.getMainLooper())

    // BLE connection keep-alive
    private var keepAliveRunnable: Runnable? = null
    private var lastDataReceivedTime = 0L
    private var keepAliveCounter = 0
    private val CONNECTION_TIMEOUT = 3 * 60 * 1000L // 3 minutes (reduced from 5 minutes)
    private val KEEP_ALIVE_INTERVAL = 1 * 60 * 1000L // 1 minute (reduced from 2 minutes)
    private val RESUBSCRIBE_INTERVAL = 5 // Resubscribe every 5 keep-alive cycles (5 minutes)

    // Recording data timeout monitoring
    private var recordingMonitorRunnable: Runnable? = null
    private var lastResubscribeTime = 0L
    private var resubscribeAttempted = false
    private val RECORDING_TIMEOUT_MS = 300L // 120ms timeout for recording
    private val MONITOR_INTERVAL_MS = 5L // Check every 5ms during recording

    // Ring自动流程相关变量
    private var isRingProcessActive = false // 是否正在执行Ring自动流程

    // BLE scan related
    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            super.onScanResult(callbackType, result)
            val device = result.device
            val deviceName = device.name ?: "Unknown"
            val deviceAddress = device.address

            Log.d("BLE", "Found device: $deviceName ($deviceAddress)")

            // Don't auto-connect, just save the device for manual connection
            if (deviceName.contains("IMU", ignoreCase = true) ||
                deviceName.contains("ICM", ignoreCase = true)) {
                Log.d("BLE", "Found IMU device: $deviceName")
                foundImuDevice = device
                runOnUiThread {
                    mainViewModel.updateConnectionStatus("发现: $deviceName")
                    mainViewModel.updateConnectionState(false) // Not connected yet

                    // 如果Ring流程激活，自动连接设备
                    handleRingAutoConnect()
                }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            super.onScanFailed(errorCode)
            Log.e("BLE", "Scan failed with error code: $errorCode")

            // Check if we have an active connection and disconnect if needed
            val hasActiveConnection = bluetoothGatt != null
            if (hasActiveConnection) {
                Log.d("BLE", "Scan failed, disconnecting due to active connection")
                // Execute disconnect logic directly here since ViewModel may not be available
                try {
                    bluetoothGatt?.disconnect()
                    bluetoothGatt?.close()
                    bluetoothGatt = null
                    manufacturerNameCharacteristic = null
                    manufacturerNameDescriptor = null
                    foundImuDevice = null
                } catch (e: Exception) {
                    Log.e("BLE", "Error during emergency disconnect", e)
                }
            }

            runOnUiThread {
                Toast.makeText(this@MainActivity, "扫描失败: $errorCode", Toast.LENGTH_SHORT).show()
                // If we disconnected, update UI state
                if (hasActiveConnection && ::mainViewModel.isInitialized) {
                    mainViewModel.updateConnectionStatus("未连")
                    mainViewModel.updateConnectionState(false)
                    mainViewModel.updateSubscriptionState(false)
                    mainViewModel.updateManufacturerData(ManufacturerData())
                }
            }
        }
    }

    // GATT callback
    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            super.onConnectionStateChange(gatt, status, newState)
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                Log.d("BLE", "Connected to GATT server")
                bluetoothGatt = gatt
                bluetoothGatt?.discoverServices()

                // 如果Ring流程激活，连接成功后会自动继续到订阅步骤
                // (在onServicesDiscovered回调中处理)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                Log.d("BLE", "Disconnected from GATT server")

                // --- 【核心修改】断开时彻底重置 AI 状态 ---
                gestureInference.clearBuffer()
                mainViewModel.updateGestureResult(-1)

                // 断开连接时重置Ring流程状态
                isRingProcessActive = false

                // Stop performance monitoring on disconnect
                performanceMonitorHandler.removeCallbacks(performanceMonitorRunnable)
                lastPerformanceLogTime = 0L

                runOnUiThread {
                    Toast.makeText(this@MainActivity, "连接断开，AI重置", Toast.LENGTH_SHORT).show()
                    disconnect()
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            super.onServicesDiscovered(gatt, status)
            if (status == BluetoothGatt.GATT_SUCCESS) {
                Log.d("BLE", "Services discovered")
                val services = gatt.services
                for (service in services) {
                    Log.d("BLE", "Service: ${service.uuid}")
                    for (characteristic in service.characteristics) {
                        Log.d("BLE", "Characteristic: ${characteristic.uuid}")

                        // Find manufacturer name characteristic
                        if (characteristic.uuid.toString().equals("00002a29-0000-1000-8000-00805f9b34fb", ignoreCase = true) ||
                            characteristic.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) {
                            manufacturerNameCharacteristic = characteristic
                            Log.d("BLE", "Found manufacturer characteristic: ${characteristic.uuid}")
                        }
                    }
                }
                runOnUiThread {
                    mainViewModel.updateConnectionStatus("已连")
                    mainViewModel.updateConnectionState(true)
                    mainViewModel.updateSubscriptionState(false) // Reset subscription state on new connection
                    mainViewModel.updateManufacturerData(ManufacturerData()) // Reset IMU data
                    bluetoothLeScanner?.stopScan(scanCallback) // Stop scanning once connected

                    // 如果Ring流程激活且已连接，自动执行订阅
                    handleRingAutoSubscribe()
                }
            } else {
                Log.e("BLE", "Service discovery failed: $status")
            }
        }

        private var lastPacketTime = 0L
        private var packetCount = 0
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            super.onCharacteristicChanged(gatt, characteristic)
            val currentTime = System.currentTimeMillis()
            lastDataReceivedTime = currentTime

            // --- 1. 频率监控统计 ---
            packetCount++
            if (packetCount >= 60) {
                val duration = (currentTime - lastPacketTime) / 1000.0
                val hz = 60 / duration
                Log.i("Performance", "当前数据接收频率: ${String.format("%.1f", hz)} Hz")
                lastPerformanceLogTime = currentTime  // 更新性能日志时间
                packetCount = 0
                lastPacketTime = currentTime
            }

            val data = characteristic.value
            if (data != null && data.size >= 28) { // 7 floats * 4 bytes = 28 bytes
                manufacturerData.updateFromBytes(data)
                // 【修改点】：只准备陀螺仪数据
                val gArray = floatArrayOf(
                    manufacturerData.gyrX,
                    manufacturerData.gyrY,
                    manufacturerData.gyrZ
                )

                // 1. 将 3 轴数据推入缓冲区
                gestureInference.pushData(gArray)
                inferenceCounter++
                if (inferenceCounter >= 6) { // 每收6个点（约100ms）跑一次推理
                    inferenceHandler.post {
                        val result = gestureInference.doInference()

                        // 第三步：结果过滤与冷却
                        if (result != -1) {
                            val detectTime = System.currentTimeMillis()
                            // 2秒内只允许触发一次有效结果，防止动作没结束重复触发
                            if (detectTime - lastRecognitionTime > 2000) {
                                Log.d("Inference", "！！！动作识别成功: $result ！！！")
                                mainViewModel.updateGestureResult(result)
                                lastRecognitionTime = detectTime
                            }
                        }
                    }
                    inferenceCounter = 0
                }



                // Update ViewModel with new data
                runOnUiThread {
                    mainViewModel.updateManufacturerData(manufacturerData.copy())
                    // Record data if recording is active
                    if (mainViewModel.isRecording.value) {
                        mainViewModel.recordData(manufacturerData.copy())
                    }
                }
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            super.onDescriptorWrite(gatt, descriptor, status)
            if (status == BluetoothGatt.GATT_SUCCESS) {
                Log.d("BLE", "Descriptor write successful")
            } else {
                Log.e("BLE", "Descriptor write failed: $status")
            }
        }
    }

    // Permissions
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            Log.d("Permissions", "All permissions granted")
            checkBluetoothAndScan()
        } else {
            Log.e("Permissions", "Some permissions denied")
            Toast.makeText(this, "需要权限才能使用蓝牙功能", Toast.LENGTH_LONG).show()
        }
    }

    private val manageStorageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (Environment.isExternalStorageManager()) {
                Log.d("Permissions", "Manage external storage permission granted")
            } else {
                Log.e("Permissions", "Manage external storage permission denied")
                Toast.makeText(this, "需要存储权限才能访问文件", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // --- 【新增】初始化后台推理线程 ---
        inferenceThread = HandlerThread("InferenceThread")
        inferenceThread.start()
        inferenceHandler = Handler(inferenceThread.looper)

        // 初始化推理引擎
        gestureInference = GestureInference(this)

        // Initialize Bluetooth
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter
        bluetoothLeScanner = bluetoothAdapter.bluetoothLeScanner

        setContent {
            SimpleIMUAppTheme {
                val viewModel: MainViewModel = viewModel()
                val selectedTxtFileForPreview by viewModel.selectedTxtFileForPreview.collectAsState()

                MainScreen(viewModel)

                // TXT Preview Dialog
                selectedTxtFileForPreview?.let { file ->
                    TxtPreviewView(
                        file = file,
                        onDismiss = { viewModel.closeTxtPreview() }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Clean up any stale BLE connections when app resumes
        cleanupBluetoothState()
        // Note: cleanupStaleConnections is now called in MainScreen composable
        // after ViewModel is properly initialized
        // Removed automatic scanning on resume

        // Refresh file directory when app resumes
        // Note: This will be called after ViewModel is initialized in MainScreen
        // We use a delayed post to ensure MainScreen has been created
        mainHandler.postDelayed({
            if (::mainViewModel.isInitialized) {
                mainViewModel.updatePathAndFiles()
                Log.i("MainActivity", "Refreshed file directory on app resume")

                // Note: ESP server will be started when user clicks connect button
                // This prevents automatic connections that might cause BufferQueue issues
            }
        }, 100) // Small delay to ensure ViewModel is ready
    }

    override fun onPause() {
        super.onPause()
        // Disconnect BLE and stop recording when app goes to background
        // disconnectOnBackground()

        // Stop ESP connections and heartbeat to prevent BufferQueue issues
        try {
            if (::mainViewModel.isInitialized) {
                mainViewModel.stopEspConnection()
                Log.d("MainActivity", "ESP connection stopped on pause")
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Error stopping ESP on pause", e)
        }

        // Stop IMU recording if active
        try {
            if (::mainViewModel.isInitialized && mainViewModel.isRecording.value) {
                mainViewModel.stopRecording()
                Log.d("MainActivity", "IMU recording stopped on pause")
            }
        } catch (e: Exception) {
            Log.e("MainActivity", "Error stopping recording on pause", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Clean up BLE connections when app is destroyed
        inferenceThread.quitSafely()
        cleanupBluetoothState()
    }

    private fun cleanupBluetoothState() {
        // Clean up any active BLE connections and reset all states
        try {
            // Stop keep-alive mechanism
            stopKeepAlive()
            // Stop recording monitor
            stopRecordingMonitor()

            // Stop any ongoing scanning
            bluetoothLeScanner?.stopScan(scanCallback)

            // Disconnect and clean up GATT connection
            if (bluetoothGatt != null) {
                bluetoothGatt?.disconnect()
                bluetoothGatt?.close()
            }

            // Reset all BLE-related variables
            bluetoothGatt = null
            manufacturerNameCharacteristic = null
            manufacturerNameDescriptor = null
            foundImuDevice = null

            Log.d("BLE", "Bluetooth state cleaned up")
        } catch (e: Exception) {
            Log.e("BLE", "Error during bluetooth state cleanup", e)
        }
    }

    private fun disconnectOnBackground() {
        // Disconnect BLE and stop recording when app goes to background
        try {
            // Stop keep-alive first
            stopKeepAlive()

            // Stop recording first if active
            if (::mainViewModel.isInitialized && mainViewModel.isRecording.value) {
                mainViewModel.stopRecording()
                stopRecordingMonitor() // Stop the recording monitor
                Log.d("BLE", "Recording stopped due to app going to background")
            }

            // Disconnect BLE connection
            if (bluetoothGatt != null) {
                // Unsubscribe from notifications first
                if (mainViewModel.isSubscribedToManufacturer.value) {
                    unsubscribeFromManufacturerName()
                }
                bluetoothGatt?.disconnect()
                bluetoothGatt?.close()
                bluetoothGatt = null
                manufacturerNameCharacteristic = null
                manufacturerNameDescriptor = null
                foundImuDevice = null

                // Update ViewModel states
                if (::mainViewModel.isInitialized) {
                    mainViewModel.updateConnectionStatus("未连")
                    mainViewModel.updateConnectionState(false)
                    mainViewModel.updateSubscriptionState(false)
                    mainViewModel.updateManufacturerData(ManufacturerData())
                }

                Log.d("BLE", "BLE disconnected due to app going to background")
            }
        } catch (e: Exception) {
            Log.e("BLE", "Error during background disconnect", e)
        }
    }

    private fun cleanupStaleConnections(viewModel: MainViewModel) {
        // If we have a bluetoothGatt but connection state is disconnected,
        // it means the connection was left in an inconsistent state
        if (bluetoothGatt != null && !viewModel.isConnected.value) {
            Log.d("BLE", "Cleaning up stale BLE connection")
            try {
                bluetoothGatt?.disconnect()
                bluetoothGatt?.close()
            } catch (e: Exception) {
                Log.e("BLE", "Error cleaning up stale connection", e)
            } finally {
                bluetoothGatt = null
                manufacturerNameCharacteristic = null
                manufacturerNameDescriptor = null
                foundImuDevice = null
                // Reset ViewModel states and stop any ongoing recording
                viewModel.updateConnectionStatus("未连")
                viewModel.updateConnectionState(false)
                viewModel.updateSubscriptionState(false) // This will stop recording
                viewModel.updateManufacturerData(ManufacturerData())
            }
        }

        // Additional check: if we're recording but not connected, stop recording
        if (viewModel.isRecording.value && !viewModel.isConnected.value) {
            Log.d("BLE", "Stopping recording due to disconnected state")
            viewModel.stopRecording()
            stopRecordingMonitor() // Stop the recording monitor
        }
    }

    private fun checkPermissionsAndInitialize() {
        val permissions = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(Manifest.permission.BLUETOOTH_SCAN)
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // For Android 11+, we need MANAGE_EXTERNAL_STORAGE for full access to Downloads
            if (!Environment.isExternalStorageManager()) {
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                    intent.data = Uri.parse("package:$packageName")
                    manageStorageLauncher.launch(intent)
                } catch (e: Exception) {
                    // Fallback to settings
                    val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    manageStorageLauncher.launch(intent)
                }
            }
        } else {
            permissions.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        if (permissions.isNotEmpty()) {
            requestPermissionLauncher.launch(permissions.toTypedArray())
        } else {
            checkBluetoothOnly() // Only check bluetooth, don't auto-scan
        }
    }

    private fun checkBluetoothAndScan() {
        if (!bluetoothAdapter.isEnabled) {
            val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            startActivityForResult(enableBtIntent, 1)
        } else {
            startScan()
        }
    }

    private fun checkBluetoothOnly() {
        // Only check if bluetooth is enabled, don't auto-scan
        if (!bluetoothAdapter.isEnabled) {
            val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            startActivityForResult(enableBtIntent, 1)
        }
        // Initialize scanner but don't start scanning
        bluetoothLeScanner = bluetoothAdapter.bluetoothLeScanner
    }

    private fun startScan() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            Log.e("BLE", "Location permission not granted")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED ||
             ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)) {
            Log.e("BLE", "Bluetooth permissions not granted")
            return
        }

        Log.d("BLE", "Starting BLE scan")
        bluetoothLeScanner?.startScan(scanCallback)
        runOnUiThread {
            Toast.makeText(this, "开始扫描IMU设备...", Toast.LENGTH_SHORT).show()
        }
    }

    private fun connectToDevice(device: BluetoothDevice) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            Log.e("BLE", "Bluetooth connect permission not granted")
            return
        }

        Log.d("BLE", "Connecting to device: ${device.address}")
        bluetoothGatt = device.connectGatt(this, false, gattCallback)
    }

    private fun disconnect() {
        // Stop keep-alive before disconnecting
        stopKeepAlive()

        // Unsubscribe from notifications before disconnecting
        if (mainViewModel.isSubscribedToManufacturer.value) {
            unsubscribeFromManufacturerName()
        }

        bluetoothGatt?.disconnect()
        bluetoothGatt?.close()
        bluetoothGatt = null
        manufacturerNameCharacteristic = null
        manufacturerNameDescriptor = null
        foundImuDevice = null // Clear found device
        runOnUiThread {
            mainViewModel.updateConnectionStatus("未连")
            mainViewModel.updateConnectionState(false)
            mainViewModel.updateSubscriptionState(false)
            mainViewModel.updateManufacturerData(ManufacturerData()) // Reset IMU data
        }
    }

    private fun subscribeToManufacturerName() {
        manufacturerNameCharacteristic?.let { characteristic ->
            bluetoothGatt?.setCharacteristicNotification(characteristic, true)
            manufacturerNameDescriptor = characteristic.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
            manufacturerNameDescriptor?.let { descriptor ->
                descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                val success = bluetoothGatt?.writeDescriptor(descriptor)
                Log.d("BLE", "Subscribe to notifications: $success")

                // Start keep-alive mechanism when subscribing
                startKeepAlive()

                // Create gesture log file when subscribing
                createGestureLogFile()

                // Start performance monitoring
                lastPerformanceLogTime = System.currentTimeMillis()
                performanceMonitorHandler.post(performanceMonitorRunnable)
                Log.d("PerformanceMonitor", "Started performance monitoring")
            }
        }
    }

    private fun unsubscribeFromManufacturerName() {
        manufacturerNameCharacteristic?.let { characteristic ->
            bluetoothGatt?.setCharacteristicNotification(characteristic, false)
            manufacturerNameDescriptor?.let { descriptor ->
                descriptor.value = BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
                val success = bluetoothGatt?.writeDescriptor(descriptor)
                Log.d("BLE", "Unsubscribe from notifications: $success")

                // Stop keep-alive mechanism when unsubscribing
                stopKeepAlive()

                // Stop performance monitoring
                performanceMonitorHandler.removeCallbacks(performanceMonitorRunnable)
                lastPerformanceLogTime = 0L
                Log.d("PerformanceMonitor", "Stopped performance monitoring")
            }
        }
    }

    private fun createGestureLogFile() {
        try {
            val baseDir = android.os.Environment.getExternalStorageDirectory()
            val imuRingDir = File(baseDir, "Download/IMURing")

            var currentPath = mainViewModel.currentPath.value
            var userName = ""
            var dateStr = ""

            // Check if current path follows USER/YYYY-MM-DD format
            if (currentPath.isNotEmpty()) {
                val pathParts = currentPath.split("/")
                if (pathParts.size >= 2) {
                    userName = pathParts[0]
                    dateStr = pathParts[1]

                    // Validate date format (YYYY-MM-DD)
                    val datePattern = Regex("^\\d{4}-\\d{2}-\\d{2}$")
                    if (userName.isNotEmpty() && datePattern.matches(dateStr)) {
                        // Path is valid, use existing path
                        Log.i("GestureLog", "Using existing valid path: $currentPath")
                    } else {
                        // Path is invalid, create new path based on current timestamp
                        currentPath = createTimestampBasedPath()
                        Log.i("GestureLog", "Created new path based on timestamp: $currentPath")
                    }
                } else {
                    // Path doesn't have enough parts, create new path
                    currentPath = createTimestampBasedPath()
                    Log.i("GestureLog", "Created new path (insufficient parts): $currentPath")
                }
            } else {
                // No current path, create new path based on timestamp
                currentPath = createTimestampBasedPath()
                Log.i("GestureLog", "Created new path (no existing path): $currentPath")
            }

            // Update ViewModel with the path
            mainViewModel.updateCurrentPath(currentPath)

            // Extract userName and dateStr from the final path
            val pathParts = currentPath.split("/")
            if (pathParts.size >= 2) {
                userName = pathParts[0]
                dateStr = pathParts[1]

                // Create directory if it doesn't exist - use full path
                val userDir = File(imuRingDir, userName)
                val directory = File(userDir, dateStr)
                if (!directory.exists()) {
                    directory.mkdirs()
                    Log.i("GestureLog", "Created directory: ${directory.absolutePath}")
                }

                // Create filename: USER_YYYYMMDD.txt
                val dateFormatted = dateStr.replace("-", "") // Remove dashes
                val fileName = "${userName}_${dateFormatted}.txt"
                val logFile = File(directory, fileName)

                // Create file if it doesn't exist
                if (!logFile.exists()) {
                    logFile.createNewFile()
                    Log.i("GestureLog", "Created gesture log file: ${logFile.absolutePath}")
                } else {
                    Log.i("GestureLog", "Gesture log file already exists: ${logFile.absolutePath}")
                }

                // Set log file in ViewModel
                mainViewModel.setGestureLogFile(logFile)
            }
        } catch (e: Exception) {
            Log.e("GestureLog", "Failed to create gesture log file", e)
        }
    }

    private fun createTimestampBasedPath(): String {
        try {
            val currentTime = System.currentTimeMillis()
            val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
            val dateStr = dateFormat.format(java.util.Date(currentTime))

            // Get current username from ViewModel
            val userName = mainViewModel.userName.value
            val finalUserName = if (userName.isNotEmpty()) userName else "DefaultUser"

            return "$finalUserName/$dateStr"
        } catch (e: Exception) {
            Log.e("GestureLog", "Failed to create timestamp based path", e)
            // Fallback to default
            val dateStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
            return "DefaultUser/$dateStr"
        }
    }

    private fun updateConnectionStatus(status: String) {
        // This will be called from ViewModel
    }

    // BLE connection keep-alive methods
    private fun startKeepAlive() {
        stopKeepAlive() // Stop any existing keep-alive first
        lastDataReceivedTime = System.currentTimeMillis()
        keepAliveCounter = 0

        keepAliveRunnable = object : Runnable {
            override fun run() {
                if (mainViewModel.isSubscribedToManufacturer.value && bluetoothGatt != null) {
                    val currentTime = System.currentTimeMillis()

                    // Check if we haven't received data for too long
                    if (currentTime - lastDataReceivedTime > CONNECTION_TIMEOUT) {
                        Log.w("BLE", "No data received for ${CONNECTION_TIMEOUT / 1000} seconds, refreshing connection")
                        refreshConnection()
                    } else {
                        // Periodic resubscription to prevent notification suspension
                        keepAliveCounter++
                        if (keepAliveCounter >= RESUBSCRIBE_INTERVAL) {
                            Log.d("BLE", "Periodic resubscription to maintain notifications")
                            refreshConnection()
                            keepAliveCounter = 0
                        } else {
                            // Send a keep-alive by reading the characteristic
                            keepConnectionAlive()
                        }
                    }
                }

                // Schedule next check
                mainHandler.postDelayed(this, KEEP_ALIVE_INTERVAL)
            }
        }

        mainHandler.postDelayed(keepAliveRunnable!!, KEEP_ALIVE_INTERVAL)
        Log.d("BLE", "Started BLE connection keep-alive")
    }

    private fun stopKeepAlive() {
        keepAliveRunnable?.let {
            mainHandler.removeCallbacks(it)
            keepAliveRunnable = null
        }
        Log.d("BLE", "Stopped BLE connection keep-alive")
    }

    private fun keepConnectionAlive() {
        // Try to read a characteristic to keep the connection alive
        manufacturerNameCharacteristic?.let { characteristic ->
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
                val success = bluetoothGatt?.readCharacteristic(characteristic)
                Log.d("BLE", "Keep-alive read: $success")
            }
        }
    }

    private fun refreshConnection() {
        Log.d("BLE", "Refreshing BLE connection - resubscribing to notifications")
        runOnUiThread {
            // Temporarily unsubscribe and re-subscribe to refresh the connection
            if (mainViewModel.isSubscribedToManufacturer.value) {
                unsubscribeFromManufacturerName()
                // Wait a moment then re-subscribe to restart notifications
                mainHandler.postDelayed({
                    if (bluetoothGatt != null && mainViewModel.isConnected.value) {
                        subscribeToManufacturerName()
                        Log.d("BLE", "Refreshed subscription - notifications restarted")
                    }
                }, 1500) // Increased delay to ensure unsubscribe completes
            }
        }
    }

    // Recording data timeout monitoring methods
    private fun startRecordingMonitor() {
        stopRecordingMonitor() // Stop any existing monitor first

        lastResubscribeTime = 0L
        resubscribeAttempted = false

        recordingMonitorRunnable = object : Runnable {
            override fun run() {
                if (mainViewModel.isRecording.value) {
                    val currentTime = System.currentTimeMillis()
                    val timeSinceLastData = currentTime - lastDataReceivedTime

                    if (timeSinceLastData > RECORDING_TIMEOUT_MS) {
                        if (!resubscribeAttempted) {
                            // First timeout: try resubscribing
                            Log.w("BLE", "Recording timeout: ${timeSinceLastData}ms since last data, resubscribing...")
                            lastResubscribeTime = currentTime
                            resubscribeAttempted = true
                            refreshConnection()
                        } else {
                            // Already attempted resubscribe, check if it helped
                            val timeSinceResubscribe = currentTime - lastResubscribeTime
                            if (timeSinceResubscribe > 2000) { // Wait 2 seconds after resubscribe
                                Log.e("BLE", "Recording failed: No data received after resubscribe, stopping recording")
                                runOnUiThread {
                                    Toast.makeText(this@MainActivity, "录制失败：数据接收异常，已停止录制", Toast.LENGTH_LONG).show()
                                    mainViewModel.stopRecording()
                                    mainViewModel.updatePathAndFiles()
                                }
                                return
                            }
                        }
                    } else if (resubscribeAttempted) {
                        // Data received after resubscribe, reset the flag
                        resubscribeAttempted = false
                        Log.d("BLE", "Data received after resubscribe, continuing recording")
                    }

                    // Schedule next check
                    mainHandler.postDelayed(this, MONITOR_INTERVAL_MS)
                }
            }
        }

        mainHandler.postDelayed(recordingMonitorRunnable!!, MONITOR_INTERVAL_MS)
        Log.d("BLE", "Started recording data monitor")
    }

    private fun stopRecordingMonitor() {
        recordingMonitorRunnable?.let {
            mainHandler.removeCallbacks(it)
            recordingMonitorRunnable = null
        }
        resubscribeAttempted = false
        Log.d("BLE", "Stopped recording data monitor")
    }

    // 处理Ring自动连接逻辑
    private fun handleRingAutoConnect() {
        if (isRingProcessActive && !mainViewModel.isConnected.value) {
            Log.d("Ring", "Auto-connecting to found device during Ring process")
            bluetoothLeScanner?.stopScan(scanCallback)
            connectToDevice(foundImuDevice!!)
        }
    }

    // 处理Ring自动订阅逻辑
    private fun handleRingAutoSubscribe() {
        if (isRingProcessActive && mainViewModel.isConnected.value && manufacturerNameCharacteristic != null) {
            Log.d("Ring", "Auto-subscribing during Ring process")
            subscribeToManufacturerName()
            mainViewModel.updateSubscriptionState(true)
            isRingProcessActive = false
            Toast.makeText(this@MainActivity, "Ring: 连接流程完成", Toast.LENGTH_LONG).show()
        }
    }

    // Ring按钮：自动完成BLE连接流程（一键执行）
    private fun performRingConnection() {
        // 如果当前已经连接并订阅了，点击Ring按钮就断开连接
        if (mainViewModel.isConnected.value && mainViewModel.isSubscribedToManufacturer.value) {
            Log.d("Ring", "Already connected and subscribed, disconnecting")
            disconnect()
            Toast.makeText(this, "Ring: 断开连接", Toast.LENGTH_SHORT).show()
            return
        }

        if (isRingProcessActive) {
            Log.d("Ring", "Ring process already active, ignoring")
            return
        }

        isRingProcessActive = true
        Log.d("Ring", "Starting automated Ring connection process")

        Toast.makeText(this, "Ring: 开始自动连接流程", Toast.LENGTH_SHORT).show()

        when {
            mainViewModel.isConnected.value && !mainViewModel.isSubscribedToManufacturer.value -> {
                // 已连接但未订阅，直接执行订阅
                Log.d("Ring", "Step 3: Subscribing to notifications")
                subscribeToManufacturerName()
                mainViewModel.updateSubscriptionState(true)
                isRingProcessActive = false
                Toast.makeText(this, "Ring: 连接流程完成", Toast.LENGTH_LONG).show()
            }
            foundImuDevice != null && !mainViewModel.isConnected.value -> {
                // 找到设备但未连接，执行连接
                Log.d("Ring", "Step 2: Connecting to found device")
                bluetoothLeScanner?.stopScan(scanCallback)
                connectToDevice(foundImuDevice!!)
                // 连接将在onConnectionStateChange回调中继续下一步
            }
            else -> {
                // 未找到设备，开始扫描
                Log.d("Ring", "Step 1: Starting scan for devices")
                startScan()
                // 扫描将在onScanResult回调中继续下一步
            }
        }
    }

    @SuppressLint("UnusedMaterialScaffoldPaddingParameter")
    @Composable
    fun MainScreen(viewModel: MainViewModel) {
        // Set ViewModel reference for callbacks
        mainViewModel = viewModel

        val context = LocalContext.current

        // Collect state from ViewModel
        val userName by viewModel.userName.collectAsState()
        val currentPath by viewModel.currentPath.collectAsState()
        val currentAction by viewModel.currentAction.collectAsState()
        val csvFiles by viewModel.csvFiles.collectAsState()
        val txtFiles by viewModel.txtFiles.collectAsState()
        val actionFolders by viewModel.actionFolders.collectAsState()
        val showActionList by viewModel.showActionList.collectAsState()
        val showUserList by viewModel.showUserList.collectAsState()
        val showDateList by viewModel.showDateList.collectAsState()
        val availableUsers by viewModel.availableUsers.collectAsState()
        val availableDates by viewModel.availableDates.collectAsState()
        val isRecording by viewModel.isRecording.collectAsState()
        val connectionStatus by viewModel.connectionStatus.collectAsState()
        val isConnected by viewModel.isConnected.collectAsState()
        val manufacturerData by viewModel.manufacturerData.collectAsState()
        val isSubscribedToManufacturer by viewModel.isSubscribedToManufacturer.collectAsState()
        val showCreateActionDialog by viewModel.showCreateActionDialog.collectAsState()
        val newActionName by viewModel.newActionName.collectAsState()
        val showDeleteActionDialog by viewModel.showDeleteActionDialog.collectAsState()
        val showDeleteCsvConfirmation by viewModel.showDeleteCsvConfirmation.collectAsState()
        val showDeleteSelectedCsvConfirmation by viewModel.showDeleteSelectedCsvConfirmation.collectAsState()
        val showDeleteUserConfirmation by viewModel.showDeleteUserConfirmation.collectAsState()
        val isMultiSelectMode by viewModel.isMultiSelectMode.collectAsState()
        val selectedCsvFiles by viewModel.selectedCsvFiles.collectAsState()
        val isUserMultiSelectMode by viewModel.isUserMultiSelectMode.collectAsState()
        val selectedUsers by viewModel.selectedUsers.collectAsState()
        val isDateMultiSelectMode by viewModel.isDateMultiSelectMode.collectAsState()
        val selectedDateFolders by viewModel.selectedDateFolders.collectAsState()
        val isActionMultiSelectMode by viewModel.isActionMultiSelectMode.collectAsState()
        val selectedActionFolders by viewModel.selectedActionFolders.collectAsState()
        val userCount by viewModel.userCount.collectAsState()
        val dateCount by viewModel.dateCount.collectAsState()
        val actionCount by viewModel.actionCount.collectAsState()
        val csvCount by viewModel.csvCount.collectAsState()
        val userFileCounts by viewModel.userFileCounts.collectAsState()
        val dateFileCounts by viewModel.dateFileCounts.collectAsState()
        val canRecord by viewModel.canRecord.collectAsState()

        // 全局UI锁定状态
        val isUILocked by viewModel.isUILocked.collectAsState()

        // State for record button tip dialog
        var showRecordTipDialog by remember { mutableStateOf(false) }
        var recordTipMessage by remember { mutableStateOf("") }

        // State for file management dialog
        var showFileDialog by remember { mutableStateOf(false) }

        // State for TXT preview

        // Chart view state
        var selectedCsvFileForChart by remember { mutableStateOf<File?>(null) }

        // Auto refresh path on app launch
        LaunchedEffect(Unit) {
            Log.i("MainScreen", "App launched")
            // Clean up any stale BLE connections from previous app sessions
            cleanupStaleConnections(viewModel)
            viewModel.updatePathAndFiles()
        }

        // Note: App resume/refresh is handled in Activity's onResume method

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(8.dp)
        ) {
            // IMU数据显示 (已隐藏)
            /*
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = 4.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 80.dp) // 设置最小高度
                ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "IMU数据",
                        style = MaterialTheme.typography.body1,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )

                    if (isSubscribedToManufacturer) {
                        Text("已订阅", color = androidx.compose.ui.graphics.Color.Green, fontSize = 10.sp)
                    } else {
                        Text("未订阅", color = androidx.compose.ui.graphics.Color.Gray, fontSize = 10.sp)
                    }

                    // Display the 7 float values in two columns
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        // Left column: q0-q3
                        Column {
                            Text("q0: ${manufacturerData.q0.format(3)}", fontSize = 10.sp)
                            Text("q1: ${manufacturerData.q1.format(3)}", fontSize = 10.sp)
                            Text("q2: ${manufacturerData.q2.format(3)}", fontSize = 10.sp)
                            Text("q3: ${manufacturerData.q3.format(3)}", fontSize = 10.sp)
                        }

                        // Right column: gyr values
                        Column {
                            Text("gyrX: ${manufacturerData.gyrX.format(3)}", fontSize = 10.sp)
                            Text("gyrY: ${manufacturerData.gyrY.format(3)}", fontSize = 10.sp)
                            Text("gyrZ: ${manufacturerData.gyrZ.format(3)}", fontSize = 10.sp)
                        }
                    }
                }
                }
            }
            */

            // 减少垂直间距，让组件占用更多空间
            Spacer(modifier = Modifier.height(4.dp))

            // 插入我们做好的 AI 判决卡片
            // 注意：你需要确保当前函数能访问到 'viewModel' 变量
            // 如果没有 viewModel，请在函数参数里加上 (..., viewModel: MainViewModel)

            // 这里为了演示，把当前的陀螺仪数据传进去作为"动作描述"
            val actionDescription = "GyrX: ${manufacturerData.gyrX.format(2)}"

            AiDetectionCard(
                viewModel = viewModel,
                currentImuAction = actionDescription
            )

            // 与上面留的空间相同（4.dp）
            Spacer(modifier = Modifier.height(4.dp))

            // 第一行：状态和按钮
            Card(modifier = Modifier.fillMaxWidth().height(40.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = connectionStatus,
                        style = MaterialTheme.typography.body1,
                        fontSize = 14.sp
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // 隐藏订阅按钮
                        if (false && isConnected && manufacturerNameCharacteristic != null) {
                            Button(
                                onClick = {
                                    if (!isSubscribedToManufacturer) {
                                        subscribeToManufacturerName()
                                        mainViewModel.updateSubscriptionState(true)
                                    } else {
                                        unsubscribeFromManufacturerName()
                                        mainViewModel.updateSubscriptionState(false)
                                    }
                                },
                                enabled = !isUILocked
                            ) {
                                Text(
                                    text = if (isSubscribedToManufacturer) "取消订阅" else "订阅",
                                    fontSize = 12.sp
                                )
                            }
                        }

                        // 隐藏记录按钮
                        if (false) {
                            Button(
                                onClick = {
                                    if (canRecord) {
                                        if (viewModel.isRecording.value) {
                                            viewModel.stopRecording()
                                            stopRecordingMonitor() // Stop the recording monitor
                                            // 停止记录后刷新文件目录
                                            viewModel.updatePathAndFiles()
                                        } else {
                                            viewModel.startRecording()
                                            startRecordingMonitor() // Start the recording monitor
                                        }
            } else {
                // 给出相应的提示
                val pathParts = viewModel.currentPath.value.split("/").filter { it.isNotEmpty() }
                val message = when {
                    !isConnected -> "还没连接"
                    !isSubscribedToManufacturer -> "还没订阅"
                    pathParts.size != 3 || pathParts.getOrNull(2).isNullOrEmpty() -> "没在\$ACTION目录"
                    else -> "无法记录"
                }
                recordTipMessage = message
                showRecordTipDialog = true
            }
                                },
                                enabled = !isUILocked, // 锁定时禁用
                                colors = ButtonDefaults.buttonColors(
                                    backgroundColor = if (isRecording) Color.Green else if (canRecord) MaterialTheme.colors.primary else Color.Gray,
                                    contentColor = Color.White
                                )
                            ) {
                                Text(
                                    text = if (isRecording) "停止记录" else "记录",
                                    fontSize = 12.sp
                                )
                            }
                        }

                        // 隐藏扫描/连接按钮
                        if (false) {
                            Button(
                                onClick = {
                                    when {
                                        isConnected -> disconnect()
                                        foundImuDevice != null -> {
                                            bluetoothLeScanner?.stopScan(scanCallback)
                                            connectToDevice(foundImuDevice!!)
                                        }
                                        else -> {
                                            startScan()
                                            // 扫描后自动触发获取图片
                                            // viewModel.triggerGetPhotoAfterScan()?
                                        }
                                    }
                                },
                                enabled = bluetoothAdapter?.isEnabled == true && !isUILocked
                            ) {
                                Text(
                                    text = when {
                                        isConnected -> stringResource(R.string.disconnect)
                                        foundImuDevice != null -> "连接"
                                        else -> "扫描"
                                    },
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Button(
                            onClick = {
                                // Ring按钮：自动完成整个BLE连接流程
                                performRingConnection()
                            },
                            enabled = bluetoothAdapter?.isEnabled == true && !isUILocked,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp), // 增加按钮高度
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = Color(0xFF2196F3), // 蓝色主题
                                contentColor = Color.White
                            )
                        ) {
                            Text(
                                text = if (isConnected && isSubscribedToManufacturer) "断开Ring" else "Ring",
                                fontSize = 14.sp, // 稍微增大字体
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 第二行：路径显示
            PathDisplayBar(
                currentPath = currentPath,
                showActionList = showActionList,
                currentAction = currentAction,
                userCount = userCount,
                dateCount = dateCount,
                actionCount = actionCount,
                csvCount = csvCount,
                onFileManagementClick = { showFileDialog = true },
                isUILocked = isUILocked
            )


            // Dialogs
            if (showCreateActionDialog) {
                AlertDialog(
                    onDismissRequest = { viewModel.hideCreateActionDialog() },
                    title = { Text(if (showUserList) "创建新用户" else "创建动作文件夹") },
                    text = {
                        OutlinedTextField(
                            value = newActionName,
                            onValueChange = { viewModel.updateNewActionName(it) },
                            label = { Text("文件夹名称") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = { viewModel.confirmCreateAction() },
                            enabled = !isUILocked
                        ) {
                            Text("确认")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { viewModel.hideCreateActionDialog() },
                            enabled = !isUILocked
                        ) {
                            Text("取消")
                        }
                    }
                )
            }

            // Delete Action Dialog
            if (showDeleteActionDialog && currentAction != null) {
                AlertDialog(
                    onDismissRequest = { viewModel.hideDeleteActionDialog() },
                    title = { Text("删除动作文件夹") },
                    text = {
                        Text("确定要删除文件夹 \"$currentAction\" 吗？此操作无法撤销。")
                    },
                    confirmButton = {
                        TextButton(onClick = { viewModel.confirmDeleteAction() }) {
                            Text("确认删除", color = Red600)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.hideDeleteActionDialog() }) {
                            Text("取消")
                        }
                    }
                )
            }

            // Delete CSV File Dialog
            showDeleteCsvConfirmation?.let { file ->
                val filesToDelete = if (isMultiSelectMode && selectedCsvFiles.isNotEmpty()) {
                    selectedCsvFiles
                } else {
                    setOf(file)
                }

                AlertDialog(
                    onDismissRequest = { viewModel.hideDeleteCsvConfirmation() },
                    title = { Text("删除CSV文件") },
                    text = {
                        val fileNames = filesToDelete.joinToString(", ") { it.name }
                        Text("确定要删除 ${filesToDelete.size} 个文件吗？\n$fileNames\n\n此操作无法撤销。")
                    },
                    confirmButton = {
                        TextButton(onClick = { viewModel.confirmDeleteCsvFiles() }) {
                            Text("确认删除", color = Red600)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.hideDeleteCsvConfirmation() }) {
                            Text("取消")
                        }
                    }
                )
            }

            // Delete Selected CSV Files Dialog
            showDeleteSelectedCsvConfirmation?.let { filesToDelete ->
                AlertDialog(
                    onDismissRequest = { viewModel.hideDeleteSelectedCsvConfirmation() },
                    title = { Text("删除CSV文件") },
                    text = {
                        val fileNames = filesToDelete.joinToString(", ") { it.name }
                        Text("确定要删除 ${filesToDelete.size} 个文件吗？\n$fileNames\n\n此操作无法撤销。")
                    },
                    confirmButton = {
                        TextButton(onClick = { viewModel.confirmDeleteSelectedCsvFiles() }) {
                            Text("确认删除", color = Red600)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.hideDeleteSelectedCsvConfirmation() }) {
                            Text("取消")
                        }
                    }
                )
            }

            // Delete User Dialog
            showDeleteUserConfirmation?.let { userName ->
                AlertDialog(
                    onDismissRequest = { viewModel.hideDeleteUserConfirmation() },
                    title = { Text("删除用户") },
                    text = {
                        Text("确定要删除用户 \"$userName\" 吗？此操作无法撤销。")
                    },
                    confirmButton = {
                        TextButton(onClick = { viewModel.confirmDeleteUser() }) {
                            Text("确认删除", color = Red600)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.hideDeleteUserConfirmation() }) {
                            Text("取消")
                        }
                    }
                )
            }

            // Record Button Tip Dialog
            if (showRecordTipDialog) {
                AlertDialog(
                    onDismissRequest = { showRecordTipDialog = false },
                    title = { Text("无法记录") },
                    text = { Text(recordTipMessage) },
                    confirmButton = {
                        TextButton(onClick = { showRecordTipDialog = false }) {
                            Text("确定")
                        }
                    }
                )
            }

            // Chart Dialog
            selectedCsvFileForChart?.let { file ->
                Popup(
                    onDismissRequest = { selectedCsvFileForChart = null },
                    alignment = Alignment.TopCenter,
                    offset = IntOffset(0, 0)
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        elevation = 8.dp
                    ) {
                        ExpandedChartView(file = file)
                    }
                }
            }

            // Camera Controller
            Spacer(modifier = Modifier.height(4.dp))
            CameraController(viewModel = viewModel)

            // File Management Dialog
            if (showFileDialog) {
                FileManagementDialog(
                    viewModel = viewModel,
                    currentPath = currentPath,
                    showActionList = showActionList,
                    currentAction = currentAction,
                    userCount = userCount,
                    dateCount = dateCount,
                    actionCount = actionCount,
                    csvCount = csvCount,
                    txtCount = txtFiles.size,
                    showUserList = showUserList,
                    showDateList = showDateList,
                    availableUsers = availableUsers,
                    availableDates = availableDates,
                    actionFolders = actionFolders,
                    csvFiles = csvFiles,
                    txtFiles = txtFiles,
                    userFileCounts = userFileCounts,
                    dateFileCounts = dateFileCounts,
                    isUserMultiSelectMode = isUserMultiSelectMode,
                    selectedUsers = selectedUsers,
                    isDateMultiSelectMode = isDateMultiSelectMode,
                    selectedDateFolders = selectedDateFolders,
                    isActionMultiSelectMode = isActionMultiSelectMode,
                    selectedActionFolders = selectedActionFolders,
                    isMultiSelectMode = isMultiSelectMode,
                    selectedCsvFiles = selectedCsvFiles,
                    manageStorageLauncher = manageStorageLauncher,
                    onDismiss = { showFileDialog = false },
                    isUILocked = isUILocked,
                    onTxtPreview = { file -> viewModel.selectTxtFileForPreview(file) }
                )
            }

        }

    }
}
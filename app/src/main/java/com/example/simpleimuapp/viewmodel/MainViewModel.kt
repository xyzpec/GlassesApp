package com.example.simpleimuapp.viewmodel


import com.example.simpleimuapp.api.LlmHelper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.simpleimuapp.ManufacturerData
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.*

class MainViewModel(application: Application) : AndroidViewModel(application) {

    // 1. 定义一个私有的可变状态流，默认值为 -1 (表示没有检测到动作)
    private val _currentGesture = MutableStateFlow<Int>(-1)
    // 2. 暴露一个只读的状态流给 UI (Compose) 使用
    val currentGesture: StateFlow<Int> = _currentGesture.asStateFlow()

    // 记录上次触发拍照的时间，用于限制触发频率
    private var lastPhotoTriggerTime = 0L
    private val PHOTO_TRIGGER_INTERVAL = 3000L // 3秒间隔

    fun updateGestureResult(result: Int) {
        if (result != -1) {
            // 记录手势识别结果到文件
            logGestureToFile(result)

            // 检查时间间隔，每3秒只触发一次拍照
            val currentTime = System.currentTimeMillis()
            if (currentTime - lastPhotoTriggerTime >= PHOTO_TRIGGER_INTERVAL) {
                triggerGetPhotoAfterScan()
                lastPhotoTriggerTime = currentTime
                Log.d("MainViewModel", "触发拍照操作")
            } else {
                Log.d("MainViewModel", "拍照触发被限制，距离上次触发时间: ${currentTime - lastPhotoTriggerTime}ms")
            }
        }
    }

    private val context = application.applicationContext
    private val prefs: SharedPreferences = context.getSharedPreferences("imu_app_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_USER_NAME = "user_name"
        private const val APP_ROOT = "IMURing"
        private const val SETTINGS_FILE = "setting.txt"
    }

    // User and path management
    private val _userName = MutableStateFlow(getInitialUserName())
    val userName: StateFlow<String> = _userName.asStateFlow()

    private val _currentPath = MutableStateFlow("")
    val currentPath: StateFlow<String> = _currentPath.asStateFlow()

    private val _currentAction = MutableStateFlow<String?>(null)
    val currentAction: StateFlow<String?> = _currentAction.asStateFlow()

    // UI state
    private val _showUserList = MutableStateFlow(false)
    val showUserList: StateFlow<Boolean> = _showUserList.asStateFlow()

    private val _showDateList = MutableStateFlow(false)
    val showDateList: StateFlow<Boolean> = _showDateList.asStateFlow()

    // Global UI lock state
    private val _isUILocked = MutableStateFlow(false)
    val isUILocked: StateFlow<Boolean> = _isUILocked.asStateFlow()

    fun toggleUILock() {
        _isUILocked.value = !_isUILocked.value
    }

    // Set gesture log file
    fun setGestureLogFile(file: File) {
        gestureLogFile = file
        Log.d("GestureLog", "Gesture log file set to: ${file.absolutePath}")
    }

    // Update current path
    fun updateCurrentPath(path: String) {
        _currentPath.value = path
        Log.d("MainViewModel", "Current path updated to: $path")
    }

    // TXT file preview
    fun selectTxtFileForPreview(file: File) {
        _selectedTxtFileForPreview.value = file
    }

    fun closeTxtPreview() {
        _selectedTxtFileForPreview.value = null
    }

    // Gesture logging file
    private var gestureLogFile: File? = null

    // TXT file preview
    private val _selectedTxtFileForPreview = MutableStateFlow<File?>(null)
    val selectedTxtFileForPreview: StateFlow<File?> = _selectedTxtFileForPreview.asStateFlow()

    // Log gesture to file
    private fun logGestureToFile(gestureResult: Int) {
        try {
            // Get current date and action
            val currentTime = System.currentTimeMillis()
            val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val dateStr = dateFormat.format(Date(currentTime))
            val dateFormatted = dateStr.replace("-", "") // YYYYMMDD format

            val currentAction = _currentAction.value
            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault()).format(Date(currentTime))

            val gestureName = when (gestureResult) {
                1 -> "A"
                2 -> "B"
                else -> "未知"
            }

            val logLine = "$timestamp $gestureName\n"

            if (currentAction != null) {
                // Create action-specific log file: $USER/$YYYY-MM-DD/$ACTION/$YYYYMMDD_$ACTION.txt
                val (_, dateDir, _) = getDirectories()
                val actionDir = File(dateDir, currentAction)

                // Create action directory if it doesn't exist
                if (!actionDir.exists()) {
                    actionDir.mkdirs()
                }

                val logFileName = "${dateFormatted}_$currentAction.txt"
                val actionLogFile = File(actionDir, logFileName)

                // Create file if it doesn't exist
                if (!actionLogFile.exists()) {
                    actionLogFile.createNewFile()
                    Log.i("GestureLog", "Created action log file: ${actionLogFile.absolutePath}")
                }

                actionLogFile.appendText(logLine)
                Log.w("GestureLog", "Logged gesture to action file: $logLine -> ${actionLogFile.absolutePath}")
            } else {
                // Fallback to the old gestureLogFile if no current action
                gestureLogFile?.let { file ->
                    file.appendText(logLine)
                    Log.w("GestureLog", "Logged gesture to fallback file: $logLine -> ${file.absolutePath}")
                }
            }
        } catch (e: Exception) {
            Log.e("GestureLog", "Failed to log gesture to file", e)
        }
    }

    private fun logLLMToFile() {
            try {
                // Get current date and action
                val currentTime = System.currentTimeMillis()
                val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val dateStr = dateFormat.format(Date(currentTime))
                val dateFormatted = dateStr.replace("-", "") // YYYYMMDD format

                val currentAction = _currentAction.value
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault()).format(Date(currentTime))
 

                val logLine = "$timestamp $aiResultText\n"

                if (currentAction != null) {
                    // Create action-specific log file: $USER/$YYYY-MM-DD/$ACTION/$YYYYMMDD_$ACTION.txt
                    val (_, dateDir, _) = getDirectories()
                    val actionDir = File(dateDir, currentAction)

                    // Create action directory if it doesn't exist
                    if (!actionDir.exists()) {
                        actionDir.mkdirs()
                    }

                    val logFileName = "${dateFormatted}_$currentAction.txt"
                    val actionLogFile = File(actionDir, logFileName)

                    // Create file if it doesn't exist
                    if (!actionLogFile.exists()) {
                        actionLogFile.createNewFile()
                        Log.i("GestureLog", "Created action log file: ${actionLogFile.absolutePath}")
                    }

                    actionLogFile.appendText(logLine)
                    Log.w("GestureLog", "Logged gesture to action file: $logLine -> ${actionLogFile.absolutePath}")
                } else {
                    // Fallback to the old gestureLogFile if no current action
                    gestureLogFile?.let { file ->
                        file.appendText(logLine)
                        Log.w("GestureLog", "Logged gesture to fallback file: $logLine -> ${file.absolutePath}")
                    }
                }
            } catch (e: Exception) {
                Log.e("GestureLog", "Failed to log gesture to file", e)
            }
        }

    private val _showActionList = MutableStateFlow(true)
    val showActionList: StateFlow<Boolean> = _showActionList.asStateFlow()

    // Available data
    private val _availableUsers = MutableStateFlow<List<String>>(emptyList())
    val availableUsers: StateFlow<List<String>> = _availableUsers.asStateFlow()

    private val _availableDates = MutableStateFlow<List<String>>(emptyList())
    val availableDates: StateFlow<List<String>> = _availableDates.asStateFlow()

    private val _dateFileCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val dateFileCounts: StateFlow<Map<String, Int>> = _dateFileCounts.asStateFlow()

    private val _actionFolders = MutableStateFlow<List<File>>(emptyList())
    val actionFolders: StateFlow<List<File>> = _actionFolders.asStateFlow()

    private val _csvFiles = MutableStateFlow<List<File>>(emptyList())
    val csvFiles: StateFlow<List<File>> = _csvFiles.asStateFlow()

    private val _txtFiles = MutableStateFlow<List<File>>(emptyList())
    val txtFiles: StateFlow<List<File>> = _txtFiles.asStateFlow()

    // Recording state
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private var csvWriter: java.io.FileWriter? = null
    private var recordingStartTime: Long = 0

    // Connection state
    private val _connectionStatus = MutableStateFlow("未连接")
    val connectionStatus: StateFlow<String> = _connectionStatus.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    // Manufacturer data
    private val _manufacturerData = MutableStateFlow(ManufacturerData())
    val manufacturerData: StateFlow<ManufacturerData> = _manufacturerData.asStateFlow()

    private val _isSubscribedToManufacturer = MutableStateFlow(false)
    val isSubscribedToManufacturer: StateFlow<Boolean> = _isSubscribedToManufacturer.asStateFlow()

    // Computed state for recording capability - will be updated when dependencies change
    private val _canRecord = MutableStateFlow(false)
    val canRecord: StateFlow<Boolean> = _canRecord.asStateFlow()

    private fun updateCanRecord() {
        val pathParts = _currentPath.value.split("/").filter { it.isNotEmpty() }
        _canRecord.value = pathParts.size == 3 && pathParts[2].isNotEmpty() && _isSubscribedToManufacturer.value
    }

    // Dialog states
    private val _showCreateActionDialog = MutableStateFlow(false)
    val showCreateActionDialog: StateFlow<Boolean> = _showCreateActionDialog.asStateFlow()

    private val _newActionName = MutableStateFlow("")
    val newActionName: StateFlow<String> = _newActionName.asStateFlow()

    private val _showDeleteActionDialog = MutableStateFlow(false)
    val showDeleteActionDialog: StateFlow<Boolean> = _showDeleteActionDialog.asStateFlow()

    private val _showDeleteCsvConfirmation = MutableStateFlow<File?>(null)
    val showDeleteCsvConfirmation: StateFlow<File?> = _showDeleteCsvConfirmation.asStateFlow()

    private val _showDeleteSelectedCsvConfirmation = MutableStateFlow<Set<File>?>(null)
    val showDeleteSelectedCsvConfirmation: StateFlow<Set<File>?> = _showDeleteSelectedCsvConfirmation.asStateFlow()

    private val _showDeleteUserConfirmation = MutableStateFlow<String?>(null)
    val showDeleteUserConfirmation: StateFlow<String?> = _showDeleteUserConfirmation.asStateFlow()

    // Multi-select states
    private val _isMultiSelectMode = MutableStateFlow(false)
    val isMultiSelectMode: StateFlow<Boolean> = _isMultiSelectMode.asStateFlow()

    private val _selectedCsvFiles = MutableStateFlow<Set<File>>(emptySet())
    val selectedCsvFiles: StateFlow<Set<File>> = _selectedCsvFiles.asStateFlow()

    private val _isUserMultiSelectMode = MutableStateFlow(false)
    val isUserMultiSelectMode: StateFlow<Boolean> = _isUserMultiSelectMode.asStateFlow()

    private val _selectedUsers = MutableStateFlow<Set<String>>(emptySet())
    val selectedUsers: StateFlow<Set<String>> = _selectedUsers.asStateFlow()

    private val _isDateMultiSelectMode = MutableStateFlow(false)
    val isDateMultiSelectMode: StateFlow<Boolean> = _isDateMultiSelectMode.asStateFlow()

    private val _selectedDateFolders = MutableStateFlow<Set<String>>(emptySet())
    val selectedDateFolders: StateFlow<Set<String>> = _selectedDateFolders.asStateFlow()

    private val _isActionMultiSelectMode = MutableStateFlow(false)
    val isActionMultiSelectMode: StateFlow<Boolean> = _isActionMultiSelectMode.asStateFlow()

    private val _selectedActionFolders = MutableStateFlow<Set<File>>(emptySet())
    val selectedActionFolders: StateFlow<Set<File>> = _selectedActionFolders.asStateFlow()

    // Counts for navigation
    private val _userCount = MutableStateFlow(0)
    val userCount: StateFlow<Int> = _userCount.asStateFlow()

    private val _userFileCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val userFileCounts: StateFlow<Map<String, Int>> = _userFileCounts.asStateFlow()

    private val _dateCount = MutableStateFlow(0)
    val dateCount: StateFlow<Int> = _dateCount.asStateFlow()

    private val _actionCount = MutableStateFlow(0)
    val actionCount: StateFlow<Int> = _actionCount.asStateFlow()

    private val _csvCount = MutableStateFlow(0)
    val csvCount: StateFlow<Int> = _csvCount.asStateFlow()

    // ESP connection state
    private val _isEspConnected = MutableStateFlow(false)
    val isEspConnected: StateFlow<Boolean> = _isEspConnected.asStateFlow()

    private val _isEspRecording = MutableStateFlow(false)
    val isEspRecording: StateFlow<Boolean> = _isEspRecording.asStateFlow()

    private val _isEspHeartbeatActive = MutableStateFlow(false)
    val isEspHeartbeatActive: StateFlow<Boolean> = _isEspHeartbeatActive.asStateFlow()

    // Camera permission state for UI updates
    private val _cameraPermissionGranted = MutableStateFlow(false)
    val cameraPermissionGranted: StateFlow<Boolean> = _cameraPermissionGranted.asStateFlow()

    // ESP connection variables
    private var espSocket: Socket? = null
    private var espServerThread: Thread? = null
    private var heartbeatHandler: Handler? = null
    private val espLock = Any()

    init {
        updatePathAndFiles()
    }

    private fun getInitialUserName(): String {
        val downloadDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        } else {
            @Suppress("DEPRECATION")
            Environment.getExternalStorageDirectory()
        }
        val appRootDir = File(downloadDir, APP_ROOT)
        val settingsFile = File(appRootDir, SETTINGS_FILE)

        return try {
            if (settingsFile.exists()) {
                settingsFile.readText().trim().takeIf { it.isNotBlank() } ?: "admin"
            } else {
                // Fallback to SharedPreferences if settings file doesn't exist
                prefs.getString(KEY_USER_NAME, "admin") ?: "admin"
            }
        } catch (e: Exception) {
            Log.e("MainViewModel", "Error reading settings file", e)
            prefs.getString(KEY_USER_NAME, "admin") ?: "admin"
        }
    }

    private fun saveUserNameToFile(userName: String) {
        val downloadDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        } else {
            @Suppress("DEPRECATION")
            Environment.getExternalStorageDirectory()
        }
        val appRootDir = File(downloadDir, APP_ROOT)
        appRootDir.mkdirs() // Ensure root directory exists
        val settingsFile = File(appRootDir, SETTINGS_FILE)

        try {
            settingsFile.writeText(userName)
        } catch (e: Exception) {
            Log.e("MainViewModel", "Error writing user name to settings file", e)
        }
    }

    fun updateUserName(newName: String) {
        _userName.value = newName
        prefs.edit().putString(KEY_USER_NAME, newName).apply()
        saveUserNameToFile(newName) // Save to file
        _showUserList.value = false
        _showActionList.value = true
        _currentAction.value = null
        updatePathAndFiles()
    }

    fun selectUser(userName: String) {
        _userName.value = userName
        prefs.edit().putString(KEY_USER_NAME, userName).apply()
        saveUserNameToFile(userName) // Save to file
        _showUserList.value = false
        _showActionList.value = true
        _currentAction.value = null
        _csvFiles.value = emptyList() // Clear old files
        _actionFolders.value = emptyList() // Clear old folders
        _availableDates.value = emptyList() // Clear old dates
        updatePathAndFiles()
    }

    fun selectDate(date: String) {
        _showDateList.value = false
        _showActionList.value = true
        _currentAction.value = null
        _csvFiles.value = emptyList() // Clear old files
        _actionFolders.value = emptyList() // Clear old folders
        _currentPath.value = "${_userName.value}/$date" // Set path correctly
        updatePathAndFiles()
    }

    fun navigateToActionList() {
        _showActionList.value = true
        _currentAction.value = null
        _csvFiles.value = emptyList() // Clear old files
        updatePathAndFiles()
    }

    fun selectAction(action: File) {
        _currentAction.value = action.name
        _showActionList.value = false
        _csvFiles.value = emptyList() // Clear old files
        updatePathAndFiles()
    }

    fun getDirectories(): Triple<File, File, File?> {
        val downloadDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        } else {
            @Suppress("DEPRECATION")
            Environment.getExternalStorageDirectory()
        }

        val appRootDir = File(downloadDir, APP_ROOT)
        val userDir = File(appRootDir, _userName.value)

        // Get date from current path, or use today's date if not available
        val pathParts = _currentPath.value.split("/").filter { it.isNotEmpty() }
        val currentDateFromPath = if (pathParts.size >= 2) pathParts[1] else null
        val dateDir = if (currentDateFromPath != null) {
            File(userDir, currentDateFromPath)
        } else {
            // If no date in path, use today's date for directory creation/listing
            val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            File(userDir, dateFormat.format(Date()))
        }

        val actionDir = _currentAction.value?.let { File(dateDir, it) }

        return Triple(userDir, dateDir, actionDir)
    }

    fun updatePathAndFiles() {
        viewModelScope.launch {
            try {
                val (userDir, dateDir, actionDir) = getDirectories()

                // Update available users
                val appRootDir = userDir.parentFile ?: userDir
                val users = appRootDir.listFiles()?.filter { it.isDirectory }?.map { it.name }?.sorted() ?: emptyList()
                _availableUsers.value = users
                _userCount.value = users.size

                // Calculate file count for each user
                val userCounts = mutableMapOf<String, Int>()
                for (user in users) {
                    val userFolder = File(appRootDir, user)
                    val fileCount = userFolder.listFiles()?.filter { it.isDirectory }?.sumOf { dateFolder ->
                        dateFolder.listFiles()?.filter { it.isDirectory }?.sumOf { actionFolder ->
                            actionFolder.listFiles()?.count { it.isFile && (it.name.endsWith(".csv") || it.name.endsWith(".txt")) } ?: 0
                        } ?: 0
                    } ?: 0
                    userCounts[user] = fileCount
                }
                _userFileCounts.value = userCounts

                // Update available dates for current user
                val dates = userDir.listFiles()?.filter { it.isDirectory }?.map { it.name }?.sorted() ?: emptyList()
                _availableDates.value = dates
                _dateCount.value = dates.size

                // Calculate file count for each date
                val dateCounts = mutableMapOf<String, Int>()
                for (date in dates) {
                    val dateFolder = File(userDir, date)
                    val fileCount = dateFolder.listFiles()?.filter { it.isDirectory }?.sumOf { folder ->
                        folder.listFiles()?.count { it.isFile && (it.name.endsWith(".csv") || it.name.endsWith(".txt")) } ?: 0
                    } ?: 0
                    dateCounts[date] = fileCount
                }
                _dateFileCounts.value = dateCounts

                // Update action folders for current date
                val actions = dateDir.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name } ?: emptyList()
                _actionFolders.value = actions
                _actionCount.value = actions.size

                // Update CSV and TXT files for current action or date folder
                val csvs: List<File>
                val txts: List<File>

                if (actionDir != null) {
                    // If we have an action folder, scan files in that folder
                    csvs = actionDir.listFiles()?.filter { it.isFile && it.name.endsWith(".csv") }?.sortedBy { it.name } ?: emptyList()
                    txts = actionDir.listFiles()?.filter { it.isFile && it.name.endsWith(".txt") }?.sortedBy { it.name } ?: emptyList()
                } else {
                    // If no action folder (we're at date level), scan all txt files in all action folders under current date
                    val allTxtFiles = mutableListOf<File>()
                    dateDir.listFiles()?.filter { it.isDirectory }?.forEach { actionFolder ->
                        val actionTxts = actionFolder.listFiles()?.filter { it.isFile && it.name.endsWith(".txt") } ?: emptyList()
                        allTxtFiles.addAll(actionTxts)
                    }
                    csvs = emptyList() // No CSV files at date level
                    txts = allTxtFiles.sortedBy { it.name }
                }

                _csvFiles.value = csvs
                _txtFiles.value = txts
                _csvCount.value = csvs.size

                // Update current path
                val path = when {
                    _currentAction.value != null -> "${_userName.value}/${dateDir.name}/${_currentAction.value}"
                    _showDateList.value -> _userName.value
                    else -> "${_userName.value}/${dateDir.name}"
                }
                _currentPath.value = path

                Log.d("MainViewModel", "Updated path: $path, users: ${users.size}, dates: ${dates.size}, actions: ${actions.size}, csvs: ${csvs.size}")

                updateCanRecord()

            } catch (e: Exception) {
                Log.e("MainViewModel", "Error updating path and files", e)
            }
        }
    }

    // Multi-selection methods for users
    fun enterUserMultiSelectMode() {
        _isUserMultiSelectMode.value = true
        _selectedUsers.value = emptySet()
    }

    fun exitUserMultiSelectMode() {
        _isUserMultiSelectMode.value = false
        _selectedUsers.value = emptySet()
    }

    fun toggleUserSelection(user: String) {
        _selectedUsers.value = if (_selectedUsers.value.contains(user)) {
            _selectedUsers.value - user
        } else {
            _selectedUsers.value + user
        }
    }

    fun deleteSelectedUsers() {
        viewModelScope.launch {
            _selectedUsers.value.forEach { userToDelete ->
                val downloadDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                } else {
                    @Suppress("DEPRECATION")
                    Environment.getExternalStorageDirectory()
                }
                val appRootDir = File(downloadDir, APP_ROOT)
                val userDir = File(appRootDir, userToDelete)
                if (userDir.exists() && userDir.isDirectory) {
                    userDir.deleteRecursively()
                }
            }
            // If current user was deleted, reset to default or first available user
            if (_selectedUsers.value.contains(_userName.value)) {
                val available = getAvailableUsers()
                if (available.isNotEmpty()) {
                    selectUser(available.first())
                } else {
                    // No users left, create default "admin" user
                    createUser("admin")
                }
            }
            exitUserMultiSelectMode()
            updatePathAndFiles()
        }
    }

    // Multi-selection methods for dates
    fun enterDateMultiSelectMode() {
        _isDateMultiSelectMode.value = true
        _selectedDateFolders.value = emptySet()
    }

    fun exitDateMultiSelectMode() {
        _isDateMultiSelectMode.value = false
        _selectedDateFolders.value = emptySet()
    }

    fun toggleDateSelection(date: String) {
        _selectedDateFolders.value = if (_selectedDateFolders.value.contains(date)) {
            _selectedDateFolders.value - date
        } else {
            _selectedDateFolders.value + date
        }
    }

    fun deleteSelectedDateFolders() {
        viewModelScope.launch {
            val (userDir, _, _) = getDirectories()
            _selectedDateFolders.value.forEach { dateToDelete ->
                val dateDir = File(userDir, dateToDelete)
                if (dateDir.exists() && dateDir.isDirectory) {
                    dateDir.deleteRecursively()
                }
            }
            exitDateMultiSelectMode()
            updatePathAndFiles()
        }
    }

    // Multi-selection methods for actions
    fun enterActionMultiSelectMode() {
        _isActionMultiSelectMode.value = true
        _selectedActionFolders.value = emptySet()
    }

    fun exitActionMultiSelectMode() {
        _isActionMultiSelectMode.value = false
        _selectedActionFolders.value = emptySet()
    }

    fun toggleActionFolderSelection(action: File) {
        _selectedActionFolders.value = if (_selectedActionFolders.value.contains(action)) {
            _selectedActionFolders.value - action
        } else {
            _selectedActionFolders.value + action
        }
    }

    fun deleteSelectedActionFolders() {
        viewModelScope.launch {
            _selectedActionFolders.value.forEach { folderToDelete ->
                if (folderToDelete.exists() && folderToDelete.isDirectory) {
                    folderToDelete.deleteRecursively()
                }
            }
            exitActionMultiSelectMode()
            updatePathAndFiles()
        }
    }

    // Multi-selection methods for CSV files
    fun enterMultiSelectMode(file: File) {
        _isMultiSelectMode.value = true
        _selectedCsvFiles.value = setOf(file)
    }

    fun enterCsvMultiSelectMode() {
        _isMultiSelectMode.value = true
        _selectedCsvFiles.value = emptySet() // Start with no files selected
    }

    fun exitMultiSelectMode() {
        _isMultiSelectMode.value = false
        _selectedCsvFiles.value = emptySet()
    }

    fun toggleCsvFileSelection(file: File) {
        _selectedCsvFiles.value = if (_selectedCsvFiles.value.contains(file)) {
            _selectedCsvFiles.value - file
        } else {
            _selectedCsvFiles.value + file
        }
    }

    fun selectAllCsvFiles() {
        _selectedCsvFiles.value = _csvFiles.value.toSet()
    }

    fun selectNoneCsvFiles() {
        _selectedCsvFiles.value = emptySet()
    }

    // User selection methods
    fun selectAllUsers() {
        _selectedUsers.value = _availableUsers.value.toSet()
    }

    fun selectNoneUsers() {
        _selectedUsers.value = emptySet()
    }

    // Date selection methods
    fun selectAllDates() {
        _selectedDateFolders.value = _availableDates.value.toSet()
    }

    fun selectNoneDates() {
        _selectedDateFolders.value = emptySet()
    }

    // Action folder selection methods
    fun selectAllActionFolders() {
        _selectedActionFolders.value = _actionFolders.value.toSet()
    }

    fun selectNoneActionFolders() {
        _selectedActionFolders.value = emptySet()
    }

    private fun deleteSelectedCsvFilesInternal() {
        viewModelScope.launch {
            _selectedCsvFiles.value.forEach { fileToDelete ->
                if (fileToDelete.exists()) {
                    fileToDelete.delete()
                }
            }
            exitMultiSelectMode()
            updatePathAndFiles()
        }
    }

    fun deleteSelectedCsvFiles() {
        if (_selectedCsvFiles.value.isNotEmpty()) {
            showDeleteSelectedCsvConfirmation()
        }
    }

    // Dialog methods
    fun showCreateUserDialog() {
        _showCreateActionDialog.value = true
        _newActionName.value = ""
    }

    fun showCreateActionDialog() {
        _showCreateActionDialog.value = true
        _newActionName.value = ""
    }

    fun hideCreateActionDialog() {
        _showCreateActionDialog.value = false
        _newActionName.value = ""
    }

    fun updateNewActionName(name: String) {
        _newActionName.value = name
    }

    fun confirmCreateAction() {
        val name = _newActionName.value.trim()
        if (name.isNotEmpty()) {
            if (_showUserList.value) {
                createUser(name)
            } else {
                createAction(name)
            }
        }
        hideCreateActionDialog()
    }

    private fun createUser(userName: String) {
        viewModelScope.launch {
            try {
                val downloadDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                } else {
                    @Suppress("DEPRECATION")
                    Environment.getExternalStorageDirectory()
                }
                val appRootDir = File(downloadDir, APP_ROOT)
                val userDir = File(appRootDir, userName)
                userDir.mkdirs()
                updatePathAndFiles()
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error creating user", e)
            }
        }
    }

    private fun createAction(actionName: String) {
        viewModelScope.launch {
            try {
                val (_, dateDir, _) = getDirectories()
                val actionDir = File(dateDir, actionName)
                actionDir.mkdirs()
                updatePathAndFiles()
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error creating action", e)
            }
        }
    }

    fun showDeleteActionDialog() {
        _showDeleteActionDialog.value = true
    }

    fun hideDeleteActionDialog() {
        _showDeleteActionDialog.value = false
    }

    fun confirmDeleteAction() {
        viewModelScope.launch {
            try {
                val (_, _, actionDir) = getDirectories()
                actionDir?.let { dir ->
                    if (dir.exists() && dir.isDirectory) {
                        dir.deleteRecursively()
                        _currentAction.value = null
                        _showActionList.value = true
                        updatePathAndFiles()
                    }
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error deleting action", e)
            }
            hideDeleteActionDialog()
        }
    }

    fun showDeleteCsvConfirmation(file: File) {
        _showDeleteCsvConfirmation.value = file
    }

    fun hideDeleteCsvConfirmation() {
        _showDeleteCsvConfirmation.value = null
    }

    fun confirmDeleteCsvFiles() {
        deleteSelectedCsvFiles()
        hideDeleteCsvConfirmation()
    }

    fun showDeleteSelectedCsvConfirmation() {
        _showDeleteSelectedCsvConfirmation.value = _selectedCsvFiles.value
    }

    fun hideDeleteSelectedCsvConfirmation() {
        _showDeleteSelectedCsvConfirmation.value = null
    }

    fun confirmDeleteSelectedCsvFiles() {
        deleteSelectedCsvFilesInternal()
        hideDeleteSelectedCsvConfirmation()
    }

    fun showDeleteUserConfirmation(userName: String) {
        _showDeleteUserConfirmation.value = userName
    }

    fun hideDeleteUserConfirmation() {
        _showDeleteUserConfirmation.value = null
    }

    fun confirmDeleteUser() {
        _showDeleteUserConfirmation.value?.let { userName ->
            viewModelScope.launch {
                try {
                    val downloadDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    } else {
                        @Suppress("DEPRECATION")
                        Environment.getExternalStorageDirectory()
                    }
                    val appRootDir = File(downloadDir, APP_ROOT)
                    val userDir = File(appRootDir, userName)
                    if (userDir.exists() && userDir.isDirectory) {
                        userDir.deleteRecursively()
                        // If current user was deleted, reset to default or first available user
                        if (userName == _userName.value) {
                            val available = getAvailableUsers()
                            if (available.isNotEmpty()) {
                                selectUser(available.first())
                            } else {
                                // No users left, create default "admin" user
                                createUser("admin")
                            }
                        }
                        updatePathAndFiles()
                    }
                } catch (e: Exception) {
                    Log.e("MainViewModel", "Error deleting user", e)
                }
                hideDeleteUserConfirmation()
            }
        }
    }

    private fun getAvailableUsers(): List<String> {
        return try {
            val downloadDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            } else {
                @Suppress("DEPRECATION")
                Environment.getExternalStorageDirectory()
            }
            val appRootDir = File(downloadDir, APP_ROOT)
            appRootDir.listFiles()?.filter { it.isDirectory }?.map { it.name }?.sorted() ?: emptyList()
        } catch (e: Exception) {
            Log.e("MainViewModel", "Error getting available users", e)
            emptyList()
        }
    }

    // Navigation methods
    fun showUserList() {
        // Stop recording if navigating away from ACTION path
        if (_isRecording.value) {
            stopRecording()
        }

        _showUserList.value = true
        _showDateList.value = false
        _showActionList.value = false
        _currentAction.value = null
        updatePathAndFiles()
    }

    fun showDateList() {
        // Stop recording if navigating away from ACTION path
        if (_isRecording.value) {
            stopRecording()
        }

        _showDateList.value = true
        _showUserList.value = false
        _showActionList.value = false
        _currentAction.value = null
        updatePathAndFiles()
    }

    // Connection status methods
    fun updateConnectionStatus(status: String) {
        _connectionStatus.value = status
    }

    fun updateConnectionState(connected: Boolean) {
        _isConnected.value = connected
    }

    fun updateManufacturerData(data: ManufacturerData) {
        _manufacturerData.value = data
    }

    fun updateSubscriptionState(subscribed: Boolean) {
        _isSubscribedToManufacturer.value = subscribed
        // Stop recording if subscription is cancelled
        if (!subscribed && _isRecording.value) {
            stopRecording()
        }
        updateCanRecord()
    }

    // Recording methods

    fun startRecording() {
        if (!canRecord.value || _isRecording.value) return

        try {
            val pathParts = _currentPath.value.split("/").filter { it.isNotEmpty() }
            val user = pathParts[0]
            val date = pathParts[1]
            val action = pathParts[2]

            val baseDir = File(Environment.getExternalStorageDirectory(), "Download/IMURing")
            val userDir = File(baseDir, user)
            val dateDir = File(userDir, date)
            val actionDir = File(dateDir, action)

            // Create directory if it doesn't exist
            actionDir.mkdirs()

            // Create filename with current time
            val timeFormat = SimpleDateFormat("HH_mm_ss", Locale.getDefault())
            val currentTime = timeFormat.format(Date())
            val fileName = "${currentTime}.csv"
            val csvFile = File(actionDir, fileName)

            csvWriter = java.io.FileWriter(csvFile)
            csvWriter?.write("timestamp,q0,q1,q2,q3,gyr_x,gyr_y,gyr_z\n")
            csvWriter?.flush()

            recordingStartTime = System.currentTimeMillis()
            _isRecording.value = true

            Log.d("MainViewModel", "Started recording to: ${csvFile.absolutePath}")
        } catch (e: Exception) {
            Log.e("MainViewModel", "Failed to start recording", e)
        }
    }

    fun stopRecording() {
        if (!_isRecording.value) return

        _isRecording.value = false // Set state first to prevent further writes

        try {
            csvWriter?.flush() // Ensure any buffered data is written
            csvWriter?.close()
            Log.d("MainViewModel", "Stopped recording")
        } catch (e: Exception) {
            Log.e("MainViewModel", "Failed to stop recording", e)
        } finally {
            csvWriter = null
            recordingStartTime = 0
        }
    }

    // Helper function to format float values safely
    private fun Float.formatSafely(): String {
        return when {
            this.isNaN() -> "-1.000"
            this.isInfinite() -> if (this > 0) "999.999" else "-999.999"
            else -> "%.3f".format(this)  // 保存3位小数
        }
    }

    fun recordData(data: ManufacturerData) {
        if (!_isRecording.value || csvWriter == null) return

        try {
            val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault()).format(Date())
            val line = "$timestamp,${data.q0.formatSafely()},${data.q1.formatSafely()},${data.q2.formatSafely()},${data.q3.formatSafely()},${data.gyrX.formatSafely()},${data.gyrY.formatSafely()},${data.gyrZ.formatSafely()}\n"
            csvWriter?.write(line)
            csvWriter?.flush()
        } catch (e: Exception) {
            Log.e("MainViewModel", "Failed to record data", e)
            // If writing fails, stop recording to prevent further issues
            try {
                stopRecording()
            } catch (stopException: Exception) {
                Log.e("MainViewModel", "Failed to stop recording after write error", stopException)
            }
        }
    }

    // Permission methods
    fun hasManageExternalStoragePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true // For older versions, assume permission is granted
        }
    }

    fun requestManageExternalStoragePermission(launcher: ActivityResultLauncher<Intent>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                intent.data = android.net.Uri.parse("package:${context.packageName}")
                launcher.launch(intent)
            } catch (e: Exception) {
                val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                launcher.launch(intent)
            }
        }
    }

    // ESP连接管理方法 - 服务器模式
    fun startEspServer() {
        synchronized(espLock) {
            if (espServerThread?.isAlive == true) {
                Log.d("ESP", "ESP服务器已在运行")
                return
            }

            espServerThread = thread(start = true) {
                runEspServer()
            }
            Log.i("ESP", "ESP服务器已启动，等待ESP客户端连接...")
        }
    }

    fun startEspHeartbeat() {
        if (_isEspConnected.value) {
            startHeartbeat()
            Log.i("ESP", "ESP心跳已启动")
        } else {
            Log.w("ESP", "ESP未连接，无法启动心跳")
        }
    }

    fun stopEspConnection() {
        synchronized(espLock) {
            _isEspConnected.value = false
            _isEspRecording.value = false

            stopHeartbeat()
            closeEspSocket()
            Log.i("ESP", "ESP连接已断开")
        }
    }

    fun toggleEspRecording() {
        synchronized(espLock) {
            if (!_isEspConnected.value) {
                Log.w("ESP", "ESP未连接，无法切换录制状态")
                return
            }

            val newRecordingState = !_isEspRecording.value
            val command = if (newRecordingState) "s" else "e"

            if (sendEspCommand(command)) {
                _isEspRecording.value = newRecordingState
                Log.i("ESP", "录制状态切换: ${if (newRecordingState) "开始" else "停止"}")
            } else {
                Log.e("ESP", "发送命令失败: $command")
            }
        }
    }

    private fun runEspServer() {
        val serverPort = 9090

        Log.i("ESP", "启动ESP服务器，监听端口 $serverPort...")

        // 获取本地网络信息
        try {
            val connectivityManager = getApplication<Application>()
                .getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val network = connectivityManager.activeNetwork
            val linkProperties = connectivityManager.getLinkProperties(network)

            Log.i("ESP", "服务器网络信息:")
            Log.i("ESP", "  本地IP: ${linkProperties?.linkAddresses?.joinToString { it.address.hostAddress ?: "unknown" } ?: "unknown"}")
            Log.i("ESP", "  DNS: ${linkProperties?.dnsServers?.joinToString { it.hostAddress ?: "unknown" } ?: "unknown"}")
            Log.i("ESP", "  监听端口: $serverPort")

        } catch (e: Exception) {
            Log.w("ESP", "无法获取本地网络信息: ${e.message}")
        }

        var serverSocket: ServerSocket? = null

        try {
            serverSocket = ServerSocket(serverPort)
            serverSocket.soTimeout = 0 // 无限等待连接

            Log.i("ESP", "服务器已启动，等待ESP客户端连接...")

            while (!Thread.currentThread().isInterrupted) {
                try {
                    Log.d("ESP", "等待ESP客户端连接...")
                    val clientSocket = serverSocket.accept()

                    Log.i("ESP", "ESP客户端已连接: ${clientSocket.inetAddress.hostAddress}")

                    synchronized(espLock) {
                        closeEspSocket() // 关闭旧连接
                        espSocket = clientSocket
                        _isEspConnected.value = true
                    }

                    // 监听连接状态
                    listenForDisconnection()

                    // 等待连接断开后继续监听
                    while (_isEspConnected.value && !Thread.currentThread().isInterrupted) {
                        Thread.sleep(1000)
                    }

                    Log.i("ESP", "ESP客户端断开，继续等待新连接...")

                } catch (e: Exception) {
                    if (!Thread.currentThread().isInterrupted) {
                        Log.e("ESP", "处理客户端连接时出错", e)

                        // 记录详细的错误信息
                        val timestamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.getDefault())
                            .format(java.util.Date())

                        Log.w("ESP", "=== 客户端连接错误详细信息 ===")
                        Log.w("ESP", "时间戳: $timestamp")
                        Log.w("ESP", "服务器端口: $serverPort")
                        Log.w("ESP", "异常类型: ${e.javaClass.simpleName}")
                        Log.w("ESP", "异常信息: ${e.message}")
                        Log.w("ESP", "错误详情", e)

                        Thread.sleep(2000) // 等待2秒后继续
                    }
                }
            }

        } catch (e: Exception) {
            Log.e("ESP", "启动ESP服务器失败", e)
        } finally {
            try {
                serverSocket?.close()
            } catch (e: IOException) {
                Log.e("ESP", "关闭服务器套接字失败", e)
            }
        }
    }

    private fun getWiFiSSID(): String {
        return try {
            val connectivityManager = getApplication<Application>()
                .getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val network = connectivityManager.activeNetwork
            val capabilities = connectivityManager.getNetworkCapabilities(network)

            if (capabilities?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true) {
                // 无法直接获取SSID，需要其他权限
                "WiFi网络 (SSID未知)"
            } else {
                "非WiFi网络"
            }
        } catch (e: Exception) {
            "无法获取WiFi信息: ${e.message}"
        }
    }

    private fun listenForDisconnection() {
        thread(start = true) {
            try {
                val buffer = ByteArray(1024)
                while (_isEspConnected.value && !Thread.currentThread().isInterrupted) {
                    try {
                        val bytesRead = espSocket?.getInputStream()?.read(buffer)
                        if (bytesRead == -1) {
                            // 连接断开
                            break
                        }
                    } catch (e: IOException) {
                        // 连接断开或出错
                        break
                    }
                }
            } catch (e: Exception) {
                Log.e("ESP", "监听断开连接时出错", e)
            } finally {
                synchronized(espLock) {
                    if (_isEspConnected.value) {
                        Log.w("ESP", "ESP连接断开")

                        // 发送"e"命令停止录制（如果心跳正在运行）
                        if (_isEspHeartbeatActive.value) {
                            try {
                                val commandSent = sendEspCommand("e")
                                if (commandSent) {
                                    Log.i("ESP", "连接断开时已发送停止录制命令")
                                } else {
                                    Log.w("ESP", "连接断开时发送停止录制命令失败")
                                }
                            } catch (e: Exception) {
                                Log.w("ESP", "连接断开时发送停止录制命令异常", e)
                            }
                        }

                        _isEspConnected.value = false
                        _isEspRecording.value = false
                        stopHeartbeat()
                        closeEspSocket()
                    }
                }
            }
        }
    }

    private fun startHeartbeat() {
        synchronized(espLock) {
            if (heartbeatHandler != null) return

            heartbeatHandler = Handler(Looper.getMainLooper())
            val heartbeatRunnable = object : Runnable {
                override fun run() {
                    if (_isEspConnected.value && _isEspHeartbeatActive.value) {
                        // 在后台线程中执行网络操作，避免NetworkOnMainThreadException
                        thread(start = true) {
                            try {
                                if (sendEspCommand("s")) {
                                    // 心跳成功，静默处理
                                }
                            } catch (e: Exception) {
                                Log.w("ESP", "心跳失败", e)
                            }
                        }

                        // 5秒后再次执行（如果仍然连接且心跳激活）
                        heartbeatHandler?.postDelayed(this, 5000)
                    }
                }
            }

            heartbeatHandler?.post(heartbeatRunnable)
            _isEspHeartbeatActive.value = true
            Log.d("ESP", "心跳连接已启动")
        }
    }

    private fun stopHeartbeat() {
        synchronized(espLock) {
            heartbeatHandler?.removeCallbacksAndMessages(null)
            heartbeatHandler = null
            _isEspHeartbeatActive.value = false
            Log.d("ESP", "心跳连接已停止")
        }
    }

    private fun sendEspCommand(command: String): Boolean {
        synchronized(espLock) {
            return try {
                espSocket?.getOutputStream()?.write(command.toByteArray(Charsets.UTF_8))
                espSocket?.getOutputStream()?.flush()
                Log.d("ESP", "发送命令: $command")
                true
            } catch (e: Exception) {
                Log.e("ESP", "发送命令失败: $command", e)
                false
            }
        }
    }

    private fun closeEspSocket() {
        synchronized(espLock) {
            try {
                espSocket?.close()
                Log.d("ESP", "ESP socket closed successfully")
            } catch (e: Exception) {
                Log.w("ESP", "关闭ESP套接字时出错", e)
            } finally {
                espSocket = null
            }
        }
    }

    fun updateCameraPermissionStatus(granted: Boolean) {
        _cameraPermissionGranted.value = granted
    }

    suspend fun sendTestCommand(basePath: String): Boolean = withContext(Dispatchers.IO) {
        // 第一步：发送 e 命令停止录制
        val sendSuccess = sendEspCommand("e")
        if (!sendSuccess) {
            Log.e("ESP", "e命令发送失败")
            return@withContext false
        }

        Log.i("ESP", "e命令发送成功，正在等待响应...")

        // 接收 e 命令响应
        try {
            val buffer = ByteArray(1024)
            val inputStream = espSocket?.getInputStream()
            val bytesRead = inputStream?.read(buffer, 0, buffer.size)

            if (bytesRead != null && bytesRead > 0) {
                val response = String(buffer, 0, bytesRead, Charsets.UTF_8).trim()
                Log.d("ESP", "收到e命令响应: $response")

                if (response == "STOP_OK") {
                    Log.i("ESP", "录制已停止")
                } else {
                    Log.w("ESP", "停止录制响应: $response")
                    return@withContext false
                }
            } else {
                Log.e("ESP", "接收e命令响应失败: 读取到0字节")
                return@withContext false
            }
        } catch (e: Exception) {
            Log.e("ESP", "接收e命令响应失败", e)
            return@withContext false
        }

        // 第二步：发送 t=01-20-12-52-32 命令
        val timestamp = "01-20-12-52-32"
        val timestampCmd = "t=$timestamp"
        val timestampSendSuccess = sendEspCommand(timestampCmd)
        if (!timestampSendSuccess) {
            Log.e("ESP", "t命令发送失败")
            return@withContext false
        }

        Log.i("ESP", "t命令发送成功")

        // 第三步：发送 c 命令开始录制
        val recordSendSuccess = sendEspCommand("c")
        if (!recordSendSuccess) {
            Log.e("ESP", "c命令发送失败")
            return@withContext false
        }

        Log.i("ESP", "c命令发送成功")

        // 第四步：等待一段时间让ESP开始录制
        delay(2000)

        // 第五步：发送 e 命令停止录制
        val stopSendSuccess = sendEspCommand("e")
        if (!stopSendSuccess) {
            Log.e("ESP", "第二次e命令发送失败")
            return@withContext false
        }

        Log.i("ESP", "第二次e命令发送成功")

        // 第六步：等待停止录制响应
        try {
            val buffer2 = ByteArray(1024)
            val inputStream2 = espSocket?.getInputStream()
            val bytesRead2 = inputStream2?.read(buffer2, 0, buffer2.size)

            if (bytesRead2 != null && bytesRead2 > 0) {
                val response2 = String(buffer2, 0, bytesRead2, Charsets.UTF_8).trim()
                Log.d("ESP", "收到第二次e命令响应: $response2")

                if (response2 == "STOP_OK") {
                    Log.i("ESP", "测试录制完成")
                    return@withContext true
                } else {
                    Log.w("ESP", "第二次停止录制响应: $response2")
                    return@withContext false
                }
            } else {
                Log.e("ESP", "接收第二次e命令响应失败: 读取到0字节")
                return@withContext false
            }
        } catch (e: Exception) {
            Log.e("ESP", "接收第二次e命令响应失败", e)
            return@withContext false
        }
    }

    override fun onCleared() {
        super.onCleared()
        // Clean up ESP connections when ViewModel is cleared
        try {
            stopEspConnection()
            Log.d("MainViewModel", "ESP connections cleaned up in onCleared")
        } catch (e: Exception) {
            Log.e("MainViewModel", "Error cleaning up ESP connections", e)
        }

        // Stop any ongoing recording
        try {
            if (_isRecording.value) {
                stopRecording()
                Log.d("MainViewModel", "Recording stopped in onCleared")
            }
        } catch (e: Exception) {
            Log.e("MainViewModel", "Error stopping recording", e)
        }
    }

    // 接收到的图片数据
    private val _receivedPhoto = MutableStateFlow<Bitmap?>(null)
    val receivedPhoto: StateFlow<Bitmap?> = _receivedPhoto.asStateFlow()

    // CameraManager引用 (用于外部调用获取图片)
    private var cameraManager: Any? = null

    fun setCameraManager(manager: Any) {
        cameraManager = manager
    }

    fun triggerGetPhotoAfterScan() {
        cameraManager?.let { manager ->
            try {
                // 使用反射调用CameraManager的getCurrentPhoto方法
                val method = manager.javaClass.getDeclaredMethod("getCurrentPhoto")
                method.invoke(manager)
                Log.d("MainViewModel", "已触发获取图片操作")
            } catch (e: Exception) {
                Log.e("MainViewModel", "触发获取图片失败", e)
            }
        } ?: Log.w("MainViewModel", "CameraManager未设置，无法触发获取图片")
    }


    fun triggerStartRecording() {
        cameraManager?.let { manager ->
            try {
                // 使用反射调用CameraManager的startRecording方法
                val method = manager.javaClass.getDeclaredMethod("startRecording")
                method.invoke(manager)
                Log.d("MainViewModel", "已触发获取startRecording操作")
            } catch (e: Exception) {
                Log.e("MainViewModel", "触发获取startRecording失败", e)
            }
        } ?: Log.w("MainViewModel", "CameraManager未设置，无法触发startRecording")
    }

    // 1. 状态变量 (让 UI 知道当前发生了什么)
    var aiResultText by mutableStateOf("等待触发...")
        private set

    var isAiAnalyzing by mutableStateOf(false)
        private set

    // 更新接收到的照片数据
    fun updateReceivedPhoto(bitmap: Bitmap) {
        _receivedPhoto.value = bitmap
    }

    // 请求从ESP获取照片
    fun requestPhotoFromEsp() {
//        if (!_isEspConnected.value) {
//            Log.w("ESP", "ESP未连接，无法获取照片")
//            return
//        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                Log.d("ESP", "发送p命令请求照片")

                // 发送p命令
                val commandSent = sendEspCommand("p")
                if (!commandSent) {
                    Log.e("ESP", "发送p命令失败")
                    return@launch
                }

                // 等待ESP32处理命令
                delay(100)

                // 接收4字节长度数据
                val lengthBuffer = ByteArray(4)
                val espSocket = synchronized(espLock) { espSocket }
                val inputStream = espSocket?.getInputStream()

                Log.d("ESP", "开始接收图片长度数据...")

                val bytesRead = inputStream?.read(lengthBuffer, 0, 4) ?: -1
                if (bytesRead != 4) {
                    Log.e("ESP", "接收图片长度数据失败: 期望4字节，收到${bytesRead}字节")
                    return@launch
                }

                // 调试：打印接收到的原始长度数据
                val lengthHex = lengthBuffer.joinToString(" ") { String.format("%02X", it) }
                Log.d("ESP", "接收到的长度数据: [${lengthHex}] (长度: ${lengthBuffer.size})")

                // 尝试不同的字节序解析
                val littleEndian = java.nio.ByteBuffer.wrap(lengthBuffer).order(java.nio.ByteOrder.LITTLE_ENDIAN).int
                val bigEndian = java.nio.ByteBuffer.wrap(lengthBuffer).order(java.nio.ByteOrder.BIG_ENDIAN).int
                Log.d("ESP", "小端解析: ${littleEndian}, 大端解析: ${bigEndian}")

                // ESP32是小端架构，但让我们尝试大端格式，因为Python的struct.unpack('<L', ...)返回的是正确的值
                // 从Python代码看，ESP发送的是小端格式，但Java的解析可能有问题
                val dataLengthLong = java.nio.ByteBuffer.wrap(lengthBuffer)
                    .order(java.nio.ByteOrder.BIG_ENDIAN)  // 尝试大端格式
                    .int.toLong() and 0xFFFFFFFFL // 转换为无符号32位整数

                Log.d("ESP", "使用大端格式解析的图片大小: ${dataLengthLong} 字节")

                // 检查数据长度是否合理
                if (dataLengthLong <= 0 || dataLengthLong > 5 * 1024 * 1024) { // 0字节或超过5MB
                    Log.e("ESP", "解析的图片大小异常: ${dataLengthLong}，不在合理范围内(1-5MB)")
                    return@launch
                }

                val dataLength = dataLengthLong.toInt() // 转换为Int用于数组大小

                Log.d("ESP", "解析的图片大小: ${dataLength} 字节 (${dataLengthLong} 无符号)")

                if (dataLengthLong == 0L) {
                    Log.w("ESP", "图片大小为0")
                    return@launch
                } else if (dataLengthLong > 100 * 1024) { // 假设图片不会超过100KB
                    Log.w("ESP", "图片大小异常: ${dataLengthLong} 字节")
                    return@launch
                }

                // 检查是否有足够的内存来创建数组
                if (dataLength < 0) {
                    Log.e("ESP", "图片大小为负数: ${dataLength}，这表明数据解析错误")
                    return@launch
                }

                // 接收图片数据
                val imgData = ByteArray(dataLength)
                var totalRead = 0
                while (totalRead < dataLength) {
                    val remaining = dataLength - totalRead
                    val read = inputStream?.read(imgData, totalRead, remaining) ?: -1
                    if (read == -1) {
                        Log.e("ESP", "接收图片数据失败：流结束")
                        return@launch
                    }
                    totalRead += read
                }

                Log.d("ESP", "成功接收图片数据: ${imgData.size} 字节")

                // 转换为Bitmap并更新UI
                val bitmap = android.graphics.BitmapFactory.decodeByteArray(imgData, 0, imgData.size)
                if (bitmap != null) {
                    _receivedPhoto.value = bitmap
                    Log.i("ESP", "图片已成功加载并显示")
                } else {
                    Log.e("ESP", "图片解码失败")
                }

            } catch (e: Exception) {
                Log.e("ESP", "获取照片失败", e)
            }
        }
    }

    // 2. 触发函数 (供 UI 调用)
    fun triggerAiAnalysis(action: String, bitmap: Bitmap?, userText: String) {
        // 校验逻辑：图片和文本不能同时为空
        if (bitmap == null && userText.isBlank()) {
            aiResultText = "⚠️ 请先选择图片 或 输入文字"
            return
        }

        // 切换为加载状态
        isAiAnalyzing = true
        aiResultText = "正在上传并分析，请稍候..."

        // 启动协程后台处理
        viewModelScope.launch {
            // 调用 LlmHelper
            val startTime = System.currentTimeMillis()
            val result = LlmHelper.analyzeHighlight(action, bitmap, userText)
            val endTime = System.currentTimeMillis()
            val duration = endTime - startTime
            // 拿到结果，更新 UI
            if (result.startsWith("Error")) {
                aiResultText = "❌ 请求失败 (耗时: ${duration}ms)"
            } else {
                aiResultText = "✅ 分析完成 (耗时: ${duration}ms)" 
                Log.w("ESP", "✅ 分析完成 (耗时: ${duration}ms) $result")
            }
            isAiAnalyzing = false
        }
    }

    // 触发检查模型函数 (供 UI 调用)
    fun triggerCheckModel(bitmap: Bitmap?) {
        // 校验逻辑：图片不能为空
        if (bitmap == null) {
            aiResultText = "⚠️ 请先选择图片"
            return
        }

        // 切换为加载状态
        isAiAnalyzing = true
        aiResultText = "正在分析图片内容，请稍候..."

        // 启动协程后台处理
        viewModelScope.launch {
            // 调用 LlmHelper
            val startTime = System.currentTimeMillis()
            val result = LlmHelper.checkModel(bitmap)
            val endTime = System.currentTimeMillis()
            val duration = endTime - startTime
            // 拿到结果，更新 UI
            if (result.startsWith("Error")) {
                aiResultText = "❌ 请求失败 (耗时: ${duration}ms) $result"
            } else {
                aiResultText = "✅ 分析完成 (耗时: ${duration}ms) $result"
            }
            logLLMToFile()
            triggerStartRecording()
            isAiAnalyzing = false
        }
    }

}
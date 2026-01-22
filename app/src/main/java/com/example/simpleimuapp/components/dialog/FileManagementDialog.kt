package com.example.simpleimuapp.components.dialog

import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.simpleimuapp.components.file.*
import com.example.simpleimuapp.components.navigation.FileNavigationBar
import com.example.simpleimuapp.viewmodel.MainViewModel
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun FileManagementDialog(
    viewModel: MainViewModel,
    currentPath: String,
    showActionList: Boolean,
    currentAction: String?,
    userCount: Int,
    dateCount: Int,
    actionCount: Int,
    csvCount: Int,
    txtCount: Int = 0,
    showUserList: Boolean,
    showDateList: Boolean,
    availableUsers: List<String>,
    availableDates: List<String>,
    actionFolders: List<File>,
    csvFiles: List<File>,
    txtFiles: List<File>,
    userFileCounts: Map<String, Int>,
    dateFileCounts: Map<String, Int>,
    isUserMultiSelectMode: Boolean,
    selectedUsers: Set<String>,
    isDateMultiSelectMode: Boolean,
    selectedDateFolders: Set<String>,
    isActionMultiSelectMode: Boolean,
    selectedActionFolders: Set<File>,
    isMultiSelectMode: Boolean,
    selectedCsvFiles: Set<File>,
    manageStorageLauncher: ActivityResultLauncher<Intent>,
    onDismiss: () -> Unit,
    isUILocked: Boolean = false,
    onTxtPreview: ((File) -> Unit)? = null
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.9f),
            elevation = 8.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 文件导航栏 (路径+按钮)
                FileNavigationBar(
                    currentPath = currentPath,
                    showActionList = showActionList,
                    currentAction = currentAction,
                    userCount = userCount,
                    dateCount = dateCount,
                    actionCount = actionCount,
                    csvCount = csvCount,
                    txtCount = txtCount,
                    onRefresh = { viewModel.updatePathAndFiles() },
                    onDateClick = { viewModel.showDateList() },
                    onActionClick = { viewModel.navigateToActionList() },
                    onUserClick = { viewModel.showUserList() },
                    onCreateActionClick = {
                        when {
                            showUserList -> viewModel.showCreateUserDialog()
                            showDateList -> viewModel.showCreateActionDialog()
                            showActionList -> viewModel.showCreateActionDialog()
                            else -> viewModel.showCreateActionDialog()
                        }
                    },
                    onDeleteActionClick = {
                        when {
                            showUserList -> {
                                if (isUserMultiSelectMode) {
                                    viewModel.exitUserMultiSelectMode()
                                } else {
                                    viewModel.enterUserMultiSelectMode()
                                }
                            }
                            showDateList -> {
                                if (isDateMultiSelectMode) {
                                    viewModel.exitDateMultiSelectMode()
                                } else {
                                    viewModel.enterDateMultiSelectMode()
                                }
                            }
                            showActionList -> {
                                if (isActionMultiSelectMode) {
                                    viewModel.exitActionMultiSelectMode()
                                } else {
                                    viewModel.enterActionMultiSelectMode()
                                }
                            }
                            else -> {
                                if (isMultiSelectMode) {
                                    viewModel.exitMultiSelectMode()
                                } else {
                                    viewModel.enterMultiSelectMode(File(""))
                                }
                            }
                        }
                    },
                    onDeleteCsvClick = {
                        if (isMultiSelectMode) {
                            viewModel.exitMultiSelectMode()
                        } else {
                            viewModel.enterCsvMultiSelectMode()
                        }
                    },
                    isUILocked = isUILocked
                )

                // 文件列表内容区域
                Box(modifier = Modifier.weight(1f)) {
                    when {
                        showUserList -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Multi-select mode header for users
                                if (isUserMultiSelectMode) {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 8.dp),
                                        elevation = 2.dp
                                    ) {
                                        Column {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "已选择 ${selectedUsers.size} 个用户",
                                                    style = MaterialTheme.typography.body2.copy(fontWeight = FontWeight.Bold)
                                                )

                                                if (selectedUsers.isNotEmpty()) {
                                                    Button(
                                                        onClick = { viewModel.deleteSelectedUsers() },
                                                        colors = ButtonDefaults.buttonColors(contentColor = androidx.compose.material.MaterialTheme.colors.error)
                                                    ) {
                                                        Text("确认删除")
                                                    }
                                                }
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                TextButton(onClick = { viewModel.selectAllUsers() }) {
                                                    Text("全选")
                                                }
                                                TextButton(onClick = { viewModel.selectNoneUsers() }) {
                                                    Text("取消全选")
                                                }
                                            }
                                        }
                                    }
                                }

                                UserList(
                                    users = availableUsers,
                                    userFileCounts = userFileCounts,
                                    isMultiSelectMode = isUserMultiSelectMode,
                                    selectedUsers = selectedUsers,
                                    onUserClick = { user ->
                                        if (isUserMultiSelectMode) {
                                            viewModel.toggleUserSelection(user)
                                        } else {
                                            viewModel.selectUser(user)
                                        }
                                    },
                                    onUserSelect = { user ->
                                        viewModel.toggleUserSelection(user)
                                    }
                                )
                            }
                        }
                        showDateList -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Multi-select mode header for date folders
                                if (isDateMultiSelectMode) {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 8.dp),
                                        elevation = 2.dp
                                    ) {
                                        Column {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "已选择 ${selectedDateFolders.size} 个日期文件夹",
                                                    style = MaterialTheme.typography.body2.copy(fontWeight = FontWeight.Bold)
                                                )

                                                if (selectedDateFolders.isNotEmpty()) {
                                                    Button(
                                                        onClick = { viewModel.deleteSelectedDateFolders() },
                                                        colors = ButtonDefaults.buttonColors(contentColor = androidx.compose.material.MaterialTheme.colors.error)
                                                    ) {
                                                        Text("确认删除")
                                                    }
                                                }
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                TextButton(onClick = { viewModel.selectAllDates() }) {
                                                    Text("全选")
                                                }
                                                TextButton(onClick = { viewModel.selectNoneDates() }) {
                                                    Text("取消全选")
                                                }
                                            }
                                        }
                                    }
                                }

                                DateList(
                                    dates = availableDates,
                                    dateFileCounts = dateFileCounts,
                                    isMultiSelectMode = isDateMultiSelectMode,
                                    selectedDates = selectedDateFolders,
                                    onDateClick = { date ->
                                        if (isDateMultiSelectMode) {
                                            viewModel.toggleDateSelection(date)
                                        } else {
                                            viewModel.selectDate(date)
                                        }
                                    },
                                    onDateSelect = { date ->
                                        viewModel.toggleDateSelection(date)
                                    }
                                )
                            }
                        }
                        showActionList || currentAction == null -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Multi-select mode header for action folders
                                if (isActionMultiSelectMode) {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 8.dp),
                                        elevation = 2.dp
                                    ) {
                                        Column {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "已选择 ${selectedActionFolders.size} 个文件夹",
                                                    style = MaterialTheme.typography.body2.copy(fontWeight = FontWeight.Bold)
                                                )

                                                if (selectedActionFolders.isNotEmpty()) {
                                                    Button(
                                                        onClick = { viewModel.deleteSelectedActionFolders() },
                                                        colors = ButtonDefaults.buttonColors(contentColor = androidx.compose.material.MaterialTheme.colors.error)
                                                    ) {
                                                        Text("确认删除")
                                                    }
                                                }
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                TextButton(onClick = { viewModel.selectAllActionFolders() }) {
                                                    Text("全选")
                                                }
                                                TextButton(onClick = { viewModel.selectNoneActionFolders() }) {
                                                    Text("取消全选")
                                                }
                                            }
                                        }
                                    }
                                }

                                ActionFoldersList(
                                    folders = actionFolders,
                                    isMultiSelectMode = isActionMultiSelectMode,
                                    selectedFolders = selectedActionFolders,
                                    hasStoragePermission = viewModel.hasManageExternalStoragePermission(),
                                    onRequestStoragePermission = { viewModel.requestManageExternalStoragePermission(manageStorageLauncher) },
                                    onActionClick = { action: File ->
                                        if (isActionMultiSelectMode) {
                                            viewModel.toggleActionFolderSelection(action)
                                        } else {
                                            viewModel.selectAction(action)
                                        }
                                    },
                                    onFolderSelect = { folder ->
                                        viewModel.toggleActionFolderSelection(folder)
                                    }
                                )
                            }
                        }
                        else -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Multi-select mode header for CSV files
                                if (isMultiSelectMode) {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 8.dp),
                                        elevation = 2.dp
                                    ) {
                                        Column {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "已选择 ${selectedCsvFiles.size} 个文件",
                                                    style = MaterialTheme.typography.body2.copy(
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                )

                                                if (selectedCsvFiles.isNotEmpty()) {
                                                    TextButton(onClick = { viewModel.deleteSelectedCsvFiles() }) {
                                                        Text("删除", color = androidx.compose.material.MaterialTheme.colors.error)
                                                    }
                                                }
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                TextButton(onClick = { viewModel.selectAllCsvFiles() }) {
                                                    Text("全选")
                                                }
                                                TextButton(onClick = { viewModel.selectNoneCsvFiles() }) {
                                                    Text("取消全选")
                                                }
                                            }
                                        }
                                    }
                                }

                                TextFilesList(
                                    csvFiles = csvFiles,
                                    txtFiles = txtFiles,
                                    expandedFile = null,
                                    isMultiSelectMode = isMultiSelectMode,
                                    selectedCsvFiles = selectedCsvFiles,
                                    selectedTxtFiles = emptySet(), // TODO: Add txt file selection support
                                    hasStoragePermission = viewModel.hasManageExternalStoragePermission(),
                                    onRequestStoragePermission = { viewModel.requestManageExternalStoragePermission(manageStorageLauncher) },
                                    onPreviewClick = { file: File ->
                                        when {
                                            file.name.endsWith(".txt") -> {
                                                onTxtPreview?.invoke(file)
                                                onDismiss() // Close file dialog when opening preview
                                            }
                                            file.name.endsWith(".csv") -> {
                                                // 这里可以添加CSV预览功能
                                                GlobalScope.launch {
                                                    // 可以在这里添加CSV预览逻辑
                                                }
                                            }
                                        }
                                    },
                                    onSelect = { file: File ->
                                        viewModel.toggleCsvFileSelection(file)
                                    },
                                    onMultiSelectDone = { viewModel.exitMultiSelectMode() },
                                    onDeleteSelected = { viewModel.deleteSelectedCsvFiles() },
                                    onSelectAll = { viewModel.selectAllCsvFiles() },
                                    onSelectNone = { viewModel.selectNoneCsvFiles() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

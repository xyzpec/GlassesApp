package com.example.simpleimuapp.components.file

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Card
import androidx.compose.material.Checkbox
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.KeyboardArrowUp
import com.example.simpleimuapp.components.chart.ExpandedChartView
import com.example.simpleimuapp.ui.theme.Blue600
import com.example.simpleimuapp.ui.theme.Gray200
import com.example.simpleimuapp.ui.theme.Gray500
import com.example.simpleimuapp.ui.theme.Gray600
import com.example.simpleimuapp.ui.theme.Gray800
import com.example.simpleimuapp.ui.theme.Red600
import java.io.File

// User list component
@Composable
fun UserList(
    users: List<String>,
    userFileCounts: Map<String, Int> = emptyMap(),
    isMultiSelectMode: Boolean = false,
    selectedUsers: Set<String> = emptySet(),
    onUserClick: (String) -> Unit,
    onUserSelect: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (users.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "暂无用户记录",
                style = MaterialTheme.typography.body2.copy(
                    color = Gray500
                )
            )
        }
    } else {
        LazyColumn(
            modifier = modifier
        ) {
            items(users) { user ->
                UserItem(
                    user = user,
                    fileCount = userFileCounts[user] ?: 0,
                    isSelected = selectedUsers.contains(user),
                    isMultiSelectMode = isMultiSelectMode,
                    onUserClick = onUserClick,
                    onUserSelect = onUserSelect
                )
            }
        }
    }
}

@Composable
fun UserItem(
    user: String,
    fileCount: Int = 0,
    isSelected: Boolean = false,
    isMultiSelectMode: Boolean = false,
    onUserClick: (String) -> Unit,
    onUserSelect: ((String) -> Unit)? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clickable {
                if (isMultiSelectMode) {
                    onUserSelect?.invoke(user)
                } else {
                    onUserClick(user)
                }
            },
        elevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Selection indicator (multi-select mode)
            if (isMultiSelectMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = null, // Handled by click event
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$user($fileCount)",
                    style = MaterialTheme.typography.body2.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = if (isMultiSelectMode) {
                            if (isSelected) Blue600 else Gray800
                        } else Gray800,
                        fontSize = 14.sp
                    )
                )
            }

            if (!isMultiSelectMode) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "选择用户",
                    tint = Gray500,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

// Date list component
@Composable
fun DateList(
    dates: List<String>,
    dateFileCounts: Map<String, Int> = emptyMap(),
    isMultiSelectMode: Boolean = false,
    selectedDates: Set<String> = emptySet(),
    onDateClick: (String) -> Unit,
    onDateSelect: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (dates.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "暂无日期记录",
                style = MaterialTheme.typography.body2.copy(
                    color = Gray500
                )
            )
        }
    } else {
        LazyColumn(
            modifier = modifier
        ) {
            items(dates) { date ->
                DateItem(
                    date = date,
                    fileCount = dateFileCounts[date] ?: 0,
                    isSelected = selectedDates.contains(date),
                    isMultiSelectMode = isMultiSelectMode,
                    onDateClick = onDateClick,
                    onDateSelect = onDateSelect
                )
            }
        }
    }
}

@Composable
fun DateItem(
    date: String,
    fileCount: Int = 0,
    isSelected: Boolean = false,
    isMultiSelectMode: Boolean = false,
    onDateClick: (String) -> Unit,
    onDateSelect: ((String) -> Unit)? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clickable {
                if (isMultiSelectMode) {
                    onDateSelect?.invoke(date)
                } else {
                    onDateClick(date)
                }
            },
        elevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Selection indicator (multi-select mode)
            if (isMultiSelectMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = null, // Handled by click event
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$date($fileCount)",
                    style = MaterialTheme.typography.body2.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = if (isMultiSelectMode) {
                            if (isSelected) Blue600 else Gray800
                        } else Gray800,
                        fontSize = 14.sp
                    )
                )
            }

            if (!isMultiSelectMode) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "选择日期",
                    tint = Gray500,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

// Action folders list component
@Composable
fun ActionFoldersList(
    folders: List<File>,
    isMultiSelectMode: Boolean = false,
    selectedFolders: Set<File> = emptySet(),
    onActionClick: (File) -> Unit,
    onFolderSelect: ((File) -> Unit)? = null,
    hasStoragePermission: Boolean = true,
    onRequestStoragePermission: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (folders.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!hasStoragePermission) {
                    Text(
                        text = "需要存储权限访问文件",
                        style = MaterialTheme.typography.body2.copy(
                            color = Red600,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "Android 11+ 需要 '所有文件访问' 权限来读取Download目录中的文件",
                        style = MaterialTheme.typography.body2.copy(
                            color = Gray600
                        ),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onRequestStoragePermission,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = Blue600
                        )
                    ) {
                        Text("授予存储权限")
                    }
                } else {
                    Text(
                        text = "暂无动作文件夹",
                        style = MaterialTheme.typography.body2.copy(
                            color = Gray500
                        )
                    )
                    Text(
                        text = "开始录制后会自动创建动作文件夹",
                        style = MaterialTheme.typography.caption.copy(
                            color = Gray500
                        )
                    )
                }
            }
        }
    } else {
        Column(modifier = modifier) {
            LazyColumn {
                items(folders) { folder ->
                    ActionFolderItem(
                        folder = folder,
                        isSelected = selectedFolders.contains(folder),
                        isMultiSelectMode = isMultiSelectMode,
                        onActionClick = onActionClick,
                        onFolderSelect = onFolderSelect
                    )
                }
            }
        }
    }
}

@Composable
fun ActionFolderItem(
    folder: File,
    isSelected: Boolean = false,
    isMultiSelectMode: Boolean = false,
    onActionClick: (File) -> Unit,
    onFolderSelect: ((File) -> Unit)? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clickable {
                if (isMultiSelectMode) {
                    onFolderSelect?.invoke(folder)
                } else {
                    onActionClick(folder)
                }
            },
        elevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Selection indicator (multi-select mode)
            if (isMultiSelectMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = null, // Handled by click event
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                val fileCount = folder.listFiles()?.size ?: 0
                Text(
                    text = "${folder.name}($fileCount)",
                    style = MaterialTheme.typography.body2.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = if (isMultiSelectMode) {
                            if (isSelected) Blue600 else Gray800
                        } else Gray800,
                        fontSize = 14.sp
                    )
                )
            }
        }
    }
}

// CSV files list component
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TextFilesList(
    csvFiles: List<File>,
    txtFiles: List<File>,
    expandedFile: File?,
    isMultiSelectMode: Boolean,
    selectedCsvFiles: Set<File>,
    selectedTxtFiles: Set<File>,
    onPreviewClick: (File) -> Unit,
    onLongPress: ((File) -> Unit)? = null,
    onSelect: ((File) -> Unit)? = null,
    onMultiSelectDone: () -> Unit,
    onDeleteSelected: () -> Unit,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    hasStoragePermission: Boolean = true,
    onRequestStoragePermission: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val allFiles = csvFiles + txtFiles

    if (allFiles.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Check if it's due to missing permissions
                if (!hasStoragePermission) {
                    Text(
                        text = "需要存储权限访问文件",
                        style = MaterialTheme.typography.body2.copy(
                            color = Red600,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "Android 11+ 需要 '所有文件访问' 权限来读取Download目录中的文件",
                        style = MaterialTheme.typography.body2.copy(
                            color = Gray600
                        ),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onRequestStoragePermission,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = Blue600
                        )
                    ) {
                        Text("授予存储权限")
                    }
                } else {
                    Text(
                        text = "暂无文件",
                        style = MaterialTheme.typography.body2.copy(
                            color = Gray500
                        )
                    )
                    Text(
                        text = "开始录制后会自动创建CSV文件，手势识别会创建TXT文件",
                        style = MaterialTheme.typography.caption.copy(
                            color = Gray500
                        ),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    } else {
        Column(modifier = modifier) {

            LazyColumn {
                items(allFiles) { file ->
                    CsvFileItem(
                        file = file,
                        isSelected = (if (file.name.endsWith(".csv")) selectedCsvFiles else selectedTxtFiles).contains(file),
                        isMultiSelectMode = isMultiSelectMode,
                        onPreviewClick = onPreviewClick,
                        onLongPress = onLongPress,
                        onSelect = onSelect
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CsvFileItem(
    file: File,
    isSelected: Boolean = false,
    isMultiSelectMode: Boolean = false,
    onPreviewClick: (File) -> Unit,
    onLongPress: ((File) -> Unit)? = null,
    onSelect: ((File) -> Unit)? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .combinedClickable(
                onClick = {
                    if (isMultiSelectMode) {
                        onSelect?.invoke(file)
                    } else {
                        onPreviewClick(file)
                    }
                },
                onLongClick = {
                    onLongPress?.invoke(file)
                }
            ),
        elevation = 2.dp,
        backgroundColor = if (isSelected) Blue600.copy(alpha = 0.2f) else MaterialTheme.colors.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Selection indicator (multi-select mode)
            if (isMultiSelectMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = null, // Handled by click event
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${file.name}(${file.length()} bytes)",
                    style = MaterialTheme.typography.body2.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = if (isMultiSelectMode && isSelected) Blue600 else Gray800,
                        fontSize = 14.sp
                    )
                )
            }

            if (!isMultiSelectMode) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "预览文件",
                    tint = Gray500,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
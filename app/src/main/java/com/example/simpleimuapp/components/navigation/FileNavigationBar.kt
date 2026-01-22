package com.example.simpleimuapp.components.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.simpleimuapp.ui.theme.Blue600
import com.example.simpleimuapp.ui.theme.Gray500
import com.example.simpleimuapp.ui.theme.Gray600

@Composable
fun PathDisplayBar(
    currentPath: String,
    showActionList: Boolean,
    currentAction: String?,
    userCount: Int,
    dateCount: Int,
    actionCount: Int,
    csvCount: Int,
    onFileManagementClick: () -> Unit,
    isUILocked: Boolean = false,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(enabled = !isUILocked, onClick = onFileManagementClick),
        elevation = 2.dp
    ) {
        // Path display row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            val pathParts = currentPath.split("/").filter { it.isNotEmpty() }

            if (pathParts.isNotEmpty()) {
                // Clickable user part (first part) with count
                Text(
                    text = "${pathParts[0]}(${userCount})",
                    style = MaterialTheme.typography.body2.copy(
                        color = Gray600, // 改为灰色，表示只显示
                        fontSize = 12.sp
                    ),
                )

                if (pathParts.size >= 2) {
                    Text(
                        text = " / ",
                        style = MaterialTheme.typography.body2.copy(
                            color = Gray600,
                            fontSize = 12.sp
                        )
                    )
                    // Clickable date part with count
                    Text(
                        text = "${pathParts[1]}(${dateCount})",
                        style = MaterialTheme.typography.body2.copy(
                            color = Blue600,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        ),
                    )
                }

                // Clickable action part when in action folder with count
                if (pathParts.size >= 3 && !showActionList && currentAction != null) {
                    Text(
                        text = " / ",
                        style = MaterialTheme.typography.body2.copy(
                            color = Gray600,
                            fontSize = 12.sp
                        )
                    )
                    Text(
                        text = "${pathParts[2]}(${csvCount})",
                        style = MaterialTheme.typography.body2.copy(
                            color = Blue600,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        ),
                    )
                } else if (pathParts.size > 2) {
                    val restPath = pathParts.drop(2).joinToString("/")
                    Text(
                        text = "/$restPath(${actionCount})",
                        style = MaterialTheme.typography.body2.copy(
                            color = Gray600,
                            fontSize = 12.sp
                        )
                    )
                }
            } else {
                Text(
                    text = "IMURing(${userCount})",
                    style = MaterialTheme.typography.body2.copy(
                        color = Gray600,
                        fontSize = 12.sp
                    )
                )
            }
        }
    }
}

@Composable
fun FileNavigationBar(
    currentPath: String,
    showActionList: Boolean,
    currentAction: String?,
    userCount: Int,
    dateCount: Int,
    actionCount: Int,
    csvCount: Int,
    txtCount: Int = 0,
    onRefresh: () -> Unit,
    onDateClick: () -> Unit,
    onActionClick: () -> Unit,
    onUserClick: () -> Unit,
    onCreateActionClick: () -> Unit,
    onDeleteActionClick: () -> Unit,
    onDeleteCsvClick: (() -> Unit)?,
    isUILocked: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.SpaceAround
    ) {
        // First row: Path with clickable user, date and action with counts (all in one line)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            val pathParts = currentPath.split("/").filter { it.isNotEmpty() }

            if (pathParts.isNotEmpty()) {
                // Clickable user part (first part) with count
                Text(
                    text = "${pathParts[0]}(${userCount})",
                    style = MaterialTheme.typography.body2.copy(
                        color = Blue600,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    ),
                    modifier = Modifier.clickable(enabled = !isUILocked, onClick = onUserClick)
                )

                if (pathParts.size >= 2) {
                    Text(
                        text = " / ",
                        style = MaterialTheme.typography.body2.copy(
                            color = Gray600,
                            fontSize = 12.sp
                        )
                    )
                    // Clickable date part with count
                    Text(
                        text = "${pathParts[1]}(${dateCount})",
                        style = MaterialTheme.typography.body2.copy(
                            color = Blue600,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        ),
                        modifier = Modifier.clickable(enabled = !isUILocked, onClick = onDateClick)
                    )
                }

                // Clickable action part when in action folder with count
                if (pathParts.size >= 3 && !showActionList && currentAction != null) {
                    Text(
                        text = " / ",
                        style = MaterialTheme.typography.body2.copy(
                            color = Gray600,
                            fontSize = 12.sp
                        )
                    )
                    Text(
                        text = "${pathParts[2]}(${csvCount})",
                        style = MaterialTheme.typography.body2.copy(
                            color = Blue600,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        ),
                        modifier = Modifier.clickable(enabled = !isUILocked, onClick = onActionClick)
                    )
                } else if (pathParts.size > 2) {
                    val restPath = pathParts.drop(2).joinToString("/")
                    Text(
                        text = "/$restPath(${actionCount})",
                        style = MaterialTheme.typography.body2.copy(
                            color = Gray600,
                            fontSize = 12.sp
                        )
                    )
                }
            } else {
                Text(
                    text = "IMURing(${userCount})",
                    style = MaterialTheme.typography.body2.copy(
                        color = Gray600,
                        fontSize = 12.sp
                    )
                )
            }
        }

        // Second row: Action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Create button - show in user/date/action list views
            if (showActionList || currentAction == null) {
                IconButton(onClick = onCreateActionClick, enabled = !isUILocked) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "新增",
                        tint = Blue600
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
            }

            // Delete button - always show (for current level)
            IconButton(onClick = onDeleteActionClick, enabled = !isUILocked) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "删除",
                    tint = androidx.compose.ui.graphics.Color.Red
                )
            }
            Spacer(modifier = Modifier.width(4.dp))

            // Refresh button - always show
            IconButton(onClick = onRefresh, enabled = !isUILocked) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "刷新",
                    tint = Blue600
                )
            }
            Spacer(modifier = Modifier.width(4.dp))

            // Delete CSV button - only show in action folder (for multi-select file delete)
            if (onDeleteCsvClick != null) {
                IconButton(onClick = onDeleteCsvClick, enabled = !isUILocked) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "删除文件",
                        tint = androidx.compose.ui.graphics.Color.Red.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}
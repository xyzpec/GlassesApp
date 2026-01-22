package com.example.simpleimuapp.components.user

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.simpleimuapp.ui.theme.Gray600
import com.example.simpleimuapp.ui.theme.Gray800
import com.example.simpleimuapp.ui.theme.Green600

@Composable
fun UserInfoBar(
    userName: String,
    isEditing: Boolean,
    editedName: String,
    onEditClick: () -> Unit,
    onNameChange: (String) -> Unit,
    onNameConfirm: () -> Unit,
    onNameCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // User Name Column
        Column(
            modifier = Modifier
                .weight(2f)
                .padding(end = 8.dp)
        ) {
            if (isEditing) {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = onNameChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.body2,
                    trailingIcon = {
                        Row {
                            IconButton(
                                onClick = onNameConfirm,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "确认",
                                    tint = Green600,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = onNameCancel,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "取消",
                                    tint = Gray600,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                )
            } else {
                Text(
                    text = "用户名: $userName",
                    style = MaterialTheme.typography.body2.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = Gray800,
                        fontSize = 14.sp
                    ),
                    modifier = Modifier.clickable(onClick = onEditClick)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))
    }
}




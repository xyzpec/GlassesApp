package com.example.simpleimuapp.components.recording

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.simpleimuapp.components.imu.ImuData
import com.example.simpleimuapp.components.imu.ImuDataDisplay
import com.example.simpleimuapp.ui.theme.Blue600
import com.example.simpleimuapp.ui.theme.Gray200
import com.example.simpleimuapp.ui.theme.Red600

@Composable
fun RecordingControls(
    imuData: ImuData?,
    isRecording: Boolean,
    currentAction: String?,
    onRecordingToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left side: Real-time IMU data display
        ImuDataDisplay(
            imuData = imuData,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )

        // Right side: Recording button
        Button(
            onClick = onRecordingToggle,
            enabled = currentAction != null || isRecording,
            modifier = Modifier
//                .weight(0.5f)
                .height(48.dp),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(
                backgroundColor = if (isRecording) Red600 else Blue600,
                disabledBackgroundColor = Gray200
            )
        ) {
            Text(
                text = if (isRecording) "停止记录" else "开始记录",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}




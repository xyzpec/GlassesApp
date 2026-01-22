package com.example.simpleimuapp.components.imu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.simpleimuapp.ui.theme.Gray700

// IMU Data model for real-time display
data class ImuData(
    val quaternion: FloatArray,
    val gyroscope: FloatArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ImuData

        if (!quaternion.contentEquals(other.quaternion)) return false
        if (!gyroscope.contentEquals(other.gyroscope)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = quaternion.contentHashCode()
        result = 31 * result + gyroscope.contentHashCode()
        return result
    }
}

// Extension function for Float formatting
fun Float.format(digits: Int): String = "%.${digits}f".format(this)

@Composable
fun ImuDataDisplay(
    imuData: ImuData?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Quaternion data row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "四元数:",
                style = MaterialTheme.typography.body2.copy(
                    fontWeight = FontWeight.Bold,
                    color = Gray700
                ),
                fontSize = 12.sp
            )
            Text(
                text = "q0: ${imuData?.quaternion?.get(0) ?: "--"}",
                style = MaterialTheme.typography.body2,
                fontSize = 11.sp
            )
            Text(
                text = "q1: ${imuData?.quaternion?.get(1) ?: "--"}",
                style = MaterialTheme.typography.body2,
                fontSize = 11.sp
            )
            Text(
                text = "q2: ${imuData?.quaternion?.get(2) ?: "--"}",
                style = MaterialTheme.typography.body2,
                fontSize = 11.sp
            )
            Text(
                text = "q3: ${imuData?.quaternion?.get(3) ?: "--"}",
                style = MaterialTheme.typography.body2,
                fontSize = 11.sp
            )
        }

        // Gyroscope data row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "角速度:",
                style = MaterialTheme.typography.body2.copy(
                    fontWeight = FontWeight.Bold,
                    color = Gray700
                ),
                fontSize = 12.sp
            )
            Text(
                text = "X: ${imuData?.gyroscope?.get(0) ?: "--"}",
                style = MaterialTheme.typography.body2,
                fontSize = 11.sp
            )
            Text(
                text = "Y: ${imuData?.gyroscope?.get(1) ?: "--"}",
                style = MaterialTheme.typography.body2,
                fontSize = 11.sp
            )
            Text(
                text = "Z: ${imuData?.gyroscope?.get(2) ?: "--"}",
                style = MaterialTheme.typography.body2,
                fontSize = 11.sp
            )
        }
    }
}




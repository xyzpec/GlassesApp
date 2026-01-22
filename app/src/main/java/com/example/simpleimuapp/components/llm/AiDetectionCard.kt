package com.example.simpleimuapp.components.llm



import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.* // 如果你的工程用的是 material2，请改成 androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.simpleimuapp.viewmodel.MainViewModel
import android.util.Log
import android.view.WindowManager
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.ripple.rememberRipple

@Composable
fun AiDetectionCard(
    viewModel: MainViewModel,
    currentImuAction: String = "Lift Up"
) {
    // 观察实时手势状态
    val currentGesture by viewModel.currentGesture.collectAsState()

    // ESP连接状态
    val isEspConnected by viewModel.isEspConnected.collectAsState()
    val isEspRecording by viewModel.isEspRecording.collectAsState()
    val isEspHeartbeatActive by viewModel.isEspHeartbeatActive.collectAsState()

    // 从ESP接收到的照片
    val receivedPhoto by viewModel.receivedPhoto.collectAsState()

    // 全局UI锁定状态
    val isUILocked by viewModel.isUILocked.collectAsState()

    val context = LocalContext.current

    // 防止熄屏逻辑
    LaunchedEffect(isUILocked) {
        val window = (context as? android.app.Activity)?.window
        if (isUILocked) {
            // 锁定时保持屏幕常亮
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            // 解锁时恢复正常
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // 定义显示文字和颜色
    val displaySource = when(currentGesture) {
        1 -> "检测到手势 A"
        2 -> "检测到手势 B"
        else -> "正在监测中..."
    }

    // 手势激活时使用亮色，平时使用灰色
    val statusColor = when(currentGesture) {
        1 -> Color(0xFF4CAF50) // 成功识别手势 A：绿色
        2 -> Color(0xFF2196F3) // 成功识别手势 B：蓝色
        else -> Color.Gray      // 平时：灰色
    }

    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var userInputText by remember { mutableStateOf("") }

    // 监听从ESP接收到的照片
    androidx.compose.runtime.LaunchedEffect(receivedPhoto) {
        receivedPhoto?.let {
            selectedBitmap = it
            Log.d("AiDetectionCard", "从ESP接收到照片，已设置为selectedBitmap")

            viewModel.triggerCheckModel(selectedBitmap)
            Log.d("AiDetectionCard", "自动触发AI分析")
        }
    }


    Card(
        backgroundColor = Color(0xFFF5F5F5),
        shape = RoundedCornerShape(12.dp),
        elevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {

            // --- 1. 标题与实时状态栏 ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左侧：标题
                Text(
                    text = "AI 精彩时刻助手",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Gray
                )

                // 右侧：手势状态和Lock开关
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 【实时手势标签】
                Surface(
                    color = statusColor.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = displaySource,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        fontSize = 11.sp,
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )
                    }

                    // 美观的Lock开关
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isUILocked) Color(0xFFE57373) else Color(0xFF81C784), // 红色/绿色主题
                        border = BorderStroke(2.dp, if (isUILocked) Color(0xFFD32F2F) else Color(0xFF388E3C)),
                        modifier = Modifier
                            .height(28.dp)
                            .width(56.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = rememberRipple(bounded = true),
                                onClick = { viewModel.toggleUILock() }
                            )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = if (isUILocked) Arrangement.End else Arrangement.Start
                        ) {
                            // 开关滑块
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White,
                                modifier = Modifier
                                    .size(20.dp)
                                    .padding(horizontal = 2.dp),
                                elevation = 2.dp
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Text(
                                        text = if (isUILocked) "🔒" else "🔓",
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // --- 2. 媒体选择区 ---
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f) // 320:240 = 4:3 的比例
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .border(1.dp, Color.LightGray, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (selectedBitmap != null) {
                    Image(
                        bitmap = selectedBitmap!!.asImageBitmap(),
                        contentDescription = "Selected Image",
                        contentScale = ContentScale.Crop, // 保持比例，填满整个区域
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("📷", fontSize = 20.sp)
                        Text("点击选图", fontSize = 10.sp, color = Color.Gray)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // --- 3. 文本输入与按钮行 ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                // 文本输入区
                OutlinedTextField(
                    value = userInputText,
                    onValueChange = { userInputText = it },
                    placeholder = { Text("补充动作或提问...", fontSize = 10.sp) },
                    modifier = Modifier.weight(1f).height(36.dp),
                    colors = TextFieldDefaults.outlinedTextFieldColors(
                        backgroundColor = Color.White,
                        focusedBorderColor = Color(0xFF444444),
                        cursorColor = Color(0xFF444444)
                    ),
                    maxLines = 1,
                    singleLine = true,
                    readOnly = true
                )

                // AI判决按钮
                Button(
                    onClick = {
                        // 这里可以把识别到的手势作为 currentImuAction 传给 AI
                        val finalAction = if(currentGesture != -1) displaySource else currentImuAction
                        viewModel.triggerAiAnalysis(finalAction, selectedBitmap, userInputText)
                    },
                    enabled = false,
                    modifier = Modifier.height(36.dp).width(80.dp),
                    colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF444444))
                ) {
                    if (viewModel.isAiAnalyzing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 1.5.dp)
                    } else {
                        Text("✨ AI 判决", color = Color.White, fontSize = 10.sp)
                    }
                }
            }

            // --- 6. 结果显示区 ---
            if (viewModel.aiResultText.isNotEmpty() && viewModel.aiResultText != "等待触发...") {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = viewModel.aiResultText,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = Color(0xFF333333)
                    )
                }
            }
        }
    }
}








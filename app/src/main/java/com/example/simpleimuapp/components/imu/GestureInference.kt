package com.example.simpleimuapp.components.imu

import android.content.Context
import android.util.Log
import org.pytorch.IValue
import org.pytorch.LiteModuleLoader
import org.pytorch.Module
import org.pytorch.Tensor
import kotlin.math.abs

class GestureInference(context: Context) {
    private var model: Module? = null
    private val windowSize = 100
    private val channelCount = 3

    // 优化：使用一维数组作为循环缓冲区，避免内存抖动
    private val flatBuffer = FloatArray(windowSize * channelCount)
    private var insertIndex = 0
    private var isFilled = false

    // 归一化参数（请务必确保这与你 Python preprocess.py 输出的一致）
    private val gyroMean = floatArrayOf(-0.346188401f, -0.08971097087f, 0.17763644141f)
    private val gyroStd = floatArrayOf(8.55043820f, 10.05494040f, 8.25625919f)

    init {
        try {
            model = LiteModuleLoader.loadModuleFromAsset(context.assets, "gesture_model.ptl")
            Log.i("Inference", "✅ 3轴模型加载成功")
        } catch (e: Exception) {
            Log.e("Inference", "❌ 模型加载失败", e)
        }
    }

    /**
     * 将新收到的传感器数据存入缓冲区
     * q: [q0, q1, q2, q3]
     * g: [gx, gy, gz]
     */
    fun pushData(g: FloatArray) {
        val offset = insertIndex * channelCount
        flatBuffer[offset + 0] = g[0]
        flatBuffer[offset + 1] = g[1]
        flatBuffer[offset + 2] = g[2]

        insertIndex = (insertIndex + 1) % windowSize
        if (insertIndex == 0) isFilled = true
    }

    /**
     * 清空缓冲区（当蓝牙断开时调用）
     */
    fun clearBuffer() {
        flatBuffer.fill(0f)
        insertIndex = 0
        isFilled = false
        Log.d("Inference", "AI 缓冲区已清空")
    }

    /**
     * 执行推理逻辑
     * 返回识别到的手势 ID (1, 2)；若无识别则返回 -1
     */
    fun doInference(): Int {
        if (!isFilled) return -1

        // 1. 准备对齐的数据副本（处理循环缓冲区）
        val alignedData = FloatArray(windowSize * channelCount)
        val part2Size = insertIndex * channelCount
        val part1Size = (windowSize - insertIndex) * channelCount
        System.arraycopy(flatBuffer, insertIndex * channelCount, alignedData, 0, part1Size)
        System.arraycopy(flatBuffer, 0, alignedData, part1Size, part2Size)

        // 2. 动能检测 (Motion Gate)
        var totalEnergy = 0f
        for (i in 0 until windowSize) {
            val idx = i * channelCount // 【修正】：使用 channelCount
            totalEnergy += abs(alignedData[idx]) + abs(alignedData[idx + 1]) + abs(alignedData[idx + 2])
        }
        val avgEnergy = totalEnergy / windowSize
        if (avgEnergy < 0.8f) return -1 // 如果动能太低，直接判定为静止

        // 3. 预处理：仅归一化 (不再需要四元数修正)
        for (i in 0 until windowSize) {
            val idx = i * 3
            for (j in 0..2) {
                alignedData[idx + j] = (alignedData[idx + j] - gyroMean[j]) / (gyroStd[j] + 1e-7f)
            }
        }

        return try {
            // 【关键修改】：维度改为 [1, 100, 3]
            val inputTensor = Tensor.fromBlob(alignedData, longArrayOf(1, 100, 3))
            val output = model?.forward(IValue.from(inputTensor))?.toTensor()
            val scores = output?.dataAsFloatArray ?: return -1

            Log.d("ScoreLog", "0(无关): ${"%.2f".format(scores[0])} | 1(A): ${"%.2f".format(scores[1])} | 2(B): ${"%.2f".format(scores[2])}")

            var maxIdx = 0
            var maxScore = scores[0]
            for (i in 1 until scores.size) {
                if (scores[i] > maxScore) {
                    maxScore = scores[i]
                    maxIdx = i
                }
            }

            val thresholdA = 6.5f
            val thresholdB = 4.2f

            return when (maxIdx) {
                1 -> if (maxScore > thresholdA) 1 else -1
                2 -> if (maxScore > thresholdB) 2 else -1
                else -> -1
            }

        } catch (e: Exception) {
            -1
        }
    }
}
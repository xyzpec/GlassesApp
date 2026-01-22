package com.example.simpleimuapp.api

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

// object 关键字在 Kotlin 中表示单例，全局只有一个实例
object LlmHelper {

    private const val API_KEY = "sk-d8257de2a0b44c83a8c267a5cc33edd8"
    private const val API_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions"

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    // System Prompt
    private const val SYSTEM_PROMPT = """
        # Role
        你是一个【多模态情境推理引擎】。
        # Criteria
        1. ✅ 精彩: 运动(扣杀)、社交(碰杯)、惊叹(风景)等精彩场景。
        2. ❌ 平庸: 家务、黑屏、误触。
        # Output
        回复只需要输出是否
    """

    // suspend 表示这是一个挂起函数，不会阻塞主线程，配合协程使用
    suspend fun analyzeHighlight(action: String, bitmap: Bitmap?, userText: String): String {
        return withContext(Dispatchers.IO) { // 强制在 IO 线程执行
            try {
                // 只有当图片存在时，才进行压缩转码
                val base64Image = bitmap?.let { bitmapToBase64(it) }

                // 2. 构建 JSON
                val jsonBody = buildJsonRequest(action, base64Image, userText)


                // 3. 发送请求
                val request = Request.Builder()
                    .url(API_URL)
                    .addHeader("Authorization", "Bearer $API_KEY")
                    .post(jsonBody.toRequestBody(jsonMediaType))
                    .build()

                // 4. 执行并解析
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw Exception("HTTP Error: ${response.code}")
                    val bodyString = response.body?.string() ?: ""
                    extractContent(bodyString)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                "Error: ${e.message}"
            }
        }
    }

    // 新增的挂起函数：检查模型，询问图片内容
    suspend fun checkModel(bitmap: Bitmap?): String {
        return withContext(Dispatchers.IO) { // 强制在 IO 线程执行
            try {
                // 只有当图片存在时，才进行压缩转码
                val base64Image = bitmap?.let { bitmapToBase64(it) }

                // 2. 构建 JSON
                val jsonBody = buildJsonRequest_checkmodel(base64Image)

                // 3. 发送请求
                val request = Request.Builder()
                    .url(API_URL)
                    .addHeader("Authorization", "Bearer $API_KEY")
                    .post(jsonBody.toRequestBody(jsonMediaType))
                    .build()

                // 4. 执行并解析
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw Exception("HTTP Error: ${response.code}")
                    val bodyString = response.body?.string() ?: ""
                    extractContent(bodyString)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                "Error: ${e.message}"
            }
        }
    }

    private fun bitmapToBase64(bitmap: Bitmap): String {
        // 缩放逻辑
        val maxDim = 480
        val ratio = Math.min(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
        val width = if (ratio < 1) (bitmap.width * ratio).toInt() else bitmap.width
        val height = if (ratio < 1) (bitmap.height * ratio).toInt() else bitmap.height

        val resized = Bitmap.createScaledBitmap(bitmap, width, height, true)

        val outputStream = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 60, outputStream)
        return Base64.encodeToString(outputStream.toByteArray(), Base64.NO_WRAP)
    }

    private fun buildJsonRequest(action: String, base64Img: String?, userText: String): String {
        val root = JsonObject()
        root.addProperty("model", "qwen-vl-plus")

        val messages = JsonArray()

        // System Message
        val sysMsg = JsonObject()
        sysMsg.addProperty("role", "system")
        sysMsg.addProperty("content", SYSTEM_PROMPT)
        messages.add(sysMsg)

        // User Message
        val userMsg = JsonObject()
        userMsg.addProperty("role", "user")

        val contentList = JsonArray()

        // 1. 组合文本部分 (IMU数据 + 用户输入的文本)
        val combinedText = StringBuilder()
        combinedText.append("Input Data:\n")
        combinedText.append("- Motion: $action\n")
        if (userText.isNotBlank()) {
            combinedText.append("- User Note: $userText\n")
        }

        val textPart = JsonObject()
        textPart.addProperty("type", "text")
        textPart.addProperty("text", combinedText.toString())
        contentList.add(textPart)

        // 2. 图片部分 (只有当 base64Img 不为空时才添加)
        if (base64Img != null) {
            val imgPart = JsonObject()
            imgPart.addProperty("type", "image_url")
            val urlObj = JsonObject()
            urlObj.addProperty("url", "data:image/jpeg;base64,$base64Img")
            imgPart.add("image_url", urlObj)
            contentList.add(imgPart)
        }

        userMsg.add("content", contentList)
        messages.add(userMsg)
        root.add("messages", messages)

        return gson.toJson(root)
    }

    private fun buildJsonRequest_checkmodel(base64Img: String?): String {
        val root = JsonObject()
        root.addProperty("model", "qwen-vl-plus")

        val messages = JsonArray()

        // System Message - 新的prompt
        val sysMsg = JsonObject()
        sysMsg.addProperty("role", "system")
        sysMsg.addProperty("content", "请告诉我你在图片里看到了什么,20字以内回复,没有其他信息")
        messages.add(sysMsg)

        // User Message
        val userMsg = JsonObject()
        userMsg.addProperty("role", "user")

        val contentList = JsonArray()

        // 如果有图片，则添加图片部分
        if (base64Img != null) {
            val imgPart = JsonObject()
            imgPart.addProperty("type", "image_url")
            val urlObj = JsonObject()
            urlObj.addProperty("url", "data:image/jpeg;base64,$base64Img")
            imgPart.add("image_url", urlObj)
            contentList.add(imgPart)
        } else {
            // 如果没有图片，添加一个文本提示
            val textPart = JsonObject()
            textPart.addProperty("type", "text")
            textPart.addProperty("text", "请描述你看到的场景")
            contentList.add(textPart)
        }

        userMsg.add("content", contentList)
        messages.add(userMsg)
        root.add("messages", messages)

        return gson.toJson(root)
    }

    private fun extractContent(jsonStr: String): String {
        return try {
            val obj = gson.fromJson(jsonStr, JsonObject::class.java)
            obj.getAsJsonArray("choices")[0].asJsonObject
                .getAsJsonObject("message").get("content").asString
        } catch (e: Exception) {
            jsonStr
        }
    }
}
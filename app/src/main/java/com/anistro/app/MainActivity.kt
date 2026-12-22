package com.anistro.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AnistroApp() }
    }
}

@Composable
fun AnistroApp() {
    var messages by remember {
        mutableStateOf(listOf(ChatMessage(
            "Hello. I'm Anistro, your personal AI assistant. Add an API endpoint, model and key in Settings to activate live AI. Without them, demo mode is available.",
            false
        )))
    }
    var input by remember { mutableStateOf("") }
    var endpoint by remember { mutableStateOf("https://api.openai.com/v1") }
    var model by remember { mutableStateOf("gpt-4o-mini") }
    var apiKey by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF8B7CFF),
            background = Color(0xFF0B0D14),
            surface = Color(0xFF171A25)
        )
    ) {
        Column(
            Modifier.fillMaxSize().background(Color(0xFF0B0D14)).padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ANISTRO", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("PERSONAL AI • v0.1.0", color = Color(0xFF9B9DB0), fontSize = 11.sp)
                }
                TextButton(onClick = { showSettings = !showSettings }) {
                    Text(if (showSettings) "CHAT" else "SETTINGS")
                }
            }
            Spacer(Modifier.height(12.dp))

            if (showSettings) {
                Text("AI MODEL CONNECTION", color = Color.White, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                SettingField("API base URL", endpoint) { endpoint = it }
                SettingField("Model name", model) { model = it }
                SettingField("API key (kept in memory only)", apiKey) { apiKey = it }
                Text(
                    "Use an OpenAI-compatible chat-completions endpoint. Your key is not saved to disk and is cleared when the app process closes. Never share your key.",
                    color = Color(0xFFB7B8C5), fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = { showSettings = false }, modifier = Modifier.fillMaxWidth()) {
                    Text("Save for this session")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages) { msg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start
                        ) {
                            Box(
                                Modifier.widthIn(max = 310.dp)
                                    .background(
                                        if (msg.fromUser) Color(0xFF37305F) else Color(0xFF1B1F2C),
                                        RoundedCornerShape(16.dp)
                                    ).padding(13.dp)
                            ) {
                                Text(msg.text, color = Color.White, fontSize = 15.sp)
                            }
                        }
                    }
                    if (busy) item { Text("Anistro is thinking…", color = Color(0xFFB7B8C5)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f).background(Color(0xFF1B1F2C), RoundedCornerShape(24.dp)).padding(14.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.sp),
                        decorationBox = { inner ->
                            if (input.isEmpty()) Text("Message Anistro…", color = Color.Gray)
                            inner()
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = input.isNotBlank() && !busy,
                        onClick = {
                            val prompt = input.trim()
                            input = ""
                            messages = messages + ChatMessage(prompt, true)
                            busy = true
                            scope.launch {
                                val answer = if (apiKey.isBlank()) {
                                    "I'm running in demo mode. Open Settings and connect an OpenAI-compatible model API to enable live reasoning. My next upgrade will add persistent memory, voice and approved task tools."
                                } else {
                                    try {
                                        callModel(endpoint, model, apiKey, messages + ChatMessage(prompt, true))
                                    } catch (e: Exception) {
                                        "Connection error: ${e.message ?: "Unknown error"}. Check the endpoint, model and API key."
                                    }
                                }
                                messages = messages + ChatMessage(answer, false)
                                busy = false
                            }
                        }
                    ) { Text("Send") }
                }
            }
        }
    }
}

@Composable
fun SettingField(label: String, value: String, onChange: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, color = Color(0xFFB7B8C5), fontSize = 12.sp)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().background(Color(0xFF1B1F2C), RoundedCornerShape(10.dp)).padding(12.dp),
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp)
        )
    }
}

suspend fun callModel(
    baseUrl: String,
    model: String,
    apiKey: String,
    history: List<ChatMessage>
): String = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    val msgs = JSONArray()
    msgs.put(JSONObject().put("role", "system").put(
        "content",
        "You are Anistro, a helpful, honest personal AI. Think carefully, explain clearly, and never claim to have executed an action unless it actually happened. Ask for confirmation before consequential external actions."
    ))
    history.takeLast(20).forEach {
        msgs.put(JSONObject().put("role", if (it.fromUser) "user" else "assistant").put("content", it.text))
    }
    val payload = JSONObject().put("model", model).put("messages", msgs).put("temperature", 0.7)
    val url = baseUrl.trimEnd('/') + "/chat/completions"
    val request = Request.Builder()
        .url(url)
        .addHeader("Authorization", "Bearer $apiKey")
        .addHeader("Content-Type", "application/json")
        .post(payload.toString().toRequestBody("application/json".toMediaType()))
        .build()
    OkHttpClient().newCall(request).execute().use { response ->
        val body = response.body?.string() ?: ""
        if (!response.isSuccessful) throw IOException("HTTP ${response.code}: ${body.take(300)}")
        val json = JSONObject(body)
        json.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
    }
}

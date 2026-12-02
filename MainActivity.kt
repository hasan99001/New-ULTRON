package com.example.ultron

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private val Bg = Color(0xFF080B12)
private val Panel = Color(0xFF141B2A)
private val Accent = Color(0xFFEF3340)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private var ttsReady = false
    private var selectedVoiceGender = "female"
    private var wakePermissionPending = false
    private var listeningCallback: ((String) -> Unit)? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            if (wakePermissionPending) {
                wakePermissionPending = false
                startWakeWordService()
            } else startListeningInternal()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        }
        setContent { UltronScreen(
            onListen = { callback ->
                listeningCallback = callback
                val allowed = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                if (allowed) startListeningInternal() else permission.launch(Manifest.permission.RECORD_AUDIO)
            },
            onSpeak = { speak(it, selectedVoiceGender) },
            onVoiceGenderChanged = { selectedVoiceGender = it },
            onStop = { recognizer?.cancel() },
            onWakeStart = {
                val allowed = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                if (allowed) startWakeWordService()
                else {
                    wakePermissionPending = true
                    permission.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onWakeStop = {
                startService(Intent(this, WakeWordService::class.java).setAction(WakeWordService.ACTION_STOP))
            }
        ) }
    }

    private fun startWakeWordService() {
        val intent = Intent(this, WakeWordService::class.java).setAction(WakeWordService.ACTION_START)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun startListeningInternal() {
        val r = recognizer ?: return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "ULTRON is listening… / ULTRON শুনছে…")
        }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) { listeningCallback?.invoke("") }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                listeningCallback?.invoke(text)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        r.startListening(intent)
    }

    private fun speak(text: String, gender: String) {
        if (!ttsReady) return
        val locale = if (text.any { it.code in 0x0980..0x09FF }) Locale("bn", "BD") else Locale.US
        val engine = tts ?: return
        val languageResult = engine.setLanguage(locale)
        val targetLanguage = if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
            languageResult == TextToSpeech.LANG_NOT_SUPPORTED) Locale.US else locale

        // Android TTS has no standard gender field. Match installed voice names when
        // the engine exposes male/female hints; otherwise retain the engine default.
        val voices = engine.voices.orEmpty().filter { it.locale.language == targetLanguage.language }
        val hints = if (gender == "male")
            listOf("male", "man", "masculine", "m1", "david", "alex", "daniel")
        else
            listOf("female", "woman", "feminine", "f1", "samantha", "zira", "victoria")
        val matching = voices.firstOrNull { voice ->
            val name = voice.name.lowercase(Locale.ROOT)
            hints.any { hint -> name.contains(hint) }
        }
        if (matching != null) engine.voice = matching
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ultron_reply")
    }

    override fun onInit(status: Int) { ttsReady = status == TextToSpeech.SUCCESS }
    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun UltronScreen(
    onListen: ((String) -> Unit) -> Unit,
    onSpeak: (String) -> Unit,
    onVoiceGenderChanged: (String) -> Unit,
    onStop: () -> Unit,
    onWakeStart: () -> Unit,
    onWakeStop: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Ready • প্রস্তুত") }
    var busy by remember { mutableStateOf(false) }
    var autoVoice by remember { mutableStateOf(false) }
    var selectedGender by remember { mutableStateOf("female") }
    val messages = remember { mutableStateListOf("ULTRON" to "Systems online. Hello! আমি প্রস্তুত।") }
    val scope = rememberCoroutineScope()

    suspend fun sendMessage(message: String) {
        if (message.isBlank()) return
        messages.add("You" to message)
        input = ""
        busy = true
        status = "Thinking… / ভাবছি…"
        val reply = withContext(Dispatchers.IO) { UltronApi.ask(message) }
        messages.add("ULTRON" to reply)
        busy = false
        status = "Ready • প্রস্তুত"
        onSpeak(reply)
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Bg, surface = Panel, primary = Accent, onBackground = Color.White,
        onSurface = Color.White
    )) {
        Column(
            Modifier.fillMaxSize().background(Bg).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("U L T R O N", style = MaterialTheme.typography.headlineMedium, color = Accent)
            Text("PERSONAL AI • বাংলা / ENGLISH", color = Color.LightGray)
            Spacer(Modifier.height(10.dp))
            Text("ভয়েস পরিবর্তন করুন", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        selectedGender = "female"
                        onVoiceGenderChanged("female")
                        onSpeak("হ্যালো, আমি ULTRON।")
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedGender == "female") Accent else Panel
                    )
                ) { Text("নারী কণ্ঠ ♀") }
                Button(
                    onClick = {
                        selectedGender = "male"
                        onVoiceGenderChanged("male")
                        onSpeak("হ্যালো, আমি ULTRON।")
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedGender == "male") Accent else Panel
                    )
                ) { Text("পুরুষ কণ্ঠ ♂") }
            }
            Text("বাটনে চাপলে কণ্ঠ পরীক্ষা হবে। ফোনে ওই কণ্ঠ না থাকলে ডিফল্ট কণ্ঠ শোনা যেতে পারে।",
                color = Color.Gray, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.size(112.dp).background(Panel, CircleShape), contentAlignment = Alignment.Center) {
                Text("U", color = Accent, style = MaterialTheme.typography.displayLarge)
            }
            Spacer(Modifier.height(8.dp))
            Text(status, color = Color.LightGray)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Voice session", color = Color.White)
                Spacer(Modifier.width(8.dp))
                Switch(checked = autoVoice, onCheckedChange = { autoVoice = it })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onWakeStart, modifier = Modifier.weight(1f)) {
                    Text("▶ Hey ULTRON চালু")
                }
                OutlinedButton(onClick = onWakeStop, modifier = Modifier.weight(1f)) {
                    Text("■ Wake বন্ধ")
                }
            }
            Text(
                "এটি অ্যাপের ভেতরে ভয়েস সেশন চালায়; ব্যাকগ্রাউন্ড wake-word এখনো যুক্ত হয়নি।",
                color = Color.Gray, style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(messages) { (who, body) ->
                    Surface(color = if (who == "ULTRON") Panel else Color(0xFF202B40),
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(who, color = Accent, style = MaterialTheme.typography.labelMedium)
                            Text(body, color = Color.White)
                        }
                    }
                }
            }
            OutlinedTextField(
                value = input, onValueChange = { input = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("Message ULTRON / ULTRON-কে বলো") }
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        status = "Listening… / শুনছি…"
                        onListen { spoken ->
                            if (spoken.isNotBlank()) {
                                input = spoken
                                scope.launch { sendMessage(spoken) }
                            } else status = "Could not hear • আবার চেষ্টা করো"
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("🎙 Speak") }
                Button(
                    onClick = { scope.launch { sendMessage(input) } },
                    enabled = input.isNotBlank() && !busy,
                    modifier = Modifier.weight(1f)
                ) { Text(if (busy) "…" else "Send") }
                OutlinedButton(onClick = { onStop(); status = "Stopped" }) { Text("Stop") }
            }
        }
    }
}

private object UltronApi {
    // Set this to your own HTTPS backend. Do not put a private AI API key in the Android app.
    private const val BACKEND_URL = "https://YOUR-SERVER.example/chat"

    fun ask(message: String): String {
        if (BACKEND_URL.contains("YOUR-SERVER")) {
            return "আমি তোমার কথা শুনেছি: \"$message\"। AI উত্তর চালু করতে README-তে দেওয়া backend URL বসাতে হবে।"
        }
        return try {
            val connection = (URL(BACKEND_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            connection.outputStream.use {
                it.write(JSONObject().put("message", message).toString().toByteArray(Charsets.UTF_8))
            }
            val response = connection.inputStream.bufferedReader().use { it.readText() }
            JSONObject(response).optString("reply", "No reply received.")
        } catch (e: Exception) {
            "Connection error: ${e.localizedMessage ?: "Please check your backend."}"
        }
    }
}

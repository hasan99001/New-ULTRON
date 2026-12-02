package com.example.ultron

import android.app.*
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File
import kotlin.concurrent.thread

/**
 * Offline KWS foreground service.
 * Model files are copied to getExternalFilesDir(null)/ultron-kws before starting.
 */
class WakeWordService : Service() {
    companion object {
        const val ACTION_START = "com.example.ultron.action.START_WAKE"
        const val ACTION_STOP = "com.example.ultron.action.STOP_WAKE"
        const val ACTION_WAKE_DETECTED = "com.example.ultron.action.WAKE_DETECTED"
        private const val TAG = "ULTRON-WAKE"
        private const val CHANNEL = "ultron_wakeword"
        private const val NOTIFICATION_ID = 7701
        private const val RATE = 16000
    }

    @Volatile private var running = false
    private var recorder: AudioRecord? = null
    private var spotter: KeywordSpotter? = null
    private var stream: OnlineStream? = null
    private var worker: Thread? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopKws(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
            ACTION_START -> {
                startForeground(NOTIFICATION_ID, notification("মাইক্রোফোন চালু হচ্ছে…"))
                if (!running) startKws()
            }
        }
        return START_NOT_STICKY
    }

    private fun startKws() {
        val dir = File(getExternalFilesDir(null), "ultron-kws")
        val encoder = File(dir, "encoder.onnx")
        val decoder = File(dir, "decoder.onnx")
        val joiner = File(dir, "joiner.onnx")
        val tokens = File(dir, "tokens.txt")
        val keywords = File(dir, "keywords.txt")
        val required = listOf(encoder, decoder, joiner, tokens, keywords)
        if (required.any { !it.exists() || it.length() == 0L }) {
            updateNotification("মডেল ফাইল নেই — README দেখুন")
            stopSelf()
            return
        }

        try {
            val config = KeywordSpotterConfig(
                featConfig = FeatureConfig(sampleRate = RATE, featureDim = 80),
                modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = encoder.absolutePath,
                        decoder = decoder.absolutePath,
                        joiner = joiner.absolutePath
                    ),
                    tokens = tokens.absolutePath,
                    numThreads = 2,
                    provider = "cpu",
                    modelType = "zipformer2"
                ),
                keywordsFile = keywords.absolutePath,
                keywordsScore = 1.5f,
                keywordsThreshold = 0.25f
            )
            spotter = KeywordSpotter(config = config)
            stream = spotter!!.createStream()
            startAudioLoop()
        } catch (e: Exception) {
            Log.e(TAG, "KWS init failed", e)
            updateNotification("মডেল চালু হয়নি: ${e.message ?: "ত্রুটি"}")
            stopKws()
            stopSelf()
        }
    }

    private fun startAudioLoop() {
        val minBytes = AudioRecord.getMinBufferSize(
            RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBytes <= 0) {
            updateNotification("মাইক্রোফোন প্রস্তুত নয়")
            stopSelf()
            return
        }
        val bufferSamples = maxOf(minBytes / 2, RATE / 10)
        val audio = AudioRecord(
            MediaRecorder.AudioSource.MIC, RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            bufferSamples * 2
        )
        if (audio.state != AudioRecord.STATE_INITIALIZED) {
            audio.release()
            updateNotification("মাইক্রোফোন চালু করা যায়নি")
            stopSelf()
            return
        }
        recorder = audio
        running = true
        audio.startRecording()
        updateNotification("অফলাইনে “Hey ULTRON” শুনছি")
        worker = thread(name = "UltronKwsAudio") {
            val shorts = ShortArray(RATE / 10)
            try {
                while (running) {
                    val count = audio.read(shorts, 0, shorts.size)
                    if (count > 0) {
                        val samples = FloatArray(count) { shorts[it] / 32768.0f }
                        val current = stream ?: break
                        val kws = spotter ?: break
                        current.acceptWaveform(samples, sampleRate = RATE)
                        while (kws.isReady(current)) {
                            kws.decode(current)
                            val detected = kws.getResult(current).keyword
                            if (detected.isNotBlank()) {
                                Log.i(TAG, "Wake word detected: $detected")
                                kws.reset(current)
                                sendBroadcast(Intent(ACTION_WAKE_DETECTED).setPackage(packageName))
                                updateNotification("ULTRON জেগে উঠেছে!")
                            }
                        }
                    } else if (count < 0) {
                        Log.e(TAG, "AudioRecord read error: $count")
                        break
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Audio loop failed", e)
            } finally {
                stopKws()
                stopSelf()
            }
        }
    }

    private fun stopKws() {
        running = false
        try { recorder?.stop() } catch (_: Exception) {}
        recorder?.release()
        recorder = null
        try { stream?.release() } catch (_: Exception) {}
        stream = null
        try { spotter?.release() } catch (_: Exception) {}
        spotter = null
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "ULTRON Wake Word", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(text: String): Notification {
        val stop = Intent(this, WakeWordService::class.java).setAction(ACTION_STOP)
        val pending = PendingIntent.getService(
            this, 7702, stop,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("ULTRON Wake Word")
            .setContentText(text)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "বন্ধ", pending)
            .build()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(text))
    }

    override fun onDestroy() {
        stopKws()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

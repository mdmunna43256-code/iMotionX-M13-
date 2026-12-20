package com.ahad.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AlphaAnimation
import android.widget.ImageView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class FloatingAssistantService : Service() {
    private lateinit var wm: WindowManager
    private var bubble: ImageView? = null
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private val worker = Executors.newSingleThreadExecutor()
    private var listening = false
    private var x0 = 0
    private var y0 = 0
    private var touchX = 0f
    private var touchY = 0f

    override fun onCreate() {
        super.onCreate()
        createNotification()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        tts = TextToSpeech(this) { result ->
            if (result == TextToSpeech.SUCCESS) tts?.language = Locale("bn", "BD")
        }
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP_AHAD_ASSISTANT") { stopSelf(); return START_NOT_STICKY }
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(71, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(71, notification)
        }
        return START_STICKY
    }

    private fun createNotification() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("ahad_assistant", "AHAD AI assistant", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "ahad_assistant") else Notification.Builder(this)
        val stopIntent = Intent(this, FloatingAssistantService::class.java).setAction("STOP_AHAD_ASSISTANT")
        val pending = android.app.PendingIntent.getService(this, 72, stopIntent,
            if (Build.VERSION.SDK_INT >= 23) android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT else android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        return builder.setContentTitle("AHAD AI চালু আছে")
            .setContentText("পাশের বুদবুদে চাপ দিয়ে কথা বলো")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "বন্ধ", pending)
            .setOngoing(true)
            .build()
    }

    private fun showBubble() {
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ahad_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(7, 19, 38))
                setStroke(dp(2), Color.rgb(0, 200, 255))
            }
            setPadding(dp(5), dp(5), dp(5), dp(5))
            contentDescription = "AHAD AI কথা বলতে চাপ দিন"
            startAnimation(AlphaAnimation(0.75f, 1f).apply {
                duration = 1200
                repeatCount = AlphaAnimation.INFINITE
                repeatMode = AlphaAnimation.REVERSE
            })
        }
        val params = WindowManager.LayoutParams(
            dp(62), dp(62),
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(8)
            y = dp(190)
        }
        icon.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    x0 = params.x; y0 = params.y
                    touchX = event.rawX; touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = (x0 + touchX - event.rawX).toInt().coerceAtLeast(0)
                    params.y = (y0 + event.rawY - touchY).toInt().coerceAtLeast(0)
                    try { wm.updateViewLayout(v, params) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val moved = kotlin.math.abs(event.rawX - touchX) + kotlin.math.abs(event.rawY - touchY) > dp(12)
                    if (!moved) toggleListening()
                    true
                }
                else -> false
            }
        }
        bubble = icon
        try { wm.addView(icon, params) } catch (_: Exception) {
            Toast.makeText(this, "স্ক্রিনের ওপর দেখানোর অনুমতি প্রয়োজন।", Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    private fun toggleListening() {
        if (listening) {
            try { recognizer?.cancel() } catch (_: Exception) {}
            listening = false
            Toast.makeText(this, "শোনা বন্ধ", Toast.LENGTH_SHORT).show()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "এই ফোনে Speech Recognition সেবা পাওয়া যাচ্ছে না।", Toast.LENGTH_LONG).show()
            return
        }
        try {
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { sr ->
                    sr.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: android.os.Bundle?) {
                            Toast.makeText(this@FloatingAssistantService, "বলুন, AHAD AI শুনছে…", Toast.LENGTH_SHORT).show()
                        }
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() { listening = false }
                        override fun onError(error: Int) {
                            listening = false
                            Toast.makeText(this@FloatingAssistantService, "কথা শোনা যায়নি। বুদবুদে চাপ দিয়ে আবার বলো।", Toast.LENGTH_SHORT).show()
                        }
                        override fun onResults(results: android.os.Bundle?) {
                            listening = false
                            val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                            if (!spoken.isNullOrBlank()) askAI(spoken)
                        }
                        override fun onPartialResults(partialResults: android.os.Bundle?) {}
                        override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
                    })
                }
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "AHAD AI-কে বলো")
            }
            listening = true
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            listening = false
            Toast.makeText(this, "ভয়েস চালু করা যায়নি।", Toast.LENGTH_LONG).show()
        }
    }

    private fun askAI(spoken: String) {
        val prefs = getSharedPreferences("ahad_ai", MODE_PRIVATE)
        val endpoint = prefs.getString("endpoint", "") ?: ""
        val key = prefs.getString("key", "") ?: ""
        val model = prefs.getString("model", "") ?: ""
        if (endpoint.isBlank() || key.isBlank() || model.isBlank()) {
            speak("অনলাইন AI এখনো সেটআপ করা হয়নি। AHAD AI অ্যাপ খুলে Settings-এ API তথ্য দাও।")
            return
        }
        Toast.makeText(this, "AHAD AI উত্তর তৈরি করছে…", Toast.LENGTH_SHORT).show()
        worker.execute {
            try {
                val messages = JSONArray()
                    .put(JSONObject().put("role", "system").put("content", "তুমি AHAD AI, বাংলা ভাষায় সংক্ষিপ্ত ও সহায়ক উত্তর দাও। এই সহকারী ব্যবহারকারীর স্পষ্ট নির্দেশ ছাড়া অন্য অ্যাপ নিয়ন্ত্রণ করবে না। গ্যালারি বা ব্যক্তিগত মিডিয়া পড়বে না।"))
                    .put(JSONObject().put("role", "user").put("content", spoken))
                val payload = JSONObject().put("model", model).put("messages", messages)
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20000
                    readTimeout = 60000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Authorization", "Bearer $key")
                }
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
                conn.disconnect()
                if (code !in 200..299) throw IllegalStateException("API error $code")
                val answer = JSONObject(body).optJSONArray("choices")?.optJSONObject(0)
                    ?.optJSONObject("message")?.optString("content").orEmpty()
                if (answer.isBlank()) throw IllegalStateException("AI থেকে উত্তর আসেনি")
                speak(answer)
            } catch (e: Exception) {
                speak("দুঃখিত, এখন সংযোগে সমস্যা হচ্ছে। একটু পরে আবার চেষ্টা করো।")
            }
        }
    }

    private fun speak(text: String) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ahad-floating-reply")
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        try { recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        bubble = null
        worker.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

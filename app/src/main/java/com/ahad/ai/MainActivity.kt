package com.ahad.ai

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import java.util.Locale
import android.net.Uri
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("ahad_ai", MODE_PRIVATE) }
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var messages: LinearLayout
    private lateinit var input: EditText
    private lateinit var status: TextView
    private val history = JSONArray()
    private var speaker: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 13, 27)
        window.navigationBarColor = Color.rgb(8, 13, 27)
        speaker = TextToSpeech(this) { result -> if (result == TextToSpeech.SUCCESS) speaker?.language = Locale("bn", "BD") }
        buildUi()
        addMessage("AHAD AI", "আসসালামু আলাইকুম! আমি AHAD AI। অনলাইন AI চালাতে Settings-এ নিজের AI provider-এর API endpoint ও key যোগ করতে হবে। গ্যালারি/ছবি/ভিডিও/অডিও পড়ার কোনো permission এই অ্যাপে নেই।", false)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(18, 22, 18, 12); setBackgroundColor(Color.rgb(8, 13, 27)) }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, 6) }
        header.addView(ImageView(this).apply { setImageResource(R.drawable.ahad_logo); scaleType = ImageView.ScaleType.FIT_CENTER }, LinearLayout.LayoutParams(58, 58))
        header.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 0, 0, 0)
            addView(TextView(this@MainActivity).apply { text = "AHAD AI"; textSize = 25f; setTextColor(Color.WHITE); setTypeface(null, 1) })
            addView(TextView(this@MainActivity).apply { text = "YOUR SMART AI COMPANION"; textSize = 9f; setTextColor(0xFF62CFFF.toInt()) })
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(Button(this).apply { text = "Settings"; isAllCaps = false; setOnClickListener { showSettings() } })
        root.addView(header)
        status = TextView(this).apply { text = "স্মার্ট সহকারী • নিরাপদ টেক্সট চ্যাট"; textSize = 12f; setTextColor(0xFF9BA9C7.toInt()); setPadding(0, 6, 0, 12) }
        root.addView(status)
        val scroll = ScrollView(this)
        messages = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 8, 0, 8) }
        scroll.addView(messages)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        input = EditText(this).apply { hint = "বাংলায় লিখে পাঠাও..."; setTextColor(Color.WHITE); setHintTextColor(0xFF9BA9C7.toInt()); setBackgroundColor(0xFF1B2740.toInt()); setPadding(14, 10, 14, 10) }
        row.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(Button(this).apply { text = "🎙"; isAllCaps = false; setOnClickListener { startVoiceInput() } })
        row.addView(Button(this).apply { text = "Send"; isAllCaps = false; setOnClickListener { sendMessage() } })
        root.addView(row)
        val shortcuts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        shortcuts.addView(Button(this).apply { text = "অ্যাপ খুলুন"; isAllCaps = false; setOnClickListener { showApps() } })
        shortcuts.addView(Button(this).apply { text = "ফোন সেটিংস"; isAllCaps = false; setOnClickListener { showPhoneSettings() } })
        shortcuts.addView(Button(this).apply { text = "পাশে রাখো"; isAllCaps = false; setOnClickListener { enableFloatingAssistant() } })
        shortcuts.addView(Button(this).apply { text = "অ্যাক্সেস"; isAllCaps = false; setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } })
        root.addView(shortcuts)
        setContentView(root)
    }

    private fun addMessage(who: String, body: String, user: Boolean) {
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(14, 10, 14, 10); setBackgroundColor(if (user) 0xFF234B72.toInt() else 0xFF18243A.toInt()) }
        card.addView(TextView(this).apply { text = who; textSize = 12f; setTextColor(0xFF9FC7FF.toInt()); setTypeface(null, 1) })
        card.addView(TextView(this).apply { text = body; textSize = 16f; setTextColor(Color.WHITE); setPadding(0, 5, 0, 0) })
        val lp = LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = 10
        messages.addView(card, lp)
    }

    private fun sendMessage() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        if (handleQuickCommand(text)) { input.setText(""); return }
        input.setText("")
        addMessage("তুমি", text, true)
        history.put(JSONObject().put("role", "user").put("content", text))
        val endpoint = prefs.getString("endpoint", "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions") ?: ""
        val key = prefs.getString("key", "") ?: ""
        val model = prefs.getString("model", "gemini-4-hydrogen") ?: ""
        if (endpoint.isBlank() || key.isBlank() || model.isBlank()) {
            addMessage("AHAD AI", "অনলাইন AI এখনো সংযুক্ত নয়। Settings-এ AI provider-এর API endpoint, model ও API key দিতে হবে।", false); return
        }
        status.text = "AI উত্তর তৈরি করছে..."
        worker.execute {
            try {
                val answer = requestAnswer(endpoint, key, model)
                history.put(JSONObject().put("role", "assistant").put("content", answer))
                runOnUiThread { addMessage("AHAD AI", answer, false); status.text = "অনলাইন সংযুক্ত"; speaker?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "ahad-answer") }
            } catch (e: Exception) {
                runOnUiThread {
                    addMessage("AHAD AI", e.message ?: "সার্ভারে সাময়িক সমস্যা হয়েছে। কিছুক্ষণ পর আবার চেষ্টা করো।", false)
                    status.text = "সংযোগ ব্যর্থ"
                }
            }
        }
    }

    private fun requestAnswer(endpoint: String, key: String, selectedModel: String): String {
        val models = listOf(selectedModel, "gemini-3.8-flash", "gemini-3.5-flash-lite").distinct()
        var lastError = "সার্ভারে সাময়িক সমস্যা হয়েছে। কিছুক্ষণ পর আবার চেষ্টা করো।"
        for ((index, modelName) in models.withIndex()) {
            for (attempt in 0..1) {
                try {
                    val combined = JSONArray().put(JSONObject().put("role", "system").put("content", systemPrompt()))
                    for (i in 0 until history.length()) combined.put(history.getJSONObject(i))
                    val payload = JSONObject().put("model", modelName).put("messages", combined)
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
                    val response = stream?.bufferedReader()?.use { it.readText() } ?: ""
                    conn.disconnect()
                    if (code in 200..299) {
                        val answer = JSONObject(response).optJSONArray("choices")?.optJSONObject(0)
                            ?.optJSONObject("message")?.optString("content")
                        if (!answer.isNullOrBlank()) {
                            if (modelName != selectedModel) prefs.edit().putString("model", modelName).apply()
                            return answer
                        }
                        throw IllegalStateException("AI থেকে খালি উত্তর এসেছে।")
                    }
                    lastError = when (code) {
                        401, 403 -> "API Key গ্রহণ করা হয়নি। Settings-এ Key ঠিক আছে কি না দেখো।"
                        429 -> "API ব্যবহারের সীমা শেষ বা অনুরোধ বেশি হয়েছে। কিছুক্ষণ পর চেষ্টা করো।"
                        503 -> "Google AI সার্ভারে এখন বেশি চাপ। বিকল্প মডেলে চেষ্টা করছি..."
                        else -> "API error $code: ${response.take(220)}"
                    }
                    if (code != 429 && code != 503 && code < 500) throw IllegalStateException(lastError)
                    if (attempt == 0) Thread.sleep(1800)
                } catch (e: Exception) {
                    if (e is IllegalStateException && !e.message.orEmpty().startsWith("Google AI সার্ভারে")) throw e
                    lastError = e.message ?: lastError
                    if (attempt == 0) Thread.sleep(1800)
                }
            }
            if (index < models.lastIndex) {
                runOnUiThread { status.text = "বিকল্প Gemini মডেলে চেষ্টা করছি..." }
            }
        }
        throw IllegalStateException("দুইটি Gemini মডেলেই সাময়িক সমস্যা হচ্ছে। একটু পরে আবার Send করো। ($lastError)")
    }

    private fun handleQuickCommand(command: String): Boolean {
        val normalized = command.trim().lowercase()
        val action = when {
            normalized in listOf("হোমে যাও", "হোম স্ক্রিনে যাও", "home", "go home") -> "home"
            normalized in listOf("পেছনে যাও", "ব্যাক", "back", "go back") -> "back"
            normalized in listOf("সাম্প্রতিক অ্যাপ দেখাও", "recent apps", "recents") -> "recents"
            normalized in listOf("অ্যাপ খুলে দাও", "অ্যাপ খুলো", "open app", "অ্যাপ খুলুন") -> "apps"
            else -> return false
        }
        val description = when(action) {
            "home" -> "ফোনের হোম স্ক্রিনে যাওয়া"
            "back" -> "বর্তমান স্ক্রিন থেকে পেছনে যাওয়া"
            "recents" -> "সাম্প্রতিক অ্যাপ দেখানো"
            else -> "ইনস্টল করা অ্যাপের তালিকা খোলা"
        }
        AlertDialog.Builder(this)
            .setTitle("AHAD AI — অনুমতি")
            .setMessage("তুমি কি এখন $description করতে বলছ?")
            .setPositiveButton("হ্যাঁ, করো") { _, _ ->
                if (action == "apps") {
                    showApps()
                } else if (!AhadAccessibilityService.isEnabled()) {
                    AlertDialog.Builder(this)
                        .setTitle("Accessibility চালু করতে হবে")
                        .setMessage("AHAD AI-এর নিরাপদ নেভিগেশন কাজের জন্য Android Accessibility সেটিংসে AHAD AI চালু করো। এটি স্ক্রিনের লেখা পড়বে না।")
                        .setPositiveButton("সেটিংস খোলো") { _, _ -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        .setNegativeButton("বাতিল", null).show()
                } else {
                    val ok = when(action) {
                        "home" -> AhadAccessibilityService.goHome()
                        "back" -> AhadAccessibilityService.goBack()
                        else -> AhadAccessibilityService.showRecents()
                    }
                    Toast.makeText(this, if (ok) "কাজটি করা হয়েছে" else "এই কাজটি করা যায়নি", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("না", null).show()
        return true
    }

    private fun systemPrompt() = "তুমি AHAD AI, ব্যবহারকারীর বাংলা ব্যক্তিগত সহকারী। নিরাপদ কাজে ধাপে ধাপে সাহায্য করো। অ্যাপের বর্তমান সংস্করণে কেবল ব্যবহারকারীর আলাদা নিশ্চিতকরণের পর হোম, ব্যাক, সাম্প্রতিক অ্যাপ নেভিগেশন এবং অ্যাপ তালিকা খোলা যায়; অন্য অ্যাপের ভেতরে বোতাম চাপা বা সব কাজ করা এখনো সমর্থিত নয়। ফোনের কোনো কাজ বাস্তবে করতে না পারলে তা স্পষ্ট বলো; কাজ সম্পন্ন হয়েছে বলে মিথ্যা বলবে না। গ্যালারি, ছবি, ভিডিও ও অডিও ফাইল কখনো খুঁজবে, খুলবে, পড়বে, শুনবে বা বিশ্লেষণ করবে না। সংবেদনশীল/বাহ্যিক কাজের আগে ব্যবহারকারীর অনুমতি চাইবে।"

    private fun startVoiceInput() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "AHAD AI-কে বলো")
            }
            startActivityForResult(intent, 701)
        } catch (_: Exception) {
            Toast.makeText(this, "এই ফোনে বাংলা ভয়েস ইনপুট সেবা পাওয়া যাচ্ছে না।", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated by Android; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 701 && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) { input.setText(spoken); sendMessage() }
        }
    }

    private fun showSettings() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22, 8, 22, 0) }
        fun field(hint: String, value: String, secret: Boolean = false) = EditText(this).apply { this.hint = hint; setSingleLine(true); setText(value); if (secret) inputType = 129 }
        val endpoint = field("API endpoint (.../chat/completions)", prefs.getString("endpoint", "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions") ?: "")
        val model = field("Model name", prefs.getString("model", "gemini-4-hydrogen") ?: "")
        val key = field("API key", prefs.getString("key", "") ?: "", true)
        box.addView(endpoint); box.addView(model); box.addView(key)
        AlertDialog.Builder(this).setTitle("Online AI setup").setMessage("API key ব্যক্তিগত গোপন তথ্য। নিরাপদ provider ছাড়া কারও সঙ্গে শেয়ার করবে না।").setView(box)
            .setPositiveButton("Save") { _, _ -> prefs.edit().putString("endpoint", endpoint.text.toString().trim()).putString("model", model.text.toString().trim()).putString("key", key.text.toString().trim()).apply(); status.text = "সেটিংস সংরক্ষিত" }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showApps() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(intent, 0).filter { it.activityInfo.packageName != packageName }.sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        val labels = apps.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        AlertDialog.Builder(this).setTitle("কোন অ্যাপ খুলবে?").setItems(labels) { _, i -> packageManager.getLaunchIntentForPackage(apps[i].activityInfo.packageName)?.let { startActivity(it) } }.setNegativeButton("বন্ধ", null).show()
    }

    private fun enableFloatingAssistant() {
        if (!Settings.canDrawOverlays(this)) {
            AlertDialog.Builder(this)
                .setTitle("AHAD AI-কে স্ক্রিনে দেখানোর অনুমতি")
                .setMessage("অন্য অ্যাপের উপর ছোট AHAD AI আইকন দেখাতে Android-এর অনুমতি প্রয়োজন। পরের স্ক্রিনে AHAD AI নির্বাচন করে Allow করো।")
                .setPositiveButton("অনুমতি দাও") { _, _ ->
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                }
                .setNegativeButton("বাতিল", null).show()
            return
        }
        startService(Intent(this, FloatingAssistantService::class.java))
        Toast.makeText(this, "AHAD AI এখন অন্য অ্যাপের পাশেও থাকবে", Toast.LENGTH_LONG).show()
    }

    private fun showPhoneSettings() {
        val labels = arrayOf("Wi-Fi / Internet", "Bluetooth", "Display", "Sound", "Battery")
        val actions = arrayOf("android.settings.panel.action.INTERNET_CONNECTIVITY", "android.settings.BLUETOOTH_SETTINGS", "android.settings.DISPLAY_SETTINGS", "android.settings.SOUND_SETTINGS", "android.settings.BATTERY_SAVER_SETTINGS")
        AlertDialog.Builder(this).setTitle("ফোন সেটিংস").setItems(labels) { _, i -> try { startActivity(Intent(actions[i])) } catch (_: Exception) { Toast.makeText(this, "সেটিংস খোলা যায়নি", Toast.LENGTH_SHORT).show() } }.setNegativeButton("বন্ধ", null).show()
    }

    override fun onDestroy() { worker.shutdownNow(); speaker?.stop(); speaker?.shutdown(); speaker = null; super.onDestroy() }
}

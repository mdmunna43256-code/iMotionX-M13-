package com.ahad.ai

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.content.DialogInterface
import android.net.Uri
import android.view.View
import android.view.animation.AlphaAnimation
import android.graphics.drawable.GradientDrawable
import android.animation.ObjectAnimator
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import java.util.Locale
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
    private var appReady = false
    private var needsUnlock = true
    private var authShowing = false
    private var logoView: ImageView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 13, 27)
        window.navigationBarColor = Color.rgb(8, 13, 27)
        speaker = TextToSpeech(this) { result -> if (result == TextToSpeech.SUCCESS) speaker?.language = Locale("bn", "BD") }
        buildUi()
        appReady = true
        addMessage("AHAD AI", "আসসালামু আলাইকুম! আমি AHAD AI। অনলাইন AI চালাতে Settings-এ নিজের AI provider-এর API endpoint ও key যোগ করতে হবে। গ্যালারি/ছবি/ভিডিও/অডিও পড়ার কোনো permission এই অ্যাপে নেই।", false)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(18, 22, 18, 12); setBackgroundColor(Color.rgb(8, 13, 27)) }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, 6) }
        logoView = ImageView(this).apply { setImageResource(R.drawable.ahad_logo); scaleType = ImageView.ScaleType.FIT_CENTER }
        header.addView(logoView, LinearLayout.LayoutParams(58, 58))
        ObjectAnimator.ofFloat(logoView, View.ALPHA, 0.78f, 1f).apply {
            duration = 1500
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            start()
        }
        header.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 0, 0, 0)
            addView(TextView(this@MainActivity).apply { text = "AHAD AI"; textSize = 25f; setTextColor(Color.WHITE); setTypeface(null, 1) })
            addView(TextView(this@MainActivity).apply { text = "YOUR SMART AI COMPANION"; textSize = 9f; setTextColor(0xFF62CFFF.toInt()) })
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(Button(this).apply { text = "Settings"; isAllCaps = false; setOnClickListener { showSettings() } })
        root.addView(header)
        status = TextView(this).apply { text = "স্মার্ট সহকারী • নিরাপদ টেক্সট ও ভয়েস চ্যাট"; textSize = 12f; setTextColor(0xFF9BA9C7.toInt()); setPadding(0, 6, 0, 12) }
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
        shortcuts.addView(Button(this).apply { text = "পাশে AI চালু"; isAllCaps = false; setOnClickListener { enableFloatingAssistant() } })
        shortcuts.addView(Button(this).apply { text = "অ্যাপ খুলুন"; isAllCaps = false; setOnClickListener { showApps() } })
        shortcuts.addView(Button(this).apply { text = "ফোন সেটিংস"; isAllCaps = false; setOnClickListener { showPhoneSettings() } })
        root.addView(shortcuts)
        setContentView(root)
    }

    private fun addMessage(who: String, body: String, user: Boolean) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 10, 14, 10)
            background = GradientDrawable().apply {
                setColor(if (user) 0xFF234B72.toInt() else 0xFF18243A.toInt())
                cornerRadius = 22f
            }
            startAnimation(AlphaAnimation(0.15f, 1f).apply { duration = 360 })
        }
        card.addView(TextView(this).apply { text = who; textSize = 12f; setTextColor(0xFF9FC7FF.toInt()); setTypeface(null, 1) })
        card.addView(TextView(this).apply { text = body; textSize = 16f; setTextColor(Color.WHITE); setPadding(0, 5, 0, 0) })
        val lp = LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = 10
        messages.addView(card, lp)
    }

    private fun sendMessage() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        input.setText("")
        addMessage("তুমি", text, true)
        if (tryLaunchRequestedApp(text)) return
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

    private fun systemPrompt() = "তুমি AHAD AI, ব্যবহারকারীর বাংলা ব্যক্তিগত সহকারী। নিরাপদ কাজে ধাপে ধাপে সাহায্য করো। এই সংস্করণে অ্যাপ তালিকা থেকে অ্যাপ খোলা যায়; অন্য অ্যাপের ভেতরে বোতাম চাপা বা ফোন নেভিগেশন স্বয়ংক্রিয়ভাবে করা সমর্থিত নয়। ফোনের কোনো কাজ বাস্তবে করতে না পারলে তা স্পষ্ট বলো; কাজ সম্পন্ন হয়েছে বলে মিথ্যা বলবে না। গ্যালারি, ছবি, ভিডিও ও অডিও ফাইল কখনো খুঁজবে, খুলবে, পড়বে, শুনবে বা বিশ্লেষণ করবে না। সংবেদনশীল/বাহ্যিক কাজের আগে ব্যবহারকারীর অনুমতি চাইবে।"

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
        if (requestCode == 703) { if (Settings.canDrawOverlays(this)) requestMicrophoneForAssistant(); else Toast.makeText(this, "ভাসমান AI চালাতে স্ক্রিনের ওপর দেখানোর অনুমতি দরকার।", Toast.LENGTH_LONG).show(); return }
        if (requestCode == 702) { handleDeviceCredentialResult(requestCode, resultCode); return }
        if (requestCode == 701 && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) { input.setText(spoken); sendMessage() }
        }
    }

    private fun enableFloatingAssistant() {
        if (!Settings.canDrawOverlays(this)) {
            AlertDialog.Builder(this).setTitle("ভাসমান AI অনুমতি")
                .setMessage("হোম স্ক্রিন ও অন্য অ্যাপের পাশে AHAD AI বুদবুদ দেখাতে 'Display over other apps' অনুমতি চালু করতে হবে।")
                .setPositiveButton("সেটিংস খুলুন") { _, _ ->
                    startActivityForResult(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")), 703)
                }.setNegativeButton("এখন নয়", null).show()
            return
        }
        requestMicrophoneForAssistant()
    }

    private fun requestMicrophoneForAssistant() {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 704)
            return
        }
        startAssistantService()
    }

    private fun startAssistantService() {
        try {
            val intent = Intent(this, FloatingAssistantService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
            Toast.makeText(this, "AHAD AI এখন স্ক্রিনের পাশে থাকবে। বুদবুদে চাপ দিয়ে কথা বলো।", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "ভাসমান AI চালু হয়নি: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 704) {
            if (grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) startAssistantService()
            else Toast.makeText(this, "ভয়েস সহকারীর জন্য Microphone অনুমতি প্রয়োজন। অনুমতি না দিলে শুধু ভাসমান আইকন চলবে না।", Toast.LENGTH_LONG).show()
        }
    }

    private fun showSettings() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22, 8, 22, 0) }
        fun field(hint: String, value: String, secret: Boolean = false) = EditText(this).apply { this.hint = hint; setSingleLine(true); setText(value); if (secret) inputType = 129 }
        val endpoint = field("API endpoint (.../chat/completions)", prefs.getString("endpoint", "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions") ?: "")
        val model = field("Model name", prefs.getString("model", "gemini-4-hydrogen") ?: "")
        val key = field("API key", prefs.getString("key", "") ?: "", true)
        val lock = CheckBox(this).apply {
            text = "Fingerprint / ফোনের PIN দিয়ে অ্যাপ লক"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("app_lock_enabled", true)
        }
        box.addView(endpoint); box.addView(model); box.addView(key); box.addView(lock)
        AlertDialog.Builder(this).setTitle("Online AI setup").setMessage("API key ব্যক্তিগত গোপন তথ্য। নিরাপদ provider ছাড়া কারও সঙ্গে শেয়ার করবে না।").setView(box)
            .setPositiveButton("Save") { _, _ -> prefs.edit().putString("endpoint", endpoint.text.toString().trim()).putString("model", model.text.toString().trim()).putString("key", key.text.toString().trim()).putBoolean("app_lock_enabled", lock.isChecked).apply(); status.text = "সেটিংস সংরক্ষিত" }
            .setNegativeButton("Cancel", null).show()
    }

    private fun launchableApps() = packageManager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
    ).filter { it.activityInfo.packageName != packageName }
        .distinctBy { it.activityInfo.packageName }
        .sortedBy { it.loadLabel(packageManager).toString().lowercase() }

    private fun tryLaunchRequestedApp(command: String): Boolean {
        val normalized = command.lowercase()
        val asksToOpen = listOf("খুল", "চালু", "open ", "launch ").any { normalized.contains(it) }
        if (!asksToOpen) return false
        val match = launchableApps()
            .map { it to it.loadLabel(packageManager).toString() }
            .filter { (_, label) -> label.length >= 3 && normalized.contains(label.lowercase()) }
            .maxByOrNull { it.second.length }
        if (match == null) {
            addMessage("AHAD AI", "কোন অ্যাপটি খুলতে হবে বুঝতে পারিনি। নিচের ‘অ্যাপ খুলুন’ বোতাম থেকে বেছে নাও।", false)
            showApps()
            return true
        }
        val launch = packageManager.getLaunchIntentForPackage(match.first.activityInfo.packageName)
        if (launch != null) {
            startActivity(launch)
            addMessage("AHAD AI", "${match.second} অ্যাপ খুলছি।", false)
        } else {
            addMessage("AHAD AI", "এই অ্যাপটি খোলা যাচ্ছে না।", false)
        }
        return true
    }

    private fun showApps() {
        val apps = launchableApps()
        val labels = apps.map { it.loadLabel(packageManager).toString() }.toMutableList()
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, labels)
        val search = EditText(this).apply {
            hint = "অ্যাপের নাম লিখে খুঁজুন"
            setSingleLine(true)
            setPadding(28, 12, 28, 12)
        }
        val list = ListView(this).apply {
            this.adapter = adapter
            dividerHeight = 1
            setOnItemClickListener { _, _, position, _ ->
                val selected = adapter.getItem(position) ?: return@setOnItemClickListener
                val info = apps.firstOrNull { it.loadLabel(packageManager).toString() == selected }
                info?.let { packageManager.getLaunchIntentForPackage(it.activityInfo.packageName)?.let(::startActivity) }
            }
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(search)
            addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { adapter.filter.filter(s) }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        AlertDialog.Builder(this).setTitle("তোমার ফোনের অ্যাপ").setView(content)
            .setNegativeButton("বন্ধ", null).show().window?.setLayout(
                (resources.displayMetrics.widthPixels * 0.88f).toInt(),
                (resources.displayMetrics.heightPixels * 0.72f).toInt()
            )
    }

    private fun showPhoneSettings() {
        val labels = arrayOf("Wi-Fi / Internet", "Bluetooth", "Display", "Sound", "Battery")
        val actions = arrayOf("android.settings.panel.action.INTERNET_CONNECTIVITY", "android.settings.BLUETOOTH_SETTINGS", "android.settings.DISPLAY_SETTINGS", "android.settings.SOUND_SETTINGS", "android.settings.BATTERY_SAVER_SETTINGS")
        AlertDialog.Builder(this).setTitle("ফোন সেটিংস").setItems(labels) { _, i -> try { startActivity(Intent(actions[i])) } catch (_: Exception) { Toast.makeText(this, "সেটিংস খোলা যায়নি", Toast.LENGTH_SHORT).show() } }.setNegativeButton("বন্ধ", null).show()
    }

    private fun authenticateForApp() {
        if (!appReady || !prefs.getBoolean("app_lock_enabled", true) || !needsUnlock || authShowing) return
        authShowing = true
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                val builder = BiometricPrompt.Builder(this)
                    .setTitle("AHAD AI নিরাপত্তা")
                    .setSubtitle("ফিঙ্গারপ্রিন্ট অথবা ফোনের স্ক্রিন লক দিয়ে খুলুন")
                    .setDescription("আপনার ব্যক্তিগত AI চ্যাট সুরক্ষিত রাখুন")
                if (Build.VERSION.SDK_INT >= 29) {
                    builder.setDeviceCredentialAllowed(true)
                } else {
                    builder.setNegativeButton("ফোনের PIN / পাসওয়ার্ড", mainExecutor) { _, _ ->
                        authShowing = false
                        openDeviceCredential()
                    }
                }
                val prompt = builder.build()
                prompt.authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        authShowing = false
                        needsUnlock = false
                        status.text = "নিরাপদে আনলক হয়েছে"
                    }
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        authShowing = false
                        if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                            showUnlockRetry("AHAD AI লক অবস্থায় আছে। খুলতে আবার চেষ্টা করো।")
                        } else {
                            showUnlockRetry("ফিঙ্গারপ্রিন্ট বা ফোনের PIN পাওয়া যায়নি। ফোনে Screen lock ও Fingerprint সেট করে আবার চেষ্টা করো।")
                        }
                    }
                })
            } catch (_: Exception) {
                authShowing = false
                showUnlockRetry("ফোনের নিরাপদ লক চালু নেই। আগে ফোনের Settings থেকে PIN ও Fingerprint সেট করো।")
            }
        } else {
            authShowing = false
            openDeviceCredential()
        }
    }

    private fun openDeviceCredential() {
        try {
            val km = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
            val intent = km.createConfirmDeviceCredentialIntent("AHAD AI", "ফোনের PIN বা পাসওয়ার্ড দিয়ে আনলক করো")
            if (intent != null) startActivityForResult(intent, 702)
            else showUnlockRetry("ফোনে Screen lock PIN বা Password সেট করা নেই।")
        } catch (_: Exception) {
            showUnlockRetry("এই ফোনে নিরাপদ লক চালু করা যাচ্ছে না।")
        }
    }

    private fun showUnlockRetry(message: String) {
        if (isFinishing) return
        AlertDialog.Builder(this)
            .setTitle("AHAD AI লক করা")
            .setMessage(message)
            .setCancelable(false)
            .setPositiveButton("আবার চেষ্টা") { _, _ -> authenticateForApp() }
            .setNegativeButton("ফোনের নিরাপত্তা সেটিংস") { _, _ ->
                try { startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } catch (_: Exception) {}
            }
            .show()
    }

    override fun onStart() {
        super.onStart()
        if (appReady && prefs.getBoolean("app_lock_enabled", true) && needsUnlock) {
            window.decorView.post { authenticateForApp() }
        }
    }

    override fun onStop() {
        if (appReady && !isChangingConfigurations && prefs.getBoolean("app_lock_enabled", true)) {
            needsUnlock = true
        }
        super.onStop()
    }

    @Deprecated("Deprecated by Android; retained for broad device compatibility")
    private fun handleDeviceCredentialResult(requestCode: Int, resultCode: Int) {
        if (requestCode == 702) {
            authShowing = false
            if (resultCode == RESULT_OK) {
                needsUnlock = false
                status.text = "নিরাপদে আনলক হয়েছে"
            } else {
                showUnlockRetry("ফোনের PIN সঠিকভাবে দেওয়া হয়নি। আবার চেষ্টা করো।")
            }
        }
    }

    override fun onDestroy() { worker.shutdownNow(); speaker?.stop(); speaker?.shutdown(); speaker = null; super.onDestroy() }
}

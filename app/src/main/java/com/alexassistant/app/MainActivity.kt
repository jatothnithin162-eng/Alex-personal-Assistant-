package com.alexassistant.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.media.MediaMetadataRetriever
import android.provider.OpenableColumns
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import android.graphics.Color
import android.graphics.BitmapFactory
import android.util.Base64
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import org.json.JSONObject
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import java.util.Locale
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private val ALEX_AI_BACKEND_URL = "https://alex-websites-and-apps.jatothnithin162.workers.dev"
    private lateinit var tts: TextToSpeech
    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private lateinit var language: Spinner
    private lateinit var output: TextView
    private lateinit var input: EditText
    private lateinit var emotion: Spinner
    private var ttsReady = false
    private var pendingMediaUri: Uri? = null
    private var pendingAvatarUri: Uri? = null
    private var pendingVoiceUri: Uri? = null
    private var pendingEditVideoUri: Uri? = null
    private var pendingEditReferenceUri: Uri? = null
    private lateinit var attachmentLabel: TextView

    // Regional dialects use the nearest Android speech locale until Alex has its own trained speech model.
    private data class VoiceLanguage(val label: String, val locale: String, val note: String = "")
    private val languages = listOf(
        VoiceLanguage("English", "en-IN"),
        VoiceLanguage("తెలుగు", "te-IN"),
        VoiceLanguage("हिन्दी", "hi-IN"),
        VoiceLanguage("தமிழ்", "ta-IN"),
        VoiceLanguage("ಕನ್ನಡ", "kn-IN"),
        VoiceLanguage("മലയാളം", "ml-IN"),
        VoiceLanguage("मराठी", "mr-IN"),
        VoiceLanguage("বাংলা", "bn-IN"),
        VoiceLanguage("ગુજરાતી", "gu-IN"),
        VoiceLanguage("ਪੰਜਾਬੀ", "pa-IN"),
        VoiceLanguage("اردو", "ur-IN"),
        VoiceLanguage("ଓଡ଼ିଆ", "or-IN"),
        VoiceLanguage("संस्कृतम्", "hi-IN", "Uses Hindi speech services where Sanskrit is unavailable"),
        VoiceLanguage("Banjara / Lambadi (local training)", "te-IN", "Community phrase training; Telugu speech-service fallback"),
        VoiceLanguage("Warangal Telugu dialect (local training)", "te-IN", "Community phrase training with Telugu speech services")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 10, 15)
        window.navigationBarColor = Color.rgb(8, 10, 15)
        tts = TextToSpeech(this, this)
        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()
        if (auth.currentUser == null) {
            showAuthDialog(createAccount = false)
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 18, 22, 18)
            setBackgroundColor(Color.rgb(8, 10, 15))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = TextView(this).apply {
            text = "ALEX"
            textSize = 20f
            letterSpacing = 0.16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        topBar.addView(brand, LinearLayout.LayoutParams(0, 48, 1f))
        val settingsButton = TextView(this).apply {
            text = "⚙"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(220, 228, 239))
            setPadding(12, 4, 12, 4)
            setOnClickListener { showSettings() }
        }
        topBar.addView(settingsButton, LinearLayout.LayoutParams(48, 48))
        root.addView(topBar)

        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val welcome = TextView(this).apply {
            text = "Welcome to Alex"
            textSize = 27f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        center.addView(welcome)
        center.addView(TextView(this).apply {
            text = "Your personal assistant"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(157, 168, 184))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 34))

        val logo = TextView(this).apply {
            text = "A"
            textSize = 48f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(232, 239, 249))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(73, 91, 116), Color.rgb(16, 23, 34))).apply {
                shape = GradientDrawable.OVAL
                setStroke(2, Color.rgb(111, 132, 160))
            }
        }
        center.addView(logo, LinearLayout.LayoutParams(118, 118).apply {
            topMargin = 34
            bottomMargin = 24
            gravity = Gravity.CENTER
        })
        val status = TextView(this).apply {
            text = "How can I help you?"
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(205, 215, 229))
        }
        center.addView(status, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 44))
        output = TextView(this).apply {
            text = "Say “Hey Alex” or type a message below."
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(145, 157, 174))
            setPadding(8, 8, 8, 8)
        }
        center.addView(output, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 72))
        root.addView(center, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12, 6, 8, 6)
            background = GradientDrawable().apply {
                setColor(Color.rgb(25, 31, 42))
                cornerRadius = 30f
                setStroke(1, Color.rgb(58, 69, 86))
            }
        }
        input = EditText(this).apply {
            hint = "Type to Alex…"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(139, 150, 166))
            textSize = 16f
            setSingleLine(true)
            background = null
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
                    reply(text.toString())
                    true
                } else false
            }
        }
        val plusButton = TextView(this).apply {
            text = "+"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setOnClickListener { showAttachmentOptions() }
        }
        composer.addView(plusButton, LinearLayout.LayoutParams(42, 48))
        composer.addView(input, LinearLayout.LayoutParams(0, 54, 1f))
        val sendButton = TextView(this).apply {
            text = "➤"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setOnClickListener { reply(input.text.toString()) }
        }
        composer.addView(sendButton, LinearLayout.LayoutParams(44, 48))
        val micButton = TextView(this).apply {
            text = "🎙"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setOnClickListener { startListening() }
        }
        composer.addView(micButton, LinearLayout.LayoutParams(48, 48))
        attachmentLabel = TextView(this).apply {
            text = ""
            textSize = 12f
            setTextColor(Color.rgb(174, 190, 210))
            visibility = android.view.View.GONE
            setPadding(12, 6, 12, 6)
        }
        root.addView(attachmentLabel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(composer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 64).apply {
            bottomMargin = 8
        })

        setContentView(root)
        listenForCloudMessages()
    }

    private fun showAuthDialog(createAccount: Boolean) {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 12, 28, 4) }
        val emailField = EditText(this).apply { hint = "Email address"; inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS }
        val passwordField = EditText(this).apply { hint = "Password (at least 6 characters)"; inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
        panel.addView(emailField); panel.addView(passwordField)
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (createAccount) "Create your Alex account" else "Sign in to Alex")
            .setMessage("Your conversations are stored privately in your Firebase account.")
            .setView(panel)
            .setPositiveButton(if (createAccount) "Create account" else "Sign in", null)
            .setNegativeButton(if (createAccount) "Back to sign in" else "Create account") { _, _ -> showAuthDialog(createAccount = !createAccount) }
            .setCancelable(false).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val email = emailField.text.toString().trim()
                val password = passwordField.text.toString()
                if (email.isBlank() || password.length < 6) { Toast.makeText(this, "Enter a valid email and a password of at least 6 characters.", Toast.LENGTH_LONG).show(); return@setOnClickListener }
                val task = if (createAccount) auth.createUserWithEmailAndPassword(email, password) else auth.signInWithEmailAndPassword(email, password)
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                task.addOnCompleteListener(this) { result ->
                    if (result.isSuccessful) { Toast.makeText(this, "Alex account connected.", Toast.LENGTH_SHORT).show(); dialog.dismiss(); recreate() }
                    else { dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true; Toast.makeText(this, result.exception?.localizedMessage ?: "Account sign-in failed.", Toast.LENGTH_LONG).show() }
                }
            }
        }
        dialog.show()
    }

    private fun showNotes() {
        val prefs = getSharedPreferences("alex-notes", MODE_PRIVATE)
        fun readNotes(): org.json.JSONArray = try { org.json.JSONArray(prefs.getString("items", "[]") ?: "[]") } catch (_: Exception) { org.json.JSONArray() }
        fun render() {
            val notes = readNotes()
            val labels = Array(notes.length()) { i -> notes.optJSONObject(i)?.optString("text", "") ?: "" }
            val builder = AlertDialog.Builder(this).setTitle("Alex Notes")
            if (labels.isEmpty()) builder.setMessage("No notes yet. Tap Add note to create one.") else builder.setItems(labels) { _, which ->
                AlertDialog.Builder(this).setTitle("Note").setMessage(labels[which])
                    .setPositiveButton("Delete") { _, _ ->
                        val updated = org.json.JSONArray()
                        for (i in 0 until notes.length()) if (i != which) updated.put(notes.get(i))
                        prefs.edit().putString("items", updated.toString()).apply(); render()
                    }.setNegativeButton("Close", null).show()
            }
            builder.setPositiveButton("Add note") { _, _ ->
                val field = EditText(this).apply { hint = "Write a note"; minLines = 3; gravity = Gravity.TOP }
                AlertDialog.Builder(this).setTitle("New note").setView(field)
                    .setPositiveButton("Save") { _, _ ->
                        val value = field.text.toString().trim()
                        if (value.isNotEmpty()) { val updated = readNotes(); updated.put(JSONObject().put("text", value).put("createdAt", System.currentTimeMillis())); prefs.edit().putString("items", updated.toString()).apply() }
                        render()
                    }.setNegativeButton("Cancel", null).show()
            }.setNegativeButton("Close", null).show()
        }
        render()
    }

    private fun reminderAlarmId(item: JSONObject): Int =
        (item.optLong("id", item.optLong("createdAt", 1L)) % Int.MAX_VALUE).toInt().coerceAtLeast(1)

    private fun scheduleReminder(id: Int, title: String, triggerAt: Long) {
        val alarmManager = getSystemService(ALARM_SERVICE) as android.app.AlarmManager
        val intent = Intent(this, ReminderReceiver::class.java)
            .putExtra(ReminderReceiver.EXTRA_TITLE, title)
            .putExtra(ReminderReceiver.EXTRA_ID, id)
        val pending = android.app.PendingIntent.getBroadcast(
            this, id, intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerAt, pending)
    }

    private fun cancelReminder(item: JSONObject) {
        val id = reminderAlarmId(item)
        val intent = Intent(this, ReminderReceiver::class.java)
        val pending = android.app.PendingIntent.getBroadcast(
            this, id, intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        (getSystemService(ALARM_SERVICE) as android.app.AlarmManager).cancel(pending)
        pending.cancel()
    }

    private fun showReminders() {
        val prefs = getSharedPreferences("alex-reminders", MODE_PRIVATE)
        fun readItems(): org.json.JSONArray = try {
            org.json.JSONArray(prefs.getString("items", "[]") ?: "[]")
        } catch (_: Exception) { org.json.JSONArray() }

        fun render() {
            val items = readItems()
            val labels = Array(items.length()) { i ->
                val item = items.optJSONObject(i)
                val whenAt = item?.optLong("whenAt", 0L) ?: 0L
                val whenText = if (whenAt > 0L)
                    java.text.SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault()).format(java.util.Date(whenAt))
                else item?.optString("when", "") ?: ""
                (item?.optString("title") ?: "Reminder") + " — " + whenText
            }
            val builder = AlertDialog.Builder(this).setTitle("Alex Reminders")
            if (labels.isEmpty()) builder.setMessage("No reminders yet. Tap Add reminder to create one.")
            else builder.setItems(labels) { _, which ->
                val selected = items.optJSONObject(which) ?: return@setItems
                AlertDialog.Builder(this).setTitle("Delete reminder?")
                    .setMessage(labels[which])
                    .setPositiveButton("Delete") { _, _ ->
                        cancelReminder(selected)
                        val updated = org.json.JSONArray()
                        for (i in 0 until items.length()) if (i != which) updated.put(items.get(i))
                        prefs.edit().putString("items", updated.toString()).apply()
                        render()
                    }.setNegativeButton("Keep", null).show()
            }
            builder.setPositiveButton("Add reminder") { _, _ ->
                val panel = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(22, 4, 22, 0)
                }
                val titleField = EditText(this).apply { hint = "Reminder title" }
                val selectedTime = java.util.Calendar.getInstance().apply { add(java.util.Calendar.MINUTE, 5) }
                val dateButton = Button(this).apply { text = "Date: " + java.text.SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(selectedTime.time) }
                val timeButton = Button(this).apply { text = "Time: " + java.text.SimpleDateFormat("h:mm a", Locale.getDefault()).format(selectedTime.time) }
                dateButton.setOnClickListener {
                    android.app.DatePickerDialog(this@MainActivity,
                        { _, year, month, day ->
                            selectedTime.set(java.util.Calendar.YEAR, year)
                            selectedTime.set(java.util.Calendar.MONTH, month)
                            selectedTime.set(java.util.Calendar.DAY_OF_MONTH, day)
                            dateButton.text = "Date: " + java.text.SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(selectedTime.time)
                        },
                        selectedTime.get(java.util.Calendar.YEAR),
                        selectedTime.get(java.util.Calendar.MONTH),
                        selectedTime.get(java.util.Calendar.DAY_OF_MONTH)
                    ).show()
                }
                timeButton.setOnClickListener {
                    android.app.TimePickerDialog(this@MainActivity,
                        { _, hour, minute ->
                            selectedTime.set(java.util.Calendar.HOUR_OF_DAY, hour)
                            selectedTime.set(java.util.Calendar.MINUTE, minute)
                            selectedTime.set(java.util.Calendar.SECOND, 0)
                            selectedTime.set(java.util.Calendar.MILLISECOND, 0)
                            timeButton.text = "Time: " + java.text.SimpleDateFormat("h:mm a", Locale.getDefault()).format(selectedTime.time)
                        },
                        selectedTime.get(java.util.Calendar.HOUR_OF_DAY),
                        selectedTime.get(java.util.Calendar.MINUTE),
                        false
                    ).show()
                }
                panel.addView(titleField)
                panel.addView(dateButton)
                panel.addView(timeButton)
                AlertDialog.Builder(this).setTitle("New reminder").setView(panel)
                    .setPositiveButton("Schedule reminder") { _, _ ->
                        val title = titleField.text.toString().trim()
                        val triggerAt = selectedTime.timeInMillis
                        if (title.isEmpty()) {
                            Toast.makeText(this, "Enter a reminder title.", Toast.LENGTH_LONG).show()
                        } else if (triggerAt <= System.currentTimeMillis()) {
                            Toast.makeText(this, "Choose a future date and time.", Toast.LENGTH_LONG).show()
                        } else {
                            val id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt().coerceAtLeast(1)
                            val item = JSONObject().put("id", id).put("title", title)
                                .put("whenAt", triggerAt).put("createdAt", System.currentTimeMillis())
                            val updated = readItems().put(item)
                            prefs.edit().putString("items", updated.toString()).apply()
                            scheduleReminder(id, title, triggerAt)
                            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 52)
                            }
                            Toast.makeText(this, "Reminder scheduled.", Toast.LENGTH_LONG).show()
                            render()
                        }
                    }.setNegativeButton("Cancel", null).show()
            }.setNegativeButton("Close", null).show()
        }
        render()
    }

    private fun saveCloudMessage(role: String, message: String) {
        val uid = auth.currentUser?.uid ?: return
        val safeText = message.trim().take(12000)
        if (safeText.isEmpty()) return
        firestore.collection("users").document(uid).collection("messages")
            .add(mapOf("role" to role, "text" to safeText, "createdAt" to FieldValue.serverTimestamp()))
            .addOnFailureListener { Toast.makeText(this, "Cloud sync failed. Check internet and Firestore setup.", Toast.LENGTH_LONG).show() }
    }

    private fun listenForCloudMessages() {
        val uid = auth.currentUser?.uid ?: return
        firestore.collection("users").document(uid).collection("messages")
            .orderBy("createdAt", Query.Direction.DESCENDING).limit(1)
            .addSnapshotListener(this) { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val latest = snapshot?.documents?.firstOrNull() ?: return@addSnapshotListener
                val latestText = latest.getString("text") ?: return@addSnapshotListener
                if (output.text.isNullOrBlank() || output.text == "Say “Hey Alex” or type a message below.") output.text = latestText
            }
    }

    private fun showAttachmentOptions() {
        val choices = arrayOf("Camera", "Photos", "Files", "Plugins")
        AlertDialog.Builder(this).setTitle("Add to Alex").setItems(choices) { _, which ->
            when (which) {
                0 -> openCamera()
                1 -> openPhotos()
                2 -> openFiles()
                3 -> showPlugins()
            }
        }.show()
    }

    private fun openCamera() {
        val intent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
        try { startActivityForResult(intent, 45) }
        catch (_: Exception) { Toast.makeText(this, "No camera app is available.", Toast.LENGTH_LONG).show() }
    }

    private fun openPhotos() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, 46)
    }

    private fun openFiles() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*", "audio/*", "application/pdf", "text/*"))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, 47)
    }

    private fun showPlugins() {
        AlertDialog.Builder(this).setTitle("Alex Plugins")
            .setMessage("Plugin connections will appear here. Plugin account connections and AI tool hand-offs are not connected in this demo yet.")
            .setPositiveButton("OK", null).show()
    }

    private fun setAttachment(uri: Uri, label: String) {
        pendingMediaUri = uri
        attachmentLabel.text = "Attached: " + label
        attachmentLabel.visibility = android.view.View.VISIBLE
        input.hint = "Ask Alex about this attachment…"
    }

    private fun showSettings() {
        val items = arrayOf("Language", "Voice expression", "Chat", "Notes", "Reminders", "Language learning tools", "Personal Avatar & Voice Studio", "AI Video Editor", "AI Content Creator", "Connect apps & AI services")
        AlertDialog.Builder(this)
            .setTitle("Alex Settings")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showLanguageSettings()
                    1 -> showEmotionSettings()
                    2 -> showSimpleInfo("Chat", "Chat with Alex using text or voice from the main screen.")
                    3 -> showNotes()
                    4 -> showReminders()
                    5 -> showLanguageTools()
                    6 -> showAvatarVoiceStudio()
                    7 -> showVideoEditor()
                    8 -> showContentCreator()
                    9 -> showConnections()
                }
            }
            .show()
    }

    // One place for voice-triggered and manual service connection requests.
    // OAuth is intentionally not simulated: production connections require Alex's registered app IDs,
    // exact callback URLs, backend token exchange, and provider review where applicable.
    private fun showConnections() {
        val services = arrayOf(
            "ChatGPT / OpenAI", "Google Gemini", "YouTube", "Instagram",
            "Facebook", "TikTok", "LinkedIn", "X"
        )
        val descriptions = arrayOf(
            "AI chat and content generation",
            "AI chat and content generation",
            "YouTube channel access and video publishing",
            "Instagram creator/business publishing where supported",
            "Facebook Page publishing",
            "TikTok publishing where approved",
            "LinkedIn publishing",
            "X publishing"
        )
        val prefs = getSharedPreferences("alex-connected-services", MODE_PRIVATE)
        val states = services.map { name ->
            if (prefs.getBoolean("connected_" + name, false)) "Connected" else "Not connected"
        }
        val rows = services.indices.map { i ->
            services[i] + "  •  " + states[i] + "\\n" + descriptions[i]
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Connect apps & AI services")
            .setItems(rows) { _, which ->
                AlertDialog.Builder(this)
                    .setTitle("Connect " + services[which])
                    .setMessage("Alex's secure sign-in connection for this service is not configured yet. The app needs its official developer registration, OAuth client details and secure callback backend before it can open a real permission screen. Your password must only be entered on the provider's official sign-in page.")
                    .setPositiveButton("OK", null)
                    .show()
            }
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showLanguageSettings() {
        val labels = languages.map { it.label }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Choose language")
            .setSingleChoiceItems(labels, getSharedPreferences("alex-settings", MODE_PRIVATE)
                .getInt("language_index", 0).coerceIn(languages.indices)) { dialog, which ->
                getSharedPreferences("alex-settings", MODE_PRIVATE).edit().putInt("language_index", which).apply()
                applyVoiceLanguage()
                dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun showEmotionSettings() {
        val styles = arrayOf("Natural", "Warm & friendly", "Cheerful", "Calm", "Empathetic", "Sad", "Excited", "Serious")
        AlertDialog.Builder(this).setTitle("Voice expression")
            .setSingleChoiceItems(styles, getSharedPreferences("alex-settings", MODE_PRIVATE)
                .getInt("emotion_index", 0).coerceIn(styles.indices)) { dialog, which ->
                getSharedPreferences("alex-settings", MODE_PRIVATE).edit().putInt("emotion_index", which).apply()
                // Keep the selected style in settings; the speech engine applies it before speaking.
                dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun showLanguageTools() {
        val items = arrayOf("Learn from media", "Community language lab", "View learning queue", "Export language dataset")
        AlertDialog.Builder(this).setTitle("Language learning tools")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showMediaLearningDialog()
                    1 -> showLanguageLab()
                    2 -> showMediaQueue()
                    3 -> exportLanguageDataset()
                }
            }.show()
    }

    // Content creation planner. Requests are saved locally; rendering and social publishing need provider/API backends and user authorization.
    private fun showContentCreator() {
        val prefs = getSharedPreferences("alex-content-creator", MODE_PRIVATE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 6, 22, 0)
        }
        val type = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                arrayOf("Interview", "Two-person conversation", "Podcast", "Advertisement", "Product promotion", "Educational video", "Social-media reel"))
            setSelection(prefs.getInt("content_type", 0).coerceIn(0, 6))
        }
        val topic = EditText(this).apply {
            hint = "Topic / product / campaign"
            setText(prefs.getString("topic", ""))
        }
        val roles = EditText(this).apply {
            hint = "Avatar roles (e.g. Host and AI guest)"
            setText(prefs.getString("roles", "Host and guest"))
        }
        val script = EditText(this).apply {
            hint = "Script or conversation instructions"
            minLines = 3
            setText(prefs.getString("script", ""))
        }
        val languageChoice = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                arrayOf("English", "Telugu", "Hindi", "Other / specify in instructions"))
            setSelection(prefs.getInt("language", 0).coerceIn(0, 3))
        }
        val style = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                arrayOf("Natural", "Friendly", "Professional", "Energetic", "Emotional"))
            setSelection(prefs.getInt("style", 0).coerceIn(0, 4))
        }
        val platforms = EditText(this).apply {
            hint = "Platforms (YouTube, Instagram, Facebook, TikTok...)"
            setText(prefs.getString("platforms", "YouTube, Instagram"))
        }
        val aiProvider = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                arrayOf("Auto-select best connected AI", "OpenAI", "Google Gemini", "Anthropic Claude", "xAI Grok", "DeepSeek", "Other compatible API"))
            setSelection(prefs.getInt("ai_provider", 0).coerceIn(0, 6))
        }
        val videoProvider = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                arrayOf("Auto-select video engine", "OpenAI video (if available)", "Google Veo (if available)", "Runway (if available)", "Pika (if available)", "Other video API"))
            setSelection(prefs.getInt("video_provider", 0).coerceIn(0, 5))
        }
        val platformChoices = arrayOf("YouTube", "Instagram", "Facebook", "TikTok", "LinkedIn", "X")
        val selectedPlatforms = prefs.getStringSet("selected_platforms", setOf("YouTube", "Instagram")) ?: setOf("YouTube", "Instagram")
        val platformChecks = platformChoices.map { name ->
            CheckBox(this).apply { text = name; isChecked = selectedPlatforms.contains(name) }
        }
        val consent = CheckBox(this).apply {
            text = "I own or have permission to use the selected avatar, voice, music and media."
            isChecked = prefs.getBoolean("consent", false)
        }
        val status = TextView(this).apply {
            text = "Create a production brief for an AI video. Generation and direct social posting are not connected yet."
            setTextColor(Color.DKGRAY)
            textSize = 13f
            setPadding(0, 10, 0, 8)
        }
        listOf<TextView>().forEach { }
        layout.addView(TextView(this).apply { text = "Content type"; setTextColor(Color.DKGRAY) })
        layout.addView(type)
        layout.addView(topic)
        layout.addView(roles)
        layout.addView(TextView(this).apply { text = "Language"; setTextColor(Color.DKGRAY) })
        layout.addView(languageChoice)
        layout.addView(TextView(this).apply { text = "Voice / delivery style"; setTextColor(Color.DKGRAY) })
        layout.addView(style)
        layout.addView(script)
        layout.addView(TextView(this).apply { text = "AI assistant / script provider"; setTextColor(Color.DKGRAY) })
        layout.addView(aiProvider)
        layout.addView(TextView(this).apply { text = "Video generation provider"; setTextColor(Color.DKGRAY) })
        layout.addView(videoProvider)
        layout.addView(TextView(this).apply { text = "Publish destinations"; setTextColor(Color.DKGRAY) })
        platformChecks.forEach { layout.addView(it) }
        layout.addView(platforms)
        layout.addView(consent)
        layout.addView(status)
        AlertDialog.Builder(this)
            .setTitle("Alex AI Content Creator")
            .setMessage("Plan interviews, avatar conversations, podcasts, advertisements and social videos.")
            .setView(layout)
            .setNegativeButton("Close", null)
            .setNeutralButton("Save plan", null)
            .setPositiveButton("Prepare creation brief", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    fun savePlan() {
                        prefs.edit()
                            .putInt("content_type", type.selectedItemPosition)
                            .putString("topic", topic.text.toString().trim())
                            .putString("roles", roles.text.toString().trim())
                            .putString("script", script.text.toString().trim())
                            .putInt("language", languageChoice.selectedItemPosition)
                            .putInt("style", style.selectedItemPosition)
                            .putString("platforms", platforms.text.toString().trim())
                            .putInt("ai_provider", aiProvider.selectedItemPosition)
                            .putInt("video_provider", videoProvider.selectedItemPosition)
                            .putStringSet("selected_platforms", platformChecks.filter { it.isChecked }.map { it.text.toString() }.toSet())
                            .putBoolean("consent", consent.isChecked)
                            .putLong("updated_at", System.currentTimeMillis())
                            .apply()
                    }
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                        savePlan()
                        output.text = "Content creation plan saved on this device. AI video generation and social publishing are not connected yet."
                        Toast.makeText(this, "Content plan saved", Toast.LENGTH_SHORT).show()
                    }
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        if (topic.text.toString().isBlank() || script.text.toString().isBlank()) {
                            Toast.makeText(this, "Enter a topic and script or conversation instructions.", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        savePlan()
                        val brief = "ALEX AI CONTENT CREATION BRIEF\\n" +
                            "Type: ${type.selectedItem}\\nTopic: ${topic.text}\\nAvatar roles: ${roles.text}\\n" +
                            "Language: ${languageChoice.selectedItem}\\nDelivery: ${style.selectedItem}\\n" +
                            "Script/instructions: ${script.text}\\nAI provider: ${aiProvider.selectedItem}\\n" +
                            "Video engine: ${videoProvider.selectedItem}\\nPublish destinations: ${platformChecks.filter { it.isChecked }.joinToString { it.text }}\\n" +
                            "Additional platforms: ${platforms.text}\\nConsent confirmed: ${consent.isChecked}\\n" +
                            "Status: Brief prepared locally. AI rendering, voice/avatar generation and direct publishing require secure provider integrations."
                        output.text = "Creation brief prepared and saved. Connect an AI video backend and authorized social accounts to generate and publish."
                        AlertDialog.Builder(this).setTitle("Creation brief").setMessage(brief)
                            .setPositiveButton("Copy brief") { _, _ ->
                                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Alex content brief", brief))
                                Toast.makeText(this, "Brief copied", Toast.LENGTH_SHORT).show()
                            }.setNegativeButton("Close", null).show()
                    }
                }
            }.show()
    }

    // Personal avatar/voice profile is stored as app-private metadata plus user-selected media URIs.
    // Actual voice cloning and avatar video rendering require a secure generation backend.
    private fun showAvatarVoiceStudio() {
        val prefs = getSharedPreferences("alex-avatar-profile", MODE_PRIVATE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 6, 22, 0)
        }
        val profileName = EditText(this).apply {
            hint = "Profile name (e.g. My Avatar)"
            setText(prefs.getString("profile_name", "My Avatar"))
        }
        val script = EditText(this).apply {
            hint = "Video script or topic (e.g. Explain AI in Telugu)"
            minLines = 2
            setText(prefs.getString("last_video_prompt", ""))
        }
        val avatarStatus = TextView(this).apply {
            text = if (prefs.getString("avatar_uri", null).isNullOrBlank()) "No personal photo selected"
                else "Personal photo saved in this profile"
            setTextColor(Color.DKGRAY)
            textSize = 13f
        }
        val voiceStatus = TextView(this).apply {
            text = if (prefs.getString("voice_uri", null).isNullOrBlank()) "No voice recording selected"
                else "Voice recording saved in this profile"
            setTextColor(Color.DKGRAY)
            textSize = 13f
        }
        layout.addView(profileName)
        layout.addView(Button(this).apply {
            text = "Choose my photo"
            setOnClickListener {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                startActivityForResult(pick, 48)
            }
        })
        layout.addView(avatarStatus)
        layout.addView(Button(this).apply {
            text = "Choose my voice recording"
            setOnClickListener {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "audio/*"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                startActivityForResult(pick, 49)
            }
        })
        layout.addView(voiceStatus)
        layout.addView(script)
        AlertDialog.Builder(this)
            .setTitle("Personal Avatar & Voice Studio")
            .setMessage("Save your own photo and a voice recording as a reusable profile. Use only your own likeness and voice, or material you have explicit permission to use.")
            .setView(layout)
            .setNegativeButton("Close", null)
            .setNeutralButton("Save profile", null)
            .setPositiveButton("Prepare avatar video", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                        val name = profileName.text.toString().trim().ifEmpty { "My Avatar" }
                        prefs.edit()
                            .putString("profile_name", name)
                            .putString("last_video_prompt", script.text.toString().trim())
                            .apply()
                        pendingAvatarUri?.let { prefs.edit().putString("avatar_uri", it.toString()).apply() }
                        pendingVoiceUri?.let { prefs.edit().putString("voice_uri", it.toString()).apply() }
                        output.text = "Saved '$name' profile on this device. Avatar rendering and voice cloning are not connected yet."
                        Toast.makeText(this, "Avatar and voice profile saved", Toast.LENGTH_SHORT).show()
                    }
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val name = profileName.text.toString().trim().ifEmpty { "My Avatar" }
                        prefs.edit().putString("profile_name", name)
                            .putString("last_video_prompt", script.text.toString().trim()).apply()
                        pendingAvatarUri?.let { prefs.edit().putString("avatar_uri", it.toString()).apply() }
                        pendingVoiceUri?.let { prefs.edit().putString("voice_uri", it.toString()).apply() }
                        val hasPhoto = !prefs.getString("avatar_uri", null).isNullOrBlank()
                        val hasVoice = !prefs.getString("voice_uri", null).isNullOrBlank()
                        output.text = if (hasPhoto && hasVoice && script.text.isNotBlank()) {
                            "Your avatar video request is prepared. Photo and voice profile are saved, but video generation is not connected yet."
                        } else {
                            "Please save a photo, a voice recording and a video script before preparing your avatar video."
                        }
                    }
                }
            }.show()
    }

    // Prompt-based video edit request builder. Rendering is performed only after a secure AI video backend is connected.
    private fun showVideoEditor() {
        val prefs = getSharedPreferences("alex-video-edit", MODE_PRIVATE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 6, 22, 0)
        }
        val instruction = EditText(this).apply {
            hint = "Describe exactly what to change…\nExample: Change my shirt to a black suit, replace the background with a beach, keep my face and body unchanged."
            minLines = 4
            gravity = Gravity.TOP
            setText(prefs.getString("last_instruction", ""))
        }
        val videoStatus = TextView(this).apply {
            text = if (prefs.getString("source_video_uri", null).isNullOrBlank()) "No video selected"
                else "A source video is saved in the edit workspace"
            setTextColor(Color.DKGRAY)
            textSize = 13f
        }
        val referenceStatus = TextView(this).apply {
            text = if (prefs.getString("reference_image_uri", null).isNullOrBlank()) "No reference image selected (optional)"
                else "A reference image is saved"
            setTextColor(Color.DKGRAY)
            textSize = 13f
        }
        layout.addView(Button(this).apply {
            text = "Choose video to edit"
            setOnClickListener {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "video/*"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                startActivityForResult(pick, 50)
            }
        })
        layout.addView(videoStatus)
        layout.addView(Button(this).apply {
            text = "Choose reference photo (optional)"
            setOnClickListener {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                startActivityForResult(pick, 51)
            }
        })
        layout.addView(referenceStatus)
        layout.addView(TextView(this).apply {
            text = "You can request outfit, shoes, watch, accessories, background, lighting, subtitles and on-screen text changes. Describe what must stay unchanged too."
            textSize = 12f
            setTextColor(Color.DKGRAY)
            setPadding(0, 8, 0, 8)
        })
        layout.addView(instruction)
        AlertDialog.Builder(this)
            .setTitle("Alex — AI Video Editor")
            .setMessage("Choose a video and tell Alex the edits in your own words. Use only videos and reference images you own or have permission to edit.")
            .setView(layout)
            .setNegativeButton("Close", null)
            .setNeutralButton("Save edit request", null)
            .setPositiveButton("Prepare changes", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                        val text = instruction.text.toString().trim()
                        prefs.edit().putString("last_instruction", text)
                            .putString("source_video_uri", pendingEditVideoUri?.toString() ?: prefs.getString("source_video_uri", ""))
                            .putString("reference_image_uri", pendingEditReferenceUri?.toString() ?: prefs.getString("reference_image_uri", ""))
                            .apply()
                        output.text = "Video edit instructions saved on this device. No video has been rendered."
                        Toast.makeText(this, "Edit request saved", Toast.LENGTH_SHORT).show()
                    }
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val video = pendingEditVideoUri?.toString() ?: prefs.getString("source_video_uri", null)
                        val text = instruction.text.toString().trim()
                        if (video.isNullOrBlank() || text.isBlank()) {
                            Toast.makeText(this, "Choose a video and describe the changes first.", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        prefs.edit().putString("last_instruction", text)
                            .putString("source_video_uri", video)
                            .putString("reference_image_uri", pendingEditReferenceUri?.toString() ?: prefs.getString("reference_image_uri", ""))
                            .putLong("request_created_at", System.currentTimeMillis())
                            .putString("request_status", "Prepared — AI video editing backend not connected")
                            .apply()
                        output.text = "Your video edit request is prepared. Requested changes: $text. Actual rendering is waiting for the AI video editing backend."
                    }
                }
            }.show()
    }

    private fun showSimpleInfo(title: String, message: String) {
        AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton("OK", null).show()
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        applyVoiceLanguage()
    }

    private fun selectedVoice(): VoiceLanguage = languages.getOrNull(language.selectedItemPosition) ?: languages[0]
    private fun applyVoiceLanguage() {
        if (ttsReady) {
            val result = tts.setLanguage(Locale.forLanguageTag(selectedVoice().locale))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                output.text = "This device has no installed voice for ${selectedVoice().label}. Install a compatible speech voice or choose another language."
            }
        }
    }

    // Android basic TTS supports pitch and rate, not full emotional prosody.
    // These presets are approximations until an expressive neural TTS backend is connected.
    private fun applyVoiceExpression() {
        if (!ttsReady) return
        val selectedExpression = getSharedPreferences("alex-settings", MODE_PRIVATE).getInt("emotion_index", 0)
        when (selectedExpression) {
            1 -> { tts.setPitch(1.03f); tts.setSpeechRate(0.94f) }
            2 -> { tts.setPitch(1.12f); tts.setSpeechRate(1.08f) }
            3 -> { tts.setPitch(0.94f); tts.setSpeechRate(0.82f) }
            4 -> { tts.setPitch(0.96f); tts.setSpeechRate(0.88f) }
            5 -> { tts.setPitch(0.86f); tts.setSpeechRate(0.78f) }
            6 -> { tts.setPitch(1.16f); tts.setSpeechRate(1.16f) }
            7 -> { tts.setPitch(0.92f); tts.setSpeechRate(0.9f) }
            else -> { tts.setPitch(1.0f); tts.setSpeechRate(1.0f) }
        }
    }

    private fun speakReply() {
        applyVoiceLanguage()
        applyVoiceExpression()
        if (ttsReady) tts.speak(output.text.toString(), TextToSpeech.QUEUE_FLUSH, null, "alex-reply")
    }

    private fun phraseBook(): JSONObject {
        val raw = getSharedPreferences("alex-local-language", MODE_PRIVATE).getString("phrases", "{}") ?: "{}"
        return try { JSONObject(raw) } catch (_: Exception) { JSONObject() }
    }


    // Community dataset collection. Entries stay on this device until the user exports them.
    private fun languageEntries(): org.json.JSONArray {
        val raw = getSharedPreferences("alex-lambadi-lab", MODE_PRIVATE).getString("entries", "[]") ?: "[]"
        return try { org.json.JSONArray(raw) } catch (_: Exception) { org.json.JSONArray() }
    }


    // Media intake stores source, provenance and metadata. It does not itself train a model.
    private fun mediaSources(): org.json.JSONArray {
        val raw = getSharedPreferences("alex-media-learning", MODE_PRIVATE).getString("sources", "[]") ?: "[]"
        return try { org.json.JSONArray(raw) } catch (_: Exception) { org.json.JSONArray() }
    }

    private fun showMediaLearningDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22, 4, 22, 0) }
        val languageHint = EditText(this).apply { hint = "Language / dialect (or Auto-detect)" }
        val sourceUrl = EditText(this).apply { hint = "Public video/audio URL (optional)" }
        val permission = CheckBox(this).apply {
            text = "I own this recording or have permission to use it for language research."
            setTextColor(Color.DKGRAY)
        }
        layout.addView(languageHint)
        layout.addView(sourceUrl)
        layout.addView(Button(this).apply {
            text = "Choose audio or video file"
            setOnClickListener {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "video/*"))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                startActivityForResult(pick, 44)
            }
        })
        val selected = TextView(this).apply {
            text = "Select a local file, or enter a source URL."
            setTextColor(Color.LTGRAY); textSize = 12f; setPadding(0, 10, 0, 10)
        }
        layout.addView(selected)
        layout.addView(permission)
        pendingMediaUri = null
        val dialog = AlertDialog.Builder(this)
            .setTitle("Alex — Learn from Media")
            .setMessage("Add a recording or source link for Alex's multilingual learning pipeline. Only submit material you are allowed to use.")
            .setView(layout)
            .setNegativeButton("Cancel") { _, _ -> pendingMediaUri = null }
            .setPositiveButton("Add to learning queue", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val url = sourceUrl.text.toString().trim()
                if (pendingMediaUri == null && url.isEmpty()) {
                    Toast.makeText(this, "Choose a media file or enter a source URL.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                if (!permission.isChecked) {
                    Toast.makeText(this, "Confirm that you have permission to use this media.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val uri = pendingMediaUri
                val details = JSONObject()
                var fileName = ""
                var mime = ""
                var durationMs = -1L
                var hasAudio = false
                if (uri != null) {
                    mime = contentResolver.getType(uri) ?: "unknown"
                    fileName = try {
                        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cur ->
                            if (cur.moveToFirst()) cur.getString(0) ?: "Selected media" else "Selected media"
                        } ?: "Selected media"
                    } catch (_: Exception) { "Selected media" }
                    try {
                        val retriever = MediaMetadataRetriever()
                        retriever.setDataSource(this, uri)
                        durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: -1L
                        hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
                        retriever.release()
                    } catch (_: Exception) { }
                }
                details.put("id", "media-" + System.currentTimeMillis())
                details.put("file_name", fileName)
                details.put("mime_type", mime)
                details.put("media_uri", uri?.toString() ?: "")
                details.put("source_url", url)
                details.put("language_hint", languageHint.text.toString().trim().ifEmpty { "Auto-detect" })
                details.put("duration_ms", durationMs)
                details.put("has_audio", hasAudio)
                details.put("permission_confirmed", true)
                details.put("stage", "Queued — transcription backend not connected")
                details.put("created_at", System.currentTimeMillis())
                val queue = mediaSources()
                queue.put(details)
                getSharedPreferences("alex-media-learning", MODE_PRIVATE).edit().putString("sources", queue.toString()).apply()
                output.text = "Media added to Alex learning queue. Sources: " + queue.length() + ". Automatic transcription is waiting for the ASR backend."
                pendingMediaUri = null
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showMediaQueue() {
        val queue = mediaSources()
        if (queue.length() == 0) {
            AlertDialog.Builder(this).setTitle("Learning queue")
                .setMessage("No media sources yet. Choose Learn from Media to add a recording.")
                .setPositiveButton("OK", null).show()
            return
        }
        val lines = (0 until queue.length()).mapNotNull { i ->
            val item = queue.optJSONObject(i) ?: return@mapNotNull null
            val name = item.optString("file_name").ifEmpty { item.optString("source_url", "Media source") }
            (i + 1).toString() + ". " + name + "\nLanguage: " + item.optString("language_hint") +
                "\nStatus: " + item.optString("stage")
        }
        AlertDialog.Builder(this).setTitle("Alex learning queue (" + queue.length() + ")")
            .setMessage(lines.joinToString("\n\n"))
            .setPositiveButton("Export queue") { _, _ -> exportMediaQueue() }
            .setNegativeButton("Close", null).show()
    }

    private fun exportMediaQueue() {
        val payload = JSONObject().apply {
            put("dataset_name", "Alex Universal Language Media Sources")
            put("schema_version", 1)
            put("notice", "Media source manifest only. It contains no transcription and does not train a model. Verify permissions and licensing before processing.")
            put("sources", mediaSources())
        }.toString(2)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "Alex language media source manifest")
            putExtra(Intent.EXTRA_TEXT, payload)
        }
        startActivity(Intent.createChooser(send, "Export media queue"))
    }

    private fun showLanguageLab() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22, 4, 22, 0) }
        val dialect = EditText(this).apply { hint = "Dialect / village (e.g. Lambadi spoken in …)" }
        val word = EditText(this).apply { hint = "Lambadi word or sentence *" }
        val telugu = EditText(this).apply { hint = "Meaning in Telugu *" }
        val english = EditText(this).apply { hint = "Meaning in English (optional)" }
        val example = EditText(this).apply { hint = "Example sentence / conversation context" }
        val speaker = EditText(this).apply { hint = "Speaker / source (optional; get permission)" }
        val notes = EditText(this).apply { hint = "Pronunciation or spelling notes" }
        listOf(dialect, word, telugu, english, example, speaker, notes).forEach { layout.addView(it) }
        val mediaLabel = TextView(this).apply {
            text = "No audio/video selected. Attach a recording or song as source evidence."
            setTextColor(Color.LTGRAY); textSize = 12f; setPadding(0, 12, 0, 8)
        }
        layout.addView(Button(this).apply {
            text = "Attach audio or video"
            setOnClickListener {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "video/*"))
                }
                startActivityForResult(pick, 43)
            }
        })
        layout.addView(mediaLabel)
        pendingMediaUri = null
        val dialog = AlertDialog.Builder(this)
            .setTitle("Lambadi Language Lab")
            .setMessage("Add verified words from native speakers. Attach only material you own or have permission to use.")
            .setView(layout)
            .setNegativeButton("Cancel") { _, _ -> pendingMediaUri = null }
            .setPositiveButton("Save dataset entry", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val w = word.text.toString().trim()
                val te = telugu.text.toString().trim()
                if (w.isEmpty() || te.isEmpty()) {
                    Toast.makeText(this, "Enter the Lambadi word and its Telugu meaning.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val entry = JSONObject().apply {
                    put("dialect", dialect.text.toString().trim())
                    put("word_or_sentence", w)
                    put("meaning_telugu", te)
                    put("meaning_english", english.text.toString().trim())
                    put("example_context", example.text.toString().trim())
                    put("speaker_or_source", speaker.text.toString().trim())
                    put("pronunciation_notes", notes.text.toString().trim())
                    put("media_uri", pendingMediaUri?.toString() ?: "")
                    put("verification", "Needs native-speaker review")
                    put("created_at", System.currentTimeMillis())
                }
                val entries = languageEntries()
                entries.put(entry)
                getSharedPreferences("alex-lambadi-lab", MODE_PRIVATE).edit().putString("entries", entries.toString()).apply()
                // Keep exact phrase lookup available to the current local phrase responder.
                val book = phraseBook()
                book.put(w.lowercase(Locale.ROOT), te)
                getSharedPreferences("alex-local-language", MODE_PRIVATE).edit().putString("phrases", book.toString()).apply()
                output.text = "Saved dataset entry. Total entries: ${entries.length()}. Native-speaker verification is still required."
                pendingMediaUri = null
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun exportLanguageDataset() {
        val entries = languageEntries()
        if (entries.length() == 0) {
            Toast.makeText(this, "Add at least one Lambadi entry first.", Toast.LENGTH_LONG).show()
            return
        }
        val payload = JSONObject().apply {
            put("dataset_name", "Alex Community Lambadi Dataset")
            put("version", 1)
            put("notice", "Community-collected entries; verify with native speakers before model training.")
            put("entries", entries)
        }.toString(2)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "Alex Lambadi language dataset")
            putExtra(Intent.EXTRA_TEXT, payload)
        }
        startActivity(Intent.createChooser(send, "Export Lambadi dataset"))
    }

    private fun showTeachPhraseDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 8, 24, 0) }
        val phrase = EditText(this).apply { hint = "Local phrase (as you say it)" }
        val meaning = EditText(this).apply { hint = "Meaning / response in a language Alex knows" }
        layout.addView(phrase)
        layout.addView(meaning)
        AlertDialog.Builder(this)
            .setTitle("Teach Alex your local language")
            .setMessage("Add a phrase and its meaning. Alex saves it on this device and can use it when the phrase is recognized.")
            .setView(layout)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save phrase") { _, _ ->
                val p = phrase.text.toString().trim()
                val m = meaning.text.toString().trim()
                if (p.isNotEmpty() && m.isNotEmpty()) {
                    val book = phraseBook()
                    book.put(p.lowercase(Locale.ROOT), m)
                    getSharedPreferences("alex-local-language", MODE_PRIVATE).edit().putString("phrases", book.toString()).apply()
                    output.text = "Saved your phrase: $p"
                } else output.text = "Please enter both the local phrase and its meaning."
            }.show()
    }

    private fun reply(raw: String) {
        val message = raw.trim()
        val attachment = pendingMediaUri
        if (message.isEmpty() && attachment == null) return
        val historyPrefs = getSharedPreferences("alex-chat-history", MODE_PRIVATE)
        val history = try { org.json.JSONArray(historyPrefs.getString("items", "[]") ?: "[]") }
            catch (_: Exception) { org.json.JSONArray() }
        val userText = if (message.isNotEmpty()) message else "Please analyze the attached image and describe what you can see."
        history.put(JSONObject().put("role", "user").put("text", userText))
        while (history.length() > 16) history.remove(0)
        historyPrefs.edit().putString("items", history.toString()).apply()
        saveCloudMessage("user", userText)
        output.text = "Alex is thinking…"
        input.setText("")
        attachmentLabel.visibility = android.view.View.GONE
        input.hint = "Type to Alex…"
        pendingMediaUri = null

        val user = auth.currentUser
        if (user == null) {
            output.text = "Please sign in to Alex first."
            return
        }
        val languageCode = if (selectedVoice().label.startsWith("Banjara")) "lmn-IN" else selectedVoice().locale
        user.getIdToken(false).addOnSuccessListener { tokenResult ->
            Thread {
                var answer: String? = null
                var failure: String? = null
                try {
                    val payload = JSONObject()
                        .put("mode", "chat")
                        .put("message", userText)
                        .put("language", languageCode)
                        .put("history", history)
                    if (attachment != null) {
                        val mime = contentResolver.getType(attachment) ?: ""
                        if (mime.startsWith("image/")) {
                            val bitmap = contentResolver.openInputStream(attachment)?.use { BitmapFactory.decodeStream(it) }
                            if (bitmap != null) {
                                val maxSide = 1280
                                val scale = minOf(1f, maxSide.toFloat() / maxOf(bitmap.width, bitmap.height).toFloat())
                                val resized = if (scale < 1f) BitmapFactory.createScaledBitmap(
                                    bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1),
                                    (bitmap.height * scale).toInt().coerceAtLeast(1), true
                                ) else bitmap
                                val bytes = java.io.ByteArrayOutputStream().use { stream ->
                                    resized.compress(android.graphics.Bitmap.CompressFormat.JPEG, 76, stream)
                                    stream.toByteArray()
                                }
                                if (resized !== bitmap) resized.recycle()
                                bitmap.recycle()
                                if (bytes.size > 1300000) throw IllegalStateException("Image is too large after compression. Choose a smaller image.")
                                payload.put("screenImage", Base64.encodeToString(bytes, Base64.NO_WRAP))
                            } else throw IllegalStateException("Could not read the selected image.")
                        } else {
                            payload.put("message", userText + "\n\nAttached file: " + (contentResolver.getType(attachment) ?: "unknown file type") +
                                ". Please explain what I can do with this file; do not claim you have opened its contents.")
                        }
                    }
                    val connection = (URL(ALEX_AI_BACKEND_URL).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 20000
                        readTimeout = 90000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                        setRequestProperty("Authorization", "Bearer " + tokenResult.token)
                    }
                    try {
                        connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                        val status = connection.responseCode
                        val responseText = (if (status in 200..299) connection.inputStream else connection.errorStream)
                            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                        val response = JSONObject(responseText)
                        if (status !in 200..299) throw IllegalStateException(response.optString("error", "Alex AI request failed (HTTP $status)."))
                        answer = response.optString("reply").takeIf { it.isNotBlank() }
                            ?: throw IllegalStateException("Alex returned an empty response.")
                    } finally {
                        connection.disconnect()
                    }
                } catch (error: Exception) {
                    failure = error.message ?: "Could not reach Alex AI backend. Check your internet connection."
                }
                runOnUiThread {
                    val result = answer
                    if (result != null) {
                        output.text = result
                        history.put(JSONObject().put("role", "assistant").put("text", result))
                        while (history.length() > 16) history.remove(0)
                        historyPrefs.edit().putString("items", history.toString()).apply()
                        saveCloudMessage("assistant", result)
                        speakReply()
                    } else {
                        output.text = failure ?: "Alex could not complete the request. Please try again."
                    }
                }
            }.start()
        }.addOnFailureListener { error ->
            output.text = error.localizedMessage ?: "Could not authenticate with Alex AI backend."
        }
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            output.text = "Speech recognition is not available on this device."; return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41); return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, selectedVoice().locale)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, selectedVoice().locale)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Alex in ${selectedVoice().label}")
        }
        try { startActivityForResult(intent, 42) }
        catch (_: Exception) { output.text = "Could not start voice recognition." }
    }

    @Deprecated("Android speech result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == RESULT_OK) {
            when (requestCode) {
                43 -> data?.data?.let { uri ->
                    try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
                    pendingMediaUri = uri
                    output.text = "Source media attached to the next language dataset entry."
                }
                42 -> {
                    val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                    if (!spoken.isNullOrBlank()) { input.setText(spoken); reply(spoken) }
                }
                45 -> {
                    val thumbnail = data?.extras?.get("data") as? android.graphics.Bitmap
                    output.text = if (thumbnail != null) "Camera photo captured. Camera image upload to Alex AI is not connected yet."
                        else "Camera capture finished, but no photo was returned."
                }
                50 -> data?.data?.let { uri ->
                    try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
                    pendingEditVideoUri = uri
                    getSharedPreferences("alex-video-edit", MODE_PRIVATE).edit().putString("source_video_uri", uri.toString()).apply()
                    output.text = "Source video selected for the AI Video Editor."
                }
                51 -> data?.data?.let { uri ->
                    try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
                    pendingEditReferenceUri = uri
                    getSharedPreferences("alex-video-edit", MODE_PRIVATE).edit().putString("reference_image_uri", uri.toString()).apply()
                    output.text = "Reference photo selected for the video edit."
                }
                48 -> data?.data?.let { uri ->
                    try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
                    pendingAvatarUri = uri
                    getSharedPreferences("alex-avatar-profile", MODE_PRIVATE).edit().putString("avatar_uri", uri.toString()).apply()
                    output.text = "Your photo is selected for your personal avatar profile."
                }
                49 -> data?.data?.let { uri ->
                    try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
                    pendingVoiceUri = uri
                    getSharedPreferences("alex-avatar-profile", MODE_PRIVATE).edit().putString("voice_uri", uri.toString()).apply()
                    output.text = "Your voice recording is selected for your personal avatar profile."
                }
                46, 47 -> data?.data?.let { uri ->
                    try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
                    val name = try {
                        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) ?: "Selected file" else "Selected file"
                        } ?: "Selected file"
                    } catch (_: Exception) { "Selected file" }
                    setAttachment(uri, name)
                    output.text = "File attached. Add a message and press send when ready."
                }
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) startListening()
        else if (requestCode == 41) output.text = "Microphone permission is needed to speak with Alex."
    }

    override fun onDestroy() {
        if (::tts.isInitialized) tts.shutdown()
        super.onDestroy()
    }
}

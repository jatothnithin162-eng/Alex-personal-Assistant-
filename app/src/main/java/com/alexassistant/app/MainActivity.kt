package com.alexassistant.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var tts: TextToSpeech
    private lateinit var language: Spinner
    private lateinit var output: TextView
    private lateinit var input: EditText
    private var ttsReady = false
    private val languages = listOf("English" to "en-IN", "తెలుగు" to "te-IN", "हिन्दी" to "hi-IN")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 10, 15)
        window.navigationBarColor = Color.rgb(8, 10, 15)
        tts = TextToSpeech(this, this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 42, 24, 24)
            setBackgroundColor(Color.rgb(8, 10, 15))
        }
        val logo = TextView(this).apply {
            text = "A"; textSize = 42f; gravity = Gravity.CENTER
            setTextColor(Color.rgb(225, 233, 244)); typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(53, 68, 88), Color.rgb(14, 19, 28))).apply { cornerRadius = 36f }
        }
        root.addView(logo, LinearLayout.LayoutParams(92, 92).apply { bottomMargin = 22 })
        root.addView(TextView(this).apply { text = "ALEX"; textSize = 28f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) })
        root.addView(TextView(this).apply { text = "PERSONAL ASSISTANT"; textSize = 12f; letterSpacing = 0.18f; setTextColor(Color.LTGRAY) })
        language = Spinner(this)
        language.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, languages.map { it.first })
        language.setSelection(getSharedPreferences("alex-settings", MODE_PRIVATE).getInt("language_index", 0))
        language.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                getSharedPreferences("alex-settings", MODE_PRIVATE).edit().putInt("language_index", position).apply()
                applyVoiceLanguage()
            }
        }
        root.addView(language, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 54).apply { topMargin = 30; bottomMargin = 16 })
        output = TextView(this).apply {
            text = "Hello! I’m Alex. How can I help?"; textSize = 18f; gravity = Gravity.CENTER
            setTextColor(Color.rgb(220, 228, 239)); setPadding(12, 24, 12, 24)
        }
        root.addView(output, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 130))
        input = EditText(this).apply { hint = "Message Alex…"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY); setSingleLine(true) }
        root.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 58))
        root.addView(Button(this).apply { text = "Send"; setOnClickListener { reply(input.text.toString()) } },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 54))
        root.addView(Button(this).apply { text = "🎙 Speak"; setOnClickListener { startListening() } },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 54))
        root.addView(Button(this).apply { text = "🔊 Read reply"; setOnClickListener { speakReply() } },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 54))
        root.addView(TextView(this).apply {
            text = "Voice features use Android speech services. AI connection and advanced phone controls are the next development stages."
            textSize = 12f; setTextColor(Color.GRAY); gravity = Gravity.CENTER; setPadding(8, 22, 8, 8)
        })
        setContentView(root)
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        applyVoiceLanguage()
    }

    private fun selectedLanguage(): String = languages.getOrNull(language.selectedItemPosition)?.second ?: "en-IN"
    private fun applyVoiceLanguage() {
        if (ttsReady) tts.language = Locale.forLanguageTag(selectedLanguage())
    }
    private fun speakReply() {
        applyVoiceLanguage()
        if (ttsReady) tts.speak(output.text.toString(), TextToSpeech.QUEUE_FLUSH, null, "alex-reply")
    }
    private fun reply(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        val lower = text.lowercase()
        val answer = when {
            lower.startsWith("hi") || lower.startsWith("hello") || text.startsWith("హాయ్") ->
                "Hello! I’m Alex. What would you like to do today?"
            lower.contains("time") -> "The time is " + java.text.SimpleDateFormat("h:mm a", Locale.getDefault()).format(java.util.Date())
            lower.contains("date") || lower.contains("today") -> "Today is " + java.text.SimpleDateFormat("dd MMMM yyyy", Locale.getDefault()).format(java.util.Date())
            lower.contains("your name") -> "My name is Alex, your personal assistant."
            else -> "I can respond to basic commands. The secure AI service will be connected in a later stage."
        }
        output.text = answer
        input.setText("")
        speakReply()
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
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, selectedLanguage())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Alex")
        }
        try { startActivityForResult(intent, 42) }
        catch (_: Exception) { output.text = "Could not start voice recognition." }
    }
    @Deprecated("Android speech result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 42 && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) { input.setText(spoken); reply(spoken) }
        }
    }
    override fun onDestroy() {
        if (::tts.isInitialized) tts.shutdown()
        super.onDestroy()
    }
}

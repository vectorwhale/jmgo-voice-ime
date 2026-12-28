package com.jmgo.voiceime

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

class GlobalVoiceActivity : Activity() {

    companion object {
        private const val TAG = "GlobalVoiceActivity"
        private const val KEYCODE_JMGO_AI_VOICE = 609
        private const val ACTION_JMGO_AI_VOICE = "com.jmgo.action.AI_VOICE"
        private const val PKG_BROWSE_HERE = "com.tcl.browser"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var engine: TinyAsrEngine
    private lateinit var recorder: VoiceRecorder
    private lateinit var statusTv: TextView
    private lateinit var textTv: TextView
    private lateinit var dotView: View
    private var launchedSearch = false

    private val stopReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val op = intent?.getStringExtra("operate") ?: ""
            if (op.contains("STOP", ignoreCase = true) && recorder.isRecording) {
                Log.i(TAG, "AI_VOICE NEAR_STOP received")
                recorder.stop()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
        }

        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#E3181D29"), Color.parseColor("#ED0E121B"))
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(100).toFloat()
                setStroke(dp(1), Color.parseColor("#5CFFFFFF"))
            }
            setPadding(dp(22), dp(13), dp(24), dp(13))
        }

        dotView = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FFFF4562"))
            }
        }
        pill.addView(dotView, LinearLayout.LayoutParams(dp(12), dp(12)).apply { marginEnd = dp(12) })

        statusTv = TextView(this).apply {
            text = "Google поиск…"
            setTextColor(Color.parseColor("#FFFF4562"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setSingleLine(true)
        }
        pill.addView(statusTv)

        textTv = TextView(this).apply {
            text = ""
            setTextColor(Color.parseColor("#FFF8FAFC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.START
            setPadding(dp(14), 0, 0, 0)
        }
        pill.addView(textTv)

        root.addView(
            pill,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(48)
            }
        )
        setContentView(root)

        engine = SharedAsr.get(applicationContext)
        recorder = VoiceRecorder(applicationContext, engine, object : VoiceRecorder.Listener {
            override fun onStatus(status: String, recording: Boolean) {
                mainHandler.post {
                    statusTv.text = if (recording) "Google поиск…" else status
                    val c = if (recording) Color.parseColor("#FFFF4562") else Color.parseColor("#B8E2E8F0")
                    statusTv.setTextColor(c)
                    (dotView.background as? GradientDrawable)?.setColor(c)
                    if (!recording && status == "Готов" && !launchedSearch) {
                        mainHandler.postDelayed({ if (!isFinishing) finish() }, 300)
                    }
                }
            }

            override fun onLevel(level: Float) {}

            override fun onPartial(text: String) {
                mainHandler.post {
                    if (text.isNotEmpty()) textTv.text = text
                }
            }

            override fun onCommit(text: String) {
                mainHandler.post {
                    val cleaned = text.trim().removeSuffix("...").trimEnd('.', '…', ' ').trim()
                    if (cleaned.isEmpty() || launchedSearch) return@post
                    launchedSearch = true
                    launchGoogleInBrowseHere(cleaned)
                    finish()
                }
            }

            override fun onError(message: String) {
                mainHandler.post {
                    statusTv.text = message
                    statusTv.setTextColor(Color.parseColor("#B8E2E8F0"))
                    (dotView.background as? GradientDrawable)?.setColor(Color.parseColor("#B8E2E8F0"))
                    mainHandler.postDelayed({ if (!isFinishing) finish() }, 1500)
                }
            }
        })

        try {
            registerReceiver(stopReceiver, IntentFilter(ACTION_JMGO_AI_VOICE))
        } catch (_: Throwable) {
        }
    }

    override fun onResume() {
        super.onResume()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            statusTv.text = "Нет права микрофона"
            mainHandler.postDelayed({ finish() }, 1500)
            return
        }
        if (!recorder.isRecording && !launchedSearch) {
            recorder.start(lang = "ru")
        }
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KEYCODE_JMGO_AI_VOICE) {
            if (recorder.isRecording) recorder.stop()
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            recorder.stop()
            finish()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(stopReceiver)
        } catch (_: Throwable) {
        }
        recorder.stop()
        super.onDestroy()
    }

    private fun launchGoogleInBrowseHere(query: String) {
        val url = "https://www.google.com/search?q=" + Uri.encode(query)
        Log.i(TAG, "Launching BrowseHere Google search: $url")
        val targeted = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage(PKG_BROWSE_HERE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        try {
            startActivity(targeted)
        } catch (t: Throwable) {
            Log.w(TAG, "BrowseHere launch failed, trying generic VIEW", t)
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (t2: Throwable) {
                Log.e(TAG, "Failed to open search URL", t2)
            }
        }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
    ).toInt()
}

package com.jmgo.voiceime

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.LinearLayout
import android.widget.TextView

class JmgoImeService : InputMethodService() {

    companion object {
        private const val TAG = "JmgoImeService"
        private const val KEYCODE_JMGO_AI_VOICE = 609
        private const val ACTION_JMGO_AI_VOICE = "com.jmgo.action.AI_VOICE"
        private const val PKG_BROWSE_HERE = "com.tcl.browser"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var engine: TinyAsrEngine
    private lateinit var recorder: VoiceRecorder
    private var keyboardView: TvKeyboardView? = null

    private var globalSearchMode = false
    private var overlayView: LinearLayout? = null
    private var overlayDot: View? = null
    private var overlayStatus: TextView? = null
    private var overlayText: TextView? = null
    private val hideOverlayRunnable = Runnable { hideGlobalOverlay() }

    private val aiVoiceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val extras = intent?.extras?.keySet()?.joinToString { k -> "$k=${intent.extras?.get(k)}" } ?: ""
            Log.i(TAG, "AI_VOICE broadcast: action=${intent?.action} extras=[$extras] shown=$isInputViewShown")
            val op = intent?.getStringExtra("operate") ?: ""
            when {
                op.contains("START", ignoreCase = true) -> {
                    if (!recorder.isRecording) {
                        if (isInputViewShown) {
                            globalSearchMode = false
                            startVoice()
                        } else {
                            startGlobalVoiceSearch()
                        }
                    }
                }
                op.contains("STOP", ignoreCase = true) -> {
                    if (recorder.isRecording) recorder.stop()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        engine = SharedAsr.get(applicationContext)
        recorder = VoiceRecorder(applicationContext, engine, object : VoiceRecorder.Listener {
            override fun onStatus(status: String, recording: Boolean) {
                mainHandler.post {
                    if (globalSearchMode) {
                        updateGlobalOverlay(status, recording, null)
                        if (!recording && status == "Готов") {
                            mainHandler.postDelayed(hideOverlayRunnable, 400)
                        }
                    } else {
                        keyboardView?.setVoiceStatus(status, recording)
                    }
                }
            }

            override fun onLevel(level: Float) {
                mainHandler.post {
                    if (!globalSearchMode) {
                        keyboardView?.setLevel(level)
                    }
                }
            }

            override fun onPartial(text: String) {
                mainHandler.post {
                    if (globalSearchMode) {
                        if (text.isNotEmpty()) updateGlobalOverlay(null, null, text)
                    } else {
                        keyboardView?.setPartial(text)
                    }
                }
            }

            override fun onCommit(text: String) {
                mainHandler.post {
                    val cleaned = cleanResultText(text, forceSearch = globalSearchMode)
                    if (cleaned.isEmpty()) return@post
                    if (globalSearchMode) {
                        globalSearchMode = false
                        hideGlobalOverlay()
                        launchGoogleInBrowseHere(cleaned)
                    } else {
                        val ic = currentInputConnection ?: return@post
                        val prefix = needsLeadingSpace(ic)
                        ic.commitText(if (prefix) " $cleaned" else cleaned, 1)
                        keyboardView?.setPartial("")
                    }
                }
            }

            override fun onError(message: String) {
                mainHandler.post {
                    if (globalSearchMode) {
                        updateGlobalOverlay(message, false, "")
                        mainHandler.postDelayed(hideOverlayRunnable, 1600)
                        globalSearchMode = false
                    } else {
                        keyboardView?.setVoiceStatus(message, false)
                        keyboardView?.setPartial("")
                        currentInputConnection?.finishComposingText()
                    }
                }
            }
        })
        try {
            registerReceiver(aiVoiceReceiver, IntentFilter(ACTION_JMGO_AI_VOICE))
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to register aiVoiceReceiver", t)
        }
    }

    override fun onCreateInputView(): View {
        window?.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val view = TvKeyboardView(this) { spec -> handleKey(spec) }
        keyboardView = view
        return view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val label = when (info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)) {
            EditorInfo.IME_ACTION_SEARCH -> "Поиск"
            EditorInfo.IME_ACTION_GO -> "Перейти"
            EditorInfo.IME_ACTION_SEND -> "Отпр."
            EditorInfo.IME_ACTION_NEXT -> "Далее"
            EditorInfo.IME_ACTION_DONE -> "Готово"
            else -> "Ввод"
        }
        keyboardView?.setEnterLabel(label)
        keyboardView?.setVoiceStatus(
            if (recorder.isRecording) "Слушаю (RU)…" else "Готов",
            recorder.isRecording
        )
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        if (recorder.isRecording) {
            recorder.stop()
        }
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        hideGlobalOverlay()
        try {
            unregisterReceiver(aiVoiceReceiver)
        } catch (_: Throwable) {
        }
        recorder.stop()
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KEYCODE_JMGO_AI_VOICE && isInputViewShown) {
            if (event == null || event.repeatCount == 0) {
                Log.i(TAG, "onKeyDown AI_VOICE (609)")
                startVoice()
            }
            return true
        }
        if (!isInputViewShown) return super.onKeyDown(keyCode, event)
        val view = keyboardView ?: return super.onKeyDown(keyCode, event)
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                view.moveFocus(-1, 0)
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                view.moveFocus(1, 0)
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                view.moveFocus(0, -1)
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                view.moveFocus(0, 1)
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                view.pressFocusedKey()
                true
            }
            KeyEvent.KEYCODE_BACK -> {
                if (recorder.isRecording) {
                    recorder.stop()
                } else {
                    requestHideSelf(0)
                }
                true
            }
            KeyEvent.KEYCODE_DEL -> {
                deleteChar()
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KEYCODE_JMGO_AI_VOICE && isInputViewShown) {
            Log.i(TAG, "onKeyUp AI_VOICE (609)")
            if (recorder.isRecording) {
                recorder.stop()
            }
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun handleKey(spec: KeySpec) {
        val ic = currentInputConnection
        when (spec.action) {
            KeyAction.CHAR -> {
                ic?.finishComposingText()
                ic?.commitText(spec.text, 1)
                keyboardView?.resetShiftIfNeeded()
            }
            KeyAction.SPACE -> {
                ic?.finishComposingText()
                ic?.commitText(" ", 1)
            }
            KeyAction.BACKSPACE -> deleteChar()
            KeyAction.CLEAR -> clearAll()
            KeyAction.SHIFT -> keyboardView?.toggleShift()
            KeyAction.TOGGLE_LANG -> keyboardView?.toggleLang()
            KeyAction.TOGGLE_SYM -> keyboardView?.toggleSym()
            KeyAction.VOICE_RU -> toggleVoice()
            KeyAction.ENTER -> handleEnter(ic)
        }
    }

    private fun toggleVoice() {
        if (recorder.isRecording) {
            recorder.stop()
            return
        }
        startVoice()
    }

    private fun startVoice() {
        if (recorder.isRecording) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            keyboardView?.setVoiceStatus("Нет права микрофона — открой JMGO Voice KB", false)
            return
        }
        globalSearchMode = false
        keyboardView?.focusVoiceButton()
        recorder.start(lang = "ru")
    }

    private fun startGlobalVoiceSearch() {
        if (recorder.isRecording) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        Log.i(TAG, "Starting GlobalVoiceActivity for BrowseHere Google search")
        val intent = Intent(this, GlobalVoiceActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
        try {
            startActivity(intent)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to launch GlobalVoiceActivity", t)
        }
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
            Log.w(TAG, "BrowseHere direct launch failed, trying generic VIEW", t)
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (t2: Throwable) {
                Log.e(TAG, "Failed to open search URL", t2)
            }
        }
    }

    private fun showGlobalOverlay(status: String, recording: Boolean, text: String) {
        if (!Settings.canDrawOverlays(this)) return
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (overlayView == null) {
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(Color.parseColor("#E0181D29"), Color.parseColor("#EB0E121B"))
                ).apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(100).toFloat()
                    setStroke(dp(1), Color.parseColor("#55FFFFFF"))
                }
                setPadding(dp(20), dp(12), dp(22), dp(12))
            }

            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#FFFF4562"))
                }
            }
            pill.addView(dot, LinearLayout.LayoutParams(dp(12), dp(12)).apply { marginEnd = dp(12) })

            val statusTv = TextView(this).apply {
                setTextColor(Color.parseColor("#FFFF4562"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setSingleLine(true)
            }
            pill.addView(statusTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            val textTv = TextView(this).apply {
                setTextColor(Color.parseColor("#FFF8FAFC"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                setSingleLine(true)
                ellipsize = TextUtils.TruncateAt.START
                setPadding(dp(14), 0, 0, 0)
            }
            pill.addView(textTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

            overlayView = pill
            overlayDot = dot
            overlayStatus = statusTv
            overlayText = textTv

            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                y = dp(48)
            }
            try {
                wm.addView(pill, lp)
            } catch (t: Throwable) {
                Log.w(TAG, "Cannot add global overlay", t)
                overlayView = null
                return
            }
        }
        updateGlobalOverlay(status, recording, text)
    }

    private fun updateGlobalOverlay(status: String?, recording: Boolean?, text: String?) {
        status?.let { overlayStatus?.text = it }
        recording?.let {
            val c = if (it) Color.parseColor("#FFFF4562") else Color.parseColor("#B3FFFFFF")
            overlayStatus?.setTextColor(c)
            (overlayDot?.background as? GradientDrawable)?.setColor(c)
        }
        text?.let { overlayText?.text = it }
    }

    private fun hideGlobalOverlay() {
        val v = overlayView ?: return
        overlayView = null
        overlayDot = null
        overlayStatus = null
        overlayText = null
        try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm.removeView(v)
        } catch (_: Throwable) {
        }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
    ).toInt()

    private fun deleteChar() {
        val ic = currentInputConnection ?: return
        ic.finishComposingText()
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
    }

    private fun clearAll() {
        val ic = currentInputConnection ?: return
        ic.finishComposingText()
        ic.deleteSurroundingText(1000, 1000)
    }

    private fun handleEnter(ic: InputConnection?) {
        if (ic == null) return
        ic.finishComposingText()
        val info = currentInputEditorInfo
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    private fun needsLeadingSpace(ic: InputConnection): Boolean {
        val before = ic.getTextBeforeCursor(1, 0)?.toString() ?: return false
        return before.isNotEmpty() && !before[0].isWhitespace()
    }

    private fun cleanResultText(raw: String, forceSearch: Boolean = false): String {
        var t = raw.trim().removeSuffix("...").trimEnd('…').trim()
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
        if (forceSearch || action == EditorInfo.IME_ACTION_SEARCH || action == EditorInfo.IME_ACTION_GO) {
            t = t.trimEnd('.', '…', ' ')
        }
        return t.trim()
    }
}

package com.jmgo.voiceime

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

class TvKeyboardView(
    context: Context,
    private val onKey: (KeySpec) -> Unit
) : LinearLayout(context) {

    private val dock: LinearLayout
    private val statusDot: View
    private val statusText: TextView
    private val partialText: TextView
    private val levelBar: ProgressBar
    private val rowsContainer: LinearLayout
    private val micButton: MicCircleButton

    private var mode: KeyboardMode = KeyboardMode.RU
    private var shift: Boolean = false
    private var enterLabel: String = "Поиск"
    private var recording: Boolean = false

    private val rowViews = mutableListOf<List<TextView>>()
    private val rowSpecs = mutableListOf<List<KeySpec>>()
    private var focusedRow = 0
    private var focusedCol = 0
    private var micFocused = false

    // Apple TV / Liquid Glass dark frosted palette
    private val colorInkLight = Color.parseColor("#FFF8FAFC")
    private val colorInkDark = Color.parseColor("#FF0B0F17")
    private val colorInkMuted = Color.parseColor("#B8E2E8F0")
    private val colorRecRed = Color.parseColor("#FFFF4562")
    private val colorIdleDot = Color.parseColor("#B3FFFFFF")

    init {
        orientation = VERTICAL
        setBackgroundColor(Color.TRANSPARENT)
        // Floating inset margins like tvOS sheet
        setPadding(dp(26), dp(8), dp(26), dp(18))

        dock = LinearLayout(context).apply {
            orientation = VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#D9181D29"),
                    Color.parseColor("#E30E121B")
                )
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.parseColor("#47FFFFFF"))
            }
            setPadding(dp(20), dp(14), dp(20), dp(16))
        }

        // Slim frosted glass status capsule
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#24FFFFFF"), Color.parseColor("#12FFFFFF"))
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(100).toFloat()
                setStroke(dp(1), Color.parseColor("#2EFFFFFF"))
            }
            setPadding(dp(14), dp(6), dp(14), dp(6))
        }

        statusDot = View(context).apply {
            background = circle(colorIdleDot)
        }
        bar.addView(
            statusDot,
            LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(9)
            }
        )

        statusText = TextView(context).apply {
            text = "Готов"
            setTextColor(colorInkMuted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setSingleLine(true)
        }
        bar.addView(statusText, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        partialText = TextView(context).apply {
            text = ""
            setTextColor(colorInkLight)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.START
            setPadding(dp(16), 0, dp(16), 0)
        }
        bar.addView(partialText, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        levelBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
        }
        bar.addView(levelBar, LayoutParams(dp(76), dp(5)))

        dock.addView(
            bar,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        )

        // Two-column body: frosted keyboard grid + dedicated Liquid Glass circular Mic orb
        val body = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        rowsContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        body.addView(rowsContainer, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        val micWrap = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
            setPadding(dp(14), 0, dp(2), 0)
        }
        micButton = MicCircleButton(context).apply {
            setOnClickListener {
                micFocused = true
                refreshKeyStyles()
                onKey(KeySpec("RU", KeyAction.VOICE_RU))
            }
        }
        val micSize = dp(132)
        micWrap.addView(micButton, LayoutParams(micSize, micSize))
        body.addView(micWrap, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        dock.addView(body, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(dock, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        rebuildKeys()
    }

    fun setEnterLabel(label: String) {
        if (enterLabel != label) {
            enterLabel = label
            rebuildKeys()
        }
    }

    fun setVoiceStatus(status: String, isRecording: Boolean) {
        statusText.text = status
        statusText.setTextColor(if (isRecording) colorRecRed else colorInkMuted)
        statusDot.background = circle(if (isRecording) colorRecRed else colorIdleDot)
        recording = isRecording
        micButton.recording = isRecording
    }

    fun setPartial(text: String) {
        partialText.text = text
    }

    fun setLevel(level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        levelBar.progress = (clamped * 100f).toInt()
        micButton.audioLevel = clamped
    }

    fun toggleLang() {
        mode = if (mode == KeyboardMode.RU) KeyboardMode.EN else KeyboardMode.RU
        shift = false
        rebuildKeys()
    }

    fun toggleSym() {
        mode = if (mode == KeyboardMode.SYM) KeyboardMode.RU else KeyboardMode.SYM
        shift = false
        rebuildKeys()
    }

    fun toggleShift() {
        shift = !shift
        rebuildKeys()
    }

    fun resetShiftIfNeeded() {
        if (shift) {
            shift = false
            rebuildKeys()
        }
    }

    fun moveFocus(dRow: Int, dCol: Int) {
        if (rowViews.isEmpty()) return

        if (micFocused) {
            if (dCol < 0) {
                micFocused = false
                focusedCol = rowViews[focusedRow].lastIndex
                refreshKeyStyles()
            } else if (dCol > 0) {
                micFocused = false
                focusedCol = 0
                refreshKeyStyles()
            }
            return
        }

        if (dCol > 0 && focusedCol >= rowViews[focusedRow].lastIndex) {
            micFocused = true
            refreshKeyStyles()
            return
        }
        if (dCol < 0 && focusedCol <= 0) {
            micFocused = true
            refreshKeyStyles()
            return
        }

        val newRow = (focusedRow + dRow).coerceIn(0, rowViews.lastIndex)
        val rowCount = rowViews[newRow].size
        val newCol = if (dRow != 0) {
            val prevCount = rowViews[focusedRow].size.coerceAtLeast(1)
            val ratio = focusedCol.toFloat() / prevCount.toFloat()
            (ratio * rowCount).toInt().coerceIn(0, rowCount - 1)
        } else {
            (focusedCol + dCol).coerceIn(0, rowCount - 1)
        }
        focusedRow = newRow
        focusedCol = newCol
        refreshKeyStyles()
    }

    fun focusVoiceButton() {
        micFocused = true
        refreshKeyStyles()
    }

    fun pressFocusedKey() {
        if (micFocused) {
            onKey(KeySpec("RU", KeyAction.VOICE_RU))
            return
        }
        val spec = rowSpecs.getOrNull(focusedRow)?.getOrNull(focusedCol) ?: return
        onKey(spec)
    }

    private fun rebuildKeys() {
        rowsContainer.removeAllViews()
        rowViews.clear()
        rowSpecs.clear()

        val specs = KeyboardLayouts.rows(mode, shift, enterLabel)
        val keyHeight = dp(46)
        val margin = dp(3)

        for (r in specs.indices) {
            val rowLayout = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
                clipChildren = false
                clipToPadding = false
            }
            val viewsInRow = mutableListOf<TextView>()
            val row = specs[r]
            for (c in row.indices) {
                val spec = row[c]
                val btn = TextView(context).apply {
                    text = spec.label
                    gravity = Gravity.CENTER
                    setTextColor(colorInkLight)
                    setTextSize(
                        TypedValue.COMPLEX_UNIT_SP,
                        when (spec.action) {
                            KeyAction.CHAR -> 17.5f
                            KeyAction.BACKSPACE, KeyAction.SHIFT -> 15.5f
                            else -> 13f
                        }
                    )
                    typeface = if (spec.action == KeyAction.CHAR) {
                        Typeface.create("sans-serif", Typeface.NORMAL)
                    } else {
                        Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    }
                    isClickable = true
                    isFocusable = false
                    setOnClickListener {
                        micFocused = false
                        focusedRow = r
                        focusedCol = c
                        refreshKeyStyles()
                        onKey(spec)
                    }
                }
                rowLayout.addView(
                    btn,
                    LayoutParams(0, keyHeight, spec.weight).apply {
                        setMargins(margin, margin, margin, margin)
                    }
                )
                viewsInRow.add(btn)
            }
            rowsContainer.addView(rowLayout, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            rowViews.add(viewsInRow)
            rowSpecs.add(row)
        }

        focusedRow = focusedRow.coerceIn(0, (rowViews.size - 1).coerceAtLeast(0))
        focusedCol = focusedCol.coerceIn(0, ((rowViews.getOrNull(focusedRow)?.size ?: 1) - 1).coerceAtLeast(0))
        refreshKeyStyles()
    }

    private fun refreshKeyStyles() {
        micButton.focusedKey = micFocused
        for (r in rowViews.indices) {
            val views = rowViews[r]
            val specs = rowSpecs[r]
            for (c in views.indices) {
                val spec = specs[c]
                val v = views[c]
                val isFocused = !micFocused && (r == focusedRow && c == focusedCol)

                val bgColors = when {
                    isFocused -> intArrayOf(Color.parseColor("#FAFFFFFF"), Color.parseColor("#FFE4EAF2"))
                    spec.action == KeyAction.ENTER -> intArrayOf(Color.parseColor("#D92B6BFF"), Color.parseColor("#D91848C4"))
                    spec.action == KeyAction.CHAR -> intArrayOf(Color.parseColor("#24FFFFFF"), Color.parseColor("#14FFFFFF"))
                    else -> intArrayOf(Color.parseColor("#30FFFFFF"), Color.parseColor("#1CFFFFFF"))
                }
                val strokeColor = when {
                    isFocused -> Color.parseColor("#FFFFFFFF")
                    spec.action == KeyAction.ENTER -> Color.parseColor("#759CC2FF")
                    else -> Color.parseColor("#2EFFFFFF")
                }
                v.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, bgColors).apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(11).toFloat()
                    setStroke(dp(if (isFocused) 1 else 1), strokeColor)
                }
                v.setTextColor(if (isFocused) colorInkDark else colorInkLight)
                v.elevation = if (isFocused) dp(8).toFloat() else 0f
                val targetScale = if (isFocused) 1.07f else 1f
                if (v.scaleX != targetScale) {
                    v.animate().scaleX(targetScale).scaleY(targetScale).setDuration(90).start()
                }
            }
        }
    }

    private fun circle(fill: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }
}

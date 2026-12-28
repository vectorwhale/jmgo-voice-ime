package com.jmgo.voiceime

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class SetupActivity : Activity() {

    private lateinit var statusView: TextView
    private lateinit var testInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#FF0F1218"))
            val p = dp(32)
            setPadding(p, p, p, p)
        }

        val title = TextView(this).apply {
            text = "JMGO Voice Клавиатура (TinyASR RU)"
            setTextColor(Color.parseColor("#FFF2F5FA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(title)

        statusView = TextView(this).apply {
            setTextColor(Color.parseColor("#FF9BA8BE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(0, dp(10), 0, dp(20))
        }
        root.addView(statusView)

        val buttonsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
        }

        buttonsRow.addView(makeButton("1. Разрешить микрофон") {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1001)
            } else {
                updateStatus()
            }
        })

        buttonsRow.addView(makeButton("2. Включить клавиатуру") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })

        buttonsRow.addView(makeButton("3. Выбрать по умолчанию") {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })

        root.addView(buttonsRow)

        val testLabel = TextView(this).apply {
            text = "Поле для проверки (нажмите ОК на пульте):"
            setTextColor(Color.parseColor("#FF9BA8BE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(0, dp(24), 0, dp(8))
        }
        root.addView(testLabel)

        testInput = EditText(this).apply {
            hint = "Введите текст или нажмите 🎤 RU"
            setTextColor(Color.parseColor("#FFF2F5FA"))
            setHintTextColor(Color.parseColor("#FF6E7C94"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#FF1C2432"))
                setStroke(dp(1), Color.parseColor("#FF334966"))
            }
        }
        root.addView(
            testInput,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )

        setContentView(root)
        updateStatus()
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        updateStatus()
    }

    private fun updateStatus() {
        val micOk = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val unpacked = TinyAsrEngine(applicationContext).isModelUnpacked()
        statusView.text = buildString {
            append("Микрофон: ").append(if (micOk) "OK" else "НЕТ (нажмите кнопку 1)")
            append("  •  Модель RU+EN: ")
            append(if (unpacked) "распакована" else "встроена в APK (распакуется при 1-м голосе)")
            append("\nПоддержка: armeabi-v7a • Офлайн (без Google Services)")
        }
    }

    private fun makeButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setTextColor(Color.parseColor("#FFF2F5FA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            isAllCaps = false
            setPadding(dp(18), dp(12), dp(18), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#FF1F5EFF"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(12)
            }
            setOnClickListener { onClick() }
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

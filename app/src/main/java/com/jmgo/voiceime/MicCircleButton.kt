package com.jmgo.voiceime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View

class MicCircleButton(context: Context) : View(context) {

    var recording: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var focusedKey: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                animate().scaleX(if (value) 1.07f else 1f).scaleY(if (value) 1.07f else 1f).setDuration(130).start()
                invalidate()
            }
        }

    var audioLevel: Float = 0f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (field != clamped) {
                field = clamped
                if (recording) invalidate()
            }
        }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val specularPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val iconStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val tmpRect = RectF()

    init {
        isClickable = true
        isFocusable = false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxR = minOf(width, height) / 2f
        val mainR = maxR * 0.70f

        if (recording) {
            // Luminous crimson pulsing aura reacting to live voice level
            val pulseR = mainR + (maxR - mainR) * (0.48f + 0.52f * audioLevel)
            glowPaint.shader = RadialGradient(
                cx, cy, pulseR,
                intArrayOf(
                    Color.argb(145 + (55 * audioLevel).toInt(), 255, 45, 85),
                    Color.argb(55, 255, 28, 60),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0.55f, 0.80f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, pulseR, glowPaint)

            // Deep glossy crimson Liquid Glass orb
            orbPaint.shader = RadialGradient(
                cx - mainR * 0.25f, cy - mainR * 0.35f, mainR * 1.35f,
                intArrayOf(
                    Color.parseColor("#FFFF5C77"),
                    Color.parseColor("#FFE81C3E"),
                    Color.parseColor("#FFB30E2D")
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, mainR, orbPaint)
        } else {
            // Ambient glass halo on Apple TV focus
            if (focusedKey) {
                glowPaint.shader = RadialGradient(
                    cx, cy, mainR + dp(16f),
                    intArrayOf(
                        Color.argb(115, 255, 255, 255),
                        Color.argb(28, 180, 220, 255),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0.65f, 0.86f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(cx, cy, mainR + dp(16f), glowPaint)
            }

            // Frosted translucent Liquid Glass orb
            orbPaint.shader = LinearGradient(
                cx, cy - mainR, cx, cy + mainR,
                if (focusedKey) {
                    intArrayOf(Color.parseColor("#E6FFFFFF"), Color.parseColor("#FFDDE5F0"))
                } else {
                    intArrayOf(Color.parseColor("#44FFFFFF"), Color.parseColor("#1EFFFFFF"))
                },
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, mainR, orbPaint)
        }

        // Curved glass specular reflection at top (Liquid Glass lens sheen)
        val specW = mainR * 1.30f
        val specH = mainR * 0.72f
        tmpRect.set(cx - specW / 2f, cy - mainR * 0.90f, cx + specW / 2f, cy - mainR * 0.90f + specH)
        specularPaint.shader = LinearGradient(
            cx, tmpRect.top, cx, tmpRect.bottom,
            if (recording) {
                intArrayOf(Color.argb(120, 255, 255, 255), Color.argb(0, 255, 255, 255))
            } else {
                intArrayOf(Color.argb(if (focusedKey) 170 else 95, 255, 255, 255), Color.argb(0, 255, 255, 255))
            },
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawOval(tmpRect, specularPaint)

        // Razor-thin specular rim highlight
        rimPaint.strokeWidth = dp(if (focusedKey) 2.2f else 1.2f)
        rimPaint.shader = LinearGradient(
            cx, cy - mainR, cx, cy + mainR,
            if (recording) {
                intArrayOf(Color.argb(210, 255, 255, 255), Color.argb(95, 255, 160, 175))
            } else if (focusedKey) {
                intArrayOf(Color.argb(255, 255, 255, 255), Color.argb(190, 210, 225, 245))
            } else {
                intArrayOf(Color.argb(140, 255, 255, 255), Color.argb(40, 255, 255, 255))
            },
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, mainR, rimPaint)

        // Contrast-aware icon & label tint (dark ink on bright white focus orb!)
        val fg = if (!recording && focusedKey) Color.parseColor("#FF0E131B") else Color.WHITE
        iconPaint.color = fg
        iconStrokePaint.color = fg
        labelPaint.color = if (recording) Color.argb(240, 255, 255, 255) else Color.argb(if (focusedKey) 215 else 210, Color.red(fg), Color.green(fg), Color.blue(fg))

        // Vector microphone icon
        val micCx = cx
        val micCy = cy - mainR * 0.14f
        val capW = mainR * 0.27f
        val capH = mainR * 0.43f
        tmpRect.set(micCx - capW / 2f, micCy - capH / 2f, micCx + capW / 2f, micCy + capH / 2f)
        canvas.drawRoundRect(tmpRect, capW / 2f, capW / 2f, iconPaint)

        iconStrokePaint.strokeWidth = dp(2.6f)
        val arcR = capW * 0.88f
        tmpRect.set(micCx - arcR, micCy - arcR * 0.45f, micCx + arcR, micCy + arcR * 1.15f)
        canvas.drawArc(tmpRect, 0f, 180f, false, iconStrokePaint)

        val stemTop = micCy + arcR * 1.15f
        val stemBot = stemTop + mainR * 0.16f
        canvas.drawLine(micCx, stemTop, micCx, stemBot, iconStrokePaint)
        canvas.drawLine(micCx - arcR * 0.62f, stemBot, micCx + arcR * 0.62f, stemBot, iconStrokePaint)

        labelPaint.textSize = sp(11f)
        canvas.drawText(if (recording) "СТОП" else "RU", cx, cy + mainR * 0.72f, labelPaint)
    }

    private fun dp(v: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics
    )

    private fun sp(v: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics
    )
}

package com.jmgo.voiceime

enum class KeyboardMode { RU, EN, SYM }

enum class KeyAction {
    CHAR,
    SHIFT,
    BACKSPACE,
    SPACE,
    ENTER,
    TOGGLE_LANG,
    TOGGLE_SYM,
    VOICE_RU,
    CLEAR
}

data class KeySpec(
    val label: String,
    val action: KeyAction = KeyAction.CHAR,
    val text: String = label,
    val weight: Float = 1f
)

object KeyboardLayouts {

    private fun chars(s: String): List<KeySpec> =
        s.map { KeySpec(it.toString(), KeyAction.CHAR, it.toString()) }

    fun rows(mode: KeyboardMode, shift: Boolean, enterLabel: String = "Поиск"): List<List<KeySpec>> {
        val langLabel = when (mode) {
            KeyboardMode.RU -> "EN"
            KeyboardMode.EN -> "RU"
            KeyboardMode.SYM -> "RU"
        }
        val symLabel = if (mode == KeyboardMode.SYM) "АБВ" else "123"
        val bottomRow = listOf(
            KeySpec(symLabel, KeyAction.TOGGLE_SYM, weight = 1.35f),
            KeySpec(langLabel, KeyAction.TOGGLE_LANG, weight = 1.25f),
            KeySpec(",", KeyAction.CHAR, ",", weight = 0.85f),
            KeySpec("Пробел", KeyAction.SPACE, " ", weight = 4.4f),
            KeySpec(".", KeyAction.CHAR, ".", weight = 0.85f),
            KeySpec("Очист.", KeyAction.CLEAR, weight = 1.35f),
            KeySpec(enterLabel, KeyAction.ENTER, weight = 1.95f)
        )

        return when (mode) {
            KeyboardMode.RU -> {
                val r1 = "йцукенгшщзхъ".let { if (shift) it.uppercase() else it }
                val r2 = "фывапролджэ".let { if (shift) it.uppercase() else it }
                val r3 = "ячсмитьбюё".let { if (shift) it.uppercase() else it }
                listOf(
                    chars(r1),
                    chars(r2),
                    listOf(KeySpec(if (shift) "⇧" else "↑", KeyAction.SHIFT, weight = 1.3f)) +
                        chars(r3) +
                        listOf(KeySpec("⌫", KeyAction.BACKSPACE, weight = 1.6f)),
                    bottomRow
                )
            }
            KeyboardMode.EN -> {
                val r1 = "qwertyuiop".let { if (shift) it.uppercase() else it }
                val r2 = "asdfghjkl".let { if (shift) it.uppercase() else it }
                val r3 = "zxcvbnm".let { if (shift) it.uppercase() else it }
                listOf(
                    chars(r1),
                    chars(r2),
                    listOf(KeySpec(if (shift) "⇧" else "↑", KeyAction.SHIFT, weight = 1.35f)) +
                        chars(r3) +
                        listOf(KeySpec("-", KeyAction.CHAR, "-")) +
                        listOf(KeySpec("⌫", KeyAction.BACKSPACE, weight = 1.65f)),
                    bottomRow
                )
            }
            KeyboardMode.SYM -> {
                listOf(
                    chars("1234567890"),
                    chars("@#\$%&*()-+"),
                    chars("!\"':;/?,_=\\") + listOf(KeySpec("⌫", KeyAction.BACKSPACE, weight = 1.6f)),
                    bottomRow
                )
            }
        }
    }
}

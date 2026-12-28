package com.jmgo.voiceime

import android.content.Context
import android.util.Log
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream

data class AsrEvents(
    val committed: List<String>,
    val partial: String,
    val endOfUtterance: Boolean,
    val rawJson: String
)

class TinyAsrEngine(private val context: Context) {

    companion object {
        private const val TAG = "TinyAsrEngine"
        private const val ASSET_ASR = "models/en-ru-uk.tzf"
        private const val ASSET_VAD = "models/silero_vad.onnx"
        private const val FILE_ASR = "en-ru-uk.tzf"
        private const val FILE_VAD = "silero_vad.onnx"
    }

    @Volatile
    private var modelHandle: Long = 0L

    @Volatile
    var isReady: Boolean = false
        private set

    private val lock = Any()

    fun modelDir(): File = File(context.filesDir, "models")

    fun isModelUnpacked(): Boolean {
        val dir = modelDir()
        val asr = File(dir, FILE_ASR)
        val vad = File(dir, FILE_VAD)
        return asr.exists() && asr.length() > 30_000_000L &&
            vad.exists() && vad.length() > 1_000_000L
    }

    fun ensureLoaded(onStatus: ((String) -> Unit)? = null): Result<Unit> {
        synchronized(lock) {
            if (isReady && modelHandle != 0L) return Result.success(Unit)
            return try {
                val dir = modelDir()
                if (!dir.exists()) dir.mkdirs()

                val asrFile = File(dir, FILE_ASR)
                val vadFile = File(dir, FILE_VAD)

                if (!isModelUnpacked()) {
                    onStatus?.invoke("Распаковка модели…")
                    unpackAsset(ASSET_ASR, asrFile)
                    unpackAsset(ASSET_VAD, vadFile)
                }

                onStatus?.invoke("Загрузка модели…")
                val cores = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
                val handle = TinyAsrNative.nativeLoadFile(
                    asrFile.absolutePath,
                    vadFile.absolutePath,
                    cores
                )
                if (handle == 0L) {
                    val err = TinyAsrNative.nativeLastError().ifBlank { "unknown nativeLoadFile error" }
                    Log.e(TAG, "Failed to load model: $err")
                    return Result.failure(IllegalStateException(err))
                }
                modelHandle = handle
                isReady = true
                Log.i(TAG, "tinyasr v${TinyAsrNative.nativeVersion()} loaded (threads=$cores)")
                Result.success(Unit)
            } catch (t: Throwable) {
                Log.e(TAG, "ensureLoaded failed", t)
                Result.failure(t)
            }
        }
    }

    private fun unpackAsset(assetPath: String, outFile: File) {
        val tmp = File(outFile.parentFile, "${outFile.name}.tmp")
        if (tmp.exists()) tmp.delete()
        context.assets.open(assetPath).use { input ->
            FileOutputStream(tmp).use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                }
                out.fd.sync()
            }
        }
        if (outFile.exists()) outFile.delete()
        if (!tmp.renameTo(outFile)) {
            throw IllegalStateException("Cannot rename ${tmp.name} to ${outFile.name}")
        }
    }

    fun startSession(lang: String = "ru", beam: Int = 1, lowCpu: Boolean = true): Long {
        synchronized(lock) {
            if (modelHandle == 0L) return 0L
            val s = TinyAsrNative.nativeSessionNew(modelHandle, lang, beam, lowCpu)
            if (s == 0L) {
                Log.e(TAG, "sessionNew failed: ${TinyAsrNative.nativeLastError()}")
            } else {
                Log.i(TAG, "sessionNew OK lang=$lang beam=$beam lowCpu=$lowCpu")
            }
            return s
        }
    }

    fun pushAudio(sessionHandle: Long, pcm: FloatArray, len: Int): AsrEvents? {
        if (sessionHandle == 0L || len <= 0) return null
        val json = TinyAsrNative.nativeSessionPush(sessionHandle, pcm, len) ?: return null
        return parseEvents(json)
    }

    fun finishSession(sessionHandle: Long): AsrEvents? {
        if (sessionHandle == 0L) return null
        val json = TinyAsrNative.nativeSessionFinish(sessionHandle) ?: return null
        return parseEvents(json)
    }

    fun freeSession(sessionHandle: Long) {
        if (sessionHandle != 0L) {
            TinyAsrNative.nativeSessionFree(sessionHandle)
        }
    }

    fun release() {
        synchronized(lock) {
            if (modelHandle != 0L) {
                TinyAsrNative.nativeFree(modelHandle)
                modelHandle = 0L
            }
            isReady = false
        }
    }

    private fun parseEvents(json: String): AsrEvents {
        val committed = mutableListOf<String>()
        val partialSb = StringBuilder()
        var eou = false
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                when (obj.optString("type")) {
                    "commit", "replace" -> {
                        val text = joinWords(obj.optJSONArray("words"))
                        if (text.isNotEmpty()) committed.add(text)
                    }
                    "partial" -> {
                        val open = joinWords(obj.optJSONArray("open"))
                        val tail = joinWords(obj.optJSONArray("tail"))
                        partialSb.setLength(0)
                        if (open.isNotEmpty()) partialSb.append(open)
                        if (tail.isNotEmpty()) {
                            if (partialSb.isNotEmpty()) partialSb.append(' ')
                            partialSb.append(tail)
                        }
                    }
                    "eou" -> {
                        if (obj.optDouble("p", 0.0) > 0.5) {
                            eou = true
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to parse tinyasr json: $json", t)
        }
        return AsrEvents(committed, partialSb.toString().trim(), eou, json)
    }

    private fun joinWords(words: JSONArray?): String {
        if (words == null || words.length() == 0) return ""
        val sb = StringBuilder()
        for (i in 0 until words.length()) {
            val obj = words.optJSONObject(i) ?: continue
            val w = obj.optString("text")
            if (w.isEmpty()) continue
            val join = obj.optBoolean("join", false)
            if (sb.isNotEmpty() && !join &&
                !w.startsWith(",") && !w.startsWith(".") &&
                !w.startsWith("!") && !w.startsWith("?") &&
                !w.startsWith(":") && !w.startsWith(";")
            ) {
                sb.append(' ')
            }
            sb.append(w)
        }
        return sb.toString().trim()
    }
}

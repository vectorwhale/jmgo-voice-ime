package com.jmgo.voiceime

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import android.util.Log
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.sqrt

class VoiceRecorder(
    private val context: Context,
    private val engine: TinyAsrEngine,
    private val listener: Listener
) {
    interface Listener {
        fun onStatus(status: String, recording: Boolean)
        fun onLevel(level: Float)
        fun onPartial(text: String)
        fun onCommit(text: String)
        fun onError(message: String)
    }

    companion object {
        private const val TAG = "VoiceRecorder"
        private const val SAMPLE_RATE = 16000
        private const val CHUNK_SAMPLES = 1600 // 100 ms
        private const val MAX_SILENCE_MS = 3200L
        private const val MAX_RECORD_MS = 25000L
        private const val SPEECH_RMS_THRESHOLD = 0.012f
        private const val MAX_QUEUE_CHUNKS = 200 // ~20s buffer max
    }

    private val recordingFlag = AtomicBoolean(false)
    private val workerRunning = AtomicBoolean(false)
    private var asrThread: Thread? = null

    val isRecording: Boolean
        get() = recordingFlag.get()

    @SuppressLint("MissingPermission")
    fun start(lang: String = "ru") {
        if (!workerRunning.compareAndSet(false, true)) {
            Log.i(TAG, "Ignoring start(): previous worker still running")
            return
        }
        recordingFlag.set(true)

        val thread = Thread({
            var audioRecord: AudioRecord? = null
            var readerThread: Thread? = null
            var sessionHandle = 0L
            val queue = LinkedBlockingQueue<FloatArray>(MAX_QUEUE_CHUNKS)
            val readerDone = AtomicBoolean(false)
            var totalSamples = 0L
            var maxRms = 0f
            var committedAny = false
            var errorShown = false

            try {
                listener.onStatus("Подготовка…", true)
                val loadRes = engine.ensureLoaded { status ->
                    listener.onStatus(status, true)
                }
                if (loadRes.isFailure) {
                    val msg = loadRes.exceptionOrNull()?.message ?: "Не удалось загрузить модель"
                    errorShown = true
                    listener.onError("Ошибка модели: $msg")
                    return@Thread
                }

                sessionHandle = engine.startSession(lang = lang, beam = 1, lowCpu = true)
                if (sessionHandle == 0L) {
                    errorShown = true
                    listener.onError("Ошибка запуска сессии")
                    return@Thread
                }

                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val inputs = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
                Log.i(TAG, "Input devices: ${inputs.joinToString { "id=${it.id} type=${it.type} name=${it.productName}" }}")

                val minBuf = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val bufBytes = maxOf(minBuf * 2, CHUNK_SAMPLES * 2 * 16)

                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufBytes
                )
                var chosenSource = "VOICE_RECOGNITION"
                if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                    audioRecord.release()
                    audioRecord = AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufBytes
                    )
                    chosenSource = "MIC"
                }
                if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                    errorShown = true
                    listener.onError("Микрофон недоступен")
                    return@Thread
                }

                // Route to JMGO Bluetooth remote mic (HidAudio) when present, since far_mic on K310 is disabled in firmware.
                val remoteMic = inputs.firstOrNull {
                    it.productName.toString().contains("HidAudio", ignoreCase = true)
                }
                if (remoteMic != null) {
                    val ok = audioRecord.setPreferredDevice(remoteMic)
                    Log.i(TAG, "setPreferredDevice(id=${remoteMic.id} name=${remoteMic.productName}) -> $ok")
                }
                audioRecord.startRecording()
                listener.onStatus("Слушаю с пульта (${lang.uppercase()})…", true)
                Log.i(TAG, "Recording started: src=$chosenSource bufBytes=$bufBytes sr=$SAMPLE_RATE routed=${audioRecord.routedDevice?.id}:${audioRecord.routedDevice?.productName}")

                val startMs = System.currentTimeMillis()
                val hasSpeech = AtomicBoolean(false)
                val lastActivityMs = AtomicLong(startMs)

                val recRef = audioRecord
                readerThread = Thread({
                    Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                    val shortBuf = ShortArray(CHUNK_SAMPLES)
                    var chunksRead = 0
                    try {
                        while (recordingFlag.get()) {
                            val read = recRef.read(shortBuf, 0, CHUNK_SAMPLES)
                            if (read < 0) {
                                Log.e(TAG, "AudioRecord.read error=$read")
                                break
                            }
                            if (read == 0) continue

                            val floatChunk = FloatArray(read)
                            var sumSq = 0.0
                            for (i in 0 until read) {
                                val f = shortBuf[i] / 32768.0f
                                floatChunk[i] = f
                                sumSq += f * f
                            }
                            val rms = sqrt(sumSq / read).toFloat()
                            if (rms > maxRms) maxRms = rms
                            totalSamples += read
                            chunksRead++

                            if (chunksRead % 10 == 0) {
                                Log.i(TAG, "mic chunk=$chunksRead rms=${"%.4f".format(rms)} max=${"%.4f".format(maxRms)} q=${queue.size}")
                            }

                            listener.onLevel((rms * 8.0f).coerceIn(0f, 1f))
                            if (rms > SPEECH_RMS_THRESHOLD) {
                                hasSpeech.set(true)
                                lastActivityMs.set(System.currentTimeMillis())
                            }

                            if (!queue.offer(floatChunk)) {
                                Log.w(TAG, "Audio queue full, dropping oldest chunk")
                                queue.poll()
                                queue.offer(floatChunk)
                            }

                            val now = System.currentTimeMillis()
                            if (hasSpeech.get() && now - lastActivityMs.get() > MAX_SILENCE_MS) {
                                Log.i(TAG, "Auto-stop after silence (maxRms=${"%.4f".format(maxRms)})")
                                recordingFlag.set(false)
                                break
                            }
                            if (now - startMs > MAX_RECORD_MS) {
                                Log.i(TAG, "Auto-stop max duration")
                                recordingFlag.set(false)
                                break
                            }
                        }
                    } finally {
                        readerDone.set(true)
                        try {
                            recRef.stop()
                        } catch (_: Throwable) {
                        }
                    }
                }, "JmgoMicReader")
                readerThread.start()

                var lastPartial = ""
                // ASR consumer loop — never blocks AudioRecord!
                while (recordingFlag.get() || !readerDone.get() || queue.isNotEmpty()) {
                    val chunk = queue.poll(50, TimeUnit.MILLISECONDS) ?: continue
                    val t0 = System.currentTimeMillis()
                    val events = engine.pushAudio(sessionHandle, chunk, chunk.size)
                    val dt = System.currentTimeMillis() - t0
                    if (events != null) {
                        if (events.rawJson != "[]") {
                            Log.i(TAG, "push(${chunk.size}) ${dt}ms -> ${events.rawJson}")
                        }
                        for (c in events.committed) {
                            committedAny = true
                            listener.onCommit(c)
                        }
                        if (events.partial.isNotEmpty()) {
                            lastPartial = events.partial
                            listener.onPartial(events.partial)
                        }
                        if (events.endOfUtterance && hasSpeech.get()) {
                            Log.i(TAG, "EOU detected")
                            recordingFlag.set(false)
                            break
                        }
                    }
                }

                // Wait briefly for reader thread to finish
                readerThread.join(250)

                if (committedAny) {
                    Log.i(TAG, "Fast exit: already committed via EOU (samples=$totalSamples maxRms=${"%.4f".format(maxRms)})")
                } else if (lastPartial.isNotEmpty()) {
                    // Instant streaming commit on button release — avoids redundant 2-3s full-context re-decode.
                    Log.i(TAG, "Fast streaming commit: '$lastPartial' (samples=$totalSamples maxRms=${"%.4f".format(maxRms)})")
                    committedAny = true
                    listener.onCommit(lastPartial)
                } else if (hasSpeech.get()) {
                    listener.onStatus("Обработка…", false)
                    val t0 = System.currentTimeMillis()
                    val finalEvents = engine.finishSession(sessionHandle)
                    val dt = System.currentTimeMillis() - t0
                    Log.i(TAG, "finish() ${dt}ms samples=$totalSamples maxRms=${"%.4f".format(maxRms)} json=${finalEvents?.rawJson}")

                    if (finalEvents != null) {
                        for (c in finalEvents.committed) {
                            committedAny = true
                            listener.onCommit(c)
                        }
                        if (!committedAny && finalEvents.partial.isNotEmpty()) {
                            committedAny = true
                            listener.onCommit(finalEvents.partial)
                        }
                    }
                } else {
                    Log.i(TAG, "No speech detected (samples=$totalSamples maxRms=${"%.4f".format(maxRms)})")
                }
                listener.onPartial("")

                if (!committedAny) {
                    val msg = if (maxRms < 0.005f) {
                        "Зажмите кнопку микрофона на пульте"
                    } else {
                        "Речь не распознана"
                    }
                    errorShown = true
                    listener.onError(msg)
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Voice recording error", t)
                errorShown = true
                listener.onError(t.message ?: "Ошибка записи")
            } finally {
                recordingFlag.set(false)
                try {
                    readerThread?.join(300)
                } catch (_: Throwable) {
                }
                try {
                    audioRecord?.release()
                } catch (_: Throwable) {
                }
                engine.freeSession(sessionHandle)
                workerRunning.set(false)
                listener.onLevel(0f)
                if (!errorShown) {
                    listener.onStatus("Готов", false)
                }
            }
        }, "JmgoAsrWorker")

        asrThread = thread
        thread.start()
    }

    fun stop() {
        if (recordingFlag.compareAndSet(true, false)) {
            listener.onStatus("Обработка…", false)
        }
    }
}

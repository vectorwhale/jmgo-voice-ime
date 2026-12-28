package com.jmgo.voiceime

internal object TinyAsrNative {
    init {
        System.loadLibrary("tinyasr_jni")
    }

    @JvmStatic external fun nativeVersion(): Int
    @JvmStatic external fun nativeLastError(): String
    @JvmStatic external fun nativeLoadFile(asrPath: String, vadPath: String, threads: Int): Long
    @JvmStatic external fun nativeFree(handle: Long)
    @JvmStatic external fun nativeSessionNew(handle: Long, lang: String, beam: Int, lowCpu: Boolean): Long
    @JvmStatic external fun nativeSessionPush(sessionHandle: Long, pcm: FloatArray, len: Int): String?
    @JvmStatic external fun nativeSessionFinish(sessionHandle: Long): String?
    @JvmStatic external fun nativeSessionFree(sessionHandle: Long)
}

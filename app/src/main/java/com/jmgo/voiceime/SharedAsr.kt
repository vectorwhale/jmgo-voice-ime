package com.jmgo.voiceime

import android.content.Context

object SharedAsr {
    @Volatile
    private var instance: TinyAsrEngine? = null

    fun get(context: Context): TinyAsrEngine {
        return instance ?: synchronized(this) {
            instance ?: TinyAsrEngine(context.applicationContext).also { instance = it }
        }
    }
}

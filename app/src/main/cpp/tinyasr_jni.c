#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <android/log.h>
#include "tinyasr.h"

#define LOG_TAG "TinyAsrJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static char g_last_error[512];

static void set_last_error(const char *msg) {
    if (!msg) {
        g_last_error[0] = '\0';
        return;
    }
    strncpy(g_last_error, msg, sizeof(g_last_error) - 1);
    g_last_error[sizeof(g_last_error) - 1] = '\0';
}

JNIEXPORT jint JNICALL
Java_com_jmgo_voiceime_TinyAsrNative_nativeVersion(JNIEnv *env, jclass clazz) {
    (void)env;
    (void)clazz;
    return (jint)tinyasr_version();
}

JNIEXPORT jstring JNICALL
Java_com_jmgo_voiceime_TinyAsrNative_nativeLastError(JNIEnv *env, jclass clazz) {
    (void)clazz;
    return (*env)->NewStringUTF(env, g_last_error);
}

JNIEXPORT jlong JNICALL
Java_com_jmgo_voiceime_TinyAsrNative_nativeLoadFile(
    JNIEnv *env, jclass clazz, jstring asrPath, jstring vadPath, jint threads
) {
    (void)clazz;
    set_last_error("");
    if (!asrPath || !vadPath) {
        set_last_error("asrPath or vadPath is null");
        return 0;
    }
    const char *asr = (*env)->GetStringUTFChars(env, asrPath, NULL);
    const char *vad = (*env)->GetStringUTFChars(env, vadPath, NULL);
    if (!asr || !vad) {
        if (asr) (*env)->ReleaseStringUTFChars(env, asrPath, asr);
        if (vad) (*env)->ReleaseStringUTFChars(env, vadPath, vad);
        set_last_error("GetStringUTFChars failed");
        return 0;
    }

    char err[512] = {0};
    LOGI("Loading tinyasr model: asr=%s vad=%s threads=%d", asr, vad, (int)threads);
    tinyasr_models *m = tinyasr_load_file(asr, vad, err, sizeof(err));
    (*env)->ReleaseStringUTFChars(env, asrPath, asr);
    (*env)->ReleaseStringUTFChars(env, vadPath, vad);

    if (!m) {
        LOGE("tinyasr_load_file failed: %s", err);
        set_last_error(err);
        return 0;
    }
    if (threads > 0) {
        tinyasr_set_threads(m, (uint32_t)threads);
    }
    LOGI("tinyasr loaded OK, lang_count=%u", tinyasr_lang_count(m));
    return (jlong)(uintptr_t)m;
}

JNIEXPORT void JNICALL
Java_com_jmgo_voiceime_TinyAsrNative_nativeFree(JNIEnv *env, jclass clazz, jlong handle) {
    (void)env;
    (void)clazz;
    if (handle != 0) {
        tinyasr_free((tinyasr_models *)(uintptr_t)handle);
    }
}

JNIEXPORT jlong JNICALL
Java_com_jmgo_voiceime_TinyAsrNative_nativeSessionNew(
    JNIEnv *env, jclass clazz, jlong handle, jstring lang, jint beam, jboolean lowCpu
) {
    (void)clazz;
    set_last_error("");
    if (handle == 0 || !lang) {
        set_last_error("model handle is 0 or lang is null");
        return 0;
    }
    tinyasr_models *m = (tinyasr_models *)(uintptr_t)handle;
    const char *lang_str = (*env)->GetStringUTFChars(env, lang, NULL);
    if (!lang_str) {
        set_last_error("GetStringUTFChars failed for lang");
        return 0;
    }

    char err[512] = {0};
    tinyasr_session *s = tinyasr_session_new(
        m,
        lang_str,
        NULL,
        (uint32_t)(beam < 0 ? 0 : beam),
        lowCpu ? 1 : 0,
        err,
        sizeof(err)
    );
    (*env)->ReleaseStringUTFChars(env, lang, lang_str);

    if (!s) {
        LOGE("tinyasr_session_new failed: %s", err);
        set_last_error(err);
        return 0;
    }
    return (jlong)(uintptr_t)s;
}

JNIEXPORT jstring JNICALL
Java_com_jmgo_voiceime_TinyAsrNative_nativeSessionPush(
    JNIEnv *env, jclass clazz, jlong sessionHandle, jfloatArray pcm, jint len
) {
    (void)clazz;
    if (sessionHandle == 0 || !pcm || len <= 0) {
        return NULL;
    }
    tinyasr_session *s = (tinyasr_session *)(uintptr_t)sessionHandle;
    jfloat *buf = (*env)->GetFloatArrayElements(env, pcm, NULL);
    if (!buf) {
        return NULL;
    }
    const char *json = tinyasr_session_push(s, buf, (size_t)len);
    (*env)->ReleaseFloatArrayElements(env, pcm, buf, JNI_ABORT);
    if (!json || json[0] == '\0') {
        return NULL;
    }
    return (*env)->NewStringUTF(env, json);
}

JNIEXPORT jstring JNICALL
Java_com_jmgo_voiceime_TinyAsrNative_nativeSessionFinish(
    JNIEnv *env, jclass clazz, jlong sessionHandle
) {
    (void)clazz;
    if (sessionHandle == 0) {
        return NULL;
    }
    tinyasr_session *s = (tinyasr_session *)(uintptr_t)sessionHandle;
    const char *json = tinyasr_session_finish(s);
    if (!json || json[0] == '\0') {
        return NULL;
    }
    return (*env)->NewStringUTF(env, json);
}

JNIEXPORT void JNICALL
Java_com_jmgo_voiceime_TinyAsrNative_nativeSessionFree(
    JNIEnv *env, jclass clazz, jlong sessionHandle
) {
    (void)env;
    (void)clazz;
    if (sessionHandle != 0) {
        tinyasr_session_free((tinyasr_session *)(uintptr_t)sessionHandle);
    }
}

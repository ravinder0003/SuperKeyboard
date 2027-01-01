#define _GNU_SOURCE
#include <jni.h>
#include <sched.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "tinyasr.h"

static int pin_to_big_cores(void) {
    int cap[CPU_SETSIZE];
    int n = 0, max = 0, big = 0;
    for (; n < CPU_SETSIZE; n++) {
        char path[64];
        snprintf(path, sizeof path, "/sys/devices/system/cpu/cpu%d/cpu_capacity", n);
        FILE *f = fopen(path, "r");
        if (!f) break;
        if (fscanf(f, "%d", &cap[n]) != 1) cap[n] = 0;
        fclose(f);
        if (cap[n] > max) max = cap[n];
    }
    cpu_set_t set;
    CPU_ZERO(&set);
    for (int i = 0; i < n; i++) {
        if (max > 0 && cap[i] * 10 >= max * 9) {
            CPU_SET(i, &set);
            big++;
        }
    }
    if (big > 0) sched_setaffinity(0, sizeof set, &set);
    return big;
}

static char g_last_err[512] = "";

JNIEXPORT jint JNICALL
Java_com_gboardstudio_keyboard_TinyAsrBridge_nativeVersion(JNIEnv *env, jclass cls) {
    (void)env; (void)cls;
    return (jint)tinyasr_version();
}

JNIEXPORT jstring JNICALL
Java_com_gboardstudio_keyboard_TinyAsrBridge_nativeLastError(JNIEnv *env, jclass cls) {
    (void)cls;
    return (*env)->NewStringUTF(env, g_last_err);
}

JNIEXPORT jlong JNICALL
Java_com_gboardstudio_keyboard_TinyAsrBridge_nativeLoad(
        JNIEnv *env, jclass cls, jstring asrPath, jstring vadPath) {
    (void)cls;
    if (!asrPath || !vadPath) {
        snprintf(g_last_err, sizeof g_last_err, "Model or VAD path is null");
        return 0;
    }
    const char *asr = (*env)->GetStringUTFChars(env, asrPath, NULL);
    const char *vad = (*env)->GetStringUTFChars(env, vadPath, NULL);
    g_last_err[0] = '\0';
    tinyasr_models *m = tinyasr_load_file(asr, vad, g_last_err, sizeof g_last_err);
    (*env)->ReleaseStringUTFChars(env, asrPath, asr);
    (*env)->ReleaseStringUTFChars(env, vadPath, vad);
    if (m) {
        int big = pin_to_big_cores();
        tinyasr_set_threads(m, big > 0 ? (uint32_t)(big > 4 ? 4 : big) : 2);
    }
    return (jlong)(intptr_t)m;
}

JNIEXPORT void JNICALL
Java_com_gboardstudio_keyboard_TinyAsrBridge_nativeFreeModel(JNIEnv *env, jclass cls, jlong handle) {
    (void)env; (void)cls;
    tinyasr_models *m = (tinyasr_models *)(intptr_t)handle;
    if (m) tinyasr_free(m);
}

JNIEXPORT jlong JNICALL
Java_com_gboardstudio_keyboard_TinyAsrBridge_nativeSessionNew(
        JNIEnv *env, jclass cls, jlong modelHandle, jstring lang) {
    (void)cls;
    tinyasr_models *m = (tinyasr_models *)(intptr_t)modelHandle;
    if (!m || !lang) return 0;
    const char *l = (*env)->GetStringUTFChars(env, lang, NULL);
    g_last_err[0] = '\0';
    tinyasr_session *s = tinyasr_session_new(m, l, NULL, 0, 0, g_last_err, sizeof g_last_err);
    (*env)->ReleaseStringUTFChars(env, lang, l);
    return (jlong)(intptr_t)s;
}

JNIEXPORT jstring JNICALL
Java_com_gboardstudio_keyboard_TinyAsrBridge_nativeSessionPush(
        JNIEnv *env, jclass cls, jlong sessionHandle, jfloatArray pcm, jint len) {
    (void)cls;
    tinyasr_session *s = (tinyasr_session *)(intptr_t)sessionHandle;
    if (!s || !pcm || len <= 0) return (*env)->NewStringUTF(env, "[]");
    jfloat *buf = (*env)->GetFloatArrayElements(env, pcm, NULL);
    if (!buf) return (*env)->NewStringUTF(env, "[]");
    const char *json = tinyasr_session_push(s, (const float *)buf, (size_t)len);
    (*env)->ReleaseFloatArrayElements(env, pcm, buf, JNI_ABORT);
    return (*env)->NewStringUTF(env, json ? json : "[]");
}

JNIEXPORT jstring JNICALL
Java_com_gboardstudio_keyboard_TinyAsrBridge_nativeSessionFinish(
        JNIEnv *env, jclass cls, jlong sessionHandle) {
    (void)cls;
    tinyasr_session *s = (tinyasr_session *)(intptr_t)sessionHandle;
    if (!s) return (*env)->NewStringUTF(env, "[]");
    const char *json = tinyasr_session_finish(s);
    return (*env)->NewStringUTF(env, json ? json : "[]");
}

JNIEXPORT void JNICALL
Java_com_gboardstudio_keyboard_TinyAsrBridge_nativeSessionFree(
        JNIEnv *env, jclass cls, jlong sessionHandle) {
    (void)env; (void)cls;
    tinyasr_session *s = (tinyasr_session *)(intptr_t)sessionHandle;
    if (s) tinyasr_session_free(s);
}

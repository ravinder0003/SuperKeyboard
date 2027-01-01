package com.gboardstudio.keyboard;

/**
 * JNI bridge to the native TinyASR offline speech recognition engine (libtinyasr_jni.so).
 */
public class TinyAsrBridge {
    private static boolean loaded = false;
    private static String loadError = null;

    static {
        try {
            System.loadLibrary("tinyasr_jni");
            loaded = true;
        } catch (Throwable t) {
            loaded = false;
            loadError = t.getMessage();
        }
    }

    public static boolean isNativeAvailable() {
        return loaded;
    }

    public static String getLoadError() {
        return loadError;
    }

    public static native int nativeVersion();
    public static native String nativeLastError();
    public static native long nativeLoad(String asrPath, String vadPath);
    public static native void nativeFreeModel(long modelHandle);
    public static native long nativeSessionNew(long modelHandle, String lang);
    public static native String nativeSessionPush(long sessionHandle, float[] pcm, int len);
    public static native String nativeSessionFinish(long sessionHandle);
    public static native void nativeSessionFree(long sessionHandle);
}

package com.appambit.sdk;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.util.Log;

/**
 * Logcat output for the push module, printed only when the host app is debuggable.
 * Kept separate from the core SDK's logger because PushKernel must not depend on the core.
 */
final class PushLogger {

    // Off until init() sees a debuggable app.
    private static volatile boolean enabled = false;

    private PushLogger() {}

    static void init(Context context) {
        try {
            ApplicationInfo info = context != null ? context.getApplicationInfo() : null;
            enabled = info != null && (info.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        } catch (RuntimeException e) {
            enabled = false;
        }
    }

    static void d(String tag, String message) {
        if (enabled) Log.d(tag, message);
    }

    static void d(String tag, String message, Throwable throwable) {
        if (enabled) Log.d(tag, message, throwable);
    }

    static void i(String tag, String message) {
        if (enabled) Log.i(tag, message);
    }

    static void w(String tag, String message) {
        if (enabled) Log.w(tag, message);
    }

    static void w(String tag, String message, Throwable throwable) {
        if (enabled) Log.w(tag, message, throwable);
    }

    static void e(String tag, String message) {
        if (enabled) Log.e(tag, message);
    }

    static void e(String tag, String message, Throwable throwable) {
        if (enabled) Log.e(tag, message, throwable);
    }
}

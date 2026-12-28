package com.appambit.sdk.utils;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.util.Log;

/**
 * Logcat output for the SDK, printed only when the host app is debuggable.
 * Release builds print nothing, so URLs, server responses and crash payloads never reach logcat.
 * The SDK's own BuildConfig.DEBUG can't be used: the published AAR is always a release build.
 */
public final class AppAmbitLogger {

    // Off until init() sees a debuggable app, so nothing is printed before AppAmbit.start either.
    private static volatile boolean enabled = false;

    private AppAmbitLogger() {}

    public static void init(Context context) {
        enabled = isDebuggable(context);
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void d(String tag, String message) {
        if (enabled) Log.d(tag, message);
    }

    public static void d(String tag, String message, Throwable throwable) {
        if (enabled) Log.d(tag, message, throwable);
    }

    public static void i(String tag, String message) {
        if (enabled) Log.i(tag, message);
    }

    public static void w(String tag, String message) {
        if (enabled) Log.w(tag, message);
    }

    public static void w(String tag, String message, Throwable throwable) {
        if (enabled) Log.w(tag, message, throwable);
    }

    public static void e(String tag, String message) {
        if (enabled) Log.e(tag, message);
    }

    public static void e(String tag, String message, Throwable throwable) {
        if (enabled) Log.e(tag, message, throwable);
    }

    private static boolean isDebuggable(Context context) {
        try {
            ApplicationInfo info = context != null ? context.getApplicationInfo() : null;
            return info != null && (info.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        } catch (RuntimeException e) {
            return false;
        }
    }
}

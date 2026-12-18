package com.exteragram.messenger.utils;

import android.util.Log;

import java.lang.reflect.Method;

/**
 * Plugin-SDK logging bridge.
 *
 * In the production Telegram host this forwards to FileLog. The Android Log
 * fallback keeps the class independently testable in the disposable runtime
 * probe without introducing a competing org.telegram.* class.
 */
public final class AppUtils {
    private static final String TAG = "OpexlessPluginHost";
    private static volatile Method fileLogDebug;
    private static volatile Method fileLogError;
    private static volatile boolean fileLogResolved;

    private AppUtils() {
    }

    public static void log(String message) {
        write(message, null);
    }

    public static void log(Throwable error) {
        write("", error);
    }

    public static void log(String message, Throwable error) {
        write(message, error);
    }

    private static void write(String message, Throwable error) {
        String safeMessage = message == null ? "" : message;
        try {
            resolveFileLog();
            if (error == null && fileLogDebug != null) {
                fileLogDebug.invoke(null, safeMessage);
                return;
            }
            if (error != null && fileLogError != null) {
                fileLogError.invoke(null, safeMessage, error);
                return;
            }
        } catch (Throwable ignored) {
            // Fall through to Android Log if Telegram's logger is unavailable.
        }

        if (error == null) {
            Log.d(TAG, safeMessage);
        } else {
            Log.e(TAG, safeMessage, error);
        }
    }

    private static void resolveFileLog() throws ReflectiveOperationException {
        if (fileLogResolved) {
            return;
        }
        synchronized (AppUtils.class) {
            if (fileLogResolved) {
                return;
            }
            Class<?> fileLog = Class.forName("org.telegram.messenger.FileLog");
            fileLogDebug = fileLog.getMethod("d", String.class);
            fileLogError = fileLog.getMethod("e", String.class, Throwable.class);
            fileLogResolved = true;
        }
    }
}

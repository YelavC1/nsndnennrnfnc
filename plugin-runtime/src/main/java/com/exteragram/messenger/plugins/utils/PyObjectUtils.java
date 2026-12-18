/*
 This is the source code of exteraGram for Android.
 Copyright @exteraGram, 2022-2026
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.
*/
package com.exteragram.messenger.plugins.utils;

import com.chaquo.python.PyException;
import com.chaquo.python.PyObject;

public final class PyObjectUtils {
    private PyObjectUtils() {}

    public static boolean isSharedValue(Object value) {
        return value == null || value instanceof Boolean || value instanceof Number
                || value instanceof Character || value instanceof String;
    }

    public static void closeSafely(PyObject object) {
        if (object == null) return;
        try { object.close(); } catch (Throwable ignored) { }
    }

    public static <T> T toJavaCompat(PyObject object, Class<T> type) {
        if (object == null) return null;
        try {
            return object.toJava(type);
        } catch (PyException | ClassCastException ignored) {
            try {
                PyObject javaValue = object.callAttr("__getattribute__", "java");
                return javaValue == null ? null : javaValue.toJava(type);
            } catch (Throwable ignoredAgain) {
                return null;
            }
        }
    }
}

package com.exteragram.messenger.plugins.utils;

import com.chaquo.python.PyObject;

/** Test-only SDK import bridge. Dynamic proxy generation is not implemented. */
public final class ClassProxy {
    private ClassProxy() {}
    public static void runPythonRunnable(PyObject callback) {
        if (callback != null) callback.call();
    }
}

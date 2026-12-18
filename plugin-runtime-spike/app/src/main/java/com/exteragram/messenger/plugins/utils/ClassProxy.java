package com.exteragram.messenger.plugins.utils;

import com.android.dx.DexMaker;
import com.android.dx.TypeId;
import com.chaquo.python.PyObject;

import java.util.List;

/**
 * Test-only ExteraGram host API surface for SDK import validation.
 * The DexMaker interface matches the pinned upstream declaration; proxy
 * generation itself is deliberately not implemented by this probe stub.
 */
public final class ClassProxy {
    private ClassProxy() {}

    public static void runPythonRunnable(PyObject callback) {
        if (callback != null) callback.call();
    }

    public interface DexMakerHook {
        void apply(
                DexMaker dexMaker,
                TypeId<?> proxyType,
                TypeId<?> superType,
                List<TypeId<?>> interfaces
        );
    }
}

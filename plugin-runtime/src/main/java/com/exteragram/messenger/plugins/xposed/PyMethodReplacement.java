/*
 This is the source code of exteraGram for Android.
 Copyright @exteraGram, 2022-2026
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.
*/
package com.exteragram.messenger.plugins.xposed;

import com.chaquo.python.PyException;
import com.chaquo.python.PyObject;
import com.exteragram.messenger.plugins.PluginsConstants;
import com.exteragram.messenger.plugins.PluginsController;
import com.exteragram.messenger.plugins.utils.PyObjectUtils;
import com.exteragram.messenger.utils.AppUtils;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import java.lang.reflect.InvocationTargetException;

/** Xposed method replacement whose implementation is owned by a Python callback. */
public final class PyMethodReplacement extends XC_MethodReplacement implements AutoCloseable {
    private final String pluginId;
    private final PyObject replaceHook;
    private volatile boolean disabled;
    private volatile boolean closed;

    public PyMethodReplacement(String pluginId, PyObject callback) {
        super();
        if (callback == null) throw new IllegalArgumentException("Python callback object cannot be null");
        if (!callback.containsKey(PluginsConstants.Xposed.REPLACE_HOOKED_METHOD)) {
            throw new IllegalArgumentException("Python callback object must contain replace_hooked_method");
        }
        this.pluginId = pluginId;
        this.replaceHook = callback.get(PluginsConstants.Xposed.REPLACE_HOOKED_METHOD);
        if (replaceHook == null) throw new IllegalArgumentException("replace_hooked_method callback is null");
    }

    public PyMethodReplacement(String pluginId, PyObject callback, int priority) {
        super(priority);
        if (callback == null) throw new IllegalArgumentException("Python callback object cannot be null");
        if (!callback.containsKey(PluginsConstants.Xposed.REPLACE_HOOKED_METHOD)) {
            throw new IllegalArgumentException("Python callback object must contain replace_hooked_method");
        }
        this.pluginId = pluginId;
        this.replaceHook = callback.get(PluginsConstants.Xposed.REPLACE_HOOKED_METHOD);
        if (replaceHook == null) throw new IllegalArgumentException("replace_hooked_method callback is null");
    }

    @Override public Object replaceHookedMethod(MethodHookParam param) {
        if (disabled || closed || !PluginsController.getInstance().isPluginActive(pluginId)) {
            try {
                return XposedBridge.invokeOriginalMethod(param.method, param.thisObject, param.args);
            } catch (InvocationTargetException error) {
                Throwable cause = error.getTargetException();
                if (cause instanceof RuntimeException) throw (RuntimeException) cause;
                if (cause instanceof Error) throw (Error) cause;
                throw new RuntimeException(cause == null ? error : cause);
            } catch (IllegalAccessException error) {
                throw new IllegalStateException("Unable to invoke original hooked method", error);
            }
        }

        PyObject pyResult = null;
        Object javaResult = null;
        try {
            pyResult = replaceHook.call(param);
            javaResult = pyResult == null ? null : pyResult.toJava(Object.class);
            return javaResult;
        } catch (Throwable error) {
            handleHookError(error);
            return null;
        } finally {
            if (!PyObjectUtils.isSharedValue(javaResult)) PyObjectUtils.closeSafely(pyResult);
        }
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        disabled = true;
        replaceHook.close();
    }

    private void handleHookError(Throwable error) {
        if (error instanceof PyException && error.getMessage() != null
                && error.getMessage().contains("closed")) {
            disabled = true;
            AppUtils.log("Attempted to call a closed PyObject callback in " + pluginId);
            return;
        }
        AppUtils.log("Plugin '" + pluginId + "' crashed in replaceHookedMethod", error);
    }
}

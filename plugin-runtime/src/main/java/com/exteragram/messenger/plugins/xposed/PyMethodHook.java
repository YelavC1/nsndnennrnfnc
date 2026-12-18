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
import com.exteragram.messenger.plugins.hooks.HookFilter;
import com.exteragram.messenger.utils.AppUtils;
import de.robv.android.xposed.XC_MethodHook;
import java.util.ArrayList;

/** Xposed callback bridge for Python before/after hook methods. */
public final class PyMethodHook extends XC_MethodHook implements AutoCloseable {
    private final String pluginId;
    private final PyObject pythonCallback;
    private final PyObject beforeHook;
    private final PyObject afterHook;
    private volatile ArrayList<HookFilter> beforeFilters = new ArrayList<>();
    private volatile ArrayList<HookFilter> afterFilters = new ArrayList<>();
    private volatile boolean disabled;
    private volatile boolean closed;

    public PyMethodHook(String pluginId, PyObject callback) {
        this(pluginId, callback, true, true);
    }
    public PyMethodHook(String pluginId, PyObject callback, int priority) {
        this(pluginId, callback, priority, true, true);
    }
    public PyMethodHook(String pluginId, PyObject callback, boolean hasBefore, boolean hasAfter) {
        super();
        if (callback == null) throw new IllegalArgumentException("Python callback object cannot be null");
        this.pluginId = pluginId;
        this.pythonCallback = callback;
        this.beforeHook = getCallbackIfPresent(callback, PluginsConstants.Xposed.BEFORE_HOOKED_METHOD, hasBefore);
        this.afterHook = getCallbackIfPresent(callback, PluginsConstants.Xposed.AFTER_HOOKED_METHOD, hasAfter);
    }
    public PyMethodHook(String pluginId, PyObject callback, int priority, boolean hasBefore, boolean hasAfter) {
        super(priority);
        if (callback == null) throw new IllegalArgumentException("Python callback object cannot be null");
        this.pluginId = pluginId;
        this.pythonCallback = callback;
        this.beforeHook = getCallbackIfPresent(callback, PluginsConstants.Xposed.BEFORE_HOOKED_METHOD, hasBefore);
        this.afterHook = getCallbackIfPresent(callback, PluginsConstants.Xposed.AFTER_HOOKED_METHOD, hasAfter);
    }

    public void setBeforeHookedFilters(ArrayList<HookFilter> filters) {
        beforeFilters = filters == null ? new ArrayList<>() : filters;
    }
    public void setAfterHookedFilters(ArrayList<HookFilter> filters) {
        afterFilters = filters == null ? new ArrayList<>() : filters;
    }
    public ArrayList<HookFilter> getBeforeHookedFilters() { return beforeFilters; }
    public ArrayList<HookFilter> getAfterHookedFilters() { return afterFilters; }

    @Override protected void beforeHookedMethod(MethodHookParam param) {
        if (disabled || closed || beforeHook == null || !PluginsController.getInstance().isPluginActive(pluginId)) return;
        try {
            if (executeFilters(beforeFilters, param, true)) beforeHook.call(param);
        } catch (Throwable error) {
            handleHookError("beforeHookedMethod", error);
        }
    }

    @Override protected void afterHookedMethod(MethodHookParam param) {
        if (disabled || closed || afterHook == null || !PluginsController.getInstance().isPluginActive(pluginId)) return;
        try {
            if (executeFilters(afterFilters, param, false)) afterHook.call(param);
        } catch (Throwable error) {
            handleHookError("afterHookedMethod", error);
        }
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        disabled = true;
        if (beforeHook != null) beforeHook.close();
        if (afterHook != null && afterHook != beforeHook) afterHook.close();
    }

    private boolean executeFilters(ArrayList<HookFilter> filters, MethodHookParam param, boolean before) {
        for (HookFilter filter : filters) {
            if (filter != null && !filter.execute(param, before)) return false;
        }
        return true;
    }

    private static PyObject getCallbackIfPresent(PyObject callback, String name, boolean enabled) {
        if (!enabled || !callback.containsKey(name)) return null;
        return callback.get(name);
    }

    private void handleHookError(String method, Throwable error) {
        if (error instanceof PyException && error.getMessage() != null
                && error.getMessage().contains("closed")) {
            disabled = true;
            AppUtils.log("Attempted to call a closed PyObject callback in " + pluginId);
            return;
        }
        AppUtils.log("Plugin '" + pluginId + "' crashed in " + method, error);
    }
}

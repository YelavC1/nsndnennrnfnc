package com.exteragram.messenger.plugins.models;

import com.chaquo.python.PyObject;

/** Base owner for plugin-declared settings and their Python callbacks. */
public abstract class SettingItem {
    public String type;
    public String icon;
    public PyObject onLongClickCallback;
    public String linkAlias;

    protected SettingItem(String type) { this(type, null, null, null); }
    protected SettingItem(String type, String icon, PyObject onLongClickCallback, String linkAlias) {
        this.type = type;
        this.icon = icon;
        this.onLongClickCallback = onLongClickCallback;
        this.linkAlias = linkAlias;
    }
    protected void closeCallback(PyObject callback) {
        if (callback != null) {
            try { callback.close(); } catch (Throwable ignored) { }
        }
    }
    public void cleanup() {
        PyObject callback = onLongClickCallback;
        onLongClickCallback = null;
        closeCallback(callback);
    }
}

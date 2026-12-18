package com.exteragram.messenger.plugins;

import java.util.ArrayList;
import java.util.Map;

/** Test-only host surface for importing the pinned ExteraGram Python SDK. */
public final class PluginsController {
    private static final PluginsController INSTANCE = new PluginsController();
    private PluginsController() {}
    public static PluginsController getInstance() { return INSTANCE; }

    public void addPartialHook(String pluginId, Object handle) {}
    public void removePartialHook(String pluginId, Object handle) {}
    public void addEventHook(String pluginId, String name, boolean matchSubstring, int priority) {}
    public void removeEventHook(String pluginId, String name) {}
    public void loadPluginSettings(String pluginId) {}
    public void addXposedHook(String pluginId, Object unhook) {}
    public void addXposedHooks(String pluginId, ArrayList<?> unhooks) {}
    public void removeXposedHook(String pluginId, Object unhook) {}
    public String addMenuItem(String pluginId, Map<?, ?> item) { return null; }
    public boolean removeMenuItem(String pluginId, String itemId) { return false; }
}

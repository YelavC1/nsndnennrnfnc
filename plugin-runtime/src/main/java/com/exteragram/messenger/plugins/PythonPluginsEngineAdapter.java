package com.exteragram.messenger.plugins;

import android.content.Context;
import android.content.SharedPreferences;

import com.opexless.plugins.runtime.PluginHostBootstrap;
import com.opexless.plugins.runtime.PluginMetadata;
import com.opexless.plugins.runtime.PythonPluginsEngine;
import com.exteragram.messenger.plugins.hooks.PluginsHooks;
import com.exteragram.messenger.plugins.models.SettingItem;
import com.exteragram.messenger.plugins.ui.components.InstallPluginBottomSheet;

import org.telegram.messenger.MessageObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * JVM adapter that exposes the Python SDK runtime through the ExteraGram
 * PluginsEngine ABI. SDK startup and metadata validation are implemented;
 * installed .plugin instance lifecycle is still a separate porting stage.
 */
public final class PythonPluginsEngineAdapter implements PluginsController.PluginsEngine, AutoCloseable {
    private final Context applicationContext;
    private final PythonPluginsEngine runtime;
    private final SharedPreferences preferences;

    public PythonPluginsEngineAdapter(Context context, PluginHostBootstrap bootstrap) {
        if (context == null || bootstrap == null) {
            throw new IllegalArgumentException("Context and host bootstrap are required");
        }
        applicationContext = context.getApplicationContext();
        runtime = new PythonPluginsEngine(applicationContext, bootstrap);
        preferences = applicationContext.getSharedPreferences("plugin_settings", Context.MODE_PRIVATE);
    }

    @Override public boolean isPlugin(File file, MessageObject messageObject) {
        if (file == null) return false;
        String name = file.getName().toLowerCase(java.util.Locale.ROOT);
        return name.endsWith(".plugin");
    }

    @Override public Map<String, String> parsePluginMetadata(String filePath) {
        if (filePath == null) return null;
        try {
            PluginMetadata metadata = runtime.validatePlugin(new File(filePath));
            Map<String, String> values = new HashMap<>();
            values.put("id", metadata.id);
            values.put("name", metadata.name);
            if (!metadata.description.isEmpty()) values.put("description", metadata.description);
            if (!metadata.author.isEmpty()) values.put("author", metadata.author);
            if (!metadata.version.isEmpty()) values.put("version", metadata.version);
            if (!metadata.appVersion.isEmpty()) values.put("app_version", metadata.appVersion);
            if (!metadata.sdkVersion.isEmpty()) values.put("sdk_version", metadata.sdkVersion);
            if (!metadata.requirements.isEmpty()) values.put("requirements", metadata.requirements);
            return values;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override public boolean isEngineAvailable() {
        return runtime.isAvailable();
    }

    @Override public void init(Runnable callback) {
        runtime.initialize();
        if (callback != null) callback.run();
    }

    @Override public void checkDevServer() {
        // Dev-server control is driven by the pinned SDK; no second server is started here.
    }

    @Override public void shutdown(Runnable callback) {
        try {
            close();
        } finally {
            if (callback != null) callback.run();
        }
    }

    @Override public void setPluginEnabled(String pluginId, boolean enabled, Utilities.Callback<String> callback) {
        unavailable(callback, "Python .plugin activation/deactivation lifecycle has not been ported yet.");
    }

    @Override public void deletePlugin(String pluginId, Utilities.Callback<String> callback) {
        unavailable(callback, "Python .plugin deletion lifecycle has not been ported yet.");
    }

    @Override public String getPluginPath(String id) {
        if (id == null || id.trim().isEmpty()) return null;
        try {
            return new File(runtime.getPluginsDirectory(), id + ".plugin").getCanonicalPath();
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override public boolean canOpenInExternalApp() { return false; }
    @Override public void openInExternalApp(String id) { }
    @Override public void sharePlugin(String id) { }

    @Override public List<SettingItem> loadPluginSettings(String id) {
        return Collections.emptyList();
    }

    @Override public Object getPluginSetting(String pluginId, String key, Object defaultValue) {
        if (pluginId == null || key == null) return defaultValue;
        Object value = preferences.getAll().get(pluginId + ":" + key);
        return value == null ? defaultValue : value;
    }

    @Override public void setPluginSetting(String pluginId, String key, Object value) {
        if (pluginId == null || key == null) return;
        SharedPreferences.Editor editor = preferences.edit();
        String fullKey = pluginId + ":" + key;
        if (value == null) {
            editor.remove(fullKey);
        } else if (value instanceof Boolean) {
            editor.putBoolean(fullKey, (Boolean) value);
        } else if (value instanceof Integer) {
            editor.putInt(fullKey, (Integer) value);
        } else if (value instanceof Long) {
            editor.putLong(fullKey, (Long) value);
        } else if (value instanceof Float) {
            editor.putFloat(fullKey, (Float) value);
        } else if (value instanceof String) {
            editor.putString(fullKey, (String) value);
        } else {
            throw new IllegalArgumentException("Unsupported plugin preference type: " + value.getClass());
        }
        editor.apply();
    }

    @Override public void clearPluginSettings(String pluginId) {
        if (pluginId == null) return;
        SharedPreferences.Editor editor = preferences.edit();
        String prefix = pluginId + ":";
        for (String key : preferences.getAll().keySet()) {
            if (key.startsWith(prefix)) editor.remove(key);
        }
        editor.apply();
    }

    @Override public Map<String, ?> getAllPluginSettings(String pluginId) {
        if (pluginId == null) return Collections.emptyMap();
        String prefix = pluginId + ":";
        Map<String, Object> values = new HashMap<>();
        for (Map.Entry<String, ?> entry : preferences.getAll().entrySet()) {
            if (entry.getKey().startsWith(prefix)) {
                values.put(entry.getKey().substring(prefix.length()), entry.getValue());
            }
        }
        return values;
    }

    @Override public void executeOnAppEvent(String eventType) {
        // No .plugin instances are activated until the full instance lifecycle is ported.
    }

    @Override public PluginsController.HookResult<TLObject> executePreRequestHook(
            String requestName, int account, TLObject request, String pluginId) {
        return new PluginsController.HookResult<>(request, false, false);
    }

    @Override public PluginsController.HookResult<PluginsHooks.PostRequestResult> executePostRequestHook(
            String requestName, int account, TLObject response, TLRPC.TL_error error, String pluginId) {
        return new PluginsController.HookResult<>(
                new PluginsHooks.PostRequestResult(response, error), false, false);
    }

    @Override public PluginsController.HookResult<TLRPC.Update> executeUpdateHook(
            String updateName, int account, TLRPC.Update update, String pluginId) {
        return new PluginsController.HookResult<>(update, false, false);
    }

    @Override public PluginsController.HookResult<TLRPC.Updates> executeUpdatesHook(
            String containerName, int account, TLRPC.Updates updates, String pluginId) {
        return new PluginsController.HookResult<>(updates, false, false);
    }

    @Override public PluginsController.HookResult<SendMessagesHelper.SendMessageParams> executeSendMessageHook(
            int account, SendMessagesHelper.SendMessageParams params, String pluginId) {
        return new PluginsController.HookResult<>(params, false, false);
    }

    @Override public void showInstallDialog(
            BaseFragment fragment, InstallPluginBottomSheet.PluginInstallParams params) {
        // Install confirmation UI is not wired into the host application yet.
    }

    @Override public void loadPluginFromFile(
            String filePath, Plugin pluginMetadata, Utilities.Callback<String> callback,
            com.exteragram.messenger.plugins.pip.PipController.InstallerDelegate delegate) {
        String validationError = null;
        try {
            runtime.validatePlugin(new File(filePath));
        } catch (Throwable error) {
            validationError = error.getMessage();
        }
        unavailable(callback, validationError == null
                ? "Metadata validated; .plugin installation lifecycle is not implemented yet."
                : "Plugin validation failed: " + validationError);
    }

    @Override public void openPluginSettings(String id, BaseFragment fragment) { }
    @Override public void openPluginSettings(Plugin plugin, BaseFragment fragment) { }
    @Override public void openPluginSetting(Plugin plugin, String linkAlias, BaseFragment fragment) { }
    @Override public void openPluginSetting(String pluginId, String linkAlias, BaseFragment fragment) { }

    public PythonPluginsEngine getRuntime() { return runtime; }

    @Override public void close() {
        try {
            runtime.close();
        } finally {
            PluginsController.unregisterEngine(PluginsConstants.PYTHON, this);
        }
    }

    private static void unavailable(Utilities.Callback<String> callback, String message) {
        if (callback != null) callback.run(message);
    }
}

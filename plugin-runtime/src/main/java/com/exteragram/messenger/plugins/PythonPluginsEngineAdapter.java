package com.exteragram.messenger.plugins;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import com.chaquo.python.PyObject;
import com.chaquo.python.Python;
import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.plugins.hooks.PluginsHooks;
import com.exteragram.messenger.plugins.models.DividerSetting;
import com.exteragram.messenger.plugins.models.EditTextSetting;
import com.exteragram.messenger.plugins.models.HeaderSetting;
import com.exteragram.messenger.plugins.models.InputSetting;
import com.exteragram.messenger.plugins.models.SelectorSetting;
import com.exteragram.messenger.plugins.models.SettingItem;
import com.exteragram.messenger.plugins.models.SwitchSetting;
import com.exteragram.messenger.plugins.models.TextSetting;
import com.exteragram.messenger.plugins.pip.PipController;
import com.exteragram.messenger.plugins.ui.components.InstallPluginBottomSheet;
import com.exteragram.messenger.plugins.utils.PyObjectUtils;
import com.exteragram.messenger.utils.AppUtils;
import com.opexless.plugins.runtime.PluginHostBootstrap;
import com.opexless.plugins.runtime.PluginMetadata;
import com.opexless.plugins.runtime.PythonPluginsEngine;

import org.telegram.messenger.MessageObject;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ExteraGram-compatible Python engine adapter.
 *
 * The adapter owns the Python .plugin -> installed .py lifecycle. The external
 * .plugin file is plain Python source with SDK metadata declarations; installed
 * modules use the upstream <plugin_id>.py layout inside the private plugins dir.
 */
public final class PythonPluginsEngineAdapter implements PluginsController.PluginsEngine, AutoCloseable {
    private static final String ENABLED_KEY_PREFIX = PluginsController.PREF_PLUGIN_ENABLED_KEY_PREFIX;
    private static final String PLUGIN_ID_PATTERN = "^[a-zA-Z][a-zA-Z0-9_-]{1,31}$";

    private final Context applicationContext;
    private final PythonPluginsEngine runtime;
    private final SharedPreferences preferences;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ConcurrentHashMap<String, PyObject> pluginInstances = new ConcurrentHashMap<>();

    public PythonPluginsEngineAdapter(Context context, PluginHostBootstrap bootstrap) {
        if (context == null || bootstrap == null) {
            throw new IllegalArgumentException("Context and host bootstrap are required");
        }
        applicationContext = context.getApplicationContext();
        runtime = new PythonPluginsEngine(applicationContext, bootstrap);
        preferences = applicationContext.getSharedPreferences("plugin_settings", Context.MODE_PRIVATE);
    }

    @Override public boolean isPlugin(File file, MessageObject messageObject) {
        if (file == null || !file.isFile()) return false;
        return file.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".plugin");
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
        } catch (Throwable error) {
            AppUtils.log("Failed to parse Python plugin metadata: " + filePath, error);
            return null;
        }
    }

    @Override public boolean isEngineAvailable() {
        return runtime.isAvailable();
    }

    @Override public void init(Runnable callback) {
        runtime.initialize();
        PluginsController.runOnPluginsQueue(() -> {
            try {
                discoverInstalledPlugins();
            } catch (Throwable error) {
                AppUtils.log("Failed to discover installed Python plugins", error);
            } finally {
                postCallback(callback);
            }
        });
    }

    @Override public void checkDevServer() {
        // The pinned SDK owns the optional development server.
        if (!runtime.isAvailable() || ExteraConfig.pluginsSafeMode) return;
        try {
            PyObject python = runtime.getPythonInstance().getModule("dev_server");
            PyObject devServer = python.get("DevServer");
            if (ExteraConfig.pluginsDevMode) {
                if (devServer != null) devServer.callAttr("start_server");
            } else if (devServer != null) {
                devServer.callAttr("stop_server");
            }
        } catch (Throwable error) {
            AppUtils.log("Failed to update Python plugin development server state", error);
        }
    }

    @Override public void shutdown(Runnable callback) {
        PluginsController.runOnPluginsQueue(() -> {
            try {
                for (String id : new ArrayList<>(pluginInstances.keySet())) {
                    unloadPluginInternal(id);
                }
                runtime.close();
            } catch (Throwable error) {
                AppUtils.log("Python plugin engine shutdown failed", error);
            } finally {
                postCallback(callback);
            }
        });
    }

    @Override public void setPluginEnabled(String pluginId, boolean enabled, Utilities.Callback<String> callback) {
        PluginsController.runOnPluginsQueue(() -> {
            String error = null;
            try {
                requireValidPluginId(pluginId);
                Plugin plugin = requirePlugin(pluginId);
                if (enabled) {
                    enablePluginInternal(plugin);
                } else {
                    disablePluginInternal(plugin);
                }
            } catch (Throwable failure) {
                error = describe(failure);
                AppUtils.log("Failed to change Python plugin state: " + pluginId, failure);
                Plugin plugin = PluginsController.getInstance().plugins.get(pluginId);
                if (plugin != null && enabled) plugin.setError(failure);
            }
            postResult(callback, error);
        });
    }

    @Override public void deletePlugin(String pluginId, Utilities.Callback<String> callback) {
        PluginsController.runOnPluginsQueue(() -> {
            String error = null;
            try {
                requireValidPluginId(pluginId);
                Plugin plugin = PluginsController.getInstance().plugins.get(pluginId);
                if (plugin != null) {
                    disablePluginInternal(plugin);
                } else {
                    unloadPluginInternal(pluginId);
                }
                File installed = installedPluginFile(pluginId);
                if (installed.exists() && !installed.delete()) {
                    throw new IOException("Unable to delete installed plugin file: " + installed);
                }
                PluginsController controller = PluginsController.getInstance();
                controller.clearPluginSettingsPreferences(pluginId, true);
                PluginsController.setPluginPinned(pluginId, false);
                controller.plugins.remove(pluginId);
                controller.notifyPluginsChanged();
            } catch (Throwable failure) {
                error = describe(failure);
                AppUtils.log("Failed to delete Python plugin: " + pluginId, failure);
            }
            postResult(callback, error);
        });
    }

    @Override public String getPluginPath(String id) {
        if (!isValidPluginId(id)) return null;
        try {
            return installedPluginFile(id).getCanonicalPath();
        } catch (IOException ignored) {
            return null;
        }
    }

    @Override public boolean canOpenInExternalApp() { return false; }
    @Override public void openInExternalApp(String id) { }
    @Override public void sharePlugin(String id) { }

    @Override public List<SettingItem> loadPluginSettings(String id) {
        if (!runtime.isAvailable() || id == null) return Collections.emptyList();
        PyObject instance = pluginInstances.get(id);
        if (instance == null || !PluginsController.getInstance().isPluginActive(id)) {
            return Collections.emptyList();
        }
        PyObject definitions = null;
        try {
            definitions = instance.callAttr("create_settings");
            if (definitions == null) return Collections.emptyList();
            List<PyObject> source = definitions.asList();
            List<SettingItem> result = new ArrayList<>(source.size());
            for (PyObject definition : source) {
                SettingItem item = parseSetting(definition);
                if (item != null) result.add(item);
            }
            return result;
        } catch (Throwable error) {
            AppUtils.log("Failed to load settings for plugin " + id, error);
            return Collections.emptyList();
        } finally {
            PyObjectUtils.closeSafely(definitions);
        }
    }

    @Override public Object getPluginSetting(String pluginId, String key, Object defaultValue) {
        if (pluginId == null || key == null) return defaultValue;
        if (runtime.isAvailable()) {
            try {
                PyObject settings = runtime.getPythonInstance().getModule("plugin_settings");
                PyObject value = settings.callAttr("get_setting", pluginId, key, defaultValue);
                if (value == null) return defaultValue;
                if (defaultValue instanceof Boolean) return value.toBoolean();
                if (defaultValue instanceof Integer) return value.toInt();
                if (defaultValue instanceof Long) return value.toLong();
                if (defaultValue instanceof Float) return value.toFloat();
                if (defaultValue instanceof String) return value.toString();
                return value.toJava(Object.class);
            } catch (Throwable error) {
                AppUtils.log("Failed to read plugin setting " + pluginId + "/" + key, error);
            }
        }
        Object legacyValue = preferences.getAll().get(pluginId + ":" + key);
        return legacyValue == null ? defaultValue : legacyValue;
    }

    @Override public void setPluginSetting(String pluginId, String key, Object value) {
        if (pluginId == null || key == null) return;
        if (runtime.isAvailable()) {
            try {
                runtime.getPythonInstance().getModule("plugin_settings")
                        .callAttr("set_setting", pluginId, key, value);
                return;
            } catch (Throwable error) {
                AppUtils.log("Failed to persist Python setting " + pluginId + "/" + key, error);
            }
        }
        SharedPreferences.Editor editor = preferences.edit();
        String fullKey = pluginId + ":" + key;
        if (value == null) editor.remove(fullKey);
        else if (value instanceof Boolean) editor.putBoolean(fullKey, (Boolean) value);
        else if (value instanceof Integer) editor.putInt(fullKey, (Integer) value);
        else if (value instanceof Long) editor.putLong(fullKey, (Long) value);
        else if (value instanceof Float) editor.putFloat(fullKey, (Float) value);
        else if (value instanceof String) editor.putString(fullKey, (String) value);
        else throw new IllegalArgumentException("Unsupported plugin preference type: " + value.getClass());
        editor.apply();
    }

    @Override public void clearPluginSettings(String pluginId) {
        if (pluginId == null) return;
        if (runtime.isAvailable()) {
            try {
                runtime.getPythonInstance().getModule("plugin_settings").callAttr("clear_settings", pluginId);
            } catch (Throwable error) {
                AppUtils.log("Failed to clear SDK settings for " + pluginId, error);
            }
        }
        SharedPreferences.Editor editor = preferences.edit();
        String prefix = pluginId + ":";
        for (String key : preferences.getAll().keySet()) if (key.startsWith(prefix)) editor.remove(key);
        editor.apply();
    }

    @Override public Map<String, ?> getAllPluginSettings(String pluginId) {
        if (pluginId == null) return Collections.emptyMap();
        if (runtime.isAvailable()) {
            try {
                PyObject value = runtime.getPythonInstance().getModule("plugin_settings")
                        .callAttr("get_all_settings", pluginId);
                if (value != null) {
                    @SuppressWarnings("unchecked")
                    Map<Object, Object> source = (Map<Object, Object>) value.toJava(Map.class);
                    Map<String, Object> result = new HashMap<>();
                    for (Map.Entry<Object, Object> entry : source.entrySet()) {
                        result.put(String.valueOf(entry.getKey()), entry.getValue());
                    }
                    return result;
                }
            } catch (Throwable error) {
                AppUtils.log("Failed to read all SDK settings for " + pluginId, error);
            }
        }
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
        if (!runtime.isAvailable() || eventType == null || eventType.isEmpty() || ExteraConfig.pluginsSafeMode) return;
        PyObject event = null;
        try {
            PyObject eventTypeClass = runtime.getPythonInstance().getModule("base_plugin").get("AppEvent");
            event = eventTypeClass.call(eventType);
            PluginsController controller = PluginsController.getInstance();
            for (Map.Entry<String, PyObject> entry : pluginInstances.entrySet()) {
                String id = entry.getKey();
                if (!controller.isPluginActive(id)) continue;
                controller.watchdog.onPluginExecutionStarted(id);
                try {
                    entry.getValue().callAttr("on_app_event", event);
                } catch (Throwable error) {
                    AppUtils.log("App event " + eventType + " failed for " + id, error);
                } finally {
                    controller.watchdog.onPluginExecutionFinished(id);
                }
            }
        } catch (Throwable error) {
            AppUtils.log("Failed to dispatch Python plugin event: " + eventType, error);
        } finally {
            PyObjectUtils.closeSafely(event);
        }
    }

    @Override public PluginsController.HookResult<TLObject> executePreRequestHook(
            String requestName, int account, TLObject request, String pluginId) {
        return executeHook(pluginId, "pre_request_hook", new Object[]{requestName, account, request},
                "request", request, TLObject.class);
    }

    @Override public PluginsController.HookResult<PluginsHooks.PostRequestResult> executePostRequestHook(
            String requestName, int account, TLObject response, TLRPC.TL_error error, String pluginId) {
        PyObject instance = activeInstance(pluginId);
        if (instance == null) return new PluginsController.HookResult<>(
                new PluginsHooks.PostRequestResult(response, error), false, false);
        PyObject result = null;
        PluginsController controller = PluginsController.getInstance();
        try {
            result = instance.callAttr("post_request_hook", requestName, account, response, error);
            if (result == null) return new PluginsController.HookResult<>(
                    new PluginsHooks.PostRequestResult(response, error), false, false);
            String strategy = hookStrategy(result);
            if ("CANCEL".equals(strategy)) return new PluginsController.HookResult<>(null, true, false);
            TLObject nextResponse = response;
            TLRPC.TL_error nextError = error;
            if ("MODIFY".equals(strategy) || "MODIFY_FINAL".equals(strategy)) {
                PyObject responseValue = result.get("response");
                PyObject errorValue = result.get("error");
                if (responseValue != null) nextResponse = responseValue.toJava(TLObject.class);
                if (errorValue != null) nextError = errorValue.toJava(TLRPC.TL_error.class);
            }
            return new PluginsController.HookResult<>(
                    new PluginsHooks.PostRequestResult(nextResponse, nextError),
                    false, "MODIFY_FINAL".equals(strategy));
        } catch (Throwable failure) {
            AppUtils.log("post_request_hook failed for " + pluginId + "/" + requestName, failure);
            return new PluginsController.HookResult<>(
                    new PluginsHooks.PostRequestResult(response, error), false, false);
        } finally {
            PyObjectUtils.closeSafely(result);
        }
    }

    @Override public PluginsController.HookResult<TLRPC.Update> executeUpdateHook(
            String updateName, int account, TLRPC.Update update, String pluginId) {
        return executeHook(pluginId, "on_update_hook", new Object[]{updateName, account, update},
                "update", update, TLRPC.Update.class);
    }

    @Override public PluginsController.HookResult<TLRPC.Updates> executeUpdatesHook(
            String containerName, int account, TLRPC.Updates updates, String pluginId) {
        return executeHook(pluginId, "on_updates_hook", new Object[]{containerName, account, updates},
                "updates", updates, TLRPC.Updates.class);
    }

    @Override public PluginsController.HookResult<SendMessagesHelper.SendMessageParams> executeSendMessageHook(
            int account, SendMessagesHelper.SendMessageParams params, String pluginId) {
        return executeHook(pluginId, "on_send_message_hook", new Object[]{account, params},
                "params", params, SendMessagesHelper.SendMessageParams.class);
    }

    @Override public void showInstallDialog(
            BaseFragment fragment, InstallPluginBottomSheet.PluginInstallParams params) {
        // The confirmation surface is a distinct UI milestone; file installation is
        // implemented here and must be invoked only after the host confirms consent.
    }

    @Override public void loadPluginFromFile(
            String filePath, Plugin pluginMetadata, Utilities.Callback<String> callback,
            PipController.InstallerDelegate delegate) {
        PluginsController.runOnPluginsQueue(() -> {
            String error = null;
            File staged = null;
            File destination = null;
            File backup = null;
            Plugin previousPlugin = null;
            String installingId = null;
            boolean wasEnabled = false;
            boolean backedUp = false;
            boolean activated = false;
            try {
                if (filePath == null) throw new IllegalArgumentException("Plugin file path is missing");
                File source = new File(filePath).getCanonicalFile();
                if (!source.isFile() || !source.canRead()) throw new IOException("Plugin source is unavailable");
                ensureNotCancelled(delegate);
                progress(delegate, "Checking plugin metadata");
                PluginMetadata metadata = runtime.validatePlugin(source);
                requireValidPluginId(metadata.id);
                installingId = metadata.id;
                if (pluginMetadata != null && !metadata.id.equals(pluginMetadata.getId())) {
                    throw new IllegalArgumentException("Plugin ID does not match the confirmed metadata");
                }
                destination = installedPluginFile(metadata.id);
                staged = File.createTempFile(metadata.id + "_", ".py", runtime.getPluginsDirectory());
                backup = new File(runtime.getPluginsDirectory(), metadata.id + ".py.bak");
                copyFile(source, staged, delegate);
                ensureNotCancelled(delegate);
                PluginMetadata stagedMetadata = runtime.validatePlugin(staged);
                if (!metadata.id.equals(stagedMetadata.id)) {
                    throw new IllegalArgumentException("Plugin metadata changed while staging installation");
                }

                previousPlugin = PluginsController.getInstance().plugins.get(metadata.id);
                wasEnabled = preferences.getBoolean(ENABLED_KEY_PREFIX + metadata.id,
                        previousPlugin != null && previousPlugin.isEnabled());
                if (previousPlugin != null) disablePluginInternal(previousPlugin);
                ensureNotCancelled(delegate);
                if (backup.exists() && !backup.delete()) throw new IOException("Unable to remove stale plugin backup");
                if (destination.exists()) {
                    if (!destination.renameTo(backup)) throw new IOException("Unable to stage current plugin for update");
                    backedUp = true;
                }
                ensureNotCancelled(delegate);
                if (!staged.renameTo(destination)) throw new IOException("Unable to activate staged plugin source");
                staged = null;
                activated = true;

                Plugin installed = toPlugin(metadata);
                installed.setEnabled(false);
                PluginsController.getInstance().plugins.put(metadata.id, installed);
                if (wasEnabled) enablePluginInternal(installed);
                if (backedUp && backup.exists() && !backup.delete()) {
                    AppUtils.log("Unable to remove plugin update backup: " + backup);
                }
                PluginsController.getInstance().notifyPluginsChanged();
                progress(delegate, "Plugin installed");
            } catch (Throwable failure) {
                error = describe(failure);
                AppUtils.log("Python plugin installation failed: " + filePath, failure);
                if (staged != null && staged.exists()) staged.delete();
                if (activated && destination != null && destination.exists()) destination.delete();
                boolean restored = false;
                if (backedUp && backup != null && backup.exists() && destination != null) {
                    restored = backup.renameTo(destination);
                }
                if (installingId != null) {
                    PluginsController controller = PluginsController.getInstance();
                    if (previousPlugin != null && (!backedUp || restored)) {
                        controller.plugins.put(installingId, previousPlugin);
                        if (wasEnabled && destination != null && destination.isFile()) {
                            try { enablePluginInternal(previousPlugin); }
                            catch (Throwable restoreError) {
                                previousPlugin.setError(restoreError);
                                AppUtils.log("Failed to re-enable previous plugin version: " + installingId, restoreError);
                            }
                        }
                    } else if (previousPlugin == null) {
                        controller.plugins.remove(installingId);
                        preferences.edit().remove(ENABLED_KEY_PREFIX + installingId).apply();
                    }
                    controller.notifyPluginsChanged();
                }
            }
            postResult(callback, error);
        });
    }

    @Override public void openPluginSettings(String id, BaseFragment fragment) { }
    @Override public void openPluginSettings(Plugin plugin, BaseFragment fragment) { }
    @Override public void openPluginSetting(Plugin plugin, String linkAlias, BaseFragment fragment) { }
    @Override public void openPluginSetting(String pluginId, String linkAlias, BaseFragment fragment) { }

    public PythonPluginsEngine getRuntime() { return runtime; }

    @Override public void close() {
        try {
            for (String id : new ArrayList<>(pluginInstances.keySet())) unloadPluginInternal(id);
            runtime.close();
        } finally {
            PluginsController.unregisterEngine(PluginsConstants.PYTHON, this);
        }
    }

    private void discoverInstalledPlugins() {
        File directory = runtime.getPluginsDirectory();
        File[] files = directory.listFiles((dir, name) -> name.toLowerCase(java.util.Locale.ROOT).endsWith(".py")
                && !name.endsWith(".py.bak"));
        if (files == null) return;
        PluginsController controller = PluginsController.getInstance();
        for (File file : files) {
            String fileName = file.getName();
            String id = fileName.substring(0, fileName.length() - 3);
            if (!isValidPluginId(id)) continue;
            try {
                PluginMetadata metadata = runtime.validatePlugin(file);
                if (!id.equals(metadata.id)) throw new IllegalArgumentException(
                        "Installed filename and metadata ID do not match");
                Plugin plugin = toPlugin(metadata);
                boolean enabled = preferences.getBoolean(ENABLED_KEY_PREFIX + id, false);
                plugin.setEnabled(enabled);
                controller.plugins.put(id, plugin);
                if (enabled && !ExteraConfig.pluginsSafeMode) enablePluginInternal(plugin);
            } catch (Throwable error) {
                Plugin broken = new Plugin(id, id);
                broken.setEngine(PluginsConstants.PYTHON);
                broken.setError(error);
                broken.setEnabled(false);
                controller.plugins.put(id, broken);
                preferences.edit().putBoolean(ENABLED_KEY_PREFIX + id, false).apply();
                AppUtils.log("Installed Python plugin failed validation: " + file, error);
            }
        }
        controller.notifyPluginsChanged();
    }

    private void enablePluginInternal(Plugin plugin) throws Exception {
        String id = plugin.getId();
        if (ExteraConfig.pluginsSafeMode) throw new IllegalStateException("Plugins are disabled in safe mode");
        PyObject instance = pluginInstances.get(id);
        if (instance == null) {
            instance = createPluginInstance(plugin);
        }
        if (plugin.isEnabled() && PluginsController.getInstance().isPluginActive(id)) return;

        PluginsController controller = PluginsController.getInstance();
        controller.cleanupPlugin(id);
        controller.watchdog.onPluginExecutionStarted(id);
        try {
            instance.callAttr("on_plugin_load");
            instance.put("initialized", true);
            instance.put("enabled", true);
            instance.put("error_message", null);
            plugin.setError(null);
            plugin.setEnabled(true);
            controller.setPluginActive(id, true);
            preferences.edit().putBoolean(ENABLED_KEY_PREFIX + id, true).apply();
            controller.loadPluginSettings(id);
            controller.notifyPluginsChanged();
        } catch (Throwable error) {
            preferences.edit().putBoolean(ENABLED_KEY_PREFIX + id, false).apply();
            plugin.setEnabled(false);
            plugin.setError(error);
            controller.setPluginActive(id, false);
            unloadPluginInternal(id);
            throw new IllegalStateException("Plugin on_plugin_load failed: " + id, error);
        } finally {
            controller.watchdog.onPluginExecutionFinished(id);
        }
    }

    private void disablePluginInternal(Plugin plugin) {
        String id = plugin.getId();
        preferences.edit().putBoolean(ENABLED_KEY_PREFIX + id, false).apply();
        PluginsController.getInstance().setPluginActive(id, false);
        unloadPluginInternal(id);
        plugin.setEnabled(false);
        PluginsController.getInstance().notifyPluginsChanged();
    }

    private void ensureModuleNameAvailable(Python python, String pluginId, File pluginFile) throws Exception {
        PyObject spec = null;
        PyObject origin = null;
        try {
            PyObject util = python.getModule("importlib.util");
            spec = util.callAttr("find_spec", pluginId);
            if (spec == null) return;
            origin = spec.get("origin");
            String moduleOrigin = origin == null ? null : origin.toString();
            if (moduleOrigin == null || moduleOrigin.trim().isEmpty()
                    || !"built-in".equals(moduleOrigin) && !"frozen".equals(moduleOrigin)
                    && pluginFile.getCanonicalFile().equals(new File(moduleOrigin).getCanonicalFile())) {
                if (moduleOrigin != null && pluginFile.getCanonicalFile().equals(
                        new File(moduleOrigin).getCanonicalFile())) return;
            }
            throw new IllegalArgumentException(
                    "Plugin ID '" + pluginId + "' is already owned by another Python module: "
                            + String.valueOf(moduleOrigin));
        } catch (Throwable error) {
            if (error instanceof IllegalArgumentException) throw (IllegalArgumentException) error;
            throw new IllegalArgumentException(
                    "Unable to verify Python module ownership for plugin '" + pluginId + "'", error);
        } finally {
            PyObjectUtils.closeSafely(origin);
            PyObjectUtils.closeSafely(spec);
        }
    }

    private PyObject createPluginInstance(Plugin plugin) throws Exception {
        String id = plugin.getId();
        File file = installedPluginFile(id).getCanonicalFile();
        if (!file.isFile()) throw new IOException("Installed plugin source not found: " + file);
        PyObject basePlugin = runtime.getBasePluginClass();
        PyObject python = runtime.getPythonInstance();
        ensureModuleNameAvailable(python, id, file);
        boolean lifecycleStarted = false;
        PyObject module = null;
        PyObject pluginClass = null;
        PyObject instance = null;
        try {
            basePlugin.callAttr("_begin_lifecycle", id);
            lifecycleStarted = true;
            module = python.getModule(id);
            PyObject moduleFile = module.get("__file__");
            if (moduleFile == null || !file.getCanonicalPath().equals(new File(moduleFile.toString()).getCanonicalPath())) {
                throw new IllegalStateException("Python module ID is already owned by another module: " + id);
            }
            pluginClass = basePlugin.callAttr("_findPluginClass", module);
            if (pluginClass == null) throw new IllegalArgumentException(
                    "Plugin must define a class inheriting from BasePlugin: " + id);
            instance = pluginClass.call();
            instance.put("id", plugin.getId());
            instance.put("name", plugin.getName());
            instance.put("description", plugin.getDescription());
            instance.put("author", plugin.getAuthor());
            instance.put("version", plugin.getVersion());
            instance.put("icon", plugin.getIcon());
            instance.put("app_version", plugin.getAppVersion());
            instance.put("sdk_version", plugin.getSdkVersion());
            instance.put("requirements", plugin.getRequirements());
            instance.put("enabled", false);
            instance.put("initialized", false);
            instance.put("error_message", null);
            pluginInstances.put(id, instance);
            return instance;
        } catch (Throwable error) {
            if (lifecycleStarted) {
                try { basePlugin.callAttr("_stop_lifecycle", id); } catch (Throwable ignored) { }
                try { basePlugin.callAttr("_cleanup", id); } catch (Throwable ignored) { }
            }
            PyObjectUtils.closeSafely(instance);
            throw new IllegalStateException("Unable to create Python plugin instance: " + id, error);
        } finally {
            PyObjectUtils.closeSafely(pluginClass);
            PyObjectUtils.closeSafely(module);
        }
    }

    private void unloadPluginInternal(String id) {
        PyObject instance = pluginInstances.remove(id);
        PluginsController controller = PluginsController.getInstance();
        controller.setPluginActive(id, false);
        try {
            PyObject basePlugin = runtime.isAvailable() ? runtime.getBasePluginClass() : null;
            if (runtime.isAvailable()) {
                try { basePlugin.callAttr("_stop_lifecycle", id); }
                catch (Throwable error) { AppUtils.log("Failed stopping tasks for " + id, error); }
            }
            if (instance != null) {
                try { instance.put("initialized", false); instance.put("enabled", false); }
                catch (Throwable ignored) { }
                try { instance.callAttr("_invoke_plugin_unload"); }
                catch (Throwable error) { AppUtils.log("on_plugin_unload failed for " + id, error); }
            }
            if (runtime.isAvailable()) {
                try { basePlugin.callAttr("_cleanup", id); }
                catch (Throwable error) { AppUtils.log("SDK cleanup failed for " + id, error); }
                evictModule(id);
            }
        } finally {
            controller.cleanupPlugin(id);
            PyObjectUtils.closeSafely(instance);
        }
    }

    private void evictModule(String id) {
        try {
            Python python = runtime.getPythonInstance();
            PyObject sys = python.getModule("sys");
            PyObject modules = sys.get("modules");
            PyObject module = modules.get(id);
            if (module != null) {
                PyObject source = module.get("__file__");
                File installed = installedPluginFile(id).getCanonicalFile();
                if (source != null && installed.equals(new File(source.toString()).getCanonicalFile())) {
                    modules.callAttr("pop", id, null);
                }
                PyObjectUtils.closeSafely(source);
            }
            python.getModule("importlib").callAttr("invalidate_caches");
        } catch (Throwable error) {
            AppUtils.log("Failed to evict Python module " + id, error);
        }
    }

    private <T> PluginsController.HookResult<T> executeHook(
            String pluginId, String method, Object[] arguments,
            String resultKey, T original, Class<T> resultType) {
        PyObject instance = activeInstance(pluginId);
        if (instance == null) return new PluginsController.HookResult<>(original, false, false);
        PyObject result = null;
        try {
            result = instance.callAttr(method, arguments);
            if (result == null) return new PluginsController.HookResult<>(original, false, false);
            String strategy = hookStrategy(result);
            if ("CANCEL".equals(strategy)) return new PluginsController.HookResult<>(null, true, false);
            T next = original;
            if ("MODIFY".equals(strategy) || "MODIFY_FINAL".equals(strategy)) {
                PyObject changed = result.get(resultKey);
                if (changed != null) next = changed.toJava(resultType);
            }
            return new PluginsController.HookResult<>(next, false, "MODIFY_FINAL".equals(strategy));
        } catch (Throwable error) {
            AppUtils.log(method + " failed for plugin " + pluginId, error);
            return new PluginsController.HookResult<>(original, false, false);
        } finally {
            PyObjectUtils.closeSafely(result);
        }
    }

    private String hookStrategy(PyObject result) {
        PyObject strategy = null;
        PyObject value = null;
        try {
            strategy = result.get("strategy");
            if (strategy == null) return "DEFAULT";
            value = strategy.get("value");
            return value == null ? strategy.toString() : value.toString();
        } finally {
            PyObjectUtils.closeSafely(value);
            PyObjectUtils.closeSafely(strategy);
        }
    }

    private PyObject activeInstance(String pluginId) {
        if (pluginId == null || !PluginsController.getInstance().isPluginActive(pluginId)) return null;
        return pluginInstances.get(pluginId);
    }

    private SettingItem parseSetting(PyObject definition) {
        if (definition == null) return null;
        String type = pyString(definition.get("type"));
        if (type == null) return null;
        String key = pyString(definition.get("key"));
        String text = pyString(definition.get("text"));
        String subtext = pyString(definition.get("subtext"));
        String icon = pyString(definition.get("icon"));
        String alias = pyString(definition.get("link_alias"));
        PyObject onChange = definition.get("on_change");
        PyObject onLong = definition.get("on_long_click");
        PyObject defaultValue = definition.get("default");
        try {
            switch (type) {
                case "header":
                    return text == null ? null : new HeaderSetting(text);
                case "divider":
                    return new DividerSetting(text);
                case "switch":
                    return key == null || text == null || defaultValue == null ? null
                            : new SwitchSetting(key, text, defaultValue.toBoolean(), subtext, icon,
                                    onChange, onLong, alias);
                case "selector": {
                    PyObject itemsObject = definition.get("items");
                    if (key == null || text == null || defaultValue == null || itemsObject == null) return null;
                    List<PyObject> rawItems = itemsObject.asList();
                    String[] items = new String[rawItems.size()];
                    for (int i = 0; i < rawItems.size(); i++) items[i] = rawItems.get(i).toString();
                    return new SelectorSetting(key, text, defaultValue.toInt(), items, icon,
                            onChange, onLong, alias);
                }
                case "input":
                    return key == null || text == null ? null
                            : new InputSetting(key, text, defaultValue == null ? "" : defaultValue.toString(),
                                    subtext, icon, onChange, onLong, alias);
                case "edit_text": {
                    String hint = pyString(definition.get("hint"));
                    if (key == null || hint == null) return null;
                    PyObject multilineValue = definition.get("multiline");
                    PyObject maxLengthValue = definition.get("max_length");
                    boolean multiline = multilineValue != null && multilineValue.toBoolean();
                    int maxLength = maxLengthValue == null ? 256 : maxLengthValue.toInt();
                    String mask = pyString(definition.get("mask"));
                    return new EditTextSetting(key, hint,
                            defaultValue == null ? "" : defaultValue.toString(),
                            multiline, maxLength, mask, onChange);
                }
                case "text": {
                    PyObject accentValue = definition.get("accent");
                    PyObject redValue = definition.get("red");
                    boolean accent = accentValue != null && accentValue.toBoolean();
                    boolean red = redValue != null && redValue.toBoolean();
                    PyObject onClick = definition.get("on_click");
                    PyObject subFragment = definition.get("create_sub_fragment");
                    return text == null ? null : new TextSetting(text, subtext, icon, accent, red,
                            onClick, subFragment, onLong, alias);
                }
                default:
                    return null;
            }
        } finally {
            // Callback objects transferred into a SettingItem are closed by its cleanup().
            if (onChange != null && !("switch".equals(type) || "selector".equals(type)
                    || "input".equals(type) || "edit_text".equals(type))) PyObjectUtils.closeSafely(onChange);
            if (onLong != null && !("switch".equals(type) || "selector".equals(type) || "input".equals(type))) {
                PyObjectUtils.closeSafely(onLong);
            }
            PyObjectUtils.closeSafely(defaultValue);
        }
    }

    private Plugin toPlugin(PluginMetadata metadata) {
        Plugin plugin = new Plugin(metadata.id, metadata.name);
        plugin.setEngine(PluginsConstants.PYTHON);
        plugin.setDescription(metadata.description);
        plugin.setAuthor(metadata.author);
        plugin.setVersion(metadata.version);
        plugin.setAppVersion(metadata.appVersion);
        plugin.setSdkVersion(metadata.sdkVersion);
        List<String> requirements = new ArrayList<>();
        if (!metadata.requirements.isEmpty()) {
            for (String item : metadata.requirements.split(",")) {
                String value = item.trim();
                if (!value.isEmpty()) requirements.add(value);
            }
        }
        plugin.setRequirements(requirements);
        return plugin;
    }

    private Plugin requirePlugin(String id) {
        Plugin plugin = PluginsController.getInstance().plugins.get(id);
        if (plugin == null) throw new IllegalArgumentException("Plugin is not installed: " + id);
        if (!PluginsConstants.PYTHON.equals(plugin.getEngine())) {
            throw new IllegalArgumentException("Plugin does not belong to the Python engine: " + id);
        }
        return plugin;
    }

    private File installedPluginFile(String id) throws IOException {
        requireValidPluginId(id);
        File directory = runtime.getPluginsDirectory().getCanonicalFile();
        File file = new File(directory, id + ".py").getCanonicalFile();
        if (!directory.equals(file.getParentFile())) {
            throw new SecurityException("Plugin path escaped the private plugin directory");
        }
        return file;
    }

    private static void requireValidPluginId(String id) {
        if (!isValidPluginId(id)) throw new IllegalArgumentException("Invalid plugin ID: " + id);
    }

    private static boolean isValidPluginId(String id) {
        return id != null && id.matches(PLUGIN_ID_PATTERN);
    }

    private void progress(PipController.InstallerDelegate delegate, String text) {
        if (delegate != null) {
            try { delegate.onProgress(text); } catch (Throwable ignored) { }
        }
    }

    private static void ensureNotCancelled(PipController.InstallerDelegate delegate) {
        if (delegate != null && delegate.isCancelled()) {
            throw new java.util.concurrent.CancellationException("Plugin installation was cancelled");
        }
    }

    private void postResult(Utilities.Callback<String> callback, String error) {
        if (callback == null) return;
        mainHandler.post(() -> {
            try { callback.run(error); }
            catch (Throwable failure) { AppUtils.log("Plugin callback failed", failure); }
        });
    }

    private void postCallback(Runnable callback) {
        if (callback == null) return;
        mainHandler.post(() -> {
            try { callback.run(); }
            catch (Throwable failure) { AppUtils.log("Plugin lifecycle callback failed", failure); }
        });
    }

    private static String pyString(PyObject value) {
        return value == null ? null : value.toString();
    }

    private static String describe(Throwable error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty()
                ? error.getClass().getSimpleName() : message;
    }

    private static void copyFile(
            File source, File destination, PipController.InstallerDelegate delegate) throws IOException {
        try (FileInputStream input = new FileInputStream(source);
             FileOutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[16384];
            int count;
            while ((count = input.read(buffer)) != -1) {
                ensureNotCancelled(delegate);
                output.write(buffer, 0, count);
            }
            output.getFD().sync();
        }
    }
}

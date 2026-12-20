package com.opexless.pluginprobe;

import android.content.Context;

import com.exteragram.messenger.ExteraServices;
import com.exteragram.messenger.plugins.Plugin;
import com.exteragram.messenger.plugins.PluginsConstants;
import com.exteragram.messenger.plugins.PluginsController;
import com.exteragram.messenger.plugins.PythonPluginsEngineAdapter;
import com.exteragram.messenger.plugins.models.SettingItem;
import com.exteragram.messenger.plugins.models.SwitchSetting;
import com.opexless.plugins.runtime.PluginRuntimeState;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Disposable-probe execution of the same ExteraServices startup sequence
 * intended for the real Opex ApplicationLoader integration point.
 *
 * The probe APK contains test-only Telegram class shims. It verifies startup
 * ordering and SDK lifecycle, but does not replace the required production DEX.
 */
public final class RealSdkStartupProbe {
    private static final String ELYX_ENGINE_ID = "elyx-py";
    private static final String PYTHON_ENGINE_ID = "python";
    private static final String LIFECYCLE_PLUGIN_ID = "opexless_lifecycle_probe";
    private static final String TAG = "OPEXLESS_PLUGIN_PROBE";

    private RealSdkStartupProbe() {}

    public static void verify(Context suppliedContext) throws Exception {
        Context context = suppliedContext.getApplicationContext();
        ApplicationLoader.applicationContext = context;

        CountDownLatch started = new CountDownLatch(1);
        AtomicReference<String> startError = new AtomicReference<>();
        ExteraServices.startServices(context, error -> {
            startError.set(error);
            started.countDown();
        });

        if (!started.await(30, TimeUnit.SECONDS)) {
            throw new AssertionError("ExteraServices startup timed out");
        }
        if (startError.get() != null) {
            throw new AssertionError("ExteraServices startup failed: " + startError.get());
        }

        PluginsController controller = PluginsController.getInstance();
        if (!controller.isInitialized() || controller.isInitializing()) {
            throw new AssertionError("PluginsController did not reach initialized state");
        }
        if (!controller.getEngineInitializationErrors().isEmpty()) {
            throw new AssertionError("Engine initialization errors: "
                    + controller.getEngineInitializationErrors());
        }

        PythonPluginsEngineAdapter pythonEngine = ExteraServices.getPythonEngine();
        if (pythonEngine == null || !pythonEngine.isEngineAvailable()) {
            throw new AssertionError("Python engine adapter is not ready");
        }
        if (!PYTHON_ENGINE_ID.equals(PluginsController.getEngines().containsKey(PYTHON_ENGINE_ID)
                ? PYTHON_ENGINE_ID : null)) {
            throw new AssertionError("Python engine was not registered before SDK startup");
        }
        if (!PluginsController.getEngines().containsKey(ELYX_ENGINE_ID)) {
            throw new AssertionError("Real ElyxEngine did not register during SDK __start__()");
        }
        if (!"1.4.6.5".equals(pythonEngine.getRuntime().getSdkVersion())) {
            throw new AssertionError("Unexpected running SDK version: "
                    + pythonEngine.getRuntime().getSdkVersion());
        }

        verifyPythonPluginLifecycle(context, controller, pythonEngine);

        CountDownLatch stopped = new CountDownLatch(1);
        AtomicReference<String> stopError = new AtomicReference<>();
        ExteraServices.stopServices(error -> {
            stopError.set(error);
            stopped.countDown();
        });
        if (!stopped.await(30, TimeUnit.SECONDS)) {
            throw new AssertionError("ExteraServices shutdown timed out");
        }
        if (stopError.get() != null) {
            throw new AssertionError("ExteraServices shutdown failed: " + stopError.get());
        }
        if (controller.isInitialized() || controller.isInitializing()) {
            throw new AssertionError("PluginsController remained initialized after shutdown");
        }
        if (controller.getEngines().containsKey(ELYX_ENGINE_ID)) {
            throw new AssertionError("ElyxEngine registration leaked after SDK __stop__()");
        }
        if (controller.getEngines().containsKey(PYTHON_ENGINE_ID)) {
            throw new AssertionError("Python engine registration leaked after shutdown");
        }
        if (pythonEngine.getRuntime().getState() != PluginRuntimeState.STOPPED) {
            throw new AssertionError("Python runtime did not reach STOPPED after __stop__()");
        }
        LogMarker.emit("SDK_START_STOP=PASS");
        verifyRepeatedStartStop(context, controller, pythonEngine);
    }

    private static void verifyRepeatedStartStop(
            Context context,
            PluginsController controller,
            PythonPluginsEngineAdapter previousEngine
    ) throws Exception {
        CountDownLatch restarted = new CountDownLatch(1);
        AtomicReference<String> restartError = new AtomicReference<>();
        ExteraServices.startServices(context, error -> {
            restartError.set(error);
            restarted.countDown();
        });
        if (!restarted.await(30, TimeUnit.SECONDS)) {
            throw new AssertionError("Second ExteraServices startup timed out");
        }
        if (restartError.get() != null) {
            throw new AssertionError("Second ExteraServices startup failed: " + restartError.get());
        }
        PythonPluginsEngineAdapter currentEngine = ExteraServices.getPythonEngine();
        if (currentEngine == null || currentEngine == previousEngine
                || !currentEngine.isEngineAvailable()) {
            throw new AssertionError("Second startup did not create a fresh Python engine adapter");
        }
        if (!controller.isInitialized() || controller.isInitializing()
                || !controller.getEngineInitializationErrors().isEmpty()
                || !PluginsController.getEngines().containsKey(PYTHON_ENGINE_ID)
                || !PluginsController.getEngines().containsKey(ELYX_ENGINE_ID)) {
            throw new AssertionError("Second startup did not restore both SDK engines");
        }
        if (!"1.4.6.5".equals(currentEngine.getRuntime().getSdkVersion())) {
            throw new AssertionError("Second startup loaded an unexpected SDK version");
        }
        Plugin restored = controller.plugins.get(LIFECYCLE_PLUGIN_ID);
        if (restored == null || !restored.isEnabled()
                || !controller.isPluginActive(LIFECYCLE_PLUGIN_ID)
                || controller.getHookCount(LIFECYCLE_PLUGIN_ID) != 2) {
            throw new AssertionError("Enabled Python plugin was not rediscovered after SDK restart");
        }
        if (intSetting(currentEngine, "load_count") != 3
                || intSetting(currentEngine, "unload_count") != 2) {
            throw new AssertionError("Plugin lifecycle counters did not persist across SDK restart");
        }
        Object restoredMarker = currentEngine.getPluginSetting(
                LIFECYCLE_PLUGIN_ID, "host_cache_marker", "missing");
        if (!"must_not_survive_delete".equals(restoredMarker)) {
            throw new AssertionError("Plugin setting did not persist across SDK restart: " + restoredMarker);
        }

        awaitPluginOperation("post-restart disable", callback ->
                currentEngine.setPluginEnabled(LIFECYCLE_PLUGIN_ID, false, callback));
        if (restored.isEnabled() || controller.isPluginActive(LIFECYCLE_PLUGIN_ID)
                || controller.getHookCount(LIFECYCLE_PLUGIN_ID) != 0
                || intSetting(currentEngine, "unload_count") != 3) {
            throw new AssertionError("Post-restart disable did not clean plugin state");
        }
        awaitPluginOperation("post-restart delete", callback ->
                currentEngine.deletePlugin(LIFECYCLE_PLUGIN_ID, callback));
        String installedPath = currentEngine.getPluginPath(LIFECYCLE_PLUGIN_ID);
        File installed = installedPath == null ? null : new File(installedPath);
        if (installed == null || installed.exists()
                || controller.plugins.containsKey(LIFECYCLE_PLUGIN_ID)
                || controller.isPluginActive(LIFECYCLE_PLUGIN_ID)
                || controller.getHookCount(LIFECYCLE_PLUGIN_ID) != 0) {
            throw new AssertionError("Delete left an installed file, descriptor or hook behind");
        }
        Object staleSetting = controller.getPluginSetting(
                LIFECYCLE_PLUGIN_ID, "host_cache_marker", "fallback");
        if (!"fallback".equals(staleSetting)) {
            throw new AssertionError("Deleted plugin settings cache was not cleared: " + staleSetting);
        }
        if (controller.hasPluginSettings(LIFECYCLE_PLUGIN_ID)) {
            throw new AssertionError("Deleted plugin still has rendered settings cached");
        }
        LogMarker.emit("PLUGIN_LIFECYCLE=PASS");

        CountDownLatch stopped = new CountDownLatch(1);
        AtomicReference<String> stopError = new AtomicReference<>();
        ExteraServices.stopServices(error -> {
            stopError.set(error);
            stopped.countDown();
        });
        if (!stopped.await(30, TimeUnit.SECONDS)) {
            throw new AssertionError("Second ExteraServices shutdown timed out");
        }
        if (stopError.get() != null) {
            throw new AssertionError("Second ExteraServices shutdown failed: " + stopError.get());
        }
        if (controller.isInitialized() || controller.isInitializing()
                || PluginsController.getEngines().containsKey(PYTHON_ENGINE_ID)
                || PluginsController.getEngines().containsKey(ELYX_ENGINE_ID)
                || currentEngine.getRuntime().getState() != PluginRuntimeState.STOPPED) {
            throw new AssertionError("Second shutdown left engine registrations or runtime state behind");
        }
        LogMarker.emit("SDK_RESTART_START_STOP=PASS");
    }

    private static void verifyPythonPluginLifecycle(
            Context context,
            PluginsController controller,
            PythonPluginsEngineAdapter pythonEngine
    ) throws Exception {
        File source = new File(context.getCacheDir(), "plugin-lifecycle-probe.plugin");
        try (InputStream input = context.getAssets().open("plugin-lifecycle-probe.plugin");
             FileOutputStream output = new FileOutputStream(source, false)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            output.flush();
            output.getFD().sync();
        }

        awaitPluginOperation("install", callback ->
                pythonEngine.loadPluginFromFile(source.getAbsolutePath(), null, callback, null));

        String installedPath = pythonEngine.getPluginPath(LIFECYCLE_PLUGIN_ID);
        File installed = installedPath == null ? null : new File(installedPath);
        if (installed == null || !installed.isFile()) {
            throw new AssertionError("Installed Python plugin source is missing");
        }
        Plugin plugin = controller.plugins.get(LIFECYCLE_PLUGIN_ID);
        if (plugin == null || !PluginsConstants.PYTHON.equals(plugin.getEngine())) {
            throw new AssertionError("Installed Python plugin was not registered");
        }
        if (plugin.isEnabled() || controller.isPluginActive(LIFECYCLE_PLUGIN_ID)) {
            throw new AssertionError("Newly installed plugin must remain disabled");
        }

        awaitPluginOperation("enable", callback ->
                pythonEngine.setPluginEnabled(LIFECYCLE_PLUGIN_ID, true, callback));
        if (!plugin.isEnabled() || !controller.isPluginActive(LIFECYCLE_PLUGIN_ID)) {
            throw new AssertionError("Plugin did not become active after enable");
        }
        if (intSetting(pythonEngine, "load_count") != 1) {
            throw new AssertionError("on_plugin_load was not called exactly once");
        }

        List<SettingItem> settings = pythonEngine.loadPluginSettings(LIFECYCLE_PLUGIN_ID);
        try {
            if (settings.size() != 1 || !(settings.get(0) instanceof SwitchSetting)) {
                throw new AssertionError("Python setting model was not converted to SwitchSetting");
            }
            SwitchSetting setting = (SwitchSetting) settings.get(0);
            if (!"probe_enabled".equals(setting.key) || !setting.defaultValue) {
                throw new AssertionError("Switch setting key/default value was not preserved");
            }
        } finally {
            for (SettingItem item : settings) {
                if (item != null) item.cleanup();
            }
        }

        TLObject original = new TLObject();
        TLObject modified = controller.executePreRequestHook("lifecycle_probe", 0, original);
        if (modified == original || !(modified instanceof TLRPC.TL_error)) {
            throw new AssertionError("MODIFY hook did not replace the request with its returned TLObject");
        }
        TLObject cancelled = controller.executePreRequestHook(
                "lifecycle_cancel", 0, new TLObject());
        if (cancelled != null) {
            throw new AssertionError("CANCEL hook did not cancel the request");
        }
        if (intSetting(pythonEngine, "hook_count") != 2) {
            throw new AssertionError("Pre-request hook callbacks were not both executed");
        }

        controller.executeOnAppEvent(PluginsConstants.APP_RESUME);
        Object lastEvent = pythonEngine.getPluginSetting(
                LIFECYCLE_PLUGIN_ID, "last_event", "");
        if (!PluginsConstants.APP_RESUME.equals(String.valueOf(lastEvent))) {
            throw new AssertionError("App resume event was not delivered to the plugin");
        }

        awaitPluginOperation("disable", callback ->
                pythonEngine.setPluginEnabled(LIFECYCLE_PLUGIN_ID, false, callback));
        if (plugin.isEnabled() || controller.isPluginActive(LIFECYCLE_PLUGIN_ID)
                || controller.getHookCount(LIFECYCLE_PLUGIN_ID) != 0) {
            throw new AssertionError("Disable did not deactivate the plugin and remove its hooks");
        }
        if (intSetting(pythonEngine, "unload_count") != 1) {
            throw new AssertionError("on_plugin_unload was not called on disable");
        }

        awaitPluginOperation("re-enable", callback ->
                pythonEngine.setPluginEnabled(LIFECYCLE_PLUGIN_ID, true, callback));
        if (!plugin.isEnabled() || !controller.isPluginActive(LIFECYCLE_PLUGIN_ID)) {
            throw new AssertionError("Plugin did not become active after re-enable");
        }
        if (intSetting(pythonEngine, "load_count") != 2
                || intSetting(pythonEngine, "unload_count") != 1
                || controller.getHookCount(LIFECYCLE_PLUGIN_ID) != 2) {
            throw new AssertionError("Re-enable did not create a clean second plugin lifecycle");
        }
        // This value must survive a complete SDK stop/start and be removed on delete.
        controller.setPluginSetting(
                LIFECYCLE_PLUGIN_ID, "host_cache_marker", "must_not_survive_delete");
        LogMarker.emit("PYTHON_LIFECYCLE_OPERATIONS=PASS");
    }

    private static int intSetting(PythonPluginsEngineAdapter engine, String key) {
        Object value = engine.getPluginSetting(LIFECYCLE_PLUGIN_ID, key, 0);
        if (!(value instanceof Number)) {
            throw new AssertionError("Plugin setting " + key + " is not numeric: " + value);
        }
        return ((Number) value).intValue();
    }

    private static void awaitPluginOperation(String name, PluginOperation operation) throws Exception {
        CountDownLatch completed = new CountDownLatch(1);
        AtomicReference<String> error = new AtomicReference<>();
        operation.start(value -> {
            error.set(value);
            completed.countDown();
        });
        if (!completed.await(90, TimeUnit.SECONDS)) {
            throw new AssertionError("Plugin " + name + " operation timed out");
        }
        if (error.get() != null) {
            throw new AssertionError("Plugin " + name + " operation failed: " + error.get());
        }
    }

    private interface PluginOperation {
        void start(Utilities.Callback<String> callback);
    }

    private static final class LogMarker {
        private LogMarker() {}
        static void emit(String marker) {
            android.util.Log.i(TAG, marker);
        }
    }
}

package com.exteragram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.chaquo.python.Python;
import com.exteragram.messenger.plugins.PluginsController;
import com.exteragram.messenger.plugins.PluginsConstants;
import com.exteragram.messenger.plugins.PythonPluginsEngineAdapter;
import com.opexless.plugins.runtime.PluginHostBootstrap;
import com.opexless.plugins.runtime.PluginHostContract;

import org.telegram.messenger.Utilities;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Application-facing plugin services entry point.
 *
 * The real app's ApplicationLoader/startup code must call startServices once
 * its Telegram DEX and Application context are ready. The disposable probe
 * calls the same method to verify the SDK/controller lifecycle.
 */
public final class ExteraServices {
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final long ELYX_REGISTRATION_TIMEOUT_MS = 5_000L;

    private static volatile PythonPluginsEngineAdapter pythonEngine;
    private static volatile boolean started;
    private static volatile int startupGeneration;

    private ExteraServices() {}

    public static synchronized void startServices(Context context, Utilities.Callback<String> callback) {
        if (context == null) {
            if (callback != null) callback.run("Application context is required.");
            return;
        }
        if (started && PluginsController.getInstance().isInitialized()) {
            if (callback != null) callback.run(null);
            return;
        }

        Context app = context.getApplicationContext();
        try {
            ExteraConfig.initialize(app);
            ExteraConfig.setPluginsEngine(true);
            PluginsController controller = PluginsController.getInstance();
            controller.configure(app);

            PluginHostBootstrap bootstrap = new PluginHostBootstrap() {
                @Override public HostReport prepare(Context applicationContext, File pluginsDirectory) throws Exception {
                    ExteraConfig.initialize(applicationContext);
                    if (!pluginsDirectory.isDirectory()) {
                        throw new IllegalStateException("Plugin storage directory is unavailable.");
                    }
                    List<String> missing = PluginHostContract.findMissingCapabilities();
                    return new HostReport(missing, new ArrayList<>());
                }

                @Override public Map<String, Object> legacyPreferences() {
                    SharedPreferences prefs = app.getSharedPreferences("plugin_settings", Context.MODE_PRIVATE);
                    return new HashMap<>(prefs.getAll());
                }

                @Override public void onSdkReady(Python python, File pluginsDirectory) {
                    if (python == null || !pluginsDirectory.isDirectory()) {
                        throw new IllegalStateException("Python SDK startup did not complete.");
                    }
                }

                @Override public void shutdown() {
                    // Controller owns hook/settings cleanup; runtime.close() owns SDK __stop__().
                }
            };

            PythonPluginsEngineAdapter adapter = new PythonPluginsEngineAdapter(app, bootstrap);
            pythonEngine = adapter;
            // ElyxEngine resolves this exact entry in its constructor during __start__().
            PluginsController.registerEngine(PluginsConstants.PYTHON, adapter);
            final int generation = ++startupGeneration;
            final long startedAt = SystemClock.elapsedRealtime();
            controller.init(() -> MAIN_HANDLER.post(() ->
                    completeStartupWhenElyxIsRegistered(
                            controller, callback, generation, startedAt
                    )
            ));
        } catch (Throwable error) {
            started = false;
            if (callback != null) callback.run(error.getClass().getName() + ": " + error.getMessage());
        }
    }

    private static void completeStartupWhenElyxIsRegistered(
            PluginsController controller,
            Utilities.Callback<String> callback,
            int generation,
            long startedAt
    ) {
        if (generation != startupGeneration) return;

        Map<String, String> errors = controller.getEngineInitializationErrors();
        if (!errors.isEmpty()) {
            failStartup(controller, callback, generation,
                    "Plugin engine startup failed: " + errors);
            return;
        }

        if (controller.isInitialized()
                && controller.getEngines().containsKey("elyx-py")) {
            started = true;
            if (callback != null) callback.run(null);
            return;
        }

        if (SystemClock.elapsedRealtime() - startedAt >= ELYX_REGISTRATION_TIMEOUT_MS) {
            failStartup(controller, callback, generation,
                    "Elyx engine did not register after Python SDK startup.");
            return;
        }

        // ElyxCore schedules its Java engine registration after PluginsController
        // reaches initialized state. Wait for that asynchronous hand-off rather
        // than reporting a false startup failure from the Python engine callback.
        MAIN_HANDLER.postDelayed(() ->
                completeStartupWhenElyxIsRegistered(controller, callback, generation, startedAt),
                50L
        );
    }

    private static void failStartup(
            PluginsController controller,
            Utilities.Callback<String> callback,
            int generation,
            String message
    ) {
        if (generation != startupGeneration) return;
        PythonPluginsEngineAdapter failedEngine = pythonEngine;
        controller.shutdown(() -> {
            if (generation != startupGeneration) return;
            started = false;
            ExteraConfig.setPluginsEngine(false);
            unregisterPythonEngine(failedEngine);
            if (callback != null) callback.run(message);
        });
    }

    public static void stopServices(Utilities.Callback<String> callback) {
        startupGeneration++;
        started = false;
        PythonPluginsEngineAdapter stoppedEngine = pythonEngine;
        PluginsController.getInstance().shutdown(() -> {
            started = false;
            ExteraConfig.setPluginsEngine(false);
            unregisterPythonEngine(stoppedEngine);
            if (callback != null) callback.run(null);
        });
    }

    /**
     * Remove the Python adapter only after PluginsController has completed its
     * shutdown and the SDK __stop__() hook has run. The identity guard prevents
     * a delayed callback from unregistering a newer adapter after a restart.
     */
    private static void unregisterPythonEngine(PythonPluginsEngineAdapter expected) {
        if (expected == null) return;
        PluginsController.unregisterEngine(PluginsConstants.PYTHON, expected);
        if (pythonEngine == expected) pythonEngine = null;
    }

    public static PythonPluginsEngineAdapter getPythonEngine() {
        return pythonEngine;
    }

    public static boolean isStarted() {
        return started;
    }
}

package com.exteragram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import com.chaquo.python.Python;
import com.exteragram.messenger.plugins.PluginsController;
import com.exteragram.messenger.plugins.PluginsConstants;
import com.exteragram.messenger.plugins.PythonPluginsEngineAdapter;
import com.opexless.plugins.runtime.PluginHostBootstrap;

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
    private static volatile PythonPluginsEngineAdapter pythonEngine;
    private static volatile boolean started;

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
                    String[] required = {
                        "com.exteragram.messenger.plugins.PluginsController",
                        "com.exteragram.messenger.plugins.PluginsController$PluginsEngine",
                        "com.exteragram.messenger.plugins.hooks.PluginsHooks",
                        "com.exteragram.messenger.plugins.models.CustomSetting",
                        "com.exteragram.messenger.plugins.utils.ClassProxy",
                        "com.exteragram.messenger.utils.IntentsController",
                        "de.robv.android.xposed.XposedBridge",
                        "com.android.dx.DexMaker",
                        "org.mvel2.MVEL"
                    };
                    List<String> missing = new ArrayList<>();
                    for (String className : required) {
                        try {
                            Class.forName(className);
                        } catch (Throwable error) {
                            missing.add(className);
                        }
                    }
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
            controller.init(() -> {
                Map<String, String> errors = controller.getEngineInitializationErrors();
                boolean success = controller.isInitialized() && errors.isEmpty()
                        && controller.getEngines().containsKey("elyx-py");
                started = success;
                if (callback != null) callback.run(success ? null : "Plugin engine startup failed: " + errors);
            });
        } catch (Throwable error) {
            started = false;
            if (callback != null) callback.run(error.getClass().getName() + ": " + error.getMessage());
        }
    }

    public static void stopServices(Utilities.Callback<String> callback) {
        PluginsController.getInstance().shutdown(() -> {
            started = false;
            ExteraConfig.setPluginsEngine(false);
            pythonEngine = null;
            if (callback != null) callback.run(null);
        });
    }

    public static PythonPluginsEngineAdapter getPythonEngine() {
        return pythonEngine;
    }

    public static boolean isStarted() {
        return started;
    }
}

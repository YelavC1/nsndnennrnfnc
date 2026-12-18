package com.opexless.pluginprobe;

import android.content.Context;
import android.content.SharedPreferences;

import com.chaquo.python.Python;
import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.plugins.PluginsController;
import com.opexless.plugins.runtime.PluginHostBootstrap;
import com.opexless.plugins.runtime.PythonPluginsEngine;

import org.telegram.messenger.ApplicationLoader;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Disposable-probe-only execution of the real pinned SDK __start__() path.
 * UI classes in this APK are signature shims; they are not production host code.
 */
public final class RealSdkStartupProbe {
    private static final String ELYX_ENGINE_ID = "elyx-py";

    private RealSdkStartupProbe() {}

    public static void verify(Context suppliedContext) throws Exception {
        Context context = suppliedContext.getApplicationContext();
        ApplicationLoader.applicationContext = context;
        PluginsController controller = PluginsController.getInstance();

        PluginHostBootstrap probeHost = new PluginHostBootstrap() {
            @Override
            public HostReport prepare(Context applicationContext, File pluginsDirectory) throws Exception {
                ExteraConfig.initialize(applicationContext);
                controller.configure(applicationContext);
                if (!pluginsDirectory.isDirectory()) {
                    throw new AssertionError("Plugin directory was not prepared");
                }
                Class.forName("com.exteragram.messenger.plugins.PluginsController$PluginsEngine");
                Class.forName("com.exteragram.messenger.plugins.models.CustomSetting");
                Class.forName("com.exteragram.messenger.plugins.ui.PluginsInfoActivity");
                Class.forName("de.robv.android.xposed.XposedBridge");
                Class.forName("com.android.dx.DexMaker");
                Class.forName("org.mvel2.MVEL");

                CountDownLatch initialized = new CountDownLatch(1);
                controller.init(initialized::countDown);
                if (!initialized.await(5, TimeUnit.SECONDS) || !controller.isInitialized()) {
                    throw new IllegalStateException("PluginsController did not reach initialized state");
                }
                return HostReport.ready();
            }

            @Override
            public Map<String, Object> legacyPreferences() {
                SharedPreferences preferences = context.getSharedPreferences(
                        "plugin_settings", Context.MODE_PRIVATE);
                return new HashMap<>(preferences.getAll());
            }

            @Override
            public void onSdkReady(Python python, File pluginsDirectory) {
                if (!controller.isInitialized()) {
                    throw new IllegalStateException("Controller became unavailable during SDK startup");
                }
                if (!pluginsDirectory.isDirectory()) {
                    throw new IllegalStateException("SDK startup removed plugin directory");
                }
            }

            @Override
            public void shutdown() {
                CountDownLatch stopped = new CountDownLatch(1);
                controller.shutdown(stopped::countDown);
                try {
                    if (!stopped.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Controller shutdown callback timed out");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Controller shutdown interrupted", interrupted);
                }
            }
        };

        PythonPluginsEngine engine = new PythonPluginsEngine(context, probeHost);
        try {
            engine.initialize();
            if (!engine.isAvailable()) {
                throw new AssertionError("PythonPluginsEngine did not reach READY");
            }
            if (!"1.4.6.5".equals(engine.getSdkVersion())) {
                throw new AssertionError("Unexpected running SDK version: " + engine.getSdkVersion());
            }

            long deadline = android.os.SystemClock.uptimeMillis() + 8_000L;
            while (!controller.getEngines().containsKey(ELYX_ENGINE_ID)
                    && android.os.SystemClock.uptimeMillis() < deadline) {
                Thread.sleep(25L);
            }
            if (!controller.getEngines().containsKey(ELYX_ENGINE_ID)) {
                throw new AssertionError("Real ElyxEngine did not register after SDK __start__()");
            }
            Object engineProxy = controller.getEngines().get(ELYX_ENGINE_ID);
            if (engineProxy == null) {
                throw new AssertionError("Elyx engine registry contains a null proxy");
            }
        } finally {
            engine.close();
        }

        if (controller.getEngines().containsKey(ELYX_ENGINE_ID)) {
            throw new AssertionError("Elyx engine registration leaked after SDK __stop__()");
        }
    }
}

package com.opexless.pluginprobe;

import android.content.Context;

import com.exteragram.messenger.ExteraServices;
import com.exteragram.messenger.plugins.PluginsController;
import com.exteragram.messenger.plugins.PythonPluginsEngineAdapter;
import com.opexless.plugins.runtime.PluginRuntimeState;

import org.telegram.messenger.ApplicationLoader;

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
    }
}

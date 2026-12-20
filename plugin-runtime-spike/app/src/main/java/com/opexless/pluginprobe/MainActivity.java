package com.opexless.pluginprobe;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

import com.chaquo.python.Python;
import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.plugins.PluginsController;
import com.chaquo.python.android.AndroidPlatform;
import com.opexless.plugins.runtime.PluginHostBootstrap;
import com.opexless.plugins.runtime.PluginRuntimeState;
import com.opexless.plugins.runtime.PythonPluginsEngine;
import com.opexless.plugins.runtime.SdkArchiveInstaller;
import com.opexless.plugins.runtime.PluginHostContract;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MainActivity extends Activity {
    private static final String TAG = "OPEXLESS_PLUGIN_PROBE";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        TextView view = new TextView(this);
        view.setText("Opexless plugin runtime probe is running…");
        view.setTextSize(16);
        view.setPadding(32, 32, 32, 32);
        setContentView(view);

        Thread probeThread = new Thread(() -> {
            String result;
            try {
                ExteraConfig.initialize(getApplicationContext());
                if (!Python.isStarted()) {
                    Python.start(new AndroidPlatform(getApplicationContext()));
                }
                org.telegram.messenger.ApplicationLoader.applicationContext = getApplicationContext();

                // Exercise the production SDK installer and ABI selection.
                SdkArchiveInstaller.InstalledSdk installedSdk = SdkArchiveInstaller.install(
                        getAssets(),
                        Build.SUPPORTED_ABIS,
                        getFilesDir()
                );

                File sdkVersion = copyAsset("plugins_pysdk/v.txt");
                File pluginFile = copyAsset("plugin-source.plugin");
                File elyxArchive = copyAsset("plugin-archive.elyx");

                Python python = Python.getInstance();
                String pythonResult = python.getModule("probe_plugin")
                        .callAttr(
                                "run",
                                installedSdk.directory.getAbsolutePath(),
                                sdkVersion.getAbsolutePath(),
                                pluginFile.getAbsolutePath(),
                                elyxArchive.getAbsolutePath()
                        )
                        .toJava(String.class);

                Class.forName("de.robv.android.xposed.XC_MethodHook");
                Class.forName("de.robv.android.xposed.XposedBridge");
                Class.forName("com.android.dx.TypeId");
                Class.forName("org.mvel2.MVEL");
                Class.forName("com.exteragram.messenger.plugins.hooks.HookFilter");
                Class.forName("com.exteragram.messenger.plugins.xposed.PyMethodHook");
                Class.forName("com.exteragram.messenger.plugins.xposed.PyMethodReplacement");
                verifyPythonHookAdapterContracts();

                verifyProductionHostRegistry();
                HostApiContractProbe.verify(getApplicationContext(), this);
                java.util.List<String> missingHostCapabilities = PluginHostContract.findMissingCapabilities();
                if (!missingHostCapabilities.isEmpty()) {
                    throw new AssertionError("Production host contract is incomplete: " + missingHostCapabilities);
                }
                Log.i(TAG, "PLUGIN_HOST_CONTRACT=PASS");
                verifyHostBootstrapGate();

                // ShadowHook requires native ARM execution. The CI x86_64 AVD
                // exposes ARM through libndk_translation, which is not supported
                // for inline hooks. Do not mistake that AVD limitation for a
                // production engine failure.
                String primaryAbi = Build.SUPPORTED_ABIS.length == 0
                        ? "unknown" : Build.SUPPORTED_ABIS[0];
                String nativeBridge = readNativeBridgeProperty();
                boolean nativeArm64 = "arm64-v8a".equals(primaryAbi)
                        && (nativeBridge.isEmpty() || "0".equals(nativeBridge));
                String nativeHookStatus;
                if (nativeArm64) {
                    // On a native ARM64 device, execute the real SDK start/stop path.
                    RealSdkStartupProbe.verify(getApplicationContext());
                    nativeHookStatus = "NATIVE_HOOK_STARTUP=PASS";
                    Log.i(TAG, nativeHookStatus);
                } else {
                    nativeHookStatus = "NATIVE_HOOK_STARTUP=SKIP_UNSUPPORTED_ABI primary_abi="
                            + primaryAbi + " native_bridge=" + nativeBridge;
                    Log.w(TAG, nativeHookStatus);
                }

                result = "PASS\n" + pythonResult
                        + "\nSDK installer: ABI " + installedSdk.abi
                        + ", version " + installedSdk.version
                        + "\nSDK extraction: production installer passed"
                        + "\nXposed bridge: present"
                        + "\nDexMaker: present"
                        + "\nMVEL: present"
                        + "\nPython hook adapters: production classes and constructors present"
                        + "\nProduction host registry: lifecycle and cleanup passed"
                        + "\nController engine registry lifecycle: PASS"
                        + "\n" + nativeHookStatus;
                Log.i(TAG, "RESULT=PASS " + result.replace('\n', ' '));
            } catch (Throwable error) {
                result = "FAIL\n" + error.getClass().getName() + ": " + error.getMessage();
                Log.e(TAG, "RESULT=FAIL", error);
            }

            final String completedResult = result;
            runOnUiThread(() -> view.setText(completedResult));
        }, "OpexlessPluginRuntimeProbe");
        probeThread.start();
    }


    private void verifyPythonHookAdapterContracts() throws Exception {
        Class<?> hook = Class.forName("com.exteragram.messenger.plugins.xposed.PyMethodHook");
        Class<?> replacement = Class.forName("com.exteragram.messenger.plugins.xposed.PyMethodReplacement");
        Class<?> pyObject = Class.forName("com.chaquo.python.PyObject");
        hook.getConstructor(String.class, pyObject);
        hook.getConstructor(String.class, pyObject, int.class);
        hook.getConstructor(String.class, pyObject, boolean.class, boolean.class);
        hook.getConstructor(String.class, pyObject, int.class, boolean.class, boolean.class);
        replacement.getConstructor(String.class, pyObject);
        replacement.getConstructor(String.class, pyObject, int.class);
        Class.forName("com.exteragram.messenger.plugins.hooks.HookFilter")
                .getConstructor(String.class);
        Log.i(TAG, "PYTHON_HOOK_ADAPTERS=PASS");
    }

    private void verifyProductionHostRegistry() {
        PluginsController controller = PluginsController.getInstance();
        controller.resetForStartup();
        controller.setPluginActive("probe.lifecycle", true);
        if (!controller.isPluginActive("probe.lifecycle")) {
            throw new AssertionError("Installed plugin active state was not retained");
        }
        controller.addEventHook("probe.lifecycle", "messages", false, 10);
        if (controller.getHookCount("probe.lifecycle") != 1) {
            throw new AssertionError("Event hook was not registered");
        }
        controller.cleanupPlugin("probe.lifecycle");
        if (controller.isPluginActive("probe.lifecycle")
                || controller.getHookCount("probe.lifecycle") != 0) {
            throw new AssertionError("Plugin cleanup did not remove active state and hooks");
        }
        Log.i(TAG, "PRODUCTION_HOST_REGISTRY=PASS");
    }

    private void verifyHostBootstrapGate() {
        AtomicBoolean cleanedUp = new AtomicBoolean(false);
        PluginHostBootstrap incompleteHost = new PluginHostBootstrap() {
            @Override
            public HostReport prepare(android.content.Context context, File pluginsDirectory) {
                return new HostReport(
                        Collections.singletonList("com.exteragram.messenger.plugins.PluginsController"),
                        Collections.emptyList()
                );
            }

            @Override
            public Map<String, Object> legacyPreferences() {
                return Collections.emptyMap();
            }

            @Override
            public void onSdkReady(Python python, File pluginsDirectory) {
                throw new AssertionError("onSdkReady must not run for an incomplete host");
            }

            @Override
            public void shutdown() {
                cleanedUp.set(true);
            }
        };

        PythonPluginsEngine engine = new PythonPluginsEngine(this, incompleteHost);
        boolean rejected = false;
        try {
            engine.initialize();
        } catch (IllegalStateException expected) {
            rejected = true;
        }

        if (!rejected || engine.getState() != PluginRuntimeState.FAILED || !cleanedUp.get()) {
            throw new AssertionError("Python engine did not fail closed for an incomplete host");
        }
        engine.close();
        if (engine.getState() != PluginRuntimeState.STOPPED) {
            throw new AssertionError("Python engine did not complete rollback shutdown");
        }
        Log.i(TAG, "HOST_GATE=PASS");
    }

    /**
     * Build.SUPPORTED_ABIS may report ARM first on an x86 emulator which
     * advertises ARM through libndk_translation. ShadowHook cannot safely
     * initialize through that translation layer, so inspect the system
     * native-bridge property before running the native-hook probe.
     */
    private String readNativeBridgeProperty() {
        try {
            Process process = new ProcessBuilder(
                    "/system/bin/getprop",
                    "ro.dalvik.vm.native.bridge"
            ).redirectErrorStream(true).start();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()))) {
                String value = reader.readLine();
                process.waitFor();
                return value == null ? "" : value.trim();
            }
        } catch (Exception error) {
            Log.w(TAG, "Unable to inspect native bridge; native hook probe will be skipped", error);
            return "unknown";
        }
    }

    private File copyAsset(String assetName) throws IOException {
        File output = new File(getFilesDir(), assetName);
        File parent = output.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Unable to create asset destination: " + parent);
        }
        try (InputStream input = getAssets().open(assetName);
             FileOutputStream stream = new FileOutputStream(output)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                stream.write(buffer, 0, count);
            }
            stream.flush();
        }
        return output;
    }
}

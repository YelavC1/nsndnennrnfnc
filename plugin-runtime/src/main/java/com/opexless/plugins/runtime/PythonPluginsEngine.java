package com.opexless.plugins.runtime;

import android.content.Context;
import android.os.Build;

import com.chaquo.python.PyObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import java.io.File;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Opexless Python engine bootstrap skeleton.
 *
 * This class owns Python/SDK initialization and validation. The installed
 * plugin registry, UI and Telegram hook adapters are supplied by the separate
 * production host layer and are not implemented by the dependency probe.
 */
public final class PythonPluginsEngine implements AutoCloseable {
    private final Context applicationContext;
    private final PluginHostBootstrap hostBootstrap;
    private final File pluginsDirectory;

    private PluginRuntimeState state = PluginRuntimeState.NEW;
    private Python python;
    private PyObject basePluginClass;
    private PyObject sdkModule;
    private SdkArchiveInstaller.InstalledSdk installedSdk;

    public PythonPluginsEngine(Context context, PluginHostBootstrap hostBootstrap) {
        if (context == null || hostBootstrap == null) {
            throw new IllegalArgumentException("Context and host bootstrap are required");
        }
        this.applicationContext = context.getApplicationContext();
        this.hostBootstrap = hostBootstrap;
        this.pluginsDirectory = new File(this.applicationContext.getFilesDir(), "plugins");
    }

    public synchronized void initialize() {
        if (state == PluginRuntimeState.READY) {
            return;
        }
        if (state == PluginRuntimeState.STARTING || state == PluginRuntimeState.STOPPING) {
            throw new IllegalStateException("Python engine transition already in progress: " + state);
        }

        state = PluginRuntimeState.STARTING;
        boolean hostPrepared = false;
        try {
            ensureDirectory(pluginsDirectory);

            hostPrepared = true;
            PluginHostBootstrap.HostReport hostReport =
                    hostBootstrap.prepare(applicationContext, pluginsDirectory);
            if (hostReport == null || !hostReport.isReady()) {
                throw new IllegalStateException("Opexless plugin host is incomplete: "
                        + (hostReport == null ? "no host report"
                        : formatMissingCapabilities(hostReport.getMissingCapabilities())));
            }

            installedSdk = SdkArchiveInstaller.install(
                    applicationContext.getAssets(),
                    Build.SUPPORTED_ABIS,
                    applicationContext.getFilesDir()
            );

            if (!Python.isStarted()) {
                Python.start(new AndroidPlatform(applicationContext));
            }
            python = Python.getInstance();

            PyObject sys = python.getModule("sys");
            appendPath(sys, installedSdk.directory.getAbsolutePath());
            appendPath(sys, pluginsDirectory.getAbsolutePath());

            sdkModule = python.getModule("_sdk_version");
            boolean sdkStarted = sdkModule.callAttr("__start__").toBoolean();
            if (!sdkStarted) {
                throw new IllegalStateException(
                        "Pinned ExteraGram SDK __start__ returned false; inspect host log"
                );
            }

            PyObject basePluginModule = python.getModule("base_plugin");
            basePluginClass = basePluginModule.get("BasePlugin");
            if (basePluginClass == null) {
                throw new IllegalStateException("Pinned SDK did not export BasePlugin");
            }

            PyObject settingsModule = python.getModule("plugin_settings");
            Map<String, Object> preferences = hostBootstrap.legacyPreferences();
            settingsModule.callAttr(
                    "init",
                    pluginsDirectory.getAbsolutePath(),
                    preferences == null ? Collections.emptyMap() : preferences
            );

            hostBootstrap.onSdkReady(python, pluginsDirectory);
            state = PluginRuntimeState.READY;
        } catch (Throwable error) {
            rollbackInitialization(hostPrepared);
            state = PluginRuntimeState.FAILED;
            throw new IllegalStateException("Opexless Python plugin engine initialization failed", error);
        }
    }

    /** Parse a .plugin file using the exact metadata parser from the pinned SDK. */
    public synchronized PluginMetadata validatePlugin(File pluginFile) {
        requireReady();
        String fileName = pluginFile == null ? "" : pluginFile.getName().toLowerCase(java.util.Locale.ROOT);
        if (pluginFile == null || !pluginFile.isFile()
                || !(fileName.endsWith(".plugin") || fileName.endsWith(".py"))) {
            throw new IllegalArgumentException("A regular .plugin or installed .py file is required");
        }

        PyObject parser = python.getModule("extera_utils.metadata_parser");
        PyObject metadataObject = parser.callAttr("get_metadata", pluginFile.getAbsolutePath());
        @SuppressWarnings("unchecked")
        Map<Object, Object> metadata = (Map<Object, Object>) metadataObject.toJava(Map.class);
        if (metadata == null) {
            throw new IllegalArgumentException("SDK metadata parser returned no metadata");
        }

        return new PluginMetadata(
                stringValue(metadata, "id"),
                stringValue(metadata, "name"),
                stringValue(metadata, "description"),
                stringValue(metadata, "author"),
                stringValue(metadata, "version"),
                stringValue(metadata, "app_version"),
                stringValue(metadata, "sdk_version"),
                stringValue(metadata, "requirements")
        );
    }

    public synchronized boolean isAvailable() {
        return state == PluginRuntimeState.READY && python != null && basePluginClass != null;
    }

    public synchronized PluginRuntimeState getState() {
        return state;
    }

    public synchronized String getSdkVersion() {
        if (sdkModule == null) {
            return null;
        }
        PyObject value = sdkModule.get("__version__");
        return value == null ? null : value.toJava(String.class);
    }

    public synchronized String getSelectedAbi() {
        return installedSdk == null ? null : installedSdk.abi;
    }

    /** Return the live interpreter only while the runtime is fully initialized. */
    public synchronized Python getPythonInstance() {
        requireReady();
        return python;
    }

    /** Return the pinned SDK BasePlugin class only while the runtime is ready. */
    public synchronized PyObject getBasePluginClass() {
        requireReady();
        return basePluginClass;
    }

    public File getPluginsDirectory() {
        return pluginsDirectory;
    }

    @Override
    public synchronized void close() {
        if (state == PluginRuntimeState.STOPPED || state == PluginRuntimeState.NEW) {
            state = PluginRuntimeState.STOPPED;
            return;
        }
        if (state == PluginRuntimeState.STOPPING) {
            return;
        }

        state = PluginRuntimeState.STOPPING;
        try {
            if (sdkModule != null) {
                try {
                    sdkModule.callAttr("__stop__");
                } catch (Throwable ignored) {
                    // Host cleanup must still run if an individual SDK hook fails.
                }
            }
            if (python != null && installedSdk != null) {
                removePath(python.getModule("sys"), installedSdk.directory.getAbsolutePath());
                removePath(python.getModule("sys"), pluginsDirectory.getAbsolutePath());
            }
        } finally {
            try {
                hostBootstrap.shutdown();
            } finally {
                basePluginClass = null;
                sdkModule = null;
                installedSdk = null;
                python = null;
                state = PluginRuntimeState.STOPPED;
            }
        }
    }

    private void rollbackInitialization(boolean hostPrepared) {
        try {
            if (sdkModule != null) {
                sdkModule.callAttr("__stop__");
            }
        } catch (Throwable ignored) {
        }
        try {
            if (python != null && installedSdk != null) {
                removePath(python.getModule("sys"), installedSdk.directory.getAbsolutePath());
                removePath(python.getModule("sys"), pluginsDirectory.getAbsolutePath());
            }
        } catch (Throwable ignored) {
        }
        if (hostPrepared) {
            try {
                hostBootstrap.shutdown();
            } catch (Throwable ignored) {
            }
        }
        basePluginClass = null;
        sdkModule = null;
        installedSdk = null;
        python = null;
    }

    private void requireReady() {
        if (!isAvailable()) {
            throw new IllegalStateException("Python plugin engine is not ready: " + state);
        }
    }

    private static void appendPath(PyObject sys, String path) {
        PyObject list = sys.get("path");
        if (list != null && !list.callAttr("__contains__", path).toBoolean()) {
            list.callAttr("append", path);
        }
    }

    private static void removePath(PyObject sys, String path) {
        PyObject list = sys.get("path");
        if (list != null && list.callAttr("__contains__", path).toBoolean()) {
            list.callAttr("remove", path);
        }
    }

    private static String formatMissingCapabilities(java.util.List<String> values) {
        if (values == null || values.isEmpty()) {
            return "unknown host capability";
        }
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (builder.length() > 0) {
                builder.append(", ");
            }
            builder.append(value);
        }
        return builder.toString();
    }

    private static String stringValue(Map<Object, Object> metadata, String key) {
        Object value = metadata.get(key);
        return value == null ? "" : value.toString();
    }

    private static void ensureDirectory(File directory) {
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IllegalStateException("Unable to create plugin directory: " + directory);
        }
    }
}

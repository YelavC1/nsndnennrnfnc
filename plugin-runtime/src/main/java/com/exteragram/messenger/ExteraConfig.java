package com.exteragram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Narrow Opexless implementation of the ExteraGram plugin configuration
 * properties consumed by the pinned Python SDK.
 *
 * This deliberately does not import or copy ExteraGram's app-wide settings
 * system. The plugin runtime owns only its own namespaced preferences.
 */
public final class ExteraConfig {
    private static final String PREFERENCES = "opexless_plugin_runtime";
    private static volatile SharedPreferences preferences;
    private static volatile Context applicationContext;

    public static volatile boolean pluginsEngine;
    public static volatile boolean pluginsDevMode;
    public static volatile boolean pluginsSafeMode;
    public static volatile boolean pluginsCompactView;
    public static volatile boolean pluginsPySdkAutoUpdate;
    public static volatile boolean pluginsPySdkBetaVersions;
    public static volatile boolean pluginsDisableArtOpts;
    public static volatile boolean pluginsUnknownSources;
    public static volatile boolean pluginsStaticAnalysis = true;
    public static volatile Set<String> pinnedPlugins = Collections.emptySet();

    private ExteraConfig() {
    }

    public static synchronized void initialize(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("context must not be null");
        }
        applicationContext = context.getApplicationContext();
        SharedPreferences prefs = applicationContext
                .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        preferences = prefs;

        pluginsEngine = prefs.getBoolean("pluginsEngine", false);
        pluginsDevMode = prefs.getBoolean("pluginsDevMode", false);
        pluginsSafeMode = prefs.getBoolean("pluginsSafeMode", false);
        pluginsCompactView = prefs.getBoolean("pluginsCompactView", false);
        pluginsPySdkAutoUpdate = prefs.getBoolean("pluginsPySdkAutoUpdate", false);
        pluginsPySdkBetaVersions = prefs.getBoolean("pluginsPySdkBetaVersions", false);
        pluginsDisableArtOpts = prefs.getBoolean("pluginsDisableArtOpts", false);
        pluginsUnknownSources = prefs.getBoolean("pluginsUnknownSources", false);
        pluginsStaticAnalysis = prefs.getBoolean("pluginsStaticAnalysis", true);

        Set<String> pinned = prefs.getStringSet("pinnedPlugins", Collections.emptySet());
        pinnedPlugins = pinned == null
                ? Collections.emptySet()
                : Collections.unmodifiableSet(new HashSet<>(pinned));
    }

    public static synchronized void reload() {
        Context context = applicationContext;
        if (context == null) {
            throw new IllegalStateException("ExteraConfig has not been initialized");
        }
        initialize(context);
    }

    public static void setPluginsEngine(boolean enabled) {
        pluginsEngine = enabled;
        persistBoolean("pluginsEngine", enabled);
    }

    public static void setPluginsDevMode(boolean enabled) {
        pluginsDevMode = enabled;
        persistBoolean("pluginsDevMode", enabled);
    }

    public static void setPluginsSafeMode(boolean enabled) {
        pluginsSafeMode = enabled;
        persistBoolean("pluginsSafeMode", enabled);
    }

    public static void setPluginsUnknownSources(boolean enabled) {
        pluginsUnknownSources = enabled;
        persistBoolean("pluginsUnknownSources", enabled);
    }

    public static void setPluginsStaticAnalysis(boolean enabled) {
        pluginsStaticAnalysis = enabled;
        persistBoolean("pluginsStaticAnalysis", enabled);
    }

    public static void setPinnedPlugins(Set<String> pluginIds) {
        Set<String> copy = pluginIds == null
                ? Collections.emptySet()
                : Collections.unmodifiableSet(new HashSet<>(pluginIds));
        pinnedPlugins = copy;
        SharedPreferences prefs = preferences;
        if (prefs != null) {
            prefs.edit().putStringSet("pinnedPlugins", new HashSet<>(copy)).apply();
        }
    }

    private static void persistBoolean(String key, boolean value) {
        SharedPreferences prefs = preferences;
        if (prefs != null) {
            prefs.edit().putBoolean(key, value).apply();
        }
    }
}

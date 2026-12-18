package com.opexless.plugins.runtime;

import android.content.Context;

import com.chaquo.python.Python;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Boundary between the standalone Python runtime and the real Opexless host.
 *
 * The implementation is supplied by the production compatibility layer. It
 * must bind the plugin-facing com.exteragram.messenger.* API to real Opexless
 * controllers and Telegram DEX classes. Probe stubs must never implement this
 * interface in a release build.
 */
public interface PluginHostBootstrap {
    /**
     * Prepare the host API before _sdk_version.__start__ registers Xposed hooks
     * and initializes Elyx. Return every missing required capability.
     */
    HostReport prepare(Context applicationContext, File pluginsDirectory) throws Exception;

    /** Snapshot of the legacy SharedPreferences map used by plugin_settings.init. */
    Map<String, Object> legacyPreferences();

    /** Called only after the SDK bootstrap and BasePlugin import both succeed. */
    default void onSdkReady(Python python, File pluginsDirectory) throws Exception {}

    /** Remove host registrations owned by the plugin runtime. Must be idempotent. */
    void shutdown();

    final class HostReport {
        private final List<String> missingCapabilities;
        private final List<String> warnings;

        public HostReport(List<String> missingCapabilities, List<String> warnings) {
            this.missingCapabilities = immutableCopy(missingCapabilities);
            this.warnings = immutableCopy(warnings);
        }

        public boolean isReady() {
            return missingCapabilities.isEmpty();
        }

        public List<String> getMissingCapabilities() {
            return missingCapabilities;
        }

        public List<String> getWarnings() {
            return warnings;
        }

        public static HostReport ready() {
            return new HostReport(Collections.emptyList(), Collections.emptyList());
        }

        private static List<String> immutableCopy(List<String> values) {
            if (values == null || values.isEmpty()) {
                return Collections.emptyList();
            }
            return Collections.unmodifiableList(new ArrayList<>(values));
        }
    }
}

package com.exteragram.messenger.plugins.ui.components;

import android.graphics.drawable.Drawable;

import java.util.List;

/**
 * Data contract for the install confirmation UI.
 * The visual confirmation component is ported separately.
 */
public final class InstallPluginBottomSheet {
    private InstallPluginBottomSheet() {}

    public static final class PluginInstallParams {
        public final String filePath;
        public final boolean trusted;

        // Mutable fields set by Elyx InstallAlert before presenting the sheet.
        public Drawable iconDrawable;
        public List<RequiredPluginInfo> requiredPlugins;
        public List<String> bundledPackages;
        public String blockedTitle;
        public String blockedSubtitle;

        public PluginInstallParams(String filePath) {
            this(filePath, false);
        }

        public PluginInstallParams(String filePath, boolean ignoredTrusted) {
            if (filePath == null || filePath.trim().isEmpty()) {
                throw new IllegalArgumentException("Plugin file path must not be empty");
            }
            this.filePath = filePath;
            // Trust is derived from a verified message source in the upstream API.
            // A caller-supplied boolean must never make a local file trusted.
            this.trusted = false;
        }
    }
}

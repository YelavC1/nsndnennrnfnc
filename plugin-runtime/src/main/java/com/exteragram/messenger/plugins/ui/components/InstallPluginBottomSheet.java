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

        public PluginInstallParams(String filePath, boolean trusted) {
            if (filePath == null || filePath.trim().isEmpty()) {
                throw new IllegalArgumentException("Plugin file path must not be empty");
            }
            this.filePath = filePath;
            this.trusted = trusted;
        }
    }
}

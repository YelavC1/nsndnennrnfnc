package com.exteragram.messenger.plugins.ui.components;

/** Data contract for the not-yet-integrated install confirmation UI. */
public final class InstallPluginBottomSheet {
    private InstallPluginBottomSheet() {}

    public static final class PluginInstallParams {
        public final String filePath;
        public final boolean trusted;
        public PluginInstallParams(String filePath, boolean trusted) {
            this.filePath = filePath;
            this.trusted = trusted;
        }
    }
}

package com.exteragram.messenger.plugins.pip;

/**
 * Dependency-installer API boundary. Dependency installation remains disabled
 * until its resolver, trust flow and per-plugin wheel ownership are integrated.
 */
public final class PipController {
    public static final PipController INSTANCE = new PipController();
    private PipController() {}

    public interface InstallerDelegate {
        void onProgress(String text);
        boolean isCancelled();
    }

    public void uninstallDependencies(String pluginId) {
        throw new UnsupportedOperationException("Plugin dependency management is not integrated");
    }
}

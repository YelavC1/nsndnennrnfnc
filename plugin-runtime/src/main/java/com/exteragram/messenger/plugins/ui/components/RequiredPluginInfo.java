package com.exteragram.messenger.plugins.ui.components;

/**
 * Minimal JVM data contract consumed by the pinned Elyx SDK's install analyzer.
 * The actual install/requirements UI is implemented separately.
 */
public final class RequiredPluginInfo {
    public static final int STATE_SATISFIED = 0;
    public static final int STATE_MISSING = 1;
    public static final int STATE_DISABLED = 2;
    public static final int STATE_OUTDATED = 3;

    public final String id;
    public String requiredVersion;
    public String downloadUrl;
    public String name;
    public String currentVersion;
    public int state;

    public RequiredPluginInfo(String id) {
        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException("Required plugin id must not be empty");
        }
        this.id = id;
        this.name = id;
        this.state = STATE_MISSING;
    }

    public boolean isSatisfied() {
        return state == STATE_SATISFIED;
    }

    /**
     * JavaBean accessor so Chaquopy exposes this as the Python property
     * `info.isSatisfied`, matching the Kotlin property used by Elyx.
     */
    public boolean getIsSatisfied() {
        return isSatisfied();
    }
}

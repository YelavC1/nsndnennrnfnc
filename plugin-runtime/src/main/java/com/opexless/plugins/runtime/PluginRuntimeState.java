package com.opexless.plugins.runtime;

/** Lifecycle state for the isolated Opexless Python plugin engine. */
public enum PluginRuntimeState {
    NEW,
    STARTING,
    READY,
    FAILED,
    STOPPING,
    STOPPED
}

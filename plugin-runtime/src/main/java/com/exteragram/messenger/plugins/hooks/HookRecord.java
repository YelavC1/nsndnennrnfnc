package com.exteragram.messenger.plugins.hooks;

/** A host-owned hook registration which can be removed exactly once. */
public interface HookRecord {
    void cleanup();
    boolean matches(Object criteria);
}

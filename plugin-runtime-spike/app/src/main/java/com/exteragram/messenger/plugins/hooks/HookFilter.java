package com.exteragram.messenger.plugins.hooks;

/** Test-only HookFilter bridge used by SDK import smoke tests. */
public final class HookFilter {
    private final String type;
    public HookFilter(String type) { this.type = type; }
    public String getType() { return type; }
}

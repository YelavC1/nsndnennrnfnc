package com.exteragram.messenger.plugins;

import java.util.ArrayList;
import java.util.List;

/** Shared plugin descriptor for the Python and Elyx engines. */
public final class Plugin {
    private final String id;
    private final String name;
    private String engine;
    private String description = "No description provided";
    private String author = "Unknown author";
    private String version = "1.0";
    private String appVersion;
    private String sdkVersion = "1.4.6.5";
    private String pack;
    private int index = -1;
    private boolean enabled;
    private Throwable error;
    private boolean notResponding;
    private List<String> requirements = new ArrayList<>();
    public transient PluginsController.PluginsEngine cachedEngine;

    public Plugin(String id, String name) {
        if (id == null || id.trim().isEmpty()) throw new IllegalArgumentException("Plugin id is required");
        this.id = id;
        this.name = name == null ? id : name;
    }
    public String getId() { return id; }
    public String getName() { return name; }
    public String getEngine() { return engine; }
    public void setEngine(String value) { engine = value; }
    public String getDescription() { return description; }
    public void setDescription(String value) { description = value; }
    public String getAuthor() { return author; }
    public void setAuthor(String value) { author = value; }
    public String getVersion() { return version; }
    public void setVersion(String value) { version = value; }
    public String getAppVersion() { return appVersion; }
    public void setAppVersion(String value) { appVersion = value; }
    public String getSdkVersion() { return sdkVersion; }
    public void setSdkVersion(String value) { sdkVersion = value; }
    public List<String> getRequirements() { return requirements; }
    public void setRequirements(List<String> value) { requirements = value; }
    public boolean isEnabled() { return error == null && enabled; }
    public void setEnabled(boolean value) { enabled = value && error == null; }
    public Throwable getError() { return error; }
    public void setError(Throwable value) { error = value; if (value != null) enabled = false; }
    public boolean hasError() { return error != null; }
    public boolean isNotResponding() { return notResponding; }
    public void setNotResponding(boolean value) { notResponding = value; }
    public String getIcon() { return pack == null || index < 0 ? null : pack + "/" + index; }
    public void setIcon(String value) {
        if (value == null || !value.matches("^[a-zA-Z][a-zA-Z0-9_]*/\\d+$")) return;
        int split = value.lastIndexOf('/');
        pack = value.substring(0, split);
        try { index = Integer.parseInt(value.substring(split + 1)); }
        catch (NumberFormatException ignored) { pack = null; index = -1; }
    }
    public String getPack() { return pack; }
    public int getIndex() { return index; }
    @Override public boolean equals(Object other) {
        return other instanceof Plugin && id.equals(((Plugin) other).id);
    }
    @Override public int hashCode() { return id.hashCode(); }
}

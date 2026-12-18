package com.opexless.plugins.runtime;

/** Normalized metadata returned by the pinned ExteraGram SDK parser. */
public final class PluginMetadata {
    public final String id;
    public final String name;
    public final String description;
    public final String author;
    public final String version;
    public final String appVersion;
    public final String sdkVersion;
    public final String requirements;

    public PluginMetadata(
            String id,
            String name,
            String description,
            String author,
            String version,
            String appVersion,
            String sdkVersion,
            String requirements
    ) {
        this.id = required("id", id);
        this.name = required("name", name);
        this.description = nullToEmpty(description);
        this.author = nullToEmpty(author);
        this.version = nullToEmpty(version);
        this.appVersion = nullToEmpty(appVersion);
        this.sdkVersion = nullToEmpty(sdkVersion);
        this.requirements = nullToEmpty(requirements);
    }

    private static String required(String key, String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Plugin metadata is missing " + key);
        }
        return value.trim();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}

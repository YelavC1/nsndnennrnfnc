package com.exteragram.messenger.plugins;

import com.exteragram.hook.HookHandle;
import com.exteragram.messenger.plugins.hooks.HookRecord;
import com.chaquo.python.PyObject;
import de.robv.android.xposed.XC_MethodHook;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Opexless host facade required by the pinned ExteraGram Python SDK.
 *
 * This first production slice deliberately owns only installed-plugin state,
 * hook registration/cleanup and settings snapshots. It does not expose a
 * public repository/catalog and does not claim that plugin loading is ready.
 */
public final class PluginsController {
    private static final PluginsController INSTANCE = new PluginsController();

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<HookRecord>> hooks =
            new ConcurrentHashMap<>();
    private final Set<String> activePlugins = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, Object>> settings =
            new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, Map<?, ?>>> menuItems =
            new ConcurrentHashMap<>();
    private final AtomicBoolean stopping = new AtomicBoolean(false);

    private PluginsController() {}

    public static PluginsController getInstance() {
        return INSTANCE;
    }

    /** Called by the host only after Python and the SDK have initialized. */
    public void setPluginActive(String pluginId, boolean active) {
        if (pluginId == null || pluginId.isEmpty()) return;
        if (active && !stopping.get()) activePlugins.add(pluginId);
        else activePlugins.remove(pluginId);
    }

    public boolean isPluginActive(String pluginId) {
        return pluginId != null && !stopping.get() && activePlugins.contains(pluginId);
    }

    public void addPartialHook(String pluginId, HookHandle handle) {
        if (handle == null) return;
        addHook(pluginId, new PartialRecord(handle));
    }

    public void removePartialHook(String pluginId, HookHandle handle) {
        removeMatching(pluginId, record -> record.matches(handle));
    }

    public void addEventHook(String pluginId, String name, boolean matchSubstring, int priority) {
        if (name == null || name.isEmpty()) return;
        addHook(pluginId, new EventRecord(pluginId, name, matchSubstring, priority));
    }

    public void removeEventHook(String pluginId, String name) {
        removeMatching(pluginId, record -> record instanceof EventRecord
                && ((EventRecord) record).name.equals(name));
    }

    public void addXposedHook(String pluginId, XC_MethodHook.Unhook unhook) {
        if (unhook == null) return;
        addHook(pluginId, new XposedRecord(unhook));
    }

    public void addXposedHooks(String pluginId, ArrayList<XC_MethodHook.Unhook> unhooks) {
        if (unhooks == null) return;
        for (XC_MethodHook.Unhook unhook : unhooks) addXposedHook(pluginId, unhook);
    }

    public void removeXposedHook(String pluginId, XC_MethodHook.Unhook unhook) {
        removeMatching(pluginId, record -> record.matches(unhook));
    }

    public void cleanupPlugin(String pluginId) {
        if (pluginId == null || pluginId.isEmpty()) return;
        activePlugins.remove(pluginId);
        removeHooksByPluginId(pluginId);
        settings.remove(pluginId);
        menuItems.remove(pluginId);
    }

    public void removeHooksByPluginId(String pluginId) {
        if (pluginId == null || pluginId.isEmpty()) return;
        List<HookRecord> records = hooks.remove(pluginId);
        if (records == null) return;
        for (HookRecord record : records) {
            try { record.cleanup(); } catch (Throwable ignored) { }
        }
    }

    public void loadPluginSettings(String pluginId) {
        if (pluginId != null && !pluginId.isEmpty()) {
            settings.computeIfAbsent(pluginId, ignored -> new ConcurrentHashMap<>());
        }
    }

    public Object getPluginSetting(String pluginId, String key, Object defaultValue) {
        Map<String, Object> values = settings.get(pluginId);
        return values == null ? defaultValue : values.getOrDefault(key, defaultValue);
    }

    public void setPluginSetting(String pluginId, String key, Object value) {
        if (pluginId == null || key == null) return;
        ConcurrentHashMap<String, Object> values =
                settings.computeIfAbsent(pluginId, ignored -> new ConcurrentHashMap<>());
        if (value == null) values.remove(key); else values.put(key, value);
    }

    public void clearPluginSettings(String pluginId) {
        if (pluginId != null) settings.remove(pluginId);
    }

    public String addMenuItem(String pluginId, Map<?, ?> item) {
        if (pluginId == null || item == null) return null;
        Object id = item.get("id");
        if (id == null) return null;
        menuItems.computeIfAbsent(pluginId, ignored -> new ConcurrentHashMap<>())
                .put(id.toString(), item);
        return id.toString();
    }

    public boolean removeMenuItem(String pluginId, String itemId) {
        Map<String, Map<?, ?>> items = menuItems.get(pluginId);
        return items != null && items.remove(itemId) != null;
    }

    public void shutdown() {
        if (!stopping.compareAndSet(false, true)) return;
        for (String pluginId : new ArrayList<>(hooks.keySet())) removeHooksByPluginId(pluginId);
        activePlugins.clear();
        settings.clear();
        menuItems.clear();
    }

    /** Re-enable the registry after a complete host shutdown/restart. */
    public void resetForStartup() {
        stopping.set(false);
    }

    public int getHookCount(String pluginId) {
        List<HookRecord> records = hooks.get(pluginId);
        return records == null ? 0 : records.size();
    }

    private void addHook(String pluginId, HookRecord record) {
        if (pluginId == null || pluginId.isEmpty() || record == null || stopping.get()) {
            if (record != null) record.cleanup();
            return;
        }
        hooks.computeIfAbsent(pluginId, ignored -> new CopyOnWriteArrayList<>()).add(record);
    }

    private void removeMatching(String pluginId, Matcher matcher) {
        if (pluginId == null || pluginId.isEmpty()) return;
        CopyOnWriteArrayList<HookRecord> records = hooks.get(pluginId);
        if (records == null) return;
        for (HookRecord record : records) {
            if (matcher.matches(record) && records.remove(record)) {
                try { record.cleanup(); } catch (Throwable ignored) { }
            }
        }
        if (records.isEmpty()) hooks.remove(pluginId, records);
    }

    private interface Matcher { boolean matches(HookRecord record); }

    private static final class PartialRecord implements HookRecord {
        private final HookHandle handle;
        private final AtomicBoolean cleaned = new AtomicBoolean();
        PartialRecord(HookHandle handle) { this.handle = handle; }
        @Override public void cleanup() {
            if (cleaned.compareAndSet(false, true)) handle.unhook();
        }
        @Override public boolean matches(Object value) { return handle == value; }
    }

    private static final class XposedRecord implements HookRecord {
        private final XC_MethodHook.Unhook unhook;
        private final AtomicBoolean cleaned = new AtomicBoolean();
        XposedRecord(XC_MethodHook.Unhook unhook) { this.unhook = unhook; }
        @Override public void cleanup() {
            if (cleaned.compareAndSet(false, true)) unhook.unhook();
        }
        @Override public boolean matches(Object value) { return unhook == value; }
    }

    private static final class EventRecord implements HookRecord {
        final String pluginId;
        final String name;
        final boolean substring;
        final int priority;
        EventRecord(String pluginId, String name, boolean substring, int priority) {
            this.pluginId = pluginId;
            this.name = name;
            this.substring = substring;
            this.priority = priority;
        }
        @Override public void cleanup() { }
        @Override public boolean matches(Object value) {
            if (!(value instanceof String)) return false;
            String event = (String) value;
            return substring ? event.contains(name) : name.equals(event);
        }
    }
}

package com.exteragram.messenger.plugins;

import com.exteragram.hook.HookHandle;
import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.plugins.hooks.HookRecord;
import com.exteragram.messenger.plugins.hooks.PluginsHooks;
import com.exteragram.messenger.plugins.models.SettingItem;
import com.exteragram.messenger.plugins.pip.PipController;
import com.exteragram.messenger.plugins.ui.components.InstallPluginBottomSheet;
import android.content.Context;
import android.content.SharedPreferences;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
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
import com.exteragram.messenger.plugins.utils.PluginsWatchdog;

/**
 * Opexless host facade required by the pinned ExteraGram Python SDK.
 *
 * This first production slice deliberately owns only installed-plugin state,
 * hook registration/cleanup and settings snapshots. It does not expose a
 * public repository/catalog and does not claim that plugin loading is ready.
 */
public final class PluginsController implements PluginsHooks {
    private static final PluginsController INSTANCE = new PluginsController();
    private static final ConcurrentHashMap<String, PluginsEngine> ENGINES = new ConcurrentHashMap<>();
    private static final ExecutorService PLUGINS_QUEUE = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "OpexlessPluginsQueue");
        thread.setDaemon(true);
        return thread;
    });

    /** Shared host state consumed by the pinned Python and Elyx SDKs. */
    public final ConcurrentHashMap<String, Plugin> plugins = new ConcurrentHashMap<>();
    /** Kotlin object/Java field surface used by the pinned Python SDK. */
    public final ConcurrentHashMap<String, PluginsEngine> engines = ENGINES;
    public volatile File pluginsDir;
    public volatile SharedPreferences preferences;
    public final ConcurrentHashMap<String, List<SettingItem>> settings = new ConcurrentHashMap<>();
    public final PluginsWatchdog watchdog = new PluginsWatchdog(this);
    private volatile boolean initialized;
    private volatile boolean initializing;
    private final Set<String> attemptedEngines = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, String> engineInitializationErrors = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<Runnable> initCallbacks = new CopyOnWriteArrayList<>();
    /** Field name retained because the pinned SDK resolves it reflectively. */
    public volatile Runnable updateNotificationRunnable = () -> {};

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<HookRecord>> hooks =
            new ConcurrentHashMap<>();
    private final Set<String> activePlugins = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, Object>> settingValues =
            new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, Map<?, ?>>> menuItems =
            new ConcurrentHashMap<>();
    private final AtomicBoolean stopping = new AtomicBoolean(false);

    private PluginsController() {}

    public static PluginsController getInstance() {
        return INSTANCE;
    }

    /** Mutable global registry expected by the pinned Elyx engine. */
    public static ConcurrentHashMap<String, PluginsEngine> getEngines() {
        return ENGINES;
    }

    public static void registerEngine(String id, PluginsEngine engine) {
        if (id == null || id.trim().isEmpty() || engine == null) {
            throw new IllegalArgumentException("Engine id and implementation are required");
        }
        boolean startLate;
        synchronized (INSTANCE) {
            ENGINES.put(id, engine);
            INSTANCE.attemptedEngines.remove(id);
            INSTANCE.engineInitializationErrors.remove(id);
            startLate = INSTANCE.initialized && !INSTANCE.stopping.get();
            if (startLate) {
                INSTANCE.initialized = false;
                INSTANCE.initializing = true;
            }
        }
        if (startLate) INSTANCE.initializeNextEngineBatch();
    }

    public static void unregisterEngine(String id, PluginsEngine engine) {
        if (id == null || engine == null) return;
        synchronized (INSTANCE) {
            if (ENGINES.remove(id, engine)) {
                INSTANCE.attemptedEngines.remove(id);
                INSTANCE.engineInitializationErrors.remove(id);
            }
        }
    }

    public static boolean isPluginEngineAvailable() {
        for (PluginsEngine engine : ENGINES.values()) {
            try { if (engine.isEngineAvailable()) return true; }
            catch (Throwable ignored) { }
        }
        return false;
    }

    /** Must be called by the real host bridge before _sdk_version.__start__(). */
    public synchronized void configure(Context context) {
        if (context == null) throw new IllegalArgumentException("Application context is required");
        Context app = context.getApplicationContext();
        pluginsDir = new File(app.getFilesDir(), "plugins");
        if (!pluginsDir.isDirectory() && !pluginsDir.mkdirs() && !pluginsDir.isDirectory()) {
            throw new IllegalStateException("Unable to create plugin directory: " + pluginsDir);
        }
        preferences = app.getSharedPreferences("plugin_settings", Context.MODE_PRIVATE);
        watchdog.start();
    }

    public boolean isInitialized() { return initialized; }
    public boolean isInitializing() { return initializing; }

    /** Snapshot failures from the most recent engine-start pass. */
    public Map<String, String> getEngineInitializationErrors() {
        return Collections.unmodifiableMap(new java.util.HashMap<>(engineInitializationErrors));
    }

    /**
     * Initialize registered engines until the registry is stable. This matters
     * because the Python SDK registers Elyx from inside its own __start__ call.
     */
    public void init(Runnable callback) {
        synchronized (this) {
            if (callback != null) initCallbacks.add(callback);
            if (initializing) return;
            if (initialized) {
                if (callback != null) initCallbacks.remove(callback);
                runCallback(callback);
                return;
            }
            stopping.set(false);
            initialized = false;
            initializing = true;
            attemptedEngines.clear();
            engineInitializationErrors.clear();
        }
        initializeNextEngineBatch();
    }

    private void initializeNextEngineBatch() {
        final List<Map.Entry<String, PluginsEngine>> pending = new ArrayList<>();
        List<Runnable> completedCallbacks = null;
        synchronized (this) {
            for (Map.Entry<String, PluginsEngine> entry : ENGINES.entrySet()) {
                if (!attemptedEngines.contains(entry.getKey())) {
                    pending.add(new java.util.AbstractMap.SimpleImmutableEntry<>(
                            entry.getKey(), entry.getValue()));
                }
            }
            if (pending.isEmpty()) {
                initializing = false;
                initialized = engineInitializationErrors.isEmpty();
                completedCallbacks = new ArrayList<>(initCallbacks);
                initCallbacks.clear();
            }
        }

        if (completedCallbacks != null) {
            for (Runnable completed : completedCallbacks) runCallback(completed);
            return;
        }

        final AtomicInteger remaining = new AtomicInteger(pending.size());
        for (Map.Entry<String, PluginsEngine> entry : pending) {
            final String id = entry.getKey();
            final PluginsEngine engine = entry.getValue();
            final AtomicBoolean completed = new AtomicBoolean(false);
            Runnable engineDone = () -> {
                if (!completed.compareAndSet(false, true)) return;
                synchronized (PluginsController.this) {
                    if (ENGINES.get(id) == engine) attemptedEngines.add(id);
                }
                if (remaining.decrementAndGet() == 0) initializeNextEngineBatch();
            };
            try {
                engine.init(engineDone);
            } catch (Throwable error) {
                engineInitializationErrors.put(id,
                        error.getClass().getName() + ": " + String.valueOf(error.getMessage()));
                engineDone.run();
            }
        }
    }

    /** Shut engines down serially so resources are released in a deterministic order. */
    public void shutdown(Runnable callback) {
        synchronized (this) {
            initialized = false;
            initializing = false;
            stopping.set(true);
            attemptedEngines.clear();
        }
        final List<Map.Entry<String, PluginsEngine>> ordered = new ArrayList<>(ENGINES.entrySet());
        // Python owns the interpreter and calls SDK __stop__(); shut child engines
        // down first, then Python last (shutdownEngineAt traverses this list backwards).
        ordered.sort((left, right) -> {
            boolean leftPython = "python".equals(left.getKey());
            boolean rightPython = "python".equals(right.getKey());
            if (leftPython != rightPython) return leftPython ? -1 : 1;
            return left.getKey().compareTo(right.getKey());
        });
        final List<PluginsEngine> engines = new ArrayList<>(ordered.size());
        for (Map.Entry<String, PluginsEngine> entry : ordered) engines.add(entry.getValue());
        shutdownEngineAt(engines, engines.size() - 1, callback);
    }

    private void shutdownEngineAt(List<PluginsEngine> engines, int index, Runnable callback) {
        if (index < 0) {
            shutdown();
            synchronized (this) {
                engineInitializationErrors.clear();
                attemptedEngines.clear();
            }
            runCallback(callback);
            return;
        }
        PluginsEngine engine = engines.get(index);
        AtomicBoolean once = new AtomicBoolean(false);
        Runnable next = () -> {
            if (once.compareAndSet(false, true)) shutdownEngineAt(engines, index - 1, callback);
        };
        try { engine.shutdown(next); }
        catch (Throwable ignored) { next.run(); }
    }

    public static void runOnPluginsQueue(Runnable runnable) {
        if (runnable != null) PLUGINS_QUEUE.execute(runnable);
    }

    private static void runCallback(Runnable callback) {
        if (callback == null) return;
        try { callback.run(); } catch (Throwable ignored) { }
    }

    public PluginsEngine getPluginEngine(String pluginId) {
        if (pluginId == null) return null;
        Plugin plugin = plugins.get(pluginId);
        return plugin == null || plugin.getEngine() == null ? null : ENGINES.get(plugin.getEngine());
    }

    public List<SettingItem> getPluginSettingsList(String pluginId) {
        return pluginId == null ? null : settings.get(pluginId);
    }

    public void notifyPluginsChanged() {
        Runnable update = updateNotificationRunnable;
        if (update != null) runCallback(update);
    }

    public void invalidatePluginSettings(String pluginId) {
        if (pluginId == null) return;
        List<SettingItem> old = settings.remove(pluginId);
        if (old != null) for (SettingItem item : old) {
            if (item != null) try { item.cleanup(); } catch (Throwable ignored) { }
        }
    }

    public static boolean isPluginPinned(String pluginId) {
        return pluginId != null && ExteraConfig.pinnedPlugins.contains(pluginId);
    }

    public static void setPluginPinned(String pluginId, boolean pinned) {
        if (pluginId == null || pluginId.isEmpty()) return;
        Set<String> copy = ConcurrentHashMap.newKeySet();
        copy.addAll(ExteraConfig.pinnedPlugins);
        if (pinned) copy.add(pluginId); else copy.remove(pluginId);
        ExteraConfig.setPinnedPlugins(copy);
    }

    public void clearPluginSettingsPreferences(String pluginId, boolean clearEnabledState) {
        if (pluginId == null) return;
        PluginsEngine engine = getPluginEngine(pluginId);
        if (engine != null) {
            try { engine.clearPluginSettings(pluginId); } catch (Throwable ignored) { }
        } else {
            for (PluginsEngine candidate : ENGINES.values()) {
                try { candidate.clearPluginSettings(pluginId); } catch (Throwable ignored) { }
            }
        }
        // Deleting a plugin must clear both rendered settings and the fallback
        // value cache; otherwise stale values survive after its descriptor is gone.
        invalidatePluginSettings(pluginId);
        settingValues.remove(pluginId);
        if (preferences == null) return;
        SharedPreferences.Editor editor = preferences.edit();
        String prefix = pluginId + ":";
        for (String key : preferences.getAll().keySet()) if (key.startsWith(prefix)) editor.remove(key);
        if (clearEnabledState) editor.remove(PREF_PLUGIN_ENABLED_KEY_PREFIX + pluginId);
        editor.apply();
    }

    public static final String PREF_PLUGIN_ENABLED_KEY_PREFIX = "plugin_enabled_";

    /** Called by the host only after Python and the SDK have initialized. */
    public void setPluginActive(String pluginId, boolean active) {
        if (pluginId == null || pluginId.isEmpty()) return;
        if (active && !stopping.get()) activePlugins.add(pluginId);
        else activePlugins.remove(pluginId);
    }

    public boolean isPluginActive(String pluginId) {
        return pluginId != null && !stopping.get() && activePlugins.contains(pluginId);
    }

    public boolean isPluginActive(Plugin plugin) {
        return plugin != null && isPluginActive(plugin.getId());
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
        try {
            removeHooksByPluginId(pluginId);
        } finally {
            try {
                invalidatePluginSettings(pluginId);
            } finally {
                menuItems.remove(pluginId);
            }
        }
    }

    public void removeHooksByPluginId(String pluginId) {
        if (pluginId == null || pluginId.isEmpty()) return;
        List<HookRecord> records = hooks.remove(pluginId);
        if (records == null) return;
        for (HookRecord record : records) {
            try { record.cleanup(); } catch (Throwable ignored) { }
        }
    }

    /** Build the Java settings view from the active owning engine. */
    public void loadPluginSettings(String pluginId) {
        if (pluginId == null || pluginId.isEmpty()) return;
        runOnPluginsQueue(() -> {
            try {
                if (!isPluginActive(pluginId)) {
                    invalidatePluginSettings(pluginId);
                    return;
                }
                PluginsEngine engine = getPluginEngine(pluginId);
                if (engine == null) {
                    invalidatePluginSettings(pluginId);
                    return;
                }
                List<SettingItem> loaded = engine.loadPluginSettings(pluginId);
                if (loaded == null) {
                    invalidatePluginSettings(pluginId);
                    return;
                }
                invalidatePluginSettings(pluginId);
                settings.put(pluginId, new CopyOnWriteArrayList<>(loaded));
                notifyPluginsChanged();
            } catch (Throwable error) {
                invalidatePluginSettings(pluginId);
            }
        });
    }

    public boolean hasPluginSettings(String pluginId) {
        return pluginId != null && !pluginId.isEmpty() && settings.containsKey(pluginId);
    }

    public Object getPluginSetting(String pluginId, String key, Object defaultValue) {
        if (pluginId == null || key == null) return defaultValue;
        PluginsEngine engine = getPluginEngine(pluginId);
        if (engine != null) {
            try { return engine.getPluginSetting(pluginId, key, defaultValue); }
            catch (Throwable ignored) { }
        }
        Map<String, Object> values = settingValues.get(pluginId);
        return values == null ? defaultValue : values.getOrDefault(key, defaultValue);
    }

    public void setPluginSetting(String pluginId, String key, Object value) {
        if (pluginId == null || key == null || !isPluginActive(pluginId)) return;
        PluginsEngine engine = getPluginEngine(pluginId);
        if (engine == null) return;
        try {
            engine.setPluginSetting(pluginId, key, value);
            ConcurrentHashMap<String, Object> values =
                    settingValues.computeIfAbsent(pluginId, ignored -> new ConcurrentHashMap<>());
            if (value == null) values.remove(key); else values.put(key, value);
        } catch (Throwable ignored) { }
    }

    public Map<String, ?> getPluginSettingsPreferences(String pluginId) {
        if (pluginId == null || pluginId.isEmpty()) return null;
        PluginsEngine engine = getPluginEngine(pluginId);
        if (engine == null) return null;
        try { return engine.getAllPluginSettings(pluginId); }
        catch (Throwable ignored) { return null; }
    }

    public boolean hasPluginSettingsPreferences(String pluginId) {
        Map<String, ?> values = getPluginSettingsPreferences(pluginId);
        return values != null && !values.isEmpty();
    }

    public void clearPluginSettings(String pluginId) {
        if (pluginId == null || pluginId.isEmpty()) return;
        PluginsEngine engine = getPluginEngine(pluginId);
        if (engine != null) {
            try { engine.clearPluginSettings(pluginId); } catch (Throwable ignored) { }
        } else {
            for (PluginsEngine candidate : ENGINES.values()) {
                try { candidate.clearPluginSettings(pluginId); } catch (Throwable ignored) { }
            }
        }
        invalidatePluginSettings(pluginId);
        settingValues.remove(pluginId);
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
        stopping.set(true);
        initialized = false;
        watchdog.stop();
        for (String pluginId : new ArrayList<>(hooks.keySet())) removeHooksByPluginId(pluginId);
        activePlugins.clear();
        settings.clear();
        settingValues.clear();
        menuItems.clear();
    }

    /** Re-enable the registry after a complete host shutdown/restart. */
    public void resetForStartup() {
        stopping.set(false);
        initialized = false;
        watchdog.start();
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

    private List<String> getInterestedPluginIds(String eventName) {
        if (eventName == null || eventName.isEmpty()) return Collections.emptyList();
        Map<String, Integer> maxPriority = new java.util.HashMap<>();
        for (Map.Entry<String, CopyOnWriteArrayList<HookRecord>> entry : hooks.entrySet()) {
            String pluginId = entry.getKey();
            if (!isPluginActive(pluginId)) continue;
            for (HookRecord record : entry.getValue()) {
                if (record instanceof EventRecord && record.matches(eventName)) {
                    EventRecord event = (EventRecord) record;
                    maxPriority.merge(pluginId, event.priority, Math::max);
                }
            }
        }
        if (maxPriority.isEmpty()) return Collections.emptyList();

        List<Map.Entry<String, Integer>> ordered = new ArrayList<>(maxPriority.entrySet());
        ordered.sort((left, right) -> {
            int priority = Integer.compare(right.getValue(), left.getValue());
            return priority != 0 ? priority : left.getKey().compareTo(right.getKey());
        });
        List<String> result = new ArrayList<>(ordered.size());
        for (Map.Entry<String, Integer> entry : ordered) result.add(entry.getKey());
        return result;
    }

    private <T> T executeGenericHook(String hookName, T initialObject, EngineHookCaller<T> caller) {
        if (stopping.get() || !isPluginEngineAvailable()) return initialObject;
        T modifiedObject = initialObject;
        for (String pluginId : getInterestedPluginIds(hookName)) {
            if (!isPluginActive(pluginId)) continue;
            PluginsEngine engine = getPluginEngine(pluginId);
            if (engine == null) continue;

            watchdog.onPluginExecutionStarted(pluginId);
            try {
                HookResult<T> result = caller.call(engine, modifiedObject, pluginId);
                if (result == null) continue;
                modifiedObject = result.result;
                if (result.cancel) return null;
                if (result.isFinal) return modifiedObject;
            } catch (Throwable error) {
                Plugin plugin = plugins.get(pluginId);
                if (plugin != null) {
                    plugin.setError(error);
                    setPluginActive(pluginId, false);
                    cleanupPlugin(pluginId);
                    notifyPluginsChanged();
                }
            } finally {
                watchdog.onPluginExecutionFinished(pluginId);
            }
        }
        return modifiedObject;
    }

    @Override public TLObject executePreRequestHook(String requestName, int account, TLObject request) {
        return executeGenericHook(requestName, request,
                (engine, value, pluginId) ->
                        engine.executePreRequestHook(requestName, account, value, pluginId));
    }

    @Override public PostRequestResult executePostRequestHook(
            String requestName, int account, TLObject response, TLRPC.TL_error error) {
        PostRequestResult original = new PostRequestResult(response, error);
        PostRequestResult result = executeGenericHook(requestName, original,
                (engine, value, pluginId) -> engine.executePostRequestHook(
                        requestName, account, value == null ? null : value.response,
                        value == null ? null : value.error, pluginId));
        return result == null ? original : result;
    }

    @Override public TLRPC.Update executeUpdateHook(String updateName, int account, TLRPC.Update update) {
        return executeGenericHook(updateName, update,
                (engine, value, pluginId) -> engine.executeUpdateHook(updateName, account, value, pluginId));
    }

    @Override public TLRPC.Updates executeUpdatesHook(String containerName, int account, TLRPC.Updates updates) {
        return executeGenericHook(containerName, updates,
                (engine, value, pluginId) -> engine.executeUpdatesHook(containerName, account, value, pluginId));
    }

    @Override public SendMessagesHelper.SendMessageParams executeSendMessageHook(
            int account, SendMessagesHelper.SendMessageParams params) {
        return executeGenericHook(PluginsConstants.SEND_MESSAGE_HOOK, params,
                (engine, value, pluginId) -> engine.executeSendMessageHook(account, value, pluginId));
    }

    /** Dispatch a lifecycle event once to each available engine. */
    public void executeOnAppEvent(String eventType) {
        if (eventType == null || eventType.isEmpty() || stopping.get()) return;
        Set<PluginsEngine> dispatched = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (PluginsEngine engine : ENGINES.values()) {
            if (engine == null || !dispatched.add(engine)) continue;
            try {
                if (engine.isEngineAvailable()) engine.executeOnAppEvent(eventType);
            } catch (Throwable ignored) {
                // App lifecycle delivery must not take down the host process.
            }
        }
    }

    private interface EngineHookCaller<T> {
        HookResult<T> call(PluginsEngine engine, T currentValue, String pluginId);
    }

    public static final class HookResult<T> {
        public T result;
        public boolean cancel;
        public boolean isFinal;
        public HookResult(T result, boolean cancel, boolean isFinal) {
            this.result = result;
            this.cancel = cancel;
            this.isFinal = isFinal;
        }
    }

    public static final class PluginValidationResult {
        public Plugin plugin;
        public String error;
        public PluginValidationResult(Plugin plugin, String error) {
            this.plugin = plugin;
            this.error = error;
        }
    }

    /** Full JVM method contract mirrored from the pinned ExteraGram SDK revision. */
    public interface PluginsEngine {
        boolean isPlugin(File file, MessageObject messageObject);
        default Map<String, String> parsePluginMetadata(String filePath) { return null; }
        boolean isEngineAvailable();
        void init(Runnable callback);
        void checkDevServer();
        void shutdown(Runnable callback);
        void setPluginEnabled(String pluginId, boolean enabled, Utilities.Callback<String> callback);
        void deletePlugin(String pluginId, Utilities.Callback<String> callback);
        String getPluginPath(String id);
        boolean canOpenInExternalApp();
        void openInExternalApp(String id);
        void sharePlugin(String id);
        List<SettingItem> loadPluginSettings(String id);
        Object getPluginSetting(String pluginId, String key, Object defaultValue);
        void setPluginSetting(String pluginId, String key, Object value);
        void clearPluginSettings(String pluginId);
        Map<String, ?> getAllPluginSettings(String pluginId);
        void executeOnAppEvent(String eventType);
        HookResult<TLObject> executePreRequestHook(String requestName, int account, TLObject request, String pluginId);
        HookResult<PostRequestResult> executePostRequestHook(
                String requestName, int account, TLObject response, TLRPC.TL_error error, String pluginId);
        HookResult<TLRPC.Update> executeUpdateHook(String updateName, int account, TLRPC.Update update, String pluginId);
        HookResult<TLRPC.Updates> executeUpdatesHook(
                String containerName, int account, TLRPC.Updates updates, String pluginId);
        HookResult<SendMessagesHelper.SendMessageParams> executeSendMessageHook(
                int account, SendMessagesHelper.SendMessageParams params, String pluginId);
        void showInstallDialog(BaseFragment fragment, InstallPluginBottomSheet.PluginInstallParams params);
        void loadPluginFromFile(
                String filePath, Plugin pluginMetadata, Utilities.Callback<String> callback,
                PipController.InstallerDelegate delegate);
        void openPluginSettings(String id, BaseFragment fragment);
        void openPluginSettings(Plugin plugin, BaseFragment fragment);
        void openPluginSetting(Plugin plugin, String linkAlias, BaseFragment fragment);
        void openPluginSetting(String pluginId, String linkAlias, BaseFragment fragment);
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

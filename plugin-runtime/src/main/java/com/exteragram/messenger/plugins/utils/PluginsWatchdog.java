package com.exteragram.messenger.plugins.utils;

import com.exteragram.messenger.plugins.Plugin;
import com.exteragram.messenger.plugins.PluginsController;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Detects plugin calls which remain on the same thread for too long.
 *
 * The watchdog never interrupts an arbitrary Python/JVM thread. It marks the
 * plugin as unresponsive and exposes that state to the installed-plugin UI;
 * recovery/disable decisions remain explicit host actions.
 */
public final class PluginsWatchdog implements AutoCloseable {
    private static final long DEFAULT_TIMEOUT_SECONDS = 5L;

    private static final class Execution {
        final String pluginId;
        final long token;
        volatile boolean frozen;

        Execution(String pluginId, long token) {
            this.pluginId = pluginId;
            this.token = token;
        }
    }

    private final PluginsController controller;
    private final AtomicLong sequence = new AtomicLong();
    private final ConcurrentHashMap<Thread, Execution> executing = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Thread, ScheduledFuture<?>> scheduled = new ConcurrentHashMap<>();
    private volatile ScheduledExecutorService scheduler;

    public PluginsWatchdog(PluginsController controller) {
        if (controller == null) throw new IllegalArgumentException("controller is required");
        this.controller = controller;
    }

    public synchronized void start() {
        ScheduledExecutorService current = scheduler;
        if (current != null && !current.isShutdown()) return;
        ScheduledThreadPoolExecutor created = new ScheduledThreadPoolExecutor(1, new ThreadFactory() {
            @Override public Thread newThread(Runnable task) {
                Thread thread = new Thread(task, "OpexlessPluginWatchdog");
                thread.setDaemon(true);
                return thread;
            }
        });
        created.setRemoveOnCancelPolicy(true);
        scheduler = created;
    }

    public void onPluginExecutionStarted(String pluginId) {
        if (pluginId == null || pluginId.isEmpty()) return;
        start();

        Thread thread = Thread.currentThread();
        Execution execution = new Execution(pluginId, sequence.incrementAndGet());
        Execution previous = executing.put(thread, execution);
        ScheduledFuture<?> previousTask = scheduled.remove(thread);
        if (previousTask != null) previousTask.cancel(false);
        if (previous != null && previous.frozen) clearNotRespondingWhenIdle(previous.pluginId);

        ScheduledExecutorService current = scheduler;
        if (current == null || current.isShutdown()) return;
        try {
            ScheduledFuture<?> task = current.schedule(() -> markFrozen(thread, execution),
                    DEFAULT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            ScheduledFuture<?> replaced = scheduled.put(thread, task);
            if (replaced != null) replaced.cancel(false);
        } catch (RuntimeException error) {
            executing.remove(thread, execution);
        }
    }

    private void markFrozen(Thread thread, Execution execution) {
        if (executing.get(thread) != execution) return;
        execution.frozen = true;
        Plugin plugin = controller.plugins.get(execution.pluginId);
        if (plugin != null && !plugin.isNotResponding()) {
            plugin.setNotResponding(true);
            controller.notifyPluginsChanged();
        }
    }

    public void onPluginExecutionFinished(String pluginId) {
        if (pluginId == null || pluginId.isEmpty()) return;
        Thread thread = Thread.currentThread();
        Execution execution = executing.get(thread);
        if (execution == null || !pluginId.equals(execution.pluginId)
                || !executing.remove(thread, execution)) {
            return;
        }
        ScheduledFuture<?> task = scheduled.remove(thread);
        if (task != null) task.cancel(false);
        if (execution.frozen) clearNotRespondingWhenIdle(pluginId);
    }

    private void clearNotRespondingWhenIdle(String pluginId) {
        for (Execution execution : executing.values()) {
            if (execution.frozen && pluginId.equals(execution.pluginId)) return;
        }
        Plugin plugin = controller.plugins.get(pluginId);
        if (plugin != null && plugin.isNotResponding()) {
            plugin.setNotResponding(false);
            controller.notifyPluginsChanged();
        }
    }

    public synchronized void stop() {
        for (ScheduledFuture<?> task : scheduled.values()) task.cancel(false);
        scheduled.clear();
        ScheduledExecutorService current = scheduler;
        scheduler = null;
        if (current != null) current.shutdownNow();

        java.util.Set<String> frozenPluginIds = new java.util.HashSet<>();
        for (Execution execution : executing.values()) {
            if (execution.frozen) frozenPluginIds.add(execution.pluginId);
        }
        executing.clear();
        for (String pluginId : frozenPluginIds) {
            Plugin plugin = controller.plugins.get(pluginId);
            if (plugin != null && plugin.isNotResponding()) {
                plugin.setNotResponding(false);
                controller.notifyPluginsChanged();
            }
        }
    }

    @Override public void close() {
        stop();
    }

    public int getTrackedExecutionCount() {
        return executing.size();
    }

    public int getScheduledCheckCount() {
        return scheduled.size();
    }
}

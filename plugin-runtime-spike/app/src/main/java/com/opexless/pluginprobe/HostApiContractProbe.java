package com.opexless.pluginprobe;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import com.exteragram.messenger.plugins.PluginsController;
import com.exteragram.messenger.plugins.Plugin;
import com.exteragram.messenger.utils.IntentsController;
import com.exteragram.messenger.plugins.hooks.PluginsHooks;
import org.telegram.tgnet.TLObject;
import java.lang.reflect.Proxy;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicReference;

/** Runtime check for the ExteraGram-facing JVM contract and controller lifecycle. */
public final class HostApiContractProbe {
    private HostApiContractProbe() {}

    public static void verify(Context context, Activity hostActivity) throws Exception {
        if (hostActivity == null) throw new AssertionError("Host Activity is required for file-viewer checks");
        Class<?> engineType = Class.forName(
                "com.exteragram.messenger.plugins.PluginsController$PluginsEngine");
        String[] required = {
            "isPlugin", "parsePluginMetadata", "isEngineAvailable", "init", "checkDevServer",
            "shutdown", "setPluginEnabled", "deletePlugin", "getPluginPath",
            "canOpenInExternalApp", "openInExternalApp", "sharePlugin", "loadPluginSettings",
            "getPluginSetting", "setPluginSetting", "clearPluginSettings", "getAllPluginSettings",
            "executeOnAppEvent", "executePreRequestHook", "executePostRequestHook",
            "executeUpdateHook", "executeUpdatesHook", "executeSendMessageHook",
            "showInstallDialog", "loadPluginFromFile", "openPluginSettings", "openPluginSetting"
        };
        if (!engineType.isInterface()) throw new AssertionError("PluginsEngine is not an interface");
        for (String name : required) {
            boolean found = false;
            for (java.lang.reflect.Method method : engineType.getMethods()) {
                if (method.getName().equals(name)) { found = true; break; }
            }
            if (!found) throw new AssertionError("Missing PluginsEngine method: " + name);
        }
        if (!PluginsHooks.class.isAssignableFrom(PluginsController.class)) {
            throw new AssertionError("PluginsController does not implement PluginsHooks");
        }
        IntentsController.class.getDeclaredMethod("handleIntent", Intent.class);
        PluginsController.class.getField("watchdog");

        com.exteragram.messenger.plugins.ui.components.RequiredPluginInfo requiredInfo =
                new com.exteragram.messenger.plugins.ui.components.RequiredPluginInfo("probe.required");
        if (requiredInfo.state != com.exteragram.messenger.plugins.ui.components.RequiredPluginInfo.STATE_MISSING
                || requiredInfo.isSatisfied()) {
            throw new AssertionError("RequiredPluginInfo must start in MISSING state");
        }
        requiredInfo.state =
                com.exteragram.messenger.plugins.ui.components.RequiredPluginInfo.STATE_SATISFIED;
        if (!requiredInfo.isSatisfied()) {
            throw new AssertionError("RequiredPluginInfo.isSatisfied did not follow its state");
        }
        requiredInfo.state =
                com.exteragram.messenger.plugins.ui.components.RequiredPluginInfo.STATE_OUTDATED;
        if (requiredInfo.isSatisfied()) {
            throw new AssertionError("OUTDATED plugin requirement must not be satisfied");
        }

        com.exteragram.messenger.plugins.ui.components.InstallPluginBottomSheet.PluginInstallParams
                localParams = new com.exteragram.messenger.plugins.ui.components.InstallPluginBottomSheet
                .PluginInstallParams("/data/local/tmp/probe.plugin", true);
        if (localParams.trusted) {
            throw new AssertionError("Caller-supplied trusted flag must not trust a local plugin file");
        }
        localParams.requiredPlugins = java.util.Collections.singletonList(requiredInfo);
        localParams.bundledPackages = java.util.Collections.singletonList("probe-wheel");
        localParams.blockedTitle = "Required plugin";
        localParams.blockedSubtitle = "Install dependency first";
        if (localParams.requiredPlugins.size() != 1
                || localParams.bundledPackages.size() != 1
                || localParams.blockedTitle == null
                || localParams.blockedSubtitle == null) {
            throw new AssertionError("Elyx install parameter data fields are incomplete");
        }

        if (!"requests[security,tests]".equals(
                com.exteragram.messenger.plugins.ui.components.PluginRequirementsView
                        .requirementName("  requests[security,tests] >= 2.0 "))) {
            throw new AssertionError("Requirement extras parsing did not preserve the package specifier");
        }
        if (!"https://pypi.org/project/requests/".equals(
                com.exteragram.messenger.plugins.ui.components.PluginRequirementsView
                        .requirementUrl("requests[security] >= 2.0"))) {
            throw new AssertionError("Requirement name did not map to the canonical PyPI URL");
        }
        if (com.exteragram.messenger.plugins.ui.components.PluginRequirementsView
                .requirementUrl("git+https://example.invalid/repo.git") != null) {
            throw new AssertionError("Direct/VCS requirements must not be opened as PyPI links");
        }
        com.exteragram.messenger.plugins.ui.components.PluginRequirementsView requirementsView =
                new com.exteragram.messenger.plugins.ui.components.PluginRequirementsView(context);
        requirementsView.setRequirements(java.util.Arrays.asList("requests", "Pillow>=10"));
        if (requirementsView.getChildCount() != 2
                || requirementsView.getVisibility() != android.view.View.VISIBLE) {
            throw new AssertionError("Requirements chips were not created");
        }
        requirementsView.setRequirements(java.util.Collections.emptyList());
        if (requirementsView.getChildCount() != 0
                || requirementsView.getVisibility() != android.view.View.GONE) {
            throw new AssertionError("Empty requirements did not clear/hide the view");
        }

        java.io.File viewerText = new java.io.File(context.getCacheDir(), "viewer-probe.txt");
        try (java.io.FileOutputStream output = new java.io.FileOutputStream(viewerText)) {
            output.write("ordinary plugin source".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        if (!com.exteragram.messenger.plugins.ui.components.PluginFileViewer.canOpen(viewerText)) {
            throw new AssertionError("Plain-text plugin source should be eligible for preview");
        }
        java.io.File viewerBinary = new java.io.File(context.getCacheDir(), "viewer-probe.bin");
        try (java.io.FileOutputStream output = new java.io.FileOutputStream(viewerBinary)) {
            output.write(new byte[] {0x50, 0x4b, 0x03, 0x04, 0x00});
        }
        if (com.exteragram.messenger.plugins.ui.components.PluginFileViewer.canOpen(viewerBinary)) {
            throw new AssertionError("Binary/ZIP plugin source must not be treated as plain text");
        }
        if (com.exteragram.messenger.plugins.ui.components.PluginFileViewer.openExternally(
                null, viewerText, "viewer-probe.txt")) {
            throw new AssertionError("File viewer must fail safely without a host Activity");
        }
        org.telegram.ui.ActionBar.BaseFragment viewerFragment =
                new org.telegram.ui.ActionBar.BaseFragment();
        viewerFragment.parentActivity = hostActivity;
        if (!com.exteragram.messenger.plugins.ui.components.PluginFileViewer.openExternally(
                viewerFragment, viewerText, "viewer-probe.txt")) {
            throw new AssertionError("File viewer did not delegate to the host FileProvider opener");
        }
        if (!com.exteragram.messenger.plugins.ui.components.PluginFileViewer.open(
                viewerFragment, viewerBinary, "viewer-probe.bin")) {
            throw new AssertionError("Binary/ZIP file should use the external viewer fallback");
        }
        if (!java.util.concurrent.ConcurrentHashMap.class.equals(
                PluginsController.class.getMethod("getEngines").getReturnType())) {
            throw new AssertionError("getEngines must return ConcurrentHashMap");
        }

        PluginsController controller = PluginsController.getInstance();
        controller.configure(context);
        controller.resetForStartup();
        AtomicInteger initCalls = new AtomicInteger();
        AtomicInteger stopCalls = new AtomicInteger();
        AtomicInteger lateInitCalls = new AtomicInteger();
        AtomicInteger lateStopCalls = new AtomicInteger();
        AtomicReference<PluginsController.PluginsEngine> lateEngine = new AtomicReference<>();
        AtomicReference<PluginsController.HookResult<TLObject>> hookResult = new AtomicReference<>();
        Object proxy = Proxy.newProxyInstance(
                engineType.getClassLoader(),
                new Class<?>[] { engineType },
                (instance, method, args) -> {
                    if ("init".equals(method.getName())) {
                        initCalls.incrementAndGet();
                        if (lateEngine.get() == null) {
                            Object lateProxy = Proxy.newProxyInstance(
                                    engineType.getClassLoader(),
                                    new Class<?>[] { engineType },
                                    (lateInstance, lateMethod, lateArgs) -> {
                                        if ("init".equals(lateMethod.getName())) {
                                            lateInitCalls.incrementAndGet();
                                            ((Runnable) lateArgs[0]).run();
                                        } else if ("shutdown".equals(lateMethod.getName())) {
                                            lateStopCalls.incrementAndGet();
                                            ((Runnable) lateArgs[0]).run();
                                        } else if (lateMethod.getReturnType() == boolean.class) {
                                            return false;
                                        } else if (lateMethod.getReturnType() == int.class) {
                                            return 0;
                                        }
                                        return null;
                                    }
                            );
                            PluginsController.PluginsEngine late =
                                    (PluginsController.PluginsEngine) lateProxy;
                            lateEngine.set(late);
                            // Elyx is registered by the Python SDK while its engine starts.
                            PluginsController.registerEngine("probe.late", late);
                        }
                        ((Runnable) args[0]).run();
                    } else if ("shutdown".equals(method.getName())) {
                        stopCalls.incrementAndGet();
                        ((Runnable) args[0]).run();
                    } else if ("isEngineAvailable".equals(method.getName())) {
                        return true;
                    } else if ("executePreRequestHook".equals(method.getName())) {
                        return hookResult.get();
                    } else if (method.getReturnType() == boolean.class) {
                        return false;
                    } else if (method.getReturnType() == int.class) {
                        return 0;
                    }
                    return null;
                }
        );
        PluginsController.PluginsEngine probe = (PluginsController.PluginsEngine) proxy;
        PluginsController.registerEngine("probe.lifecycle", probe);
        CountDownLatch initialized = new CountDownLatch(1);
        controller.init(initialized::countDown);
        if (!initialized.await(5, TimeUnit.SECONDS) || !controller.isInitialized()
                || initCalls.get() != 1 || lateInitCalls.get() != 1) {
            throw new AssertionError("Engine registry did not initialize a late-registered engine");
        }
        if (!controller.getEngineInitializationErrors().isEmpty()) {
            throw new AssertionError("Engine registry reported unexpected initialization errors");
        }
        TLObject original = new TLObject();
        if (controller.executePreRequestHook("unregistered", 0, original) != original) {
            throw new AssertionError("Unregistered hook dispatch must preserve the original request");
        }

        Plugin hookPlugin = new Plugin("probe.hooks", "Probe hooks");
        hookPlugin.setEngine("probe.lifecycle");
        controller.plugins.put(hookPlugin.getId(), hookPlugin);
        controller.setPluginActive(hookPlugin.getId(), true);
        controller.addEventHook(hookPlugin.getId(), "probe.request", false, 50);

        TLObject modified = new TLObject();
        hookResult.set(new PluginsController.HookResult<>(modified, false, false));
        if (controller.executePreRequestHook("probe.request", 0, original) != modified) {
            throw new AssertionError("Pre-request hook modification was not dispatched");
        }

        hookResult.set(new PluginsController.HookResult<>(modified, true, false));
        if (controller.executePreRequestHook("probe.request", 0, original) != null) {
            throw new AssertionError("Pre-request hook cancellation was not applied");
        }

        hookResult.set(new PluginsController.HookResult<>(modified, false, true));
        if (controller.executePreRequestHook("probe.request", 0, original) != modified) {
            throw new AssertionError("Final hook result was not returned");
        }
        controller.cleanupPlugin(hookPlugin.getId());
        controller.plugins.remove(hookPlugin.getId());

        CountDownLatch stopped = new CountDownLatch(1);
        controller.shutdown(stopped::countDown);
        if (!stopped.await(5, TimeUnit.SECONDS) || controller.isInitialized()
                || stopCalls.get() != 1 || lateStopCalls.get() != 1) {
            throw new AssertionError("Engine registry did not shut down every registered engine");
        }
        PluginsController.unregisterEngine("probe.lifecycle", probe);
        PluginsController.unregisterEngine("probe.late", lateEngine.get());
        controller.resetForStartup();

        Plugin watchedPlugin = new Plugin("probe.watchdog", "Probe watchdog");
        controller.plugins.put(watchedPlugin.getId(), watchedPlugin);
        controller.watchdog.onPluginExecutionStarted(watchedPlugin.getId());
        if (controller.watchdog.getTrackedExecutionCount() != 1) {
            throw new AssertionError("Watchdog did not track plugin execution");
        }
        controller.watchdog.onPluginExecutionFinished(watchedPlugin.getId());
        if (controller.watchdog.getTrackedExecutionCount() != 0) {
            throw new AssertionError("Watchdog did not release completed execution");
        }
        controller.plugins.remove(watchedPlugin.getId());
    }
}

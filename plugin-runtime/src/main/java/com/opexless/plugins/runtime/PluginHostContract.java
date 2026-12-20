package com.opexless.plugins.runtime;

import com.exteragram.messenger.ExteraConfig;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.view.View;

import com.exteragram.messenger.plugins.Plugin;
import com.exteragram.messenger.plugins.PluginsController;
import com.exteragram.messenger.plugins.hooks.PluginsHooks;
import com.exteragram.messenger.plugins.models.CustomSetting;
import com.exteragram.messenger.plugins.pip.PipController;
import com.exteragram.messenger.plugins.ui.components.InstallPluginBottomSheet;
import com.exteragram.messenger.plugins.ui.components.PluginCellDelegate;
import com.exteragram.messenger.plugins.ui.components.PluginRequirementsView;
import com.exteragram.messenger.plugins.ui.components.PluginFileViewer;
import com.exteragram.messenger.plugins.ui.components.RequiredPluginInfo;
import com.exteragram.messenger.plugins.utils.ClassProxy;
import com.exteragram.messenger.plugins.utils.PluginsWatchdog;
import com.exteragram.messenger.utils.AppUtils;
import com.exteragram.messenger.utils.IntentsController;

import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runtime verifier for the exact JVM surface consumed by the pinned
 * ExteraGram Python SDK. It reports missing members before SDK __start__()
 * can run and turn a late Python import failure into a misleading traceback.
 *
 * The disposable probe runs this against test shims only to verify the Opexless
 * Java surface. Production readiness still requires these Telegram classes
 * to resolve from the real host DEX, never from probe shims.
 */
public final class PluginHostContract {
    private PluginHostContract() {
    }

    public static List<String> findMissingCapabilities() {
        List<String> missing = new ArrayList<>();

        requireClass(missing, "com.exteragram.messenger.ExteraConfig");
        requireClass(missing, "com.exteragram.messenger.plugins.PluginsController");
        requireClass(missing, "com.exteragram.messenger.plugins.PluginsController$PluginsEngine");
        requireClass(missing, "com.exteragram.messenger.plugins.hooks.HookFilter");
        requireClass(missing, "de.robv.android.xposed.XC_MethodHook");
        requireClass(missing, "de.robv.android.xposed.XposedBridge");
        requireClass(missing, "com.android.dx.DexMaker");
        requireClass(missing, "org.mvel2.MVEL");
        requireClass(missing, "org.telegram.messenger.ApplicationLoader");
        requireClass(missing, "org.telegram.messenger.BuildVars");
        requireClass(missing, "org.telegram.messenger.AccountInstance");
        requireClass(missing, "org.telegram.messenger.DispatchQueue");
        requireClass(missing, "org.telegram.tgnet.TLObject");
        requireClass(missing, "org.telegram.tgnet.TLRPC");
        requireClass(missing, "org.telegram.messenger.MessageObject");
        requireClass(missing, "org.telegram.messenger.Utilities");
        requireClass(missing, "org.telegram.messenger.SendMessagesHelper");
        requireClass(missing, "org.telegram.ui.ActionBar.BaseFragment");
        requireClass(missing, "org.telegram.messenger.AndroidUtilities");
        requireClass(missing, "org.telegram.messenger.ImageLoader");
        requireClass(missing, "org.telegram.messenger.MediaController");
        requireClass(missing, "org.telegram.messenger.NotificationCenter");
        requireClass(missing, "org.telegram.messenger.UserConfig");
        requireClass(missing, "org.telegram.messenger.LocaleController");
        requireClass(missing, "org.telegram.tgnet.RequestDelegate");
        requireClass(missing, "org.telegram.ui.LaunchActivity");
        requireClass(missing, "org.telegram.ui.Components.UItem");
        requireClass(missing, "org.telegram.ui.Components.UniversalAdapter");
        requireClass(missing, "androidx.core.content.ContextCompat");
        requireClass(missing, "org.telegram.messenger.NotificationCenter$NotificationCenterDelegate");
        requireClass(missing, "org.telegram.tgnet.TLRPC$TL_photo");
        requireClass(missing, "org.telegram.tgnet.TLRPC$TL_document");
        requireClass(missing, "org.telegram.tgnet.TLRPC$TL_documentAttributeFilename");
        requireClass(missing, "org.telegram.tgnet.TLRPC$TL_documentAttributeVideo");
        requireClass(missing, "org.telegram.tgnet.TLRPC$TL_documentAttributeAudio");
        requireClass(missing, "com.exteragram.messenger.plugins.ui.PluginSettingsActivity");
        requireClass(missing, "com.exteragram.messenger.plugins.ui.PluginsActivity");
        requireClass(missing, "com.exteragram.messenger.plugins.ui.PluginsInfoActivity");
        requireClass(missing, "com.exteragram.messenger.plugins.ui.components.PluginCellDelegate");
        requireMethod(missing, PluginCellDelegate.class, "sharePlugin");
        requireMethod(missing, PluginCellDelegate.class, "openInExternalApp");
        requireMethod(missing, PluginCellDelegate.class, "deletePlugin");
        requireMethod(missing, PluginCellDelegate.class, "togglePlugin", View.class);
        requireMethod(missing, PluginCellDelegate.class, "openPluginSettings");
        requireMethod(missing, PluginCellDelegate.class, "pinPlugin", View.class);
        requireMethodReturning(missing, PluginCellDelegate.class,
                "canOpenInExternalApp", boolean.class);
        requireClass(missing, "com.exteragram.messenger.plugins.ui.components.PluginFileViewer");
        requireClass(missing, "com.exteragram.messenger.plugins.ui.components.PluginRequirementsView");
        requireConstructor(missing, PluginRequirementsView.class, Context.class);
        requireConstructor(missing, PluginRequirementsView.class,
                Context.class, Theme.ResourcesProvider.class);
        requireMethod(missing, PluginRequirementsView.class, "setRequirements", List.class);
        requireStaticMethod(missing, PluginRequirementsView.class, "requirementName", String.class);
        requireStaticMethod(missing, PluginRequirementsView.class, "requirementUrl", String.class);
        requireStaticMethod(missing, PluginFileViewer.class, "canOpen", File.class);
        requireStaticMethod(missing, PluginFileViewer.class,
                "openExternally", BaseFragment.class, File.class, String.class);
        requireStaticMethod(missing, PluginFileViewer.class,
                "open", BaseFragment.class, File.class, String.class);
        requireMethodReturning(missing, PluginFileViewer.class, "canOpen",
                boolean.class, File.class);
        requireMethodReturning(missing, PluginFileViewer.class, "openExternally",
                boolean.class, BaseFragment.class, File.class, String.class);
        requireMethodReturning(missing, PluginFileViewer.class, "open",
                boolean.class, BaseFragment.class, File.class, String.class);
        requireStaticMethod(missing, AndroidUtilities.class, "openForView",
                File.class, String.class, String.class, Activity.class,
                Theme.ResourcesProvider.class, boolean.class);
        requireMethodReturning(missing, AndroidUtilities.class, "openForView",
                boolean.class, File.class, String.class, String.class, Activity.class,
                Theme.ResourcesProvider.class, boolean.class);
        requireMethodReturning(missing, PluginRequirementsView.class,
                "requirementName", String.class, String.class);
        requireMethodReturning(missing, PluginRequirementsView.class,
                "requirementUrl", String.class, String.class);
        requireClass(missing, "com.exteragram.messenger.plugins.ui.components.RequiredPluginInfo");
        requireConstructor(missing, RequiredPluginInfo.class, String.class);
        requireField(missing, RequiredPluginInfo.class, "id", String.class);
        requireField(missing, RequiredPluginInfo.class, "requiredVersion", String.class);
        requireField(missing, RequiredPluginInfo.class, "downloadUrl", String.class);
        requireField(missing, RequiredPluginInfo.class, "name", String.class);
        requireField(missing, RequiredPluginInfo.class, "currentVersion", String.class);
        requireField(missing, RequiredPluginInfo.class, "state", int.class);
        requireStaticField(missing, RequiredPluginInfo.class, "STATE_SATISFIED", int.class);
        requireStaticField(missing, RequiredPluginInfo.class, "STATE_MISSING", int.class);
        requireStaticField(missing, RequiredPluginInfo.class, "STATE_DISABLED", int.class);
        requireStaticField(missing, RequiredPluginInfo.class, "STATE_OUTDATED", int.class);
        requireMethodReturning(missing, RequiredPluginInfo.class, "isSatisfied", boolean.class);
        requireMethodReturning(missing, RequiredPluginInfo.class, "getIsSatisfied", boolean.class);
        Class<?> installParams = InstallPluginBottomSheet.PluginInstallParams.class;
        requireConstructor(missing, installParams, String.class);
        requireConstructor(missing, installParams, String.class, boolean.class);
        requireField(missing, installParams, "filePath", String.class);
        requireField(missing, installParams, "trusted", boolean.class);
        requireField(missing, installParams, "iconDrawable", Drawable.class);
        requireField(missing, installParams, "requiredPlugins", List.class);
        requireField(missing, installParams, "bundledPackages", List.class);
        requireField(missing, installParams, "blockedTitle", String.class);
        requireField(missing, installParams, "blockedSubtitle", String.class);

        requireStaticField(missing, ExteraConfig.class, "pluginsEngine", boolean.class);
        requireStaticField(missing, ExteraConfig.class, "pluginsSafeMode", boolean.class);
        requireStaticField(missing, ExteraConfig.class, "pluginsDevMode", boolean.class);
        requireStaticField(missing, ExteraConfig.class, "pluginsUnknownSources", boolean.class);
        requireStaticField(missing, ExteraConfig.class, "pluginsStaticAnalysis", boolean.class);
        requireStaticField(missing, ExteraConfig.class, "pinnedPlugins", Set.class);
        requireMethod(missing, ExteraConfig.class, "initialize", Context.class);

        requireStaticField(missing, ApplicationLoader.class, "applicationContext", Context.class);
        requireStaticField(missing, org.telegram.messenger.BuildVars.class, "BUILD_VERSION", int.class);
        requireStaticField(missing, org.telegram.messenger.BuildVars.class, "BUILD_VERSION_STRING", String.class);

        requireField(missing, PluginsController.class, "plugins", ConcurrentHashMap.class);
        requireField(missing, PluginsController.class, "engines", ConcurrentHashMap.class);
        requireField(missing, PluginsController.class, "pluginsDir", File.class);
        requireField(missing, PluginsController.class, "preferences", SharedPreferences.class);
        requireField(missing, PluginsController.class, "settings", ConcurrentHashMap.class);
        requireField(missing, PluginsController.class, "watchdog", PluginsWatchdog.class);
        requireField(missing, PluginsController.class, "updateNotificationRunnable", Runnable.class);

        requireStaticMethod(missing, PluginsController.class, "getInstance");
        requireStaticMethod(missing, PluginsController.class, "getEngines");
        requireStaticMethod(missing, PluginsController.class, "registerEngine",
                String.class, PluginsController.PluginsEngine.class);
        requireStaticMethod(missing, PluginsController.class, "unregisterEngine",
                String.class, PluginsController.PluginsEngine.class);
        requireStaticMethod(missing, PluginsController.class, "runOnPluginsQueue", Runnable.class);
        requireMethod(missing, PluginsController.class, "configure", Context.class);
        requireMethod(missing, PluginsController.class, "init", Runnable.class);
        requireMethod(missing, PluginsController.class, "shutdown", Runnable.class);
        requireMethod(missing, PluginsController.class, "cleanupPlugin", String.class);
        requireMethod(missing, PluginsController.class, "loadPluginSettings", String.class);
        requireMethod(missing, PluginsController.class, "notifyPluginsChanged");

        Class<?> engine = PluginsController.PluginsEngine.class;
        if (!engine.isInterface()) {
            missing.add(engine.getName() + " must be an interface");
        }
        requireMethod(missing, engine, "isPlugin", File.class, MessageObject.class);
        requireMethod(missing, engine, "parsePluginMetadata", String.class);
        requireMethod(missing, engine, "isEngineAvailable");
        requireMethod(missing, engine, "init", Runnable.class);
        requireMethod(missing, engine, "checkDevServer");
        requireMethod(missing, engine, "shutdown", Runnable.class);
        requireMethod(missing, engine, "setPluginEnabled", String.class, boolean.class, Utilities.Callback.class);
        requireMethod(missing, engine, "deletePlugin", String.class, Utilities.Callback.class);
        requireMethod(missing, engine, "getPluginPath", String.class);
        requireMethod(missing, engine, "canOpenInExternalApp");
        requireMethod(missing, engine, "openInExternalApp", String.class);
        requireMethod(missing, engine, "sharePlugin", String.class);
        requireMethod(missing, engine, "loadPluginSettings", String.class);
        requireMethod(missing, engine, "getPluginSetting", String.class, String.class, Object.class);
        requireMethod(missing, engine, "setPluginSetting", String.class, String.class, Object.class);
        requireMethod(missing, engine, "clearPluginSettings", String.class);
        requireMethod(missing, engine, "getAllPluginSettings", String.class);
        requireMethod(missing, engine, "executeOnAppEvent", String.class);
        requireMethod(missing, engine, "executePreRequestHook", String.class, int.class, TLObject.class, String.class);
        requireMethod(missing, engine, "executePostRequestHook",
                String.class, int.class, TLObject.class, TLRPC.TL_error.class, String.class);
        requireMethod(missing, engine, "executeUpdateHook",
                String.class, int.class, TLRPC.Update.class, String.class);
        requireMethod(missing, engine, "executeUpdatesHook",
                String.class, int.class, TLRPC.Updates.class, String.class);
        requireMethod(missing, engine, "executeSendMessageHook",
                int.class, SendMessagesHelper.SendMessageParams.class, String.class);
        requireMethod(missing, engine, "showInstallDialog",
                BaseFragment.class, InstallPluginBottomSheet.PluginInstallParams.class);
        requireMethod(missing, engine, "loadPluginFromFile",
                String.class, Plugin.class, Utilities.Callback.class, PipController.InstallerDelegate.class);
        requireMethod(missing, engine, "openPluginSettings", String.class, BaseFragment.class);
        requireMethod(missing, engine, "openPluginSettings", Plugin.class, BaseFragment.class);
        requireMethod(missing, engine, "openPluginSetting", Plugin.class, String.class, BaseFragment.class);
        requireMethod(missing, engine, "openPluginSetting", String.class, String.class, BaseFragment.class);

        requireMethod(missing, IntentsController.class, "handleIntent", Intent.class);
        requireMethod(missing, AppUtils.class, "log", String.class);
        requireMethod(missing, AppUtils.class, "log", Throwable.class);
        requireMethod(missing, AppUtils.class, "log", String.class, Throwable.class);
        requireMethod(missing, PluginsHooks.class, "executePreRequestHook", String.class, int.class, TLObject.class);
        requireMethod(missing, PluginsHooks.class, "executeUpdateHook",
                String.class, int.class, TLRPC.Update.class);

        requireMethodReturning(missing, engine, "isPlugin", boolean.class,
                File.class, MessageObject.class);
        requireMethodReturning(missing, engine, "parsePluginMetadata", Map.class, String.class);
        requireMethodReturning(missing, engine, "isEngineAvailable", boolean.class);
        requireMethodReturning(missing, engine, "getPluginPath", String.class, String.class);
        requireMethodReturning(missing, engine, "canOpenInExternalApp", boolean.class);
        requireMethodReturning(missing, engine, "loadPluginSettings", List.class, String.class);
        requireMethodReturning(missing, engine, "getPluginSetting", Object.class,
                String.class, String.class, Object.class);
        requireMethodReturning(missing, engine, "getAllPluginSettings", Map.class, String.class);
        requireMethodReturning(missing, engine, "executePreRequestHook", PluginsController.HookResult.class,
                String.class, int.class, TLObject.class, String.class);
        requireMethodReturning(missing, engine, "executePostRequestHook", PluginsController.HookResult.class,
                String.class, int.class, TLObject.class, TLRPC.TL_error.class, String.class);
        requireMethodReturning(missing, engine, "executeUpdateHook", PluginsController.HookResult.class,
                String.class, int.class, TLRPC.Update.class, String.class);
        requireMethodReturning(missing, engine, "executeUpdatesHook", PluginsController.HookResult.class,
                String.class, int.class, TLRPC.Updates.class, String.class);
        requireMethodReturning(missing, engine, "executeSendMessageHook", PluginsController.HookResult.class,
                int.class, SendMessagesHelper.SendMessageParams.class, String.class);
        requireMethodReturning(missing, PluginsHooks.class, "executePreRequestHook", TLObject.class,
                String.class, int.class, TLObject.class);
        requireMethodReturning(missing, PluginsHooks.class, "executePostRequestHook",
                PluginsHooks.PostRequestResult.class,
                String.class, int.class, TLObject.class, TLRPC.TL_error.class);
        requireMethodReturning(missing, PluginsHooks.class, "executeUpdateHook", TLRPC.Update.class,
                String.class, int.class, TLRPC.Update.class);
        requireMethodReturning(missing, PluginsHooks.class, "executeUpdatesHook", TLRPC.Updates.class,
                String.class, int.class, TLRPC.Updates.class);
        requireMethodReturning(missing, PluginsHooks.class, "executeSendMessageHook",
                SendMessagesHelper.SendMessageParams.class,
                int.class, SendMessagesHelper.SendMessageParams.class);

        return missing.isEmpty()
                ? Collections.emptyList()
                : Collections.unmodifiableList(missing);
    }

    private static void requireClass(List<String> missing, String name) {
        try {
            Class.forName(name);
        } catch (Throwable error) {
            missing.add("class " + name);
        }
    }

    private static void requireField(
            List<String> missing, Class<?> owner, String name, Class<?> expectedType) {
        try {
            Field field = owner.getField(name);
            if (!expectedType.isAssignableFrom(field.getType())) {
                missing.add(owner.getName() + "." + name + " type " + expectedType.getName());
            }
        } catch (Throwable error) {
            missing.add(owner.getName() + "." + name);
        }
    }

    private static void requireStaticField(
            List<String> missing, Class<?> owner, String name, Class<?> expectedType) {
        try {
            Field field = owner.getField(name);
            Class<?> actualType = boxIfPrimitive(field.getType());
            Class<?> requiredType = boxIfPrimitive(expectedType);
            if (!Modifier.isStatic(field.getModifiers())
                    || !requiredType.isAssignableFrom(actualType)) {
                missing.add(owner.getName() + "." + name + " static " + expectedType.getName());
            }
        } catch (Throwable error) {
            missing.add(owner.getName() + "." + name);
        }
    }

    private static Class<?> boxIfPrimitive(Class<?> type) {
        if (type == boolean.class) return Boolean.class;
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        if (type == float.class) return Float.class;
        if (type == double.class) return Double.class;
        if (type == short.class) return Short.class;
        if (type == byte.class) return Byte.class;
        if (type == char.class) return Character.class;
        return type;
    }

    private static void requireConstructor(
            List<String> missing, Class<?> owner, Class<?>... parameterTypes) {
        try {
            owner.getConstructor(parameterTypes);
        } catch (Throwable error) {
            missing.add(owner.getName() + " constructor");
        }
    }

    private static void requireMethodReturning(
            List<String> missing,
            Class<?> owner,
            String name,
            Class<?> expectedReturnType,
            Class<?>... parameterTypes) {
        try {
            Method method = owner.getMethod(name, parameterTypes);
            if (method.getReturnType() != expectedReturnType) {
                missing.add(owner.getName() + "#" + name + " return type "
                        + expectedReturnType.getName() + " (found "
                        + method.getReturnType().getName() + ")");
            }
        } catch (Throwable error) {
            missing.add(owner.getName() + "#" + name);
        }
    }

    private static void requireMethod(
            List<String> missing, Class<?> owner, String name, Class<?>... parameterTypes) {
        try {
            Method method = owner.getMethod(name, parameterTypes);
            if (method == null) {
                missing.add(owner.getName() + "#" + name);
            }
        } catch (Throwable error) {
            missing.add(owner.getName() + "#" + name);
        }
    }

    private static void requireStaticMethod(
            List<String> missing, Class<?> owner, String name, Class<?>... parameterTypes) {
        try {
            Method method = owner.getMethod(name, parameterTypes);
            if (!Modifier.isStatic(method.getModifiers())) {
                missing.add(owner.getName() + "#" + name + " must be static");
            }
        } catch (Throwable error) {
            missing.add(owner.getName() + "#" + name);
        }
    }
}

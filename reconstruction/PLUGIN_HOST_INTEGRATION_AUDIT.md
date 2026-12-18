# Opexless / ExteraGram host integration audit

Date: 2026-12-18

This audit is based on the immutable Opexgram 13.4.6-beta11 APK, the actual Apktool Smali output, the partial JADX Java output, and the pinned ExteraGram source revision b4d852f48f2734a0bee1a74a0939be621612262a. It is a host-integration map, not a claim that the hooks or production bridge have already been implemented.

## 1. Source and decompilation provenance

- Source APK package: com.opexgram.messenger.
- Source version: 13.4.6-beta11.
- Source build number: 74219.
- APK SHA-256: 41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451.
- APK inventory: 7,565 ZIP entries; 232,338,753 uncompressed bytes; five DEX files; 16 native libraries for four ABIs.
- Android manifest application class: org.telegram.messenger.ApplicationLoaderImpl, which extends org.telegram.messenger.ApplicationLoader.
- Reverse-engineering workflow: [run 50290569050](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50290569050). Its artifact is [opexgram-13.4.6-beta11-reverse-engineering](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50290569050/artifacts/17224122781).

Apktool 3.0.3 decoded the manifest, resources and all five DEX files to Smali. JADX 1.5.7 generated 13,851 Java files but returned jadx_exit_code=3 with 222 method-level decompilation errors. Therefore, Java is an analysis aid only. For methods that JADX failed to reconstruct, the decoded Smali is authoritative.

The artifact itself is not committed to Git. The original APK remains unchanged.

## 2. Startup and application context

The manifest declares the application class org.telegram.messenger.ApplicationLoaderImpl. ApplicationLoaderImpl extends ApplicationLoader. The latter owns the static applicationContext and the application startup lifecycle.

ApplicationLoader.postInitApplication() is a public static method. Its first guard checks both applicationInited and applicationContext != null, then marks initialization complete and proceeds with native libraries, locale, connectivity and app controllers. This is a more appropriate lifecycle boundary for a plugin-services bootstrap than arbitrary Activity creation, but the exact insertion location still requires a main-process guard and ordering review.

The pinned ExteraGram source uses ExteraServices.startServices() after its own configuration initialization. That function is guarded by an AtomicBoolean, initializes supporting services, then calls PluginsController.getInstance().init(pluginsSafeMode) and dispatches APP_START and, when appropriate, APP_RESUME.

Opexless does not contain ExteraGram's configuration/service classes. Do not copy this call verbatim before implementing the host API and verifying startup ordering.

## 3. Mandatory SDK compatibility gap: BuildVars.BUILD_VERSION

The source APK's org.telegram.messenger.BuildVars contains BUILD_VERSION_STRING, set to "13.4.6-beta11", but it does not contain the integer field BUILD_VERSION:I.

The pinned ExteraGram plugins-pysdk/src/_sdk_version.py imports org.telegram.messenger.BuildVars and reads BuildVars.BUILD_VERSION when it initializes the SDK version gate. It also uses that numeric value to choose version-specific hook behaviour and to decide whether to initialize Elyx. The target Opexless build is 74219, which is above the SDK's Elyx activation threshold.

Consequences:

- The current PythonPluginsEngine skeleton cannot successfully call the real upstream _sdk_version.__start__() against the unmodified source APK.
- Setting X.BUILD_VERSION = 74219 in the isolated Python import probe only tests import guards. It does not create the missing Java static field and must not be presented as production compatibility.
- A production integration must provide the expected integer field through a deliberately tested bytecode patch to BuildVars.smali, or maintain a narrowly scoped, explicitly documented SDK compatibility patch. It must not pretend the field already exists.
- First test that change in the disposable probe APK. Do not alter the primary com.opexless.dev APK yet.

The APK also lacks the ExteraGram com.exteragram.messenger.ExteraConfig, PluginsController and plugin hook adapter classes. Those are host compatibility code to be implemented; they are not present in the original application.

## 4. Confirmed Telegram host methods

The following JVM descriptors were confirmed in the decoded Smali from the source APK. Keep the full descriptors when writing a bridge or a patch; do not rely on simplified Java signatures.

| Purpose | Class and method | Exact descriptor | Visibility / source status |
|---|---|---|---|
| Request pre-hook | org.telegram.tgnet.ConnectionsManager.sendRequestInternal | (Lorg/telegram/tgnet/TLObject;Lorg/telegram/tgnet/RequestDelegate;Lorg/telegram/tgnet/RequestDelegateTimestamp;Lorg/telegram/tgnet/QuickAckDelegate;Lorg/telegram/tgnet/WriteToSocketDelegate;IIIZI)V | private; Smali lines 5326–5830 in apktool/smali/org/telegram/tgnet/ConnectionsManager.smali |
| Request response/error path | ConnectionsManager.lambda$sendRequestInternal$9 | (Lorg/telegram/tgnet/TLObject;IJLorg/telegram/tgnet/RequestDelegate;Lorg/telegram/tgnet/RequestDelegateTimestamp;Lorg/telegram/tgnet/QuickAckDelegate;Lorg/telegram/tgnet/WriteToSocketDelegate;IIZIJILjava/lang/String;IJJI)V | private synthetic; deserializes the response or constructs TL_error, then performs existing delegate/network bookkeeping |
| One update | org.telegram.messenger.MessagesController.processUpdateArray | (Ljava/util/ArrayList;Ljava/util/ArrayList;Ljava/util/ArrayList;ZI)Z | public; Smali lines 173317–182386; JADX failed to decompile this method |
| Updates container | org.telegram.messenger.MessagesController.processUpdates | (Lorg/telegram/tgnet/TLRPC$Updates;Z)V | public; Smali lines 182388–187772 |
| Send message | org.telegram.messenger.SendMessagesHelper.sendMessage | (Lorg/telegram/messenger/SendMessagesHelper$SendMessageParams;)V | public; actual overload exists; JADX failed to reconstruct the method body |

The request entrypoint contains existing bot-method guards, callback setup, native buffer allocation and request serialization. Its callback method contains response deserialization, error construction, connection-state handling, delegate callbacks and cleanup. A hook patch must preserve all of these paths, including stage-queue delivery and error semantics.

The update-array method is very large (locals 89) and has distinct empty-list and per-update branches. The updates-container method performs its own type checks and iteration. Do not place a blanket early return where it could skip existing account/user/chat bookkeeping.

The send-message overload starts by reading a large number of fields from SendMessageParams. The plugin hook must run before those values are copied into local registers if it is allowed to replace the object. A null result must cancel sending exactly as the pinned SDK contract specifies.

No hooks have been inserted into these methods yet.

## 5. Settings and installed-plugin manager entrypoint

The actual SettingsActivity Smali exposes:

- createView(Landroid/content/Context;)Landroid/view/View;
- onClick(Lorg/telegram/ui/Components/UItem;Landroid/view/View;IFF)V.

The latter is private. This is the existing settings-row click handler. A future manager entry should use the current UItem/row construction pattern and route to an Opexless plugin-manager Activity/fragment. Do not add a catalogue/repository browser: the product requirement is management of already-installed plugins only.

The manager UI is not part of this audit's implementation.

## 6. Required ExteraGram compatibility surface

The pinned ExteraGram source provides the reference shape:

- ExteraConfig.kt is compiled with @file:JvmName("ExteraConfig"); pluginsSafeMode is a top-level Kotlin property exposed by generated static getter/setter methods.
- PluginsController is a singleton-backed controller with static getInstance() and getEngines(), a nested PluginsEngine interface, pluginsDir, preferences, plugin registry, settings registry, hooks, queue and cleanup operations.
- PluginsController.cleanupPlugin(String) removes hooks, invalidates settings and removes menu items for the plugin. This is the method referenced by the SDK's unload hook.
- PythonPluginsEngine implements PluginsController.PluginsEngine.
- ExteraServices.startServices() initializes the controller and dispatches APP_START/APP_RESUME events only after the app configuration is ready.
- The Elyx engine subclasses PluginsController.PluginsEngine through the Python-to-Java proxy layer and relies on plugin models, hook interfaces, settings models, UI/activity classes, file installation components, PipController, Xposed, DexMaker and MVEL.

A thin class that only exposes cleanupPlugin(String) is not sufficient for full .plugin + .elyx compatibility. The complete pinned PluginsEngine contract and the modules imported by elyxcore._plugin_engine need an explicit compatibility map before implementation.

## 7. Next implementation sequence

1. Add and verify the missing BuildVars.BUILD_VERSION integer field in the disposable probe bytecode only. Confirm SDK version gating uses the immutable build number 74219.
2. Build the first real host compatibility layer: ExteraConfig, PluginsController singleton/engine registry, nested PluginsEngine contract, plugin model, PyMethodHook and ClassProxy, backed only by actual Opexless/Telegram classes. Keep all test stubs out of release sources.
3. Run real _sdk_version.__start__() in the probe, including Xposed hook registration and Elyx setup. A pass must show the exact hook classes and method targets were resolved against the target DEX.
4. Add isolated tests for pre/post request hooks, container/update hooks and send-message hooks, preserving cancellation, callback queue, error and cleanup semantics.
5. Add a real .plugin load/enable/disable/unload cycle and settings persistence; separately test Elyx load/enable/unload and its requirements lifecycle.
6. Only after these tests, design a reproducible DEX merge/rebuild step. Keep the primary Opexless APK and original DEX untouched until the integration path is repeatable.

Current status: Python runtime, SDK import/metadata parser, production SDK archive installer, source skeleton compilation and fail-closed host readiness have passed on the disposable Android emulator. Production _sdk_version.__start__(), real Telegram method hooks, plugin lifecycle and Elyx runtime are not yet verified.

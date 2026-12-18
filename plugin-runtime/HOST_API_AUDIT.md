# Opexless Host API audit — Stage 2

Audit date: 2026-12-18  
Target APK: Opexgram 13.4.6-beta11, versionCode 74219  
Target package after rebrand: `com.opexless.dev`  
Pinned ExteraGram source revision: `b4d852f48f2734a0bee1a74a0939be621612262a`  
Pinned Python SDK: `1.4.6.5`

## 1. Evidence and scope

The audit used the original reverse-engineering artifact from GitHub Actions run [50135335355](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50135335355), artifact [17152783438](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50135335355/artifacts/17152783438). The archive contains Apktool Smali for all five DEX files and JADX Java-like output. The original APK SHA-256 recorded by the reconstruction pipeline is:

`41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451`

This is a descriptor and class-presence audit, not a claim that JADX output is compilable source. Smali remains authoritative for method descriptors and bytecode control flow. The source-only upstream snapshots under `third_party/exteragram/` remain untouched.

## 2. First concrete incompatibility: BuildVars

The pinned SDK's `_sdk_version.py` reads:

- `org.telegram.messenger.BuildVars.BUILD_VERSION` as an integer to decide safe-mode compatibility and whether to initialize Elyx.
- `org.telegram.messenger.BuildVars.BUILD_VERSION_STRING` for version-facing plugin checks.

The Opexgram APK contains `BuildVars.BUILD_VERSION_STRING`, initialized to `13.4.6-beta11`, but **does not contain `BUILD_VERSION:I`**. The APK versionCode is `74219`. Therefore the current SDK cannot safely execute `_sdk_version.__start__()` against the unmodified host: the integer field lookup will fail before the full SDK startup completes.

Required compatibility change: add the integer `BUILD_VERSION` field to the existing `org.telegram.messenger.BuildVars` class and initialize it from the verified app versionCode (74219). Do not create a second `BuildVars` class. Keep `BUILD_VERSION_STRING` unchanged.

The SDK also reads `com.exteragram.messenger.ExteraConfig.pluginsSafeMode` and the logging path reads `ExteraConfig.pluginsDevMode`. Neither the ExteraGram class nor those fields exist in the Opexgram DEX. Opexless needs a real settings-backed compatibility class, not a probe stub.

## 3. Host class presence

### Existing Telegram classes in the original DEX

The following classes are present in the original APK and can be reused after checking each method/field descriptor used by the SDK:

- `org.telegram.messenger.ApplicationLoader`
- `org.telegram.messenger.BuildVars`
- `org.telegram.messenger.AndroidUtilities`
- `org.telegram.messenger.FileLoader`
- `org.telegram.messenger.MessageObject`
- `org.telegram.messenger.MessagesController`
- `org.telegram.messenger.MessagesStorage`
- `org.telegram.messenger.NotificationCenter`
- `org.telegram.messenger.SendMessagesHelper`
- `org.telegram.messenger.UserConfig`
- `org.telegram.messenger.Utilities`
- `org.telegram.messenger.FileLog`
- `org.telegram.messenger.SharedConfig`
- `org.telegram.tgnet.ConnectionsManager`
- `org.telegram.tgnet.TLObject`
- `org.telegram.tgnet.TLRPC`
- `org.telegram.ui.ActionBar.BaseFragment`
- `org.telegram.ui.ActionBar.Theme`
- `org.telegram.ui.Cells.ChatMessageCell`
- `org.telegram.ui.Components.MediaActionDrawable`
- `org.telegram.ui.LaunchActivity`

Verified useful host anchors:

- `ApplicationLoader.applicationContext` exists as a static volatile `Context`.
- `ApplicationLoader.getFilesDirFixed(): File` exists.
- `BuildVars.BUILD_VERSION_STRING` exists; `BuildVars.BUILD_VERSION` does not.
- `UserConfig.selectedAccount` and the Telegram account/controller classes are part of the original DEX.
- `FileLog` exists and can back the Opexless logging adapter.

### Missing ExteraGram compatibility classes

The original DEX has no definitions for these required plugin-facing classes:

- `com.exteragram.messenger.ExteraConfig`
- `com.exteragram.messenger.plugins.PluginsController`
- `com.exteragram.messenger.plugins.PluginsConstants`
- `com.exteragram.messenger.plugins.Plugin`
- `com.exteragram.messenger.plugins.utils.ClassProxy`
- `com.exteragram.messenger.utils.AppUtils`
- `com.exteragram.messenger.utils.IntentsController`
- `com.exteragram.messenger.plugins.hooks.*`
- `com.exteragram.messenger.plugins.models.*`
- `com.exteragram.messenger.plugins.pip.PipController`
- `com.exteragram.messenger.plugins.ui.*`
- `com.exteragram.messenger.plugins.ui.components.*`
- `com.exteragram.messenger.plugins.xposed.PyMethodHook`
- `com.exteragram.messenger.plugins.xposed.PyMethodReplacement`

These are not satisfied by the disposable probe's same-named Java stubs. The production implementation must provide real controller, lifecycle, settings, hook ownership, UI delegates and file operations backed by Opexless.

### Runtime dependencies absent from the original DEX

The original APK also does not define the following classes:

- Chaquopy: `com.chaquo.python.Python`, `PyObject`, and related runtime classes.
- Xposed-compatible API: `de.robv.android.xposed.XposedBridge`, `XC_MethodHook`, and related classes.
- ExteraHook: `com.exteragram.hook.ExteraHook`, `HookTarget`, `Interceptor`, and related types.
- DexMaker: `com.android.dx.DexMaker` and its API.
- MVEL: `org.mvel2.MVEL`.
- AndroidX Core: `androidx.core.content.ContextCompat`.

These dependencies are present in the isolated Gradle probe's dependency graph, but are not part of the original production APK. A successful probe build does not make them available to `com.opexless.dev`. Their DEX, resources, native libraries and ABI-specific files need a separately validated packaging/merge plan.

## 4. SDK startup dependency chain

At app build 74219, the intended upstream call path is:

1. `_sdk_version.__start__()`
2. `check_safemode()` — reads `ExteraConfig.pluginsSafeMode` and `BuildVars.BUILD_VERSION`.
3. `setup_hooks()` — resolves `PluginsController`, `XposedBridge`, `PyMethodHook`; registers cleanup hook(s).
4. Since 74219 is at or above 66999, imports `elyxcore` and calls `elyxcore._setup()`.
5. `elyxcore._engine._setup()` imports and creates `ElyxEngine`.
6. Elyx import-time dependencies include `PluginsController`, `Plugin`, `PluginsHooks`, settings models, `PipController`, plugin UI/delegate classes, `PyMethodHook`, XposedBridge, MVEL, AndroidX Core, Telegram classes, and the SDK's Java proxy helpers.

This means a Python-only or `BasePlugin`-import-only test is insufficient. The first production-host acceptance test must execute the real `__start__()` with the full import-time host surface and prove Elyx setup returns successfully.

## 5. Confirmed Telegram host entrypoint descriptors

The original APK contains these exact Smali methods:

| Purpose | Exact method descriptor | Visibility |
|---|---|---|
| Request pipeline | `ConnectionsManager.sendRequestInternal(TLObject, RequestDelegate, RequestDelegateTimestamp, QuickAckDelegate, WriteToSocketDelegate, int, int, int, boolean, int): void` | private |
| Single update | `MessagesController.processUpdateArray(ArrayList, ArrayList, ArrayList, boolean, int): boolean` | public |
| Updates container | `MessagesController.processUpdates(TLRPC.Updates, boolean): void` | public |
| Send message | `SendMessagesHelper.sendMessage(SendMessageParams): void` | public |

The exact Smali descriptors are:

```text
Lorg/telegram/tgnet/ConnectionsManager;->sendRequestInternal(Lorg/telegram/tgnet/TLObject;Lorg/telegram/tgnet/RequestDelegate;Lorg/telegram/tgnet/RequestDelegateTimestamp;Lorg/telegram/tgnet/QuickAckDelegate;Lorg/telegram/tgnet/WriteToSocketDelegate;IIIZI)V

Lorg/telegram/messenger/MessagesController;->processUpdateArray(Ljava/util/ArrayList;Ljava/util/ArrayList;Ljava/util/ArrayList;ZI)Z

Lorg/telegram/messenger/MessagesController;->processUpdates(Lorg/telegram/tgnet/TLRPC$Updates;Z)V

Lorg/telegram/messenger/SendMessagesHelper;->sendMessage(Lorg/telegram/messenger/SendMessagesHelper$SendMessageParams;)V
```

No ExteraGram plugin dispatch calls are present in these original methods. The host integration therefore needs explicit, carefully placed Opexless dispatch calls. The request hook must run before TLObject serialization; update hooks must preserve the original update ordering and processing queues; send-message hooks must preserve all fields and cancellation semantics of `SendMessageParams`. Post-request interception belongs at the response/error delivery path, not at request serialization.

The full method bodies, try/catch regions, queue dispatch and callback ownership must be rechecked immediately before any Smali patch. Descriptors alone do not authorize a patch offset.

## 6. Required Opexless implementation layers

The host port should be split so the Python SDK does not depend on UI code during basic startup:

1. **Compatibility primitives:** add the missing integer build field to the existing BuildVars; implement settings-backed ExteraConfig; implement AppUtils logging against FileLog; port ClassProxy against the pinned DexMaker/MVEL APIs.
2. **Runtime controller:** implement the plugin registry, serial plugin queue, lifecycle state, settings persistence, event hooks, hook ownership and cleanup. Keep the public JVM method names/signatures expected by the pinned SDK.
3. **Hook adapters:** implement PyMethodHook/PyMethodReplacement and Xposed/ExteraHook adapters. Verify hook installation, callback dispatch, unhook and plugin-scoped cleanup on-device.
4. **Elyx bootstrap surface:** implement the models, PipController contract, UI/delegate contracts and Intent bridge required by Elyx imports. UI actions must route to Opexless screens; no public plugin catalog/repository browser is in scope.
5. **Telegram pipeline adapters:** insert and test pre/post request, single-update, updates-container and send-message dispatch at the exact methods listed above.
6. **Acceptance probes:** run real `__start__()`; load/enable/disable/unload a minimal `.plugin`; separately load/enable/unload an actual `.elyx`; verify settings persistence, hooks, queue behavior, rollback and cleanup.

## 7. Build boundary and safety

- Do not copy the disposable probe's `com.exteragram.*` or `org.telegram.*` stubs into the production APK.
- Do not add a second copy of any existing `org.telegram.*` class.
- Do not modify the main APK or its five original DEX files while the compatibility layer is still incomplete.
- Keep the original Apktool/JADX artifact immutable and use it as the reference for class and descriptor validation.
- The current primary build is an Apktool rebrand/rebuild workflow, not a reconstructed Gradle application. A reproducible DEX/dependency/native-library merge path is a separate required gate before shipping the runtime.

## 8. Audit conclusion

The original Telegram host classes needed for client data, account access, UI, file handling and request/update/send-message pipelines are present. The ExteraGram plugin host namespace, plugin controller, Python bridge classes, Xposed-compatible hook layer, ExteraHook, Chaquopy, DexMaker and MVEL are absent from the original APK. In addition, the pinned SDK expects `BuildVars.BUILD_VERSION`, which the Opexgram APK does not expose.

The next implementation unit is therefore not a UI screen. It is the compatibility/runtime foundation: BuildVars compatibility, ExteraConfig/AppUtils, the real PluginsController API, hook adapters and Elyx import surface. Only after these compile against the pinned dependencies and pass the standalone emulator tests should the host pipeline be patched.


## 9. Cross-check against the pinned upstream Android source

The following source files were fetched directly from the same upstream commit recorded above. This confirms the compatibility surface rather than relying on class names inferred from Python imports:

- [Upstream BuildVars.java](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/main/java/org/telegram/messenger/BuildVars.java) declares `public static int BUILD_VERSION` and initializes it from `BuildConfig.VERSION_CODE`; it also declares `BUILD_VERSION_STRING` from `BuildConfig.VERSION_NAME`. Opexless must reproduce those two values from its own version metadata, not copy ExteraGram's app identity or API credentials.
- [Upstream ExteraConfig.kt](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/main/java/com/exteragram/messenger/ExteraConfig.kt) uses `@file:JvmName("ExteraConfig")` and exposes `pluginsEngine`, `pluginsDevMode`, `pluginsSafeMode`, `pluginsCompactView`, `pluginsPySdkAutoUpdate`, `pluginsPySdkBetaVersions`, `pluginsDisableArtOpts`, `pluginsUnknownSources`, `pluginsStaticAnalysis`, and `pinnedPlugins`. For the SDK bootstrap, the mandatory reads are `pluginsSafeMode` and `pluginsDevMode`; the rest are needed as the controller/UI scope expands.
- [Upstream AppUtils.java](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/main/java/com/exteragram/messenger/utils/AppUtils.java) exposes `log(String)`, `log(Throwable)`, and `log(String, Throwable)`. The SDK bootstrap's failure path calls `AppUtils.log(String)`; the proxy helper also calls the two-argument overload.
- [Upstream IntentsController.kt](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/main/java/com/exteragram/messenger/utils/IntentsController.kt) is a Kotlin `object` and exposes instance method `handleIntent(Intent): boolean`. The SDK reflectively hooks this exact method. A placeholder class without the actual intent dispatch point is not compatible; Opexless must add the dispatch call to its real intent entry flow or implement an equivalent adapter with the same method semantics.
- [Upstream PluginsController.kt](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/PluginsController.kt) is the authoritative JVM API contract for plugin registry, settings, event hooks, Xposed hooks, partial hooks, menu items, and engine delegation.

The upstream `ExteraConfig.kt` and `AppUtils.java` are broad app-wide utilities with many unrelated ExteraGram dependencies. They should not be copied wholesale into Opexless. Implement the narrow SDK-required compatibility surface first, backed by Opexless preferences and FileLog, then add additional methods only when the pinned SDK or host snapshot demonstrably calls them.


## 10. Bytecode insertion anchors identified in the original Smali

The first pass through the actual method bodies identified logical hook boundaries. These are source line references in the reverse-engineering artifact's Apktool output, not hard-coded patch offsets; re-evaluate them after every rebuild.

- **Pre-request:** `ConnectionsManager.smali`, `sendRequestInternal`, around lines 5538–5557. The existing bot/request skip logic has completed; `:cond_3` leads directly into `NativeByteBuffer` allocation and `TLObject.serializeToStream`. The plugin pre-request adapter belongs before serialization and must replace the request object used by the remaining method. A null result must use the existing stage-queue callback contract rather than invoking a callback on an arbitrary thread.
- **Post-request:** `ConnectionsManager.smali`, `lambda$sendRequestInternal$8`, around lines 3447–3468. This helper delivers either `RequestDelegate.run(response, error)` or `RequestDelegateTimestamp.run(response, error, timestamp)`. Post-request transformation must occur before either callback and must preserve the correct callback variant and timestamp.
- **Updates container:** `MessagesController.smali`, `processUpdates`, begins at line 182388. The method first inspects/removes message-ID updates and may post work to the storage queue. The container hook must be placed before that mutation/queue path, and a cancelled or replaced container must not bypass required queue/callback semantics.
- **Single update:** `MessagesController.smali`, `processUpdateArray`, loop label `:goto_6` at line 173585. The item is loaded and cast to `TLRPC.Update` at line 173599, immediately before the existing per-update dispatch. The hook belongs after the cast and before type dispatch; a null result must skip only that update while preserving the loop index and the surrounding batch.
- **Send message:** `SendMessagesHelper.smali`, `sendMessage(SendMessageParams)`, begins at line 89400. The parameter is copied into local `v0` at line 89405 and its first field is read at line 89408. The send hook belongs between those instructions. A replacement must update both the parameter register/local used by the remainder of the method; a null result must return before any message side effects.

The four anchors above are now grounded in the original Smali. The post-request helper and the storage/stage queues are especially sensitive: do not implement them as generic callbacks on the Python thread.


## 11. BuildVars compatibility patch — assembled and round-trip verified

The idempotent patch helper is now in `tools/patch_plugin_sdk_buildvars.py`. It changes only an Apktool-decoded working tree and requires the caller to supply the versionCode verified from the APK. It adds `BUILD_VERSION:I` to the existing class and initializes it to the supplied value while preserving `BUILD_VERSION_STRING`.

GitHub Actions run [50291956037](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50291956037) completed successfully:

- Verified the immutable original APK SHA-256 before decoding.
- Decoded with pinned Apktool 3.0.3.
- Applied the patch and ran it a second time to verify idempotency.
- Rebuilt the isolated unsigned APK.
- Decoded the rebuilt APK again and verified the new field and initializer survived the DEX round-trip.
- Confirmed the version name remained `13.4.6-beta11` and all five original DEX files remained present.

Validation artifact: [17224576188](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50291956037/artifacts/17224576188).

This is a test-only rebuilt APK. The production APK, original release artifact and `main` branch were not modified.

## 12. First production compatibility primitives

Two real plugin-facing classes have now been added under `plugin-runtime/src/main/java/com/exteragram/messenger/`:

- `ExteraConfig` exposes the plugin flags read by the pinned SDK and persists them in an Opexless-owned SharedPreferences namespace. It does not import ExteraGram's app-wide preferences or unrelated configuration code.
- `utils/AppUtils` implements the upstream logging overloads. It forwards to the existing Telegram `FileLog` through reflection when present and falls back to Android Log in the standalone probe.

The disposable probe's former `AppUtils` stub was removed. The probe now initializes the real `ExteraConfig`, toggles the dev-mode preference through its setter, reads the static flags from Python, and calls the real `AppUtils.log` adapter. This verifies the actual Opexless compatibility classes rather than same-named test stubs. The updated emulator run is pending; do not treat these two primitives as a completed Host API or SDK startup.

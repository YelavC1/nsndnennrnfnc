# Plugin SDK Host Import Audit

**Pinned SDK:** ExteraGram Python SDK 1.4.6.5  
**Scope:** import-time JVM dependencies needed by the pinned Python/Elyx engines.  
**Status:** source audit only. This document does not claim that the original Opexgram APK lacks any listed class; the original APK DEX still has to be checked independently.

## Why this audit exists

The dependency probe deliberately contains lightweight Java shims for Telegram and ExteraGram types. A successful import in that APK proves that the Python SDK can resolve the names and descriptors exposed by those shims. It does **not** prove that the same names, methods, fields or runtime behavior exist in the reconstructed Opexless APK.

The production runtime lives under `plugin-runtime/src/main`. The disposable app shims live under `plugin-runtime-spike/app/src/main`. They must never be treated as production implementations.

## Elyx UI imports

The pinned `elyxcore._plugin_engine` imports the following ExteraGram UI surface:

| Class | Reference source in this repository | Production runtime source |
|---|---|---|
| `plugins.ui.PluginSettingsActivity` | [upstream at `b4d852f`](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/ui/PluginSettingsActivity.kt) | Not ported |
| `plugins.ui.PluginsActivity` | [upstream at `b4d852f`](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/ui/PluginsActivity.kt) | Not ported |
| `plugins.ui.PluginsInfoActivity` | [upstream at `b4d852f`](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/ui/PluginsInfoActivity.kt) | Not ported; probe-only stub |
| `plugins.ui.components.InstallPluginBottomSheet` | `third_party/exteragram-reference/.../components/InstallPluginBottomSheet.kt` | `PluginInstallParams` data contract includes the Elyx-populated fields; no confirmation UI |
| `plugins.ui.components.PluginCellDelegate` | `third_party/exteragram-reference/.../components/PluginCellDelegate.kt` | Exact Java interface ported under production runtime; manager actions are supplied by the future screen delegate |
| `plugins.ui.components.PluginFileViewer` | [upstream at `b4d852f`](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/ui/components/PluginFileViewer.kt) | Production Java API ported; text/ZIP detection and external opening via host FileProvider are implemented; inline Markdown preview is deferred |
| `plugins.ui.components.PluginRequirementsView` | [upstream at `b4d852f`](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/ui/components/PluginRequirementsView.kt) | Production Java component ported; exact constructors, setter and PyPI parser methods are checked |
| `plugins.ui.components.RequiredPluginInfo` | No matching source file in the checked-in reference snapshot | Opexless compatibility data model with state constants, fields and `isSatisfied()` accessor |

The probe still supplies empty shims for `PluginSettingsActivity`, `PluginsActivity`, `PluginsInfoActivity` and `PluginFileViewer`. Their matching full sources were located in exteraGram commit `b4d852f48f2734a0bee1a74a0939be621612262a`, whose Python SDK version is 1.4.6.5. `PluginCellDelegate` and `PluginRequirementsView` are no longer probe shims: their exact contracts now exist in production Java and are checked by `PluginHostContract`. `PluginRequirementsView` also has runtime behavior tests for chip rendering and safe PyPI URL generation. These components do not implement the manager screens.

`RequiredPluginInfo` and the mutable fields of `InstallPluginBottomSheet.PluginInstallParams` now exist as production data contracts for the pinned Elyx SDK. `RequiredPluginInfo` exposes the `id`, version/download/name/state fields and the state constants; `PluginInstallParams` exposes `iconDrawable`, `requiredPlugins`, `bundledPackages`, `blockedTitle` and `blockedSubtitle`. This does not implement the install confirmation UI, plugin-requirement resolution or version policy; those remain separate work.

The production adapter also still has intentionally empty routes for `showInstallDialog`, `openPluginSettings` and `openPluginSetting`. Therefore the installed-plugin runtime slice must not be described as a completed manager UI.

## Telegram classes imported by the Python SDK

`client_utils.py` imports these host types:

- `org.telegram.messenger.AccountInstance`
- `AndroidUtilities`, `DispatchQueue`, `ImageLoader`, `MediaController`, `MessageObject`, `NotificationCenter`, `SendMessagesHelper`, `UserConfig`, `Utilities`
- `org.telegram.tgnet.RequestDelegate`, `TLObject`, `TLRPC`
- `org.telegram.ui.LaunchActivity`

Import-time declarations additionally reference:

- `NotificationCenter.NotificationCenterDelegate`
- `TLRPC.TL_photo`
- `TLRPC.TL_document`
- `TLRPC.TL_documentAttributeFilename`
- `TLRPC.TL_documentAttributeVideo`
- `TLRPC.TL_documentAttributeAudio`

The dependency probe has dedicated shims for these names. The current `PluginHostContract` checks only a subset of the outer Telegram classes and does not yet verify all the imported types or the nested TLRPC / NotificationCenter members. A green probe contract is consequently not a substitute for checking the real Telegram DEX.

`elyxcore._plugin_engine` adds further Telegram surface, including `LocaleController`, `LaunchActivity`, `BaseFragment` and `UItem`, plus `AndroidUtilities`, `MessageObject`, `SendMessagesHelper` and `Utilities`.

## Evidence from the immutable Opexgram APK

The reconstruction inventory for the pinned source APK (SHA-256 `41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451`) records five DEX files and 27,892 classes. Its plugin-specific descriptor scan reports `plugin_class_hits: 0` and `plugin_method_hits: 0`; the identified Opexgram surface lists no ExteraGram plugin classes.

This is strong evidence that the source APK is not already carrying the ExteraGram plugin host. The plugin runtime, its UI/API bridge and the ExteraGram-specific class names must therefore be supplied by Opexless during integration. The Telegram `org.telegram.*` classes are part of the base host, but their exact member descriptors still need to be verified against these five DEX files.

Source records: `reconstruction/reconstruction-summary.json` and `reconstruction/identified-opexgram-surface.md`.

## Current distinction between production and probe

Present in the `plugin-runtime` source set: the Opexless `PluginsController` facade, plugin descriptor and settings models, Python adapter, ExteraConfig, host bootstrap, hook adapters, watchdog, and a data-only `InstallPluginBottomSheet.PluginInstallParams` contract.

Probe-only class shims are under `plugin-runtime-spike/app/src/main/java`. A shim's presence in that directory is not evidence that the actual `com.opexgram.messenger` source APK contains an equivalent class. Conversely, absence from the runtime source set does not prove that the immutable APK DEX lacks a class. Only an inventory or runtime class-resolution check against the actual APK can settle that.

The strict host contract now enumerates the listed outer/nested imports and checks return types for the primary engine hooks. This remains a class/member contract against disposable test shims; it is not evidence that the actual source APK exposes every Telegram member or that the Opexless production DEX has been assembled.

## Required next steps before Gate 2 can pass

1. Keep `PluginHostContract` aligned with each pinned SDK import change. The current branch checks `RequestDelegate`, `NotificationCenter.NotificationCenterDelegate`, the TLRPC photo/document classes and attributes, `ImageLoader`, `MediaController`, `UserConfig`, `LocaleController`, `LaunchActivity`, `UItem`, `UniversalAdapter`, AndroidX `ContextCompat`, Elyx UI imports, selected hook return types and install-data fields.
2. Run a class-resolution report against the immutable Opexgram source APK DEX, separately from the disposable probe. Preserve the APK hash and report missing classes/members instead of inferring their presence from probe success.
3. Port the available ExteraGram activity/component sources or implement narrowly scoped compatible equivalents for missing UI classes. Resolve the three probe-only UI names without copying empty stubs into production.
4. Implement the actual install confirmation and installed-plugin settings/navigation routes. Keep repository/catalog browsing out of scope.
5. Re-run the host contract and the Python/Elyx lifecycle probe against the integrated production DEX. Gate 2 remains open until this passes.

## Release status

**Gate 2 is not accepted.** The current CI probe verifies the Opexless facade against a deliberately simplified test host. It does not yet verify the full production class surface or prove the UI integrations work.

# Plugin UI port audit

**Reference:** Python SDK 1.4.6.5 and ExteraGram Android source commit `b4d852f48f2734a0bee1a74a0939be621612262a`  
**Scope:** installed-plugin manager, plugin settings, and Elyx UI dependencies  
**Status:** source/dependency audit. The upstream source files exist and match SDK 1.4.6.5, but they are not yet ported into Opexless production runtime. No manager screen is claimed as implemented.

## Product boundary

Opexless will port the installed-plugin manager and local-file install/settings flow. Public repositories/catalog browsing remains out of scope. The existing WidgetSandbox remains separate.

## Production code already available

| Contract/component | Current state |
|---|---|
| `PluginCellDelegate` | Exact seven-method interface ported to production Java and checked by `PluginHostContract`. |
| `InstallPluginBottomSheet.PluginInstallParams` | Data-only contract, including all fields assigned by Elyx InstallAlert; no confirmation UI. |
| `RequiredPluginInfo` | Data model with states and `isSatisfied` accessors; no requirement UI or resolver. |
| `PluginRequirementsView` | Production Java wrapping chip view, requirement-name parsing and safe PyPI links; contract and view behavior covered by x86 probe. |
| `PluginFileViewer` | Production Java implementation of `canOpen`, `openExternally` and `open`; uses host `AndroidUtilities.openForView`, with the in-app Markdown preview deferred. |
| Setting model classes | Core models exist: switch, selector, text, input/edit-text, header, divider and custom. |
| `PluginsController` | Registry, state, settings, app events and lifecycle facade exists in source. |
| `PythonPluginsEngineAdapter` | Source-level engine lifecycle and Python hook adapters exist. |

## Upstream screen dependency map

### Installed-plugin manager

Sources at the matching upstream commit:
- [`PluginsActivity.kt`](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/ui/PluginsActivity.kt)
- [`PluginCell.kt`](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/ui/components/PluginCell.kt)
- [`PluginCellDelegate.kt`](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/ui/components/PluginCellDelegate.kt)

The matching Android source is not fully included in this repository's compact reference snapshot, but the upstream sources exist at the commit above. The manager is not directly portable as-is: it extends `com.exteragram.messenger.preferences.BasePreferencesActivity` and uses:
- `PluginCell`, `EmptyPluginsView`, and the `PluginCellDelegate` callbacks;
- preference framework and localization helpers (`BasePreferencesActivity`, `LocaleUtils`, `editor`, `preferences`);
- Telegram UI contracts including `UItem`, `UniversalAdapter`, `RecyclerView`, `NotificationCenterDelegate`, and multiple themed cells/widgets;
- application-specific animator and glass UI dependencies (`BoolAnimator`, `FactorAnimator`, glass background providers);
- plugin-specific extension points for safe mode, pinning, watchdog state and compact-card preferences.

The upstream file imports `PluginRepositoriesActivity` and renders catalog affordances. Those imports/actions must be removed from the Opexless port; the installed-plugin list and card controls are the porting scope.

### Per-plugin settings

Source at the matching upstream commit:
- [`PluginSettingsActivity.kt`](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/ui/PluginSettingsActivity.kt)
- [`PluginEditTextCell.kt`](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/ui/components/PluginEditTextCell.kt)
- [`PluginTranslateButton.kt`](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/ui/components/PluginTranslateButton.kt)

The settings screen extends the ExteraGram-specific `BasePreferencesActivity` and depends on:
- `PythonPluginsEngine` from the upstream package `com.exteragram.messenger.plugins`; Opexless currently has `PythonPluginsEngineAdapter` plus `com.opexless.plugins.runtime.PythonPluginsEngine`, so a compatibility facade or screen adaptation is required;
- `PluginEditTextCell` and `PluginTranslateButton` for edit-text and translated labels;
- `SettingsRegistry`, `LocaleUtils`, translation callbacks and ExteraGram preference/editor extensions;
- Telegram `NotificationCenter`, `UniversalAdapter`, `UItem` and themed action-bar/cell components.

Core setting data models exist, but change callbacks, validation, translation, and screen navigation remain unimplemented.

### Elyx-only UI surface

The pinned `elyxcore._plugin_engine` imports:
- `PluginSettingsActivity` and `PluginsActivity`;
- `InstallPluginBottomSheet`, `PluginCellDelegate`, `PluginFileViewer`, and `PluginRequirementsView`;
- `PluginsInfoActivity` dynamically inside its Xposed setup method.

The compact reference snapshot in this repository omits these UI files, but they are present in the matching upstream commit:
- [`PluginsInfoActivity.kt`](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/ui/PluginsInfoActivity.kt)
- [`PluginFileViewer.kt`](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/ui/components/PluginFileViewer.kt)
- [`PluginRequirementsView.kt`](https://github.com/exteraSquad/exteraGram/blob/b4d852f48f2734a0bee1a74a0939be621612262a/TMessagesProj/src/full/java/com/exteragram/messenger/plugins/ui/components/PluginRequirementsView.kt)

The probe still has test-only stubs for unresolved production names (`PluginsActivity`, `PluginSettingsActivity`, `PluginsInfoActivity`); they are not real UI implementations. `PluginRequirementsView` and `PluginFileViewer` are now production components rather than test shims. `PluginsInfoActivity` is more than an import-only name: Elyx hooks `fillItems(ArrayList, UniversalAdapter)` and `onClick(UItem, View, int, float, float)`, and reads nested `PreferenceItem.getEntries()` to place its "Elyx / Install from file" section. Its upstream page is a global engine-settings screen with Developer mode, Compact view, Safe mode, unknown-source policy, static analysis and Python SDK options. It also includes analyzer/updater and trusted-catalog actions that must be omitted or redesigned for Opexless.

## Upstream revision verification

The matching upstream repository commit is `b4d852f48f2734a0bee1a74a0939be621612262a`. Its `plugins-pysdk/src/_sdk_version.py` declares `__version__ = "1.4.6.5"`, matching the SDK source pinned by Opexless. This confirms that the UI paths above come from the same SDK release, rather than a newer incompatible API.

## Compatibility decisions

1. Keep the existing manager/engine API independent of a public catalog.
2. Port the small reusable contracts first, with exact descriptors (the `PluginCellDelegate` interface is now in production source).
3. Adapt screen flows to Opexless's existing host activity/navigation architecture instead of importing the ExteraGram preference framework wholesale.
4. Implement a real settings activity against existing Opexless navigation, reusing current setting models and honoring callback/lifecycle cleanup.
5. Provide an explicit, owned Elyx compatibility path for the dynamic `PluginsInfoActivity` hook, or disable unsupported Elyx UI-hook behavior until a real compatible screen exists. Do not keep a fake empty activity in production.
6. Implement local-file confirmation, external-file viewing, requirement presentation and safe-source handling before exposing those actions in the manager.

## Acceptance gate

The installed manager is not complete until a user can list installed Python and Elyx plugins, enable/disable, open actual settings, import local files through confirmation, and delete with cleanup. Every action must call the runtime controller; state must survive restart. The UI must not expose repository/catalog browsing.

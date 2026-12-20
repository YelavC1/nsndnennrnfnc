# Plugin UI port audit

**Reference:** pinned ExteraGram Android host and Python SDK 1.4.6.5  
**Scope:** installed-plugin manager, plugin settings, and Elyx UI dependencies  
**Status:** source audit. No manager screen is claimed as implemented.

## Product boundary

Opexless will port the installed-plugin manager and local-file install/settings flow. Public repositories/catalog browsing remains out of scope. The existing WidgetSandbox remains separate.

## Production code already available

| Contract/component | Current state |
|---|---|
| `PluginCellDelegate` | Exact seven-method interface ported to production Java and checked by `PluginHostContract`. |
| `InstallPluginBottomSheet.PluginInstallParams` | Data-only contract, including all fields assigned by Elyx InstallAlert; no confirmation UI. |
| `RequiredPluginInfo` | Data model with states and `isSatisfied` accessors; no requirement UI or resolver. |
| Setting model classes | Core models exist: switch, selector, text, input/edit-text, header, divider and custom. |
| `PluginsController` | Registry, state, settings, app events and lifecycle facade exists in source. |
| `PythonPluginsEngineAdapter` | Source-level engine lifecycle and Python hook adapters exist. |

## Upstream screen dependency map

### Installed-plugin manager

Reference: `PluginsActivity.kt` and `PluginCell.kt`.

The current upstream manager is not directly portable as-is. It extends `com.exteragram.messenger.preferences.BasePreferencesActivity` and uses:
- `PluginCell`, `EmptyPluginsView`, and the `PluginCellDelegate` callbacks;
- preference framework and localization helpers (`BasePreferencesActivity`, `LocaleUtils`, `editor`, `preferences`);
- Telegram UI contracts including `UItem`, `UniversalAdapter`, `RecyclerView`, `NotificationCenterDelegate`, and multiple themed cells/widgets;
- application-specific animator and glass UI dependencies (`BoolAnimator`, `FactorAnimator`, glass background providers);
- plugin-specific extension points for safe mode, pinning, watchdog state and compact-card preferences.

The upstream file also imports `PluginRepositoriesActivity`. That import and all repository/catalog navigation must be excluded from the Opexless port.

### Per-plugin settings

Reference: `PluginSettingsActivity.kt`.

The settings screen extends the same ExteraGram-specific `BasePreferencesActivity` and depends on:
- `PythonPluginsEngine` from the upstream package `com.exteragram.messenger.plugins`; Opexless currently has `PythonPluginsEngineAdapter` plus `com.opexless.plugins.runtime.PythonPluginsEngine`, so a compatibility facade or screen adaptation is required;
- missing UI components `PluginEditTextCell` and `PluginTranslateButton`;
- `SettingsRegistry`, `LocaleUtils`, translation callbacks and ExteraGram preference/editor extensions;
- Telegram `NotificationCenter`, `UniversalAdapter`, `UItem` and themed action-bar/cell components.

Core setting data models exist, but this dependency inventory is not evidence that change callbacks, validation, translation, or screen navigation work.

### Elyx-only UI surface

The pinned `elyxcore._plugin_engine` imports:
- `PluginSettingsActivity` and `PluginsActivity`;
- `InstallPluginBottomSheet`, `PluginCellDelegate`, `PluginFileViewer`, and `PluginRequirementsView`;
- `PluginsInfoActivity` dynamically inside its Xposed setup method.

The checked-in upstream UI snapshot does not contain sources for `PluginsInfoActivity`, `PluginFileViewer`, or `PluginRequirementsView`. The current probe still has test-only stubs for these unresolved names. `PluginsInfoActivity` is more than an import-only name: Elyx expects methods `fillItems(ArrayList, UniversalAdapter)` and `onClick(UItem, View, int, float, float)`, plus a nested `PreferenceItem.getEntries()`, because it installs hooks against that screen.

## Compatibility decisions

1. Keep the existing manager/engine API independent of a public catalog.
2. Port the small reusable contracts first, with exact descriptors (the `PluginCellDelegate` interface is now in production source).
3. Adapt screen flows to Opexless's existing host activity/navigation architecture instead of importing the ExteraGram preference framework wholesale.
4. Implement a real settings activity against existing Opexless navigation, reusing current setting models and honoring callback/lifecycle cleanup.
5. Provide an explicit, owned Elyx compatibility path for the dynamic `PluginsInfoActivity` hook, or disable unsupported Elyx UI-hook behavior until a real compatible screen exists. Do not keep a fake empty activity in production.
6. Implement local-file confirmation, external-file viewing, requirement presentation and safe-source handling before exposing those actions in the manager.

## Acceptance gate

The installed manager is not complete until a user can list installed Python and Elyx plugins, enable/disable, open actual settings, import local files through confirmation, and delete with cleanup. Every action must call the runtime controller; state must survive restart. The UI must not expose repository/catalog browsing.

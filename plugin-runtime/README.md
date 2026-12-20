# Opexless plugin runtime — source skeleton

This directory contains the first production-oriented source layer for Stage 2. It is separate from the reconstructed APK and is not included in the installed `com.opexless.dev` application yet.

## What is here

- `PythonPluginsEngine` owns the Chaquopy lifecycle, SDK bootstrap, `BasePlugin` import, settings migration entry point and upstream metadata-parser validation.
- `SdkArchiveInstaller` chooses the SDK archive matching `Build.SUPPORTED_ABIS`, validates the SDK version marker, checks required modules, applies entry-count / compressed-size / expanded-size / compression-ratio limits, extracts to a staging directory and activates it by rename.
- `PluginHostBootstrap` is the explicit boundary to the real Telegram/Opexless host. It must prepare the plugin-facing compatibility API before `_sdk_version.__start__()` runs.
- `PluginMetadata` normalizes fields returned by the pinned SDK metadata parser.
- `PluginRuntimeState` defines the engine lifecycle states.

The app identity stays `com.opexless.dev`. Plugin-visible compatibility classes may use ExteraGram's existing `com.exteragram.messenger.*` package names where required by the pinned SDK; those names do not change the Android application ID or the Opexless brand.

## Initialization contract

The intended order is deliberately the same as the pinned ExteraGram engine:

1. Ask the host bootstrap to verify and prepare all required controller, Xposed, DexMaker, Telegram and Elyx-facing classes.
2. Select `plugins_pysdk/sdk-<ABI>.zip` using the device ABI order and read `plugins_pysdk/v.txt`.
3. Install the archive into app-private storage with bounded, path-checked extraction and atomic directory activation.
4. Start Chaquopy/Python 3.11 and add the SDK and installed-plugin directories to `sys.path`.
5. Call the real upstream `_sdk_version.__start__()`. It registers SDK hooks and, for app build versions at or above 66999, starts the Elyx engine. The call must not be bypassed in production.
6. Import `base_plugin.BasePlugin`, then initialize `plugin_settings.init(pluginsDir, SharedPreferences.all)`.
7. Mark the engine ready only after every prior step succeeds.

If any host capability is absent, `PluginHostBootstrap.prepare` must report it and initialization must stop before calling the SDK bootstrap. The test-only classes in `plugin-runtime-spike` do not implement this contract and must not be used by a release client.

## Current boundary

This is a bootstrap and metadata-validation skeleton, not a finished plugin system. It does not yet implement the installed-plugin registry, serial plugin queue, plugin instantiation and enable/disable lifecycle, per-plugin settings UI, install analyzer, requirements installer, crash watchdog, safe-mode UI, or the complete event and method-hook adapters.

The production host implementation still needs to provide the compatibility classes expected by the pinned SDK, backed by the real Opexless Telegram DEX classes. In particular, it must implement the API surface documented in `EXTERAGRAM_PLUGIN_PORTING.md`; it must not copy test stubs into the main APK or shadow existing `org.telegram.*` classes.

## Build and verification

The current primary APK workflow is still an Apktool decode/rebrand/rebuild pipeline. It does not compile Java sources or merge a new DEX. Therefore this module is kept out of the primary APK until a deliberate, reproducible DEX integration path is implemented.

The disposable `plugin-runtime-spike` Gradle project includes this source directory in its compile source set. That verifies that the skeleton compiles against the same Chaquopy 17.0.2 / Python 3.11 / hook-core / DexMaker / MVEL dependency stack, without changing the original APK. Its output package is `com.opexless.pluginprobe`, not `com.opexless.dev`.

The Android probe pass on run [50287227984](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50287227984) verified embedded Python, SDK imports, metadata parsing for a `.plugin` fixture and structural validation of an `.elyx` archive. Run [50289001308](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50289001308) then exercised this module's production `SdkArchiveInstaller` on an Android emulator and verified ABI selection (`x86_64`), SDK version `1.4.6.5`, required modules, bounded extraction and activation. Artifact [17221569038](https://github.com/YelavC1/nsndnennrnfnc/actions/runs/50289001308/artifacts/17221569038), SHA-256 `e7dd03e00745031a06985662b48e7f00810fb57d98864df507cc282cd7b20906`.

Both probes deliberately reproduced only the SDK import-guard state: neither called production `_sdk_version.__start__()`, because the probe has no production host API. The new `PythonPluginsEngine` calls the real bootstrap, but it cannot become ready until a real `PluginHostBootstrap` implementation is integrated.

No files under `third_party/exteragram/` are modified; they remain the exact pinned upstream reference snapshots with their original attribution and license notices.


## Release roadmap

The canonical end-to-end plan, current completion estimate and release acceptance criteria are maintained in [`../PLUGIN_RUNTIME_ROADMAP.md`](../PLUGIN_RUNTIME_ROADMAP.md). This README describes the source module boundary; it is not a complete project plan.

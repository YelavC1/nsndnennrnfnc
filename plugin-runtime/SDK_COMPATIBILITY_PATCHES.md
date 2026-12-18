# Plugin runtime integration notes

## Pinned Python SDK

The bundled Python SDK is based on ExteraGram plugins-pysdk **1.4.6.5**, pinned in this repository under `third_party/exteragram/plugins-pysdk`.

Local compatibility adjustment:
- `_sdk_version.py`: resolve `cleanupPlugin(String)` on `PluginsController.getInstance().getClass()` because Opexless exposes a Java singleton with `getInstance()`, rather than the Kotlin-object static bridge assumed by the upstream source.

Keep this patch small, reviewed, and documented. Do not silently replace the pinned upstream tree.

## Native method-hook runtime

The disposable Android dependency probe consumes [exteraHook](https://github.com/exteraSquad/exteraHook) at commit `37d2c50ac679fa013035f1370f901a1ab962f9ae` through the submodule at `plugin-runtime-spike/exteraHook`. Its source build supplies the Java Xposed-compatible API and native `libexterahook.so`, plus LSPlant, ShadowHook and HiddenApiBypass dependencies.

The native runtime upstream supports `armeabi-v7a` and `arm64-v8a`; this probe intentionally builds and runs on ARM64. An x86_64 emulator is not a valid test target for this native runtime.

The probe APK is disposable and is not the Opex release APK. Passing this probe does not by itself prove integration into the real Opex application DEX, startup service, or UI.

## Legal notices

exteraHook is LGPL-3.0-or-later with additional terms. Its upstream terms require an app with a user interface that ships exteraHook to identify it, with a link to the upstream repository, in the legal notices shown by that app. LSPlant, ShadowHook and other vendored components retain their own licenses and notices in the pinned upstream source tree.

**The Opex in-app legal-notice UI has not yet been updated.** This document records the dependency; it does not satisfy that user-facing notice requirement.

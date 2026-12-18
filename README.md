<!-- opexless project identity -->
<p align="center">
  <img src="brand/opexless-icon.webp" width="176" height="176" alt="OpexLess app icon">
</p>

<h1 align="center">OpexLess</h1>

<p align="center">
  Android Telegram client reconstructed from the Opexgram 13.4.6-beta11 APK.
  <br>
  Permanent Android application ID: <code>com.opexless.dev</code>.
</p>

<p align="center">
  <a href="https://github.com/YelavC1/nsndnennrnfnc/releases">
    <img alt="release" src="https://img.shields.io/badge/release-13.4.6--beta11-blue?logo=github">
  </a>
  <img alt="package" src="https://img.shields.io/badge/package-com.opexless.dev-2f80ed?logo=android">
  <a href="https://github.com/YelavC1/nsndnennrnfnc/actions/workflows/build-opexless.yml">
    <img alt="build" src="https://github.com/YelavC1/nsndnennrnfnc/actions/workflows/build-opexless.yml/badge.svg">
  </a>
</p>

---

## Project

**opexless** is the permanent name for this reconstruction. The installable APK is named `opexless.apk`, and Android identifies it as `com.opexless.dev`.

The original Opexgram APK remains the immutable source input. This repository does not use unofficial forks as a source tree. JADX output is an analysis aid; original DEX/Smali remains authoritative where decompilation is incomplete.

## Source APK

| Property | Value |
|---|---|
| Original package | `com.opexgram.messenger` |
| Source version | `13.4.6-beta11` / `74219` |
| minSdk / targetSdk / compileSdk | `23 / 36 / 36` |
| SHA-256 | `41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451` |

## Build

The `Build opexless APK` GitHub Actions workflow downloads and verifies the immutable source APK, decodes it with Apktool 3.0.3, applies the permanent app identity and supplied launcher artwork, rebuilds, zipaligns, signs and validates the result.

The build checks the package ID, application label, version metadata, five DEX files, all 16 native library hashes and all five launcher icon density assets. Each CI build currently uses an ephemeral test signing key. Until a persistent signing key is configured, a later APK update requires uninstalling the previous test build first.

## Plugin system

The porting target is the ExteraGram plugin architecture, adapted to Opexless: Python .plugin and Elyx .elyx engines, Java method/event hooks, per-plugin settings and lifecycle, crash recovery, install analysis, and a manager for installed plugins. The main screen is the manager for already installed plugins; a public catalog/repository browser is intentionally out of scope. The existing WidgetSandbox remains a separate isolated widget runtime.

Pinned reference snapshots are stored under [third_party/exteragram/plugins-pysdk](third_party/exteragram/plugins-pysdk) (Python SDK) and [third_party/exteragram/android-plugin-host](third_party/exteragram/android-plugin-host) (Android host implementation). Both are unmodified references from one upstream revision. The first Opexless runtime source skeleton is under [plugin-runtime](plugin-runtime/README.md); it is compiled by the disposable dependency probe, but is not yet merged into the primary APK. See [EXTERAGRAM_PLUGIN_PORTING.md](EXTERAGRAM_PLUGIN_PORTING.md) for the compatibility map, validation evidence and remaining host work.

## Reconstruction notes

- [RECONSTRUCTION.md](RECONSTRUCTION.md) — APK inventory, round-trip results and current limitations.
- [PLUGIN_SYSTEM_RESEARCH.md](PLUGIN_SYSTEM_RESEARCH.md) — WidgetSandbox and plugin architecture research.
- [PLUGIN_HOST_INTEGRATION_AUDIT.md](reconstruction/PLUGIN_HOST_INTEGRATION_AUDIT.md) — APK-derived host-method map, SDK version gap and exact hook descriptors.
- [BUILD_VERSION_BRIDGE.md](tools/BUILD_VERSION_BRIDGE.md) — test-only BuildVars compatibility patch and validation scope.
- [GitHub Actions](https://github.com/YelavC1/nsndnennrnfnc/actions) — build and validation workflows.

## Current limitations

- The original Java/Kotlin project structure, Gradle scripts, dependency declarations and R8/ProGuard mapping are not present in the APK.
- This is not a reconstructed Gradle project.
- The production Python runtime and SDK archive installer have passed isolated Android probe tests, but real host compatibility APIs, method-hook bridge, plugin lifecycle, production Elyx startup, installer/analyzer UI, installed-plugin manager, per-plugin permissions and audit log are not integrated into the primary APK. The imported ExteraGram source snapshots are references only; test-only Java stubs in the dependency probe are not production classes.
- The original APK lacks integer `org.telegram.messenger.BuildVars.BUILD_VERSION`, which the pinned ExteraGram SDK requires. A test-only Smali patcher and disposable Apktool round-trip validation are being added; this is not yet a production patch.
- The public catalog/repository browser is intentionally excluded from the planned scope.
- The APK has not been declared device-tested until installation and launch are checked on a real device.

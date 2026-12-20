<!-- opexless project identity -->
<p align="center">
  <img src="brand/opexless-icon.webp" width="176" height="176" alt="opexless app icon">
</p>

<h1 align="center">opexless</h1>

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

Pinned reference snapshots are stored under [third_party/exteragram/plugins-pysdk](third_party/exteragram/plugins-pysdk) (Python SDK) and [third_party/exteragram/android-plugin-host](third_party/exteragram/android-plugin-host) (Android host implementation). Both are unmodified references from one upstream revision. The first Opexless runtime source skeleton is under [plugin-runtime](plugin-runtime/README.md); it is compiled by the disposable dependency probe, but is not yet merged into the primary APK. See [EXTERAGRAM_PLUGIN_PORTING.md](EXTERAGRAM_PLUGIN_PORTING.md) for the compatibility map and [PLUGIN_RUNTIME_ROADMAP.md](PLUGIN_RUNTIME_ROADMAP.md) for the canonical end-to-end plan, current progress and release gates.

## Reconstruction notes

- [RECONSTRUCTION.md](RECONSTRUCTION.md) — APK inventory, round-trip results and current limitations.
- [PLUGIN_SYSTEM_RESEARCH.md](PLUGIN_SYSTEM_RESEARCH.md) — WidgetSandbox and plugin architecture research.
- [PLUGIN_HOST_IMPORT_AUDIT.md](PLUGIN_HOST_IMPORT_AUDIT.md) — SDK host imports, probe-only shims and production DEX gaps.
- [PLUGIN_UI_PORT_AUDIT.md](PLUGIN_UI_PORT_AUDIT.md) — installed-manager/settings screen dependencies and porting gaps.
- [NATIVE_ARM64_RUNNER_SETUP.md](NATIVE_ARM64_RUNNER_SETUP.md) — requirements for the native ARM64 hook/lifecycle acceptance runner.
- [GitHub Actions](https://github.com/YelavC1/nsndnennrnfnc/actions) — build and validation workflows.

## Current limitations

- The original Java/Kotlin project structure, Gradle scripts, dependency declarations and R8/ProGuard mapping are not present in the APK.
- This is not a reconstructed Gradle project.
- Production Python runtime, host compatibility API, method-hook bridge, installer/analyzer, installed-plugin manager, per-plugin permissions and audit log have not yet been integrated. The imported ExteraGram source snapshots are references only; test-only Java stubs in the dependency probe are not production classes.
- The public catalog/repository browser is intentionally excluded from the planned scope.
- The APK has not been declared device-tested until installation and launch are checked on a real device.

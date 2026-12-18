# Opexless plugin runtime build spike

This is a disposable Android test application, not an Opexless feature and not a production APK.

It validates the pinned ExteraGram dependency stack and Python SDK in isolation from the reconstructed Telegram client:

- Chaquopy 17.0.2 with Python 3.11;
- `com.exteragram.hook:hook-core:1.0.0` (which brings the pinned LSPlant / ShadowHook / Xposed-compatible runtime);
- DexMaker 2.28.6;
- MVEL 2.5.4.Final;
- the exact `plugins-pysdk` source snapshot pinned to ExteraGram commit `b4d852f48f2734a0bee1a74a0939be621612262a`.

The SDK build step creates stable Python bytecode archives for all four ABI labels. The app packages them in the same asset layout used by ExteraGram:

`assets/plugins_pysdk/sdk-<ABI>.zip` and `assets/plugins_pysdk/v.txt`.

The Android smoke test selects the x86_64 SDK archive through the matching asset path, starts embedded Python, imports the actual SDK `base_plugin.BasePlugin` and metadata parser, parses a real `.plugin` fixture, and validates a minimal `.elyx` refmap/metainfo/main-module archive. It also checks that the Xposed API, DexMaker and MVEL classes are present.

The probe reproduces only the initialized SDK import-guard state using the immutable Opexgram build number `74219`. It deliberately does not call upstream `_sdk_version.__start__()`: that method also registers Xposed hooks and starts the complete Elyx engine against the real Telegram host. Those operations require production Opexless host classes and are not represented by these test-only stubs. The Elyx fixture is currently checked structurally; the production Elyx engine is not initialized here.

## Test-only host stubs

This app includes small `com.exteragram.*` and `org.telegram.*` class stubs only to satisfy SDK import-time type references during this isolated smoke test. They do **not** implement Opexless host functionality, Telegram API methods, reflection, method hooks, file operations or plugin lifecycle. They must never be copied into the production APK.

A passing result proves that Chaquopy can load the SDK bytecode and parse the fixture formats against a supplied Java API surface. It does not prove that a real plugin can call Opexless host methods or install hooks. That requires the production compatibility API and real Opexless Telegram DEX classes.

The upstream SDK pure unit tests and Python 3.11 archive validation run separately in `.github/workflows/extera-sdk-validation.yml`.

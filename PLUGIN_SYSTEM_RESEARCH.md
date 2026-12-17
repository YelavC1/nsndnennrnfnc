# Plugin runtime feasibility — APK evidence

## Executive finding

The APK already contains a substantial JavaScript widget runtime and process-isolated execution service. This is **not** a user plugin manager: the runtime is currently wired to Telegram bot/profile widgets and a narrow host bridge. However, it is the strongest existing foundation for a constrained JavaScript plugin system. Reusing its isolation and rendering path is preferable to introducing an unrelated JavaScript engine before the existing implementation has been understood.

All findings below come from the supplied APK's Apktool/JADX output and bundled assets, not from unofficial source trees.

## Existing runtime components

Relevant recovered Java sources:

- `org.telegram.utils.twidget.WidgetEngine` — chooses the remote engine by default (`isolated = true`); the in-process engine is an opt-in debugging path.
- `WidgetRemoteEngine` — manages isolated engine processes, sessions, Binder IPC, a bounded process pool and semaphores (global call limit 12; per-client limit 4).
- `WidgetEngineService` — Android Service hosting the native runtime.
- `WidgetSandboxSession`, `WidgetSandboxMessage` — lifecycle, session state, messages, theme/data, gestures and frame publication.
- `WidgetSandboxBackend`, `WidgetCanvas`, `WidgetSandboxPainter` — rendering and resource backend.
- `WidgetGate` — host-side policy checks for link opening, copy, haptics, requests and wallet actions.
- `WidgetFileGate` — a Binder file broker for a very limited set of read-only paths.
- `WidgetAttackRunner`, `WidgetConformanceRunner`, `WidgetHostileClientCheck`, `WidgetStressRunner`, `WidgetPoolCheck` — existing attack/conformance/stress test harnesses.
- `WidgetSandboxNative` — JNI wrapper for `libtwidget.so`.

Native library `libtwidget.so` is present for arm64-v8a, armeabi-v7a, x86 and x86_64. Its source is not present in the APK.

## Isolation and sandbox restrictions

AndroidManifest declares:

- `WidgetEngineService` as `isolatedProcess="true"`, process `:widgets`.
- `WidgetEngineService$Forked` as isolated, process `:widgets`, `useAppZygote="true"`.

The service installs a native seccomp filter. When the kernel returns ENOSYS/EINVAL, the engine marks itself unfiltered and refuses to create sessions. Other filter-install failures terminate the engine process. This fail-closed behavior should be preserved.

On Android 10+ the service registers `WidgetFileGate`. Its Java broker only permits read-only opens/stats under canonicalized system font directories and a short allowlist of timezone database files. It rejects create/truncate/append and other write-capable file flags.

The JS bundle (`assets/WidgetSandbox/WidgetJS/sandbox-bundle.js`) explicitly disables direct network and worker interfaces. It replaces `fetch`, XMLHttpRequest, WebSocket, EventSource, WebRTC, Worker, SharedWorker, WebTransport, BroadcastChannel and importScripts with rejecting stubs; it also disables direct clipboard access, geolocation, mediaDevices, serviceWorker and navigation. The JS environment uses a controlled native bridge for permitted host actions.

The three JS bundles are integrity-listed in `assets/WidgetSandbox/manifest.txt`:
- renderer-bundle.js
- sandbox-bundle.js
- validator-bundle.js

## Existing policy primitives

`WidgetGate` already contains useful host-side policy concepts:

- Query capability only when context explicitly enables it; preview widgets cannot query.
- Only one request in flight.
- User-gesture gating: privileged actions require a recent widget press; a press grants one action for a short window.
- Background-query allowance is a separate flag and rate-limited.
- Wallet actions require a capability plus explicit user activation or a recent successful grant.
- Haptics have a rolling rate limit.
- Outbound URLs are HTTPS-only, bounded in length, reject user-info, and separate ordinary HTTPS hosts from Telegram deep-link hosts.
- Request payload and storage payload sizes are bounded.

Important: these current gates are designed for bot/profile widgets and Telegram's data/wallet flows. They must not be copied as-is for plugins; a new per-plugin permission broker is required.

## Existing resource budgets

Recovered limits in `WidgetSandboxBackend` include:

- 32 MiB sandbox memory budget.
- 32 MiB maximum individual image bytes.
- 4,194,304 maximum image pixels.
- 2,097,152 canvas words.
- 200,000 display operations.
- 256 composition layers / 256 layers.
- 4,096 fonts; 1,024 images.
- 32 levels of JSON nesting.
- 8 MiB list payloads; 16 MiB pending layer payloads.

These limits apply to widget rendering/resource handling; they are not yet a complete resource policy for arbitrary plugin code.

## Recommended direction

### Phase A — preserve and prove the baseline (partially completed 2026-12-17)

1. The original APK remains an immutable input; its SHA-256 is checked before each CI rebuild.
2. Apktool 3.0.3 decode → rebuild succeeded without intentional source changes. The rebuilt APK was zipaligned and signed with a disposable CI-only key; `apksigner verify` passed.
3. Verified invariants: package/version metadata preserved; all five DEX paths preserved; all 16 native libraries match the original by SHA-256; all 264 asset paths and hashes match; resource count 7,146 and ZIP entry count 7,565 match.
4. DEX files are not byte-identical after smali reassembly: their combined size changes from 37,579,316 to 45,305,904 bytes. This is a reserialization result, not evidence that the DEX blobs were preserved byte-for-byte.
5. The test APK retains package ID `com.opexgram.messenger` but has a different signing certificate. It is not installable as an update over the original and must not be used for an in-place phone install.
6. A separate `com.opexgram.messenger.dev` identity is feasible and is the next packaging step; it has not yet been built or device-tested.
7. Preserve all original DEX/smali as source of truth; treat JADX Java as a readable, partial analysis view only.

### Phase B — turn the existing sandbox into a plugin execution surface

1. Keep plugin code inside the existing isolated widget engine process; do not execute untrusted plugin code in the main Telegram process.
2. Add a separate plugin package/manifest format: ID, version, API level, entry point, content hash/signature, requested capabilities, and compatibility range.
3. Install plugin payloads only into an app-private, canonicalized plugin directory. No arbitrary filesystem access.
4. Build a per-plugin permission record and a host-side broker. Every bridge action checks plugin identity, explicit grant, input schema, size/rate/time limits and current user gesture where relevant.
5. Add host-mediated network requests as an opt-in capability. Keep direct fetch/XHR/WebSocket disabled; route each request through the host broker with HTTPS validation, domain policy, response limits and audit events.
6. Add a plugin catalog/installer UI only after the package format and bridge policy are stable.
7. Use the existing attack/conformance harness as a test pattern, then add adversarial cases for archive traversal, manifest tampering, oversized payloads, IPC abuse, permission bypass, storage isolation and network policy bypass.

### Phase C — expose narrowly defined host hooks

A constrained JS widget sandbox can safely render plugin UI and call a small, explicit host API. It does **not** automatically provide ExteraGram-style unrestricted hooks into Telegram internals. Any feature that changes chat behavior, sends messages, reads account data or hooks application methods needs a separately designed host API with least privilege. Arbitrary same-process Java/reflection plugins would invalidate the isolation guarantee and should not be part of the untrusted tier.

A sensible first release is therefore a **sandboxed UI/data plugin API** with controlled events and host actions. More powerful native/modification plugins, if ever supported, should be a separate trusted tier with clear warnings and no claim of equivalent isolation.

## Package-ID variant feasibility

The original Android application ID is `com.opexgram.messenger`. A package scan of the decoded APK found the ID in the manifest, permission names, six provider authorities, VoIP task affinities, contacts MIME types, account/sync-adapter XML, and several Smali string constants. In particular, `ApplicationLoaderImpl.onGetApplicationId()` returns the old ID as a hard-coded string. The corresponding exact package string was not found inside the 16 packaged native libraries.

A side-by-side test identity such as `com.opexgram.messenger.dev` therefore looks practical, but the rename must update every manifest authority/permission and the matching resource/Smali constants, not just the root `package=` attribute. Java implementation classes remain under `org.telegram.*`; those class packages do not need to be renamed. AAPT2 exposes `--rename-manifest-package`, but that option changes the manifest package and is not a substitute for updating the app's own hard-coded IDs and authorities ([AAPT2 documentation](https://developer.android.com/tools/aapt2)). The dev variant has not yet been built.

Google Maps, Firebase/FCM, Play Billing and other services may be restricted to the original package name and signing certificate. Those features may fail in a renamed build even if the APK installs and launches.

## Current limitations

- No reconstructed Gradle project yet; the verified build is an Apktool round-trip, not a restored Gradle build.
- The package-renamed `.dev` APK has not yet been built or installed.
- No on-device launch/smoke test has been performed.
- No plugin package format, catalog, installer, permission UI or audit log yet.
- The APK's native `libtwidget.so` source is unavailable; only the packaged binary and JNI boundary can be inspected.
- JADX produced 13,851 Java files, but 222 methods/nodes failed decompilation. Smali remains authoritative for those paths.

## Conclusion

The unchanged Apktool round-trip is now proven. Do not restart full JADX blindly, and do not start by writing a replacement JS engine. Next, produce a side-by-side `.dev` test build and verify startup, then map the existing WidgetSandbox end-to-end and implement a minimal per-plugin manifest/permission broker that reuses its isolated process, rendering, resource limits and test harness. Only after that should the plugin UI and catalog be connected.

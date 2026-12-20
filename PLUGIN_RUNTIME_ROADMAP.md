# Opexless — release roadmap for the ExteraGram-compatible plugin system

> Canonical plan for the plugin-runtime work. Current execution branch: `stage2/host-api-audit`.
> This plan supersedes status estimates scattered through the older porting and runtime notes. Upstream reference sources remain pinned and must not be edited.

## Product scope and non-negotiable decisions

- Keep the application identity and product branding as Opexless (`com.opexless.dev`).
- ExteraGram is the primary behavioral and architectural reference, not merely a source of UI ideas.
- Support both Python `.plugin` packages and Elyx `.elyx` packages through the compatible engine registry.
- The first plugin screen manages plugins already installed on the device. Do not add a public catalog, repository browser, or public plugin store unless separately requested.
- Keep the existing WidgetSandbox independent. Do not silently replace it with, or merge its responsibilities into, the plugin runtime.
- Use the pinned ExteraGram SDK/host snapshots and preserve their attribution and license obligations. Do not modify files under `third_party/exteragram/`.
- Never ship probe-only `org.telegram.*` classes or fake host APIs in the production APK.
- Keep the original/reconstructed APK and `main` protected until a reproducible DEX integration path has passed round-trip and runtime checks.

## Current state (2026-12-20)

### Verified or present in source

- [x] Upstream ExteraGram plugin architecture, SDK and Android host source snapshots are pinned.
- [x] The required formats and compatibility direction are mapped in `EXTERAGRAM_PLUGIN_PORTING.md`.
- [x] Host API/DEX entrypoint audit is documented in `plugin-runtime/HOST_API_AUDIT.md`; sensitive host hook insertion anchors were identified.
- [x] The `BuildVars.BUILD_VERSION` compatibility patch helper has passed an isolated Apktool decode/patch/rebuild/re-decode validation.
- [x] Python SDK 1.4.6.5 source tests and Python 3.11 archive generation cover arm64-v8a, armeabi-v7a, x86 and x86_64.
- [x] `SdkArchiveInstaller` implements ABI selection, version-marker checks, bounded/path-checked extraction and staging/activation; an earlier emulator probe verified it on x86_64.
- [x] A source-only Java runtime skeleton exists: `PythonPluginsEngine`, `PluginHostBootstrap`, `PluginMetadata`, `PluginRuntimeState`.
- [x] An ExteraGram-shaped Java host facade/controller, engine adapter, basic hook ownership/cleanup registry, basic settings persistence and watchdog scaffolding exist under `plugin-runtime/src/main/java`.
- [x] The Python adapter has been made compile-clean in the disposable Gradle probe after fixing missing imports.
- [x] A fail-closed bootstrap test exists: an incomplete host must prevent SDK startup and trigger rollback.
- [x] The Python adapter now has source-level implementations for `.plugin` staging/activation with backup and rollback, discovery, enable/disable/delete, plugin settings, app events, five hook adapters and Python module collision checks. This is implementation status, not runtime acceptance.
- [x] The disposable probe has test-only Telegram shims for SDK import-time references. These are explicitly isolated from production code.

### In progress / not yet proven

- [x] CI run `50638121606` built the updated disposable APK and passed its x86_64 Android probe: `RESULT=PASS`, `PLUGIN_HOST_CONTRACT=PASS`, `PYTHON_HOOK_ADAPTERS=PASS`, engine-registry checks and SDK import/metadata checks. The log explicitly says `production_start_called=false`; this run did **not** call SDK `__start__()`, execute the lifecycle fixture or prove native hooks.
- [x] CI run `50650997841` passed after removing the eager exteraHook provider from the disposable probe manifest and explicitly initializing the native backend only on the guarded ARM64 path. x86 checks emitted `PYTHON_HOOK_ADAPTERS=PASS`, `PLUGIN_HOST_CONTRACT=PASS`, `HOST_GATE=PASS` and `RESULT=PASS`; `NATIVE_HOOK_STARTUP=SKIP_UNSUPPORTED_ABI` remains expected under the x86_64 guest and `production_start_called=false` means the actual SDK lifecycle is still unproven.
- [x] CI run `50651844475` (retry of transient Maven Central HTTP 429) also completed successfully: Gradle build, APK install and x86 emulator smoke all passed with `PYTHON_HOOK_ADAPTERS=PASS`, `PLUGIN_HOST_CONTRACT=PASS`, `HOST_GATE=PASS` and `RESULT=PASS`. It still reports `production_start_called=false` and `NATIVE_HOOK_STARTUP=SKIP_UNSUPPORTED_ABI`; it verifies compilation and compatibility contracts, not actual SDK/plugin lifecycle execution.
- [x] CI run `50653193362` successfully compiled and x86-smoke-tested the production `PluginCellDelegate` Java interface port; `PLUGIN_HOST_CONTRACT=PASS`, `HOST_GATE=PASS` and `RESULT=PASS`. As above, the disposable probe is still in `isolated_import_state` (`production_start_called=false`) and skips native hooks under x86_64.
- [ ] CI run `50655222403` successfully compiled the new production `PluginRequirementsView` and `PluginFileViewer`, but the x86 probe then failed inside the test harness: `HostApiContractProbe` constructed `new android.app.Activity()` on its background probe thread, causing `Can't create handler ... that has not called Looper.prepare()`. Production components compiled successfully; the failure is being corrected by passing the actual MainActivity instance into the probe instead of constructing a new Activity.
- [x] The earlier x86 run `50649490740` exposed the eager-provider/ARM-translation problem (`shadowhook_init` errno 12). The probe-specific provider removal and 60-second result polling are now in the successful build; the production APK's normal exteraHook provider was not changed.
- [ ] The ARM64 portion of `50638121606` was cancelled at the 45-minute job timeout. The emulator registered in ADB but never reached `sys.boot_completed=1`; the uploaded artifact contains no runtime logcat or SDK result. Its TCG software-emulation path is not a valid native-hook test.
- [x] The ARM64 gate has been changed to require a trusted self-hosted Linux ARM64 runner with usable `/dev/kvm`. The job is gated by repository variable `OPEXLESS_NATIVE_ARM64_RUNNER=true`, and the script now requires KVM rather than pretending TCG is native execution. Setup is documented in `NATIVE_ARM64_RUNNER_SETUP.md`.
- [x] A real Python `.plugin` lifecycle fixture is included in the ARM64 APK probe. It exercises install, enable, switch-setting conversion, actual request replacement, CANCEL, app-resume event delivery, disable/re-enable, persistence across SDK stop/start, rediscovery, post-restart disable and delete/cache cleanup. It is compiled into the APK, but has **not yet run** because the ARM64 emulator never booted. The x86 host probe also checks `RequiredPluginInfo` state semantics and that a caller-supplied trust flag cannot mark a local file trusted.
- [x] Source-level shutdown cleanup now unregisters the Python engine only after SDK `__stop__()`, with an identity guard against delayed callbacks; the probe also contains a second start/stop cycle. Runtime acceptance remains pending.
- [x] `PluginHostContract` now enumerates the SDK's additional Telegram/Elyx imports, nested TLRPC types, UI imports, hook return types and install-data fields. The probe validates this only against test shims, not against the actual Opexless DEX.
- [x] Small production UI contracts/components ported: `PluginCellDelegate`, `PluginRequirementsView` and `PluginFileViewer` (safe system-viewer path). These are not the manager or settings screens; inline Markdown preview is deferred.
- [ ] Remaining production gaps include installed-plugin manager/settings screens, `PluginsInfoActivity` compatibility UI, install confirmation, custom setting callbacks, dependency requirements installation and real Telegram DEX integration.

## Release gates and implementation sequence

### Gate 0 — Baseline and scope lock

**Status: complete.**

Keep the product scope above stable, record upstream revisions and retain a reproducible baseline build of the existing Opexless APK. Any later source/DEX merge must be additive and auditable.

**Acceptance:** pinned revisions and hashes are recorded; main APK baseline can be rebuilt; no third-party upstream files are edited.

### Gate 1 — Dependency and SDK bootstrap proof

**Status: mostly complete; native ARM64 gate remains open.**

1. Keep Python SDK unit tests and all four ABI archives green.
2. Keep the bounded SDK archive installer and version validation.
3. Build the disposable probe with the exact production runtime source set.
4. On x86_64, test Python, imports, SDK metadata parsing, archive extraction, Java contracts and explicitly skip only native inline-hook startup where ARM translation is detected.
5. On a native ARM64 guest/device with no native bridge and hardware acceleration, execute real SDK `__start__()` and `__stop__()`; verify ShadowHook/LSPlant initialization, Xposed-compatible registration, Elyx engine registration and cleanup. GitHub-hosted ARM runners do not expose KVM, so this gate requires a trusted self-hosted KVM runner; see `NATIVE_ARM64_RUNNER_SETUP.md`.
6. Fix SDK host import shims only in the probe. Do not mistake a growing shim list for production host API implementation.

**Acceptance:** x86_64 non-native checks pass, and a separate accelerated native ARM64 run emits `NATIVE_HOOK_STARTUP=PASS`, `PLUGIN_LIFECYCLE=PASS`, `SDK_RESTART_START_STOP=PASS` and `RESULT=PASS`, confirms SDK version 1.4.6.5 and confirms no leaked hooks/engine registrations after shutdown.

### Gate 2 — Real Opexless host compatibility bridge

**Status: partial; critical path.**

1. Implement a production `PluginHostBootstrap` over the actual app context, Telegram DEX and Opexless-owned controllers.
2. Replace class-presence-only checks with capability checks for the exact required constructors, fields, method descriptors and runtime services.
3. Implement compatibility classes used by the pinned SDK (configuration, controller/engine registry, logging, preferences, files, intents, plugin settings, hook records and UI contracts).
4. Bridge existing Telegram classes by exact DEX types/reflection where appropriate. Add only genuinely missing ExteraGram compatibility classes; never duplicate existing `org.telegram.*` classes.
5. Implement real account/client API access required by the SDK, including safe account resolution and main-thread/dispatch-queue rules.
6. Define startup/shutdown ownership and idempotent cleanup. Any missing mandatory capability must fail closed before SDK `__start__()`.

**Acceptance:** a real Opexless host report has no missing required capability; SDK startup and shutdown pass using real host classes, not probe shims; no duplicate Telegram DEX class exists; repeated start/stop is safe.

### Gate 3 — Plugin engine registry and complete lifecycle

**Status: Python install/lifecycle implementation and a real fixture exist in source; end-to-end execution is pending the native ARM64 runner.**

1. Port the upstream `PluginsEngine` contract and registry semantics for Python and Elyx engines.
2. Implement discovery/indexing of installed plugin files and metadata; reject duplicate IDs and invalid/corrupt packages deterministically.
3. Implement serialized install/load/enable/disable/unload/delete operations on the plugin queue.
4. Instantiate Python `BasePlugin` subclasses and reproduce upstream lifecycle callback order.
5. Persist enabled/disabled state, load order and plugin-specific data. Recover safely after process death or a plugin crash.
6. Ensure disable/unload/delete cancels tasks, event handlers, partial hooks, Xposed hooks, settings registrations, menu entries and temporary resources.
7. Make `.elyx` loading executable through the real Elyx engine, not merely archive-shape validation. Validate both `.plugin` and `.elyx` fixtures end to end.

**Acceptance:** at least one real Python plugin and one real Elyx plugin each complete install → discover → enable → execute → disable → re-enable → unload → delete, with persistence across app restart and no residual hooks/resources.

### Gate 4 — Hook, event and app integration

**Status: Python hook adapters and controller dispatch exist in source; production Telegram DEX insertion and end-to-end native verification remain open.**

1. Implement Python-to-Java adapters for pre-request, post-request, single-update, updates-container and send-message hooks.
2. Wire hooks to the audited Smali/DEX insertion points in the existing Telegram host.
3. Preserve original queue, storage, callback and mutation semantics. In particular, never dispatch storage-sensitive callbacks synchronously on the Python thread.
4. Implement event subscriptions, priorities, exact/substring matching and app lifecycle delivery.
5. Verify cancellation, replacement, final-result behavior, exceptions, recursion protection, threading and watchdog handling.
6. Verify that every hook is attributed to its owning plugin and is removed on disable, unload, crash, safe mode and shutdown.

**Acceptance:** automated tests prove each hook can observe and, where allowed, alter/cancel the target operation; host semantics remain intact; exceptions cannot crash the host; hook counts return to baseline after every cleanup path.

### Gate 5 — Settings, installation pipeline and resilience

**Status: atomic source installation, common settings/event paths and Elyx install-data contracts exist; security, requirements, confirmation UI and crash-resilience gates remain.**

1. Port upstream metadata parsing and validate app/SDK version compatibility.
2. Implement archive inspection and install analysis before any files are activated: path traversal, duplicate paths, size/count/ratio limits, malformed metadata, unsafe requirements and unsupported native code.
3. Implement requirements installation with explicit supported package policy, offline/error handling and cancellation. Do not run arbitrary package installation without validation.
4. Complete plugin settings model conversion and persistence, including switch, selector, text/input, divider, header and custom setting types.
5. Implement crash watchdog, repeated-failure accounting, automatic disable/safe mode and recovery.
6. Keep installation atomic: staging, validation, activation, rollback and cleanup.

**Acceptance:** hostile/corrupt fixture tests fail safely; no partial install remains; preferences survive restart; a deliberately crashing plugin is isolated/disabled without taking down the application.

### Gate 6 — Installed-plugin manager UI

**Status: not implemented in the app.**

1. Add the installed-plugin manager entry and screen following ExteraGram's functional architecture and Opexless visual language.
2. Show installed plugins, engine/format, status, metadata, errors and available controls.
3. Add enable/disable, settings, update/local file actions and delete with confirmation.
4. Wire installation of local `.plugin` and `.elyx` files through the analyzer and install confirmation flow.
5. Add plugin-specific settings screens driven by the existing SDK setting models.
6. Include loading, empty, unsupported, crash and permission/error states.
7. Do not add a public catalog or repository browser. Keep WidgetSandbox as a separate feature.

**Acceptance:** every manager action invokes the real engine lifecycle; state is correct after process/app restart; TalkBack/accessibility, dark/light themes, rotation and small-screen layouts are checked.

### Gate 7 — Production DEX integration and app build

**Status: not started for the plugin runtime. The BuildVars patch was validated in isolation only.**

1. Choose and document one reproducible integration path: source rebuild or controlled DEX compilation/merge into the Apktool working tree.
2. Compile the production runtime and compatibility layer against the exact Telegram/Opexless API surface.
3. Insert startup/shutdown calls at audited ApplicationLoader/service lifecycle points.
4. Insert the five hook bridges at the audited method anchors, preserving register/stack and exception semantics.
5. Integrate the required native libraries and ABI splits/packaging; check 64-bit/32-bit behavior.
6. Run Apktool decode/rebuild/decode round-trip and compare original DEX inventory, resources, manifest and unrelated behavior.
7. Verify app signing/update compatibility and keep secrets outside the repository.
8. Keep the original source APK immutable; generate a new candidate artifact and its hashes.

**Acceptance:** production `com.opexless.dev` APK installs, launches and starts the runtime; original Telegram flows still work; no probe shim is present; DEX/resource diff is explainable and repeatable.

### Gate 8 — Release QA and distribution

**Status: not started.**

1. Device/API matrix: supported Android versions, arm64-v8a and any intentionally supported 32-bit ABI; low-memory and cold-start cases.
2. Test install/update/disable/delete/restart, app upgrade, data migration, offline mode, storage pressure and rollback.
3. Test Python and Elyx plugins that use settings, events, UI, files and each exposed hook.
4. Test no-plugin baseline, malformed packages, permission denial, plugin exception loops and safe-mode recovery.
5. Measure startup cost, memory, CPU and hook overhead; remove debug probes/logging.
6. Complete license/attribution, privacy/security review, release notes, versioning and reproducible release artifact checksums.
7. Run final clean CI from the release commit and archive symbols/logs/test reports as appropriate.

**Acceptance:** all release gates are green, no known crash/data-loss blocker remains, install/update/rollback succeeds on the supported matrix and the signed release APK is reproducible from the documented pipeline.

## Completion estimate

These are engineering scope estimates, not measured code coverage:

- Research, upstream pinning and host/DEX mapping: approximately 80–90% complete.
- Standalone dependency/bootstrap prototype: approximately 60–70% complete; native ARM64 proof is still open.
- Complete feature integrated into the production Opexless APK: approximately **20% complete (rough range 15–25%)**.

The overall number is deliberately conservative. The biggest release-critical blocks — real host bridge, executable plugin lifecycle, real hook dispatch, manager UI, production DEX integration and release QA — are not complete. A passing disposable APK or compile-only CI must never be reported as a releasable plugin system.

## Execution rules

- Work in `stage2/host-api-audit` until the integration path is proven. Do not force-merge this branch into `main`.
- Every milestone must have code, tests and a clear acceptance result; update this file in the same change as the milestone.
- Keep disposable probe tests separate from production host tests and label them accurately.
- Prefer porting upstream behavior over inventing a superficially similar API.
- Do not ask the user to install a disposable probe APK. Ask for device validation only after a real integrated `com.opexless.dev` candidate exists.
- At each checkpoint report: commit, changed files, checks passed/failed, known blockers, next exact task.

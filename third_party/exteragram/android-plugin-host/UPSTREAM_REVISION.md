# ExteraGram Android plugin host source snapshot

- Upstream repository: https://github.com/exteraSquad/exteraGram
- Pinned upstream commit: `b4d852f48f2734a0bee1a74a0939be621612262a`
- Upstream subtree: `TMessagesProj/src/full/java/com/exteragram/messenger/plugins/`
- Imported subset: core controller/engine/model, hooks, settings, Xposed adapters, PipController, analyzer, updates and watchdog utilities.
- File count: 43
- Source bytes: 404784
- Local path: `third_party/exteragram/android-plugin-host/`

Files are unmodified source references from the pinned upstream revision. Copyright/license headers are preserved. No public catalog or repository-browsing UI source has been imported into this host snapshot. The installed-plugin UI source will be added separately when the port reaches that UI layer.

Licensing and attribution:
- `licenses/exteragram/LICENSE-GPL-3.0.txt`
- `licenses/exteragram/ADDITIONAL_TERMS.md`
- `THIRD_PARTY_NOTICES.md`

This directory is not a build-ready Opexless implementation. Upstream files depend on ExteraGram helpers, Gradle modules, Telegram classes, resources and build configuration that do not exist as source code in the reconstructed Opexless repository. Use it as the reference for faithful adaptation; do not directly compile or ship this directory without resolving those dependencies and preserving the GPL/additional-term obligations.

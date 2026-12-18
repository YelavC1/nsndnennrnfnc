# ExteraGram plugin SDK source snapshot

- Upstream repository: https://github.com/exteraSquad/exteraGram
- Pinned upstream commit: `b4d852f48f2734a0bee1a74a0939be621612262a`
- Source subtree: `plugins-pysdk/`
- Imported on: 2026-12-18
- Local path: `third_party/exteragram/plugins-pysdk/`

The files under `plugins-pysdk/` are an unmodified source snapshot from the pinned revision. Original copyright headers are preserved. Do not remove or rewrite upstream notices when adapting the runtime.

License and additional terms:
- `licenses/exteragram/LICENSE-GPL-3.0.txt`
- `licenses/exteragram/ADDITIONAL_TERMS.md`

The snapshot includes the Python plugin SDK and ElyxCore implementation, SDK build/signing tools, tests, and the partial-hooks example. It does not import ExteraGram's Android UI, app identity, catalog UI, or host controller implementation. Those host-side pieces must be ported and adapted to Opexless while preserving the plugin-facing contracts.

This source snapshot is the compatibility baseline for the Opexless port. Any local modifications must be made explicitly, documented, and covered by tests. Runtime Python bytecode must be built with Python 3.11, matching the pinned SDK assumptions.

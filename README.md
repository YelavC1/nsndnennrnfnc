# Opexgram APK-only recovery

Единственный исходный артефакт — APK, предоставленный пользователем. Неофициальные исходники и фанатские форки не используются как основа проекта.

- Package: `com.opexgram.messenger`
- APK SHA-256: `41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451`
- ZIP entries: 7,565
- Uncompressed entry size: 232,338,753 bytes
- DEX: 5
- Native libraries: 16 across arm64-v8a, armeabi-v7a, x86, x86_64

## Current state

The exact original APK is preserved in the separately delivered recovery archive. The APK has been inventoried and extracted locally for analysis. This is **not yet a recovered Gradle/Android Studio source project**: APKs contain compiled DEX and binary resources, not the original Java/Kotlin source, Gradle scripts or R8/ProGuard mapping.

See [RECONSTRUCTION.md](RECONSTRUCTION.md) for verified scope and limitations.

## Plugin system

The exteraGram/exteraless plugin runtime is not yet integrated. The intended implementation must include a real runtime, install-time static analysis, permission enforcement and an audit log. A UI-only mockup is not an acceptable result.

## Repository hygiene

The existing branch refs are currently four names pointing at the same commit. Branch deletion is not available through the connected GitHub operations in this session; no branch refs have been deleted. `main` remains the active development branch.

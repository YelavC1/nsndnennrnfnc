# APK-only reconstruction: verified status

## Verified directly from the uploaded artifact

| Field | Value |
|---|---|
| Package | `com.opexgram.messenger` (from previously extracted manifest metadata; re-decode required for independent confirmation) |
| APK SHA-256 | `41ecc6080d263efcf3ec9e8f202280767e4bdc2fec879ff2b5f3dcbde4b23451` |
| ZIP entries | 7,565 |
| Uncompressed entry size | 232,338,753 bytes |
| DEX files | 5 |
| Native libraries | 16 |
| ABIs | arm64-v8a, armeabi-v7a, x86, x86_64 |
| Resource entries | 7,146 |
| Asset entries | 264 |

## What is preserved

The recovery archive contains the exact uploaded APK and an inventory script/report. The APK itself retains its compiled manifest, resource table, resource files, assets, DEX bytecode, native libraries and META-INF entries.

## What is not yet recovered

- Original Java/Kotlin source files.
- Original Gradle/Android Studio project and dependency declarations.
- R8/ProGuard mapping and original unobfuscated names.
- A validated, buildable reconstruction.
- An integrated plugin runtime or plugin security scanner.

DEX can be decompiled into approximate Java-like output or disassembled to Smali, but neither restores the original source exactly. Native `.so` files remain compiled native binaries unless separately reverse engineered.

## Build and verification status

No Gradle build has been run. No APK rebuilt from reconstructed sources has been installed or tested. Therefore no claim of a successful baseline build or functional plugin integration is made.

## Next steps

1. Decode the binary Android manifest and resource table with compatible Android tooling.
2. Produce Java-like decompilation and retain DEX/Smali as the authoritative executable representation.
3. Reconstruct the Gradle project and dependencies manually.
4. Achieve and test a baseline build before plugin work.
5. Port runtime, plugin UI/catalog, static pre-install analysis, permission enforcement and audit logging; test with benign and deliberately suspicious test plugins.

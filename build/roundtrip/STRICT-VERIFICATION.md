# Strict verification criteria

The package parser matches the full `package:` line from `aapt dump badging` rather than matching suffixes such as `platformBuildVersionName`.

DEX discovery accepts `classes.dex` and numbered `classesN.dex` entries explicitly. The round-trip is considered valid only when exactly five DEX files exist in both APKs, the manifest package and version metadata match, and all 16 native library paths and SHA-256 hashes match exactly.

The no-op repack is expected to reserialize DEX files, so DEX byte-for-byte equality is not a requirement; the five original DEX paths and successful APK rebuild/signature verification are checked instead.

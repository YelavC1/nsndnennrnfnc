# Strict verification criteria

The package parser matches the full `package:` line from `aapt dump badging` rather than matching suffixes such as `platformBuildVersionName`.

DEX discovery accepts `classes.dex` and numbered `classesN.dex` entries explicitly. The round-trip is considered valid only when exactly five DEX files exist in both APKs, the manifest package and version metadata match, and all 16 native library paths and bytes remain unchanged.

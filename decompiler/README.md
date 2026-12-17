# JADX decompilation

This workspace is based only on the supplied Opexgram APK. The DEX files are extracted and indexed, but Java-like decompilation has not run in the current environment because the JADX binary could not be downloaded there.

On a network-enabled Linux/macOS machine with Java 11+:

```bash
./decompiler/run-jadx.sh ./Opexgram-13.4.6-beta11.apk ./jadx-output
```

The downloader pins official JADX 1.5.7 and verifies its release archive SHA-256 before extraction. Decompiled Java is approximate and may contain invalid/incomplete constructs due to obfuscation and compiler transformations. Keep the original DEX as the bytecode source of truth.

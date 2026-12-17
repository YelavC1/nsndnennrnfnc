# APK round-trip validation

This directory tracks the isolated no-op rebuild workflow. Generated APKs and reports are retained as GitHub Actions artifacts, not committed to the repository.

The first CI pass decoded, rebuilt, zipaligned, and test-signed the original APK. Its metadata and native library checks passed. The report parser was then tightened to ensure it reads the exact package field and enumerates all five DEX files before the result is considered final.

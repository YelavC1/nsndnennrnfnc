# BuildVars SDK compatibility patch (test-only)

The pinned ExteraGram SDK calls org.telegram.messenger.BuildVars.BUILD_VERSION as an integer. The original Opexgram 13.4.6-beta11 APK exposes BUILD_VERSION_STRING but does not define BUILD_VERSION:I.

The patcher in tools/patch_sdk_build_version.py adds this static field to a decoded BuildVars.smali file:

```smali
.field public static BUILD_VERSION:I = 0x121eb
```

0x121eb is the hexadecimal representation of the original APK versionCode/build number 74219. The tool requires the exact source version string 13.4.6-beta11, validates the target class, refuses conflicting or duplicate fields, preserves field order, and is idempotent.

Important boundaries:
- It edits a Smali text file only. It does not open or modify an APK.
- Run it only on a disposable Apktool decode or a copied test workspace.
- The original APK and primary Opexless APK must remain untouched.
- The field bridge alone does not provide ExteraGram host classes such as ExteraConfig, PluginsController, PyMethodHook or ClassProxy.
- Production _sdk_version.__start__() remains unverified until the version bridge and real host compatibility layer are assembled in a disposable APK and tested on the emulator.

Validation is performed by tools/tests/test_patch_sdk_build_version.py. The reverse-engineering workflow also applies the patch to a copy of the decoded source and attempts an Apktool rebuild/round-trip, without uploading or replacing the main APK.

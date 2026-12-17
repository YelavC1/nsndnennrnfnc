# Opexless plugin runtime build spike

This is a disposable Android test application, not an Opexless feature and not a production APK.

It tests whether the ExteraGram-pinned build stack can be resolved and packaged independently of the reconstructed Telegram client:

- Chaquopy 17.0.2 with Python 3.11;
- Extera hook-core 1.0.0 and its LSPlant / ShadowHook / HiddenApiBypass runtime dependencies;
- DexMaker 2.28.6;
- MVEL 2.5.4.Final.

The activity starts Python, imports a sample module, and checks that the Xposed-compatible API, DexMaker, and MVEL classes are present. CI then installs the probe on an Android emulator and verifies the success marker.

The Maven artifacts are resolved from the immutable ExteraGram source revision b4d852f48f2734a0bee1a74a0939be621612262a. They are not yet copied into the Opexless APK. Passing this probe will validate dependency packaging only; it will not yet prove that method hooks work against Opexless Telegram classes.

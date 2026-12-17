# Candidate plugin integration points (not yet verified)

These are names, method descriptors and access flags read from this APK's DEX index. They are candidate locations for later work, not confirmed safe patch points: method bodies and call order are not decompiled.

## App initialization

- Manifest Application class: org.telegram.messenger.ApplicationLoaderImpl.
- org.telegram.messenger.ApplicationLoader.postInitApplication() — public static, has code. Candidate lifecycle point, but actual call order and applicationContext readiness still need bytecode inspection.
- org.telegram.messenger.ApplicationLoader.getFilesDirFixed() — public static, has code. Possible storage helper; do not assume it is a safe plugin root before verifying policy.
- org.telegram.messenger.ApplicationLoader.attachBaseContext(Context) — public instance method. Too early to use without understanding startup ordering.

## Settings navigation

- org.telegram.ui.SettingsActivity.createView(Context) — public instance method.
- org.telegram.ui.SettingsActivity.onClick(UItem, View, int, float, float) — private instance dispatcher.
- org.telegram.ui.SettingsActivity.presentSettingFragment(BaseFragment) — private navigation helper.

## Required before any patch

1. Decompile the bodies and call sites in the exact APK revision.
2. Verify when ApplicationLoader.applicationContext becomes available.
3. Find a stable unused settings row ID and trace its click branch.
4. Trace document picker/activity-result handling for plugin import.
5. Only then add engine startup, catalog/list UI and install flow.

Do not hook these methods blindly. Their descriptors alone do not provide safe insertion offsets or prove call order.
# Identified Opexgram DEX/native surface

This is a descriptor/signature inventory, not decompiled Java source.

Static DEX indexing identified 11 owner classes and 71 methods with an Opexgram-specific owner or method-name marker:

- com.opexgram.core.ChatExportService — 9 methods; Android Service implementation.
- com.opexgram.core.OpexgramSecrets — 6 methods, including 3 native declarations.
- org.telegram.ui.Cells.ChatMessageCell — poll-results customization.
- org.telegram.ui.Cells.NotificationsCheckCell — Opexgram haptic hook.
- org.telegram.ui.ChatActivity — swipe actions, jump/page navigation, double tap, translation, round-message send and related callbacks.
- org.telegram.ui.Components.Bulletin — Opexgram error bulletin.
- org.telegram.ui.Components.ChatAvatarContainer — badge peer lookup.
- org.telegram.ui.Components.OpexgramStatusDrawable — badge/status rendering and peer binding.
- org.telegram.ui.DialogsActivity — back target and update hint/action.
- org.telegram.ui.ProfileActivity — profile badge rendering and peer lookup.
- org.telegram.ui.Stories.StoryViewer — Opexgram back target.

## JNI linkage

The three native declarations on com.opexgram.core.OpexgramSecrets have matching JNI exports in libtmessages.49.so for arm64-v8a, armeabi-v7a, x86 and x86_64:

- ageClientKeyNative
- appHashNative
- earlyAccessEnforcedNative

Only symbol names and library locations were recorded. The return values and function behavior were not extracted.

## Limits

Class/method names are partially obfuscated. This inventory does not include method-body decompilation and cannot prove that no hidden plugin implementation exists. The five DEX files are preserved and indexed in the delivered reconstruction archive. They are not yet decompiled to Java or Smali.
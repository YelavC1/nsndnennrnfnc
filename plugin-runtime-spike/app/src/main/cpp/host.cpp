/*
 * Native host bridge for the Opexless runtime dependency probe.
 * Based on exteraHook's upstream test-host JNI entry point.
 * Copyright (c) exteraHook, 2026.
 * Licensed under LGPL-3.0-or-later with the additional terms; see THIRD_PARTY_NOTICES.md.
 */
#include <jni.h>
#include <exterahook.h>

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *) {
    return ExteraHookJniOnLoad(vm);
}

JNIEXPORT void JNICALL JNI_OnUnload(JavaVM *vm, void *) {
    ExteraHookJniOnUnload(vm);
}

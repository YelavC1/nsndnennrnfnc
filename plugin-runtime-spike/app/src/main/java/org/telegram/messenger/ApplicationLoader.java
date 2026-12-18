package org.telegram.messenger;

import android.content.Context;

/** Probe-only stand-in for the ApplicationLoader static application context. */
public class ApplicationLoader {
    public static volatile Context applicationContext;
}

package com.exteragram.messenger.utils;

import android.content.Intent;

import com.exteragram.messenger.ExteraConfig;

/**
 * Narrow Opexless intent hook target expected by the pinned Python SDK.
 *
 * Custom intent matching and callback dispatch are installed by the SDK's
 * IntentsManager hook. The host method handles only the built-in safe-mode
 * action here; unrelated intents remain available to the normal app router.
 */
public final class IntentsController {
    public static final String SAFE_MODE_INTENT = "com.exteragram.plugins.safemode";
    private static final IntentsController INSTANCE = new IntentsController();

    private IntentsController() {}

    public static IntentsController getInstance() {
        return INSTANCE;
    }

    public boolean handleIntent(Intent intent) {
        if (intent == null) return false;
        if (SAFE_MODE_INTENT.equals(intent.getAction())) {
            ExteraConfig.setPluginsSafeMode(true);
            ExteraConfig.setPluginsEngine(false);
            return true;
        }
        return false;
    }
}

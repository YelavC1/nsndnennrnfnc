package org.telegram.messenger;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

public final class AndroidUtilities {
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private AndroidUtilities() {}
    public static void runOnUIThread(Runnable runnable) { HANDLER.post(runnable); }
    public static void runOnUIThread(Runnable runnable, long delay) { HANDLER.postDelayed(runnable, delay); }
    public static void cancelRunOnUIThread(Runnable runnable) { HANDLER.removeCallbacks(runnable); }
    public static boolean addToClipboard(CharSequence text) { return false; }
    public static void updateViewVisibilityAnimated(View view, boolean visible) {}
    public static boolean openForView(
            java.io.File file,
            String fileName,
            String mimeType,
            android.app.Activity activity,
            org.telegram.ui.ActionBar.Theme.ResourcesProvider resourcesProvider,
            boolean restrict) {
        return file != null && file.isFile() && activity != null;
    }
}

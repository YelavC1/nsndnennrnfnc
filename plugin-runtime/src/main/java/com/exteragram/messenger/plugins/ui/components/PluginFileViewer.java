/*
 * This is the source code of exteraGram for Android.
 *
 * We do not and cannot prevent the use of our code,
 * but be respectful and credit the original author.
 *
 * Copyright @exteraGram, 2022-2026
 *
 * Licensed under the GNU GPL v. 3 or later, with the additional terms
 * in licenses/exteragram/ADDITIONAL_TERMS.md.
 */

package com.exteragram.messenger.plugins.ui.components;

import android.app.Activity;
import android.content.Context;
import android.text.TextUtils;

import com.exteragram.messenger.plugins.PluginsConstants;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

/**
 * Safe plugin file opener compatible with Elyx' Java API.
 *
 * Text/ZIP/binary files are handed to Telegram's FileProvider-backed viewer.
 * The upstream in-app Markdown/ArticleViewer preview is intentionally deferred.
 */
public final class PluginFileViewer {
    private static final long MAX_FILE_SIZE = 512L * 1024L;
    private static final int SNIFF_LENGTH = 8192;

    private PluginFileViewer() {}

    public static boolean canOpen(File file) {
        if (file == null || !file.exists() || !file.isFile()
                || file.length() <= 0 || file.length() > MAX_FILE_SIZE) {
            return false;
        }
        return isText(file);
    }

    public static boolean openExternally(
            BaseFragment fragment,
            File file,
            String fileName
    ) {
        Activity activity = fragment == null ? null : fragment.getParentActivity();
        if (activity == null || file == null || !file.exists() || !file.isFile()) {
            return false;
        }

        boolean zip = isZip(file);
        boolean text = !zip && isText(file);
        String displayName = fileName == null || fileName.trim().isEmpty()
                ? file.getName() : fileName.trim();
        if (!displayName.contains(".")) {
            displayName += zip ? ".zip" : (text ? ".txt" : ".bin");
        }

        String mimeType = zip
                ? "application/zip"
                : (text ? "text/plain" : "application/octet-stream");
        Theme.ResourcesProvider resourcesProvider = fragment.getResourceProvider();
        try {
            return AndroidUtilities.openForView(
                    file,
                    displayName,
                    mimeType,
                    activity,
                    resourcesProvider,
                    false
            );
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Opexless currently uses the system viewer for text as well; the in-app
     * Markdown article preview can be added without changing this API later.
     */
    public static boolean open(BaseFragment fragment, File file, String fileName) {
        return openExternally(fragment, file, fileName);
    }

    private static boolean isText(File file) {
        byte[] buffer = new byte[SNIFF_LENGTH];
        try (FileInputStream input = new FileInputStream(file)) {
            int read = input.read(buffer);
            if (read <= 0) return false;
            for (int i = 0; i < read; i++) {
                if (buffer[i] == 0) return false;
            }
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    private static boolean isZip(File file) {
        byte[] header = new byte[4];
        try (FileInputStream input = new FileInputStream(file)) {
            if (input.read(header) != header.length) return false;
            return header[0] == 0x50 && header[1] == 0x4b
                    && (header[2] == 0x03 || header[2] == 0x05 || header[2] == 0x07);
        } catch (IOException ignored) {
            return false;
        }
    }
}

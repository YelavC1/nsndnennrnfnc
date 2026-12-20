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

import android.view.View;

/**
 * Actions exposed by an installed-plugin card.
 *
 * This is the exact delegate contract used by ExteraGram's PluginCell.
 * It does not implement a manager screen or perform the actions itself.
 */
public interface PluginCellDelegate {
    void sharePlugin();

    void openInExternalApp();

    void deletePlugin();

    void togglePlugin(View view);

    void openPluginSettings();

    void pinPlugin(View view);

    boolean canOpenInExternalApp();
}

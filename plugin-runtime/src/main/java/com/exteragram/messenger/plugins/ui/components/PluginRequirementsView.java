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

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Compact, wrapping chip view for the package requirements declared by a plugin.
 *
 * Clicking a normal package requirement opens only its canonical PyPI project
 * page. Direct URLs and VCS requirements are deliberately not launched.
 */
public final class PluginRequirementsView extends ViewGroup {
    private static final Pattern NAME_PATTERN =
            Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*");
    private static final Pattern EXTRAS_PATTERN =
            Pattern.compile("\\[[A-Za-z0-9,._\\s-]*\\]");

    private final int itemSpacing;
    private final int lineSpacing;

    public PluginRequirementsView(Context context) {
        this(context, null);
    }

    /**
     * Signature matches the upstream Kotlin constructor used by PluginCell.
     * The Opexless implementation keeps a neutral chip style and does not
     * depend on ExteraGram's app-specific Theme resource provider.
     */
    public PluginRequirementsView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        itemSpacing = dp(4f);
        lineSpacing = dp(4f);
        setClipChildren(false);
        setClipToPadding(false);
    }

    public void setRequirements(List<String> requirements) {
        removeAllViews();
        if (requirements == null || requirements.isEmpty()) {
            setVisibility(GONE);
            requestLayout();
            return;
        }

        setVisibility(VISIBLE);
        for (String requirement : requirements) {
            if (requirement == null || requirement.trim().isEmpty()) continue;
            final String value = requirement.trim();
            TextView chip = new TextView(getContext());
            chip.setText(value);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f);
            chip.setTextColor(Color.rgb(45, 54, 66));
            int horizontal = dp(6f);
            int vertical = dp(2f);
            chip.setPadding(horizontal, vertical, horizontal, vertical);

            GradientDrawable background = new GradientDrawable();
            background.setColor(Color.rgb(235, 239, 244));
            background.setCornerRadius(dp(6f));
            chip.setBackground(background);
            chip.setClickable(requirementUrl(value) != null);
            chip.setFocusable(requirementUrl(value) != null);
            if (requirementUrl(value) != null) {
                chip.setOnClickListener(view -> openRequirement(value));
            }
            addView(chip, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        }
        requestLayout();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int widthMode = MeasureSpec.getMode(widthMeasureSpec);
        int availableWidth = Math.max(0, widthSize - getPaddingLeft() - getPaddingRight());
        int contentLimit = widthMode == MeasureSpec.UNSPECIFIED
                ? Integer.MAX_VALUE : availableWidth;

        int x = 0;
        int y = 0;
        int rowHeight = 0;
        int maxChildWidth = 0;
        boolean hasChild = false;

        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            measureChild(child, widthMeasureSpec, heightMeasureSpec);

            int childWidth = child.getMeasuredWidth();
            int childHeight = child.getMeasuredHeight();
            if (hasChild && x + childWidth > contentLimit) {
                maxChildWidth = Math.max(maxChildWidth, x - itemSpacing);
                x = 0;
                y += rowHeight + lineSpacing;
                rowHeight = 0;
            }

            x += childWidth + itemSpacing;
            rowHeight = Math.max(rowHeight, childHeight);
            hasChild = true;
        }

        if (hasChild) {
            maxChildWidth = Math.max(maxChildWidth, x - itemSpacing);
            y += rowHeight;
        }

        int desiredWidth = maxChildWidth + getPaddingLeft() + getPaddingRight();
        int desiredHeight = y + getPaddingTop() + getPaddingBottom();
        int measuredWidth = resolveSize(desiredWidth, widthMeasureSpec);
        int measuredHeight = resolveSize(desiredHeight, heightMeasureSpec);
        setMeasuredDimension(measuredWidth, measuredHeight);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int availableWidth = right - left - getPaddingLeft() - getPaddingRight();
        int x = getPaddingLeft();
        int y = getPaddingTop();
        int rowHeight = 0;
        boolean hasChild = false;

        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;

            int childWidth = child.getMeasuredWidth();
            int childHeight = child.getMeasuredHeight();
            if (hasChild && x - getPaddingLeft() + childWidth > availableWidth) {
                x = getPaddingLeft();
                y += rowHeight + lineSpacing;
                rowHeight = 0;
            }

            child.layout(x, y, x + childWidth, y + childHeight);
            x += childWidth + itemSpacing;
            rowHeight = Math.max(rowHeight, childHeight);
            hasChild = true;
        }
    }

    private void openRequirement(String requirement) {
        String url = requirementUrl(requirement);
        if (url == null) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            if (!(getContext() instanceof android.app.Activity)) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            getContext().startActivity(intent);
        } catch (ActivityNotFoundException ignored) {
            // No browser is available; keep the manager UI responsive.
        } catch (Throwable ignored) {
            // Opening an external package page must not crash the host.
        }
    }

    private int dp(float value) {
        return (int) (TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                getResources().getDisplayMetrics()
        ) + 0.5f);
    }

    /** Returns the package name plus a leading extras expression, if present. */
    public static String requirementName(String requirement) {
        if (requirement == null) return "";
        String trimmed = requirement.trim();
        Matcher name = NAME_PATTERN.matcher(trimmed);
        if (!name.lookingAt()) return trimmed;

        String result = name.group();
        Matcher extras = EXTRAS_PATTERN.matcher(trimmed.substring(name.end()));
        if (extras.lookingAt()) result += extras.group();
        return result;
    }

    /**
     * Returns a canonical PyPI project URL for a package requirement.
     * Direct URLs and VCS requirements remain non-clickable.
     */
    public static String requirementUrl(String requirement) {
        if (requirement == null) return null;
        String trimmed = requirement.trim();
        if (trimmed.contains("://")) return null;

        Matcher name = NAME_PATTERN.matcher(trimmed);
        if (!name.lookingAt()) return null;
        String project = name.group();
        return "https://pypi.org/project/" + project + "/";
    }

    private static int dp(Context context, float value) {
        return (int) (TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                context.getResources().getDisplayMetrics()
        ) + 0.5f);
    }
}

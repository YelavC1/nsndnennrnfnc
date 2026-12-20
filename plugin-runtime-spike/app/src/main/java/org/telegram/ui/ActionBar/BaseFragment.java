package org.telegram.ui.ActionBar;

import android.app.Activity;

/** Test-only BaseFragment contract subset used by the plugin file-viewer probe. */
public class BaseFragment {
    public Activity parentActivity;
    public Theme.ResourcesProvider resourceProvider;

    public Activity getParentActivity() { return parentActivity; }
    public Theme.ResourcesProvider getResourceProvider() { return resourceProvider; }
}

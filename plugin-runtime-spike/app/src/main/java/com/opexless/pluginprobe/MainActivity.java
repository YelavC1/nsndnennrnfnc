package com.opexless.pluginprobe;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

public final class MainActivity extends Activity {
    private static final String TAG = "OPEXLESS_PLUGIN_PROBE";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String result;
        try {
            if (!Python.isStarted()) {
                Python.start(new AndroidPlatform(getApplicationContext()));
            }

            Python python = Python.getInstance();
            String pythonResult = python.getModule("probe_plugin")
                    .callAttr("run")
                    .toJava(String.class);

            Class.forName("de.robv.android.xposed.XC_MethodHook");
            Class.forName("de.robv.android.xposed.XposedBridge");
            Class.forName("com.android.dx.TypeId");
            Class.forName("org.mvel2.MVEL");

            result = "PASS\nPython: " + pythonResult
                    + "\nXposed bridge: present"
                    + "\nDexMaker: present"
                    + "\nMVEL: present";
            Log.i(TAG, "RESULT=PASS " + result.replace('\n', ' '));
        } catch (Throwable error) {
            result = "FAIL\n" + error.getClass().getName() + ": " + error.getMessage();
            Log.e(TAG, "RESULT=FAIL", error);
        }

        TextView view = new TextView(this);
        view.setText(result);
        view.setTextSize(18);
        view.setPadding(32, 32, 32, 32);
        setContentView(view);
    }
}

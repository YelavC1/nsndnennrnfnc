package com.opexless.pluginprobe;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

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

            File sdkArchive = copyAsset("plugins_pysdk/sdk-x86_64.zip");
            File sdkVersion = copyAsset("plugins_pysdk/v.txt");
            File pluginFile = copyAsset("plugin-source.plugin");
            File elyxArchive = copyAsset("plugin-archive.elyx");

            Python python = Python.getInstance();
            String pythonResult = python.getModule("probe_plugin")
                    .callAttr(
                            "run",
                            sdkArchive.getAbsolutePath(),
                            sdkVersion.getAbsolutePath(),
                            pluginFile.getAbsolutePath(),
                            elyxArchive.getAbsolutePath()
                    )
                    .toJava(String.class);

            Class.forName("de.robv.android.xposed.XC_MethodHook");
            Class.forName("de.robv.android.xposed.XposedBridge");
            Class.forName("com.android.dx.TypeId");
            Class.forName("org.mvel2.MVEL");

            result = "PASS\n" + pythonResult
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
        view.setTextSize(16);
        view.setPadding(32, 32, 32, 32);
        setContentView(view);
    }

    private File copyAsset(String assetName) throws IOException {
        File output = new File(getFilesDir(), assetName);
        File parent = output.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Unable to create asset destination: " + parent);
        }
        try (InputStream input = getAssets().open(assetName);
             FileOutputStream stream = new FileOutputStream(output)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                stream.write(buffer, 0, count);
            }
            stream.flush();
        }
        return output;
    }
}

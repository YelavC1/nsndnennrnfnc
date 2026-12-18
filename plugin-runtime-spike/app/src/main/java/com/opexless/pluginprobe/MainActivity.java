package com.opexless.pluginprobe;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class MainActivity extends Activity {
    private static final String TAG = "OPEXLESS_PLUGIN_PROBE";
    private static final int MAX_ENTRIES = 100_000;
    private static final long MAX_TOTAL_UNCOMPRESSED = 2L * 1024L * 1024L * 1024L;
    private static final long MAX_SINGLE_FILE = 512L * 1024L * 1024L;
    private static final double MAX_COMPRESSION_RATIO = 500.0;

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
            File sdkDirectory = extractSdkArchive(sdkArchive);

            Python python = Python.getInstance();
            String pythonResult = python.getModule("probe_plugin")
                    .callAttr(
                            "run",
                            sdkDirectory.getAbsolutePath(),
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
                    + "\nSDK extraction: atomic validation passed"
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

    private File extractSdkArchive(File archiveFile) throws IOException {
        File sdkRoot = new File(getFilesDir(), "chaquopy");
        if (!sdkRoot.isDirectory() && !sdkRoot.mkdirs()) {
            throw new IOException("Unable to create SDK root: " + sdkRoot);
        }
        File destination = new File(sdkRoot, "plugins-sdk");
        File temporary = new File(sdkRoot, "plugins-sdk.tmp");
        File backup = new File(sdkRoot, "plugins-sdk.backup");

        deleteRecursively(temporary);
        deleteRecursively(backup);
        if (!temporary.mkdirs()) {
            throw new IOException("Unable to create SDK staging folder: " + temporary);
        }

        boolean installed = false;
        try (ZipFile zip = new ZipFile(archiveFile)) {
            if (zip.size() > MAX_ENTRIES) {
                throw new IOException("SDK archive has too many entries: " + zip.size());
            }

            Enumeration<? extends ZipEntry> entries = zip.entries();
            long totalBytes = 0L;
            byte[] buffer = new byte[16 * 1024];

            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name == null || name.isEmpty() || name.startsWith("/") ||
                        name.indexOf('\\0') >= 0 || name.indexOf('\\\\') >= 0) {
                    throw new IOException("Invalid SDK archive path: " + name);
                }
                for (String part : name.split("/")) {
                    if ("..".equals(part) || ".".equals(part)) {
                        throw new IOException("Unsafe SDK archive path: " + name);
                    }
                }

                File output = new File(temporary, name);
                String rootCanonical = temporary.getCanonicalPath() + File.separator;
                String outputCanonical = output.getCanonicalPath();
                if (!outputCanonical.startsWith(rootCanonical) && !outputCanonical.equals(temporary.getCanonicalPath())) {
                    throw new IOException("SDK archive path escapes staging directory: " + name);
                }

                if (entry.isDirectory()) {
                    if (!output.isDirectory() && !output.mkdirs()) {
                        throw new IOException("Unable to create SDK directory: " + output);
                    }
                    continue;
                }

                long declaredSize = entry.getSize();
                long compressedSize = entry.getCompressedSize();
                if (declaredSize > MAX_SINGLE_FILE) {
                    throw new IOException("SDK entry is too large: " + name);
                }
                if (declaredSize > 0 && compressedSize > 0 &&
                        ((double) declaredSize / (double) compressedSize) > MAX_COMPRESSION_RATIO) {
                    throw new IOException("SDK entry compression ratio is too high: " + name);
                }

                File parent = output.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("Unable to create SDK entry folder: " + parent);
                }

                long entryBytes = 0L;
                try (InputStream input = zip.getInputStream(entry);
                     FileOutputStream stream = new FileOutputStream(output)) {
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        entryBytes += count;
                        totalBytes += count;
                        if (entryBytes > MAX_SINGLE_FILE || totalBytes > MAX_TOTAL_UNCOMPRESSED) {
                            throw new IOException("SDK archive exceeded uncompressed size limits");
                        }
                        stream.write(buffer, 0, count);
                    }
                    stream.flush();
                }
                if (declaredSize >= 0 && entryBytes != declaredSize) {
                    throw new IOException("SDK entry size mismatch: " + name);
                }
            }

            String[] requiredFiles = {
                    "base_plugin.pyc",
                    "_sdk_version.pyc",
                    "plugin_settings.pyc",
                    "extera_utils/metadata_parser.pyc",
                    "elyxcore/_plugin.pyc",
                    "elyxcore/_plugin_engine.pyc",
                    "v.txt"
            };
            for (String name : requiredFiles) {
                File required = new File(temporary, name);
                if (!required.isFile() || required.length() <= 0) {
                    throw new IOException("SDK archive is missing a required module: " + name);
                }
            }

            if (destination.exists() && !destination.renameTo(backup)) {
                throw new IOException("Unable to preserve previous SDK directory");
            }
            if (!temporary.renameTo(destination)) {
                if (backup.exists()) {
                    backup.renameTo(destination);
                }
                throw new IOException("Unable to atomically activate staged SDK directory");
            }
            installed = true;
            deleteRecursively(backup);
            return destination;
        } finally {
            if (!installed) {
                deleteRecursively(temporary);
                if (!destination.exists() && backup.exists()) {
                    backup.renameTo(destination);
                }
            }
        }
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        if (!file.delete()) {
            file.deleteOnExit();
        }
    }
}

package com.opexless.plugins.runtime;

import android.content.res.AssetManager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Installs the ABI-specific, pinned Python SDK into app-private storage.
 *
 * Extraction is staged beside the destination and activated by directory
 * rename. A failed extraction never replaces a previously working SDK.
 */
public final class SdkArchiveInstaller {
    private static final int MAX_ENTRIES = 100_000;
    private static final long MAX_ARCHIVE_BYTES = 128L * 1024L * 1024L;
    private static final long MAX_TOTAL_UNCOMPRESSED = 2L * 1024L * 1024L * 1024L;
    private static final long MAX_SINGLE_FILE = 512L * 1024L * 1024L;
    private static final double MAX_COMPRESSION_RATIO = 500.0;
    private static final int MAX_VERSION_BYTES = 64 * 1024;

    private static final String[] REQUIRED_FILES = {
            "base_plugin.pyc",
            "_sdk_version.pyc",
            "plugin_settings.pyc",
            "extera_utils/metadata_parser.pyc",
            "elyxcore/_plugin.pyc",
            "elyxcore/_plugin_engine.pyc",
            "v.txt"
    };

    private SdkArchiveInstaller() {}

    public static InstalledSdk install(
            AssetManager assets,
            String[] supportedAbis,
            File appFilesDirectory
    ) throws IOException {
        if (assets == null || appFilesDirectory == null) {
            throw new IllegalArgumentException("Assets and app files directory are required");
        }

        String sdkVersion = readAssetText(assets, "plugins_pysdk/v.txt");
        String abi = selectAbi(assets, supportedAbis);
        String assetPath = "plugins_pysdk/sdk-" + abi + ".zip";

        File root = new File(appFilesDirectory, "opexless-python");
        ensureDirectory(root);
        File archive = new File(root, "sdk-" + abi + ".zip.tmp");
        File destination = new File(root, "plugins-sdk");

        try {
            copyAsset(assets, assetPath, archive, MAX_ARCHIVE_BYTES);
            installArchive(archive, destination, sdkVersion);
            return new InstalledSdk(destination, abi, sdkVersion);
        } finally {
            deleteRecursively(archive);
        }
    }

    private static String selectAbi(AssetManager assets, String[] supportedAbis) throws IOException {
        Set<String> available = new HashSet<>();
        String[] names = assets.list("plugins_pysdk");
        if (names != null) {
            Collections.addAll(available, names);
        }

        if (supportedAbis != null) {
            for (String abi : supportedAbis) {
                if (abi != null && available.contains("sdk-" + abi + ".zip")) {
                    return abi;
                }
            }
        }
        throw new IOException("No ExteraGram SDK archive matches device ABIs: "
                + joinAbis(supportedAbis));
    }

    private static String joinAbis(String[] abis) {
        if (abis == null || abis.length == 0) {
            return "unknown";
        }
        StringBuilder builder = new StringBuilder();
        for (String abi : abis) {
            if (builder.length() > 0) {
                builder.append(", ");
            }
            builder.append(abi);
        }
        return builder.toString();
    }

    private static String readAssetText(AssetManager assets, String path) throws IOException {
        try (InputStream input = assets.open(path);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            int total = 0;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > MAX_VERSION_BYTES) {
                    throw new IOException("SDK version asset exceeds size limit");
                }
                output.write(buffer, 0, count);
            }
            String value = output.toString(StandardCharsets.UTF_8.name()).trim();
            if (value.isEmpty() || value.contains("|")) {
                throw new IOException("Invalid SDK version asset: " + value);
            }
            return value;
        }
    }

    private static void copyAsset(
            AssetManager assets,
            String assetPath,
            File destination,
            long maxBytes
    ) throws IOException {
        try (InputStream input = assets.open(assetPath);
             FileOutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[16 * 1024];
            long total = 0;
            int count;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > maxBytes) {
                    throw new IOException("SDK archive exceeds compressed size limit");
                }
                output.write(buffer, 0, count);
            }
            output.flush();
        }
    }

    private static void installArchive(File archive, File destination, String assetVersion)
            throws IOException {
        File parent = destination.getParentFile();
        ensureDirectory(parent);
        File staging = new File(parent, destination.getName() + ".staging");
        File backup = new File(parent, destination.getName() + ".backup");
        deleteRecursively(staging);
        deleteRecursively(backup);
        ensureDirectory(staging);

        boolean activated = false;
        try (ZipFile zip = new ZipFile(archive)) {
            if (zip.size() > MAX_ENTRIES) {
                throw new IOException("SDK archive has too many entries: " + zip.size());
            }

            Set<String> writtenFiles = new HashSet<>();
            Enumeration<? extends ZipEntry> entries = zip.entries();
            byte[] buffer = new byte[16 * 1024];
            long totalBytes = 0;

            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                validateEntryName(name);

                File output = new File(staging, name);
                String stagingPath = staging.getCanonicalPath();
                String outputPath = output.getCanonicalPath();
                if (!outputPath.startsWith(stagingPath + File.separator)
                        && !outputPath.equals(stagingPath)) {
                    throw new IOException("SDK entry escapes staging directory: " + name);
                }

                if (entry.isDirectory()) {
                    ensureDirectory(output);
                    continue;
                }

                if (!writtenFiles.add(name)) {
                    throw new IOException("Duplicate SDK archive entry: " + name);
                }

                long declaredSize = entry.getSize();
                long compressedSize = entry.getCompressedSize();
                if (declaredSize > MAX_SINGLE_FILE) {
                    throw new IOException("SDK entry exceeds per-file size limit: " + name);
                }
                if (declaredSize > 0 && compressedSize > 0
                        && (double) declaredSize / (double) compressedSize > MAX_COMPRESSION_RATIO) {
                    throw new IOException("SDK entry exceeds compression-ratio limit: " + name);
                }

                File outputParent = output.getParentFile();
                ensureDirectory(outputParent);
                long entryBytes = 0;
                try (InputStream input = zip.getInputStream(entry);
                     FileOutputStream stream = new FileOutputStream(output)) {
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        entryBytes += count;
                        totalBytes += count;
                        if (entryBytes > MAX_SINGLE_FILE || totalBytes > MAX_TOTAL_UNCOMPRESSED) {
                            throw new IOException("SDK archive exceeds expanded size limits");
                        }
                        stream.write(buffer, 0, count);
                    }
                    stream.flush();
                }
                if (declaredSize >= 0 && entryBytes != declaredSize) {
                    throw new IOException("SDK entry size mismatch: " + name);
                }
            }

            for (String required : REQUIRED_FILES) {
                File requiredFile = new File(staging, required);
                if (!requiredFile.isFile() || requiredFile.length() <= 0) {
                    throw new IOException("SDK archive is missing required module: " + required);
                }
            }

            String archiveVersion = readFileText(new File(staging, "v.txt"), MAX_VERSION_BYTES);
            String archiveVersionNumber = archiveVersion.split("\\|", -1)[0].trim();
            if (!assetVersion.equals(archiveVersionNumber)) {
                throw new IOException("SDK version mismatch: asset=" + assetVersion
                        + ", archive=" + archiveVersion);
            }

            if (destination.exists() && !destination.renameTo(backup)) {
                throw new IOException("Unable to preserve previous SDK installation");
            }
            if (!staging.renameTo(destination)) {
                if (backup.exists()) {
                    backup.renameTo(destination);
                }
                throw new IOException("Unable to activate staged SDK installation");
            }

            activated = true;
            deleteRecursively(backup);
        } finally {
            if (!activated) {
                deleteRecursively(staging);
                if (!destination.exists() && backup.exists()) {
                    backup.renameTo(destination);
                }
            }
        }
    }

    private static String readFileText(File file, int maxBytes) throws IOException {
        if (file.length() > maxBytes) {
            throw new IOException("SDK version marker exceeds size limit");
        }
        try (InputStream input = new java.io.FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            return output.toString(StandardCharsets.UTF_8.name()).trim();
        }
    }

    private static void validateEntryName(String name) throws IOException {
        if (name == null || name.isEmpty() || name.startsWith("/") || name.contains("//")
                || name.indexOf('\0') >= 0 || name.indexOf('\\') >= 0) {
            throw new IOException("Invalid SDK archive path: " + name);
        }
        String[] parts = name.split("/");
        for (String part : parts) {
            if (part.isEmpty() || ".".equals(part) || "..".equals(part)) {
                if (!name.endsWith("/") || !"".equals(part)) {
                    throw new IOException("Unsafe SDK archive path: " + name);
                }
            }
        }
    }

    private static void ensureDirectory(File directory) throws IOException {
        if (directory == null) {
            throw new IOException("Missing SDK directory parent");
        }
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Unable to create SDK directory: " + directory);
        }
    }

    private static void deleteRecursively(File file) throws IOException {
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
        if (!file.delete() && file.exists()) {
            throw new IOException("Unable to delete temporary SDK path: " + file);
        }
    }

    public static final class InstalledSdk {
        public final File directory;
        public final String abi;
        public final String version;

        private InstalledSdk(File directory, String abi, String version) {
            this.directory = directory;
            this.abi = abi;
            this.version = version;
        }
    }
}

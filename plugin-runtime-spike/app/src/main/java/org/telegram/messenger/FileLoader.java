package org.telegram.messenger;

import java.io.File;

public final class FileLoader {
    public static final int MEDIA_DIR_CACHE = 0;
    public static final int MEDIA_DIR_FILES = 1;
    public static final int MEDIA_DIR_IMAGE = 2;
    public static final int MEDIA_DIR_VIDEO = 3;
    public static final int MEDIA_DIR_AUDIO = 4;
    public static final int MEDIA_DIR_DOCUMENT = 5;
    private FileLoader() {}
    public static File getDirectory(int type) { return new File("/tmp"); }
}

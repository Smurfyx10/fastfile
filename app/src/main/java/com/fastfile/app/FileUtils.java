package com.fastfile.app;

import android.os.Build;
import android.os.StatFs;
import android.webkit.MimeTypeMap;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/** Pure helpers for paths, names, types, sizes and dates. */
public final class FileUtils {

    public static final int CAT_FILE = 0;
    public static final int CAT_FOLDER = 1;
    public static final int CAT_IMAGE = 2;
    public static final int CAT_AUDIO = 3;
    public static final int CAT_VIDEO = 4;
    public static final int CAT_ARCHIVE = 5;
    public static final int CAT_TEXT = 6;
    public static final int CAT_PDF = 7;
    public static final int CAT_APK = 8;

    private FileUtils() {
    }

    // ------------------------------------------------------------------ paths
    public static String normalize(String path) {
        if (path == null || path.length() == 0) {
            return "/";
        }
        boolean absolute = path.charAt(0) == '/';
        ArrayList<String> parts = new ArrayList<>();
        String[] raw = path.split("/");
        for (String part : raw) {
            if (part.length() == 0 || ".".equals(part)) {
                continue;
            }
            if ("..".equals(part)) {
                if (!parts.isEmpty()) {
                    parts.remove(parts.size() - 1);
                }
            } else {
                parts.add(part);
            }
        }
        if (parts.isEmpty()) {
            return absolute ? "/" : ".";
        }
        StringBuilder builder = new StringBuilder();
        if (absolute) {
            builder.append('/');
        }
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                builder.append('/');
            }
            builder.append(parts.get(i));
        }
        return builder.toString();
    }

    public static String join(String dir, String name) {
        String base = normalize(dir);
        if ("/".equals(base)) {
            return normalize("/" + name);
        }
        return normalize(base + "/" + name);
    }

    public static String nameOf(String path) {
        String clean = normalize(path);
        if ("/".equals(clean)) {
            return "/";
        }
        int slash = clean.lastIndexOf('/');
        return slash < 0 ? clean : clean.substring(slash + 1);
    }

    public static String parentOf(String path) {
        String clean = normalize(path);
        if ("/".equals(clean)) {
            return "/";
        }
        int slash = clean.lastIndexOf('/');
        if (slash <= 0) {
            return "/";
        }
        return clean.substring(0, slash);
    }

    /** True when child is the parent folder itself or is inside it. */
    public static boolean isUnderOrSame(String child, String parent) {
        String c = normalize(child);
        String p = normalize(parent);
        if (c.equals(p)) {
            return true;
        }
        if ("/".equals(p)) {
            return c.startsWith("/");
        }
        return c.startsWith(p + "/");
    }

    // ------------------------------------------------------------------ names and types
    public static String extension(String name) {
        if (name == null) {
            return "";
        }
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot == name.length() - 1) {
            return "";
        }
        return name.substring(dot + 1).toLowerCase(Locale.US);
    }

    public static int category(FileItem item) {
        if (item.directory) {
            return CAT_FOLDER;
        }
        String ext = extension(item.name);
        if ("jpg".equals(ext) || "jpeg".equals(ext) || "png".equals(ext) || "gif".equals(ext)
                || "bmp".equals(ext) || "webp".equals(ext) || "heic".equals(ext) || "heif".equals(ext)
                || "tif".equals(ext) || "tiff".equals(ext) || "svg".equals(ext) || "ico".equals(ext)
                || "raw".equals(ext) || "dng".equals(ext)) {
            return CAT_IMAGE;
        }
        if ("mp3".equals(ext) || "wav".equals(ext) || "ogg".equals(ext) || "oga".equals(ext)
                || "flac".equals(ext) || "m4a".equals(ext) || "aac".equals(ext) || "mid".equals(ext)
                || "midi".equals(ext) || "amr".equals(ext) || "opus".equals(ext) || "wma".equals(ext)) {
            return CAT_AUDIO;
        }
        if ("mp4".equals(ext) || "mkv".equals(ext) || "avi".equals(ext) || "mov".equals(ext)
                || "3gp".equals(ext) || "3g2".equals(ext) || "webm".equals(ext) || "flv".equals(ext)
                || "wmv".equals(ext) || "m4v".equals(ext) || "mpg".equals(ext) || "mpeg".equals(ext)
                || "ts".equals(ext) || "rmvb".equals(ext)) {
            return CAT_VIDEO;
        }
        if ("zip".equals(ext) || "rar".equals(ext) || "7z".equals(ext) || "tar".equals(ext)
                || "gz".equals(ext) || "bz2".equals(ext) || "xz".equals(ext) || "tgz".equals(ext)
                || "iso".equals(ext) || "cab".equals(ext) || "lz".equals(ext) || "lzma".equals(ext)
                || "zst".equals(ext) || "xapk".equals(ext)) {
            return CAT_ARCHIVE;
        }
        if ("pdf".equals(ext)) {
            return CAT_PDF;
        }
        if ("apk".equals(ext) || "apks".equals(ext)) {
            return CAT_APK;
        }
        if ("txt".equals(ext) || "md".equals(ext) || "markdown".equals(ext) || "log".equals(ext)
                || "ini".equals(ext) || "conf".equals(ext) || "cfg".equals(ext) || "properties".equals(ext)
                || "csv".equals(ext) || "tsv".equals(ext) || "json".equals(ext) || "xml".equals(ext)
                || "yaml".equals(ext) || "yml".equals(ext) || "html".equals(ext) || "htm".equals(ext)
                || "css".equals(ext) || "js".equals(ext) || "java".equals(ext) || "kt".equals(ext)
                || "c".equals(ext) || "h".equals(ext) || "cpp".equals(ext) || "hpp".equals(ext)
                || "cs".equals(ext) || "py".equals(ext) || "rb".equals(ext) || "go".equals(ext)
                || "rs".equals(ext) || "php".equals(ext) || "sh".equals(ext) || "bat".equals(ext)
                || "doc".equals(ext) || "docx".equals(ext) || "xls".equals(ext) || "xlsx".equals(ext)
                || "ppt".equals(ext) || "pptx".equals(ext) || "rtf".equals(ext) || "epub".equals(ext)
                || "odt".equals(ext) || "ods".equals(ext) || "odp".equals(ext)) {
            return CAT_TEXT;
        }
        return CAT_FILE;
    }

    public static int iconFor(FileItem item) {
        switch (category(item)) {
            case CAT_FOLDER:
                return R.drawable.ic_type_folder;
            case CAT_IMAGE:
                return R.drawable.ic_type_image;
            case CAT_AUDIO:
                return R.drawable.ic_type_audio;
            case CAT_VIDEO:
                return R.drawable.ic_type_video;
            case CAT_ARCHIVE:
                return R.drawable.ic_type_archive;
            case CAT_TEXT:
                return R.drawable.ic_type_text;
            case CAT_PDF:
                return R.drawable.ic_type_pdf;
            case CAT_APK:
                return R.drawable.ic_type_apk;
            default:
                return R.drawable.ic_type_file;
        }
    }

    public static String typeLabel(FileItem item) {
        switch (category(item)) {
            case CAT_FOLDER:
                return "Folder";
            case CAT_IMAGE:
                return "Image";
            case CAT_AUDIO:
                return "Audio";
            case CAT_VIDEO:
                return "Video";
            case CAT_ARCHIVE:
                return "Archive";
            case CAT_TEXT:
                return "Text or document";
            case CAT_PDF:
                return "PDF document";
            case CAT_APK:
                return "Android app package";
            default:
                return "File";
        }
    }

    /** Higher rank means later in a type sort. */
    public static int sortRank(FileItem item) {
        switch (category(item)) {
            case CAT_FOLDER:
                return 0;
            case CAT_IMAGE:
                return 1;
            case CAT_VIDEO:
                return 2;
            case CAT_AUDIO:
                return 3;
            case CAT_TEXT:
                return 4;
            case CAT_PDF:
                return 5;
            case CAT_ARCHIVE:
                return 6;
            case CAT_APK:
                return 7;
            default:
                return 8;
        }
    }

    public static String mimeType(String name) {
        String ext = extension(name);
        if ("apk".equals(ext) || "apks".equals(ext)) {
            return "application/vnd.android.package-archive";
        }
        String mime = null;
        if (ext.length() > 0) {
            try {
                mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            } catch (Exception ignored) {
                mime = null;
            }
        }
        if (mime != null) {
            return mime;
        }
        if ("md".equals(ext) || "markdown".equals(ext)) {
            return "text/markdown";
        }
        if ("log".equals(ext) || "ini".equals(ext) || "conf".equals(ext) || "cfg".equals(ext)
                || "properties".equals(ext) || "yaml".equals(ext) || "yml".equals(ext)
                || "java".equals(ext) || "kt".equals(ext) || "py".equals(ext) || "sh".equals(ext)
                || "c".equals(ext) || "h".equals(ext) || "cpp".equals(ext) || "hpp".equals(ext)) {
            return "text/plain";
        }
        return null;
    }

    /** MIME for an ACTION_VIEW intent. Unknown types fall back to a category wildcard. */
    public static String mimeForOpen(String name) {
        String mime = mimeType(name);
        if (mime != null) {
            return mime;
        }
        String ext = extension(name);
        if ("zip".equals(ext) || "xapk".equals(ext)) {
            return "application/zip";
        }
        if ("rar".equals(ext)) {
            return "application/x-rar-compressed";
        }
        if ("7z".equals(ext)) {
            return "application/x-7z-compressed";
        }
        if ("epub".equals(ext)) {
            return "application/epub+zip";
        }
        if ("doc".equals(ext) || "docx".equals(ext) || "rtf".equals(ext) || "odt".equals(ext)) {
            return "application/msword";
        }
        if ("xls".equals(ext) || "xlsx".equals(ext) || "ods".equals(ext)) {
            return "application/vnd.ms-excel";
        }
        if ("ppt".equals(ext) || "pptx".equals(ext) || "odp".equals(ext)) {
            return "application/vnd.ms-powerpoint";
        }
        FileItem probe = new FileItem(name, "/" + name, false, false, 0, 0, "", null);
        switch (category(probe)) {
            case CAT_IMAGE:
                return "image/*";
            case CAT_AUDIO:
                return "audio/*";
            case CAT_VIDEO:
                return "video/*";
            case CAT_TEXT:
                return "text/plain";
            default:
                return "*/*";
        }
    }

    // ------------------------------------------------------------------ text formats
    public static String formatSize(long bytes) {
        if (bytes < 0) {
            return "";
        }
        if (bytes < 1024) {
            return bytes + " B";
        }
        double value = bytes;
        String[] units = {"KB", "MB", "GB", "TB"};
        int index = -1;
        while (value >= 1024.0 && index < units.length - 1) {
            value /= 1024.0;
            index++;
        }
        if (value >= 100.0) {
            return String.format(Locale.US, "%.0f %s", value, units[index]);
        }
        return String.format(Locale.US, "%.1f %s", value, units[index]);
    }

    public static String formatDate(long millis) {
        if (millis <= 0) {
            return "";
        }
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(millis));
    }

    /** Free bytes for the file system that holds path, or -1 when it cannot be read. */
    @SuppressWarnings("deprecation")
    public static long freeSpace(String path) {
        try {
            StatFs stat = new StatFs(path);
            long blocks;
            long blockSize;
            if (Build.VERSION.SDK_INT >= 18) {
                blocks = stat.getAvailableBlocksLong();
                blockSize = stat.getBlockSizeLong();
            } else {
                blocks = stat.getAvailableBlocks();
                blockSize = stat.getBlockSize();
            }
            return blocks * blockSize;
        } catch (Throwable ignored) {
            return -1;
        }
    }
}

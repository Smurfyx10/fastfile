package com.fastfile.app;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * File access for normal mode and root mode.
 *
 * Normal mode uses java.io. Root mode runs short commands through "su -c".
 * Every path that reaches a shell is absolute and single-quoted, so leading
 * dashes and spaces in names are safe.
 */
public final class FileSystem {

    /** Android 6+ (toybox): mode, links, owner, group, size, date, name. */
    private static final Pattern LS_LINE = Pattern.compile(
            "^([dlbcps-][rwxstST-]{9}[.+@]?)\\s+\\d+\\s+(\\S+)\\s+(\\S+)\\s+([\\d,]+)\\s+"
                    + "(\\d{4}-\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}(?::\\d{2})?|[A-Za-z]{3}\\s+\\d{1,2}\\s+(?:\\d{2}:\\d{2}|\\d{4}))\\s+(.+)$");

    /**
     * Android 4.x/5.x (toolbox): mode, owner, group, [size], date, name.
     * Old ls does not print a link count and omits the size for folders and links.
     */
    private static final Pattern LS_LINE_LEGACY = Pattern.compile(
            "^([dlbcps-][rwxstST-]{9}[.+@]?)\\s+(\\S+)\\s+(\\S+)\\s+"
                    + "(?:(\\d+(?:,\\s*\\d+)?)\\s+)?"
                    + "(\\d{4}-\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}(?::\\d{2})?|[A-Za-z]{3}\\s+\\d{1,2}\\s+(?:\\d{2}:\\d{2}|\\d{4}))\\s+(.+)$");

    private static final String[] LS_DATE_PATTERNS = {
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "MMM dd HH:mm",
            "MMM dd yyyy"
    };

    private static final String RC_MARKER = "__FASTFILE_RC=";

    private static volatile boolean rootCpAvailable = false;
    // 0 = not checked yet, 1 = su accepts -c, 2 = use an interactive root shell.
    private static volatile int suDashCMode = 0;

    private FileSystem() {
    }

    public interface Progress {
        void onProgress(String message);
    }

    public static final class Result {
        public final boolean ok;
        public final String error;
        public final String output;
        public final int exit;
        public final boolean timedOut;

        private Result(boolean ok, String error, String output, int exit, boolean timedOut) {
            this.ok = ok;
            this.error = error;
            this.output = output == null ? "" : output;
            this.exit = exit;
            this.timedOut = timedOut;
        }

        public static Result ok(String output) {
            return new Result(true, null, output, 0, false);
        }

        public static Result fail(String error) {
            return new Result(false, error == null ? "Unknown error." : error, "", -1, false);
        }
    }

    public static final class ListResult {
        public final List<FileItem> items;
        public final String error;

        private ListResult(List<FileItem> items, String error) {
            this.items = items;
            this.error = error;
        }

        public static ListResult success(List<FileItem> items) {
            return new ListResult(items, null);
        }

        public static ListResult failure(String error) {
            return new ListResult(null, error == null ? "Unknown error." : error);
        }
    }

    // ------------------------------------------------------------------ root shell
    private static String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    /**
     * Run one command as root. Most root managers accept "su -c command".
     * Older AOSP su builds treat the first argument as a uid and reject -c;
     * for those, fall back to sending the command to an interactive root shell.
     */
    public static Result su(String command, int timeoutSeconds) {
        if (suDashCMode == 2) {
            return suViaStdin(command, timeoutSeconds);
        }
        Result result = suWithDashC(command, timeoutSeconds);
        if (result.ok) {
            if (suDashCMode == 0) {
                suDashCMode = 1;
            }
            return result;
        }
        if (suDashCMode == 0 && !result.timedOut) {
            String lower = result.output.toLowerCase(Locale.US);
            if (lower.contains("invalid uid/gid") || lower.contains("invalid option")
                    || lower.contains("unknown option") || lower.contains("usage:")) {
                suDashCMode = 2;
                return suViaStdin(command, timeoutSeconds);
            }
        }
        return result;
    }

    /**
     * Run one command through "su -c". Output and error text are merged.
     * A reader thread lets us give up after timeoutSeconds even if su waits
     * for a permission prompt.
     */
    private static Result suWithDashC(final String command, int timeoutSeconds) {
        Process process = null;
        final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            ProcessBuilder builder = new ProcessBuilder("su", "-c", command);
            builder.redirectErrorStream(true);
            process = builder.start();
            final InputStream in = process.getInputStream();
            Thread reader = new Thread(new Runnable() {
                @Override
                public void run() {
                    byte[] chunk = new byte[4096];
                    int count;
                    try {
                        while ((count = in.read(chunk)) != -1) {
                            buffer.write(chunk, 0, count);
                        }
                    } catch (IOException ignored) {
                    } finally {
                        closeQuietly(in);
                    }
                }
            }, "fastfile-su-reader");
            reader.setDaemon(true);
            reader.start();

            long deadline = System.currentTimeMillis() + Math.max(1, timeoutSeconds) * 1000L;
            while (reader.isAlive() && System.currentTimeMillis() < deadline) {
                try {
                    reader.join(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    process.destroy();
                    return new Result(false, "Interrupted.", buffer.toString(), -1, false);
                }
            }
            if (reader.isAlive()) {
                process.destroy();
                try {
                    reader.join(300);
                } catch (InterruptedException ignored) {
                }
                return new Result(false, "Root access timed out.", buffer.toString(), -1, true);
            }
            int exit = process.waitFor();
            return new Result(exit == 0, null, buffer.toString(), exit, false);
        } catch (Exception e) {
            if (process != null) {
                process.destroy();
            }
            String message = e.getMessage();
            if (message == null || message.length() == 0) {
                message = e.toString();
            }
            return new Result(false, message, buffer.toString(), -1, false);
        }
    }

    /**
     * Send a command to an interactive root shell and read its exit status
     * from a marker line. This works with AOSP su and root managers that do
     * not support -c.
     */
    private static Result suViaStdin(final String command, int timeoutSeconds) {
        Process process = null;
        final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            ProcessBuilder builder = new ProcessBuilder("su");
            builder.redirectErrorStream(true);
            process = builder.start();
            final InputStream in = process.getInputStream();
            Thread reader = new Thread(new Runnable() {
                @Override
                public void run() {
                    byte[] chunk = new byte[4096];
                    int count;
                    try {
                        while ((count = in.read(chunk)) != -1) {
                            buffer.write(chunk, 0, count);
                        }
                    } catch (IOException ignored) {
                    } finally {
                        closeQuietly(in);
                    }
                }
            }, "fastfile-su-reader");
            reader.setDaemon(true);
            reader.start();

            try {
                OutputStream stdin = process.getOutputStream();
                String script = command + "\necho '" + RC_MARKER + "'$?\nexit\n";
                stdin.write(script.getBytes("UTF-8"));
                stdin.flush();
                stdin.close();
            } catch (IOException ignored) {
                // The process may have exited already; the reader still has its output.
            }

            long deadline = System.currentTimeMillis() + Math.max(1, timeoutSeconds) * 1000L;
            while (reader.isAlive() && System.currentTimeMillis() < deadline) {
                try {
                    reader.join(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    process.destroy();
                    return new Result(false, "Interrupted.", buffer.toString(), -1, false);
                }
            }
            if (reader.isAlive()) {
                process.destroy();
                try {
                    reader.join(300);
                } catch (InterruptedException ignored) {
                }
                return new Result(false, "Root access timed out.", buffer.toString(), -1, true);
            }
            int processExit = process.waitFor();
            String text = buffer.toString();
            int marker = text.lastIndexOf(RC_MARKER);
            if (marker >= 0) {
                String rest = text.substring(marker + RC_MARKER.length());
                int newline = rest.indexOf('\n');
                String codeText = (newline >= 0 ? rest.substring(0, newline) : rest).trim();
                int exit = -1;
                try {
                    exit = Integer.parseInt(codeText);
                } catch (NumberFormatException ignored) {
                    exit = -1;
                }
                return new Result(exit == 0, null, text.substring(0, marker), exit, false);
            }
            return new Result(processExit == 0, null, text, processExit, false);
        } catch (Exception e) {
            if (process != null) {
                process.destroy();
            }
            String message = e.getMessage();
            if (message == null || message.length() == 0) {
                message = e.toString();
            }
            return new Result(false, message, buffer.toString(), -1, false);
        }
    }

    private static String errorText(Result result) {
        if (result.timedOut) {
            return "Root access timed out. Check the root prompt.";
        }
        String text = result.output == null ? "" : result.output.trim();
        if (text.length() > 0) {
            int newline = text.indexOf('\n');
            if (newline > 0) {
                text = text.substring(0, newline);
            }
            text = text.trim();
            if (text.length() > 180) {
                text = text.substring(0, 180);
            }
            return text;
        }
        if (result.error != null && result.error.length() > 0) {
            return result.error;
        }
        return "Root command failed (code " + result.exit + ").";
    }

    private static Result rootOk(String command, int timeoutSeconds) {
        Result result = su(command, timeoutSeconds);
        if (result.ok) {
            return Result.ok(result.output);
        }
        return Result.fail(errorText(result));
    }

    public static boolean isRootAvailable(int timeoutSeconds) {
        Result result = su("id", timeoutSeconds);
        return !result.timedOut && result.exit == 0 && result.output.contains("uid=0");
    }

    // ------------------------------------------------------------------ listing
    public static ListResult list(String dir, boolean root) {
        return root ? listRoot(dir) : listJava(dir);
    }

    private static ListResult listJava(String dir) {
        File folder = new File(dir);
        if (!folder.exists()) {
            return ListResult.failure("This folder does not exist.");
        }
        if (!folder.isDirectory()) {
            return ListResult.failure("This is not a folder.");
        }
        File[] children;
        try {
            children = folder.listFiles();
        } catch (SecurityException e) {
            children = null;
        }
        if (children == null) {
            return ListResult.failure("Cannot read this folder. Allow storage access or turn on root access in Settings.");
        }
        ArrayList<FileItem> items = new ArrayList<>();
        for (File child : children) {
            String name = child.getName();
            boolean isDirectory = child.isDirectory();
            long size = isDirectory ? 0 : child.length();
            long modified = child.lastModified();
            items.add(new FileItem(name, FileUtils.join(dir, name), isDirectory, false,
                    size, modified, FileUtils.formatDate(modified), null));
        }
        return ListResult.success(items);
    }

    private static ListResult listRoot(String dir) {
        Result result = su("ls -la " + quote(dir), 25);
        if (!result.ok) {
            return ListResult.failure(errorText(result));
        }
        ArrayList<FileItem> items = new ArrayList<>();
        String[] lines = result.output.split("\\r?\\n");
        for (String line : lines) {
            if (line.length() == 0) {
                continue;
            }
            Matcher matcher = LS_LINE.matcher(line);
            if (!matcher.matches()) {
                matcher = LS_LINE_LEGACY.matcher(line);
            }
            if (!matcher.matches()) {
                continue;
            }
            String perms = matcher.group(1);
            String owner = matcher.group(2);
            String group = matcher.group(3);
            String sizeText = matcher.group(4);
            String dateText = matcher.group(5).replaceAll("\\s+", " ").trim();
            String name = matcher.group(6);
            boolean symlink = perms.charAt(0) == 'l';
            String target = null;
            if (symlink) {
                int arrow = name.indexOf(" -> ");
                if (arrow > 0) {
                    target = name.substring(arrow + 4);
                    name = name.substring(0, arrow);
                }
            }
            if (name.length() == 0 || ".".equals(name) || "..".equals(name)) {
                continue;
            }
            String path = FileUtils.join(dir, name);
            boolean directory;
            if (symlink) {
                directory = isDirectoryRoot(path);
            } else {
                directory = perms.charAt(0) == 'd';
            }
            long size = 0;
            if (!directory && sizeText != null) {
                try {
                    size = Long.parseLong(sizeText.replace(",", "").trim());
                } catch (NumberFormatException ignored) {
                    size = 0;
                }
            }
            long modified = parseLsDate(dateText);
            String details = perms + "  " + owner + ":" + group;
            if (symlink) {
                details += "  link -> " + (target == null ? "?" : target);
            }
            items.add(new FileItem(name, path, directory, symlink, size, modified, dateText, details));
        }
        return ListResult.success(items);
    }

    /**
     * cd is a shell builtin in every Android version, including 4.0 where
     * toolbox has no test/[ command. It follows links to folders.
     */
    private static boolean isDirectoryRoot(String path) {
        Result result = su("cd " + quote(path) + " 2>/dev/null", 25);
        return !result.timedOut && result.exit == 0;
    }

    private static long parseLsDate(String text) {
        String clean = text.replaceAll("\\s+", " ").trim();
        for (String pattern : LS_DATE_PATTERNS) {
            SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
            format.setLenient(false);
            ParsePosition position = new ParsePosition(0);
            Date date = format.parse(clean, position);
            if (date != null) {
                return date.getTime();
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------ checks
    public static boolean exists(String path, boolean root) {
        if (root) {
            // ls -d works for files, folders and links, and exists in all toolbox versions.
            Result result = su("ls -d " + quote(path) + " >/dev/null 2>&1", 20);
            return !result.timedOut && result.exit == 0;
        }
        return new File(path).exists();
    }

    public static boolean isDirectory(String path, boolean root) {
        if (root) {
            return isDirectoryRoot(path);
        }
        return new File(path).isDirectory();
    }

    public static String uniquePath(boolean root, String dir, String name, boolean directory) {
        String base = name;
        String extension = "";
        if (!directory) {
            int dot = name.lastIndexOf('.');
            if (dot > 0) {
                base = name.substring(0, dot);
                extension = name.substring(dot);
            }
        }
        for (int index = 1; index < 10000; index++) {
            String candidate = FileUtils.join(dir, base + " (" + index + ")" + extension);
            if (!exists(candidate, root)) {
                return candidate;
            }
        }
        return FileUtils.join(dir, base + " (" + System.currentTimeMillis() + ")" + extension);
    }

    // ------------------------------------------------------------------ create, delete, rename
    public static Result mkdir(String path, boolean root) {
        if (root) {
            return rootOk("mkdir " + quote(path), 60);
        }
        if (new File(path).mkdir()) {
            return Result.ok("");
        }
        return Result.fail("Could not create the folder. The name may already exist, or storage access may be missing.");
    }

    public static Result createFile(String path, boolean root) {
        if (root) {
            return rootOk("touch " + quote(path), 60);
        }
        try {
            if (new File(path).createNewFile()) {
                return Result.ok("");
            }
            return Result.fail("Could not create the file. The name may already exist.");
        } catch (IOException e) {
            return Result.fail(messageOf(e, "Could not create the file."));
        } catch (SecurityException e) {
            return Result.fail("Storage access is missing. Allow access or turn on root access in Settings.");
        }
    }

    public static Result delete(String path, boolean root) {
        if (FileUtils.normalize(path).equals("/")) {
            return Result.fail("The root folder cannot be deleted.");
        }
        if (root) {
            return rootOk("rm -rf " + quote(path), 3600);
        }
        File target = new File(path);
        if (!target.exists()) {
            return Result.fail("The item no longer exists.");
        }
        if (deleteJava(target)) {
            return Result.ok("");
        }
        return Result.fail("Could not delete " + FileUtils.nameOf(path) + ". Some files may be read-only.");
    }

    private static boolean deleteJava(File file) {
        if (file.isDirectory() && !isSymlink(file)) {
            File[] children = file.listFiles();
            if (children == null) {
                return false;
            }
            for (File child : children) {
                if (!deleteJava(child)) {
                    return false;
                }
            }
        }
        return file.delete();
    }

    /** Checks only the final path part, so a symlinked parent like /sdcard is not treated as a link. */
    private static boolean isSymlink(File file) {
        try {
            File parent = file.getParentFile();
            if (parent == null) {
                return false;
            }
            File expected = new File(parent.getCanonicalFile(), file.getName());
            return !expected.getCanonicalFile().equals(expected.getAbsoluteFile());
        } catch (IOException e) {
            return false;
        }
    }

    public static Result rename(String src, String dst, boolean root) {
        if (root) {
            return rootOk("mv " + quote(src) + " " + quote(dst), 300);
        }
        File source = new File(src);
        File target = new File(dst);
        if (source.renameTo(target)) {
            return Result.ok("");
        }
        try {
            copyJava(source, target, null);
        } catch (Exception e) {
            deleteJava(target);
            return Result.fail(messageOf(e, "Could not rename the item."));
        }
        if (!deleteJava(source)) {
            return Result.fail("The item was copied, but the old name could not be removed.");
        }
        return Result.ok("");
    }

    // ------------------------------------------------------------------ copy and move
    public static Result copy(String src, String dst, boolean root, Progress progress) {
        if (FileUtils.isUnderOrSame(dst, src)) {
            return Result.fail("A folder cannot be copied into itself.");
        }
        if (!root) {
            File source = new File(src);
            if (!source.exists()) {
                return Result.fail("The item no longer exists.");
            }
            try {
                copyJava(source, new File(dst), progress);
                return Result.ok("");
            } catch (Exception e) {
                return Result.fail(messageOf(e, "Copy failed."));
            }
        }
        return copyRoot(src, dst, progress);
    }

    private static Result copyRoot(String src, String dst, Progress progress) {
        if (progress != null) {
            progress.onProgress("Copying " + FileUtils.nameOf(src));
        }
        if (hasRootCp()) {
            Result result = su("cp -R " + quote(src) + " " + quote(dst), 3600);
            if (result.ok) {
                return Result.ok(result.output);
            }
            return Result.fail(errorText(result));
        }
        return copyRootFallback(src, dst, progress);
    }

    /** The old Android 4.x toolbox has no cp. Build copies from mkdir and cat. */
    private static Result copyRootFallback(String src, String dst, Progress progress) {
        if (progress != null) {
            progress.onProgress("Copying " + FileUtils.nameOf(src));
        }
        Result dirCheck = su("cd " + quote(src) + " 2>/dev/null", 25);
        boolean directory = !dirCheck.timedOut && dirCheck.exit == 0;
        if (!directory) {
            Result result = su("cat " + quote(src) + " > " + quote(dst), 3600);
            if (result.ok) {
                return Result.ok("");
            }
            return Result.fail(errorText(result));
        }
        Result mkdir = su("mkdir -p " + quote(dst), 60);
        if (!mkdir.ok) {
            return Result.fail(errorText(mkdir));
        }
        ListResult children = listRoot(src);
        if (children.error != null) {
            return Result.fail("Cannot read folder " + FileUtils.nameOf(src) + ": " + children.error);
        }
        for (FileItem child : children.items) {
            Result result = copyRootFallback(child.path, FileUtils.join(dst, child.name), progress);
            if (!result.ok) {
                return result;
            }
        }
        return Result.ok("");
    }

    /** Cached only when true: if root was not granted earlier, check again on the next call. */
    private static boolean hasRootCp() {
        if (rootCpAvailable) {
            return true;
        }
        Result result = su("command -v cp", 10);
        if (!result.timedOut && result.exit == 0 && result.output.trim().length() > 0) {
            rootCpAvailable = true;
            return true;
        }
        return false;
    }

    public static Result move(String src, String dst, boolean root, Progress progress) {
        if (FileUtils.isUnderOrSame(dst, src)) {
            return Result.fail("A folder cannot be moved into itself.");
        }
        if (progress != null) {
            progress.onProgress("Moving " + FileUtils.nameOf(src));
        }
        if (root) {
            Result moved = su("mv " + quote(src) + " " + quote(dst), 600);
            if (moved.ok) {
                return Result.ok(moved.output);
            }
            // mv can fail across file systems on old toolbox builds.
            Result copied = copyRoot(src, dst, progress);
            if (!copied.ok) {
                deleteRootQuietly(dst);
                return copied;
            }
            Result deleted = delete(src, true);
            if (!deleted.ok) {
                return Result.fail("Copied, but could not remove the source: " + deleted.error);
            }
            return Result.ok("");
        }
        File source = new File(src);
        File target = new File(dst);
        if (!source.exists()) {
            return Result.fail("The item no longer exists.");
        }
        if (source.renameTo(target)) {
            return Result.ok("");
        }
        try {
            copyJava(source, target, progress);
        } catch (Exception e) {
            deleteJava(target);
            return Result.fail(messageOf(e, "Move failed."));
        }
        if (!deleteJava(source)) {
            return Result.fail("The item was copied, but the source could not be removed.");
        }
        return Result.ok("");
    }

    private static void deleteRootQuietly(String path) {
        try {
            su("rm -rf " + quote(path), 120);
        } catch (Throwable ignored) {
        }
    }

    private static void copyJava(File src, File dst, Progress progress) throws IOException {
        if (!src.exists()) {
            throw new IOException("The source no longer exists.");
        }
        if (progress != null) {
            progress.onProgress("Copying " + src.getName());
        }
        if (src.isDirectory()) {
            if (dst.exists()) {
                if (!dst.isDirectory()) {
                    throw new IOException("Cannot replace a file with the folder " + src.getName() + ".");
                }
            } else if (!dst.mkdirs()) {
                throw new IOException("Cannot create folder " + dst.getName() + ".");
            }
            File[] children = src.listFiles();
            if (children == null) {
                throw new IOException("Cannot read folder " + src.getName() + ".");
            }
            for (File child : children) {
                copyJava(child, new File(dst, child.getName()), progress);
            }
            dst.setLastModified(src.lastModified());
        } else {
            File parent = dst.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IOException("Cannot create folder " + parent.getName() + ".");
            }
            FileInputStream in = null;
            FileOutputStream out = null;
            try {
                in = new FileInputStream(src);
                out = new FileOutputStream(dst);
                byte[] buffer = new byte[65536];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                out.flush();
            } finally {
                closeQuietly(out);
                closeQuietly(in);
            }
            dst.setLastModified(src.lastModified());
        }
    }

    private static String messageOf(Exception e, String fallback) {
        String message = e.getMessage();
        if (message == null || message.trim().length() == 0) {
            return fallback;
        }
        return message;
    }

    private static void closeQuietly(Closeable closeable) {
        if (closeable != null) {
            try {
                closeable.close();
            } catch (IOException ignored) {
            }
        }
    }
}

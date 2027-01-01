package com.fastfile.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/** Read-only provider so other apps can open files without file:// URIs. */
public class FastfileProvider extends ContentProvider {

    public static final String AUTHORITY = "com.fastfile.app.files";
    private static final String PATH_FILES = "file";

    public static Uri uriFor(File file) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(PATH_FILES)
                .appendQueryParameter("path", file.getAbsolutePath())
                .build();
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    private String pathFrom(Uri uri) throws FileNotFoundException {
        if (uri == null || !("/" + PATH_FILES).equals(uri.getPath())) {
            throw new FileNotFoundException("Unknown file URI.");
        }
        String path = uri.getQueryParameter("path");
        if (path == null || !path.startsWith("/")) {
            throw new FileNotFoundException("Missing file path.");
        }
        return path;
    }

    @Override
    public String getType(Uri uri) {
        try {
            String path = pathFrom(uri);
            String mime = FileUtils.mimeType(FileUtils.nameOf(path));
            return mime == null ? "*/*" : mime;
        } catch (FileNotFoundException e) {
            return null;
        }
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode == null || !mode.startsWith("r")) {
            throw new FileNotFoundException("Fastfile shares files as read-only.");
        }
        File file = new File(pathFrom(uri));
        if (!file.exists() || file.isDirectory() || !file.canRead()) {
            throw new FileNotFoundException("The file cannot be read by Fastfile.");
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Read-only provider.");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only provider.");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only provider.");
    }
}

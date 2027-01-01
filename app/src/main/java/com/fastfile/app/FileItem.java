package com.fastfile.app;

/** One row in a folder. Root listings also keep the raw permission text in details. */
public final class FileItem {

    public final String name;
    public final String path;
    public final boolean directory;
    public final boolean symlink;
    public final long size;
    public final long lastModified;
    public final String dateText;
    public final String details;

    public FileItem(String name, String path, boolean directory, boolean symlink,
                    long size, long lastModified, String dateText, String details) {
        this.name = name;
        this.path = path;
        this.directory = directory;
        this.symlink = symlink;
        this.size = size;
        this.lastModified = lastModified;
        this.dateText = dateText;
        this.details = details;
    }
}

package com.usman.usfilemanagerpro;

import java.io.File;

public class FileItem {
    public final File file;
    public final String name;
    public final boolean isDirectory;
    public final long size;
    public final long lastModified;
    public final int childCount;
    public final String extraSubtitle;
    public final String trashId;

    public FileItem(File file) {
        this(file, file.getName(), null, null);
    }

    public FileItem(File file, String displayName, String extraSubtitle, String trashId) {
        this.file = file;
        this.name = displayName;
        this.isDirectory = file.isDirectory();
        this.lastModified = file.lastModified();
        this.extraSubtitle = extraSubtitle;
        this.trashId = trashId;
        if (isDirectory) {
            String[] list = file.list();
            this.childCount = (list == null) ? 0 : list.length;
            this.size = 0;
        } else {
            this.childCount = 0;
            this.size = file.length();
        }
    }
}

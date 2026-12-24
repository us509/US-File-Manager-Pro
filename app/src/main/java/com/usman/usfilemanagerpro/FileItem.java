package com.usman.usfilemanagerpro;

import java.io.File;

public class FileItem {
    public final File file;
    public final String name;
    public final boolean isDirectory;
    public final long size;
    public final long lastModified;
    public final int childCount;

    public FileItem(File file) {
        this.file = file;
        this.name = file.getName();
        this.isDirectory = file.isDirectory();
        this.lastModified = file.lastModified();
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

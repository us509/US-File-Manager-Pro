package com.usman.usfilemanagerpro;

import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.webkit.MimeTypeMap;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

public class FileUtils {

    public static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.getDefault(), "%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(Locale.getDefault(), "%.2f MB", mb);
        double gb = mb / 1024.0;
        return String.format(Locale.getDefault(), "%.2f GB", gb);
    }

    public static String formatDate(long millis) {
        return new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(new Date(millis));
    }

    public static String getExtension(String name) {
        int dot = name.lastIndexOf('.');
        if (dot >= 0 && dot < name.length() - 1) {
            return name.substring(dot + 1).toLowerCase(Locale.ROOT);
        }
        return "";
    }

    public static String getMimeType(File file) {
        String ext = getExtension(file.getName());
        if (!ext.isEmpty()) {
            String type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (type != null) return type;
        }
        return "*/*";
    }

    public static String getCategoryBadgeText(FileItem item) {
        if (item.isDirectory) return "DIR";
        String ext = getExtension(item.name);
        switch (ext) {
            case "mp3": case "wav": case "m4a": case "aac": case "ogg": case "flac":
                return "AUD";
            case "mp4": case "mkv": case "avi": case "mov": case "3gp": case "webm":
                return "VID";
            case "jpg": case "jpeg": case "png": case "gif": case "webp": case "bmp":
                return "IMG";
            case "pdf":
                return "PDF";
            case "zip": case "rar": case "7z": case "tar": case "gz":
                return "ZIP";
            case "apk": case "apks": case "xapk":
                return "APK";
            case "txt": case "doc": case "docx": case "json": case "xml": case "java": case "lua": case "log":
                return "DOC";
            default:
                return ext.isEmpty() ? "FILE" : ext.substring(0, Math.min(3, ext.length())).toUpperCase(Locale.ROOT);
        }
    }

    public static int getCategoryColorRes(FileItem item) {
        if (item.isDirectory) return R.color.badge_folder;
        String ext = getExtension(item.name);
        switch (ext) {
            case "mp3": case "wav": case "m4a": case "aac": case "ogg": case "flac":
                return R.color.badge_audio;
            case "mp4": case "mkv": case "avi": case "mov": case "3gp": case "webm":
                return R.color.badge_video;
            case "jpg": case "jpeg": case "png": case "gif": case "webp": case "bmp":
                return R.color.badge_image;
            case "pdf":
                return R.color.badge_pdf;
            case "zip": case "rar": case "7z": case "tar": case "gz":
                return R.color.badge_zip;
            case "apk": case "apks": case "xapk":
                return R.color.badge_apk;
            case "txt": case "doc": case "docx": case "json": case "xml": case "java": case "lua": case "log":
                return R.color.badge_doc;
            default:
                return R.color.badge_other;
        }
    }

    public static String getSpokenType(FileItem item) {
        if (item.isDirectory) return "Folder";
        String ext = getExtension(item.name);
        if (ext.isEmpty()) return "File";
        return ext.toUpperCase(Locale.ROOT) + " file";
    }

    public static List<File> getAvailableStorages(Context context) {
        List<File> storages = new ArrayList<>();
        File internal = Environment.getExternalStorageDirectory();
        if (internal != null && internal.exists()) {
            storages.add(internal);
        }
        File[] externalDirs = context.getExternalFilesDirs(null);
        if (externalDirs != null) {
            for (File dir : externalDirs) {
                if (dir == null) continue;
                String path = dir.getAbsolutePath();
                int idx = path.indexOf("/Android/data/");
                if (idx > 0) {
                    File root = new File(path.substring(0, idx));
                    if (root.exists() && !containsPath(storages, root)) {
                        storages.add(root);
                    }
                }
            }
        }
        return storages;
    }

    private static boolean containsPath(List<File> list, File target) {
        for (File f : list) {
            if (f.getAbsolutePath().equals(target.getAbsolutePath())) return true;
        }
        return false;
    }

    public static File getUniqueTargetFile(File destDir, String originalName) {
        File candidate = new File(destDir, originalName);
        if (!candidate.exists()) return candidate;

        String baseName = originalName;
        String ext = "";
        int dot = originalName.lastIndexOf('.');
        if (dot > 0) {
            baseName = originalName.substring(0, dot);
            ext = originalName.substring(dot);
        }
        int counter = 1;
        while (candidate.exists()) {
            candidate = new File(destDir, baseName + " (" + counter + ")" + ext);
            counter++;
        }
        return candidate;
    }

    public static boolean isChildPath(File parent, File potentialChild) {
        try {
            String p = parent.getCanonicalPath();
            String c = potentialChild.getCanonicalPath();
            return c.equals(p) || c.startsWith(p + File.separator);
        } catch (IOException e) {
            return false;
        }
    }

    public static boolean copyFileOrDirectory(File src, File destDir, AtomicBoolean cancelFlag) throws IOException {
        if (cancelFlag != null && cancelFlag.get()) return false;
        if (src.isDirectory() && isChildPath(src, destDir)) {
            throw new IOException("Cannot copy a folder inside itself");
        }
        File target = getUniqueTargetFile(destDir, src.getName());
        if (src.isDirectory()) {
            if (!target.mkdirs() && !target.exists()) {
                throw new IOException("Failed to create folder: " + target.getName());
            }
            File[] children = src.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (cancelFlag != null && cancelFlag.get()) return false;
                    copyFileOrDirectory(child, target, cancelFlag);
                }
            }
            return true;
        } else {
            copySingleFile(src, target, cancelFlag);
            return true;
        }
    }

    private static void copySingleFile(File src, File dst, AtomicBoolean cancelFlag) throws IOException {
        try (FileInputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buffer = new byte[32 * 1024];
            int len;
            while ((len = in.read(buffer)) > 0) {
                if (cancelFlag != null && cancelFlag.get()) {
                    out.flush();
                    dst.delete();
                    return;
                }
                out.write(buffer, 0, len);
            }
            out.flush();
        }
    }

    public static boolean moveFileOrDirectory(File src, File destDir, AtomicBoolean cancelFlag) throws IOException {
        if (cancelFlag != null && cancelFlag.get()) return false;
        if (src.getParentFile() != null && src.getParentFile().equals(destDir)) {
            return true;
        }
        if (src.isDirectory() && isChildPath(src, destDir)) {
            throw new IOException("Cannot move a folder inside itself");
        }
        File target = getUniqueTargetFile(destDir, src.getName());
        if (src.renameTo(target)) {
            return true;
        }
        boolean copied = copyFileOrDirectory(src, destDir, cancelFlag);
        if (copied && (cancelFlag == null || !cancelFlag.get())) {
            return deleteRecursively(src);
        }
        return false;
    }

    public static boolean deleteRecursively(File target) {
        if (target == null || !target.exists()) return true;
        if (target.isDirectory()) {
            File[] children = target.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (!deleteRecursively(child)) return false;
                }
            }
        }
        return target.delete();
    }

    public static long calculateSize(File target) {
        if (target == null || !target.exists()) return 0;
        if (!target.isDirectory()) return target.length();
        long total = 0;
        File[] children = target.listFiles();
        if (children != null) {
            for (File child : children) {
                total += calculateSize(child);
            }
        }
        return total;
    }

    public static void searchRecursive(File root, String queryLower, boolean showHidden,
                                       List<FileItem> results, int maxResults, AtomicBoolean cancelFlag) {
        if (root == null || !root.exists() || results.size() >= maxResults) return;
        if (cancelFlag != null && cancelFlag.get()) return;

        File[] files = root.listFiles();
        if (files == null) return;

        for (File f : files) {
            if (cancelFlag != null && cancelFlag.get()) return;
            if (results.size() >= maxResults) return;
            if (!showHidden && f.getName().startsWith(".")) continue;

            if (f.getName().toLowerCase(Locale.ROOT).contains(queryLower)) {
                results.add(new FileItem(f));
            }
            if (f.isDirectory()) {
                searchRecursive(f, queryLower, showHidden, results, maxResults, cancelFlag);
            }
        }
    }

    public static Uri getShareUri(Context context, File file) {
        return FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
    }
}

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
import java.nio.channels.FileChannel;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

public class FileUtils {

    public static final String CAT_DOWNLOADS = "DOWNLOADS";
    public static final String CAT_DOCS = "DOCS";
    public static final String CAT_IMAGES = "IMAGES";
    public static final String CAT_AUDIO = "AUDIO";
    public static final String CAT_VIDEOS = "VIDEOS";
    public static final String CAT_INSTALL = "INSTALL";
    public static final String CAT_RECENT = "RECENT";
    public static final String CAT_LARGE = "LARGE";
    public static final String CAT_EMPTY = "EMPTY";

    private static final Set<String> AUDIO_EXT = new HashSet<>(Arrays.asList(
            "mp3", "wav", "m4a", "aac", "ogg", "flac", "opus", "amr", "mid", "wma"));
    private static final Set<String> VIDEO_EXT = new HashSet<>(Arrays.asList(
            "mp4", "mkv", "avi", "mov", "3gp", "webm", "m4v", "flv", "ts"));
    private static final Set<String> IMAGE_EXT = new HashSet<>(Arrays.asList(
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif"));
    private static final Set<String> DOC_EXT = new HashSet<>(Arrays.asList(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "rtf", "csv",
            "json", "xml", "log", "md", "lua", "java", "kt", "html", "css", "js", "py", "yml", "yaml", "gradle"));
    private static final Set<String> CODE_TEXT_EXT = new HashSet<>(Arrays.asList(
            "txt", "log", "lua", "java", "kt", "xml", "json", "yml", "yaml", "gradle",
            "properties", "pro", "html", "htm", "css", "js", "ts", "py", "c", "cpp", "h",
            "sh", "bat", "md", "csv", "ini", "cfg", "conf", "sql"));
    private static final Set<String> APK_EXT = new HashSet<>(Arrays.asList(
            "apk", "apks", "xapk", "aab"));
    private static final Set<String> ARCHIVE_EXT = new HashSet<>(Arrays.asList(
            "zip", "rar", "7z", "tar", "gz"));

    public static class StorageAnalysis {
        public long imagesBytes, videosBytes, audioBytes, docsBytes, apkBytes, largeBytes;
        public int imagesCount, videosCount, audioCount, docsCount, apkCount, largeCount, emptyFoldersCount;
    }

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

    public static String formatDuration(long millis) {
        if (millis < 0) millis = 0;
        long totalSec = millis / 1000;
        long hrs = totalSec / 3600;
        long mins = (totalSec % 3600) / 60;
        long secs = totalSec % 60;
        if (hrs > 0) {
            return String.format(Locale.getDefault(), "%d:%02d:%02d", hrs, mins, secs);
        }
        return String.format(Locale.getDefault(), "%02d:%02d", mins, secs);
    }

    public static String formatSpokenDuration(long millis) {
        if (millis < 0) millis = 0;
        long totalSec = millis / 1000;
        long mins = totalSec / 60;
        long secs = totalSec % 60;
        if (mins > 0) {
            return mins + (mins == 1 ? " minute " : " minutes ") + secs + (secs == 1 ? " second" : " seconds");
        }
        return secs + (secs == 1 ? " second" : " seconds");
    }

    public static long sumItemsSize(List<FileItem> items) {
        long total = 0L;
        if (items == null) return 0L;
        for (FileItem fi : items) {
            if (!fi.isDirectory) {
                total += fi.size;
            }
        }
        return total;
    }

    public static String getExtension(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        if (dot >= 0 && dot < name.length() - 1) {
            return name.substring(dot + 1).toLowerCase(Locale.ROOT);
        }
        return "";
    }

    public static boolean isAudio(File f) {
        return f != null && !f.isDirectory() && AUDIO_EXT.contains(getExtension(f.getName()));
    }

    public static boolean isVideo(File f) {
        return f != null && !f.isDirectory() && VIDEO_EXT.contains(getExtension(f.getName()));
    }

    public static boolean isImage(File f) {
        return f != null && !f.isDirectory() && IMAGE_EXT.contains(getExtension(f.getName()));
    }

    public static boolean isDoc(File f) {
        return f != null && !f.isDirectory() && DOC_EXT.contains(getExtension(f.getName()));
    }

    public static boolean isCodeOrText(File f) {
        return f != null && !f.isDirectory() && CODE_TEXT_EXT.contains(getExtension(f.getName()));
    }

    public static boolean isApk(File f) {
        return f != null && !f.isDirectory() && APK_EXT.contains(getExtension(f.getName()));
    }

    public static boolean isZip(File f) {
        return f != null && !f.isDirectory() && "zip".equals(getExtension(f.getName()));
    }

    public static String getMimeType(File file) {
        String ext = getExtension(file.getName());
        if ("apk".equals(ext)) return "application/vnd.android.package-archive";
        if (!ext.isEmpty()) {
            String type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (type != null) return type;
        }
        return "*/*";
    }

    public static String getCategoryBadgeText(FileItem item) {
        if (item.isDirectory) return "DIR";
        String ext = getExtension(item.name);
        if (AUDIO_EXT.contains(ext)) return "AUD";
        if (VIDEO_EXT.contains(ext)) return "VID";
        if (IMAGE_EXT.contains(ext)) return "IMG";
        if ("pdf".equals(ext)) return "PDF";
        if (ARCHIVE_EXT.contains(ext)) return "ZIP";
        if (APK_EXT.contains(ext)) return "APK";
        if (CODE_TEXT_EXT.contains(ext) || DOC_EXT.contains(ext)) {
            return ext.isEmpty() ? "DOC" : ext.substring(0, Math.min(3, ext.length())).toUpperCase(Locale.ROOT);
        }
        return ext.isEmpty() ? "FILE" : ext.substring(0, Math.min(3, ext.length())).toUpperCase(Locale.ROOT);
    }

    public static int getCategoryColorRes(FileItem item) {
        if (item.isDirectory) return R.color.badge_folder;
        String ext = getExtension(item.name);
        if (AUDIO_EXT.contains(ext)) return R.color.badge_audio;
        if (VIDEO_EXT.contains(ext)) return R.color.badge_video;
        if (IMAGE_EXT.contains(ext)) return R.color.badge_image;
        if ("pdf".equals(ext)) return R.color.badge_pdf;
        if (ARCHIVE_EXT.contains(ext)) return R.color.badge_zip;
        if (APK_EXT.contains(ext)) return R.color.badge_apk;
        if (DOC_EXT.contains(ext) || CODE_TEXT_EXT.contains(ext)) return R.color.badge_doc;
        return R.color.badge_other;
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

    public static List<FileItem> scanCategory(Context context, String category, boolean showHidden, AtomicBoolean cancelFlag) {
        List<FileItem> results = new ArrayList<>();
        if (CAT_DOWNLOADS.equals(category)) {
            File dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (dl != null && dl.exists()) {
                File[] arr = dl.listFiles();
                if (arr != null) {
                    for (File f : arr) {
                        if (!showHidden && f.getName().startsWith(".")) continue;
                        results.add(new FileItem(f));
                    }
                }
            }
            return results;
        }

        File root = Environment.getExternalStorageDirectory();
        File binDir = RecycleBinManager.getBinDir(context);
        scanCategoryRecursive(root, binDir, category, showHidden, results, 1500, cancelFlag);

        if (CAT_RECENT.equals(category)) {
            Collections.sort(results, (a, b) -> Long.compare(b.lastModified, a.lastModified));
            if (results.size() > 150) {
                return new ArrayList<>(results.subList(0, 150));
            }
        } else if (CAT_LARGE.equals(category)) {
            Collections.sort(results, (a, b) -> Long.compare(b.size, a.size));
        }
        return results;
    }

    private static void scanCategoryRecursive(File dir, File binDir, String category, boolean showHidden,
                                              List<FileItem> out, int limit, AtomicBoolean cancelFlag) {
        if (dir == null || !dir.exists() || out.size() >= limit) return;
        if (cancelFlag != null && cancelFlag.get()) return;
        if (dir.equals(binDir)) return;
        String path = dir.getAbsolutePath();
        if (path.contains("/Android/data") || path.contains("/Android/obb")) return;

        File[] children = dir.listFiles();
        if (children == null) return;

        for (File f : children) {
            if (cancelFlag != null && cancelFlag.get()) return;
            if (out.size() >= limit) return;
            if (!showHidden && f.getName().startsWith(".")) continue;

            if (f.isDirectory()) {
                if (CAT_EMPTY.equals(category)) {
                    String[] sub = f.list();
                    if (sub != null && sub.length == 0) {
                        out.add(new FileItem(f));
                    }
                }
                scanCategoryRecursive(f, binDir, category, showHidden, out, limit, cancelFlag);
            } else {
                boolean match = false;
                switch (category) {
                    case CAT_DOCS:
                        match = isDoc(f);
                        break;
                    case CAT_IMAGES:
                        match = isImage(f);
                        break;
                    case CAT_AUDIO:
                        match = isAudio(f);
                        break;
                    case CAT_VIDEOS:
                        match = isVideo(f);
                        break;
                    case CAT_INSTALL:
                        match = isApk(f);
                        break;
                    case CAT_RECENT:
                        match = f.length() > 0;
                        break;
                    case CAT_LARGE:
                        match = f.length() >= (10L * 1024L * 1024L);
                        break;
                }
                if (match) {
                    out.add(new FileItem(f));
                }
            }
        }
    }

    public static StorageAnalysis analyzeStorage(Context context, AtomicBoolean cancelFlag) {
        StorageAnalysis stats = new StorageAnalysis();
        File root = Environment.getExternalStorageDirectory();
        File binDir = RecycleBinManager.getBinDir(context);
        analyzeRecursive(root, binDir, stats, cancelFlag);
        return stats;
    }

    private static void analyzeRecursive(File dir, File binDir, StorageAnalysis stats, AtomicBoolean cancelFlag) {
        if (dir == null || !dir.exists()) return;
        if (cancelFlag != null && cancelFlag.get()) return;
        if (dir.equals(binDir)) return;
        String path = dir.getAbsolutePath();
        if (path.contains("/Android/data") || path.contains("/Android/obb")) return;

        File[] children = dir.listFiles();
        if (children == null) return;

        for (File f : children) {
            if (cancelFlag != null && cancelFlag.get()) return;
            if (f.getName().startsWith(".")) continue;

            if (f.isDirectory()) {
                String[] sub = f.list();
                if (sub != null && sub.length == 0) {
                    stats.emptyFoldersCount++;
                }
                analyzeRecursive(f, binDir, stats, cancelFlag);
            } else {
                long len = f.length();
                if (isImage(f)) {
                    stats.imagesBytes += len;
                    stats.imagesCount++;
                } else if (isVideo(f)) {
                    stats.videosBytes += len;
                    stats.videosCount++;
                } else if (isAudio(f)) {
                    stats.audioBytes += len;
                    stats.audioCount++;
                } else if (isDoc(f)) {
                    stats.docsBytes += len;
                    stats.docsCount++;
                } else if (isApk(f)) {
                    stats.apkBytes += len;
                    stats.apkCount++;
                }
                if (len >= 10L * 1024L * 1024L) {
                    stats.largeBytes += len;
                    stats.largeCount++;
                }
            }
        }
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
            copySingleFileDirect(src, target, cancelFlag);
            return true;
        }
    }

    public static void copySingleFileDirect(File src, File dst, AtomicBoolean cancelFlag) throws IOException {
        try (FileInputStream fis = new FileInputStream(src);
             FileOutputStream fos = new FileOutputStream(dst);
             FileChannel inCh = fis.getChannel();
             FileChannel outCh = fos.getChannel()) {
            long size = inCh.size();
            long pos = 0L;
            long chunk = 2L * 1024L * 1024L;
            while (pos < size) {
                if (cancelFlag != null && cancelFlag.get()) {
                    dst.delete();
                    return;
                }
                long transferred = inCh.transferTo(pos, Math.min(chunk, size - pos), outCh);
                if (transferred <= 0) break;
                pos += transferred;
            }
            outCh.force(false);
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
        String path = root.getAbsolutePath();
        if (path.contains(".US_File_Manager_RecycleBin")) return;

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

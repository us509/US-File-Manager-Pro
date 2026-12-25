package com.usman.usfilemanagerpro;

import android.app.usage.StorageStatsManager;
import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.webkit.MimeTypeMap;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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

    public static final String STORAGE_INTERNAL = "INTERNAL";
    public static final String STORAGE_SD_CARD = "SD_CARD";
    public static final String STORAGE_USB = "USB";

    public static class StorageVolumeInfo {
        public final File root;
        public final String label;
        public final String type;

        public StorageVolumeInfo(File root, String label, String type) {
            this.root = root;
            this.label = label;
            this.type = type;
        }
    }

    public static class StorageSpaceInfo {
        public final long totalBytes;
        public final long usedBytes;
        public final long freeBytes;
        public final int usedPercent;

        public StorageSpaceInfo(long totalBytes, long freeBytes) {
            this.totalBytes = Math.max(0L, totalBytes);
            this.freeBytes = Math.max(0L, Math.min(freeBytes, this.totalBytes));
            this.usedBytes = Math.max(0L, this.totalBytes - this.freeBytes);
            this.usedPercent = (this.totalBytes > 0L)
                    ? (int) Math.min(100L, Math.round((this.usedBytes * 100.0) / this.totalBytes))
                    : 0;
        }
    }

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
            "zip", "rar", "7z", "tar", "gz", "tgz"));

    public static class StorageAnalysis {
        public long imagesBytes, videosBytes, audioBytes, docsBytes, apkBytes, largeBytes;
        public int imagesCount, videosCount, audioCount, docsCount, apkCount, largeCount, emptyFoldersCount;
    }

    // Standard file sizes (Decimal 1000-based like Samsung My Files & modern Android 8+)
    public static String formatSize(long bytes) {
        if (bytes < 1000) return bytes + " B";
        double kb = bytes / 1000.0;
        if (kb < 1000) return String.format(Locale.getDefault(), "%.1f KB", kb);
        double mb = kb / 1000.0;
        if (mb < 1000) return String.format(Locale.getDefault(), "%.2f MB", mb);
        double gb = mb / 1000.0;
        return String.format(Locale.getDefault(), "%.2f GB", gb);
    }

    // Clean Storage capacity formatter (e.g. "64 GB", "28.3 GB") matching Samsung My Files
    public static String formatDecimalSize(long bytes) {
        if (bytes < 1000L) return bytes + " B";
        double kb = bytes / 1000.0;
        if (kb < 1000.0) return String.format(Locale.getDefault(), "%.1f KB", kb);
        double mb = kb / 1000.0;
        if (mb < 1000.0) return String.format(Locale.getDefault(), "%.1f MB", mb);
        double gb = mb / 1000.0;
        if (Math.abs(gb - Math.rint(gb)) < 0.05) {
            return String.format(Locale.getDefault(), "%d GB", Math.round(gb));
        }
        return String.format(Locale.getDefault(), "%.1f GB", gb);
    }

    public static StorageSpaceInfo getAccurateStorageSpace(Context context, StorageVolumeInfo vol) {
        File root = (vol != null && vol.root != null)
                ? vol.root
                : Environment.getExternalStorageDirectory();
        boolean isInternal = (vol == null || STORAGE_INTERNAL.equals(vol.type));

        // 1. Exact Android 8+ (API 26+) StorageStatsManager for Internal Storage (matches Samsung My Files & Settings)
        if (isInternal && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && context != null) {
            try {
                StorageStatsManager ssm = (StorageStatsManager) context.getSystemService(Context.STORAGE_STATS_SERVICE);
                if (ssm != null) {
                    long total = ssm.getTotalBytes(StorageManager.UUID_DEFAULT);
                    long free = ssm.getFreeBytes(StorageManager.UUID_DEFAULT);
                    if (total > 0L) {
                        return new StorageSpaceInfo(total, free);
                    }
                }
            } catch (Exception ignored) {
            }
        }

        // 2. StatFs fallback (Android 7 or SD Card / USB)
        try {
            StatFs stat = new StatFs(root.getAbsolutePath());
            long total = stat.getTotalBytes();
            long free = stat.getAvailableBytes();
            if (isInternal && total > 0L) {
                long snapped = snapInternalStorageTier(total);
                if (snapped > total) {
                    total = snapped;
                }
            }
            return new StorageSpaceInfo(total, free);
        } catch (Exception e) {
            long total = root.getTotalSpace();
            long free = root.getUsableSpace();
            return new StorageSpaceInfo(total, free);
        }
    }

    private static long snapInternalStorageTier(long rawPartitionBytes) {
        long[] tiersGb = {16L, 32L, 64L, 128L, 256L, 512L, 1024L};
        long gb = 1_000_000_000L;
        for (long tier : tiersGb) {
            long tierBytes = tier * gb;
            // On Android 7, user partition is usually 55%-95% of nominal flash capacity
            if (rawPartitionBytes <= tierBytes && rawPartitionBytes >= (long) (tierBytes * 0.55)) {
                return tierBytes;
            }
        }
        return rawPartitionBytes;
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
        long hrs = totalSec / 3600;
        long mins = (totalSec % 3600) / 60;
        long secs = totalSec % 60;
        StringBuilder sb = new StringBuilder();
        if (hrs > 0) sb.append(hrs).append(hrs == 1 ? " hour " : " hours ");
        if (mins > 0) sb.append(mins).append(mins == 1 ? " minute " : " minutes ");
        if (secs > 0 || sb.length() == 0) sb.append(secs).append(secs == 1 ? " second" : " seconds");
        return sb.toString().trim();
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

    public static boolean isMessengerPath(File file) {
        if (file == null) return false;
        String p = file.getAbsolutePath().toLowerCase(Locale.ROOT);
        String n = file.getName().toLowerCase(Locale.ROOT);

        if (p.contains("/whatsapp/") || p.endsWith("/whatsapp")
                || p.contains("/whatsapp business/") || p.endsWith("/whatsapp business")
                || p.contains("/com.whatsapp")
                || p.contains("/telegram/") || p.endsWith("/telegram")
                || p.contains("/org.telegram")
                || p.contains("/messenger/") || p.endsWith("/messenger")
                || p.contains("/com.facebook.orca")
                || p.contains("/pictures/messenger")
                || p.contains("/movies/messenger")
                || p.contains("/whatsapp voice notes")
                || p.contains("/whatsapp audio")
                || p.contains("/whatsapp video")
                || p.contains("/whatsapp images")
                || p.contains("/whatsapp documents")
                || p.contains("/whatsapp animated gifs")
                || p.contains("/telegram audio")
                || p.contains("/telegram video")
                || p.contains("/telegram images")
                || p.contains("/telegram documents")
                || p.contains("/.statuses")) {
            return true;
        }

        if (n.startsWith("ptt-") && (n.endsWith(".opus") || n.endsWith(".ogg") || n.endsWith(".m4a"))) {
            return true;
        }
        if ((n.startsWith("aud-") || n.startsWith("img-") || n.startsWith("vid-")) && n.contains("-wa")) {
            return true;
        }
        return false;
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

    public static boolean isSupportedArchive(File f) {
        if (f == null || f.isDirectory()) return false;
        String lower = f.getName().toLowerCase(Locale.ROOT);
        return lower.endsWith(".zip")
                || lower.endsWith(".7z")
                || lower.endsWith(".tar")
                || lower.endsWith(".tar.gz")
                || lower.endsWith(".tgz")
                || lower.endsWith(".gz");
    }

    public static String stripArchiveExtension(String name) {
        if (name == null) return "Extracted";
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".tar.gz")) return name.substring(0, name.length() - 7);
        int dot = name.lastIndexOf('.');
        return (dot > 0) ? name.substring(0, dot) : name;
    }

    public static void notifyMediaScanner(Context context, String filePath) {
        try {
            if (context != null && filePath != null) {
                MediaScannerConnection.scanFile(context.getApplicationContext(), new String[]{filePath}, null, null);
            }
        } catch (Exception ignored) {
        }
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

    public static List<StorageVolumeInfo> getStorageVolumes(Context context) {
        List<StorageVolumeInfo> list = new ArrayList<>();
        File internal = Environment.getExternalStorageDirectory();
        if (internal != null && internal.exists()) {
            list.add(new StorageVolumeInfo(internal, "Internal storage", STORAGE_INTERNAL));
        }

        int sdCount = 0;
        int usbCount = 0;

        try {
            StorageManager sm = (StorageManager) context.getSystemService(Context.STORAGE_SERVICE);
            if (sm != null) {
                List<StorageVolume> volumes = sm.getStorageVolumes();
                if (volumes != null) {
                    for (StorageVolume vol : volumes) {
                        if (vol == null || vol.isPrimary()) continue;
                        if (!Environment.MEDIA_MOUNTED.equals(vol.getState())) continue;

                        File dir = null;
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            dir = vol.getDirectory();
                        } else {
                            try {
                                java.lang.reflect.Method m = vol.getClass().getMethod("getPathFile");
                                dir = (File) m.invoke(vol);
                            } catch (Exception ignored) {
                            }
                        }
                        if (dir == null || !dir.exists() || containsVolumePath(list, dir)) continue;

                        String desc = "";
                        try {
                            desc = vol.getDescription(context);
                        } catch (Exception ignored) {
                        }
                        String combined = (desc + " " + dir.getAbsolutePath()).toLowerCase(Locale.ROOT);
                        boolean isUsb = combined.contains("usb") || combined.contains("otg")
                                || combined.contains("udisk") || combined.contains("mass");

                        if (isUsb) {
                            usbCount++;
                            String label = (usbCount == 1) ? "USB storage" : ("USB storage " + usbCount);
                            list.add(new StorageVolumeInfo(dir, label, STORAGE_USB));
                        } else {
                            sdCount++;
                            String label = (sdCount == 1) ? "SD card" : ("SD card " + sdCount);
                            list.add(new StorageVolumeInfo(dir, label, STORAGE_SD_CARD));
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }

        File[] externalDirs = context.getExternalFilesDirs(null);
        if (externalDirs != null) {
            for (File dir : externalDirs) {
                if (dir == null) continue;
                String path = dir.getAbsolutePath();
                int idx = path.indexOf("/Android/data/");
                if (idx > 0) {
                    File root = new File(path.substring(0, idx));
                    if (root.exists() && !containsVolumePath(list, root)) {
                        String lower = root.getAbsolutePath().toLowerCase(Locale.ROOT);
                        boolean isUsb = lower.contains("usb") || lower.contains("otg") || lower.contains("udisk");
                        if (isUsb) {
                            usbCount++;
                            list.add(new StorageVolumeInfo(root,
                                    usbCount == 1 ? "USB storage" : ("USB storage " + usbCount), STORAGE_USB));
                        } else {
                            sdCount++;
                            list.add(new StorageVolumeInfo(root,
                                    sdCount == 1 ? "SD card" : ("SD card " + sdCount), STORAGE_SD_CARD));
                        }
                    }
                }
            }
        }

        return list;
    }

    public static List<File> getAvailableStorages(Context context) {
        List<File> storages = new ArrayList<>();
        for (StorageVolumeInfo info : getStorageVolumes(context)) {
            storages.add(info.root);
        }
        return storages;
    }

    private static boolean containsVolumePath(List<StorageVolumeInfo> list, File target) {
        for (StorageVolumeInfo info : list) {
            if (info.root.getAbsolutePath().equals(target.getAbsolutePath())) return true;
        }
        return false;
    }

    public static List<FileItem> scanCategory(Context context, File storageRoot, String category,
                                              boolean showHidden, boolean showMessengerMedia,
                                              AtomicBoolean cancelFlag) {
        List<FileItem> results = new ArrayList<>();
        File root = (storageRoot != null && storageRoot.exists())
                ? storageRoot
                : Environment.getExternalStorageDirectory();

        if (CAT_DOWNLOADS.equals(category)) {
            File dl = new File(root, Environment.DIRECTORY_DOWNLOADS);
            if (!dl.exists()) {
                File alt = new File(root, "Downloads");
                if (alt.exists()) dl = alt;
            }
            if (dl.exists() && dl.isDirectory()) {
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

        File binDir = RecycleBinManager.getBinDir(context);
        scanCategoryRecursive(root, binDir, category, showHidden, showMessengerMedia, results, 1500, cancelFlag);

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

    private static void scanCategoryRecursive(File dir, File binDir, String category,
                                              boolean showHidden, boolean showMessengerMedia,
                                              List<FileItem> out, int limit, AtomicBoolean cancelFlag) {
        if (dir == null || !dir.exists() || out.size() >= limit) return;
        if (cancelFlag != null && cancelFlag.get()) return;
        if (dir.equals(binDir)) return;

        String path = dir.getAbsolutePath();
        if (path.contains("/Android/data") || path.contains("/Android/obb")) return;
        if (!showMessengerMedia && isMessengerPath(dir)) return;

        File[] children = dir.listFiles();
        if (children == null) return;

        for (File f : children) {
            if (cancelFlag != null && cancelFlag.get()) return;
            if (out.size() >= limit) return;
            if (!showHidden && f.getName().startsWith(".")) continue;
            if (!showMessengerMedia && isMessengerPath(f)) continue;

            if (f.isDirectory()) {
                if (CAT_EMPTY.equals(category)) {
                    String[] sub = f.list();
                    if (sub != null && sub.length == 0) {
                        out.add(new FileItem(f));
                    }
                }
                scanCategoryRecursive(f, binDir, category, showHidden, showMessengerMedia, out, limit, cancelFlag);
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
                        match = f.length() >= (10L * 1000L * 1000L);
                        break;
                }
                if (match) {
                    out.add(new FileItem(f));
                }
            }
        }
    }

    public static StorageAnalysis analyzeStorage(Context context, File storageRoot,
                                                 boolean showMessengerMedia, AtomicBoolean cancelFlag) {
        StorageAnalysis stats = new StorageAnalysis();
        File root = (storageRoot != null && storageRoot.exists())
                ? storageRoot
                : Environment.getExternalStorageDirectory();
        File binDir = RecycleBinManager.getBinDir(context);
        analyzeRecursive(root, binDir, showMessengerMedia, stats, cancelFlag);
        return stats;
    }

    private static void analyzeRecursive(File dir, File binDir, boolean showMessengerMedia,
                                         StorageAnalysis stats, AtomicBoolean cancelFlag) {
        if (dir == null || !dir.exists()) return;
        if (cancelFlag != null && cancelFlag.get()) return;
        if (dir.equals(binDir)) return;
        String path = dir.getAbsolutePath();
        if (path.contains("/Android/data") || path.contains("/Android/obb")) return;
        if (!showMessengerMedia && isMessengerPath(dir)) return;

        File[] children = dir.listFiles();
        if (children == null) return;

        for (File f : children) {
            if (cancelFlag != null && cancelFlag.get()) return;
            if (f.getName().startsWith(".")) continue;
            if (!showMessengerMedia && isMessengerPath(f)) continue;

            if (f.isDirectory()) {
                String[] sub = f.list();
                if (sub != null && sub.length == 0) {
                    stats.emptyFoldersCount++;
                }
                analyzeRecursive(f, binDir, showMessengerMedia, stats, cancelFlag);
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
                if (len >= 10L * 1000L * 1000L) {
                    stats.largeBytes += len;
                    stats.largeCount++;
                }
            }
        }
    }

    // ==================== EXACT DUPLICATE FILES FINDER (Size + Partial Hash + Full SHA-256) ====================

    public static List<FileItem> findDuplicateFiles(Context context, File storageRoot,
                                                    boolean showMessengerMedia, AtomicBoolean cancelFlag) {
        File root = (storageRoot != null && storageRoot.exists())
                ? storageRoot
                : Environment.getExternalStorageDirectory();
        File binDir = RecycleBinManager.getBinDir(context);

        Map<Long, List<File>> bySize = new HashMap<>();
        collectFilesBySize(root, binDir, showMessengerMedia, bySize, cancelFlag);

        List<List<File>> duplicateGroups = new ArrayList<>();
        for (Map.Entry<Long, List<File>> entry : bySize.entrySet()) {
            if (cancelFlag != null && cancelFlag.get()) break;
            List<File> sameSize = entry.getValue();
            if (sameSize.size() < 2) continue;

            // Fast partial hash (head + tail 32KB)
            Map<String, List<File>> byQuickHash = new HashMap<>();
            for (File f : sameSize) {
                if (cancelFlag != null && cancelFlag.get()) break;
                String qh = computeQuickHash(f);
                if (qh == null) continue;
                List<File> bucket = byQuickHash.get(qh);
                if (bucket == null) {
                    bucket = new ArrayList<>();
                    byQuickHash.put(qh, bucket);
                }
                bucket.add(f);
            }

            // Full SHA-256 confirmation for exact duplicate safety
            for (List<File> candidates : byQuickHash.values()) {
                if (cancelFlag != null && cancelFlag.get()) break;
                if (candidates.size() < 2) continue;
                Map<String, List<File>> byFullHash = new HashMap<>();
                for (File f : candidates) {
                    if (cancelFlag != null && cancelFlag.get()) break;
                    String fh = computeFileHash(f, "SHA-256");
                    if (fh == null) continue;
                    List<File> bucket = byFullHash.get(fh);
                    if (bucket == null) {
                        bucket = new ArrayList<>();
                        byFullHash.put(fh, bucket);
                    }
                    bucket.add(f);
                }
                for (List<File> exactGroup : byFullHash.values()) {
                    if (exactGroup.size() >= 2) {
                        Collections.sort(exactGroup, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
                        duplicateGroups.add(exactGroup);
                    }
                }
            }
        }

        // Largest wasted space groups first
        Collections.sort(duplicateGroups, (g1, g2) -> {
            long w1 = g1.get(0).length() * (g1.size() - 1L);
            long w2 = g2.get(0).length() * (g2.size() - 1L);
            return Long.compare(w2, w1);
        });

        String rootPath = root.getAbsolutePath();
        List<FileItem> result = new ArrayList<>();
        int groupNum = 0;
        for (List<File> group : duplicateGroups) {
            groupNum++;
            String groupTag = "DUP_" + groupNum;
            for (File f : group) {
                File parent = f.getParentFile();
                String shortParent = (parent != null)
                        ? parent.getAbsolutePath().replace(rootPath, "Storage")
                        : "";
                String sub = "Group #" + groupNum + " • " + formatSize(f.length())
                        + (shortParent.isEmpty() ? "" : (" • " + shortParent));
                result.add(new FileItem(f, f.getName(), sub, groupTag));
            }
        }
        return result;
    }

    private static void collectFilesBySize(File dir, File binDir, boolean showMessengerMedia,
                                           Map<Long, List<File>> out, AtomicBoolean cancelFlag) {
        if (dir == null || !dir.exists()) return;
        if (cancelFlag != null && cancelFlag.get()) return;
        if (dir.equals(binDir)) return;
        String path = dir.getAbsolutePath();
        if (path.contains("/Android/data") || path.contains("/Android/obb")) return;
        if (!showMessengerMedia && isMessengerPath(dir)) return;

        File[] children = dir.listFiles();
        if (children == null) return;
        for (File f : children) {
            if (cancelFlag != null && cancelFlag.get()) return;
            if (f.getName().startsWith(".")) continue;
            if (!showMessengerMedia && isMessengerPath(f)) continue;
            if (f.isDirectory()) {
                collectFilesBySize(f, binDir, showMessengerMedia, out, cancelFlag);
            } else {
                long len = f.length();
                if (len <= 0L) continue;
                List<File> list = out.get(len);
                if (list == null) {
                    list = new ArrayList<>();
                    out.put(len, list);
                }
                list.add(f);
            }
        }
    }

    private static String computeQuickHash(File file) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            long len = file.length();
            byte[] buf = new byte[32 * 1024];
            try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
                int r1 = raf.read(buf);
                if (r1 > 0) md.update(buf, 0, r1);
                if (len > buf.length) {
                    raf.seek(Math.max(0L, len - buf.length));
                    int r2 = raf.read(buf);
                    if (r2 > 0) md.update(buf, 0, r2);
                }
            }
            return bytesToHex(md.digest());
        } catch (Exception e) {
            return null;
        }
    }

    public static String computeFileHash(File file, String algorithm) {
        if (file == null || !file.exists() || file.isDirectory()) return null;
        try {
            MessageDigest md = MessageDigest.getInstance(algorithm);
            byte[] buf = new byte[64 * 1024];
            try (FileInputStream fis = new FileInputStream(file)) {
                int len;
                while ((len = fis.read(buf)) > 0) {
                    md.update(buf, 0, len);
                }
            }
            return bytesToHex(md.digest());
        } catch (Exception e) {
            return null;
        }
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format(Locale.US, "%02x", b));
        }
        return sb.toString();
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

package com.usman.usfilemanagerpro;

import android.content.Context;
import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class RecycleBinManager {

    private static final String BIN_FOLDER_NAME = ".US_File_Manager_RecycleBin";
    private static final String INDEX_FILE_NAME = "index.json";

    public static class TrashEntry {
        public String id;
        public String originalName;
        public String originalPath;
        public String trashFileName;
        public long deletedAt;
        public long size;
        public boolean isDirectory;
    }

    public static File getBinDir(Context context) {
        File ext = Environment.getExternalStorageDirectory();
        File bin = new File(ext, BIN_FOLDER_NAME);
        if (!bin.exists()) {
            if (!bin.mkdirs()) {
                bin = new File(context.getFilesDir(), BIN_FOLDER_NAME);
                bin.mkdirs();
            }
        }
        File noMedia = new File(bin, ".nomedia");
        if (!noMedia.exists()) {
            try {
                noMedia.createNewFile();
            } catch (Exception ignored) {
            }
        }
        return bin;
    }

    private static File getIndexFile(Context context) {
        return new File(getBinDir(context), INDEX_FILE_NAME);
    }

    public static synchronized List<TrashEntry> getEntries(Context context) {
        List<TrashEntry> list = new ArrayList<>();
        File indexFile = getIndexFile(context);
        File binDir = getBinDir(context);
        if (!indexFile.exists()) return list;

        try {
            String jsonStr = readString(indexFile);
            JSONArray arr = new JSONArray(jsonStr);
            boolean dirty = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                String trashFileName = obj.optString("trashFileName", "");
                File stored = new File(binDir, trashFileName);
                if (!stored.exists()) {
                    dirty = true;
                    continue;
                }
                TrashEntry e = new TrashEntry();
                e.id = obj.optString("id");
                e.originalName = obj.optString("originalName");
                e.originalPath = obj.optString("originalPath");
                e.trashFileName = trashFileName;
                e.deletedAt = obj.optLong("deletedAt", stored.lastModified());
                e.size = obj.optLong("size", stored.length());
                e.isDirectory = obj.optBoolean("isDirectory", stored.isDirectory());
                list.add(e);
            }
            if (dirty) saveEntries(context, list);
        } catch (Exception e) {
            DiagnosticLogger.logError("RecycleBin", "Read index error: " + e.getMessage());
        }
        return list;
    }

    private static synchronized void saveEntries(Context context, List<TrashEntry> list) {
        try {
            JSONArray arr = new JSONArray();
            for (TrashEntry e : list) {
                JSONObject obj = new JSONObject();
                obj.put("id", e.id);
                obj.put("originalName", e.originalName);
                obj.put("originalPath", e.originalPath);
                obj.put("trashFileName", e.trashFileName);
                obj.put("deletedAt", e.deletedAt);
                obj.put("size", e.size);
                obj.put("isDirectory", e.isDirectory);
                arr.put(obj);
            }
            writeString(getIndexFile(context), arr.toString());
        } catch (Exception e) {
            DiagnosticLogger.logError("RecycleBin", "Save index error: " + e.getMessage());
        }
    }

    public static synchronized boolean moveToTrash(Context context, File target) {
        if (target == null || !target.exists()) return false;
        File binDir = getBinDir(context);
        if (FileUtils.isChildPath(binDir, target)) {
            return FileUtils.deleteRecursively(target);
        }

        try {
            String id = String.valueOf(System.currentTimeMillis()) + "_" + (int) (Math.random() * 9999);
            String safeName = id + "_" + target.getName();
            File dest = new File(binDir, safeName);
            long size = FileUtils.calculateSize(target);
            boolean isDir = target.isDirectory();

            boolean moved = target.renameTo(dest);
            if (!moved) {
                if (isDir) {
                    if (!dest.mkdirs()) return false;
                    File[] children = target.listFiles();
                    if (children != null) {
                        for (File c : children) {
                            FileUtils.copyFileOrDirectory(c, dest, new AtomicBoolean(false));
                        }
                    }
                    moved = FileUtils.deleteRecursively(target);
                } else {
                    FileUtils.copySingleFileDirect(target, dest, new AtomicBoolean(false));
                    moved = target.delete();
                }
            }

            if (moved && dest.exists()) {
                List<TrashEntry> entries = getEntries(context);
                TrashEntry entry = new TrashEntry();
                entry.id = id;
                entry.originalName = target.getName();
                entry.originalPath = target.getAbsolutePath();
                entry.trashFileName = safeName;
                entry.deletedAt = System.currentTimeMillis();
                entry.size = size;
                entry.isDirectory = isDir;
                entries.add(0, entry);
                saveEntries(context, entries);
                return true;
            }
        } catch (Exception e) {
            DiagnosticLogger.logError("RecycleBin", "Move to trash failed: " + e.getMessage());
        }
        return false;
    }

    public static synchronized List<FileItem> getTrashFileItems(Context context) {
        List<FileItem> items = new ArrayList<>();
        File binDir = getBinDir(context);
        for (TrashEntry e : getEntries(context)) {
            File f = new File(binDir, e.trashFileName);
            if (f.exists()) {
                String sub = FileUtils.formatSize(e.size) + " • Deleted " + FileUtils.formatDate(e.deletedAt);
                items.add(new FileItem(f, e.originalName, sub, e.id));
            }
        }
        return items;
    }

    public static synchronized boolean restoreById(Context context, String trashId) {
        List<TrashEntry> entries = getEntries(context);
        File binDir = getBinDir(context);
        TrashEntry found = null;
        for (TrashEntry e : entries) {
            if (e.id.equals(trashId)) {
                found = e;
                break;
            }
        }
        if (found == null) return false;

        File stored = new File(binDir, found.trashFileName);
        if (!stored.exists()) {
            entries.remove(found);
            saveEntries(context, entries);
            return false;
        }

        File origFile = new File(found.originalPath);
        File parent = origFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        if (parent == null || !parent.exists()) {
            parent = Environment.getExternalStorageDirectory();
        }
        File target = FileUtils.getUniqueTargetFile(parent, found.originalName);

        boolean ok = stored.renameTo(target);
        if (!ok) {
            try {
                if (stored.isDirectory()) {
                    if (target.mkdirs()) {
                        File[] children = stored.listFiles();
                        if (children != null) {
                            for (File c : children) {
                                FileUtils.copyFileOrDirectory(c, target, new AtomicBoolean(false));
                            }
                        }
                        ok = FileUtils.deleteRecursively(stored);
                    }
                } else {
                    FileUtils.copySingleFileDirect(stored, target, new AtomicBoolean(false));
                    ok = stored.delete();
                }
            } catch (Exception e) {
                DiagnosticLogger.logError("RecycleBin", "Restore error: " + e.getMessage());
                return false;
            }
        }
        if (ok) {
            entries.remove(found);
            saveEntries(context, entries);
            return true;
        }
        return false;
    }

    public static synchronized boolean deletePermanentlyById(Context context, String trashId) {
        List<TrashEntry> entries = getEntries(context);
        File binDir = getBinDir(context);
        TrashEntry found = null;
        for (TrashEntry e : entries) {
            if (e.id.equals(trashId)) {
                found = e;
                break;
            }
        }
        if (found == null) return false;
        File stored = new File(binDir, found.trashFileName);
        boolean ok = FileUtils.deleteRecursively(stored);
        if (ok) {
            entries.remove(found);
            saveEntries(context, entries);
        }
        return ok;
    }

    public static synchronized int emptyBin(Context context) {
        List<TrashEntry> entries = getEntries(context);
        File binDir = getBinDir(context);
        int count = 0;
        for (TrashEntry e : entries) {
            File stored = new File(binDir, e.trashFileName);
            if (FileUtils.deleteRecursively(stored)) {
                count++;
            }
        }
        entries.clear();
        saveEntries(context, entries);
        return count;
    }

    public static String getSummaryText(Context context) {
        List<TrashEntry> entries = getEntries(context);
        if (entries.isEmpty()) return "Empty";
        long total = 0;
        for (TrashEntry e : entries) total += e.size;
        return entries.size() + (entries.size() == 1 ? " item • " : " items • ") + FileUtils.formatSize(total);
    }

    private static String readString(File file) throws Exception {
        byte[] data = new byte[(int) file.length()];
        try (FileInputStream fis = new FileInputStream(file)) {
            int offset = 0;
            int read;
            while (offset < data.length && (read = fis.read(data, offset, data.length - offset)) > 0) {
                offset += read;
            }
        }
        return new String(data, StandardCharsets.UTF_8);
    }

    private static void writeString(File file, String content) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
            fos.flush();
        }
    }
}

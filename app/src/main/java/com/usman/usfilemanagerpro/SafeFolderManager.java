package com.usman.usfilemanagerpro;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class SafeFolderManager {

    private static final String PREF_NAME = "us_fm_safe_vault_prefs";
    private static final String KEY_PIN_HASH = "pin_sha256";
    private static final String PIN_SALT = "US_FILE_MANAGER_PRO_VAULT_v1";

    private static final String VAULT_DIR_NAME = "US_Private_Safe_Vault";
    private static final String INDEX_FILE_NAME = "vault_index.json";

    public static class VaultEntry {
        public String id;
        public String originalName;
        public String originalPath;
        public String vaultFileName;
        public long lockedAt;
        public long size;
        public boolean isDirectory;
    }

    public static File getVaultDir(Context context) {
        // App-private internal storage: 100% invisible to Samsung My Files, Gallery & other apps
        File dir = new File(context.getFilesDir(), VAULT_DIR_NAME);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private static File getIndexFile(Context context) {
        return new File(getVaultDir(context), INDEX_FILE_NAME);
    }

    public static boolean isInsideVault(Context context, File file) {
        if (file == null) return false;
        return FileUtils.isChildPath(getVaultDir(context), file);
    }

    // ==================== 4-DIGIT PIN MANAGEMENT ====================

    public static boolean hasPin(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String h = sp.getString(KEY_PIN_HASH, "");
        return h != null && !h.isEmpty();
    }

    public static boolean setPin(Context context, String pin4) {
        if (pin4 == null || !pin4.matches("\\d{4}")) return false;
        String hash = sha256(PIN_SALT + ":" + pin4);
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        sp.edit().putString(KEY_PIN_HASH, hash).apply();
        return true;
    }

    public static boolean verifyPin(Context context, String pin4) {
        if (pin4 == null || !pin4.matches("\\d{4}")) return false;
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String saved = sp.getString(KEY_PIN_HASH, "");
        if (saved == null || saved.isEmpty()) return false;
        return saved.equals(sha256(PIN_SALT + ":" + pin4));
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(input.hashCode());
        }
    }

    // ==================== VAULT INDEX & OPERATIONS ====================

    public static synchronized List<VaultEntry> getEntries(Context context) {
        List<VaultEntry> list = new ArrayList<>();
        File indexFile = getIndexFile(context);
        File vaultDir = getVaultDir(context);
        if (!indexFile.exists()) return list;

        try {
            String jsonStr = readString(indexFile);
            JSONArray arr = new JSONArray(jsonStr);
            boolean dirty = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                String vaultFileName = obj.optString("vaultFileName", "");
                File stored = new File(vaultDir, vaultFileName);
                if (!stored.exists()) {
                    dirty = true;
                    continue;
                }
                VaultEntry e = new VaultEntry();
                e.id = obj.optString("id");
                e.originalName = obj.optString("originalName");
                e.originalPath = obj.optString("originalPath");
                e.vaultFileName = vaultFileName;
                e.lockedAt = obj.optLong("lockedAt", stored.lastModified());
                e.size = obj.optLong("size", stored.length());
                e.isDirectory = obj.optBoolean("isDirectory", stored.isDirectory());
                list.add(e);
            }
            if (dirty) saveEntries(context, list);
        } catch (Exception e) {
            DiagnosticLogger.logError("SafeFolder", "Read index error: " + e.getMessage());
        }
        return list;
    }

    private static synchronized void saveEntries(Context context, List<VaultEntry> list) {
        try {
            JSONArray arr = new JSONArray();
            for (VaultEntry e : list) {
                JSONObject obj = new JSONObject();
                obj.put("id", e.id);
                obj.put("originalName", e.originalName);
                obj.put("originalPath", e.originalPath);
                obj.put("vaultFileName", e.vaultFileName);
                obj.put("lockedAt", e.lockedAt);
                obj.put("size", e.size);
                obj.put("isDirectory", e.isDirectory);
                arr.put(obj);
            }
            writeString(getIndexFile(context), arr.toString());
        } catch (Exception e) {
            DiagnosticLogger.logError("SafeFolder", "Save index error: " + e.getMessage());
        }
    }

    public static synchronized boolean moveIntoVault(Context context, File target) {
        if (target == null || !target.exists()) return false;
        File vaultDir = getVaultDir(context);
        if (FileUtils.isChildPath(vaultDir, target)) return false;

        try {
            String id = String.valueOf(System.currentTimeMillis()) + "_" + (int) (Math.random() * 9999);
            String safeName = id + "_" + target.getName();
            File dest = new File(vaultDir, safeName);
            long size = FileUtils.calculateSize(target);
            boolean isDir = target.isDirectory();
            String origPath = target.getAbsolutePath();

            boolean copiedOk;
            if (isDir) {
                if (!dest.mkdirs()) return false;
                File[] children = target.listFiles();
                if (children != null) {
                    for (File c : children) {
                        FileUtils.copyFileOrDirectory(c, dest, new AtomicBoolean(false));
                    }
                }
                copiedOk = dest.exists();
            } else {
                FileUtils.copySingleFileDirect(target, dest, new AtomicBoolean(false));
                copiedOk = dest.exists() && dest.length() == target.length();
            }

            if (copiedOk) {
                boolean deletedOrig = FileUtils.deleteRecursively(target);
                if (!deletedOrig) {
                    // Rollback if original could not be removed
                    FileUtils.deleteRecursively(dest);
                    return false;
                }
                LockManager.unlock(context, target);
                FileUtils.notifyMediaScanner(context, origPath);

                List<VaultEntry> entries = getEntries(context);
                VaultEntry entry = new VaultEntry();
                entry.id = id;
                entry.originalName = target.getName();
                entry.originalPath = origPath;
                entry.vaultFileName = safeName;
                entry.lockedAt = System.currentTimeMillis();
                entry.size = size;
                entry.isDirectory = isDir;
                entries.add(0, entry);
                saveEntries(context, entries);
                return true;
            }
        } catch (Exception e) {
            DiagnosticLogger.logError("SafeFolder", "Move into vault failed: " + e.getMessage());
        }
        return false;
    }

    public static synchronized List<FileItem> getVaultFileItems(Context context) {
        List<FileItem> items = new ArrayList<>();
        File vaultDir = getVaultDir(context);
        for (VaultEntry e : getEntries(context)) {
            File f = new File(vaultDir, e.vaultFileName);
            if (f.exists()) {
                String sub = FileUtils.formatSize(e.size) + " • Locked " + FileUtils.formatDate(e.lockedAt);
                items.add(new FileItem(f, e.originalName, sub, e.id));
            }
        }
        return items;
    }

    public static synchronized boolean moveOutById(Context context, String vaultId) {
        List<VaultEntry> entries = getEntries(context);
        File vaultDir = getVaultDir(context);
        VaultEntry found = null;
        for (VaultEntry e : entries) {
            if (e.id.equals(vaultId)) {
                found = e;
                break;
            }
        }
        if (found == null) return false;

        File stored = new File(vaultDir, found.vaultFileName);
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
        if (parent == null || !parent.exists() || !parent.canWrite()) {
            parent = Environment.getExternalStorageDirectory();
        }
        File target = FileUtils.getUniqueTargetFile(parent, found.originalName);

        try {
            boolean restoredOk;
            if (stored.isDirectory()) {
                if (!target.mkdirs()) return false;
                File[] children = stored.listFiles();
                if (children != null) {
                    for (File c : children) {
                        FileUtils.copyFileOrDirectory(c, target, new AtomicBoolean(false));
                    }
                }
                restoredOk = target.exists();
            } else {
                FileUtils.copySingleFileDirect(stored, target, new AtomicBoolean(false));
                restoredOk = target.exists() && target.length() == stored.length();
            }

            if (restoredOk) {
                FileUtils.deleteRecursively(stored);
                entries.remove(found);
                saveEntries(context, entries);
                FileUtils.notifyMediaScanner(context, target.getAbsolutePath());
                return true;
            }
        } catch (Exception e) {
            DiagnosticLogger.logError("SafeFolder", "Move out error: " + e.getMessage());
        }
        return false;
    }

    public static synchronized boolean deletePermanentlyById(Context context, String vaultId) {
        List<VaultEntry> entries = getEntries(context);
        File vaultDir = getVaultDir(context);
        VaultEntry found = null;
        for (VaultEntry e : entries) {
            if (e.id.equals(vaultId)) {
                found = e;
                break;
            }
        }
        if (found == null) return false;
        File stored = new File(vaultDir, found.vaultFileName);
        boolean ok = FileUtils.deleteRecursively(stored);
        if (ok) {
            entries.remove(found);
            saveEntries(context, entries);
        }
        return ok;
    }

    public static synchronized boolean deleteByVaultFile(Context context, File file) {
        if (file == null) return false;
        String name = file.getName();
        for (VaultEntry e : getEntries(context)) {
            if (e.vaultFileName.equals(name)) {
                return deletePermanentlyById(context, e.id);
            }
        }
        return FileUtils.deleteRecursively(file);
    }

    public static String getSummaryText(Context context) {
        List<VaultEntry> entries = getEntries(context);
        if (!hasPin(context)) return "Set 4-digit PIN to protect private files";
        if (entries.isEmpty()) return "PIN protected • Empty";
        long total = 0;
        for (VaultEntry e : entries) total += e.size;
        return "PIN protected • " + entries.size() + (entries.size() == 1 ? " item • " : " items • ")
                + FileUtils.formatSize(total);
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

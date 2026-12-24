package com.usman.usfilemanagerpro;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

public class LockManager {
    private static final String PREF_NAME = "us_fm_inplace_locks";
    private static final String KEY_LOCKED_PATHS = "locked_paths";

    private static String canonical(File file) {
        if (file == null) return "";
        try {
            return file.getCanonicalPath();
        } catch (IOException e) {
            return file.getAbsolutePath();
        }
    }

    private static synchronized Set<String> getRawSet(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        Set<String> stored = sp.getStringSet(KEY_LOCKED_PATHS, null);
        return (stored == null) ? new HashSet<>() : new HashSet<>(stored);
    }

    private static synchronized void saveRawSet(Context context, Set<String> set) {
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        sp.edit().putStringSet(KEY_LOCKED_PATHS, new HashSet<>(set)).apply();
    }

    public static synchronized boolean isDirectlyLocked(Context context, File file) {
        if (file == null) return false;
        String path = canonical(file);
        return getRawSet(context).contains(path);
    }

    public static synchronized boolean isProtected(Context context, File file) {
        if (file == null) return false;
        String target = canonical(file);
        if (target.isEmpty()) return false;
        Set<String> locks = getRawSet(context);
        for (String locked : locks) {
            // Exact match, OR target is inside a locked parent folder, OR target is a parent folder containing a locked child
            if (target.equals(locked)
                    || target.startsWith(locked + File.separator)
                    || locked.startsWith(target + File.separator)) {
                return true;
            }
        }
        return false;
    }

    public static synchronized void lock(Context context, File file) {
        if (file == null) return;
        Set<String> set = getRawSet(context);
        set.add(canonical(file));
        saveRawSet(context, set);
    }

    public static synchronized void unlock(Context context, File file) {
        if (file == null) return;
        Set<String> set = getRawSet(context);
        set.remove(canonical(file));
        saveRawSet(context, set);
    }

    public static synchronized int getLockedCount(Context context) {
        Set<String> set = getRawSet(context);
        int valid = 0;
        boolean dirty = false;
        Set<String> cleaned = new HashSet<>();
        for (String p : set) {
            if (new File(p).exists()) {
                cleaned.add(p);
                valid++;
            } else {
                dirty = true;
            }
        }
        if (dirty) saveRawSet(context, cleaned);
        return valid;
    }
}

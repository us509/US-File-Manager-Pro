package com.usman.usfilemanagerpro;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;

import org.json.JSONArray;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class FavoritesManager {
    private static final String PREF_NAME = "us_fm_favorites_prefs";
    private static final String KEY_LIST = "favorite_paths_json";

    private static String canonical(File file) {
        if (file == null) return "";
        try {
            return file.getCanonicalPath();
        } catch (IOException e) {
            return file.getAbsolutePath();
        }
    }

    private static synchronized List<String> getRawPaths(Context context) {
        List<String> list = new ArrayList<>();
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_LIST, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String p = arr.optString(i, "");
                if (!p.isEmpty() && !list.contains(p)) list.add(p);
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private static synchronized void saveRawPaths(Context context, List<String> list) {
        JSONArray arr = new JSONArray();
        for (String p : list) arr.put(p);
        SharedPreferences sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        sp.edit().putString(KEY_LIST, arr.toString()).apply();
    }

    public static synchronized boolean isFavorite(Context context, File file) {
        if (file == null) return false;
        return getRawPaths(context).contains(canonical(file));
    }

    public static synchronized void add(Context context, File file) {
        if (file == null || !file.exists()) return;
        String path = canonical(file);
        List<String> list = getRawPaths(context);
        if (!list.contains(path)) {
            list.add(0, path);
            saveRawPaths(context, list);
        }
    }

    public static synchronized void remove(Context context, File file) {
        if (file == null) return;
        String path = canonical(file);
        List<String> list = getRawPaths(context);
        if (list.remove(path)) {
            saveRawPaths(context, list);
        }
    }

    public static synchronized void clearAll(Context context) {
        saveRawPaths(context, new ArrayList<>());
    }

    public static synchronized List<FileItem> getFavoriteFileItems(Context context) {
        List<String> paths = getRawPaths(context);
        List<String> cleaned = new ArrayList<>();
        List<FileItem> items = new ArrayList<>();
        String intRoot = Environment.getExternalStorageDirectory().getAbsolutePath();

        boolean dirty = false;
        for (String p : paths) {
            File f = new File(p);
            if (!f.exists()) {
                dirty = true;
                continue;
            }
            cleaned.add(p);
            File parent = f.getParentFile();
            String parentLabel = (parent != null)
                    ? parent.getAbsolutePath().replace(intRoot, "Internal storage")
                    : "";
            String sizePart = f.isDirectory()
                    ? (safeChildCount(f) + " items")
                    : FileUtils.formatSize(f.length());
            String subtitle = sizePart + (parentLabel.isEmpty() ? "" : (" • " + parentLabel));
            items.add(new FileItem(f, f.getName(), subtitle, "FAV"));
        }
        if (dirty) saveRawPaths(context, cleaned);
        return items;
    }

    private static int safeChildCount(File dir) {
        String[] list = dir.list();
        return (list == null) ? 0 : list.length;
    }

    public static synchronized int getCount(Context context) {
        return getFavoriteFileItems(context).size();
    }

    public static String getSummaryText(Context context) {
        int c = getCount(context);
        if (c == 0) return "Quick access to starred folders and files";
        return c + (c == 1 ? " starred item" : " starred items");
    }
}

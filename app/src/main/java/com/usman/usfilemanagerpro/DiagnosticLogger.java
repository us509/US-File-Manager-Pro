package com.usman.usfilemanagerpro;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Environment;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class DiagnosticLogger {
    private static final String PREF_NAME = "us_fm_diagnostics_v2";
    private static final String KEY_CRASH = "last_crash";
    private static final int MAX_LOGS = 250;

    private static final List<String> actionLogs = new ArrayList<>();
    private static String lastSelfTestResult = "Not run yet. Tap 'Run Full Test' to test all 16 features.";

    public static synchronized void log(String feature, String status, String detail) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
        String entry = "[" + time + "] [" + status + "] " + feature + ": " + detail;
        actionLogs.add(0, entry);
        if (actionLogs.size() > MAX_LOGS) {
            actionLogs.remove(actionLogs.size() - 1);
        }
    }

    public static void logOk(String feature, String detail) {
        log(feature, "OK", detail);
    }

    public static void logBtn(String buttonName) {
        log("Button", "TAP", buttonName);
    }

    public static void logError(String feature, String detail) {
        log(feature, "ERROR", detail);
    }

    public static void setLastSelfTestResult(String result) {
        lastSelfTestResult = result;
    }

    public static synchronized void clearLogs(Context context) {
        actionLogs.clear();
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().remove(KEY_CRASH).apply();
        logOk("Diagnostics", "Logs cleared by user");
    }

    public static void installCrashHandler(final Context context) {
        final Thread.UncaughtExceptionHandler defaultHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date());
                StringBuilder sb = new StringBuilder();
                sb.append("Crash Time: ").append(time).append("\n");
                sb.append("Thread: ").append(thread.getName()).append("\n");
                sb.append("Error: ").append(throwable.toString()).append("\n");
                for (StackTraceElement el : throwable.getStackTrace()) {
                    sb.append("  at ").append(el.toString()).append("\n");
                }
                SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
                prefs.edit().putString(KEY_CRASH, sb.toString()).apply();
            } catch (Exception ignored) {
            }
            if (defaultHandler != null) {
                defaultHandler.uncaughtException(thread, throwable);
            }
        });
    }

    public static synchronized String buildFullReport(Context context, boolean hasAllFilesPermission) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== US FILE MANAGER PRO v2.0 REPORT ===\n");
        sb.append("Package: ").append(context.getPackageName()).append("\n");
        sb.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n");
        sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");

        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            sb.append("RAM Free / Total: ")
                    .append(FileUtils.formatSize(mi.availMem))
                    .append(" / ")
                    .append(FileUtils.formatSize(mi.totalMem))
                    .append("\n");
        }

        File internal = Environment.getExternalStorageDirectory();
        sb.append("All Files Permission: ").append(hasAllFilesPermission ? "GRANTED" : "DENIED").append("\n");
        sb.append("In-App Viewer: ").append(AppPrefs.isUseInAppViewer(context) ? "ON" : "OFF").append("\n");
        sb.append("Show Hidden Files: ").append(AppPrefs.isShowHidden(context) ? "ON" : "OFF").append("\n");
        sb.append("Dark Mode: ").append(AppPrefs.isDarkMode(context) ? "ON" : "OFF").append("\n");
        sb.append("Storage Read / Write: ")
                .append(internal.canRead() ? "READ-OK" : "READ-NO")
                .append(" / ")
                .append(internal.canWrite() ? "WRITE-OK" : "WRITE-NO")
                .append("\n");
        sb.append("Storage Free / Total: ")
                .append(FileUtils.formatSize(internal.getUsableSpace()))
                .append(" / ")
                .append(FileUtils.formatSize(internal.getTotalSpace()))
                .append("\n");
        sb.append("Recycle Bin: ").append(RecycleBinManager.getSummaryText(context)).append("\n\n");

        sb.append("=== AUTO 16-FEATURE HEALTH TEST ===\n");
        sb.append(lastSelfTestResult).append("\n\n");

        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String lastCrash = prefs.getString(KEY_CRASH, null);
        if (lastCrash != null && !lastCrash.isEmpty()) {
            sb.append("=== LAST SAVED CRASH ===\n");
            sb.append(lastCrash).append("\n");
        }

        sb.append("=== LIVE BUTTON & ACTION LOGS (").append(actionLogs.size()).append(") ===\n");
        if (actionLogs.isEmpty()) {
            sb.append("No actions logged yet.\n");
        } else {
            for (String log : actionLogs) {
                sb.append(log).append("\n");
            }
        }
        return sb.toString();
    }
}

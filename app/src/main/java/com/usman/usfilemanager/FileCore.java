package com.usman.usfilemanager;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.usage.StorageStatsManager;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.webkit.MimeTypeMap;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatButton;
import androidx.core.content.FileProvider;
import androidx.core.view.WindowInsetsControllerCompat;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.AesKeyStrength;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;
import net.lingala.zip4j.model.enums.EncryptionMethod;

import org.apache.commons.compress.PasswordRequiredException;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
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
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public class FileCore {

    // =========================================================================
    // 1. UI STYLE & PROGRAMMATIC DESIGN ENGINE (Light + AMOLED Dark Theme)
    // =========================================================================
    public static class UiStyle {
        public static boolean isDark(Context ctx) {
            int mode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            return mode == Configuration.UI_MODE_NIGHT_YES || AppPrefs.isDarkMode(ctx);
        }

        public static int dp(Context ctx, float dp) {
            return Math.round(dp * ctx.getResources().getDisplayMetrics().density);
        }

        public static int bgScreen(Context c) { return isDark(c) ? 0xFF000000 : 0xFFF2F5FA; }
        public static int bgHeader(Context c) { return isDark(c) ? 0xFF0B0F17 : 0xFFFFFFFF; }
        public static int bgCard(Context c) { return isDark(c) ? 0xFF141A24 : 0xFFFFFFFF; }
        public static int bgCardSelected(Context c) { return isDark(c) ? 0xFF1E3A5F : 0xFFDBEAFE; }
        public static int bgBottomBar(Context c) { return isDark(c) ? 0xFF0B0F17 : 0xFFFFFFFF; }
        public static int bgBtn(Context c) { return isDark(c) ? 0xFF1F2937 : 0xFFEEF2FF; }
        public static int bgBanner(Context c) { return isDark(c) ? 0xFF451A03 : 0xFFFEF3C7; }
        public static int borderSubtle(Context c) { return isDark(c) ? 0xFF243044 : 0xFFE2E8F0; }

        public static int accentPrimary(Context c) { return isDark(c) ? 0xFF60A5FA : 0xFF2563EB; }
        public static int accentDanger(Context c) { return isDark(c) ? 0xFFF87171 : 0xFFDC2626; }
        public static int textPrimary(Context c) { return isDark(c) ? 0xFFF8FAFC : 0xFF0F172A; }
        public static int textSecondary(Context c) { return isDark(c) ? 0xFF94A3B8 : 0xFF475569; }
        public static int textOnAccent(Context c) { return isDark(c) ? 0xFF0F172A : 0xFFFFFFFF; }

        public static int badgeFolder(Context c) { return isDark(c) ? 0xFFFBBF24 : 0xFFF59E0B; }
        public static int badgeDownload(Context c) { return isDark(c) ? 0xFF38BDF8 : 0xFF0284C7; }
        public static int badgeAudio(Context c) { return isDark(c) ? 0xFFC084FC : 0xFF9333EA; }
        public static int badgeVideo(Context c) { return isDark(c) ? 0xFFFB7185 : 0xFFE11D48; }
        public static int badgeImage(Context c) { return isDark(c) ? 0xFF38BDF8 : 0xFF0EA5E9; }
        public static int badgePdf(Context c) { return isDark(c) ? 0xFFF87171 : 0xFFDC2626; }
        public static int badgeZip(Context c) { return isDark(c) ? 0xFFF59E0B : 0xFFD97706; }
        public static int badgeApk(Context c) { return isDark(c) ? 0xFF4ADE80 : 0xFF16A34A; }
        public static int badgeApps(Context c) { return isDark(c) ? 0xFF2DD4BF : 0xFF0D9488; }
        public static int badgeDoc(Context c) { return isDark(c) ? 0xFF60A5FA : 0xFF2563EB; }
        public static int badgeRecent(Context c) { return isDark(c) ? 0xFF818CF8 : 0xFF6366F1; }
        public static int badgeTrash(Context c) { return isDark(c) ? 0xFFF87171 : 0xFFEF4444; }
        public static int badgeFavorite(Context c) { return isDark(c) ? 0xFFFACC15 : 0xFFEAB308; }
        public static int badgeSafe(Context c) { return isDark(c) ? 0xFF34D399 : 0xFF059669; }
        public static int badgeOther(Context c) { return isDark(c) ? 0xFF94A3B8 : 0xFF64748B; }

        public static void applyWindowChrome(Activity activity) {
            try {
                boolean dark = isDark(activity);
                Window w = activity.getWindow();
                w.setBackgroundDrawable(new ColorDrawable(bgScreen(activity)));
                w.setStatusBarColor(bgHeader(activity));
                w.setNavigationBarColor(bgBottomBar(activity));
                WindowInsetsControllerCompat ctrl = new WindowInsetsControllerCompat(w, w.getDecorView());
                ctrl.setAppearanceLightStatusBars(!dark);
                ctrl.setAppearanceLightNavigationBars(!dark);
            } catch (Exception ignored) {
            }
        }

        public static Drawable roundedBg(Context ctx, int fillColor, int strokeColor, float radiusDp, int strokeDp) {
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.RECTANGLE);
            gd.setColor(fillColor);
            gd.setCornerRadius(dp(ctx, radiusDp));
            if (strokeDp > 0) {
                gd.setStroke(dp(ctx, strokeDp), strokeColor);
            }
            int rippleColor = isDark(ctx) ? 0x33FFFFFF : 0x220F172A;
            return new RippleDrawable(ColorStateList.valueOf(rippleColor), gd, null);
        }

        public static Drawable cardBg(Context ctx) {
            return roundedBg(ctx, bgCard(ctx), borderSubtle(ctx), 14f, 1);
        }

        public static Drawable selectedCardBg(Context ctx) {
            return roundedBg(ctx, bgCardSelected(ctx), accentPrimary(ctx), 14f, 2);
        }

        public static Drawable bottomBtnBg(Context ctx) {
            return roundedBg(ctx, bgBtn(ctx), borderSubtle(ctx), 12f, 1);
        }

        public static Drawable pillBg(Context ctx) {
            return roundedBg(ctx, accentPrimary(ctx), 0, 14f, 0);
        }

        public static Drawable headerIconBg(Context ctx) {
            return roundedBg(ctx, Color.TRANSPARENT, 0, 24f, 0);
        }

        public static Drawable circleBadge(int color) {
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.OVAL);
            gd.setColor(color);
            return gd;
        }

        public static Button makeHeaderActionButton(Context ctx, String symbol, String contentDesc) {
            AppCompatButton btn = new AppCompatButton(ctx);
            btn.setText(symbol);
            btn.setAllCaps(false);
            btn.setTextSize(18f);
            btn.setTypeface(null, Typeface.BOLD);
            btn.setTextColor(textPrimary(ctx));
            btn.setBackground(headerIconBg(ctx));
            btn.setGravity(Gravity.CENTER);
            btn.setPadding(0, 0, 0, 0);
            btn.setMinWidth(0);
            btn.setMinimumWidth(0);
            btn.setContentDescription(contentDesc);
            return btn;
        }

        public static Button makeBottomBtn(Context ctx, String text, String desc, boolean primary, boolean danger) {
            AppCompatButton btn = new AppCompatButton(ctx);
            btn.setText(text);
            btn.setAllCaps(false);
            btn.setTextSize(12.5f);
            btn.setTypeface(null, Typeface.BOLD);
            btn.setSingleLine(true);
            btn.setContentDescription(desc);
            btn.setBackground(primary ? pillBg(ctx) : bottomBtnBg(ctx));
            if (primary) btn.setTextColor(textOnAccent(ctx));
            else if (danger) btn.setTextColor(accentDanger(ctx));
            else btn.setTextColor(textPrimary(ctx));
            btn.setPadding(dp(ctx, 8), 0, dp(ctx, 8), 0);
            btn.setMinWidth(0);
            btn.setMinimumWidth(0);
            return btn;
        }

        public static View makeDivider(Context ctx) {
            View v = new View(ctx);
            v.setBackgroundColor(borderSubtle(ctx));
            v.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 1)));
            return v;
        }

        public static TextView makeSectionHeading(Context ctx, String title) {
            TextView tv = new TextView(ctx);
            tv.setText(title);
            tv.setTextColor(textSecondary(ctx));
            tv.setTextSize(13f);
            tv.setTypeface(null, Typeface.BOLD);
            tv.setPadding(dp(ctx, 4), dp(ctx, 10), dp(ctx, 4), dp(ctx, 6));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                tv.setAccessibilityHeading(true);
            }
            return tv;
        }

        public static LinearLayout makeDashboardCard(Context ctx, String badgeText, int badgeColor,
                                                     String title, String subtitle, String contentDesc,
                                                     TextView[] outSubtitleHolder) {
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(cardBg(ctx));
            card.setClickable(true);
            card.setFocusable(true);
            card.setContentDescription(contentDesc);
            int pH = dp(ctx, 14);
            card.setPadding(pH, dp(ctx, 10), pH, dp(ctx, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 66));
            lp.bottomMargin = dp(ctx, 8);
            card.setLayoutParams(lp);

            TextView badge = new TextView(ctx);
            badge.setText(badgeText);
            badge.setTextColor(Color.WHITE);
            badge.setTextSize(badgeText.length() > 3 ? 9f : 11f);
            badge.setTypeface(null, Typeface.BOLD);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(circleBadge(badgeColor));
            badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            card.addView(badge, new LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 40)));

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            colLp.setMarginStart(dp(ctx, 12));
            card.addView(col, colLp);

            TextView tvTitle = new TextView(ctx);
            tvTitle.setText(title);
            tvTitle.setTextColor(textPrimary(ctx));
            tvTitle.setTextSize(15f);
            tvTitle.setTypeface(null, Typeface.BOLD);
            col.addView(tvTitle);

            if (subtitle != null) {
                TextView tvSub = new TextView(ctx);
                tvSub.setText(subtitle);
                tvSub.setTextColor(textSecondary(ctx));
                tvSub.setTextSize(12f);
                col.addView(tvSub);
                if (outSubtitleHolder != null && outSubtitleHolder.length > 0) {
                    outSubtitleHolder[0] = tvSub;
                }
            }
            return card;
        }
    }

    // =========================================================================
    // 2. PREFERENCES MANAGER
    // =========================================================================
    public static class AppPrefs {
        public static final String PREFS_NAME = "us_file_manager_prefs";

        public static final String KEY_DARK_MODE = "dark_mode";
        public static final String KEY_SHOW_HIDDEN = "show_hidden";
        public static final String KEY_SHOW_MESSENGER_MEDIA = "show_messenger_media";
        public static final String KEY_MSG_AUDIO = "show_messenger_audio";
        public static final String KEY_MSG_VIDEOS = "show_messenger_videos";
        public static final String KEY_MSG_IMAGES = "show_messenger_images";
        public static final String KEY_MSG_DOCS = "show_messenger_docs";
        public static final String KEY_MSG_RECENT = "show_messenger_recent";

        public static final String KEY_IN_APP_VIEWER = "in_app_viewer";
        public static final String KEY_SORT_MODE = "sort_mode";

        public static final String KEY_MEDIA_REPEAT = "media_repeat_mode";
        public static final String KEY_MEDIA_EQ = "media_eq_preset";
        public static final String KEY_AUDIO_BG_PLAY = "audio_bg_play";

        public static final String KEY_HOME_DOWNLOADS = "home_downloads";
        public static final String KEY_HOME_DOCS = "home_docs";
        public static final String KEY_HOME_IMAGES = "home_images";
        public static final String KEY_HOME_AUDIO = "home_audio";
        public static final String KEY_HOME_VIDEOS = "home_videos";
        public static final String KEY_HOME_INSTALL = "home_install";
        public static final String KEY_HOME_APPS = "home_apps";
        public static final String KEY_HOME_RECENT = "home_recent";
        public static final String KEY_HOME_FAVORITES = "home_favorites";
        public static final String KEY_HOME_UTILITIES = "home_utilities";

        public static final int SORT_NAME_ASC = 0;
        public static final int SORT_NAME_DESC = 1;
        public static final int SORT_SIZE_DESC = 2;
        public static final int SORT_SIZE_ASC = 3;
        public static final int SORT_DATE_DESC = 4;
        public static final int SORT_DATE_ASC = 5;

        public static SharedPreferences get(Context context) {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        }

        public static boolean isDarkMode(Context context) {
            return get(context).getBoolean(KEY_DARK_MODE, false);
        }

        public static void setDarkMode(Context context, boolean value) {
            get(context).edit().putBoolean(KEY_DARK_MODE, value).apply();
        }

        public static boolean isShowHidden(Context context) {
            return get(context).getBoolean(KEY_SHOW_HIDDEN, false);
        }

        public static void setShowHidden(Context context, boolean value) {
            get(context).edit().putBoolean(KEY_SHOW_HIDDEN, value).apply();
        }

        public static boolean isShowMessengerMedia(Context context) {
            return get(context).getBoolean(KEY_SHOW_MESSENGER_MEDIA, false);
        }

        public static void setShowMessengerMedia(Context context, boolean value) {
            get(context).edit()
                    .putBoolean(KEY_SHOW_MESSENGER_MEDIA, value)
                    .putBoolean(KEY_MSG_AUDIO, value)
                    .putBoolean(KEY_MSG_VIDEOS, value)
                    .putBoolean(KEY_MSG_IMAGES, value)
                    .putBoolean(KEY_MSG_DOCS, value)
                    .putBoolean(KEY_MSG_RECENT, value)
                    .apply();
        }

        private static String messengerKeyForCategory(String category) {
            if (FileUtils.CAT_AUDIO.equals(category)) return KEY_MSG_AUDIO;
            if (FileUtils.CAT_VIDEOS.equals(category)) return KEY_MSG_VIDEOS;
            if (FileUtils.CAT_IMAGES.equals(category)) return KEY_MSG_IMAGES;
            if (FileUtils.CAT_DOCS.equals(category)) return KEY_MSG_DOCS;
            if (FileUtils.CAT_RECENT.equals(category)) return KEY_MSG_RECENT;
            return KEY_SHOW_MESSENGER_MEDIA;
        }

        public static boolean isShowMessengerMediaForCategory(Context context, String category) {
            String key = messengerKeyForCategory(category);
            SharedPreferences sp = get(context);
            if (sp.contains(key)) return sp.getBoolean(key, false);
            return sp.getBoolean(KEY_SHOW_MESSENGER_MEDIA, false);
        }

        public static void setShowMessengerMediaForCategory(Context context, String category, boolean value) {
            get(context).edit().putBoolean(messengerKeyForCategory(category), value).apply();
        }

        public static boolean isUseInAppViewer(Context context) {
            return get(context).getBoolean(KEY_IN_APP_VIEWER, true);
        }

        public static void setUseInAppViewer(Context context, boolean value) {
            get(context).edit().putBoolean(KEY_IN_APP_VIEWER, value).apply();
        }

        public static int getSortMode(Context context) {
            return get(context).getInt(KEY_SORT_MODE, SORT_NAME_ASC);
        }

        public static void setSortMode(Context context, int mode) {
            get(context).edit().putInt(KEY_SORT_MODE, mode).apply();
        }

        public static int getMediaRepeatMode(Context context) {
            return get(context).getInt(KEY_MEDIA_REPEAT, 0);
        }

        public static void setMediaRepeatMode(Context context, int mode) {
            get(context).edit().putInt(KEY_MEDIA_REPEAT, mode).apply();
        }

        public static int getMediaEqPreset(Context context) {
            return get(context).getInt(KEY_MEDIA_EQ, 0);
        }

        public static void setMediaEqPreset(Context context, int preset) {
            get(context).edit().putInt(KEY_MEDIA_EQ, preset).apply();
        }

        public static boolean isAudioBackgroundPlay(Context context) {
            return get(context).getBoolean(KEY_AUDIO_BG_PLAY, true);
        }

        public static void setAudioBackgroundPlay(Context context, boolean enabled) {
            get(context).edit().putBoolean(KEY_AUDIO_BG_PLAY, enabled).apply();
        }

        public static boolean isHomeItemVisible(Context context, String key) {
            return get(context).getBoolean(key, true);
        }

        public static void setHomeItemVisible(Context context, String key, boolean visible) {
            get(context).edit().putBoolean(key, visible).apply();
        }
    }

    // =========================================================================
    // 3. FILE ITEM MODEL
    // =========================================================================
    public static class FileItem {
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

    // =========================================================================
    // 4. FILE UTILITIES, STORAGE STATS (EXACT 64 GB MATCH), DUPLICATES & HASHES
    // =========================================================================
    public static class FileUtils {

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

        public static class StorageAnalysis {
            public long imagesBytes, videosBytes, audioBytes, docsBytes, apkBytes, largeBytes;
            public int imagesCount, videosCount, audioCount, docsCount, apkCount, largeCount, emptyFoldersCount;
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

        // Individual file size formatter (clean decimal MB/KB)
        public static String formatSize(long bytes) {
            if (bytes < 1000) return bytes + " B";
            double kb = bytes / 1000.0;
            if (kb < 1000) return String.format(Locale.getDefault(), "%.1f KB", kb);
            double mb = kb / 1000.0;
            if (mb < 1000) return String.format(Locale.getDefault(), "%.2f MB", mb);
            double gb = mb / 1000.0;
            return String.format(Locale.getDefault(), "%.2f GB", gb);
        }

        // Exact OEM / Samsung My Files storage capacity formatter (1024-based -> 68.719e9 bytes = exact "64 GB")
        public static String formatStorageCapacity(long bytes) {
            if (bytes < 1024L) return bytes + " B";
            double kb = bytes / 1024.0;
            if (kb < 1024.0) return String.format(Locale.getDefault(), "%.1f KB", kb);
            double mb = kb / 1024.0;
            if (mb < 1024.0) return String.format(Locale.getDefault(), "%.1f MB", mb);
            double gb = mb / 1024.0;
            if (Math.abs(gb - Math.rint(gb)) < 0.08) {
                return String.format(Locale.getDefault(), "%d GB", Math.round(gb));
            }
            return String.format(Locale.getDefault(), "%.1f GB", gb);
        }

        public static StorageSpaceInfo getAccurateStorageSpace(Context context, StorageVolumeInfo vol) {
            File root = (vol != null && vol.root != null)
                    ? vol.root
                    : Environment.getExternalStorageDirectory();
            boolean isInternal = (vol == null || STORAGE_INTERNAL.equals(vol.type));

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

            try {
                StatFs stat = new StatFs(root.getAbsolutePath());
                long total = stat.getTotalBytes();
                long free = stat.getAvailableBytes();
                if (isInternal && total > 0L) {
                    long snapped = snapInternalStorageTier(total);
                    if (snapped > total) total = snapped;
                }
                return new StorageSpaceInfo(total, free);
            } catch (Exception e) {
                return new StorageSpaceInfo(root.getTotalSpace(), root.getUsableSpace());
            }
        }

        private static long snapInternalStorageTier(long rawPartitionBytes) {
            long[] tiersGb = {16L, 32L, 64L, 128L, 256L, 512L, 1024L};
            long gib = 1024L * 1024L * 1024L;
            for (long tier : tiersGb) {
                long tierBytes = tier * gib;
                if (rawPartitionBytes <= tierBytes && rawPartitionBytes >= (long) (tierBytes * 0.55)) {
                    return tierBytes;
                }
            }
            return rawPartitionBytes;
        }

        // Extension-safe split: returns [baseName, dotExtension] (e.g. ["song", ".mp3"] or ["my.tar.gz" -> "my", ".tar.gz"])
        public static String[] splitFileNameAndExt(String fileName, boolean isDirectory) {
            if (fileName == null) return new String[]{"", ""};
            if (isDirectory) return new String[]{fileName, ""};
            String lower = fileName.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".tar.gz") && fileName.length() > 7) {
                return new String[]{fileName.substring(0, fileName.length() - 7), fileName.substring(fileName.length() - 7)};
            }
            int dot = fileName.lastIndexOf('.');
            if (dot > 0 && dot < fileName.length() - 1) {
                return new String[]{fileName.substring(0, dot), fileName.substring(dot)};
            }
            return new String[]{fileName, ""};
        }

        // Guarantees extension is preserved (mp3 -> mp3, mp4 -> mp4) without double-appending!
        public static String buildExtensionSafeName(String originalName, boolean isDirectory, String userInput) {
            String clean = (userInput == null) ? "" : userInput.trim();
            if (clean.isEmpty()) return "";
            if (isDirectory) return clean;
            String[] parts = splitFileNameAndExt(originalName, false);
            String origExt = parts[1];
            if (origExt.isEmpty()) return clean;
            if (clean.toLowerCase(Locale.ROOT).endsWith(origExt.toLowerCase(Locale.ROOT))) {
                return clean;
            }
            return clean + origExt;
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
            if (hrs > 0) return String.format(Locale.getDefault(), "%d:%02d:%02d", hrs, mins, secs);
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
                if (!fi.isDirectory) total += fi.size;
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
            if (n.startsWith("ptt-") && (n.endsWith(".opus") || n.endsWith(".ogg") || n.endsWith(".m4a"))) return true;
            if ((n.startsWith("aud-") || n.startsWith("img-") || n.startsWith("vid-")) && n.contains("-wa")) return true;
            return false;
        }

        public static boolean isAudio(File f) { return f != null && !f.isDirectory() && AUDIO_EXT.contains(getExtension(f.getName())); }
        public static boolean isVideo(File f) { return f != null && !f.isDirectory() && VIDEO_EXT.contains(getExtension(f.getName())); }
        public static boolean isImage(File f) { return f != null && !f.isDirectory() && IMAGE_EXT.contains(getExtension(f.getName())); }
        public static boolean isDoc(File f) { return f != null && !f.isDirectory() && DOC_EXT.contains(getExtension(f.getName())); }
        public static boolean isCodeOrText(File f) { return f != null && !f.isDirectory() && CODE_TEXT_EXT.contains(getExtension(f.getName())); }
        public static boolean isApk(File f) { return f != null && !f.isDirectory() && APK_EXT.contains(getExtension(f.getName())); }
        public static boolean isZip(File f) { return f != null && !f.isDirectory() && "zip".equals(getExtension(f.getName())); }

        public static boolean isSupportedArchive(File f) {
            if (f == null || f.isDirectory()) return false;
            String lower = f.getName().toLowerCase(Locale.ROOT);
            return lower.endsWith(".zip") || lower.endsWith(".7z")
                    || lower.endsWith(".tar") || lower.endsWith(".tar.gz")
                    || lower.endsWith(".tgz") || lower.endsWith(".gz");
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

        public static int getCategoryBadgeColor(Context ctx, FileItem item) {
            if (item.isDirectory) return UiStyle.badgeFolder(ctx);
            String ext = getExtension(item.name);
            if (AUDIO_EXT.contains(ext)) return UiStyle.badgeAudio(ctx);
            if (VIDEO_EXT.contains(ext)) return UiStyle.badgeVideo(ctx);
            if (IMAGE_EXT.contains(ext)) return UiStyle.badgeImage(ctx);
            if ("pdf".equals(ext)) return UiStyle.badgePdf(ctx);
            if (ARCHIVE_EXT.contains(ext)) return UiStyle.badgeZip(ctx);
            if (APK_EXT.contains(ext)) return UiStyle.badgeApk(ctx);
            if (DOC_EXT.contains(ext) || CODE_TEXT_EXT.contains(ext)) return UiStyle.badgeDoc(ctx);
            return UiStyle.badgeOther(ctx);
        }

        public static String getSpokenType(FileItem item) {
            if (item.isDirectory) return "Folder";
            String ext = getExtension(item.name);
            return ext.isEmpty() ? "File" : (ext.toUpperCase(Locale.ROOT) + " file");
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
                                } catch (Exception ignored) {}
                            }
                            if (dir == null || !dir.exists() || containsVolumePath(list, dir)) continue;
                            String desc = "";
                            try { desc = vol.getDescription(context); } catch (Exception ignored) {}
                            String combined = (desc + " " + dir.getAbsolutePath()).toLowerCase(Locale.ROOT);
                            boolean isUsb = combined.contains("usb") || combined.contains("otg")
                                    || combined.contains("udisk") || combined.contains("mass");
                            if (isUsb) {
                                usbCount++;
                                list.add(new StorageVolumeInfo(dir, usbCount == 1 ? "USB storage" : ("USB storage " + usbCount), STORAGE_USB));
                            } else {
                                sdCount++;
                                list.add(new StorageVolumeInfo(dir, sdCount == 1 ? "SD card" : ("SD card " + sdCount), STORAGE_SD_CARD));
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}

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
                                list.add(new StorageVolumeInfo(root, usbCount == 1 ? "USB storage" : ("USB storage " + usbCount), STORAGE_USB));
                            } else {
                                sdCount++;
                                list.add(new StorageVolumeInfo(root, sdCount == 1 ? "SD card" : ("SD card " + sdCount), STORAGE_SD_CARD));
                            }
                        }
                    }
                }
            }
            return list;
        }

        private static boolean containsVolumePath(List<StorageVolumeInfo> list, File target) {
            for (StorageVolumeInfo info : list) {
                if (info.root.getAbsolutePath().equals(target.getAbsolutePath())) return true;
            }
            return false;
        }

        // Samsung My Files behavior: Home > Downloads shows ONLY individual files directly inside Download (NO folders!)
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
                            if (f.isDirectory()) continue; // Direct downloaded files ONLY — folders show in Internal storage > Download!
                            if (!showHidden && f.getName().startsWith(".")) continue;
                            results.add(new FileItem(f));
                        }
                    }
                }
                Collections.sort(results, (a, b) -> Long.compare(b.lastModified, a.lastModified));
                return results;
            }

            File binDir = RecycleBinManager.getBinDir(context);
            scanCategoryRecursive(root, binDir, category, showHidden, showMessengerMedia, results, 1500, cancelFlag);

            if (CAT_RECENT.equals(category)) {
                Collections.sort(results, (a, b) -> Long.compare(b.lastModified, a.lastModified));
                if (results.size() > 150) return new ArrayList<>(results.subList(0, 150));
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
                        if (sub != null && sub.length == 0) out.add(new FileItem(f));
                    }
                    scanCategoryRecursive(f, binDir, category, showHidden, showMessengerMedia, out, limit, cancelFlag);
                } else {
                    boolean match = false;
                    switch (category) {
                        case CAT_DOCS: match = isDoc(f); break;
                        case CAT_IMAGES: match = isImage(f); break;
                        case CAT_AUDIO: match = isAudio(f); break;
                        case CAT_VIDEOS: match = isVideo(f); break;
                        case CAT_INSTALL: match = isApk(f); break;
                        case CAT_RECENT: match = f.length() > 0; break;
                        case CAT_LARGE: match = f.length() >= (10L * 1000L * 1000L); break;
                    }
                    if (match) out.add(new FileItem(f));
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
                    if (sub != null && sub.length == 0) stats.emptyFoldersCount++;
                    analyzeRecursive(f, binDir, showMessengerMedia, stats, cancelFlag);
                } else {
                    long len = f.length();
                    if (isImage(f)) { stats.imagesBytes += len; stats.imagesCount++; }
                    else if (isVideo(f)) { stats.videosBytes += len; stats.videosCount++; }
                    else if (isAudio(f)) { stats.audioBytes += len; stats.audioCount++; }
                    else if (isDoc(f)) { stats.docsBytes += len; stats.docsCount++; }
                    else if (isApk(f)) { stats.apkBytes += len; stats.apkCount++; }
                    if (len >= 10L * 1000L * 1000L) { stats.largeBytes += len; stats.largeCount++; }
                }
            }
        }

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

                Map<String, List<File>> byQuickHash = new HashMap<>();
                for (File f : sameSize) {
                    if (cancelFlag != null && cancelFlag.get()) break;
                    String qh = computeQuickHash(f);
                    if (qh == null) continue;
                    List<File> bucket = byQuickHash.get(qh);
                    if (bucket == null) { bucket = new ArrayList<>(); byQuickHash.put(qh, bucket); }
                    bucket.add(f);
                }
                for (List<File> candidates : byQuickHash.values()) {
                    if (cancelFlag != null && cancelFlag.get()) break;
                    if (candidates.size() < 2) continue;
                    Map<String, List<File>> byFullHash = new HashMap<>();
                    for (File f : candidates) {
                        if (cancelFlag != null && cancelFlag.get()) break;
                        String fh = computeFileHash(f, "SHA-256");
                        if (fh == null) continue;
                        List<File> bucket = byFullHash.get(fh);
                        if (bucket == null) { bucket = new ArrayList<>(); byFullHash.put(fh, bucket); }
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
                    if (list == null) { list = new ArrayList<>(); out.put(len, list); }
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
                    while ((len = fis.read(buf)) > 0) md.update(buf, 0, len);
                }
                return bytesToHex(md.digest());
            } catch (Exception e) {
                return null;
            }
        }

        private static String bytesToHex(byte[] bytes) {
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) sb.append(String.format(Locale.US, "%02x", b));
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
            if (src.getParentFile() != null && src.getParentFile().equals(destDir)) return true;
            if (src.isDirectory() && isChildPath(src, destDir)) {
                throw new IOException("Cannot move a folder inside itself");
            }
            File target = getUniqueTargetFile(destDir, src.getName());
            if (src.renameTo(target)) return true;
            boolean copied = copyFileOrDirectory(src, destDir, cancelFlag);
            if (copied && (cancelFlag == null || !cancelFlag.get())) return deleteRecursively(src);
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
                for (File child : children) total += calculateSize(child);
            }
            return total;
        }

        public static void searchRecursive(File root, String queryLower, boolean showHidden,
                                           List<FileItem> results, int maxResults, AtomicBoolean cancelFlag) {
            if (root == null || !root.exists() || results.size() >= maxResults) return;
            if (cancelFlag != null && cancelFlag.get()) return;
            if (root.getAbsolutePath().contains(".US_File_Manager_RecycleBin")) return;

            File[] files = root.listFiles();
            if (files == null) return;
            for (File f : files) {
                if (cancelFlag != null && cancelFlag.get()) return;
                if (results.size() >= maxResults) return;
                if (!showHidden && f.getName().startsWith(".")) continue;
                if (f.getName().toLowerCase(Locale.ROOT).contains(queryLower)) results.add(new FileItem(f));
                if (f.isDirectory()) searchRecursive(f, queryLower, showHidden, results, maxResults, cancelFlag);
            }
        }

        public static Uri getShareUri(Context context, File file) {
            return FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
        }
    }

    // =========================================================================
    // 5. ALL-IN-ONE ARCHIVE ENGINE (ZIP + AES Pass + Split + 7z + TAR + GZ)
    // =========================================================================
    public static class ZipUtils {

        public interface ProgressListener {
            void onItem(String itemName);
        }

        public static class PasswordNeededException extends IOException {
            public PasswordNeededException(String message) { super(message); }
        }

        public static class WrongPasswordException extends IOException {
            public WrongPasswordException(String message) { super(message); }
        }

        public static boolean isZipEncrypted(File file) {
            if (file == null || !file.exists() || !FileUtils.isZip(file)) return false;
            try (ZipFile zf = new ZipFile(file)) {
                return zf.isEncrypted();
            } catch (Exception e) {
                return false;
            }
        }

        public static boolean compress(List<File> sources, File outputZip, String password,
                                       AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
            if (sources == null || sources.isEmpty()) return false;
            if (outputZip.exists()) outputZip.delete();
            boolean usePassword = password != null && !password.isEmpty();
            ZipParameters params = new ZipParameters();
            params.setCompressionMethod(CompressionMethod.DEFLATE);
            params.setCompressionLevel(CompressionLevel.NORMAL);
            if (usePassword) {
                params.setEncryptFiles(true);
                params.setEncryptionMethod(EncryptionMethod.AES);
                params.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256);
            }
            try (ZipFile zf = usePassword ? new ZipFile(outputZip, password.toCharArray()) : new ZipFile(outputZip)) {
                for (File src : sources) {
                    if (cancelFlag != null && cancelFlag.get()) { outputZip.delete(); return false; }
                    if (listener != null) listener.onItem(src.getName());
                    if (src.isDirectory()) zf.addFolder(src, params);
                    else zf.addFile(src, params);
                }
            } catch (ZipException e) {
                outputZip.delete();
                throw new IOException("ZIP creation failed: " + e.getMessage(), e);
            }
            if (cancelFlag != null && cancelFlag.get()) { outputZip.delete(); return false; }
            return outputZip.exists() && outputZip.length() > 0;
        }

        public static int extractArchive(File archiveFile, File destDir, String password,
                                         AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
            if (archiveFile == null || !archiveFile.exists()) throw new IOException("Archive file not found");
            if (!destDir.exists() && !destDir.mkdirs()) throw new IOException("Cannot create destination folder");
            String lower = archiveFile.getName().toLowerCase(Locale.ROOT);
            if (lower.endsWith(".zip")) return extractZip(archiveFile, destDir, password, cancelFlag, listener);
            if (lower.endsWith(".7z")) return extract7z(archiveFile, destDir, password, cancelFlag, listener);
            if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz")) return extractTar(archiveFile, destDir, true, cancelFlag, listener);
            if (lower.endsWith(".tar")) return extractTar(archiveFile, destDir, false, cancelFlag, listener);
            if (lower.endsWith(".gz")) return extractSingleGz(archiveFile, destDir, cancelFlag, listener);
            throw new IOException("Unsupported archive format: " + archiveFile.getName());
        }

        private static int extractZip(File zipFile, File destDir, String password,
                                      AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
            String canonicalDest = destDir.getCanonicalPath();
            boolean hasPass = password != null && !password.isEmpty();
            try (ZipFile zf = hasPass ? new ZipFile(zipFile, password.toCharArray()) : new ZipFile(zipFile)) {
                if (zf.isEncrypted() && !hasPass) throw new PasswordNeededException("This ZIP file is password protected");
                List<FileHeader> headers = zf.getFileHeaders();
                int count = 0;
                for (FileHeader fh : headers) {
                    if (cancelFlag != null && cancelFlag.get()) break;
                    File checkFile = new File(destDir, fh.getFileName());
                    String canonicalOut = checkFile.getCanonicalPath();
                    if (!canonicalOut.startsWith(canonicalDest + File.separator) && !canonicalOut.equals(canonicalDest)) {
                        throw new IOException("Blocked unsafe path in archive: " + fh.getFileName());
                    }
                    if (listener != null) listener.onItem(checkFile.getName());
                    zf.extractFile(fh, destDir.getAbsolutePath());
                    if (!fh.isDirectory()) count++;
                }
                return count;
            } catch (ZipException e) {
                if (e.getType() == ZipException.Type.WRONG_PASSWORD) throw new WrongPasswordException("Incorrect ZIP password");
                String msg = (e.getMessage() == null) ? "" : e.getMessage().toLowerCase(Locale.ROOT);
                if (msg.contains("password")) {
                    throw hasPass ? new WrongPasswordException("Incorrect ZIP password")
                            : new PasswordNeededException("This ZIP file requires a password");
                }
                throw new IOException("ZIP extract failed: " + e.getMessage(), e);
            }
        }

        private static int extract7z(File archiveFile, File destDir, String password,
                                     AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
            String canonicalDest = destDir.getCanonicalPath();
            boolean hasPass = password != null && !password.isEmpty();
            int count = 0;
            try (SevenZFile sevenZ = hasPass
                    ? new SevenZFile(archiveFile, password.toCharArray())
                    : new SevenZFile(archiveFile)) {
                SevenZArchiveEntry entry;
                byte[] buffer = new byte[64 * 1024];
                while ((entry = sevenZ.getNextEntry()) != null) {
                    if (cancelFlag != null && cancelFlag.get()) break;
                    File outFile = new File(destDir, entry.getName());
                    String canonicalOut = outFile.getCanonicalPath();
                    if (!canonicalOut.startsWith(canonicalDest + File.separator) && !canonicalOut.equals(canonicalDest)) {
                        throw new IOException("Blocked unsafe path in 7z: " + entry.getName());
                    }
                    if (listener != null) listener.onItem(outFile.getName());
                    if (entry.isDirectory()) {
                        outFile.mkdirs();
                    } else {
                        File parent = outFile.getParentFile();
                        if (parent != null && !parent.exists()) parent.mkdirs();
                        try (BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(outFile))) {
                            int len;
                            while ((len = sevenZ.read(buffer, 0, buffer.length)) > 0) {
                                if (cancelFlag != null && cancelFlag.get()) break;
                                bos.write(buffer, 0, len);
                            }
                            bos.flush();
                        }
                        count++;
                    }
                }
                return count;
            } catch (PasswordRequiredException e) {
                throw new PasswordNeededException("This 7z archive is password protected");
            } catch (IOException e) {
                String msg = (e.getMessage() == null) ? "" : e.getMessage().toLowerCase(Locale.ROOT);
                if (msg.contains("password") || (msg.contains("crc") && hasPass)) {
                    throw hasPass ? new WrongPasswordException("Incorrect 7z password")
                            : new PasswordNeededException("This 7z archive requires a password");
                }
                throw e;
            }
        }

        private static int extractTar(File archiveFile, File destDir, boolean isGzipped,
                                      AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
            String canonicalDest = destDir.getCanonicalPath();
            int count = 0;
            try (FileInputStream fis = new FileInputStream(archiveFile);
                 BufferedInputStream bis = new BufferedInputStream(fis);
                 InputStream rawIn = isGzipped ? new GzipCompressorInputStream(bis) : bis;
                 TarArchiveInputStream tis = new TarArchiveInputStream(rawIn)) {
                TarArchiveEntry entry;
                byte[] buffer = new byte[64 * 1024];
                while ((entry = tis.getNextTarEntry()) != null) {
                    if (cancelFlag != null && cancelFlag.get()) break;
                    File outFile = new File(destDir, entry.getName());
                    String canonicalOut = outFile.getCanonicalPath();
                    if (!canonicalOut.startsWith(canonicalDest + File.separator) && !canonicalOut.equals(canonicalDest)) {
                        throw new IOException("Blocked unsafe path in TAR: " + entry.getName());
                    }
                    if (listener != null) listener.onItem(outFile.getName());
                    if (entry.isDirectory()) {
                        outFile.mkdirs();
                    } else {
                        File parent = outFile.getParentFile();
                        if (parent != null && !parent.exists()) parent.mkdirs();
                        try (BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(outFile))) {
                            int len;
                            while ((len = tis.read(buffer)) > 0) {
                                if (cancelFlag != null && cancelFlag.get()) break;
                                bos.write(buffer, 0, len);
                            }
                            bos.flush();
                        }
                        count++;
                    }
                }
            }
            return count;
        }

        private static int extractSingleGz(File gzFile, File destDir,
                                           AtomicBoolean cancelFlag, ProgressListener listener) throws IOException {
            String name = gzFile.getName();
            String outName = name.toLowerCase(Locale.ROOT).endsWith(".gz")
                    ? name.substring(0, name.length() - 3)
                    : (name + ".out");
            if (outName.trim().isEmpty()) outName = "extracted_file";
            File outFile = FileUtils.getUniqueTargetFile(destDir, outName);
            if (listener != null) listener.onItem(outFile.getName());
            try (FileInputStream fis = new FileInputStream(gzFile);
                 BufferedInputStream bis = new BufferedInputStream(fis);
                 GzipCompressorInputStream gis = new GzipCompressorInputStream(bis);
                 BufferedOutputStream bos = new BufferedOutputStream(new FileOutputStream(outFile))) {
                byte[] buffer = new byte[64 * 1024];
                int len;
                while ((len = gis.read(buffer)) > 0) {
                    if (cancelFlag != null && cancelFlag.get()) { outFile.delete(); return 0; }
                    bos.write(buffer, 0, len);
                }
                bos.flush();
            }
            return 1;
        }
    }

    // =========================================================================
    // 6. RECYCLE BIN MANAGER
    // =========================================================================
    public static class RecycleBinManager {
        private static final String BIN_FOLDER_NAME = ".US_File_Manager_RecycleBin";
        private static final String INDEX_FILE_NAME = "index.json";

        public static class TrashEntry {
            public String id, originalName, originalPath, trashFileName;
            public long deletedAt, size;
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
                try { noMedia.createNewFile(); } catch (Exception ignored) {}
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
                JSONArray arr = new JSONArray(readFileText(indexFile));
                boolean dirty = false;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    String fn = obj.optString("trashFileName", "");
                    File stored = new File(binDir, fn);
                    if (!stored.exists()) { dirty = true; continue; }
                    TrashEntry e = new TrashEntry();
                    e.id = obj.optString("id");
                    e.originalName = obj.optString("originalName");
                    e.originalPath = obj.optString("originalPath");
                    e.trashFileName = fn;
                    e.deletedAt = obj.optLong("deletedAt", stored.lastModified());
                    e.size = obj.optLong("size", stored.length());
                    e.isDirectory = obj.optBoolean("isDirectory", stored.isDirectory());
                    list.add(e);
                }
                if (dirty) saveEntries(context, list);
            } catch (Exception e) {
                DiagnosticLogger.logError("RecycleBin", "Read error: " + e.getMessage());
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
                writeFileText(getIndexFile(context), arr.toString());
            } catch (Exception e) {
                DiagnosticLogger.logError("RecycleBin", "Save error: " + e.getMessage());
            }
        }

        public static synchronized boolean moveToTrash(Context context, File target) {
            if (target == null || !target.exists()) return false;
            File binDir = getBinDir(context);
            if (FileUtils.isChildPath(binDir, target)) return FileUtils.deleteRecursively(target);
            try {
                String id = System.currentTimeMillis() + "_" + (int) (Math.random() * 9999);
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
                            for (File c : children) FileUtils.copyFileOrDirectory(c, dest, new AtomicBoolean(false));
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
                if (e.id.equals(trashId)) { found = e; break; }
            }
            if (found == null) return false;
            File stored = new File(binDir, found.trashFileName);
            if (!stored.exists()) { entries.remove(found); saveEntries(context, entries); return false; }

            File parent = new File(found.originalPath).getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            if (parent == null || !parent.exists()) parent = Environment.getExternalStorageDirectory();
            File target = FileUtils.getUniqueTargetFile(parent, found.originalName);

            boolean ok = stored.renameTo(target);
            if (!ok) {
                try {
                    if (stored.isDirectory()) {
                        if (target.mkdirs()) {
                            File[] children = stored.listFiles();
                            if (children != null) {
                                for (File c : children) FileUtils.copyFileOrDirectory(c, target, new AtomicBoolean(false));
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
            if (ok) { entries.remove(found); saveEntries(context, entries); return true; }
            return false;
        }

        public static synchronized boolean deletePermanentlyById(Context context, String trashId) {
            List<TrashEntry> entries = getEntries(context);
            File binDir = getBinDir(context);
            TrashEntry found = null;
            for (TrashEntry e : entries) {
                if (e.id.equals(trashId)) { found = e; break; }
            }
            if (found == null) return false;
            boolean ok = FileUtils.deleteRecursively(new File(binDir, found.trashFileName));
            if (ok) { entries.remove(found); saveEntries(context, entries); }
            return ok;
        }

        public static synchronized int emptyBin(Context context) {
            List<TrashEntry> entries = getEntries(context);
            File binDir = getBinDir(context);
            int count = 0;
            for (TrashEntry e : entries) {
                if (FileUtils.deleteRecursively(new File(binDir, e.trashFileName))) count++;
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
    }

    // =========================================================================
    // 7. SAFE FOLDER (4-DIGIT PIN PRIVATE VAULT)
    // =========================================================================
    public static class SafeFolderManager {
        private static final String PREF_NAME = "us_fm_safe_vault_prefs";
        private static final String KEY_PIN_HASH = "pin_sha256";
        private static final String PIN_SALT = "US_FILE_MANAGER_VAULT_v1";
        private static final String VAULT_DIR_NAME = "US_Private_Safe_Vault";
        private static final String INDEX_FILE_NAME = "vault_index.json";

        public static class VaultEntry {
            public String id, originalName, originalPath, vaultFileName;
            public long lockedAt, size;
            public boolean isDirectory;
        }

        public static File getVaultDir(Context context) {
            File dir = new File(context.getFilesDir(), VAULT_DIR_NAME);
            if (!dir.exists()) dir.mkdirs();
            return dir;
        }

        private static File getIndexFile(Context context) {
            return new File(getVaultDir(context), INDEX_FILE_NAME);
        }

        public static boolean isInsideVault(Context context, File file) {
            return file != null && FileUtils.isChildPath(getVaultDir(context), file);
        }

        public static boolean hasPin(Context context) {
            String h = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_PIN_HASH, "");
            return h != null && !h.isEmpty();
        }

        public static boolean setPin(Context context, String pin4) {
            if (pin4 == null || !pin4.matches("\\d{4}")) return false;
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                    .edit().putString(KEY_PIN_HASH, sha256(PIN_SALT + ":" + pin4)).apply();
            return true;
        }

        public static boolean verifyPin(Context context, String pin4) {
            if (pin4 == null || !pin4.matches("\\d{4}")) return false;
            String saved = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_PIN_HASH, "");
            return saved != null && !saved.isEmpty() && saved.equals(sha256(PIN_SALT + ":" + pin4));
        }

        private static String sha256(String input) {
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                byte[] d = md.digest(input.getBytes(StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                for (byte b : d) sb.append(String.format(Locale.US, "%02x", b));
                return sb.toString();
            } catch (Exception e) {
                return String.valueOf(input.hashCode());
            }
        }

        public static synchronized List<VaultEntry> getEntries(Context context) {
            List<VaultEntry> list = new ArrayList<>();
            File indexFile = getIndexFile(context);
            File vaultDir = getVaultDir(context);
            if (!indexFile.exists()) return list;
            try {
                JSONArray arr = new JSONArray(readFileText(indexFile));
                boolean dirty = false;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    String fn = obj.optString("vaultFileName", "");
                    File stored = new File(vaultDir, fn);
                    if (!stored.exists()) { dirty = true; continue; }
                    VaultEntry e = new VaultEntry();
                    e.id = obj.optString("id");
                    e.originalName = obj.optString("originalName");
                    e.originalPath = obj.optString("originalPath");
                    e.vaultFileName = fn;
                    e.lockedAt = obj.optLong("lockedAt", stored.lastModified());
                    e.size = obj.optLong("size", stored.length());
                    e.isDirectory = obj.optBoolean("isDirectory", stored.isDirectory());
                    list.add(e);
                }
                if (dirty) saveEntries(context, list);
            } catch (Exception e) {
                DiagnosticLogger.logError("SafeFolder", "Read error: " + e.getMessage());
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
                writeFileText(getIndexFile(context), arr.toString());
            } catch (Exception e) {
                DiagnosticLogger.logError("SafeFolder", "Save error: " + e.getMessage());
            }
        }

        public static synchronized boolean moveIntoVault(Context context, File target) {
            if (target == null || !target.exists()) return false;
            File vaultDir = getVaultDir(context);
            if (FileUtils.isChildPath(vaultDir, target)) return false;
            try {
                String id = System.currentTimeMillis() + "_" + (int) (Math.random() * 9999);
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
                        for (File c : children) FileUtils.copyFileOrDirectory(c, dest, new AtomicBoolean(false));
                    }
                    copiedOk = dest.exists();
                } else {
                    FileUtils.copySingleFileDirect(target, dest, new AtomicBoolean(false));
                    copiedOk = dest.exists() && dest.length() == target.length();
                }

                if (copiedOk) {
                    if (!FileUtils.deleteRecursively(target)) {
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
                if (e.id.equals(vaultId)) { found = e; break; }
            }
            if (found == null) return false;
            File stored = new File(vaultDir, found.vaultFileName);
            if (!stored.exists()) { entries.remove(found); saveEntries(context, entries); return false; }

            File parent = new File(found.originalPath).getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            if (parent == null || !parent.exists() || !parent.canWrite()) parent = Environment.getExternalStorageDirectory();
            File target = FileUtils.getUniqueTargetFile(parent, found.originalName);

            try {
                boolean restoredOk;
                if (stored.isDirectory()) {
                    if (!target.mkdirs()) return false;
                    File[] children = stored.listFiles();
                    if (children != null) {
                        for (File c : children) FileUtils.copyFileOrDirectory(c, target, new AtomicBoolean(false));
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
                if (e.id.equals(vaultId)) { found = e; break; }
            }
            if (found == null) return false;
            boolean ok = FileUtils.deleteRecursively(new File(vaultDir, found.vaultFileName));
            if (ok) { entries.remove(found); saveEntries(context, entries); }
            return ok;
        }

        public static synchronized boolean deleteByVaultFile(Context context, File file) {
            if (file == null) return false;
            String name = file.getName();
            for (VaultEntry e : getEntries(context)) {
                if (e.vaultFileName.equals(name)) return deletePermanentlyById(context, e.id);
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
    }

    // =========================================================================
    // 8. FAVORITES MANAGER
    // =========================================================================
    public static class FavoritesManager {
        private static final String PREF_NAME = "us_fm_favorites_prefs";
        private static final String KEY_LIST = "favorite_paths_json";

        private static String canonical(File file) {
            if (file == null) return "";
            try { return file.getCanonicalPath(); } catch (IOException e) { return file.getAbsolutePath(); }
        }

        private static synchronized List<String> getRawPaths(Context context) {
            List<String> list = new ArrayList<>();
            String raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_LIST, "[]");
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    String p = arr.optString(i, "");
                    if (!p.isEmpty() && !list.contains(p)) list.add(p);
                }
            } catch (Exception ignored) {}
            return list;
        }

        private static synchronized void saveRawPaths(Context context, List<String> list) {
            JSONArray arr = new JSONArray();
            for (String p : list) arr.put(p);
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putString(KEY_LIST, arr.toString()).apply();
        }

        public static synchronized boolean isFavorite(Context context, File file) {
            return file != null && getRawPaths(context).contains(canonical(file));
        }

        public static synchronized void add(Context context, File file) {
            if (file == null || !file.exists()) return;
            String path = canonical(file);
            List<String> list = getRawPaths(context);
            if (!list.contains(path)) { list.add(0, path); saveRawPaths(context, list); }
        }

        public static synchronized void remove(Context context, File file) {
            if (file == null) return;
            List<String> list = getRawPaths(context);
            if (list.remove(canonical(file))) saveRawPaths(context, list);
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
                if (!f.exists()) { dirty = true; continue; }
                cleaned.add(p);
                File parent = f.getParentFile();
                String parentLabel = (parent != null)
                        ? parent.getAbsolutePath().replace(intRoot, "Internal storage") : "";
                String[] children = f.isDirectory() ? f.list() : null;
                String sizePart = f.isDirectory()
                        ? ((children == null ? 0 : children.length) + " items")
                        : FileUtils.formatSize(f.length());
                String subtitle = sizePart + (parentLabel.isEmpty() ? "" : (" • " + parentLabel));
                items.add(new FileItem(f, f.getName(), subtitle, "FAV"));
            }
            if (dirty) saveRawPaths(context, cleaned);
            return items;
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

    // =========================================================================
    // 9. IN-PLACE LOCK MANAGER
    // =========================================================================
    public static class LockManager {
        private static final String PREF_NAME = "us_fm_inplace_locks";
        private static final String KEY_LOCKED_PATHS = "locked_paths";

        private static String canonical(File file) {
            if (file == null) return "";
            try { return file.getCanonicalPath(); } catch (IOException e) { return file.getAbsolutePath(); }
        }

        private static synchronized Set<String> getRawSet(Context context) {
            Set<String> stored = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                    .getStringSet(KEY_LOCKED_PATHS, null);
            return (stored == null) ? new HashSet<>() : new HashSet<>(stored);
        }

        private static synchronized void saveRawSet(Context context, Set<String> set) {
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                    .edit().putStringSet(KEY_LOCKED_PATHS, new HashSet<>(set)).apply();
        }

        public static synchronized boolean isDirectlyLocked(Context context, File file) {
            return file != null && getRawSet(context).contains(canonical(file));
        }

        public static synchronized boolean isProtected(Context context, File file) {
            if (file == null) return false;
            String target = canonical(file);
            if (target.isEmpty()) return false;
            for (String locked : getRawSet(context)) {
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
                if (new File(p).exists()) { cleaned.add(p); valid++; } else dirty = true;
            }
            if (dirty) saveRawSet(context, cleaned);
            return valid;
        }
    }

    // =========================================================================
    // 10. DIAGNOSTIC LOGGER (24-Feature Report — NO Package Name)
    // =========================================================================
    public static class DiagnosticLogger {
        private static final String PREF_NAME = "us_fm_diagnostics_v10";
        private static final String KEY_CRASH = "last_crash";
        private static final int MAX_LOGS = 250;

        private static final List<String> actionLogs = new ArrayList<>();
        private static String lastSelfTestResult = "Not run yet. Tap 'Run Full Test' to test all 24 features.";

        public static synchronized void log(String feature, String status, String detail) {
            String time = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
            String entry = "[" + time + "] [" + status + "] " + feature + ": " + (detail == null ? "" : detail);
            actionLogs.add(0, entry);
            if (actionLogs.size() > MAX_LOGS) actionLogs.remove(actionLogs.size() - 1);
        }

        public static void logOk(String feature, String detail) { log(feature, "OK", detail); }
        public static void logBtn(String buttonName) { log("Button", "TAP", buttonName); }
        public static void logError(String feature, String detail) { log(feature, "ERROR", detail); }
        public static void setLastSelfTestResult(String result) { lastSelfTestResult = result; }

        public static void saveCrashSnapshot(Context context, String crashText) {
            try {
                context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putString(KEY_CRASH, crashText).commit();
            } catch (Exception ignored) {}
        }

        public static synchronized void clearLogs(Context context) {
            actionLogs.clear();
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().remove(KEY_CRASH).apply();
            logOk("Diagnostics", "Logs cleared by user");
        }

        public static synchronized String buildFullReport(Context context, boolean hasAllFilesPermission, String deviceId) {
            StringBuilder sb = new StringBuilder();
            sb.append("=== US FILE MANAGER REPORT ===\n");
            sb.append("App Name: ").append(MainActivity.APP_NAME).append("\n");
            sb.append("App Version: ").append(MainActivity.APP_VERSION).append("\n");
            sb.append("Device ID: ").append(deviceId == null ? "N/A" : deviceId).append("\n");
            sb.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n");
            sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");

            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                sb.append("RAM Free / Total: ")
                        .append(FileUtils.formatStorageCapacity(mi.availMem))
                        .append(" / ")
                        .append(FileUtils.formatStorageCapacity(mi.totalMem))
                        .append("\n");
            }

            File internal = Environment.getExternalStorageDirectory();
            FileUtils.StorageVolumeInfo primary = new FileUtils.StorageVolumeInfo(
                    internal, "Internal storage", FileUtils.STORAGE_INTERNAL);
            FileUtils.StorageSpaceInfo space = FileUtils.getAccurateStorageSpace(context, primary);

            sb.append("All Files Permission: ").append(hasAllFilesPermission ? "GRANTED" : "DENIED").append("\n");
            sb.append("In-App Viewer: ").append(AppPrefs.isUseInAppViewer(context) ? "ON" : "OFF").append("\n");
            sb.append("Show Hidden Files: ").append(AppPrefs.isShowHidden(context) ? "ON" : "OFF").append("\n");
            sb.append("Messenger Filter (A/V/I/D): ")
                    .append(AppPrefs.isShowMessengerMediaForCategory(context, FileUtils.CAT_AUDIO) ? "ON" : "OFF").append("/")
                    .append(AppPrefs.isShowMessengerMediaForCategory(context, FileUtils.CAT_VIDEOS) ? "ON" : "OFF").append("/")
                    .append(AppPrefs.isShowMessengerMediaForCategory(context, FileUtils.CAT_IMAGES) ? "ON" : "OFF").append("/")
                    .append(AppPrefs.isShowMessengerMediaForCategory(context, FileUtils.CAT_DOCS) ? "ON" : "OFF").append("\n");
            sb.append("Dark Mode: ").append(AppPrefs.isDarkMode(context) ? "ON" : "OFF").append("\n");
            sb.append("Storage Read / Write: ")
                    .append(internal.canRead() ? "READ-OK" : "READ-NO")
                    .append(" / ")
                    .append(internal.canWrite() ? "WRITE-OK" : "WRITE-NO")
                    .append("\n");
            sb.append("Internal Storage: ")
                    .append(space.usedPercent).append("% used (")
                    .append(FileUtils.formatStorageCapacity(space.usedBytes)).append(" / ")
                    .append(FileUtils.formatStorageCapacity(space.totalBytes)).append(", ")
                    .append(FileUtils.formatStorageCapacity(space.freeBytes)).append(" free)\n");
            sb.append("Detected Storages: ").append(FileUtils.getStorageVolumes(context).size()).append("\n");
            sb.append("Favorites: ").append(FavoritesManager.getCount(context)).append(" items\n");
            sb.append("Recycle Bin: ").append(RecycleBinManager.getSummaryText(context)).append("\n");
            sb.append("Safe Folder: ").append(SafeFolderManager.getSummaryText(context)).append("\n");
            sb.append("In-Place Locked Items: ").append(LockManager.getLockedCount(context)).append("\n\n");

            sb.append("=== AUTO 24-FEATURE HEALTH TEST ===\n");
            sb.append(lastSelfTestResult).append("\n\n");

            String lastCrash = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_CRASH, null);
            if (lastCrash != null && !lastCrash.isEmpty()) {
                sb.append("=== LAST SAVED CRASH ===\n").append(lastCrash).append("\n");
            }

            sb.append("=== LIVE BUTTON, FEATURE & FIREBASE LOGS (").append(actionLogs.size()).append(") ===\n");
            if (actionLogs.isEmpty()) {
                sb.append("No actions logged yet.\n");
            } else {
                for (String log : actionLogs) sb.append(log).append("\n");
            }
            return sb.toString();
        }
    }

    // =========================================================================
    // 11. ZERO-COPY INSTANT APK SHARE PROVIDER
    // =========================================================================
    public static class ApkShareProvider extends ContentProvider {
        private static class SharedApkMeta {
            final File file;
            final String displayName;
            SharedApkMeta(File file, String displayName) { this.file = file; this.displayName = displayName; }
        }

        private static final ConcurrentHashMap<String, SharedApkMeta> sharedMap = new ConcurrentHashMap<>();

        public static Uri registerApkForInstantShare(Context context, File apkFile, String cleanDisplayName) {
            if (sharedMap.size() > 100) sharedMap.clear();
            String token = UUID.randomUUID().toString().replace("-", "");
            String safeName = (cleanDisplayName == null || cleanDisplayName.trim().isEmpty())
                    ? "app.apk" : cleanDisplayName.trim();
            if (!safeName.toLowerCase(Locale.ROOT).endsWith(".apk")) safeName = safeName + ".apk";
            sharedMap.put(token, new SharedApkMeta(apkFile, safeName));
            return new Uri.Builder()
                    .scheme("content")
                    .authority(context.getPackageName() + ".apkshare")
                    .appendPath(token)
                    .appendPath(safeName)
                    .build();
        }

        @Nullable
        private SharedApkMeta resolve(Uri uri) {
            if (uri == null) return null;
            List<String> segs = uri.getPathSegments();
            return (segs == null || segs.isEmpty()) ? null : sharedMap.get(segs.get(0));
        }

        @Override public boolean onCreate() { return true; }

        @Nullable
        @Override
        public Cursor query(@NonNull Uri uri, @Nullable String[] projection, @Nullable String selection,
                            @Nullable String[] selectionArgs, @Nullable String sortOrder) {
            SharedApkMeta meta = resolve(uri);
            if (meta == null) return null;
            String[] cols = (projection != null && projection.length > 0)
                    ? projection : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
            MatrixCursor cursor = new MatrixCursor(cols, 1);
            Object[] row = new Object[cols.length];
            for (int i = 0; i < cols.length; i++) {
                if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = meta.displayName;
                else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = meta.file.length();
                else row[i] = null;
            }
            cursor.addRow(row);
            return cursor;
        }

        @Nullable
        @Override
        public String getType(@NonNull Uri uri) { return "application/vnd.android.package-archive"; }

        @Nullable
        @Override
        public ParcelFileDescriptor openFile(@NonNull Uri uri, @NonNull String mode) throws FileNotFoundException {
            SharedApkMeta meta = resolve(uri);
            if (meta == null || !meta.file.exists()) throw new FileNotFoundException("APK not found: " + uri);
            return ParcelFileDescriptor.open(meta.file, ParcelFileDescriptor.MODE_READ_ONLY);
        }

        @Nullable @Override public Uri insert(@NonNull Uri uri, @Nullable ContentValues values) { return null; }
        @Override public int delete(@NonNull Uri uri, @Nullable String s, @Nullable String[] a) { return 0; }
        @Override public int update(@NonNull Uri uri, @Nullable ContentValues v, @Nullable String s, @Nullable String[] a) { return 0; }
    }

    // Small internal file text helpers
    private static String readFileText(File file) throws Exception {
        byte[] data = new byte[(int) file.length()];
        try (FileInputStream fis = new FileInputStream(file)) {
            int offset = 0, read;
            while (offset < data.length && (read = fis.read(data, offset, data.length - offset)) > 0) offset += read;
        }
        return new String(data, StandardCharsets.UTF_8);
    }

    private static void writeFileText(File file, String content) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
            fos.flush();
        }
    }
}

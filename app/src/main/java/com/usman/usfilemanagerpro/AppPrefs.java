package com.usman.usfilemanagerpro;

import android.content.Context;
import android.content.SharedPreferences;

public class AppPrefs {
    public static final String PREFS_NAME = "us_file_manager_pro_prefs";

    public static final String KEY_DARK_MODE = "dark_mode";
    public static final String KEY_SHOW_HIDDEN = "show_hidden";
    public static final String KEY_SHOW_MESSENGER_MEDIA = "show_messenger_media";
    public static final String KEY_IN_APP_VIEWER = "in_app_viewer";
    public static final String KEY_SORT_MODE = "sort_mode";

    public static final String KEY_HOME_DOWNLOADS = "home_downloads";
    public static final String KEY_HOME_DOCS = "home_docs";
    public static final String KEY_HOME_IMAGES = "home_images";
    public static final String KEY_HOME_AUDIO = "home_audio";
    public static final String KEY_HOME_VIDEOS = "home_videos";
    public static final String KEY_HOME_INSTALL = "home_install";
    public static final String KEY_HOME_APPS = "home_apps";
    public static final String KEY_HOME_RECENT = "home_recent";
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
        get(context).edit().putBoolean(KEY_SHOW_MESSENGER_MEDIA, value).apply();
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

    public static boolean isHomeItemVisible(Context context, String key) {
        return get(context).getBoolean(key, true);
    }

    public static void setHomeItemVisible(Context context, String key, boolean visible) {
        get(context).edit().putBoolean(key, visible).apply();
    }
}

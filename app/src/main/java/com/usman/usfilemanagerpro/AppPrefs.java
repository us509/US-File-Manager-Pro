package com.usman.usfilemanagerpro;

import android.content.Context;
import android.content.SharedPreferences;

public class AppPrefs {
    public static final String PREFS_NAME = "us_file_manager_pro_prefs";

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
        if (sp.contains(key)) {
            return sp.getBoolean(key, false);
        }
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

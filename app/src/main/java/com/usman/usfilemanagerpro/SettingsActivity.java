package com.usman.usfilemanagerpro;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class SettingsActivity extends AppCompatActivity {

    private LinearLayout settingsRoot;
    private TextView tvPermStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        settingsRoot = findViewById(R.id.settingsRoot);
        ViewCompat.setOnApplyWindowInsetsListener(settingsRoot, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        ImageButton btnBack = findViewById(R.id.btnSettingsBack);
        SwitchCompat swShowHidden = findViewById(R.id.swShowHidden);
        SwitchCompat swShowMessengerMedia = findViewById(R.id.swShowMessengerMedia);
        LinearLayout rowEditHome = findViewById(R.id.rowEditHome);
        SwitchCompat swInAppViewer = findViewById(R.id.swInAppViewer);
        SwitchCompat swDarkTheme = findViewById(R.id.swDarkTheme);
        LinearLayout rowPermissions = findViewById(R.id.rowPermissions);
        tvPermStatus = findViewById(R.id.tvPermStatus);

        btnBack.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Settings > Navigate up");
            finish();
        });

        swShowHidden.setChecked(AppPrefs.isShowHidden(this));
        swShowHidden.setOnCheckedChangeListener((btn, checked) -> {
            AppPrefs.setShowHidden(this, checked);
            DiagnosticLogger.logOk("Settings", "Show hidden system files: " + (checked ? "ON" : "OFF"));
            speak("Show hidden system files " + (checked ? "on" : "off"));
        });

        swShowMessengerMedia.setChecked(AppPrefs.isShowMessengerMedia(this));
        swShowMessengerMedia.setOnCheckedChangeListener((btn, checked) -> {
            AppPrefs.setShowMessengerMedia(this, checked);
            DiagnosticLogger.logOk("Settings", "Show WhatsApp & Messenger media: " + (checked ? "ON" : "OFF"));
            speak("Show WhatsApp and Messenger media " + (checked ? "on" : "off"));
        });

        rowEditHome.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Settings > Edit home");
            showEditHomeDialog();
        });

        swInAppViewer.setChecked(AppPrefs.isUseInAppViewer(this));
        swInAppViewer.setOnCheckedChangeListener((btn, checked) -> {
            AppPrefs.setUseInAppViewer(this, checked);
            DiagnosticLogger.logOk("Settings", "Use in-app viewer: " + (checked ? "ON" : "OFF"));
            speak("Use in-app viewer " + (checked ? "on" : "off"));
        });

        swDarkTheme.setChecked(AppPrefs.isDarkMode(this));
        swDarkTheme.setOnCheckedChangeListener((btn, checked) -> {
            AppPrefs.setDarkMode(this, checked);
            DiagnosticLogger.logOk("Settings", "Dark theme: " + (checked ? "ON" : "OFF"));
            AppCompatDelegate.setDefaultNightMode(
                    checked ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        });

        rowPermissions.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Settings > Permissions");
            openAllFilesSettings();
        });

        updatePermissionText();
        DiagnosticLogger.logOk("Settings", "Opened Settings screen");
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePermissionText();
    }

    private void updatePermissionText() {
        boolean granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager();
        tvPermStatus.setText(granted
                ? "All Files Access: Granted (Tap to manage)"
                : "All Files Access: Not granted (Tap to allow)");
    }

    private void openAllFilesSettings() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } else {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
            }
        } catch (Exception e) {
            DiagnosticLogger.logError("Settings", "Permissions screen error: " + e.getMessage());
            Toast.makeText(this, "Could not open permissions settings", Toast.LENGTH_SHORT).show();
        }
    }

    private void showEditHomeDialog() {
        final String[] labels = {
                "Downloads", "Docs", "Images", "Audio", "Videos",
                "Install files", "Apps (Share/Backup)", "Recent files", "Favorites", "Utilities"
        };
        final String[] keys = {
                AppPrefs.KEY_HOME_DOWNLOADS, AppPrefs.KEY_HOME_DOCS, AppPrefs.KEY_HOME_IMAGES,
                AppPrefs.KEY_HOME_AUDIO, AppPrefs.KEY_HOME_VIDEOS, AppPrefs.KEY_HOME_INSTALL,
                AppPrefs.KEY_HOME_APPS, AppPrefs.KEY_HOME_RECENT, AppPrefs.KEY_HOME_FAVORITES, AppPrefs.KEY_HOME_UTILITIES
        };
        final boolean[] checked = new boolean[keys.length];
        for (int i = 0; i < keys.length; i++) {
            checked[i] = AppPrefs.isHomeItemVisible(this, keys[i]);
        }

        new AlertDialog.Builder(this)
                .setTitle("Edit Home Screen")
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Save", (dialog, which) -> {
                    for (int i = 0; i < keys.length; i++) {
                        AppPrefs.setHomeItemVisible(this, keys[i], checked[i]);
                    }
                    DiagnosticLogger.logOk("Settings", "Home layout updated");
                    Toast.makeText(this, "Home screen updated", Toast.LENGTH_SHORT).show();
                    speak("Home screen updated");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void speak(String msg) {
        if (settingsRoot != null) settingsRoot.announceForAccessibility(msg);
    }
}

package com.usman.usfilemanagerpro;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class AppsActivity extends AppCompatActivity {

    static class AppEntry {
        String label;
        String packageName;
        String versionName;
        String sourceApkPath;
        long apkSize;
        boolean isSystem;
        Drawable icon;
    }

    private LinearLayout appsRoot;
    private TextView tvAppsTitle;
    private Button btnToggleSystemApps;
    private CheckBox cbAppsSelectAll;
    private EditText etAppsSearch;
    private RecyclerView rvApps;
    private TextView tvAppsStatus;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final List<AppEntry> allApps = new ArrayList<>();
    private final List<AppEntry> filteredApps = new ArrayList<>();
    private final Set<String> selectedPackages = new HashSet<>();
    private boolean showSystemApps = false;
    private boolean ignoreSelectAllEvent = false;
    private AppsAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_apps);

        appsRoot = findViewById(R.id.appsRoot);
        ViewCompat.setOnApplyWindowInsetsListener(appsRoot, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        ImageButton btnBack = findViewById(R.id.btnAppsBack);
        tvAppsTitle = findViewById(R.id.tvAppsTitle);
        btnToggleSystemApps = findViewById(R.id.btnToggleSystemApps);
        cbAppsSelectAll = findViewById(R.id.cbAppsSelectAll);
        etAppsSearch = findViewById(R.id.etAppsSearch);
        rvApps = findViewById(R.id.rvApps);
        tvAppsStatus = findViewById(R.id.tvAppsStatus);

        Button btnShare = findViewById(R.id.btnAppsShareApk);
        Button btnBackup = findViewById(R.id.btnAppsBackupApk);
        Button btnCopyLink = findViewById(R.id.btnAppsCopyLink);
        Button btnClear = findViewById(R.id.btnAppsClear);

        adapter = new AppsAdapter();
        rvApps.setLayoutManager(new LinearLayoutManager(this));
        rvApps.setAdapter(adapter);

        btnBack.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Apps > Navigate up");
            finish();
        });

        btnToggleSystemApps.setOnClickListener(v -> {
            showSystemApps = !showSystemApps;
            btnToggleSystemApps.setText(showSystemApps ? "All" : "User");
            DiagnosticLogger.logBtn("Apps > Filter " + (showSystemApps ? "All" : "User"));
            applyFilter();
        });

        cbAppsSelectAll.setOnCheckedChangeListener((btn, checked) -> {
            if (ignoreSelectAllEvent) return;
            selectedPackages.clear();
            if (checked) {
                for (AppEntry e : filteredApps) selectedPackages.add(e.packageName);
            }
            adapter.notifyDataSetChanged();
            updateTitle();
            speak(checked ? "Selected all " + selectedPackages.size() + " apps" : "Selection cleared");
        });

        etAppsSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { applyFilter(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        btnShare.setOnClickListener(v -> shareSelectedApks());
        btnBackup.setOnClickListener(v -> backupSelectedApks());
        btnCopyLink.setOnClickListener(v -> copySelectedLinks());
        btnClear.setOnClickListener(v -> {
            selectedPackages.clear();
            syncSelectAllBox();
            adapter.notifyDataSetChanged();
            updateTitle();
            speak("Selection cleared");
        });

        DiagnosticLogger.logOk("Apps", "Opened Installed Apps Manager");
        loadInstalledApps();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    private void loadInstalledApps() {
        tvAppsStatus.setVisibility(View.VISIBLE);
        tvAppsStatus.setText("Loading installed apps...");
        executor.execute(() -> {
            PackageManager pm = getPackageManager();
            List<PackageInfo> packages = pm.getInstalledPackages(0);
            List<AppEntry> loaded = new ArrayList<>();
            for (PackageInfo pi : packages) {
                ApplicationInfo ai = pi.applicationInfo;
                if (ai == null || ai.sourceDir == null) continue;
                File apk = new File(ai.sourceDir);
                if (!apk.exists()) continue;

                AppEntry e = new AppEntry();
                CharSequence lbl = pm.getApplicationLabel(ai);
                e.label = (lbl != null) ? lbl.toString() : pi.packageName;
                e.packageName = pi.packageName;
                e.versionName = (pi.versionName != null) ? pi.versionName : "1.0";
                e.sourceApkPath = ai.sourceDir;
                e.apkSize = apk.length();
                e.isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                e.icon = pm.getApplicationIcon(ai);
                loaded.add(e);
            }
            Collections.sort(loaded, (a, b) -> a.label.compareToIgnoreCase(b.label));
            mainHandler.post(() -> {
                allApps.clear();
                allApps.addAll(loaded);
                DiagnosticLogger.logOk("Apps", "Loaded " + loaded.size() + " installed packages");
                applyFilter();
            });
        });
    }

    private void applyFilter() {
        String q = etAppsSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        filteredApps.clear();
        for (AppEntry e : allApps) {
            if (!showSystemApps && e.isSystem) continue;
            if (!q.isEmpty() && !e.label.toLowerCase(Locale.ROOT).contains(q)
                    && !e.packageName.toLowerCase(Locale.ROOT).contains(q)) {
                continue;
            }
            filteredApps.add(e);
        }
        adapter.notifyDataSetChanged();
        tvAppsStatus.setVisibility(filteredApps.isEmpty() ? View.VISIBLE : View.GONE);
        if (filteredApps.isEmpty()) tvAppsStatus.setText("No apps found");
        syncSelectAllBox();
        updateTitle();
    }

    private void updateTitle() {
        int count = selectedPackages.size();
        if (count > 0) {
            tvAppsTitle.setText(count + " selected");
        } else {
            tvAppsTitle.setText("Apps (" + filteredApps.size() + ")");
        }
    }

    private void syncSelectAllBox() {
        ignoreSelectAllEvent = true;
        boolean all = !filteredApps.isEmpty();
        for (AppEntry e : filteredApps) {
            if (!selectedPackages.contains(e.packageName)) {
                all = false;
                break;
            }
        }
        cbAppsSelectAll.setChecked(all);
        ignoreSelectAllEvent = false;
    }

    private List<AppEntry> getSelectedEntries() {
        List<AppEntry> list = new ArrayList<>();
        for (AppEntry e : allApps) {
            if (selectedPackages.contains(e.packageName)) list.add(e);
        }
        return list;
    }

    private void shareSelectedApks() {
        List<AppEntry> selected = getSelectedEntries();
        if (selected.isEmpty()) {
            toastAndSpeak("Select at least one app first");
            return;
        }
        DiagnosticLogger.logBtn("Apps > Share APK (" + selected.size() + ")");
        toastAndSpeak("Preparing " + selected.size() + " APK file(s) to share...");

        executor.execute(() -> {
            File shareDir = new File(getCacheDir(), "shared_apks");
            shareDir.mkdirs();
            ArrayList<Uri> uris = new ArrayList<>();
            for (AppEntry e : selected) {
                try {
                    String safeName = e.label.replaceAll("[^a-zA-Z0-9._ -]", "_") + "_v" + e.versionName + ".apk";
                    File dest = new File(shareDir, safeName);
                    FileUtils.copySingleFileDirect(new File(e.sourceApkPath), dest, new AtomicBoolean(false));
                    uris.add(FileUtils.getShareUri(this, dest));
                } catch (Exception ex) {
                    DiagnosticLogger.logError("Apps Share", e.label + " -> " + ex.getMessage());
                }
            }
            mainHandler.post(() -> {
                if (uris.isEmpty()) {
                    toastAndSpeak("Failed to prepare APK for sharing");
                    return;
                }
                Intent intent = new Intent();
                if (uris.size() == 1) {
                    intent.setAction(Intent.ACTION_SEND);
                    intent.putExtra(Intent.EXTRA_STREAM, uris.get(0));
                    intent.setType("application/vnd.android.package-archive");
                } else {
                    intent.setAction(Intent.ACTION_SEND_MULTIPLE);
                    intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
                    intent.setType("*/*");
                }
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try {
                    startActivity(Intent.createChooser(intent, "Share APK"));
                    DiagnosticLogger.logOk("Apps Share", "Shared " + uris.size() + " APK(s)");
                } catch (Exception ex) {
                    DiagnosticLogger.logError("Apps Share", ex.getMessage());
                    toastAndSpeak("Could not open share menu");
                }
            });
        });
    }

    private void backupSelectedApks() {
        List<AppEntry> selected = getSelectedEntries();
        if (selected.isEmpty()) {
            toastAndSpeak("Select at least one app to backup");
            return;
        }
        DiagnosticLogger.logBtn("Apps > Backup APK (" + selected.size() + ")");
        toastAndSpeak("Backing up " + selected.size() + " APK(s)...");

        executor.execute(() -> {
            File backupDir = new File(Environment.getExternalStorageDirectory(), "US_File_Manager_Backups");
            if (!backupDir.exists()) backupDir.mkdirs();
            int ok = 0;
            for (AppEntry e : selected) {
                try {
                    String safeName = e.label.replaceAll("[^a-zA-Z0-9._ -]", "_") + "_v" + e.versionName + ".apk";
                    File dest = FileUtils.getUniqueTargetFile(backupDir, safeName);
                    FileUtils.copySingleFileDirect(new File(e.sourceApkPath), dest, new AtomicBoolean(false));
                    ok++;
                } catch (Exception ex) {
                    DiagnosticLogger.logError("Apps Backup", e.label + " -> " + ex.getMessage());
                }
            }
            final int saved = ok;
            mainHandler.post(() -> {
                DiagnosticLogger.logOk("Apps Backup", "Backed up " + saved + " APK(s) to " + backupDir.getName());
                toastAndSpeak(saved + " APK(s) saved in US_File_Manager_Backups");
            });
        });
    }

    private void copySelectedLinks() {
        List<AppEntry> selected = getSelectedEntries();
        if (selected.isEmpty()) {
            toastAndSpeak("Select at least one app to copy link");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (AppEntry e : selected) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(e.label).append(": https://play.google.com/store/apps/details?id=").append(e.packageName);
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("App Links", sb.toString()));
            DiagnosticLogger.logOk("Apps Copy Link", "Copied " + selected.size() + " Play Store link(s)");
            toastAndSpeak("Copied " + selected.size() + " app link(s)");
        }
    }

    private void toastAndSpeak(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        speak(msg);
    }

    private void speak(String msg) {
        if (appsRoot != null) appsRoot.announceForAccessibility(msg);
    }

    class AppsAdapter extends RecyclerView.Adapter<AppsAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(AppsActivity.this).inflate(R.layout.item_app_card, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int pos) {
            AppEntry e = filteredApps.get(pos);
            boolean sel = selectedPackages.contains(e.packageName);
            h.tvAppName.setText(e.label);
            String meta = FileUtils.formatSize(e.apkSize) + " • v" + e.versionName;
            h.tvAppMeta.setText(meta);
            h.ivAppIcon.setImageDrawable(e.icon);
            h.cbAppSelect.setChecked(sel);
            h.root.setBackgroundResource(sel ? R.drawable.bg_card_selected : R.drawable.bg_card);

            h.root.setContentDescription(e.label + ", " + FileUtils.formatSize(e.apkSize)
                    + ", version " + e.versionName + (sel ? ", Checked" : ", Not checked"));

            h.root.setOnClickListener(v -> {
                if (selectedPackages.contains(e.packageName)) selectedPackages.remove(e.packageName);
                else selectedPackages.add(e.packageName);
                notifyItemChanged(pos);
                syncSelectAllBox();
                updateTitle();
                speak(e.label + (selectedPackages.contains(e.packageName) ? " checked" : " unchecked"));
            });
        }

        @Override
        public int getItemCount() {
            return filteredApps.size();
        }

        class VH extends RecyclerView.ViewHolder {
            LinearLayout root;
            CheckBox cbAppSelect;
            ImageView ivAppIcon;
            TextView tvAppName, tvAppMeta;

            VH(@NonNull View itemView) {
                super(itemView);
                root = itemView.findViewById(R.id.appCardRoot);
                cbAppSelect = itemView.findViewById(R.id.cbAppSelect);
                ivAppIcon = itemView.findViewById(R.id.ivAppIcon);
                tvAppName = itemView.findViewById(R.id.tvAppName);
                tvAppMeta = itemView.findViewById(R.id.tvAppMeta);
            }
        }
    }
}

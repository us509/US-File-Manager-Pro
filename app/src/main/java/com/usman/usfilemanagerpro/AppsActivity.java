package com.usman.usfilemanagerpro;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.InstallSourceInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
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
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
        boolean isPlayStore;
        ApplicationInfo appInfo;
    }

    // In-memory RAM cache so reopening Apps is instantaneous (0.1s)
    private static List<AppEntry> cachedUserApps = null;
    private static List<AppEntry> cachedAllApps = null;
    private static final Map<String, Boolean> verifiedPlayStoreCache = new HashMap<>();

    private LinearLayout appsRoot;
    private TextView tvAppsTitle;
    private TextView tvAppsSummary;
    private Button btnAppsRefresh;
    private Button btnToggleSystemApps;
    private Button btnModeSingle, btnModeMultiple;
    private CheckBox cbAppsSelectAll;
    private EditText etAppsSearch;
    private RecyclerView rvApps;
    private TextView tvAppsStatus;
    private View appsBottomDivider;
    private LinearLayout bottomBarApps;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ExecutorService iconExecutor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final LruCache<String, Drawable> iconCache = new LruCache<>(80);

    private final List<AppEntry> loadedApps = new ArrayList<>();
    private final List<AppEntry> filteredApps = new ArrayList<>();
    private final Set<String> selectedPackages = new HashSet<>();
    private boolean showSystemApps = false;
    private boolean multipleMode = false;
    private boolean isLoading = true;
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
        tvAppsSummary = findViewById(R.id.tvAppsSummary);
        btnAppsRefresh = findViewById(R.id.btnAppsRefresh);
        btnToggleSystemApps = findViewById(R.id.btnToggleSystemApps);
        btnModeSingle = findViewById(R.id.btnModeSingle);
        btnModeMultiple = findViewById(R.id.btnModeMultiple);
        cbAppsSelectAll = findViewById(R.id.cbAppsSelectAll);
        etAppsSearch = findViewById(R.id.etAppsSearch);
        rvApps = findViewById(R.id.rvApps);
        tvAppsStatus = findViewById(R.id.tvAppsStatus);
        appsBottomDivider = findViewById(R.id.appsBottomDivider);
        bottomBarApps = findViewById(R.id.bottomBarApps);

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

        btnAppsRefresh.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Apps > Refresh");
            cachedUserApps = null;
            cachedAllApps = null;
            selectedPackages.clear();
            loadAppsFast(showSystemApps, true);
        });

        btnToggleSystemApps.setOnClickListener(v -> {
            showSystemApps = !showSystemApps;
            btnToggleSystemApps.setText(showSystemApps ? "All" : "User");
            DiagnosticLogger.logBtn("Apps > Filter " + (showSystemApps ? "All" : "User"));
            selectedPackages.clear();
            loadAppsFast(showSystemApps, false);
        });

        btnModeSingle.setOnClickListener(v -> setSelectionMode(false));
        btnModeMultiple.setOnClickListener(v -> setSelectionMode(true));

        cbAppsSelectAll.setOnCheckedChangeListener((btn, checked) -> {
            if (ignoreSelectAllEvent) return;
            selectedPackages.clear();
            if (checked) {
                for (AppEntry e : filteredApps) selectedPackages.add(e.packageName);
            }
            adapter.notifyDataSetChanged();
            updateSelectionUi();
            speak(checked ? "Selected all " + selectedPackages.size() + " apps" : "Selection cleared");
        });

        etAppsSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { applyFilter(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        btnShare.setOnClickListener(v -> shareSelectedApksInstant());
        btnBackup.setOnClickListener(v -> backupSelectedApks());
        btnCopyLink.setOnClickListener(v -> copyVerifiedPlayStoreLinks());
        btnClear.setOnClickListener(v -> {
            selectedPackages.clear();
            syncSelectAllBox();
            adapter.notifyDataSetChanged();
            updateSelectionUi();
            speak("Selection cleared");
        });

        setSelectionMode(false);
        DiagnosticLogger.logOk("Apps", "Opened Fast Installed Apps Manager");
        loadAppsFast(false, false);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
        iconExecutor.shutdownNow();
    }

    private void setSelectionMode(boolean multiple) {
        this.multipleMode = multiple;
        selectedPackages.clear();

        btnModeSingle.setBackgroundResource(multiple ? R.drawable.bg_bottom_btn : R.drawable.bg_pill_btn);
        btnModeSingle.setTextColor(ContextCompat.getColor(this,
                multiple ? R.color.text_primary : R.color.text_on_accent));
        btnModeMultiple.setBackgroundResource(multiple ? R.drawable.bg_pill_btn : R.drawable.bg_bottom_btn);
        btnModeMultiple.setTextColor(ContextCompat.getColor(this,
                multiple ? R.color.text_on_accent : R.color.text_primary));

        cbAppsSelectAll.setVisibility(multiple ? View.VISIBLE : View.GONE);
        syncSelectAllBox();
        adapter.notifyDataSetChanged();
        updateSelectionUi();

        DiagnosticLogger.logBtn("Apps > Mode " + (multiple ? "Multiple" : "Single"));
        if (!isLoading) {
            speak(multiple ? "Multiple selection mode" : "Single selection mode");
        }
    }

    private void loadAppsFast(boolean includeSystem, boolean forceReload) {
        List<AppEntry> hit = includeSystem ? cachedAllApps : cachedUserApps;
        if (!forceReload && hit != null) {
            isLoading = false;
            loadedApps.clear();
            loadedApps.addAll(hit);
            DiagnosticLogger.logOk("Apps", "Instant RAM cache load (" + loadedApps.size() + " apps)");
            applyFilter();
            return;
        }

        isLoading = true;
        tvAppsTitle.setText("Loading apps...");
        tvAppsSummary.setText("Loading installed apps...");
        tvAppsStatus.setVisibility(View.VISIBLE);
        tvAppsStatus.setText("Loading installed apps...");
        rvApps.setVisibility(View.GONE);
        bottomBarApps.setVisibility(View.GONE);
        appsBottomDivider.setVisibility(View.GONE);

        final long startMs = System.currentTimeMillis();

        executor.execute(() -> {
            PackageManager pm = getPackageManager();
            List<PackageInfo> packages = pm.getInstalledPackages(0);
            List<AppEntry> result = new ArrayList<>();

            for (PackageInfo pi : packages) {
                ApplicationInfo ai = pi.applicationInfo;
                if (ai == null || ai.sourceDir == null) continue;

                boolean isSys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                // Skip ~350+ system apps BEFORE reading labels/files when in User mode -> huge speedup!
                if (!includeSystem && isSys) continue;

                File apk = new File(ai.sourceDir);
                if (!apk.exists()) continue;

                AppEntry e = new AppEntry();
                CharSequence lbl = pm.getApplicationLabel(ai);
                e.label = (lbl != null) ? lbl.toString() : pi.packageName;
                e.packageName = pi.packageName;
                e.versionName = (pi.versionName != null) ? pi.versionName : "1.0";
                e.sourceApkPath = ai.sourceDir;
                e.apkSize = apk.length();
                e.isSystem = isSys;
                e.appInfo = ai;

                // Determine Play Store vs Local APK tag offline via PackageManager installer source
                Boolean cachedOnline = verifiedPlayStoreCache.get(pi.packageName);
                if (cachedOnline != null) {
                    e.isPlayStore = cachedOnline;
                } else {
                    e.isPlayStore = isInstalledFromPlayStore(pm, pi.packageName);
                }
                result.add(e);
            }

            Collections.sort(result, (a, b) -> a.label.compareToIgnoreCase(b.label));
            final long elapsed = System.currentTimeMillis() - startMs;

            if (includeSystem) {
                cachedAllApps = new ArrayList<>(result);
            } else {
                cachedUserApps = new ArrayList<>(result);
            }

            mainHandler.post(() -> {
                if (isFinishing()) return;
                isLoading = false;
                loadedApps.clear();
                loadedApps.addAll(result);
                rvApps.setVisibility(View.VISIBLE);
                DiagnosticLogger.logOk("Apps", "Loaded " + result.size()
                        + (includeSystem ? " all" : " user") + " apps in " + elapsed + " ms");
                applyFilter();
                speak(result.size() + " apps loaded");
            });
        });
    }

    @SuppressWarnings("deprecation")
    private boolean isInstalledFromPlayStore(PackageManager pm, String pkg) {
        try {
            String installer = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                InstallSourceInfo src = pm.getInstallSourceInfo(pkg);
                if (src != null) {
                    installer = src.getInstallingPackageName();
                    if (installer == null) installer = src.getInitiatingPackageName();
                }
            } else {
                installer = pm.getInstallerPackageName(pkg);
            }
            return "com.android.vending".equals(installer);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean verifyPackageOnPlayStoreLive(String pkg) {
        Boolean cached = verifiedPlayStoreCache.get(pkg);
        if (cached != null) return cached;

        HttpURLConnection conn = null;
        try {
            URL url = new URL("https://play.google.com/store/apps/details?id=" + pkg);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("HEAD");
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            int code = conn.getResponseCode();
            if (code == 405) {
                conn.disconnect();
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                code = conn.getResponseCode();
            }
            boolean exists = (code >= 200 && code < 300);
            verifiedPlayStoreCache.put(pkg, exists);
            return exists;
        } catch (Exception e) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private void applyFilter() {
        if (isLoading) return;
        String q = etAppsSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        filteredApps.clear();
        Set<String> visiblePkgs = new HashSet<>();

        for (AppEntry e : loadedApps) {
            if (!q.isEmpty() && !e.label.toLowerCase(Locale.ROOT).contains(q)
                    && !e.packageName.toLowerCase(Locale.ROOT).contains(q)) {
                continue;
            }
            filteredApps.add(e);
            visiblePkgs.add(e.packageName);
        }
        selectedPackages.retainAll(visiblePkgs);

        adapter.notifyDataSetChanged();
        tvAppsStatus.setVisibility(filteredApps.isEmpty() ? View.VISIBLE : View.GONE);
        rvApps.setVisibility(filteredApps.isEmpty() ? View.GONE : View.VISIBLE);
        if (filteredApps.isEmpty()) tvAppsStatus.setText("No apps found");

        syncSelectAllBox();
        updateSelectionUi();
    }

    private void updateSelectionUi() {
        if (isLoading) {
            tvAppsTitle.setText("Loading apps...");
            tvAppsSummary.setText("Loading installed apps...");
            bottomBarApps.setVisibility(View.GONE);
            appsBottomDivider.setVisibility(View.GONE);
            return;
        }

        int count = selectedPackages.size();
        if (count > 0) {
            tvAppsTitle.setText(count + " selected");
            bottomBarApps.setVisibility(View.VISIBLE);
            appsBottomDivider.setVisibility(View.VISIBLE);
        } else {
            tvAppsTitle.setText("Apps (" + filteredApps.size() + ")");
            bottomBarApps.setVisibility(View.GONE);
            appsBottomDivider.setVisibility(View.GONE);
        }

        long totalBytes = 0L;
        for (AppEntry e : filteredApps) totalBytes += e.apkSize;
        String modeTag = multipleMode ? "Multiple mode" : "Single mode";
        tvAppsSummary.setText(filteredApps.size() + " apps • " + FileUtils.formatSize(totalBytes) + " • " + modeTag);
    }

    private void syncSelectAllBox() {
        ignoreSelectAllEvent = true;
        boolean all = multipleMode && !filteredApps.isEmpty();
        if (all) {
            for (AppEntry e : filteredApps) {
                if (!selectedPackages.contains(e.packageName)) {
                    all = false;
                    break;
                }
            }
        }
        cbAppsSelectAll.setChecked(all);
        ignoreSelectAllEvent = false;
    }

    private List<AppEntry> getSelectedEntries() {
        List<AppEntry> list = new ArrayList<>();
        for (AppEntry e : filteredApps) {
            if (selectedPackages.contains(e.packageName)) list.add(e);
        }
        return list;
    }

    private void shareSelectedApksInstant() {
        List<AppEntry> selected = getSelectedEntries();
        if (selected.isEmpty()) {
            toastAndSpeak("Select at least one app first");
            return;
        }
        DiagnosticLogger.logBtn("Apps > Instant Share APK (" + selected.size() + ")");
        long startMs = System.currentTimeMillis();

        ArrayList<Uri> uris = new ArrayList<>();
        for (AppEntry e : selected) {
            try {
                File apkFile = new File(e.sourceApkPath);
                if (!apkFile.exists() || !apkFile.canRead()) continue;
                String cleanName = e.label.replaceAll("[^a-zA-Z0-9._ -]", "_").trim();
                if (cleanName.isEmpty()) cleanName = "App";
                String displayName = cleanName + "_v" + e.versionName + ".apk";
                Uri instantUri = ApkShareProvider.registerApkForInstantShare(this, apkFile, displayName);
                uris.add(instantUri);
            } catch (Exception ex) {
                DiagnosticLogger.logError("Apps InstantShare", e.label + " -> " + ex.getMessage());
            }
        }

        if (uris.isEmpty()) {
            toastAndSpeak("Could not prepare APK for sharing");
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
            intent.setType("application/vnd.android.package-archive");
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        try {
            long elapsed = System.currentTimeMillis() - startMs;
            DiagnosticLogger.logOk("Apps InstantShare",
                    "Ready in " + elapsed + " ms (" + uris.size() + " APK, zero-copy)");
            startActivity(Intent.createChooser(intent, "Share APK"));
        } catch (Exception ex) {
            DiagnosticLogger.logError("Apps InstantShare", ex.getMessage());
            toastAndSpeak("Could not open share menu");
        }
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
                    String safeName = e.label.replaceAll("[^a-zA-Z0-9._ -]", "_").trim() + "_v" + e.versionName + ".apk";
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

    private void copyVerifiedPlayStoreLinks() {
        final List<AppEntry> selected = getSelectedEntries();
        if (selected.isEmpty()) {
            toastAndSpeak("Select at least one app to copy link");
            return;
        }
        DiagnosticLogger.logBtn("Apps > Copy Play Store Link (" + selected.size() + ")");

        boolean needsLiveCheck = false;
        for (AppEntry e : selected) {
            if (!e.isPlayStore) {
                needsLiveCheck = true;
                break;
            }
        }
        if (needsLiveCheck) {
            speak("Checking Play Store link");
        }

        executor.execute(() -> {
            StringBuilder links = new StringBuilder();
            int validCount = 0;
            int skippedCount = 0;
            boolean tagUpdated = false;
            String singleValidName = "";
            String singleSkippedName = "";

            for (AppEntry e : selected) {
                boolean onPlayStore = e.isPlayStore;
                if (!onPlayStore) {
                    onPlayStore = verifyPackageOnPlayStoreLive(e.packageName);
                    if (onPlayStore) {
                        e.isPlayStore = true;
                        tagUpdated = true;
                    }
                }

                if (onPlayStore) {
                    if (links.length() > 0) links.append("\n");
                    if (selected.size() == 1) {
                        links.append("https://play.google.com/store/apps/details?id=").append(e.packageName);
                    } else {
                        links.append(e.label).append(": https://play.google.com/store/apps/details?id=").append(e.packageName);
                    }
                    validCount++;
                    singleValidName = e.label;
                } else {
                    skippedCount++;
                    singleSkippedName = e.label;
                }
            }

            final int fValid = validCount;
            final int fSkipped = skippedCount;
            final boolean fTagUpdated = tagUpdated;
            final String fLinks = links.toString();
            final String fSingleValid = singleValidName;
            final String fSingleSkipped = singleSkippedName;

            mainHandler.post(() -> {
                if (fTagUpdated) adapter.notifyDataSetChanged();

                if (fValid == 0) {
                    String msg = (selected.size() == 1)
                            ? ("No Play Store link available for " + fSingleSkipped + ". This is a local app.")
                            : "No Play Store link available for the selected local apps.";
                    DiagnosticLogger.logOk("Apps Copy Link", "Skipped " + fSkipped + " non-Play Store app(s)");
                    toastAndSpeak(msg);
                    return;
                }

                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("Play Store Link", fLinks));
                }

                String msg;
                if (fSkipped == 0) {
                    msg = (fValid == 1)
                            ? ("Play Store link copied for " + fSingleValid)
                            : ("Copied " + fValid + " Play Store links");
                } else {
                    msg = "Copied " + fValid + " Play Store " + (fValid == 1 ? "link. " : "links. ")
                            + fSkipped + " local " + (fSkipped == 1 ? "app has" : "apps have") + " no Play Store link.";
                }
                DiagnosticLogger.logOk("Apps Copy Link", msg);
                toastAndSpeak(msg);
            });
        });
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
            String sourceTag = e.isPlayStore ? "Play Store" : "Local APK";

            h.tvAppName.setText(e.label);
            String meta = FileUtils.formatSize(e.apkSize) + " • v" + e.versionName + " • " + sourceTag;
            h.tvAppMeta.setText(meta);
            h.cbAppSelect.setChecked(sel);
            h.root.setBackgroundResource(sel ? R.drawable.bg_card_selected : R.drawable.bg_card);

            h.ivAppIcon.setTag(e.packageName);
            Drawable cached = iconCache.get(e.packageName);
            if (cached != null) {
                h.ivAppIcon.setImageDrawable(cached);
            } else {
                h.ivAppIcon.setImageResource(R.drawable.ic_app_logo);
                iconExecutor.execute(() -> {
                    try {
                        Drawable icon = getPackageManager().getApplicationIcon(e.appInfo);
                        iconCache.put(e.packageName, icon);
                        mainHandler.post(() -> {
                            if (e.packageName.equals(h.ivAppIcon.getTag())) {
                                h.ivAppIcon.setImageDrawable(icon);
                            }
                        });
                    } catch (Exception ignored) {
                    }
                });
            }

            h.root.setContentDescription(e.label + ", " + sourceTag + ", "
                    + FileUtils.formatSize(e.apkSize) + ", version " + e.versionName
                    + (sel ? ", Selected" : ", Not selected"));

            h.root.setOnClickListener(v -> {
                if (multipleMode) {
                    if (selectedPackages.contains(e.packageName)) {
                        selectedPackages.remove(e.packageName);
                    } else {
                        selectedPackages.add(e.packageName);
                    }
                    notifyItemChanged(pos);
                } else {
                    boolean wasSelected = selectedPackages.contains(e.packageName);
                    selectedPackages.clear();
                    if (!wasSelected) {
                        selectedPackages.add(e.packageName);
                    }
                    notifyDataSetChanged();
                }
                syncSelectAllBox();
                updateSelectionUi();
                speak(e.label + ", " + sourceTag
                        + (selectedPackages.contains(e.packageName) ? ", selected" : ", unselected"));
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

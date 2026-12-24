package com.usman.usfilemanagerpro;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class MainActivity extends AppCompatActivity implements FileAdapter.OnFileClickListener {

    private static final int REQ_LEGACY_STORAGE = 1001;

    private enum ScreenMode {
        HOME, FOLDER, CATEGORY, MANAGE_STORAGE, RECYCLE_BIN
    }

    private enum DestAction {
        NONE, MOVE, COPY, EXTRACT
    }

    // Header Views
    private LinearLayout rootLayout;
    private RelativeLayout normalHeaderBar;
    private ImageButton btnHeaderBack, btnHeaderSearch, btnHeaderMore;
    private TextView tvHeaderTitle;

    private LinearLayout selectionHeaderBar;
    private CheckBox cbSelectAll;
    private TextView tvSelectedCount;
    private Button btnSelCloseTop;

    // Banners & Sub-bars
    private LinearLayout permissionBanner;
    private Button btnGrantPermission;
    private LinearLayout destinationTopBar;
    private TextView tvDestinationHint;
    private LinearLayout storageChipsContainer;
    private LinearLayout searchBarContainer;
    private EditText etSearch;
    private Button btnSearchRun, btnSearchClose;
    private TextView tvSubPath;

    // Main Views
    private ScrollView homeDashboardContainer;
    private LinearLayout sectionCategories, sectionUtilities;
    private View catDownloads, catDocs, catImages, catAudio, catVideos, catInstallFiles, catApps, cardRecentFiles;
    private LinearLayout storageCardsContainer;
    private View cardManageStorage, cardRecycleBin;
    private TextView tvRecycleBinSummary;

    private RecyclerView rvFiles;
    private ScrollView manageStorageContainer;
    private LinearLayout manageStorageItems;
    private TextView tvEmptyState;

    // Bottom Bars
    private View bottomDivider;
    private LinearLayout bottomBarSelection;
    private Button btnSelMove, btnSelCopy, btnSelShare, btnSelDelete, btnSelMore;

    private LinearLayout bottomBarDestination;
    private Button btnDestCancel, btnDestNewFolder, btnDestConfirm;

    private LinearLayout bottomBarRecycleBin;
    private Button btnBinRestore, btnBinDeletePerm, btnBinEmpty;

    // State
    private FileAdapter adapter;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private ScreenMode screenMode = ScreenMode.HOME;
    private File currentDir = null;
    private String currentCategory = null;
    private String currentCategoryTitle = null;
    private boolean isSearchActive = false;
    private boolean ignoreSelectAllCheck = false;

    private DestAction destAction = DestAction.NONE;
    private final List<File> pendingFiles = new ArrayList<>();
    private File pendingExtractZip = null;
    private AtomicBoolean activeTaskCancel = new AtomicBoolean(false);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        boolean darkMode = AppPrefs.isDarkMode(this);
        AppCompatDelegate.setDefaultNightMode(
                darkMode ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);

        super.onCreate(savedInstanceState);
        DiagnosticLogger.installCrashHandler(getApplicationContext());
        setContentView(R.layout.activity_main);

        bindViews();
        applyEdgeToEdgeInsets();
        setupRecyclerView();
        setupListeners();
        setupBackNavigation();

        DiagnosticLogger.logOk("App Startup", "US File Manager Pro v2.0 initialized");
        refreshPermissionBanner();
        showHomeScreen();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissionBanner();
        if (screenMode == ScreenMode.HOME) {
            refreshHomeCards();
        } else if (screenMode == ScreenMode.FOLDER && currentDir != null && !isSearchActive) {
            loadDirectory(currentDir, false);
        } else if (screenMode == ScreenMode.RECYCLE_BIN) {
            loadRecycleBin();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        activeTaskCancel.set(true);
        executor.shutdownNow();
    }

    private void bindViews() {
        rootLayout = findViewById(R.id.rootLayout);
        normalHeaderBar = findViewById(R.id.normalHeaderBar);
        btnHeaderBack = findViewById(R.id.btnHeaderBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        btnHeaderSearch = findViewById(R.id.btnHeaderSearch);
        btnHeaderMore = findViewById(R.id.btnHeaderMore);

        selectionHeaderBar = findViewById(R.id.selectionHeaderBar);
        cbSelectAll = findViewById(R.id.cbSelectAll);
        tvSelectedCount = findViewById(R.id.tvSelectedCount);
        btnSelCloseTop = findViewById(R.id.btnSelCloseTop);

        permissionBanner = findViewById(R.id.permissionBanner);
        btnGrantPermission = findViewById(R.id.btnGrantPermission);

        destinationTopBar = findViewById(R.id.destinationTopBar);
        tvDestinationHint = findViewById(R.id.tvDestinationHint);
        storageChipsContainer = findViewById(R.id.storageChipsContainer);

        searchBarContainer = findViewById(R.id.searchBarContainer);
        etSearch = findViewById(R.id.etSearch);
        btnSearchRun = findViewById(R.id.btnSearchRun);
        btnSearchClose = findViewById(R.id.btnSearchClose);
        tvSubPath = findViewById(R.id.tvSubPath);

        homeDashboardContainer = findViewById(R.id.homeDashboardContainer);
        sectionCategories = findViewById(R.id.sectionCategories);
        sectionUtilities = findViewById(R.id.sectionUtilities);
        catDownloads = findViewById(R.id.catDownloads);
        catDocs = findViewById(R.id.catDocs);
        catImages = findViewById(R.id.catImages);
        catAudio = findViewById(R.id.catAudio);
        catVideos = findViewById(R.id.catVideos);
        catInstallFiles = findViewById(R.id.catInstallFiles);
        catApps = findViewById(R.id.catApps);
        cardRecentFiles = findViewById(R.id.cardRecentFiles);
        storageCardsContainer = findViewById(R.id.storageCardsContainer);
        cardManageStorage = findViewById(R.id.cardManageStorage);
        cardRecycleBin = findViewById(R.id.cardRecycleBin);
        tvRecycleBinSummary = findViewById(R.id.tvRecycleBinSummary);

        rvFiles = findViewById(R.id.rvFiles);
        manageStorageContainer = findViewById(R.id.manageStorageContainer);
        manageStorageItems = findViewById(R.id.manageStorageItems);
        tvEmptyState = findViewById(R.id.tvEmptyState);

        bottomDivider = findViewById(R.id.bottomDivider);
        bottomBarSelection = findViewById(R.id.bottomBarSelection);
        btnSelMove = findViewById(R.id.btnSelMove);
        btnSelCopy = findViewById(R.id.btnSelCopy);
        btnSelShare = findViewById(R.id.btnSelShare);
        btnSelDelete = findViewById(R.id.btnSelDelete);
        btnSelMore = findViewById(R.id.btnSelMore);

        bottomBarDestination = findViewById(R.id.bottomBarDestination);
        btnDestCancel = findViewById(R.id.btnDestCancel);
        btnDestNewFolder = findViewById(R.id.btnDestNewFolder);
        btnDestConfirm = findViewById(R.id.btnDestConfirm);

        bottomBarRecycleBin = findViewById(R.id.bottomBarRecycleBin);
        btnBinRestore = findViewById(R.id.btnBinRestore);
        btnBinDeletePerm = findViewById(R.id.btnBinDeletePerm);
        btnBinEmpty = findViewById(R.id.btnBinEmpty);
    }

    private void applyEdgeToEdgeInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(rootLayout, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void setupRecyclerView() {
        adapter = new FileAdapter(this, this);
        rvFiles.setLayoutManager(new LinearLayoutManager(this));
        rvFiles.setAdapter(adapter);
    }

    private void setupListeners() {
        btnGrantPermission.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Allow Permission");
            requestStoragePermission();
        });

        btnHeaderBack.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Header > Back");
            handleStepBack();
        });

        btnHeaderSearch.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Header > Search");
            if (searchBarContainer.getVisibility() == View.VISIBLE) {
                closeSearch(true);
            } else {
                searchBarContainer.setVisibility(View.VISIBLE);
                etSearch.requestFocus();
                announce("Search bar opened");
            }
        });

        btnHeaderMore.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Header > More (" + screenMode + ")");
            showTopMoreMenu();
        });

        btnSearchRun.setOnClickListener(v -> runSearch());
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                runSearch();
                return true;
            }
            return false;
        });
        btnSearchClose.setOnClickListener(v -> closeSearch(true));

        // Selection Top Header
        cbSelectAll.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (ignoreSelectAllCheck) return;
            adapter.selectAll(isChecked);
            DiagnosticLogger.logBtn("Select All: " + isChecked);
            updateBars();
            announce(isChecked ? "All " + adapter.getSelectedCount() + " items selected" : "All items unselected");
        });

        btnSelCloseTop.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Selection > Close");
            adapter.clearSelection();
            updateBars();
            announce("Selection cancelled");
        });

        // Home Categories & Utilities
        catDownloads.setOnClickListener(v -> openCategory(FileUtils.CAT_DOWNLOADS, "Downloads"));
        catDocs.setOnClickListener(v -> openCategory(FileUtils.CAT_DOCS, "Docs"));
        catImages.setOnClickListener(v -> openCategory(FileUtils.CAT_IMAGES, "Images"));
        catAudio.setOnClickListener(v -> openCategory(FileUtils.CAT_AUDIO, "Audio"));
        catVideos.setOnClickListener(v -> openCategory(FileUtils.CAT_VIDEOS, "Videos"));
        catInstallFiles.setOnClickListener(v -> openCategory(FileUtils.CAT_INSTALL, "Install files"));
        cardRecentFiles.setOnClickListener(v -> openCategory(FileUtils.CAT_RECENT, "Recent files"));

        catApps.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Home > Apps");
            startActivity(new Intent(this, AppsActivity.class));
        });

        cardManageStorage.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Home > Manage storage");
            openManageStorage();
        });

        cardRecycleBin.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Home > Recycle bin");
            openRecycleBin();
        });

        // Selection Bottom Bar (Move | Copy | Share | Delete | More)
        btnSelMove.setOnClickListener(v -> startDestinationPicker(DestAction.MOVE));
        btnSelCopy.setOnClickListener(v -> startDestinationPicker(DestAction.COPY));
        btnSelShare.setOnClickListener(v -> shareSelectedFiles());
        btnSelDelete.setOnClickListener(v -> confirmDeleteSelected());
        btnSelMore.setOnClickListener(v -> showSelectionBottomMoreMenu());

        // Destination Bottom Bar
        btnDestCancel.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Destination > Cancel");
            cancelDestinationMode();
            announce("Cancelled");
        });
        btnDestNewFolder.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Destination > New folder");
            showCreateFolderDialog();
        });
        btnDestConfirm.setOnClickListener(v -> executeDestinationConfirm());

        // Recycle Bin Bottom Bar
        btnBinRestore.setOnClickListener(v -> restoreSelectedFromBin());
        btnBinDeletePerm.setOnClickListener(v -> deleteSelectedPermanentlyFromBin());
        btnBinEmpty.setOnClickListener(v -> confirmEmptyRecycleBin());
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleStepBack();
            }
        });
    }

    private void handleStepBack() {
        if (adapter.isSelectionMode()) {
            adapter.clearSelection();
            updateBars();
            announce("Selection cleared");
            return;
        }
        if (searchBarContainer.getVisibility() == View.VISIBLE || isSearchActive) {
            closeSearch(true);
            return;
        }
        if (screenMode == ScreenMode.FOLDER && currentDir != null) {
            List<File> storages = FileUtils.getAvailableStorages(this);
            for (File root : storages) {
                if (currentDir.getAbsolutePath().equals(root.getAbsolutePath())) {
                    if (destAction != DestAction.NONE) {
                        cancelDestinationMode();
                    }
                    showHomeScreen();
                    return;
                }
            }
            File parent = currentDir.getParentFile();
            if (parent != null && parent.canRead()) {
                loadDirectory(parent, true);
            } else {
                showHomeScreen();
            }
            return;
        }
        if (screenMode != ScreenMode.HOME) {
            if (destAction != DestAction.NONE) {
                cancelDestinationMode();
            }
            showHomeScreen();
            return;
        }
        finish();
    }

    // ==========================================
    // PERMISSIONS
    // ==========================================

    private boolean hasStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void refreshPermissionBanner() {
        permissionBanner.setVisibility(hasStoragePermission() ? View.GONE : View.VISIBLE);
    }

    private void requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQ_LEGACY_STORAGE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LEGACY_STORAGE) {
            refreshPermissionBanner();
            refreshHomeCards();
        }
    }

    // ==========================================
    // HOME SCREEN (Samsung My Files Style)
    // ==========================================

    private void showHomeScreen() {
        activeTaskCancel.set(true);
        screenMode = ScreenMode.HOME;
        currentDir = null;
        currentCategory = null;
        isSearchActive = false;
        adapter.clearSelection();

        tvHeaderTitle.setText(R.string.app_name);
        btnHeaderBack.setVisibility(View.GONE);
        tvSubPath.setVisibility(View.GONE);
        homeDashboardContainer.setVisibility(View.VISIBLE);
        rvFiles.setVisibility(View.GONE);
        manageStorageContainer.setVisibility(View.GONE);
        tvEmptyState.setVisibility(View.GONE);

        refreshHomeCards();
        updateBars();
    }

    private void refreshHomeCards() {
        catDownloads.setVisibility(AppPrefs.isHomeItemVisible(this, AppPrefs.KEY_HOME_DOWNLOADS) ? View.VISIBLE : View.GONE);
        catDocs.setVisibility(AppPrefs.isHomeItemVisible(this, AppPrefs.KEY_HOME_DOCS) ? View.VISIBLE : View.GONE);
        catImages.setVisibility(AppPrefs.isHomeItemVisible(this, AppPrefs.KEY_HOME_IMAGES) ? View.VISIBLE : View.GONE);
        catAudio.setVisibility(AppPrefs.isHomeItemVisible(this, AppPrefs.KEY_HOME_AUDIO) ? View.VISIBLE : View.GONE);
        catVideos.setVisibility(AppPrefs.isHomeItemVisible(this, AppPrefs.KEY_HOME_VIDEOS) ? View.VISIBLE : View.GONE);
        catInstallFiles.setVisibility(AppPrefs.isHomeItemVisible(this, AppPrefs.KEY_HOME_INSTALL) ? View.VISIBLE : View.GONE);
        catApps.setVisibility(AppPrefs.isHomeItemVisible(this, AppPrefs.KEY_HOME_APPS) ? View.VISIBLE : View.GONE);
        cardRecentFiles.setVisibility(AppPrefs.isHomeItemVisible(this, AppPrefs.KEY_HOME_RECENT) ? View.VISIBLE : View.GONE);
        sectionUtilities.setVisibility(AppPrefs.isHomeItemVisible(this, AppPrefs.KEY_HOME_UTILITIES) ? View.VISIBLE : View.GONE);

        // Recycle Bin summary
        String binSummary = RecycleBinManager.getSummaryText(this);
        tvRecycleBinSummary.setText(binSummary);
        cardRecycleBin.setContentDescription("Recycle bin, " + binSummary);

        // Storage cards
        storageCardsContainer.removeAllViews();
        List<File> storages = FileUtils.getAvailableStorages(this);
        LayoutInflater inflater = LayoutInflater.from(this);

        for (int i = 0; i < storages.size(); i++) {
            File root = storages.get(i);
            View card = inflater.inflate(R.layout.item_storage_card, storageCardsContainer, false);
            TextView tvTitle = card.findViewById(R.id.tvStorageTitle);
            TextView tvPercent = card.findViewById(R.id.tvStoragePercent);
            ProgressBar bar = card.findViewById(R.id.progressStorage);
            TextView tvStats = card.findViewById(R.id.tvStorageStats);

            String label = (i == 0) ? "Internal storage" : "SD card / USB " + i;
            long total = root.getTotalSpace();
            long free = root.getUsableSpace();
            long used = Math.max(0, total - free);
            int percent = (total > 0) ? (int) ((used * 100L) / total) : 0;

            String pctText = percent + "% used";
            String statsText = FileUtils.formatSize(used) + " used in " + FileUtils.formatSize(total);

            tvTitle.setText(label);
            tvPercent.setText(pctText);
            bar.setProgress(percent);
            tvStats.setText(statsText);
            card.setContentDescription(label + ", " + pctText + ", " + statsText);

            card.setOnClickListener(v -> {
                DiagnosticLogger.logBtn("Home > " + label);
                if (!hasStoragePermission()) {
                    toastAndSpeak("Please allow All Files Access permission first");
                    requestStoragePermission();
                    return;
                }
                loadDirectory(root, true);
            });
            storageCardsContainer.addView(card);
        }
    }

    // ==========================================
    // FOLDER & CATEGORY LOADING
    // ==========================================

    private void loadDirectory(File dir, boolean announceOpen) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) {
            DiagnosticLogger.logError("Browse", "Invalid directory");
            showHomeScreen();
            return;
        }
        screenMode = ScreenMode.FOLDER;
        currentDir = dir;
        currentCategory = null;
        isSearchActive = false;

        String internalPath = Environment.getExternalStorageDirectory().getAbsolutePath();
        boolean isInternalRoot = dir.getAbsolutePath().equals(internalPath);
        String title = isInternalRoot ? "Internal storage" : dir.getName();
        String subPath = isInternalRoot ? "Internal storage" : dir.getAbsolutePath().replace(internalPath, "Internal storage");

        tvHeaderTitle.setText(title);
        btnHeaderBack.setVisibility(View.VISIBLE);
        tvSubPath.setText(subPath);
        tvSubPath.setVisibility(View.VISIBLE);

        homeDashboardContainer.setVisibility(View.GONE);
        manageStorageContainer.setVisibility(View.GONE);
        rvFiles.setVisibility(View.VISIBLE);
        tvEmptyState.setVisibility(View.GONE);

        updateBars();

        final boolean showHidden = AppPrefs.isShowHidden(this);
        executor.execute(() -> {
            File[] raw = dir.listFiles();
            List<FileItem> list = new ArrayList<>();
            if (raw != null) {
                for (File f : raw) {
                    if (!showHidden && f.getName().startsWith(".")) continue;
                    list.add(new FileItem(f));
                }
            }
            sortFileItems(list);
            mainHandler.post(() -> {
                adapter.setItems(list);
                tvEmptyState.setText("This folder is empty");
                tvEmptyState.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                rvFiles.setVisibility(list.isEmpty() ? View.GONE : View.VISIBLE);
                DiagnosticLogger.logOk("Folder", "Loaded " + title + " (" + list.size() + " items)");
                if (announceOpen) announce(title + ", " + list.size() + " items");
            });
        });
    }

    private void openCategory(String category, String title) {
        DiagnosticLogger.logBtn("Category > " + title);
        if (!hasStoragePermission()) {
            toastAndSpeak("Please allow All Files Access permission first");
            requestStoragePermission();
            return;
        }
        activeTaskCancel.set(true);
        activeTaskCancel = new AtomicBoolean(false);
        final AtomicBoolean cancelFlag = activeTaskCancel;

        screenMode = ScreenMode.CATEGORY;
        currentCategory = category;
        currentCategoryTitle = title;
        currentDir = FileUtils.CAT_DOWNLOADS.equals(category)
                ? Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                : null;
        isSearchActive = false;

        tvHeaderTitle.setText(title);
        btnHeaderBack.setVisibility(View.VISIBLE);
        tvSubPath.setText("Category: " + title);
        tvSubPath.setVisibility(View.VISIBLE);

        homeDashboardContainer.setVisibility(View.GONE);
        manageStorageContainer.setVisibility(View.GONE);
        rvFiles.setVisibility(View.GONE);
        tvEmptyState.setVisibility(View.VISIBLE);
        tvEmptyState.setText("Loading " + title + "...");
        updateBars();

        final boolean showHidden = AppPrefs.isShowHidden(this);
        executor.execute(() -> {
            List<FileItem> list = FileUtils.scanCategory(this, category, showHidden, cancelFlag);
            if (cancelFlag.get()) return;
            if (!FileUtils.CAT_RECENT.equals(category) && !FileUtils.CAT_LARGE.equals(category)) {
                sortFileItems(list);
            }
            mainHandler.post(() -> {
                adapter.setItems(list);
                tvEmptyState.setText("No files in " + title);
                tvEmptyState.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                rvFiles.setVisibility(list.isEmpty() ? View.GONE : View.VISIBLE);
                DiagnosticLogger.logOk("Category", title + " loaded (" + list.size() + " items)");
                announce(title + ", " + list.size() + " items");
            });
        });
    }

    private void openManageStorage() {
        if (!hasStoragePermission()) {
            toastAndSpeak("Please allow All Files Access permission first");
            requestStoragePermission();
            return;
        }
        activeTaskCancel.set(true);
        activeTaskCancel = new AtomicBoolean(false);
        final AtomicBoolean cancelFlag = activeTaskCancel;

        screenMode = ScreenMode.MANAGE_STORAGE;
        currentDir = null;
        currentCategory = null;

        tvHeaderTitle.setText("Manage storage");
        btnHeaderBack.setVisibility(View.VISIBLE);
        tvSubPath.setText("Analyzing internal storage...");
        tvSubPath.setVisibility(View.VISIBLE);

        homeDashboardContainer.setVisibility(View.GONE);
        rvFiles.setVisibility(View.GONE);
        manageStorageContainer.setVisibility(View.VISIBLE);
        tvEmptyState.setVisibility(View.GONE);
        manageStorageItems.removeAllViews();
        updateBars();

        executor.execute(() -> {
            FileUtils.StorageAnalysis stats = FileUtils.analyzeStorage(this, cancelFlag);
            if (cancelFlag.get()) return;
            mainHandler.post(() -> {
                File root = Environment.getExternalStorageDirectory();
                long total = root.getTotalSpace();
                long free = root.getUsableSpace();
                long used = Math.max(0, total - free);
                tvSubPath.setText(FileUtils.formatSize(used) + " used • " + FileUtils.formatSize(free) + " free");

                manageStorageItems.removeAllViews();
                addAnalyzerRow("Videos", stats.videosCount + " files", FileUtils.formatSize(stats.videosBytes),
                        () -> openCategory(FileUtils.CAT_VIDEOS, "Videos"));
                addAnalyzerRow("Images", stats.imagesCount + " files", FileUtils.formatSize(stats.imagesBytes),
                        () -> openCategory(FileUtils.CAT_IMAGES, "Images"));
                addAnalyzerRow("Audio", stats.audioCount + " files", FileUtils.formatSize(stats.audioBytes),
                        () -> openCategory(FileUtils.CAT_AUDIO, "Audio"));
                addAnalyzerRow("Docs", stats.docsCount + " files", FileUtils.formatSize(stats.docsBytes),
                        () -> openCategory(FileUtils.CAT_DOCS, "Docs"));
                addAnalyzerRow("Install files (APK)", stats.apkCount + " files", FileUtils.formatSize(stats.apkBytes),
                        () -> openCategory(FileUtils.CAT_INSTALL, "Install files"));
                addAnalyzerRow("Large files (10 MB+)", stats.largeCount + " files", FileUtils.formatSize(stats.largeBytes),
                        () -> openCategory(FileUtils.CAT_LARGE, "Large files"));
                addAnalyzerRow("Empty folders", stats.emptyFoldersCount + " folders", "Tap to clean",
                        () -> openCategory(FileUtils.CAT_EMPTY, "Empty folders"));

                DiagnosticLogger.logOk("Manage Storage", "Storage analysis completed");
                announce("Storage analysis complete");
            });
        });
    }

    private void addAnalyzerRow(String title, String countText, String sizeText, Runnable onClick) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setClickable(true);
        card.setFocusable(true);
        int p = (int) (14 * getResources().getDisplayMetrics().density);
        card.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = (int) (8 * getResources().getDisplayMetrics().density);
        card.setLayoutParams(lp);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvT = new TextView(this);
        tvT.setText(title);
        tvT.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        tvT.setTextSize(15f);
        tvT.setTypeface(null, android.graphics.Typeface.BOLD);

        TextView tvSub = new TextView(this);
        tvSub.setText(countText);
        tvSub.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        tvSub.setTextSize(12f);

        left.addView(tvT);
        left.addView(tvSub);

        TextView tvR = new TextView(this);
        tvR.setText(sizeText);
        tvR.setTextColor(ContextCompat.getColor(this, R.color.accent_primary));
        tvR.setTextSize(14f);
        tvR.setTypeface(null, android.graphics.Typeface.BOLD);
        tvR.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        card.addView(left);
        card.addView(tvR);
        card.setContentDescription(title + ", " + countText + ", " + sizeText);
        card.setOnClickListener(v -> onClick.run());
        manageStorageItems.addView(card);
    }

    // ==========================================
    // RECYCLE BIN
    // ==========================================

    private void openRecycleBin() {
        screenMode = ScreenMode.RECYCLE_BIN;
        currentDir = null;
        currentCategory = null;
        adapter.clearSelection();

        tvHeaderTitle.setText("Recycle bin");
        btnHeaderBack.setVisibility(View.VISIBLE);
        tvSubPath.setText("Deleted items can be restored anytime");
        tvSubPath.setVisibility(View.VISIBLE);

        homeDashboardContainer.setVisibility(View.GONE);
        manageStorageContainer.setVisibility(View.GONE);
        rvFiles.setVisibility(View.VISIBLE);
        tvEmptyState.setVisibility(View.GONE);
        loadRecycleBin();
    }

    private void loadRecycleBin() {
        executor.execute(() -> {
            List<FileItem> items = RecycleBinManager.getTrashFileItems(this);
            mainHandler.post(() -> {
                adapter.setItems(items);
                tvEmptyState.setText("Recycle bin is empty");
                tvEmptyState.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
                rvFiles.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
                updateBars();
                DiagnosticLogger.logOk("RecycleBin", "Loaded " + items.size() + " trashed item(s)");
            });
        });
    }

    private void restoreSelectedFromBin() {
        List<FileItem> selected = adapter.getSelectedItems();
        if (selected.isEmpty()) {
            toastAndSpeak("Select items to restore");
            return;
        }
        DiagnosticLogger.logBtn("RecycleBin > Restore (" + selected.size() + ")");
        executor.execute(() -> {
            int ok = 0;
            for (FileItem item : selected) {
                if (item.trashId != null && RecycleBinManager.restoreById(this, item.trashId)) ok++;
            }
            final int restored = ok;
            mainHandler.post(() -> {
                adapter.clearSelection();
                toastAndSpeak(restored + " item(s) restored");
                loadRecycleBin();
            });
        });
    }

    private void deleteSelectedPermanentlyFromBin() {
        List<FileItem> selected = adapter.getSelectedItems();
        if (selected.isEmpty()) {
            toastAndSpeak("Select items to delete permanently");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Delete permanently?")
                .setMessage("Permanently remove " + selected.size() + " selected item(s)? This cannot be undone.")
                .setPositiveButton("Delete", (d, w) -> executor.execute(() -> {
                    int ok = 0;
                    for (FileItem item : selected) {
                        if (item.trashId != null && RecycleBinManager.deletePermanentlyById(this, item.trashId)) ok++;
                    }
                    final int removed = ok;
                    mainHandler.post(() -> {
                        adapter.clearSelection();
                        DiagnosticLogger.logOk("RecycleBin", "Permanently deleted " + removed + " item(s)");
                        toastAndSpeak(removed + " item(s) deleted permanently");
                        loadRecycleBin();
                    });
                }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmEmptyRecycleBin() {
        new AlertDialog.Builder(this)
                .setTitle("Empty Recycle bin?")
                .setMessage("Permanently delete all items in Recycle bin?")
                .setPositiveButton("Empty", (d, w) -> executor.execute(() -> {
                    int count = RecycleBinManager.emptyBin(this);
                    mainHandler.post(() -> {
                        adapter.clearSelection();
                        DiagnosticLogger.logOk("RecycleBin", "Emptied " + count + " item(s)");
                        toastAndSpeak("Recycle bin emptied");
                        loadRecycleBin();
                    });
                }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==========================================
    // ITEM CLICKS & LONG PRESS
    // ==========================================

    @Override
    public void onItemClick(FileItem item) {
        if (adapter.isSelectionMode()) {
            adapter.toggleSelection(item);
            updateBars();
            announce(item.name + ", " + adapter.getSelectedCount() + " selected");
            return;
        }

        if (screenMode == ScreenMode.RECYCLE_BIN) {
            new AlertDialog.Builder(this)
                    .setTitle(item.name)
                    .setItems(new String[]{"Restore to original folder", "Delete permanently"}, (d, which) -> {
                        if (which == 0) {
                            boolean ok = RecycleBinManager.restoreById(this, item.trashId);
                            toastAndSpeak(ok ? "Restored " + item.name : "Restore failed");
                            loadRecycleBin();
                        } else {
                            boolean ok = RecycleBinManager.deletePermanentlyById(this, item.trashId);
                            toastAndSpeak(ok ? "Deleted permanently" : "Delete failed");
                            loadRecycleBin();
                        }
                    })
                    .show();
            return;
        }

        if (item.isDirectory) {
            closeSearch(false);
            loadDirectory(item.file, true);
            return;
        }

        // In Destination Mode, ignore clicking files
        if (destAction != DestAction.NONE) {
            announce("Open a folder or tap " + btnDestConfirm.getText());
            return;
        }

        // ZIP file tap -> Extract dialog!
        if (FileUtils.isZip(item.file)) {
            DiagnosticLogger.logBtn("Tap ZIP > " + item.name);
            showExtractZipDialog(item.file);
            return;
        }

        // Built-in viewers / players / code editor when enabled in Settings
        if (AppPrefs.isUseInAppViewer(this)) {
            if (FileUtils.isAudio(item.file)) {
                openMediaPlayer(item.file, false);
                return;
            }
            if (FileUtils.isVideo(item.file)) {
                openMediaPlayer(item.file, true);
                return;
            }
            if (FileUtils.isImage(item.file)) {
                openImageViewer(item.file);
                return;
            }
            if (FileUtils.isCodeOrText(item.file)) {
                DiagnosticLogger.logBtn("Open CodeEditor > " + item.name);
                Intent i = new Intent(this, CodeEditorActivity.class);
                i.putExtra(CodeEditorActivity.EXTRA_FILE_PATH, item.file.getAbsolutePath());
                startActivity(i);
                return;
            }
        }

        openFileWithSystem(item.file);
    }

    @Override
    public void onItemLongClick(FileItem item) {
        if (destAction != DestAction.NONE) return;
        adapter.toggleSelection(item);
        DiagnosticLogger.logBtn("Long Press Select > " + item.name);
        updateBars();
        announce(item.name + " selected, " + adapter.getSelectedCount() + " selected");
    }

    private void openMediaPlayer(File clickedFile, boolean isVideo) {
        ArrayList<String> list = new ArrayList<>();
        int idx = 0;
        for (FileItem fi : adapter.getItems()) {
            if (!fi.isDirectory && (isVideo ? FileUtils.isVideo(fi.file) : FileUtils.isAudio(fi.file))) {
                if (fi.file.getAbsolutePath().equals(clickedFile.getAbsolutePath())) {
                    idx = list.size();
                }
                list.add(fi.file.getAbsolutePath());
            }
        }
        if (list.isEmpty()) {
            list.add(clickedFile.getAbsolutePath());
            idx = 0;
        }
        DiagnosticLogger.logBtn("Open " + (isVideo ? "Video" : "Audio") + " Player > " + clickedFile.getName());
        Intent i = new Intent(this, MediaPlayerActivity.class);
        i.putStringArrayListExtra(MediaPlayerActivity.EXTRA_PLAYLIST, list);
        i.putExtra(MediaPlayerActivity.EXTRA_INDEX, idx);
        i.putExtra(MediaPlayerActivity.EXTRA_IS_VIDEO, isVideo);
        startActivity(i);
    }

    private void openImageViewer(File clickedFile) {
        ArrayList<String> list = new ArrayList<>();
        int idx = 0;
        for (FileItem fi : adapter.getItems()) {
            if (!fi.isDirectory && FileUtils.isImage(fi.file)) {
                if (fi.file.getAbsolutePath().equals(clickedFile.getAbsolutePath())) {
                    idx = list.size();
                }
                list.add(fi.file.getAbsolutePath());
            }
        }
        if (list.isEmpty()) {
            list.add(clickedFile.getAbsolutePath());
            idx = 0;
        }
        DiagnosticLogger.logBtn("Open ImageViewer > " + clickedFile.getName());
        Intent i = new Intent(this, ImageViewerActivity.class);
        i.putStringArrayListExtra(ImageViewerActivity.EXTRA_IMAGES, list);
        i.putExtra(ImageViewerActivity.EXTRA_INDEX, idx);
        startActivity(i);
    }

    private void openFileWithSystem(File file) {
        try {
            Uri uri = FileUtils.getShareUri(this, file);
            String mime = FileUtils.getMimeType(file);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Open " + file.getName()));
            DiagnosticLogger.logOk("Open File", file.getName() + " (" + mime + ")");
        } catch (Exception e) {
            DiagnosticLogger.logError("Open File", file.getName() + " -> " + e.getMessage());
            toastAndSpeak("No app found to open " + file.getName());
        }
    }

    // ==========================================
    // BARS STATE MANAGEMENT
    // ==========================================

    private void updateBars() {
        boolean sel = adapter.isSelectionMode();
        boolean inDest = (destAction != DestAction.NONE);
        boolean inBin = (screenMode == ScreenMode.RECYCLE_BIN);

        // Top Header Switch
        normalHeaderBar.setVisibility(sel ? View.GONE : View.VISIBLE);
        selectionHeaderBar.setVisibility(sel ? View.VISIBLE : View.GONE);

        if (sel) {
            int count = adapter.getSelectedCount();
            tvSelectedCount.setText(count + " selected");
            ignoreSelectAllCheck = true;
            cbSelectAll.setChecked(adapter.isAllSelected());
            ignoreSelectAllCheck = false;
        }

        // Destination Top Bar
        destinationTopBar.setVisibility(inDest ? View.VISIBLE : View.GONE);

        // Bottom Bars Switch
        bottomBarSelection.setVisibility((sel && !inBin && !inDest) ? View.VISIBLE : View.GONE);
        bottomBarDestination.setVisibility(inDest ? View.VISIBLE : View.GONE);
        bottomBarRecycleBin.setVisibility(inBin ? View.VISIBLE : View.GONE);

        boolean anyBottom = bottomBarSelection.getVisibility() == View.VISIBLE
                || bottomBarDestination.getVisibility() == View.VISIBLE
                || bottomBarRecycleBin.getVisibility() == View.VISIBLE;
        bottomDivider.setVisibility(anyBottom ? View.VISIBLE : View.GONE);
    }

    // ==========================================
    // TOP MORE MENU (Exact Samsung My Files + Home-Only Report)
    // ==========================================

    private void showTopMoreMenu() {
        if (screenMode == ScreenMode.HOME) {
            String[] items = {
                    "Edit home",
                    "Manage storage",
                    "Recycle bin",
                    "Settings",
                    "Report (Diagnostics & Full Feature Test)"
            };
            new AlertDialog.Builder(this)
                    .setTitle("More options")
                    .setItems(items, (d, which) -> {
                        switch (which) {
                            case 0:
                                DiagnosticLogger.logBtn("Home More > Edit home");
                                showQuickEditHomeDialog();
                                break;
                            case 1:
                                DiagnosticLogger.logBtn("Home More > Manage storage");
                                openManageStorage();
                                break;
                            case 2:
                                DiagnosticLogger.logBtn("Home More > Recycle bin");
                                openRecycleBin();
                                break;
                            case 3:
                                DiagnosticLogger.logBtn("Home More > Settings");
                                startActivity(new Intent(this, SettingsActivity.class));
                                break;
                            case 4:
                                DiagnosticLogger.logBtn("Home More > Report");
                                showDiagnosticReportDialog();
                                break;
                        }
                    })
                    .show();
            return;
        }

        // Folder / Category / Recycle Bin More Menu (NO Report button here!)
        List<String> opts = new ArrayList<>();
        if (screenMode == ScreenMode.FOLDER || screenMode == ScreenMode.CATEGORY || screenMode == ScreenMode.RECYCLE_BIN) {
            opts.add("Select");
        }
        if (screenMode == ScreenMode.FOLDER || screenMode == ScreenMode.CATEGORY) {
            opts.add("View");
        }
        if (screenMode == ScreenMode.FOLDER || FileUtils.CAT_DOWNLOADS.equals(currentCategory)) {
            opts.add("Create folder");
        }
        if (screenMode != ScreenMode.RECYCLE_BIN) {
            opts.add("Recycle bin");
        }
        opts.add("Settings");

        new AlertDialog.Builder(this)
                .setTitle("More options")
                .setItems(opts.toArray(new String[0]), (d, which) -> {
                    String choice = opts.get(which);
                    DiagnosticLogger.logBtn("Folder More > " + choice);
                    if ("Select".equals(choice)) {
                        adapter.setForceSelectionMode(true);
                        updateBars();
                        announce("Selection mode enabled");
                    } else if ("View".equals(choice)) {
                        showSortDialog();
                    } else if ("Create folder".equals(choice)) {
                        showCreateFolderDialog();
                    } else if ("Recycle bin".equals(choice)) {
                        openRecycleBin();
                    } else if ("Settings".equals(choice)) {
                        startActivity(new Intent(this, SettingsActivity.class));
                    }
                })
                .show();
    }

    private void showQuickEditHomeDialog() {
        final String[] labels = {
                "Downloads", "Docs", "Images", "Audio", "Videos",
                "Install files", "Apps", "Recent files", "Utilities"
        };
        final String[] keys = {
                AppPrefs.KEY_HOME_DOWNLOADS, AppPrefs.KEY_HOME_DOCS, AppPrefs.KEY_HOME_IMAGES,
                AppPrefs.KEY_HOME_AUDIO, AppPrefs.KEY_HOME_VIDEOS, AppPrefs.KEY_HOME_INSTALL,
                AppPrefs.KEY_HOME_APPS, AppPrefs.KEY_HOME_RECENT, AppPrefs.KEY_HOME_UTILITIES
        };
        final boolean[] checked = new boolean[keys.length];
        for (int i = 0; i < keys.length; i++) {
            checked[i] = AppPrefs.isHomeItemVisible(this, keys[i]);
        }

        new AlertDialog.Builder(this)
                .setTitle("Edit home")
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Save", (d, w) -> {
                    for (int i = 0; i < keys.length; i++) {
                        AppPrefs.setHomeItemVisible(this, keys[i], checked[i]);
                    }
                    refreshHomeCards();
                    toastAndSpeak("Home screen updated");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==========================================
    // SELECTION BOTTOM MORE (Rename, Compress, Copy path, Details)
    // ==========================================

    private void showSelectionBottomMoreMenu() {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) return;

        List<String> opts = new ArrayList<>();
        if (selected.size() == 1) {
            opts.add("Rename");
        }
        opts.add("Compress (ZIP)");
        opts.add("Copy path");
        opts.add("Details");

        new AlertDialog.Builder(this)
                .setTitle(selected.size() == 1 ? selected.get(0).getName() : selected.size() + " selected")
                .setItems(opts.toArray(new String[0]), (d, which) -> {
                    String choice = opts.get(which);
                    DiagnosticLogger.logBtn("Selection More > " + choice);
                    if ("Rename".equals(choice)) {
                        showRenameDialog(selected.get(0));
                    } else if ("Compress (ZIP)".equals(choice)) {
                        showCompressZipDialog(selected);
                    } else if ("Copy path".equals(choice)) {
                        copyPathsToClipboard(selected);
                    } else if ("Details".equals(choice)) {
                        showDetailsDialog(selected);
                    }
                })
                .show();
    }

    // ==========================================
    // MOVE / COPY / EXTRACT DESTINATION PICKER
    // ==========================================

    private void startDestinationPicker(DestAction action) {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) return;

        pendingFiles.clear();
        pendingFiles.addAll(selected);
        destAction = action;
        adapter.clearSelection();

        String verb = (action == DestAction.MOVE) ? "Move" : "Copy";
        DiagnosticLogger.logBtn("Selection > " + verb + " (" + pendingFiles.size() + ")");
        tvDestinationHint.setText(verb + " " + pendingFiles.size() + " item(s) — open folder and tap " + verb + " here");
        btnDestConfirm.setText(verb + " here");
        btnDestConfirm.setContentDescription(verb + " selected items here");

        populateStorageChips();
        if (screenMode != ScreenMode.FOLDER || currentDir == null) {
            loadDirectory(Environment.getExternalStorageDirectory(), false);
        }
        updateBars();
        toastAndSpeak("Choose destination storage or folder, then tap " + verb + " here");
    }

    private void populateStorageChips() {
        storageChipsContainer.removeAllViews();
        List<File> storages = FileUtils.getAvailableStorages(this);
        for (int i = 0; i < storages.size(); i++) {
            File root = storages.get(i);
            String label = (i == 0) ? "Internal storage" : "SD card / USB " + i;
            Button chip = new Button(this);
            chip.setText(label);
            chip.setAllCaps(false);
            chip.setBackgroundResource(R.drawable.bg_bottom_btn);
            chip.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            chip.setTextSize(12f);
            int padH = (int) (12 * getResources().getDisplayMetrics().density);
            chip.setPadding(padH, 0, padH, 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (int) (42 * getResources().getDisplayMetrics().density));
            lp.setMarginEnd((int) (6 * getResources().getDisplayMetrics().density));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                DiagnosticLogger.logBtn("Destination Chip > " + label);
                loadDirectory(root, true);
            });
            storageChipsContainer.addView(chip);
        }
    }

    private void cancelDestinationMode() {
        destAction = DestAction.NONE;
        pendingFiles.clear();
        pendingExtractZip = null;
        updateBars();
    }

    private void executeDestinationConfirm() {
        if (currentDir == null) {
            toastAndSpeak("Open a folder first");
            return;
        }
        final File destination = currentDir;

        if (destAction == DestAction.EXTRACT && pendingExtractZip != null) {
            final File zipToExtract = pendingExtractZip;
            cancelDestinationMode();
            runZipExtract(zipToExtract, destination);
            return;
        }

        if (pendingFiles.isEmpty()) {
            cancelDestinationMode();
            return;
        }

        final List<File> tasks = new ArrayList<>(pendingFiles);
        final boolean isMove = (destAction == DestAction.MOVE);
        cancelDestinationMode();

        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        AlertDialog progressDialog = createProgressDialog(
                isMove ? "Moving items" : "Copying items",
                "Preparing...",
                cancelFlag);
        progressDialog.show();

        executor.execute(() -> {
            int done = 0;
            String err = null;
            for (File src : tasks) {
                if (cancelFlag.get()) break;
                try {
                    if (isMove) FileUtils.moveFileOrDirectory(src, destination, cancelFlag);
                    else FileUtils.copyFileOrDirectory(src, destination, cancelFlag);
                    done++;
                } catch (Exception e) {
                    err = src.getName() + ": " + e.getMessage();
                    DiagnosticLogger.logError(isMove ? "Move" : "Copy", err);
                }
            }
            final int finalDone = done;
            final String finalErr = err;
            mainHandler.post(() -> {
                progressDialog.dismiss();
                if (cancelFlag.get()) {
                    toastAndSpeak("Operation cancelled");
                } else if (finalErr != null) {
                    toastAndSpeak("Completed with error: " + finalErr);
                } else {
                    DiagnosticLogger.logOk(isMove ? "Move" : "Copy",
                            finalDone + " item(s) to " + destination.getName());
                    toastAndSpeak(finalDone + " item(s) " + (isMove ? "moved" : "copied"));
                }
                loadDirectory(destination, false);
            });
        });
    }

    // ==========================================
    // ZIP COMPRESS & EXTRACT
    // ==========================================

    private void showCompressZipDialog(List<File> selected) {
        File parentDir = (currentDir != null) ? currentDir : selected.get(0).getParentFile();
        if (parentDir == null) parentDir = Environment.getExternalStorageDirectory();
        final File outputDir = parentDir;

        String defaultName = selected.size() == 1
                ? stripExtension(selected.get(0).getName()) + ".zip"
                : "Archive_" + System.currentTimeMillis() + ".zip";

        EditText input = new EditText(this);
        input.setText(defaultName);
        input.setSelection(defaultName.length());
        LinearLayout box = wrapInput(input);

        new AlertDialog.Builder(this)
                .setTitle("Compress to ZIP")
                .setView(box)
                .setPositiveButton("Compress", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) {
                        toastAndSpeak("Enter a valid ZIP name");
                        return;
                    }
                    if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) name += ".zip";
                    File outZip = FileUtils.getUniqueTargetFile(outputDir, name);
                    adapter.clearSelection();
                    updateBars();

                    final AtomicBoolean cancelFlag = new AtomicBoolean(false);
                    AlertDialog progress = createProgressDialog("Compressing ZIP", "Creating " + outZip.getName(), cancelFlag);
                    progress.show();

                    executor.execute(() -> {
                        try {
                            boolean ok = ZipUtils.compress(selected, outZip, cancelFlag, null);
                            mainHandler.post(() -> {
                                progress.dismiss();
                                if (ok) {
                                    DiagnosticLogger.logOk("Compress ZIP", "Created " + outZip.getName());
                                    toastAndSpeak("ZIP created: " + outZip.getName());
                                    reloadCurrentView();
                                } else {
                                    toastAndSpeak("Compression cancelled");
                                }
                            });
                        } catch (Exception e) {
                            DiagnosticLogger.logError("Compress ZIP", e.getMessage());
                            mainHandler.post(() -> {
                                progress.dismiss();
                                toastAndSpeak("Compress failed: " + e.getMessage());
                            });
                        }
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showExtractZipDialog(File zipFile) {
        String folderName = stripExtension(zipFile.getName());
        String[] options = {
                "Extract to new folder (\"" + folderName + "\")",
                "Extract here (current folder)",
                "Choose another folder"
        };

        new AlertDialog.Builder(this)
                .setTitle("Extract " + zipFile.getName())
                .setItems(options, (d, which) -> {
                    File parent = zipFile.getParentFile();
                    if (parent == null) parent = Environment.getExternalStorageDirectory();

                    if (which == 0) {
                        DiagnosticLogger.logBtn("Extract ZIP > New folder");
                        File targetDir = FileUtils.getUniqueTargetFile(parent, folderName);
                        runZipExtract(zipFile, targetDir);
                    } else if (which == 1) {
                        DiagnosticLogger.logBtn("Extract ZIP > Current folder");
                        runZipExtract(zipFile, parent);
                    } else {
                        DiagnosticLogger.logBtn("Extract ZIP > Choose folder");
                        pendingExtractZip = zipFile;
                        destAction = DestAction.EXTRACT;
                        tvDestinationHint.setText("Extract \"" + zipFile.getName() + "\" — open destination folder");
                        btnDestConfirm.setText("Extract here");
                        btnDestConfirm.setContentDescription("Extract ZIP file here");
                        populateStorageChips();
                        if (screenMode != ScreenMode.FOLDER || currentDir == null) {
                            loadDirectory(Environment.getExternalStorageDirectory(), false);
                        }
                        updateBars();
                        toastAndSpeak("Choose destination folder and tap Extract here");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void runZipExtract(File zipFile, File destDir) {
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        AlertDialog progress = createProgressDialog("Extracting ZIP", "Extracting " + zipFile.getName() + "...", cancelFlag);
        progress.show();

        executor.execute(() -> {
            try {
                int count = ZipUtils.extract(zipFile, destDir, cancelFlag, null);
                mainHandler.post(() -> {
                    progress.dismiss();
                    if (cancelFlag.get()) {
                        toastAndSpeak("Extraction cancelled");
                    } else {
                        DiagnosticLogger.logOk("Extract ZIP", "Extracted " + count + " file(s) to " + destDir.getName());
                        toastAndSpeak("Extracted " + count + " file(s) to " + destDir.getName());
                        loadDirectory(destDir, false);
                    }
                });
            } catch (Exception e) {
                DiagnosticLogger.logError("Extract ZIP", e.getMessage());
                mainHandler.post(() -> {
                    progress.dismiss();
                    toastAndSpeak("Extract failed: " + e.getMessage());
                });
            }
        });
    }

    // ==========================================
    // CREATE FOLDER, RENAME, DELETE, SHARE, DETAILS, SORT, SEARCH
    // ==========================================

    private void showCreateFolderDialog() {
        if (currentDir == null) {
            toastAndSpeak("Open Internal storage or a folder first");
            return;
        }
        EditText input = new EditText(this);
        input.setHint("Folder name");
        input.setInputType(InputType.TYPE_CLASS_TEXT);

        new AlertDialog.Builder(this)
                .setTitle("Create folder")
                .setView(wrapInput(input))
                .setPositiveButton("Create", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty() || name.contains("/") || name.contains("\\")) {
                        toastAndSpeak("Invalid folder name");
                        return;
                    }
                    File f = new File(currentDir, name);
                    if (f.exists()) {
                        toastAndSpeak("Folder already exists");
                        return;
                    }
                    if (f.mkdirs()) {
                        DiagnosticLogger.logOk("Create Folder", f.getAbsolutePath());
                        toastAndSpeak("Folder " + name + " created");
                        reloadCurrentView();
                    } else {
                        DiagnosticLogger.logError("Create Folder", "Failed: " + f.getAbsolutePath());
                        toastAndSpeak("Could not create folder");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showRenameDialog(File target) {
        EditText input = new EditText(this);
        input.setText(target.getName());
        input.setSelection(target.getName().length());

        new AlertDialog.Builder(this)
                .setTitle("Rename")
                .setView(wrapInput(input))
                .setPositiveButton("Rename", (d, w) -> {
                    String newName = input.getText().toString().trim();
                    if (newName.isEmpty() || newName.contains("/") || newName.contains("\\")) {
                        toastAndSpeak("Invalid name");
                        return;
                    }
                    File dest = new File(target.getParentFile(), newName);
                    if (dest.exists()) {
                        toastAndSpeak("Name already exists");
                        return;
                    }
                    if (target.renameTo(dest)) {
                        DiagnosticLogger.logOk("Rename", target.getName() + " -> " + newName);
                        adapter.clearSelection();
                        updateBars();
                        toastAndSpeak("Renamed to " + newName);
                        reloadCurrentView();
                    } else {
                        DiagnosticLogger.logError("Rename", "Failed for " + target.getName());
                        toastAndSpeak("Rename failed");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDeleteSelected() {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) return;
        DiagnosticLogger.logBtn("Selection > Delete (" + selected.size() + ")");

        String msg = selected.size() == 1
                ? "Move \"" + selected.get(0).getName() + "\" to Recycle bin?"
                : "Move " + selected.size() + " selected item(s) to Recycle bin?";

        new AlertDialog.Builder(this)
                .setTitle("Delete")
                .setMessage(msg)
                .setPositiveButton("Move to Recycle bin", (d, w) -> executor.execute(() -> {
                    int moved = 0;
                    for (File f : selected) {
                        if (RecycleBinManager.moveToTrash(this, f)) moved++;
                    }
                    final int done = moved;
                    mainHandler.post(() -> {
                        adapter.clearSelection();
                        updateBars();
                        DiagnosticLogger.logOk("Delete", "Moved " + done + " item(s) to Recycle bin");
                        toastAndSpeak(done + " item(s) moved to Recycle bin");
                        reloadCurrentView();
                    });
                }))
                .setNeutralButton("Delete permanently", (d, w) -> executor.execute(() -> {
                    int del = 0;
                    for (File f : selected) {
                        if (FileUtils.deleteRecursively(f)) del++;
                    }
                    final int done = del;
                    mainHandler.post(() -> {
                        adapter.clearSelection();
                        updateBars();
                        DiagnosticLogger.logOk("Permanent Delete", "Deleted " + done + " item(s)");
                        toastAndSpeak(done + " item(s) deleted permanently");
                        reloadCurrentView();
                    });
                }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void shareSelectedFiles() {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) return;
        DiagnosticLogger.logBtn("Selection > Share (" + selected.size() + ")");

        ArrayList<Uri> uris = new ArrayList<>();
        for (File f : selected) {
            if (!f.isDirectory()) {
                try {
                    uris.add(FileUtils.getShareUri(this, f));
                } catch (Exception e) {
                    DiagnosticLogger.logError("Share", f.getName() + " -> " + e.getMessage());
                }
            }
        }
        if (uris.isEmpty()) {
            toastAndSpeak("Select files to share (folders can be compressed to ZIP first)");
            return;
        }
        Intent intent = new Intent();
        if (uris.size() == 1) {
            intent.setAction(Intent.ACTION_SEND);
            intent.putExtra(Intent.EXTRA_STREAM, uris.get(0));
            intent.setType("*/*");
        } else {
            intent.setAction(Intent.ACTION_SEND_MULTIPLE);
            intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            intent.setType("*/*");
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(intent, "Share"));
            DiagnosticLogger.logOk("Share", "Shared " + uris.size() + " file(s)");
            adapter.clearSelection();
            updateBars();
        } catch (Exception e) {
            DiagnosticLogger.logError("Share", e.getMessage());
            toastAndSpeak("Share failed");
        }
    }

    private void copyPathsToClipboard(List<File> selected) {
        StringBuilder sb = new StringBuilder();
        for (File f : selected) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(f.getAbsolutePath());
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("File Path", sb.toString()));
            DiagnosticLogger.logOk("Copy Path", "Copied " + selected.size() + " path(s)");
            toastAndSpeak("Path copied");
        }
        adapter.clearSelection();
        updateBars();
    }

    private void showDetailsDialog(List<File> selected) {
        executor.execute(() -> {
            long totalSize = 0;
            for (File f : selected) totalSize += FileUtils.calculateSize(f);
            StringBuilder sb = new StringBuilder();
            if (selected.size() == 1) {
                File f = selected.get(0);
                sb.append("Name: ").append(f.getName()).append("\n");
                sb.append("Type: ").append(f.isDirectory() ? "Folder" : FileUtils.getMimeType(f)).append("\n");
                sb.append("Size: ").append(FileUtils.formatSize(totalSize)).append("\n");
                sb.append("Modified: ").append(FileUtils.formatDate(f.lastModified())).append("\n");
                sb.append("Path: ").append(f.getAbsolutePath());
            } else {
                sb.append("Selected: ").append(selected.size()).append(" items\n");
                sb.append("Total Size: ").append(FileUtils.formatSize(totalSize));
            }
            String info = sb.toString();
            mainHandler.post(() -> new AlertDialog.Builder(this)
                    .setTitle("Details")
                    .setMessage(info)
                    .setPositiveButton("OK", null)
                    .show());
        });
    }

    private void showSortDialog() {
        String[] labels = {
                "Name (A to Z)",
                "Name (Z to A)",
                "Size (Largest first)",
                "Size (Smallest first)",
                "Date (Newest first)",
                "Date (Oldest first)"
        };
        int currentSort = AppPrefs.getSortMode(this);
        new AlertDialog.Builder(this)
                .setTitle("View / Sort by")
                .setSingleChoiceItems(labels, currentSort, (d, which) -> {
                    AppPrefs.setSortMode(this, which);
                    DiagnosticLogger.logOk("Sort", labels[which]);
                    d.dismiss();
                    reloadCurrentView();
                    announce("Sorted by " + labels[which]);
                })
                .show();
    }

    private void sortFileItems(List<FileItem> list) {
        int sortMode = AppPrefs.getSortMode(this);
        Collections.sort(list, (a, b) -> {
            if (a.isDirectory != b.isDirectory) return a.isDirectory ? -1 : 1;
            switch (sortMode) {
                case AppPrefs.SORT_NAME_DESC:
                    return b.name.compareToIgnoreCase(a.name);
                case AppPrefs.SORT_SIZE_DESC:
                    return Long.compare(b.size, a.size);
                case AppPrefs.SORT_SIZE_ASC:
                    return Long.compare(a.size, b.size);
                case AppPrefs.SORT_DATE_DESC:
                    return Long.compare(b.lastModified, a.lastModified);
                case AppPrefs.SORT_DATE_ASC:
                    return Long.compare(a.lastModified, b.lastModified);
                case AppPrefs.SORT_NAME_ASC:
                default:
                    return a.name.compareToIgnoreCase(b.name);
            }
        });
    }

    private void runSearch() {
        String query = etSearch.getText().toString().trim();
        if (query.isEmpty()) {
            toastAndSpeak("Enter a file or folder name");
            return;
        }
        if (!hasStoragePermission()) {
            requestStoragePermission();
            return;
        }
        DiagnosticLogger.logBtn("Search > " + query);
        activeTaskCancel.set(true);
        activeTaskCancel = new AtomicBoolean(false);
        final AtomicBoolean cancelFlag = activeTaskCancel;

        File searchRoot = (screenMode == ScreenMode.FOLDER && currentDir != null)
                ? currentDir
                : Environment.getExternalStorageDirectory();

        isSearchActive = true;
        homeDashboardContainer.setVisibility(View.GONE);
        manageStorageContainer.setVisibility(View.GONE);
        rvFiles.setVisibility(View.GONE);
        tvEmptyState.setVisibility(View.VISIBLE);
        tvEmptyState.setText("Searching for \"" + query + "\"...");
        tvSubPath.setText("Search results: " + query);
        tvSubPath.setVisibility(View.VISIBLE);
        btnHeaderBack.setVisibility(View.VISIBLE);
        announce("Searching for " + query);

        final boolean showHidden = AppPrefs.isShowHidden(this);
        executor.execute(() -> {
            List<FileItem> results = new ArrayList<>();
            FileUtils.searchRecursive(searchRoot, query.toLowerCase(Locale.ROOT), showHidden, results, 500, cancelFlag);
            if (cancelFlag.get()) return;
            sortFileItems(results);
            mainHandler.post(() -> {
                adapter.setItems(results);
                tvEmptyState.setText("No matches found for \"" + query + "\"");
                tvEmptyState.setVisibility(results.isEmpty() ? View.VISIBLE : View.GONE);
                rvFiles.setVisibility(results.isEmpty() ? View.GONE : View.VISIBLE);
                DiagnosticLogger.logOk("Search", "Found " + results.size() + " matches for '" + query + "'");
                announce("Search finished, " + results.size() + " results");
            });
        });
    }

    private void closeSearch(boolean reload) {
        activeTaskCancel.set(true);
        isSearchActive = false;
        searchBarContainer.setVisibility(View.GONE);
        etSearch.setText("");
        if (reload) {
            reloadCurrentView();
            announce("Search closed");
        }
    }

    private void reloadCurrentView() {
        if (screenMode == ScreenMode.HOME) {
            showHomeScreen();
        } else if (screenMode == ScreenMode.FOLDER && currentDir != null) {
            loadDirectory(currentDir, false);
        } else if (screenMode == ScreenMode.CATEGORY && currentCategory != null) {
            openCategory(currentCategory, currentCategoryTitle);
        } else if (screenMode == ScreenMode.RECYCLE_BIN) {
            loadRecycleBin();
        } else if (screenMode == ScreenMode.MANAGE_STORAGE) {
            openManageStorage();
        }
    }

    // ==========================================
    // DIAGNOSTIC REPORT (Home More Menu Only — 16 Feature Tests)
    // ==========================================

    private void showDiagnosticReportDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_report, null);
        TextView tvBody = view.findViewById(R.id.tvReportBody);
        Button btnRun = view.findViewById(R.id.btnRunFullTest);
        Button btnCopy = view.findViewById(R.id.btnCopyReport);
        Button btnClear = view.findViewById(R.id.btnClearLogs);
        Button btnClose = view.findViewById(R.id.btnCloseReport);

        tvBody.setText(DiagnosticLogger.buildFullReport(this, hasStoragePermission()));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(view)
                .create();

        btnRun.setOnClickListener(v -> {
            btnRun.setEnabled(false);
            btnRun.setText("Testing...");
            announce("Running 16 feature diagnostic tests");
            runFull16FeatureSelfTest(updated -> {
                btnRun.setEnabled(true);
                btnRun.setText("Run Full Test");
                tvBody.setText(updated);
                announce("All 16 tests completed");
            });
        });

        btnCopy.setOnClickListener(v -> {
            String full = DiagnosticLogger.buildFullReport(this, hasStoragePermission());
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("US File Manager Pro Report", full));
                toastAndSpeak("Full report copied to clipboard");
            }
        });

        btnClear.setOnClickListener(v -> {
            DiagnosticLogger.clearLogs(this);
            tvBody.setText(DiagnosticLogger.buildFullReport(this, hasStoragePermission()));
            toastAndSpeak("Logs cleared");
        });

        btnClose.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private interface ReportDoneCallback {
        void onDone(String report);
    }

    private void runFull16FeatureSelfTest(ReportDoneCallback callback) {
        executor.execute(() -> {
            StringBuilder sb = new StringBuilder();
            int pass = 0;
            int total = 16;
            boolean permOk = hasStoragePermission();

            File testBase = permOk
                    ? new File(Environment.getExternalStorageDirectory(), ".us_fm_v2_diag_" + System.currentTimeMillis())
                    : new File(getCacheDir(), ".us_fm_v2_diag_" + System.currentTimeMillis());

            // 1. Storage Read
            try {
                File[] rootList = Environment.getExternalStorageDirectory().listFiles();
                if (permOk && rootList != null) {
                    sb.append("01. All Files & Storage Read: PASS (").append(rootList.length).append(" entries)\n");
                    pass++;
                } else {
                    sb.append("01. All Files & Storage Read: FAIL (Grant All Files permission)\n");
                }
            } catch (Exception e) {
                sb.append("01. All Files & Storage Read: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 2. Create Folder
            File folderA = new File(testBase, "TestFolderA");
            try {
                if (folderA.mkdirs() && folderA.exists()) {
                    sb.append("02. Create Folder Engine: PASS\n");
                    pass++;
                } else sb.append("02. Create Folder Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("02. Create Folder Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 3. Rename Engine
            File folderB = new File(testBase, "TestFolderRenamed");
            try {
                if (folderA.renameTo(folderB) && folderB.exists()) {
                    sb.append("03. Rename Engine: PASS\n");
                    pass++;
                } else sb.append("03. Rename Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("03. Rename Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 4. File Write & Read
            File codeFile = new File(folderB, "test_script.lua");
            try {
                try (FileOutputStream fos = new FileOutputStream(codeFile)) {
                    fos.write("print('US File Manager Pro OK')".getBytes(StandardCharsets.UTF_8));
                }
                if (codeFile.exists() && codeFile.length() > 10) {
                    sb.append("04. File Write & Read Engine: PASS\n");
                    pass++;
                } else sb.append("04. File Write & Read Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("04. File Write & Read Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 5. Copy Engine
            File copyDir = new File(testBase, "CopyDest");
            copyDir.mkdirs();
            File copiedFile = new File(copyDir, codeFile.getName());
            try {
                boolean ok = FileUtils.copyFileOrDirectory(codeFile, copyDir, new AtomicBoolean(false));
                if (ok && copiedFile.exists()) {
                    sb.append("05. Copy Engine: PASS\n");
                    pass++;
                } else sb.append("05. Copy Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("05. Copy Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 6. Move Engine
            File moveDir = new File(testBase, "MoveDest");
            moveDir.mkdirs();
            File movedFile = new File(moveDir, codeFile.getName());
            try {
                boolean ok = copiedFile.exists() && FileUtils.moveFileOrDirectory(copiedFile, moveDir, new AtomicBoolean(false));
                if (ok && movedFile.exists() && !copiedFile.exists()) {
                    sb.append("06. Move Engine: PASS\n");
                    pass++;
                } else sb.append("06. Move Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("06. Move Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 7. ZIP Compress Engine
            File zipOut = new File(testBase, "bundle.zip");
            try {
                boolean ok = ZipUtils.compress(Collections.singletonList(codeFile), zipOut, new AtomicBoolean(false), null);
                if (ok && zipOut.exists() && zipOut.length() > 0) {
                    sb.append("07. ZIP Compress Engine: PASS (").append(zipOut.length()).append(" B)\n");
                    pass++;
                } else sb.append("07. ZIP Compress Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("07. ZIP Compress Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 8. ZIP Extract Engine
            File unzipDir = new File(testBase, "Extracted");
            try {
                int count = ZipUtils.extract(zipOut, unzipDir, new AtomicBoolean(false), null);
                if (count > 0 && new File(unzipDir, codeFile.getName()).exists()) {
                    sb.append("08. ZIP Extract Engine: PASS (").append(count).append(" file)\n");
                    pass++;
                } else sb.append("08. ZIP Extract Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("08. ZIP Extract Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 9. Recycle Bin Move & Restore Engine
            try {
                boolean trashed = RecycleBinManager.moveToTrash(this, movedFile);
                List<RecycleBinManager.TrashEntry> entries = RecycleBinManager.getEntries(this);
                String targetId = null;
                for (RecycleBinManager.TrashEntry te : entries) {
                    if (te.originalPath.equals(movedFile.getAbsolutePath())) {
                        targetId = te.id;
                        break;
                    }
                }
                boolean restored = (targetId != null) && RecycleBinManager.restoreById(this, targetId);
                if (trashed && restored && movedFile.exists()) {
                    sb.append("09. Recycle Bin Move & Restore: PASS\n");
                    pass++;
                } else sb.append("09. Recycle Bin Move & Restore: FAIL\n");
            } catch (Exception e) {
                sb.append("09. Recycle Bin Move & Restore: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 10. Search Engine
            try {
                List<FileItem> hits = new ArrayList<>();
                FileUtils.searchRecursive(testBase, "test_script", true, hits, 20, new AtomicBoolean(false));
                if (!hits.isEmpty()) {
                    sb.append("10. Search Engine: PASS (").append(hits.size()).append(" hits)\n");
                    pass++;
                } else sb.append("10. Search Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("10. Search Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 11. Category Scanner
            try {
                List<FileItem> dl = FileUtils.scanCategory(this, FileUtils.CAT_DOWNLOADS, false, new AtomicBoolean(false));
                sb.append("11. Category Scanner (Downloads): PASS (").append(dl.size()).append(" items)\n");
                pass++;
            } catch (Exception e) {
                sb.append("11. Category Scanner: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 12. Storage Analyzer & Media Type Classifier
            try {
                boolean classifyOk = FileUtils.isAudio(new File("a.mp3"))
                        && FileUtils.isVideo(new File("v.mp4"))
                        && FileUtils.isImage(new File("p.jpg"))
                        && FileUtils.isZip(new File("z.zip"))
                        && FileUtils.isCodeOrText(codeFile);
                if (classifyOk) {
                    sb.append("12. Media/Code/ZIP Classifier: PASS\n");
                    pass++;
                } else sb.append("12. Media/Code/ZIP Classifier: FAIL\n");
            } catch (Exception e) {
                sb.append("12. Media/Code/ZIP Classifier: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 13. Installed Apps Scanner
            try {
                List<PackageInfo> pkgs = getPackageManager().getInstalledPackages(0);
                if (pkgs != null && !pkgs.isEmpty()) {
                    sb.append("13. Installed Apps Scanner: PASS (").append(pkgs.size()).append(" pkgs)\n");
                    pass++;
                } else sb.append("13. Installed Apps Scanner: FAIL\n");
            } catch (Exception e) {
                sb.append("13. Installed Apps Scanner: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 14. Code/Text Editor UTF-8 Verify
            try {
                byte[] data = new byte[(int) codeFile.length()];
                try (FileInputStream fis = new FileInputStream(codeFile)) {
                    fis.read(data);
                }
                String content = new String(data, StandardCharsets.UTF_8);
                if (content.contains("US File Manager Pro OK")) {
                    sb.append("14. Code Editor Read/Write: PASS\n");
                    pass++;
                } else sb.append("14. Code Editor Read/Write: FAIL\n");
            } catch (Exception e) {
                sb.append("14. Code Editor Read/Write: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 15. FileProvider URI & Share Check
            try {
                Uri uri = FileUtils.getShareUri(this, codeFile);
                if (uri != null && uri.toString().contains("fileprovider")) {
                    sb.append("15. FileProvider Share URI: PASS\n");
                    pass++;
                } else sb.append("15. FileProvider Share URI: FAIL\n");
            } catch (Exception e) {
                sb.append("15. FileProvider Share URI: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 16. Background Thread & Safe Cleanup
            try {
                boolean bg = Looper.myLooper() != Looper.getMainLooper();
                boolean cleaned = FileUtils.deleteRecursively(testBase);
                if (bg && cleaned && !testBase.exists()) {
                    sb.append("16. Worker Thread & Cleanup: PASS\n");
                    pass++;
                } else sb.append("16. Worker Thread & Cleanup: FAIL\n");
            } catch (Exception e) {
                sb.append("16. Worker Thread & Cleanup: FAIL (").append(e.getMessage()).append(")\n");
            }

            sb.append("FINAL SCORE: ").append(pass).append("/").append(total).append(" PASSED");
            DiagnosticLogger.setLastSelfTestResult(sb.toString());
            DiagnosticLogger.logOk("Self Test", pass + "/" + total + " passed");

            String fullReport = DiagnosticLogger.buildFullReport(this, permOk);
            mainHandler.post(() -> callback.onDone(fullReport));
        });
    }

    // ==========================================
    // SMALL UTILITIES
    // ==========================================

    private LinearLayout wrapInput(EditText input) {
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(pad, pad, pad, 0);
        box.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return box;
    }

    private AlertDialog createProgressDialog(String title, String message, AtomicBoolean cancelFlag) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);

        TextView tv = new TextView(this);
        tv.setText(message);
        ProgressBar pb = new ProgressBar(this);
        layout.addView(tv);
        layout.addView(pb);

        return new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(layout)
                .setCancelable(false)
                .setNegativeButton("Cancel", (d, w) -> cancelFlag.set(true))
                .create();
    }

    private String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return (dot > 0) ? name.substring(0, dot) : name;
    }

    private void toastAndSpeak(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        announce(msg);
    }

    private void announce(String msg) {
        if (rootLayout != null) rootLayout.announceForAccessibility(msg);
    }
}

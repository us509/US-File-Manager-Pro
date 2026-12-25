package com.usman.usfilemanagerpro;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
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

import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.json.JSONObject;

import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class MainActivity extends AppCompatActivity implements FileAdapter.OnFileClickListener {

    // ==================== APP & FIREBASE CONSTANTS ====================
    public static final String PREFS_NAME = AppPrefs.PREFS_NAME;
    public static final String APP_NAME = "US File Manager Pro";
    public static final String APP_VERSION = "1.0";
    public static final String SUPPORT_WHATSAPP = "03261421100";

    public static final String NOTIF_CHANNEL_ID = "us_file_manager_pro_updates";
    private static final int UPDATE_JOB_ID = 7052;
    private static final int REQ_POST_NOTIF = 4103;
    private static final int REQ_LEGACY_STORAGE = 1001;

    public static final String FIREBASE_ROOT_URL =
            "https://mohammad-usman-23-default-rtdb.firebaseio.com/";
    public static final String FIREBASE_APP_ID = "USFileManagerPro";
    public static final String FIREBASE_CONFIG_URL =
            FIREBASE_ROOT_URL + "apps/" + FIREBASE_APP_ID + ".json";

    private enum ScreenMode {
        HOME, FOLDER, CATEGORY, MANAGE_STORAGE, RECYCLE_BIN, SAFE_FOLDER, FAVORITES, DUPLICATES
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
    private HorizontalScrollView categoryStorageBar;
    private LinearLayout categoryStorageChips;

    // Main Views
    private ScrollView homeDashboardContainer;
    private LinearLayout sectionCategories, sectionUtilities;
    private View catDownloads, catDocs, catImages, catAudio, catVideos, catInstallFiles, catApps, cardRecentFiles;
    private LinearLayout storageCardsContainer;
    private View cardFavorites, cardManageStorage, cardRecycleBin, cardSafeFolder;
    private TextView tvFavoritesSummary, tvRecycleBinSummary, tvSafeFolderSummary;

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

    private LinearLayout bottomBarSafeFolder;
    private Button btnSafeMoveOut, btnSafeDelete, btnSafeChangePin;

    private LinearLayout bottomBarFavorites;
    private Button btnFavRemove, btnFavClearAll;

    private LinearLayout bottomBarDuplicates;
    private Button btnDupKeepOne, btnDupDelete;

    // Core State
    private SharedPreferences prefs;
    private FileAdapter adapter;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private ScreenMode screenMode = ScreenMode.HOME;
    private File currentDir = null;
    private String currentCategory = null;
    private String currentCategoryTitle = null;
    private FileUtils.StorageVolumeInfo selectedCategoryStorage = null;
    private boolean isSearchActive = false;
    private boolean ignoreSelectAllCheck = false;
    private boolean openingChildViewer = false;

    private DestAction destAction = DestAction.NONE;
    private final List<File> pendingFiles = new ArrayList<>();
    private File pendingExtractArchive = null;
    private AtomicBoolean activeTaskCancel = new AtomicBoolean(false);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        boolean darkMode = AppPrefs.isDarkMode(this);
        AppCompatDelegate.setDefaultNightMode(
                darkMode ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);

        super.onCreate(savedInstanceState);
        installCrashLogger();
        setContentView(R.layout.activity_main);

        bindViews();
        applyEdgeToEdgeInsets();
        setupRecyclerView();
        setupListeners();
        setupBackNavigation();

        DiagnosticLogger.logOk("App Startup", APP_NAME + " v" + getAppVersionName() + " initialized");
        refreshPermissionBanner();
        showHomeScreen();

        requestNotificationPermissionIfNeeded();
        scheduleBackgroundUpdateCheck();
        sendFirebaseAnalyticsAndCrashPings();
        checkFirebaseRemoteConfig(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        openingChildViewer = false;
        refreshPermissionBanner();
        if (screenMode == ScreenMode.HOME) {
            refreshHomeCards();
        } else if (screenMode == ScreenMode.FOLDER && currentDir != null && !isSearchActive) {
            loadDirectory(currentDir, false);
        } else if (screenMode == ScreenMode.CATEGORY && currentCategory != null && !isSearchActive) {
            openCategory(currentCategory, currentCategoryTitle);
        } else if (screenMode == ScreenMode.RECYCLE_BIN) {
            loadRecycleBin();
        } else if (screenMode == ScreenMode.SAFE_FOLDER) {
            loadSafeFolder();
        } else if (screenMode == ScreenMode.FAVORITES) {
            loadFavorites();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (screenMode == ScreenMode.SAFE_FOLDER && !openingChildViewer && !isChangingConfigurations()) {
            showHomeScreen();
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
        categoryStorageBar = findViewById(R.id.categoryStorageBar);
        categoryStorageChips = findViewById(R.id.categoryStorageChips);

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
        cardFavorites = findViewById(R.id.cardFavorites);
        cardManageStorage = findViewById(R.id.cardManageStorage);
        cardRecycleBin = findViewById(R.id.cardRecycleBin);
        cardSafeFolder = findViewById(R.id.cardSafeFolder);
        tvFavoritesSummary = findViewById(R.id.tvFavoritesSummary);
        tvRecycleBinSummary = findViewById(R.id.tvRecycleBinSummary);
        tvSafeFolderSummary = findViewById(R.id.tvSafeFolderSummary);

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

        bottomBarSafeFolder = findViewById(R.id.bottomBarSafeFolder);
        btnSafeMoveOut = findViewById(R.id.btnSafeMoveOut);
        btnSafeDelete = findViewById(R.id.btnSafeDelete);
        btnSafeChangePin = findViewById(R.id.btnSafeChangePin);

        bottomBarFavorites = findViewById(R.id.bottomBarFavorites);
        btnFavRemove = findViewById(R.id.btnFavRemove);
        btnFavClearAll = findViewById(R.id.btnFavClearAll);

        bottomBarDuplicates = findViewById(R.id.bottomBarDuplicates);
        btnDupKeepOne = findViewById(R.id.btnDupKeepOne);
        btnDupDelete = findViewById(R.id.btnDupDelete);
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
            if (screenMode == ScreenMode.SAFE_FOLDER) {
                toastAndSpeak("Search is disabled inside private Safe folder");
                return;
            }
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

        cbSelectAll.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (ignoreSelectAllCheck) return;
            adapter.selectAllInCurrentView(isChecked);
            DiagnosticLogger.logBtn("Select All Current View: " + isChecked + " (" + adapter.getSelectedCount() + ")");
            updateBars();
            announce(isChecked
                    ? "Selected all " + adapter.getSelectedCount() + " items in current view"
                    : "All items unselected");
        });

        btnSelCloseTop.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Selection > Close");
            adapter.clearSelection();
            updateBars();
            announce("Selection cancelled");
        });

        // Home Categories & Utilities
        catDownloads.setOnClickListener(v -> openCategoryDefaultStorage(FileUtils.CAT_DOWNLOADS, "Downloads"));
        catDocs.setOnClickListener(v -> openCategoryDefaultStorage(FileUtils.CAT_DOCS, "Docs"));
        catImages.setOnClickListener(v -> openCategoryDefaultStorage(FileUtils.CAT_IMAGES, "Images"));
        catAudio.setOnClickListener(v -> openCategoryDefaultStorage(FileUtils.CAT_AUDIO, "Audio"));
        catVideos.setOnClickListener(v -> openCategoryDefaultStorage(FileUtils.CAT_VIDEOS, "Videos"));
        catInstallFiles.setOnClickListener(v -> openCategoryDefaultStorage(FileUtils.CAT_INSTALL, "Install files"));
        cardRecentFiles.setOnClickListener(v -> openCategoryDefaultStorage(FileUtils.CAT_RECENT, "Recent files"));

        catApps.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Home > Apps");
            startActivity(new Intent(this, AppsActivity.class));
        });

        cardFavorites.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Home > Favorites");
            openFavorites();
        });

        cardManageStorage.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Home > Manage storage");
            selectedCategoryStorage = getDefaultInternalStorage();
            openManageStorage();
        });

        cardRecycleBin.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Home > Recycle bin");
            openRecycleBin();
        });

        cardSafeFolder.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Home > Safe folder");
            requestSafeFolderAccess(this::openSafeFolderUnlocked);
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

        // Safe Folder Bottom Bar
        btnSafeMoveOut.setOnClickListener(v -> moveSelectedOutOfSafeFolder());
        btnSafeDelete.setOnClickListener(v -> deleteSelectedPermanentlyFromSafeFolder());
        btnSafeChangePin.setOnClickListener(v -> showChangePinDialog());

        // Favorites Bottom Bar
        btnFavRemove.setOnClickListener(v -> removeSelectedFromFavorites());
        btnFavClearAll.setOnClickListener(v -> confirmClearAllFavorites());

        // Duplicates Bottom Bar
        btnDupKeepOne.setOnClickListener(v -> autoSelectDuplicateExtras());
        btnDupDelete.setOnClickListener(v -> confirmDeleteSelected());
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
        if (screenMode == ScreenMode.DUPLICATES) {
            openManageStorage();
            return;
        }
        if (screenMode == ScreenMode.FOLDER && currentDir != null) {
            List<FileUtils.StorageVolumeInfo> volumes = FileUtils.getStorageVolumes(this);
            for (FileUtils.StorageVolumeInfo vol : volumes) {
                if (currentDir.getAbsolutePath().equals(vol.root.getAbsolutePath())) {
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

    private FileUtils.StorageVolumeInfo getDefaultInternalStorage() {
        List<FileUtils.StorageVolumeInfo> volumes = FileUtils.getStorageVolumes(this);
        if (!volumes.isEmpty()) return volumes.get(0);
        return new FileUtils.StorageVolumeInfo(
                Environment.getExternalStorageDirectory(), "Internal storage", FileUtils.STORAGE_INTERNAL);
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
    // HOME SCREEN (Exact Samsung-Match Storage + Favorites + Utilities)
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
        categoryStorageBar.setVisibility(View.GONE);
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
        cardFavorites.setVisibility(AppPrefs.isHomeItemVisible(this, AppPrefs.KEY_HOME_FAVORITES) ? View.VISIBLE : View.GONE);
        sectionUtilities.setVisibility(AppPrefs.isHomeItemVisible(this, AppPrefs.KEY_HOME_UTILITIES) ? View.VISIBLE : View.GONE);

        String favSummary = FavoritesManager.getSummaryText(this);
        tvFavoritesSummary.setText(favSummary);
        cardFavorites.setContentDescription("Favorites, " + favSummary);

        String binSummary = RecycleBinManager.getSummaryText(this);
        tvRecycleBinSummary.setText(binSummary);
        cardRecycleBin.setContentDescription("Recycle bin, " + binSummary);

        String safeSummary = SafeFolderManager.getSummaryText(this);
        tvSafeFolderSummary.setText(safeSummary);
        cardSafeFolder.setContentDescription("Safe folder, " + safeSummary);

        storageCardsContainer.removeAllViews();
        List<FileUtils.StorageVolumeInfo> volumes = FileUtils.getStorageVolumes(this);
        LayoutInflater inflater = LayoutInflater.from(this);

        for (FileUtils.StorageVolumeInfo vol : volumes) {
            View card = inflater.inflate(R.layout.item_storage_card, storageCardsContainer, false);
            TextView tvTitle = card.findViewById(R.id.tvStorageTitle);
            TextView tvPercent = card.findViewById(R.id.tvStoragePercent);
            ProgressBar bar = card.findViewById(R.id.progressStorage);
            TextView tvStats = card.findViewById(R.id.tvStorageStats);

            FileUtils.StorageSpaceInfo space = FileUtils.getAccurateStorageSpace(this, vol);
            String pctText = space.usedPercent + "% used";
            String statsText = FileUtils.formatDecimalSize(space.usedBytes) + " used / "
                    + FileUtils.formatDecimalSize(space.totalBytes) + " • "
                    + FileUtils.formatDecimalSize(space.freeBytes) + " free";

            tvTitle.setText(vol.label);
            tvPercent.setText(pctText);
            bar.setProgress(space.usedPercent);
            tvStats.setText(statsText);
            card.setContentDescription(vol.label + ", " + pctText + ", "
                    + FileUtils.formatDecimalSize(space.usedBytes) + " used of "
                    + FileUtils.formatDecimalSize(space.totalBytes) + ", "
                    + FileUtils.formatDecimalSize(space.freeBytes) + " free");

            card.setOnClickListener(v -> {
                DiagnosticLogger.logBtn("Home > " + vol.label);
                if (!hasStoragePermission()) {
                    toastAndSpeak("Please allow All Files Access permission first");
                    requestStoragePermission();
                    return;
                }
                loadDirectory(vol.root, true);
            });
            storageCardsContainer.addView(card);
        }
    }

    // ==========================================
    // FAVORITES / STARRED SCREEN
    // ==========================================

    private void openFavorites() {
        screenMode = ScreenMode.FAVORITES;
        currentDir = null;
        currentCategory = null;
        isSearchActive = false;
        adapter.clearSelection();

        tvHeaderTitle.setText("Favorites");
        btnHeaderBack.setVisibility(View.VISIBLE);
        tvSubPath.setText("Quick access to starred folders and files");
        tvSubPath.setVisibility(View.VISIBLE);
        categoryStorageBar.setVisibility(View.GONE);

        homeDashboardContainer.setVisibility(View.GONE);
        manageStorageContainer.setVisibility(View.GONE);
        rvFiles.setVisibility(View.VISIBLE);
        tvEmptyState.setVisibility(View.GONE);
        loadFavorites();
    }

    private void loadFavorites() {
        executor.execute(() -> {
            List<FileItem> items = FavoritesManager.getFavoriteFileItems(this);
            mainHandler.post(() -> {
                adapter.setItems(items);
                tvSubPath.setText(items.size() + (items.size() == 1 ? " starred item" : " starred items"));
                tvEmptyState.setText("No favorites yet.\nLong press any folder or file and tap More > Add to Favorites.");
                tvEmptyState.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
                rvFiles.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
                updateBars();
                DiagnosticLogger.logOk("Favorites", "Loaded " + items.size() + " starred item(s)");
            });
        });
    }

    private void removeSelectedFromFavorites() {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) {
            toastAndSpeak("Select items to remove from Favorites");
            return;
        }
        DiagnosticLogger.logBtn("Favorites > Remove (" + selected.size() + ")");
        for (File f : selected) {
            FavoritesManager.remove(this, f);
        }
        adapter.clearSelection();
        toastAndSpeak(selected.size() + " item(s) removed from Favorites");
        loadFavorites();
    }

    private void confirmClearAllFavorites() {
        new AlertDialog.Builder(this)
                .setTitle("Clear all Favorites?")
                .setMessage("Remove all items from Favorites list? Original files will NOT be deleted.")
                .setPositiveButton("Clear all", (d, w) -> {
                    FavoritesManager.clearAll(this);
                    adapter.clearSelection();
                    DiagnosticLogger.logOk("Favorites", "Cleared all favorites");
                    toastAndSpeak("Favorites cleared");
                    loadFavorites();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==========================================
    // DUPLICATE FILES FINDER (Exact Size + SHA-256)
    // ==========================================

    private void openDuplicateFiles() {
        DiagnosticLogger.logBtn("ManageStorage > Duplicate files");
        if (!hasStoragePermission()) {
            toastAndSpeak("Please allow All Files Access permission first");
            requestStoragePermission();
            return;
        }
        activeTaskCancel.set(true);
        activeTaskCancel = new AtomicBoolean(false);
        final AtomicBoolean cancelFlag = activeTaskCancel;

        if (selectedCategoryStorage == null || !selectedCategoryStorage.root.exists()) {
            selectedCategoryStorage = getDefaultInternalStorage();
        }
        final FileUtils.StorageVolumeInfo activeStorage = selectedCategoryStorage;

        adapter.clearSelection();
        screenMode = ScreenMode.DUPLICATES;
        currentDir = null;
        currentCategory = null;

        tvHeaderTitle.setText("Duplicate files");
        btnHeaderBack.setVisibility(View.VISIBLE);
        tvSubPath.setText("Scanning " + activeStorage.label + " for exact duplicates...");
        tvSubPath.setVisibility(View.VISIBLE);
        populateCategoryStorageBar(this::openDuplicateFiles);

        homeDashboardContainer.setVisibility(View.GONE);
        manageStorageContainer.setVisibility(View.GONE);
        rvFiles.setVisibility(View.GONE);
        tvEmptyState.setVisibility(View.VISIBLE);
        tvEmptyState.setText("Scanning for exact duplicate files...");
        updateBars();
        announce("Scanning for duplicate files");

        final boolean showMessenger = AppPrefs.isShowMessengerMedia(this);
        executor.execute(() -> {
            List<FileItem> dups = FileUtils.findDuplicateFiles(
                    this, activeStorage.root, showMessenger, cancelFlag);
            if (cancelFlag.get()) return;

            long wastedBytes = 0L;
            Set<String> seenGroups = new HashSet<>();
            for (FileItem fi : dups) {
                if (fi.trashId != null) {
                    if (seenGroups.contains(fi.trashId)) {
                        wastedBytes += fi.size;
                    } else {
                        seenGroups.add(fi.trashId);
                    }
                }
            }
            final int groupCount = seenGroups.size();
            final long finalWasted = wastedBytes;

            mainHandler.post(() -> {
                adapter.setItems(dups);
                if (dups.isEmpty()) {
                    tvSubPath.setText(activeStorage.label + " • No duplicate files found");
                    tvEmptyState.setText("No duplicate files found on " + activeStorage.label);
                    tvEmptyState.setVisibility(View.VISIBLE);
                    rvFiles.setVisibility(View.GONE);
                } else {
                    String summary = activeStorage.label + " • " + groupCount + " groups ("
                            + dups.size() + " files • " + FileUtils.formatSize(finalWasted) + " extra)";
                    tvSubPath.setText(summary);
                    tvEmptyState.setVisibility(View.GONE);
                    rvFiles.setVisibility(View.VISIBLE);
                }
                updateBars();
                DiagnosticLogger.logOk("Duplicates", "Found " + groupCount + " groups (" + dups.size() + " files)");
                announce(dups.isEmpty()
                        ? "No duplicate files found"
                        : ("Found " + groupCount + " duplicate groups, " + FileUtils.formatSize(finalWasted) + " can be cleaned"));
            });
        });
    }

    private void autoSelectDuplicateExtras() {
        List<FileItem> items = adapter.getItems();
        if (items.isEmpty()) {
            toastAndSpeak("No duplicate files to select");
            return;
        }
        Set<String> keptGroups = new HashSet<>();
        Set<String> extraPaths = new HashSet<>();
        int skippedLocked = 0;

        for (FileItem fi : items) {
            String g = fi.trashId;
            if (g == null) continue;
            if (!keptGroups.contains(g)) {
                // Keep first (oldest/original) copy unchecked!
                keptGroups.add(g);
            } else {
                if (LockManager.isProtected(this, fi.file)) {
                    skippedLocked++;
                } else {
                    extraPaths.add(fi.file.getAbsolutePath());
                }
            }
        }
        adapter.setSelectedPaths(extraPaths);
        updateBars();
        String msg = "Auto-selected " + extraPaths.size() + " extra duplicate copies, keeping 1 original per group"
                + (skippedLocked > 0 ? (". " + skippedLocked + " locked skipped.") : "");
        DiagnosticLogger.logBtn("Duplicates > Keep 1 Auto-select (" + extraPaths.size() + ")");
        toastAndSpeak(msg);
    }

    // ==========================================
    // 4-DIGIT PIN PRIVATE SAFE FOLDER
    // ==========================================

    private EditText createPinInput(String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        et.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
        return et;
    }

    private void requestSafeFolderAccess(Runnable onUnlocked) {
        if (!SafeFolderManager.hasPin(this)) {
            showCreatePinDialog(onUnlocked);
        } else {
            showVerifyPinDialog(onUnlocked);
        }
    }

    private void showCreatePinDialog(Runnable onCreated) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, 0);

        TextView note = new TextView(this);
        note.setText("Create a 4-digit PIN for your private Safe folder. Files moved here stay hidden from Gallery and other file managers. Remember to move files out before uninstalling the app.");
        note.setTextSize(13f);
        EditText etPin1 = createPinInput("Enter 4-digit PIN");
        EditText etPin2 = createPinInput("Confirm 4-digit PIN");

        box.addView(note);
        box.addView(etPin1);
        box.addView(etPin2);

        new AlertDialog.Builder(this)
                .setTitle("Set 4-Digit Safe Folder PIN")
                .setView(box)
                .setPositiveButton("Save PIN", (d, w) -> {
                    String p1 = etPin1.getText().toString().trim();
                    String p2 = etPin2.getText().toString().trim();
                    if (!p1.matches("\\d{4}")) {
                        toastAndSpeak("PIN must be exactly 4 digits");
                        return;
                    }
                    if (!p1.equals(p2)) {
                        toastAndSpeak("PINs do not match. Try again.");
                        return;
                    }
                    if (SafeFolderManager.setPin(this, p1)) {
                        DiagnosticLogger.logOk("SafeFolder", "4-digit PIN created");
                        toastAndSpeak("Safe folder PIN set successfully");
                        if (onCreated != null) onCreated.run();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showVerifyPinDialog(Runnable onSuccess) {
        EditText etPin = createPinInput("Enter 4-digit PIN");
        new AlertDialog.Builder(this)
                .setTitle("Unlock Safe Folder")
                .setView(wrapInput(etPin))
                .setPositiveButton("Unlock", (d, w) -> {
                    String entered = etPin.getText().toString().trim();
                    if (SafeFolderManager.verifyPin(this, entered)) {
                        DiagnosticLogger.logOk("SafeFolder", "Unlocked with valid PIN");
                        if (onSuccess != null) onSuccess.run();
                    } else {
                        DiagnosticLogger.logError("SafeFolder", "Incorrect PIN attempt");
                        toastAndSpeak("Incorrect 4-digit PIN");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showChangePinDialog() {
        DiagnosticLogger.logBtn("SafeFolder > Change PIN");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, 0);

        EditText etOld = createPinInput("Current 4-digit PIN");
        EditText etNew1 = createPinInput("New 4-digit PIN");
        EditText etNew2 = createPinInput("Confirm new 4-digit PIN");
        box.addView(etOld);
        box.addView(etNew1);
        box.addView(etNew2);

        new AlertDialog.Builder(this)
                .setTitle("Change Safe Folder PIN")
                .setView(box)
                .setPositiveButton("Update PIN", (d, w) -> {
                    String oldPin = etOld.getText().toString().trim();
                    String n1 = etNew1.getText().toString().trim();
                    String n2 = etNew2.getText().toString().trim();
                    if (!SafeFolderManager.verifyPin(this, oldPin)) {
                        toastAndSpeak("Current PIN is incorrect");
                        return;
                    }
                    if (!n1.matches("\\d{4}")) {
                        toastAndSpeak("New PIN must be exactly 4 digits");
                        return;
                    }
                    if (!n1.equals(n2)) {
                        toastAndSpeak("New PINs do not match");
                        return;
                    }
                    SafeFolderManager.setPin(this, n1);
                    DiagnosticLogger.logOk("SafeFolder", "PIN updated");
                    toastAndSpeak("Safe folder PIN updated successfully");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openSafeFolderUnlocked() {
        screenMode = ScreenMode.SAFE_FOLDER;
        currentDir = null;
        currentCategory = null;
        isSearchActive = false;
        adapter.clearSelection();

        tvHeaderTitle.setText("Safe folder");
        btnHeaderBack.setVisibility(View.VISIBLE);
        tvSubPath.setText("Private vault • Move files out before uninstalling app");
        tvSubPath.setVisibility(View.VISIBLE);
        categoryStorageBar.setVisibility(View.GONE);

        homeDashboardContainer.setVisibility(View.GONE);
        manageStorageContainer.setVisibility(View.GONE);
        rvFiles.setVisibility(View.VISIBLE);
        tvEmptyState.setVisibility(View.GONE);
        loadSafeFolder();
        announce("Safe folder unlocked");
    }

    private void loadSafeFolder() {
        executor.execute(() -> {
            List<FileItem> items = SafeFolderManager.getVaultFileItems(this);
            String summary = SafeFolderManager.getSummaryText(this);
            mainHandler.post(() -> {
                adapter.setItems(items);
                tvSubPath.setText(summary + " • Move out before uninstalling");
                tvEmptyState.setText("Safe folder is empty.\nLong press any file or folder and tap More > Move to Safe folder.");
                tvEmptyState.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
                rvFiles.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
                updateBars();
                DiagnosticLogger.logOk("SafeFolder", "Loaded " + items.size() + " private item(s)");
            });
        });
    }

    private void moveSelectedIntoSafeFolder(List<File> selected) {
        if (selected.isEmpty()) return;
        Runnable doMove = () -> {
            adapter.clearSelection();
            updateBars();
            final AtomicBoolean cancelFlag = new AtomicBoolean(false);
            AlertDialog progress = createProgressDialog("Moving to Safe folder", "Securing " + selected.size() + " item(s)...", cancelFlag);
            progress.show();

            executor.execute(() -> {
                int moved = 0;
                for (File f : selected) {
                    if (cancelFlag.get()) break;
                    if (SafeFolderManager.moveIntoVault(this, f)) moved++;
                }
                final int done = moved;
                mainHandler.post(() -> {
                    progress.dismiss();
                    DiagnosticLogger.logOk("SafeFolder", "Moved " + done + " item(s) into private vault");
                    toastAndSpeak(done + " item(s) locked in Safe folder");
                    reloadCurrentView();
                });
            });
        };

        if (!SafeFolderManager.hasPin(this)) {
            showCreatePinDialog(doMove);
        } else {
            doMove.run();
        }
    }

    private void moveSelectedOutOfSafeFolder() {
        List<FileItem> selected = adapter.getSelectedItems();
        if (selected.isEmpty()) {
            toastAndSpeak("Select items to move out and unlock");
            return;
        }
        DiagnosticLogger.logBtn("SafeFolder > Move out (" + selected.size() + ")");
        executor.execute(() -> {
            int ok = 0;
            for (FileItem item : selected) {
                if (item.trashId != null && SafeFolderManager.moveOutById(this, item.trashId)) ok++;
            }
            final int unlocked = ok;
            mainHandler.post(() -> {
                adapter.clearSelection();
                DiagnosticLogger.logOk("SafeFolder", "Moved out " + unlocked + " item(s) to original folder");
                toastAndSpeak(unlocked + " item(s) unlocked and restored to original folder");
                loadSafeFolder();
            });
        });
    }

    private void deleteSelectedPermanentlyFromSafeFolder() {
        List<FileItem> selected = adapter.getSelectedItems();
        if (selected.isEmpty()) {
            toastAndSpeak("Select items to delete");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Delete permanently?")
                .setMessage("Permanently delete " + selected.size() + " item(s) from Safe folder? This cannot be undone.")
                .setPositiveButton("Delete", (d, w) -> executor.execute(() -> {
                    int ok = 0;
                    for (FileItem item : selected) {
                        if (item.trashId != null && SafeFolderManager.deletePermanentlyById(this, item.trashId)) ok++;
                    }
                    final int removed = ok;
                    mainHandler.post(() -> {
                        adapter.clearSelection();
                        DiagnosticLogger.logOk("SafeFolder", "Deleted " + removed + " item(s) permanently");
                        toastAndSpeak(removed + " item(s) deleted permanently");
                        loadSafeFolder();
                    });
                }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==========================================
    // FOLDER & CATEGORY LOADING (With Folder Size Calculator & Per-Category Messenger Switch)
    // ==========================================

    private void loadDirectory(File dir, boolean announceOpen) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) {
            DiagnosticLogger.logError("Browse", "Invalid directory");
            showHomeScreen();
            return;
        }
        adapter.clearSelection();
        screenMode = ScreenMode.FOLDER;
        currentDir = dir;
        currentCategory = null;
        isSearchActive = false;

        List<FileUtils.StorageVolumeInfo> volumes = FileUtils.getStorageVolumes(this);
        String matchedRootLabel = null;
        String baseSubPath = dir.getAbsolutePath();
        for (FileUtils.StorageVolumeInfo vol : volumes) {
            String vp = vol.root.getAbsolutePath();
            if (dir.getAbsolutePath().equals(vp)) {
                matchedRootLabel = vol.label;
                baseSubPath = vol.label;
                break;
            } else if (dir.getAbsolutePath().startsWith(vp + File.separator)) {
                baseSubPath = dir.getAbsolutePath().replace(vp, vol.label);
                break;
            }
        }
        final String title = (matchedRootLabel != null) ? matchedRootLabel : dir.getName();
        final String displaySubPath = baseSubPath;

        tvHeaderTitle.setText(title);
        btnHeaderBack.setVisibility(View.VISIBLE);
        tvSubPath.setText(displaySubPath);
        tvSubPath.setVisibility(View.VISIBLE);
        categoryStorageBar.setVisibility(View.GONE);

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
            long totalFileBytes = FileUtils.sumItemsSize(list);

            mainHandler.post(() -> {
                adapter.setItems(list);
                String sizePart = totalFileBytes > 0 ? (" • " + FileUtils.formatSize(totalFileBytes)) : "";
                String summaryLine = displaySubPath + " • " + list.size() + " items" + sizePart;
                tvSubPath.setText(summaryLine);
                tvEmptyState.setText("This folder is empty");
                tvEmptyState.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                rvFiles.setVisibility(list.isEmpty() ? View.GONE : View.VISIBLE);
                DiagnosticLogger.logOk("Folder", "Loaded " + title + " (" + list.size() + " items" + sizePart + ")");
                if (announceOpen) announce(title + ", " + list.size() + " items" + sizePart);
            });
        });
    }

    private void calculateCurrentFolderSizes() {
        List<FileItem> current = new ArrayList<>(adapter.getItems());
        if (current.isEmpty()) return;
        toastAndSpeak("Calculating folder sizes...");
        executor.execute(() -> {
            List<FileItem> updated = new ArrayList<>();
            long grandTotal = 0L;
            for (FileItem fi : current) {
                if (fi.isDirectory) {
                    long fSize = FileUtils.calculateSize(fi.file);
                    grandTotal += fSize;
                    String sub = fi.childCount + (fi.childCount == 1 ? " item • " : " items • ")
                            + FileUtils.formatSize(fSize) + " • " + FileUtils.formatDate(fi.lastModified);
                    updated.add(new FileItem(fi.file, fi.name, sub, null));
                } else {
                    grandTotal += fi.size;
                    updated.add(fi);
                }
            }
            final long fTotal = grandTotal;
            mainHandler.post(() -> {
                adapter.setItems(updated);
                tvSubPath.setText((currentDir != null ? currentDir.getName() : "Folder")
                        + " • " + updated.size() + " items • Total " + FileUtils.formatSize(fTotal));
                DiagnosticLogger.logOk("FolderSizes", "Calculated total " + FileUtils.formatSize(fTotal));
                toastAndSpeak("Folder sizes calculated. Total " + FileUtils.formatSize(fTotal));
            });
        });
    }

    private void openCategoryDefaultStorage(String category, String title) {
        selectedCategoryStorage = getDefaultInternalStorage();
        openCategory(category, title);
    }

    private void populateCategoryStorageBar(Runnable onSwitch) {
        List<FileUtils.StorageVolumeInfo> volumes = FileUtils.getStorageVolumes(this);
        if (volumes.size() <= 1) {
            categoryStorageBar.setVisibility(View.GONE);
            return;
        }
        if (selectedCategoryStorage == null) {
            selectedCategoryStorage = volumes.get(0);
        }

        categoryStorageBar.setVisibility(View.VISIBLE);
        categoryStorageChips.removeAllViews();

        for (FileUtils.StorageVolumeInfo vol : volumes) {
            boolean active = selectedCategoryStorage != null
                    && selectedCategoryStorage.root.getAbsolutePath().equals(vol.root.getAbsolutePath());
            Button chip = new Button(this);
            chip.setText(vol.label);
            chip.setAllCaps(false);
            chip.setBackgroundResource(active ? R.drawable.bg_pill_btn : R.drawable.bg_bottom_btn);
            chip.setTextColor(ContextCompat.getColor(this,
                    active ? R.color.text_on_accent : R.color.text_primary));
            chip.setTextSize(12f);
            chip.setContentDescription(vol.label + (active ? ", Selected" : ", Tap to view"));
            int padH = (int) (12 * getResources().getDisplayMetrics().density);
            chip.setPadding(padH, 0, padH, 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (int) (42 * getResources().getDisplayMetrics().density));
            lp.setMarginEnd((int) (6 * getResources().getDisplayMetrics().density));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                selectedCategoryStorage = vol;
                DiagnosticLogger.logBtn("Storage Filter > " + vol.label);
                onSwitch.run();
            });
            categoryStorageChips.addView(chip);
        }
    }

    private String messengerCategoryNoun(String cat) {
        if (FileUtils.CAT_AUDIO.equals(cat)) return "audio";
        if (FileUtils.CAT_VIDEOS.equals(cat)) return "videos";
        if (FileUtils.CAT_IMAGES.equals(cat)) return "images";
        if (FileUtils.CAT_DOCS.equals(cat)) return "docs";
        if (FileUtils.CAT_RECENT.equals(cat)) return "recent media";
        return "media";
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

        if (selectedCategoryStorage == null || !selectedCategoryStorage.root.exists()) {
            selectedCategoryStorage = getDefaultInternalStorage();
        }
        final FileUtils.StorageVolumeInfo activeStorage = selectedCategoryStorage;

        adapter.clearSelection();
        screenMode = ScreenMode.CATEGORY;
        currentCategory = category;
        currentCategoryTitle = title;
        currentDir = FileUtils.CAT_DOWNLOADS.equals(category)
                ? new File(activeStorage.root, Environment.DIRECTORY_DOWNLOADS)
                : null;
        isSearchActive = false;

        tvHeaderTitle.setText(title);
        btnHeaderBack.setVisibility(View.VISIBLE);
        tvSubPath.setText(activeStorage.label + " • Loading...");
        tvSubPath.setVisibility(View.VISIBLE);
        populateCategoryStorageBar(() -> openCategory(category, title));

        homeDashboardContainer.setVisibility(View.GONE);
        manageStorageContainer.setVisibility(View.GONE);
        rvFiles.setVisibility(View.GONE);
        tvEmptyState.setVisibility(View.VISIBLE);
        tvEmptyState.setText("Loading " + title + " from " + activeStorage.label + "...");
        updateBars();

        final boolean showHidden = AppPrefs.isShowHidden(this);
        final boolean showMessenger = AppPrefs.isShowMessengerMediaForCategory(this, category);

        executor.execute(() -> {
            List<FileItem> list = FileUtils.scanCategory(
                    this, activeStorage.root, category, showHidden, showMessenger, cancelFlag);
            if (cancelFlag.get()) return;
            if (!FileUtils.CAT_RECENT.equals(category) && !FileUtils.CAT_LARGE.equals(category)) {
                sortFileItems(list);
            }
            long totalBytes = FileUtils.sumItemsSize(list);
            final String totalSizeStr = FileUtils.formatSize(totalBytes);

            mainHandler.post(() -> {
                adapter.setItems(list);
                String summaryLine = activeStorage.label + " • " + list.size()
                        + (list.size() == 1 ? " item • " : " items • ") + totalSizeStr;
                tvSubPath.setText(summaryLine);
                tvSubPath.setContentDescription(title + ", " + summaryLine);
                tvEmptyState.setText("No files in " + title + " (" + activeStorage.label + ")");
                tvEmptyState.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                rvFiles.setVisibility(list.isEmpty() ? View.GONE : View.VISIBLE);
                DiagnosticLogger.logOk("Category", title + " loaded (" + summaryLine + ", Messenger=" + showMessenger + ")");
                announce(title + ", " + summaryLine);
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

        if (selectedCategoryStorage == null || !selectedCategoryStorage.root.exists()) {
            selectedCategoryStorage = getDefaultInternalStorage();
        }
        final FileUtils.StorageVolumeInfo activeStorage = selectedCategoryStorage;

        adapter.clearSelection();
        screenMode = ScreenMode.MANAGE_STORAGE;
        currentDir = null;
        currentCategory = null;

        tvHeaderTitle.setText("Manage storage");
        btnHeaderBack.setVisibility(View.VISIBLE);
        tvSubPath.setText("Analyzing " + activeStorage.label + "...");
        tvSubPath.setVisibility(View.VISIBLE);
        populateCategoryStorageBar(this::openManageStorage);

        homeDashboardContainer.setVisibility(View.GONE);
        rvFiles.setVisibility(View.GONE);
        manageStorageContainer.setVisibility(View.VISIBLE);
        tvEmptyState.setVisibility(View.GONE);
        manageStorageItems.removeAllViews();
        updateBars();

        final boolean showMessenger = AppPrefs.isShowMessengerMedia(this);
        executor.execute(() -> {
            FileUtils.StorageAnalysis stats = FileUtils.analyzeStorage(
                    this, activeStorage.root, showMessenger, cancelFlag);
            if (cancelFlag.get()) return;
            FileUtils.StorageSpaceInfo space = FileUtils.getAccurateStorageSpace(this, activeStorage);

            mainHandler.post(() -> {
                tvSubPath.setText(activeStorage.label + " • "
                        + FileUtils.formatDecimalSize(space.usedBytes) + " used / "
                        + FileUtils.formatDecimalSize(space.totalBytes) + " • "
                        + FileUtils.formatDecimalSize(space.freeBytes) + " free");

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
                addAnalyzerRow("Duplicate files", "Find exact duplicate copies (SHA-256)", "Tap to scan",
                        this::openDuplicateFiles);
                addAnalyzerRow("Empty folders", stats.emptyFoldersCount + " folders", "Tap to clean",
                        () -> openCategory(FileUtils.CAT_EMPTY, "Empty folders"));

                DiagnosticLogger.logOk("Manage Storage", "Analyzed " + activeStorage.label);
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
        tvSubPath.setText(RecycleBinManager.getSummaryText(this));
        tvSubPath.setVisibility(View.VISIBLE);
        categoryStorageBar.setVisibility(View.GONE);

        homeDashboardContainer.setVisibility(View.GONE);
        manageStorageContainer.setVisibility(View.GONE);
        rvFiles.setVisibility(View.VISIBLE);
        tvEmptyState.setVisibility(View.GONE);
        loadRecycleBin();
    }

    private void loadRecycleBin() {
        executor.execute(() -> {
            List<FileItem> items = RecycleBinManager.getTrashFileItems(this);
            String summary = RecycleBinManager.getSummaryText(this);
            mainHandler.post(() -> {
                adapter.setItems(items);
                tvSubPath.setText(summary);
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

        if (screenMode == ScreenMode.SAFE_FOLDER) {
            if (item.isDirectory) {
                new AlertDialog.Builder(this)
                        .setTitle(item.name)
                        .setItems(new String[]{"Move out (Unlock to original folder)", "Delete permanently"}, (d, which) -> {
                            if (which == 0) {
                                boolean ok = SafeFolderManager.moveOutById(this, item.trashId);
                                toastAndSpeak(ok ? "Unlocked " + item.name : "Unlock failed");
                                loadSafeFolder();
                            } else {
                                boolean ok = SafeFolderManager.deletePermanentlyById(this, item.trashId);
                                toastAndSpeak(ok ? "Deleted permanently" : "Delete failed");
                                loadSafeFolder();
                            }
                        })
                        .show();
                return;
            }
            if (FileUtils.isAudio(item.file)) {
                openingChildViewer = true;
                openMediaPlayer(item.file, false);
                return;
            }
            if (FileUtils.isVideo(item.file)) {
                openingChildViewer = true;
                openMediaPlayer(item.file, true);
                return;
            }
            if (FileUtils.isImage(item.file)) {
                openingChildViewer = true;
                openImageViewer(item.file);
                return;
            }
            if (FileUtils.isCodeOrText(item.file)) {
                openingChildViewer = true;
                Intent i = new Intent(this, CodeEditorActivity.class);
                i.putExtra(CodeEditorActivity.EXTRA_FILE_PATH, item.file.getAbsolutePath());
                startActivity(i);
                return;
            }
            new AlertDialog.Builder(this)
                    .setTitle(item.name)
                    .setItems(new String[]{"Open file", "Move out (Unlock to original folder)", "Delete permanently"}, (d, which) -> {
                        if (which == 0) {
                            openingChildViewer = true;
                            openFileWithSystem(item.file);
                        } else if (which == 1) {
                            boolean ok = SafeFolderManager.moveOutById(this, item.trashId);
                            toastAndSpeak(ok ? "Unlocked " + item.name : "Unlock failed");
                            loadSafeFolder();
                        } else {
                            boolean ok = SafeFolderManager.deletePermanentlyById(this, item.trashId);
                            toastAndSpeak(ok ? "Deleted permanently" : "Delete failed");
                            loadSafeFolder();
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

        if (destAction != DestAction.NONE) {
            announce("Open a folder or tap " + btnDestConfirm.getText());
            return;
        }

        if (FileUtils.isSupportedArchive(item.file)) {
            DiagnosticLogger.logBtn("Tap Archive > " + item.name);
            showExtractArchiveDialog(item.file);
            return;
        }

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
        boolean inSafe = (screenMode == ScreenMode.SAFE_FOLDER);
        boolean inFav = (screenMode == ScreenMode.FAVORITES);
        boolean inDup = (screenMode == ScreenMode.DUPLICATES);

        normalHeaderBar.setVisibility(sel ? View.GONE : View.VISIBLE);
        selectionHeaderBar.setVisibility(sel ? View.VISIBLE : View.GONE);

        if (sel) {
            int count = adapter.getSelectedCount();
            tvSelectedCount.setText(count + " selected");
            ignoreSelectAllCheck = true;
            cbSelectAll.setChecked(adapter.isAllSelected());
            ignoreSelectAllCheck = false;
        }

        destinationTopBar.setVisibility(inDest ? View.VISIBLE : View.GONE);
        bottomBarSelection.setVisibility((sel && !inBin && !inSafe && !inFav && !inDup && !inDest) ? View.VISIBLE : View.GONE);
        bottomBarDestination.setVisibility(inDest ? View.VISIBLE : View.GONE);
        bottomBarRecycleBin.setVisibility(inBin ? View.VISIBLE : View.GONE);
        bottomBarSafeFolder.setVisibility(inSafe ? View.VISIBLE : View.GONE);
        bottomBarFavorites.setVisibility(inFav ? View.VISIBLE : View.GONE);
        bottomBarDuplicates.setVisibility(inDup ? View.VISIBLE : View.GONE);

        boolean anyBottom = bottomBarSelection.getVisibility() == View.VISIBLE
                || bottomBarDestination.getVisibility() == View.VISIBLE
                || bottomBarRecycleBin.getVisibility() == View.VISIBLE
                || bottomBarSafeFolder.getVisibility() == View.VISIBLE
                || bottomBarFavorites.getVisibility() == View.VISIBLE
                || bottomBarDuplicates.getVisibility() == View.VISIBLE;
        bottomDivider.setVisibility(anyBottom ? View.VISIBLE : View.GONE);
    }

    // ==========================================
    // TOP MORE MENU (Home, Safe Folder, Folder, Category-Wise WhatsApp Toggle, Folder Sizes)
    // ==========================================

    private void showTopMoreMenu() {
        if (screenMode == ScreenMode.HOME) {
            String[] items = {
                    "Edit home",
                    "Favorites",
                    "Manage storage",
                    "Recycle bin",
                    "Safe folder",
                    "Settings",
                    "App Description",
                    "Check for Update",
                    "About & Support",
                    "Report (Diagnostics & 24-Feature Test)"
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
                                DiagnosticLogger.logBtn("Home More > Favorites");
                                openFavorites();
                                break;
                            case 2:
                                DiagnosticLogger.logBtn("Home More > Manage storage");
                                selectedCategoryStorage = getDefaultInternalStorage();
                                openManageStorage();
                                break;
                            case 3:
                                DiagnosticLogger.logBtn("Home More > Recycle bin");
                                openRecycleBin();
                                break;
                            case 4:
                                DiagnosticLogger.logBtn("Home More > Safe folder");
                                requestSafeFolderAccess(this::openSafeFolderUnlocked);
                                break;
                            case 5:
                                DiagnosticLogger.logBtn("Home More > Settings");
                                startActivity(new Intent(this, SettingsActivity.class));
                                break;
                            case 6:
                                DiagnosticLogger.logBtn("Home More > App Description");
                                showAppDescriptionDialog();
                                break;
                            case 7:
                                DiagnosticLogger.logBtn("Home More > Check for Update");
                                toastAndSpeak("Checking for updates...");
                                checkFirebaseRemoteConfig(true);
                                break;
                            case 8:
                                DiagnosticLogger.logBtn("Home More > About & Support");
                                showAboutAndSupportDialog();
                                break;
                            case 9:
                                DiagnosticLogger.logBtn("Home More > Report");
                                showDiagnosticReportDialog();
                                break;
                        }
                    })
                    .show();
            return;
        }

        if (screenMode == ScreenMode.SAFE_FOLDER) {
            String[] opts = {"Select", "Change 4-digit PIN", "Safe folder info", "Lock & Exit"};
            new AlertDialog.Builder(this)
                    .setTitle("Safe folder options")
                    .setItems(opts, (d, which) -> {
                        if (which == 0) {
                            adapter.setForceSelectionMode(true);
                            updateBars();
                            announce("Selection mode enabled");
                        } else if (which == 1) {
                            showChangePinDialog();
                        } else if (which == 2) {
                            new AlertDialog.Builder(this)
                                    .setTitle("About Safe Folder")
                                    .setMessage("Files in Safe folder are stored in private app storage and protected by your 4-digit PIN. They are hidden from Gallery and other file managers.\n\nImportant: Move your important files out before uninstalling US File Manager Pro or clearing app data.")
                                    .setPositiveButton("OK", null)
                                    .show();
                        } else {
                            showHomeScreen();
                            announce("Safe folder locked");
                        }
                    })
                    .show();
            return;
        }

        List<String> opts = new ArrayList<>();
        if (screenMode == ScreenMode.FOLDER || screenMode == ScreenMode.CATEGORY
                || screenMode == ScreenMode.RECYCLE_BIN || screenMode == ScreenMode.FAVORITES
                || screenMode == ScreenMode.DUPLICATES) {
            opts.add("Select");
        }
        if (screenMode == ScreenMode.FOLDER || screenMode == ScreenMode.CATEGORY) {
            opts.add("View");
        }
        if (screenMode == ScreenMode.FOLDER) {
            opts.add("Calculate folder sizes");
        }
        String categoryMsgToggleLabel = null;
        if (screenMode == ScreenMode.CATEGORY && !FileUtils.CAT_DOWNLOADS.equals(currentCategory)
                && !FileUtils.CAT_INSTALL.equals(currentCategory)
                && !FileUtils.CAT_LARGE.equals(currentCategory)
                && !FileUtils.CAT_EMPTY.equals(currentCategory)) {
            boolean msgOn = AppPrefs.isShowMessengerMediaForCategory(this, currentCategory);
            categoryMsgToggleLabel = "Show WhatsApp & Messenger " + messengerCategoryNoun(currentCategory)
                    + ": " + (msgOn ? "ON" : "OFF");
            opts.add(categoryMsgToggleLabel);
        }
        if (screenMode == ScreenMode.FOLDER || FileUtils.CAT_DOWNLOADS.equals(currentCategory)) {
            opts.add("Create folder");
            opts.add("Create file");
        }
        if (screenMode != ScreenMode.RECYCLE_BIN) {
            opts.add("Recycle bin");
        }
        opts.add("Settings");

        final String finalMsgLabel = categoryMsgToggleLabel;
        new AlertDialog.Builder(this)
                .setTitle("More options")
                .setItems(opts.toArray(new String[0]), (d, which) -> {
                    String choice = opts.get(which);
                    DiagnosticLogger.logBtn("More > " + choice);
                    if ("Select".equals(choice)) {
                        adapter.setForceSelectionMode(true);
                        updateBars();
                        announce("Selection mode enabled");
                    } else if ("View".equals(choice)) {
                        showSortDialog();
                    } else if ("Calculate folder sizes".equals(choice)) {
                        calculateCurrentFolderSizes();
                    } else if (finalMsgLabel != null && finalMsgLabel.equals(choice)) {
                        boolean next = !AppPrefs.isShowMessengerMediaForCategory(this, currentCategory);
                        AppPrefs.setShowMessengerMediaForCategory(this, currentCategory, next);
                        String noun = messengerCategoryNoun(currentCategory);
                        DiagnosticLogger.logOk("MessengerFilter", noun + "=" + (next ? "ON" : "OFF"));
                        toastAndSpeak("WhatsApp and Messenger " + noun + " " + (next ? "shown" : "hidden"));
                        reloadCurrentView();
                    } else if ("Create folder".equals(choice)) {
                        showCreateFolderDialog();
                    } else if ("Create file".equals(choice)) {
                        showCreateFileDialog();
                    } else if ("Recycle bin".equals(choice)) {
                        openRecycleBin();
                    } else if ("Settings".equals(choice)) {
                        startActivity(new Intent(this, SettingsActivity.class));
                    }
                })
                .show();
    }

    private void showAppDescriptionDialog() {
        final String description =
                "Assalamu Alaikum!\n\n"
                + "Welcome to US File Manager Pro.\n\n"
                + "US File Manager Pro is a fast, clean, and modern Android file manager designed for everyone—with special focus on smooth, effortless navigation for TalkBack and Jieshuo screen reader users. It combines everyday file management, All-in-One Archive tools, a 4-digit PIN Private Safe Folder, In-Place Delete Lock, Favorites, Duplicate Files Finder, a gesture-powered media player, an image viewer, a code editor, and an installed apps manager in one lightweight app.\n\n"
                + "Key Features:\n\n"
                + "1. Clean & Organized Home Screen with Exact Storage Info\n"
                + "Quickly access Downloads, Docs, Images, Audio, Videos, Install files, Apps, and Recent files. Below that, view accurate Internal storage, SD card, and USB storage usage (Total, Used, Free, and Percentage), followed by Favorites, Manage storage, Recycle bin, and Safe folder under Utilities.\n\n"
                + "2. Complete File & Folder Management\n"
                + "- Create Folder & Create File: Create new folders or files (.txt, .lua, .java, .json, .xml, and more) in Internal storage or any folder and open them directly in the built-in Code Editor.\n"
                + "- Select All (Current Folder/Category Only), Move, Copy, Share, Delete, Rename, Batch Rename (rename multiple files together), Open With external apps, Calculate folder sizes, Copy path, and Details with MD5 & SHA-256 verification.\n\n"
                + "3. Favorites & Duplicate Files Finder\n"
                + "- Favorites: Star any important folder or file from More > Add to Favorites for instant 1-tap access from Home > Utilities > Favorites.\n"
                + "- Duplicate Files Finder: Open Manage storage > Duplicate files to find exact duplicate copies on Internal storage, SD card, or USB. Tap Keep 1 (Auto-select) to keep one original safe and clean extra copies into the Recycle bin.\n\n"
                + "4. Dual Privacy & Lock System (4-Digit PIN Safe Folder + In-Place Lock)\n"
                + "- 4-Digit PIN Safe Folder: Move private files or folders into Safe folder to hide them completely from Gallery and other file managers. Unlock with your 4-digit PIN anytime to view/play, Change PIN, or Move out to their original location.\n"
                + "- In-Place Delete Lock: Lock any file or folder in place from More > Lock to prevent accidental deletion, renaming, or moving.\n\n"
                + "5. All-in-One Archive Manager (ZIP, Password ZIP, 7z, TAR, GZ)\n"
                + "- Extract normal ZIP, Password-Protected (AES/ZipCrypto) ZIP, Split ZIP, 7z (with password support), TAR, TAR.GZ, TGZ, and GZ archives.\n"
                + "- Create standard or AES-256 password-protected ZIP archives directly from More > Compress (ZIP).\n\n"
                + "6. Smart Storage Separation & Per-Category WhatsApp/Messenger Filter\n"
                + "- Switch separately between Internal storage, SD card, and USB storage.\n"
                + "- Turn WhatsApp, Telegram, and Messenger media ON or OFF independently inside Audio, Videos, Images, and Docs from each category's More menu (all OFF by default).\n\n"
                + "7. Fast Installed Apps Manager (Play Store & Local APK Tags)\n"
                + "- Quick loading with Play Store and Local APK tags, Single and Multiple selection modes, instant APK sharing, APK backup, and verified Google Play Store link copying.\n\n"
                + "8. Smart Gesture Audio/Video Player, Image Viewer & Code Editor\n"
                + "- Audio & Video Player: Double tap the center to Play/Pause, use Previous and Next at the bottom, and swipe up/down to seek automatically by file length (20s, 30s, 1 min, 2 min, or 3 min). Tap the top More menu for Repeat (Off/One/All), Equalizer (Normal, Bass Boost/DJ, Clear Voice, Loudness), Speed, Background Play, Sleep Timer, Screen Rotate, and Full-Screen Fit.\n"
                + "- Image Viewer: Includes Rotate, Edit, Share, Delete, Details (with resolution), plus Slideshow and Set as Wallpaper in the top More menu.\n"
                + "- Code & Text Editor: View, edit, Save, Copy All, Find & Replace, and Reload text or code files right inside the app.\n\n"
                + "Compatible with Android 7.0 through Android 16 and newer devices across all Android brands.\n\n"
                + "How did you like this app? Please be sure to share your valuable feedback! If you would like any changes or want a new feature added that is possible, please do share your feedback and suggestions.\n\n"
                + "Remember me in your prayers.\n"
                + "Okay, Allah Hafiz!";

        new AlertDialog.Builder(this)
                .setTitle("App Description")
                .setMessage(description)
                .setPositiveButton("Close", null)
                .setNeutralButton("Copy", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText(APP_NAME + " Description", description));
                        toastAndSpeak("Description copied");
                    }
                })
                .show();
    }

    private void showAboutAndSupportDialog() {
        String info = APP_NAME + "\n"
                + "Version: " + getAppVersionName() + "\n"
                + "Device ID: " + getUsDeviceId() + "\n"
                + "Compatible: Android 7.0 to Android 16+ (All Android Brands)\n"
                + "WhatsApp Support: " + SUPPORT_WHATSAPP + "\n\n"
                + "Choose an option below to rate the app, send feedback, or contact support.";

        String[] actions = {
                "Rate App (1 to 5 Stars)",
                "Send Feedback",
                "Contact on WhatsApp (" + SUPPORT_WHATSAPP + ")",
                "Copy Support Number"
        };

        new AlertDialog.Builder(this)
                .setTitle("About & Support")
                .setItems(actions, (d, which) -> {
                    switch (which) {
                        case 0:
                            showRateAppDialog();
                            break;
                        case 1:
                            showSendFeedbackDialog();
                            break;
                        case 2:
                            openInBrowser("https://wa.me/923261421100");
                            break;
                        case 3:
                            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) {
                                cm.setPrimaryClip(ClipData.newPlainText("Support WhatsApp", SUPPORT_WHATSAPP));
                                toastAndSpeak("WhatsApp number copied: " + SUPPORT_WHATSAPP);
                            }
                            break;
                    }
                })
                .setNeutralButton("App Info", (d, w) -> new AlertDialog.Builder(this)
                        .setTitle("About " + APP_NAME)
                        .setMessage(info)
                        .setPositiveButton("OK", null)
                        .show())
                .setNegativeButton("Close", null)
                .show();
    }

    private void showRateAppDialog() {
        final String[] starOptions = {"5 Stars - Excellent", "4 Stars - Good", "3 Stars - Average", "2 Stars - Fair", "1 Star - Needs Improvement"};
        final int[] chosenStars = {5};

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad, pad, 0);

        EditText etComment = new EditText(this);
        etComment.setHint("Write optional comment");
        container.addView(etComment);

        new AlertDialog.Builder(this)
                .setTitle("Rate " + APP_NAME)
                .setSingleChoiceItems(starOptions, 0, (d, which) -> chosenStars[0] = 5 - which)
                .setView(container)
                .setPositiveButton("Submit Rating", (d, w) -> submitFirebaseRating(chosenStars[0], etComment.getText().toString()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showSendFeedbackDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad, pad, 0);

        EditText etName = new EditText(this);
        etName.setHint("Your name (optional)");
        EditText etMsg = new EditText(this);
        etMsg.setHint("Write your feedback or feature suggestion");
        etMsg.setMinLines(3);
        container.addView(etName);
        container.addView(etMsg);

        new AlertDialog.Builder(this)
                .setTitle("Send Feedback")
                .setView(container)
                .setPositiveButton("Send", (d, w) -> submitFirebaseFeedback(
                        etName.getText().toString(),
                        etMsg.getText().toString(),
                        null))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showQuickEditHomeDialog() {
        final String[] labels = {
                "Downloads", "Docs", "Images", "Audio", "Videos",
                "Install files", "Apps", "Recent files", "Favorites", "Utilities"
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
    // SELECTION BOTTOM MORE (Open with, Rename/Batch Rename, Favorites, Lock, Safe folder, Compress, Copy path, Details)
    // ==========================================

    private void showSelectionBottomMoreMenu() {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) return;

        boolean allDirectlyLocked = true;
        boolean allFavorites = true;
        for (File f : selected) {
            if (!LockManager.isDirectlyLocked(this, f)) allDirectlyLocked = false;
            if (!FavoritesManager.isFavorite(this, f)) allFavorites = false;
        }
        final String lockOptionLabel = allDirectlyLocked ? "Unlock (Allow delete)" : "Lock (Protect from delete)";
        final String favOptionLabel = allFavorites ? "Remove from Favorites" : "Add to Favorites";

        List<String> opts = new ArrayList<>();
        if (selected.size() == 1 && !selected.get(0).isDirectory()) {
            opts.add("Open with...");
        }
        if (selected.size() == 1) {
            opts.add("Rename");
        } else {
            opts.add("Batch rename (" + selected.size() + " items)");
        }
        opts.add(favOptionLabel);
        opts.add(lockOptionLabel);
        opts.add("Move to Safe folder (PIN Lock)");
        opts.add("Compress (ZIP)");
        opts.add("Copy path");
        opts.add("Details");

        final boolean unlockMode = allDirectlyLocked;
        final boolean removeFavMode = allFavorites;
        new AlertDialog.Builder(this)
                .setTitle(selected.size() == 1 ? selected.get(0).getName() : selected.size() + " selected")
                .setItems(opts.toArray(new String[0]), (d, which) -> {
                    String choice = opts.get(which);
                    DiagnosticLogger.logBtn("Selection More > " + choice);
                    if ("Open with...".equals(choice)) {
                        adapter.clearSelection();
                        updateBars();
                        openFileWithSystem(selected.get(0));
                    } else if ("Rename".equals(choice)) {
                        showRenameDialog(selected.get(0));
                    } else if (choice.startsWith("Batch rename")) {
                        showBatchRenameDialog(selected);
                    } else if (choice.equals(favOptionLabel)) {
                        for (File f : selected) {
                            if (removeFavMode) FavoritesManager.remove(this, f);
                            else FavoritesManager.add(this, f);
                        }
                        adapter.clearSelection();
                        updateBars();
                        DiagnosticLogger.logOk("Favorites",
                                (removeFavMode ? "Removed " : "Added ") + selected.size() + " item(s)");
                        toastAndSpeak(selected.size() + " item(s) "
                                + (removeFavMode ? "removed from Favorites" : "added to Favorites"));
                    } else if (choice.equals(lockOptionLabel)) {
                        for (File f : selected) {
                            if (unlockMode) LockManager.unlock(this, f);
                            else LockManager.lock(this, f);
                        }
                        adapter.clearSelection();
                        updateBars();
                        adapter.notifyDataSetChanged();
                        DiagnosticLogger.logOk("InPlaceLock",
                                (unlockMode ? "Unlocked " : "Locked ") + selected.size() + " item(s)");
                        toastAndSpeak(selected.size() + " item(s) " + (unlockMode ? "unlocked" : "locked against delete"));
                    } else if ("Move to Safe folder (PIN Lock)".equals(choice)) {
                        moveSelectedIntoSafeFolder(selected);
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

    private void showBatchRenameDialog(List<File> selected) {
        EditText input = new EditText(this);
        input.setHint("Base name (e.g. Audio -> Audio_1, Audio_2...)");
        input.setInputType(InputType.TYPE_CLASS_TEXT);

        new AlertDialog.Builder(this)
                .setTitle("Batch Rename (" + selected.size() + " items)")
                .setView(wrapInput(input))
                .setPositiveButton("Rename All", (d, w) -> {
                    String base = input.getText().toString().trim();
                    if (base.isEmpty() || base.contains("/") || base.contains("\\")) {
                        toastAndSpeak("Enter a valid base name");
                        return;
                    }
                    int renamed = 0;
                    int skippedLocked = 0;
                    int idx = 1;
                    for (File src : selected) {
                        if (LockManager.isProtected(this, src)) {
                            skippedLocked++;
                            continue;
                        }
                        String ext = "";
                        if (!src.isDirectory()) {
                            String e = FileUtils.getExtension(src.getName());
                            if (!e.isEmpty()) ext = "." + e;
                        }
                        File parent = src.getParentFile();
                        if (parent == null) continue;
                        File target = FileUtils.getUniqueTargetFile(parent, base + "_" + idx + ext);
                        if (src.renameTo(target)) {
                            renamed++;
                            idx++;
                        }
                    }
                    adapter.clearSelection();
                    updateBars();
                    String msg = renamed + " item(s) renamed"
                            + (skippedLocked > 0 ? (". " + skippedLocked + " locked skipped.") : "");
                    DiagnosticLogger.logOk("BatchRename", msg);
                    toastAndSpeak(msg);
                    reloadCurrentView();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ==========================================
    // MOVE / COPY / EXTRACT DESTINATION PICKER
    // ==========================================

    private void startDestinationPicker(DestAction action) {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) return;

        if (action == DestAction.MOVE) {
            for (File f : selected) {
                if (LockManager.isProtected(this, f)) {
                    toastAndSpeak("Locked items cannot be moved. Unlock them first from More menu.");
                    return;
                }
            }
        }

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
        List<FileUtils.StorageVolumeInfo> volumes = FileUtils.getStorageVolumes(this);
        for (FileUtils.StorageVolumeInfo vol : volumes) {
            Button chip = new Button(this);
            chip.setText(vol.label);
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
                DiagnosticLogger.logBtn("Destination Chip > " + vol.label);
                loadDirectory(vol.root, true);
            });
            storageChipsContainer.addView(chip);
        }
    }

    private void cancelDestinationMode() {
        destAction = DestAction.NONE;
        pendingFiles.clear();
        pendingExtractArchive = null;
        updateBars();
    }

    private void executeDestinationConfirm() {
        if (currentDir == null) {
            toastAndSpeak("Open a folder first");
            return;
        }
        final File destination = currentDir;

        if (destAction == DestAction.EXTRACT && pendingExtractArchive != null) {
            final File archiveToExtract = pendingExtractArchive;
            cancelDestinationMode();
            startExtractWithPasswordCheck(archiveToExtract, destination);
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
    // ALL-IN-ONE ARCHIVE COMPRESS & EXTRACT
    // ==========================================

    private void showCompressZipDialog(List<File> selected) {
        File parentDir = (currentDir != null) ? currentDir : selected.get(0).getParentFile();
        if (parentDir == null) parentDir = Environment.getExternalStorageDirectory();
        final File outputDir = parentDir;

        String defaultName = selected.size() == 1
                ? FileUtils.stripArchiveExtension(selected.get(0).getName()) + ".zip"
                : "Archive_" + System.currentTimeMillis() + ".zip";

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, 0);

        EditText etName = new EditText(this);
        etName.setHint("ZIP file name");
        etName.setText(defaultName);
        etName.setSelection(defaultName.length());

        EditText etPass = new EditText(this);
        etPass.setHint("Password (optional — leave blank for normal ZIP)");
        etPass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        box.addView(etName);
        box.addView(etPass);

        new AlertDialog.Builder(this)
                .setTitle("Compress to ZIP")
                .setView(box)
                .setPositiveButton("Compress", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    String password = etPass.getText().toString();
                    if (name.isEmpty()) {
                        toastAndSpeak("Enter a valid ZIP name");
                        return;
                    }
                    if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) name += ".zip";
                    File outZip = FileUtils.getUniqueTargetFile(outputDir, name);
                    adapter.clearSelection();
                    updateBars();

                    final AtomicBoolean cancelFlag = new AtomicBoolean(false);
                    AlertDialog progress = createProgressDialog(
                            password.isEmpty() ? "Compressing ZIP" : "Creating Password ZIP",
                            "Creating " + outZip.getName(),
                            cancelFlag);
                    progress.show();

                    executor.execute(() -> {
                        try {
                            boolean ok = ZipUtils.compress(selected, outZip, password, cancelFlag, null);
                            mainHandler.post(() -> {
                                progress.dismiss();
                                if (ok) {
                                    DiagnosticLogger.logOk("Compress ZIP", "Created " + outZip.getName()
                                            + (password.isEmpty() ? "" : " (AES-256)"));
                                    toastAndSpeak((password.isEmpty() ? "ZIP created: " : "Password ZIP created: ") + outZip.getName());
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

    private void showExtractArchiveDialog(File archiveFile) {
        String folderName = FileUtils.stripArchiveExtension(archiveFile.getName());
        String[] options = {
                "Extract to new folder (\"" + folderName + "\")",
                "Extract here (current folder)",
                "Choose another folder"
        };

        new AlertDialog.Builder(this)
                .setTitle("Extract " + archiveFile.getName())
                .setItems(options, (d, which) -> {
                    File parent = archiveFile.getParentFile();
                    if (parent == null) parent = Environment.getExternalStorageDirectory();

                    if (which == 0) {
                        DiagnosticLogger.logBtn("Extract Archive > New folder");
                        File targetDir = FileUtils.getUniqueTargetFile(parent, folderName);
                        startExtractWithPasswordCheck(archiveFile, targetDir);
                    } else if (which == 1) {
                        DiagnosticLogger.logBtn("Extract Archive > Current folder");
                        startExtractWithPasswordCheck(archiveFile, parent);
                    } else {
                        DiagnosticLogger.logBtn("Extract Archive > Choose folder");
                        pendingExtractArchive = archiveFile;
                        destAction = DestAction.EXTRACT;
                        tvDestinationHint.setText("Extract \"" + archiveFile.getName() + "\" — open destination folder");
                        btnDestConfirm.setText("Extract here");
                        btnDestConfirm.setContentDescription("Extract archive here");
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

    private void startExtractWithPasswordCheck(File archiveFile, File destDir) {
        if (FileUtils.isZip(archiveFile) && ZipUtils.isZipEncrypted(archiveFile)) {
            promptArchivePasswordDialog(archiveFile, destDir, false);
        } else {
            runArchiveExtract(archiveFile, destDir, null);
        }
    }

    private void promptArchivePasswordDialog(File archiveFile, File destDir, boolean wasWrong) {
        EditText etPass = new EditText(this);
        etPass.setHint("Enter archive password");
        etPass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        String title = wasWrong ? "Incorrect Password — Try Again" : ("Password Required: " + archiveFile.getName());
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(wrapInput(etPass))
                .setPositiveButton("Extract", (d, w) -> {
                    String pass = etPass.getText().toString();
                    if (pass.isEmpty()) {
                        toastAndSpeak("Please enter the password");
                        return;
                    }
                    runArchiveExtract(archiveFile, destDir, pass);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void runArchiveExtract(File archiveFile, File destDir, String password) {
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        AlertDialog progress = createProgressDialog("Extracting Archive", "Extracting " + archiveFile.getName() + "...", cancelFlag);
        progress.show();

        executor.execute(() -> {
            try {
                int count = ZipUtils.extractArchive(archiveFile, destDir, password, cancelFlag, null);
                mainHandler.post(() -> {
                    progress.dismiss();
                    if (cancelFlag.get()) {
                        toastAndSpeak("Extraction cancelled");
                    } else {
                        DiagnosticLogger.logOk("Extract Archive", "Extracted " + count + " file(s) from " + archiveFile.getName());
                        toastAndSpeak("Extracted " + count + " file(s) to " + destDir.getName());
                        loadDirectory(destDir, false);
                    }
                });
            } catch (ZipUtils.PasswordNeededException pne) {
                mainHandler.post(() -> {
                    progress.dismiss();
                    promptArchivePasswordDialog(archiveFile, destDir, false);
                });
            } catch (ZipUtils.WrongPasswordException wpe) {
                DiagnosticLogger.logError("Extract Archive", "Wrong password for " + archiveFile.getName());
                mainHandler.post(() -> {
                    progress.dismiss();
                    toastAndSpeak("Incorrect password. Please try again.");
                    promptArchivePasswordDialog(archiveFile, destDir, true);
                });
            } catch (Exception e) {
                DiagnosticLogger.logError("Extract Archive", archiveFile.getName() + " -> " + e.getMessage());
                mainHandler.post(() -> {
                    progress.dismiss();
                    toastAndSpeak("Extract failed: " + e.getMessage());
                });
            }
        });
    }

    // ==========================================
    // CREATE FOLDER, CREATE FILE, RENAME, DELETE, SHARE, DETAILS (WITH HASH), SORT, SEARCH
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

    private void showCreateFileDialog() {
        if (currentDir == null) {
            toastAndSpeak("Open Internal storage or a folder first");
            return;
        }
        EditText input = new EditText(this);
        input.setHint("File name (e.g. notes.txt, script.lua, Main.java)");
        input.setInputType(InputType.TYPE_CLASS_TEXT);

        new AlertDialog.Builder(this)
                .setTitle("Create file")
                .setView(wrapInput(input))
                .setPositiveButton("Create & Open", (d, w) -> createNewFileInCurrentDir(input.getText().toString().trim(), true))
                .setNeutralButton("Create", (d, w) -> createNewFileInCurrentDir(input.getText().toString().trim(), false))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void createNewFileInCurrentDir(String name, boolean openInEditor) {
        if (name.isEmpty() || name.contains("/") || name.contains("\\")) {
            toastAndSpeak("Invalid file name");
            return;
        }
        File target = new File(currentDir, name);
        if (target.exists()) {
            toastAndSpeak("File already exists");
            return;
        }
        try {
            if (target.createNewFile()) {
                DiagnosticLogger.logOk("Create File", target.getAbsolutePath());
                toastAndSpeak("File " + name + " created");
                reloadCurrentView();
                if (openInEditor) {
                    Intent i = new Intent(this, CodeEditorActivity.class);
                    i.putExtra(CodeEditorActivity.EXTRA_FILE_PATH, target.getAbsolutePath());
                    startActivity(i);
                }
            } else {
                DiagnosticLogger.logError("Create File", "createNewFile returned false");
                toastAndSpeak("Could not create file");
            }
        } catch (Exception e) {
            DiagnosticLogger.logError("Create File", e.getMessage());
            toastAndSpeak("Failed to create file: " + e.getMessage());
        }
    }

    private void showRenameDialog(File target) {
        if (LockManager.isProtected(this, target)) {
            toastAndSpeak("This item is locked. Unlock it first before renaming.");
            return;
        }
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
        if (selected.isEmpty()) {
            toastAndSpeak("Select items to delete");
            return;
        }
        DiagnosticLogger.logBtn("Selection > Delete (" + selected.size() + ")");

        List<File> unlocked = new ArrayList<>();
        int lockedCount = 0;
        for (File f : selected) {
            if (LockManager.isProtected(this, f)) lockedCount++;
            else unlocked.add(f);
        }

        if (unlocked.isEmpty()) {
            toastAndSpeak("Locked items cannot be deleted. Unlock them first from More menu.");
            return;
        }

        final int protectedSkipped = lockedCount;
        String baseMsg = unlocked.size() == 1
                ? "Move \"" + unlocked.get(0).getName() + "\" to Recycle bin?"
                : "Move " + unlocked.size() + " item(s) to Recycle bin?";
        if (protectedSkipped > 0) {
            baseMsg += "\n\n(" + protectedSkipped + " locked item(s) will be skipped and kept safe.)";
        }

        new AlertDialog.Builder(this)
                .setTitle("Delete")
                .setMessage(baseMsg)
                .setPositiveButton("Move to Recycle bin", (d, w) -> executor.execute(() -> {
                    int moved = 0;
                    for (File f : unlocked) {
                        if (RecycleBinManager.moveToTrash(this, f)) moved++;
                    }
                    final int done = moved;
                    mainHandler.post(() -> {
                        adapter.clearSelection();
                        updateBars();
                        String msg = done + " item(s) moved to Recycle bin"
                                + (protectedSkipped > 0 ? (". " + protectedSkipped + " locked item(s) protected.") : "");
                        DiagnosticLogger.logOk("Delete", msg);
                        toastAndSpeak(msg);
                        reloadCurrentView();
                    });
                }))
                .setNeutralButton("Delete permanently", (d, w) -> executor.execute(() -> {
                    int del = 0;
                    for (File f : unlocked) {
                        if (FileUtils.deleteRecursively(f)) del++;
                    }
                    final int done = del;
                    mainHandler.post(() -> {
                        adapter.clearSelection();
                        updateBars();
                        String msg = done + " item(s) deleted permanently"
                                + (protectedSkipped > 0 ? (". " + protectedSkipped + " locked item(s) protected.") : "");
                        DiagnosticLogger.logOk("Permanent Delete", msg);
                        toastAndSpeak(msg);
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
            String copyableHash = null;

            if (selected.size() == 1) {
                File f = selected.get(0);
                sb.append("Name: ").append(f.getName()).append("\n");
                sb.append("Type: ").append(f.isDirectory() ? "Folder" : FileUtils.getMimeType(f)).append("\n");
                sb.append("Size: ").append(FileUtils.formatSize(totalSize)).append("\n");
                sb.append("Favorite: ").append(FavoritesManager.isFavorite(this, f) ? "Yes" : "No").append("\n");
                sb.append("Lock Status: ").append(LockManager.isProtected(this, f) ? "Locked" : "Unlocked").append("\n");
                sb.append("Modified: ").append(FileUtils.formatDate(f.lastModified())).append("\n");
                sb.append("Path: ").append(f.getAbsolutePath());
                if (!f.isDirectory() && f.length() <= 150L * 1000L * 1000L) {
                    String md5 = FileUtils.computeFileHash(f, "MD5");
                    String sha = FileUtils.computeFileHash(f, "SHA-256");
                    if (md5 != null) sb.append("\n\nMD5:\n").append(md5);
                    if (sha != null) {
                        sb.append("\n\nSHA-256:\n").append(sha);
                        copyableHash = "MD5: " + md5 + "\nSHA-256: " + sha;
                    }
                }
            } else {
                sb.append("Selected: ").append(selected.size()).append(" items\n");
                sb.append("Total Size: ").append(FileUtils.formatSize(totalSize));
            }
            final String info = sb.toString();
            final String finalHash = copyableHash;

            mainHandler.post(() -> {
                AlertDialog.Builder b = new AlertDialog.Builder(this)
                        .setTitle("Details")
                        .setMessage(info)
                        .setPositiveButton("OK", null);
                if (finalHash != null) {
                    b.setNeutralButton("Copy Hash", (d, w) -> {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("File Hash", finalHash));
                            toastAndSpeak("MD5 and SHA-256 copied");
                        }
                    });
                }
                b.show();
            });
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

        adapter.clearSelection();
        File searchRoot = (screenMode == ScreenMode.FOLDER && currentDir != null)
                ? currentDir
                : ((selectedCategoryStorage != null && selectedCategoryStorage.root.exists())
                ? selectedCategoryStorage.root
                : Environment.getExternalStorageDirectory());

        isSearchActive = true;
        homeDashboardContainer.setVisibility(View.GONE);
        manageStorageContainer.setVisibility(View.GONE);
        categoryStorageBar.setVisibility(View.GONE);
        rvFiles.setVisibility(View.GONE);
        tvEmptyState.setVisibility(View.VISIBLE);
        tvEmptyState.setText("Searching for \"" + query + "\"...");
        tvSubPath.setText("Searching: " + query);
        tvSubPath.setVisibility(View.VISIBLE);
        btnHeaderBack.setVisibility(View.VISIBLE);
        updateBars();
        announce("Searching for " + query);

        final boolean showHidden = AppPrefs.isShowHidden(this);
        executor.execute(() -> {
            List<FileItem> results = new ArrayList<>();
            FileUtils.searchRecursive(searchRoot, query.toLowerCase(Locale.ROOT), showHidden, results, 500, cancelFlag);
            if (cancelFlag.get()) return;
            sortFileItems(results);
            long totalBytes = FileUtils.sumItemsSize(results);

            mainHandler.post(() -> {
                adapter.setItems(results);
                String summary = "Search \"" + query + "\" • " + results.size() + " items • " + FileUtils.formatSize(totalBytes);
                tvSubPath.setText(summary);
                tvEmptyState.setText("No matches found for \"" + query + "\"");
                tvEmptyState.setVisibility(results.isEmpty() ? View.VISIBLE : View.GONE);
                rvFiles.setVisibility(results.isEmpty() ? View.GONE : View.VISIBLE);
                DiagnosticLogger.logOk("Search", summary);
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
        } else if (screenMode == ScreenMode.SAFE_FOLDER) {
            loadSafeFolder();
        } else if (screenMode == ScreenMode.FAVORITES) {
            loadFavorites();
        } else if (screenMode == ScreenMode.DUPLICATES) {
            openDuplicateFiles();
        } else if (screenMode == ScreenMode.MANAGE_STORAGE) {
            openManageStorage();
        }
    }

    // ==========================================
    // FIREBASE REMOTE CONTROL, UPDATES, BLOCK/UNBLOCK, ANALYTICS & NOTIFICATIONS
    // ==========================================

    public String getUsDeviceId() {
        String cached = prefs.getString("us_device_id", "").trim();
        if (!cached.isEmpty()) return cached;
        String raw = "";
        try {
            String aid = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);
            if (aid != null && !aid.trim().isEmpty() && !"9774d56d682e549c".equalsIgnoreCase(aid.trim())) {
                raw = aid.trim().replaceAll("[^A-Za-z0-9_]", "").toUpperCase(Locale.US);
            }
        } catch (final Exception ignored) {}
        if (raw.isEmpty()) {
            raw = UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase(Locale.US);
        }
        if (raw.length() > 20) raw = raw.substring(0, 20);
        String finalId = "DEV_" + raw;
        prefs.edit().putString("us_device_id", finalId).apply();
        return finalId;
    }

    private String fbHttpGet(String fullUrl) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(fullUrl).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(12000);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                logAppEvent("FirebaseGET", false, "HTTP " + code);
                return null;
            }
            BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            return sb.toString().trim();
        } catch (final Exception e) {
            logAppEvent("FirebaseGET", false, e.getClass().getSimpleName() + ": " + e.getMessage());
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private boolean fbHttpPut(String fullUrl, String jsonBody) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(fullUrl).openConnection();
            conn.setRequestMethod("PUT");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(12000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            OutputStream os = conn.getOutputStream();
            os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
            os.flush();
            os.close();
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                logAppEvent("FirebasePUT", false, "HTTP " + code);
                return false;
            }
            return true;
        } catch (final Exception e) {
            logAppEvent("FirebasePUT", false, e.getClass().getSimpleName() + ": " + e.getMessage());
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private boolean fbIncrementCounter(String relativePath) {
        String url = FIREBASE_ROOT_URL + relativePath + ".json";
        String curRaw = fbHttpGet(url);
        long curVal = 0L;
        if (curRaw != null && !curRaw.isEmpty() && !"null".equals(curRaw)) {
            try {
                curVal = Long.parseLong(curRaw.replace("\"", "").trim());
            } catch (final Exception ignored) {
                curVal = 0L;
            }
        }
        return fbHttpPut(url, String.valueOf(curVal + 1L));
    }

    private void sendFirebaseAnalyticsAndCrashPings() {
        new Thread(() -> {
            try {
                String devId = getUsDeviceId();
                long nowSec = System.currentTimeMillis() / 1000L;
                String curVer = getAppVersionName();
                String verKey = "v" + curVer.replaceAll("[^A-Za-z0-9]", "_");
                String todayKey = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                String model = ((Build.MANUFACTURER != null ? Build.MANUFACTURER : "")
                        + " " + (Build.MODEL != null ? Build.MODEL : "")).trim();

                String onlineUrl = FIREBASE_ROOT_URL + "apps/" + FIREBASE_APP_ID + "/online/" + devId + ".json";
                if (!prefs.getBoolean("fb_counted_install", false)) {
                    String existingOnline = fbHttpGet(onlineUrl);
                    boolean alreadyRegistered = (existingOnline != null && !existingOnline.isEmpty() && !"null".equals(existingOnline));
                    boolean ok = true;
                    if (!alreadyRegistered) {
                        ok = fbIncrementCounter("apps/" + FIREBASE_APP_ID + "/stats/total_installs");
                        fbIncrementCounter("apps/" + FIREBASE_APP_ID + "/installs_daily/" + todayKey);
                    }
                    if (ok || alreadyRegistered) {
                        prefs.edit().putBoolean("fb_counted_install", true).apply();
                    }
                }

                String countedVer = prefs.getString("fb_counted_ver", "");
                if (!verKey.equals(countedVer)) {
                    if (fbIncrementCounter("apps/" + FIREBASE_APP_ID + "/version_users/" + verKey)) {
                        prefs.edit().putString("fb_counted_ver", verKey).apply();
                    }
                }

                JSONObject onlineObj = new JSONObject();
                onlineObj.put("last_seen", nowSec);
                onlineObj.put("model", model);
                onlineObj.put("version", curVer);
                onlineObj.put("device_id", devId);
                boolean onlineOk = fbHttpPut(onlineUrl, onlineObj.toString());
                logAppEvent("FirebaseAnalytics", onlineOk, onlineOk ? ("Online ping synced (" + devId + ", v" + curVer + ")") : "Online ping failed");

                String pendingCrash = prefs.getString("fb_pending_crash", "");
                if (!pendingCrash.isEmpty()) {
                    String crashUrl = FIREBASE_ROOT_URL + "apps/" + FIREBASE_APP_ID
                            + "/crash_logs/" + nowSec + "_" + devId + ".json";
                    if (fbHttpPut(crashUrl, pendingCrash)) {
                        prefs.edit().remove("fb_pending_crash").apply();
                        logAppEvent("FirebaseCrashSync", true, "Pending crash log uploaded");
                    }
                }
            } catch (final Exception e) {
                logAppError("FirebaseAnalytics", e);
            }
        }).start();
    }

    public void submitFirebaseRating(final int stars, final String comment) {
        final String cm = (comment == null) ? "" : comment.trim();
        toast("Submitting rating...");
        new Thread(() -> {
            try {
                String devId = getUsDeviceId();
                JSONObject body = new JSONObject();
                body.put("stars", stars);
                body.put("comment", cm);
                body.put("device_id", devId);
                body.put("time", System.currentTimeMillis() / 1000L);
                boolean ok = fbHttpPut(
                        FIREBASE_ROOT_URL + "apps/" + FIREBASE_APP_ID + "/ratings/" + devId + ".json",
                        body.toString());
                logAppEvent("FirebaseRating", ok, stars + " stars");
                toast(ok ? ("Thank you! " + stars + "-star rating submitted.") : "Could not submit rating. Try again.");
            } catch (final Exception e) {
                toast("Rating failed: " + e.getMessage());
            }
        }).start();
    }

    public void submitFirebaseFeedback(final String userName, final String message, final Runnable onSuccessUi) {
        final String msg = (message == null) ? "" : message.trim();
        if (msg.isEmpty()) {
            toast("Please write your feedback message first");
            return;
        }
        final String uname = (userName == null) ? "" : userName.trim();
        toast("Sending feedback...");
        new Thread(() -> {
            try {
                String devId = getUsDeviceId();
                long ts = System.currentTimeMillis() / 1000L;
                JSONObject body = new JSONObject();
                body.put("user", uname.isEmpty() ? devId : (uname + " (" + devId + ")"));
                body.put("device_id", devId);
                body.put("message", msg);
                body.put("version", getAppVersionName());
                body.put("time", ts);
                boolean ok = fbHttpPut(
                        FIREBASE_ROOT_URL + "apps/" + FIREBASE_APP_ID + "/feedback/" + ts + "_" + devId + ".json",
                        body.toString());
                logAppEvent("FirebaseFeedback", ok, ok ? "Feedback sent" : "Send failed");
                if (ok) {
                    if (onSuccessUi != null) runOnUiThread(onSuccessUi);
                    toast("Feedback sent successfully!");
                } else {
                    toast("Could not send feedback. Check internet connection.");
                }
            } catch (final Exception e) {
                toast("Feedback failed: " + e.getMessage());
            }
        }).start();
    }

    public void checkFirebaseRemoteConfig(final boolean manualCheck) {
        new Thread(() -> {
            try {
                String devId = getUsDeviceId();

                final String banRaw = fbHttpGet(FIREBASE_ROOT_URL + "banned_devices/" + devId + ".json");
                if (banRaw != null && !banRaw.isEmpty() && !"null".equalsIgnoreCase(banRaw) && !"false".equalsIgnoreCase(banRaw)) {
                    boolean isBanned = true;
                    String reason = "Your device has been restricted by the administrator.";
                    try {
                        if (banRaw.startsWith("{")) {
                            JSONObject bo = new JSONObject(banRaw);
                            if ((bo.has("banned") && !bo.optBoolean("banned", true))
                                    || (bo.has("active") && !bo.optBoolean("active", true))) {
                                isBanned = false;
                            }
                            String r = bo.optString("reason", "").trim();
                            if (!r.isEmpty()) reason = r;
                        }
                    } catch (final Exception ignored) {}
                    if (isBanned) {
                        logAppEvent("FirebaseBanCheck", false, "Device restricted: " + devId);
                        showBlockingControlDialog("Access Restricted", reason + "\n\nDevice ID: " + devId);
                        return;
                    }
                }

                String globMaintRaw = fbHttpGet(FIREBASE_ROOT_URL + "global/maintenance.json");
                if (globMaintRaw != null && globMaintRaw.startsWith("{")) {
                    JSONObject gm = new JSONObject(globMaintRaw);
                    if (gm.optBoolean("active", false)) {
                        String msg = gm.optString("message", "App is currently under maintenance. Please try again later.");
                        showBlockingControlDialog("Maintenance Mode", msg);
                        return;
                    }
                }

                String raw = fbHttpGet(FIREBASE_CONFIG_URL);
                if (raw == null) {
                    if (manualCheck) toast("Could not check update. Please check internet connection.");
                    return;
                }
                if (raw.isEmpty() || "null".equals(raw)) {
                    logAppEvent("FirebaseConfig", true, "No remote overrides (v" + getAppVersionName() + ")");
                    if (manualCheck) toast("You are on the latest version (v" + getAppVersionName() + ")");
                    return;
                }

                final JSONObject root = new JSONObject(raw);
                logAppEvent("FirebaseConfig", true, "Remote config checked (" + (manualCheck ? "manual" : "auto") + ")");
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    handleFirebaseConfigJson(root, manualCheck);
                });
            } catch (final Exception e) {
                logAppError("FirebaseCheck", e);
                if (manualCheck) {
                    toast("Update check failed: " + e.getMessage());
                }
            }
        }).start();
    }

    private void showBlockingControlDialog(final String title, final String msg) {
        runOnUiThread(() -> {
            if (isFinishing()) return;
            new AlertDialog.Builder(MainActivity.this)
                    .setTitle(title)
                    .setMessage(msg)
                    .setCancelable(false)
                    .setPositiveButton("Exit", (d, w) -> finish())
                    .show();
        });
    }

    private void handleFirebaseConfigJson(JSONObject root, boolean manualCheck) {
        JSONObject maint = root.optJSONObject("maintenance");
        if (maint != null && maint.optBoolean("active", false)) {
            String msg = maint.optString("message", "App is under maintenance. Please check back soon.");
            showBlockingControlDialog("Maintenance Mode", msg);
            return;
        }

        JSONObject block = root.optJSONObject("block_info");
        if (block != null && block.optBoolean("is_blocked", false)) {
            String msg = block.optString("block_msg", "App is temporarily unavailable.");
            showBlockingControlDialog(APP_NAME, msg);
            return;
        }

        boolean showedDialog = false;
        JSONObject upd = root.optJSONObject("update_info");
        if (upd != null) {
            String remoteVer = upd.optString("version", "").trim();
            String minVer = upd.optString("min_version", "1.0").trim();
            final String updLink = upd.optString("update_link", "").trim();
            String changelog = upd.optString("changelog", "New features and bug fixes.");
            boolean force = upd.optBoolean("force", false);
            String curVer = getAppVersionName();

            boolean belowMin = !minVer.isEmpty() && compareVersionsStatic(curVer, minVer) < 0;
            boolean newerAvail = !remoteVer.isEmpty() && compareVersionsStatic(curVer, remoteVer) < 0;

            if (belowMin || newerAvail) {
                showedDialog = true;
                String lastNotifiedVer = prefs.getString("last_notified_version", "");
                if (!remoteVer.equals(lastNotifiedVer)) {
                    prefs.edit().putString("last_notified_version", remoteVer).apply();
                    postUpdateNotification(this,
                            APP_NAME + " — Update v" + remoteVer,
                            changelog.isEmpty() ? "New update available. Tap to download." : changelog,
                            updLink, 1001);
                }
                final boolean mustForce = force || belowMin;
                AlertDialog.Builder b = new AlertDialog.Builder(this)
                        .setTitle("Update Available (v" + remoteVer + ")")
                        .setMessage(changelog)
                        .setCancelable(!mustForce)
                        .setPositiveButton("Update Now", (d, w) -> {
                            if (!updLink.isEmpty()) openInBrowser(updLink);
                            else toast("Update link not available");
                        });
                if (!mustForce) {
                    b.setNegativeButton("Later", null);
                }
                final AlertDialog updDlg = b.create();
                updDlg.setCanceledOnTouchOutside(!mustForce);
                updDlg.show();
                if (mustForce) {
                    Button posBtn = updDlg.getButton(DialogInterface.BUTTON_POSITIVE);
                    if (posBtn != null) {
                        posBtn.setOnClickListener(v -> {
                            if (!updLink.isEmpty()) openInBrowser(updLink);
                            else toast("Update link not available");
                        });
                    }
                }
            }
        }

        JSONObject notice = root.optJSONObject("notice");
        if (!showedDialog && notice != null && notice.optBoolean("active", false)) {
            long nowSec = System.currentTimeMillis() / 1000L;
            long startAt = notice.optLong("start_at", 0L);
            long endAt = notice.optLong("end_at", 0L);
            boolean inWindow = (startAt <= 0L || nowSec >= startAt) && (endAt <= 0L || nowSec <= endAt);
            if (inWindow) {
                final String nid = notice.optString("id", "1");
                String seenId = prefs.getString("last_seen_notice_id", "");
                if (manualCheck || !nid.equals(seenId)) {
                    showedDialog = true;
                    String msg = notice.optString("message", "");
                    String btnTxt = notice.optString("button_text", "Open");
                    final String btnLink = notice.optString("button_link", "").trim();
                    AlertDialog.Builder nb = new AlertDialog.Builder(this)
                            .setTitle("Notice")
                            .setMessage(msg)
                            .setNegativeButton("Close", (d, w) -> prefs.edit().putString("last_seen_notice_id", nid).apply());
                    if (!btnLink.isEmpty()) {
                        nb.setPositiveButton(btnTxt.isEmpty() ? "Open" : btnTxt, (d, w) -> {
                            prefs.edit().putString("last_seen_notice_id", nid).apply();
                            openInBrowser(btnLink);
                        });
                    }
                    nb.show();
                }
            }
        }

        JSONObject survey = root.optJSONObject("survey");
        if (!showedDialog && survey != null && survey.optBoolean("active", false)) {
            final String sid = survey.optString("id", "1");
            String votedId = prefs.getString("last_voted_survey_id", "");
            if (!sid.equals(votedId)) {
                String question = survey.optString("question", "").trim();
                final String opt1 = survey.optString("opt1", "Option 1").trim();
                final String opt2 = survey.optString("opt2", "Option 2").trim();
                if (!question.isEmpty()) {
                    showedDialog = true;
                    new AlertDialog.Builder(this)
                            .setTitle("Quick Survey")
                            .setMessage(question)
                            .setPositiveButton(opt1, (d, w) -> submitSurveyVote(sid, 1, opt1))
                            .setNeutralButton(opt2, (d, w) -> submitSurveyVote(sid, 2, opt2))
                            .setNegativeButton("Skip", null)
                            .show();
                }
            }
        }

        if (manualCheck && !showedDialog) {
            toast("You are already on the latest version (v" + getAppVersionName() + ")");
        }
    }

    private void submitSurveyVote(final String surveyId, final int choice, final String label) {
        prefs.edit().putString("last_voted_survey_id", surveyId).apply();
        toast("Vote recorded: " + label);
        new Thread(() -> {
            try {
                String devId = getUsDeviceId();
                fbHttpPut(
                        FIREBASE_ROOT_URL + "apps/" + FIREBASE_APP_ID + "/survey_votes/" + devId + ".json",
                        "\"" + choice + "\"");
                fbIncrementCounter("apps/" + FIREBASE_APP_ID + "/survey/" + (choice == 1 ? "votes_opt1" : "votes_opt2"));
            } catch (final Exception ignored) {}
        }).start();
    }

    public static int compareVersionsStatic(String v1, String v2) {
        String c1 = (v1 == null ? "" : v1).trim();
        String c2 = (v2 == null ? "" : v2).trim();
        if (c1.startsWith("v") || c1.startsWith("V")) c1 = c1.substring(1);
        if (c2.startsWith("v") || c2.startsWith("V")) c2 = c2.substring(1);
        String[] p1 = c1.replaceAll("[^0-9.]", "").split("\\.");
        String[] p2 = c2.replaceAll("[^0-9.]", "").split("\\.");
        int len = Math.max(p1.length, p2.length);
        for (int i = 0; i < len; i++) {
            long n1 = 0L;
            long n2 = 0L;
            if (i < p1.length && !p1[i].isEmpty()) {
                try {
                    String s1 = p1[i].length() > 12 ? p1[i].substring(0, 12) : p1[i];
                    n1 = Long.parseLong(s1);
                } catch (final Exception ignored) {
                    n1 = 0L;
                }
            }
            if (i < p2.length && !p2[i].isEmpty()) {
                try {
                    String s2 = p2[i].length() > 12 ? p2[i].substring(0, 12) : p2[i];
                    n2 = Long.parseLong(s2);
                } catch (final Exception ignored) {
                    n2 = 0L;
                }
            }
            if (n1 != n2) return n1 < n2 ? -1 : 1;
        }
        return 0;
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
                        && !prefs.getBoolean("asked_notif_perm", false)) {
                    prefs.edit().putBoolean("asked_notif_perm", true).apply();
                    mainHandler.postDelayed(() -> {
                        if (!isFinishing()) {
                            try {
                                if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_POST_NOTIF);
                                }
                            } catch (final Exception ignored) {}
                        }
                    }, 900L);
                }
            } catch (final Exception ignored) {}
        }
    }

    private void scheduleBackgroundUpdateCheck() {
        if (Build.VERSION.SDK_INT < 21) return;
        try {
            JobScheduler js = (JobScheduler) getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            ComponentName cn = new ComponentName(this, UpdateCheckJobService.class);
            try {
                JobInfo info = new JobInfo.Builder(UPDATE_JOB_ID, cn)
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPersisted(true)
                        .setPeriodic(4L * 60L * 60L * 1000L)
                        .build();
                js.schedule(info);
            } catch (final Exception persistErr) {
                JobInfo info = new JobInfo.Builder(UPDATE_JOB_ID, cn)
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPeriodic(4L * 60L * 60L * 1000L)
                        .build();
                js.schedule(info);
            }
        } catch (final Exception ignored) {}
    }

    public static void postUpdateNotification(Context ctx, String title, String message, String targetUrl, int notifId) {
        try {
            if (ctx == null) return;
            if (Build.VERSION.SDK_INT >= 33
                    && ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(
                        NOTIF_CHANNEL_ID, "App Updates & Notices", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("Alerts when a new " + APP_NAME + " update or notice is published");
                nm.createNotificationChannel(ch);
            }

            Intent tapIntent;
            if (targetUrl != null && !targetUrl.trim().isEmpty()) {
                tapIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl.trim()));
            } else {
                tapIntent = new Intent(ctx, MainActivity.class);
            }
            tapIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

            int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) piFlags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(ctx, notifId, tapIntent, piFlags);

            Notification.Builder nb = (Build.VERSION.SDK_INT >= 26)
                    ? new Notification.Builder(ctx, NOTIF_CHANNEL_ID)
                    : new Notification.Builder(ctx);
            nb.setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(title)
                    .setContentText(message)
                    .setStyle(new Notification.BigTextStyle().bigText(message))
                    .setAutoCancel(true)
                    .setContentIntent(pi);
            if (Build.VERSION.SDK_INT < 26) {
                nb.setPriority(Notification.PRIORITY_HIGH);
                nb.setDefaults(Notification.DEFAULT_ALL);
            }
            nm.notify(notifId, nb.build());
        } catch (final Exception ignored) {}
    }

    public static class UpdateCheckJobService extends JobService {
        @Override
        public boolean onStartJob(final JobParameters params) {
            new Thread(() -> {
                HttpURLConnection conn = null;
                try {
                    conn = (HttpURLConnection) new URL(FIREBASE_CONFIG_URL).openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(20000);
                    int code = conn.getResponseCode();
                    if (code >= 200 && code < 300) {
                        BufferedReader br = new BufferedReader(
                                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = br.readLine()) != null) sb.append(line);
                        br.close();
                        String raw = sb.toString().trim();
                        if (!raw.isEmpty() && !"null".equals(raw)) {
                            JSONObject root = new JSONObject(raw);
                            SharedPreferences sp = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                            String curVer = APP_VERSION;
                            try {
                                PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
                                if (pi != null && pi.versionName != null && !pi.versionName.trim().isEmpty()) {
                                    curVer = pi.versionName.trim();
                                }
                            } catch (final Exception ignored) {}

                            JSONObject upd = root.optJSONObject("update_info");
                            if (upd != null) {
                                String remoteVer = upd.optString("version", "").trim();
                                String minVer = upd.optString("min_version", "1.0").trim();
                                String updLink = upd.optString("update_link", "").trim();
                                String changelog = upd.optString("changelog", "New update available. Tap to download.");
                                boolean newer = (!remoteVer.isEmpty() && compareVersionsStatic(curVer, remoteVer) < 0)
                                        || (!minVer.isEmpty() && compareVersionsStatic(curVer, minVer) < 0);
                                if (newer && !remoteVer.equals(sp.getString("last_notified_version", ""))) {
                                    sp.edit().putString("last_notified_version", remoteVer).apply();
                                    postUpdateNotification(getApplicationContext(),
                                            APP_NAME + " — Update v" + remoteVer,
                                            changelog, updLink, 1001);
                                }
                            }

                            JSONObject notice = root.optJSONObject("notice");
                            if (notice != null && notice.optBoolean("active", false)) {
                                long nowSec = System.currentTimeMillis() / 1000L;
                                long startAt = notice.optLong("start_at", 0L);
                                long endAt = notice.optLong("end_at", 0L);
                                boolean inWindow = (startAt <= 0L || nowSec >= startAt) && (endAt <= 0L || nowSec <= endAt);
                                String nid = notice.optString("id", "1");
                                String msg = notice.optString("message", "").trim();
                                String link = notice.optString("button_link", "").trim();
                                if (inWindow && !msg.isEmpty()
                                        && !nid.equals(sp.getString("last_notified_notice_id", ""))
                                        && !nid.equals(sp.getString("last_seen_notice_id", ""))) {
                                    sp.edit().putString("last_notified_notice_id", nid).apply();
                                    postUpdateNotification(getApplicationContext(),
                                            APP_NAME + " — Notice",
                                            msg, link, 1002);
                                }
                            }
                        }
                    }
                } catch (final Exception ignored) {
                } finally {
                    if (conn != null) {
                        try { conn.disconnect(); } catch (final Exception ignored) {}
                    }
                    jobFinished(params, false);
                }
            }).start();
            return true;
        }

        @Override
        public boolean onStopJob(JobParameters params) {
            return true;
        }
    }

    private void installCrashLogger() {
        final Thread.UncaughtExceptionHandler defaultHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter();
                if (e != null) e.printStackTrace(new PrintWriter(sw));
                String trace = sw.toString();
                if (trace.length() > 3500) trace = trace.substring(0, 3500);
                String snapshot = "Thread: " + t.getName() + "\n" + trace;

                DiagnosticLogger.saveCrashSnapshot(getApplicationContext(), snapshot);
                JSONObject cObj = new JSONObject();
                cObj.put("time", System.currentTimeMillis() / 1000L);
                cObj.put("version", getAppVersionName());
                cObj.put("device_id", getUsDeviceId());
                cObj.put("message", snapshot);
                prefs.edit().putString("fb_pending_crash", cObj.toString()).commit();
            } catch (final Exception ignored) {}
            if (defaultHandler != null) defaultHandler.uncaughtException(t, e);
        });
    }

    public void logAppEvent(String source, boolean ok, String detail) {
        if (ok) DiagnosticLogger.logOk(source, detail);
        else DiagnosticLogger.logError(source, detail);
    }

    public void logAppError(String source, Throwable t) {
        StringWriter sw = new StringWriter();
        if (t != null) t.printStackTrace(new PrintWriter(sw));
        DiagnosticLogger.logError(source, sw.toString());
    }

    public String getAppVersionName() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (pi != null && pi.versionName != null && !pi.versionName.trim().isEmpty()) {
                return pi.versionName.trim();
            }
        } catch (final Exception ignored) {}
        return APP_VERSION;
    }

    public void openInBrowser(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (final Exception e) {
            logAppError("OpenBrowser", e);
            toast("Could not open browser: " + e.getMessage());
        }
    }

    public void toast(final String msg) {
        if (msg == null || msg.trim().isEmpty()) return;
        runOnUiThread(() -> {
            if (!isFinishing()) {
                toastAndSpeak(msg);
            }
        });
    }

    // ==========================================
    // DIAGNOSTIC REPORT (Home More Menu Only — 24 Feature Tests, NO Package Name)
    // ==========================================

    private void showDiagnosticReportDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_report, null);
        TextView tvBody = view.findViewById(R.id.tvReportBody);
        Button btnRun = view.findViewById(R.id.btnRunFullTest);
        Button btnCopy = view.findViewById(R.id.btnCopyReport);
        Button btnClear = view.findViewById(R.id.btnClearLogs);
        Button btnClose = view.findViewById(R.id.btnCloseReport);

        tvBody.setText(DiagnosticLogger.buildFullReport(this, hasStoragePermission(), getUsDeviceId()));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(view)
                .create();

        btnRun.setOnClickListener(v -> {
            btnRun.setEnabled(false);
            btnRun.setText("Testing...");
            announce("Running 24 feature diagnostic tests");
            runFull24FeatureSelfTest(updated -> {
                btnRun.setEnabled(true);
                btnRun.setText("Run Full Test");
                tvBody.setText(updated);
                announce("All 24 tests completed");
            });
        });

        btnCopy.setOnClickListener(v -> {
            String full = DiagnosticLogger.buildFullReport(this, hasStoragePermission(), getUsDeviceId());
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(APP_NAME + " Report", full));
                toastAndSpeak("Full report copied to clipboard");
            }
        });

        btnClear.setOnClickListener(v -> {
            DiagnosticLogger.clearLogs(this);
            tvBody.setText(DiagnosticLogger.buildFullReport(this, hasStoragePermission(), getUsDeviceId()));
            toastAndSpeak("Logs cleared");
        });

        btnClose.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private interface ReportDoneCallback {
        void onDone(String report);
    }

    private void runFull24FeatureSelfTest(ReportDoneCallback callback) {
        executor.execute(() -> {
            StringBuilder sb = new StringBuilder();
            int pass = 0;
            int total = 24;
            boolean permOk = hasStoragePermission();

            File testBase = permOk
                    ? new File(Environment.getExternalStorageDirectory(), ".us_fm_v10_diag_" + System.currentTimeMillis())
                    : new File(getCacheDir(), ".us_fm_v10_diag_" + System.currentTimeMillis());

            // 01. Storage Read & Accurate Space
            try {
                File[] rootList = Environment.getExternalStorageDirectory().listFiles();
                FileUtils.StorageSpaceInfo sp = FileUtils.getAccurateStorageSpace(this, getDefaultInternalStorage());
                if (permOk && rootList != null && sp.totalBytes > 0) {
                    sb.append("01. Storage Read & Accurate Stats: PASS (")
                            .append(FileUtils.formatDecimalSize(sp.freeBytes)).append(" free / ")
                            .append(FileUtils.formatDecimalSize(sp.totalBytes)).append(")\n");
                    pass++;
                } else {
                    sb.append("01. Storage Read & Accurate Stats: FAIL (Grant All Files permission)\n");
                }
            } catch (Exception e) {
                sb.append("01. Storage Read & Accurate Stats: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 02. Create Folder
            File folderA = new File(testBase, "TestFolderA");
            try {
                if (folderA.mkdirs() && folderA.exists()) {
                    sb.append("02. Create Folder Engine: PASS\n");
                    pass++;
                } else sb.append("02. Create Folder Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("02. Create Folder Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 03. Create File Engine
            File createdEmptyFile = new File(folderA, "created_new.txt");
            try {
                if (createdEmptyFile.createNewFile() && createdEmptyFile.exists()) {
                    sb.append("03. Create File Engine: PASS\n");
                    pass++;
                } else sb.append("03. Create File Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("03. Create File Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 04. Rename Engine
            File folderB = new File(testBase, "TestFolderRenamed");
            try {
                if (folderA.renameTo(folderB) && folderB.exists()) {
                    sb.append("04. Rename Engine: PASS\n");
                    pass++;
                } else sb.append("04. Rename Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("04. Rename Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 05. File Write & Read
            File codeFile = new File(folderB, "test_script.lua");
            try {
                try (FileOutputStream fos = new FileOutputStream(codeFile)) {
                    fos.write("print('US File Manager Pro OK')".getBytes(StandardCharsets.UTF_8));
                }
                if (codeFile.exists() && codeFile.length() > 10) {
                    sb.append("05. File Write & Read Engine: PASS\n");
                    pass++;
                } else sb.append("05. File Write & Read Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("05. File Write & Read Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 06. Fast FileChannel Copy Engine
            File copyDir = new File(testBase, "CopyDest");
            copyDir.mkdirs();
            File copiedFile = new File(copyDir, codeFile.getName());
            try {
                boolean ok = FileUtils.copyFileOrDirectory(codeFile, copyDir, new AtomicBoolean(false));
                if (ok && copiedFile.exists()) {
                    sb.append("06. Fast Copy Engine: PASS\n");
                    pass++;
                } else sb.append("06. Fast Copy Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("06. Fast Copy Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 07. Move Engine
            File moveDir = new File(testBase, "MoveDest");
            moveDir.mkdirs();
            File movedFile = new File(moveDir, codeFile.getName());
            try {
                boolean ok = copiedFile.exists() && FileUtils.moveFileOrDirectory(copiedFile, moveDir, new AtomicBoolean(false));
                if (ok && movedFile.exists() && !copiedFile.exists()) {
                    sb.append("07. Move Engine: PASS\n");
                    pass++;
                } else sb.append("07. Move Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("07. Move Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 08. ZIP Compress (Normal + AES-256 Password Protected)
            File normalZip = new File(testBase, "normal.zip");
            File secretZip = new File(testBase, "secret.zip");
            try {
                boolean ok1 = ZipUtils.compress(Collections.singletonList(codeFile), normalZip, null, new AtomicBoolean(false), null);
                boolean ok2 = ZipUtils.compress(Collections.singletonList(codeFile), secretZip, "1234", new AtomicBoolean(false), null);
                boolean encryptedDetected = ZipUtils.isZipEncrypted(secretZip);
                if (ok1 && ok2 && encryptedDetected) {
                    sb.append("08. ZIP Compress (Normal + AES Pass): PASS\n");
                    pass++;
                } else sb.append("08. ZIP Compress (Normal + AES Pass): FAIL\n");
            } catch (Exception e) {
                sb.append("08. ZIP Compress (Normal + AES Pass): FAIL (").append(e.getMessage()).append(")\n");
            }

            // 09. ZIP Extract (Normal + Password Protected)
            File unzipNormal = new File(testBase, "UnzipNormal");
            File unzipSecret = new File(testBase, "UnzipSecret");
            try {
                int c1 = ZipUtils.extractArchive(normalZip, unzipNormal, null, new AtomicBoolean(false), null);
                int c2 = ZipUtils.extractArchive(secretZip, unzipSecret, "1234", new AtomicBoolean(false), null);
                if (c1 > 0 && c2 > 0
                        && new File(unzipNormal, codeFile.getName()).exists()
                        && new File(unzipSecret, codeFile.getName()).exists()) {
                    sb.append("09. ZIP Extract (Normal + AES Pass): PASS\n");
                    pass++;
                } else sb.append("09. ZIP Extract (Normal + AES Pass): FAIL\n");
            } catch (Exception e) {
                sb.append("09. ZIP Extract (Normal + AES Pass): FAIL (").append(e.getMessage()).append(")\n");
            }

            // 10. Multi-Archive Engine (TAR.GZ + 7z/XZ Engine Ready)
            File tgzFile = new File(testBase, "archive.tar.gz");
            File tgzOut = new File(testBase, "UnzipTgz");
            try {
                try (FileOutputStream fos = new FileOutputStream(tgzFile);
                     BufferedOutputStream bos = new BufferedOutputStream(fos);
                     GzipCompressorOutputStream gzos = new GzipCompressorOutputStream(bos);
                     TarArchiveOutputStream taos = new TarArchiveOutputStream(gzos)) {
                    TarArchiveEntry entry = new TarArchiveEntry(codeFile, codeFile.getName());
                    taos.putArchiveEntry(entry);
                    try (FileInputStream fis = new FileInputStream(codeFile)) {
                        byte[] buf = new byte[8192];
                        int r;
                        while ((r = fis.read(buf)) > 0) taos.write(buf, 0, r);
                    }
                    taos.closeArchiveEntry();
                    taos.finish();
                }
                int tgzCount = ZipUtils.extractArchive(tgzFile, tgzOut, null, new AtomicBoolean(false), null);
                Class<?> sevenZCls = SevenZFile.class;
                if (tgzCount > 0 && new File(tgzOut, codeFile.getName()).exists() && sevenZCls != null) {
                    sb.append("10. Multi-Archive (7z/TAR/GZ): PASS\n");
                    pass++;
                } else sb.append("10. Multi-Archive (7z/TAR/GZ): FAIL\n");
            } catch (Exception e) {
                sb.append("10. Multi-Archive (7z/TAR/GZ): FAIL (").append(e.getMessage()).append(")\n");
            }

            // 11. In-Place Lock & Delete Guard
            try {
                LockManager.lock(this, codeFile);
                boolean lockedCheck = LockManager.isDirectlyLocked(this, codeFile)
                        && LockManager.isProtected(this, codeFile);
                LockManager.unlock(this, codeFile);
                boolean unlockedCheck = !LockManager.isDirectlyLocked(this, codeFile);
                if (lockedCheck && unlockedCheck) {
                    sb.append("11. In-Place Lock & Guard: PASS\n");
                    pass++;
                } else sb.append("11. In-Place Lock & Guard: FAIL\n");
            } catch (Exception e) {
                sb.append("11. In-Place Lock & Guard: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 12. Private Safe Folder (Vault Move In & Move Out)
            File vaultTestFile = new File(folderB, "vault_check.txt");
            try {
                try (FileOutputStream fos = new FileOutputStream(vaultTestFile)) {
                    fos.write("PRIVATE_SAFE_OK".getBytes(StandardCharsets.UTF_8));
                }
                boolean movedIn = SafeFolderManager.moveIntoVault(this, vaultTestFile);
                List<SafeFolderManager.VaultEntry> vEntries = SafeFolderManager.getEntries(this);
                String vId = null;
                for (SafeFolderManager.VaultEntry ve : vEntries) {
                    if (ve.originalPath.equals(vaultTestFile.getAbsolutePath())) {
                        vId = ve.id;
                        break;
                    }
                }
                boolean movedOut = (vId != null) && SafeFolderManager.moveOutById(this, vId);
                if (movedIn && movedOut && vaultTestFile.exists()) {
                    sb.append("12. Private Safe Folder Vault: PASS\n");
                    pass++;
                } else sb.append("12. Private Safe Folder Vault: FAIL\n");
            } catch (Exception e) {
                sb.append("12. Private Safe Folder Vault: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 13. Favorites Add / Check / Remove
            try {
                FavoritesManager.add(this, codeFile);
                boolean isFav = FavoritesManager.isFavorite(this, codeFile);
                FavoritesManager.remove(this, codeFile);
                boolean removedFav = !FavoritesManager.isFavorite(this, codeFile);
                if (isFav && removedFav) {
                    sb.append("13. Favorites Starred Engine: PASS\n");
                    pass++;
                } else sb.append("13. Favorites Starred Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("13. Favorites Starred Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 14. Duplicate Files SHA-256 Finder & Hash Engine
            try {
                File dupFolder = new File(testBase, "DupTest");
                dupFolder.mkdirs();
                File d1 = new File(dupFolder, "orig.txt");
                File d2 = new File(dupFolder, "copy_renamed.txt");
                try (FileOutputStream f1 = new FileOutputStream(d1); FileOutputStream f2 = new FileOutputStream(d2)) {
                    byte[] payload = "EXACT_DUPLICATE_CONTENT_2026".getBytes(StandardCharsets.UTF_8);
                    f1.write(payload);
                    f2.write(payload);
                }
                List<FileItem> foundDups = FileUtils.findDuplicateFiles(this, dupFolder, true, new AtomicBoolean(false));
                String h1 = FileUtils.computeFileHash(d1, "SHA-256");
                String h2 = FileUtils.computeFileHash(d2, "SHA-256");
                if (foundDups.size() == 2 && h1 != null && h1.equals(h2)) {
                    sb.append("14. Duplicate Finder & SHA-256: PASS\n");
                    pass++;
                } else sb.append("14. Duplicate Finder & SHA-256: FAIL\n");
            } catch (Exception e) {
                sb.append("14. Duplicate Finder & SHA-256: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 15. Recycle Bin Move & Restore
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
                    sb.append("15. Recycle Bin Move & Restore: PASS\n");
                    pass++;
                } else sb.append("15. Recycle Bin Move & Restore: FAIL\n");
            } catch (Exception e) {
                sb.append("15. Recycle Bin Move & Restore: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 16. Search Engine
            try {
                List<FileItem> hits = new ArrayList<>();
                FileUtils.searchRecursive(testBase, "test_script", true, hits, 20, new AtomicBoolean(false));
                if (!hits.isEmpty()) {
                    sb.append("16. Search Engine: PASS (").append(hits.size()).append(" hits)\n");
                    pass++;
                } else sb.append("16. Search Engine: FAIL\n");
            } catch (Exception e) {
                sb.append("16. Search Engine: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 17. Category Scanner & Per-Category Messenger Filter
            try {
                List<FileItem> dl = FileUtils.scanCategory(
                        this, Environment.getExternalStorageDirectory(),
                        FileUtils.CAT_DOWNLOADS, false, false, new AtomicBoolean(false));
                boolean waDetected = FileUtils.isMessengerPath(new File("/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes/PTT-2026.opus"));
                boolean tgDetected = FileUtils.isMessengerPath(new File("/storage/emulated/0/Telegram/Telegram Audio/voice.ogg"));
                boolean normalSafe = !FileUtils.isMessengerPath(new File("/storage/emulated/0/Music/song.mp3"));
                if (waDetected && tgDetected && normalSafe) {
                    sb.append("17. Category & Messenger Filter: PASS (DL=").append(dl.size()).append(")\n");
                    pass++;
                } else sb.append("17. Category & Messenger Filter: FAIL\n");
            } catch (Exception e) {
                sb.append("17. Category & Messenger Filter: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 18. Storage Volume Detector (Internal / SD Card / USB)
            try {
                List<FileUtils.StorageVolumeInfo> vols = FileUtils.getStorageVolumes(this);
                if (!vols.isEmpty() && FileUtils.STORAGE_INTERNAL.equals(vols.get(0).type)) {
                    sb.append("18. Storage Volume Detector: PASS (").append(vols.size()).append(" volume(s))\n");
                    pass++;
                } else sb.append("18. Storage Volume Detector: FAIL\n");
            } catch (Exception e) {
                sb.append("18. Storage Volume Detector: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 19. Smart 5-Tier Media Player Seek Calculator
            try {
                boolean seekOk = MediaPlayerActivity.calculateDurationStepMs(2 * 60 * 1000) == 20_000
                        && MediaPlayerActivity.calculateDurationStepMs(7 * 60 * 1000) == 30_000
                        && MediaPlayerActivity.calculateDurationStepMs(12 * 60 * 1000) == 60_000
                        && MediaPlayerActivity.calculateDurationStepMs(20 * 60 * 1000) == 120_000
                        && MediaPlayerActivity.calculateDurationStepMs(45 * 60 * 1000) == 180_000;
                if (seekOk) {
                    sb.append("19. Media 5-Step Seek Logic: PASS (20s/30s/1m/2m/3m)\n");
                    pass++;
                } else sb.append("19. Media 5-Step Seek Logic: FAIL\n");
            } catch (Exception e) {
                sb.append("19. Media 5-Step Seek Logic: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 20. Media/Code/Archive Classifier
            try {
                boolean classifyOk = FileUtils.isAudio(new File("a.mp3"))
                        && FileUtils.isVideo(new File("v.mp4"))
                        && FileUtils.isImage(new File("p.jpg"))
                        && FileUtils.isSupportedArchive(new File("z.zip"))
                        && FileUtils.isSupportedArchive(new File("a.7z"))
                        && FileUtils.isSupportedArchive(new File("b.tar.gz"))
                        && FileUtils.isCodeOrText(codeFile);
                if (classifyOk) {
                    sb.append("20. Media/Code/Archive Classifier: PASS\n");
                    pass++;
                } else sb.append("20. Media/Code/Archive Classifier: FAIL\n");
            } catch (Exception e) {
                sb.append("20. Media/Code/Archive Classifier: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 21. Installed Apps Scanner & Zero-Copy Instant Share URI
            try {
                List<PackageInfo> pkgs = getPackageManager().getInstalledPackages(0);
                Uri instantApkUri = ApkShareProvider.registerApkForInstantShare(this, codeFile, "TestApp_v1.0.apk");
                if (pkgs != null && !pkgs.isEmpty() && instantApkUri != null && instantApkUri.toString().contains("apkshare")) {
                    sb.append("21. Fast Apps & Instant Share URI: PASS (").append(pkgs.size()).append(" pkgs)\n");
                    pass++;
                } else sb.append("21. Fast Apps & Instant Share URI: FAIL\n");
            } catch (Exception e) {
                sb.append("21. Fast Apps & Instant Share URI: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 22. Code Editor UTF-8 & FileProvider Share URI
            try {
                byte[] data = new byte[(int) codeFile.length()];
                try (FileInputStream fis = new FileInputStream(codeFile)) {
                    fis.read(data);
                }
                String content = new String(data, StandardCharsets.UTF_8);
                Uri uri = FileUtils.getShareUri(this, codeFile);
                if (content.contains("US File Manager Pro OK") && uri != null && uri.toString().contains("fileprovider")) {
                    sb.append("22. Code Editor & FileProvider URI: PASS\n");
                    pass++;
                } else sb.append("22. Code Editor & FileProvider URI: FAIL\n");
            } catch (Exception e) {
                sb.append("22. Code Editor & FileProvider URI: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 23. Firebase Remote Config & Update Check
            try {
                String res = fbHttpGet(FIREBASE_CONFIG_URL);
                if (res != null) {
                    sb.append("23. Firebase Remote Update Link: PASS (Connected)\n");
                    pass++;
                } else {
                    sb.append("23. Firebase Remote Update Link: FAIL (Offline or unreachable)\n");
                }
            } catch (Exception e) {
                sb.append("23. Firebase Remote Update Link: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 24. Background Update Job, Worker Thread & Cleanup
            try {
                JobScheduler js = (JobScheduler) getSystemService(Context.JOB_SCHEDULER_SERVICE);
                boolean bg = Looper.myLooper() != Looper.getMainLooper();
                boolean cleaned = FileUtils.deleteRecursively(testBase);
                if (js != null && bg && cleaned && !testBase.exists()) {
                    sb.append("24. Update Job, Worker & Cleanup: PASS\n");
                    pass++;
                } else sb.append("24. Update Job, Worker & Cleanup: FAIL\n");
            } catch (Exception e) {
                sb.append("24. Update Job, Worker & Cleanup: FAIL (").append(e.getMessage()).append(")\n");
            }

            sb.append("FINAL SCORE: ").append(pass).append("/").append(total).append(" PASSED");
            DiagnosticLogger.setLastSelfTestResult(sb.toString());
            DiagnosticLogger.logOk("Self Test", pass + "/" + total + " passed");

            String fullReport = DiagnosticLogger.buildFullReport(this, permOk, getUsDeviceId());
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

    private void toastAndSpeak(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        announce(msg);
    }

    private void announce(String msg) {
        if (rootLayout != null) rootLayout.announceForAccessibility(msg);
    }
}

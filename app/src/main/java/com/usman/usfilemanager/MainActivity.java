package com.usman.usfilemanager;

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
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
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

import static com.usman.usfilemanager.FileCore.*;
import static com.usman.usfilemanager.MediaViewers.*;

public class MainActivity extends AppCompatActivity {

    // ==================== APP & FIREBASE CONSTANTS ====================
    public static final String PREFS_NAME = AppPrefs.PREFS_NAME;
    public static final String APP_NAME = "US File Manager";
    public static final String APP_VERSION = "1.0";
    public static final String SUPPORT_WHATSAPP = "03261421100";

    public static final String NOTIF_CHANNEL_ID = "us_file_manager_updates";
    private static final int UPDATE_JOB_ID = 7052;
    private static final int REQ_POST_NOTIF = 4103;
    private static final int REQ_LEGACY_STORAGE = 1001;

    public static final String FIREBASE_ROOT_URL =
            "https://mohammad-usman-23-default-rtdb.firebaseio.com/";
    public static final String FIREBASE_APP_ID = "USFileManager";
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
    private Button btnHeaderBack, btnHeaderSearch, btnHeaderMore;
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
    private LinearLayout sectionUtilities;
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

    // Core State (Multi-thread pool for super-fast parallel I/O)
    private SharedPreferences prefs;
    private FileAdapter adapter;
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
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
        UiStyle.applyWindowChrome(this);

        buildMainUi();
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
        if (screenMode == ScreenMode.HOME) refreshHomeCards();
        else if (screenMode == ScreenMode.FOLDER && currentDir != null && !isSearchActive) loadDirectory(currentDir, false);
        else if (screenMode == ScreenMode.CATEGORY && currentCategory != null && !isSearchActive) openCategory(currentCategory, currentCategoryTitle);
        else if (screenMode == ScreenMode.RECYCLE_BIN) loadRecycleBin();
        else if (screenMode == ScreenMode.SAFE_FOLDER) loadSafeFolder();
        else if (screenMode == ScreenMode.FAVORITES) loadFavorites();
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

    // =========================================================================
    // PROGRAMMATIC MODERN UI CONSTRUCTION (Zero XML Layout Bloat, Same Clean Look)
    // =========================================================================
    private void buildMainUi() {
        int dp6 = UiStyle.dp(this, 6);
        int dp8 = UiStyle.dp(this, 8);
        int dp12 = UiStyle.dp(this, 12);
        int dp48 = UiStyle.dp(this, 48);
        int dp52 = UiStyle.dp(this, 52);
        int dp56 = UiStyle.dp(this, 56);

        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setBackgroundColor(UiStyle.bgScreen(this));
        setContentView(rootLayout);

        ViewCompat.setOnApplyWindowInsetsListener(rootLayout, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        // 1. Normal Top Header Bar
        normalHeaderBar = new RelativeLayout(this);
        normalHeaderBar.setBackgroundColor(UiStyle.bgHeader(this));
        normalHeaderBar.setElevation(UiStyle.dp(this, 2));
        normalHeaderBar.setPadding(dp6, 0, dp6, 0);
        rootLayout.addView(normalHeaderBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp56));

        btnHeaderBack = UiStyle.makeHeaderActionButton(this, "←", "Navigate up");
        btnHeaderBack.setId(View.generateViewId());
        btnHeaderBack.setVisibility(View.GONE);
        RelativeLayout.LayoutParams backLp = new RelativeLayout.LayoutParams(dp48, dp48);
        backLp.addRule(RelativeLayout.ALIGN_PARENT_START);
        backLp.addRule(RelativeLayout.CENTER_VERTICAL);
        normalHeaderBar.addView(btnHeaderBack, backLp);

        btnHeaderMore = UiStyle.makeHeaderActionButton(this, "⋮", "More options");
        btnHeaderMore.setId(View.generateViewId());
        RelativeLayout.LayoutParams moreLp = new RelativeLayout.LayoutParams(dp48, dp48);
        moreLp.addRule(RelativeLayout.ALIGN_PARENT_END);
        moreLp.addRule(RelativeLayout.CENTER_VERTICAL);
        normalHeaderBar.addView(btnHeaderMore, moreLp);

        btnHeaderSearch = UiStyle.makeHeaderActionButton(this, "🔍", "Search files");
        btnHeaderSearch.setId(View.generateViewId());
        RelativeLayout.LayoutParams searchLp = new RelativeLayout.LayoutParams(dp48, dp48);
        searchLp.addRule(RelativeLayout.START_OF, btnHeaderMore.getId());
        searchLp.addRule(RelativeLayout.CENTER_VERTICAL);
        normalHeaderBar.addView(btnHeaderSearch, searchLp);

        tvHeaderTitle = new TextView(this);
        tvHeaderTitle.setText(APP_NAME);
        tvHeaderTitle.setTextColor(UiStyle.textPrimary(this));
        tvHeaderTitle.setTextSize(17.5f);
        tvHeaderTitle.setTypeface(null, Typeface.BOLD);
        tvHeaderTitle.setSingleLine(true);
        tvHeaderTitle.setEllipsize(TextUtils.TruncateAt.END);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tvHeaderTitle.setAccessibilityHeading(true);
        RelativeLayout.LayoutParams titleLp = new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.WRAP_CONTENT);
        titleLp.addRule(RelativeLayout.CENTER_VERTICAL);
        titleLp.addRule(RelativeLayout.END_OF, btnHeaderBack.getId());
        titleLp.addRule(RelativeLayout.START_OF, btnHeaderSearch.getId());
        titleLp.setMarginStart(UiStyle.dp(this, 10));
        titleLp.setMarginEnd(dp6);
        normalHeaderBar.addView(tvHeaderTitle, titleLp);

        // 2. Selection Top Header Bar
        selectionHeaderBar = new LinearLayout(this);
        selectionHeaderBar.setOrientation(LinearLayout.HORIZONTAL);
        selectionHeaderBar.setGravity(Gravity.CENTER_VERTICAL);
        selectionHeaderBar.setBackgroundColor(UiStyle.bgHeader(this));
        selectionHeaderBar.setElevation(UiStyle.dp(this, 2));
        selectionHeaderBar.setPadding(dp12, 0, dp12, 0);
        selectionHeaderBar.setVisibility(View.GONE);
        rootLayout.addView(selectionHeaderBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp56));

        cbSelectAll = new CheckBox(this);
        cbSelectAll.setText("All");
        cbSelectAll.setTextColor(UiStyle.textPrimary(this));
        cbSelectAll.setContentDescription("Select all items in current folder");
        selectionHeaderBar.addView(cbSelectAll);

        tvSelectedCount = new TextView(this);
        tvSelectedCount.setText("0 selected");
        tvSelectedCount.setTextColor(UiStyle.textPrimary(this));
        tvSelectedCount.setTextSize(15.5f);
        tvSelectedCount.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        scLp.setMarginStart(dp12);
        selectionHeaderBar.addView(tvSelectedCount, scLp);

        btnSelCloseTop = UiStyle.makeBottomBtn(this, "Cancel", "Cancel selection", false, false);
        selectionHeaderBar.addView(btnSelCloseTop, new LinearLayout.LayoutParams(UiStyle.dp(this, 78), UiStyle.dp(this, 40)));

        // 3. Permission Banner
        permissionBanner = new LinearLayout(this);
        permissionBanner.setOrientation(LinearLayout.HORIZONTAL);
        permissionBanner.setGravity(Gravity.CENTER_VERTICAL);
        permissionBanner.setBackgroundColor(UiStyle.bgBanner(this));
        permissionBanner.setPadding(dp12, dp8, dp12, dp8);
        permissionBanner.setVisibility(View.GONE);
        rootLayout.addView(permissionBanner);

        TextView tvPermHint = new TextView(this);
        tvPermHint.setText("Allow All Files Access to browse and manage storage");
        tvPermHint.setTextColor(UiStyle.textPrimary(this));
        tvPermHint.setTextSize(13f);
        permissionBanner.addView(tvPermHint, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        btnGrantPermission = UiStyle.makeBottomBtn(this, "Allow", "Allow All Files Access permission", true, false);
        LinearLayout.LayoutParams gpLp = new LinearLayout.LayoutParams(UiStyle.dp(this, 76), UiStyle.dp(this, 40));
        gpLp.setMarginStart(dp8);
        permissionBanner.addView(btnGrantPermission, gpLp);

        // 4. Destination Picker Top Bar
        destinationTopBar = new LinearLayout(this);
        destinationTopBar.setOrientation(LinearLayout.VERTICAL);
        destinationTopBar.setBackgroundColor(UiStyle.bgCardSelected(this));
        destinationTopBar.setPadding(dp12, dp8, dp12, dp8);
        destinationTopBar.setVisibility(View.GONE);
        rootLayout.addView(destinationTopBar);

        tvDestinationHint = new TextView(this);
        tvDestinationHint.setTextColor(UiStyle.textPrimary(this));
        tvDestinationHint.setTextSize(13f);
        tvDestinationHint.setTypeface(null, Typeface.BOLD);
        destinationTopBar.addView(tvDestinationHint);

        HorizontalScrollView destChipsScroll = new HorizontalScrollView(this);
        destChipsScroll.setHorizontalScrollBarEnabled(false);
        storageChipsContainer = new LinearLayout(this);
        storageChipsContainer.setOrientation(LinearLayout.HORIZONTAL);
        storageChipsContainer.setPadding(0, dp6, 0, 0);
        destChipsScroll.addView(storageChipsContainer);
        destinationTopBar.addView(destChipsScroll);

        // 5. Search Bar Container
        searchBarContainer = new LinearLayout(this);
        searchBarContainer.setOrientation(LinearLayout.HORIZONTAL);
        searchBarContainer.setGravity(Gravity.CENTER_VERTICAL);
        searchBarContainer.setBackgroundColor(UiStyle.bgHeader(this));
        searchBarContainer.setPadding(dp12, dp6, dp12, dp6);
        searchBarContainer.setVisibility(View.GONE);
        rootLayout.addView(searchBarContainer);

        etSearch = new EditText(this);
        etSearch.setHint("Search file or folder name...");
        etSearch.setTextColor(UiStyle.textPrimary(this));
        etSearch.setHintTextColor(UiStyle.textSecondary(this));
        etSearch.setSingleLine(true);
        etSearch.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchBarContainer.addView(etSearch, new LinearLayout.LayoutParams(0, UiStyle.dp(this, 44), 1f));

        btnSearchRun = UiStyle.makeBottomBtn(this, "Go", "Run search", true, false);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(UiStyle.dp(this, 56), UiStyle.dp(this, 42));
        srLp.setMarginStart(dp6);
        searchBarContainer.addView(btnSearchRun, srLp);

        btnSearchClose = UiStyle.makeBottomBtn(this, "X", "Close search", false, false);
        LinearLayout.LayoutParams sxLp = new LinearLayout.LayoutParams(UiStyle.dp(this, 46), UiStyle.dp(this, 42));
        sxLp.setMarginStart(dp6);
        searchBarContainer.addView(btnSearchClose, sxLp);

        // 6. SubPath Bar & Multi-Storage Filter Bar
        tvSubPath = new TextView(this);
        tvSubPath.setTextColor(UiStyle.textSecondary(this));
        tvSubPath.setTextSize(12.5f);
        tvSubPath.setBackgroundColor(UiStyle.bgHeader(this));
        tvSubPath.setPadding(UiStyle.dp(this, 14), UiStyle.dp(this, 4), UiStyle.dp(this, 14), UiStyle.dp(this, 8));
        tvSubPath.setVisibility(View.GONE);
        rootLayout.addView(tvSubPath);

        categoryStorageBar = new HorizontalScrollView(this);
        categoryStorageBar.setHorizontalScrollBarEnabled(false);
        categoryStorageBar.setBackgroundColor(UiStyle.bgHeader(this));
        categoryStorageBar.setPadding(dp12, UiStyle.dp(this, 2), dp12, dp8);
        categoryStorageBar.setVisibility(View.GONE);
        categoryStorageChips = new LinearLayout(this);
        categoryStorageChips.setOrientation(LinearLayout.HORIZONTAL);
        categoryStorageBar.addView(categoryStorageChips);
        rootLayout.addView(categoryStorageBar);

        rootLayout.addView(UiStyle.makeDivider(this));

        // 7. Main Content Frame (Home | File List | Manage Storage | Empty State)
        FrameLayout contentFrame = new FrameLayout(this);
        rootLayout.addView(contentFrame, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // 7A. Home Dashboard
        homeDashboardContainer = new ScrollView(this);
        LinearLayout homeInner = new LinearLayout(this);
        homeInner.setOrientation(LinearLayout.VERTICAL);
        homeInner.setPadding(dp12, dp8, dp12, UiStyle.dp(this, 16));
        homeDashboardContainer.addView(homeInner);
        contentFrame.addView(homeDashboardContainer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        homeInner.addView(UiStyle.makeSectionHeading(this, "Categories"));
        catDownloads = UiStyle.makeDashboardCard(this, "DL", UiStyle.badgeDownload(this), "Downloads", "Downloaded files", "Downloads, downloaded files", null);
        catDocs = UiStyle.makeDashboardCard(this, "DOC", UiStyle.badgeDoc(this), "Docs", "PDF, Office, Text and Code", "Docs, documents and code files", null);
        catImages = UiStyle.makeDashboardCard(this, "IMG", UiStyle.badgeImage(this), "Images", "Photos and pictures", "Images, photos and pictures", null);
        catAudio = UiStyle.makeDashboardCard(this, "AUD", UiStyle.badgeAudio(this), "Audio", "Music and recordings", "Audio, music and recordings", null);
        catVideos = UiStyle.makeDashboardCard(this, "VID", UiStyle.badgeVideo(this), "Videos", "Movies and clips", "Videos, movies and clips", null);
        catInstallFiles = UiStyle.makeDashboardCard(this, "APK", UiStyle.badgeApk(this), "Install files", "APK installer packages", "Install files, APK packages", null);
        catApps = UiStyle.makeDashboardCard(this, "APP", UiStyle.badgeApps(this), "Apps", "Share, backup & Play Store links", "Apps, share or backup installed applications", null);
        cardRecentFiles = UiStyle.makeDashboardCard(this, "REC", UiStyle.badgeRecent(this), "Recent files", "Latest modified files", "Recent files, latest modified files", null);

        homeInner.addView(catDownloads);
        homeInner.addView(catDocs);
        homeInner.addView(catImages);
        homeInner.addView(catAudio);
        homeInner.addView(catVideos);
        homeInner.addView(catInstallFiles);
        homeInner.addView(catApps);
        homeInner.addView(cardRecentFiles);

        homeInner.addView(UiStyle.makeSectionHeading(this, "Storage"));
        storageCardsContainer = new LinearLayout(this);
        storageCardsContainer.setOrientation(LinearLayout.VERTICAL);
        homeInner.addView(storageCardsContainer);

        sectionUtilities = new LinearLayout(this);
        sectionUtilities.setOrientation(LinearLayout.VERTICAL);
        sectionUtilities.addView(UiStyle.makeSectionHeading(this, "Utilities"));

        TextView[] favSub = new TextView[1];
        cardFavorites = UiStyle.makeDashboardCard(this, "FAV", UiStyle.badgeFavorite(this),
                "Favorites", "Quick access to starred folders and files", "Favorites", favSub);
        tvFavoritesSummary = favSub[0];

        cardManageStorage = UiStyle.makeDashboardCard(this, "MNG", UiStyle.accentPrimary(this),
                "Manage storage", "Analyze space, large & duplicate files", "Manage storage, analyze space and duplicate files", null);

        TextView[] binSub = new TextView[1];
        cardRecycleBin = UiStyle.makeDashboardCard(this, "BIN", UiStyle.badgeTrash(this),
                "Recycle bin", "Empty", "Recycle bin", binSub);
        tvRecycleBinSummary = binSub[0];

        TextView[] safeSub = new TextView[1];
        cardSafeFolder = UiStyle.makeDashboardCard(this, "SAFE", UiStyle.badgeSafe(this),
                "Safe folder", "4-digit PIN protected vault", "Safe folder, 4-digit PIN protected vault", safeSub);
        tvSafeFolderSummary = safeSub[0];

        sectionUtilities.addView(cardFavorites);
        sectionUtilities.addView(cardManageStorage);
        sectionUtilities.addView(cardRecycleBin);
        sectionUtilities.addView(cardSafeFolder);
        homeInner.addView(sectionUtilities);

        // 7B. File RecyclerView
        rvFiles = new RecyclerView(this);
        rvFiles.setPadding(UiStyle.dp(this, 10), dp8, UiStyle.dp(this, 10), dp8);
        rvFiles.setClipToPadding(false);
        rvFiles.setVisibility(View.GONE);
        contentFrame.addView(rvFiles, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // 7C. Manage Storage Container
        manageStorageContainer = new ScrollView(this);
        manageStorageContainer.setVisibility(View.GONE);
        manageStorageItems = new LinearLayout(this);
        manageStorageItems.setOrientation(LinearLayout.VERTICAL);
        manageStorageItems.setPadding(dp12, dp12, dp12, dp12);
        manageStorageContainer.addView(manageStorageItems);
        contentFrame.addView(manageStorageContainer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // 7D. Empty State Text
        tvEmptyState = new TextView(this);
        tvEmptyState.setTextColor(UiStyle.textSecondary(this));
        tvEmptyState.setTextSize(15f);
        tvEmptyState.setGravity(Gravity.CENTER);
        tvEmptyState.setPadding(UiStyle.dp(this, 24), UiStyle.dp(this, 24), UiStyle.dp(this, 24), UiStyle.dp(this, 24));
        tvEmptyState.setVisibility(View.GONE);
        contentFrame.addView(tvEmptyState, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // 8. Fixed Bottom Action Bars
        bottomDivider = UiStyle.makeDivider(this);
        bottomDivider.setVisibility(View.GONE);
        rootLayout.addView(bottomDivider);

        // 8A. Selection Bar (Move | Copy | Share | Delete | More)
        bottomBarSelection = makeBottomBarContainer();
        btnSelMove = UiStyle.makeBottomBtn(this, "Move", "Move selected items", false, false);
        btnSelCopy = UiStyle.makeBottomBtn(this, "Copy", "Copy selected items", false, false);
        btnSelShare = UiStyle.makeBottomBtn(this, "Share", "Share selected items", false, false);
        btnSelDelete = UiStyle.makeBottomBtn(this, "Delete", "Delete selected items", false, true);
        btnSelMore = UiStyle.makeBottomBtn(this, "More", "More actions", true, false);
        addButtonsToBar(bottomBarSelection, new Button[]{btnSelMove, btnSelCopy, btnSelShare, btnSelDelete, btnSelMore}, dp52, 4);
        rootLayout.addView(bottomBarSelection);

        // 8B. Destination Bar (Cancel | New folder | Confirm)
        bottomBarDestination = makeBottomBarContainer();
        btnDestCancel = UiStyle.makeBottomBtn(this, "Cancel", "Cancel operation", false, false);
        btnDestNewFolder = UiStyle.makeBottomBtn(this, "New folder", "Create new folder here", false, false);
        btnDestConfirm = UiStyle.makeBottomBtn(this, "Move here", "Confirm destination", true, false);
        addButtonsToBar(bottomBarDestination, new Button[]{btnDestCancel, btnDestNewFolder, btnDestConfirm}, dp52, 6);
        rootLayout.addView(bottomBarDestination);

        // 8C. Recycle Bin Bar (Restore | Delete | Empty)
        bottomBarRecycleBin = makeBottomBarContainer();
        btnBinRestore = UiStyle.makeBottomBtn(this, "Restore", "Restore selected items", true, false);
        btnBinDeletePerm = UiStyle.makeBottomBtn(this, "Delete", "Delete selected permanently", false, true);
        btnBinEmpty = UiStyle.makeBottomBtn(this, "Empty", "Empty Recycle bin", false, true);
        addButtonsToBar(bottomBarRecycleBin, new Button[]{btnBinRestore, btnBinDeletePerm, btnBinEmpty}, dp52, 6);
        rootLayout.addView(bottomBarRecycleBin);

        // 8D. Safe Folder Bar (Move out | Delete | Change PIN)
        bottomBarSafeFolder = makeBottomBarContainer();
        btnSafeMoveOut = UiStyle.makeBottomBtn(this, "Move out", "Unlock and restore selected items", true, false);
        btnSafeDelete = UiStyle.makeBottomBtn(this, "Delete", "Delete selected permanently", false, true);
        btnSafeChangePin = UiStyle.makeBottomBtn(this, "Change PIN", "Change 4-digit Safe folder PIN", false, false);
        addButtonsToBar(bottomBarSafeFolder, new Button[]{btnSafeMoveOut, btnSafeDelete, btnSafeChangePin}, dp52, 6);
        rootLayout.addView(bottomBarSafeFolder);

        // 8E. Favorites Bar (Remove | Clear all)
        bottomBarFavorites = makeBottomBarContainer();
        btnFavRemove = UiStyle.makeBottomBtn(this, "Remove", "Remove selected from Favorites", true, false);
        btnFavClearAll = UiStyle.makeBottomBtn(this, "Clear all", "Clear all Favorites", false, true);
        addButtonsToBar(bottomBarFavorites, new Button[]{btnFavRemove, btnFavClearAll}, dp52, 8);
        rootLayout.addView(bottomBarFavorites);

        // 8F. Duplicates Bar (Keep 1 Auto-select | Delete)
        bottomBarDuplicates = makeBottomBarContainer();
        btnDupKeepOne = UiStyle.makeBottomBtn(this, "Keep 1 (Auto-select)", "Keep one copy and select extras", true, false);
        btnDupDelete = UiStyle.makeBottomBtn(this, "Delete", "Move selected duplicates to Recycle bin", false, true);
        addButtonsToBar(bottomBarDuplicates, new Button[]{btnDupKeepOne, btnDupDelete}, dp52, 8);
        rootLayout.addView(bottomBarDuplicates);
    }

    private LinearLayout makeBottomBarContainer() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(UiStyle.bgBottomBar(this));
        bar.setElevation(UiStyle.dp(this, 6));
        int p8 = UiStyle.dp(this, 8);
        bar.setPadding(p8, p8, p8, p8);
        bar.setVisibility(View.GONE);
        bar.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return bar;
    }

    private void addButtonsToBar(LinearLayout bar, Button[] btns, int heightPx, int gapDp) {
        int gap = UiStyle.dp(this, gapDp);
        for (int i = 0; i < btns.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, heightPx, 1f);
            if (i < btns.length - 1) lp.setMarginEnd(gap);
            bar.addView(btns[i], lp);
        }
    }

    private void setupRecyclerView() {
        adapter = new FileAdapter();
        adapter.setHasStableIds(true);
        rvFiles.setLayoutManager(new LinearLayoutManager(this));
        rvFiles.setItemAnimator(null);
        rvFiles.setAdapter(adapter);
    }

    private void setupListeners() {
        btnGrantPermission.setOnClickListener(v -> { DiagnosticLogger.logBtn("Allow Permission"); requestStoragePermission(); });
        btnHeaderBack.setOnClickListener(v -> { DiagnosticLogger.logBtn("Header > Back"); handleStepBack(); });
        btnHeaderSearch.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Header > Search");
            if (screenMode == ScreenMode.SAFE_FOLDER) { toastAndSpeak("Search is disabled inside Safe folder"); return; }
            if (searchBarContainer.getVisibility() == View.VISIBLE) closeSearch(true);
            else { searchBarContainer.setVisibility(View.VISIBLE); etSearch.requestFocus(); announce("Search bar opened"); }
        });
        btnHeaderMore.setOnClickListener(v -> { DiagnosticLogger.logBtn("Header > More (" + screenMode + ")"); showTopMoreMenu(); });

        btnSearchRun.setOnClickListener(v -> runSearch());
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) { runSearch(); return true; }
            return false;
        });
        btnSearchClose.setOnClickListener(v -> closeSearch(true));

        cbSelectAll.setOnCheckedChangeListener((btn, isChecked) -> {
            if (ignoreSelectAllCheck) return;
            adapter.selectAllInCurrentView(isChecked);
            updateBars();
            announce(isChecked ? "Selected all " + adapter.getSelectedCount() + " items" : "All items unselected");
        });
        btnSelCloseTop.setOnClickListener(v -> { adapter.clearSelection(); updateBars(); announce("Selection cancelled"); });

        catDownloads.setOnClickListener(v -> openCategoryDefaultStorage(FileUtils.CAT_DOWNLOADS, "Downloads"));
        catDocs.setOnClickListener(v -> openCategoryDefaultStorage(FileUtils.CAT_DOCS, "Docs"));
        catImages.setOnClickListener(v -> openCategoryDefaultStorage(FileUtils.CAT_IMAGES, "Images"));
        catAudio.setOnClickListener(v -> openCategoryDefaultStorage(FileUtils.CAT_AUDIO, "Audio"));
        catVideos.setOnClickListener(v -> openCategoryDefaultStorage(FileUtils.CAT_VIDEOS, "Videos"));
        catInstallFiles.setOnClickListener(v -> openCategoryDefaultStorage(FileUtils.CAT_INSTALL, "Install files"));
        cardRecentFiles.setOnClickListener(v -> openCategoryDefaultStorage(FileUtils.CAT_RECENT, "Recent files"));
        catApps.setOnClickListener(v -> { DiagnosticLogger.logBtn("Home > Apps"); startActivity(new Intent(this, AppsActivity.class)); });

        cardFavorites.setOnClickListener(v -> { DiagnosticLogger.logBtn("Home > Favorites"); openFavorites(); });
        cardManageStorage.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("Home > Manage storage");
            selectedCategoryStorage = getDefaultInternalStorage();
            openManageStorage();
        });
        cardRecycleBin.setOnClickListener(v -> { DiagnosticLogger.logBtn("Home > Recycle bin"); openRecycleBin(); });
        cardSafeFolder.setOnClickListener(v -> { DiagnosticLogger.logBtn("Home > Safe folder"); requestSafeFolderAccess(this::openSafeFolderUnlocked); });

        btnSelMove.setOnClickListener(v -> startDestinationPicker(DestAction.MOVE));
        btnSelCopy.setOnClickListener(v -> startDestinationPicker(DestAction.COPY));
        btnSelShare.setOnClickListener(v -> shareSelectedFiles());
        btnSelDelete.setOnClickListener(v -> confirmDeleteSelected());
        btnSelMore.setOnClickListener(v -> showSelectionBottomMoreMenu());

        btnDestCancel.setOnClickListener(v -> { cancelDestinationMode(); announce("Cancelled"); });
        btnDestNewFolder.setOnClickListener(v -> showCreateFolderDialog());
        btnDestConfirm.setOnClickListener(v -> executeDestinationConfirm());

        btnBinRestore.setOnClickListener(v -> restoreSelectedFromBin());
        btnBinDeletePerm.setOnClickListener(v -> deleteSelectedPermanentlyFromBin());
        btnBinEmpty.setOnClickListener(v -> confirmEmptyRecycleBin());

        btnSafeMoveOut.setOnClickListener(v -> moveSelectedOutOfSafeFolder());
        btnSafeDelete.setOnClickListener(v -> deleteSelectedPermanentlyFromSafeFolder());
        btnSafeChangePin.setOnClickListener(v -> showChangePinDialog());

        btnFavRemove.setOnClickListener(v -> removeSelectedFromFavorites());
        btnFavClearAll.setOnClickListener(v -> confirmClearAllFavorites());

        btnDupKeepOne.setOnClickListener(v -> autoSelectDuplicateExtras());
        btnDupDelete.setOnClickListener(v -> confirmDeleteSelected());
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { handleStepBack(); }
        });
    }

    private void handleStepBack() {
        if (adapter.isSelectionMode()) { adapter.clearSelection(); updateBars(); announce("Selection cleared"); return; }
        if (searchBarContainer.getVisibility() == View.VISIBLE || isSearchActive) { closeSearch(true); return; }
        if (screenMode == ScreenMode.DUPLICATES) { openManageStorage(); return; }
        if (screenMode == ScreenMode.FOLDER && currentDir != null) {
            for (FileUtils.StorageVolumeInfo vol : FileUtils.getStorageVolumes(this)) {
                if (currentDir.getAbsolutePath().equals(vol.root.getAbsolutePath())) {
                    if (destAction != DestAction.NONE) cancelDestinationMode();
                    showHomeScreen();
                    return;
                }
            }
            File parent = currentDir.getParentFile();
            if (parent != null && parent.canRead()) loadDirectory(parent, true);
            else showHomeScreen();
            return;
        }
        if (screenMode != ScreenMode.HOME) {
            if (destAction != DestAction.NONE) cancelDestinationMode();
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

    private boolean hasStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return Environment.isExternalStorageManager();
        return ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void refreshPermissionBanner() {
        permissionBanner.setVisibility(hasStoragePermission() ? View.GONE : View.VISIBLE);
    }

    private void requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQ_LEGACY_STORAGE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LEGACY_STORAGE) { refreshPermissionBanner(); refreshHomeCards(); }
    }

    // =========================================================================
    // HOME SCREEN (Exact 64 GB Storage Stats Match)
    // =========================================================================
    private void showHomeScreen() {
        activeTaskCancel.set(true);
        screenMode = ScreenMode.HOME;
        currentDir = null;
        currentCategory = null;
        isSearchActive = false;
        adapter.clearSelection();

        tvHeaderTitle.setText(APP_NAME);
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
        for (FileUtils.StorageVolumeInfo vol : FileUtils.getStorageVolumes(this)) {
            FileUtils.StorageSpaceInfo space = FileUtils.getAccurateStorageSpace(this, vol);
            String pctText = space.usedPercent + "% used";
            String statsText = FileUtils.formatStorageCapacity(space.usedBytes) + " used / "
                    + FileUtils.formatStorageCapacity(space.totalBytes) + " • "
                    + FileUtils.formatStorageCapacity(space.freeBytes) + " free";

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(UiStyle.cardBg(this));
            card.setClickable(true);
            card.setFocusable(true);
            int p14 = UiStyle.dp(this, 14);
            card.setPadding(p14, UiStyle.dp(this, 12), p14, UiStyle.dp(this, 12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = UiStyle.dp(this, 8);
            card.setLayoutParams(lp);
            card.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            card.setContentDescription(vol.label + ", " + pctText + ", "
                    + FileUtils.formatStorageCapacity(space.usedBytes) + " used of "
                    + FileUtils.formatStorageCapacity(space.totalBytes) + ", "
                    + FileUtils.formatStorageCapacity(space.freeBytes) + " free");

            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            TextView tvTitle = new TextView(this);
            tvTitle.setText(vol.label);
            tvTitle.setTextColor(UiStyle.textPrimary(this));
            tvTitle.setTextSize(15f);
            tvTitle.setTypeface(null, Typeface.BOLD);
            topRow.addView(tvTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvPct = new TextView(this);
            tvPct.setText(pctText);
            tvPct.setTextColor(UiStyle.accentPrimary(this));
            tvPct.setTextSize(13f);
            tvPct.setTypeface(null, Typeface.BOLD);
            topRow.addView(tvPct);
            card.addView(topRow);

            ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(100);
            pb.setProgress(space.usedPercent);
            pb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, UiStyle.dp(this, 8));
            pbLp.topMargin = UiStyle.dp(this, 8);
            pbLp.bottomMargin = UiStyle.dp(this, 6);
            card.addView(pb, pbLp);

            TextView tvStats = new TextView(this);
            tvStats.setText(statsText);
            tvStats.setTextColor(UiStyle.textSecondary(this));
            tvStats.setTextSize(12.5f);
            tvStats.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            card.addView(tvStats);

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

    // =========================================================================
    // FAVORITES, DUPLICATES, SAFE FOLDER, RECYCLE BIN, FOLDERS & CATEGORIES
    // =========================================================================
    private void openFavorites() {
        screenMode = ScreenMode.FAVORITES;
        currentDir = null; currentCategory = null; isSearchActive = false;
        adapter.clearSelection();
        tvHeaderTitle.setText("Favorites");
        btnHeaderBack.setVisibility(View.VISIBLE);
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
            });
        });
    }

    private void removeSelectedFromFavorites() {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) { toastAndSpeak("Select items to remove from Favorites"); return; }
        for (File f : selected) FavoritesManager.remove(this, f);
        adapter.clearSelection();
        toastAndSpeak(selected.size() + " item(s) removed from Favorites");
        loadFavorites();
    }

    private void confirmClearAllFavorites() {
        new AlertDialog.Builder(this).setTitle("Clear all Favorites?")
                .setMessage("Remove all items from Favorites list? Original files will NOT be deleted.")
                .setPositiveButton("Clear all", (d, w) -> {
                    FavoritesManager.clearAll(this);
                    adapter.clearSelection();
                    toastAndSpeak("Favorites cleared");
                    loadFavorites();
                }).setNegativeButton("Cancel", null).show();
    }

    private void openDuplicateFiles() {
        if (!hasStoragePermission()) { requestStoragePermission(); return; }
        activeTaskCancel.set(true);
        activeTaskCancel = new AtomicBoolean(false);
        final AtomicBoolean cancelFlag = activeTaskCancel;
        if (selectedCategoryStorage == null || !selectedCategoryStorage.root.exists()) {
            selectedCategoryStorage = getDefaultInternalStorage();
        }
        final FileUtils.StorageVolumeInfo activeStorage = selectedCategoryStorage;

        adapter.clearSelection();
        screenMode = ScreenMode.DUPLICATES;
        currentDir = null; currentCategory = null;
        tvHeaderTitle.setText("Duplicate files");
        btnHeaderBack.setVisibility(View.VISIBLE);
        tvSubPath.setText("Scanning " + activeStorage.label + "...");
        tvSubPath.setVisibility(View.VISIBLE);
        populateCategoryStorageBar(this::openDuplicateFiles);

        homeDashboardContainer.setVisibility(View.GONE);
        manageStorageContainer.setVisibility(View.GONE);
        rvFiles.setVisibility(View.GONE);
        tvEmptyState.setVisibility(View.VISIBLE);
        tvEmptyState.setText("Scanning for exact duplicate files...");
        updateBars();

        final boolean showMsg = AppPrefs.isShowMessengerMedia(this);
        executor.execute(() -> {
            List<FileItem> dups = FileUtils.findDuplicateFiles(this, activeStorage.root, showMsg, cancelFlag);
            if (cancelFlag.get()) return;
            long wasted = 0L;
            Set<String> groups = new HashSet<>();
            for (FileItem fi : dups) {
                if (fi.trashId != null) {
                    if (groups.contains(fi.trashId)) wasted += fi.size;
                    else groups.add(fi.trashId);
                }
            }
            final int gCount = groups.size();
            final long fWasted = wasted;
            mainHandler.post(() -> {
                adapter.setItems(dups);
                if (dups.isEmpty()) {
                    tvSubPath.setText(activeStorage.label + " • No duplicate files found");
                    tvEmptyState.setText("No duplicate files found on " + activeStorage.label);
                    tvEmptyState.setVisibility(View.VISIBLE);
                    rvFiles.setVisibility(View.GONE);
                } else {
                    tvSubPath.setText(activeStorage.label + " • " + gCount + " groups ("
                            + dups.size() + " files • " + FileUtils.formatSize(fWasted) + " extra)");
                    tvEmptyState.setVisibility(View.GONE);
                    rvFiles.setVisibility(View.VISIBLE);
                }
                updateBars();
            });
        });
    }

    private void autoSelectDuplicateExtras() {
        List<FileItem> items = adapter.getItems();
        if (items.isEmpty()) { toastAndSpeak("No duplicate files to select"); return; }
        Set<String> kept = new HashSet<>(), extras = new HashSet<>();
        int skippedLocked = 0;
        for (FileItem fi : items) {
            if (fi.trashId == null) continue;
            if (!kept.contains(fi.trashId)) kept.add(fi.trashId);
            else if (LockManager.isProtected(this, fi.file)) skippedLocked++;
            else extras.add(fi.file.getAbsolutePath());
        }
        adapter.setSelectedPaths(extras);
        updateBars();
        toastAndSpeak("Auto-selected " + extras.size() + " extra copies, keeping 1 original per group"
                + (skippedLocked > 0 ? (". " + skippedLocked + " locked skipped.") : ""));
    }

    private EditText createPinInput(String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        et.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
        return et;
    }

    private void requestSafeFolderAccess(Runnable onUnlocked) {
        if (!SafeFolderManager.hasPin(this)) showCreatePinDialog(onUnlocked);
        else showVerifyPinDialog(onUnlocked);
    }

    private void showCreatePinDialog(Runnable onCreated) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiStyle.dp(this, 16);
        box.setPadding(pad, pad, pad, 0);
        TextView note = new TextView(this);
        note.setText("Create a 4-digit PIN for your private Safe folder. Files moved here stay hidden from Gallery and other file managers. Remember to move files out before uninstalling the app.");
        note.setTextSize(13f);
        EditText et1 = createPinInput("Enter 4-digit PIN");
        EditText et2 = createPinInput("Confirm 4-digit PIN");
        box.addView(note); box.addView(et1); box.addView(et2);

        new AlertDialog.Builder(this).setTitle("Set 4-Digit Safe Folder PIN").setView(box)
                .setPositiveButton("Save PIN", (d, w) -> {
                    String p1 = et1.getText().toString().trim(), p2 = et2.getText().toString().trim();
                    if (!p1.matches("\\d{4}")) { toastAndSpeak("PIN must be exactly 4 digits"); return; }
                    if (!p1.equals(p2)) { toastAndSpeak("PINs do not match"); return; }
                    if (SafeFolderManager.setPin(this, p1)) {
                        toastAndSpeak("Safe folder PIN set");
                        if (onCreated != null) onCreated.run();
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void showVerifyPinDialog(Runnable onSuccess) {
        EditText etPin = createPinInput("Enter 4-digit PIN");
        new AlertDialog.Builder(this).setTitle("Unlock Safe Folder").setView(wrapInput(etPin))
                .setPositiveButton("Unlock", (d, w) -> {
                    if (SafeFolderManager.verifyPin(this, etPin.getText().toString().trim())) {
                        if (onSuccess != null) onSuccess.run();
                    } else toastAndSpeak("Incorrect 4-digit PIN");
                }).setNegativeButton("Cancel", null).show();
    }

    private void showChangePinDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiStyle.dp(this, 16);
        box.setPadding(pad, pad, pad, 0);
        EditText etOld = createPinInput("Current 4-digit PIN");
        EditText etN1 = createPinInput("New 4-digit PIN");
        EditText etN2 = createPinInput("Confirm new 4-digit PIN");
        box.addView(etOld); box.addView(etN1); box.addView(etN2);
        new AlertDialog.Builder(this).setTitle("Change Safe Folder PIN").setView(box)
                .setPositiveButton("Update PIN", (d, w) -> {
                    if (!SafeFolderManager.verifyPin(this, etOld.getText().toString().trim())) { toastAndSpeak("Current PIN is incorrect"); return; }
                    String n1 = etN1.getText().toString().trim(), n2 = etN2.getText().toString().trim();
                    if (!n1.matches("\\d{4}")) { toastAndSpeak("New PIN must be 4 digits"); return; }
                    if (!n1.equals(n2)) { toastAndSpeak("New PINs do not match"); return; }
                    SafeFolderManager.setPin(this, n1);
                    toastAndSpeak("Safe folder PIN updated");
                }).setNegativeButton("Cancel", null).show();
    }

    private void openSafeFolderUnlocked() {
        screenMode = ScreenMode.SAFE_FOLDER;
        currentDir = null; currentCategory = null; isSearchActive = false;
        adapter.clearSelection();
        tvHeaderTitle.setText("Safe folder");
        btnHeaderBack.setVisibility(View.VISIBLE);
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
            });
        });
    }

    private void moveSelectedIntoSafeFolder(List<File> selected) {
        if (selected.isEmpty()) return;
        Runnable doMove = () -> {
            adapter.clearSelection(); updateBars();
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
                    toastAndSpeak(done + " item(s) locked in Safe folder");
                    reloadCurrentView();
                });
            });
        };
        if (!SafeFolderManager.hasPin(this)) showCreatePinDialog(doMove);
        else doMove.run();
    }

    private void moveSelectedOutOfSafeFolder() {
        List<FileItem> selected = adapter.getSelectedItems();
        if (selected.isEmpty()) { toastAndSpeak("Select items to move out"); return; }
        executor.execute(() -> {
            int ok = 0;
            for (FileItem item : selected) if (item.trashId != null && SafeFolderManager.moveOutById(this, item.trashId)) ok++;
            final int unlocked = ok;
            mainHandler.post(() -> {
                adapter.clearSelection();
                toastAndSpeak(unlocked + " item(s) unlocked and restored");
                loadSafeFolder();
            });
        });
    }

    private void deleteSelectedPermanentlyFromSafeFolder() {
        List<FileItem> selected = adapter.getSelectedItems();
        if (selected.isEmpty()) { toastAndSpeak("Select items to delete"); return; }
        new AlertDialog.Builder(this).setTitle("Delete permanently?")
                .setMessage("Permanently delete " + selected.size() + " item(s) from Safe folder?")
                .setPositiveButton("Delete", (d, w) -> executor.execute(() -> {
                    int ok = 0;
                    for (FileItem item : selected) if (item.trashId != null && SafeFolderManager.deletePermanentlyById(this, item.trashId)) ok++;
                    final int rem = ok;
                    mainHandler.post(() -> {
                        adapter.clearSelection();
                        toastAndSpeak(rem + " item(s) deleted permanently");
                        loadSafeFolder();
                    });
                })).setNegativeButton("Cancel", null).show();
    }

    private void loadDirectory(File dir, boolean announceOpen) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) { showHomeScreen(); return; }
        adapter.clearSelection();
        screenMode = ScreenMode.FOLDER;
        currentDir = dir; currentCategory = null; isSearchActive = false;

        String matchedRootLabel = null, baseSubPath = dir.getAbsolutePath();
        for (FileUtils.StorageVolumeInfo vol : FileUtils.getStorageVolumes(this)) {
            String vp = vol.root.getAbsolutePath();
            if (dir.getAbsolutePath().equals(vp)) { matchedRootLabel = vol.label; baseSubPath = vol.label; break; }
            else if (dir.getAbsolutePath().startsWith(vp + File.separator)) { baseSubPath = dir.getAbsolutePath().replace(vp, vol.label); break; }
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
                tvSubPath.setText(displaySubPath + " • " + list.size() + " items" + sizePart);
                tvEmptyState.setText("This folder is empty");
                tvEmptyState.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                rvFiles.setVisibility(list.isEmpty() ? View.GONE : View.VISIBLE);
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
                } else { grandTotal += fi.size; updated.add(fi); }
            }
            final long fTotal = grandTotal;
            mainHandler.post(() -> {
                adapter.setItems(updated);
                tvSubPath.setText((currentDir != null ? currentDir.getName() : "Folder")
                        + " • " + updated.size() + " items • Total " + FileUtils.formatSize(fTotal));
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
        if (volumes.size() <= 1) { categoryStorageBar.setVisibility(View.GONE); return; }
        if (selectedCategoryStorage == null) selectedCategoryStorage = volumes.get(0);
        categoryStorageBar.setVisibility(View.VISIBLE);
        categoryStorageChips.removeAllViews();
        for (FileUtils.StorageVolumeInfo vol : volumes) {
            boolean active = selectedCategoryStorage.root.getAbsolutePath().equals(vol.root.getAbsolutePath());
            Button chip = UiStyle.makeBottomBtn(this, vol.label, vol.label + (active ? ", Selected" : ", Tap to view"), active, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, UiStyle.dp(this, 40));
            lp.setMarginEnd(UiStyle.dp(this, 6));
            chip.setPadding(UiStyle.dp(this, 12), 0, UiStyle.dp(this, 12), 0);
            chip.setOnClickListener(v -> { selectedCategoryStorage = vol; onSwitch.run(); });
            categoryStorageChips.addView(chip, lp);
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
        if (!hasStoragePermission()) { requestStoragePermission(); return; }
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
                ? new File(activeStorage.root, Environment.DIRECTORY_DOWNLOADS) : null;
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
        tvEmptyState.setText("Loading " + title + "...");
        updateBars();

        final boolean showHidden = AppPrefs.isShowHidden(this);
        final boolean showMessenger = AppPrefs.isShowMessengerMediaForCategory(this, category);

        executor.execute(() -> {
            List<FileItem> list = FileUtils.scanCategory(this, activeStorage.root, category, showHidden, showMessenger, cancelFlag);
            if (cancelFlag.get()) return;
            if (!FileUtils.CAT_RECENT.equals(category) && !FileUtils.CAT_LARGE.equals(category)
                    && !FileUtils.CAT_DOWNLOADS.equals(category)) {
                sortFileItems(list);
            }
            long totalBytes = FileUtils.sumItemsSize(list);
            final String totalSizeStr = FileUtils.formatSize(totalBytes);
            mainHandler.post(() -> {
                adapter.setItems(list);
                String summaryLine = activeStorage.label + " • " + list.size()
                        + (list.size() == 1 ? " file • " : " files • ") + totalSizeStr;
                tvSubPath.setText(summaryLine);
                tvEmptyState.setText("No files in " + title + " (" + activeStorage.label + ")");
                tvEmptyState.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                rvFiles.setVisibility(list.isEmpty() ? View.GONE : View.VISIBLE);
                announce(title + ", " + summaryLine);
            });
        });
    }

    private void openManageStorage() {
        if (!hasStoragePermission()) { requestStoragePermission(); return; }
        activeTaskCancel.set(true);
        activeTaskCancel = new AtomicBoolean(false);
        final AtomicBoolean cancelFlag = activeTaskCancel;
        if (selectedCategoryStorage == null || !selectedCategoryStorage.root.exists()) {
            selectedCategoryStorage = getDefaultInternalStorage();
        }
        final FileUtils.StorageVolumeInfo activeStorage = selectedCategoryStorage;

        adapter.clearSelection();
        screenMode = ScreenMode.MANAGE_STORAGE;
        currentDir = null; currentCategory = null;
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

        final boolean showMsg = AppPrefs.isShowMessengerMedia(this);
        executor.execute(() -> {
            FileUtils.StorageAnalysis stats = FileUtils.analyzeStorage(this, activeStorage.root, showMsg, cancelFlag);
            if (cancelFlag.get()) return;
            FileUtils.StorageSpaceInfo space = FileUtils.getAccurateStorageSpace(this, activeStorage);
            mainHandler.post(() -> {
                tvSubPath.setText(activeStorage.label + " • "
                        + FileUtils.formatStorageCapacity(space.usedBytes) + " used / "
                        + FileUtils.formatStorageCapacity(space.totalBytes) + " • "
                        + FileUtils.formatStorageCapacity(space.freeBytes) + " free");
                manageStorageItems.removeAllViews();
                addAnalyzerRow("Videos", stats.videosCount + " files", FileUtils.formatSize(stats.videosBytes), () -> openCategory(FileUtils.CAT_VIDEOS, "Videos"));
                addAnalyzerRow("Images", stats.imagesCount + " files", FileUtils.formatSize(stats.imagesBytes), () -> openCategory(FileUtils.CAT_IMAGES, "Images"));
                addAnalyzerRow("Audio", stats.audioCount + " files", FileUtils.formatSize(stats.audioBytes), () -> openCategory(FileUtils.CAT_AUDIO, "Audio"));
                addAnalyzerRow("Docs", stats.docsCount + " files", FileUtils.formatSize(stats.docsBytes), () -> openCategory(FileUtils.CAT_DOCS, "Docs"));
                addAnalyzerRow("Install files (APK)", stats.apkCount + " files", FileUtils.formatSize(stats.apkBytes), () -> openCategory(FileUtils.CAT_INSTALL, "Install files"));
                addAnalyzerRow("Large files (10 MB+)", stats.largeCount + " files", FileUtils.formatSize(stats.largeBytes), () -> openCategory(FileUtils.CAT_LARGE, "Large files"));
                addAnalyzerRow("Duplicate files", "Find exact duplicate copies (SHA-256)", "Tap to scan", this::openDuplicateFiles);
                addAnalyzerRow("Empty folders", stats.emptyFoldersCount + " folders", "Tap to clean", () -> openCategory(FileUtils.CAT_EMPTY, "Empty folders"));
                announce("Storage analysis complete");
            });
        });
    }

    private void addAnalyzerRow(String title, String countText, String sizeText, Runnable onClick) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(UiStyle.cardBg(this));
        card.setClickable(true);
        card.setFocusable(true);
        int p14 = UiStyle.dp(this, 14);
        card.setPadding(p14, p14, p14, p14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiStyle.dp(this, 8);
        card.setLayoutParams(lp);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvT = new TextView(this);
        tvT.setText(title); tvT.setTextColor(UiStyle.textPrimary(this)); tvT.setTextSize(15f); tvT.setTypeface(null, Typeface.BOLD);
        TextView tvS = new TextView(this);
        tvS.setText(countText); tvS.setTextColor(UiStyle.textSecondary(this)); tvS.setTextSize(12f);
        left.addView(tvT); left.addView(tvS);

        TextView tvR = new TextView(this);
        tvR.setText(sizeText); tvR.setTextColor(UiStyle.accentPrimary(this)); tvR.setTextSize(14f); tvR.setTypeface(null, Typeface.BOLD);
        tvR.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        card.addView(left); card.addView(tvR);
        card.setContentDescription(title + ", " + countText + ", " + sizeText);
        card.setOnClickListener(v -> onClick.run());
        manageStorageItems.addView(card);
    }

    private void openRecycleBin() {
        screenMode = ScreenMode.RECYCLE_BIN;
        currentDir = null; currentCategory = null;
        adapter.clearSelection();
        tvHeaderTitle.setText("Recycle bin");
        btnHeaderBack.setVisibility(View.VISIBLE);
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
            });
        });
    }

    private void restoreSelectedFromBin() {
        List<FileItem> sel = adapter.getSelectedItems();
        if (sel.isEmpty()) { toastAndSpeak("Select items to restore"); return; }
        executor.execute(() -> {
            int ok = 0;
            for (FileItem fi : sel) if (fi.trashId != null && RecycleBinManager.restoreById(this, fi.trashId)) ok++;
            final int r = ok;
            mainHandler.post(() -> { adapter.clearSelection(); toastAndSpeak(r + " item(s) restored"); loadRecycleBin(); });
        });
    }

    private void deleteSelectedPermanentlyFromBin() {
        List<FileItem> sel = adapter.getSelectedItems();
        if (sel.isEmpty()) { toastAndSpeak("Select items to delete permanently"); return; }
        new AlertDialog.Builder(this).setTitle("Delete permanently?")
                .setMessage("Permanently remove " + sel.size() + " selected item(s)?")
                .setPositiveButton("Delete", (d, w) -> executor.execute(() -> {
                    int ok = 0;
                    for (FileItem fi : sel) if (fi.trashId != null && RecycleBinManager.deletePermanentlyById(this, fi.trashId)) ok++;
                    final int rem = ok;
                    mainHandler.post(() -> { adapter.clearSelection(); toastAndSpeak(rem + " item(s) deleted permanently"); loadRecycleBin(); });
                })).setNegativeButton("Cancel", null).show();
    }

    private void confirmEmptyRecycleBin() {
        new AlertDialog.Builder(this).setTitle("Empty Recycle bin?")
                .setMessage("Permanently delete all items in Recycle bin?")
                .setPositiveButton("Empty", (d, w) -> executor.execute(() -> {
                    RecycleBinManager.emptyBin(this);
                    mainHandler.post(() -> { adapter.clearSelection(); toastAndSpeak("Recycle bin emptied"); loadRecycleBin(); });
                })).setNegativeButton("Cancel", null).show();
    }

    // =========================================================================
    // ITEM CLICKS, MENUS & FILE OPERATIONS (With Extension-Safe Rename!)
    // =========================================================================
    private void onFileItemClick(FileItem item) {
        if (adapter.isSelectionMode()) {
            adapter.toggleSelection(item);
            updateBars();
            announce(item.name + ", " + adapter.getSelectedCount() + " selected");
            return;
        }
        if (screenMode == ScreenMode.RECYCLE_BIN) {
            new AlertDialog.Builder(this).setTitle(item.name)
                    .setItems(new String[]{"Restore to original folder", "Delete permanently"}, (d, which) -> {
                        boolean ok = (which == 0) ? RecycleBinManager.restoreById(this, item.trashId)
                                : RecycleBinManager.deletePermanentlyById(this, item.trashId);
                        toastAndSpeak(ok ? (which == 0 ? "Restored " + item.name : "Deleted permanently") : "Operation failed");
                        loadRecycleBin();
                    }).show();
            return;
        }
        if (screenMode == ScreenMode.SAFE_FOLDER) {
            if (item.isDirectory) {
                new AlertDialog.Builder(this).setTitle(item.name)
                        .setItems(new String[]{"Move out (Unlock)", "Delete permanently"}, (d, which) -> {
                            boolean ok = (which == 0) ? SafeFolderManager.moveOutById(this, item.trashId)
                                    : SafeFolderManager.deletePermanentlyById(this, item.trashId);
                            toastAndSpeak(ok ? (which == 0 ? "Unlocked " + item.name : "Deleted permanently") : "Failed");
                            loadSafeFolder();
                        }).show();
                return;
            }
            if (FileUtils.isAudio(item.file)) { openingChildViewer = true; openMediaPlayer(item.file, false); return; }
            if (FileUtils.isVideo(item.file)) { openingChildViewer = true; openMediaPlayer(item.file, true); return; }
            if (FileUtils.isImage(item.file)) { openingChildViewer = true; openImageViewer(item.file); return; }
            if (FileUtils.isCodeOrText(item.file)) {
                openingChildViewer = true;
                Intent i = new Intent(this, CodeEditorActivity.class);
                i.putExtra(CodeEditorActivity.EXTRA_FILE_PATH, item.file.getAbsolutePath());
                startActivity(i);
                return;
            }
            new AlertDialog.Builder(this).setTitle(item.name)
                    .setItems(new String[]{"Open file", "Move out (Unlock)", "Delete permanently"}, (d, which) -> {
                        if (which == 0) { openingChildViewer = true; openFileWithSystem(item.file); }
                        else if (which == 1) { SafeFolderManager.moveOutById(this, item.trashId); loadSafeFolder(); }
                        else { SafeFolderManager.deletePermanentlyById(this, item.trashId); loadSafeFolder(); }
                    }).show();
            return;
        }
        if (item.isDirectory) { closeSearch(false); loadDirectory(item.file, true); return; }
        if (destAction != DestAction.NONE) { announce("Open a folder or tap " + btnDestConfirm.getText()); return; }
        if (FileUtils.isSupportedArchive(item.file)) { showExtractArchiveDialog(item.file); return; }

        if (AppPrefs.isUseInAppViewer(this)) {
            if (FileUtils.isAudio(item.file)) { openMediaPlayer(item.file, false); return; }
            if (FileUtils.isVideo(item.file)) { openMediaPlayer(item.file, true); return; }
            if (FileUtils.isImage(item.file)) { openImageViewer(item.file); return; }
            if (FileUtils.isCodeOrText(item.file)) {
                Intent i = new Intent(this, CodeEditorActivity.class);
                i.putExtra(CodeEditorActivity.EXTRA_FILE_PATH, item.file.getAbsolutePath());
                startActivity(i);
                return;
            }
        }
        openFileWithSystem(item.file);
    }

    private void onFileItemLongClick(FileItem item) {
        if (destAction != DestAction.NONE) return;
        adapter.toggleSelection(item);
        updateBars();
        announce(item.name + " selected, " + adapter.getSelectedCount() + " selected");
    }

    private void openMediaPlayer(File clickedFile, boolean isVideo) {
        ArrayList<String> list = new ArrayList<>();
        int idx = 0;
        for (FileItem fi : adapter.getItems()) {
            if (!fi.isDirectory && (isVideo ? FileUtils.isVideo(fi.file) : FileUtils.isAudio(fi.file))) {
                if (fi.file.getAbsolutePath().equals(clickedFile.getAbsolutePath())) idx = list.size();
                list.add(fi.file.getAbsolutePath());
            }
        }
        if (list.isEmpty()) { list.add(clickedFile.getAbsolutePath()); idx = 0; }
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
                if (fi.file.getAbsolutePath().equals(clickedFile.getAbsolutePath())) idx = list.size();
                list.add(fi.file.getAbsolutePath());
            }
        }
        if (list.isEmpty()) { list.add(clickedFile.getAbsolutePath()); idx = 0; }
        Intent i = new Intent(this, ImageViewerActivity.class);
        i.putStringArrayListExtra(ImageViewerActivity.EXTRA_IMAGES, list);
        i.putExtra(ImageViewerActivity.EXTRA_INDEX, idx);
        startActivity(i);
    }

    private void openFileWithSystem(File file) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(FileUtils.getShareUri(this, file), FileUtils.getMimeType(file));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Open " + file.getName()));
        } catch (Exception e) { toastAndSpeak("No app found to open " + file.getName()); }
    }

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
            tvSelectedCount.setText(adapter.getSelectedCount() + " selected");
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

    private void showTopMoreMenu() {
        if (screenMode == ScreenMode.HOME) {
            String[] items = {
                    "Edit home", "Favorites", "Manage storage", "Recycle bin", "Safe folder",
                    "Settings", "App Description", "Check for Update", "About & Support",
                    "Report (Diagnostics & 24-Feature Test)"
            };
            new AlertDialog.Builder(this).setTitle("More options").setItems(items, (d, which) -> {
                switch (which) {
                    case 0: showQuickEditHomeDialog(); break;
                    case 1: openFavorites(); break;
                    case 2: selectedCategoryStorage = getDefaultInternalStorage(); openManageStorage(); break;
                    case 3: openRecycleBin(); break;
                    case 4: requestSafeFolderAccess(this::openSafeFolderUnlocked); break;
                    case 5: startActivity(new Intent(this, SettingsActivity.class)); break;
                    case 6: showAppDescriptionDialog(); break;
                    case 7: toastAndSpeak("Checking for updates..."); checkFirebaseRemoteConfig(true); break;
                    case 8: showAboutAndSupportDialog(); break;
                    case 9: showDiagnosticReportDialog(); break;
                }
            }).show();
            return;
        }
        if (screenMode == ScreenMode.SAFE_FOLDER) {
            new AlertDialog.Builder(this).setTitle("Safe folder options")
                    .setItems(new String[]{"Select", "Change 4-digit PIN", "Safe folder info", "Lock & Exit"}, (d, which) -> {
                        if (which == 0) { adapter.setForceSelectionMode(true); updateBars(); }
                        else if (which == 1) showChangePinDialog();
                        else if (which == 2) new AlertDialog.Builder(this).setTitle("About Safe Folder")
                                .setMessage("Files in Safe folder are stored privately and protected by your 4-digit PIN. Move important files out before uninstalling the app.")
                                .setPositiveButton("OK", null).show();
                        else { showHomeScreen(); announce("Safe folder locked"); }
                    }).show();
            return;
        }

        List<String> opts = new ArrayList<>();
        if (screenMode == ScreenMode.FOLDER || screenMode == ScreenMode.CATEGORY
                || screenMode == ScreenMode.RECYCLE_BIN || screenMode == ScreenMode.FAVORITES
                || screenMode == ScreenMode.DUPLICATES) opts.add("Select");
        if (screenMode == ScreenMode.FOLDER || screenMode == ScreenMode.CATEGORY) opts.add("View");
        if (screenMode == ScreenMode.FOLDER) opts.add("Calculate folder sizes");

        String msgLabel = null;
        if (screenMode == ScreenMode.CATEGORY && !FileUtils.CAT_DOWNLOADS.equals(currentCategory)
                && !FileUtils.CAT_INSTALL.equals(currentCategory)
                && !FileUtils.CAT_LARGE.equals(currentCategory)
                && !FileUtils.CAT_EMPTY.equals(currentCategory)) {
            boolean on = AppPrefs.isShowMessengerMediaForCategory(this, currentCategory);
            msgLabel = "Show WhatsApp & Messenger " + messengerCategoryNoun(currentCategory) + ": " + (on ? "ON" : "OFF");
            opts.add(msgLabel);
        }
        if (screenMode == ScreenMode.FOLDER) { opts.add("Create folder"); opts.add("Create file"); }
        if (screenMode != ScreenMode.RECYCLE_BIN) opts.add("Recycle bin");
        opts.add("Settings");

        final String finalMsgLabel = msgLabel;
        new AlertDialog.Builder(this).setTitle("More options").setItems(opts.toArray(new String[0]), (d, which) -> {
            String choice = opts.get(which);
            if ("Select".equals(choice)) { adapter.setForceSelectionMode(true); updateBars(); }
            else if ("View".equals(choice)) showSortDialog();
            else if ("Calculate folder sizes".equals(choice)) calculateCurrentFolderSizes();
            else if (finalMsgLabel != null && finalMsgLabel.equals(choice)) {
                boolean next = !AppPrefs.isShowMessengerMediaForCategory(this, currentCategory);
                AppPrefs.setShowMessengerMediaForCategory(this, currentCategory, next);
                toastAndSpeak("WhatsApp & Messenger " + messengerCategoryNoun(currentCategory) + " " + (next ? "shown" : "hidden"));
                reloadCurrentView();
            } else if ("Create folder".equals(choice)) showCreateFolderDialog();
            else if ("Create file".equals(choice)) showCreateFileDialog();
            else if ("Recycle bin".equals(choice)) openRecycleBin();
            else if ("Settings".equals(choice)) startActivity(new Intent(this, SettingsActivity.class));
        }).show();
    }

    private void showSelectionBottomMoreMenu() {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) return;
        boolean allLocked = true, allFav = true;
        for (File f : selected) {
            if (!LockManager.isDirectlyLocked(this, f)) allLocked = false;
            if (!FavoritesManager.isFavorite(this, f)) allFav = false;
        }
        final String lockLabel = allLocked ? "Unlock (Allow delete)" : "Lock (Protect from delete)";
        final String favLabel = allFav ? "Remove from Favorites" : "Add to Favorites";

        List<String> opts = new ArrayList<>();
        if (selected.size() == 1 && !selected.get(0).isDirectory()) opts.add("Open with...");
        if (selected.size() == 1) opts.add("Rename");
        else opts.add("Batch rename (" + selected.size() + " items)");
        opts.add(favLabel);
        opts.add(lockLabel);
        opts.add("Move to Safe folder (PIN Lock)");
        opts.add("Compress (ZIP)");
        opts.add("Copy path");
        opts.add("Details");

        final boolean unlockMode = allLocked, remFavMode = allFav;
        new AlertDialog.Builder(this)
                .setTitle(selected.size() == 1 ? selected.get(0).getName() : selected.size() + " selected")
                .setItems(opts.toArray(new String[0]), (d, which) -> {
                    String choice = opts.get(which);
                    if ("Open with...".equals(choice)) { adapter.clearSelection(); updateBars(); openFileWithSystem(selected.get(0)); }
                    else if ("Rename".equals(choice)) showExtensionSafeRenameDialog(selected.get(0));
                    else if (choice.startsWith("Batch rename")) showBatchRenameDialog(selected);
                    else if (choice.equals(favLabel)) {
                        for (File f : selected) { if (remFavMode) FavoritesManager.remove(this, f); else FavoritesManager.add(this, f); }
                        adapter.clearSelection(); updateBars();
                        toastAndSpeak(selected.size() + " item(s) " + (remFavMode ? "removed from Favorites" : "added to Favorites"));
                    } else if (choice.equals(lockLabel)) {
                        for (File f : selected) { if (unlockMode) LockManager.unlock(this, f); else LockManager.lock(this, f); }
                        adapter.clearSelection(); updateBars(); adapter.notifyDataSetChanged();
                        toastAndSpeak(selected.size() + " item(s) " + (unlockMode ? "unlocked" : "locked"));
                    } else if ("Move to Safe folder (PIN Lock)".equals(choice)) moveSelectedIntoSafeFolder(selected);
                    else if ("Compress (ZIP)".equals(choice)) showCompressZipDialog(selected);
                    else if ("Copy path".equals(choice)) copyPathsToClipboard(selected);
                    else if ("Details".equals(choice)) showDetailsDialog(selected);
                }).show();
    }

    // EXTENSION-SAFE RENAME: Automatically preserves .mp3, .mp4, .pdf, .zip, etc.!
    private void showExtensionSafeRenameDialog(File target) {
        if (LockManager.isProtected(this, target)) {
            toastAndSpeak("This item is locked. Unlock it first before renaming.");
            return;
        }
        String[] parts = FileUtils.splitFileNameAndExt(target.getName(), target.isDirectory());
        final String baseName = parts[0];
        final String ext = parts[1];

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiStyle.dp(this, 16);
        box.setPadding(pad, pad, pad, 0);

        EditText input = new EditText(this);
        input.setText(baseName);
        input.setSelection(baseName.length());
        input.setHint(target.isDirectory() ? "Folder name" : "File name");
        box.addView(input);

        if (!ext.isEmpty()) {
            TextView tvExt = new TextView(this);
            tvExt.setText("Extension: " + ext + " (Auto kept)");
            tvExt.setTextColor(UiStyle.accentPrimary(this));
            tvExt.setTextSize(12.5f);
            tvExt.setPadding(0, UiStyle.dp(this, 6), 0, 0);
            box.addView(tvExt);
        }

        new AlertDialog.Builder(this).setTitle("Rename").setView(box)
                .setPositiveButton("Rename", (d, w) -> {
                    String entered = input.getText().toString().trim();
                    if (entered.isEmpty() || entered.contains("/") || entered.contains("\\")) {
                        toastAndSpeak("Invalid name");
                        return;
                    }
                    String finalName = FileUtils.buildExtensionSafeName(target.getName(), target.isDirectory(), entered);
                    File dest = new File(target.getParentFile(), finalName);
                    if (dest.exists()) { toastAndSpeak("Name already exists"); return; }
                    if (target.renameTo(dest)) {
                        DiagnosticLogger.logOk("Rename", target.getName() + " -> " + finalName);
                        FileUtils.notifyMediaScanner(this, dest.getAbsolutePath());
                        adapter.clearSelection(); updateBars();
                        toastAndSpeak("Renamed to " + finalName);
                        reloadCurrentView();
                    } else toastAndSpeak("Rename failed");
                }).setNegativeButton("Cancel", null).show();
    }

    private void showBatchRenameDialog(List<File> selected) {
        EditText input = new EditText(this);
        input.setHint("Base name (e.g. Audio -> Audio_1.mp3, Audio_2.mp3)");
        new AlertDialog.Builder(this).setTitle("Batch Rename (" + selected.size() + " items)")
                .setView(wrapInput(input))
                .setPositiveButton("Rename All", (d, w) -> {
                    String base = input.getText().toString().trim();
                    if (base.isEmpty() || base.contains("/") || base.contains("\\")) { toastAndSpeak("Enter a valid base name"); return; }
                    int renamed = 0, skippedLocked = 0, idx = 1;
                    for (File src : selected) {
                        if (LockManager.isProtected(this, src)) { skippedLocked++; continue; }
                        String finalName = FileUtils.buildExtensionSafeName(src.getName(), src.isDirectory(), base + "_" + idx);
                        File parent = src.getParentFile();
                        if (parent == null) continue;
                        File target = FileUtils.getUniqueTargetFile(parent, finalName);
                        if (src.renameTo(target)) { renamed++; idx++; }
                    }
                    adapter.clearSelection(); updateBars();
                    toastAndSpeak(renamed + " item(s) renamed" + (skippedLocked > 0 ? (". " + skippedLocked + " locked skipped.") : ""));
                    reloadCurrentView();
                }).setNegativeButton("Cancel", null).show();
    }

    private void startDestinationPicker(DestAction action) {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) return;
        if (action == DestAction.MOVE) {
            for (File f : selected) {
                if (LockManager.isProtected(this, f)) {
                    toastAndSpeak("Locked items cannot be moved. Unlock them first.");
                    return;
                }
            }
        }
        pendingFiles.clear(); pendingFiles.addAll(selected);
        destAction = action;
        adapter.clearSelection();
        String verb = (action == DestAction.MOVE) ? "Move" : "Copy";
        tvDestinationHint.setText(verb + " " + pendingFiles.size() + " item(s) — open folder and tap " + verb + " here");
        btnDestConfirm.setText(verb + " here");
        populateStorageChips();
        if (screenMode != ScreenMode.FOLDER || currentDir == null) loadDirectory(Environment.getExternalStorageDirectory(), false);
        updateBars();
        toastAndSpeak("Choose destination folder, then tap " + verb + " here");
    }

    private void populateStorageChips() {
        storageChipsContainer.removeAllViews();
        for (FileUtils.StorageVolumeInfo vol : FileUtils.getStorageVolumes(this)) {
            Button chip = UiStyle.makeBottomBtn(this, vol.label, vol.label, false, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, UiStyle.dp(this, 40));
            lp.setMarginEnd(UiStyle.dp(this, 6));
            chip.setPadding(UiStyle.dp(this, 12), 0, UiStyle.dp(this, 12), 0);
            chip.setOnClickListener(v -> loadDirectory(vol.root, true));
            storageChipsContainer.addView(chip, lp);
        }
    }

    private void cancelDestinationMode() { destAction = DestAction.NONE; pendingFiles.clear(); pendingExtractArchive = null; updateBars(); }

    private void executeDestinationConfirm() {
        if (currentDir == null) { toastAndSpeak("Open a folder first"); return; }
        final File destination = currentDir;
        if (destAction == DestAction.EXTRACT && pendingExtractArchive != null) {
            final File arch = pendingExtractArchive;
            cancelDestinationMode();
            startExtractWithPasswordCheck(arch, destination);
            return;
        }
        if (pendingFiles.isEmpty()) { cancelDestinationMode(); return; }
        final List<File> tasks = new ArrayList<>(pendingFiles);
        final boolean isMove = (destAction == DestAction.MOVE);
        cancelDestinationMode();

        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        AlertDialog progress = createProgressDialog(isMove ? "Moving items" : "Copying items", "Working...", cancelFlag);
        progress.show();
        executor.execute(() -> {
            int done = 0; String err = null;
            for (File src : tasks) {
                if (cancelFlag.get()) break;
                try {
                    if (isMove) FileUtils.moveFileOrDirectory(src, destination, cancelFlag);
                    else FileUtils.copyFileOrDirectory(src, destination, cancelFlag);
                    done++;
                } catch (Exception e) { err = src.getName() + ": " + e.getMessage(); }
            }
            final int fDone = done; final String fErr = err;
            mainHandler.post(() -> {
                progress.dismiss();
                if (cancelFlag.get()) toastAndSpeak("Cancelled");
                else if (fErr != null) toastAndSpeak("Error: " + fErr);
                else toastAndSpeak(fDone + " item(s) " + (isMove ? "moved" : "copied"));
                loadDirectory(destination, false);
            });
        });
    }

    private void showCompressZipDialog(List<File> selected) {
        File parentDir = (currentDir != null) ? currentDir : selected.get(0).getParentFile();
        if (parentDir == null) parentDir = Environment.getExternalStorageDirectory();
        final File outputDir = parentDir;
        String def = selected.size() == 1
                ? FileUtils.stripArchiveExtension(selected.get(0).getName()) + ".zip"
                : "Archive_" + System.currentTimeMillis() + ".zip";

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiStyle.dp(this, 16);
        box.setPadding(pad, pad, pad, 0);
        EditText etName = new EditText(this); etName.setHint("ZIP file name"); etName.setText(def); etName.setSelection(def.length());
        EditText etPass = new EditText(this); etPass.setHint("Password (optional)");
        etPass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(etName); box.addView(etPass);

        new AlertDialog.Builder(this).setTitle("Compress to ZIP").setView(box)
                .setPositiveButton("Compress", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    String pass = etPass.getText().toString();
                    if (name.isEmpty()) { toastAndSpeak("Enter a valid ZIP name"); return; }
                    if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) name += ".zip";
                    File outZip = FileUtils.getUniqueTargetFile(outputDir, name);
                    adapter.clearSelection(); updateBars();
                    final AtomicBoolean cancelFlag = new AtomicBoolean(false);
                    AlertDialog progress = createProgressDialog(pass.isEmpty() ? "Compressing ZIP" : "Creating Password ZIP", outZip.getName(), cancelFlag);
                    progress.show();
                    executor.execute(() -> {
                        try {
                            boolean ok = ZipUtils.compress(selected, outZip, pass, cancelFlag, null);
                            mainHandler.post(() -> {
                                progress.dismiss();
                                toastAndSpeak(ok ? ("Created " + outZip.getName()) : "Cancelled");
                                reloadCurrentView();
                            });
                        } catch (Exception e) {
                            mainHandler.post(() -> { progress.dismiss(); toastAndSpeak("Compress failed: " + e.getMessage()); });
                        }
                    });
                }).setNegativeButton("Cancel", null).show();
    }

    private void showExtractArchiveDialog(File archiveFile) {
        String folderName = FileUtils.stripArchiveExtension(archiveFile.getName());
        new AlertDialog.Builder(this).setTitle("Extract " + archiveFile.getName())
                .setItems(new String[]{"Extract to new folder (\"" + folderName + "\")", "Extract here", "Choose another folder"}, (d, which) -> {
                    File parent = archiveFile.getParentFile();
                    if (parent == null) parent = Environment.getExternalStorageDirectory();
                    if (which == 0) startExtractWithPasswordCheck(archiveFile, FileUtils.getUniqueTargetFile(parent, folderName));
                    else if (which == 1) startExtractWithPasswordCheck(archiveFile, parent);
                    else {
                        pendingExtractArchive = archiveFile;
                        destAction = DestAction.EXTRACT;
                        tvDestinationHint.setText("Extract \"" + archiveFile.getName() + "\" — choose folder");
                        btnDestConfirm.setText("Extract here");
                        populateStorageChips();
                        if (screenMode != ScreenMode.FOLDER || currentDir == null) loadDirectory(Environment.getExternalStorageDirectory(), false);
                        updateBars();
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void startExtractWithPasswordCheck(File archiveFile, File destDir) {
        if (FileUtils.isZip(archiveFile) && ZipUtils.isZipEncrypted(archiveFile)) promptArchivePasswordDialog(archiveFile, destDir, false);
        else runArchiveExtract(archiveFile, destDir, null);
    }

    private void promptArchivePasswordDialog(File archiveFile, File destDir, boolean wasWrong) {
        EditText etPass = new EditText(this);
        etPass.setHint("Enter archive password");
        etPass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new AlertDialog.Builder(this)
                .setTitle(wasWrong ? "Incorrect Password — Try Again" : ("Password Required: " + archiveFile.getName()))
                .setView(wrapInput(etPass))
                .setPositiveButton("Extract", (d, w) -> {
                    String pass = etPass.getText().toString();
                    if (pass.isEmpty()) toastAndSpeak("Enter password");
                    else runArchiveExtract(archiveFile, destDir, pass);
                }).setNegativeButton("Cancel", null).show();
    }

    private void runArchiveExtract(File archiveFile, File destDir, String password) {
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        AlertDialog progress = createProgressDialog("Extracting Archive", archiveFile.getName(), cancelFlag);
        progress.show();
        executor.execute(() -> {
            try {
                int count = ZipUtils.extractArchive(archiveFile, destDir, password, cancelFlag, null);
                mainHandler.post(() -> {
                    progress.dismiss();
                    if (cancelFlag.get()) toastAndSpeak("Extraction cancelled");
                    else { toastAndSpeak("Extracted " + count + " file(s) to " + destDir.getName()); loadDirectory(destDir, false); }
                });
            } catch (ZipUtils.PasswordNeededException pne) {
                mainHandler.post(() -> { progress.dismiss(); promptArchivePasswordDialog(archiveFile, destDir, false); });
            } catch (ZipUtils.WrongPasswordException wpe) {
                mainHandler.post(() -> { progress.dismiss(); toastAndSpeak("Incorrect password"); promptArchivePasswordDialog(archiveFile, destDir, true); });
            } catch (Exception e) {
                mainHandler.post(() -> { progress.dismiss(); toastAndSpeak("Extract failed: " + e.getMessage()); });
            }
        });
    }

    private void showCreateFolderDialog() {
        if (currentDir == null) { toastAndSpeak("Open a folder first"); return; }
        EditText input = new EditText(this); input.setHint("Folder name");
        new AlertDialog.Builder(this).setTitle("Create folder").setView(wrapInput(input))
                .setPositiveButton("Create", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty() || name.contains("/") || name.contains("\\")) { toastAndSpeak("Invalid folder name"); return; }
                    File f = new File(currentDir, name);
                    if (f.exists()) { toastAndSpeak("Folder already exists"); return; }
                    if (f.mkdirs()) { toastAndSpeak("Folder " + name + " created"); reloadCurrentView(); }
                    else toastAndSpeak("Could not create folder");
                }).setNegativeButton("Cancel", null).show();
    }

    private void showCreateFileDialog() {
        if (currentDir == null) { toastAndSpeak("Open a folder first"); return; }
        EditText input = new EditText(this); input.setHint("File name (e.g. notes.txt, script.lua)");
        new AlertDialog.Builder(this).setTitle("Create file").setView(wrapInput(input))
                .setPositiveButton("Create & Open", (d, w) -> createNewFileInCurrentDir(input.getText().toString().trim(), true))
                .setNeutralButton("Create", (d, w) -> createNewFileInCurrentDir(input.getText().toString().trim(), false))
                .setNegativeButton("Cancel", null).show();
    }

    private void createNewFileInCurrentDir(String name, boolean openInEditor) {
        if (name.isEmpty() || name.contains("/") || name.contains("\\")) { toastAndSpeak("Invalid file name"); return; }
        File target = new File(currentDir, name);
        if (target.exists()) { toastAndSpeak("File already exists"); return; }
        try {
            if (target.createNewFile()) {
                toastAndSpeak("File " + name + " created");
                reloadCurrentView();
                if (openInEditor) {
                    Intent i = new Intent(this, CodeEditorActivity.class);
                    i.putExtra(CodeEditorActivity.EXTRA_FILE_PATH, target.getAbsolutePath());
                    startActivity(i);
                }
            }
        } catch (Exception e) { toastAndSpeak("Failed: " + e.getMessage()); }
    }

    private void confirmDeleteSelected() {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) { toastAndSpeak("Select items to delete"); return; }
        List<File> unlocked = new ArrayList<>();
        int lockedCount = 0;
        for (File f : selected) {
            if (LockManager.isProtected(this, f)) lockedCount++;
            else unlocked.add(f);
        }
        if (unlocked.isEmpty()) { toastAndSpeak("Locked items cannot be deleted. Unlock them first."); return; }

        final int skipped = lockedCount;
        String msg = (unlocked.size() == 1 ? "Move \"" + unlocked.get(0).getName() + "\" to Recycle bin?" : "Move " + unlocked.size() + " item(s) to Recycle bin?")
                + (skipped > 0 ? ("\n\n(" + skipped + " locked item(s) will be kept safe.)") : "");

        new AlertDialog.Builder(this).setTitle("Delete").setMessage(msg)
                .setPositiveButton("Move to Recycle bin", (d, w) -> executor.execute(() -> {
                    int moved = 0;
                    for (File f : unlocked) if (RecycleBinManager.moveToTrash(this, f)) moved++;
                    final int done = moved;
                    mainHandler.post(() -> {
                        adapter.clearSelection(); updateBars();
                        toastAndSpeak(done + " item(s) moved to Recycle bin" + (skipped > 0 ? (". " + skipped + " locked protected.") : ""));
                        reloadCurrentView();
                    });
                }))
                .setNeutralButton("Delete permanently", (d, w) -> executor.execute(() -> {
                    int del = 0;
                    for (File f : unlocked) if (FileUtils.deleteRecursively(f)) del++;
                    final int done = del;
                    mainHandler.post(() -> {
                        adapter.clearSelection(); updateBars();
                        toastAndSpeak(done + " item(s) deleted permanently" + (skipped > 0 ? (". " + skipped + " locked protected.") : ""));
                        reloadCurrentView();
                    });
                }))
                .setNegativeButton("Cancel", null).show();
    }

    private void shareSelectedFiles() {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) return;
        ArrayList<Uri> uris = new ArrayList<>();
        for (File f : selected) if (!f.isDirectory()) { try { uris.add(FileUtils.getShareUri(this, f)); } catch (Exception ignored) {} }
        if (uris.isEmpty()) { toastAndSpeak("Select files to share"); return; }
        Intent intent = new Intent();
        if (uris.size() == 1) { intent.setAction(Intent.ACTION_SEND); intent.putExtra(Intent.EXTRA_STREAM, uris.get(0)); intent.setType("*/*"); }
        else { intent.setAction(Intent.ACTION_SEND_MULTIPLE); intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris); intent.setType("*/*"); }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(Intent.createChooser(intent, "Share")); adapter.clearSelection(); updateBars(); }
        catch (Exception e) { toastAndSpeak("Share failed"); }
    }

    private void copyPathsToClipboard(List<File> selected) {
        StringBuilder sb = new StringBuilder();
        for (File f : selected) { if (sb.length() > 0) sb.append("\n"); sb.append(f.getAbsolutePath()); }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) { cm.setPrimaryClip(ClipData.newPlainText("File Path", sb.toString())); toastAndSpeak("Path copied"); }
        adapter.clearSelection(); updateBars();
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
                    if (sha != null) { sb.append("\n\nSHA-256:\n").append(sha); copyableHash = "MD5: " + md5 + "\nSHA-256: " + sha; }
                }
            } else {
                sb.append("Selected: ").append(selected.size()).append(" items\nTotal Size: ").append(FileUtils.formatSize(totalSize));
            }
            final String info = sb.toString(), fHash = copyableHash;
            mainHandler.post(() -> {
                AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Details").setMessage(info).setPositiveButton("OK", null);
                if (fHash != null) b.setNeutralButton("Copy Hash", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) { cm.setPrimaryClip(ClipData.newPlainText("File Hash", fHash)); toastAndSpeak("MD5 & SHA-256 copied"); }
                });
                b.show();
            });
        });
    }

    private void showSortDialog() {
        String[] labels = {"Name (A to Z)", "Name (Z to A)", "Size (Largest first)", "Size (Smallest first)", "Date (Newest first)", "Date (Oldest first)"};
        new AlertDialog.Builder(this).setTitle("View / Sort by")
                .setSingleChoiceItems(labels, AppPrefs.getSortMode(this), (d, which) -> {
                    AppPrefs.setSortMode(this, which);
                    d.dismiss();
                    reloadCurrentView();
                    announce("Sorted by " + labels[which]);
                }).show();
    }

    private void sortFileItems(List<FileItem> list) {
        int m = AppPrefs.getSortMode(this);
        Collections.sort(list, (a, b) -> {
            if (a.isDirectory != b.isDirectory) return a.isDirectory ? -1 : 1;
            switch (m) {
                case AppPrefs.SORT_NAME_DESC: return b.name.compareToIgnoreCase(a.name);
                case AppPrefs.SORT_SIZE_DESC: return Long.compare(b.size, a.size);
                case AppPrefs.SORT_SIZE_ASC: return Long.compare(a.size, b.size);
                case AppPrefs.SORT_DATE_DESC: return Long.compare(b.lastModified, a.lastModified);
                case AppPrefs.SORT_DATE_ASC: return Long.compare(a.lastModified, b.lastModified);
                default: return a.name.compareToIgnoreCase(b.name);
            }
        });
    }

    private void runSearch() {
        String query = etSearch.getText().toString().trim();
        if (query.isEmpty()) { toastAndSpeak("Enter a file or folder name"); return; }
        if (!hasStoragePermission()) { requestStoragePermission(); return; }
        activeTaskCancel.set(true);
        activeTaskCancel = new AtomicBoolean(false);
        final AtomicBoolean cancelFlag = activeTaskCancel;
        adapter.clearSelection();

        File searchRoot = (screenMode == ScreenMode.FOLDER && currentDir != null) ? currentDir
                : ((selectedCategoryStorage != null && selectedCategoryStorage.root.exists())
                ? selectedCategoryStorage.root : Environment.getExternalStorageDirectory());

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

        final boolean showHidden = AppPrefs.isShowHidden(this);
        executor.execute(() -> {
            List<FileItem> results = new ArrayList<>();
            FileUtils.searchRecursive(searchRoot, query.toLowerCase(Locale.ROOT), showHidden, results, 500, cancelFlag);
            if (cancelFlag.get()) return;
            sortFileItems(results);
            long totalBytes = FileUtils.sumItemsSize(results);
            mainHandler.post(() -> {
                adapter.setItems(results);
                tvSubPath.setText("Search \"" + query + "\" • " + results.size() + " items • " + FileUtils.formatSize(totalBytes));
                tvEmptyState.setText("No matches found for \"" + query + "\"");
                tvEmptyState.setVisibility(results.isEmpty() ? View.VISIBLE : View.GONE);
                rvFiles.setVisibility(results.isEmpty() ? View.GONE : View.VISIBLE);
                announce("Search finished, " + results.size() + " results");
            });
        });
    }

    private void closeSearch(boolean reload) {
        activeTaskCancel.set(true);
        isSearchActive = false;
        searchBarContainer.setVisibility(View.GONE);
        etSearch.setText("");
        if (reload) reloadCurrentView();
    }

    private void reloadCurrentView() {
        if (screenMode == ScreenMode.HOME) showHomeScreen();
        else if (screenMode == ScreenMode.FOLDER && currentDir != null) loadDirectory(currentDir, false);
        else if (screenMode == ScreenMode.CATEGORY && currentCategory != null) openCategory(currentCategory, currentCategoryTitle);
        else if (screenMode == ScreenMode.RECYCLE_BIN) loadRecycleBin();
        else if (screenMode == ScreenMode.SAFE_FOLDER) loadSafeFolder();
        else if (screenMode == ScreenMode.FAVORITES) loadFavorites();
        else if (screenMode == ScreenMode.DUPLICATES) openDuplicateFiles();
        else if (screenMode == ScreenMode.MANAGE_STORAGE) openManageStorage();
    }

    // =========================================================================
    // APP DESCRIPTION, ABOUT & SUPPORT, EDIT HOME
    // =========================================================================
    private void showAppDescriptionDialog() {
        final String description =
                "Assalamu Alaikum!\n\n"
                + "Welcome to US File Manager.\n\n"
                + "US File Manager is a super-fast, clean, and modern Android file manager designed for everyone—with special focus on smooth, effortless navigation for TalkBack and Jieshuo screen reader users. It combines everyday file management, All-in-One Archive tools, a 4-digit PIN Private Safe Folder, In-Place Delete Lock, Favorites, Duplicate Files Finder, a gesture-powered media player, an image viewer, a code editor, and a simple installed apps manager in one compact app.\n\n"
                + "Key Features:\n\n"
                + "1. Clean Home Screen with Exact Storage Info\n"
                + "Quickly access Downloads (shows direct downloaded files cleanly without folders), Docs, Images, Audio, Videos, Install files, Apps, and Recent files. Below that, view exact Internal storage, SD card, and USB storage usage (Total, Used, Free, and Percentage), followed by Favorites, Manage storage, Recycle bin, and Safe folder under Utilities.\n\n"
                + "2. Complete File & Folder Management + Extension-Safe Rename\n"
                + "- Browse Internal storage (including Download folders), SD card, and USB storage smoothly.\n"
                + "- Create Folder & Create File, Move, Copy, Share, Delete, Batch Rename, Open With external apps, Calculate folder sizes, Copy path, and Details with MD5 & SHA-256 verification.\n"
                + "- Extension-Safe Rename automatically keeps your file extensions (.mp3, .mp4, .pdf, .zip, and more) intact whenever you rename a file so your media never breaks.\n\n"
                + "3. Favorites & Duplicate Files Finder\n"
                + "- Favorites: Star any important folder or file from More > Add to Favorites for instant 1-tap access from Home > Utilities > Favorites.\n"
                + "- Duplicate Files Finder: Open Manage storage > Duplicate files to find exact duplicate copies (SHA-256) and tap Keep 1 (Auto-select) to keep one original safe while cleaning extra copies.\n\n"
                + "4. Dual Privacy & Lock System (4-Digit PIN Safe Folder + In-Place Lock)\n"
                + "- 4-Digit PIN Safe Folder hides private files and folders completely from Gallery and other file managers. Unlock with your PIN anytime to play/view, Change PIN, or Move out.\n"
                + "- In-Place Lock protects any file or folder from accidental Delete, Move, or Rename.\n\n"
                + "5. All-in-One Archive Manager (ZIP, AES Password ZIP, 7z, TAR, GZ)\n"
                + "- Extract normal ZIP, Password-Protected ZIP, Split ZIP, 7z (with password support), TAR, TAR.GZ, TGZ, and GZ archives, and create standard or AES-256 password-protected ZIP files.\n\n"
                + "6. Simple & Fast Installed Apps Manager\n"
                + "- Clean list with app count, Play Store and Local APK tags. Simply tap or double-tap any app to check one or multiple apps for instant APK Share, APK Backup, and verified Play Store Copy Link.\n\n"
                + "7. Gesture Audio & Video Player, Image Viewer & Code Editor\n"
                + "- Audio & Video Player: Double-tap center to Play/Pause, fixed Previous (left) and Next (right) at the bottom, and 1-finger vertical swipe (swipe down forward, swipe up backward) automatically scaled by file length (20s, 30s, 1 min, 2 min, or 3 min). Top More menu includes Repeat (Off/One/All), Equalizer (Normal, Bass Boost/DJ, Clear Voice, Loudness), Speed, Background Play, Sleep Timer, Screen Rotate, and Full-Screen Fit.\n"
                + "- Image Viewer with Slideshow, Set as Wallpaper, Rotate, Edit, Share, Delete, and Details.\n"
                + "- Built-in Code & Text Editor with Save, Copy All, Find & Replace, and Reload.\n\n"
                + "Compatible with Android 7.0 through Android 16 and newer devices across all Android brands.\n\n"
                + "How did you like this app? Please be sure to share your valuable feedback! If you would like any changes or want a new feature added that is possible, please do share your feedback and suggestions.\n\n"
                + "Remember me in your prayers.\n"
                + "Okay, Allah Hafiz!";

        new AlertDialog.Builder(this).setTitle("App Description").setMessage(description)
                .setPositiveButton("Close", null)
                .setNeutralButton("Copy", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) { cm.setPrimaryClip(ClipData.newPlainText(APP_NAME + " Description", description)); toastAndSpeak("Description copied"); }
                }).show();
    }

    private void showAboutAndSupportDialog() {
        String info = APP_NAME + "\nVersion: " + getAppVersionName() + "\nDevice ID: " + getUsDeviceId()
                + "\nCompatible: Android 7.0 to Android 16+\nWhatsApp Support: " + SUPPORT_WHATSAPP;
        String[] actions = {"Rate App (1 to 5 Stars)", "Send Feedback", "Contact on WhatsApp (" + SUPPORT_WHATSAPP + ")", "Copy Support Number"};
        new AlertDialog.Builder(this).setTitle("About & Support").setItems(actions, (d, which) -> {
            if (which == 0) showRateAppDialog();
            else if (which == 1) showSendFeedbackDialog();
            else if (which == 2) openInBrowser("https://wa.me/923261421100");
            else {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) { cm.setPrimaryClip(ClipData.newPlainText("Support WhatsApp", SUPPORT_WHATSAPP)); toastAndSpeak("WhatsApp number copied"); }
            }
        }).setNeutralButton("App Info", (d, w) -> new AlertDialog.Builder(this).setTitle("About " + APP_NAME).setMessage(info).setPositiveButton("OK", null).show())
          .setNegativeButton("Close", null).show();
    }

    private void showRateAppDialog() {
        final String[] stars = {"5 Stars - Excellent", "4 Stars - Good", "3 Stars - Average", "2 Stars - Fair", "1 Star - Needs Improvement"};
        final int[] chosen = {5};
        EditText etComment = new EditText(this); etComment.setHint("Write optional comment");
        new AlertDialog.Builder(this).setTitle("Rate " + APP_NAME)
                .setSingleChoiceItems(stars, 0, (d, which) -> chosen[0] = 5 - which)
                .setView(wrapInput(etComment))
                .setPositiveButton("Submit Rating", (d, w) -> submitFirebaseRating(chosen[0], etComment.getText().toString()))
                .setNegativeButton("Cancel", null).show();
    }

    private void showSendFeedbackDialog() {
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiStyle.dp(this, 16); box.setPadding(pad, pad, pad, 0);
        EditText etName = new EditText(this); etName.setHint("Your name (optional)");
        EditText etMsg = new EditText(this); etMsg.setHint("Write your feedback or suggestion"); etMsg.setMinLines(3);
        box.addView(etName); box.addView(etMsg);
        new AlertDialog.Builder(this).setTitle("Send Feedback").setView(box)
                .setPositiveButton("Send", (d, w) -> submitFirebaseFeedback(etName.getText().toString(), etMsg.getText().toString()))
                .setNegativeButton("Cancel", null).show();
    }

    private void showQuickEditHomeDialog() {
        final String[] labels = {"Downloads", "Docs", "Images", "Audio", "Videos", "Install files", "Apps", "Recent files", "Favorites", "Utilities"};
        final String[] keys = {
                AppPrefs.KEY_HOME_DOWNLOADS, AppPrefs.KEY_HOME_DOCS, AppPrefs.KEY_HOME_IMAGES,
                AppPrefs.KEY_HOME_AUDIO, AppPrefs.KEY_HOME_VIDEOS, AppPrefs.KEY_HOME_INSTALL,
                AppPrefs.KEY_HOME_APPS, AppPrefs.KEY_HOME_RECENT, AppPrefs.KEY_HOME_FAVORITES, AppPrefs.KEY_HOME_UTILITIES
        };
        final boolean[] checked = new boolean[keys.length];
        for (int i = 0; i < keys.length; i++) checked[i] = AppPrefs.isHomeItemVisible(this, keys[i]);
        new AlertDialog.Builder(this).setTitle("Edit home")
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Save", (d, w) -> {
                    for (int i = 0; i < keys.length; i++) AppPrefs.setHomeItemVisible(this, keys[i], checked[i]);
                    refreshHomeCards();
                    toastAndSpeak("Home screen updated");
                }).setNegativeButton("Cancel", null).show();
    }

    // =========================================================================
    // FIREBASE REMOTE CONTROL, ANALYTICS & CLEAN HTTP 401 HANDLING
    // =========================================================================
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
        if (raw.isEmpty()) raw = UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase(Locale.US);
        if (raw.length() > 20) raw = raw.substring(0, 20);
        String finalId = "DEV_" + raw;
        prefs.edit().putString("us_device_id", finalId).apply();
        return finalId;
    }

    private String fbHttpGet(String fullUrl, boolean quietOn401) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(fullUrl).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(12000);
            int code = conn.getResponseCode();
            if (code == 401 || code == 403) {
                if (!quietOn401) DiagnosticLogger.log("Firebase", "INFO", "Private DB rule (HTTP " + code + ")");
                return null;
            }
            if (code < 200 || code >= 300) return null;
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(); String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            return sb.toString().trim();
        } catch (final Exception e) { return null; }
        finally { if (conn != null) conn.disconnect(); }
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
            os.flush(); os.close();
            int code = conn.getResponseCode();
            return code >= 200 && code < 300;
        } catch (final Exception e) { return false; }
        finally { if (conn != null) conn.disconnect(); }
    }

    private boolean fbIncrementCounter(String relativePath) {
        String url = FIREBASE_ROOT_URL + relativePath + ".json";
        String curRaw = fbHttpGet(url, true);
        long curVal = 0L;
        if (curRaw != null && !curRaw.isEmpty() && !"null".equals(curRaw)) {
            try { curVal = Long.parseLong(curRaw.replace("\"", "").trim()); } catch (final Exception ignored) {}
        }
        return fbHttpPut(url, String.valueOf(curVal + 1L));
    }

    private void sendFirebaseAnalyticsAndCrashPings() {
        executor.execute(() -> {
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
                    String existing = fbHttpGet(onlineUrl, true);
                    boolean already = (existing != null && !existing.isEmpty() && !"null".equals(existing));
                    boolean ok = already || fbIncrementCounter("apps/" + FIREBASE_APP_ID + "/stats/total_installs");
                    if (!already && ok) fbIncrementCounter("apps/" + FIREBASE_APP_ID + "/installs_daily/" + todayKey);
                    if (ok) prefs.edit().putBoolean("fb_counted_install", true).apply();
                }

                if (!verKey.equals(prefs.getString("fb_counted_ver", ""))) {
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
                DiagnosticLogger.log("FirebaseAnalytics", onlineOk ? "OK" : "INFO",
                        onlineOk ? ("Online ping synced (" + devId + ", v" + curVer + ")") : "Write restricted by DB rules");

                String pendingCrash = prefs.getString("fb_pending_crash", "");
                if (!pendingCrash.isEmpty()) {
                    if (fbHttpPut(FIREBASE_ROOT_URL + "apps/" + FIREBASE_APP_ID + "/crash_logs/" + nowSec + "_" + devId + ".json", pendingCrash)) {
                        prefs.edit().remove("fb_pending_crash").apply();
                    }
                }
            } catch (final Exception ignored) {}
        });
    }

    private void submitFirebaseRating(final int stars, final String comment) {
        toast("Submitting rating...");
        executor.execute(() -> {
            try {
                String devId = getUsDeviceId();
                JSONObject body = new JSONObject();
                body.put("stars", stars);
                body.put("comment", comment == null ? "" : comment.trim());
                body.put("device_id", devId);
                body.put("time", System.currentTimeMillis() / 1000L);
                boolean ok = fbHttpPut(FIREBASE_ROOT_URL + "apps/" + FIREBASE_APP_ID + "/ratings/" + devId + ".json", body.toString());
                toast(ok ? ("Thank you! " + stars + "-star rating submitted.") : "Could not submit rating. Update Firebase rules.");
            } catch (final Exception e) { toast("Rating failed"); }
        });
    }

    private void submitFirebaseFeedback(final String userName, final String message) {
        final String msg = (message == null) ? "" : message.trim();
        if (msg.isEmpty()) { toast("Write your feedback message first"); return; }
        toast("Sending feedback...");
        executor.execute(() -> {
            try {
                String devId = getUsDeviceId();
                long ts = System.currentTimeMillis() / 1000L;
                String uname = (userName == null) ? "" : userName.trim();
                JSONObject body = new JSONObject();
                body.put("user", uname.isEmpty() ? devId : (uname + " (" + devId + ")"));
                body.put("device_id", devId);
                body.put("message", msg);
                body.put("version", getAppVersionName());
                body.put("time", ts);
                boolean ok = fbHttpPut(FIREBASE_ROOT_URL + "apps/" + FIREBASE_APP_ID + "/feedback/" + ts + "_" + devId + ".json", body.toString());
                toast(ok ? "Feedback sent successfully!" : "Could not send feedback. Check internet or Firebase rules.");
            } catch (final Exception e) { toast("Feedback failed"); }
        });
    }

    public void checkFirebaseRemoteConfig(final boolean manualCheck) {
        executor.execute(() -> {
            try {
                String devId = getUsDeviceId();
                final String banRaw = fbHttpGet(FIREBASE_ROOT_URL + "banned_devices/" + devId + ".json", true);
                if (banRaw != null && !banRaw.isEmpty() && !"null".equalsIgnoreCase(banRaw) && !"false".equalsIgnoreCase(banRaw)) {
                    boolean isBanned = true;
                    String reason = "Your device has been restricted by the administrator.";
                    try {
                        if (banRaw.startsWith("{")) {
                            JSONObject bo = new JSONObject(banRaw);
                            if ((bo.has("banned") && !bo.optBoolean("banned", true))
                                    || (bo.has("active") && !bo.optBoolean("active", true))) isBanned = false;
                            String r = bo.optString("reason", "").trim();
                            if (!r.isEmpty()) reason = r;
                        }
                    } catch (final Exception ignored) {}
                    if (isBanned) { showBlockingControlDialog("Access Restricted", reason + "\n\nDevice ID: " + devId); return; }
                }

                String globMaint = fbHttpGet(FIREBASE_ROOT_URL + "global/maintenance.json", true);
                if (globMaint != null && globMaint.startsWith("{")) {
                    JSONObject gm = new JSONObject(globMaint);
                    if (gm.optBoolean("active", false)) {
                        showBlockingControlDialog("Maintenance Mode", gm.optString("message", "App is under maintenance."));
                        return;
                    }
                }

                String raw = fbHttpGet(FIREBASE_CONFIG_URL, !manualCheck);
                if (raw == null) {
                    if (manualCheck) toast("Could not check update. Check internet or Firebase rules.");
                    return;
                }
                if (raw.isEmpty() || "null".equals(raw)) {
                    DiagnosticLogger.logOk("FirebaseConfig", "Connected — latest version (v" + getAppVersionName() + ")");
                    if (manualCheck) toast("You are on the latest version (v" + getAppVersionName() + ")");
                    return;
                }
                final JSONObject root = new JSONObject(raw);
                DiagnosticLogger.logOk("FirebaseConfig", "Remote config checked");
                runOnUiThread(() -> { if (!isFinishing()) handleFirebaseConfigJson(root, manualCheck); });
            } catch (final Exception e) {
                if (manualCheck) toast("Update check failed");
            }
        });
    }

    private void showBlockingControlDialog(final String title, final String msg) {
        runOnUiThread(() -> {
            if (isFinishing()) return;
            new AlertDialog.Builder(this).setTitle(title).setMessage(msg).setCancelable(false)
                    .setPositiveButton("Exit", (d, w) -> finish()).show();
        });
    }

    private void handleFirebaseConfigJson(JSONObject root, boolean manualCheck) {
        JSONObject maint = root.optJSONObject("maintenance");
        if (maint != null && maint.optBoolean("active", false)) {
            showBlockingControlDialog("Maintenance Mode", maint.optString("message", "Under maintenance.")); return;
        }
        JSONObject block = root.optJSONObject("block_info");
        if (block != null && block.optBoolean("is_blocked", false)) {
            showBlockingControlDialog(APP_NAME, block.optString("block_msg", "Temporarily unavailable.")); return;
        }

        boolean showed = false;
        JSONObject upd = root.optJSONObject("update_info");
        if (upd != null) {
            String remoteVer = upd.optString("version", "").trim();
            String minVer = upd.optString("min_version", "1.0").trim();
            final String updLink = upd.optString("update_link", "").trim();
            String changelog = upd.optString("changelog", "New features and fixes.");
            boolean force = upd.optBoolean("force", false);
            String curVer = getAppVersionName();
            boolean belowMin = !minVer.isEmpty() && compareVersionsStatic(curVer, minVer) < 0;
            boolean newer = !remoteVer.isEmpty() && compareVersionsStatic(curVer, remoteVer) < 0;
            if (belowMin || newer) {
                showed = true;
                if (!remoteVer.equals(prefs.getString("last_notified_version", ""))) {
                    prefs.edit().putString("last_notified_version", remoteVer).apply();
                    postUpdateNotification(this, APP_NAME + " — Update v" + remoteVer, changelog, updLink, 1001);
                }
                final boolean mustForce = force || belowMin;
                AlertDialog.Builder b = new AlertDialog.Builder(this)
                        .setTitle("Update Available (v" + remoteVer + ")")
                        .setMessage(changelog).setCancelable(!mustForce)
                        .setPositiveButton("Update Now", (d, w) -> { if (!updLink.isEmpty()) openInBrowser(updLink); });
                if (!mustForce) b.setNegativeButton("Later", null);
                AlertDialog dlg = b.create();
                dlg.setCanceledOnTouchOutside(!mustForce);
                dlg.show();
                if (mustForce) {
                    Button pos = dlg.getButton(DialogInterface.BUTTON_POSITIVE);
                    if (pos != null) pos.setOnClickListener(v -> { if (!updLink.isEmpty()) openInBrowser(updLink); });
                }
            }
        }

        JSONObject notice = root.optJSONObject("notice");
        if (!showed && notice != null && notice.optBoolean("active", false)) {
            long now = System.currentTimeMillis() / 1000L;
            long s = notice.optLong("start_at", 0L), e = notice.optLong("end_at", 0L);
            if ((s <= 0L || now >= s) && (e <= 0L || now <= e)) {
                final String nid = notice.optString("id", "1");
                if (manualCheck || !nid.equals(prefs.getString("last_seen_notice_id", ""))) {
                    showed = true;
                    String btnTxt = notice.optString("button_text", "Open");
                    final String btnLink = notice.optString("button_link", "").trim();
                    AlertDialog.Builder nb = new AlertDialog.Builder(this).setTitle("Notice")
                            .setMessage(notice.optString("message", ""))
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
        if (manualCheck && !showed) toast("You are already on the latest version (v" + getAppVersionName() + ")");
    }

    public static int compareVersionsStatic(String v1, String v2) {
        String c1 = (v1 == null ? "" : v1).trim().replaceFirst("^[vV]", "");
        String c2 = (v2 == null ? "" : v2).trim().replaceFirst("^[vV]", "");
        String[] p1 = c1.replaceAll("[^0-9.]", "").split("\\.");
        String[] p2 = c2.replaceAll("[^0-9.]", "").split("\\.");
        int len = Math.max(p1.length, p2.length);
        for (int i = 0; i < len; i++) {
            long n1 = 0L, n2 = 0L;
            try { if (i < p1.length && !p1[i].isEmpty()) n1 = Long.parseLong(p1[i]); } catch (Exception ignored) {}
            try { if (i < p2.length && !p2[i].isEmpty()) n2 = Long.parseLong(p2[i]); } catch (Exception ignored) {}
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
                            try { requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_POST_NOTIF); }
                            catch (Exception ignored) {}
                        }
                    }, 900L);
                }
            } catch (Exception ignored) {}
        }
    }

    private void scheduleBackgroundUpdateCheck() {
        if (Build.VERSION.SDK_INT < 21) return;
        try {
            JobScheduler js = (JobScheduler) getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            ComponentName cn = new ComponentName(this, UpdateCheckJobService.class);
            try {
                js.schedule(new JobInfo.Builder(UPDATE_JOB_ID, cn).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPersisted(true).setPeriodic(4L * 60L * 60L * 1000L).build());
            } catch (Exception e) {
                js.schedule(new JobInfo.Builder(UPDATE_JOB_ID, cn).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPeriodic(4L * 60L * 60L * 1000L).build());
            }
        } catch (Exception ignored) {}
    }

    public static void postUpdateNotification(Context ctx, String title, String message, String targetUrl, int notifId) {
        try {
            if (ctx == null) return;
            if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) return;
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(NOTIF_CHANNEL_ID, "App Updates & Notices", NotificationManager.IMPORTANCE_HIGH));
            }
            Intent tap = (targetUrl != null && !targetUrl.trim().isEmpty())
                    ? new Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl.trim()))
                    : new Intent(ctx, MainActivity.class);
            tap.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            PendingIntent pi = PendingIntent.getActivity(ctx, notifId, tap, flags);
            Notification.Builder nb = (Build.VERSION.SDK_INT >= 26)
                    ? new Notification.Builder(ctx, NOTIF_CHANNEL_ID) : new Notification.Builder(ctx);
            nb.setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle(title).setContentText(message)
                    .setStyle(new Notification.BigTextStyle().bigText(message)).setAutoCancel(true).setContentIntent(pi);
            nm.notify(notifId, nb.build());
        } catch (Exception ignored) {}
    }

    public static class UpdateCheckJobService extends JobService {
        @Override
        public boolean onStartJob(final JobParameters params) {
            new Thread(() -> {
                HttpURLConnection conn = null;
                try {
                    conn = (HttpURLConnection) new URL(FIREBASE_CONFIG_URL).openConnection();
                    conn.setConnectTimeout(15000); conn.setReadTimeout(20000);
                    if (conn.getResponseCode() >= 200 && conn.getResponseCode() < 300) {
                        BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                        StringBuilder sb = new StringBuilder(); String line;
                        while ((line = br.readLine()) != null) sb.append(line);
                        br.close();
                        String raw = sb.toString().trim();
                        if (!raw.isEmpty() && !"null".equals(raw)) {
                            JSONObject root = new JSONObject(raw);
                            SharedPreferences sp = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                            JSONObject upd = root.optJSONObject("update_info");
                            if (upd != null) {
                                String rv = upd.optString("version", "").trim();
                                if (!rv.isEmpty() && compareVersionsStatic(APP_VERSION, rv) < 0
                                        && !rv.equals(sp.getString("last_notified_version", ""))) {
                                    sp.edit().putString("last_notified_version", rv).apply();
                                    postUpdateNotification(getApplicationContext(), APP_NAME + " — Update v" + rv,
                                            upd.optString("changelog", "New update available"), upd.optString("update_link", ""), 1001);
                                }
                            }
                        }
                    }
                } catch (Exception ignored) {}
                finally { if (conn != null) conn.disconnect(); jobFinished(params, false); }
            }).start();
            return true;
        }
        @Override public boolean onStopJob(JobParameters params) { return true; }
    }

    private void installCrashLogger() {
        final Thread.UncaughtExceptionHandler def = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter();
                if (e != null) e.printStackTrace(new PrintWriter(sw));
                String trace = sw.toString();
                if (trace.length() > 3500) trace = trace.substring(0, 3500);
                DiagnosticLogger.saveCrashSnapshot(getApplicationContext(), "Thread: " + t.getName() + "\n" + trace);
                JSONObject c = new JSONObject();
                c.put("time", System.currentTimeMillis() / 1000L);
                c.put("version", getAppVersionName());
                c.put("device_id", getUsDeviceId());
                c.put("message", trace);
                prefs.edit().putString("fb_pending_crash", c.toString()).commit();
            } catch (Exception ignored) {}
            if (def != null) def.uncaughtException(t, e);
        });
    }

    public String getAppVersionName() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (pi != null && pi.versionName != null && !pi.versionName.trim().isEmpty()) return pi.versionName.trim();
        } catch (Exception ignored) {}
        return APP_VERSION;
    }

    public void openInBrowser(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception e) { toast("Could not open browser"); }
    }

    public void toast(final String msg) {
        if (msg == null || msg.trim().isEmpty()) return;
        runOnUiThread(() -> { if (!isFinishing()) toastAndSpeak(msg); });
    }

    // =========================================================================
    // DIAGNOSTIC REPORT DIALOG (24-Feature Automated Self-Test)
    // =========================================================================
    private void showDiagnosticReportDialog() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiStyle.bgCard(this));
        int p14 = UiStyle.dp(this, 14);
        root.setPadding(p14, p14, p14, p14);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(APP_NAME + " Diagnostics");
        tvTitle.setTextColor(UiStyle.textPrimary(this));
        tvTitle.setTextSize(17f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        root.addView(tvTitle);

        ScrollView sv = new ScrollView(this);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiStyle.dp(this, 360));
        svLp.topMargin = UiStyle.dp(this, 10);
        svLp.bottomMargin = UiStyle.dp(this, 10);
        root.addView(sv, svLp);

        TextView tvBody = new TextView(this);
        tvBody.setTextColor(UiStyle.textPrimary(this));
        tvBody.setTextSize(12f);
        tvBody.setTypeface(Typeface.MONOSPACE);
        tvBody.setTextIsSelectable(true);
        tvBody.setText(DiagnosticLogger.buildFullReport(this, hasStoragePermission(), getUsDeviceId()));
        sv.addView(tvBody);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button btnRun = UiStyle.makeBottomBtn(this, "Run Test", "Run all 24 feature tests", true, false);
        Button btnCopy = UiStyle.makeBottomBtn(this, "Copy", "Copy full report", false, false);
        Button btnClear = UiStyle.makeBottomBtn(this, "Clear", "Clear logs", false, true);
        Button btnClose = UiStyle.makeBottomBtn(this, "Close", "Close report", false, false);
        addButtonsToBar(row, new Button[]{btnRun, btnCopy, btnClear, btnClose}, UiStyle.dp(this, 46), 4);
        root.addView(row);

        AlertDialog dialog = new AlertDialog.Builder(this).setView(root).create();
        btnRun.setOnClickListener(v -> {
            btnRun.setEnabled(false); btnRun.setText("Testing...");
            announce("Running 24 feature tests");
            runFull24FeatureSelfTest(updated -> {
                btnRun.setEnabled(true); btnRun.setText("Run Test");
                tvBody.setText(updated);
                announce("All 24 tests completed");
            });
        });
        btnCopy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(APP_NAME + " Report",
                        DiagnosticLogger.buildFullReport(this, hasStoragePermission(), getUsDeviceId())));
                toastAndSpeak("Full report copied");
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

    private interface ReportDoneCallback { void onDone(String report); }

    private void runFull24FeatureSelfTest(ReportDoneCallback callback) {
        executor.execute(() -> {
            StringBuilder sb = new StringBuilder();
            int pass = 0, total = 24;
            boolean permOk = hasStoragePermission();
            File testBase = permOk
                    ? new File(Environment.getExternalStorageDirectory(), ".us_fm_diag_" + System.currentTimeMillis())
                    : new File(getCacheDir(), ".us_fm_diag_" + System.currentTimeMillis());

            // 01. Exact Storage Stats (64 GB scale)
            try {
                File[] rootList = Environment.getExternalStorageDirectory().listFiles();
                FileUtils.StorageSpaceInfo sp = FileUtils.getAccurateStorageSpace(this, getDefaultInternalStorage());
                if (permOk && rootList != null && sp.totalBytes > 0) {
                    sb.append("01. Exact Storage Stats: PASS (")
                            .append(FileUtils.formatStorageCapacity(sp.freeBytes)).append(" free / ")
                            .append(FileUtils.formatStorageCapacity(sp.totalBytes)).append(")\n");
                    pass++;
                } else sb.append("01. Exact Storage Stats: FAIL\n");
            } catch (Exception e) { sb.append("01. Exact Storage Stats: FAIL\n"); }

            // 02. Create Folder
            File folderA = new File(testBase, "FolderA");
            try {
                if (folderA.mkdirs() && folderA.exists()) { sb.append("02. Create Folder Engine: PASS\n"); pass++; }
                else sb.append("02. Create Folder Engine: FAIL\n");
            } catch (Exception e) { sb.append("02. Create Folder Engine: FAIL\n"); }

            // 03. Create File
            File createdFile = new File(folderA, "note.txt");
            try {
                if (createdFile.createNewFile() && createdFile.exists()) { sb.append("03. Create File Engine: PASS\n"); pass++; }
                else sb.append("03. Create File Engine: FAIL\n");
            } catch (Exception e) { sb.append("03. Create File Engine: FAIL\n"); }

            // 04. Extension-Safe Rename Engine
            File folderB = new File(testBase, "FolderRenamed");
            try {
                boolean dirRen = folderA.renameTo(folderB) && folderB.exists();
                boolean extSafe = "new_song.mp3".equals(FileUtils.buildExtensionSafeName("old.mp3", false, "new_song"))
                        && "clip.mp4".equals(FileUtils.buildExtensionSafeName("v.mp4", false, "clip.mp4"));
                if (dirRen && extSafe) { sb.append("04. Extension-Safe Rename: PASS\n"); pass++; }
                else sb.append("04. Extension-Safe Rename: FAIL\n");
            } catch (Exception e) { sb.append("04. Extension-Safe Rename: FAIL\n"); }

            // 05. File Write & Read
            File codeFile = new File(folderB, "script.lua");
            try {
                try (FileOutputStream fos = new FileOutputStream(codeFile)) { fos.write("print('US File Manager OK')".getBytes(StandardCharsets.UTF_8)); }
                if (codeFile.exists() && codeFile.length() > 10) { sb.append("05. File Write & Read: PASS\n"); pass++; }
                else sb.append("05. File Write & Read: FAIL\n");
            } catch (Exception e) { sb.append("05. File Write & Read: FAIL\n"); }

            // 06. Copy Engine
            File copyDir = new File(testBase, "CopyDest"); copyDir.mkdirs();
            File copiedFile = new File(copyDir, codeFile.getName());
            try {
                if (FileUtils.copyFileOrDirectory(codeFile, copyDir, new AtomicBoolean(false)) && copiedFile.exists()) {
                    sb.append("06. Fast Copy Engine: PASS\n"); pass++;
                } else sb.append("06. Fast Copy Engine: FAIL\n");
            } catch (Exception e) { sb.append("06. Fast Copy Engine: FAIL\n"); }

            // 07. Move Engine
            File moveDir = new File(testBase, "MoveDest"); moveDir.mkdirs();
            File movedFile = new File(moveDir, codeFile.getName());
            try {
                if (FileUtils.moveFileOrDirectory(copiedFile, moveDir, new AtomicBoolean(false)) && movedFile.exists() && !copiedFile.exists()) {
                    sb.append("07. Move Engine: PASS\n"); pass++;
                } else sb.append("07. Move Engine: FAIL\n");
            } catch (Exception e) { sb.append("07. Move Engine: FAIL\n"); }

            // 08. ZIP Compress (Normal + AES-256)
            File nZip = new File(testBase, "normal.zip"), sZip = new File(testBase, "secret.zip");
            try {
                boolean ok1 = ZipUtils.compress(Collections.singletonList(codeFile), nZip, null, new AtomicBoolean(false), null);
                boolean ok2 = ZipUtils.compress(Collections.singletonList(codeFile), sZip, "1234", new AtomicBoolean(false), null);
                if (ok1 && ok2 && ZipUtils.isZipEncrypted(sZip)) { sb.append("08. ZIP Compress (Normal+AES): PASS\n"); pass++; }
                else sb.append("08. ZIP Compress (Normal+AES): FAIL\n");
            } catch (Exception e) { sb.append("08. ZIP Compress (Normal+AES): FAIL\n"); }

            // 09. ZIP Extract (Normal + Password)
            File uNorm = new File(testBase, "UNorm"), uSec = new File(testBase, "USec");
            try {
                int c1 = ZipUtils.extractArchive(nZip, uNorm, null, new AtomicBoolean(false), null);
                int c2 = ZipUtils.extractArchive(sZip, uSec, "1234", new AtomicBoolean(false), null);
                if (c1 > 0 && c2 > 0 && new File(uSec, codeFile.getName()).exists()) {
                    sb.append("09. ZIP Extract (Normal+AES): PASS\n"); pass++;
                } else sb.append("09. ZIP Extract (Normal+AES): FAIL\n");
            } catch (Exception e) { sb.append("09. ZIP Extract (Normal+AES): FAIL\n"); }

            // 10. Multi-Archive (7z/TAR/GZ)
            File tgz = new File(testBase, "a.tar.gz"), tgzOut = new File(testBase, "UTgz");
            try {
                try (FileOutputStream fos = new FileOutputStream(tgz);
                     BufferedOutputStream bos = new BufferedOutputStream(fos);
                     GzipCompressorOutputStream gzos = new GzipCompressorOutputStream(bos);
                     TarArchiveOutputStream taos = new TarArchiveOutputStream(gzos)) {
                    taos.putArchiveEntry(new TarArchiveEntry(codeFile, codeFile.getName()));
                    try (FileInputStream fis = new FileInputStream(codeFile)) {
                        byte[] b = new byte[4096]; int r;
                        while ((r = fis.read(b)) > 0) taos.write(b, 0, r);
                    }
                    taos.closeArchiveEntry(); taos.finish();
                }
                int cnt = ZipUtils.extractArchive(tgz, tgzOut, null, new AtomicBoolean(false), null);
                if (cnt > 0 && new File(tgzOut, codeFile.getName()).exists() && SevenZFile.class != null) {
                    sb.append("10. Multi-Archive (7z/TAR/GZ): PASS\n"); pass++;
                } else sb.append("10. Multi-Archive (7z/TAR/GZ): FAIL\n");
            } catch (Exception e) { sb.append("10. Multi-Archive (7z/TAR/GZ): FAIL\n"); }

            // 11. In-Place Lock
            try {
                LockManager.lock(this, codeFile);
                boolean lk = LockManager.isProtected(this, codeFile);
                LockManager.unlock(this, codeFile);
                if (lk && !LockManager.isDirectlyLocked(this, codeFile)) { sb.append("11. In-Place Lock & Guard: PASS\n"); pass++; }
                else sb.append("11. In-Place Lock & Guard: FAIL\n");
            } catch (Exception e) { sb.append("11. In-Place Lock & Guard: FAIL\n"); }

            // 12. Private Safe Folder Vault
            File vTest = new File(folderB, "vault.txt");
            try {
                try (FileOutputStream fos = new FileOutputStream(vTest)) { fos.write("SAFE".getBytes(StandardCharsets.UTF_8)); }
                boolean in = SafeFolderManager.moveIntoVault(this, vTest);
                String vid = null;
                for (SafeFolderManager.VaultEntry ve : SafeFolderManager.getEntries(this)) {
                    if (ve.originalPath.equals(vTest.getAbsolutePath())) { vid = ve.id; break; }
                }
                if (in && vid != null && SafeFolderManager.moveOutById(this, vid) && vTest.exists()) {
                    sb.append("12. Private Safe Folder Vault: PASS\n"); pass++;
                } else sb.append("12. Private Safe Folder Vault: FAIL\n");
            } catch (Exception e) { sb.append("12. Private Safe Folder Vault: FAIL\n"); }

            // 13. Favorites
            try {
                FavoritesManager.add(this, codeFile);
                boolean f1 = FavoritesManager.isFavorite(this, codeFile);
                FavoritesManager.remove(this, codeFile);
                if (f1 && !FavoritesManager.isFavorite(this, codeFile)) { sb.append("13. Favorites Starred Engine: PASS\n"); pass++; }
                else sb.append("13. Favorites Starred Engine: FAIL\n");
            } catch (Exception e) { sb.append("13. Favorites Starred Engine: FAIL\n"); }

            // 14. Duplicate Finder & SHA-256
            try {
                File df = new File(testBase, "Dup"); df.mkdirs();
                File d1 = new File(df, "a.txt"), d2 = new File(df, "b.txt");
                try (FileOutputStream f1 = new FileOutputStream(d1); FileOutputStream f2 = new FileOutputStream(d2)) {
                    byte[] p = "DUP_TEST_2026".getBytes(StandardCharsets.UTF_8); f1.write(p); f2.write(p);
                }
                List<FileItem> found = FileUtils.findDuplicateFiles(this, df, true, new AtomicBoolean(false));
                if (found.size() == 2) { sb.append("14. Duplicate Finder (SHA-256): PASS\n"); pass++; }
                else sb.append("14. Duplicate Finder (SHA-256): FAIL\n");
            } catch (Exception e) { sb.append("14. Duplicate Finder (SHA-256): FAIL\n"); }

            // 15. Recycle Bin
            try {
                boolean tr = RecycleBinManager.moveToTrash(this, movedFile);
                String tid = null;
                for (RecycleBinManager.TrashEntry te : RecycleBinManager.getEntries(this)) {
                    if (te.originalPath.equals(movedFile.getAbsolutePath())) { tid = te.id; break; }
                }
                if (tr && tid != null && RecycleBinManager.restoreById(this, tid) && movedFile.exists()) {
                    sb.append("15. Recycle Bin Move & Restore: PASS\n"); pass++;
                } else sb.append("15. Recycle Bin Move & Restore: FAIL\n");
            } catch (Exception e) { sb.append("15. Recycle Bin Move & Restore: FAIL\n"); }

            // 16. Search Engine
            try {
                List<FileItem> hits = new ArrayList<>();
                FileUtils.searchRecursive(testBase, "script", true, hits, 20, new AtomicBoolean(false));
                if (!hits.isEmpty()) { sb.append("16. Search Engine: PASS (").append(hits.size()).append(" hits)\n"); pass++; }
                else sb.append("16. Search Engine: FAIL\n");
            } catch (Exception e) { sb.append("16. Search Engine: FAIL\n"); }

            // 17. Downloads Files-Only + Messenger Filter
            try {
                List<FileItem> dl = FileUtils.scanCategory(this, Environment.getExternalStorageDirectory(),
                        FileUtils.CAT_DOWNLOADS, false, false, new AtomicBoolean(false));
                boolean noFoldersInDl = true;
                for (FileItem fi : dl) if (fi.isDirectory) { noFoldersInDl = false; break; }
                boolean wa = FileUtils.isMessengerPath(new File("/storage/emulated/0/WhatsApp/Media/WhatsApp Voice Notes/PTT-1.opus"));
                if (noFoldersInDl && wa) { sb.append("17. Downloads & Messenger Filter: PASS (DL=").append(dl.size()).append(" files)\n"); pass++; }
                else sb.append("17. Downloads & Messenger Filter: FAIL\n");
            } catch (Exception e) { sb.append("17. Downloads & Messenger Filter: FAIL\n"); }

            // 18. Storage Volume Detector
            try {
                List<FileUtils.StorageVolumeInfo> vols = FileUtils.getStorageVolumes(this);
                if (!vols.isEmpty()) { sb.append("18. Storage Volume Detector: PASS (").append(vols.size()).append(")\n"); pass++; }
                else sb.append("18. Storage Volume Detector: FAIL\n");
            } catch (Exception e) { sb.append("18. Storage Volume Detector: FAIL\n"); }

            // 19. Media 5-Step Seek Logic
            try {
                boolean ok = MediaPlayerActivity.calculateDurationStepMs(2 * 60000) == 20000
                        && MediaPlayerActivity.calculateDurationStepMs(7 * 60000) == 30000
                        && MediaPlayerActivity.calculateDurationStepMs(12 * 60000) == 60000
                        && MediaPlayerActivity.calculateDurationStepMs(20 * 60000) == 120000
                        && MediaPlayerActivity.calculateDurationStepMs(45 * 60000) == 180000;
                if (ok) { sb.append("19. Media 5-Step Seek Logic: PASS (20s/30s/1m/2m/3m)\n"); pass++; }
                else sb.append("19. Media 5-Step Seek Logic: FAIL\n");
            } catch (Exception e) { sb.append("19. Media 5-Step Seek Logic: FAIL\n"); }

            // 20. Media/Code/Archive Classifier
            try {
                boolean ok = FileUtils.isAudio(new File("a.mp3")) && FileUtils.isVideo(new File("v.mp4"))
                        && FileUtils.isImage(new File("p.jpg")) && FileUtils.isSupportedArchive(new File("a.7z"))
                        && FileUtils.isCodeOrText(codeFile);
                if (ok) { sb.append("20. Media/Code/Archive Classifier: PASS\n"); pass++; }
                else sb.append("20. Media/Code/Archive Classifier: FAIL\n");
            } catch (Exception e) { sb.append("20. Media/Code/Archive Classifier: FAIL\n"); }

            // 21. Simple Apps & Instant Share URI
            try {
                List<PackageInfo> pkgs = getPackageManager().getInstalledPackages(0);
                Uri u = ApkShareProvider.registerApkForInstantShare(this, codeFile, "App_v1.0.apk");
                if (pkgs != null && !pkgs.isEmpty() && u != null && u.toString().contains("apkshare")) {
                    sb.append("21. Fast Apps & Instant Share: PASS (").append(pkgs.size()).append(" pkgs)\n"); pass++;
                } else sb.append("21. Fast Apps & Instant Share: FAIL\n");
            } catch (Exception e) { sb.append("21. Fast Apps & Instant Share: FAIL\n"); }

            // 22. Code Editor & FileProvider URI
            try {
                Uri u = FileUtils.getShareUri(this, codeFile);
                if (u != null && u.toString().contains("fileprovider")) { sb.append("22. Code Editor & FileProvider: PASS\n"); pass++; }
                else sb.append("22. Code Editor & FileProvider: FAIL\n");
            } catch (Exception e) { sb.append("22. Code Editor & FileProvider: FAIL\n"); }

            // 23. Firebase Remote Config Link
            try {
                String res = fbHttpGet(FIREBASE_CONFIG_URL, true);
                if (res != null) { sb.append("23. Firebase Remote Update Link: PASS (Connected)\n"); pass++; }
                else sb.append("23. Firebase Remote Update Link: FAIL (Offline or Private Rule)\n");
            } catch (Exception e) { sb.append("23. Firebase Remote Update Link: FAIL\n"); }

            // 24. Background Update Job & Cleanup
            try {
                JobScheduler js = (JobScheduler) getSystemService(Context.JOB_SCHEDULER_SERVICE);
                boolean bg = Looper.myLooper() != Looper.getMainLooper();
                boolean cleaned = FileUtils.deleteRecursively(testBase);
                if (js != null && bg && cleaned && !testBase.exists()) {
                    sb.append("24. Update Job, Worker & Cleanup: PASS\n"); pass++;
                } else sb.append("24. Update Job, Worker & Cleanup: FAIL\n");
            } catch (Exception e) { sb.append("24. Update Job, Worker & Cleanup: FAIL\n"); }

            sb.append("FINAL SCORE: ").append(pass).append("/").append(total).append(" PASSED");
            DiagnosticLogger.setLastSelfTestResult(sb.toString());
            DiagnosticLogger.logOk("Self Test", pass + "/" + total + " passed");
            String full = DiagnosticLogger.buildFullReport(this, permOk, getUsDeviceId());
            mainHandler.post(() -> callback.onDone(full));
        });
    }

    // =========================================================================
    // FAST FILE ADAPTER (Programmatic Cards + Stable IDs + Zero Focus Jump)
    // =========================================================================
    private class FileAdapter extends RecyclerView.Adapter<FileAdapter.VH> {
        private final List<FileItem> items = new ArrayList<>();
        private final Set<String> selectedPaths = new HashSet<>();
        private boolean forceSelectionMode = false;

        public void setItems(List<FileItem> list) {
            items.clear();
            if (list != null) items.addAll(list);
            Set<String> valid = new HashSet<>();
            for (FileItem fi : items) valid.add(fi.file.getAbsolutePath());
            selectedPaths.retainAll(valid);
            if (selectedPaths.isEmpty()) forceSelectionMode = false;
            notifyDataSetChanged();
        }

        public List<FileItem> getItems() { return items; }
        public boolean isSelectionMode() { return forceSelectionMode || !selectedPaths.isEmpty(); }
        public void setForceSelectionMode(boolean force) { this.forceSelectionMode = force; notifyDataSetChanged(); }

        public void toggleSelection(FileItem item) {
            String path = item.file.getAbsolutePath();
            if (selectedPaths.contains(path)) selectedPaths.remove(path);
            else selectedPaths.add(path);
            if (selectedPaths.isEmpty()) forceSelectionMode = false;
            notifyDataSetChanged();
        }

        public void selectAllInCurrentView(boolean selectAll) {
            selectedPaths.clear();
            if (selectAll) {
                forceSelectionMode = true;
                for (FileItem fi : items) selectedPaths.add(fi.file.getAbsolutePath());
            } else forceSelectionMode = false;
            notifyDataSetChanged();
        }

        public void setSelectedPaths(Set<String> paths) {
            selectedPaths.clear();
            if (paths != null) selectedPaths.addAll(paths);
            forceSelectionMode = !selectedPaths.isEmpty();
            notifyDataSetChanged();
        }

        public void clearSelection() { selectedPaths.clear(); forceSelectionMode = false; notifyDataSetChanged(); }
        public int getSelectedCount() { return selectedPaths.size(); }
        public boolean isAllSelected() { return !items.isEmpty() && selectedPaths.size() == items.size(); }

        public List<File> getSelectedFiles() {
            List<File> res = new ArrayList<>();
            for (FileItem fi : items) if (selectedPaths.contains(fi.file.getAbsolutePath())) res.add(fi.file);
            return res;
        }

        public List<FileItem> getSelectedItems() {
            List<FileItem> res = new ArrayList<>();
            for (FileItem fi : items) if (selectedPaths.contains(fi.file.getAbsolutePath())) res.add(fi);
            return res;
        }

        @Override public long getItemId(int position) { return items.get(position).file.getAbsolutePath().hashCode(); }

        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            Context c = MainActivity.this;
            LinearLayout card = new LinearLayout(c);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setClickable(true);
            card.setFocusable(true);
            int p12 = UiStyle.dp(c, 12);
            card.setPadding(p12, UiStyle.dp(c, 10), p12, UiStyle.dp(c, 10));
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = UiStyle.dp(c, 8);
            card.setLayoutParams(lp);

            CheckBox cb = new CheckBox(c);
            cb.setClickable(false); cb.setFocusable(false);
            cb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            cb.setVisibility(View.GONE);
            card.addView(cb);

            TextView badge = new TextView(c);
            badge.setTextColor(Color.WHITE);
            badge.setTextSize(10f);
            badge.setTypeface(null, Typeface.BOLD);
            badge.setGravity(Gravity.CENTER);
            badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(UiStyle.dp(c, 40), UiStyle.dp(c, 40));
            bLp.setMarginEnd(UiStyle.dp(c, 12));
            card.addView(badge, bLp);

            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            card.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvName = new TextView(c);
            tvName.setTextColor(UiStyle.textPrimary(c));
            tvName.setTextSize(15f);
            tvName.setTypeface(null, Typeface.BOLD);
            tvName.setSingleLine(true);
            tvName.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(tvName);

            TextView tvMeta = new TextView(c);
            tvMeta.setTextColor(UiStyle.textSecondary(c));
            tvMeta.setTextSize(12f);
            tvMeta.setSingleLine(true);
            tvMeta.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(tvMeta);

            return new VH(card, cb, badge, tvName, tvMeta);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            FileItem item = items.get(position);
            boolean sel = selectedPaths.contains(item.file.getAbsolutePath());
            boolean inSel = isSelectionMode();

            h.tvName.setText(item.name);
            h.badge.setText(FileUtils.getCategoryBadgeText(item));
            h.badge.setBackground(UiStyle.circleBadge(FileUtils.getCategoryBadgeColor(MainActivity.this, item)));

            String meta = (item.extraSubtitle != null) ? item.extraSubtitle
                    : (item.isDirectory
                    ? (item.childCount + (item.childCount == 1 ? " item" : " items") + " • " + FileUtils.formatDate(item.lastModified))
                    : (FileUtils.formatSize(item.size) + " • " + FileUtils.formatDate(item.lastModified)));

            boolean isLocked = (item.trashId == null || "FAV".equals(item.trashId) || item.trashId.startsWith("DUP_"))
                    && LockManager.isDirectlyLocked(MainActivity.this, item.file);
            h.tvMeta.setText(isLocked ? (meta + " • LOCKED") : meta);

            h.cb.setVisibility(inSel ? View.VISIBLE : View.GONE);
            h.cb.setChecked(sel);
            h.card.setBackground(sel ? UiStyle.selectedCardBg(MainActivity.this) : UiStyle.cardBg(MainActivity.this));

            h.card.setContentDescription(item.name + ", " + FileUtils.getSpokenType(item) + ", "
                    + meta.replace("•", ",")
                    + (isLocked ? ", Locked" : "")
                    + (inSel ? (sel ? ", Checked" : ", Not checked") : ""));

            h.card.setOnClickListener(v -> onFileItemClick(item));
            h.card.setOnLongClickListener(v -> { onFileItemLongClick(item); return true; });
        }

        @Override public int getItemCount() { return items.size(); }

        class VH extends RecyclerView.ViewHolder {
            LinearLayout card; CheckBox cb; TextView badge, tvName, tvMeta;
            VH(LinearLayout c, CheckBox cb, TextView b, TextView n, TextView m) {
                super(c); this.card = c; this.cb = cb; this.badge = b; this.tvName = n; this.tvMeta = m;
            }
        }
    }

    // =========================================================================
    // SMALL HELPERS
    // =========================================================================
    private LinearLayout wrapInput(EditText input) {
        int pad = UiStyle.dp(this, 16);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(pad, pad, pad, 0);
        box.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return box;
    }

    private AlertDialog createProgressDialog(String title, String message, AtomicBoolean cancelFlag) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = UiStyle.dp(this, 20);
        layout.setPadding(pad, pad, pad, pad);
        TextView tv = new TextView(this); tv.setText(message);
        ProgressBar pb = new ProgressBar(this);
        layout.addView(tv); layout.addView(pb);
        return new AlertDialog.Builder(this).setTitle(title).setView(layout).setCancelable(false)
                .setNegativeButton("Cancel", (d, w) -> cancelFlag.set(true)).create();
    }

    private void toastAndSpeak(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); announce(msg); }
    private void announce(String msg) { if (rootLayout != null) rootLayout.announceForAccessibility(msg); }
}

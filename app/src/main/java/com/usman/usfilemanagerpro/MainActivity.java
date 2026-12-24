package com.usman.usfilemanagerpro;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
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

    private static final String PREFS_NAME = "us_file_manager_prefs";
    private static final String KEY_DARK_MODE = "dark_mode";
    private static final String KEY_SHOW_HIDDEN = "show_hidden";
    private static final String KEY_SORT_MODE = "sort_mode";
    private static final int REQ_LEGACY_STORAGE = 1001;

    private static final int SORT_NAME_ASC = 0;
    private static final int SORT_NAME_DESC = 1;
    private static final int SORT_SIZE_DESC = 2;
    private static final int SORT_DATE_DESC = 3;

    private LinearLayout rootLayout;
    private LinearLayout permissionBanner;
    private Button btnGrantPermission;
    private Button btnPathBack;
    private TextView tvCurrentPath;
    private Button btnSort;
    private LinearLayout searchBarContainer;
    private EditText etSearch;
    private Button btnSearchRun;
    private Button btnSearchClose;
    private ScrollView homeDashboardContainer;
    private LinearLayout storageCardsContainer;
    private RecyclerView rvFiles;
    private TextView tvEmptyState;

    private LinearLayout bottomBarNormal;
    private Button btnNavHome, btnNavNewFolder, btnNavSearch, btnNavPaste, btnNavMore;

    private LinearLayout bottomBarSelection;
    private Button btnSelCopy, btnSelMove, btnSelRenameShare, btnSelDelete, btnSelClear;

    private FileAdapter adapter;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private File currentDir = null;
    private boolean isSearchActive = false;
    private boolean showHiddenFiles = false;
    private int sortMode = SORT_NAME_ASC;

    private final List<File> clipboardFiles = new ArrayList<>();
    private boolean clipboardIsMove = false;
    private AtomicBoolean searchCancelFlag = new AtomicBoolean(false);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        boolean darkMode = prefs.getBoolean(KEY_DARK_MODE, false);
        AppCompatDelegate.setDefaultNightMode(
                darkMode ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        showHiddenFiles = prefs.getBoolean(KEY_SHOW_HIDDEN, false);
        sortMode = prefs.getInt(KEY_SORT_MODE, SORT_NAME_ASC);

        super.onCreate(savedInstanceState);
        DiagnosticLogger.installCrashHandler(getApplicationContext());
        setContentView(R.layout.activity_main);

        bindViews();
        applyEdgeToEdgeInsets();
        setupRecyclerView();
        setupListeners();
        setupBackNavigation();

        DiagnosticLogger.logOk("App Startup", "US File Manager Pro Step 1 initialized");
        refreshPermissionBanner();
        showHomeDashboard();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissionBanner();
        if (currentDir == null) {
            showHomeDashboard();
        } else if (!isSearchActive) {
            loadDirectory(currentDir);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        searchCancelFlag.set(true);
        executor.shutdownNow();
    }

    private void bindViews() {
        rootLayout = findViewById(R.id.rootLayout);
        permissionBanner = findViewById(R.id.permissionBanner);
        btnGrantPermission = findViewById(R.id.btnGrantPermission);
        btnPathBack = findViewById(R.id.btnPathBack);
        tvCurrentPath = findViewById(R.id.tvCurrentPath);
        btnSort = findViewById(R.id.btnSort);

        searchBarContainer = findViewById(R.id.searchBarContainer);
        etSearch = findViewById(R.id.etSearch);
        btnSearchRun = findViewById(R.id.btnSearchRun);
        btnSearchClose = findViewById(R.id.btnSearchClose);

        homeDashboardContainer = findViewById(R.id.homeDashboardContainer);
        storageCardsContainer = findViewById(R.id.storageCardsContainer);
        rvFiles = findViewById(R.id.rvFiles);
        tvEmptyState = findViewById(R.id.tvEmptyState);

        bottomBarNormal = findViewById(R.id.bottomBarNormal);
        btnNavHome = findViewById(R.id.btnNavHome);
        btnNavNewFolder = findViewById(R.id.btnNavNewFolder);
        btnNavSearch = findViewById(R.id.btnNavSearch);
        btnNavPaste = findViewById(R.id.btnNavPaste);
        btnNavMore = findViewById(R.id.btnNavMore);

        bottomBarSelection = findViewById(R.id.bottomBarSelection);
        btnSelCopy = findViewById(R.id.btnSelCopy);
        btnSelMove = findViewById(R.id.btnSelMove);
        btnSelRenameShare = findViewById(R.id.btnSelRenameShare);
        btnSelDelete = findViewById(R.id.btnSelDelete);
        btnSelClear = findViewById(R.id.btnSelClear);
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
        btnGrantPermission.setOnClickListener(v -> requestStoragePermission());
        btnPathBack.setOnClickListener(v -> navigateUp());
        btnSort.setOnClickListener(v -> showSortDialog());

        btnNavHome.setOnClickListener(v -> {
            closeSearchMode(false);
            adapter.clearSelection();
            updateBottomBars();
            showHomeDashboard();
            announce("Home Storage opened");
        });

        btnNavNewFolder.setOnClickListener(v -> showCreateFolderDialog());

        btnNavSearch.setOnClickListener(v -> {
            if (searchBarContainer.getVisibility() == View.VISIBLE) {
                closeSearchMode(true);
            } else {
                searchBarContainer.setVisibility(View.VISIBLE);
                etSearch.requestFocus();
                announce("Search bar opened");
            }
        });

        btnSearchRun.setOnClickListener(v -> runSearch());
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                runSearch();
                return true;
            }
            return false;
        });
        btnSearchClose.setOnClickListener(v -> closeSearchMode(true));

        btnNavPaste.setOnClickListener(v -> executePaste());
        btnNavMore.setOnClickListener(v -> showMoreMenu());

        btnSelCopy.setOnClickListener(v -> copyOrMoveSelected(false));
        btnSelMove.setOnClickListener(v -> copyOrMoveSelected(true));
        btnSelRenameShare.setOnClickListener(v -> showRenameShareDetailsMenu());
        btnSelDelete.setOnClickListener(v -> confirmDeleteSelected());
        btnSelClear.setOnClickListener(v -> {
            adapter.clearSelection();
            updateBottomBars();
            announce("Selection cleared");
        });
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (adapter.isSelectionMode()) {
                    adapter.clearSelection();
                    updateBottomBars();
                    announce("Selection cleared");
                } else if (searchBarContainer.getVisibility() == View.VISIBLE || isSearchActive) {
                    closeSearchMode(true);
                } else if (currentDir != null) {
                    navigateUp();
                } else {
                    finish();
                }
            }
        });
    }

    private boolean hasStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void refreshPermissionBanner() {
        boolean granted = hasStoragePermission();
        permissionBanner.setVisibility(granted ? View.GONE : View.VISIBLE);
    }

    private void requestStoragePermission() {
        DiagnosticLogger.logOk("Permissions", "Opening storage permission screen");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } catch (Exception e) {
                Intent intent = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                startActivity(intent);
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
            showHomeDashboard();
        }
    }

    private void showHomeDashboard() {
        currentDir = null;
        isSearchActive = false;
        tvCurrentPath.setText("Home Storage");
        btnPathBack.setEnabled(false);
        btnPathBack.setAlpha(0.5f);
        homeDashboardContainer.setVisibility(View.VISIBLE);
        rvFiles.setVisibility(View.GONE);
        tvEmptyState.setVisibility(View.GONE);

        storageCardsContainer.removeAllViews();
        List<File> storages = FileUtils.getAvailableStorages(this);
        LayoutInflater inflater = LayoutInflater.from(this);

        for (int i = 0; i < storages.size(); i++) {
            File root = storages.get(i);
            View card = inflater.inflate(R.layout.item_storage_card, storageCardsContainer, false);
            TextView title = card.findViewById(R.id.tvStorageTitle);
            TextView subtitle = card.findViewById(R.id.tvStorageSubtitle);
            ProgressBar progress = card.findViewById(R.id.progressStorage);
            TextView stats = card.findViewById(R.id.tvStorageStats);

            String label = (i == 0) ? "Internal Storage" : "SD Card / External Storage " + i;
            long total = root.getTotalSpace();
            long free = root.getUsableSpace();
            long used = Math.max(0, total - free);
            int percent = (total > 0) ? (int) ((used * 100L) / total) : 0;

            title.setText(label);
            subtitle.setText(root.getAbsolutePath());
            progress.setProgress(percent);
            String statLine = "Used " + FileUtils.formatSize(used)
                    + " of " + FileUtils.formatSize(total)
                    + " • Free " + FileUtils.formatSize(free);
            stats.setText(statLine);

            card.setContentDescription(label + ", " + statLine + ", Double tap to open");
            card.setOnClickListener(v -> {
                if (!hasStoragePermission()) {
                    announce("Please allow All Files Access permission first");
                    requestStoragePermission();
                    return;
                }
                loadDirectory(root);
            });
            storageCardsContainer.addView(card);
        }
        updatePasteButton();
    }

    private void loadDirectory(File dir) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) {
            DiagnosticLogger.logError("Browse", "Invalid directory requested");
            showHomeDashboard();
            return;
        }
        currentDir = dir;
        isSearchActive = false;
        btnPathBack.setEnabled(true);
        btnPathBack.setAlpha(1.0f);

        String internalPath = Environment.getExternalStorageDirectory().getAbsolutePath();
        String displayPath = dir.getAbsolutePath().equals(internalPath)
                ? "Internal Storage"
                : dir.getAbsolutePath().replace(internalPath, "Internal");
        tvCurrentPath.setText(displayPath);

        homeDashboardContainer.setVisibility(View.GONE);
        rvFiles.setVisibility(View.VISIBLE);
        updatePasteButton();

        executor.execute(() -> {
            File[] raw = dir.listFiles();
            List<FileItem> list = new ArrayList<>();
            if (raw != null) {
                for (File f : raw) {
                    if (!showHiddenFiles && f.getName().startsWith(".")) continue;
                    list.add(new FileItem(f));
                }
            }
            sortFileItems(list);

            mainHandler.post(() -> {
                adapter.setItems(list);
                tvEmptyState.setText("This folder is empty");
                tvEmptyState.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                rvFiles.setVisibility(list.isEmpty() ? View.GONE : View.VISIBLE);
                DiagnosticLogger.logOk("Browse", "Opened " + displayPath + " (" + list.size() + " items)");
                announce(dir.getName() + " opened, " + list.size() + " items");
            });
        });
    }

    private void sortFileItems(List<FileItem> list) {
        Collections.sort(list, (a, b) -> {
            if (a.isDirectory != b.isDirectory) {
                return a.isDirectory ? -1 : 1;
            }
            switch (sortMode) {
                case SORT_NAME_DESC:
                    return b.name.compareToIgnoreCase(a.name);
                case SORT_SIZE_DESC:
                    return Long.compare(b.size, a.size);
                case SORT_DATE_DESC:
                    return Long.compare(b.lastModified, a.lastModified);
                case SORT_NAME_ASC:
                default:
                    return a.name.compareToIgnoreCase(b.name);
            }
        });
    }

    private void navigateUp() {
        if (currentDir == null) return;
        File internalRoot = Environment.getExternalStorageDirectory();
        if (currentDir.getAbsolutePath().equals(internalRoot.getAbsolutePath())) {
            showHomeDashboard();
            announce("Home Storage");
            return;
        }
        File parent = currentDir.getParentFile();
        if (parent != null && parent.canRead()) {
            loadDirectory(parent);
        } else {
            showHomeDashboard();
            announce("Home Storage");
        }
    }

    @Override
    public void onItemClick(FileItem item) {
        if (adapter.isSelectionMode()) {
            adapter.toggleSelection(item.file);
            updateBottomBars();
            announce(item.name + ", " + adapter.getSelectedCount() + " selected");
            return;
        }
        if (item.isDirectory) {
            closeSearchMode(false);
            loadDirectory(item.file);
        } else {
            openFileWithSystem(item.file);
        }
    }

    @Override
    public void onItemLongClick(FileItem item) {
        adapter.toggleSelection(item.file);
        updateBottomBars();
        announce(item.name + " selected, total " + adapter.getSelectedCount());
    }

    private void updateBottomBars() {
        boolean sel = adapter.isSelectionMode();
        bottomBarNormal.setVisibility(sel ? View.GONE : View.VISIBLE);
        bottomBarSelection.setVisibility(sel ? View.VISIBLE : View.GONE);
        updatePasteButton();
    }

    private void updatePasteButton() {
        int count = clipboardFiles.size();
        if (count > 0) {
            btnNavPaste.setText("Paste (" + count + ")");
            btnNavPaste.setContentDescription("Paste " + count + (clipboardIsMove ? " moved items" : " copied items"));
        } else {
            btnNavPaste.setText("Paste");
            btnNavPaste.setContentDescription("Paste clipboard is empty");
        }
    }

    private void openFileWithSystem(File file) {
        try {
            Uri uri = FileUtils.getShareUri(this, file);
            String mime = FileUtils.getMimeType(file);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Open " + file.getName()));
            DiagnosticLogger.logOk("Open File", "Opened " + file.getName() + " (" + mime + ")");
        } catch (Exception e) {
            DiagnosticLogger.logError("Open File", file.getName() + " -> " + e.getMessage());
            showToastAndSpeak("No app found to open " + file.getName());
        }
    }

    private void showCreateFolderDialog() {
        if (currentDir == null) {
            showToastAndSpeak("Please open Internal Storage or SD Card first");
            return;
        }
        EditText input = new EditText(this);
        input.setHint("Enter folder name");
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(this);
        container.setPadding(pad, pad, pad, 0);
        container.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(this)
                .setTitle("Create New Folder")
                .setView(container)
                .setPositiveButton("Create", (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty() || name.contains("/") || name.contains("\\")) {
                        showToastAndSpeak("Invalid folder name");
                        return;
                    }
                    File newFolder = new File(currentDir, name);
                    if (newFolder.exists()) {
                        showToastAndSpeak("Folder already exists");
                        return;
                    }
                    if (newFolder.mkdirs()) {
                        DiagnosticLogger.logOk("Create Folder", "Created " + newFolder.getAbsolutePath());
                        showToastAndSpeak("Folder " + name + " created");
                        loadDirectory(currentDir);
                    } else {
                        DiagnosticLogger.logError("Create Folder", "Failed to create " + newFolder.getAbsolutePath());
                        showToastAndSpeak("Failed to create folder");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void copyOrMoveSelected(boolean isMove) {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) return;
        clipboardFiles.clear();
        clipboardFiles.addAll(selected);
        clipboardIsMove = isMove;

        adapter.clearSelection();
        updateBottomBars();

        String action = isMove ? "Move" : "Copy";
        DiagnosticLogger.logOk(action, "Queued " + clipboardFiles.size() + " item(s) to clipboard");
        showToastAndSpeak(clipboardFiles.size() + " items ready to " + action.toLowerCase(Locale.ROOT) + ". Go to destination and tap Paste.");
    }

    private void executePaste() {
        if (clipboardFiles.isEmpty()) {
            showToastAndSpeak("Nothing to paste. Long press files to Copy or Move first.");
            return;
        }
        if (currentDir == null) {
            showToastAndSpeak("Open a destination folder first");
            return;
        }
        final List<File> tasks = new ArrayList<>(clipboardFiles);
        final boolean isMove = clipboardIsMove;
        final File destination = currentDir;
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);

        TextView tvStatus = new TextView(this);
        tvStatus.setText((isMove ? "Moving" : "Copying") + " 0 of " + tasks.size() + "...");
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(tasks.size());
        bar.setProgress(0);
        layout.addView(tvStatus);
        layout.addView(bar);

        AlertDialog progressDialog = new AlertDialog.Builder(this)
                .setTitle(isMove ? "Moving Files" : "Copying Files")
                .setView(layout)
                .setCancelable(false)
                .setNegativeButton("Cancel", (d, w) -> cancelFlag.set(true))
                .create();
        progressDialog.show();

        executor.execute(() -> {
            int done = 0;
            String errorMsg = null;
            for (File src : tasks) {
                if (cancelFlag.get()) break;
                final int idx = done + 1;
                mainHandler.post(() -> {
                    tvStatus.setText((isMove ? "Moving " : "Copying ") + idx + "/" + tasks.size() + ": " + src.getName());
                    bar.setProgress(idx - 1);
                });
                try {
                    if (isMove) {
                        FileUtils.moveFileOrDirectory(src, destination, cancelFlag);
                    } else {
                        FileUtils.copyFileOrDirectory(src, destination, cancelFlag);
                    }
                    done++;
                } catch (Exception e) {
                    errorMsg = src.getName() + ": " + e.getMessage();
                    DiagnosticLogger.logError(isMove ? "Move" : "Copy", errorMsg);
                }
            }
            final int finalDone = done;
            final String finalError = errorMsg;
            mainHandler.post(() -> {
                progressDialog.dismiss();
                if (!cancelFlag.get() && finalError == null) {
                    clipboardFiles.clear();
                    DiagnosticLogger.logOk(isMove ? "Move" : "Copy",
                            "Completed " + finalDone + " item(s) to " + destination.getName());
                    showToastAndSpeak(finalDone + " items " + (isMove ? "moved" : "copied") + " successfully");
                } else if (cancelFlag.get()) {
                    DiagnosticLogger.logOk(isMove ? "Move" : "Copy", "Cancelled after " + finalDone + " items");
                    showToastAndSpeak("Operation cancelled");
                } else {
                    showToastAndSpeak("Completed with error: " + finalError);
                }
                updatePasteButton();
                loadDirectory(destination);
            });
        });
    }

    private void showRenameShareDetailsMenu() {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) return;

        List<String> options = new ArrayList<>();
        if (selected.size() == 1) {
            options.add("Rename");
        }
        options.add("Share");
        options.add("Details");

        new AlertDialog.Builder(this)
                .setTitle(selected.size() == 1 ? selected.get(0).getName() : selected.size() + " Selected Items")
                .setItems(options.toArray(new String[0]), (dialog, which) -> {
                    String choice = options.get(which);
                    if ("Rename".equals(choice)) {
                        showRenameDialog(selected.get(0));
                    } else if ("Share".equals(choice)) {
                        shareSelectedFiles(selected);
                    } else if ("Details".equals(choice)) {
                        showDetailsDialog(selected);
                    }
                })
                .show();
    }

    private void showRenameDialog(File target) {
        EditText input = new EditText(this);
        input.setText(target.getName());
        input.setSelection(target.getName().length());
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(this);
        container.setPadding(pad, pad, pad, 0);
        container.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(this)
                .setTitle("Rename")
                .setView(container)
                .setPositiveButton("Save", (dialog, which) -> {
                    String newName = input.getText().toString().trim();
                    if (newName.isEmpty() || newName.contains("/") || newName.contains("\\")) {
                        showToastAndSpeak("Invalid name");
                        return;
                    }
                    File dest = new File(target.getParentFile(), newName);
                    if (dest.exists()) {
                        showToastAndSpeak("A file or folder with this name already exists");
                        return;
                    }
                    if (target.renameTo(dest)) {
                        DiagnosticLogger.logOk("Rename", target.getName() + " -> " + newName);
                        adapter.clearSelection();
                        updateBottomBars();
                        showToastAndSpeak("Renamed to " + newName);
                        if (currentDir != null) loadDirectory(currentDir);
                    } else {
                        DiagnosticLogger.logError("Rename", "Failed to rename " + target.getName());
                        showToastAndSpeak("Rename failed");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void shareSelectedFiles(List<File> selected) {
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
            showToastAndSpeak("Folders cannot be shared directly. Select files to share.");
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
            startActivity(Intent.createChooser(intent, "Share Files"));
            DiagnosticLogger.logOk("Share", "Shared " + uris.size() + " file(s)");
            adapter.clearSelection();
            updateBottomBars();
        } catch (Exception e) {
            DiagnosticLogger.logError("Share", e.getMessage());
            showToastAndSpeak("Share failed");
        }
    }

    private void showDetailsDialog(List<File> selected) {
        executor.execute(() -> {
            long totalSize = 0;
            for (File f : selected) {
                totalSize += FileUtils.calculateSize(f);
            }
            StringBuilder sb = new StringBuilder();
            if (selected.size() == 1) {
                File f = selected.get(0);
                sb.append("Name: ").append(f.getName()).append("\n");
                sb.append("Type: ").append(f.isDirectory() ? "Folder" : FileUtils.getMimeType(f)).append("\n");
                sb.append("Size: ").append(FileUtils.formatSize(totalSize)).append("\n");
                sb.append("Modified: ").append(FileUtils.formatDate(f.lastModified())).append("\n");
                sb.append("Path: ").append(f.getAbsolutePath());
            } else {
                sb.append("Selected Items: ").append(selected.size()).append("\n");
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

    private void confirmDeleteSelected() {
        List<File> selected = adapter.getSelectedFiles();
        if (selected.isEmpty()) return;

        String msg = selected.size() == 1
                ? "Permanently delete \"" + selected.get(0).getName() + "\"?"
                : "Permanently delete " + selected.size() + " selected items?";

        new AlertDialog.Builder(this)
                .setTitle("Confirm Delete")
                .setMessage(msg)
                .setPositiveButton("Delete", (dialog, which) -> executor.execute(() -> {
                    int deleted = 0;
                    int failed = 0;
                    for (File f : selected) {
                        if (FileUtils.deleteRecursively(f)) {
                            deleted++;
                        } else {
                            failed++;
                            DiagnosticLogger.logError("Delete", "Failed to delete " + f.getAbsolutePath());
                        }
                    }
                    final int finalDeleted = deleted;
                    final int finalFailed = failed;
                    mainHandler.post(() -> {
                        adapter.clearSelection();
                        updateBottomBars();
                        if (finalFailed == 0) {
                            DiagnosticLogger.logOk("Delete", "Deleted " + finalDeleted + " item(s)");
                            showToastAndSpeak(finalDeleted + " items deleted");
                        } else {
                            showToastAndSpeak(finalDeleted + " deleted, " + finalFailed + " failed");
                        }
                        if (currentDir != null) loadDirectory(currentDir);
                    });
                }))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showSortDialog() {
        String[] labels = {"Name (A to Z)", "Name (Z to A)", "Size (Largest First)", "Date (Newest First)"};
        new AlertDialog.Builder(this)
                .setTitle("Sort Files")
                .setSingleChoiceItems(labels, sortMode, (dialog, which) -> {
                    sortMode = which;
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putInt(KEY_SORT_MODE, sortMode).apply();
                    DiagnosticLogger.logOk("Sort", "Changed sort to " + labels[which]);
                    dialog.dismiss();
                    if (currentDir != null) loadDirectory(currentDir);
                    announce("Sorted by " + labels[which]);
                })
                .show();
    }

    private void runSearch() {
        String query = etSearch.getText().toString().trim();
        if (query.isEmpty()) {
            showToastAndSpeak("Please enter text to search");
            return;
        }
        File searchRoot = (currentDir != null) ? currentDir : Environment.getExternalStorageDirectory();
        if (!hasStoragePermission()) {
            requestStoragePermission();
            return;
        }

        searchCancelFlag.set(true);
        searchCancelFlag = new AtomicBoolean(false);
        final AtomicBoolean currentFlag = searchCancelFlag;

        isSearchActive = true;
        homeDashboardContainer.setVisibility(View.GONE);
        rvFiles.setVisibility(View.VISIBLE);
        tvEmptyState.setVisibility(View.VISIBLE);
        tvEmptyState.setText("Searching for \"" + query + "\"...");
        tvCurrentPath.setText("Search: " + query);
        announce("Searching for " + query);

        executor.execute(() -> {
            List<FileItem> results = new ArrayList<>();
            FileUtils.searchRecursive(searchRoot, query.toLowerCase(Locale.ROOT), showHiddenFiles, results, 500, currentFlag);
            if (currentFlag.get()) return;
            sortFileItems(results);

            mainHandler.post(() -> {
                adapter.setItems(results);
                if (results.isEmpty()) {
                    tvEmptyState.setText("No matches found for \"" + query + "\"");
                    tvEmptyState.setVisibility(View.VISIBLE);
                    rvFiles.setVisibility(View.GONE);
                } else {
                    tvEmptyState.setVisibility(View.GONE);
                    rvFiles.setVisibility(View.VISIBLE);
                }
                DiagnosticLogger.logOk("Search", "Query '" + query + "' found " + results.size() + " items");
                announce("Search finished, " + results.size() + " results found");
            });
        });
    }

    private void closeSearchMode(boolean reloadView) {
        searchCancelFlag.set(true);
        isSearchActive = false;
        searchBarContainer.setVisibility(View.GONE);
        etSearch.setText("");
        if (reloadView) {
            if (currentDir == null) {
                showHomeDashboard();
            } else {
                loadDirectory(currentDir);
            }
            announce("Search closed");
        }
    }

    private void showMoreMenu() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        boolean isDark = prefs.getBoolean(KEY_DARK_MODE, false);

        String[] items = {
                "Refresh",
                showHiddenFiles ? "Hidden Files: ON (Tap to Hide)" : "Hidden Files: OFF (Tap to Show)",
                isDark ? "Theme: Dark (Switch to Light)" : "Theme: Light (Switch to Dark)",
                "Permissions Status",
                "Report (Diagnostics & Feature Test)"
        };

        new AlertDialog.Builder(this)
                .setTitle("More Options")
                .setItems(items, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            if (currentDir == null) showHomeDashboard();
                            else loadDirectory(currentDir);
                            DiagnosticLogger.logOk("Refresh", "Manual refresh triggered");
                            announce("Refreshed");
                            break;
                        case 1:
                            showHiddenFiles = !showHiddenFiles;
                            prefs.edit().putBoolean(KEY_SHOW_HIDDEN, showHiddenFiles).apply();
                            DiagnosticLogger.logOk("Hidden Files", showHiddenFiles ? "Shown" : "Hidden");
                            if (currentDir != null) loadDirectory(currentDir);
                            showToastAndSpeak(showHiddenFiles ? "Hidden files shown" : "Hidden files hidden");
                            break;
                        case 2:
                            boolean nextDark = !isDark;
                            prefs.edit().putBoolean(KEY_DARK_MODE, nextDark).apply();
                            DiagnosticLogger.logOk("Theme", nextDark ? "Switched to Dark" : "Switched to Light");
                            AppCompatDelegate.setDefaultNightMode(
                                    nextDark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
                            break;
                        case 3:
                            if (hasStoragePermission()) {
                                showToastAndSpeak("All Files Access permission is already granted");
                            } else {
                                requestStoragePermission();
                            }
                            break;
                        case 4:
                            showDiagnosticReportDialog();
                            break;
                    }
                })
                .show();
    }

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
            announce("Running full feature test");
            runFullSelfTest(reportText -> {
                btnRun.setEnabled(true);
                btnRun.setText("Run Full Test");
                tvBody.setText(reportText);
                announce("Full feature test completed");
            });
        });

        btnCopy.setOnClickListener(v -> {
            String fullReport = DiagnosticLogger.buildFullReport(this, hasStoragePermission());
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("US File Manager Pro Report", fullReport));
                showToastAndSpeak("Full diagnostic report copied to clipboard");
            }
        });

        btnClear.setOnClickListener(v -> {
            DiagnosticLogger.clearLogs(this);
            tvBody.setText(DiagnosticLogger.buildFullReport(this, hasStoragePermission()));
            showToastAndSpeak("Logs cleared");
        });

        btnClose.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private interface ReportCallback {
        void onComplete(String updatedReport);
    }

    private void runFullSelfTest(ReportCallback callback) {
        executor.execute(() -> {
            StringBuilder sb = new StringBuilder();
            int passCount = 0;
            int totalTests = 9;
            boolean permOk = hasStoragePermission();

            File testBase = permOk
                    ? new File(Environment.getExternalStorageDirectory(), ".us_fm_diag_test_" + System.currentTimeMillis())
                    : new File(getCacheDir(), ".us_fm_diag_test_" + System.currentTimeMillis());

            // 1. Internal Storage Read Check
            try {
                File root = Environment.getExternalStorageDirectory();
                File[] list = root.listFiles();
                if (permOk && list != null) {
                    sb.append("1. Internal Storage Read: PASS (").append(list.length).append(" entries)\n");
                    passCount++;
                } else {
                    sb.append("1. Internal Storage Read: FAIL (Permission denied or unreadable)\n");
                }
            } catch (Exception e) {
                sb.append("1. Internal Storage Read: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 2. Create Folder Test
            File folderA = new File(testBase, "FolderA");
            try {
                if (folderA.mkdirs() && folderA.exists()) {
                    sb.append("2. Create Folder Test: PASS\n");
                    passCount++;
                } else {
                    sb.append("2. Create Folder Test: FAIL\n");
                }
            } catch (Exception e) {
                sb.append("2. Create Folder Test: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 3. Rename Folder Test
            File folderB = new File(testBase, "FolderRenamed");
            try {
                if (folderA.renameTo(folderB) && folderB.exists()) {
                    sb.append("3. Rename Folder Test: PASS\n");
                    passCount++;
                } else {
                    sb.append("3. Rename Folder Test: FAIL\n");
                }
            } catch (Exception e) {
                sb.append("3. Rename Folder Test: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 4. File Create & Read Test
            File sampleFile = new File(folderB, "sample_check.txt");
            try {
                try (FileOutputStream fos = new FileOutputStream(sampleFile)) {
                    fos.write("US_FILE_MANAGER_PRO_OK".getBytes(StandardCharsets.UTF_8));
                }
                if (sampleFile.exists() && sampleFile.length() > 0) {
                    sb.append("4. File Create & Read Test: PASS\n");
                    passCount++;
                } else {
                    sb.append("4. File Create & Read Test: FAIL\n");
                }
            } catch (Exception e) {
                sb.append("4. File Create & Read Test: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 5. Copy & Move Engine Test
            File copyDest = new File(testBase, "CopyDest");
            File moveDest = new File(testBase, "MoveDest");
            copyDest.mkdirs();
            moveDest.mkdirs();
            try {
                boolean copied = FileUtils.copyFileOrDirectory(sampleFile, copyDest, new AtomicBoolean(false));
                File copiedFile = new File(copyDest, sampleFile.getName());
                boolean moved = copiedFile.exists()
                        && FileUtils.moveFileOrDirectory(copiedFile, moveDest, new AtomicBoolean(false));
                File movedFile = new File(moveDest, sampleFile.getName());
                if (copied && moved && movedFile.exists()) {
                    sb.append("5. Copy & Move Engine Test: PASS\n");
                    passCount++;
                } else {
                    sb.append("5. Copy & Move Engine Test: FAIL\n");
                }
            } catch (Exception e) {
                sb.append("5. Copy & Move Engine Test: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 6. Search Engine Test
            try {
                List<FileItem> found = new ArrayList<>();
                FileUtils.searchRecursive(testBase, "sample_check", true, found, 10, new AtomicBoolean(false));
                if (!found.isEmpty()) {
                    sb.append("6. Search Engine Test: PASS (").append(found.size()).append(" hit)\n");
                    passCount++;
                } else {
                    sb.append("6. Search Engine Test: FAIL (0 hits)\n");
                }
            } catch (Exception e) {
                sb.append("6. Search Engine Test: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 7. FileProvider URI Test
            try {
                Uri uri = FileUtils.getShareUri(this, sampleFile);
                if (uri != null && uri.toString().contains("fileprovider")) {
                    sb.append("7. FileProvider URI Test: PASS\n");
                    passCount++;
                } else {
                    sb.append("7. FileProvider URI Test: FAIL\n");
                }
            } catch (Exception e) {
                sb.append("7. FileProvider URI Test: FAIL (").append(e.getMessage()).append(")\n");
            }

            // 8. Background Worker Thread Test
            boolean isBackground = Looper.myLooper() != Looper.getMainLooper();
            if (isBackground) {
                sb.append("8. Background Worker Thread: PASS\n");
                passCount++;
            } else {
                sb.append("8. Background Worker Thread: FAIL (Running on UI thread)\n");
            }

            // 9. Safe Delete Test (Cleanup)
            try {
                boolean cleaned = FileUtils.deleteRecursively(testBase);
                if (cleaned && !testBase.exists()) {
                    sb.append("9. Safe Delete & Cleanup Test: PASS\n");
                    passCount++;
                } else {
                    sb.append("9. Safe Delete & Cleanup Test: FAIL\n");
                }
            } catch (Exception e) {
                sb.append("9. Safe Delete & Cleanup Test: FAIL (").append(e.getMessage()).append(")\n");
            }

            sb.append("SCORE: ").append(passCount).append("/").append(totalTests).append(" PASSED");
            DiagnosticLogger.setLastSelfTestResult(sb.toString());
            DiagnosticLogger.logOk("Self Test", passCount + "/" + totalTests + " checks passed");

            String fullReport = DiagnosticLogger.buildFullReport(this, permOk);
            mainHandler.post(() -> callback.onComplete(fullReport));
        });
    }

    private void showToastAndSpeak(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        announce(message);
    }

    private void announce(String message) {
        if (rootLayout != null) {
            rootLayout.announceForAccessibility(message);
        }
    }
}

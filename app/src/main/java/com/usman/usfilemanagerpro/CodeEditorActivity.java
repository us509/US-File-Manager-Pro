package com.usman.usfilemanagerpro;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

public class CodeEditorActivity extends AppCompatActivity {

    public static final String EXTRA_FILE_PATH = "editor_file_path";
    private static final long MAX_EDITABLE_BYTES = 2L * 1024L * 1024L;

    private LinearLayout editorRoot;
    private TextView tvEditorTitle;
    private TextView tvEditorStats;
    private EditText etCodeContent;

    private File targetFile;
    private boolean isModified = false;
    private boolean ignoreTextChanges = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_code_editor);

        editorRoot = findViewById(R.id.editorRoot);
        ViewCompat.setOnApplyWindowInsetsListener(editorRoot, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        String path = getIntent().getStringExtra(EXTRA_FILE_PATH);
        if (path == null) {
            finish();
            return;
        }
        targetFile = new File(path);
        if (!targetFile.exists() || targetFile.isDirectory()) {
            finish();
            return;
        }

        ImageButton btnBack = findViewById(R.id.btnEditorBack);
        tvEditorTitle = findViewById(R.id.tvEditorTitle);
        tvEditorStats = findViewById(R.id.tvEditorStats);
        etCodeContent = findViewById(R.id.etCodeContent);

        Button btnSave = findViewById(R.id.btnEditorSave);
        Button btnCopyAll = findViewById(R.id.btnEditorCopyAll);
        Button btnFind = findViewById(R.id.btnEditorFind);
        Button btnReload = findViewById(R.id.btnEditorReload);
        Button btnClose = findViewById(R.id.btnEditorClose);

        tvEditorTitle.setText(targetFile.getName());

        etCodeContent.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!ignoreTextChanges) {
                    isModified = true;
                    updateStats();
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        btnBack.setOnClickListener(v -> handleCloseRequest());
        btnClose.setOnClickListener(v -> handleCloseRequest());
        btnSave.setOnClickListener(v -> saveFile());
        btnCopyAll.setOnClickListener(v -> copyAllCode());
        btnFind.setOnClickListener(v -> showFindReplaceDialog());
        btnReload.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("CodeEditor > Reload");
            loadFileContent();
            toastAndSpeak("Original file reloaded");
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleCloseRequest();
            }
        });

        loadFileContent();
    }

    private void loadFileContent() {
        if (targetFile.length() > MAX_EDITABLE_BYTES) {
            toastAndSpeak("File is larger than 2 MB. Showing preview warning.");
            DiagnosticLogger.logError("CodeEditor", "File too large: " + targetFile.getName());
            finish();
            return;
        }
        try {
            byte[] bytes = new byte[(int) targetFile.length()];
            try (FileInputStream fis = new FileInputStream(targetFile)) {
                int off = 0;
                int read;
                while (off < bytes.length && (read = fis.read(bytes, off, bytes.length - off)) > 0) {
                    off += read;
                }
            }
            String text = new String(bytes, StandardCharsets.UTF_8);
            ignoreTextChanges = true;
            etCodeContent.setText(text);
            ignoreTextChanges = false;
            isModified = false;
            updateStats();
            DiagnosticLogger.logOk("CodeEditor", "Opened " + targetFile.getName() + " (" + bytes.length + " bytes)");
            speak(targetFile.getName() + " opened in code editor");
        } catch (Exception e) {
            DiagnosticLogger.logError("CodeEditor", "Load failed: " + e.getMessage());
            toastAndSpeak("Failed to read file");
        }
    }

    private void saveFile() {
        DiagnosticLogger.logBtn("CodeEditor > Save");
        try {
            String text = etCodeContent.getText().toString();
            try (FileOutputStream fos = new FileOutputStream(targetFile)) {
                fos.write(text.getBytes(StandardCharsets.UTF_8));
                fos.flush();
            }
            isModified = false;
            updateStats();
            DiagnosticLogger.logOk("CodeEditor", "Saved " + targetFile.getName());
            toastAndSpeak("File saved successfully");
        } catch (Exception e) {
            DiagnosticLogger.logError("CodeEditor", "Save failed: " + e.getMessage());
            toastAndSpeak("Save failed: " + e.getMessage());
        }
    }

    private void copyAllCode() {
        DiagnosticLogger.logBtn("CodeEditor > Copy All");
        String text = etCodeContent.getText().toString();
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(targetFile.getName(), text));
            toastAndSpeak("All text copied (" + text.length() + " characters)");
        }
    }

    private void showFindReplaceDialog() {
        DiagnosticLogger.logBtn("CodeEditor > Find");
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, 0);

        EditText etFind = new EditText(this);
        etFind.setHint("Find text");
        EditText etReplace = new EditText(this);
        etReplace.setHint("Replace with (optional)");
        layout.addView(etFind);
        layout.addView(etReplace);

        new AlertDialog.Builder(this)
                .setTitle("Find & Replace")
                .setView(layout)
                .setPositiveButton("Find Next", (d, w) -> {
                    String needle = etFind.getText().toString();
                    if (needle.isEmpty()) return;
                    String content = etCodeContent.getText().toString();
                    int start = Math.max(0, etCodeContent.getSelectionEnd());
                    int idx = content.indexOf(needle, start);
                    if (idx < 0) idx = content.indexOf(needle);
                    if (idx >= 0) {
                        etCodeContent.requestFocus();
                        etCodeContent.setSelection(idx, idx + needle.length());
                        toastAndSpeak("Found match");
                    } else {
                        toastAndSpeak("Text not found");
                    }
                })
                .setNeutralButton("Replace All", (d, w) -> {
                    String needle = etFind.getText().toString();
                    String repl = etReplace.getText().toString();
                    if (needle.isEmpty()) return;
                    String content = etCodeContent.getText().toString();
                    if (!content.contains(needle)) {
                        toastAndSpeak("Text not found");
                        return;
                    }
                    String updated = content.replace(needle, repl);
                    etCodeContent.setText(updated);
                    toastAndSpeak("Replaced all occurrences");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void handleCloseRequest() {
        if (!isModified) {
            finish();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Unsaved changes")
                .setMessage("Save changes to \"" + targetFile.getName() + "\" before closing?")
                .setPositiveButton("Save & Close", (d, w) -> {
                    saveFile();
                    finish();
                })
                .setNeutralButton("Discard", (d, w) -> finish())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateStats() {
        String text = etCodeContent.getText().toString();
        int lines = text.isEmpty() ? 0 : text.split("\n", -1).length;
        String status = isModified ? "Modified *" : "Saved";
        tvEditorStats.setText(lines + " lines • " + text.length() + " chars • " + status);
    }

    private void toastAndSpeak(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        speak(msg);
    }

    private void speak(String msg) {
        if (editorRoot != null) editorRoot.announceForAccessibility(msg);
    }
}

package com.usman.usfilemanagerpro;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.File;
import java.util.ArrayList;

public class ImageViewerActivity extends AppCompatActivity {

    public static final String EXTRA_IMAGES = "image_paths";
    public static final String EXTRA_INDEX = "image_index";

    private LinearLayout imageRoot;
    private TextView tvImgTitle;
    private ImageView ivPreview;

    private ArrayList<String> images = new ArrayList<>();
    private int currentIndex = 0;
    private float currentRotation = 0f;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_image_viewer);

        imageRoot = findViewById(R.id.imageRoot);
        ViewCompat.setOnApplyWindowInsetsListener(imageRoot, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        images = getIntent().getStringArrayListExtra(EXTRA_IMAGES);
        if (images == null || images.isEmpty()) {
            finish();
            return;
        }
        currentIndex = Math.max(0, Math.min(getIntent().getIntExtra(EXTRA_INDEX, 0), images.size() - 1));

        ImageButton btnBack = findViewById(R.id.btnImgBack);
        tvImgTitle = findViewById(R.id.tvImgTitle);
        Button btnDetails = findViewById(R.id.btnImgDetails);
        ivPreview = findViewById(R.id.ivPreview);

        Button btnPrev = findViewById(R.id.btnImgPrev);
        Button btnRotate = findViewById(R.id.btnImgRotate);
        Button btnEdit = findViewById(R.id.btnImgEdit);
        Button btnShare = findViewById(R.id.btnImgShare);
        Button btnDelete = findViewById(R.id.btnImgDelete);
        Button btnNext = findViewById(R.id.btnImgNext);

        btnBack.setOnClickListener(v -> finish());
        btnDetails.setOnClickListener(v -> showInfo());
        btnPrev.setOnClickListener(v -> {
            if (currentIndex > 0) {
                currentIndex--;
                loadImage();
            } else {
                speak("First image");
            }
        });
        btnNext.setOnClickListener(v -> {
            if (currentIndex < images.size() - 1) {
                currentIndex++;
                loadImage();
            } else {
                speak("Last image");
            }
        });
        btnRotate.setOnClickListener(v -> {
            currentRotation = (currentRotation + 90f) % 360f;
            ivPreview.setRotation(currentRotation);
            DiagnosticLogger.logBtn("ImageViewer > Rotate");
            speak("Rotated " + (int) currentRotation + " degrees");
        });
        btnEdit.setOnClickListener(v -> editExternal());
        btnShare.setOnClickListener(v -> shareCurrent());
        btnDelete.setOnClickListener(v -> confirmDelete());

        loadImage();
    }

    private File currentFile() {
        return new File(images.get(currentIndex));
    }

    private void loadImage() {
        currentRotation = 0f;
        ivPreview.setRotation(0f);
        File f = currentFile();
        tvImgTitle.setText(f.getName());

        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);

            int maxDim = 1600;
            int sample = 1;
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
            ivPreview.setImageBitmap(bmp);
            ivPreview.setContentDescription("Image " + (currentIndex + 1) + " of " + images.size() + ", " + f.getName());
            DiagnosticLogger.logOk("ImageViewer", "Displayed " + f.getName());
            speak(f.getName() + ", image " + (currentIndex + 1) + " of " + images.size());
        } catch (Exception e) {
            DiagnosticLogger.logError("ImageViewer", f.getName() + " -> " + e.getMessage());
            Toast.makeText(this, "Could not load image", Toast.LENGTH_SHORT).show();
        }
    }

    private void editExternal() {
        File f = currentFile();
        DiagnosticLogger.logBtn("ImageViewer > Edit");
        try {
            Uri uri = FileUtils.getShareUri(this, f);
            Intent intent = new Intent(Intent.ACTION_EDIT);
            intent.setDataAndType(uri, FileUtils.getMimeType(f));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Edit image"));
        } catch (Exception e) {
            DiagnosticLogger.logError("ImageViewer Edit", e.getMessage());
            Toast.makeText(this, "No image editor app found", Toast.LENGTH_SHORT).show();
        }
    }

    private void shareCurrent() {
        File f = currentFile();
        DiagnosticLogger.logBtn("ImageViewer > Share");
        try {
            Uri uri = FileUtils.getShareUri(this, f);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType(FileUtils.getMimeType(f));
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Share image"));
        } catch (Exception e) {
            DiagnosticLogger.logError("ImageViewer Share", e.getMessage());
        }
    }

    private void confirmDelete() {
        File f = currentFile();
        if (LockManager.isProtected(this, f)) {
            String msg = "This image is locked. Unlock it first before deleting.";
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            speak(msg);
            return;
        }
        boolean inVault = SafeFolderManager.isInsideVault(this, f);
        new AlertDialog.Builder(this)
                .setTitle(inVault ? "Delete from Safe folder?" : "Move to Recycle bin?")
                .setMessage(inVault
                        ? "Permanently delete this image from Safe folder?"
                        : "Move \"" + f.getName() + "\" to Recycle bin?")
                .setPositiveButton("Delete", (d, w) -> {
                    boolean ok = inVault
                            ? SafeFolderManager.deleteByVaultFile(this, f)
                            : RecycleBinManager.moveToTrash(this, f);
                    if (ok) {
                        DiagnosticLogger.logOk("ImageViewer Delete",
                                (inVault ? "Deleted from Safe folder: " : "Moved to Recycle bin: ") + f.getName());
                        Toast.makeText(this, inVault ? "Deleted from Safe folder" : "Moved to Recycle bin", Toast.LENGTH_SHORT).show();
                        images.remove(currentIndex);
                        if (images.isEmpty()) {
                            finish();
                        } else {
                            if (currentIndex >= images.size()) currentIndex = images.size() - 1;
                            loadImage();
                        }
                    } else {
                        Toast.makeText(this, "Delete failed", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showInfo() {
        File f = currentFile();
        String msg = "Name: " + f.getName()
                + "\nSize: " + FileUtils.formatSize(f.length())
                + "\nModified: " + FileUtils.formatDate(f.lastModified())
                + "\nPath: " + f.getAbsolutePath();
        new AlertDialog.Builder(this)
                .setTitle("Image Details")
                .setMessage(msg)
                .setPositiveButton("OK", null)
                .show();
    }

    private void speak(String msg) {
        if (imageRoot != null) imageRoot.announceForAccessibility(msg);
    }
}

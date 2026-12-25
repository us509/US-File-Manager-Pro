package com.usman.usfilemanagerpro;

import android.app.WallpaperManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
    private int imgWidth = 0;
    private int imgHeight = 0;
    private boolean slideshowRunning = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable slideshowRunnable = new Runnable() {
        @Override
        public void run() {
            if (!slideshowRunning || images.isEmpty()) return;
            currentIndex = (currentIndex + 1) % images.size();
            loadImage(false);
            handler.postDelayed(this, 3000L);
        }
    };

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
        ImageButton btnMore = findViewById(R.id.btnImgMore);
        ivPreview = findViewById(R.id.ivPreview);

        Button btnPrev = findViewById(R.id.btnImgPrev);
        Button btnRotate = findViewById(R.id.btnImgRotate);
        Button btnEdit = findViewById(R.id.btnImgEdit);
        Button btnShare = findViewById(R.id.btnImgShare);
        Button btnDelete = findViewById(R.id.btnImgDelete);
        Button btnNext = findViewById(R.id.btnImgNext);

        btnBack.setOnClickListener(v -> finish());
        btnMore.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("ImageViewer > More");
            showImageMoreMenu();
        });
        btnPrev.setOnClickListener(v -> {
            stopSlideshow();
            if (currentIndex > 0) {
                currentIndex--;
                loadImage(true);
            } else {
                speak("First image");
            }
        });
        btnNext.setOnClickListener(v -> {
            stopSlideshow();
            if (currentIndex < images.size() - 1) {
                currentIndex++;
                loadImage(true);
            } else {
                speak("Last image");
            }
        });
        btnRotate.setOnClickListener(v -> rotateImage());
        btnEdit.setOnClickListener(v -> editExternal());
        btnShare.setOnClickListener(v -> shareCurrent());
        btnDelete.setOnClickListener(v -> confirmDelete());

        loadImage(true);
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopSlideshow();
    }

    private File currentFile() {
        return new File(images.get(currentIndex));
    }

    private void loadImage(boolean announce) {
        currentRotation = 0f;
        ivPreview.setRotation(0f);
        File f = currentFile();
        tvImgTitle.setText(f.getName());

        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
            imgWidth = bounds.outWidth;
            imgHeight = bounds.outHeight;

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
            if (announce) {
                speak(f.getName() + ", image " + (currentIndex + 1) + " of " + images.size());
            }
        } catch (Exception e) {
            DiagnosticLogger.logError("ImageViewer", f.getName() + " -> " + e.getMessage());
            Toast.makeText(this, "Could not load image", Toast.LENGTH_SHORT).show();
        }
    }

    private void showImageMoreMenu() {
        String[] opts = {
                slideshowRunning ? "Stop slideshow" : "Start slideshow (3 seconds)",
                "Set as wallpaper",
                "Rotate 90 degrees",
                "Edit",
                "Share",
                "Delete",
                "Image details"
        };
        new AlertDialog.Builder(this)
                .setTitle("Image options")
                .setItems(opts, (d, which) -> {
                    switch (which) {
                        case 0:
                            if (slideshowRunning) {
                                stopSlideshow();
                                toastAndSpeak("Slideshow stopped");
                            } else {
                                startSlideshow();
                            }
                            break;
                        case 1:
                            showSetWallpaperDialog();
                            break;
                        case 2:
                            rotateImage();
                            break;
                        case 3:
                            editExternal();
                            break;
                        case 4:
                            shareCurrent();
                            break;
                        case 5:
                            confirmDelete();
                            break;
                        case 6:
                            showInfo();
                            break;
                    }
                })
                .show();
    }

    private void startSlideshow() {
        if (images.size() <= 1) {
            toastAndSpeak("Add more images in this folder to run slideshow");
            return;
        }
        slideshowRunning = true;
        handler.removeCallbacks(slideshowRunnable);
        handler.postDelayed(slideshowRunnable, 3000L);
        DiagnosticLogger.logOk("ImageViewer", "Slideshow started");
        toastAndSpeak("Slideshow started");
    }

    private void stopSlideshow() {
        slideshowRunning = false;
        handler.removeCallbacks(slideshowRunnable);
    }

    private void showSetWallpaperDialog() {
        stopSlideshow();
        String[] targets = {"Home screen", "Lock screen", "Home & Lock screen"};
        new AlertDialog.Builder(this)
                .setTitle("Set as wallpaper")
                .setItems(targets, (d, which) -> applyWallpaper(which))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void applyWallpaper(int mode) {
        final File f = currentFile();
        toastAndSpeak("Setting wallpaper...");
        new Thread(() -> {
            try {
                Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
                if (bmp == null) throw new Exception("Cannot decode image");
                WallpaperManager wm = WallpaperManager.getInstance(getApplicationContext());
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    int flag = WallpaperManager.FLAG_SYSTEM;
                    if (mode == 1) flag = WallpaperManager.FLAG_LOCK;
                    else if (mode == 2) flag = WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK;
                    wm.setBitmap(bmp, null, true, flag);
                } else {
                    wm.setBitmap(bmp);
                }
                bmp.recycle();
                DiagnosticLogger.logOk("ImageViewer", "Wallpaper applied: " + f.getName());
                runOnUiThread(() -> toastAndSpeak("Wallpaper updated successfully"));
            } catch (Exception e) {
                DiagnosticLogger.logError("ImageViewer Wallpaper", e.getMessage());
                runOnUiThread(() -> toastAndSpeak("Failed to set wallpaper: " + e.getMessage()));
            }
        }).start();
    }

    private void rotateImage() {
        currentRotation = (currentRotation + 90f) % 360f;
        ivPreview.setRotation(currentRotation);
        DiagnosticLogger.logBtn("ImageViewer > Rotate");
        speak("Rotated " + (int) currentRotation + " degrees");
    }

    private void editExternal() {
        stopSlideshow();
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
        stopSlideshow();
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
        stopSlideshow();
        File f = currentFile();
        if (LockManager.isProtected(this, f)) {
            toastAndSpeak("This image is locked. Unlock it first before deleting.");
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
                        toastAndSpeak(inVault ? "Deleted from Safe folder" : "Moved to Recycle bin");
                        images.remove(currentIndex);
                        if (images.isEmpty()) {
                            finish();
                        } else {
                            if (currentIndex >= images.size()) currentIndex = images.size() - 1;
                            loadImage(true);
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
        String res = (imgWidth > 0 && imgHeight > 0) ? (imgWidth + " x " + imgHeight) : "Unknown";
        String msg = "Name: " + f.getName()
                + "\nResolution: " + res
                + "\nSize: " + FileUtils.formatSize(f.length())
                + "\nModified: " + FileUtils.formatDate(f.lastModified())
                + "\nPath: " + f.getAbsolutePath();
        new AlertDialog.Builder(this)
                .setTitle("Image Details")
                .setMessage(msg)
                .setPositiveButton("OK", null)
                .show();
    }

    private void toastAndSpeak(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        speak(msg);
    }

    private void speak(String msg) {
        if (imageRoot != null) imageRoot.announceForAccessibility(msg);
    }
}

package com.usman.usfilemanager;

import android.annotation.SuppressLint;
import android.app.WallpaperManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.InstallSourceInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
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

import static com.usman.usfilemanager.FileCore.*;

public class MediaViewers {

    private static RelativeLayout buildSimpleHeader(Context ctx, String title, View.OnClickListener onBack,
                                                    TextView[] outTitle, Button[] outAction1, String sym1, String desc1,
                                                    Button[] outAction2, String sym2, String desc2) {
        int dp56 = UiStyle.dp(ctx, 56);
        int dp48 = UiStyle.dp(ctx, 48);
        int dp6 = UiStyle.dp(ctx, 6);

        RelativeLayout header = new RelativeLayout(ctx);
        header.setBackgroundColor(UiStyle.bgHeader(ctx));
        header.setElevation(UiStyle.dp(ctx, 2));
        header.setPadding(dp6, 0, dp6, 0);
        header.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp56));

        Button btnBack = UiStyle.makeHeaderActionButton(ctx, "←", "Navigate up");
        btnBack.setId(View.generateViewId());
        RelativeLayout.LayoutParams backLp = new RelativeLayout.LayoutParams(dp48, dp48);
        backLp.addRule(RelativeLayout.ALIGN_PARENT_START);
        backLp.addRule(RelativeLayout.CENTER_VERTICAL);
        header.addView(btnBack, backLp);
        btnBack.setOnClickListener(onBack);

        int rightAnchorId = 0;
        if (sym2 != null && outAction2 != null) {
            Button b2 = UiStyle.makeHeaderActionButton(ctx, sym2, desc2);
            b2.setId(View.generateViewId());
            RelativeLayout.LayoutParams lp2 = new RelativeLayout.LayoutParams(dp48, dp48);
            lp2.addRule(RelativeLayout.ALIGN_PARENT_END);
            lp2.addRule(RelativeLayout.CENTER_VERTICAL);
            header.addView(b2, lp2);
            outAction2[0] = b2;
            rightAnchorId = b2.getId();
        }
        if (sym1 != null && outAction1 != null) {
            Button b1 = UiStyle.makeHeaderActionButton(ctx, sym1, desc1);
            b1.setId(View.generateViewId());
            RelativeLayout.LayoutParams lp1 = new RelativeLayout.LayoutParams(dp48, dp48);
            lp1.addRule(RelativeLayout.CENTER_VERTICAL);
            if (rightAnchorId != 0) lp1.addRule(RelativeLayout.START_OF, rightAnchorId);
            else lp1.addRule(RelativeLayout.ALIGN_PARENT_END);
            header.addView(b1, lp1);
            outAction1[0] = b1;
            rightAnchorId = b1.getId();
        }

        TextView tvTitle = new TextView(ctx);
        tvTitle.setText(title);
        tvTitle.setTextColor(UiStyle.textPrimary(ctx));
        tvTitle.setTextSize(16.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setSingleLine(true);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        tvTitle.setGravity(Gravity.CENTER_VERTICAL);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tvTitle.setAccessibilityHeading(true);

        RelativeLayout.LayoutParams titleLp = new RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.WRAP_CONTENT);
        titleLp.addRule(RelativeLayout.CENTER_VERTICAL);
        titleLp.addRule(RelativeLayout.END_OF, btnBack.getId());
        if (rightAnchorId != 0) titleLp.addRule(RelativeLayout.START_OF, rightAnchorId);
        titleLp.setMarginStart(UiStyle.dp(ctx, 6));
        titleLp.setMarginEnd(UiStyle.dp(ctx, 6));
        header.addView(tvTitle, titleLp);
        if (outTitle != null) outTitle[0] = tvTitle;

        return header;
    }

    // =========================================================================
    // 1. AUDIO & VIDEO PLAYER (Fixed Bottom Prev/Next + Swipe Down=Forward, Swipe Up=Back)
    // =========================================================================
    public static class MediaPlayerActivity extends AppCompatActivity implements SurfaceHolder.Callback {

        public static final String EXTRA_PLAYLIST = "playlist_paths";
        public static final String EXTRA_INDEX = "current_index";
        public static final String EXTRA_IS_VIDEO = "is_video";

        private static final int SEEK_MAX = 1000;

        private LinearLayout mediaRoot;
        private TextView tvMediaTitle;
        private FrameLayout mediaStage;
        private SurfaceView videoSurfaceView;
        private LinearLayout audioInfoCard;
        private TextView tvCenterStateBadge, tvAudioFileName, tvAudioFileMeta, tvPlayerModeStatus;
        private TextView tvElapsedTime, tvTimeSummary, tvTotalTime;
        private SeekBar mediaSeekBar;
        private Button btnPrev, btnNext;

        private ArrayList<String> playlist = new ArrayList<>();
        private int currentIndex = 0;
        private boolean isVideo = false;
        private boolean surfaceReady = false;
        private boolean isPrepared = false;
        private boolean userTracking = false;
        private boolean programmaticSeekUpdate = false;
        private boolean videoFullScreenFit = false;
        private long seekGuardUntilMs = 0L;

        private final float[] speeds = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
        private int speedIndex = 2;
        private int repeatMode = 0;
        private int eqPreset = 0;
        private int sleepTimerMinutes = 0;
        private long sleepTimerEndMs = 0L;

        private MediaPlayer mediaPlayer;
        private BassBoost bassBoost;
        private Equalizer equalizer;
        private LoudnessEnhancer loudnessEnhancer;
        private final Handler handler = new Handler(Looper.getMainLooper());

        private final Runnable sleepTimerRunnable = () -> {
            sleepTimerMinutes = 0;
            sleepTimerEndMs = 0L;
            if (mediaPlayer != null && isPrepared && mediaPlayer.isPlaying()) {
                mediaPlayer.pause();
                updatePlayStateUi();
                DiagnosticLogger.logOk("MediaPlayer", "Sleep timer triggered");
                toastAndSpeak("Sleep timer ended. Playback paused.");
            }
            updateModeStatusText();
        };

        private final Runnable progressUpdater = new Runnable() {
            @Override
            public void run() {
                if (mediaPlayer != null && isPrepared) {
                    try {
                        int pos = mediaPlayer.getCurrentPosition();
                        int dur = Math.max(1, mediaPlayer.getDuration());
                        if (!userTracking) {
                            int scaled = (int) Math.min(SEEK_MAX, Math.round((pos * (double) SEEK_MAX) / dur));
                            programmaticSeekUpdate = true;
                            mediaSeekBar.setProgress(scaled);
                            programmaticSeekUpdate = false;
                        }
                        updateTimeTexts(pos, dur, false);
                    } catch (Exception ignored) {}
                }
                handler.postDelayed(this, 700);
            }
        };

        public static int calculateDurationStepMs(int durationMs) {
            long min = 60L * 1000L;
            if (durationMs < 5L * min) return 20 * 1000;
            if (durationMs < 10L * min) return 30 * 1000;
            if (durationMs < 15L * min) return 60 * 1000;
            if (durationMs < 30L * min) return 2 * 60 * 1000;
            return 3 * 60 * 1000;
        }

        private String formatStepLabel(int stepMs) {
            if (stepMs < 60000) return (stepMs / 1000) + " seconds";
            int mins = stepMs / 60000;
            return mins + (mins == 1 ? " minute" : " minutes");
        }

        @Override
        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            UiStyle.applyWindowChrome(this);

            playlist = getIntent().getStringArrayListExtra(EXTRA_PLAYLIST);
            if (playlist == null || playlist.isEmpty()) { finish(); return; }
            currentIndex = Math.max(0, Math.min(getIntent().getIntExtra(EXTRA_INDEX, 0), playlist.size() - 1));
            isVideo = getIntent().getBooleanExtra(EXTRA_IS_VIDEO, false);

            repeatMode = AppPrefs.getMediaRepeatMode(this);
            eqPreset = AppPrefs.getMediaEqPreset(this);

            buildUi();
            setupControls();
            updateModeStatusText();

            if (!isVideo) loadCurrentTrack();
        }

        private void buildUi() {
            mediaRoot = new LinearLayout(this);
            mediaRoot.setOrientation(LinearLayout.VERTICAL);
            mediaRoot.setBackgroundColor(UiStyle.bgScreen(this));
            setContentView(mediaRoot);

            ViewCompat.setOnApplyWindowInsetsListener(mediaRoot, (v, insets) -> {
                Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
                return WindowInsetsCompat.CONSUMED;
            });

            TextView[] titleHolder = new TextView[1];
            Button[] moreHolder = new Button[1];
            mediaRoot.addView(buildSimpleHeader(
                    this, "Media Player",
                    v -> { DiagnosticLogger.logBtn("MediaPlayer > Back"); finish(); },
                    titleHolder, null, null, null,
                    moreHolder, "⋮", "Player options, repeat, equalizer, speed and timer"));
            tvMediaTitle = titleHolder[0];
            moreHolder[0].setOnClickListener(v -> {
                DiagnosticLogger.logBtn("MediaPlayer > More");
                showPlayerMoreMenu();
            });

            // Center Stage: Double-tap Play/Pause, Swipe Down = Forward, Swipe Up = Backward
            mediaStage = new FrameLayout(this);
            mediaStage.setBackgroundColor(Color.BLACK);
            mediaStage.setClickable(true);
            mediaStage.setFocusable(true);
            mediaStage.setContentDescription("Player area. Double tap to play or pause. Swipe down to go forward, swipe up to go backward.");
            mediaRoot.addView(mediaStage, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

            videoSurfaceView = new SurfaceView(this);
            videoSurfaceView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            FrameLayout.LayoutParams surfLp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER);
            mediaStage.addView(videoSurfaceView, surfLp);

            audioInfoCard = new LinearLayout(this);
            audioInfoCard.setOrientation(LinearLayout.VERTICAL);
            audioInfoCard.setGravity(Gravity.CENTER);
            audioInfoCard.setBackgroundColor(UiStyle.bgScreen(this));
            audioInfoCard.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            int p24 = UiStyle.dp(this, 24);
            audioInfoCard.setPadding(p24, p24, p24, p24);
            mediaStage.addView(audioInfoCard, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

            tvCenterStateBadge = new TextView(this);
            tvCenterStateBadge.setText("PLAYING");
            tvCenterStateBadge.setTextColor(Color.WHITE);
            tvCenterStateBadge.setTextSize(15f);
            tvCenterStateBadge.setTypeface(null, Typeface.BOLD);
            tvCenterStateBadge.setGravity(Gravity.CENTER);
            tvCenterStateBadge.setBackground(UiStyle.circleBadge(UiStyle.badgeAudio(this)));
            audioInfoCard.addView(tvCenterStateBadge, new LinearLayout.LayoutParams(UiStyle.dp(this, 114), UiStyle.dp(this, 114)));

            tvAudioFileName = new TextView(this);
            tvAudioFileName.setTextColor(UiStyle.textPrimary(this));
            tvAudioFileName.setTextSize(18f);
            tvAudioFileName.setTypeface(null, Typeface.BOLD);
            tvAudioFileName.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams fnLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            fnLp.topMargin = UiStyle.dp(this, 18);
            audioInfoCard.addView(tvAudioFileName, fnLp);

            tvAudioFileMeta = new TextView(this);
            tvAudioFileMeta.setTextColor(UiStyle.textSecondary(this));
            tvAudioFileMeta.setTextSize(13f);
            tvAudioFileMeta.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams fmLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            fmLp.topMargin = UiStyle.dp(this, 6);
            audioInfoCard.addView(tvAudioFileMeta, fmLp);

            tvPlayerModeStatus = new TextView(this);
            tvPlayerModeStatus.setTextColor(UiStyle.accentPrimary(this));
            tvPlayerModeStatus.setTextSize(12f);
            tvPlayerModeStatus.setTypeface(null, Typeface.BOLD);
            tvPlayerModeStatus.setBackground(UiStyle.cardBg(this));
            tvPlayerModeStatus.setPadding(UiStyle.dp(this, 12), UiStyle.dp(this, 6), UiStyle.dp(this, 12), UiStyle.dp(this, 6));
            LinearLayout.LayoutParams msLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            msLp.topMargin = UiStyle.dp(this, 12);
            audioInfoCard.addView(tvPlayerModeStatus, msLp);

            if (isVideo) {
                videoSurfaceView.setVisibility(View.VISIBLE);
                audioInfoCard.setVisibility(View.GONE);
                videoSurfaceView.getHolder().addCallback(this);
            } else {
                videoSurfaceView.setVisibility(View.GONE);
                audioInfoCard.setVisibility(View.VISIBLE);
            }

            // Seek Panel
            LinearLayout seekPanel = new LinearLayout(this);
            seekPanel.setOrientation(LinearLayout.VERTICAL);
            seekPanel.setBackgroundColor(UiStyle.bgBottomBar(this));
            seekPanel.setPadding(UiStyle.dp(this, 14), UiStyle.dp(this, 10), UiStyle.dp(this, 14), UiStyle.dp(this, 6));
            mediaRoot.addView(seekPanel, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

            LinearLayout timeRow = new LinearLayout(this);
            timeRow.setOrientation(LinearLayout.HORIZONTAL);
            seekPanel.addView(timeRow, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

            tvElapsedTime = new TextView(this);
            tvElapsedTime.setText("00:00");
            tvElapsedTime.setTextColor(UiStyle.textPrimary(this));
            tvElapsedTime.setTextSize(13f);
            tvElapsedTime.setTypeface(null, Typeface.BOLD);
            tvElapsedTime.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            timeRow.addView(tvElapsedTime);

            tvTimeSummary = new TextView(this);
            tvTimeSummary.setText("00:00 / 00:00");
            tvTimeSummary.setTextColor(UiStyle.textSecondary(this));
            tvTimeSummary.setTextSize(13f);
            tvTimeSummary.setTypeface(null, Typeface.BOLD);
            tvTimeSummary.setGravity(Gravity.CENTER);
            timeRow.addView(tvTimeSummary, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            tvTotalTime = new TextView(this);
            tvTotalTime.setText("00:00");
            tvTotalTime.setTextColor(UiStyle.textPrimary(this));
            tvTotalTime.setTextSize(13f);
            tvTotalTime.setTypeface(null, Typeface.BOLD);
            tvTotalTime.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            timeRow.addView(tvTotalTime);

            mediaSeekBar = new SeekBar(this);
            mediaSeekBar.setMax(SEEK_MAX);
            mediaSeekBar.setProgress(0);
            mediaSeekBar.setContentDescription("Playback progress. Swipe down to go forward, swipe up to go backward.");
            seekPanel.addView(mediaSeekBar, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, UiStyle.dp(this, 50)));

            mediaRoot.addView(UiStyle.makeDivider(this));

            // Fixed Bottom Row: Left (above Recent) = Previous | Right (above Back) = Next
            LinearLayout bottomRow = new LinearLayout(this);
            bottomRow.setOrientation(LinearLayout.HORIZONTAL);
            bottomRow.setBackgroundColor(UiStyle.bgBottomBar(this));
            bottomRow.setElevation(UiStyle.dp(this, 6));
            int p10 = UiStyle.dp(this, 10);
            bottomRow.setPadding(p10, p10, p10, p10);
            mediaRoot.addView(bottomRow, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

            btnPrev = UiStyle.makeBottomBtn(this, "Previous", "Previous track", false, false);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, UiStyle.dp(this, 54), 1f);
            pLp.setMarginEnd(UiStyle.dp(this, 10));
            bottomRow.addView(btnPrev, pLp);

            btnNext = UiStyle.makeBottomBtn(this, "Next", "Next track", true, false);
            bottomRow.addView(btnNext, new LinearLayout.LayoutParams(0, UiStyle.dp(this, 54), 1f));
        }

        private boolean isTouchExplorationActive() {
            try {
                AccessibilityManager am = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
                return am != null && am.isEnabled() && am.isTouchExplorationEnabled();
            } catch (Exception e) {
                return false;
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        private void setupControls() {
            btnPrev.setOnClickListener(v -> playPrevious());
            btnNext.setOnClickListener(v -> playNext());

            // Center Double Tap = Play/Pause
            mediaStage.setOnClickListener(v -> {
                if (isTouchExplorationActive()) togglePlayPause();
            });

            // Direct Touch 1-Finger Vertical Swipe:
            //   Swipe Down (dy > 0, upar se neeche) = Forward (Aage)
            //   Swipe Up   (dy < 0, neeche se upar)  = Backward (Peeche)
            final GestureDetector stageGesture = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(@NonNull MotionEvent e) { return true; }
                @Override public boolean onDoubleTap(@NonNull MotionEvent e) { togglePlayPause(); return true; }
                @Override
                public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2, float vx, float vy) {
                    if (e1 == null) return false;
                    float dy = e2.getY() - e1.getY();
                    float dx = e2.getX() - e1.getX();
                    if (Math.abs(dy) > 85 && Math.abs(dy) > Math.abs(dx)) {
                        stepSeek(dy > 0); // Down = Forward, Up = Backward
                        return true;
                    }
                    return false;
                }
            });

            mediaStage.setOnTouchListener((v, event) -> {
                if (isTouchExplorationActive()) return false;
                return stageGesture.onTouchEvent(event);
            });

            mediaSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser && !programmaticSeekUpdate && mediaPlayer != null && isPrepared) {
                        int dur = Math.max(1, mediaPlayer.getDuration());
                        int targetMs = (int) Math.round((progress / (double) SEEK_MAX) * dur);
                        targetMs = Math.min(targetMs, Math.max(0, dur - 1000));
                        seekGuardUntilMs = System.currentTimeMillis() + 1200L;
                        mediaPlayer.seekTo(targetMs);
                        updateTimeTexts(targetMs, dur, false);
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) { userTracking = true; }
                @Override public void onStopTrackingTouch(SeekBar seekBar) { userTracking = false; }
            });

            // Accessibility Delegates for TalkBack & Jieshuo:
            // On SeekBar/Stage: Swipe Down (SCROLL_BACKWARD) -> Forward (Aage), Swipe Up (SCROLL_FORWARD) -> Backward (Peeche)!
            // Strictly seeks CURRENT audio/video — NEVER skips track!
            ViewCompat.setAccessibilityDelegate(mediaSeekBar, createStepSeekDelegate(true));
            ViewCompat.setAccessibilityDelegate(mediaStage, createStepSeekDelegate(false));
        }

        private AccessibilityDelegateCompat createStepSeekDelegate(final boolean isSeekBar) {
            return new AccessibilityDelegateCompat() {
                @Override
                public void onInitializeAccessibilityNodeInfo(@NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.addAction(AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD);
                    info.addAction(AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD);
                    if (isSeekBar) {
                        info.setClassName(SeekBar.class.getName());
                        info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SET_PROGRESS);
                        if (mediaPlayer != null && isPrepared) {
                            int pos = mediaPlayer.getCurrentPosition();
                            int dur = Math.max(1, mediaPlayer.getDuration());
                            int scaled = (int) Math.min(SEEK_MAX, Math.round((pos * (double) SEEK_MAX) / dur));
                            info.setRangeInfo(AccessibilityNodeInfoCompat.RangeInfoCompat.obtain(
                                    AccessibilityNodeInfoCompat.RangeInfoCompat.RANGE_TYPE_INT, 0, SEEK_MAX, scaled));
                            int stepMs = calculateDurationStepMs(dur);
                            info.setContentDescription("Playback progress, "
                                    + FileUtils.formatSpokenDuration(pos) + " of "
                                    + FileUtils.formatSpokenDuration(dur)
                                    + ", swipe down forward or swipe up backward by " + formatStepLabel(stepMs));
                        }
                    }
                }

                @Override
                public boolean performAccessibilityAction(@NonNull View host, int action, Bundle args) {
                    if (mediaPlayer != null && isPrepared) {
                        if (action == AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD) {
                            // Swipe Down (Upar se Neeche) -> Forward (Aage)
                            stepSeek(true);
                            return true;
                        } else if (action == AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD) {
                            // Swipe Up (Neeche se Upar) -> Backward (Peeche)
                            stepSeek(false);
                            return true;
                        } else if (isSeekBar && action == AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SET_PROGRESS.getId()) {
                            float requested = (args != null)
                                    ? args.getFloat(AccessibilityNodeInfoCompat.ACTION_ARGUMENT_PROGRESS_VALUE, -1f) : -1f;
                            int curProgress = mediaSeekBar.getProgress();
                            if (requested >= 0f) {
                                // Android SeekBar Swipe Up increases progress, Swipe Down decreases progress
                                if (requested < curProgress) {
                                    stepSeek(true);  // Swipe Down -> Forward (Aage)
                                    return true;
                                } else if (requested > curProgress) {
                                    stepSeek(false); // Swipe Up -> Backward (Peeche)
                                    return true;
                                }
                            }
                        }
                    }
                    return super.performAccessibilityAction(host, action, args);
                }
            };
        }

        private void stepSeek(boolean forward) {
            if (mediaPlayer == null || !isPrepared) return;
            int dur = Math.max(1, mediaPlayer.getDuration());
            int cur = mediaPlayer.getCurrentPosition();
            int stepMs = calculateDurationStepMs(dur);
            // Clamp 1.5s before end so seeking NEVER triggers OnCompletion / next track!
            int safeMax = Math.max(0, dur - 1500);
            int target = forward ? Math.min(safeMax, cur + stepMs) : Math.max(0, cur - stepMs);
            seekGuardUntilMs = System.currentTimeMillis() + 1500L;
            mediaPlayer.seekTo(target);

            int scaled = (int) Math.min(SEEK_MAX, Math.round((target * (double) SEEK_MAX) / dur));
            programmaticSeekUpdate = true;
            mediaSeekBar.setProgress(scaled);
            programmaticSeekUpdate = false;

            updateTimeTexts(target, dur, true);
            DiagnosticLogger.logBtn("MediaPlayer > Seek " + (forward ? "+" : "-") + formatStepLabel(stepMs));
            speak((forward ? "Forward " : "Backward ") + formatStepLabel(stepMs) + ", "
                    + FileUtils.formatSpokenDuration(target) + " of " + FileUtils.formatSpokenDuration(dur));
        }

        private void showPlayerMoreMenu() {
            String repeatLabel = repeatModeLabel(repeatMode);
            String eqLabel = eqPresetLabel(eqPreset);
            String speedLabel = speeds[speedIndex] + "x";

            if (isVideo) {
                String[] opts = {
                        "Repeat mode: " + repeatLabel,
                        "Sound / Equalizer: " + eqLabel,
                        "Playback speed: " + speedLabel,
                        "Rotate screen (Portrait / Landscape)",
                        "Video view: " + (videoFullScreenFit ? "Full Screen" : "Normal Fit"),
                        "Share",
                        "Details"
                };
                new AlertDialog.Builder(this)
                        .setTitle("Video options")
                        .setItems(opts, (d, which) -> {
                            switch (which) {
                                case 0: showRepeatModeDialog(); break;
                                case 1: showEqualizerDialog(); break;
                                case 2: showSpeedDialog(); break;
                                case 3: toggleScreenOrientation(); break;
                                case 4:
                                    videoFullScreenFit = !videoFullScreenFit;
                                    adjustVideoAspectRatio();
                                    toastAndSpeak(videoFullScreenFit ? "Full screen fit" : "Normal aspect fit");
                                    break;
                                case 5: shareCurrentMedia(); break;
                                case 6: showCurrentMediaDetails(); break;
                            }
                        }).show();
            } else {
                boolean bgOn = AppPrefs.isAudioBackgroundPlay(this);
                String sleepLabel = (sleepTimerMinutes > 0) ? (sleepTimerMinutes + " min") : "Off";
                String[] opts = {
                        "Repeat mode: " + repeatLabel,
                        "Sound / Equalizer: " + eqLabel,
                        "Playback speed: " + speedLabel,
                        "Background play: " + (bgOn ? "ON" : "OFF"),
                        "Sleep timer: " + sleepLabel,
                        "Share",
                        "Details"
                };
                new AlertDialog.Builder(this)
                        .setTitle("Audio options")
                        .setItems(opts, (d, which) -> {
                            switch (which) {
                                case 0: showRepeatModeDialog(); break;
                                case 1: showEqualizerDialog(); break;
                                case 2: showSpeedDialog(); break;
                                case 3:
                                    boolean nextBg = !AppPrefs.isAudioBackgroundPlay(this);
                                    AppPrefs.setAudioBackgroundPlay(this, nextBg);
                                    toastAndSpeak("Background play " + (nextBg ? "on" : "off"));
                                    break;
                                case 4: showSleepTimerDialog(); break;
                                case 5: shareCurrentMedia(); break;
                                case 6: showCurrentMediaDetails(); break;
                            }
                        }).show();
            }
        }

        private String repeatModeLabel(int mode) { return mode == 1 ? "Repeat One" : (mode == 2 ? "Repeat All" : "Off"); }

        private String eqPresetLabel(int preset) {
            switch (preset) {
                case 1: return "Bass Boost / DJ";
                case 2: return "Clear Voice";
                case 3: return "Loudness";
                default: return "Normal";
            }
        }

        private void showRepeatModeDialog() {
            String[] labels = {"Off", "Repeat One (Loop current file)", "Repeat All (Loop playlist)"};
            new AlertDialog.Builder(this)
                    .setTitle("Repeat mode")
                    .setSingleChoiceItems(labels, repeatMode, (d, which) -> {
                        repeatMode = which;
                        AppPrefs.setMediaRepeatMode(this, repeatMode);
                        updateModeStatusText();
                        d.dismiss();
                        toastAndSpeak("Repeat mode: " + repeatModeLabel(repeatMode));
                    }).show();
        }

        private void showEqualizerDialog() {
            String[] labels = {"Normal", "Bass Boost / DJ", "Clear Voice (Speeches & Stories)", "Loudness Boost"};
            new AlertDialog.Builder(this)
                    .setTitle("Sound / Equalizer")
                    .setSingleChoiceItems(labels, eqPreset, (d, which) -> {
                        eqPreset = which;
                        AppPrefs.setMediaEqPreset(this, eqPreset);
                        applyAudioEffects();
                        updateModeStatusText();
                        d.dismiss();
                        toastAndSpeak("Sound mode: " + eqPresetLabel(eqPreset));
                    }).show();
        }

        private void showSpeedDialog() {
            String[] labels = {"0.5x", "0.75x", "1.0x (Normal)", "1.25x", "1.5x", "2.0x"};
            new AlertDialog.Builder(this)
                    .setTitle("Playback speed")
                    .setSingleChoiceItems(labels, speedIndex, (d, which) -> {
                        speedIndex = which;
                        applyPlaybackSpeed();
                        updateModeStatusText();
                        d.dismiss();
                        toastAndSpeak("Playback speed " + speeds[speedIndex] + "x");
                    }).show();
        }

        private void showSleepTimerDialog() {
            final String[] labels = {"Off", "10 minutes", "15 minutes", "30 minutes", "60 minutes"};
            final int[] mins = {0, 10, 15, 30, 60};
            new AlertDialog.Builder(this)
                    .setTitle("Sleep timer")
                    .setItems(labels, (d, which) -> {
                        handler.removeCallbacks(sleepTimerRunnable);
                        sleepTimerMinutes = mins[which];
                        if (sleepTimerMinutes > 0) {
                            long delayMs = sleepTimerMinutes * 60L * 1000L;
                            sleepTimerEndMs = System.currentTimeMillis() + delayMs;
                            handler.postDelayed(sleepTimerRunnable, delayMs);
                            toastAndSpeak("Sleep timer set for " + sleepTimerMinutes + " minutes");
                        } else {
                            sleepTimerEndMs = 0L;
                            toastAndSpeak("Sleep timer turned off");
                        }
                        updateModeStatusText();
                    }).show();
        }

        private void toggleScreenOrientation() {
            int cur = getResources().getConfiguration().orientation;
            if (cur == Configuration.ORIENTATION_LANDSCAPE) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                speak("Portrait mode");
            } else {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
                speak("Landscape mode");
            }
        }

        private void shareCurrentMedia() {
            File f = new File(playlist.get(currentIndex));
            if (!f.exists()) return;
            try {
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType(FileUtils.getMimeType(f));
                intent.putExtra(Intent.EXTRA_STREAM, FileUtils.getShareUri(this, f));
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(intent, "Share " + f.getName()));
            } catch (Exception e) { toastAndSpeak("Could not share file"); }
        }

        private void showCurrentMediaDetails() {
            File f = new File(playlist.get(currentIndex));
            int dur = (mediaPlayer != null && isPrepared) ? mediaPlayer.getDuration() : 0;
            String msg = "Name: " + f.getName()
                    + "\nDuration: " + FileUtils.formatDuration(dur)
                    + "\nSwipe Step: " + formatStepLabel(calculateDurationStepMs(dur))
                    + "\nSize: " + FileUtils.formatSize(f.length())
                    + "\nModified: " + FileUtils.formatDate(f.lastModified())
                    + "\nPath: " + f.getAbsolutePath();
            new AlertDialog.Builder(this).setTitle("Media Details").setMessage(msg).setPositiveButton("OK", null).show();
        }

        private void applyAudioEffects() {
            releaseAudioEffects();
            if (mediaPlayer == null || !isPrepared || eqPreset == 0) return;
            int sessionId = mediaPlayer.getAudioSessionId();
            if (sessionId == 0) return;
            try {
                if (eqPreset == 1) {
                    bassBoost = new BassBoost(0, sessionId);
                    if (bassBoost.getStrengthSupported()) bassBoost.setStrength((short) 850);
                    bassBoost.setEnabled(true);
                    equalizer = new Equalizer(0, sessionId);
                    short bands = equalizer.getNumberOfBands();
                    short maxL = equalizer.getBandLevelRange()[1];
                    if (bands >= 5) {
                        equalizer.setBandLevel((short) 0, (short) (maxL * 0.85));
                        equalizer.setBandLevel((short) 1, (short) (maxL * 0.55));
                        equalizer.setBandLevel((short) 2, (short) 0);
                        equalizer.setBandLevel((short) 3, (short) (maxL * 0.35));
                        equalizer.setBandLevel((short) 4, (short) (maxL * 0.65));
                    }
                    equalizer.setEnabled(true);
                } else if (eqPreset == 2) {
                    equalizer = new Equalizer(0, sessionId);
                    short bands = equalizer.getNumberOfBands();
                    short minL = equalizer.getBandLevelRange()[0];
                    short maxL = equalizer.getBandLevelRange()[1];
                    if (bands >= 5) {
                        equalizer.setBandLevel((short) 0, (short) (minL * 0.35));
                        equalizer.setBandLevel((short) 1, (short) (maxL * 0.25));
                        equalizer.setBandLevel((short) 2, (short) (maxL * 0.70));
                        equalizer.setBandLevel((short) 3, (short) (maxL * 0.60));
                        equalizer.setBandLevel((short) 4, (short) (maxL * 0.15));
                    }
                    equalizer.setEnabled(true);
                } else if (eqPreset == 3) {
                    loudnessEnhancer = new LoudnessEnhancer(sessionId);
                    loudnessEnhancer.setTargetGain(700);
                    loudnessEnhancer.setEnabled(true);
                }
            } catch (Exception e) {
                releaseAudioEffects();
            }
        }

        private void releaseAudioEffects() {
            try { if (bassBoost != null) bassBoost.release(); } catch (Exception ignored) {}
            try { if (equalizer != null) equalizer.release(); } catch (Exception ignored) {}
            try { if (loudnessEnhancer != null) loudnessEnhancer.release(); } catch (Exception ignored) {}
            bassBoost = null; equalizer = null; loudnessEnhancer = null;
        }

        private void updateModeStatusText() {
            if (tvPlayerModeStatus == null) return;
            StringBuilder sb = new StringBuilder();
            sb.append(speeds[speedIndex]).append("x");
            if (repeatMode != 0) sb.append(" • ").append(repeatModeLabel(repeatMode));
            if (eqPreset != 0) sb.append(" • ").append(eqPresetLabel(eqPreset));
            if (sleepTimerMinutes > 0 && sleepTimerEndMs > System.currentTimeMillis()) sb.append(" • Timer ").append(sleepTimerMinutes).append("m");
            sb.append(" • Double tap center: Play/Pause");
            tvPlayerModeStatus.setText(sb.toString());
        }

        @Override public void surfaceCreated(@NonNull SurfaceHolder holder) { surfaceReady = true; loadCurrentTrack(); }
        @Override public void surfaceChanged(@NonNull SurfaceHolder holder, int format, int w, int h) { adjustVideoAspectRatio(); }
        @Override public void surfaceDestroyed(@NonNull SurfaceHolder holder) { surfaceReady = false; }

        private void loadCurrentTrack() {
            releasePlayer();
            File file = new File(playlist.get(currentIndex));
            if (!file.exists()) { toastAndSpeak("File not found"); return; }

            tvMediaTitle.setText(file.getName());
            tvMediaTitle.setContentDescription("Now playing: " + file.getName());
            tvAudioFileName.setText(file.getName());
            tvAudioFileMeta.setText("Track " + (currentIndex + 1) + " of " + playlist.size()
                    + " • " + FileUtils.formatSize(file.length()));

            try {
                mediaPlayer = new MediaPlayer();
                mediaPlayer.setDataSource(file.getAbsolutePath());
                if (isVideo && surfaceReady) mediaPlayer.setDisplay(videoSurfaceView.getHolder());
                mediaPlayer.setOnPreparedListener(mp -> {
                    isPrepared = true;
                    int dur = Math.max(1, mp.getDuration());
                    programmaticSeekUpdate = true;
                    mediaSeekBar.setProgress(0);
                    programmaticSeekUpdate = false;
                    updateTimeTexts(0, dur, true);
                    if (isVideo) adjustVideoAspectRatio();
                    applyPlaybackSpeed();
                    applyAudioEffects();
                    mp.start();
                    updatePlayStateUi();
                    updateModeStatusText();
                    handler.removeCallbacks(progressUpdater);
                    handler.post(progressUpdater);
                    DiagnosticLogger.logOk("MediaPlayer", "Playing " + file.getName());
                    speak("Playing " + file.getName());
                });
                mediaPlayer.setOnCompletionListener(mp -> {
                    // Guard against accidental track skip right after swipe seek!
                    if (System.currentTimeMillis() < seekGuardUntilMs) return;
                    if (repeatMode == 1) {
                        mp.seekTo(0);
                        mp.start();
                        updatePlayStateUi();
                    } else if (currentIndex < playlist.size() - 1) {
                        playNext();
                    } else if (repeatMode == 2 && !playlist.isEmpty()) {
                        currentIndex = 0;
                        loadCurrentTrack();
                    } else {
                        updatePlayStateUi();
                        speak("Playback finished");
                    }
                });
                mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                    DiagnosticLogger.logError("MediaPlayer", "Error playing " + file.getName());
                    toastAndSpeak("Cannot play this media format");
                    return true;
                });
                mediaPlayer.prepareAsync();
            } catch (Exception e) {
                DiagnosticLogger.logError("MediaPlayer", e.getMessage());
                toastAndSpeak("Playback error: " + e.getMessage());
            }
        }

        private void adjustVideoAspectRatio() {
            if (!isVideo || mediaPlayer == null || !isPrepared) return;
            int vw = mediaPlayer.getVideoWidth(), vh = mediaPlayer.getVideoHeight();
            int sw = mediaStage.getWidth(), sh = mediaStage.getHeight();
            if (vw <= 0 || vh <= 0 || sw <= 0 || sh <= 0) return;
            ViewGroup.LayoutParams lp = videoSurfaceView.getLayoutParams();
            if (videoFullScreenFit) { lp.width = sw; lp.height = sh; }
            else {
                float vr = (float) vw / vh, sr = (float) sw / sh;
                if (vr > sr) { lp.width = sw; lp.height = (int) (sw / vr); }
                else { lp.height = sh; lp.width = (int) (sh * vr); }
            }
            videoSurfaceView.setLayoutParams(lp);
        }

        private void togglePlayPause() {
            if (mediaPlayer == null || !isPrepared) return;
            if (mediaPlayer.isPlaying()) { mediaPlayer.pause(); speak("Paused"); }
            else { mediaPlayer.start(); speak("Playing"); }
            updatePlayStateUi();
        }

        private void updatePlayStateUi() {
            boolean playing = mediaPlayer != null && isPrepared && mediaPlayer.isPlaying();
            if (tvCenterStateBadge != null) tvCenterStateBadge.setText(playing ? "PLAYING" : "PAUSED");
            mediaStage.setContentDescription((playing ? "Playing. Double tap to pause." : "Paused. Double tap to play.")
                    + " Swipe down forward, swipe up backward.");
        }

        private void playPrevious() {
            DiagnosticLogger.logBtn("MediaPlayer > Previous");
            if (currentIndex > 0) { currentIndex--; loadCurrentTrack(); }
            else if (repeatMode == 2 && playlist.size() > 1) { currentIndex = playlist.size() - 1; loadCurrentTrack(); }
            else if (mediaPlayer != null && isPrepared) { mediaPlayer.seekTo(0); speak("Restarted from beginning"); }
        }

        private void playNext() {
            DiagnosticLogger.logBtn("MediaPlayer > Next");
            if (currentIndex < playlist.size() - 1) { currentIndex++; loadCurrentTrack(); }
            else if (repeatMode == 2 && playlist.size() > 1) { currentIndex = 0; loadCurrentTrack(); }
            else toastAndSpeak("This is the last item");
        }

        private void applyPlaybackSpeed() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && mediaPlayer != null && isPrepared) {
                try {
                    boolean wasPlaying = mediaPlayer.isPlaying();
                    PlaybackParams params = mediaPlayer.getPlaybackParams();
                    params.setSpeed(speeds[speedIndex]);
                    mediaPlayer.setPlaybackParams(params);
                    if (!wasPlaying) mediaPlayer.pause();
                } catch (Exception ignored) {}
            }
        }

        private void updateTimeTexts(int pos, int dur, boolean updateA11y) {
            String e = FileUtils.formatDuration(pos), t = FileUtils.formatDuration(dur);
            tvElapsedTime.setText(e);
            tvTotalTime.setText(t);
            tvTimeSummary.setText(e + " / " + t);
            if (updateA11y) {
                tvTimeSummary.setContentDescription("Played " + FileUtils.formatSpokenDuration(pos)
                        + " of " + FileUtils.formatSpokenDuration(dur));
            }
        }

        private void releasePlayer() {
            handler.removeCallbacks(progressUpdater);
            releaseAudioEffects();
            isPrepared = false;
            if (mediaPlayer != null) {
                try { mediaPlayer.stop(); } catch (Exception ignored) {}
                try { mediaPlayer.release(); } catch (Exception ignored) {}
                mediaPlayer = null;
            }
        }

        @Override
        protected void onPause() {
            super.onPause();
            boolean pauseNeeded = isVideo || !AppPrefs.isAudioBackgroundPlay(this);
            if (pauseNeeded && mediaPlayer != null && isPrepared && mediaPlayer.isPlaying()) {
                mediaPlayer.pause();
                updatePlayStateUi();
            }
        }

        @Override
        protected void onDestroy() {
            super.onDestroy();
            handler.removeCallbacks(sleepTimerRunnable);
            releasePlayer();
        }

        private void toastAndSpeak(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); speak(msg); }
        private void speak(String msg) { if (mediaRoot != null) mediaRoot.announceForAccessibility(msg); }
    }

    // =========================================================================
    // 2. IMAGE VIEWER (Top More: Slideshow + Wallpaper + Rotate/Edit/Share/Delete/Details)
    // =========================================================================
    public static class ImageViewerActivity extends AppCompatActivity {
        public static final String EXTRA_IMAGES = "image_paths";
        public static final String EXTRA_INDEX = "image_index";

        private LinearLayout imageRoot;
        private TextView tvImgTitle;
        private ImageView ivPreview;

        private ArrayList<String> images = new ArrayList<>();
        private int currentIndex = 0;
        private float currentRotation = 0f;
        private int imgWidth = 0, imgHeight = 0;
        private boolean slideshowRunning = false;
        private final Handler handler = new Handler(Looper.getMainLooper());

        private final Runnable slideshowRunnable = new Runnable() {
            @Override public void run() {
                if (!slideshowRunning || images.isEmpty()) return;
                currentIndex = (currentIndex + 1) % images.size();
                loadImage(false);
                handler.postDelayed(this, 3000L);
            }
        };

        @Override
        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            UiStyle.applyWindowChrome(this);

            images = getIntent().getStringArrayListExtra(EXTRA_IMAGES);
            if (images == null || images.isEmpty()) { finish(); return; }
            currentIndex = Math.max(0, Math.min(getIntent().getIntExtra(EXTRA_INDEX, 0), images.size() - 1));

            imageRoot = new LinearLayout(this);
            imageRoot.setOrientation(LinearLayout.VERTICAL);
            imageRoot.setBackgroundColor(Color.BLACK);
            setContentView(imageRoot);

            ViewCompat.setOnApplyWindowInsetsListener(imageRoot, (v, insets) -> {
                Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
                return WindowInsetsCompat.CONSUMED;
            });

            TextView[] titleHolder = new TextView[1];
            Button[] moreHolder = new Button[1];
            imageRoot.addView(buildSimpleHeader(
                    this, "Image", v -> finish(),
                    titleHolder, null, null, null,
                    moreHolder, "⋮", "Image options, slideshow, wallpaper and details"));
            tvImgTitle = titleHolder[0];
            moreHolder[0].setOnClickListener(v -> showImageMoreMenu());

            ivPreview = new ImageView(this);
            ivPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ivPreview.setContentDescription("Image preview");
            imageRoot.addView(ivPreview, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setBackgroundColor(UiStyle.bgBottomBar(this));
            int p8 = UiStyle.dp(this, 8);
            bar.setPadding(p8, p8, p8, p8);
            imageRoot.addView(bar, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

            Button bPrev = UiStyle.makeBottomBtn(this, "Prev", "Previous image", false, false);
            Button bRot = UiStyle.makeBottomBtn(this, "Rotate", "Rotate image", false, false);
            Button bEdit = UiStyle.makeBottomBtn(this, "Edit", "Edit image", false, false);
            Button bShare = UiStyle.makeBottomBtn(this, "Share", "Share image", false, false);
            Button bDel = UiStyle.makeBottomBtn(this, "Delete", "Delete image", false, true);
            Button bNext = UiStyle.makeBottomBtn(this, "Next", "Next image", true, false);
            Button[] btns = {bPrev, bRot, bEdit, bShare, bDel, bNext};
            for (int i = 0; i < btns.length; i++) {
                btns[i].setTextSize(11f);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, UiStyle.dp(this, 50), 1f);
                if (i < btns.length - 1) lp.setMarginEnd(UiStyle.dp(this, 4));
                bar.addView(btns[i], lp);
            }

            bPrev.setOnClickListener(v -> { stopSlideshow(); if (currentIndex > 0) { currentIndex--; loadImage(true); } else speak("First image"); });
            bNext.setOnClickListener(v -> { stopSlideshow(); if (currentIndex < images.size() - 1) { currentIndex++; loadImage(true); } else speak("Last image"); });
            bRot.setOnClickListener(v -> rotateImage());
            bEdit.setOnClickListener(v -> editExternal());
            bShare.setOnClickListener(v -> shareCurrent());
            bDel.setOnClickListener(v -> confirmDelete());

            loadImage(true);
        }

        @Override protected void onPause() { super.onPause(); stopSlideshow(); }
        private File currentFile() { return new File(images.get(currentIndex)); }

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
                int sample = 1;
                while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2;
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                ivPreview.setImageBitmap(BitmapFactory.decodeFile(f.getAbsolutePath(), opts));
                ivPreview.setContentDescription("Image " + (currentIndex + 1) + " of " + images.size() + ", " + f.getName());
                if (announce) speak(f.getName() + ", image " + (currentIndex + 1) + " of " + images.size());
            } catch (Exception e) {
                Toast.makeText(this, "Could not load image", Toast.LENGTH_SHORT).show();
            }
        }

        private void showImageMoreMenu() {
            String[] opts = {
                    slideshowRunning ? "Stop slideshow" : "Start slideshow (3 seconds)",
                    "Set as wallpaper", "Rotate 90 degrees", "Edit", "Share", "Delete", "Image details"
            };
            new AlertDialog.Builder(this).setTitle("Image options").setItems(opts, (d, which) -> {
                switch (which) {
                    case 0:
                        if (slideshowRunning) { stopSlideshow(); toastAndSpeak("Slideshow stopped"); }
                        else if (images.size() <= 1) toastAndSpeak("Add more images to run slideshow");
                        else { slideshowRunning = true; handler.postDelayed(slideshowRunnable, 3000L); toastAndSpeak("Slideshow started"); }
                        break;
                    case 1: showSetWallpaperDialog(); break;
                    case 2: rotateImage(); break;
                    case 3: editExternal(); break;
                    case 4: shareCurrent(); break;
                    case 5: confirmDelete(); break;
                    case 6: showInfo(); break;
                }
            }).show();
        }

        private void stopSlideshow() { slideshowRunning = false; handler.removeCallbacks(slideshowRunnable); }

        private void showSetWallpaperDialog() {
            stopSlideshow();
            new AlertDialog.Builder(this).setTitle("Set as wallpaper")
                    .setItems(new String[]{"Home screen", "Lock screen", "Home & Lock screen"}, (d, which) -> applyWallpaper(which))
                    .setNegativeButton("Cancel", null).show();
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
                        int flag = (mode == 1) ? WallpaperManager.FLAG_LOCK
                                : (mode == 2 ? (WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK) : WallpaperManager.FLAG_SYSTEM);
                        wm.setBitmap(bmp, null, true, flag);
                    } else wm.setBitmap(bmp);
                    bmp.recycle();
                    runOnUiThread(() -> toastAndSpeak("Wallpaper updated successfully"));
                } catch (Exception e) {
                    runOnUiThread(() -> toastAndSpeak("Failed to set wallpaper"));
                }
            }).start();
        }

        private void rotateImage() { currentRotation = (currentRotation + 90f) % 360f; ivPreview.setRotation(currentRotation); speak("Rotated " + (int) currentRotation + " degrees"); }

        private void editExternal() {
            stopSlideshow();
            File f = currentFile();
            try {
                Intent intent = new Intent(Intent.ACTION_EDIT);
                intent.setDataAndType(FileUtils.getShareUri(this, f), FileUtils.getMimeType(f));
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                startActivity(Intent.createChooser(intent, "Edit image"));
            } catch (Exception e) { Toast.makeText(this, "No image editor app found", Toast.LENGTH_SHORT).show(); }
        }

        private void shareCurrent() {
            stopSlideshow();
            File f = currentFile();
            try {
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType(FileUtils.getMimeType(f));
                intent.putExtra(Intent.EXTRA_STREAM, FileUtils.getShareUri(this, f));
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(intent, "Share image"));
            } catch (Exception ignored) {}
        }

        private void confirmDelete() {
            stopSlideshow();
            File f = currentFile();
            if (LockManager.isProtected(this, f)) { toastAndSpeak("This image is locked. Unlock it first."); return; }
            boolean inVault = SafeFolderManager.isInsideVault(this, f);
            new AlertDialog.Builder(this)
                    .setTitle(inVault ? "Delete from Safe folder?" : "Move to Recycle bin?")
                    .setMessage(inVault ? "Permanently delete this image?" : "Move \"" + f.getName() + "\" to Recycle bin?")
                    .setPositiveButton("Delete", (d, w) -> {
                        boolean ok = inVault ? SafeFolderManager.deleteByVaultFile(this, f) : RecycleBinManager.moveToTrash(this, f);
                        if (ok) {
                            toastAndSpeak(inVault ? "Deleted from Safe folder" : "Moved to Recycle bin");
                            images.remove(currentIndex);
                            if (images.isEmpty()) finish();
                            else { if (currentIndex >= images.size()) currentIndex = images.size() - 1; loadImage(true); }
                        }
                    }).setNegativeButton("Cancel", null).show();
        }

        private void showInfo() {
            File f = currentFile();
            String res = (imgWidth > 0 && imgHeight > 0) ? (imgWidth + " x " + imgHeight) : "Unknown";
            new AlertDialog.Builder(this).setTitle("Image Details")
                    .setMessage("Name: " + f.getName() + "\nResolution: " + res + "\nSize: " + FileUtils.formatSize(f.length())
                            + "\nModified: " + FileUtils.formatDate(f.lastModified()) + "\nPath: " + f.getAbsolutePath())
                    .setPositiveButton("OK", null).show();
        }

        private void toastAndSpeak(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); speak(msg); }
        private void speak(String msg) { if (imageRoot != null) imageRoot.announceForAccessibility(msg); }
    }

    // =========================================================================
    // 3. CODE & TEXT EDITOR
    // =========================================================================
    public static class CodeEditorActivity extends AppCompatActivity {
        public static final String EXTRA_FILE_PATH = "editor_file_path";
        private static final long MAX_EDITABLE_BYTES = 2L * 1024L * 1024L;

        private LinearLayout editorRoot;
        private TextView tvEditorStats;
        private EditText etCodeContent;
        private File targetFile;
        private boolean isModified = false, ignoreTextChanges = false;

        @Override
        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            UiStyle.applyWindowChrome(this);

            String path = getIntent().getStringExtra(EXTRA_FILE_PATH);
            if (path == null) { finish(); return; }
            targetFile = new File(path);
            if (!targetFile.exists() || targetFile.isDirectory()) { finish(); return; }

            editorRoot = new LinearLayout(this);
            editorRoot.setOrientation(LinearLayout.VERTICAL);
            editorRoot.setBackgroundColor(UiStyle.bgScreen(this));
            setContentView(editorRoot);

            ViewCompat.setOnApplyWindowInsetsListener(editorRoot, (v, insets) -> {
                Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
                v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
                return WindowInsetsCompat.CONSUMED;
            });

            editorRoot.addView(buildSimpleHeader(
                    this, targetFile.getName(), v -> handleCloseRequest(),
                    null, null, null, null, null, null, null));

            tvEditorStats = new TextView(this);
            tvEditorStats.setTextColor(UiStyle.textSecondary(this));
            tvEditorStats.setTextSize(12f);
            tvEditorStats.setBackgroundColor(UiStyle.bgHeader(this));
            tvEditorStats.setPadding(UiStyle.dp(this, 14), UiStyle.dp(this, 4), UiStyle.dp(this, 14), UiStyle.dp(this, 6));
            editorRoot.addView(tvEditorStats);
            editorRoot.addView(UiStyle.makeDivider(this));

            etCodeContent = new EditText(this);
            etCodeContent.setBackgroundColor(UiStyle.bgCard(this));
            etCodeContent.setTextColor(UiStyle.textPrimary(this));
            etCodeContent.setTextSize(14f);
            etCodeContent.setTypeface(Typeface.MONOSPACE);
            etCodeContent.setGravity(Gravity.TOP | Gravity.START);
            int p12 = UiStyle.dp(this, 12);
            etCodeContent.setPadding(p12, p12, p12, p12);
            editorRoot.addView(etCodeContent, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

            editorRoot.addView(UiStyle.makeDivider(this));

            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setBackgroundColor(UiStyle.bgBottomBar(this));
            int p8 = UiStyle.dp(this, 8);
            bar.setPadding(p8, p8, p8, p8);
            editorRoot.addView(bar, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

            Button bSave = UiStyle.makeBottomBtn(this, "Save", "Save file", true, false);
            Button bCopy = UiStyle.makeBottomBtn(this, "Copy All", "Copy all text", false, false);
            Button bFind = UiStyle.makeBottomBtn(this, "Find", "Find and replace", false, false);
            Button bReload = UiStyle.makeBottomBtn(this, "Reload", "Reload file", false, false);
            Button bClose = UiStyle.makeBottomBtn(this, "Close", "Close editor", false, false);
            Button[] btns = {bSave, bCopy, bFind, bReload, bClose};
            for (int i = 0; i < btns.length; i++) {
                btns[i].setTextSize(11.5f);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, UiStyle.dp(this, 50), 1f);
                if (i < btns.length - 1) lp.setMarginEnd(UiStyle.dp(this, 4));
                bar.addView(btns[i], lp);
            }

            etCodeContent.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                    if (!ignoreTextChanges) { isModified = true; updateStats(); }
                }
                @Override public void afterTextChanged(Editable s) {}
            });

            bSave.setOnClickListener(v -> saveFile());
            bCopy.setOnClickListener(v -> {
                String text = etCodeContent.getText().toString();
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText(targetFile.getName(), text));
                    toastAndSpeak("All text copied (" + text.length() + " chars)");
                }
            });
            bFind.setOnClickListener(v -> showFindReplaceDialog());
            bReload.setOnClickListener(v -> { loadFileContent(); toastAndSpeak("Original file reloaded"); });
            bClose.setOnClickListener(v -> handleCloseRequest());

            getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
                @Override public void handleOnBackPressed() { handleCloseRequest(); }
            });

            loadFileContent();
        }

        private void loadFileContent() {
            if (targetFile.length() > MAX_EDITABLE_BYTES) {
                toastAndSpeak("File is larger than 2 MB. Cannot edit directly.");
                finish();
                return;
            }
            try {
                byte[] bytes = new byte[(int) targetFile.length()];
                try (FileInputStream fis = new FileInputStream(targetFile)) {
                    int off = 0, read;
                    while (off < bytes.length && (read = fis.read(bytes, off, bytes.length - off)) > 0) off += read;
                }
                ignoreTextChanges = true;
                etCodeContent.setText(new String(bytes, StandardCharsets.UTF_8));
                ignoreTextChanges = false;
                isModified = false;
                updateStats();
                DiagnosticLogger.logOk("CodeEditor", "Opened " + targetFile.getName());
            } catch (Exception e) { toastAndSpeak("Failed to read file"); }
        }

        private void saveFile() {
            try {
                try (FileOutputStream fos = new FileOutputStream(targetFile)) {
                    fos.write(etCodeContent.getText().toString().getBytes(StandardCharsets.UTF_8));
                    fos.flush();
                }
                isModified = false;
                updateStats();
                DiagnosticLogger.logOk("CodeEditor", "Saved " + targetFile.getName());
                toastAndSpeak("File saved successfully");
            } catch (Exception e) { toastAndSpeak("Save failed: " + e.getMessage()); }
        }

        private void showFindReplaceDialog() {
            LinearLayout layout = new LinearLayout(this);
            layout.setOrientation(LinearLayout.VERTICAL);
            int pad = UiStyle.dp(this, 16);
            layout.setPadding(pad, pad, pad, 0);
            EditText etFind = new EditText(this); etFind.setHint("Find text");
            EditText etReplace = new EditText(this); etReplace.setHint("Replace with (optional)");
            layout.addView(etFind); layout.addView(etReplace);
            new AlertDialog.Builder(this).setTitle("Find & Replace").setView(layout)
                    .setPositiveButton("Find Next", (d, w) -> {
                        String n = etFind.getText().toString();
                        if (n.isEmpty()) return;
                        String content = etCodeContent.getText().toString();
                        int idx = content.indexOf(n, Math.max(0, etCodeContent.getSelectionEnd()));
                        if (idx < 0) idx = content.indexOf(n);
                        if (idx >= 0) { etCodeContent.requestFocus(); etCodeContent.setSelection(idx, idx + n.length()); toastAndSpeak("Found match"); }
                        else toastAndSpeak("Text not found");
                    })
                    .setNeutralButton("Replace All", (d, w) -> {
                        String n = etFind.getText().toString();
                        if (n.isEmpty()) return;
                        String content = etCodeContent.getText().toString();
                        if (!content.contains(n)) { toastAndSpeak("Text not found"); return; }
                        etCodeContent.setText(content.replace(n, etReplace.getText().toString()));
                        toastAndSpeak("Replaced all occurrences");
                    })
                    .setNegativeButton("Cancel", null).show();
        }

        private void handleCloseRequest() {
            if (!isModified) { finish(); return; }
            new AlertDialog.Builder(this).setTitle("Unsaved changes")
                    .setMessage("Save changes to \"" + targetFile.getName() + "\" before closing?")
                    .setPositiveButton("Save & Close", (d, w) -> { saveFile(); finish(); })
                    .setNeutralButton("Discard", (d, w) -> finish())
                    .setNegativeButton("Cancel", null).show();
        }

        private void updateStats() {
            String text = etCodeContent.getText().toString();
            int lines = text.isEmpty() ? 0 : text.split("\n", -1).length;
            tvEditorStats.setText(lines + " lines • " + text.length() + " chars • " + (isModified ? "Modified *" : "Saved"));
        }

        private void toastAndSpeak(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); if (editorRoot != null) editorRoot.announceForAccessibility(msg); }
    }

    // =========================================================================
    // 4. ULTRA-SIMPLE INSTALLED APPS MANAGER (No Refresh, No Single/Multi Mode)
    //    Tap/Double-Tap any app to check/uncheck -> Share 1 or Multiple directly!
    // =========================================================================
    public static class AppsActivity extends AppCompatActivity {

        static class AppEntry {
            String label, packageName, versionName, sourceApkPath;
            long apkSize;
            boolean isSystem, isPlayStore;
            ApplicationInfo appInfo;
        }

        private static List<AppEntry> cachedUserApps = null;
        private static List<AppEntry> cachedAllApps = null;
        private static final Map<String, Boolean> verifiedPlayStoreCache = new HashMap<>();

        private LinearLayout appsRoot, searchContainer, bottomBarApps;
        private TextView tvAppsTitle, tvAppsSummary, tvAppsStatus;
        private EditText etAppsSearch;
        private RecyclerView rvApps;
        private View appsBottomDivider;

        private final ExecutorService executor = Executors.newFixedThreadPool(2);
        private final ExecutorService iconExecutor = Executors.newFixedThreadPool(2);
        private final Handler mainHandler = new Handler(Looper.getMainLooper());
        private final LruCache<String, Drawable> iconCache = new LruCache<>(80);

        private final List<AppEntry> loadedApps = new ArrayList<>();
        private final List<AppEntry> filteredApps = new ArrayList<>();
        private final Set<String> selectedPackages = new HashSet<>();
        private boolean showSystemApps = false;
        private boolean isLoading = true;
        private AppsAdapter adapter;

        @Override
        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            UiStyle.applyWindowChrome(this);

            appsRoot = new LinearLayout(this);
            appsRoot.setOrientation(LinearLayout.VERTICAL);
            appsRoot.setBackgroundColor(UiStyle.bgScreen(this));
            setContentView(appsRoot);

            ViewCompat.setOnApplyWindowInsetsListener(appsRoot, (v, insets) -> {
                Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
                v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
                return WindowInsetsCompat.CONSUMED;
            });

            TextView[] titleHolder = new TextView[1];
            Button[] searchHolder = new Button[1];
            Button[] moreHolder = new Button[1];
            appsRoot.addView(buildSimpleHeader(
                    this, "Apps", v -> { DiagnosticLogger.logBtn("Apps > Back"); finish(); },
                    titleHolder, searchHolder, "🔍", "Search apps",
                    moreHolder, "⋮", "More apps options"));
            tvAppsTitle = titleHolder[0];

            // Clean count line directly below heading (NO Refresh, NO Single/Multiple mode buttons!)
            tvAppsSummary = new TextView(this);
            tvAppsSummary.setText("Loading installed apps...");
            tvAppsSummary.setTextColor(UiStyle.textSecondary(this));
            tvAppsSummary.setTextSize(13f);
            tvAppsSummary.setBackgroundColor(UiStyle.bgHeader(this));
            tvAppsSummary.setPadding(UiStyle.dp(this, 16), UiStyle.dp(this, 2), UiStyle.dp(this, 16), UiStyle.dp(this, 8));
            appsRoot.addView(tvAppsSummary);
            appsRoot.addView(UiStyle.makeDivider(this));

            // Collapsible Search Bar
            searchContainer = new LinearLayout(this);
            searchContainer.setOrientation(LinearLayout.HORIZONTAL);
            searchContainer.setGravity(Gravity.CENTER_VERTICAL);
            searchContainer.setBackgroundColor(UiStyle.bgHeader(this));
            searchContainer.setPadding(UiStyle.dp(this, 12), UiStyle.dp(this, 6), UiStyle.dp(this, 12), UiStyle.dp(this, 6));
            searchContainer.setVisibility(View.GONE);
            appsRoot.addView(searchContainer);

            etAppsSearch = new EditText(this);
            etAppsSearch.setHint("Search app name...");
            etAppsSearch.setTextColor(UiStyle.textPrimary(this));
            etAppsSearch.setHintTextColor(UiStyle.textSecondary(this));
            etAppsSearch.setSingleLine(true);
            searchContainer.addView(etAppsSearch, new LinearLayout.LayoutParams(0, UiStyle.dp(this, 44), 1f));

            Button btnCloseSearch = UiStyle.makeBottomBtn(this, "Close", "Close search", false, false);
            LinearLayout.LayoutParams csLp = new LinearLayout.LayoutParams(UiStyle.dp(this, 68), UiStyle.dp(this, 42));
            csLp.setMarginStart(UiStyle.dp(this, 6));
            searchContainer.addView(btnCloseSearch, csLp);

            // Content Area
            FrameLayout body = new FrameLayout(this);
            appsRoot.addView(body, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

            rvApps = new RecyclerView(this);
            rvApps.setPadding(UiStyle.dp(this, 10), UiStyle.dp(this, 8), UiStyle.dp(this, 10), UiStyle.dp(this, 8));
            rvApps.setClipToPadding(false);
            body.addView(rvApps, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

            tvAppsStatus = new TextView(this);
            tvAppsStatus.setText("Loading installed apps...");
            tvAppsStatus.setTextColor(UiStyle.textSecondary(this));
            tvAppsStatus.setTextSize(15f);
            tvAppsStatus.setGravity(Gravity.CENTER);
            body.addView(tvAppsStatus, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

            appsBottomDivider = UiStyle.makeDivider(this);
            appsBottomDivider.setVisibility(View.GONE);
            appsRoot.addView(appsBottomDivider);

            // Fixed Bottom Bar (appears when 1 or more apps checked): Share APK | Backup APK | Copy Link
            bottomBarApps = new LinearLayout(this);
            bottomBarApps.setOrientation(LinearLayout.HORIZONTAL);
            bottomBarApps.setBackgroundColor(UiStyle.bgBottomBar(this));
            bottomBarApps.setElevation(UiStyle.dp(this, 6));
            int p8 = UiStyle.dp(this, 8);
            bottomBarApps.setPadding(p8, p8, p8, p8);
            bottomBarApps.setVisibility(View.GONE);
            appsRoot.addView(bottomBarApps, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

            Button btnShare = UiStyle.makeBottomBtn(this, "Share APK", "Share selected APK files", true, false);
            Button btnBackup = UiStyle.makeBottomBtn(this, "Backup APK", "Save selected APKs to storage", false, false);
            Button btnCopyLink = UiStyle.makeBottomBtn(this, "Copy Link", "Copy Play Store link for selected apps", false, false);
            LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, UiStyle.dp(this, 52), 1.15f);
            b1.setMarginEnd(UiStyle.dp(this, 6));
            LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, UiStyle.dp(this, 52), 1f);
            b2.setMarginEnd(UiStyle.dp(this, 6));
            LinearLayout.LayoutParams b3 = new LinearLayout.LayoutParams(0, UiStyle.dp(this, 52), 1f);
            bottomBarApps.addView(btnShare, b1);
            bottomBarApps.addView(btnBackup, b2);
            bottomBarApps.addView(btnCopyLink, b3);

            adapter = new AppsAdapter();
            adapter.setHasStableIds(true);
            rvApps.setLayoutManager(new LinearLayoutManager(this));
            rvApps.setItemAnimator(null);
            rvApps.setAdapter(adapter);

            searchHolder[0].setOnClickListener(v -> {
                if (searchContainer.getVisibility() == View.VISIBLE) {
                    searchContainer.setVisibility(View.GONE);
                    etAppsSearch.setText("");
                } else {
                    searchContainer.setVisibility(View.VISIBLE);
                    etAppsSearch.requestFocus();
                }
            });
            btnCloseSearch.setOnClickListener(v -> {
                searchContainer.setVisibility(View.GONE);
                etAppsSearch.setText("");
            });
            moreHolder[0].setOnClickListener(v -> showAppsMoreMenu());

            etAppsSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) { applyFilter(); }
                @Override public void afterTextChanged(Editable s) {}
            });

            btnShare.setOnClickListener(v -> shareSelectedApksInstant());
            btnBackup.setOnClickListener(v -> backupSelectedApks());
            btnCopyLink.setOnClickListener(v -> copyVerifiedPlayStoreLinks());

            DiagnosticLogger.logOk("Apps", "Opened Simple Installed Apps Manager");
            loadAppsFast(false, false);
        }

        private void showAppsMoreMenu() {
            String[] opts = {
                    showSystemApps ? "Show system apps: ON" : "Show system apps: OFF",
                    "Select all (" + filteredApps.size() + ")",
                    "Clear selection"
            };
            new AlertDialog.Builder(this).setTitle("Apps options").setItems(opts, (d, which) -> {
                if (which == 0) {
                    showSystemApps = !showSystemApps;
                    selectedPackages.clear();
                    loadAppsFast(showSystemApps, false);
                } else if (which == 1) {
                    for (AppEntry e : filteredApps) selectedPackages.add(e.packageName);
                    adapter.notifyDataSetChanged();
                    updateSelectionUi();
                    speak("Selected all " + selectedPackages.size() + " apps");
                } else {
                    selectedPackages.clear();
                    adapter.notifyDataSetChanged();
                    updateSelectionUi();
                    speak("Selection cleared");
                }
            }).show();
        }

        @Override
        protected void onDestroy() {
            super.onDestroy();
            executor.shutdownNow();
            iconExecutor.shutdownNow();
        }

        private void loadAppsFast(boolean includeSystem, boolean forceReload) {
            List<AppEntry> hit = includeSystem ? cachedAllApps : cachedUserApps;
            if (!forceReload && hit != null) {
                isLoading = false;
                loadedApps.clear();
                loadedApps.addAll(hit);
                applyFilter();
                return;
            }
            isLoading = true;
            tvAppsTitle.setText("Apps");
            tvAppsSummary.setText("Loading installed apps...");
            tvAppsStatus.setVisibility(View.VISIBLE);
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
                    Boolean cachedOnline = verifiedPlayStoreCache.get(pi.packageName);
                    e.isPlayStore = (cachedOnline != null) ? cachedOnline : isInstalledFromPlayStore(pm, pi.packageName);
                    result.add(e);
                }
                Collections.sort(result, (a, b) -> a.label.compareToIgnoreCase(b.label));
                final long elapsed = System.currentTimeMillis() - startMs;
                if (includeSystem) cachedAllApps = new ArrayList<>(result);
                else cachedUserApps = new ArrayList<>(result);

                mainHandler.post(() -> {
                    if (isFinishing()) return;
                    isLoading = false;
                    loadedApps.clear();
                    loadedApps.addAll(result);
                    rvApps.setVisibility(View.VISIBLE);
                    DiagnosticLogger.logOk("Apps", "Loaded " + result.size() + " apps in " + elapsed + " ms");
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
                } else installer = pm.getInstallerPackageName(pkg);
                return "com.android.vending".equals(installer);
            } catch (Exception e) { return false; }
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
            } catch (Exception e) { return false; }
            finally { if (conn != null) conn.disconnect(); }
        }

        private void applyFilter() {
            if (isLoading) return;
            String q = etAppsSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
            filteredApps.clear();
            Set<String> visiblePkgs = new HashSet<>();
            for (AppEntry e : loadedApps) {
                if (!q.isEmpty() && !e.label.toLowerCase(Locale.ROOT).contains(q)
                        && !e.packageName.toLowerCase(Locale.ROOT).contains(q)) continue;
                filteredApps.add(e);
                visiblePkgs.add(e.packageName);
            }
            selectedPackages.retainAll(visiblePkgs);
            adapter.notifyDataSetChanged();
            tvAppsStatus.setVisibility(filteredApps.isEmpty() ? View.VISIBLE : View.GONE);
            rvApps.setVisibility(filteredApps.isEmpty() ? View.GONE : View.VISIBLE);
            if (filteredApps.isEmpty()) tvAppsStatus.setText("No apps found");
            updateSelectionUi();
        }

        private void updateSelectionUi() {
            if (isLoading) return;
            int sel = selectedPackages.size();
            long totalBytes = 0L;
            for (AppEntry e : filteredApps) totalBytes += e.apkSize;

            tvAppsTitle.setText(sel > 0 ? (sel + " selected") : "Apps");
            tvAppsSummary.setText(filteredApps.size() + " apps • " + FileUtils.formatSize(totalBytes)
                    + (sel > 0 ? (" • " + sel + " selected") : ""));
            bottomBarApps.setVisibility(sel > 0 ? View.VISIBLE : View.GONE);
            appsBottomDivider.setVisibility(sel > 0 ? View.VISIBLE : View.GONE);
        }

        private List<AppEntry> getSelectedEntries() {
            List<AppEntry> list = new ArrayList<>();
            for (AppEntry e : filteredApps) if (selectedPackages.contains(e.packageName)) list.add(e);
            return list;
        }

        private void shareSelectedApksInstant() {
            List<AppEntry> selected = getSelectedEntries();
            if (selected.isEmpty()) return;
            ArrayList<Uri> uris = new ArrayList<>();
            for (AppEntry e : selected) {
                try {
                    File apkFile = new File(e.sourceApkPath);
                    if (!apkFile.exists() || !apkFile.canRead()) continue;
                    String clean = e.label.replaceAll("[^a-zA-Z0-9._ -]", "_").trim();
                    if (clean.isEmpty()) clean = "App";
                    uris.add(ApkShareProvider.registerApkForInstantShare(this, apkFile, clean + "_v" + e.versionName + ".apk"));
                } catch (Exception ignored) {}
            }
            if (uris.isEmpty()) { toastAndSpeak("Could not prepare APK for sharing"); return; }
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
                DiagnosticLogger.logOk("Apps Share", "Instant shared " + uris.size() + " APK(s)");
                startActivity(Intent.createChooser(intent, "Share APK"));
            } catch (Exception ex) { toastAndSpeak("Could not open share menu"); }
        }

        private void backupSelectedApks() {
            List<AppEntry> selected = getSelectedEntries();
            if (selected.isEmpty()) return;
            toastAndSpeak("Backing up " + selected.size() + " APK(s)...");
            executor.execute(() -> {
                File dir = new File(Environment.getExternalStorageDirectory(), "US_File_Manager_Backups");
                if (!dir.exists()) dir.mkdirs();
                int ok = 0;
                for (AppEntry e : selected) {
                    try {
                        String safe = e.label.replaceAll("[^a-zA-Z0-9._ -]", "_").trim() + "_v" + e.versionName + ".apk";
                        FileUtils.copySingleFileDirect(new File(e.sourceApkPath), FileUtils.getUniqueTargetFile(dir, safe), new AtomicBoolean(false));
                        ok++;
                    } catch (Exception ignored) {}
                }
                final int saved = ok;
                mainHandler.post(() -> {
                    DiagnosticLogger.logOk("Apps Backup", "Saved " + saved + " APK(s)");
                    toastAndSpeak(saved + " APK(s) saved in US_File_Manager_Backups");
                });
            });
        }

        private void copyVerifiedPlayStoreLinks() {
            final List<AppEntry> selected = getSelectedEntries();
            if (selected.isEmpty()) return;
            executor.execute(() -> {
                StringBuilder links = new StringBuilder();
                int valid = 0, skipped = 0;
                boolean updated = false;
                String singleOk = "", singleSkip = "";
                for (AppEntry e : selected) {
                    boolean onPlay = e.isPlayStore;
                    if (!onPlay) {
                        onPlay = verifyPackageOnPlayStoreLive(e.packageName);
                        if (onPlay) { e.isPlayStore = true; updated = true; }
                    }
                    if (onPlay) {
                        if (links.length() > 0) links.append("\n");
                        if (selected.size() == 1) links.append("https://play.google.com/store/apps/details?id=").append(e.packageName);
                        else links.append(e.label).append(": https://play.google.com/store/apps/details?id=").append(e.packageName);
                        valid++; singleOk = e.label;
                    } else { skipped++; singleSkip = e.label; }
                }
                final int fv = valid, fs = skipped;
                final boolean fu = updated;
                final String fl = links.toString(), fso = singleOk, fss = singleSkip;
                mainHandler.post(() -> {
                    if (fu) adapter.notifyDataSetChanged();
                    if (fv == 0) {
                        toastAndSpeak(selected.size() == 1
                                ? ("No Play Store link available for " + fss + ". This is a local app.")
                                : "No Play Store link available for the selected local apps.");
                        return;
                    }
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Play Store Link", fl));
                    String msg = (fs == 0)
                            ? (fv == 1 ? ("Play Store link copied for " + fso) : ("Copied " + fv + " Play Store links"))
                            : ("Copied " + fv + " Play Store link(s). " + fs + " local app(s) skipped.");
                    toastAndSpeak(msg);
                });
            });
        }

        private void toastAndSpeak(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); speak(msg); }
        private void speak(String msg) { if (appsRoot != null) appsRoot.announceForAccessibility(msg); }

        class AppsAdapter extends RecyclerView.Adapter<AppsAdapter.VH> {
            @Override public long getItemId(int position) { return filteredApps.get(position).packageName.hashCode(); }

            @NonNull @Override
            public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                Context c = AppsActivity.this;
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
                cb.setClickable(false);
                cb.setFocusable(false);
                cb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                card.addView(cb);

                ImageView iv = new ImageView(c);
                iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(UiStyle.dp(c, 42), UiStyle.dp(c, 42));
                ivLp.setMarginStart(UiStyle.dp(c, 6));
                card.addView(iv, ivLp);

                LinearLayout col = new LinearLayout(c);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                colLp.setMarginStart(UiStyle.dp(c, 12));
                card.addView(col, colLp);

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

                return new VH(card, cb, iv, tvName, tvMeta);
            }

            @Override
            public void onBindViewHolder(@NonNull VH h, int pos) {
                AppEntry e = filteredApps.get(pos);
                boolean sel = selectedPackages.contains(e.packageName);
                String tag = e.isPlayStore ? "Play Store" : "Local APK";

                h.tvName.setText(e.label);
                h.tvMeta.setText(FileUtils.formatSize(e.apkSize) + " • v" + e.versionName + " • " + tag);
                h.cb.setChecked(sel);
                h.root.setBackground(sel ? UiStyle.selectedCardBg(AppsActivity.this) : UiStyle.cardBg(AppsActivity.this));

                h.iv.setTag(e.packageName);
                Drawable cached = iconCache.get(e.packageName);
                if (cached != null) h.iv.setImageDrawable(cached);
                else {
                    h.iv.setImageResource(R.drawable.ic_app_logo);
                    iconExecutor.execute(() -> {
                        try {
                            Drawable icon = getPackageManager().getApplicationIcon(e.appInfo);
                            iconCache.put(e.packageName, icon);
                            mainHandler.post(() -> {
                                if (e.packageName.equals(h.iv.getTag())) h.iv.setImageDrawable(icon);
                            });
                        } catch (Exception ignored) {}
                    });
                }

                h.root.setContentDescription(e.label + ", " + tag + ", "
                        + FileUtils.formatSize(e.apkSize) + ", version " + e.versionName
                        + (sel ? ", Checked" : ", Not checked"));

                // Simple tap / double-tap toggles selection directly — 1 or multiple effortlessly!
                h.root.setOnClickListener(v -> {
                    if (selectedPackages.contains(e.packageName)) selectedPackages.remove(e.packageName);
                    else selectedPackages.add(e.packageName);
                    int ap = h.getBindingAdapterPosition(); if (ap != RecyclerView.NO_POSITION) notifyItemChanged(ap);
                    updateSelectionUi();
                    speak(e.label + (selectedPackages.contains(e.packageName) ? ", checked" : ", unchecked"));
                });
            }

            @Override public int getItemCount() { return filteredApps.size(); }

            class VH extends RecyclerView.ViewHolder {
                LinearLayout root; CheckBox cb; ImageView iv; TextView tvName, tvMeta;
                VH(LinearLayout r, CheckBox cb, ImageView iv, TextView n, TextView m) {
                    super(r); this.root = r; this.cb = cb; this.iv = iv; this.tvName = n; this.tvMeta = m;
                }
            }
        }
    }

    // =========================================================================
    // 5. SETTINGS ACTIVITY
    // =========================================================================
    public static class SettingsActivity extends AppCompatActivity {
        private LinearLayout settingsRoot;
        private TextView tvPermStatus;

        @Override
        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            UiStyle.applyWindowChrome(this);

            settingsRoot = new LinearLayout(this);
            settingsRoot.setOrientation(LinearLayout.VERTICAL);
            settingsRoot.setBackgroundColor(UiStyle.bgScreen(this));
            setContentView(settingsRoot);

            ViewCompat.setOnApplyWindowInsetsListener(settingsRoot, (v, insets) -> {
                Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
                return WindowInsetsCompat.CONSUMED;
            });

            settingsRoot.addView(buildSimpleHeader(
                    this, "Settings", v -> { DiagnosticLogger.logBtn("Settings > Back"); finish(); },
                    null, null, null, null, null, null, null));

            ScrollView sv = new ScrollView(this);
            settingsRoot.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            int p14 = UiStyle.dp(this, 14);
            list.setPadding(p14, p14, p14, p14);
            sv.addView(list);

            addSwitchRow(list, "Show hidden system files", "Display files and folders starting with a dot",
                    AppPrefs.isShowHidden(this), checked -> {
                        AppPrefs.setShowHidden(this, checked);
                        speak("Show hidden files " + (checked ? "on" : "off"));
                    });

            addSwitchRow(list, "Show WhatsApp & Messenger media", "Global toggle for WhatsApp, Telegram & Messenger in all categories",
                    AppPrefs.isShowMessengerMedia(this), checked -> {
                        AppPrefs.setShowMessengerMedia(this, checked);
                        speak("WhatsApp and Messenger media " + (checked ? "on" : "off"));
                    });

            addClickRow(list, "Edit home screen", "Choose which categories and utilities appear on Home",
                    v -> showEditHomeDialog(), null);

            addSwitchRow(list, "Use built-in media & code viewer", "Open audio, video, photos and code files inside US File Manager",
                    AppPrefs.isUseInAppViewer(this), checked -> {
                        AppPrefs.setUseInAppViewer(this, checked);
                        speak("In-app viewer " + (checked ? "on" : "off"));
                    });

            addSwitchRow(list, "Dark theme (AMOLED)", "Switch between Light mode and pure AMOLED Dark mode",
                    AppPrefs.isDarkMode(this), checked -> {
                        AppPrefs.setDarkMode(this, checked);
                        AppCompatDelegate.setDefaultNightMode(
                                checked ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
                    });

            TextView[] permHolder = new TextView[1];
            addClickRow(list, "Permissions", "All Files Access status", v -> openAllFilesSettings(), permHolder);
            tvPermStatus = permHolder[0];
            updatePermissionText();
            DiagnosticLogger.logOk("Settings", "Opened Settings screen");
        }

        private interface BoolCb { void onChanged(boolean value); }

        private void addSwitchRow(LinearLayout parent, String title, String sub, boolean init, BoolCb cb) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(UiStyle.cardBg(this));
            int p14 = UiStyle.dp(this, 14);
            row.setPadding(p14, p14, p14, p14);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = UiStyle.dp(this, 10);
            parent.addView(row, lp);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvT = new TextView(this);
            tvT.setText(title);
            tvT.setTextColor(UiStyle.textPrimary(this));
            tvT.setTextSize(15f);
            tvT.setTypeface(null, Typeface.BOLD);
            col.addView(tvT);

            TextView tvS = new TextView(this);
            tvS.setText(sub);
            tvS.setTextColor(UiStyle.textSecondary(this));
            tvS.setTextSize(12f);
            col.addView(tvS);

            SwitchCompat sw = new SwitchCompat(this);
            sw.setChecked(init);
            sw.setContentDescription(title);
            sw.setOnCheckedChangeListener((b, c) -> cb.onChanged(c));
            row.addView(sw);
            row.setOnClickListener(v -> sw.toggle());
        }

        private void addClickRow(LinearLayout parent, String title, String sub, View.OnClickListener click, TextView[] subHolder) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(UiStyle.cardBg(this));
            row.setClickable(true);
            row.setFocusable(true);
            int p14 = UiStyle.dp(this, 14);
            row.setPadding(p14, p14, p14, p14);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = UiStyle.dp(this, 10);
            parent.addView(row, lp);

            TextView tvT = new TextView(this);
            tvT.setText(title);
            tvT.setTextColor(UiStyle.textPrimary(this));
            tvT.setTextSize(15f);
            tvT.setTypeface(null, Typeface.BOLD);
            row.addView(tvT);

            TextView tvS = new TextView(this);
            tvS.setText(sub);
            tvS.setTextColor(UiStyle.textSecondary(this));
            tvS.setTextSize(12f);
            row.addView(tvS);
            if (subHolder != null) subHolder[0] = tvS;
            row.setOnClickListener(click);
        }

        @Override protected void onResume() { super.onResume(); updatePermissionText(); }

        private void updatePermissionText() {
            boolean ok = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager();
            tvPermStatus.setText(ok ? "All Files Access: Granted (Tap to manage)" : "All Files Access: Not granted (Tap to allow)");
        }

        private void openAllFilesSettings() {
            try {
                Intent i = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                        ? new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName()))
                        : new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) { Toast.makeText(this, "Could not open permissions settings", Toast.LENGTH_SHORT).show(); }
        }

        private void showEditHomeDialog() {
            final String[] labels = {"Downloads", "Docs", "Images", "Audio", "Videos", "Install files", "Apps", "Recent files", "Favorites", "Utilities"};
            final String[] keys = {
                    AppPrefs.KEY_HOME_DOWNLOADS, AppPrefs.KEY_HOME_DOCS, AppPrefs.KEY_HOME_IMAGES,
                    AppPrefs.KEY_HOME_AUDIO, AppPrefs.KEY_HOME_VIDEOS, AppPrefs.KEY_HOME_INSTALL,
                    AppPrefs.KEY_HOME_APPS, AppPrefs.KEY_HOME_RECENT, AppPrefs.KEY_HOME_FAVORITES, AppPrefs.KEY_HOME_UTILITIES
            };
            final boolean[] checked = new boolean[keys.length];
            for (int i = 0; i < keys.length; i++) checked[i] = AppPrefs.isHomeItemVisible(this, keys[i]);
            new AlertDialog.Builder(this).setTitle("Edit Home Screen")
                    .setMultiChoiceItems(labels, checked, (d, w, c) -> checked[w] = c)
                    .setPositiveButton("Save", (d, w) -> {
                        for (int i = 0; i < keys.length; i++) AppPrefs.setHomeItemVisible(this, keys[i], checked[i]);
                        Toast.makeText(this, "Home screen updated", Toast.LENGTH_SHORT).show();
                        speak("Home screen updated");
                    }).setNegativeButton("Cancel", null).show();
        }

        private void speak(String msg) { if (settingsRoot != null) settingsRoot.announceForAccessibility(msg); }
    }
}

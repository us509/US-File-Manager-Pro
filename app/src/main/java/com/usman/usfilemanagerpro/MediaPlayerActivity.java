package com.usman.usfilemanagerpro;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

import java.io.File;
import java.util.ArrayList;

public class MediaPlayerActivity extends AppCompatActivity implements SurfaceHolder.Callback {

    public static final String EXTRA_PLAYLIST = "playlist_paths";
    public static final String EXTRA_INDEX = "current_index";
    public static final String EXTRA_IS_VIDEO = "is_video";

    private static final int SEEK_MAX = 1000;

    private LinearLayout mediaRoot;
    private TextView tvMediaTitle;
    private ImageButton btnMediaMore;
    private FrameLayout mediaStage;
    private SurfaceView videoSurfaceView;
    private LinearLayout audioInfoCard;
    private TextView tvCenterStateBadge;
    private TextView tvAudioFileName;
    private TextView tvAudioFileMeta;
    private TextView tvPlayerModeStatus;
    private TextView tvElapsedTime;
    private TextView tvTimeSummary;
    private TextView tvTotalTime;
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

    private final float[] speeds = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
    private int speedIndex = 2; // 1.0x
    private int repeatMode = 0; // 0=Off, 1=Repeat One, 2=Repeat All
    private int eqPreset = 0;   // 0=Normal, 1=Bass Boost / DJ, 2=Clear Voice, 3=Loudness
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
            DiagnosticLogger.logOk("MediaPlayer", "Sleep timer triggered — playback paused");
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
                } catch (Exception ignored) {
                }
            }
            handler.postDelayed(this, 600);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_media_player);

        mediaRoot = findViewById(R.id.mediaRoot);
        ViewCompat.setOnApplyWindowInsetsListener(mediaRoot, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        playlist = getIntent().getStringArrayListExtra(EXTRA_PLAYLIST);
        if (playlist == null || playlist.isEmpty()) {
            finish();
            return;
        }
        currentIndex = Math.max(0, Math.min(getIntent().getIntExtra(EXTRA_INDEX, 0), playlist.size() - 1));
        isVideo = getIntent().getBooleanExtra(EXTRA_IS_VIDEO, false);

        repeatMode = AppPrefs.getMediaRepeatMode(this);
        eqPreset = AppPrefs.getMediaEqPreset(this);

        ImageButton btnBack = findViewById(R.id.btnMediaBack);
        tvMediaTitle = findViewById(R.id.tvMediaTitle);
        btnMediaMore = findViewById(R.id.btnMediaMore);
        mediaStage = findViewById(R.id.mediaStage);
        videoSurfaceView = findViewById(R.id.videoSurfaceView);
        audioInfoCard = findViewById(R.id.audioInfoCard);
        tvCenterStateBadge = findViewById(R.id.tvCenterStateBadge);
        tvAudioFileName = findViewById(R.id.tvAudioFileName);
        tvAudioFileMeta = findViewById(R.id.tvAudioFileMeta);
        tvPlayerModeStatus = findViewById(R.id.tvPlayerModeStatus);
        tvElapsedTime = findViewById(R.id.tvElapsedTime);
        tvTimeSummary = findViewById(R.id.tvTimeSummary);
        tvTotalTime = findViewById(R.id.tvTotalTime);
        mediaSeekBar = findViewById(R.id.mediaSeekBar);

        btnPrev = findViewById(R.id.btnMediaPrev);
        btnNext = findViewById(R.id.btnMediaNext);

        mediaSeekBar.setMax(SEEK_MAX);

        if (isVideo) {
            videoSurfaceView.setVisibility(View.VISIBLE);
            audioInfoCard.setVisibility(View.GONE);
            videoSurfaceView.getHolder().addCallback(this);
        } else {
            videoSurfaceView.setVisibility(View.GONE);
            audioInfoCard.setVisibility(View.VISIBLE);
        }

        btnBack.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("MediaPlayer > Back");
            finish();
        });

        btnMediaMore.setOnClickListener(v -> {
            DiagnosticLogger.logBtn("MediaPlayer > More (" + (isVideo ? "Video" : "Audio") + ")");
            showPlayerMoreMenu();
        });

        btnPrev.setOnClickListener(v -> playPrevious());
        btnNext.setOnClickListener(v -> playNext());

        setupStageAndSeekControls();
        updateModeStatusText();

        if (!isVideo) {
            loadCurrentTrack();
        }
    }

    private boolean isTouchExplorationActive() {
        try {
            AccessibilityManager am = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
            return am != null && am.isEnabled() && am.isTouchExplorationEnabled();
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Exact 5-tier duration-based seek step requested by user:
     * < 5 min      -> 20 seconds
     * 5 - 10 min   -> 30 seconds
     * 10 - 15 min  -> 1 minute
     * 15 - 30 min  -> 2 minutes
     * >= 30 min    -> 3 minutes
     */
    public static int calculateDurationStepMs(int durationMs) {
        long min = 60L * 1000L;
        if (durationMs < 5L * min) {
            return 20 * 1000;
        } else if (durationMs < 10L * min) {
            return 30 * 1000;
        } else if (durationMs < 15L * min) {
            return 60 * 1000;
        } else if (durationMs < 30L * min) {
            return 2 * 60 * 1000;
        } else {
            return 3 * 60 * 1000;
        }
    }

    private String formatStepLabel(int stepMs) {
        if (stepMs < 60000) return (stepMs / 1000) + " seconds";
        int mins = stepMs / 60000;
        return mins + (mins == 1 ? " minute" : " minutes");
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupStageAndSeekControls() {
        // 1. Center Stage:
        //    - When TalkBack/Jieshuo is ON: double-tapping the focused stage triggers onClick -> Play/Pause!
        //    - When TalkBack/Jieshuo is OFF: GestureDetector double-tap triggers Play/Pause, vertical swipe seeks!
        mediaStage.setOnClickListener(v -> {
            if (isTouchExplorationActive()) {
                togglePlayPause();
            }
        });

        final GestureDetector stageGesture = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(@NonNull MotionEvent e) {
                return true;
            }

            @Override
            public boolean onDoubleTap(@NonNull MotionEvent e) {
                togglePlayPause();
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2, float velocityX, float velocityY) {
                if (e1 == null) return false;
                float dy = e2.getY() - e1.getY();
                float dx = e2.getX() - e1.getX();
                if (Math.abs(dy) > 90 && Math.abs(dy) > Math.abs(dx)) {
                    // Swipe Up (dy < 0) = Forward, Swipe Down (dy > 0) = Backward
                    stepSeek(dy < 0);
                    return true;
                }
                return false;
            }
        });

        mediaStage.setOnTouchListener((v, event) -> {
            if (isTouchExplorationActive()) {
                return false; // Let TalkBack / Jieshuo handle double-tap -> onClick & swipe actions cleanly
            }
            return stageGesture.onTouchEvent(event);
        });

        // 2. SeekBar: Fixed 0..1000 range, smooth touch drag + 100% reliable TalkBack/Jieshuo Swipe Up/Down
        mediaSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && !programmaticSeekUpdate && mediaPlayer != null && isPrepared) {
                    int dur = Math.max(1, mediaPlayer.getDuration());
                    int targetMs = (int) Math.round((progress / (double) SEEK_MAX) * dur);
                    mediaPlayer.seekTo(targetMs);
                    updateTimeTexts(targetMs, dur, false);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                userTracking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                userTracking = false;
            }
        });

        // Accessibility delegates on SeekBar, Center Stage, Previous, and Next
        // Every Swipe Up / Down seeks CURRENT audio/video by the exact 5-tier duration step!
        ViewCompat.setAccessibilityDelegate(mediaSeekBar, createStepSeekDelegate(true));
        ViewCompat.setAccessibilityDelegate(mediaStage, createStepSeekDelegate(false));
        ViewCompat.setAccessibilityDelegate(btnPrev, createStepSeekDelegate(false));
        ViewCompat.setAccessibilityDelegate(btnNext, createStepSeekDelegate(false));

        attachVerticalSwipeGuard(btnPrev);
        attachVerticalSwipeGuard(btnNext);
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
                        info.setContentDescription("Playback slider, "
                                + FileUtils.formatSpokenDuration(pos) + " of "
                                + FileUtils.formatSpokenDuration(dur)
                                + ", swipe up or down for " + formatStepLabel(stepMs));
                    }
                }
            }

            @Override
            public boolean performAccessibilityAction(@NonNull View host, int action, Bundle args) {
                if (mediaPlayer != null && isPrepared) {
                    if (action == AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD) {
                        stepSeek(true);
                        return true;
                    } else if (action == AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD) {
                        stepSeek(false);
                        return true;
                    } else if (isSeekBar && action == AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SET_PROGRESS.getId()) {
                        float requested = (args != null)
                                ? args.getFloat(AccessibilityNodeInfoCompat.ACTION_ARGUMENT_PROGRESS_VALUE, -1f)
                                : -1f;
                        int curProgress = mediaSeekBar.getProgress();
                        if (requested >= 0f) {
                            if (requested > curProgress) {
                                stepSeek(true);
                                return true;
                            } else if (requested < curProgress) {
                                stepSeek(false);
                                return true;
                            }
                        }
                    }
                }
                return super.performAccessibilityAction(host, action, args);
            }
        };
    }

    @SuppressLint("ClickableViewAccessibility")
    private void attachVerticalSwipeGuard(View target) {
        final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        target.setOnTouchListener(new View.OnTouchListener() {
            private float downY = 0f;
            private float downX = 0f;
            private boolean swipedVertically = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getX();
                        downY = event.getY();
                        swipedVertically = false;
                        return false;
                    case MotionEvent.ACTION_MOVE:
                        float dy = event.getY() - downY;
                        float dx = event.getX() - downX;
                        if (Math.abs(dy) > touchSlop * 2 && Math.abs(dy) > Math.abs(dx)) {
                            swipedVertically = true;
                        }
                        return swipedVertically;
                    case MotionEvent.ACTION_UP:
                        if (swipedVertically) {
                            float finalDy = event.getY() - downY;
                            stepSeek(finalDy < 0);
                            v.setPressed(false);
                            return true;
                        }
                        return false;
                    default:
                        return false;
                }
            }
        });
    }

    private void stepSeek(boolean forward) {
        if (mediaPlayer == null || !isPrepared) return;
        int dur = Math.max(1, mediaPlayer.getDuration());
        int cur = mediaPlayer.getCurrentPosition();
        int stepMs = calculateDurationStepMs(dur);
        int target = forward ? Math.min(dur, cur + stepMs) : Math.max(0, cur - stepMs);
        mediaPlayer.seekTo(target);

        int scaled = (int) Math.min(SEEK_MAX, Math.round((target * (double) SEEK_MAX) / dur));
        programmaticSeekUpdate = true;
        mediaSeekBar.setProgress(scaled);
        programmaticSeekUpdate = false;

        updateTimeTexts(target, dur, true);
        DiagnosticLogger.logBtn("MediaPlayer > StepSeek " + (forward ? "+" : "-") + formatStepLabel(stepMs));
        speak((forward ? "Forward " : "Backward ") + formatStepLabel(stepMs) + ", "
                + FileUtils.formatSpokenDuration(target) + " of " + FileUtils.formatSpokenDuration(dur));
    }

    // ==================== PLAYER MORE (⋮) MENU ====================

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
                                DiagnosticLogger.logOk("VideoPlayer", "Fit=" + (videoFullScreenFit ? "Full" : "Normal"));
                                toastAndSpeak(videoFullScreenFit ? "Full screen fit" : "Normal aspect fit");
                                break;
                            case 5: shareCurrentMedia(); break;
                            case 6: showCurrentMediaDetails(); break;
                        }
                    })
                    .show();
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
                                DiagnosticLogger.logOk("AudioPlayer", "Background play=" + (nextBg ? "ON" : "OFF"));
                                toastAndSpeak("Background play " + (nextBg ? "on" : "off"));
                                break;
                            case 4: showSleepTimerDialog(); break;
                            case 5: shareCurrentMedia(); break;
                            case 6: showCurrentMediaDetails(); break;
                        }
                    })
                    .show();
        }
    }

    private String repeatModeLabel(int mode) {
        if (mode == 1) return "Repeat One";
        if (mode == 2) return "Repeat All";
        return "Off";
    }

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
                    DiagnosticLogger.logOk("MediaPlayer", "Repeat mode: " + repeatModeLabel(repeatMode));
                    d.dismiss();
                    toastAndSpeak("Repeat mode: " + repeatModeLabel(repeatMode));
                })
                .show();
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
                    DiagnosticLogger.logOk("MediaPlayer", "Equalizer: " + eqPresetLabel(eqPreset));
                    d.dismiss();
                    toastAndSpeak("Sound mode: " + eqPresetLabel(eqPreset));
                })
                .show();
    }

    private void showSpeedDialog() {
        String[] labels = {"0.5x", "0.75x", "1.0x (Normal)", "1.25x", "1.5x", "2.0x"};
        new AlertDialog.Builder(this)
                .setTitle("Playback speed")
                .setSingleChoiceItems(labels, speedIndex, (d, which) -> {
                    speedIndex = which;
                    applyPlaybackSpeed();
                    updateModeStatusText();
                    DiagnosticLogger.logOk("MediaPlayer", "Speed: " + speeds[speedIndex] + "x");
                    d.dismiss();
                    toastAndSpeak("Playback speed " + speeds[speedIndex] + "x");
                })
                .show();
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
                        DiagnosticLogger.logOk("AudioPlayer", "Sleep timer set for " + sleepTimerMinutes + " min");
                        toastAndSpeak("Sleep timer set for " + sleepTimerMinutes + " minutes");
                    } else {
                        sleepTimerEndMs = 0L;
                        toastAndSpeak("Sleep timer turned off");
                    }
                    updateModeStatusText();
                })
                .show();
    }

    private void toggleScreenOrientation() {
        int cur = getResources().getConfiguration().orientation;
        if (cur == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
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
            Uri uri = FileUtils.getShareUri(this, f);
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType(FileUtils.getMimeType(f));
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Share " + f.getName()));
        } catch (Exception e) {
            toastAndSpeak("Could not share file");
        }
    }

    private void showCurrentMediaDetails() {
        File f = new File(playlist.get(currentIndex));
        int dur = (mediaPlayer != null && isPrepared) ? mediaPlayer.getDuration() : 0;
        String msg = "Name: " + f.getName()
                + "\nDuration: " + FileUtils.formatDuration(dur)
                + "\nSeek Step: " + formatStepLabel(calculateDurationStepMs(dur))
                + "\nSize: " + FileUtils.formatSize(f.length())
                + "\nModified: " + FileUtils.formatDate(f.lastModified())
                + "\nPath: " + f.getAbsolutePath();
        new AlertDialog.Builder(this)
                .setTitle("Media Details")
                .setMessage(msg)
                .setPositiveButton("OK", null)
                .show();
    }

    private void applyAudioEffects() {
        releaseAudioEffects();
        if (mediaPlayer == null || !isPrepared || eqPreset == 0) return;

        int sessionId = mediaPlayer.getAudioSessionId();
        if (sessionId == 0) return;

        try {
            if (eqPreset == 1) {
                // Bass Boost / DJ
                bassBoost = new BassBoost(0, sessionId);
                if (bassBoost.getStrengthSupported()) {
                    bassBoost.setStrength((short) 850);
                }
                bassBoost.setEnabled(true);

                equalizer = new Equalizer(0, sessionId);
                short bands = equalizer.getNumberOfBands();
                short[] range = equalizer.getBandLevelRange();
                short maxLevel = range[1];
                if (bands >= 5) {
                    equalizer.setBandLevel((short) 0, (short) (maxLevel * 0.85));
                    equalizer.setBandLevel((short) 1, (short) (maxLevel * 0.55));
                    equalizer.setBandLevel((short) 2, (short) 0);
                    equalizer.setBandLevel((short) 3, (short) (maxLevel * 0.35));
                    equalizer.setBandLevel((short) 4, (short) (maxLevel * 0.65));
                }
                equalizer.setEnabled(true);
            } else if (eqPreset == 2) {
                // Clear Voice (boost vocal midrange, reduce rumble)
                equalizer = new Equalizer(0, sessionId);
                short bands = equalizer.getNumberOfBands();
                short[] range = equalizer.getBandLevelRange();
                short minLevel = range[0];
                short maxLevel = range[1];
                if (bands >= 5) {
                    equalizer.setBandLevel((short) 0, (short) (minLevel * 0.35));
                    equalizer.setBandLevel((short) 1, (short) (maxLevel * 0.25));
                    equalizer.setBandLevel((short) 2, (short) (maxLevel * 0.70));
                    equalizer.setBandLevel((short) 3, (short) (maxLevel * 0.60));
                    equalizer.setBandLevel((short) 4, (short) (maxLevel * 0.15));
                }
                equalizer.setEnabled(true);
            } else if (eqPreset == 3) {
                // Loudness boost
                loudnessEnhancer = new LoudnessEnhancer(sessionId);
                loudnessEnhancer.setTargetGain(700); // +7 dB clean boost
                loudnessEnhancer.setEnabled(true);
            }
        } catch (Exception e) {
            DiagnosticLogger.logError("AudioFX", "Device fallback: " + e.getMessage());
            releaseAudioEffects();
        }
    }

    private void releaseAudioEffects() {
        try { if (bassBoost != null) { bassBoost.release(); } } catch (Exception ignored) {}
        try { if (equalizer != null) { equalizer.release(); } } catch (Exception ignored) {}
        try { if (loudnessEnhancer != null) { loudnessEnhancer.release(); } } catch (Exception ignored) {}
        bassBoost = null;
        equalizer = null;
        loudnessEnhancer = null;
    }

    private void updateModeStatusText() {
        if (tvPlayerModeStatus == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append(speeds[speedIndex]).append("x");
        if (repeatMode != 0) sb.append(" • ").append(repeatModeLabel(repeatMode));
        if (eqPreset != 0) sb.append(" • ").append(eqPresetLabel(eqPreset));
        if (sleepTimerMinutes > 0 && sleepTimerEndMs > System.currentTimeMillis()) {
            sb.append(" • Timer ").append(sleepTimerMinutes).append("m");
        }
        sb.append(" • Double tap to Play/Pause");
        tvPlayerModeStatus.setText(sb.toString());
    }

    // ==================== SURFACE & MEDIA LIFECYCLE ====================

    @Override
    public void surfaceCreated(@NonNull SurfaceHolder holder) {
        surfaceReady = true;
        loadCurrentTrack();
    }

    @Override
    public void surfaceChanged(@NonNull SurfaceHolder holder, int format, int width, int height) {
        adjustVideoAspectRatio();
    }

    @Override
    public void surfaceDestroyed(@NonNull SurfaceHolder holder) {
        surfaceReady = false;
    }

    private void loadCurrentTrack() {
        releasePlayer();
        File file = new File(playlist.get(currentIndex));
        if (!file.exists()) {
            toastAndSpeak("File not found");
            return;
        }

        tvMediaTitle.setText(file.getName());
        tvMediaTitle.setContentDescription("Now playing: " + file.getName());
        tvAudioFileName.setText(file.getName());
        tvAudioFileMeta.setText("Track " + (currentIndex + 1) + " of " + playlist.size()
                + " • " + FileUtils.formatSize(file.length()));

        try {
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(file.getAbsolutePath());
            if (isVideo && surfaceReady) {
                mediaPlayer.setDisplay(videoSurfaceView.getHolder());
            }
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
                DiagnosticLogger.logOk("MediaPlayer", "Playing " + file.getName()
                        + " (" + FileUtils.formatDuration(dur) + ", step=" + formatStepLabel(calculateDurationStepMs(dur)) + ")");
                speak("Playing " + file.getName());
            });
            mediaPlayer.setOnCompletionListener(mp -> {
                if (repeatMode == 1) {
                    // Repeat One: loop current file
                    mp.seekTo(0);
                    mp.start();
                    updatePlayStateUi();
                } else if (currentIndex < playlist.size() - 1) {
                    playNext();
                } else if (repeatMode == 2 && !playlist.isEmpty()) {
                    // Repeat All: loop back to first track
                    currentIndex = 0;
                    loadCurrentTrack();
                } else {
                    updatePlayStateUi();
                    speak("Playback finished");
                }
            });
            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                DiagnosticLogger.logError("MediaPlayer", "Error playing " + file.getName() + " code=" + what);
                toastAndSpeak("Cannot play this media format");
                return true;
            });
            mediaPlayer.prepareAsync();
        } catch (Exception e) {
            DiagnosticLogger.logError("MediaPlayer", file.getName() + " -> " + e.getMessage());
            toastAndSpeak("Playback error: " + e.getMessage());
        }
    }

    private void adjustVideoAspectRatio() {
        if (!isVideo || mediaPlayer == null || !isPrepared) return;
        int vw = mediaPlayer.getVideoWidth();
        int vh = mediaPlayer.getVideoHeight();
        int sw = mediaStage.getWidth();
        int sh = mediaStage.getHeight();
        if (vw <= 0 || vh <= 0 || sw <= 0 || sh <= 0) return;

        ViewGroup.LayoutParams lp = videoSurfaceView.getLayoutParams();
        if (videoFullScreenFit) {
            lp.width = sw;
            lp.height = sh;
        } else {
            float videoRatio = (float) vw / (float) vh;
            float stageRatio = (float) sw / (float) sh;
            if (videoRatio > stageRatio) {
                lp.width = sw;
                lp.height = (int) (sw / videoRatio);
            } else {
                lp.height = sh;
                lp.width = (int) (sh * videoRatio);
            }
        }
        videoSurfaceView.setLayoutParams(lp);
    }

    private void togglePlayPause() {
        if (mediaPlayer == null || !isPrepared) return;
        if (mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
            DiagnosticLogger.logBtn("MediaPlayer > Center DoubleTap Pause");
            speak("Paused");
        } else {
            mediaPlayer.start();
            DiagnosticLogger.logBtn("MediaPlayer > Center DoubleTap Play");
            speak("Playing");
        }
        updatePlayStateUi();
    }

    private void updatePlayStateUi() {
        boolean playing = mediaPlayer != null && isPrepared && mediaPlayer.isPlaying();
        if (tvCenterStateBadge != null) {
            tvCenterStateBadge.setText(playing ? "PLAYING" : "PAUSED");
        }
        mediaStage.setContentDescription((playing ? "Playing. Double tap to pause." : "Paused. Double tap to play.")
                + " Swipe up or down to seek.");
    }

    private void playPrevious() {
        DiagnosticLogger.logBtn("MediaPlayer > Previous");
        if (currentIndex > 0) {
            currentIndex--;
            loadCurrentTrack();
        } else if (repeatMode == 2 && playlist.size() > 1) {
            currentIndex = playlist.size() - 1;
            loadCurrentTrack();
        } else if (mediaPlayer != null && isPrepared) {
            mediaPlayer.seekTo(0);
            speak("Restarted from beginning");
        }
    }

    private void playNext() {
        DiagnosticLogger.logBtn("MediaPlayer > Next");
        if (currentIndex < playlist.size() - 1) {
            currentIndex++;
            loadCurrentTrack();
        } else if (repeatMode == 2 && playlist.size() > 1) {
            currentIndex = 0;
            loadCurrentTrack();
        } else {
            toastAndSpeak("This is the last item");
        }
    }

    private void applyPlaybackSpeed() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && mediaPlayer != null && isPrepared) {
            try {
                boolean wasPlaying = mediaPlayer.isPlaying();
                PlaybackParams params = mediaPlayer.getPlaybackParams();
                params.setSpeed(speeds[speedIndex]);
                mediaPlayer.setPlaybackParams(params);
                if (!wasPlaying) mediaPlayer.pause();
            } catch (Exception ignored) {
            }
        }
    }

    private void updateTimeTexts(int pos, int dur, boolean updateA11yDesc) {
        String elapsed = FileUtils.formatDuration(pos);
        String total = FileUtils.formatDuration(dur);
        tvElapsedTime.setText(elapsed);
        tvTotalTime.setText(total);
        tvTimeSummary.setText(elapsed + " / " + total);
        if (updateA11yDesc) {
            tvTimeSummary.setContentDescription("Played " + FileUtils.formatSpokenDuration(pos)
                    + " of total " + FileUtils.formatSpokenDuration(dur));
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

    private void toastAndSpeak(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        speak(msg);
    }

    private void speak(String msg) {
        if (mediaRoot != null) mediaRoot.announceForAccessibility(msg);
    }
}

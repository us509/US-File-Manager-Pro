package com.usman.usfilemanagerpro;

import android.annotation.SuppressLint;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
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

    private LinearLayout mediaRoot;
    private TextView tvMediaTitle;
    private Button btnMediaSpeed;
    private FrameLayout mediaStage;
    private SurfaceView videoSurfaceView;
    private LinearLayout audioInfoCard;
    private TextView tvAudioFileName;
    private TextView tvAudioFileMeta;
    private TextView tvElapsedTime;
    private TextView tvTimeSummary;
    private TextView tvTotalTime;
    private SeekBar mediaSeekBar;
    private Button btnPrev, btnPlayPause, btnNext;

    private ArrayList<String> playlist = new ArrayList<>();
    private int currentIndex = 0;
    private boolean isVideo = false;
    private boolean surfaceReady = false;
    private boolean isPrepared = false;
    private boolean userTracking = false;

    private final float[] speeds = {0.5f, 1.0f, 1.25f, 1.5f, 2.0f};
    private int speedIndex = 1;

    private MediaPlayer mediaPlayer;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable progressUpdater = new Runnable() {
        @Override
        public void run() {
            if (mediaPlayer != null && isPrepared) {
                try {
                    int pos = mediaPlayer.getCurrentPosition();
                    int dur = mediaPlayer.getDuration();
                    if (!userTracking) {
                        mediaSeekBar.setMax(Math.max(1, dur));
                        mediaSeekBar.setProgress(pos);
                    }
                    updateTimeTexts(pos, dur);
                } catch (Exception ignored) {
                }
            }
            handler.postDelayed(this, 500);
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

        ImageButton btnBack = findViewById(R.id.btnMediaBack);
        tvMediaTitle = findViewById(R.id.tvMediaTitle);
        btnMediaSpeed = findViewById(R.id.btnMediaSpeed);
        mediaStage = findViewById(R.id.mediaStage);
        videoSurfaceView = findViewById(R.id.videoSurfaceView);
        audioInfoCard = findViewById(R.id.audioInfoCard);
        tvAudioFileName = findViewById(R.id.tvAudioFileName);
        tvAudioFileMeta = findViewById(R.id.tvAudioFileMeta);
        tvElapsedTime = findViewById(R.id.tvElapsedTime);
        tvTimeSummary = findViewById(R.id.tvTimeSummary);
        tvTotalTime = findViewById(R.id.tvTotalTime);
        mediaSeekBar = findViewById(R.id.mediaSeekBar);

        btnPrev = findViewById(R.id.btnMediaPrev);
        btnPlayPause = findViewById(R.id.btnMediaPlayPause);
        btnNext = findViewById(R.id.btnMediaNext);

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

        btnMediaSpeed.setOnClickListener(v -> cycleSpeed());
        btnPrev.setOnClickListener(v -> playPrevious());
        btnNext.setOnClickListener(v -> playNext());
        btnPlayPause.setOnClickListener(v -> togglePlayPause());

        setupStepByStepAccessibleControls();

        if (!isVideo) {
            loadCurrentTrack();
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupStepByStepAccessibleControls() {
        mediaSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && mediaPlayer != null && isPrepared) {
                    mediaPlayer.seekTo(progress);
                    int dur = mediaPlayer.getDuration();
                    updateTimeTexts(progress, dur);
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

        // Attach swipe-up/swipe-down seek delegate to SeekBar AND to Prev/PlayPause/Next buttons!
        // Result: Swiping up/down ANYWHERE on playback controls seeks the CURRENT audio/video step-by-step.
        // Changing track ONLY happens on explicit tap / double-tap of Previous or Next!
        AccessibilityDelegateCompat seekBarDelegate = createStepSeekDelegate(true);
        AccessibilityDelegateCompat buttonSeekDelegate = createStepSeekDelegate(false);

        ViewCompat.setAccessibilityDelegate(mediaSeekBar, seekBarDelegate);
        ViewCompat.setAccessibilityDelegate(btnPrev, buttonSeekDelegate);
        ViewCompat.setAccessibilityDelegate(btnPlayPause, buttonSeekDelegate);
        ViewCompat.setAccessibilityDelegate(btnNext, buttonSeekDelegate);

        // Also guard physical vertical swipe on Prev/Next buttons so swipe seeks current track instead of triggering click
        attachVerticalSwipeGuard(btnPrev);
        attachVerticalSwipeGuard(btnPlayPause);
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
                    if (mediaPlayer != null && isPrepared) {
                        int pos = mediaPlayer.getCurrentPosition();
                        int dur = Math.max(1, mediaPlayer.getDuration());
                        info.setRangeInfo(AccessibilityNodeInfoCompat.RangeInfoCompat.obtain(
                                AccessibilityNodeInfoCompat.RangeInfoCompat.RANGE_TYPE_INT, 0, dur, pos));
                        info.setContentDescription("Playback position, "
                                + FileUtils.formatSpokenDuration(pos) + " of "
                                + FileUtils.formatSpokenDuration(dur));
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
                            // Swipe up (negative dy) = seek forward, Swipe down (positive dy) = seek backward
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
        int stepMs = Math.max(5000, Math.min(30000, dur / 20));
        int target = forward ? Math.min(dur, cur + stepMs) : Math.max(0, cur - stepMs);
        mediaPlayer.seekTo(target);
        mediaSeekBar.setProgress(target);
        updateTimeTexts(target, dur);
        DiagnosticLogger.logBtn("MediaPlayer > StepSeek " + (forward ? "+" : "-") + (stepMs / 1000) + "s");
        speak((forward ? "Forward, " : "Backward, ")
                + FileUtils.formatSpokenDuration(target) + " of " + FileUtils.formatSpokenDuration(dur));
    }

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
                int dur = mp.getDuration();
                mediaSeekBar.setMax(Math.max(1, dur));
                mediaSeekBar.setKeyProgressIncrement(Math.max(5000, Math.min(30000, Math.max(1, dur) / 20)));
                mediaSeekBar.setProgress(0);
                updateTimeTexts(0, dur);
                if (isVideo) adjustVideoAspectRatio();
                applyPlaybackSpeed();
                mp.start();
                updatePlayPauseButton();
                handler.removeCallbacks(progressUpdater);
                handler.post(progressUpdater);
                DiagnosticLogger.logOk("MediaPlayer", "Playing " + file.getName()
                        + " (" + FileUtils.formatDuration(dur) + ")");
                speak("Playing " + file.getName());
            });
            mediaPlayer.setOnCompletionListener(mp -> {
                if (currentIndex < playlist.size() - 1) {
                    playNext();
                } else {
                    updatePlayPauseButton();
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

        float videoRatio = (float) vw / (float) vh;
        float stageRatio = (float) sw / (float) sh;
        ViewGroup.LayoutParams lp = videoSurfaceView.getLayoutParams();
        if (videoRatio > stageRatio) {
            lp.width = sw;
            lp.height = (int) (sw / videoRatio);
        } else {
            lp.height = sh;
            lp.width = (int) (sh * videoRatio);
        }
        videoSurfaceView.setLayoutParams(lp);
    }

    private void togglePlayPause() {
        if (mediaPlayer == null || !isPrepared) return;
        if (mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
            DiagnosticLogger.logBtn("MediaPlayer > Pause");
            speak("Paused");
        } else {
            mediaPlayer.start();
            DiagnosticLogger.logBtn("MediaPlayer > Play");
            speak("Playing");
        }
        updatePlayPauseButton();
    }

    private void updatePlayPauseButton() {
        boolean playing = mediaPlayer != null && isPrepared && mediaPlayer.isPlaying();
        btnPlayPause.setText(playing ? "Pause" : "Play");
        btnPlayPause.setContentDescription(playing ? "Pause" : "Play");
    }

    private void playPrevious() {
        DiagnosticLogger.logBtn("MediaPlayer > Previous");
        if (currentIndex > 0) {
            currentIndex--;
            loadCurrentTrack();
        } else {
            if (mediaPlayer != null && isPrepared) {
                mediaPlayer.seekTo(0);
                speak("Restarted from beginning");
            }
        }
    }

    private void playNext() {
        DiagnosticLogger.logBtn("MediaPlayer > Next");
        if (currentIndex < playlist.size() - 1) {
            currentIndex++;
            loadCurrentTrack();
        } else {
            toastAndSpeak("This is the last item");
        }
    }

    private void cycleSpeed() {
        speedIndex = (speedIndex + 1) % speeds.length;
        float speed = speeds[speedIndex];
        btnMediaSpeed.setText(speed + "x");
        applyPlaybackSpeed();
        DiagnosticLogger.logBtn("MediaPlayer > Speed " + speed + "x");
        speak("Playback speed " + speed + "x");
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

    private void updateTimeTexts(int pos, int dur) {
        String elapsed = FileUtils.formatDuration(pos);
        String total = FileUtils.formatDuration(dur);
        tvElapsedTime.setText(elapsed);
        tvTotalTime.setText(total);
        tvTimeSummary.setText(elapsed + " / " + total);
        tvTimeSummary.setContentDescription("Played " + FileUtils.formatSpokenDuration(pos)
                + " of total " + FileUtils.formatSpokenDuration(dur));
        mediaSeekBar.setContentDescription("Playback position, "
                + FileUtils.formatSpokenDuration(pos) + " of "
                + FileUtils.formatSpokenDuration(dur));
    }

    private void releasePlayer() {
        handler.removeCallbacks(progressUpdater);
        isPrepared = false;
        if (mediaPlayer != null) {
            try {
                mediaPlayer.stop();
            } catch (Exception ignored) {
            }
            try {
                mediaPlayer.release();
            } catch (Exception ignored) {
            }
            mediaPlayer = null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (isVideo && mediaPlayer != null && isPrepared && mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
            updatePlayPauseButton();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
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

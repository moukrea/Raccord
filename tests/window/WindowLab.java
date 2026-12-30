package dev.cadence.tv;

import android.app.Activity;
import android.media.MediaCodec;
import android.media.MediaFormat;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;

/** Exercises production lifecycle, preferences and debounce on a real Android Window. */
public final class WindowLab extends Activity implements SurfaceHolder.Callback, Runnable {
    private static final String TAG = "CadenceWindowLab";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private MediaCodec codec;
    private MediaSession session;
    private SurfaceHolder surface;
    private final MediaCodec.BufferInfo buffer = new MediaCodec.BufferInfo();
    private final MediaFormat video = MediaFormat.createVideoFormat("video/avc", 640, 360);
    private int original, requested, stage, frame;
    private long since;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        SurfaceView view = new SurfaceView(this);
        view.getHolder().addCallback(this);
        setContentView(view);
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        surface = holder;
        original = preference();
        requested = getWindowManager().getDefaultDisplay().getMode().getModeId();
        if (original == requested) throw new AssertionError("AVD already has this preference");
        try {
            codec = MediaCodec.createDecoderByType("video/avc");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        session = new MediaSession(this, "window-lab");
        startSample();
        ui.post(this);
    }

    private int preference() { return getWindow().getAttributes().preferredDisplayModeId; }

    private void state(int state) {
        Playback.state(session, new PlaybackState.Builder().setState(state, 0, 1).build());
    }

    private void startSample() {
        Playback.configured(codec, video, surface.getSurface());
        Playback.started(codec);
        state(PlaybackState.STATE_PLAYING);
        since = SystemClock.uptimeMillis();
        frame = 0;
    }

    private void sendPts() {
        for (int i = 0; i < 3; i++) {
            buffer.presentationTimeUs = Math.round(frame++ * 1001000.0 / 24);
            Playback.output(codec, 0, buffer);
            Playback.rendered(codec, 0, true);
        }
    }

    private void step(String result) {
        Log.i(TAG, result);
        stage++;
        since = SystemClock.uptimeMillis();
    }

    @Override public void run() {
        long elapsed = SystemClock.uptimeMillis() - since;
        if (elapsed > 18000) throw new AssertionError("Timeout at stage " + stage);
        if (stage == 0 || stage == 3 || stage == 4) sendPts();
        if (stage == 0 && preference() == requested) {
            state(PlaybackState.STATE_PAUSED);
            step("Requested the available ID");
        } else if (stage == 1) {
            if (preference() != requested) throw new AssertionError("Lost preference on pause");
            if (elapsed > 6200) {
                Playback.ended(codec);
                state(PlaybackState.STATE_STOPPED);
                step("Kept preference while paused");
            }
        } else if (stage == 2 && preference() == original) {
            step("Restored after stop");
            startSample();
        } else if (stage == 3 && preference() == requested) {
            var p = getWindow().getAttributes();
            p.preferredDisplayModeId = original;
            getWindow().setAttributes(p);
            step("Player took over");
        } else if (stage == 4) {
            if (preference() != original) throw new AssertionError("Overrode the player");
            if (elapsed > 2800) {
                step("PASS");
                finish();
                return;
            }
        }
        ui.postDelayed(this, 80);
    }

    @Override public void surfaceDestroyed(SurfaceHolder h) {
        ui.removeCallbacks(this);
        if (codec != null) {
            Playback.ended(codec);
            codec.release();
        }
        if (session != null) {
            Playback.closed(session);
            session.release();
        }
    }

    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int height) {}
}

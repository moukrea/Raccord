package com.bamtechmedia.dominguez.player.ui.playback;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.SurfaceView;
import android.widget.FrameLayout;
import dev.cadence.tv.Playback;

/** A real second window, a simulated mode inventory and an opaque dummy request. */
public final class PlaybackActivity extends Activity {
    private static int attempts;
    private static int forwards;
    private long started;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Object request = new Object();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        started = SystemClock.uptimeMillis();
        if (++attempts > 2 || getIntent().getIntExtra("lab",0) != 17) {
            throw new AssertionError("Wrong launch");
        }
        PlayerView view = new PlayerView();
        setContentView(view);
        Playback.attach(view,request);
    }

    public final class PlayerView extends FrameLayout {
        PlayerView() {
            super(PlaybackActivity.this);
            SurfaceView surface = new SurfaceView(getContext());
            surface.setId(getResources().getIdentifier("surfaceView","id",getPackageName()));
            addView(surface);
        }

        public void setRequest(Object value) {
            if (value != request || ++forwards != attempts) throw new AssertionError("Changed or repeated request");
            if (attempts == 1) {
                ui.postDelayed(() -> Playback.variantRate(23.97), 1500);
            } else {
                if (SystemClock.uptimeMillis() - started < 2600 || !hasWindowFocus() ||
                        getWindow().getAttributes().preferredDisplayModeId != getDisplay().getMode().getModeId()) {
                    throw new AssertionError("Unsafe launch");
                }
                Playback.variantRate(23.97);
                ui.postDelayed(PlaybackActivity.this::finish, 1250);
            }
        }
    }
}

package com.bamtechmedia.dominguez.main;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.TextView;
import com.bamtechmedia.dominguez.player.ui.playback.PlaybackActivity;

/** Simple detail screen below the synthetic dedicated player. */
public final class MainActivity extends Activity {
    private int visits;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(new TextView(this));
    }

    @Override public void onResume() {
        super.onResume();
        if (++visits == 1) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                Intent launch = new Intent(this,PlaybackActivity.class);
                launch.putExtra("lab",17);
                startActivity(launch);
            }, 900);
        } else if (visits == 3) {
            if (getWindow().getAttributes().preferredDisplayModeId != 0)
                throw new AssertionError("Details kept the movie mode");
            Log.i("RaccordStartTest","PASS Disney");
        }
    }
}

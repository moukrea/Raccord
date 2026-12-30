package dev.cadence.companion;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import dev.cadence.android.DisplayModes;
import dev.cadence.core.Rates;
import dev.cadence.core.Rates.Mode;
import java.util.List;

/** Only consumes the package name carried by a window change, after an explicit opt-in. */
public final class ProfileService extends AccessibilityService {
    private static final String TAG = "CadenceProfiles";
    private static ProfileService connected;
    static String last = "";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ProfileRules.Gate gate = new ProfileRules.Gate();
    private final Runnable tick = this::check;
    private final Runnable verify = this::verify;
    private final BroadcastReceiver sleep = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { leave(); }
    };
    private ProfilePrefs prefs;
    private ModeOverlay overlay;
    private RatePanel panel;
    private int app = -1;
    private double selected;
    private boolean listening;

    static boolean active() { return connected != null; }
    static void dashboard() { if (connected != null) connected.leave(); }

    static void stopProfiles() {
        ProfileService service = connected;
        if (service != null) {
            service.release();
            service.disableSelf();
        }
        last = "Profils arrêtés. Tu peux toujours tester les modes de l’écran.";
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        prefs = new ProfilePrefs(this);
        if (!prefs.consent()) {
            // Opening Android Settings directly isn't equivalent to accepting the disclosure.
            last = "Active les profils depuis Cadence TV pour consulter les accès et donner ton accord.";
            Toast.makeText(this, last, Toast.LENGTH_LONG).show();
            disableSelf();
            return;
        }
        try {
            // AccessibilityService supplies the system-issued token for its own overlay windows.
            overlay = new ModeOverlay(this, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY);
            if (!listening) {
                IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(sleep, filter, RECEIVER_NOT_EXPORTED);
                else registerReceiver(sleep, filter);
                listening = true;
            }
            connected = this;
            last = "Profils actifs. Ouvre une application configurée pour essayer.";
            Log.i(TAG, "Connected");
        } catch (RuntimeException e) {
            release();
            last = "Android n’a pas pu démarrer les profils.";
            disableSelf();
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (connected != this || !prefs.consent() || event == null ||
                event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        // No root node, text, view hierarchy, titles, screenshots or global key events.
        int next = ProfileRules.foreground(event.getPackageName(), getPackageName(), app);
        if (next == app) return;
        leave();
        if (next < 0 || prefs.choice(next) == ProfileRules.OFF) return;
        app = next;
        ui.post(tick);
    }

    private void check() {
        if (app < 0 || connected != this) return;
        try {
            if (!prefs.consent() || !getSystemService(PowerManager.class).isInteractive()) {
                leave();
                return;
            }
            boolean audio = prefs.audio();
            boolean present = !audio || getSystemService(AudioManager.class).isMusicActive();
            int action = gate.tick(SystemClock.uptimeMillis(), audio, present);
            if (action == ProfileRules.Gate.STOP) {
                clear();
            } else if (action == ProfileRules.Gate.START) {
                double choice = prefs.choice(app);
                if (choice == ProfileRules.ASK) offer();
                else if (choice > 0) request(choice);
            }
            // Once engaged, the app-open policy only needs the next window or screen-off event.
            if (app >= 0 && (audio || action != ProfileRules.Gate.START)) {
                ui.postDelayed(tick, 550);
            }
        } catch (RuntimeException e) { failed(e); }
    }

    private void offer() {
        Display display = getSystemService(WindowManager.class).getDefaultDisplay();
        List<ProfileRules.Choice> choices = ProfileRules.supported(
                DisplayModes.of(display.getMode()), DisplayModes.list(display), true);
        if (choices.isEmpty()) {
            last = Targets.NAMES[app] + "  ·  Aucune autre fréquence compatible à cette résolution.";
            Log.i(TAG, "No alternative");
            return;
        }
        panel = new RatePanel(this, app, choices, this::chosen);
        panel.show();
        Log.i(TAG, "Picker opened");
    }

    private void chosen(double fps) {
        if (app < 0 || panel == null || connected != this) return;
        try {
            panel.dismiss();
            panel = null;
            if (fps == 0) {
                last = Targets.NAMES[app] + "  ·  Fréquence conservée.";
                Log.i(TAG, "Picker closed unchanged");
            } else request(fps);
        } catch (RuntimeException e) { failed(e); }
    }

    private void request(double fps) {
        selected = fps;
        String decision = overlay.request(fps, true).get();
        last = Targets.NAMES[app] + "  ·  Profil " + ProfileRules.label(fps) + "\n" + decision;
        Log.i(TAG, "Profile " + (float) fps + " · " + decision);
        if (overlay.owns()) ui.postDelayed(verify, 5500);
    }

    private void verify() {
        if (app < 0 || !overlay.owns()) return;
        try {
            Mode mode = overlay.actual();
            boolean ok = Rates.matches(mode.hz, selected);
            if (!ok) overlay.clear();
            String result = ok ? "Mode confirmé par Android" : "Demande ignorée par Android";
            last = Targets.NAMES[app] + "  ·  Profil " + ProfileRules.label(selected) + "\n"
                    + result + "  ·  " + RateText.hz(mode.hz) + " Hz";
            Log.i(TAG, result);
        } catch (RuntimeException e) { failed(e); }
    }

    private void failed(RuntimeException e) {
        leave();
        last = "Android a refusé la fenêtre ou la demande d’affichage.";
        Log.w(TAG, "Profile unavailable (" + e.getClass().getSimpleName() + ")");
    }

    private void clear() {
        ui.removeCallbacks(verify);
        if (panel != null) panel.dismiss();
        panel = null;
        if (overlay != null) overlay.clear();
        if (selected != 0) Log.i(TAG, "Released profile");
        selected = 0;
    }

    private void leave() {
        ui.removeCallbacks(tick);
        clear();
        gate.reset();
        app = -1;
    }

    private void release() {
        if (connected == this) connected = null;
        leave();
        if (listening) {
            unregisterReceiver(sleep);
            listening = false;
        }
    }

    @Override public void onInterrupt() { leave(); }
    @Override public boolean onUnbind(Intent intent) {
        release();
        return super.onUnbind(intent);
    }
    @Override public void onDestroy() {
        release();
        super.onDestroy();
    }
}

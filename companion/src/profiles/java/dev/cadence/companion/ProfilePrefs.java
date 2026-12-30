package dev.cadence.companion;

import android.content.Context;
import android.content.SharedPreferences;

/** Only configuration is saved. The running app, window events and audio state never go to disk. */
final class ProfilePrefs {
    private final SharedPreferences prefs;

    ProfilePrefs(Context context) {
        prefs = context.getSharedPreferences("profiles", Context.MODE_PRIVATE);
    }

    boolean consent() { return prefs.getBoolean("consent", false); }
    void consent(boolean value) { prefs.edit().putBoolean("consent", value).apply(); }
    boolean audio() { return prefs.getBoolean("audio", true); }
    void audio(boolean value) { prefs.edit().putBoolean("audio", value).apply(); }

    double choice(int app) {
        return ProfileRules.parse(prefs.getString(Targets.IDS[app], "ask"));
    }

    void choice(int app, double value) {
        prefs.edit().putString(Targets.IDS[app], ProfileRules.encode(value)).apply();
    }

}

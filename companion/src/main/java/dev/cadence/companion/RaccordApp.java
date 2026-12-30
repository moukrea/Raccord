package dev.cadence.companion;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.util.Log;
import dev.cadence.copy.Words;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Resolve the same language for activities, background jobs and local copy errors. */
public final class RaccordApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        applyLanguage(this);
    }

    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        applyLanguage(this);
    }

    static void applyLanguage(Context context) {
        String choice = context.getSharedPreferences("cadence", MODE_PRIVATE).getString("language", "system");
        String language = "system".equals(choice)
                ? context.getResources().getConfiguration().getLocales().get(0).getLanguage() : choice;
        if ("fr".equals(language) == Words.french()) return;
        Map<String, String> table = new HashMap<>();
        if ("fr".equals(language)) {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(
                    context.getAssets().open("fr.json"), StandardCharsets.UTF_8))) {
                StringBuilder data = new StringBuilder();
                String line;
                while ((line = in.readLine()) != null) data.append(line);
                JSONObject json = new JSONObject(data.toString());
                for (Iterator<String> it = json.keys(); it.hasNext();) {
                    String key = it.next();
                    table.put(key, json.getString(key));
                }
            } catch (IOException | JSONException e) {
                Log.w("Raccord", "Using the English labels");
                table = Collections.emptyMap();
            }
        }
        Words.use(table);
    }
}

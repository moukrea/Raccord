package com.amazon.ignitionshared;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

/** Only the test APK can call this provider. The real manager is never touched. */
public final class Settings extends ContentProvider {
    static boolean resume, filter;
    static int hidden;

    @Override public Bundle call(String method, String argument, Bundle extras) {
        if (!"switches".equals(method)) throw new AssertionError(method);
        Bundle flags = new Bundle();
        flags.putBoolean("automatic", true);
        flags.putBoolean("resume", resume);
        flags.putBoolean("catalogue", filter);
        flags.putInt("hidden", hidden);
        return flags;
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] args, String order) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] args) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] args) { return 0; }
}

package dev.cadence.companion;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class InstallResult extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        CopyWork.received(c, i);
    }
}

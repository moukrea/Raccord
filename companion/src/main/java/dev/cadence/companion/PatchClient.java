package dev.cadence.companion;

import static dev.cadence.copy.Words.tr;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.ParcelFileDescriptor;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Conversations with the separately installed, permissionless Morphe module. Worker threads only. */
final class PatchClient {
    static final String MODULE = "dev.cadence.addon";
    static final int CHECK = 1, LIST = 2, APPLY = 3;
    private static final ComponentName SERVICE = new ComponentName(MODULE, MODULE + ".PatchService");

    static boolean sameSigner(Context c) {
        return c.getPackageManager().checkSignatures(c.getPackageName(), MODULE) == PackageManager.SIGNATURE_MATCH;
    }

    static boolean ready(Context c) {
        return requiredAction(c).isEmpty();
    }

    // A selected source survives app upgrades. Only its helper needs to
    // match the current release. Built-in patches work without the helper.
    static String requiredAction(Context c) {
        PackageInfo here = PlayerState.find(c, c.getPackageName()), module = PlayerState.find(c, MODULE);
        if (module == null) return tr("Install patch module");
        if (!sameSigner(c)) return tr("Morphe sources and patches");
        return here != null && PlayerState.code(here) == PlayerState.code(module)
                && here.versionName != null && here.versionName.equals(module.versionName)
                ? "" : tr("Update patch module");
    }

    private static final class Connection implements ServiceConnection {
        final ArrayBlockingQueue<Messenger> service = new ArrayBlockingQueue<>(1);
        final ArrayBlockingQueue<Bundle> replies = new ArrayBlockingQueue<>(1);
        final AtomicBoolean closed = new AtomicBoolean();
        final CountDownLatch exited = new CountDownLatch(1);
        final Messenger response = new Messenger(new Handler(Looper.getMainLooper(), message -> {
            Bundle data = message.getData();
            if (closed.get() || !replies.offer(data)) discard(data);
            return true;
        }));

        @Override public void onServiceConnected(ComponentName name, IBinder channel) {
            if (!name.equals(SERVICE)) return;
            try { channel.linkToDeath(exited::countDown, 0); }
            catch (android.os.RemoteException e) { exited.countDown(); return; }
            service.offer(new Messenger(channel));
        }
        @Override public void onServiceDisconnected(ComponentName name) { replies.offer(new Bundle()); }
        @Override public void onBindingDied(ComponentName name) { replies.offer(new Bundle()); }
        @Override public void onNullBinding(ComponentName name) { replies.offer(new Bundle()); }

        static void discard(Bundle reply) {
            if (reply == null) return;
            try {
                ParcelFileDescriptor fd = reply.getParcelable("output");
                if (fd != null) fd.close();
            } catch (Exception ignored) {}
        }
    }

    private static String abi(PlayerState target) throws Exception {
        for (File file : target.inputs()) {
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file)) {
                java.util.Enumeration<? extends java.util.zip.ZipEntry> all = zip.entries();
                while (all.hasMoreElements()) {
                    String name = all.nextElement().getName();
                    if (name.startsWith("lib/arm64-v8a/")) return "ARM64_V8A";
                    if (name.startsWith("lib/armeabi-v7a/")) return "ARMEABI_V7A";
                    if (name.startsWith("lib/x86_64/")) return "X86_64";
                    if (name.startsWith("lib/x86/")) return "X86";
                }
            }
        }
        return "UNIVERSAL";
    }

    private static void sendFile(Bundle data, String key, File file, List<ParcelFileDescriptor> open) throws IOException {
        ParcelFileDescriptor fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        open.add(fd);
        data.putParcelable(key, fd);
    }

    static synchronized JSONObject run(Context context, int job, PlayerState player, List<PatchStore.Source> sources,
                          File base, File output) throws Exception {
        if (Looper.getMainLooper().isCurrentThread()) throw new IllegalStateException("Use a worker");
        Context c = context.getApplicationContext();
        if (!ready(c)) throw new IOException(tr("Install the matching patch module in Morphe patches first."));
        Connection conn = new Connection();
        List<ParcelFileDescriptor> open = new ArrayList<>();
        Intent request = new Intent().setComponent(SERVICE);
        Handler ui = new Handler(Looper.getMainLooper());
        if (!c.bindService(request, conn, Context.BIND_AUTO_CREATE)) throw failed();
        try {
            Messenger channel = conn.service.poll(15, TimeUnit.SECONDS);
            if (channel == null || !ready(c)) throw failed();
            Message message = Message.obtain(null, job);
            message.replyTo = conn.response;
            Bundle data = new Bundle();
            JSONArray items = new JSONArray();
            for (PatchStore.Source source : sources) {
                sendFile(data, "source" + items.length(), source.file, open);
                items.put(source.asJson());
            }
            JSONObject spec = new JSONObject().put("sources", items);
            if (player != null) {
                spec.put("id", player.app.original).put("version", PlayerState.version(player.source))
                        .put("code", player.officialVersion).put("certificate", player.app.publisher)
                        .put("abi", abi(player));
            }
            if (job == APPLY) sendFile(data, "base", base, open);
            data.putString("spec", spec.toString());
            message.setData(data);
            channel.send(message);
            Bundle result = conn.replies.poll(job == APPLY ? 240 : 45, TimeUnit.SECONDS);
            if (result == null) throw failed();
            try {
                if (result.containsKey("error")) {
                    switch (result.getString("error", "")) {
                        case "verify": throw new IOException(tr("Invalid, unsigned or incompatible Morphe bundle."));
                        case "list": throw new IOException(tr("Could not read the patches in this bundle."));
                        case "memory": throw new IOException(tr("Not enough memory. Deselect extra patches and retry."));
                        default: throw new IOException(tr("Morphe could not apply this selection. Check the player version or remove a patch."));
                    }
                }
                String answer = result.getString("result");
                if (answer == null || answer.length() > 98304) throw failed();
                if (job == APPLY) {
                    ParcelFileDescriptor handle = result.getParcelable("output");
                    if (handle == null || handle.getStatSize() < 1 || handle.getStatSize() > (256L << 20)) throw failed();
                    try (FileInputStream input = new ParcelFileDescriptor.AutoCloseInputStream(handle);
                         FileOutputStream out = new FileOutputStream(output)) {
                        ReleaseInfo.copy(input, out, 256L << 20);
                    }
                }
                return new JSONObject(answer);
            } finally { Connection.discard(result); }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException();
        } finally {
            for (ParcelFileDescriptor fd : open) try { fd.close(); } catch (IOException ignored) {}
            conn.closed.set(true);
            ui.post(() -> Connection.discard(conn.replies.poll()));
            c.unbindService(conn);
            try { conn.exited.await(2, TimeUnit.SECONDS); }
            catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
        }
    }

    private static IOException failed() {
        return new IOException(tr("The patch module stopped or timed out. Reopen Morphe patches and try again."));
    }
}

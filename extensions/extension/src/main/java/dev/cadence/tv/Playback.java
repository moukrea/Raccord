package dev.cadence.tv;

import android.media.MediaCodec;
import android.media.MediaFormat;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.util.Log;
import android.view.Surface;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

import dev.cadence.core.Rates;
import dev.cadence.core.Timeline;

/**
 * Entry points inserted alongside Android framework calls. Only format metadata, surface
 * identity and presentation times are used. No sample bytes or DRM objects are read.
 */
public final class Playback {
    static final String TAG = "CadenceTV";
    private static final WeakHashMap<MediaCodec, Stream> streams = new WeakHashMap<>();
    private static final WeakHashMap<Surface, Double> hints = new WeakHashMap<>();
    private static final WeakHashMap<MediaSession, Integer> sessions = new WeakHashMap<>();
    private static boolean failed;
    private static long lastStop;
    private static long lastRender;

    private Playback() {}

    private static final class Stream {
        WeakReference<Surface> surface;
        final Timeline pts = new Timeline();
        final Timeline shown = new Timeline();
        double nominal;
        long render, lastShown, lastOutput;
        boolean started;
        boolean observed;
        boolean tunnelled;

        Stream(Surface target, MediaFormat format) {
            surface = new WeakReference<>(target);
            nominal = fps(format);
            tunnelled = format.containsKey("audio-session-id")
                    || (format.containsKey("feature-tunneled-playback") && format.getFeatureEnabled("tunneled-playback"));
        }

        boolean hasPresented(long now) { return shown.rate() != 0 && now - lastShown < 1600; }
        boolean hasOutput(long now) { return pts.rate() != 0 && now - lastOutput < 1600; }

        double rate(Surface target, long now) {
            if (hasPresented(now)) return shown.rate();
            if (hasOutput(now)) return pts.rate();
            Double known = hints.get(target);
            // Once actual timestamps arrive, never fall back to a rounded metadata value
            // during startup, after a seek or on a variable-rate stream.
            return known != null ? known : observed ? 0 : nominal;
        }
    }

    private static double fps(MediaFormat f) {
        if (f == null || !f.containsKey(MediaFormat.KEY_FRAME_RATE)) return 0;
        try {
            return Rates.canonical(f.getFloat(MediaFormat.KEY_FRAME_RATE));
        } catch (ClassCastException e) {
            return Rates.canonical(f.getInteger(MediaFormat.KEY_FRAME_RATE));
        }
    }

    private static void warn(Throwable error) {
        if (!failed) {
            failed = true;
            Log.w(TAG, "Observer skipped an event (" + error.getClass().getSimpleName() + ")");
        }
    }

    public static synchronized void configured(MediaCodec c, MediaFormat f, Surface s) {
        try {
            streams.remove(c);
            if (s == null || f == null) return;
            String mime = f.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("video/")) streams.put(c, new Stream(s, f));
        } catch (RuntimeException | LinkageError e) { warn(e); }
    }

    public static synchronized void started(MediaCodec c) {
        try {
            Stream stream = streams.get(c);
            if (stream != null) stream.started = true;
        } catch (RuntimeException | LinkageError e) { warn(e); }
    }

    public static synchronized void surface(MediaCodec c, Surface s) {
        try {
            Stream stream = streams.get(c);
            if (stream == null) return;
            hints.remove(stream.surface.get());
            stream.surface = new WeakReference<>(s);
            stream.render = 0;
        } catch (RuntimeException | LinkageError e) { warn(e); }
    }

    public static synchronized void format(MediaCodec c, MediaFormat f) {
        try {
            Stream stream = streams.get(c);
            if (stream != null) {
                double next = fps(f);
                if (next != 0) stream.nominal = next;
            }
        } catch (RuntimeException | LinkageError e) { warn(e); }
    }

    // Only the original Android call can block or throw to the player. Never hold our lock across it.
    public static int dequeue(MediaCodec codec, MediaCodec.BufferInfo info, long timeoutUs) {
        int index = codec.dequeueOutputBuffer(info, timeoutUs);
        if (index >= 0) output(codec, index, info);
        return index;
    }

    public static synchronized void output(MediaCodec c, int index, MediaCodec.BufferInfo info) {
        try {
            Stream stream = streams.get(c);
            if (stream != null && index >= 0 && info != null &&
                    (info.flags & (MediaCodec.BUFFER_FLAG_CODEC_CONFIG | MediaCodec.BUFFER_FLAG_END_OF_STREAM)) == 0) {
                stream.observed = true;
                stream.lastOutput = SystemClock.uptimeMillis();
                stream.pts.add(info.presentationTimeUs);
            }
        } catch (RuntimeException | LinkageError e) { warn(e); }
    }

    public static synchronized void rendered(MediaCodec c, int index, boolean render) {
        if (!render) return;
        try {
            Stream stream = streams.get(c);
            if (stream != null) lastRender = stream.render = SystemClock.uptimeMillis();
        } catch (RuntimeException | LinkageError e) { warn(e); }
    }

    public static void rendered(MediaCodec c, int index, long timeNs) {
        // timeNs is the release clock, often aligned to the current display. Never infer fps from it.
        rendered(c, index, true);
    }

    public static synchronized void presented(MediaCodec c, long ptsUs) {
        try {
            Stream stream = streams.get(c);
            if (stream == null || ptsUs == Long.MAX_VALUE) return;
            stream.observed = true;
            stream.shown.add(ptsUs);
            lastRender = stream.render = stream.lastShown = SystemClock.uptimeMillis();
        } catch (RuntimeException | LinkageError e) { warn(e); }
    }

    public static synchronized void flushed(MediaCodec c) {
        try {
            Stream stream = streams.get(c);
            if (stream == null) return;
            stream.pts.reset();
            stream.shown.reset();
            stream.render = 0;
        } catch (RuntimeException | LinkageError e) { warn(e); }
    }

    public static synchronized void ended(MediaCodec c) {
        try {
            Stream stream = streams.remove(c);
            if (stream != null) hints.remove(stream.surface.get());
        } catch (RuntimeException | LinkageError e) { warn(e); }
    }

    public static synchronized void hint(Surface surface, float fps, int compatibility) {
        try {
            double rate = Rates.canonical(fps);
            if (surface != null && rate != 0 && compatibility == Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE) {
                hints.put(surface, rate);
            } else {
                hints.remove(surface);
            }
        } catch (RuntimeException | LinkageError e) { warn(e); }
    }

    public static synchronized void state(MediaSession session, PlaybackState state) {
        try {
            int value = state == null ? PlaybackState.STATE_NONE : state.getState();
            sessions.put(session, value);
            if (value == PlaybackState.STATE_STOPPED || value == PlaybackState.STATE_NONE
                    || value == PlaybackState.STATE_ERROR) {
                lastStop = SystemClock.uptimeMillis();
            }
        } catch (RuntimeException | LinkageError e) { warn(e); }
    }

    public static synchronized void closed(MediaSession session) {
        try {
            sessions.remove(session);
            lastStop = SystemClock.uptimeMillis();
        } catch (RuntimeException | LinkageError e) { warn(e); }
    }

    static final class Sample {
        final Surface surface;
        final double fps;
        final String source;
        Sample(Surface surface, double fps, String source) {
            this.surface = surface;
            this.fps = fps;
            this.source = source;
        }
    }

    static synchronized boolean paused(long now) {
        return !sessions.containsValue(PlaybackState.STATE_PLAYING)
                && sessions.containsValue(PlaybackState.STATE_PAUSED)
                && lastRender > lastStop && now - lastRender < 60000;
    }

    static synchronized boolean needsAudio() {
        if (streams.isEmpty()) return !hints.isEmpty() && sessions.isEmpty();
        for (Stream s : streams.values()) if (s.tunnelled) return true;
        return false;
    }

    static synchronized boolean videoActive() {
        return sessions.containsValue(PlaybackState.STATE_PLAYING)
                || (lastRender != 0 && SystemClock.uptimeMillis() - lastRender < 2500);
    }

    /** A retained, full-size view is only a menu candidate when there is no player activity. */
    static synchronized boolean idleForMenu() {
        if (videoActive() || !empty()) return false;
        for (int state : sessions.values()) {
            if (state != PlaybackState.STATE_NONE && state != PlaybackState.STATE_STOPPED
                    && state != PlaybackState.STATE_ERROR) return false;
        }
        return true;
    }

    static synchronized boolean empty() {
        return streams.isEmpty() && hints.isEmpty();
    }

    static synchronized Sample sample(long now, boolean audioActive) {
        boolean playing = sessions.containsValue(PlaybackState.STATE_PLAYING);
        if (paused(now)) return null;
        long newest = -1;
        Sample best = null;
        for (Stream stream : streams.values()) {
            Surface target = stream.surface.get();
            if (target == null || !target.isValid()) continue;
            boolean rendering = stream.render > lastStop && now - stream.render < 1200;
            // A tunnelled decoder may never publish output buffers to the Java renderer.
            if (!rendering && !(stream.tunnelled && stream.started && playing && audioActive)) continue;
            double rate = stream.rate(target, now);
            if (rate == 0 || stream.render <= newest) continue;
            newest = stream.render;
            String source = stream.hasPresented(now) ? "rendered-pts" : stream.hasOutput(now)
                    ? "output-pts" : hints.containsKey(target) ? "surface" : "format";
            best = new Sample(target, rate, source);
        }
        // A single, explicitly video-tagged surface plus active playback can cover native decoding.
        if (best == null && streams.isEmpty() && hints.size() == 1
                && (playing || (audioActive && sessions.isEmpty()))) {
            for (Surface s : hints.keySet()) {
                if (s != null && s.isValid()) best = new Sample(s, hints.get(s), "surface");
            }
        }
        return best;
    }
}

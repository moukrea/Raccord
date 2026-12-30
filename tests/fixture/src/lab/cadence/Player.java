package lab.cadence;

import android.app.Activity;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** A deliberately tiny player, exclusively for exercising the generated DEX on an emulator. */
public final class Player extends Activity implements SurfaceHolder.Callback {
    private static final String TAG = "CadenceFixture";
    private final CountDownLatch done = new CountDownLatch(1);
    private final AtomicInteger frames = new AtomicInteger();
    private volatile long origin;
    private volatile boolean cancelled;
    private long limit;
    private String engine;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        SurfaceView view = new SurfaceView(this);
        view.getHolder().addCallback(this);
        setContentView(view);
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        engine = getIntent().getStringExtra("engine");
        if (engine == null) engine = "sync";
        limit = getIntent().getIntExtra("seconds", 11) * 1000000L;
        int silentMs = Math.min(60000, getIntent().getIntExtra("silentTrackMs", 0));
        if (silentMs > 0) new Thread(() -> audioState(silentMs), "lab-silence").start();
        new Thread(() -> play(holder.getSurface()), "lab-player").start();
    }

    // Exercise AudioManager.isMusicActive() without a microphone, soundtrack or audible signal.
    private void audioState(int millis) {
        int sampleRate = 48000;
        AudioTrack track = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(sampleRate / 2).setTransferMode(AudioTrack.MODE_STREAM).build();
        try {
            short[] silence = new short[2400];
            track.play();
            Log.i(TAG, "Silent track started");
            for (int i = 0; i < millis && !cancelled; i += 50) {
                if (track.write(silence, 0, silence.length) < 0) break;
            }
            track.stop();
        } finally {
            track.release();
            Log.i(TAG, "Silent track stopped");
        }
    }

    private void play(Surface surface) {
        String clip = getIntent().getStringExtra("clip");
        if (clip == null) clip = "23976";
        Log.i(TAG, "Start " + engine + " " + clip);
        MediaSession session = new MediaSession(this, "lab");
        try (AssetFileDescriptor fd = getAssets().openFd(clip + ".mp4")) {
            session.setActive(true);
            session.setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1).build());
            if ("native".equals(engine) || "hint".equals(engine)) {
                if ("hint".equals(engine)) surface.setFrameRate(24000f / 1001, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE);
                MediaPlayer player = new MediaPlayer();
                player.setDataSource(fd);
                player.setSurface(surface);
                player.setOnCompletionListener(p -> done.countDown());
                player.prepare();
                player.start();
                done.await(limit / 1000, TimeUnit.MILLISECONDS);
                player.stop();
                player.release();
                if ("hint".equals(engine)) surface.setFrameRate(0, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT);
            } else {
                decode(fd, surface);
            }
            session.setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_STOPPED, 0, 0).build());
            Log.i(TAG, "End " + engine + " frames=" + frames.get());
        } catch (Exception e) {
            Log.e(TAG, "Failure", e);
        } finally {
            session.release();
        }
    }

    private void decode(AssetFileDescriptor fd, Surface surface) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        extractor.setDataSource(fd);
        extractor.selectTrack(0);
        MediaFormat f = extractor.getTrackFormat(0);
        // Deliberately round down the amount of information available to the format observer.
        // This forces the 23.976 and 29.97 tests to prove that presentation timestamps win.
        Log.i(TAG, "Declared rate " + f.getInteger(MediaFormat.KEY_FRAME_RATE, -1));
        f.setInteger(MediaFormat.KEY_FRAME_RATE, 24);
        MediaCodec codec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
        HandlerThread thread = new HandlerThread("lab-callback");
        boolean async = "async".equals(engine);
        if (async) {
            thread.start();
            codec.setCallback(new MediaCodec.Callback() {
                boolean end;
                @Override public void onInputBufferAvailable(MediaCodec c, int i) {
                    if (!end && !cancelled) end = feed(c, i, extractor);
                }
                @Override public void onOutputBufferAvailable(MediaCodec c, int i, MediaCodec.BufferInfo info) {
                    if (!cancelled) show(c, i, info);
                }
                @Override public void onOutputFormatChanged(MediaCodec c, MediaFormat format) {}
                @Override public void onError(MediaCodec c, MediaCodec.CodecException e) {
                    Log.e(TAG, "Codec failed", e);
                    done.countDown();
                }
            }, new Handler(thread.getLooper()));
        }
        codec.configure(f, surface, null, 0);
        codec.start();
        if (async) {
            done.await(35, TimeUnit.SECONDS);
            thread.quitSafely();
            thread.join(2000);
        } else {
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean end = false;
            while (!cancelled && done.getCount() > 0) {
                if (!end) {
                    int input = codec.dequeueInputBuffer(5000);
                    if (input >= 0) end = feed(codec, input, extractor);
                }
                int output = codec.dequeueOutputBuffer(info, 5000);
                if (output >= 0) show(codec, output, info);
            }
        }
        codec.stop();
        codec.release();
        extractor.release();
    }

    private boolean feed(MediaCodec codec, int input, MediaExtractor x) {
        int n = x.readSampleData(codec.getInputBuffer(input), 0);
        long pts = x.getSampleTime();
        if (n < 0 || pts >= limit) {
            codec.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
            return true;
        }
        codec.queueInputBuffer(input, 0, n, pts, 0);
        x.advance();
        return false;
    }

    private void show(MediaCodec codec, int index, MediaCodec.BufferInfo info) {
        if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
            codec.releaseOutputBuffer(index, false);
            done.countDown();
            return;
        }
        if (origin == 0) origin = System.nanoTime() + 150000000L;
        long at = origin + info.presentationTimeUs * 1000;
        long wait = (at - System.nanoTime()) / 1000000L;
        if (wait > 25) android.os.SystemClock.sleep(wait - 25);
        if ("boolean".equals(engine)) {
            if (wait > 0) android.os.SystemClock.sleep(Math.min(25, wait));
            codec.releaseOutputBuffer(index, true);
        } else codec.releaseOutputBuffer(index, at);
        frames.incrementAndGet();
    }

    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int height) {}
    @Override public void surfaceDestroyed(SurfaceHolder h) {
        cancelled = true;
        done.countDown();
    }
}

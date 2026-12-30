package dev.cadence.companion;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Simulate delayed process exit, interrupted reads and Android's partial dumps without ADB. */
public final class SurfaceDumpTests {
    private static final class Dump extends Process {
        private final InputStream data;
        private final int delayMs, status;
        boolean closed;
        Dump(String response, int delay, int code) {
            data = new ByteArrayInputStream(response.getBytes(StandardCharsets.UTF_8));
            delayMs = delay;
            status = code;
        }
        @Override public InputStream getInputStream() { return data; }
        @Override public InputStream getErrorStream() { return InputStream.nullInputStream(); }
        @Override public OutputStream getOutputStream() { return OutputStream.nullOutputStream(); }
        @Override public int waitFor() { throw new AssertionError("unbounded wait"); }
        @Override public boolean waitFor(long timeout, TimeUnit unit) { return unit.toMillis(timeout) >= delayMs; }
        @Override public int exitValue() { return status; }
        @Override public void destroy() { closed = true; }
    }

    private static void reject(String text, int delay, int exit, String reason) throws Exception {
        Dump process = new Dump(text, delay, exit);
        try {
            SurfaceDump.read(process, line -> {});
            throw new AssertionError("Unexpected success for " + reason);
        } catch (SurfaceDump.Failure expected) {
            if (!("SurfaceFlinger " + reason).equals(expected.getMessage())) throw new AssertionError(reason);
        }
        if (!process.closed) throw new AssertionError("open process");
    }

    public static void main(String[] args) throws Exception {
        Dump slow = new Dump("16666667\n120 131 127\n", 800, 0);
        List<String> rows = new ArrayList<>();
        SurfaceDump.read(slow, rows::add);
        if (!slow.closed || !rows.equals(List.of("16666667", "120 131 127"))) throw new AssertionError();
        reject("16666667\n120 131 127\n*** SERVICE 'SurfaceFlinger' DUMP TIMEOUT (2000ms) EXPIRED ***", 0, 0, "timeout");
        reject("SERVICE TIMEOUT", 0, 0, "timeout");
        reject("Permission Denial: private details", 0, 0, "denied");
        reject("Permission denied", 0, 1, "denied");
        reject("Can't find service: SurfaceFlinger", 0, 0, "missing");
        reject("16666667", 5000, 0, "exit timeout");
        reject("16666667", 0, 1, "process failed");
        reject("", 0, 0, "empty");
        reject("line\n".repeat(12001), 0, 0, "limit");
        Dump interrupted = new Dump("16666667\n", 0, 0);
        Thread.currentThread().interrupt();
        try {
            SurfaceDump.read(interrupted, rows::add);
            throw new AssertionError("ignored cancellation");
        } catch (InterruptedException expected) {
            if (!interrupted.closed || rows.size() != 2) throw new AssertionError();
        } finally {
            Thread.interrupted();
        }
        System.out.println("OK — SurfaceFlinger, retards de fermeture, lectures partielles et refus");
    }
}

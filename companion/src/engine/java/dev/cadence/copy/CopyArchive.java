package dev.cadence.copy;

import static dev.cadence.copy.Words.tr;

import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Produce an unsigned part in the manager's private work directory. All inputs are read-only. */
final class CopyArchive {
    static final Pattern CODE = Pattern.compile("classes(?:[2-9]|[1-9][0-9]+)?[.]dex");
    private static final Pattern SIGNATURE = Pattern.compile("META-INF/(?:MANIFEST[.]MF|[^/]+[.](?:SF|RSA|DSA|EC)|SIG-[^/]+)");
    private final ManifestEditor manifests;
    private final CopyBuilder.Banner tile;
    private final byte[] payload;
    private final VideoDex video;
    private final CopyBuilder.Progress progress;
    private final byte[] buffer = new byte[65536];
    private int tiles;

    CopyArchive(PlayerApp player, CopyBuilder.Banner tile, byte[] payload, CopyBuilder.Progress progress) throws IOException {
        this(player, tile, payload, progress, "");
    }

    CopyArchive(PlayerApp player, CopyBuilder.Banner tile, byte[] payload, CopyBuilder.Progress progress, String extras) throws IOException {
        this.tile = tile;
        this.payload = payload;
        this.manifests = new ManifestEditor(player, payload == null, extras);
        this.video = payload == null ? null : new VideoDex(payload);
        this.progress = progress;
    }

    private static String dexName(int i) {
        return i == 1 ? "classes.dex" : "classes" + i + ".dex";
    }

    private static int checkEntries(ZipFile apk) throws IOException {
        int count = 0;
        Set<String> used = new HashSet<>();
        for (Enumeration<? extends ZipEntry> it = apk.entries(); it.hasMoreElements();) {
            String name = it.nextElement().getName();
            if (name.startsWith("/") || name.contains("../") || !used.add(name)) {
                throw new IOException(tr("Invalid or duplicate package entry."));
            }
            if (CODE.matcher(name).matches()) count++;
        }
        for (int i = 1; i <= count; i++) {
            if (!used.contains(dexName(i))) throw new IOException(tr("Missing code file."));
        }
        return count;
    }

    private static byte[] readDex(ZipFile apk, ZipEntry entry) throws IOException {
        if (entry.getSize() < 112 || entry.getSize() > 32L * 1024 * 1024) {
            throw new IOException(tr("The code file is too large for this device."));
        }
        byte[] bytes = new byte[(int) entry.getSize()];
        try (DataInputStream input = new DataInputStream(apk.getInputStream(entry))) {
            input.readFully(bytes);
            if (input.read() != -1) throw new IOException(tr("Unexpected code size."));
        }
        return bytes;
    }

    private void transfer(InputStream input, OutputStream output) throws IOException {
        for (int n; (n = input.read(buffer)) != -1;) {
            VideoDex.active();
            output.write(buffer, 0, n);
        }
    }

    private void write(ZipOutputStream zip, String name, InputStream input, boolean stored, long size, long crc)
            throws IOException {
        try (InputStream source = input) {
            ZipEntry entry = new ZipEntry(name);
            if (stored) {
                entry.setMethod(ZipEntry.STORED);
                entry.setCrc(crc);
                entry.setSize(size);
                entry.setCompressedSize(size);
            }
            zip.putNextEntry(entry);
            transfer(source, zip);
            zip.closeEntry();
        }
    }

    private void bytes(ZipOutputStream zip, String name, byte[] value, boolean stored) throws IOException {
        CRC32 crc = new CRC32();
        if (stored) crc.update(value);
        write(zip, name, new ByteArrayInputStream(value), stored, value.length, crc.getValue());
    }

    private void code(ZipOutputStream zip, String name, File value, boolean stored) throws IOException {
        CRC32 crc = new CRC32();
        if (stored) {
            try (InputStream input = new FileInputStream(value)) {
                for (int n; (n = input.read(buffer)) != -1;) crc.update(buffer, 0, n);
            }
        }
        write(zip, name, new FileInputStream(value), stored, value.length(), crc.getValue());
        if (!value.delete()) throw new IOException(tr("Could not remove temporary files."));
    }

    void part(File input, boolean base, File output) throws IOException {
        part(input, base, output, null);
    }

    void part(File input, boolean base, File output, File codeInput) throws IOException {
        try (ZipFile apk = new ZipFile(input);
             ZipFile changes = codeInput == null ? null : new ZipFile(codeInput);
             ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(output), 65536))) {
            zip.setLevel(3);
            int dexCount = checkEntries(apk);
            if (changes != null) dexCount = checkEntries(changes);
            byte[] manifest = manifests.rewrite(apk, base);
            Set<String> banners = manifests.bannerPaths(apk);
            List<File> extra = new ArrayList<>();
            boolean storeCode = false;
            for (Enumeration<? extends ZipEntry> it = apk.entries(); it.hasMoreElements();) {
                VideoDex.active();
                ZipEntry entry = it.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || "stamp-cert-sha256".equals(name) ||
                        SIGNATURE.matcher(name.toUpperCase(Locale.ROOT)).matches()) continue;
                boolean store = entry.getMethod() == ZipEntry.STORED || "resources.arsc".equals(name);
                if ("AndroidManifest.xml".equals(name)) {
                    bytes(zip, name, manifest, store);
                } else if (banners.contains(name)) {
                    long size = entry.getSize();
                    if (size <= 0 || size > 8 * 1024 * 1024) throw new IOException("Unexpected banner size");
                    byte[] original = new byte[(int) size];
                    try (DataInputStream src = new DataInputStream(apk.getInputStream(entry))) {
                        src.readFully(original);
                        if (src.read() != -1) throw new IOException("Invalid banner length");
                    }
                    byte[] artwork = tile.compose(original);
                    if (artwork.length == 0 || Arrays.equals(original, artwork)) {
                        throw new IOException("Missing Raccord signature on tile");
                    }
                    bytes(zip, name, artwork, store);
                    tiles++;
                } else if (CODE.matcher(name).matches()) {
                    storeCode |= store;
                } else if (changes == null || !PatchOutput.profile(name)) {
                    write(zip, name, apk.getInputStream(entry), store, entry.getSize(), entry.getCrc());
                }
            }
            // Only code can come from the module. All other entries use publisher-verified bytes.
            ZipFile dex = changes == null ? apk : changes;
            for (int i = 1; i <= dexCount; i++) {
                VideoDex.active();
                String name = dexName(i);
                ZipEntry entry = dex.getEntry(name);
                boolean store = changes != null ? storeCode : entry.getMethod() == ZipEntry.STORED;
                if (video == null) {
                    write(zip, name, dex.getInputStream(entry), store, entry.getSize(), entry.getCrc());
                    continue;
                }
                progress.step(tr("Checking video calls · ") + name);
                byte[] data = readDex(dex, entry);
                List<File> edited = video.rewrite(data, output.getParentFile());
                if (edited.isEmpty()) bytes(zip, name, data, store);
                else {
                    code(zip, name, edited.remove(0), store);
                    extra.addAll(edited);
                }
            }
            for (File spill : extra) code(zip, dexName(++dexCount), spill, storeCode);
            if (base && video != null) bytes(zip, dexName(++dexCount), payload, storeCode);
        }
    }

    long version() {
        return manifests.version;
    }

    /** Require a visibly distinct launcher tile to avoid confusing a copy with the publisher's app. */
    int finish() throws IOException {
        if (tiles == 0) throw new IOException(tr("Cannot distinguish the copy on this TV’s home screen."));
        if (video == null) return 0;
        video.checkPath();
        int hooks = 0;
        for (int n : video.counts.values()) hooks += n;
        return hooks;
    }
}

package dev.cadence.copy;

import static dev.cadence.copy.Words.tr;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The optional service can contribute a new set of DEX files only. It cannot change the manifest,
 * add native libraries, alter resources or supply signing information for the copy.
 */
final class PatchOutput {
    // Morphe may also generate a fresh ART baseline profile. Raccord changes the DEX again,
    // so neither the original nor the intermediate profile describes the final code.
    static boolean profile(String name) {
        return name.equals("assets/dexopt/baseline.prof") || name.equals("assets/dexopt/baseline.profm")
                || name.equals("assets/art-profile/baseline.prof");
    }

    private static boolean omitted(String name) {
        return name.equals("stamp-cert-sha256") || profile(name)
                || name.matches("(?i)META-INF/(?:MANIFEST[.]MF|[^/]+[.](?:SF|RSA|DSA|EC)|SIG-[^/]+)");
    }

    private static void require(boolean valid) throws IOException {
        if (!valid) throw new IOException(tr("Only patches that change player code are supported. Review your selection."));
    }

    private static boolean same(ZipFile a, ZipEntry x, ZipFile b, ZipEntry y) throws IOException {
        if (x == null || y == null || x.getSize() != y.getSize() || x.getCrc() != y.getCrc()) return false;
        try (InputStream left = a.getInputStream(x); InputStream right = b.getInputStream(y)) {
            byte[] buf = new byte[32768], other = new byte[buf.length];
            java.io.DataInputStream in = new java.io.DataInputStream(right);
            for (int n; (n = left.read(buf)) >= 0;) {
                VideoDex.active();
                in.readFully(other, 0, n);
                for (int i = 0; i < n; i++) if (buf[i] != other[i]) return false;
            }
            return in.read() == -1;
        }
    }

    static void validate(File base, File output) throws IOException {
        boolean changed = false;
        long total = 0;
        Set<String> entries = new HashSet<>();
        try (ZipFile source = new ZipFile(base); ZipFile result = new ZipFile(output)) {
            for (Enumeration<? extends ZipEntry> it = result.entries(); it.hasMoreElements();) {
                ZipEntry entry = it.nextElement();
                String name = entry.getName();
                require(entries.add(name) && !name.startsWith("/") && !name.contains("../") && !name.contains("\\"));
                if (entry.isDirectory()) continue;
                ZipEntry original = source.getEntry(name);
                if (CopyArchive.CODE.matcher(name).matches()) {
                    total += entry.getSize();
                    require(entry.getSize() >= 112 && entry.getSize() <= (32L << 20) && total <= (192L << 20));
                    if (!changed && !same(source, original, result, entry)) changed = true;
                } else if (!omitted(name)) {
                    require(same(source, original, result, entry));
                }
            }
            for (Enumeration<? extends ZipEntry> it = source.entries(); it.hasMoreElements();) {
                ZipEntry entry = it.nextElement();
                String name = entry.getName();
                if (!entry.isDirectory() && !CopyArchive.CODE.matcher(name).matches() && !omitted(name)) require(entries.contains(name));
            }
            require(entries.contains("classes.dex") && entries.contains("AndroidManifest.xml"));
            if (!changed) throw new IOException(tr("The selected patches did not change any code."));
        }
    }
}

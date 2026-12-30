package dev.cadence.copy;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Only the classes may change between the verified base and the optional patcher's output. */
public final class PatchOutputTests {
    private static void write(File to, Map<String,byte[]> entries) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(to.toPath()))) {
            for (Map.Entry<String,byte[]> item : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(item.getKey()));
                zip.write(item.getValue());
                zip.closeEntry();
            }
        }
    }

    private static void reject(File source, File output, Map<String,byte[]> files) throws IOException {
        write(output, files);
        try {
            PatchOutput.validate(source, output);
            throw new AssertionError("Unexpected approval of " + files.keySet());
        } catch (IOException expected) { /* validation rejected the file */ }
    }

    public static void main(String[] args) throws Exception {
        File base = new File(args[0], "source.zip"), output = new File(args[0], "module.zip");
        Map<String,byte[]> entries = new LinkedHashMap<>();
        entries.put("classes.dex", new byte[128]);
        entries.put("AndroidManifest.xml", new byte[3]);
        entries.put("assets/ui", new byte[65539]);
        entries.put("resources.arsc", new byte[88]);
        entries.put("lib/arm64-v8a/native.so", new byte[15]);
        entries.put("assets/dexopt/baseline.profm", new byte[17]);
        entries.put("META-INF/CERT.RSA", new byte[8]);
        write(base, entries);
        entries.remove("META-INF/CERT.RSA");
        entries.remove("assets/dexopt/baseline.profm");
        entries.put("assets/art-profile/baseline.prof", new byte[11]);
        reject(base, output, entries); // profile changes alone do not count
        entries.get("classes.dex")[12] = 7;
        write(output, entries);
        PatchOutput.validate(base, output);
        for (String name : entries.keySet()) {
            if (PatchOutput.profile(name)) continue;
            Map<String,byte[]> changed = new LinkedHashMap<>(entries);
            changed.remove(name);
            reject(base, output, changed);
            changed.put(name, new byte[1]);
            reject(base, output, changed);
        }
        for (String name : new String[] {"assets/new", "../classes.dex", "lib/add.so",
                                         "assets\\other", "classes1.dex", "/classes2.dex"}) {
            Map<String,byte[]> changed = new LinkedHashMap<>(entries);
            changed.put(name, new byte[128]);
            reject(base, output, changed);
        }
        entries.put("classes2.dex", new byte[128]);
        write(output, entries);
        PatchOutput.validate(base, output);
        System.out.println("PASS · DEX-only module output, metadata omissions, native code and resource preservation");
    }
}

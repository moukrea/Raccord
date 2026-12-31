package dev.cadence.copy;

import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.smali.Smali;
import com.android.tools.smali.smali.SmaliOptions;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipFile;

/** Inert signatures only. Never put this additional DEX in a player installed by the lab. */
public final class StartupDexTests {
    private static final String VIEW = "Lcom/bamtechmedia/dominguez/player/api/PlaybackExperienceView;";
    private static final String AMAZON = "Lcom/amazon/livingroom/mediapipelinebackend/";
    private static final String VARIANT = "(JLjava/lang/String;JLjava/lang/Long;Ljava/lang/Long;Ljava/lang/Integer;"
            + "Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/Long;Ljava/lang/Double;)V";

    private static void fixture(Path dir, String type, String body) throws Exception {
        Files.writeString(Files.createTempFile(dir, "stub", ".smali"),
                ".class public " + type + "\n.super Ljava/lang/Object;\n" + body);
    }

    private static String metadata(String signature) {
        return ".method public " + signature + "\n.locals 3\nconst/4 v0, 0\nreturn v0\n.end method\n";
    }

    private static String request(String caller, String arg, boolean range) {
        return ".method public " + caller + "(Landroid/os/Bundle;)V\n.locals 2\n"
                + "iget-object v0, p0, Lp6;->view:" + VIEW + "\n"
                + "iget-object v1, p0, Lp6;->value:Lxdj;\n"
                + (range ? "invoke-virtual/range {v0 .. v1}, " : "invoke-virtual {v0, v1}, ")
                + VIEW + "->setRequest(" + arg + ")V\nreturn-void\n.end method\n";
    }

    private static void assemble(Path dir) throws Exception {
        Path src = Files.createDirectory(dir.resolve("stubs"));
        fixture(src, AMAZON + "MediaPipelineBackendEngine;",
                metadata("onVideoMetadata(IIID)I") + metadata("onVideoMetadata(IIIF)I"));
        fixture(src, AMAZON + "FtvMpbInstance;", metadata("onVideoMetadata(IILjava/lang/String;D)I"));
        fixture(src, AMAZON + "AvSampleStream$BufferHolder;", metadata("setVideoFormat(IIIDF)I"));
        fixture(src, "Llab/Unrelated;", metadata("onVideoMetadata(IIID)I"));
        for (String type : List.of("Lcom/disney/dmp/internal/pbo/PlaybackVariant;",
                "Lcom/dss/sdk/internal/media/PlaybackVariant;", "Llab/PlaybackVariant;")) {
            fixture(src, type, ".method public constructor <init>" + VARIANT + "\n.locals 4\n"
                    + "invoke-direct {p0}, Ljava/lang/Object;-><init>()V\nreturn-void\n.end method\n");
        }
        fixture(src, "Lp6;", ".field public view:" + VIEW + "\n.field public value:Lxdj;\n"
                + request("onCreate", "Lxdj;", true) + request("later", "Lxdj;", false)
                + request("onCreate", "Ljava/lang/Object;", false).replace("onCreate(", "other("));
        SmaliOptions options = new SmaliOptions();
        options.jobs = 1;
        options.outputDexFile = dir.resolve("classes2.dex").toString();
        if (!Smali.assemble(options, src.toString())) throw new AssertionError("Invalid fixture");
    }

    private static void inspect(byte[] bytes, List<String> found) {
        for (var cls : new DexBackedDexFile(null, bytes).getClasses()) {
            String type = cls.getType();
            if (type.startsWith("Ldev/cadence/")) continue;
            for (var method : cls.getMethods()) {
                var code = method.getImplementation();
                if (code == null) continue;
                int index = 0;
                for (var instruction : code.getInstructions()) {
                    int offset = index++;
                    if (!(instruction instanceof ReferenceInstruction ref)
                            || !(ref.getReference() instanceof MethodReference call)) continue;
                    if (call.getDefiningClass().equals(VIEW) && call.getName().equals("setRequest")) {
                        found.add(method.getName());
                    }
                    if (!call.getDefiningClass().equals("Ldev/cadence/tv/Playback;")) continue;
                    String name = call.getName();
                    if (name.equals("attach")) {
                        boolean correct = instruction.getOpcode() == Opcode.INVOKE_STATIC_RANGE
                                && instruction instanceof RegisterRangeInstruction r && r.getStartRegister() == 0
                                && r.getRegisterCount() == 2 || instruction.getOpcode() == Opcode.INVOKE_STATIC
                                && instruction instanceof FiveRegisterInstruction f && f.getRegisterCount() == 2
                                && f.getRegisterC() == 0 && f.getRegisterD() == 1;
                        if (!correct || !method.getName().equals("onCreate")) throw new AssertionError("View arguments");
                    } else if (name.equals("variantRate") || name.equals("videoRate")) {
                        boolean variant = name.equals("variantRate");
                        // The three Prime methods have 3 locals, a receiver and 3 words before
                        // the double. The Disney fixture has 4 locals and its last parameter is boxed.
                        if (offset != 0 || instruction.getOpcode() != Opcode.INVOKE_STATIC_RANGE
                                || !(instruction instanceof RegisterRangeInstruction r)
                                || r.getRegisterCount() != (variant ? 1 : 2)
                                || r.getStartRegister() != (variant ? 18 : 7)
                                || type.startsWith("Llab/") || method.toString().contains("(IIIF)")) {
                            throw new AssertionError("Wrong frame rate parameter in " + method);
                        }
                    } else continue;
                    found.add(name);
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        Path dir = Path.of(args[1]);
        var found = new ArrayList<String>();
        if (args[0].equals("fixture")) {
            assemble(dir);
            return;
        }
        if (args[0].equals("tv")) {
            VideoDex writer = new VideoDex(Files.readAllBytes(dir.resolve("observer.dex")));
            for (var file : writer.rewrite(Files.readAllBytes(dir.resolve("classes2.dex")), dir.toFile())) {
                inspect(Files.readAllBytes(file.toPath()), found);
            }
        } else {
            try (ZipFile apk = new ZipFile(dir.resolve("patched.apk").toFile())) {
                for (var entry : apk.stream().filter(e -> e.getName().matches("classes[0-9]*[.]dex")).toList()) {
                    try (var in = apk.getInputStream(entry)) { inspect(in.readAllBytes(), found); }
                }
            }
        }
        found.sort(null);
        if (!found.equals(List.of("attach", "later", "other", "variantRate", "variantRate",
                "videoRate", "videoRate", "videoRate"))) throw new AssertionError(found);
        System.out.println("PASS · " + args[0] + " · exact startup metadata registers and untouched unrelated methods");
    }
}

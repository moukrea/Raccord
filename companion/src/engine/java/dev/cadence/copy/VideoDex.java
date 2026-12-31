package dev.cadence.copy;

import static dev.cadence.copy.Words.tr;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.builder.BuilderInstruction;
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedClassDef;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedMethod;
import com.android.tools.smali.dexlib2.dexbacked.instruction.DexBackedInstruction;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.util.MethodUtil;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The in-app writer uses the same public video API observations and the same extension as CadencePatch.kt. */
final class VideoDex {
    private static final String CODEC = "Landroid/media/MediaCodec;";
    private static final String INFO = "Landroid/media/MediaCodec$BufferInfo;";
    private static final String FORMAT = "Landroid/media/MediaFormat;";
    private static final String SURFACE = "Landroid/view/Surface;";
    private static final String SESSION = "Landroid/media/session/MediaSession;";
    // Strict descriptors keep unrelated Double fields and UI setters untouched.
    private static final String VARIANT = "-><init>(JLjava/lang/String;JLjava/lang/Long;Ljava/lang/Long;"
            + "Ljava/lang/Integer;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;"
            + "Ljava/lang/Long;Ljava/lang/Double;)V";
    private static final String BRIDGE = "Ldev/cadence/tv/Playback;";
    private final Map<String, MethodReference> calls = new HashMap<>();
    private final Map<String, MethodReference> callbacks = new HashMap<>();
    private final Map<String, MethodReference> definitions = new HashMap<>();
    final Map<String, Integer> counts = new TreeMap<>();

    VideoDex(byte[] payload) throws IOException {
        boolean provider = false;
        for (ClassDef cls : new DexBackedDexFile(null, payload).getClasses()) {
            if (!cls.getType().startsWith("Ldev/cadence/")) {
                throw new IOException(tr("The Raccord extension has external dependencies."));
            }
            if ("Ldev/cadence/tv/InitProvider;".equals(cls.getType())) provider = true;
            if (!BRIDGE.equals(cls.getType())) continue;
            for (Method m : cls.getMethods()) {
                if (AccessFlags.PUBLIC.isSet(m.getAccessFlags()) && AccessFlags.STATIC.isSet(m.getAccessFlags())) {
                    definitions.put(m.toString().substring(BRIDGE.length() + 2), ImmutableMethodReference.of(m));
                }
            }
        }
        if (!provider) throw new IOException(tr("Incomplete Raccord extension."));
        target("preparing(" + FORMAT + SURFACE + ")V");
        // Only the codec, format and surface are observed at configure(). No sample or key material.
        String config = "configured(" + CODEC + FORMAT + SURFACE + ")V";
        call(CODEC, "configure(" + FORMAT + SURFACE + "Landroid/media/MediaCrypto;I)V", config);
        call(CODEC, "configure(" + FORMAT + SURFACE + "ILandroid/media/MediaDescrambler;)V", config);
        call(CODEC, "start()V", "started(" + CODEC + ")V");
        call(CODEC, "setOutputSurface(" + SURFACE + ")V", "surface(" + CODEC + SURFACE + ")V");
        call(CODEC, "dequeueOutputBuffer(" + INFO + "J)I", "dequeue(" + CODEC + INFO + "J)I");
        call(CODEC, "releaseOutputBuffer(IZ)V", "rendered(" + CODEC + "IZ)V");
        call(CODEC, "releaseOutputBuffer(IJ)V", "rendered(" + CODEC + "IJ)V");
        call(CODEC, "flush()V", "flushed(" + CODEC + ")V");
        for (String name : new String[]{"stop", "reset", "release"}) call(CODEC, name + "()V", "ended(" + CODEC + ")V");
        call(SURFACE, "setFrameRate(FI)V", "hint(" + SURFACE + "FI)V");
        call(SURFACE, "setFrameRate(FII)V", "hint(" + SURFACE + "FI)V");
        String state = "Landroid/media/session/PlaybackState;";
        call(SESSION, "setPlaybackState(" + state + ")V", "state(" + SESSION + state + ")V");
        call(SESSION, "release()V", "closed(" + SESSION + ")V");
        callbacks.put("onOutputBufferAvailable(" + CODEC + "I" + INFO + ")V", target("output(" + CODEC + "I" + INFO + ")V"));
        callbacks.put("onOutputFormatChanged(" + CODEC + FORMAT + ")V", target("format(" + CODEC + FORMAT + ")V"));
        callbacks.put("onFrameRendered(" + CODEC + "JJ)V", target("presented(" + CODEC + "J)V"));
    }

    private MethodReference target(String name) throws IOException {
        MethodReference ref = definitions.get(name);
        if (ref == null) throw new IOException(tr("Incompatible Raccord extension."));
        return ref;
    }

    private void call(String owner, String source, String dest) throws IOException {
        calls.put(owner + "->" + source, target(dest));
    }

    void checkPath() throws IOException {
        boolean codec = counts.containsKey("configured") && (counts.containsKey("rendered") ||
                counts.containsKey("presented") || (counts.containsKey("started") && counts.containsKey("state")));
        if (!codec && !counts.containsKey("hint")) {
            throw new IOException(tr("No compatible video path in this version. Use the ADB setup."));
        }
    }

    static void active() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException(tr("Preparation cancelled."));
    }

    private void count(MethodReference ref) {
        counts.merge(ref.getName(), 1, Integer::sum);
    }

    private static BuilderInstruction invoke(Instruction ins, MethodReference ref) {
        int n = MethodUtil.getParameterRegisterCount(ref, true);
        if (ins instanceof RegisterRangeInstruction) {
            return new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE,
                    ((RegisterRangeInstruction) ins).getStartRegister(), n, ref);
        }
        FiveRegisterInstruction regs = (FiveRegisterInstruction) ins;
        return new BuilderInstruction35c(Opcode.INVOKE_STATIC, n, regs.getRegisterC(),
                n > 1 ? regs.getRegisterD() : 0, n > 2 ? regs.getRegisterE() : 0,
                n > 3 ? regs.getRegisterF() : 0, 0, ref);
    }

    private Method edit(DexBackedMethod method, MethodReference[] refs, MethodReference prefix, boolean scan) {
        MethodImplementation original = method.getImplementation();
        if (original == null) return method;
        MutableMethodImplementation code = null;
        int offset = 0;
        if (scan) {
            for (Instruction ins : original.getInstructions()) {
                Opcode op = ins.getOpcode();
                if (op == Opcode.INVOKE_VIRTUAL || op == Opcode.INVOKE_VIRTUAL_RANGE) {
                    // In both 35c and 3rc the method index is the second code unit.
                    DexBackedInstruction raw = (DexBackedInstruction) ins;
                    int index = raw.dexFile.getDataBuffer().readUshort(raw.instructionStart + 2);
                    MethodReference ref = refs[index];
                    if (ref != null && (!"attach".equals(ref.getName())
                            || method.toString().endsWith("->onCreate(Landroid/os/Bundle;)V"))) {
                        if (code == null) code = new MutableMethodImplementation(original);
                        BuilderInstruction observer = invoke(ins, ref);
                        if ("dequeue".equals(ref.getName()) || "attach".equals(ref.getName())) {
                            code.replaceInstruction(offset, observer);
                        } else {
                            if ("configured".equals(ref.getName())) {
                                // The preflight gets only format and output surface. Keep configure
                                // and its receiver, flags and any other arguments exactly as supplied.
                                MethodReference start = definitions.get("preparing(" + FORMAT + SURFACE + ")V");
                                BuilderInstruction before;
                                if (ins instanceof RegisterRangeInstruction) {
                                    int first = ((RegisterRangeInstruction) ins).getStartRegister();
                                    before = new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, first + 1, 2, start);
                                } else {
                                    FiveRegisterInstruction args = (FiveRegisterInstruction) ins;
                                    before = new BuilderInstruction35c(Opcode.INVOKE_STATIC, 2,
                                            args.getRegisterD(), args.getRegisterE(), 0, 0, 0, start);
                                }
                                code.addInstruction(offset++, before);
                                count(start);
                            }
                            code.addInstruction(++offset, observer);
                        }
                        count(ref);
                    }
                }
                offset++;
            }
        }
        if (prefix != null && !AccessFlags.STATIC.isSet(method.getAccessFlags())) {
            if (code == null) code = new MutableMethodImplementation(original);
            int start = original.getRegisterCount() - MethodUtil.getParameterRegisterCount(method) + 1;
            // Prime's video metadata callback has three single-word parameters before the fps double.
            if ("videoRate".equals(prefix.getName())) start += 3;
            if ("variantRate".equals(prefix.getName())) start = original.getRegisterCount() - 1;
            code.addInstruction(0, new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE,
                    start, MethodUtil.getParameterRegisterCount(prefix, true), prefix));
            count(prefix);
        }
        if (code == null) return method;
        return new ImmutableMethod(method.getDefiningClass(), method.getName(), method.getParameters(),
                method.getReturnType(), method.getAccessFlags(), method.getAnnotations(),
                method.getHiddenApiRestrictions(), code);
    }

    private static File emit(File dir, DexPool pool) throws IOException {
        active();
        File result = File.createTempFile("code-", ".dex", dir);
        FileDataStore data = new FileDataStore(result);
        try {
            pool.writeTo(data);
        } finally {
            data.close();
        }
        return result;
    }

    /** Return an empty list for unchanged files. Keep only one input DEX and a bounded pool in memory. */
    List<File> rewrite(byte[] bytes, File dir) throws IOException {
        DexBackedDexFile dex = new DexBackedDexFile(null, bytes);
        for (ClassDef cls : dex.getClasses()) {
            if (cls.getType().startsWith("Ldev/cadence/")) {
                throw new IOException(tr("This app already includes the Raccord extension."));
            }
        }
        List<File> files = new ArrayList<>();
        MethodReference[] refs = new MethodReference[dex.getMethodSection().size()];
        MethodReference[] prefixes = new MethodReference[refs.length];
        boolean scan = false;
        boolean anyCallback = false;
        for (int i = 0; i < refs.length; i++) {
            MethodReference ref = dex.getMethodSection().get(i);
            String owner = ref.getDefiningClass();
            if (CODEC.equals(owner) || SURFACE.equals(owner) || SESSION.equals(owner)) {
                refs[i] = calls.get(ref.toString());
                scan |= refs[i] != null;
            } else if (owner.startsWith("Lcom/amazon/livingroom/mediapipelinebackend/")
                    && rateCallback(ref.toString())) {
                prefixes[i] = target("videoRate(D)V");
                anyCallback = true;
            } else if (("Lcom/disney/dmp/internal/pbo/PlaybackVariant;".equals(owner)
                    || "Lcom/dss/sdk/internal/media/PlaybackVariant;".equals(owner))
                    && ref.toString().equals(owner + VARIANT)) {
                prefixes[i] = target("variantRate(Ljava/lang/Double;)V");
                anyCallback = true;
            } else if ("Lcom/bamtechmedia/dominguez/player/api/PlaybackExperienceView;".equals(owner)
                    && ref.toString().equals(owner + "->setRequest(Lxdj;)V")) {
                refs[i] = target("attach(Landroid/view/View;Ljava/lang/Object;)V");
                scan = true;
            } else if (ref.getName().startsWith("on")) {
                prefixes[i] = callbacks.get(ref.toString().substring(owner.length() + 2));
                anyCallback |= prefixes[i] != null;
            }
        }
        if (!scan && !anyCallback) return files;
        Map<String, ClassDef> edits = new HashMap<>();
        for (DexBackedClassDef cls : dex.getClasses()) {
            active();
            boolean changed = false;
            List<Method> methods = new ArrayList<>();
            for (DexBackedMethod m : cls.getMethods()) {
                Method out = edit(m, refs, prefixes[m.getMethodIndex()], scan);
                methods.add(out);
                changed |= out != m;
            }
            if (changed) edits.put(cls.getType(), new ImmutableClassDef(cls.getType(), cls.getAccessFlags(),
                    cls.getSuperclass(), cls.getInterfaces(), cls.getSourceFile(), cls.getAnnotations(),
                    cls.getFields(), methods));
        }
        if (edits.isEmpty()) return files;
        DexPool pool = new DexPool(dex.getOpcodes());
        int classes = 0;
        for (ClassDef cls : dex.getClasses()) {
            active();
            if (classes >= 3000 || pool.hasOverflowed(48000)) {
                files.add(emit(dir, pool));
                classes = 0;
                pool = new DexPool(dex.getOpcodes());
            }
            pool.internClass(edits.getOrDefault(cls.getType(), cls));
            classes++;
        }
        if (classes > 0) files.add(emit(dir, pool));
        return files;
    }

    private static boolean rateCallback(String signature) {
        switch (signature) {
            case "Lcom/amazon/livingroom/mediapipelinebackend/MediaPipelineBackendEngine;->onVideoMetadata(IIID)I":
            case "Lcom/amazon/livingroom/mediapipelinebackend/AvSampleStream$BufferHolder;->setVideoFormat(IIIDF)I":
            case "Lcom/amazon/livingroom/mediapipelinebackend/FtvMpbInstance;->onVideoMetadata(IILjava/lang/String;D)I":
                return true;
            default:
                return false;
        }
    }
}

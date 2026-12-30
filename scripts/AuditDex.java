import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.VariableRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import java.io.BufferedInputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipFile;

/** Independent audit of the rebuilt APK. Resolve observer calls in the actual final DEX files. */
public final class AuditDex {
    private static final String BRIDGE = "Ldev/cadence/tv/Playback;";
    private final Set<String> definitions = new HashSet<>();
    private final Set<String> calls = new HashSet<>();
    private final Set<String> classes = new HashSet<>();
    private final TreeMap<String,Integer> counts = new TreeMap<>();
    private int delegates, files;

    private static void require(boolean value, String message) {
        if (!value) throw new IllegalStateException(message);
    }

    private void read(DexBackedDexFile dex) {
        files++;
        for (var cls : dex.getClasses()) {
            String type = cls.getType();
            require(classes.add(type), "Duplicate definition " + type);
            boolean extension = type.startsWith("Ldev/cadence/");
            for (var method : cls.getMethods()) {
                var body = method.getImplementation();
                if (body == null) continue;
                if (type.equals(BRIDGE) && AccessFlags.PUBLIC.isSet(method.getAccessFlags())
                        && AccessFlags.STATIC.isSet(method.getAccessFlags())) {
                    definitions.add(method.toString());
                }
                for (var ins : body.getInstructions()) {
                    if (!(ins instanceof ReferenceInstruction ref)
                            || !(ref.getReference() instanceof MethodReference call)) continue;
                    String owner = call.getDefiningClass();
                    if (owner.equals("Landroid/media/MediaCodec;") && call.getName().equals("dequeueOutputBuffer")) {
                        require(type.equals(BRIDGE) && method.getName().equals("dequeue"), "Unobserved dequeue call");
                        delegates++;
                    }
                    if (extension || !owner.equals(BRIDGE)) continue;
                    require(ins.getOpcode() == Opcode.INVOKE_STATIC ||
                            ins.getOpcode() == Opcode.INVOKE_STATIC_RANGE, "Unexpected dispatch " + call);
                    int words = 0;
                    for (var param : call.getParameterTypes()) {
                        words += param.charAt(0) == 'J' || param.charAt(0) == 'D' ? 2 : 1;
                    }
                    require(words == ((VariableRegisterInstruction) ins).getRegisterCount(), "Bad arity " + call);
                    calls.add(call.toString());
                    counts.merge(call.getName(), 1, Integer::sum);
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        var audit = new AuditDex();
        try (ZipFile apk = new ZipFile(args[0])) {
            for (var entry : apk.stream().filter(e -> e.getName().matches("classes[0-9]*[.]dex")).toList()) {
                try (var in = new BufferedInputStream(apk.getInputStream(entry))) {
                    audit.read(DexBackedDexFile.fromInputStream(null, in));
                }
            }
        }
        require(audit.classes.contains("Ldev/cadence/tv/InitProvider;"), "Missing initializer");
        require(audit.classes.contains("Ldev/cadence/tv/WindowController;"), "Missing display controller");
        require(audit.delegates == 1, "Missing or duplicate delegate");
        require(!audit.calls.isEmpty(), "No observer");
        audit.calls.removeAll(audit.definitions);
        require(audit.calls.isEmpty(), "Missing or inaccessible targets " + audit.calls);
        System.out.printf("%d DEX, %d classes, %d appels vérifiés %s%n", audit.files, audit.classes.size(),
                audit.counts.values().stream().mapToInt(Integer::intValue).sum(), audit.counts);
    }
}

package dev.cadence.copy;

import static dev.cadence.copy.Words.tr;

import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.chunk.xml.ResXmlElement;
import com.reandroid.arsc.value.DataType;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ResValue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Edit each binary manifest independently. All resource IDs and split dependencies stay intact. */
final class ManifestEditor {
    static final String PROVIDER = "dev.cadence.tv.InitProvider";
    private static final String TV = "android.intent.category.LEANBACK_LAUNCHER";
    private static final String MAIN = "android.intent.action.MAIN";
    private static final String BROWSE = "android.intent.category.BROWSABLE";
    private static final String MANIFEST = "AndroidManifest.xml";
    private final Set<String> declarations = new HashSet<>();
    private final Set<String> splits = new HashSet<>();
    private final Set<Integer> banners = new HashSet<>();
    private final PlayerApp app;
    private final boolean instrumented;
    long version = -1;
    private boolean launcher;

    private final String extras;

    ManifestEditor(PlayerApp app, boolean instrumented, String extras) {
        this.app = app;
        this.instrumented = instrumented;
        this.extras = extras;
    }

    private static String value(ResXmlElement node, String name) {
        ResXmlAttribute a = node.searchAttributeByName(name);
        return (a == null || a.getDataType() != DataType.STRING) ? "" : a.getDataAsString();
    }

    private static void set(ResXmlElement node, String name, String value) {
        node.searchAttributeByName(name).setDataAsString(value);
    }

    private static void ensure(boolean ok, String why) throws IOException {
        if (!ok) throw new IOException(why);
    }

    static long code(AndroidManifestBlock m) throws IOException {
        ensure(m.getVersionCode() != null, tr("Missing version code."));
        ResXmlAttribute major = m.getManifestElement().searchAttributeByName("versionCodeMajor");
        return ((long) (major == null ? 0 : major.getData()) << 32) | (m.getVersionCode() & 0xffffffffL);
    }

    static AndroidManifestBlock read(ZipFile apk) throws IOException {
        ZipEntry m = apk.getEntry(MANIFEST);
        ensure(m != null && m.getSize() > 0 && m.getSize() < 4 * 1024 * 1024, tr("Missing or invalid manifest."));
        try (InputStream in = apk.getInputStream(m)) {
            return AndroidManifestBlock.load(in);
        }
    }

    private static boolean named(ResXmlElement parent, String tag, String name) {
        for (Iterator<?> it = parent.getElements(tag); it.hasNext();) {
            if (name.equals(value((ResXmlElement) it.next(), "name"))) return true;
        }
        return false;
    }

    private void expand(ResXmlElement node, String attr) {
        String cls = value(node, attr);
        if (cls.startsWith(".")) set(node, attr, app.original + cls);
        else if (!cls.isEmpty() && cls.indexOf('.') < 0) set(node, attr, app.original + "." + cls);
    }

    private void renameDeclaration(ResXmlElement node, String attr) {
        String id = value(node, attr);
        if (declarations.contains(id)) set(node, attr, app.isolate(id));
    }

    private void addBanner(ResXmlElement node) {
        ResXmlAttribute a = node.searchAttributeByName("banner");
        if (a != null && a.getDataType() == DataType.REFERENCE) banners.add(a.getData());
    }

    private void appElement(ResXmlElement node) throws IOException {
        for (String attr : Arrays.asList("name", "targetActivity", "parentActivityName", "backupAgent",
                "manageSpaceActivity", "appComponentFactory", "zygotePreloadName")) expand(node, attr);
        for (String attr : Arrays.asList("permission", "readPermission", "writePermission")) {
            renameDeclaration(node, attr);
        }
        for (String attr : Arrays.asList("taskAffinity", "process")) {
            String id = value(node, attr);
            if (!id.isEmpty() && !id.startsWith(":") && !id.startsWith(".")) set(node, attr, app.isolate(id));
        }
        if ("provider".equals(node.getName())) {
            String list = value(node, "authorities");
            ensure(!list.isEmpty(), tr("Unresolved content provider authority."));
            String[] ids = list.split(";", -1);
            for (int i = 0; i < ids.length; i++) {
                ensure(!ids[i].isEmpty(), tr("Empty content provider authority."));
                ids[i] = app.isolate(ids[i]);
            }
            set(node, "authorities", String.join(";", ids));
        }
        // External browser links and verified domains belong to the official app. Keep the launcher.
        for (ResXmlElement filter : children(node, "intent-filter")) {
            boolean main = named(filter, "action", MAIN);
            if (main && named(filter, "category", TV)) {
                launcher = true;
                addBanner(node);
            }
            if (named(filter, "category", BROWSE)) {
                if (!main) node.removeElementsIf(it -> it == filter);
                else filter.removeElementsIf(it -> "data".equals(it.getName()) ||
                        ("category".equals(it.getName()) && BROWSE.equals(value(it, "name"))) ||
                        ("action".equals(it.getName()) && !MAIN.equals(value(it, "name"))));
            }
        }
        for (ResXmlElement child : children(node, "path-permission")) {
            for (String key : Arrays.asList("permission", "readPermission", "writePermission")) {
                renameDeclaration(child, key);
            }
        }
    }

    private static List<ResXmlElement> children(ResXmlElement node, String tag) {
        List<ResXmlElement> result = new ArrayList<>();
        Iterator<?> it = tag == null ? node.getElements() : node.getElements(tag);
        while (it.hasNext()) result.add((ResXmlElement) it.next());
        return result;
    }

    byte[] rewrite(ZipFile apk, boolean base) throws IOException {
        AndroidManifestBlock m = read(apk);
        ResXmlElement root = m.getManifestElement();
        ensure(app.original.equals(m.getPackageName()), tr("Unexpected source package."));
        ensure(!root.hasAttribute("sharedUserId") && root.getElement("instrumentation") == null,
                tr("This version does not support a separate installation."));
        String split = value(root, "split");
        ensure(base == split.isEmpty() && splits.add(split), tr("Missing, misplaced or duplicate split."));
        if (base) version = code(m);
        ensure(version == code(m), tr("The APKs have different versions."));
        for (ResXmlElement n : children(root, null)) {
            if (isDeclaration(n.getName())) {
                String name = value(n, "name");
                ensure(!name.isEmpty() && !name.startsWith("android."), tr("Unsupported permission name."));
                declarations.add(name);
            }
        }
        for (ResXmlElement n : children(root, null)) {
            if (isDeclaration(n.getName()) || n.getName().startsWith("uses-permission")) {
                renameDeclaration(n, "name");
                renameDeclaration(n, "permissionGroup");
            }
        }
        ResXmlElement application = m.getApplicationElement();
        if (base) ensure(application != null, tr("The manifest has no application."));
        if (application != null) {
            addBanner(application);
            appElement(application);
            boolean installedHook = named(application, "provider", PROVIDER);
            ensure(installedHook == (base && instrumented), tr("Unexpected patch state. Use the original."));
            for (ResXmlElement n : children(application, null)) {
                if (Arrays.asList("activity", "activity-alias", "provider", "service", "receiver").contains(n.getName())) {
                    appElement(n);
                }
            }
            if (base && !instrumented) {
                ResXmlElement queries = root.getElement("queries");
                if (queries == null) queries = root.newElement("queries");
                if (!named(queries, "package", "dev.cadence.companion")) {
                    queries.newElement("package").getOrCreateAndroidAttribute("name", 0x01010003)
                            .setDataAsString("dev.cadence.companion");
                }
                ensure(!named(application, "meta-data", "dev.cadence.tv.managed"), tr("Copy marker already present."));
                ResXmlElement flag = application.newElement("meta-data");
                flag.getOrCreateAndroidAttribute("name", 0x01010003).setDataAsString("dev.cadence.tv.managed");
                flag.getOrCreateAndroidAttribute("value", 0x01010024).setValueAsBoolean(true);
                ensure(!named(application, "meta-data", CopyBuilder.PATCH_MARKER), tr("Copy marker already present."));
                ResXmlElement revision = application.newElement("meta-data");
                revision.getOrCreateAndroidAttribute("name", 0x01010003).setDataAsString(CopyBuilder.PATCH_MARKER);
                ResXmlAttribute number = revision.getOrCreateAndroidAttribute("value", 0x01010024);
                number.setDataType(DataType.DEC);
                number.setData(CopyBuilder.PATCH_REVISION);
                ensure(!named(application, "meta-data", CopyBuilder.EXTRAS_MARKER), tr("Copy marker already present."));
                if (!extras.isEmpty()) {
                    ensure(extras.matches("[a-f0-9]{64}"), tr("Invalid patch selection."));
                    ResXmlElement tag = application.newElement("meta-data");
                    tag.getOrCreateAndroidAttribute("name", 0x01010003).setDataAsString(CopyBuilder.EXTRAS_MARKER);
                    tag.getOrCreateAndroidAttribute("value", 0x01010024).setDataAsString(extras);
                }
                ResXmlElement provider = application.newElement("provider");
                provider.getOrCreateAndroidAttribute("name", 0x01010003).setDataAsString(PROVIDER);
                provider.getOrCreateAndroidAttribute("authorities", 0x01010018)
                        .setDataAsString(app.copy + ".cadence.init");
                provider.getOrCreateAndroidAttribute("exported", 0x01010010).setValueAsBoolean(false);
                if (app == PlayerApp.PRIME) {
                    ResXmlElement screen = application.newElement("activity");
                    screen.getOrCreateAndroidAttribute("name", 0x01010003).setDataAsString("dev.cadence.tv.PrepareScreen");
                    screen.getOrCreateAndroidAttribute("exported", 0x01010010).setValueAsBoolean(false);
                }
            }
        }
        if (base) ensure(launcher, tr("The installed version has no Android TV launcher."));
        set(root, "package", app.copy);
        m.refreshFull();
        byte[] bytes = m.getBytes();
        AndroidManifestBlock check = AndroidManifestBlock.load(new ByteArrayInputStream(bytes));
        ensure(app.copy.equals(check.getPackageName()) && code(check) == version
                && split.equals(value(check.getManifestElement(), "split")), tr("Invalid rebuilt manifest."));
        if (base) ensure(named(check.getApplicationElement(), "provider", PROVIDER), tr("Initialiser missing."));
        return bytes;
    }

    private static boolean isDeclaration(String name) {
        return "permission".equals(name) || "permission-group".equals(name) || "permission-tree".equals(name);
    }

    /** Resolve actual Leanback artwork from the verified base and its density splits. */
    Set<String> bannerPaths(ZipFile apk) throws IOException {
        Set<String> names = new HashSet<>();
        ZipEntry resource = apk.getEntry("resources.arsc");
        if (banners.isEmpty() || resource == null) return names;
        ensure(resource.getSize() <= 24 * 1024 * 1024L, tr("The resource table is too large."));
        try (InputStream in = apk.getInputStream(resource)) {
            TableBlock table = TableBlock.load(in);
            for (int id : banners) {
                for (Iterator<Entry> it = table.getEntries(id); it.hasNext();) {
                    ResValue v = it.next().getResValue();
                    if (v == null || v.getDataType() != DataType.STRING) continue;
                    String path = v.getDataAsString();
                    if (path.startsWith("res/") && (path.endsWith(".png") || path.endsWith(".webp"))
                            && apk.getEntry(path) != null) names.add(path);
                }
            }
        }
        return names;
    }
}

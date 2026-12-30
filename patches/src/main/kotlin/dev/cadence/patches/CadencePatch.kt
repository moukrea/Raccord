package dev.cadence.patches

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.*
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import java.util.logging.Logger

private const val CODEC = "Landroid/media/MediaCodec;"
private const val INFO = "Landroid/media/MediaCodec\$BufferInfo;"
private const val FORMAT = "Landroid/media/MediaFormat;"
private const val SURFACE = "Landroid/view/Surface;"
private const val SESSION = "Landroid/media/session/MediaSession;"
private const val STATE = "Landroid/media/session/PlaybackState;"
private const val BRIDGE = "Ldev/cadence/tv/Playback;"
private const val PROVIDER = "dev.cadence.tv.InitProvider"
private const val LEANBACK = "android.intent.category.LEANBACK_LAUNCHER"

private data class TvApp(val id: String, val label: String, val tested: String, val kind: ApkFileType)
private val apps = listOf(
    TvApp("com.amazon.amazonvideo.livingroom", "Prime Video", "6.24.15+v16.0.1.422-allAbis", ApkFileType.XAPK),
    TvApp("com.disney.disneyplus", "Disney+", "26.23.1+rc1-2026.12.17", ApkFileType.XAPK)
)
private val log = Logger.getLogger("CadenceTV")

// The observed arguments are always a prefix of the original invocation, including its receiver.
// In particular, no crypto/descrambler or sample data is passed to the extension.
private data class Hook(val words: Int, val target: String, val replace: Boolean = false)
private val calls = mapOf(
    "${CODEC}->configure($FORMAT${SURFACE}Landroid/media/MediaCrypto;I)V" to
        Hook(3, "configured($CODEC$FORMAT$SURFACE)V"),
    "${CODEC}->configure($FORMAT${SURFACE}ILandroid/media/MediaDescrambler;)V" to
        Hook(3, "configured($CODEC$FORMAT$SURFACE)V"),
    "${CODEC}->start()V" to Hook(1, "started($CODEC)V"),
    "${CODEC}->setOutputSurface($SURFACE)V" to Hook(2, "surface($CODEC$SURFACE)V"),
    "${CODEC}->dequeueOutputBuffer(${INFO}J)I" to Hook(4, "dequeue($CODEC${INFO}J)I", true),
    "${CODEC}->releaseOutputBuffer(IZ)V" to Hook(3, "rendered(${CODEC}IZ)V"),
    "${CODEC}->releaseOutputBuffer(IJ)V" to Hook(4, "rendered(${CODEC}IJ)V"),
    "${CODEC}->flush()V" to Hook(1, "flushed($CODEC)V"),
    "${CODEC}->stop()V" to Hook(1, "ended($CODEC)V"),
    "${CODEC}->reset()V" to Hook(1, "ended($CODEC)V"),
    "${CODEC}->release()V" to Hook(1, "ended($CODEC)V"),
    "${SURFACE}->setFrameRate(FI)V" to Hook(3, "hint(${SURFACE}FI)V"),
    "${SURFACE}->setFrameRate(FII)V" to Hook(3, "hint(${SURFACE}FI)V"),
    "${SESSION}->setPlaybackState($STATE)V" to Hook(2, "state($SESSION$STATE)V"),
    "${SESSION}->release()V" to Hook(1, "closed($SESSION)V")
)

private fun hook(ins: Instruction): Hook? {
    if (ins.opcode != Opcode.INVOKE_VIRTUAL && ins.opcode != Opcode.INVOKE_VIRTUAL_RANGE) return null
    val ref = (ins as ReferenceInstruction).reference as? MethodReference ?: return null
    if (ref.definingClass != CODEC && ref.definingClass != SURFACE && ref.definingClass != SESSION) return null
    return calls[ref.toString()]
}

private fun callback(method: Method): String? {
    if (AccessFlags.STATIC.isSet(method.accessFlags) || method.returnType != "V") return null
    return when (method.name) {
        "onOutputBufferAvailable" -> if (method.parameterTypes.joinToString("") == "${CODEC}I$INFO")
            "invoke-static/range {p1 .. p3}, $BRIDGE->output(${CODEC}I$INFO)V" else null
        "onOutputFormatChanged" -> if (method.parameterTypes.joinToString("") == "$CODEC$FORMAT")
            "invoke-static/range {p1 .. p2}, $BRIDGE->format($CODEC$FORMAT)V" else null
        "onFrameRendered" -> if (method.parameterTypes.joinToString("") == "${CODEC}JJ")
            "invoke-static/range {p1 .. p3}, $BRIDGE->presented(${CODEC}J)V" else null
        else -> null
    }
}

private fun MutableMethod.instrument(index: Int, ins: Instruction, hook: Hook) {
    val invoke = when (ins) {
        is FiveRegisterInstruction -> {
            val regs = listOf(ins.registerC, ins.registerD, ins.registerE, ins.registerF, ins.registerG)
                .take(hook.words).joinToString(", ") { "v$it" }
            "invoke-static {$regs}"
        }
        is RegisterRangeInstruction ->
            "invoke-static/range {v${ins.startRegister} .. v${ins.startRegister + hook.words - 1}}"
        else -> throw PatchException("Unknown invocation encoding in $name")
    }
    val bridgeCall = "$invoke, $BRIDGE->${hook.target}"
    // A dequeue call returns an index and must stay immediately before its move-result.
    if (hook.replace) replaceInstruction(index, bridgeCall)
    else addInstruction(index + 1, bridgeCall)
}

private fun injectObservers(): Map<String, Int> {
    val counts = mutableMapOf<String, Int>()
    fun count(name: String) { counts[name] = (counts[name] ?: 0) + 1 }
    classDefForEach { cls ->
        if (cls.type.startsWith("Ldev/cadence/")) return@classDefForEach
        for (original in cls.methods) {
            val code = original.implementation ?: continue
            val callback = callback(original)
            if (callback == null && code.instructions.none { hook(it) != null }) continue
            val method = mutableClassDefBy(cls).methods.first { it == original }
            val instructions = method.implementation!!.instructions
            for (i in instructions.indices.reversed()) {
                val ins = instructions[i]
                val hook = hook(ins) ?: continue
                method.instrument(i, ins, hook)
                count(hook.target.substringBefore('('))
            }
            if (callback != null) {
                method.addInstruction(0, callback)
                count(method.name)
            }
        }
    }
    return counts
}

private fun installLifecycle() {
    val pkg = packageMetadata.packageName
    if (apps.none { it.id == pkg }) throw PatchException("Unsupported package $pkg")
    resourceXml("AndroidManifest.xml").use { xml ->
        val app = xml.root.children("application").single()
        val isTv = app.elements("category").any { it.attribute("android:name") == LEANBACK } ||
            xml.root.children("uses-feature").any {
                it.attribute("android:name") == "android.software.leanback" &&
                    it.attribute("android:required") != "false"
            }
        if (!isTv) throw PatchException("A TV build with a Leanback launcher or required TV feature is needed.")
        if (app.children("provider").any { it.attribute("android:name") == PROVIDER }) {
            throw PatchException("Already patched. Please supply the original APK.")
        }
        // A private, data-less initializer registers ActivityLifecycleCallbacks before the first
        // Activity. No modification of an obfuscated Application or player hierarchy is required.
        app.appendChild("provider") {
            setAttribute("android:name", PROVIDER)
            setAttribute("android:authorities", "$pkg.cadence.init")
            setAttribute("android:exported", "false")
        }
    }
}

@Suppress("unused")
val cadencePatch = patch(
    name = "Match video frame rate",
    description = "Android TV · Choisit un mode d’écran compatible avec la vidéo et restaure la préférence de la fenêtre en fin de lecture. Expérimental.",
    default = true
) {
    compatibleWith(*apps.map { (id, label, tested, kind) ->
        Compatibility(
            packageName = id, name = label, formFactor = FormFactor.TV, apkFileType = kind,
            targets = listOf(
                AppTarget(
                    version = tested, isExperimental = true, minSdk = 26,
                    description = "Lancement sur émulateur. Lecture protégée et sortie HDMI à confirmer."
                ),
                AppTarget(
                    version = null, isExperimental = true, minSdk = 26,
                    description = "Autre version TV. Le lecteur et la signature peuvent être incompatibles."
                )
            )
        )
    }.toTypedArray())
    extendWith("extensions/cadence.mpe")
    execute {
        installLifecycle()
        val n = injectObservers()
        log.info("Raccord — ${packageMetadata.packageName} ${packageMetadata.versionName} — $n")
        val codec = "configured" in n && ("rendered" in n || "onFrameRendered" in n ||
            ("started" in n && "state" in n))
        if (!codec && "hint" !in n) {
            throw PatchException("No usable Java video path. A native or split player may require the companion app.")
        }
    }
}

@Suppress("unused")
val primeOffersPatch = patch(
    name = "Hide paid Prime Video offers",
    description = "Prime Video TV · Masque dans le menu les offres reconnues au panier jaune. Filtre visuel expérimental. Active aussi les restrictions d’achat Amazon.",
    default = false
) {
    val prime = apps.first { it.id == "com.amazon.amazonvideo.livingroom" }
    compatibleWith(Compatibility(
        packageName = prime.id, name = prime.label, formFactor = FormFactor.TV, apkFileType = prime.kind,
        targets = listOf(
            AppTarget(
                version = prime.tested, isExperimental = true, minSdk = 26,
                description = "Menu Ignite, format 16:9. Certaines offres peuvent rester visibles."
            ),
            AppTarget(
                version = null, isExperimental = true, minSdk = 26,
                description = "Autre version TV. Le filtre exige une présentation compatible."
            )
        )
    ))
    dependsOn(cadencePatch)
    execute {
        if (packageMetadata.packageName != prime.id) throw PatchException("Prime Video TV is required")
        resourceXml("AndroidManifest.xml").use { xml ->
            val app = xml.root.children("application").single()
            app.appendChild("meta-data") {
                setAttribute("android:name", "dev.cadence.tv.catalogue")
                setAttribute("android:value", "true")
            }
        }
        log.info("Raccord — Prime catalogue ON")
    }
}

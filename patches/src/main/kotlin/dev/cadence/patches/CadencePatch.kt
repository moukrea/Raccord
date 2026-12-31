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
private const val VARIANT = "-><init>(JLjava/lang/String;JLjava/lang/Long;Ljava/lang/Long;" +
    "Ljava/lang/Integer;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;" +
    "Ljava/lang/Long;Ljava/lang/Double;)V"
private const val VIEW = "Lcom/bamtechmedia/dominguez/player/api/PlaybackExperienceView;"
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

private fun hook(method: Method, ins: Instruction): Hook? {
    if (ins.opcode != Opcode.INVOKE_VIRTUAL && ins.opcode != Opcode.INVOKE_VIRTUAL_RANGE) return null
    val ref = (ins as ReferenceInstruction).reference as? MethodReference ?: return null
    if (ref.definingClass == VIEW && ref.toString() == "$VIEW->setRequest(Lxdj;)V" &&
        method.toString().endsWith("->onCreate(Landroid/os/Bundle;)V")) {
        return Hook(2, "attach(Landroid/view/View;Ljava/lang/Object;)V", true)
    }
    if (ref.definingClass != CODEC && ref.definingClass != SURFACE && ref.definingClass != SESSION) return null
    return calls[ref.toString()]
}

private fun callback(method: Method): String? {
    if (AccessFlags.STATIC.isSet(method.accessFlags)) return null
    if (method.definingClass.startsWith("Lcom/amazon/livingroom/mediapipelinebackend/")) {
        when (method.toString()) {
            "Lcom/amazon/livingroom/mediapipelinebackend/MediaPipelineBackendEngine;->onVideoMetadata(IIID)I",
            "Lcom/amazon/livingroom/mediapipelinebackend/AvSampleStream\$BufferHolder;->setVideoFormat(IIIDF)I",
            "Lcom/amazon/livingroom/mediapipelinebackend/FtvMpbInstance;->onVideoMetadata(IILjava/lang/String;D)I" ->
                return "invoke-static/range {p4 .. p5}, $BRIDGE->videoRate(D)V"
        }
    }
    if ((method.definingClass == "Lcom/disney/dmp/internal/pbo/PlaybackVariant;" ||
            method.definingClass == "Lcom/dss/sdk/internal/media/PlaybackVariant;") &&
        method.toString() == method.definingClass + VARIANT) {
        // Receiver and the two long arguments occupy five words. The boxed Double is last.
        return "invoke-static/range {p14 .. p14}, $BRIDGE->variantRate(Ljava/lang/Double;)V"
    }
    if (method.returnType != "V") return null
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
    if (hook.target.startsWith("configured(")) {
        val start = when (ins) {
            is FiveRegisterInstruction -> "invoke-static {v${ins.registerD}, v${ins.registerE}}"
            is RegisterRangeInstruction ->
                "invoke-static/range {v${ins.startRegister + 1} .. v${ins.startRegister + 2}}"
            else -> throw PatchException("Unknown configure encoding in $name")
        }
        addInstruction(index, "$start, $BRIDGE->preparing($FORMAT$SURFACE)V")
    }
}

private fun injectObservers(): Map<String, Int> {
    val counts = mutableMapOf<String, Int>()
    fun count(name: String) { counts[name] = (counts[name] ?: 0) + 1 }
    classDefForEach { cls ->
        if (cls.type.startsWith("Ldev/cadence/")) return@classDefForEach
        for (original in cls.methods) {
            val code = original.implementation ?: continue
            val callback = callback(original)
            if (callback == null && code.instructions.none { hook(original, it) != null }) continue
            val method = mutableClassDefBy(cls).methods.first { it == original }
            val instructions = method.implementation!!.instructions
            for (i in instructions.indices.reversed()) {
                val ins = instructions[i]
                val hook = hook(original, ins) ?: continue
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
        if (pkg == "com.amazon.amazonvideo.livingroom") {
            app.appendChild("activity") {
                setAttribute("android:name", "dev.cadence.tv.PrepareScreen")
                setAttribute("android:exported", "false")
            }
        }
        // A private initializer registers lifecycle callbacks before the first Activity.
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
    description = "Prepare a matching Android TV refresh rate before full-screen playback. Prime may ask you to press Play again. Experimental.",
    default = true
) {
    compatibleWith(*apps.map { (id, label, tested, kind) ->
        Compatibility(
            packageName = id, name = label, formFactor = FormFactor.TV, apkFileType = kind,
            targets = listOf(
                AppTarget(
                    version = tested, isExperimental = true, minSdk = 26,
                    description = "TV launch tested. Display mode support depends on the device and HDMI chain."
                ),
                AppTarget(
                    version = null, isExperimental = true, minSdk = 26,
                    description = "Other TV version. Player and signing compatibility may vary."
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
    description = "Hide recognised paid cards, promotions, Subscriptions and Store in the TV menu. Experimental visual filter. Use Amazon purchase restrictions separately.",
    default = false
) {
    val prime = apps.first { it.id == "com.amazon.amazonvideo.livingroom" }
    compatibleWith(Compatibility(
        packageName = prime.id, name = prime.label, formFactor = FormFactor.TV, apkFileType = prime.kind,
        targets = listOf(
            AppTarget(
                version = prime.tested, isExperimental = true, minSdk = 26,
                description = "Ignite menu, 16:9. Some offers can remain visible."
            ),
            AppTarget(
                version = null, isExperimental = true, minSdk = 26,
                description = "Other TV version. The filter requires a compatible layout."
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

package dev.cadence.addon

import app.morphe.patcher.Patcher
import app.morphe.patcher.PatcherConfig
import app.morphe.patcher.patch.*
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.zip.ZipFile

/** No access to Raccord storage or keys. Android runs this code under a different app UID. */
internal object Engine {
    data class Source(val file: File, val digest: String, val signer: String, val selected: List<String>)
    data class Target(val id: String, val name: String, val code: Long, val certificate: String, val sdk: Int,
                      val abi: ApkArchitecture)
    data class Info(val title: String, val version: String, val signer: String, val fingerprint: String)

    // Read the signature and manifest without instantiating a single class from the bundle.
    fun check(file: File): Info {
        val signer = requireNotNull(PatchBundleSignature.verify(file))
        ZipFile(file).use { zip ->
            val names = mutableSetOf<String>()
            var bytes = 0L
            val entries = zip.entries().asSequence()
            for (entry in entries) {
                val path = entry.name
                require(names.size < 30000 && names.add(path) && !path.startsWith('/') &&
                        !path.contains("../") && !path.contains('\\') && entry.size in 0..(32L shl 20))
                bytes += entry.size
                require(bytes <= 96L shl 20)
            }
            require((zip.getEntry("classes.dex")?.size ?: 0) > 0)
        }
        val manifest = requireNotNull(PatchBundleManifest.of(file))
        require(!manifest.requiresNewerPatcher("2.9.2"))
        return Info(manifest.name ?: "Morphe", manifest.version.orEmpty(), signer,
            PatchBundleSignature.fingerprint(signer))
    }

    private fun compatible(patch: Patch, target: Target, dependency: Boolean = false): Boolean {
        @Suppress("DEPRECATION")
        if (patch is ResourcePatch || patch is RawResourcePatch) return false
        if (patch.availability?.resolve(InstallerType.STANDARD, target.abi) == PatchAvailability.UNAVAILABLE) return false
        if (patch.options.values.any { runCatching { it.value }.isFailure }) return false
        val declarations = patch.compatibility
        val compatible = if (declarations.isNullOrEmpty()) dependency else declarations.any { item ->
            (item.packageName == target.id || dependency && item.packageName == null) &&
                item.supports(FormFactor.TV) &&
                // Disney+ shares a package with its phone app. Require a TV declaration.
                (target.id != "com.disney.disneyplus" || item.formFactor == FormFactor.TV ||
                        (dependency && item.packageName == null)) &&
                (item.signatures.isNullOrEmpty() || item.signatures.orEmpty().any { it.equals(target.certificate, true) }) &&
                item.targets.any { it.supports(target.name, target.code) && (it.minSdk ?: 0) <= target.sdk }
        }
        return compatible && patch.dependencies.all { compatible(it, target, true) }
    }

    fun patches(source: Source, target: Target): Map<String, Patch> {
        require(target.id == "com.amazon.amazonvideo.livingroom" || target.id == "com.disney.disneyplus")
        val info = check(source.file)
        require(info.signer == source.signer)
        val available = loadPatchesFromDex(setOf(source.file), source.file.parentFile)
            .filter { it.name != null && compatible(it, target) }
        return available.groupBy { it.name!! }.filter { (name, matches) ->
            matches.size == 1 && name.isNotBlank() && name.length <= 120 && name.none { it.isISOControl() }
                && name !in setOf("Match video frame rate", "Hide paid Prime Video offers")
        }.mapValues { it.value.single() }.toSortedMap()
    }

    fun apply(sources: List<Source>, target: Target, input: File, output: File, work: File) {
        val selected = linkedSetOf<Patch>()
        for (source in sources) {
            require(source.selected.isNotEmpty())
            val candidates = patches(source, target)
            for (name in source.selected) {
                val patch = requireNotNull(candidates[name]) { "Selection is no longer compatible" }
                require(selected.none { it.name == name } && selected.add(patch))
            }
        }
        require(selected.isNotEmpty())
        val config = PatcherConfig(apkFile = input, temporaryFilesPath = work, validate = true)
        Patcher(config).use { engine ->
            val meta = engine.context.packageMetadata
            require(meta.packageName == target.id && meta.versionName == target.name &&
                    meta.versionCode.toLong() == (target.code and 0xffffffffL))
            engine += selected
            val completed = mutableSetOf<Patch>()
            runBlocking {
                engine.invoke().collect { result ->
                    result.exception?.let { throw it }
                    completed += result.patch
                }
            }
            check(completed.containsAll(selected))
            engine.writeApk(output)
        }
    }
}

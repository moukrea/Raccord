package dev.cadence.addon

import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.*
import android.util.Log
import app.morphe.patcher.patch.ApkArchitecture
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One request per binding. Only read-only file descriptors cross the UID boundary.
 * No signing, package installation, network permission or player account data here.
 */
class PatchService : Service() {
    private val worker = HandlerThread("Morphe")
    private val used = AtomicBoolean()
    private lateinit var port: Messenger

    override fun onCreate() {
        super.onCreate()
        worker.start()
        port = Messenger(Handler(worker.looper) { request ->
            if (request.replyTo != null && used.compareAndSet(false, true) &&
                packageManager.getPackagesForUid(request.sendingUid)?.contains("dev.cadence.companion") == true &&
                packageManager.checkSignatures(Process.myUid(), request.sendingUid) == PackageManager.SIGNATURE_MATCH) {
                handle(request)
            }
            true
        })
    }

    override fun onBind(intent: Intent) = port.binder

    override fun onUnbind(intent: Intent?): Boolean {
        // Each run starts with a fresh class loader, without any previous patch's static state.
        Process.killProcess(Process.myPid())
        return false
    }

    @Suppress("DEPRECATION")
    private fun receive(data: Bundle, key: String, dest: File, max: Long): String {
        val fd = requireNotNull(data.getParcelable<ParcelFileDescriptor>(key))
        val digest = MessageDigest.getInstance("SHA-256")
        ParcelFileDescriptor.AutoCloseInputStream(fd).use { input ->
            require(fd.statSize in 1..max)
            dest.outputStream().use { out ->
                // Mark read-only before writing any dynamic code (Android 14+).
                require(dest.setReadOnly())
                var length = 0L
                val buffer = ByteArray(65536)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    length += n
                    require(length <= max)
                    digest.update(buffer, 0, n)
                    out.write(buffer, 0, n)
                }
                check(length > 0)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun handle(request: Message) {
        val response = Message.obtain(null, request.what)
        val reply = Bundle()
        val work = File(cacheDir, "run")
        var result: ParcelFileDescriptor? = null
        var stage = "verify"
        try {
            work.deleteRecursively()
            check(work.mkdirs())
            val data = request.data
            val spec = JSONObject(requireNotNull(data.getString("spec")))
            val sources = spec.getJSONArray("sources")
            require(sources.length() in 1..4)
            val inputs = (0 until sources.length()).map { i ->
                val source = sources.getJSONObject(i)
                val file = File(work, "source-$i.mpp")
                val hash = receive(data, "source$i", file, 24L shl 20)
                require(hash == source.getString("digest"))
                val names = source.getJSONArray("patches")
                require(names.length() <= 32)
                Engine.Source(file, hash, source.getString("signer"), List(names.length()) { names.getString(it) })
            }
            val info = JSONObject()
            if (request.what == 1) {
                val checked = Engine.check(inputs.single().file)
                info.put("name", checked.title.take(100)).put("version", checked.version.take(40))
                    .put("signer", checked.signer).put("fingerprint", checked.fingerprint)
            } else {
                stage = "list"
                val target = Engine.Target(spec.getString("id"), spec.getString("version"), spec.getLong("code"),
                    spec.getString("certificate"), Build.VERSION.SDK_INT, ApkArchitecture.valueOf(spec.getString("abi")))
                when (request.what) {
                    2 -> {
                        val patches = JSONArray()
                        val choices = Engine.patches(inputs.single(), target)
                        require(choices.size <= 64)
                        choices.forEach { (name, patch) ->
                            val deps = patch.dependencies.mapNotNull { it.name }.take(8)
                            patches.put(JSONObject().put("name", name).put("description", patch.description.orEmpty().take(360))
                                .put("dependencies", deps.joinToString(", ").take(200))
                                .put("options", patch.options.size))
                        }
                        info.put("available", patches)
                    }
                    3 -> {
                        stage = "apply"
                        val base = File(work, "base.apk")
                        val output = File(work, "result.apk")
                        receive(data, "base", base, 256L shl 20)
                        Engine.apply(inputs, target, base, output, File(work, "scratch"))
                        require(output.length() in 1..(256L shl 20))
                        result = ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_READ_ONLY)
                        reply.putParcelable("output", result)
                    }
                    else -> error("Unknown operation")
                }
            }
            reply.putString("result", info.toString())
        } catch (problem: Throwable) {
            Log.w("RaccordModule", "$stage failed: " + problem.javaClass.simpleName)
            reply.putString("error", if (problem is OutOfMemoryError) "memory" else stage)
        } finally {
            try {
                response.data = reply
                request.replyTo.send(response)
            } catch (_: RemoteException) {
                // User cancelled and left the screen.
            } finally {
                result?.close()
                work.deleteRecursively()
            }
        }
    }
}

import java.security.MessageDigest

plugins { kotlin("jvm") version "2.4.21" }

repositories {
    google { content { includeGroup("com.android.tools.build") } }
    maven("https://jitpack.io") {
        content { includeGroup("com.github.MorpheApp"); includeGroup("com.github.MorpheApp.smali") }
    }
    mavenCentral()
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
    sourceSets.main { kotlin.srcDir("src") }
}
java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

// Only the optional, separately installed module links to the GPL Morphe runtime.
val pins = file("dependencies.txt").readLines().filter { it.isNotBlank() }.associate {
    it.substringBefore(" ") to it.substringAfter(" ")
}
val runtime = configurations.create("runtime") { isTransitive = false }
dependencies {
    for (id in pins.keys) runtime(id)
    compileOnly(files(runtime))
    compileOnly(files(System.getenv("ANDROID_HOME") + "/platforms/android-35/android.jar"))
}
val checkPins = tasks.register("checkPins") {
    doLast {
        val artifacts = runtime.resolvedConfiguration.resolvedArtifacts
        check(artifacts.size == pins.size)
        artifacts.forEach {
            val actual = MessageDigest.getInstance("SHA-256").digest(it.file.readBytes())
                .joinToString("") { b -> "%02x".format(b) }
            check(actual == pins[it.moduleVersion.id.toString()]) { "Checksum mismatch for ${it.name}" }
        }
    }
}
tasks.compileKotlin { dependsOn(checkPins) }
tasks.register<Sync>("moduleInputs") {
    dependsOn(checkPins)
    from(runtime, tasks.jar)
    into(layout.buildDirectory.dir("inputs"))
}

// A small, separately compiled MPP for the disposable TV lab. Never a module input.
kotlin.sourceSets.test { kotlin.srcDir("../tests/morphe") }
dependencies { testCompileOnly(files(runtime)) }
tasks.compileTestKotlin { dependsOn(checkPins) }
tasks.register<Jar>("labPatch") {
    from(sourceSets.test.get().output)
    archiveFileName.set("fixture.jar")
    destinationDirectory.set(layout.buildDirectory.dir("lab"))
    manifest.attributes("Name" to "Raccord lab", "Version" to "1.0", "Patcher-Version" to "2.9.2")
}

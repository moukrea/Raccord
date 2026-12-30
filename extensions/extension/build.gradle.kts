extension {
    name = "extensions/cadence.mpe"
}

android {
    namespace = "dev.cadence.tv"
    sourceSets.getByName("main").java.srcDir(rootProject.file("shared/src/main/java"))
}

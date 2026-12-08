buildscript {
    repositories { mavenCentral(); gradlePluginPortal() }
    dependencies { classpath("com.gradleup.shadow:shadow-gradle-plugin:9.4.1") }
}
plugins { java }
apply(plugin = "com.gradleup.shadow")
val libs = fileTree("../../build/libs-graal-25.0.4") { include("*.jar") }
dependencies { implementation(libs) }
java { toolchain { languageVersion = JavaLanguageVersion.of(25) } }
tasks.named<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>("shadowJar") {
    archiveFileName = "reloc.jar"
    // As graalmc does it.
    relocate("org.graalvm", "graal.graalvm")
    relocate("com.oracle.svm", "graal.svm")
    mergeServiceFiles()
    exclude("module-info.class", "META-INF/versions/*/module-info.class")
    manifest { attributes("Automatic-Module-Name" to "reloctest", "Multi-Release" to "true", "Main-Class" to "reloctest.Main") }
}

// The same relocation, but string constants (module names, class names in reflection) stay as they are.
val relocNoStrings by tasks.registering(com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar::class) {
    archiveFileName = "reloc-nostrings.jar"
    from(sourceSets.main.get().output)
    configurations = listOf(project.configurations.runtimeClasspath.get())
    relocate("org.graalvm", "graal.graalvm") { skipStringConstants = true }
    relocate("com.oracle.svm", "graal.svm") { skipStringConstants = true }
    mergeServiceFiles()
    exclude("module-info.class", "META-INF/versions/*/module-info.class")
    manifest { attributes("Automatic-Module-Name" to "reloctest", "Multi-Release" to "true", "Main-Class" to "reloctest.Main") }
}

// No relocation at all: one shaded jar, as the "GraalJS" Modrinth mod's -all jar.
val plain by tasks.registering(com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar::class) {
    archiveFileName = "plain.jar"
    from(sourceSets.main.get().output)
    configurations = listOf(project.configurations.runtimeClasspath.get())
    mergeServiceFiles()
    exclude("module-info.class", "META-INF/versions/*/module-info.class")
    manifest { attributes("Automatic-Module-Name" to "reloctest", "Multi-Release" to "true", "Main-Class" to "reloctest.Main") }
}

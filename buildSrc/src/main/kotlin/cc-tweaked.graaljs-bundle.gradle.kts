// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// GraalJS in a mod jar (option C of benchmarks/graaljs/GATES.md; NeoForge since Phase 18.2, Fabric since 18.6).
//
// By default the GraalJS jars are not jar-in-jar-ed but stored as plain resources under META-INF/cc-rhino/graaljs (with
// an index.txt), and GraalJSLoader loads them in a class loader of its own:
// - NeoForge: no module layer, where a GraalVM JDK's own org.graalvm modules would clash with jar-in-jar copies;
// - Fabric: not on Knot's class path, where another mod bundling Truffle / GraalJS of another version would win or
//   mix with ours (Fabric keeps one copy per nested jar, the newest);
// - both: GraalJS is in no other configuration, so the published POM does not pull it into addons.
// Dev runs get the jars through -Dcc-rhino.graaljs.classpath. -PgraaljsIsolated=false leaves it to the build script
// (jar-in-jar, as before), see `graaljsIsolated` in the forge / fabric scripts.

plugins {
    java
}

val graaljsIsolated = providers.gradleProperty("graaljsIsolated").map { it.toBoolean() }.getOrElse(true)
val graaljsGroups = listOf("polyglot", "js", "regex", "sdk", "shadowed", "truffle").map { "org.graalvm.$it" }

val graaljsIsolatedJars by configurations.registering {
    isCanBeResolved = true
    isCanBeConsumed = false
    isTransitive = false
}

if (graaljsIsolated) {
    val libs = project.extensions.getByType<VersionCatalogsExtension>().named("libs")
    dependencies {
        for (lib in libs.findBundle("graaljs").get().get()) add(graaljsIsolatedJars.name, "${lib.module}:${lib.version}")
    }

    configurations.matching { it.name != graaljsIsolatedJars.name }.configureEach {
        for (group in graaljsGroups) exclude(group = group)
    }

    val graaljsIndex by tasks.registering {
        val jars = graaljsIsolatedJars
        val output = layout.buildDirectory.file("graaljs/index.txt")
        inputs.files(jars)
        outputs.file(output)
        doLast { output.get().asFile.writeText(jars.get().files.joinToString("\n", postfix = "\n") { it.name }) }
    }

    tasks.named<Jar>("jar") {
        into("META-INF/cc-rhino/graaljs") {
            from(graaljsIsolatedJars)
            from(graaljsIndex)
        }
    }

    tasks.matching { it.name.startsWith("run") }.withType<JavaExec>().configureEach {
        val jars = graaljsIsolatedJars.get()
        jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dcc-rhino.graaljs.classpath=${jars.asPath}") })
    }
}

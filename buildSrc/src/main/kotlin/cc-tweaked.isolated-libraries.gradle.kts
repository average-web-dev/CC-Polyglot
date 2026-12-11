// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The libraries the language runtimes are built on (GraalJS, Cobalt), isolated in a class loader of their own (option C
// of benchmarks/graaljs/GATES.md at the git tag graaljs-eval; core.host.IsolatedLoader).
//
// Their jars are not jar-in-jar-ed but stored as plain resources under META-INF/cc-polyglot/<id> (with an index.txt):
// - NeoForge: no module layer, where a GraalVM JDK's own org.graalvm modules would clash with jar-in-jar copies;
// - Fabric: not on Knot's class path, where another mod bundling the library in another version would win or mix with
//   ours (Fabric keeps one copy per nested jar, the newest);
// - both: the library is in no other configuration, so the published POM does not pull it into addons.
// Dev runs get the jars through -Dcc-polyglot.<id>.classpath. -PgraaljsIsolated=false leaves GraalJS to the build
// script (jar-in-jar, as before), see `graaljsIsolated` in the forge / fabric scripts; Cobalt is always isolated.

plugins {
    java
}

val libs = project.extensions.getByType<VersionCatalogsExtension>().named("libs")

/** Bundle [modules] as the isolated library [id]; [groups] / [excluded] keep them out of every other configuration. */
fun isolatedLibrary(id: String, modules: List<String>, excluded: List<Pair<String, String?>>) {
    val jars = configurations.register("${id}IsolatedJars") {
        isCanBeResolved = true
        isCanBeConsumed = false
        isTransitive = false
    }
    dependencies {
        for (module in modules) add(jars.name, module)
    }

    configurations.matching { it.name != jars.name }.configureEach {
        for ((group, module) in excluded) {
            if (module == null) exclude(group = group) else exclude(group = group, module = module)
        }
    }

    val index = tasks.register("${id}Index") {
        val output = layout.buildDirectory.file("isolated/$id/index.txt")
        inputs.files(jars)
        outputs.file(output)
        doLast { output.get().asFile.writeText(jars.get().files.joinToString("\n", postfix = "\n") { it.name }) }
    }

    tasks.named<Jar>("jar") {
        into("META-INF/cc-polyglot/$id") {
            from(jars)
            from(index)
        }
    }

    tasks.matching { it.name.startsWith("run") }.withType<JavaExec>().configureEach {
        val files = jars.get()
        jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dcc-polyglot.$id.classpath=${files.asPath}") })
    }
}

val graaljsIsolated = providers.gradleProperty("graaljsIsolated").map { it.toBoolean() }.getOrElse(true)
if (graaljsIsolated) {
    isolatedLibrary(
        "graaljs",
        libs.findBundle("graaljs").get().get().map { "${it.module}:${it.version}" },
        listOf("polyglot", "js", "regex", "sdk", "shadowed", "truffle").map { "org.graalvm.$it" to null },
    )
}

val cobalt = libs.findLibrary("cobalt").get().get()
isolatedLibrary("cobalt", listOf("${cobalt.module}:${cobalt.version}"), listOf(cobalt.module.group to cobalt.module.name))

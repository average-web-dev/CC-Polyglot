// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

import cc.tweaked.gradle.*
import java.time.Duration
import net.neoforged.moddevgradle.dsl.RunModel

plugins {
    id("cc-tweaked.forge")
    id("cc-tweaked.mod")
    id("cc-tweaked.mod-publishing")
    id("cc-tweaked.isolated-libraries")
}

val modVersion: String by extra

val allProjects = listOf(":core-api", ":core", ":forge-api").map { evaluationDependsOn(it) }

// GraalJS: isolated in its own class loader by default (cc-tweaked.isolated-libraries). -PgraaljsIsolated=false jar-in-jars
// the jars instead; -PgraaljsForGraalVM=true then leaves out the modules a GraalVM JDK has itself (that jar does not
// start on a stock JDK).
val graaljsIsolated = providers.gradleProperty("graaljsIsolated").map { it.toBoolean() }.getOrElse(true)
val graaljsForGraalVM = providers.gradleProperty("graaljsForGraalVM").map { it.toBoolean() }.getOrElse(false)
val graalvmProvided = setOf(
    "org.graalvm.sdk:collections",
    "org.graalvm.sdk:word",
    "org.graalvm.sdk:nativeimage",
    "org.graalvm.truffle:truffle-compiler",
)
if (!graaljsIsolated && graaljsForGraalVM) {
    configurations.configureEach {
        for (module in graalvmProvided) exclude(group = module.substringBefore(':'), module = module.substringAfter(':'))
    }
}

cct {
    inlineProject(":common")
    allProjects.forEach { externalSources(it) }
}

neoForge {
    val cc_polyglot by mods.registering {
        cct.sourceDirectories.get().forEach {
            if (it.classes) sourceSet(it.sourceSet)
        }
    }

    val ccPolyglotDatagen by mods.registering {
        cct.sourceDirectories.get().forEach {
            if (it.classes) sourceSet(it.sourceSet)
        }
        sourceSet(sourceSets.datagen.get())
    }

    val testMod by mods.registering {
        sourceSet(sourceSets.testMod.get())
        sourceSet(sourceSets.testFixtures.get())
        sourceSet(project(":core").sourceSets["testFixtures"])
    }

    val exampleMod by mods.registering {
        sourceSet(sourceSets.examples.get())
    }

    runs {
        configureEach {
            ideName = "${name.capitalise()} (Forge)"
            systemProperty("forge.logging.markers", "REGISTRIES")
            systemProperty("forge.logging.console.level", "debug")
            loadedMods.add(cc_polyglot)

            ideFolderName = "Forge"
        }

        // The ROM straight from :core:transpileTypeScript's output, read on every boot: a rebuilt ROM
        // (./gradlew :core:transpileTypeScript --continuous) only needs a `reboot` in game. The directory has the
        // layout of data/cc_polyglot/ in the jar (rom/).
        val romDir = project.project(":core").layout.buildDirectory.dir("generated/romData").getAbsolutePath()

        register("client") {
            client()
            // The client source set's classpath: main's plus the client-only mods (clientRuntimeOnly: JEI, Jade).
            sourceSet = sourceSets.client
            systemProperty("cc-polyglot.rom-dir", romDir)
        }

        register("server") {
            server()
            gameDirectory = file("run/server")
            programArgument("--nogui")
            systemProperty("cc-polyglot.rom-dir", romDir)
        }

        fun RunModel.configureForData(mod: String, sourceSet: SourceSet) {
            clientData()
            gameDirectory = file("run/run${name.capitalise()}")
            programArguments.addAll(
                "--mod", mod, "--all",
                "--output",
                layout.buildDirectory.dir(sourceSet.getTaskName("generateResources", null))
                    .getAbsolutePath(),
                "--existing", project.project(":common").file("src/${sourceSet.name}/resources/").absolutePath,
                "--existing", project.file("src/${sourceSet.name}/resources/").absolutePath,
            )
        }

        register("data") {
            configureForData("cc_polyglot", sourceSets.main.get())
            loadedMods = listOf(ccPolyglotDatagen.get())
            sourceSet = sourceSets.datagen
        }

        fun RunModel.configureForGameTest() {
            systemProperty(
                "cctest.sources",
                project.project(":common").file("src/testMod/resources").absolutePath,
            )
            // The test computers' programs, compiled from TypeScript (see :common:transpileTestModTypeScript).
            systemProperty(
                "cctest.computer-sources",
                project.project(":common").layout.buildDirectory.dir("generated/testModJs/computer").getAbsolutePath(),
            )

            programArgument("--mixin.config=cc_polyglot-gametest.mixins.json")
            loadedMods.add(testMod)
            sourceSet = sourceSets.testMod

            jvmArgument("-ea")
        }

        register("testClient") {
            client()
            gameDirectory = file("run/testClient")
            configureForGameTest()

            systemProperty("cctest.tags", "client,common")
        }

        register("gametest") {
            type = "gameTestServer"
            configureForGameTest()

            systemProperty("forge.logging.console.level", "info")
            systemProperty(
                "cctest.gametest-report",
                layout.buildDirectory.dir("test-results/runGametest.xml").getAbsolutePath(),
            )
            gameDirectory = file("run/gametest")
        }

        // The gametests again, with CC: Tweaked installed next to CC: Polyglot (see runGametestWithCCTweaked).
        register("gametestWithCCTweaked") {
            type = "gameTestServer"
            configureForGameTest()

            systemProperty("forge.logging.console.level", "info")
            systemProperty(
                "cctest.gametest-report",
                layout.buildDirectory.dir("test-results/runGametestWithCCTweaked.xml").getAbsolutePath(),
            )
            systemProperty("cctest.with-cc-tweaked", "true")
            gameDirectory = file("run/gametestWithCCTweaked")
        }

        register("exampleClient") {
            client()
            loadedMods.add(exampleMod.get())
        }

        register("exampleData") {
            configureForData("examplemod", sourceSets.examples.get())
            loadedMods.add(exampleMod.get())
            sourceSet = sourceSets.examples
        }
    }
}

configurations {
    // Force a more recent version of ASM, so we're compatible with Java 25.
    configureEach { resolutionStrategy.force(libs.asm) }

    register("testWithIris") {
        isCanBeConsumed = false
        isCanBeResolved = true
    }

    register("ccTweaked") {
        isCanBeConsumed = false
        isCanBeResolved = true
        isTransitive = false
    }

    // Declare a configuration for projects which are on the compile and runtime classpath, but not treated as
    // dependencies. This is used for our local projects.
    val localImplementation by registering {
        isCanBeResolved = false
        isCanBeConsumed = false
    }
    compileClasspath { extendsFrom(localImplementation.get()) }
    runtimeClasspath { extendsFrom(localImplementation.get()) }
}

dependencies {
    compileOnly(libs.jetbrainsAnnotations)
    annotationProcessorEverywhere(libs.autoService)

    compileOnly(libs.bundles.externalMods.forge.compile)
    clientRuntimeOnly(libs.bundles.externalMods.forge.runtime)
    compileOnly(libs.create.forge) { isTransitive = false }

    // Depend on our other projects.
    "localImplementation"(project(":core"))
    "localImplementation"(commonClasses(project(":forge-api")))
    clientImplementation(clientClasses(project(":forge-api")))

    jarJar(libs.jzlib)
    // ScriptUtil reads jspecify's @Nullable at run time (options records); neither Minecraft nor NeoForge ships it.
    jarJar(libs.jspecify)
    // GraalJS (Phase 18.2): with -PgraaljsIsolated=false every jar one by one jar-in-jar-ed (otherwise resources for
    // IsolatedLoader, see cc-tweaked.isolated-libraries).
    if (!graaljsIsolated) {
        for (lib in libs.bundles.graaljs.get()) {
            if (graaljsForGraalVM && lib.module.toString() in graalvmProvided) continue
            jarJar("${lib.module}:${lib.version}") { isTransitive = false }
        }
    }
    // Minecraft 26.1 ships netty 4.2 with codec-http; socks and proxy come with us (as upstream does).
    jarJar(libs.netty.socks)
    jarJar(libs.netty.proxy)

    testFixturesApi(libs.bundles.test)
    testFixturesApi(libs.bundles.kotlin)

    testAnnotationProcessor(libs.autoService)
    testImplementation(testFixtures(project(":core")))
    testImplementation(libs.bundles.test)
    testRuntimeOnly(libs.bundles.testRuntime)

    testModImplementation(testFixtures(project(":core")))
    testModImplementation(testFixtures(project(":forge")))

    testFixturesImplementation(testFixtures(project(":core")))

    "testWithIris"(libs.iris.forge)
    "testWithIris"(libs.sodium.forge)

    "ccTweaked"(libs.ccTweaked.forge)
}

// Compile tasks

tasks.processResources {
    inputs.property("modVersion", modVersion)
    inputs.property("neoVersion", libs.versions.neoForge)

    var props = mapOf(
        "neoVersion" to libs.versions.neoForge.get(),
        "file" to mapOf("jarVersion" to modVersion),
    )

    filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
}

tasks.jar {
    // Include all classes from other projects except core.
    val coreSources = project(":core").sourceSets["main"]
    for (source in cct.sourceDirectories.get()) {
        if (source.classes && source.sourceSet != coreSources) from(source.sourceSet.output)
    }

    // Include core separately, along with the relocated netty classes.
    from(zipTree(project(":core").tasks.named("shadowJar", AbstractArchiveTask::class).map { it.archiveFile })) {
        // Only our own service registrations (the language providers) of core's META-INF.
        exclude {
            it.path.startsWith("META-INF/") && it.path != "META-INF/services" &&
                !it.path.startsWith("META-INF/services/dev.averagewebdev.ccpolyglot.")
        }
    }
}

tasks.sourcesJar {
    for (source in cct.sourceDirectories.get()) from(source.sourceSet.allSource)
}

// Check tasks

tasks.test {
    systemProperty("cct.test-files", layout.buildDirectory.dir("tmp/testFiles").getAbsolutePath())
}

val runGametest = tasks.named<JavaExec>("runGametest") {
    usesService(MinecraftRunnerService.get(gradle))
    // -PgraalvmHome=<JDK> runs it on that JDK, e.g. a GraalVM whose compiler fits the bundled GraalJS, to check the JIT.
    providers.gradleProperty("graalvmHome").orNull?.let { home ->
        javaLauncher.unset()
        setExecutable(file(home).resolve("bin/java").absolutePath)
    }
}

val runGametestWithCCTweaked = tasks.named<JavaExec>("runGametestWithCCTweaked") {
    description = "Runs the gametests with CC: Tweaked installed next to CC: Polyglot (#76)."
    usesService(MinecraftRunnerService.get(gradle))
    withInstalledMods(configurations["ccTweaked"], file("run/gametestWithCCTweaked"), provided = setOf("jzlib"))
}

// Every game test run copies the compiled test computer programs into its world.
tasks.matching { it.name.startsWith("runGametest") || it.name == "runTestClient" }.configureEach {
    dependsOn(":common:transpileTestModTypeScript")
}
// A computer that never goes idle stops the gametest server ticking (it waits for idle computers): fail instead of
// hanging. A whole run takes a few minutes.
tasks.matching { it.name.startsWith("runGametest") }.configureEach {
    timeout = Duration.ofMinutes(20)
    // The run directory keeps its server config, so a changed default (an energy cost) would not reach the tests.
    // run/<name without "run"> is the loaders' run directory; the working directory is only set when the game starts.
    val serverConfig = file("run/${name.removePrefix("run").replaceFirstChar { it.lowercase() }}/config/cc_polyglot-server.toml")
    doFirst { serverConfig.delete() }
}
cct.jacoco(runGametest)
tasks.check { dependsOn(runGametest) }


val runGametestClient by tasks.registering(ClientJavaExec::class) {
    description = "Runs client-side gametests with no mods"
    copyFromForge("runTestClient")
    tags("client")
}
cct.jacoco(runGametestClient)

val runGametestClientWithIris by tasks.registering(ClientJavaExec::class) {
    description = "Runs client-side gametests with Iris"
    copyFromForge("runTestClient")

    tags("iris")
    classpath += configurations["testWithIris"]

    withComplementaryShaders()
}
cct.jacoco(runGametestClientWithIris)

tasks.register("checkClient") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Runs all client-only checks."
    dependsOn(runGametestClient, runGametestClientWithIris)
}

modPublishing {
    output = tasks.jar
}

// TODO: Remove once https://github.com/modrinth/minotaur/pull/72 is merged.
modrinth { loaders = listOf("neoforge") }

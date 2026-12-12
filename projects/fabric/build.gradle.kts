// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

import cc.tweaked.gradle.*
import java.time.Duration
import net.fabricmc.loom.configuration.ide.RunConfigSettings

plugins {
    id("cc-tweaked.fabric")
    id("cc-tweaked.mod")
    id("cc-tweaked.mod-publishing")
    id("cc-tweaked.isolated-libraries")
}

val modVersion: String by extra
val graaljsIsolated = providers.gradleProperty("graaljsIsolated").map { it.toBoolean() }.getOrElse(true)

val allProjects = listOf(":core-api", ":core", ":fabric-api").map { evaluationDependsOn(it) }
cct {
    inlineProject(":common")
    allProjects.forEach { externalSources(it) }
}

fun addRemappedConfiguration(name: String) {
    configurations.create(name) {
        isCanBeConsumed = false
        isCanBeResolved = true
    }
}

addRemappedConfiguration("testWithSodium")
addRemappedConfiguration("testWithIris")

configurations {
    register("ccTweaked") {
        isCanBeConsumed = false
        isCanBeResolved = true
        isTransitive = false
    }

    // Declare some configurations which are both included (jar-in-jar-ed) and a normal dependency (so they appear in
    // our POM).
    val includeRuntimeOnly by registering {
        isCanBeConsumed = false
        isCanBeResolved = false
    }
    val includeImplementation by registering {
        isCanBeConsumed = false
        isCanBeResolved = false
    }

    include { extendsFrom(includeRuntimeOnly.get(), includeImplementation.get()) }
    runtimeOnly { extendsFrom(includeRuntimeOnly.get()) }
    implementation { extendsFrom(includeImplementation.get()) }

    // Declare a configuration for projects which are on the compile and runtime classpath, but not treated as
    // dependencies. This is used for our local projects.
    val localImplementation by registering {
        isCanBeResolved = false
        isCanBeConsumed = false
    }
    compileClasspath { extendsFrom(localImplementation.get()) }
    runtimeClasspath { extendsFrom(localImplementation.get()) }

    configureEach {
        resolutionStrategy.dependencySubstitution {
            all {
                val requested = requested
                // Architectury only publishes a "dev" jar. For might want to fix that in our maven, but for now fixup
                // Gradle resolution.
                if (requested is ModuleComponentSelector && requested.group == "dev.architectury" && requested.module == "architectury") {
                    artifactSelection { selectArtifact("jar", null, "dev") }
                }
            }
        }
    }
}

dependencies {
    "ccTweaked"(libs.ccTweaked.fabric)

    compileOnly(libs.bundles.externalMods.fabric.compile) {
        exclude("net.fabricmc", "fabric-loader")
        exclude("net.fabricmc.fabric-api")
    }

    clientRuntimeOnly(libs.bundles.externalMods.fabric.runtime) {
        exclude("net.fabricmc", "fabric-loader")
        exclude("net.fabricmc.fabric-api")
    }

    "testWithSodium"(libs.sodium.fabric)
    "testWithIris"(libs.iris.fabric)
    "testWithIris"(libs.sodium.fabric)

    // GraalJS: isolated in its own class loader by default (cc-tweaked.isolated-libraries, Phase 18.6). With
    // -PgraaljsIsolated=false every jar is bundled one by one and Fabric puts them on the class path (as in 18.2).
    if (!graaljsIsolated) {
        for (lib in libs.bundles.graaljs.get()) "includeRuntimeOnly"("${lib.module}:${lib.version}") { isTransitive = false }
    }
    "includeRuntimeOnly"(libs.jzlib)
    "includeRuntimeOnly"(libs.netty.http)
    "includeRuntimeOnly"(libs.netty.socks)
    "includeRuntimeOnly"(libs.netty.proxy)

    "includeImplementation"(libs.nightConfig.core)
    "includeImplementation"(libs.nightConfig.toml)
    // ScriptUtil reads jspecify's @Nullable at run time (options records); Minecraft does not ship it.
    "includeRuntimeOnly"(libs.jspecify)

    // Tech Reborn's "Energy" API — Fabric's de-facto Forge Energy equivalent. Bundled (jar-in-jar) so turtles
    // can be charged/discharged without the player installing it separately.
    implementation(libs.teamRebornEnergy) {
        exclude("net.fabricmc", "fabric-loader")
        exclude("net.fabricmc.fabric-api")
    }
    include(libs.teamRebornEnergy)

    // Pull in our other projects. See comments in MinecraftConfigurations on this nastiness.
    "localImplementation"(project(":core"))
    "localImplementation"(commonClasses(project(":fabric-api")))
    clientImplementation(clientClasses(project(":fabric-api")))

    annotationProcessorEverywhere(libs.autoService)

    testModImplementation(testFixtures(project(":core")))
    testModImplementation(testFixtures(project(":fabric")))

    testImplementation(libs.bundles.test)
    testRuntimeOnly(libs.bundles.testRuntime)
    testRuntimeOnly(libs.fabric.junit)

    testFixturesImplementation(testFixtures(project(":core")))
}

loom {
    accessWidenerPath = project(":common").file("src/main/resources/cc_polyglot.accesswidener")

    mods {
        register("cc_polyglot") {
            // Configure sources when running via the IDE. Note these don't add build dependencies (hence why it's safe
            // to use common), only change how the launch.cfg file is generated.
            cct.sourceDirectories.get().forEach { sourceSet(it.sourceSet) }

            // Running via Gradle
            dependency(dependencies.project(":core").apply { isTransitive = false })
        }

        register("cctest") {
            sourceSet(sourceSets.testMod.get())
            sourceSet(project(":common").sourceSets.testMod.get())
        }

        register("examplemod") {
            sourceSet(sourceSets.examples.get())
        }
    }

    runs {
        configureEach {
            generateRunConfig = true
            ideConfigFolder = "Fabric"

            systemProperties.put("fabric-tag-conventions-v2.missingTagTranslationWarning", "VERBOSE")
        }

        // The ROM straight from :core:transpileTypeScript's output, read on every boot: a rebuilt ROM
        // (./gradlew :core:transpileTypeScript --continuous) only needs a `reboot` in game. The directory has the
        // layout of data/cc_polyglot/ in the jar (rom/).
        val romDir = project(":core").layout.buildDirectory.dir("generated/romData").getAbsolutePath()

        named("client") {
            displayName = "Client"
            systemProperties.put("cc-polyglot.rom-dir", romDir)
        }

        named("server") {
            displayName = "Server"
            runDirectory = layout.projectDirectory.dir("run/server")
            systemProperties.put("cc-polyglot.rom-dir", romDir)
        }

        fun RunConfigSettings.configureForData(sourceSet: SourceSet) {
            client()
            runDirectory = layout.buildDirectory.dir("run${name.capitalise()}")
            systemProperties.put("fabric-api.datagen", "true")
            systemProperties.put(
                "fabric-api.datagen.output-dir",
                layout.buildDirectory.dir(sourceSet.getTaskName("generateResources", null)).getAbsolutePath(),
            )
            systemProperties.put("fabric-api.datagen.strict-validation", "true")
        }

        register("data") {
            displayName = "Datagen"
            configureForData(sourceSets.main.get())
            sourceSet = sourceSets.datagen.name
        }

        fun RunConfigSettings.configureForGameTest() {
            sourceSet = sourceSets.testMod.name

            val testSources = project(":common").file("src/testMod/resources/data/cctest").absolutePath
            systemProperties.put("cctest.sources", testSources)
            // The test computers' programs, compiled from TypeScript (see :common:transpileTestModTypeScript).
            systemProperties.put(
                "cctest.computer-sources",
                project(":common").layout.buildDirectory.dir("generated/testModJs/computer").getAbsolutePath(),
            )

            // Load cctest last, so it can override resources. This bypasses Fabric's shuffling of mods
            systemProperties.put("fabric.debug.loadLate", "cctest")

            jvmArguments.add("-ea")
        }

        val testClient by registering {
            displayName = "Test Client"
            client()
            configureForGameTest()

            runDirectory = layout.projectDirectory.dir("run/testClient")
            systemProperties.put("cctest.tags", "client,common")
        }

        register("gametest") {
            displayName = "Game Test"
            server()
            configureForGameTest()

            systemProperties.put("fabric-api.gametest", "true")
            systemProperties.put(
                "fabric-api.gametest.report-file",
                layout.buildDirectory.dir("test-results/runGametest.xml").getAbsolutePath(),
            )
            runDirectory = layout.projectDirectory.dir("run/gametest")
        }

        // The gametests again, with CC: Tweaked installed next to CC: Polyglot (see runGametestWithCCTweaked).
        register("gametestWithCCTweaked") {
            displayName = "Game Test with CC: Tweaked"
            server()
            configureForGameTest()

            systemProperties.put("fabric-api.gametest", "true")
            systemProperties.put(
                "fabric-api.gametest.report-file",
                layout.buildDirectory.dir("test-results/runGametestWithCCTweaked.xml").getAbsolutePath(),
            )
            systemProperties.put("cctest.with-cc-tweaked", "true")
            runDirectory = layout.projectDirectory.dir("run/gametestWithCCTweaked")
        }

        register("exampleClient") {
            client()
            displayName = "Example Mod Client"
            sourceSet = sourceSets.examples.name
        }

        register("exampleData") {
            displayName = "Example Mod Datagen"
            configureForData(sourceSets.examples.get())
            sourceSet = sourceSets.examples.name
        }
    }
}

tasks.processResources {
    inputs.property("modVersion", modVersion)

    var props = mapOf("version" to modVersion)

    filesMatching("fabric.mod.json") { expand(props) }
}

tasks.jar {
    for (source in cct.sourceDirectories.get()) {
        if (source.classes && source.external) from(source.sourceSet.output)
    }
}

tasks.sourcesJar {
    for (source in cct.sourceDirectories.get()) from(source.sourceSet.allSource)
}

val validateMixinNames by tasks.registering(net.fabricmc.loom.task.ValidateMixinNameTask::class) {
    source(sourceSets.main.get().output)
    source(sourceSets.client.get().output)
    source(sourceSets.testMod.get().output)
}
tasks.check { dependsOn(validateMixinNames) }

tasks.test { dependsOn(tasks.generateDLIConfig) }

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
    withInstalledMods(configurations["ccTweaked"], file("run/gametestWithCCTweaked"))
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
    copyFrom("runTestClient")

    tags("client")
}
cct.jacoco(runGametestClient)

val runGametestClientWithSodium by tasks.registering(ClientJavaExec::class) {
    description = "Runs client-side gametests with Sodium"
    copyFrom("runTestClient")

    tags("sodium")
    classpath += configurations["testWithSodium"]
}
cct.jacoco(runGametestClientWithSodium)

val runGametestClientWithIris by tasks.registering(ClientJavaExec::class) {
    description = "Runs client-side gametests with Iris"
    copyFrom("runTestClient")

    tags("iris")
    classpath += configurations["testWithIris"]

    withComplementaryShaders()
}
cct.jacoco(runGametestClientWithIris)

tasks.register("checkClient") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Runs all client-only checks."
    dependsOn(runGametestClient, runGametestClientWithSodium, runGametestClientWithIris)
}

modPublishing {
    output = tasks.jar
}

modrinth {
    required.project("fabric-api")
}

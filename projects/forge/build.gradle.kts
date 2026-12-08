// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

import cc.tweaked.gradle.*
import net.neoforged.moddevgradle.dsl.RunModel

plugins {
    id("cc-tweaked.forge")
    id("cc-tweaked.mod")
    id("cc-tweaked.mod-publishing")
}

val modVersion: String by extra

val allProjects = listOf(":core-api", ":core", ":forge-api").map { evaluationDependsOn(it) }

// GraalJS prototype (#83): -PgraaljsForGraalVM=true builds for a GraalVM JDK. Its system modules org.graalvm.collections,
// .word, .nativeimage and .truffle.compiler clash with the bundled jars of the same name in NeoForge's module layers
// ("Module … reads more than one module named org.graalvm.word"), so they are left out of the jar and the dev runs.
val graaljsForGraalVM = providers.gradleProperty("graaljsForGraalVM").map { it.toBoolean() }.getOrElse(false)
val graalvmProvided = setOf(
    "org.graalvm.sdk:collections",
    "org.graalvm.sdk:word",
    "org.graalvm.sdk:nativeimage",
    "org.graalvm.truffle:truffle-compiler",
)
if (graaljsForGraalVM) {
    configurations.configureEach {
        for (module in graalvmProvided) exclude(group = module.substringBefore(':'), module = module.substringAfter(':'))
    }
}

// -PgraaljsIsolated=true: one jar for both kinds of JDK. The GraalJS jars are not jar-in-jar-ed (no module layer) but
// stored as plain resources under META-INF/cc-rhino/graaljs, and GraalJSLoader loads them in a class loader of its own
// below the mod's, parent first, so that a GraalVM JDK's own org.graalvm modules win. Dev runs get the jars through
// -Dcc-rhino.graaljs.classpath instead.
val graaljsIsolated = providers.gradleProperty("graaljsIsolated").map { it.toBoolean() }.getOrElse(false)
val graaljsGroups = listOf("polyglot", "js", "regex", "sdk", "shadowed", "truffle").map { "org.graalvm.$it" }
val graaljsIsolatedJars by configurations.registering {
    isCanBeResolved = true
    isCanBeConsumed = false
    isTransitive = false
}
if (graaljsIsolated) {
    configurations.matching { it.name != graaljsIsolatedJars.name }.configureEach {
        for (group in graaljsGroups) exclude(group = group)
    }
}

cct {
    inlineProject(":common")
    allProjects.forEach { externalSources(it) }
}

neoForge {
    val computercraft by mods.registering {
        cct.sourceDirectories.get().forEach {
            if (it.classes) sourceSet(it.sourceSet)
        }
    }

    val computercraftDatagen by mods.registering {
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
            ideName = "Forge - ${name.capitalise()}"
            systemProperty("forge.logging.markers", "REGISTRIES")
            systemProperty("forge.logging.console.level", "debug")
            loadedMods.add(computercraft)
        }

        // The bios and ROM straight from :core:transpileTypeScript's output, read on every boot: a rebuilt ROM
        // (./gradlew :core:transpileTypeScript --continuous) only needs a `reboot` in game.
        val romDir = project.project(":core").layout.buildDirectory.dir("generated/js").getAbsolutePath()

        register("client") {
            client()
            systemProperty("cc-rhino.rom-dir", romDir)
        }

        register("server") {
            server()
            gameDirectory = file("run/server")
            programArgument("--nogui")
            systemProperty("cc-rhino.rom-dir", romDir)
        }

        fun RunModel.configureForData(mod: String, sourceSet: SourceSet) {
            data()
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
            configureForData("computercraft", sourceSets.main.get())
            loadedMods = listOf(computercraftDatagen.get())
        }

        fun RunModel.configureForGameTest() {
            systemProperty(
                "cctest.sources",
                project.project(":common").file("src/testMod/resources/data/cctest").absolutePath,
            )
            // The test computers' programs, compiled from TypeScript (see :common:transpileTestModTypeScript).
            systemProperty(
                "cctest.computer-sources",
                project.project(":common").layout.buildDirectory.dir("generated/testModJs/computer").getAbsolutePath(),
            )

            programArgument("--mixin.config=computercraft-gametest.mixins.json")
            loadedMods.add(testMod)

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

        // The GraalJS prototype (#83): only GraalJS_Test, with every computer on GraalJS.
        register("gametestGraal") {
            type = "gameTestServer"
            configureForGameTest()

            systemProperty("forge.logging.console.level", "info")
            systemProperty("cctest.tags", "graaljs")
            systemProperty("cc-rhino.engine", "graaljs")
            systemProperty(
                "cctest.gametest-report",
                layout.buildDirectory.dir("test-results/runGametestGraal.xml").getAbsolutePath(),
            )
            gameDirectory = file("run/gametestGraal")
        }

        register("exampleClient") {
            client()
            loadedMods.add(exampleMod.get())
        }

        register("exampleData") {
            configureForData("examplemod", sourceSets.examples.get())
            loadedMods.add(exampleMod.get())
        }
    }
}

configurations {
    // Force a more recent version of ASM, so we're compatible with Java 25.
    configureEach { resolutionStrategy.force(libs.asm) }

    additionalRuntimeClasspath { extendsFrom(jarJar.get()) }

    val testAdditionalRuntimeClasspath by registering {
        isCanBeResolved = true
        isCanBeConsumed = false
        // Prevent ending up with multiple versions of libraries on the classpath.
        shouldResolveConsistentlyWith(additionalRuntimeClasspath.get())
    }

    for (testConfig in listOf("testClientAdditionalRuntimeClasspath", "gametestAdditionalRuntimeClasspath", "gametestGraalAdditionalRuntimeClasspath")) {
        named(testConfig) { extendsFrom(testAdditionalRuntimeClasspath.get()) }
    }

    register("testWithIris") {
        isCanBeConsumed = false
        isCanBeResolved = true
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

    clientCompileOnly(variantOf(libs.emi) { classifier("api") })
    compileOnly(libs.bundles.externalMods.forge.compile)
    clientRuntimeOnly(libs.bundles.externalMods.forge.runtime)
    compileOnly(libs.create.forge) { isTransitive = false }

    // Depend on our other projects.
    "localImplementation"(project(":core"))
    "localImplementation"(commonClasses(project(":forge-api")))
    clientImplementation(clientClasses(project(":forge-api")))

    jarJar(libs.jzlib)
    // Rhino is the JS engine the computer runs on; jar-in-jar it (and so put it on the runtime classpath) as it
    // is not provided by Minecraft. Without this `org.mozilla.javascript.*` is missing at runtime.
    jarJar(libs.rhino)
    // The GraalJS prototype (#83): every GraalJS jar, jar-in-jar-ed one by one (without the GraalVM JDK's own modules
    // when building for a GraalVM JDK, see graalvmProvided above).
    for (lib in libs.bundles.graaljs.get()) {
        if (graaljsIsolated) {
            graaljsIsolatedJars.name("${lib.module}:${lib.version}")
            continue
        }
        if (graaljsForGraalVM && lib.module.toString() in graalvmProvided) continue
        jarJar("${lib.module}:${lib.version}") { isTransitive = false }
    }
    // We don't jar-in-jar our additional netty dependencies (see the tasks.jarJar configuration), but still want them
    // on the legacy classpath.
    additionalRuntimeClasspath(libs.netty.http) { isTransitive = false }
    additionalRuntimeClasspath(libs.netty.socks) { isTransitive = false }
    additionalRuntimeClasspath(libs.netty.proxy) { isTransitive = false }

    testFixturesApi(libs.bundles.test)
    testFixturesApi(libs.bundles.kotlin)

    testImplementation(testFixtures(project(":core")))
    testImplementation(libs.bundles.test)
    testRuntimeOnly(libs.bundles.testRuntime)

    testModImplementation(testFixtures(project(":core")))
    testModImplementation(testFixtures(project(":forge")))

    // Ensure our test fixture dependencies are on the classpath
    "testAdditionalRuntimeClasspath"(libs.bundles.kotlin)
    "testAdditionalRuntimeClasspath"(libs.bundles.test)

    testFixturesImplementation(testFixtures(project(":core")))

    "testWithIris"(libs.iris.forge)
    "testWithIris"(libs.sodium.forge)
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
        exclude("META-INF/**")
    }
}

if (graaljsIsolated) {
    val graaljsIndex by tasks.registering {
        val jars = graaljsIsolatedJars
        val output = layout.buildDirectory.file("graaljs/index.txt")
        inputs.files(jars)
        outputs.file(output)
        doLast { output.get().asFile.writeText(jars.get().files.joinToString("\n", postfix = "\n") { it.name }) }
    }

    tasks.jar {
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

tasks.sourcesJar {
    for (source in cct.sourceDirectories.get()) from(source.sourceSet.allSource)
}

// Check tasks

tasks.test {
    systemProperty("cct.test-files", layout.buildDirectory.dir("tmp/testFiles").getAbsolutePath())
}

val runGametest = tasks.named<JavaExec>("runGametest") {
    usesService(MinecraftRunnerService.get(gradle))
}

// Every game test run copies the compiled test computer programs into its world.
tasks.matching { it.name.startsWith("runGametest") || it.name == "runTestClient" }.configureEach {
    dependsOn(":common:transpileTestModTypeScript")
}
cct.jacoco(runGametest)
tasks.check { dependsOn(runGametest) }

// GraalJS prototype (#83): -PgraalvmHome=<JDK> runs the GraalJS game test on that JDK, e.g. an Oracle GraalVM whose
// compiler matches -PgraaljsVersion, to check Truffle's JIT.
providers.gradleProperty("graalvmHome").orNull?.let { home ->
    tasks.named<JavaExec>("runGametestGraal") {
        javaLauncher.unset()
        setExecutable(file(home).resolve("bin/java").absolutePath)
    }
}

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

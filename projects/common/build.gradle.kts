// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

import cc.tweaked.gradle.*

plugins {
    id("cc-tweaked.vanilla")
    id("cc-tweaked.illuaminate")
    id("cc-tweaked.mod")
    id("cc-tweaked.publishing")
}

minecraft {
    accessWideners(
        "src/main/resources/cc_polyglot.accesswidener",
        "src/main/resources/cc_polyglot-common.accesswidener",
    )
}

configurations {
    register("tsDoclet")
}

repositories {
    exclusiveContent {
        forRepositories(maven("https://maven.neoforged.net/releases"))
        filter {
            includeModule("org.spongepowered", "mixin")
        }
    }
}

dependencies {
    // Pull in our other projects. See comments in MinecraftConfigurations on this nastiness.
    api(project(":core"))
    api(commonClasses(project(":common-api")))
    clientApi(clientClasses(project(":common-api")))

    compileOnly(libs.mixin)
    compileOnly(libs.mixinExtra)
    compileOnly(libs.bundles.externalMods.common)
    clientCompileOnly(variantOf(libs.emi) { classifier("api") })

    annotationProcessorEverywhere(libs.autoService)
    testFixturesAnnotationProcessor(libs.autoService)

    testImplementation(testFixtures(project(":core")))
    testImplementation(libs.bundles.test)
    testRuntimeOnly(libs.bundles.testRuntime)

    testImplementation(libs.asm)
    testImplementation(libs.asm.commons)
    testImplementation(libs.jmh)
    testAnnotationProcessor(libs.jmh.processor)

    testModCompileOnly(libs.mixin)
    testModImplementation(testFixtures(project(":core")))
    testModImplementation(testFixtures(project(":common")))
    testModImplementation(libs.bundles.kotlin)

    testFixturesImplementation(testFixtures(project(":core")))

    "tsDoclet"(project(":tsdoclet"))
}

illuaminate {
    version = libs.versions.illuaminate
}

val generateTsTypes by tasks.registering(Javadoc::class) {
    description = "Generate the TypeScript .d.ts declarations and module man page references from @ScriptFunction methods."
    group = JavaBasePlugin.DOCUMENTATION_GROUP

    val sourceSets = listOf(sourceSets.main.get(), project(":core").sourceSets.main.get(), project(":core-api").sourceSets.main.get())
    for (sourceSet in sourceSets) {
        source(sourceSet.java)
        classpath += sourceSet.compileClasspath
    }

    // The TypeScript backend's output; other languages' backends would write build/types/<language>.
    val tsTypesDir = layout.buildDirectory.dir("types/js").get().asFile
    destinationDir = tsTypesDir
    doFirst { delete(tsTypesDir) } // remove stale outputs so renamed/removed types don't linger

    // Build the doclet (a project dependency) before running, and put it on the doclet path.
    val tsDoclet = configurations["tsDoclet"]
    dependsOn(tsDoclet)

    val options = options as StandardJavadocDocletOptions
    options.docletpath = tsDoclet.files.toList()
    options.doclet = "dev.averagewebdev.ccpolyglot.doclet.ApiDoclet"
    options.noTimestamp(false)

    javadocTool = javaToolchains.javadocToolFor { languageVersion = CCTweakedPlugin.JDK_VERSION }
}

// The generated types and man page references, checked in (19.7): a change of the script API shows up as a change of
// its declarations. checkTsTypes (part of check and test) fails when the build's output differs; updateTsTypes accepts
// it.
val tsTypesGolden = layout.projectDirectory.dir("src/test/types/js")

val checkTsTypes by tasks.registering {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Check that the generated types match the checked-in copy (src/test/types/js)."

    val generated = layout.buildDirectory.dir("types/js")
    inputs.dir(generated).withPropertyName("generated")
    inputs.dir(tsTypesGolden).withPropertyName("golden")
    dependsOn(generateTsTypes)

    doLast {
        val actualDir = generated.get().asFile
        val expectedDir = tsTypesGolden.asFile
        fun files(dir: File) = dir.walkTopDown().filter { it.isFile }.map { it.relativeTo(dir).invariantSeparatorsPath }.toSortedSet()
        val actual = files(actualDir)
        val expected = files(expectedDir)
        val problems = mutableListOf<String>()
        for (path in expected - actual) problems.add("removed: $path")
        for (path in actual - expected) problems.add("added: $path")
        for (path in actual.intersect(expected)) {
            val now = actualDir.resolve(path).readLines()
            val before = expectedDir.resolve(path).readLines()
            if (now == before) continue
            val line = (0 until maxOf(now.size, before.size)).first { now.getOrNull(it) != before.getOrNull(it) }
            problems.add("changed: $path, line ${line + 1}\n  was: ${before.getOrNull(line) ?: "(end)"}\n  now: ${now.getOrNull(line) ?: "(end)"}")
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "The generated types differ from src/test/types/js:\n" + problems.joinToString("\n") +
                    "\nIf the change is intended, run :common:updateTsTypes and commit the result.",
            )
        }
    }
}

val updateTsTypes by tasks.registering(Sync::class) {
    group = JavaBasePlugin.DOCUMENTATION_GROUP
    description = "Accept the generated types: copy them to src/test/types/js."
    from(generateTsTypes)
    into(tsTypesGolden)
}

checkTsTypes { mustRunAfter(updateTsTypes) }
tasks.check { dependsOn(checkTsTypes) }
tasks.test { dependsOn(checkTsTypes) }

// The programs run by the gametest computers (src/testMod/ts/computer/: startup.js and tests/<label>.js), type-checked
// against the ROM and API types and compiled with the ROM's compiler settings. The gametest runs copy the output into
// the test world (see the `cctest.computer-sources` property in the Forge/Fabric builds and CCTestCommand).
val transpileTestModTypeScript by tasks.registering(NpxExecToDir::class) {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Transpile the gametest computer programs under src/testMod/ts/ to JavaScript"

    inputs.files(fileTree("src/testMod/ts") { include("**/*.ts") }).withPropertyName("sources")
    inputs.file("src/testMod/ts/tsconfig.json").withPropertyName("tsconfig")
    val core = project(":core")
    inputs.file(core.file("src/ts/tsconfig.json")).withPropertyName("baseTsconfig")
    inputs.files(core.fileTree("src/ts/types") { include("**/*.ts") }).withPropertyName("romTypes")
    inputs.dir(layout.buildDirectory.dir("types/js")).withPropertyName("apiTypes")

    // Node modules are installed once for the whole repository, by :core (whose node project root is the root
    // project), so depend on that instead of this project's (non-existent) npmInstall.
    setDependsOn(listOf(":core:npmInstall", generateTsTypes))

    output = layout.buildDirectory.dir("generated/testModJs")

    inputs.files(
        core.file("src/build/compile-ts.mjs"), core.fileTree("src/build/babel-preset-graaljs"),
        rootProject.file("package-lock.json"),
    ).withPropertyName("compiler")
    args = listOf("tsx", "../core/src/build/compile-ts.mjs", "--project", "src/testMod/ts/tsconfig.json")
}

val lintLua by tasks.registering(IlluaminateExec::class) {
    group = JavaBasePlugin.VERIFICATION_GROUP
    description = "Lint Lua with illuaminate"

    // Config files
    inputs.file(rootProject.file("illuaminate.sexp")).withPropertyName("illuaminate.sexp")
    // Sources
    inputs.files(rootProject.fileTree("projects/web/src/frontend/mount")).withPropertyName("sources")

    args = listOf("lint")
    workingDir = rootProject.projectDir

    doFirst { if (System.getenv("GITHUB_ACTIONS") != null) println("::add-matcher::.github/matchers/illuaminate.json") }
    doLast { if (System.getenv("GITHUB_ACTIONS") != null) println("::remove-matcher owner=illuaminate::") }
}

fun MergeTrees.configureForDatagen(source: SourceSet, outputFolder: String) {
    output = layout.projectDirectory.dir(outputFolder)

    for (loader in listOf("forge", "fabric")) {
        mustRunAfter(":$loader:$name")
        source {
            input {
                from(project(":$loader").layout.buildDirectory.dir(source.getTaskName("generateResources", null)))
                exclude(".cache")
            }

            output = project(":$loader").layout.projectDirectory.dir(outputFolder)
        }
    }
}

val runData by tasks.registering(MergeTrees::class) {
    configureForDatagen(sourceSets.main.get(), "src/generated/resources")
}

val runExampleData by tasks.registering(MergeTrees::class) {
    configureForDatagen(sourceSets.examples.get(), "src/examples/generatedResources")
}

// We can't create accurate module metadata for our additional capabilities, so disable it.
project.tasks.withType(GenerateModuleMetadata::class.java).configureEach {
    isEnabled = false
}

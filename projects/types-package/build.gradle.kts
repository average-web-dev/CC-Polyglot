// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import cc.tweaked.gradle.ExecToDir
import cc.tweaked.gradle.NpxExecToDir

// The npm package @cc-polyglot/types (19.9): the generated API declarations (:common:generateTsTypes), the hand-written
// ROM types (core/src/ts/types) and a tsconfig base, for programs written outside the game. Every declaration file is
// a global script (interfaces, `declare module "x"`, `require("x")` overloads), so index.d.ts only references them.

plugins {
    base
}

val modVersion: String by extra

val generatedTypes = project(":common").layout.buildDirectory.dir("types/js")
val romTypes = project(":core").fileTree("src/ts/types") { include("*.d.ts") }

val typesPackage by tasks.registering(Sync::class) {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Lay out the @cc-polyglot/types package in build/package."

    dependsOn(":common:generateTsTypes")
    inputs.property("version", modVersion)

    into(layout.buildDirectory.dir("package"))
    from(generatedTypes) {
        include("*.d.ts")
        into("api")
    }
    from(romTypes) { into("rom") }
    from("src/package") {
        filesMatching("package.json") { expand("version" to modVersion) }
    }
    from(rootProject.file("LICENSES/MPL-2.0.txt")) { rename { "LICENSE" } }

    // References in a fixed order, so the package's content does not depend on the file system.
    doLast {
        val root = destinationDir
        val references = listOf("api", "rom").flatMap { dir ->
            root.resolve(dir).listFiles { file -> file.name.endsWith(".d.ts") }!!.map { "$dir/${it.name}" }.sorted()
        }
        root.resolve("index.d.ts").writeText(
            "// The types of CC: Polyglot $modVersion, generated from the mod's sources. See README.md.\n\n" +
                references.joinToString("") { "/// <reference path=\"./$it\" />\n" },
        )
    }
}

val npmPack by tasks.registering(ExecToDir::class) {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Pack the @cc-polyglot/types package into build/distributions (cc-polyglot-types-<version>.tgz)."

    inputs.files(typesPackage).withPropertyName("package")
    output = layout.buildDirectory.dir("distributions")

    executable = if (System.getProperty("os.name").lowercase().contains("windows")) "npm.cmd" else "npm"
    workingDir = layout.buildDirectory.dir("package").get().asFile
    argumentProviders.add(CommandLineArgumentProvider {
        listOf("pack", "--silent", "--pack-destination", output.get().asFile.absolutePath)
    })
}

tasks.assemble { dependsOn(npmPack) }

// The example project (src/test/example) with the packed package unpacked into its node_modules, as `npm i -D` would.
val typesExample by tasks.registering(Sync::class) {
    into(layout.buildDirectory.dir("example"))
    from("src/test/example")
    from(npmPack.map { tarTree(it.output.file("cc-polyglot-types-$modVersion.tgz")) }) {
        into("node_modules/@cc-polyglot/types")
        // npm packs everything under package/.
        eachFile { path = path.replaceFirst("/types/package/", "/types/") }
        includeEmptyDirs = false
    }
}

val checkTypesPackage by tasks.registering(NpxExecToDir::class) {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Type-check the example project against the packed @cc-polyglot/types package, check the hover docs."

    // tsc comes from the repository's node_modules, installed by :core (this project has no npmInstall of its own).
    setDependsOn(listOf(":core:npmInstall"))
    inputs.files(typesExample).withPropertyName("example")
    val script = file("src/test/check-example.mjs")
    inputs.file(script).withPropertyName("script")
    inputs.file(rootProject.file("package-lock.json")).withPropertyName("compiler")
    // Nothing is written (noEmit); the empty directory only makes the task up to date.
    output = layout.buildDirectory.dir("checkTypesPackage")

    val example = layout.buildDirectory.dir("example").get().asFile
    workingDir = example
    args = listOf("node", script.absolutePath, example.absolutePath)
}

tasks.check { dependsOn(checkTypesPackage) }
// CI runs `test`, not `check`.
tasks.register("test") { dependsOn(checkTypesPackage) }

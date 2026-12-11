// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import cc.tweaked.gradle.NpxExecToDir

// The documentation website (#51): a VitePress site with the hand-written pages in src/. `npm run docs:dev` serves it
// with live reload; buildDocs writes the static site to build/site.

plugins {
    base
}

val typesPackage = rootProject.file("projects/types-package/build/package")

// Lua's side of the API (Q31 of 20.L): the checked-in stubs of the native modules (kept current by
// :common:checkLuaTypes) and the hand-written ones of the ROM. The parity check compares it with TypeScript's;
// extractApi lays it out as the reference's Lua model.
val extractLua by tasks.registering(NpxExecToDir::class) {
    group = JavaBasePlugin.DOCUMENTATION_GROUP
    description = "Extract the modules and members of the Lua API from its LuaLS stubs."

    setDependsOn(listOf(":core:npmInstall"))
    mustRunAfter(":common:updateLuaTypes")
    val nativeStubs = rootProject.file("projects/common/src/test/types/lua")
    val romStubs = rootProject.file("projects/core/src/lua/types")
    inputs.dir(nativeStubs).withPropertyName("nativeStubs")
    inputs.dir(romStubs).withPropertyName("romStubs")
    inputs.files(fileTree("scripts")).withPropertyName("scripts")
    output = layout.buildDirectory.dir("lua")

    workingDir = projectDir
    args = listOf("node", file("scripts/extract-lua.mjs").absolutePath, output.get().file("lua.json").asFile.absolutePath,
        nativeStubs.absolutePath, romStubs.absolutePath)
}

// The language models of the API reference: TypeScript's (scripts/extract-ts.mjs over the @cc-polyglot/types
// package) and Lua's (scripts/lua-api.mjs: Lua's API laid out as TypeScript's), both by scripts/extract-api.mjs.
val extractApi by tasks.registering(NpxExecToDir::class) {
    group = JavaBasePlugin.DOCUMENTATION_GROUP
    description = "Extract the modules and members of the API reference from the types package and the Lua stubs."

    setDependsOn(listOf(":core:npmInstall", ":types-package:typesPackage"))
    inputs.dir(typesPackage).withPropertyName("types")
    inputs.files(extractLua).withPropertyName("lua")
    val exceptions = file("parity-exceptions.json")
    inputs.file(exceptions).withPropertyName("exceptions")
    inputs.files(fileTree("scripts")).withPropertyName("scripts")
    inputs.file(rootProject.file("package-lock.json")).withPropertyName("compiler")
    output = layout.buildDirectory.dir("api")

    workingDir = projectDir
    args = listOf("node", file("scripts/extract-api.mjs").absolutePath, typesPackage.absolutePath,
        output.get().asFile.absolutePath, layout.buildDirectory.file("lua/lua.json").get().asFile.absolutePath,
        exceptions.absolutePath)
}

// The programs and bash builtins of the program reference, with their man pages (scripts/extract-programs.mjs).
val extractPrograms by tasks.registering(NpxExecToDir::class) {
    group = JavaBasePlugin.DOCUMENTATION_GROUP
    description = "Extract the programs, bash builtins and man pages of the ROM for the program reference."

    setDependsOn(listOf(":core:npmInstall", ":core:transpileTypeScript"))
    val romData = rootProject.file("projects/core/build/generated/romData")
    val builtins = rootProject.file("projects/core/src/ts/rom/lib/internal/shell/builtins.ts")
    inputs.dir(romData).withPropertyName("rom")
    inputs.file(builtins).withPropertyName("builtins")
    inputs.files(fileTree("scripts")).withPropertyName("scripts")
    output = layout.buildDirectory.dir("programs")

    workingDir = projectDir
    args = listOf("node", file("scripts/extract-programs.mjs").absolutePath, romData.absolutePath, builtins.absolutePath,
        output.get().file("programs.json").asFile.absolutePath)
}

val buildDocs by tasks.registering(NpxExecToDir::class) {
    group = JavaBasePlugin.DOCUMENTATION_GROUP
    description = "Build the documentation website into build/site."

    // VitePress comes from the repository's node_modules, installed by :core (this project has no npmInstall of its own).
    setDependsOn(listOf(":core:npmInstall"))
    inputs.files(extractApi).withPropertyName("api")
    inputs.files(extractPrograms).withPropertyName("programs")
    inputs.files(fileTree("src")).withPropertyName("pages")
    inputs.files(fileTree("lang")).withPropertyName("fragments")
    inputs.files(fileTree("scripts")).withPropertyName("scripts")
    inputs.files(fileTree(".vitepress") { exclude("cache", ".temp") }).withPropertyName("config")
    inputs.file(rootProject.file("package-lock.json")).withPropertyName("packages")
    // The path the site is served below (the docs.yml workflow: /CC-Polyglot/ on GitHub Pages).
    inputs.property("base", providers.environmentVariable("DOCS_BASE").orElse("/"))
    output = layout.buildDirectory.dir("site")

    workingDir = projectDir
    // VitePress fails the build on a link to a page or file that does not exist.
    args = listOf("vitepress", "build", ".")
}

// The code blocks of the pages and of the language fragments are type-checked against the types package; `no-check`
// in a fence's info string skips one.
val checkDocs by tasks.registering(NpxExecToDir::class) {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Type-check the code blocks of the pages against the @cc-polyglot/types package."

    setDependsOn(listOf(":core:npmInstall", ":types-package:typesPackage"))
    inputs.files(fileTree("src") { include("**/*.md") }).withPropertyName("pages")
    inputs.files(fileTree("lang")).withPropertyName("fragments")
    inputs.dir(typesPackage).withPropertyName("types")
    val script = file("scripts/check-snippets.mjs")
    inputs.file(script).withPropertyName("script")
    inputs.file(rootProject.file("package-lock.json")).withPropertyName("compiler")
    // The snippets are written here and only type-checked.
    output = layout.buildDirectory.dir("snippets")

    workingDir = projectDir
    args = listOf(
        "node", script.absolutePath, typesPackage.absolutePath, output.get().asFile.absolutePath,
        file("src").absolutePath, file("lang/ts").absolutePath,
    )
}

// The Lua code blocks of the pages and fragments parse as Lua 5.2 and use only Lua's API, and the tutorials give each
// TypeScript block a Lua twin or list the page in lua-twin-exceptions.json (scripts/check-lua-snippets.mjs).
val checkLuaDocs by tasks.registering(NpxExecToDir::class) {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Check the Lua code blocks of the pages and that the tutorials have their Lua twins."

    setDependsOn(listOf(":core:npmInstall"))
    inputs.files(fileTree("src") { include("**/*.md") }).withPropertyName("pages")
    inputs.files(fileTree("lang/lua")).withPropertyName("fragments")
    inputs.files(extractLua).withPropertyName("lua")
    val script = file("scripts/check-lua-snippets.mjs")
    inputs.file(script).withPropertyName("script")
    val twins = file("lua-twin-exceptions.json")
    inputs.file(twins).withPropertyName("twins")
    inputs.file(rootProject.file("package-lock.json")).withPropertyName("parser")
    output = layout.buildDirectory.dir("checkLuaDocs")

    workingDir = projectDir
    args = listOf(
        "node", script.absolutePath, layout.buildDirectory.file("lua/lua.json").get().asFile.absolutePath,
        twins.absolutePath, file("src").absolutePath, file("lang/lua").absolutePath,
    )
}

// The API pages describe exactly the modules and members of the languages (scripts/check-api.mjs).
val checkApiDocs by tasks.registering(NpxExecToDir::class) {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Check that the API pages describe every module and member of the languages, and nothing else."

    setDependsOn(listOf(":core:npmInstall"))
    inputs.files(extractApi).withPropertyName("api")
    inputs.files(extractPrograms).withPropertyName("programs")
    inputs.files(fileTree("src/api")).withPropertyName("pages")
    inputs.files(fileTree("lang")).withPropertyName("fragments")
    inputs.files(fileTree("scripts")).withPropertyName("scripts")
    // Nothing is written; the empty directory only makes the task up to date.
    output = layout.buildDirectory.dir("checkApiDocs")

    workingDir = projectDir
    args = listOf(
        "node", file("scripts/check-api.mjs").absolutePath, layout.buildDirectory.dir("api").get().asFile.absolutePath,
        file("src/api").absolutePath, file("lang").absolutePath,
        layout.buildDirectory.file("programs/programs.json").get().asFile.absolutePath,
    )
}

// Every member has an example in each of its languages, but for the listed ones (scripts/check-examples.mjs).
val checkExamples by tasks.registering(NpxExecToDir::class) {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Check that every member of the API reference has an example in each language that has it."

    setDependsOn(listOf(":core:npmInstall"))
    inputs.files(extractApi).withPropertyName("api")
    inputs.files(fileTree("lang")).withPropertyName("fragments")
    val exceptions = file("example-exceptions.json")
    inputs.file(exceptions).withPropertyName("exceptions")
    inputs.files(fileTree("scripts")).withPropertyName("scripts")
    output = layout.buildDirectory.dir("checkExamples")

    workingDir = projectDir
    args = listOf(
        "node", file("scripts/check-examples.mjs").absolutePath,
        layout.buildDirectory.dir("api").get().asFile.absolutePath, file("lang").absolutePath, exceptions.absolutePath,
    )
}

val checkParity by tasks.registering(NpxExecToDir::class) {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Check that Lua has the modules and members of JavaScript, but for the listed exceptions."

    setDependsOn(listOf(":core:npmInstall"))
    inputs.files(extractApi).withPropertyName("api")
    inputs.files(extractLua).withPropertyName("lua")
    val exceptions = file("parity-exceptions.json")
    inputs.file(exceptions).withPropertyName("exceptions")
    inputs.files(fileTree("scripts")).withPropertyName("scripts")
    output = layout.buildDirectory.dir("checkParity")

    workingDir = projectDir
    args = listOf(
        "node", file("scripts/check-parity.mjs").absolutePath,
        layout.buildDirectory.file("api/ts.json").get().asFile.absolutePath,
        layout.buildDirectory.file("lua/lua.json").get().asFile.absolutePath,
        exceptions.absolutePath,
    )
}

tasks.assemble { dependsOn(buildDocs) }
tasks.check { dependsOn(buildDocs, checkDocs, checkLuaDocs, checkApiDocs, checkExamples, checkParity) }
// CI runs `test`, not `check`.
tasks.register("test") { dependsOn(buildDocs, checkDocs, checkLuaDocs, checkApiDocs, checkExamples, checkParity) }

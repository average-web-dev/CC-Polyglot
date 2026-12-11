// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import cc.tweaked.gradle.NpxExecToDir

// The documentation website (#51): a VitePress site with the hand-written pages in src/. `npm run docs:dev` serves it
// with live reload; buildDocs writes the static site to build/site.

plugins {
    base
}

val buildDocs by tasks.registering(NpxExecToDir::class) {
    group = JavaBasePlugin.DOCUMENTATION_GROUP
    description = "Build the documentation website into build/site."

    // VitePress comes from the repository's node_modules, installed by :core (this project has no npmInstall of its own).
    setDependsOn(listOf(":core:npmInstall"))
    inputs.files(fileTree("src")).withPropertyName("pages")
    inputs.files(fileTree(".vitepress") { exclude("cache") }).withPropertyName("config")
    inputs.file(rootProject.file("package-lock.json")).withPropertyName("packages")
    // The path the site is served below (the docs.yml workflow: /CC-Polyglot/ on GitHub Pages).
    inputs.property("base", providers.environmentVariable("DOCS_BASE").orElse("/"))
    output = layout.buildDirectory.dir("site")

    workingDir = projectDir
    // VitePress fails the build on a link to a page or file that does not exist.
    args = listOf("vitepress", "build", ".")
}

// The code blocks of the pages are type-checked against the types package; `no-check` in a fence's info string skips one.
val checkDocs by tasks.registering(NpxExecToDir::class) {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Type-check the code blocks of the pages against the @cc-polyglot/types package."

    setDependsOn(listOf(":core:npmInstall", ":types-package:typesPackage"))
    inputs.files(fileTree("src") { include("**/*.md") }).withPropertyName("pages")
    val types = rootProject.file("projects/types-package/build/package")
    inputs.dir(types).withPropertyName("types")
    val script = file("scripts/check-snippets.mjs")
    inputs.file(script).withPropertyName("script")
    inputs.file(rootProject.file("package-lock.json")).withPropertyName("compiler")
    // The snippets are written here and only type-checked.
    output = layout.buildDirectory.dir("snippets")

    workingDir = projectDir
    args = listOf("node", script.absolutePath, types.absolutePath, output.get().asFile.absolutePath, file("src").absolutePath)
}

tasks.assemble { dependsOn(buildDocs) }
tasks.check { dependsOn(buildDocs, checkDocs) }
// CI runs `test`, not `check`.
tasks.register("test") { dependsOn(buildDocs, checkDocs) }

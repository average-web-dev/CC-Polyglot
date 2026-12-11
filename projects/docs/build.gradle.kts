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

tasks.assemble { dependsOn(buildDocs) }
tasks.check { dependsOn(buildDocs) }
// CI runs `test`, not `check`.
tasks.register("test") { dependsOn(buildDocs) }

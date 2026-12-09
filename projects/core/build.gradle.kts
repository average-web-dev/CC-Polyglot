// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import cc.tweaked.gradle.CCTweakedPlugin
import cc.tweaked.gradle.getAbsolutePath

plugins {
    `java-library`
    `java-test-fixtures`
    kotlin("jvm")
    alias(libs.plugins.shadow)

    id("cc-tweaked.java-convention")
    id("cc-tweaked.node")
    id("cc-tweaked.publishing")
    id("cc-tweaked")
}

val modVersion: String by extra

node {
    projectRoot = rootProject.projectDir
}

val hasTypeScriptSources get() = fileTree("src/ts") { include("**/*.ts") }.files.isNotEmpty()

tasks.named("npmInstall") {
    onlyIf { hasTypeScriptSources }
}

// The TypeScript compiler: tsc type-checks, Babel emits per engine with babel-preset-rhino / babel-preset-graaljs (see
// compile-ts.mjs). package-lock.json
// pins the tsc and Babel versions, and so their output.
val tsCompiler = files(
    "src/build/compile-ts.mjs", fileTree("src/build/babel-preset-rhino"), fileTree("src/build/babel-preset-graaljs"),
    rootProject.file("package-lock.json"),
)

// Babel's runtime helpers, generated from @babel/helpers, which the engine provides as its native `babel-helpers`
// module (JSBabelHelpers).
val generateBabelHelpers by tasks.registering(cc.tweaked.gradle.NpxExecToDir::class) {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Generate the engine's babel-helpers module from @babel/helpers"

    inputs.files(tsCompiler).withPropertyName("compiler")
    output = layout.buildDirectory.dir("generated/babelHelpers")
    args = listOf(
        "tsx", "src/build/babel-preset-rhino/build-helpers.mjs",
        output.file("dev/averagewebdev/ccrhino/core/engine/babel-helpers.js").get().asFile.absolutePath,
    )
}

val transpileTypeScript by tasks.registering(cc.tweaked.gradle.NpxExecToDir::class) {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Transpile TypeScript sources under src/ts/ to JavaScript"

    inputs.files(fileTree("src/ts") { include("**/*.ts", "rom/**/*.json") }).withPropertyName("sources")
    inputs.file("src/ts/tsconfig.json").withPropertyName("tsconfig")
    // Copied as they are (the tsconfig's ccRhino.assets): man pages, the motd tips.
    inputs.files(fileTree("src/ts/rom") { include("man/**", "motd.txt") }).withPropertyName("assets")

    // The ROM type-checks against the .d.ts generated from the Java API (see tsconfig.json "include").
    dependsOn(":common:generateTsTypes")
    inputs.dir(project(":common").layout.buildDirectory.dir("tsTypes")).withPropertyName("apiTypes")

    // Rhino's build (CommonJS, lowered) and GraalJS's (native ES modules), from one type-check: the tsconfig's
    // outDir and ccRhino.graaljsOutDir (Phase 18.4, until Rhino leaves in 18.7).
    output = layout.buildDirectory.dir("generated/js")
    extraOutput = layout.buildDirectory.dir("generated/js-graal")

    // tsc (type-check) plus Babel (emit), see the script.
    inputs.files(tsCompiler).withPropertyName("compiler")
    args = listOf("tsx", "src/build/compile-ts.mjs", "--project", "src/ts/tsconfig.json")

    onlyIf { hasTypeScriptSources }
}

// TypeScript fixtures for the engine tests (e.g. `async` functions) and the ROM library test programs (`stdio/`, run by
// StdioLibraryTest), compiled with the ROM's compiler settings, so the tests run the real compiler output on Rhino.
val transpileTestTypeScript by tasks.registering(cc.tweaked.gradle.NpxExecToDir::class) {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Transpile the TypeScript test fixtures under src/test/ts/ to JavaScript"

    inputs.files(fileTree("src/test/ts") { include("**/*.ts") }).withPropertyName("sources")
    inputs.file("src/test/ts/tsconfig.json").withPropertyName("tsconfig")
    inputs.file("src/ts/tsconfig.json").withPropertyName("baseTsconfig")
    inputs.files(fileTree("src/ts/types") { include("**/*.ts") }).withPropertyName("romTypes")
    dependsOn(":common:generateTsTypes")
    inputs.dir(project(":common").layout.buildDirectory.dir("tsTypes")).withPropertyName("apiTypes")

    output = layout.buildDirectory.dir("generated/testJs")
    extraOutput = layout.buildDirectory.dir("generated/testJs-graal")

    inputs.files(tsCompiler).withPropertyName("compiler")
    args = listOf("tsx", "src/build/compile-ts.mjs", "--project", "src/test/ts/tsconfig.json")
}

dependencies {
    api(project(":core-api"))
    // Rhino: no longer selectable (18.7b), only the tests reach it until 18.7c removes it.
    implementation(libs.rhino)
    // GraalJS (Phase 18.2), the computers' engine (the only one since 18.7b). Only compiled against (Phase 18.6): the mod jars
    // bundle it and GraalJSLoader loads it (cc-tweaked.graaljs-bundle), so the published core does not pull GraalJS into
    // addons. The jars one by one: the js-community POM itself would end up on the class path, which Fabric's Knot
    // rejects.
    compileOnly(libs.graal.polyglot)
    testImplementation(libs.graal.polyglot)
    testRuntimeOnly(libs.bundles.graaljs)
    implementation(libs.fastutil)
    implementation(libs.guava)
    implementation(libs.jzlib)
    implementation(libs.netty.http)
    implementation(libs.netty.socks)
    implementation(libs.netty.proxy)
    implementation(libs.slf4j)

    testFixturesImplementation(libs.slf4j)
    testFixturesApi(platform(libs.kotlin.platform))
    testFixturesApi(libs.bundles.test)
    testFixturesApi(libs.bundles.kotlin)

    testImplementation(libs.asm)
    testImplementation(libs.bundles.test)
    testRuntimeOnly(libs.bundles.testRuntime)
    testRuntimeOnly(libs.slf4j.simple)
    // ScriptUtil reads @Nullable reflectively; Minecraft provides jspecify at run time, the tests need it too.
    testRuntimeOnly(libs.jspecify)
}

kotlin.compilerOptions.jvmTarget = CCTweakedPlugin.KOTLIN_TARGET

tasks.processResources {
    inputs.property("gitHash", cct.gitHash)

    from(transpileTypeScript.flatMap { it.output }) { into("data/cc_rhino/js") }
    from(transpileTypeScript.flatMap { it.extraOutput }) { into("data/cc_rhino/js-graal") }
    from(generateBabelHelpers)
}

tasks.processTestResources {
    from(transpileTestTypeScript.flatMap { it.output }) { into("ts-fixtures") }
    from(transpileTestTypeScript.flatMap { it.extraOutput }) { into("ts-fixtures-graal") }
}

tasks.test {
    systemProperty("cct.test-files", layout.buildDirectory.dir("tmp/testFiles").getAbsolutePath())
    // The engine of the tests that boot a computer (Phase 18.7a): GraalJS. `-PtestEngine=rhino` runs the TerminalHarness
    // suites and the plain-JS ComputerBootstrap tests on Rhino instead, to check a ROM change there until 18.7c.
    systemProperty("cc-rhino.test-engine", providers.gradleProperty("testEngine").getOrElse("graaljs"))
}

cct.linters(minecraft = false, loader = null)

// We configure the shadow jar to ship netty-codec and all its dependencies, relocating them under the
// dev.averagewebdev.ccrhino.core package.
// This is used as part of the Forge build, so that our version of netty-codec is loaded under the GAME layer, and so
// has access to our jar-in-jar'ed jzlib.
tasks.shadowJar {
    minimize()

    dependencies {
        include(dependency(libs.netty.codec.get()))
        include(dependency(libs.netty.http.get()))
        include(dependency(libs.netty.socks.get()))
        include(dependency(libs.netty.proxy.get()))
    }

    for (pkg in listOf("io.netty.handler.codec", "io.netty.handler.proxy")) {
        relocate(pkg, "dev.averagewebdev.ccrhino.core.vendor.$pkg")
    }
}

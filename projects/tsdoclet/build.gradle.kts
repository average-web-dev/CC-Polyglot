// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A javadoc doclet that builds the neutral type model of the script API from @ScriptFunction methods and renders it
// with the TypeScript backend (.d.ts declarations, module man page references).
// Depends only on the JDK's standard doclet API, so it is a plain Java project (no Minecraft
// convention plugin) — its jar is consumed via the :common `tsDoclet` configuration.

plugins {
    java
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
}

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(libs.junit.jupiter.api)
    testRuntimeOnly(libs.junit.jupiter.engine)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}

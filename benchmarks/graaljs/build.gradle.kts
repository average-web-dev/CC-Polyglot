// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

plugins {
    java
}

repositories {
    mavenCentral()
}

// -PgraaljsVersion=<version>: another GraalJS release, e.g. the one matching a GraalVM JDK (Truffle uses the JDK's JIT
// compiler only if it has the same version); its jars go to build/libs-graal-<version> (GRAAL_LIBS for run-bench.sh).
val defaultGraalVersion = "25.6.5.1"
val graalVersion = providers.gradleProperty("graaljsVersion").getOrElse(defaultGraalVersion)
val rhinoBranch = providers.gradleProperty("rhinoBranch").getOrElse("rhino_1_9_backports")

val graal by configurations.creating
val rhino by configurations.creating

dependencies {
    // js-community is a POM that pulls in the polyglot API, Truffle, the JS language and its dependencies.
    graal("org.graalvm.polyglot:polyglot:$graalVersion")
    graal("org.graalvm.polyglot:js-community:$graalVersion")
    rhino("org.mozilla:rhino") { version { branch = rhinoBranch } }

    // The harness is compiled against both engines but run with only one of them on the path (see run-bench.sh).
    compileOnly("org.graalvm.polyglot:polyglot:$graalVersion")
    compileOnly("org.mozilla:rhino") { version { branch = rhinoBranch } }
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

// Copy the resolved jars into build/libs-graal and build/libs-rhino, so probes and benchmarks run with plain `java`.
val syncGraal by tasks.registering(Sync::class) {
    from(graal)
    into(layout.buildDirectory.dir(if (graalVersion == defaultGraalVersion) "libs-graal" else "libs-graal-$graalVersion"))
}
val syncRhino by tasks.registering(Sync::class) {
    from(rhino)
    into(layout.buildDirectory.dir("libs-rhino"))
}
tasks.register("syncLibs") {
    dependsOn(syncGraal, syncRhino, tasks.classes)
}

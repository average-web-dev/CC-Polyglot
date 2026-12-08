// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A standalone build (not part of the mod's build) for the GraalJS evaluation: it resolves the GraalJS jars and the
// project's Rhino fork, and compiles the benchmark harness. Run with the repository's wrapper, e.g.
// ../../gradlew -p benchmarks/graaljs syncLibs
rootProject.name = "graaljs-eval"

// The same Rhino the mod uses (gradle.properties of the repository: rhinoGit / rhinoBranch), built from source.
sourceControl {
    gitRepository(uri("https://github.com/average-web-dev/rhino.git")) {
        producesModule("org.mozilla:rhino")
    }
}

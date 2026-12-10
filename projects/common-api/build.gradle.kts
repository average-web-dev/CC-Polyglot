// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

plugins {
    id("cc-tweaked.java-convention")
    id("cc-tweaked.publishing")
    id("cc-tweaked.vanilla")
}

val mcVersion: String by extra

java {
    withJavadocJar()
}

dependencies {
    api(project(":core-api"))
}

val javadocOverview by tasks.registering(Copy::class) {
    from("src/overview.html")
    into(layout.buildDirectory.dir(name))

    expand(
        mapOf(
            "mcVersion" to mcVersion,
            "modVersion" to version,
        ),
    )
}

tasks.javadoc {
    title = "CC: Tweaked $version for Minecraft $mcVersion"
    include("dev/averagewebdev/ccpolyglot/api/**/*.java")

    options {
        (this as StandardJavadocDocletOptions)

        inputs.files(javadocOverview)
        overview(javadocOverview.get().destinationDir.resolve("overview.html").absolutePath)

        groups = mapOf(
            "Common" to listOf(
                "dev.averagewebdev.ccpolyglot.api",
                "dev.averagewebdev.ccpolyglot.api.scripting",
                "dev.averagewebdev.ccpolyglot.api.peripheral",
            ),
            "Upgrades" to listOf(
                "dev.averagewebdev.ccpolyglot.api.client.turtle",
                "dev.averagewebdev.ccpolyglot.api.pocket",
                "dev.averagewebdev.ccpolyglot.api.turtle",
                "dev.averagewebdev.ccpolyglot.api.upgrades",
            ),
        )

        addBooleanOption("-allow-script-in-comments", true)
        bottom(
            """
            <script src="https://cdn.jsdelivr.net/npm/prismjs@v1.29.0/components/prism-core.min.js"></script>
            <script src="https://cdn.jsdelivr.net/npm/prismjs@v1.29.0/plugins/autoloader/prism-autoloader.min.js"></script>
            <link href=" https://cdn.jsdelivr.net/npm/prismjs@1.29.0/themes/prism.min.css " rel="stylesheet">
            """.trimIndent(),
        )

        val snippetSources = listOf(":common", ":fabric", ":forge").flatMap {
            project(it).sourceSets["examples"].allSource.sourceDirectories
        }
        inputs.files(snippetSources)
        addPathOption("-snippet-path").value = snippetSources
    }

    // Include the core-api in our javadoc export. This is wrong, but it means we can export a single javadoc dump.
    source(project(":core-api").sourceSets.main.map { it.allJava })

    options {
        this as StandardJavadocDocletOptions
        addBooleanOption("-allow-script-in-comments", true)
        bottom(
            """
            <script src="https://cdn.jsdelivr.net/npm/prismjs@v1.29.0/components/prism-core.min.js"></script>
            <script src="https://cdn.jsdelivr.net/npm/prismjs@v1.29.0/plugins/autoloader/prism-autoloader.min.js"></script>
            <link href=" https://cdn.jsdelivr.net/npm/prismjs@1.29.0/themes/prism.min.css " rel="stylesheet">
            """.trimIndent(),
        )
    }
}

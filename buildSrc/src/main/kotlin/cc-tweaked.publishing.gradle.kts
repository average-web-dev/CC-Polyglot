// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

plugins {
    `java-library`
    `maven-publish`
}

publishing {
    publications {
        register<MavenPublication>("maven") {
            artifactId = base.archivesName.get()
            from(components["java"])
            suppressAllPomMetadataWarnings()

            pom {
                name = "CC: Polyglot"
                description = "CC: Polyglot is a fork of CC: Tweaked that runs programmable computers and turtles on a JavaScript (GraalJS) runtime."
                url = "https://github.com/average-web-dev/CC-Polyglot"

                scm {
                    url = "https://github.com/average-web-dev/CC-Polyglot.git"
                }

                issueManagement {
                    system = "github"
                    url = "https://github.com/average-web-dev/CC-Polyglot/issues"
                }

                licenses {
                    license {
                        name = "ComputerCraft Public License, Version 1.0"
                        url = "https://github.com/average-web-dev/CC-Polyglot/blob/HEAD/LICENSE"
                    }
                }
            }
        }
    }
}

// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

import cc.tweaked.gradle.CCTweakedExtension
import cc.tweaked.gradle.CCTweakedPlugin
import com.diffplug.gradle.spotless.FormatExtension
import com.diffplug.spotless.LineEnding
import net.ltgt.gradle.errorprone.CheckSeverity
import net.ltgt.gradle.errorprone.errorprone
import java.nio.charset.StandardCharsets

plugins {
    `java-library`
    idea
    jacoco
    checkstyle
    id("com.diffplug.spotless")
    id("net.ltgt.errorprone")
    // Required for cross-project dependencies in Fabric
    id("net.fabricmc.fabric-loom-companion")
}

val modVersion: String by extra
val mcVersion: String by extra

group = "dev.averagewebdev.ccpolyglot"
version = modVersion

base.archivesName.convention("cc-polyglot-$mcVersion-${project.name}")

java {
    toolchain { languageVersion = CCTweakedPlugin.JDK_VERSION }
    sourceCompatibility = CCTweakedPlugin.JAVA_VERSION
    targetCompatibility = CCTweakedPlugin.JAVA_VERSION

    withSourcesJar()
}

repositories {
    mavenCentral()

    val mainMaven = maven("https://maven.squiddev.cc/mirror") {
        name = "SquidDev"
    }

    exclusiveContent {
        forRepositories(mainMaven)
        filter {
            includeGroup("cc.tweaked")
            // Things we mirror
            includeGroup("com.simibubi.create")
            includeGroup("net.commoble.morered")
            includeGroup("dev.architectury")
            includeGroup("dev.emi")
            includeModule("maven.modrinth", "iris")
            includeModule("maven.modrinth", "sodium")
            includeGroup("me.shedaniel.cloth")
            includeGroup("me.shedaniel")
            includeModule("com.terraformersmc", "modmenu")
        }
    }

    // JEI for 1.21.1 (jei-1.21.1-*) and its config library, which the mirror does not have.
    exclusiveContent {
        forRepository { maven("https://maven.blamejared.com") { name = "BlameJared" } }
        filter {
            includeGroup("mezz.jei")
            includeGroup("net.mezzdev.config")
        }
    }

    // Mods only the dev clients run (Jade), which the mirror does not have.
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
        filter { includeModule("maven.modrinth", "jade") }
    }
}

dependencies {
    val libs = project.extensions.getByType<VersionCatalogsExtension>().named("libs")
    checkstyle(libs.findLibrary("checkstyle").get())

    constraints {
        checkstyle("org.codehaus.plexus:plexus-container-default:2.1.1") {
            because("2.1.0 depends on deprecated Google collections module")
        }
    }

    errorprone(libs.findLibrary("errorProne-core").get())
    errorprone(libs.findLibrary("nullAway").get())
}

// GraalJS (Phase 18, #83): -PgraaljsVersion=<version> builds against another GraalJS release than the catalog's, e.g. one
// matching a GraalVM JDK (Truffle uses the JDK's JIT compiler only if it is not newer than the bundled jars).
providers.gradleProperty("graaljsVersion").orNull?.let { graaljsVersion ->
    configurations.configureEach {
        resolutionStrategy.eachDependency {
            if (requested.group.startsWith("org.graalvm.")) useVersion(graaljsVersion)
        }
    }
}

// Configure default JavaCompile tasks with our arguments.
sourceSets.all {
    tasks.named(compileJavaTaskName, JavaCompile::class.java) {
        // Explicitly set release, as that limits the APIs we can use to the right version of Java.
        options.release = CCTweakedPlugin.JAVA_TARGET.asInt()

        options.compilerArgs.addAll(
            listOf(
                "-Xlint",
                // Processing just gives us "No processor claimed any of these annotations", so skip that!
                "-Xlint:-processing",
                // We violate this pattern too often for it to be a helpful warning. Something to improve one day!
                "-Xlint:-this-escape",
                // Script functions name their parameters in argument errors (#82).
                "-parameters",
            ),
        )

        options.errorprone {
            check("InvalidBlockTag", CheckSeverity.OFF) // Broken by @cc.xyz
            check("InlineMeSuggester", CheckSeverity.OFF) // Minecraft uses @Deprecated liberally
            // Too many false positives right now. Maybe we need an indirection for it later on.
            check("AssignmentExpression", CheckSeverity.OFF) // I'm a bad person.
            check("ReferenceEquality", CheckSeverity.OFF)
            check("EnumOrdinal", CheckSeverity.OFF) // For now. We could replace most of these with EnumMap.
            check("OperatorPrecedence", CheckSeverity.OFF) // For now.
            check("NonOverridingEquals", CheckSeverity.OFF) // Peripheral.equals makes this hard to avoid
            check("FutureReturnValueIgnored", CheckSeverity.OFF) // Too many false positives with Netty
            check("InvalidInlineTag", CheckSeverity.OFF) // Triggered by @snippet. Can be removed on Java 21.

            check("NullAway", CheckSeverity.ERROR)
            option(
                "NullAway:AnnotatedPackages",
                listOf("dev.averagewebdev.ccpolyglot", "cc.tweaked", "net.fabricmc.fabric.api").joinToString(","),
            )
            option("NullAway:ExcludedFieldAnnotations", listOf("org.spongepowered.asm.mixin.Shadow").joinToString(","))
            option("NullAway:CastToNonNullMethod", "dev.averagewebdev.ccpolyglot.core.util.Nullability.assertNonNull")
            option("NullAway:CheckOptionalEmptiness")
            option("NullAway:AcknowledgeRestrictiveAnnotations")

            excludedPaths = ".*/jmh_generated/.*"
        }
    }
}

tasks.compileTestJava {
    options.errorprone {
        check("NullAway", CheckSeverity.OFF)
    }
}

tasks.withType(JavaCompile::class.java).configureEach {
    options.encoding = "UTF-8"
}

tasks.processResources {
    exclude("**/*.license")
    exclude(".cache")
}

tasks.withType(AbstractArchiveTask::class.java).configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    filePermissions {}
    dirPermissions {}
}

tasks.jar {
    manifest {
        attributes(
            "Specification-Title" to "cc_polyglot",
            "Specification-Vendor" to "average-web-dev",
            "Specification-Version" to "1",
            "Implementation-Title" to "cc-polyglot-${project.name}",
            "Implementation-Version" to modVersion,
            "Implementation-Vendor" to "average-web-dev",
        )
    }
}

tasks.javadoc {
    options {
        val stdOptions = this as StandardJavadocDocletOptions
        stdOptions.addBooleanOption("Xdoclint:all,-missing", true)
        // Script-API tags: @cc.* are read by the type model, @cc-r.* are overrides of its TypeScript backend
        // (projects/tsdoclet); hide them from the HTML javadoc.
        stdOptions.tags(
            listOf(
                "cc.since", "cc.changed", "cc.module", "cc.usage", "cc.see", "cc.param", "cc.tparam", "cc.treturn",
                "cc.open", "cc.map",
                "cc-r.return", "cc-r.params", "cc-r.param", "cc-r.hide", "cc-r.eventlistener", "cc-r.union",
                "cc-r.interface", "cc-r.overload", "cc-r.options", "cc-r.extends", "cc-r.property",
            ).map { "$it:X" },
        )
        stdOptions.links("https://docs.oracle.com/en/java/javase/${CCTweakedPlugin.JAVA_TARGET.asInt()}/docs/api/")
    }
}

tasks.test {
    finalizedBy("jacocoTestReport")
    // Benchmarks measure without the coverage agent, which instruments our classes as they load: -PnoCoverage.
    extensions.configure(org.gradle.testing.jacoco.plugins.JacocoTaskExtension::class.java) {
        if (project.hasProperty("noCoverage")) isEnabled = false
        // Only our classes are reported. Instrumenting Truffle and GraalJS too made scripts run about three times
        // slower, and timing-sensitive tests (the watchdog's budget, a machine's slice) flaky on CI.
        includes = listOf("dev.averagewebdev.*", "cc.tweaked.*", "com.example.*")
    }

    useJUnitPlatform()
    testLogging {
        events("skipped", "failed")
        // CI keeps no test reports: the failure's message and stack trace belong in the log.
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

tasks.withType(JacocoReport::class.java).configureEach {
    reports.xml.required = true
    reports.html.required = true
}

project.plugins.withType(CCTweakedPlugin::class.java) {
    // Set up jacoco to read from /all/ our source directories.
    val cct = project.extensions.getByType<CCTweakedExtension>()
    project.tasks.named("jacocoTestReport", JacocoReport::class.java) {
        for (ref in cct.sourceSets.get()) sourceDirectories.from(ref.allSource.sourceDirectories)
    }
}

tasks.register("checkstyle") {
    description = "Run Checkstyle on all sources"
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    dependsOn(tasks.withType(Checkstyle::class.java))
}

spotless {
    encoding = StandardCharsets.UTF_8
    lineEndings = LineEnding.UNIX

    fun FormatExtension.defaults() {
        endWithNewline()
        trimTrailingWhitespace()
        leadingTabsToSpaces(4)
    }

    java {
        defaults()
        importOrder("", "javax|java", "\\#")
        removeUnusedImports()
    }

    kotlinGradle {
        defaults()
        ktlint()
    }

    kotlin {
        defaults()
        ktlint()
    }
}

idea.module {
    excludeDirs.addAll(project.files("run", "out", "logs").files)

    // Force Gradle to write to inherit the output directory from the parent, instead of writing to out/xxx/classes.
    // This is required for Loom, and we patch Forge's run configurations to work there.
    inheritOutputDirs = true
}

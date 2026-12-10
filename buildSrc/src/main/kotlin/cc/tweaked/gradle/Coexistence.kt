// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package cc.tweaked.gradle

import org.gradle.api.GradleException
import org.gradle.api.Task
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.file.FileCollection
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Log lines which mean that two mods share something: a registry entry, a mixin, a resource, a config file, ...
 */
private val SHARED_STATE = Regex(
    "(?i)duplicate|already (registered|exists|present|contains)|conflict|overwrit|is being registered twice",
)

/**
 * Run a game with additional mods installed, such as CC: Tweaked next to CC: Polyglot (#76), and check the two do not
 * clash.
 *
 * Before the task runs, the [mods] jars replace the `mods` folder of [gameDir] (both loaders load production mod
 * jars from there, also in a development environment). After a successful run, the game log is searched for
 * warnings about duplicate registrations or conflicts, which fail the task. [gameDir] must be the
 * game directory of the run.
 *
 * [provided] names the artifacts of jar-in-jar libraries which the development runtime already has on its class path
 * (NeoForge: `jzlib`). They are taken out of the installed jars, as two modules of the same name cannot be loaded; in
 * production, NeoForge picks one version of a library several mods bundle.
 */
fun Task.withInstalledMods(mods: FileCollection, gameDir: File, provided: Set<String> = setOf()) {
    inputs.files(mods).withPropertyName("installedMods")

    val modsDir = gameDir.resolve("mods")
    val log = gameDir.resolve("logs/latest.log")
    doFirst {
        modsDir.deleteRecursively()
        modsDir.mkdirs()
        for (mod in mods) copyWithoutNested(mod, modsDir.resolve(mod.name), provided)
        log.delete()
    }

    doLast {
        if (!log.exists()) throw GradleException("No game log at $log")
        val problems = log.readLines().filter { SHARED_STATE.containsMatchIn(it) && (it.contains("WARN") || it.contains("ERROR")) }
        if (problems.isNotEmpty()) {
            throw GradleException("Warnings about shared state in $log:\n" + problems.joinToString("\n"))
        }
    }
}

/** Copy a NeoForge mod jar, leaving out the jar-in-jar libraries with the given artifact names. */
private fun copyWithoutNested(from: File, to: File, artifacts: Set<String>) {
    val metadataPath = "META-INF/jarjar/metadata.json"
    ZipFile(from).use { zip ->
        val metadata = zip.getEntry(metadataPath)
        if (artifacts.isEmpty() || metadata == null) {
            from.copyTo(to)
            return
        }

        @Suppress("UNCHECKED_CAST")
        val json = JsonSlurper().parse(zip.getInputStream(metadata)) as MutableMap<String, Any>

        @Suppress("UNCHECKED_CAST")
        val jars = json["jars"] as List<Map<String, Any>>
        val (removed, kept) = jars.partition { ((it["identifier"] as Map<*, *>)["artifact"] as String) in artifacts }
        json["jars"] = kept
        val removedPaths = removed.map { it["path"] as String }.toSet()

        ZipOutputStream(to.outputStream()).use { out ->
            for (entry in zip.entries()) {
                if (entry.name in removedPaths) continue
                out.putNextEntry(ZipEntry(entry.name))
                if (entry.name == metadataPath) {
                    out.write(JsonOutput.prettyPrint(JsonOutput.toJson(json)).toByteArray())
                } else {
                    zip.getInputStream(entry).use { it.copyTo(out) }
                }
                out.closeEntry()
            }
        }
    }
}

// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package cc.tweaked.gradle

import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.tasks.AbstractExecTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import javax.inject.Inject

abstract class ExecToDir : AbstractExecTask<ExecToDir>(ExecToDir::class.java) {
    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @get:Inject
    protected abstract val fileSystemOperations: FileSystemOperations

    @get:Inject
    protected abstract val objects: ObjectFactory

    /** Directories copied as they are into the output after the command (added with [copy]). */
    @get:Nested
    val copies: MutableList<DirectoryCopy> = mutableListOf()

    /** Copy the directory [from] as it is to [into], relative to the output, after the command. */
    fun copy(from: Directory, into: String) {
        val copy = objects.newInstance(DirectoryCopy::class.java)
        copy.from.set(from)
        copy.into.set(into)
        copies.add(copy)
    }

    abstract class DirectoryCopy {
        @get:InputDirectory
        @get:PathSensitive(PathSensitivity.RELATIVE)
        abstract val from: DirectoryProperty

        @get:Input
        abstract val into: Property<String>
    }

    /** The command writes the whole directory, so start from an empty one: files it no longer writes must not stay. */
    override fun exec() {
        fileSystemOperations.delete { delete(output) }
        output.get().asFile.mkdirs()
        super.exec()
        for (copy in copies) {
            fileSystemOperations.copy {
                from(copy.from)
                into(output.dir(copy.into.get()))
            }
        }
    }
}

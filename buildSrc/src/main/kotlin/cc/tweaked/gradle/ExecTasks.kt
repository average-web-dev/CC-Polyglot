// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package cc.tweaked.gradle

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.Property
import org.gradle.api.tasks.AbstractExecTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import javax.inject.Inject

abstract class ExecToDir : AbstractExecTask<ExecToDir>(ExecToDir::class.java) {
    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @get:Inject
    protected abstract val fileSystemOperations: FileSystemOperations

    /** A directory copied as it is into the output after the command, at [copyInto]. */
    @get:InputDirectory
    @get:Optional
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val copyFrom: DirectoryProperty

    /** Where [copyFrom] goes, relative to the output. */
    @get:Input
    @get:Optional
    abstract val copyInto: Property<String>

    /** The command writes the whole directory, so start from an empty one: files it no longer writes must not stay. */
    override fun exec() {
        fileSystemOperations.delete { delete(output) }
        output.get().asFile.mkdirs()
        super.exec()
        if (copyFrom.isPresent) {
            fileSystemOperations.copy {
                from(copyFrom)
                into(output.dir(copyInto.get()))
            }
        }
    }
}

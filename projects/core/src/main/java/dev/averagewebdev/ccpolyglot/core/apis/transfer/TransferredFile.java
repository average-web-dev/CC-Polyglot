// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.transfer;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.apis.handles.ReadHandle;
import dev.averagewebdev.ccpolyglot.core.methods.ObjectSource;

import java.nio.channels.SeekableByteChannel;
import java.util.List;
import java.util.Optional;

/**
 * A binary file handle that has been transferred to this computer.
 * <p>
 * This inherits all methods of {@link ReadHandle binary file handles}, meaning you can use the standard
 * {@link ReadHandle#read(Optional) read functions} to access the contents of the file.
 *
 * @cc.module [kind=event] file_transfer.TransferredFile
 * @cc-r.extends ReadHandle
 * @see ReadHandle
 */
public class TransferredFile implements ObjectSource {
    private final String name;
    private final ReadHandle handle;

    public TransferredFile(String name, SeekableByteChannel contents) {
        this.name = name;
        handle = new ReadHandle(contents, true);
    }

    /**
     * Get the name of this file being transferred.
     *
     * @return The file's name.
     */
    @ScriptFunction
    public final String getName() {
        return name;
    }

    @Override
    public Iterable<Object> getExtra() {
        return List.of(handle);
    }
}

// SPDX-FileCopyrightText: 2018 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.handles;

import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.filesystem.TrackingCloseable;
import org.jspecify.annotations.Nullable;

import java.nio.channels.SeekableByteChannel;
import java.util.Optional;

/**
 * A file handle opened for reading and writing with {@link dev.averagewebdev.ccpolyglot.core.apis.FSAPI#open(String, String)}.
 *
 * @cc.module fs.ReadWriteHandle
 */
public class ReadWriteHandle extends AbstractHandle {
    public ReadWriteHandle(SeekableByteChannel channel, TrackingCloseable closeable, boolean binary) {
        super(channel, closeable, binary);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @ScriptFunction
    public final @Nullable Object read(Optional<Integer> countArg) throws ScriptException {
        return super.read(countArg);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @ScriptFunction
    public final @Nullable Object readAll() throws ScriptException {
        return super.readAll();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @ScriptFunction
    public final @Nullable Object readLine(Optional<Boolean> withTrailingArg) throws ScriptException {
        return super.readLine(withTrailingArg);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @ScriptFunction
    public final long seek(Optional<String> whence, Optional<Long> offset) throws ScriptException {
        return super.seek(whence, offset);
    }

    /**
     * {@inheritDoc}
     *
     * @cc-r.params {@code text: string | ArrayBufferView | ArrayBuffer | number}
     */
    @Override
    @ScriptFunction
    public final void write(IArguments arguments) throws ScriptException {
        super.write(arguments);
    }

    /**
     * {@inheritDoc}
     *
     * @cc-r.params {@code text: string | ArrayBufferView | ArrayBuffer}
     */
    @Override
    @ScriptFunction
    public final void writeLine(IArguments arguments) throws ScriptException {
        super.writeLine(arguments);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @ScriptFunction
    public final void flush() throws ScriptException {
        super.flush();
    }


}

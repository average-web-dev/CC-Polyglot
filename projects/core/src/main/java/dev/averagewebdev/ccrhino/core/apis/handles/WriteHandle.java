// SPDX-FileCopyrightText: 2017 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.apis.handles;

import dev.averagewebdev.ccrhino.api.scripting.IArguments;
import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
import dev.averagewebdev.ccrhino.api.scripting.ScriptFunction;
import dev.averagewebdev.ccrhino.core.filesystem.TrackingCloseable;

import java.nio.channels.SeekableByteChannel;
import java.util.Optional;

/**
 * A file handle opened for writing by {@link dev.averagewebdev.ccrhino.core.apis.FSAPI#open}.
 *
 * @cc.module fs.WriteHandle
 */
public class WriteHandle extends AbstractHandle {
    protected WriteHandle(SeekableByteChannel channel, TrackingCloseable closeable, boolean binary) {
        super(channel, closeable, binary);
    }

    public static WriteHandle of(SeekableByteChannel channel, TrackingCloseable closeable, boolean binary, boolean canSeek) {
        return canSeek ? new Seekable(channel, closeable, binary) : new WriteHandle(channel, closeable, binary);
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

    public static class Seekable extends WriteHandle {
        Seekable(SeekableByteChannel channel, TrackingCloseable closeable, boolean binary) {
            super(channel, closeable, binary);
        }

        /**
         * {@inheritDoc}
         */
        @Override
        @ScriptFunction
        public final long seek(Optional<String> whence, Optional<Long> offset) throws ScriptException {
            return super.seek(whence, offset);
        }
    }
}

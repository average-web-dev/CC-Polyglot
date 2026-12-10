// SPDX-FileCopyrightText: 2017 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.handles;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.filesystem.TrackingCloseable;
import dev.averagewebdev.ccpolyglot.core.util.IoUtil;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The base class for all file handle types.
 */
public abstract class AbstractHandle {
    private static final int BUFFER_SIZE = 8192;

    private final SeekableByteChannel channel;
    private @Nullable TrackingCloseable closeable;
    protected final boolean binary;

    private final ByteBuffer single = ByteBuffer.allocate(1);

    protected AbstractHandle(SeekableByteChannel channel, TrackingCloseable closeable, boolean binary) {
        this.channel = channel;
        this.closeable = closeable;
        this.binary = binary;
    }

    protected void checkOpen() throws ScriptException {
        var closeable = this.closeable;
        if (closeable == null || !closeable.isOpen()) throw new ScriptException("attempt to use a closed file");
    }

    /**
     * Close this file, freeing any resources it uses.
     * <p>
     * Once a file is closed it may no longer be read or written to.
     *
     * @throws ScriptException If the file has already been closed.
     */
    @ScriptFunction
    public final void close() throws ScriptException {
        checkOpen();
        IoUtil.closeQuietly(closeable);
        closeable = null;
    }

    /**
     * Seek to a new position within the file, changing where bytes are written to. The new position is an offset
     * given by {@code offset}, relative to a start position determined by {@code whence}:
     * <p>
     * - {@code "set"}: {@code offset} is relative to the beginning of the file.
     * - {@code "cur"}: Relative to the current position. This is the default.
     * - {@code "end"}: Relative to the end of the file.
     * <p>
     * In case of success, {@code seek} returns the new file position from the beginning of the file.
     *
     * @param whence Where the offset is relative to.
     * @param offset The offset to seek to.
     * @return The new position.
     * @throws ScriptException If the file has been closed, {@code whence} is invalid, or seeking failed (for instance
     *                         because the new position would be negative).
     * @cc.since 1.80pr1.9
     * @cc.changed 1.109.0 Now available on all file handles, not just binary-mode handles.
     */
    public long seek(Optional<String> whence, Optional<Long> offset) throws ScriptException {
        checkOpen();
        long actualOffset = offset.orElse(0L);
        try {
            switch (whence.orElse("cur")) {
                case "set" -> channel.position(actualOffset);
                case "cur" -> channel.position(channel.position() + actualOffset);
                case "end" -> channel.position(channel.size() + actualOffset);
                default -> throw new ScriptException("bad argument #1 to 'seek' (invalid option '" + whence.orElse("cur") + "')");
            }

            return channel.position();
        } catch (IllegalArgumentException e) {
            throw new ScriptException("Position is negative");
        } catch (IOException e) {
            throw new ScriptException(e.getMessage() == null ? "Cannot seek" : e.getMessage());
        }
    }

    /**
     * Read a number of bytes from this file.
     *
     * @param countArg The number of bytes to read. This may be 0 to determine we are at the end of the file. When
     *                 absent, a single byte will be read.
     * @return The bytes read: a {@code Uint8Array} on a binary-mode handle, otherwise a string (decoded as UTF-8, so a
     * character split at {@code count} is replaced). With no {@code count} on a binary-mode handle, the value of the
     * single byte read as a number. {@code null} at the end of the file.
     * @throws ScriptException When trying to read a negative number of bytes.
     * @throws ScriptException If the file has been closed.
     * @cc-r.overload {@code (): string | number | null}
     * @cc-r.overload {@code (count: number): string | Uint8Array | null}
     * @cc.changed 1.80pr1 Now accepts an integer argument to read multiple bytes, returning a string instead of a number.
     */
    public @Nullable Object read(Optional<Integer> countArg) throws ScriptException {
        checkOpen();
        try {
            if (binary && countArg.isEmpty()) {
                single.clear();
                var b = channel.read(single);
                return b == -1 ? null : single.get(0) & 0xFF;
            }

            int count = countArg.orElse(1);
            if (count < 0) throw new ScriptException("Cannot read a negative number of bytes");
            var bytes = count == 0
                ? (channel.position() >= channel.size() ? null : new byte[0])
                : readBytes(count);
            return bytes == null ? null : binary ? bytes : new String(bytes, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    private byte @Nullable [] readBytes(int count) throws IOException {
        if (count <= BUFFER_SIZE) {
            var buffer = ByteBuffer.allocate(count);
            var read = channel.read(buffer);
            if (read < 0) return null;
            return Arrays.copyOf(buffer.array(), read);
        }

        // Read the initial set of characters, failing if none are read.
        var buffer = ByteBuffer.allocate(BUFFER_SIZE);
        var read = channel.read(buffer);
        if (read < 0) return null;
        buffer.flip();

        // If we failed to read "enough" here, let's just abort
        if (read < BUFFER_SIZE) return Arrays.copyOf(buffer.array(), read);

        // Build up an array of ByteBuffers. Hopefully this means we can perform less allocation
        // than doubling up the buffer each time.
        var totalRead = read;
        List<ByteBuffer> parts = new ArrayList<>(4);
        parts.add(buffer);
        while (read >= BUFFER_SIZE && totalRead < count) {
            buffer = ByteBuffer.allocateDirect(Math.min(BUFFER_SIZE, count - totalRead));
            read = channel.read(buffer);
            if (read < 0) break;
            buffer.flip();

            totalRead += read;
            assert read == buffer.remaining();
            parts.add(buffer);
        }

        // Now just copy all the bytes across!
        var bytes = new byte[totalRead];
        var pos = 0;
        for (var part : parts) {
            var length = part.remaining();
            part.get(bytes, pos, length);
            pos += length;
        }
        assert pos == totalRead;
        return bytes;
    }

    /**
     * Read the remainder of the file.
     *
     * @return The remaining contents of the file: a {@code Uint8Array} on a binary-mode handle, otherwise a string
     * (UTF-8); {@code null} in the event of an error.
     * @throws ScriptException If the file has been closed.
     * @cc-r.return string | Uint8Array | null
     * @cc.since 1.80pr1
     * @cc.changed 1.109.0 Binary-mode handles are now consistent with non-binary files, and return an empty string at
     * the end of the file, rather than {@code nil}.
     */
    public @Nullable Object readAll() throws ScriptException {
        checkOpen();
        try {
            var expected = 32;
            expected = Math.max(expected, (int) (channel.size() - channel.position()));
            var stream = new ByteArrayOutputStream(expected);

            var buf = ByteBuffer.allocate(8192);
            while (true) {
                buf.clear();
                var r = channel.read(buf);
                if (r == -1) break;

                stream.write(buf.array(), 0, r);
            }
            return binary ? stream.toByteArray() : stream.toString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Read a line from the file.
     *
     * @param withTrailingArg Whether to include the newline characters with the returned string. Defaults to {@code false}.
     * @return The line: a {@code Uint8Array} on a binary-mode handle, otherwise a string (UTF-8); {@code null} at the
     * end of the file.
     * @throws ScriptException If the file has been closed.
     * @cc-r.return string | Uint8Array | null
     * @cc.since 1.80pr1.9
     * @cc.changed 1.81.0 `\r` is now stripped.
     */
    public @Nullable Object readLine(Optional<Boolean> withTrailingArg) throws ScriptException {
        checkOpen();
        boolean withTrailing = withTrailingArg.orElse(false);
        try {
            var stream = new ByteArrayOutputStream();

            boolean readAnything = false, readRc = false;
            while (true) {
                single.clear();
                var read = channel.read(single);
                if (read <= 0) {
                    // Nothing else to read, and we saw no \n. Return the array. If we saw a \r, then add it
                    // back.
                    if (readRc) stream.write('\r');
                    return readAnything ? lineOf(stream) : null;
                }

                readAnything = true;

                var chr = single.get(0);
                if (chr == '\n') {
                    if (withTrailing) {
                        if (readRc) stream.write('\r');
                        stream.write(chr);
                    }
                    return lineOf(stream);
                } else {
                    // We want to skip \r\n, but obviously need to include cases where \r is not followed by \n.
                    // Note, this behaviour is non-standard compliant (strictly speaking we should have no
                    // special logic for \r), but we preserve compatibility with EncodedReadableHandle and
                    // previous behaviour of the io library.
                    if (readRc) stream.write('\r');
                    readRc = chr == '\r';
                    if (!readRc) stream.write(chr);
                }
            }
        } catch (IOException e) {
            return null;
        }
    }

    private Object lineOf(ByteArrayOutputStream stream) {
        return binary ? stream.toByteArray() : stream.toString(StandardCharsets.UTF_8);
    }
}

// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.value;

import java.nio.ByteBuffer;
import java.util.Arrays;

/** Binary data (JS's {@code Uint8Array}). The bytes are copied in and never change. */
public final class Bytes implements ScriptValue {
    public static final Bytes EMPTY = new Bytes(new byte[0]);

    private final byte[] bytes;

    private Bytes(byte[] bytes) {
        this.bytes = bytes;
    }

    /** A copy of {@code bytes}. */
    public static Bytes of(byte[] bytes) {
        return bytes.length == 0 ? EMPTY : new Bytes(bytes.clone());
    }

    /** A copy of the remaining bytes of {@code buffer}; its position does not move. */
    public static Bytes of(ByteBuffer buffer) {
        if (!buffer.hasRemaining()) return EMPTY;
        var bytes = new byte[buffer.remaining()];
        buffer.get(buffer.position(), bytes);
        return new Bytes(bytes);
    }

    /**
     * Take {@code bytes} without copying them: the caller must not keep or change the array. For bindings that have
     * just copied the bytes out of a guest buffer.
     */
    public static Bytes adopt(byte[] bytes) {
        return bytes.length == 0 ? EMPTY : new Bytes(bytes);
    }

    public int length() {
        return bytes.length;
    }

    public byte get(int index) {
        return bytes[index];
    }

    /** The bytes as a read-only buffer (no copy). */
    public ByteBuffer buffer() {
        return ByteBuffer.wrap(bytes).asReadOnlyBuffer();
    }

    /** A copy of the bytes. */
    public byte[] toByteArray() {
        return bytes.clone();
    }

    @Override
    public Type type() {
        return Type.BYTES;
    }

    @Override
    public ByteBuffer toJava() {
        return buffer();
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Bytes that && Arrays.equals(bytes, that.bytes);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(bytes);
    }

    @Override
    public String toString() {
        return "Bytes[length=" + bytes.length + "]";
    }
}

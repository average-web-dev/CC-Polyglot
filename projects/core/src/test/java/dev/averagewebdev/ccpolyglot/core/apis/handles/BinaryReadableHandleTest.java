// SPDX-FileCopyrightText: 2018 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.handles;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

public class BinaryReadableHandleTest {
    @Test
    public void testReadChar() throws ScriptException {
        var handle = fromLength(5);
        assertEquals('A', cast(Integer.class, handle.read(Optional.empty())));
    }

    @Test
    public void testReadShortComplete() throws ScriptException {
        var handle = fromLength(10);
        assertEquals(5, cast(byte[].class, handle.read(Optional.of(5))).length);
    }

    @Test
    public void testReadShortPartial() throws ScriptException {
        var handle = fromLength(5);
        assertEquals(5, cast(byte[].class, handle.read(Optional.of(10))).length);
    }

    @Test
    public void testReadLongComplete() throws ScriptException {
        var handle = fromLength(10000);
        assertEquals(9000, cast(byte[].class, handle.read(Optional.of(9000))).length);
    }

    @Test
    public void testReadLongPartial() throws ScriptException {
        var handle = fromLength(10000);
        assertEquals(10000, cast(byte[].class, handle.read(Optional.of(11000))).length);
    }

    @Test
    public void testReadLongPartialSmaller() throws ScriptException {
        var handle = fromLength(1000);
        assertEquals(1000, cast(byte[].class, handle.read(Optional.of(11000))).length);
    }

    @Test
    public void testReadAll() throws ScriptException {
        assertEquals(10, cast(byte[].class, fromLength(10).readAll()).length);
        var text = new ReadHandle(new ArrayByteChannel("h\u00e9".getBytes(StandardCharsets.UTF_8)), false);
        assertEquals("h\u00e9", text.readAll());
    }

    @Test
    public void testReadTextCount() throws ScriptException {
        var text = new ReadHandle(new ArrayByteChannel("h\u00e9llo".getBytes(StandardCharsets.UTF_8)), false);
        assertEquals("h\u00e9", text.read(Optional.of(3)));
        assertEquals("", text.read(Optional.of(0)));
    }

    @Test
    public void testReadLine() throws ScriptException {
        var handle = new ReadHandle(new ArrayByteChannel("hello\r\nworld\r!".getBytes(StandardCharsets.UTF_8)), false);
        assertEquals("hello", handle.readLine(Optional.empty()));
        assertEquals("world\r!", handle.readLine(Optional.empty()));
        assertNull(handle.readLine(Optional.empty()));
    }

    @Test
    public void testReadLineTrailing() throws ScriptException {
        var handle = new ReadHandle(new ArrayByteChannel("hello\r\nworld\r!".getBytes(StandardCharsets.UTF_8)), false);
        assertEquals("hello\r\n", handle.readLine(Optional.of(true)));
        assertEquals("world\r!", handle.readLine(Optional.of(true)));
        assertNull(handle.readLine(Optional.of(true)));
    }

    @Test
    public void testReadLineBinary() throws ScriptException {
        var handle = new ReadHandle(new ArrayByteChannel(new byte[]{ 'a', (byte) 0xC3, (byte) 0xA9, '\r', '\n', (byte) 0xFF, '!' }), true);
        assertArrayEquals(new byte[]{ 'a', (byte) 0xC3, (byte) 0xA9 }, cast(byte[].class, handle.readLine(Optional.empty())));
        assertArrayEquals(new byte[]{ (byte) 0xFF, '!' }, cast(byte[].class, handle.readLine(Optional.empty())));
        assertNull(handle.readLine(Optional.empty()));
    }

    @Test
    public void testReadLineTextIsUtf8() throws ScriptException {
        var handle = new ReadHandle(new ArrayByteChannel("h\u00e9\u20ac\n".getBytes(StandardCharsets.UTF_8)), false);
        assertEquals("h\u00e9\u20ac", handle.readLine(Optional.empty()));
    }

    private static ReadHandle fromLength(int length) {
        var input = new byte[length];
        Arrays.fill(input, (byte) 'A');
        return new ReadHandle(new ArrayByteChannel(input), true);
    }

    private static <T> T cast(Class<T> type, @Nullable Object value) {
        if (value == null) throw new NullPointerException();
        return type.cast(value);
    }
}

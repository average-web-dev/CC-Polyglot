// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.tty;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class TtyTest {
    private static String readAll(Pipe pipe) {
        var read = pipe.read();
        assertFalse(read.isEof(), "unexpected end of input");
        return read.data();
    }

    @Test
    void pipe_buffers_writes_until_read() {
        var pipe = new Pipe();
        pipe.write("ab");
        pipe.write("c");
        assertEquals(3, pipe.buffered());
        assertEquals("abc", readAll(pipe));
        assertTrue(pipe.read().isEmpty());
        assertEquals(0, pipe.buffered());
    }

    @Test
    void pipe_eof_mark_is_read_once() {
        var pipe = new Pipe();
        pipe.write("x");
        pipe.writeEof();
        pipe.write("y");
        assertEquals("x", readAll(pipe));
        assertTrue(pipe.read().isEof());
        assertEquals("y", readAll(pipe));
        assertTrue(pipe.read().isEmpty());
    }

    @Test
    void ended_pipe_drains_then_reports_end() {
        var pipe = new Pipe();
        pipe.write("x");
        pipe.end();
        pipe.write("dropped");
        assertEquals("x", readAll(pipe));
        assertTrue(pipe.read().isEof());
        assertTrue(pipe.read().isEof());
    }

    @Test
    void sink_receives_writes_instead_of_the_buffer() {
        var pipe = new Pipe();
        var seen = new StringBuilder();
        pipe.setSink(seen::append);
        pipe.write("hi");
        assertEquals("hi", seen.toString());
        assertTrue(pipe.read().isEmpty());
    }

    @Test
    void waiters_are_notified_once() {
        var pipe = new Pipe();
        var calls = new AtomicInteger();
        assertTrue(pipe.await(calls::incrementAndGet));
        assertTrue(pipe.await(calls::incrementAndGet));
        pipe.write("a");
        assertEquals(2, calls.get());
        pipe.write("b");
        assertEquals(2, calls.get(), "waiters are removed once notified");
        assertFalse(pipe.await(calls::incrementAndGet), "a readable pipe does not register waiters");
    }

    @Test
    void flow_pushes_buffered_and_later_data() {
        var pipe = new Pipe();
        var pushed = new ArrayList<Pipe.Read>();
        pipe.write("a");
        pipe.setFlow(pushed::add);
        assertTrue(pipe.isFlowing());
        pipe.write("b");
        pipe.writeEof();
        assertEquals(1, pushed.size(), "one push at a time");
        pipe.acknowledge();
        assertEquals(2, pushed.size());
        pipe.acknowledge();
        assertEquals(3, pushed.size());
        assertEquals("a", pushed.get(0).data());
        assertEquals("b", pushed.get(1).data());
        assertTrue(pushed.get(2).isEof());

        pipe.setFlow(null);
        pipe.write("kept");
        assertEquals(3, pushed.size(), "a paused pipe buffers");
        assertEquals("kept", readAll(pipe));
    }

    @Test
    void flow_pushes_the_end_once() {
        var pipe = new Pipe();
        var pushed = new ArrayList<Pipe.Read>();
        pipe.setFlow(pushed::add);
        pipe.write("x");
        pipe.end();
        pipe.acknowledge();
        assertEquals(2, pushed.size());
        assertTrue(pushed.get(1).isEof());
        assertFalse(pipe.isFlowing(), "the flow stops after the end");
    }

    @Test
    void an_unacknowledged_flow_fills_the_pipe() {
        var pipe = new Pipe(4);
        var pushed = new ArrayList<Pipe.Read>();
        pipe.setFlow(pushed::add);
        pipe.write("ab");
        pipe.write("cdef");
        assertEquals(1, pushed.size());
        assertTrue(pipe.isFull(), "the reader has not taken the first push yet");
        var drained = new boolean[1];
        assertTrue(pipe.awaitDrain(() -> drained[0] = true));
        pipe.acknowledge();
        assertEquals("cdef", pushed.get(1).data());
        assertFalse(pipe.isFull());
        assertTrue(drained[0], "the writer is told that it may go on");
    }

    @Test
    void ids_are_unique() {
        assertNotEquals(new Pipe().id(), new Pipe().id());
        assertNotEquals(new Tty(1, 1).id(), new Tty(1, 1).id());
    }

    @Test
    void cooked_mode_delivers_lines_and_echoes() {
        var tty = new Tty(51, 19);
        tty.input("hel");
        assertTrue(tty.stdin().read().isEmpty(), "no line yet");
        tty.input("lo\r");
        assertEquals("hello\n", readAll(tty.stdin()));
        assertEquals("hello\n", readAll(tty.stdout()));
    }

    @Test
    void cooked_mode_crlf_is_one_line() {
        var tty = new Tty(51, 19);
        tty.input("a\r\nb\n");
        assertEquals("a\nb\n", readAll(tty.stdin()));
    }

    @Test
    void cooked_mode_editing() {
        var tty = new Tty(51, 19);
        tty.input("abc\u007f\u007fd\r");
        assertEquals("ad\n", readAll(tty.stdin()));
        assertEquals("abc\b \b\b \bd\n", readAll(tty.stdout()));

        tty.input("xyz\u0015q\n");
        assertEquals("q\n", readAll(tty.stdin()));
    }

    @Test
    void cooked_mode_ignores_escape_sequences_and_controls() {
        var tty = new Tty(51, 19);
        tty.input("a\u001b[A\u001b[1;5Cb\u001bOPc\u0007\td\r");
        assertEquals("abc\td\n", readAll(tty.stdin()));
    }

    @Test
    void ctrl_d_ends_input_on_an_empty_line_only() {
        var tty = new Tty(51, 19);
        tty.input("ab\u0004");
        assertEquals("ab", readAll(tty.stdin()));
        tty.input("\u0004");
        assertTrue(tty.stdin().read().isEof());
        tty.input("c\r");
        assertEquals("c\n", readAll(tty.stdin()), "reading continues after end of input");
    }

    @Test
    void ctrl_c_discards_the_line_and_interrupts() {
        var tty = new Tty(51, 19);
        var interrupts = new ArrayList<String>();
        tty.setOnInterrupt(() -> interrupts.add("int"));
        tty.input("abc\u0003d\r");
        assertEquals(1, interrupts.size());
        assertEquals("d\n", readAll(tty.stdin()));
        assertEquals("abc^C\nd\n", readAll(tty.stdout()));
    }

    @Test
    void raw_mode_passes_input_through() {
        var tty = new Tty(51, 19);
        tty.input("ab");
        tty.setRaw(true);
        tty.input("x\u0003\u001b[A\r");
        assertEquals("abx\u0003\u001b[A\r", readAll(tty.stdin()), "the half-typed line became readable as it was");
        assertEquals("ab", readAll(tty.stdout()), "only the cooked input was echoed; raw input is not");
        tty.setRaw(false);
        tty.input("y\r");
        assertEquals("y\n", readAll(tty.stdin()));
    }

    /**
     * Input typed in raw mode and not read yet reaches the next reader as if typed in cooked mode (#85): bash's readline
     * takes `sort⏎`, then the program it starts reads what was typed meanwhile as lines, echoed.
     */
    @Test
    void unread_raw_input_is_cooked_when_switching_back() {
        var tty = new Tty(51, 19);
        tty.setRaw(true);
        tty.input("sort\r");
        assertEquals("sort\r", readAll(tty.stdin()));
        tty.input("pe");
        // Kitty reports: 'a' and 'r' with their text, releases, Enter; then Ctrl+U on the keypad digits typed so far.
        tty.input("\u001b[97;1;97u\u001b[97;1:3u\u001b[114;1;114u\u001b[13u");
        tty.input("\u001b[57400u\u001b[57401u\u001b[117;5u" + "Apple\r");
        tty.input("\u001b[1;1:3A");
        tty.setRaw(false);
        assertEquals("pear\nApple\n", readAll(tty.stdin()));
        assertEquals("pear\n12\b \b\b \bApple\n", readAll(tty.stdout()));
    }

    @Test
    void cooking_raw_input_leaves_what_was_written_before_it() {
        var tty = new Tty(51, 19);
        tty.input("cooked\r");
        tty.input("\u0004");
        tty.setRaw(true);
        tty.input("x");
        tty.setRaw(false);
        tty.input("\r");
        assertEquals("cooked\n", readAll(tty.stdin()));
        assertTrue(tty.stdin().read().isEof());
        assertEquals("x\n", readAll(tty.stdin()));
    }

    @Test
    void attached_device_receives_output_and_echo() {
        var tty = new Tty(51, 19);
        var screen = new StringBuilder();
        tty.attach(screen::append, screen::append);
        tty.stdout().write("$ ");
        tty.stderr().write("!");
        tty.input("ls\r");
        assertEquals("$ !ls\n", screen.toString());
        assertEquals("ls\n", readAll(tty.stdin()));
    }

    @Test
    void resize_notifies() {
        var tty = new Tty(51, 19);
        var calls = new AtomicInteger();
        tty.setOnResize(calls::incrementAndGet);
        tty.resize(51, 19);
        assertEquals(0, calls.get());
        tty.resize(20, 10);
        assertEquals(1, calls.get());
        assertEquals(20, tty.columns());
        assertEquals(10, tty.rows());
        assertThrows(IllegalArgumentException.class, () -> tty.resize(0, 1));
    }
}

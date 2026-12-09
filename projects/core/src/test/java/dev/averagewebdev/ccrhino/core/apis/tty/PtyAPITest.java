// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.apis.tty;

import dev.averagewebdev.ccrhino.core.computer.ComputerBootstrap;
import org.junit.jupiter.api.Test;

import static java.time.Duration.ofSeconds;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * The engine-internal {@code internal/pty} module on a real computer: virtual TTYs, a pending read woken by a later
 * write, end of input and the promise flavour.
 */
class PtyAPITest {
    private static void run(String program) {
        assertTimeoutPreemptively(ofSeconds(30), () -> ComputerBootstrap.run(program, 20));
    }

    @Test
    void virtual_tty_size_and_buffered_output() {
        run("""
            var pty = requireInternal('internal/pty');
            var tty = pty.create(20, 5);
            assert(tty.getSize().columns === 20 && tty.getSize().rows === 5, 'size');
            assert(tty.isResizable(), 'virtual TTYs are resizable');
            tty.setSize(30, 6);
            assert(tty.getSize().columns === 30, 'resized');

            var out = tty.getStdout();
            out.write('hello');
            assert(out.getBuffered() === 5, 'buffered');
            assert(out.tryRead() === 'hello', 'tryRead');
            assert(out.tryRead() === '', 'empty');

            var def = pty.create();
            assert(def.getSize().columns === 51 && def.getSize().rows === 19, 'default size');
            """);
    }

    @Test
    void a_pending_read_is_woken_by_a_later_write() {
        ComputerBootstrap.assumeTopLevelAwait();
        run("""
            const tty = await requireInternal('internal/pty/promises').create();
            const stdin = await tty.getStdin();
            const read = stdin.read();
            setTimeout(() => {
                stdin.write('li');
                setTimeout(() => stdin.write('ne\\r'), 50);
            }, 100);
            const got = await read;
            assert(got === 'line\\n', 'read ' + JSON.stringify(got));
            assert(await (await tty.getStdout()).tryRead() === 'line\\n', 'echoed');
            export {};
            """);
    }

    @Test
    void raw_mode_and_end_of_input() {
        run("""
            var tty = requireInternal('internal/pty').create();
            var stdin = tty.getStdin();
            stdin.write('\\u0004');
            assert(stdin.read() === undefined, 'Ctrl+D on an empty line');
            tty.setRaw(true);
            assert(tty.isRaw(), 'raw');
            stdin.write('\\u001b[A');
            assert(stdin.read() === '\\u001b[A', 'raw input is passed through');

            var out = tty.getStdout();
            out.write('bye');
            out.end();
            assert(out.isEnded(), 'ended');
            assert(out.read() === 'bye', 'buffered data first');
            assert(out.read() === undefined, 'then end of input');
            """);
    }

    @Test
    void promise_read() {
        ComputerBootstrap.assumeTopLevelAwait();
        run("""
            const tty = await requireInternal('internal/pty/promises').create();
            const stdin = await tty.getStdin();
            const pending = stdin.read();
            await stdin.write('x\\r');
            assert(await pending === 'x\\n', 'promise read');
            export {};
            """);
    }
}

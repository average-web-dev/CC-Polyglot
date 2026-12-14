// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.apis.events.RedstoneEvent;
import dev.averagewebdev.ccpolyglot.lang.js.GraalJSSandboxTest;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

import static dev.averagewebdev.ccpolyglot.core.tty.GlfwKeys.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end tests of the real boot (firmware → init → OS → bash) with Node-style stdio (#34): the globals init leaves, bash
 * on readline (editing, history, completion, Ctrl+C), and programs using readline, stdin and process.exit as
 * foreground jobs.
 */
class StdioShellTest {
    private static MemoryMount programs() {
        return new MemoryMount()
            .addFile("globals.js", """
                exports.main = function () {
                    require('probe').record(Object.getOwnPropertyNames(globalThis).join(','));
                };
                """)
            .addFile("ask.js", """
                var readline = require('readline');
                exports.main = function () {
                    var rl = readline.createInterface({ input: process.stdin, output: process.stdout });
                    var name = rl.question('Name? ');
                    console.log('Hi ' + name);
                    rl.close();
                };
                """)
            .addFile("repl.js", """
                var rl = require('readline').createInterface({
                    input: process.stdin, output: process.stdout, prompt: 'r> ',
                });
                rl.on('line', function (line) {
                    if (line === 'quit') { rl.close(); return; }
                    console.log('got ' + line);
                    rl.prompt();
                });
                rl.prompt();
                """)
            .addFile("upper.js", """
                process.stdin.on('data', function (d) {
                    if (d === 'q\\n') { process.stdin.pause(); return; }
                    process.stdout.write('> ' + d.toUpperCase());
                });
                """)
            .addFile("exit.js", """
                console.log('before');
                process.exit(3);
                console.log('after');
                """)
            .addFile("exitlater.js", """
                process.stdin.on('data', function () { process.exit(0); });
                """)
            .addFile("args.js", """
                exports.main = function (args, cwd) {
                    console.log(JSON.stringify(process.argv.slice(2)) + ' ' + process.cwd() + ' ' + JSON.stringify(args));
                    process.chdir('/rom');
                };
                """)
            // Job lifetime (#46): pending async work keeps a program alive, then the job's thread is stopped.
            .addFile("pending.js", """
                var sp = require('system/promises');
                function aMain() {
                    return sp.sleep(20).then(function () { console.log('Test complete.'); });
                }
                exports.main = function () {
                    aMain().catch(function (e) { console.error(e); });
                };
                """)
            .addFile("asyncmain.js", """
                var sp = require('system/promises');
                // What tsc makes of `async main() { await sleep(5); console.log('awaited'); }`.
                exports.main = function () {
                    return require('async').run(function* () {
                        yield sp.sleep(5);
                        console.log('awaited');
                    });
                };
                """)
            .addFile("asyncfail.js", """
                exports.main = function () {
                    return require('system/promises').sleep(2).then(function () { throw new Error('async boom'); });
                };
                """)
            .addFile("exitcode.js", """
                var bash = require('/rom/bin/bash');
                exports.main = function (args) {
                    bash.run(args[0]);
                    require('probe').record(args[0] + ' ' + bash.getExitCode());
                };
                """)
            .addFile("timer.js", """
                exports.main = function () {
                    setTimeout(function () { console.log('timer fired'); }, 500);
                };
                """)
            .addFile("unref.js", """
                setTimeout(function () { console.log('unref fired'); }, 500).unref();
                setInterval(function () { console.log('interval fired'); }, 100).unref();
                console.log('unref started');
                """)
            .addFile("listener.js", """
                require('system').on('redstone', function () { console.log('leftover listener'); });
                require('system').on('timer', function () { console.log('leftover listener'); });
                console.log('listening');
                """)
            .addFile("ticker.js", """
                setInterval(function () { console.log('tick'); }, 100);
                require('system/promises').sleep(40).then(function () { console.log('late'); });
                """)
            .addFile("exitpending.js", """
                setTimeout(function () { console.log('nope'); }, 1000);
                setTimeout(function () { process.exit(4); }, 100);
                """)
            .addFile("children.js", """
                require('child_process').spawn('/child.js', [], { stdio: 'inherit' });
                console.log('main done');
                """)
            .addFile("child.js", """
                require('child_process').spawn('/grandchild.js', [], { stdio: 'inherit' });
                setTimeout(function () { console.log('child done'); }, 250);
                """)
            .addFile("grandchild.js", """
                setTimeout(function () { console.log('grandchild done'); }, 500);
                """);
    }

    /** Wait until the cursor sits on an empty prompt for {@code cwd}. */
    private static void waitForPrompt(TerminalHarness h, String cwd) {
        h.waitFor("an empty '" + cwd + " $' prompt", x -> x.line(x.cursorY()).equals(cwd + " $"));
    }

    private static int count(TerminalHarness h, String line) {
        var n = 0;
        for (var y = 0; y < 19; y++) if (h.line(y).equals(line)) n++;
        return n;
    }

    /** With a local /boot.js the firmware shows its boot menu, which reads the arrow keys and Enter from its TTY. */
    @Test
    void boot_menu_reads_keys_from_the_tty() {
        var mount = programs().addFile("boot.js", "console.log('local boot ran');\n");
        try (var h = TerminalHarness.boot(mount)) {
            h.waitForText("Boot Selection");
            h.key(KEY_DOWN);
            h.waitFor("the second entry selected", x -> x.screen().contains(" > Local Boot"));
            h.key(KEY_UP);
            h.waitFor("the first entry selected", x -> x.screen().contains(" > CC: Polyglot"));
            h.key(KEY_DOWN);
            h.key(KEY_ENTER);
            h.waitForText("local boot ran");
        }
    }

    /** The boot menu lists the disks with a boot.js (on any drive, by its label), not every disk with data. */
    @Test
    void boot_menu_lists_bootable_disks() {
        var bootable = new MemoryMount().addFile("boot.js", "console.log('disk boot ran');\n").addFile(".label", "Rescue\n");
        try (var h = TerminalHarness.boot(programs(), x -> {
            x.getEnvironment().setPeripheral(ComputerSide.LEFT, new FakeDrive("mnt/disk", bootable));
            x.getEnvironment().setPeripheral(ComputerSide.RIGHT, new FakeDrive("mnt/disk2", new MemoryMount().addFile("data.txt", "x")));
        })) {
            // The menu is drawn line by line: the footer comes last, so then every entry is on the screen.
            h.waitForText("Enter boot");
            assertTrue(h.screen().contains("Rescue"), h.screen());
            assertFalse(h.screen().contains("mnt/disk2"), "a disk without boot.js is no entry: " + h.screen());
            h.key(KEY_DOWN);
            h.waitFor("the disk selected", x -> x.screen().contains(" > Rescue"));
            h.key(KEY_ENTER);
            h.waitForText("disk boot ran");
        }
    }

    /** A disk without a .label is named after where it is mounted. */
    @Test
    void boot_menu_names_unlabelled_disks_by_their_mount() {
        var bootable = new MemoryMount().addFile("boot.js", "console.log('disk boot ran');\n");
        try (var h = TerminalHarness.boot(programs(), x ->
            x.getEnvironment().setPeripheral(ComputerSide.LEFT, new FakeDrive("mnt/disk", bootable)))) {
            h.waitForText("Enter boot");
            h.key(KEY_DOWN);
            h.waitFor("the disk selected", x -> x.screen().contains(" > Disk (/mnt/disk)"));
            h.key(KEY_ENTER);
            h.waitForText("disk boot ran");
        }
    }

    /** A computer that chose an OS the server does not have boots the default one, and says so. */
    @Test
    void unknown_os_falls_back_with_a_notice() {
        try (var h = TerminalHarness.bootOs(programs(), "beos")) {
            h.waitForText("firmware: unknown OS 'beos', booting js");
            h.waitForText("CC: Polyglot");
            waitForPrompt(h, "/");
        }
    }

    /** The OS names the devices in /dev: character devices describing the device, listed by `peripherals` too. */
    @Test
    void devices_are_named_in_dev() {
        try (var h = TerminalHarness.boot(programs(), x -> {
            x.getEnvironment().setPeripheral(ComputerSide.LEFT, new FakeDrive("mnt/disk", new MemoryMount()));
            x.getEnvironment().setPeripheral(ComputerSide.RIGHT, new FakeDrive("mnt/disk2", new MemoryMount()));
        })) {
            waitForPrompt(h, "/");
            h.enter("ls /dev");
            h.waitFor("the device files", x -> x.screen().contains("drive0") && x.screen().contains("drive1"));
            waitForPrompt(h, "/");
            h.enter("cat /dev/drive1");
            // The JSON is longer than a line: check its start.
            var uuid = UUID.nameUUIDFromBytes("drive_right".getBytes(StandardCharsets.UTF_8)).toString();
            h.waitForText("{\"id\":\"drive_right\",\"uuid\":\"" + uuid.substring(0, 8));
            waitForPrompt(h, "/");
            h.enter("peripherals");
            h.waitForText("drive_left: drive (/dev/drive0, left)");
        }
    }

    /** A BEL a program writes rings the bell: the OS plays a note on the first speaker. */
    @Test
    void bell_plays_on_a_speaker() {
        var speaker = new FakeSpeaker();
        var mount = programs().addFile("bell.js", "process.stdout.write('ding\\x07\\n');\n");
        try (var h = TerminalHarness.boot(mount, x -> x.getEnvironment().setPeripheral(ComputerSide.TOP, speaker))) {
            waitForPrompt(h, "/");
            h.enter("/bell.js");
            h.waitForText("ding");
            h.waitFor("the bell", x -> !speaker.notes.isEmpty());
            assertEquals(List.of("bell 1.0 12.0"), speaker.notes);
        }
    }

    /** A speaker that records the notes it plays. */
    public static final class FakeSpeaker implements IPeripheral {
        final List<String> notes = new CopyOnWriteArrayList<>();

        @ScriptFunction
        public void playNote(String instrument, Optional<Double> volume, Optional<Double> pitch) {
            notes.add(instrument + " " + volume.orElse(1.0) + " " + pitch.orElse(12.0));
        }

        @Override
        public String getType() {
            return "speaker";
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return this == other;
        }
    }

    /** A disk drive with a disk: mounts it on attach, like the real one. */
    public static final class FakeDrive implements IPeripheral {
        private final String path;
        private final MemoryMount disk;

        FakeDrive(String path, MemoryMount disk) {
            this.path = path;
            this.disk = disk;
        }

        @Override
        public void attach(IComputerAccess computer) {
            computer.mount(path, disk);
        }

        @Override
        public void detach(IComputerAccess computer) {
            computer.unmount(path);
        }

        @ScriptFunction
        public boolean hasData() {
            return true;
        }

        @ScriptFunction
        public @Nullable String getMountPath() {
            return path;
        }

        @ScriptFunction
        public @Nullable String getDiskLabel() {
            return null;
        }

        @Override
        public String getType() {
            return "drive";
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return this == other;
        }
    }

    /** vi takes the TTY (raw mode, kitty keys, bracketed paste), writes the file, and gives the TTY back to bash. */
    @Test
    void vi_edits_and_writes_a_file() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h, "/");
            h.enter("echo before vi");
            h.waitForText("before vi");
            waitForPrompt(h, "/");
            h.enter("vi /notes.txt");
            h.waitForText("[New]");
            assertEquals(-1, h.rowOf("before vi"), "vi shows the alternate screen\n" + h.dump());
            h.type("ihello");
            h.key(KEY_ESCAPE);
            h.waitForText("1,5");
            h.type(":wq");
            h.key(KEY_ENTER);
            waitForPrompt(h, "/");
            assertTrue(h.rowOf("before vi") >= 0, "the shell's screen is back\n" + h.dump());
            assertEquals(-1, h.rowOf("[New]"), h.dump());
            h.enter("cat /notes.txt");
            h.waitFor("the written file", x -> count(x, "hello") == 1);
            waitForPrompt(h, "/");
            h.enter("/upper.js");
            h.ticks(5);
            h.enter("cooked again");
            h.waitForText("> COOKED AGAIN");
        }
    }

    /** vi colors the text by its syntax and shows the completion menu under the cursor (#10). */
    @Test
    void vi_highlights_syntax_and_completes() {
        var mount = programs().addFile("a.js", "const constant = 1;\n");
        try (var h = TerminalHarness.boot(mount)) {
            waitForPrompt(h, "/");
            h.enter("vi /a.js");
            h.waitForText("const constant = 1;");
            // Blit colours: 4 yellow (a keyword), 0 white (plain), 2 magenta (a number).
            h.waitFor("syntax colors", x -> x.colours(0).startsWith("44444"));
            assertEquals("4444400000000000020", h.colours(0).substring(0, 19), h.dump());
            h.type("ocon");
            h.ctrl('N');
            h.waitFor("the completion menu", x -> x.line(3).startsWith(" constant"));
            assertEquals("const", h.line(1), h.dump());
            assertEquals(" const", h.line(2), h.dump());
            // The selected candidate on light gray (8), the others on gray (7).
            assertEquals("8888888888", h.backgrounds(2).substring(0, 10), h.dump());
            assertEquals("7777777777", h.backgrounds(3).substring(0, 10), h.dump());
            h.ctrl('Y');
            h.waitFor("the menu closed", x -> x.line(3).startsWith("~"));
            h.key(KEY_ESCAPE);
            h.type(":q!");
            h.key(KEY_ENTER);
            waitForPrompt(h, "/");
        }
    }

    /**
     * vi scrolls the text rows within a scroll region instead of drawing them again (#57): what the screen shows after
     * scrolling down and up is the file at the new position, the status row stays, and the shell gets the whole screen
     * back.
     */
    @Test
    void vi_scrolls_with_a_scroll_region() {
        var text = new StringBuilder();
        for (var i = 1; i <= 60; i++) text.append("line ").append(i).append('\n');
        var mount = programs().addFile("long.txt", text.toString());
        try (var h = TerminalHarness.boot(mount)) {
            waitForPrompt(h, "/");
            h.enter("vi /long.txt");
            h.waitForText("line 1");
            h.ctrl('E');
            h.ctrl('E');
            h.ctrl('E');
            h.waitFor("scrolled down", x -> x.line(0).startsWith("line 4"));
            for (var y = 0; y < 17; y++) assertEquals("line " + (y + 4), h.line(y).strip(), "row " + y + "\n" + h.dump());
            h.ctrl('Y');
            h.waitFor("scrolled up", x -> x.line(0).startsWith("line 3"));
            for (var y = 0; y < 17; y++) assertEquals("line " + (y + 3), h.line(y).strip(), "row " + y + "\n" + h.dump());
            h.type(":q");
            h.key(KEY_ENTER);
            waitForPrompt(h, "/");
            for (var i = 0; i < 30; i++) h.enter("echo row" + i);
            h.waitForText("row29");
            assertTrue(h.rowOf("row29") > 0, "the shell scrolls the whole screen again\n" + h.dump());
        }
    }

    /**
     * A program that ends without switching the mouse, bracketed paste and the alternate screen off again does not
     * leave them on; an error on the alternate screen is reported on the shell's screen.
     */
    @Test
    void job_end_resets_terminal_modes() {
        var mount = programs()
            .addFile("modes.js", "process.stdout.write('\\x1b[?1002;1006h\\x1b[?2004h'); console.log('modes on');\n")
            .addFile("alt.js", "process.stdout.write('\\x1b[?1049h'); console.log('on the alternate screen');"
                + " throw new Error('alt failed');\n")
            .addFile("raw.js", """
                process.stdin.setRawMode(true);
                process.stdin.on('data', function (d) { console.log(JSON.stringify(d)); process.stdin.pause(); });
                """);
        try (var h = TerminalHarness.boot(mount)) {
            waitForPrompt(h, "/");
            h.enter("/modes.js");
            h.waitForText("modes on");
            waitForPrompt(h, "/");
            assertFalse(h.mouseReporting(), "mouse reports off again");
            h.enter("/raw.js");
            h.ticks(5);
            h.paste("x");
            h.waitForText("\"x\"");
            waitForPrompt(h, "/");
            h.enter("/alt.js");
            h.waitForText("alt failed");
            assertEquals(-1, h.rowOf("on the alternate screen"), h.dump());
            assertTrue(h.rowOf("/ $ /alt.js") >= 0, "the shell's screen is back\n" + h.dump());
        }
    }

    @Test
    void boot_leaves_only_the_node_globals() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h, "/");
            h.enter("/globals.js");
            h.waitForProbe(1);

            var expected = new TreeSet<String>();
            expected.addAll(GraalJSSandboxTest.ECMA_GLOBALS);
            expected.addAll(GraalJSSandboxTest.ALLOWED_EXTRA);
            expected.addAll(GraalJSSandboxTest.INIT_GLOBALS);
            var actual = new TreeSet<>(Arrays.asList(((String) h.probe().get(0)).split(",")));
            // GraalJS's allow-list has names its version may not define yet (explicit resource management).
            expected.removeAll(Set.of("SuppressedError", "DisposableStack", "AsyncDisposableStack"));
            actual.removeAll(Set.of("SuppressedError", "DisposableStack", "AsyncDisposableStack"));
            assertEquals(expected, actual, "globals after the real boot");
        }
    }

    @Test
    void bash_editing_history_completion_and_builtins() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h, "/");

            h.enter("echo hello world");
            h.waitForText("hello world");
            waitForPrompt(h, "/");

            // Line editing: Left, insert; Home, insert; End, insert.
            h.type("cho wrld");
            h.key(KEY_LEFT);
            h.key(KEY_LEFT);
            h.key(KEY_LEFT);
            h.type("o");
            h.key(KEY_HOME);
            h.type("e");
            h.key(KEY_END);
            h.type("!");
            h.key(KEY_ENTER);
            // Wait for the output line itself: the echoed command line "/ $ echo world!" also contains "world!".
            h.waitFor("the edited command's output", x -> count(x, "world!") == 1);
            waitForPrompt(h, "/");

            // History: Up recalls the last command.
            h.key(KEY_UP);
            h.key(KEY_ENTER);
            h.waitFor("the command to run again", x -> count(x, "world!") == 2);
            waitForPrompt(h, "/");

            // Tab completes the command name (with a trailing space).
            h.type("ech");
            h.key(KEY_TAB);
            h.enter("tabbed");
            h.waitFor("completed command output", x -> count(x, "tabbed") == 1);
            waitForPrompt(h, "/");

            // Ctrl+C drops the line.
            h.type("abc");
            h.ctrl('C');
            h.waitForText("/ $ abc^C");
            waitForPrompt(h, "/");

            // Errors go to stderr, in red.
            h.enter("nope");
            h.waitForText("bash: nope: command not found");
            assertEquals('e', h.colours(h.rowOf("bash: nope")).charAt(0), "stderr is red");
            waitForPrompt(h, "/");

            h.enter("mkdir /dir");
            waitForPrompt(h, "/");
            h.enter("cd dir");
            waitForPrompt(h, "/dir");
            h.enter("cd missing");
            h.waitForText("bash: cd: missing: No such file or directory");
            waitForPrompt(h, "/dir");

            // A program gets argv and the shell's cwd, and cannot change the shell's cwd.
            h.enter("/args.js a b");
            h.waitForText("[\"a\",\"b\"] /dir [\"a\",\"b\"]");
            waitForPrompt(h, "/dir");
        }
    }

    /**
     * The history is kept in ~/.bash_history (#94): every command is appended at once (not one starting with a space,
     * nor the same command twice in a row), a shell on another console starts with it, and `history -c -w` empties it.
     */
    @Test
    void bash_history_is_persistent() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h, "/");
            h.enter("echo one");
            waitForPrompt(h, "/");
            h.enter(" echo secret");
            waitForPrompt(h, "/");
            h.enter("echo one");
            waitForPrompt(h, "/");
            h.enter("echo two");
            waitForPrompt(h, "/");
            h.enter("clear");
            h.ticks(2);
            h.enter("cat /.bash_history");
            h.waitFor("the history file", x -> x.screen().contains("echo one\necho two\nclear\ncat /.bash_history\n/ $"));

            // A shell on the second console starts with the first one's commands.
            h.alt('2');
            waitForPrompt(h, "/");
            h.key(KEY_UP);
            h.waitFor("the newest command recalled", x -> x.line(x.cursorY()).equals("/ $ cat /.bash_history"));
            h.ctrl('C');
            waitForPrompt(h, "/");
            h.enter("clear");
            h.ticks(2);
            h.enter("history");
            h.waitFor("the history", x -> x.screen().contains(
                "    1  echo one\n    2  echo two\n    3  clear\n    4  cat /.bash_history\n    5  clear\n    6  history\n/ $"));

            // Both shells append to the file; the first one reads the second's commands with -r.
            h.alt('1');
            waitForPrompt(h, "/");
            h.enter("clear");
            h.ticks(2);
            h.enter("history -r");
            waitForPrompt(h, "/");
            h.enter("history 4");
            h.waitFor("the other shell's commands", x -> x.screen().contains(
                "   12  history\n   13  clear\n   14  history -r\n   15  history 4\n/ $"));

            h.enter("history -cw");
            waitForPrompt(h, "/");
            h.enter("clear");
            h.ticks(2);
            h.enter("cat /.bash_history");
            h.waitFor("only the commands since", x -> x.screen().contains("/ $ cat /.bash_history\nclear\ncat /.bash_history\n/ $"));
        }
    }

    /**
     * A shell starts with the newest bash.historyFileSize commands of the file, which an append cuts back to that many
     * once it is 25 % over (here at once); bash.historySize bounds the shell's own history.
     */
    @Test
    void bash_history_sizes() {
        var mount = programs()
            .addFile(".bash_history", "echo 1\necho 2\necho 3\necho 4\necho 5\n")
            .addFile("etc/bash.json", "{\"historyFileSize\": 3, \"historySize\": 2}");
        try (var h = TerminalHarness.boot(mount)) {
            waitForPrompt(h, "/");
            h.enter("clear");
            h.ticks(2);
            h.enter("cat /.bash_history");
            h.waitFor("the cut file", x -> x.screen().contains("/ $ cat /.bash_history\necho 5\nclear\ncat /.bash_history\n/ $"));
            h.enter("history");
            h.waitFor("two entries", x -> x.screen().contains("    1  cat /.bash_history\n    2  history\n/ $"));
        }
    }

    /** With an empty HISTFILE the history stays in memory. */
    @Test
    void bash_history_without_a_file() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h, "/");
            h.enter("export HISTFILE=");
            waitForPrompt(h, "/");
            h.enter("bash");
            waitForPrompt(h, "/");
            h.enter("echo inner");
            waitForPrompt(h, "/");
            h.enter("exit");
            waitForPrompt(h, "/");
            h.enter("clear");
            h.ticks(2);
            h.enter("cat /.bash_history");
            h.waitFor("only the outer shell's commands", x -> x.screen().contains("export HISTFILE=\nbash\nclear\ncat /.bash_history\n/ $"));
        }
    }

    /** The config keys of bash (#69): aliases and hidden names in completion take effect without a restart. */
    @Test
    void bash_config_aliases_and_hidden_completion() {
        try (var h = TerminalHarness.boot(programs().addFile(".zzhid/f", "x").addFile("zzshown/f", "x"))) {
            waitForPrompt(h, "/");

            // The default alias dir -> ls.
            h.enter("dir zzshown");
            h.waitFor("the listing", x -> count(x, "f") == 1);
            waitForPrompt(h, "/");

            h.enter("config set bash.aliases '{\"say\":\"echo\"}'");
            waitForPrompt(h, "/");
            h.enter("say hello-alias");
            h.waitFor("the aliased command's output", x -> count(x, "hello-alias") == 1);
            waitForPrompt(h, "/");

            // Hidden names are only offered once autocompleteHidden is on.
            h.type("cat ");
            h.key(KEY_TAB);
            h.key(KEY_TAB);
            h.waitForText("zzshown/");
            assertFalse(h.screen().contains(".zzhid/"), "hidden names are not completed by default");
            h.ctrl('C');
            waitForPrompt(h, "/");

            h.enter("config set bash.autocompleteHidden true");
            waitForPrompt(h, "/");
            h.type("cat ");
            h.key(KEY_TAB);
            h.key(KEY_TAB);
            h.waitForText(".zzhid/");
        }
    }

    private static final String GREET_LUA = """
        local util = require("util")
        local command = util.defineCommand({ name = "greet",
            options = { color = { choices = { "red", "green" } } },
            positionals = { { name = "who", complete = function() return { "alice", "bob" } end } } })
        local args = command:parse()
        print("hello " .. tostring(args.positionals.who))
        """;

    @Test
    void bash_completes_programs_in_other_languages() {
        try (var h = TerminalHarness.boot(programs().addFile("greet.lua", GREET_LUA))) {
            waitForPrompt(h, "/");

            // Completion mode: bash runs the Lua program for its candidates.
            h.type("/greet.lua --col");
            h.key(KEY_TAB);
            h.waitForText("--color=");
            h.ctrl('C');
            waitForPrompt(h, "/");
            h.type("/greet.lua a");
            h.key(KEY_TAB);
            h.waitForText("/greet.lua alice");
            h.ctrl('C');
            waitForPrompt(h, "/");

            // The complete builtin keeps the definition in /etc/completions.
            h.enter("complete /greet.lua");
            waitForPrompt(h, "/");
            h.enter("complete");
            h.waitForText("complete greet");
            waitForPrompt(h, "/");
            h.enter("grep -q '\"dynamic\":true' /etc/completions/greet.json && echo kept-dyn\"\"amic");
            h.waitForText("kept-dynamic");
            waitForPrompt(h, "/");
            h.enter("complete -r greet && echo re\"\"moved");
            h.waitForText("removed");
        }
    }

    /** Assert that the prompt (where the cursor is) is on the row right after {@code text}. */
    private static void assertBeforePrompt(TerminalHarness h, String text) {
        var row = h.rowOf(text);
        assertTrue(row >= 0, "'" + text + "' is on screen\n" + h.dump());
        assertEquals(row + 1, h.cursorY(), "the prompt follows '" + text + "'\n" + h.dump());
    }

    @Test
    void pending_work_keeps_a_program_alive() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h, "/");

            // main() returns at once; the pending /promises sleep keeps the job alive, so its output comes before
            // the prompt (and the prompt only after it).
            h.enter("/pending.js");
            h.ticks(10);
            assertNotEquals("/ $", h.line(h.cursorY()), "no prompt while the program has pending work\n" + h.dump());
            h.waitForText("Test complete.");
            waitForPrompt(h, "/");
            assertBeforePrompt(h, "Test complete.");

            // An async main is awaited.
            h.enter("clear");
            waitForPrompt(h, "/");
            h.enter("/asyncmain.js");
            h.waitForText("awaited");
            waitForPrompt(h, "/");
            assertBeforePrompt(h, "awaited");

            // A rejected async main is the program's error, with exit code 1.
            h.enter("/exitcode.js /asyncfail.js");
            h.waitForText("async boom");
            h.waitForProbe(1);
            assertEquals("/asyncfail.js 1", h.probe().get(0));
            assertEquals('e', h.colours(h.rowOf("async boom")).charAt(0), "reported on stderr");
            waitForPrompt(h, "/");

            // A ref'd timer keeps it alive, unref'd ones do not (and never fire afterwards).
            h.enter("clear");
            waitForPrompt(h, "/");
            h.enter("/timer.js");
            h.waitForText("timer fired");
            waitForPrompt(h, "/");
            assertBeforePrompt(h, "timer fired");

            h.enter("/unref.js");
            h.waitForText("unref started");
            waitForPrompt(h, "/");
            h.ticks(20);
            assertEquals(-1, h.rowOf("unref fired"), h.dump());
            assertEquals(-1, h.rowOf("interval fired"), h.dump());

            // Listeners do not keep a program alive, and a finished program's listeners are gone.
            h.enter("clear");
            waitForPrompt(h, "/");
            h.enter("/listener.js");
            h.waitForText("listening");
            waitForPrompt(h, "/");
            h.queueEvent(new RedstoneEvent("top", 15));
            h.ticks(5);
            assertEquals(-1, h.rowOf("leftover"), h.dump());

            // Child processes keep it alive.
            h.enter("/children.js");
            h.waitForText("grandchild done");
            waitForPrompt(h, "/");
            assertBeforePrompt(h, "grandchild done");
            assertTrue(h.rowOf("main done") < h.rowOf("child done"), h.dump());

            // process.exit ends it at once, discarding its pending work.
            h.enter("clear");
            waitForPrompt(h, "/");
            h.enter("/exitcode.js /exitpending.js");
            h.waitForProbe(2);
            assertEquals("/exitpending.js 4", h.probe().get(1));
            waitForPrompt(h, "/");
            h.ticks(25);
            assertEquals(-1, h.rowOf("nope"), h.dump());

            // Ctrl+C (cooked mode) while it has pending async work: SIGINT ends it, back to the prompt (as on Linux,
            // the shell does not report a program that SIGINT ended), and nothing prints afterwards.
            h.enter("clear");
            waitForPrompt(h, "/");
            h.enter("/ticker.js");
            h.waitForText("tick");
            h.ctrl('C');
            h.waitForText("^C");
            waitForPrompt(h, "/");
            assertEquals(-1, h.rowOf("Terminated"), h.dump());
            var screen = h.screen();
            h.ticks(50);
            assertEquals(screen, h.screen(), "nothing runs after the job was terminated");
            assertEquals(-1, h.rowOf("late"), h.dump());
        }
    }

    @Test
    void programs_read_stdin_as_foreground_jobs() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h, "/");

            // A blocking question, then the program ends by itself.
            h.enter("/ask.js");
            h.waitForText("Name?");
            h.enter("Bob");
            h.waitForText("Hi Bob");
            waitForPrompt(h, "/");

            // A Node-style program: it returns at once but runs on while its interface is open.
            h.enter("/repl.js");
            h.waitFor("the program's prompt", x -> x.line(x.cursorY()).equals("r>"));
            h.enter("a");
            h.waitForText("got a");
            h.waitFor("the program's prompt again", x -> x.line(x.cursorY()).equals("r>"));
            h.enter("quit");
            waitForPrompt(h, "/");

            // Ctrl+C in a readline program (raw mode): as in Node, it closes the interface and the program ends.
            h.enter("/repl.js");
            h.waitFor("the program's prompt", x -> x.line(x.cursorY()).equals("r>"));
            h.ctrl('C');
            waitForPrompt(h, "/");

            // The terminate button (SIGINT, like Ctrl+C in cooked mode) ends it while it waits for input.
            h.enter("/repl.js");
            h.waitFor("the program's prompt", x -> x.line(x.cursorY()).equals("r>"));
            h.terminate();
            waitForPrompt(h, "/");

            // The shell still works, and its history is intact.
            h.key(KEY_UP);
            h.waitFor("a recalled command", x -> x.line(x.cursorY()).equals("/ $ /repl.js"));
            h.ctrl('U');
            h.enter("echo still alive");
            h.waitForText("still alive");
            waitForPrompt(h, "/");

            // Cooked stdin: echoed, delivered as lines; pausing stdin ends the program.
            h.enter("/upper.js");
            h.ticks(5);
            h.enter("abc");
            h.waitForText("> ABC");
            h.enter("q");
            waitForPrompt(h, "/");

            // process.exit ends the program at once, also from a listener.
            h.enter("/exit.js");
            h.waitForText("before");
            waitForPrompt(h, "/");
            assertEquals(-1, h.rowOf("after"), h.dump());
            assertEquals(-1, h.rowOf("process.exit"), "exit is not reported as an error\n" + h.dump());

            h.enter("/exitlater.js");
            h.ticks(5);
            h.enter("x");
            waitForPrompt(h, "/");
            assertEquals(-1, h.rowOf("process.exit"), h.dump());
        }
    }

    /** edit listens to stdin's keys and pastes: typing, pasting, Ctrl+S saves, Ctrl+Q exits and gives the TTY back. */
    @Test
    void edit_saves_and_exits() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h, "/");
            h.enter("edit /notes.txt");
            h.waitFor("the editor", x -> x.screen().contains("/notes.txt"));
            h.type("hello");
            h.key(KEY_ENTER);
            h.type("world");
            h.paste(" pasted");
            h.waitFor("the typed and pasted text", x -> x.line(1).startsWith("world pasted"));
            h.ctrl('S');
            h.waitForText("Saved /notes.txt");
            h.ctrl('Q');
            waitForPrompt(h, "/");
            assertTrue(h.rowOf("/ $ edit /notes.txt") >= 0, "the shell's screen is back\n" + h.dump());
            h.enter("cat /notes.txt");
            h.waitForText("world pasted");
            assertTrue(h.screen().contains("hello"), h.dump());
            waitForPrompt(h, "/");
            h.enter("/upper.js");
            h.ticks(5);
            h.enter("cooked again");
            h.waitForText("> COOKED AGAIN");
        }
    }

    private static MemoryMount jobPrograms() {
        return programs()
            .addFile("count.js", """
                var n = 0;
                setInterval(function () { require('fs').writeFileSync('/count', String(++n)); }, 50);
                """)
            .addFile("full.js", """
                process.stdout.write(require('tty').CSI.alternateScreen(true) + 'full screen\\n');
                process.on('SIGCONT', function () { process.stdout.write('redrawn\\n'); });
                setInterval(function () {}, 1000);
                """)
            .addFile("hup.js", """
                process.on('SIGHUP', function () { require('fs').writeFileSync('/hup', 'hung up'); });
                setInterval(function () {}, 1000);
                """)
            .addFile("destroy.js", """
                process.stdin.destroy();
                console.log('destroyed');
                """);
    }

    /**
     * Job control (#68): Ctrl+Z stops the foreground job and the shell takes the terminal back (without the alternate
     * screen the job left on); fg continues it with its screen modes.
     */
    @Test
    void ctrl_z_stops_and_fg_continues() {
        try (var h = TerminalHarness.boot(jobPrograms(), 51, 30)) {
            waitForPrompt(h, "/");
            h.enter("/count.js");
            h.ticks(4);
            h.ctrl('Z');
            h.waitForText("[1]+  Stopped                 /count.js");
            waitForPrompt(h, "/");
            h.enter("ps");
            h.waitFor("the stopped job in ps", x -> Pattern.compile("(?m)\\sT\\s+\\S+\\s+count$").matcher(x.screen()).find());
            waitForPrompt(h, "/");
            h.enter("fg");
            h.waitFor("the job in the foreground again", x -> x.line(x.cursorY() - 1).equals("/count.js"));
            h.ctrl('C');
            waitForPrompt(h, "/");
            h.enter("fg");
            h.waitForText("bash: fg: current: no such job");
            waitForPrompt(h, "/");

            h.enter("/full.js");
            h.waitForText("full screen");
            assertEquals(-1, h.rowOf("/ $ /full.js"), "on the alternate screen\n" + h.dump());
            h.ctrl('Z');
            h.waitForText("[1]+  Stopped                 /full.js");
            waitForPrompt(h, "/");
            assertTrue(h.rowOf("/ $ /full.js") >= 0, "the shell is back on the normal screen\n" + h.dump());
            h.enter("fg");
            h.waitForText("redrawn");
            assertEquals(-1, h.rowOf("/ $ /full.js"), "fg gives it the alternate screen back\n" + h.dump());
            h.ctrl('C');
            waitForPrompt(h, "/");
            assertTrue(h.rowOf("/ $ /full.js") >= 0, h.dump());
        }
    }

    /**
     * Closing the shell (exit, Ctrl+D) with stopped jobs sends them SIGHUP and SIGCONT, and kills what survives, so the
     * console gets a new shell.
     */
    @Test
    void closing_the_shell_hangs_up_stopped_jobs() {
        try (var h = TerminalHarness.boot(jobPrograms(), 51, 30)) {
            waitForPrompt(h, "/");
            h.enter("/count.js");
            h.ticks(2);
            h.ctrl('Z');
            h.waitForText("Stopped                 /count.js");
            waitForPrompt(h, "/");
            h.enter("/hup.js");
            h.ticks(2);
            h.ctrl('Z');
            h.waitForText("Stopped                 /hup.js");
            waitForPrompt(h, "/");
            h.enter("exit");
            // hup.js survives SIGHUP and is killed after the grace; only then does the console get a new shell.
            h.waitForText("Killed");
            waitForPrompt(h, "/");
            h.enter("cat /hup");
            h.waitForText("hung up");
            h.ticks(30);
            h.enter("clear");
            h.ticks(2);
            h.enter("ps");
            h.waitFor("ps", x -> x.screen().contains("CMD"));
            waitForPrompt(h, "/");
            assertFalse(h.screen().contains("count"), "SIGHUP ended count.js\n" + h.dump());
            assertFalse(h.screen().contains(" hup"), "hup.js was killed after the grace\n" + h.dump());

            // Ctrl+D on an empty line closes the shell too.
            h.enter("/count.js");
            h.ticks(2);
            h.ctrl('Z');
            h.waitForText("Stopped                 /count.js");
            waitForPrompt(h, "/");
            h.ctrl('D');
            h.waitForText("Hangup"); // the screen was cleared since the first one
            waitForPrompt(h, "/");
            h.enter("clear");
            h.ticks(2);
            h.enter("ps");
            h.waitFor("ps", x -> x.screen().contains("CMD"));
            waitForPrompt(h, "/");
            assertFalse(h.screen().contains("count"), h.dump());
        }
    }

    /** process.stdin.destroy() only drops the program's own listeners: the terminal's input lives on for the shell. */
    @Test
    void destroying_stdin_keeps_the_terminal_input() {
        try (var h = TerminalHarness.boot(jobPrograms())) {
            waitForPrompt(h, "/");
            h.enter("/destroy.js");
            h.waitForText("destroyed");
            waitForPrompt(h, "/");
            h.enter("echo still typing");
            h.waitForText("still typing");
        }
    }

    /**
     * Services (#68) at boot: an enabled unit in /etc/services starts before the first shell; a malformed unit, a
     * dependency cycle and a missing dependency are reported and do not hold up the boot; ps lists the service.
     */
    @Test
    void services_start_at_boot() {
        var mount = programs()
            .addFile("hello.js", """
                var system = require('system');
                var shells = system.processes().filter(function (p) { return /\\/bash(\\.js)?$/.test(p.argv[1]); });
                require('fs').writeFileSync('/hello', 'shells: ' + shells.length);
                require('service').ready();
                setInterval(function () {}, 1000);
                """)
            .addFile("etc/services/hello.json", "{ \"exec\": [\"/hello.js\"], \"type\": \"notify\", \"enabled\": true }")
            .addFile("etc/services/broken.json", "{ \"exec\": 3, \"enabled\": true }")
            .addFile("etc/services/ping.json", "{ \"exec\": [\"/hello.js\"], \"requires\": [\"pong\"], \"enabled\": true }")
            .addFile("etc/services/pong.json", "{ \"exec\": [\"/hello.js\"], \"requires\": [\"ping\"], \"enabled\": true }")
            .addFile("etc/services/lonely.json", "{ \"exec\": [\"/hello.js\"], \"requires\": [\"nobody\"], \"enabled\": true }");
        try (var h = TerminalHarness.boot(mount, 80, 40)) {
            waitForPrompt(h, "/");
            var screen = h.screen();
            assertTrue(screen.contains("Started hello"), h.dump());
            assertTrue(screen.contains("Unit broken: "), h.dump());
            assertTrue(screen.contains("Dependency cycle"), h.dump());
            assertTrue(screen.contains("lonely requires nobody, which does not exist"), h.dump());
            h.enter("cat /hello");
            h.waitForText("shells: 0");
            h.enter("clear");
            h.ticks(2);
            h.enter("ps");
            h.waitFor("the service in ps", x -> Pattern.compile("(?m)\\s\\?\\s+Rs\\s+\\S+\\s+hello \\[hello\\]$")
                .matcher(x.screen()).find());
        }
    }

    /** Killing the first console's shell (pid 1, see ps) starts a new one at once, also from another console. */
    @Test
    void killed_shell_is_restarted() {
        try (var h = TerminalHarness.boot(programs())) {
            waitForPrompt(h, "/");
            h.enter("ps");
            h.waitFor("bash as pid 1", x -> x.screen().matches("(?s).*\\n\\s*1\\s+0\\s+1\\s+\\d+\\s+Rs\\s+\\S+\\s+bash\\n.*"));
            h.enter("kill 1");
            h.waitForText("Terminated");
            waitForPrompt(h, "/");
            h.enter("echo alive");
            h.waitForText("alive");

            // From the second console: the first one gets a new shell although it is not shown.
            h.alt('2');
            waitForPrompt(h, "/");
            var before = shellPids(h);
            assertEquals(2, before.size(), "a shell on each console\n" + h.dump());
            var first = before.get(0);
            h.enter("kill -9 " + first);
            h.ticks(5);
            var after = shellPids(h);
            assertEquals(2, after.size(), "the first console has a shell again\n" + h.dump());
            assertFalse(after.contains(first), h.dump());
        }
    }

    /** The pids of the shells the OS started (ppid 0, `bash`), oldest first, as ps lists them on a cleared screen. */
    private static List<String> shellPids(TerminalHarness h) {
        h.enter("clear");
        h.ticks(2);
        h.enter("ps");
        h.waitFor("ps", x -> x.screen().contains("CMD"));
        waitForPrompt(h, "/");
        var pids = new ArrayList<String>();
        var matcher = Pattern.compile("(?m)^\\s*(\\d+)\\s+0\\s+\\d+\\s+\\d+\\s+\\S+\\s+\\S+\\s+bash$").matcher(h.screen());
        while (matcher.find()) pids.add(matcher.group(1));
        return pids;
    }

    /**
     * Alt+2 shows the second console with a shell of its own; terminating only reaches the visible console; `exit`
     * there clears it and shows the first console again.
     */
    @Test
    void virtual_consoles() {
        try (var h = TerminalHarness.boot(programs()
            .addFile("wait.js", "exports.main = function () { require('system').sleep(40); console.log('slept'); };"))) {
            waitForPrompt(h, "/");
            h.enter("/wait.js");
            h.ticks(3);

            h.alt('2');
            waitForPrompt(h, "/");
            assertEquals(-1, h.rowOf("/ $ /wait.js"), "console 2 has its own screen\n" + h.dump());
            h.enter("echo on two");
            h.waitForText("on two");
            h.terminate(); // the terminate button on console 2: its shell lives on, the program on console 1 too
            h.ticks(5);
            waitForPrompt(h, "/");

            h.alt('1');
            h.waitForText("slept");
            assertEquals(-1, h.rowOf("Terminated"), "terminating console 2 did not reach console 1\n" + h.dump());
            assertEquals(-1, h.rowOf("on two"), h.dump());

            // `exit` on console 2: back on console 1, and console 2 starts afresh when shown again.
            h.alt('2');
            waitForPrompt(h, "/");
            h.enter("exit");
            h.waitForText("slept");
            assertEquals(-1, h.rowOf("on two"), "console 1 is visible again\n" + h.dump());
            h.alt('2');
            waitForPrompt(h, "/");
            assertEquals(-1, h.rowOf("on two"), "console 2 was cleared\n" + h.dump());
            assertEquals(-1, h.rowOf("exit"), h.dump());
        }
    }
}

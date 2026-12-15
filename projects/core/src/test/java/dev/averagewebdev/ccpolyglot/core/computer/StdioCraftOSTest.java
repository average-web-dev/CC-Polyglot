// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.tty.GlfwKeys;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CraftOS (Phase 20.2): the {@code craftos} program runs CC's bios and ROM over the machine layer
 * ({@code /rom/craftos/boot.lua}), with its shell or one script.
 */
class StdioCraftOSTest {
    private static MemoryMount files() {
        return new MemoryMount()
            .addFile("cc.lua", """
                print("args " .. table.concat({ ... }, ","))
                print("serialised " .. textutils.serialise({ 1, 2 }, { compact = true }))
                print("rom " .. tostring(fs.exists("rom/programs/shell.lua")) .. " " .. tostring(fs.isReadOnly("rom")))
                print("id " .. os.getComputerID() .. " " .. tostring(shell ~= nil) .. " " .. type(bit32.band))
                local ok, err = pcall(fs.list, "nothing")
                print("error " .. type(err) .. " " .. tostring(err))
                os.queueEvent("mine", 7)
                local _, n = os.pullEvent("mine")
                print("event " .. n)
                local h = fs.open("note.txt", "w")
                h.writeLine("written")
                h.close()
                print("read " .. fs.open("note.txt", "r").readLine())
                os.setComputerLabel("box")
                print("label " .. os.getComputerLabel())
                local timer = os.startTimer(0.05)
                local _, fired = os.pullEvent("timer")
                print("timer " .. tostring(fired == timer))
                print("clock " .. type(os.epoch("utc")) .. " " .. type(os.time()) .. " " .. type(os.day()))
                local order = {}
                parallel.waitForAll(
                    function() os.sleep(0.05) order[#order + 1] = "slow" end,
                    function() order[#order + 1] = "fast" end)
                print("parallel " .. table.concat(order, ","))
                """)
            .addFile("bad.lua", "error(\"boom\")")
            .addFile("echo.lua", "print(\"x\" .. (...))")
            .addFile("sub/where.lua", "print(\"dir \" .. shell.dir())")
            .addFile("wait.lua", "while true do os.pullEvent() end")
            .addFile("pal-before.lua", "io.write(\"\\27]4;1;#010203\\27\\\\\")")
            .addFile("pal-wait.lua", """
                term.setPaletteColour(colours.red, 0x123456)
                local r, g, b = term.getPaletteColour(colours.red)
                local function byte(v) return math.floor(v * 255 + 0.5) end
                print(string.format("set %02x%02x%02x", byte(r), byte(g), byte(b)))
                os.pullEvent("char")
                """)
            .addFile("pal-error.lua", "term.setPaletteColour(colours.red, 0x123456) error(\"boom\")")
            .addFile("pal-term.lua", """
                term.setPaletteColour(colours.red, 0x123456)
                local kernel = require("internal/kernel")
                kernel.kill(kernel.self(), "SIGTERM")
                """)
            .addFile("pal-kill.lua", """
                term.setPaletteColour(colours.red, 0x123456)
                local kernel = require("internal/kernel")
                kernel.kill(kernel.self(), "SIGKILL")
                """)
            .addFile("draw.lua", """
                term.setBackgroundColour(colours.blue)
                term.clear()
                term.setBackgroundColour(colours.black)
                term.setCursorPos(1, 100)
                term.write("lost")
                local lostX, lostY = term.getCursorPos()
                term.setCursorPos(-2, 3)
                term.write("abcdef")
                term.setCursorPos(49, 4)
                term.write("xyzw")
                term.setCursorPos(3, 5)
                term.blit("hey", "e0b", "f0f")
                term.setCursorPos(1, 6)
                term.write("a\\149b\\27c\\155[31m\\157x\\144y")
                term.setCursorPos(1, 7)
                print("cursor " .. lostX .. "," .. lostY .. " " .. table.concat({ term.getCursorPos() }, ","))
                """)
            .addFile("window.lua", """
                term.clear()
                local native = term.current()
                local win = window.create(native, 5, 3, 10, 2)
                local old = term.redirect(win)
                term.setTextColour(colours.red)
                term.write("in window")
                term.setCursorPos(1, 2)
                term.write("cut at the window's edge")
                local back = term.redirect(old)
                term.setCursorPos(1, 6)
                print("window [" .. win.getLine(1) .. "] " .. tostring(back == win) .. " " .. tostring(term.current() == native))
                """)
            .addFile("errors.lua", """
                local ok, err = pcall(peripheral.call, "left", "fail")
                print("fail " .. tostring(ok) .. " " .. type(err) .. " " .. tostring(err:match("It broke$") ~= nil))
                local _, arg = pcall(peripheral.call, "left", "count", "x")
                print("arg " .. arg)
                local done, reason = peripheral.call("left", "nothing")
                print("nothing " .. tostring(done) .. " " .. reason)
                local box = peripheral.wrap("left").box()
                local _, boxErr = pcall(box.open)
                print("handle " .. type(boxErr) .. " " .. boxErr)
                local _, side = pcall(rs.setOutput, "nowhere", true)
                print("rs " .. type(side) .. " " .. tostring(side:match("^bad argument #1 %(") ~= nil))
                """)
            .addFile("redstone.lua", """
                print("sides " .. table.concat(rs.getSides(), ","))
                rs.setOutput("TOP", true)
                rs.setAnalogueOutput("left", 7.9)
                rs.setBundledOutput("back", colours.red + colours.white)
                print("out " .. tostring(rs.getOutput("top")) .. " " .. rs.getAnalogOutput("left") .. " " .. rs.getBundledOutput("back"))
                local errors = {}
                for _, case in ipairs({ { "setOutput", "nowhere", true }, { "setOutput", 1, true }, { "setAnalogOutput", "left", 16 } }) do
                    errors[#errors + 1] = select(2, pcall(rs[case[1]], table.unpack(case, 2)))
                end
                print("errors " .. table.concat(errors, "|"))
                print("waiting for redstone")
                local event = table.pack(os.pullEvent("redstone"))
                print("event " .. event.n .. " " .. tostring(rs.getInput("bottom")) .. " " .. rs.getAnalogInput("bottom")
                    .. " " .. rs.getBundledInput("bottom") .. " " .. tostring(rs.testBundledInput("bottom", colours.white + colours.magenta))
                    .. " " .. tostring(rs.testBundledInput("bottom", colours.orange)))
                """)
            .addFile("peripherals.lua", """
                local function sorted(list) table.sort(list) return table.concat(list, ",") end
                print("names " .. sorted(peripheral.getNames()))
                print("types " .. table.concat({ peripheral.getType("left") }, ","))
                local printer = peripheral.find("printer")
                print("printer " .. peripheral.getName(printer) .. " " .. sorted(peripheral.getMethods("printer_7")))
                print("cursor " .. table.concat({ printer.getCursorPos() }, ",") .. " page " .. table.concat({ printer.getPageSize() }, ","))
                print("hidden " .. select(2, pcall(peripheral.call, "printer_7", "getPaperOrientation")))
                print("thing " .. sorted(peripheral.getMethods("top")) .. " " .. peripheral.wrap("top").count(4))
                print("present " .. tostring(peripheral.isPresent("thing_3")) .. " " .. tostring(peripheral.isPresent("nothing")))
                print("waiting for a detach")
                local detached = {}
                while #detached < 2 do
                    local _, name = os.pullEvent("peripheral_detach")
                    detached[#detached + 1] = name
                end
                print("detached " .. table.concat(detached, ","))
                """)
            .addFile("mouse.lua", """
                print("waiting for the mouse")
                local seen = {}
                while #seen < 6 do
                    local event = table.pack(os.pullEvent())
                    if event[1]:sub(1, 6) == "mouse_" then seen[#seen + 1] = table.concat(event, " ", 1, event.n) end
                end
                print(table.concat(seen, "\\n"))
                """)
            .addFile("resize.lua", """
                local columns, rows = term.getSize()
                print("ready")
                local event = os.pullEvent("term_resize")
                local newColumns, newRows = term.getSize()
                local file = fs.open("/size.txt", "w")
                file.write(columns .. "x" .. rows .. " " .. event .. " " .. newColumns .. "x" .. newRows)
                file.close()
                """)
            .addFile("resize.js", """
                var cp = require('child_process');
                var fs = require('fs');
                var TTY = require('tty').TTY;
                function waitFor(tty, text) {
                    var seen = '', chunk;
                    while ((chunk = tty.readOutput()) !== undefined) {
                        seen += chunk;
                        if (seen.indexOf(text) >= 0) return true;
                    }
                    return false;
                }
                exports.main = function () {
                    var tty = new TTY(30, 12);
                    var child = cp.spawn('craftos', ['-s', '/resize.lua'], { stdio: tty });
                    var ready = waitFor(tty, 'ready');
                    tty.setSize(40, 14);
                    return new Promise(function (resolve) {
                        // Drain the TTY until the child ends.
                        var drain = setInterval(function () { tty.handle.getStdout().tryRead(); }, 50);
                        child.on('exit', function () { clearInterval(drain); resolve(); });
                    }).then(function () {
                        require('probe').record(ready + ' ' + fs.readFileSync('/size.txt', 'utf8') + ':' + child.exitCode);
                    });
                };
                """);
    }

    private static void waitForPrompt(TerminalHarness h) {
        h.waitFor("an empty '/ $' prompt", x -> x.line(x.cursorY()).equals("/ $"));
    }

    @Test
    void a_cc_script_runs_in_craftos() {
        try (var h = TerminalHarness.boot(files(), 80, 30)) {
            waitForPrompt(h);
            h.enter("craftos -s cc.lua a 'b c'; echo status $?");
            h.waitForText("args a,b c");
            h.waitForText("serialised {1,2,}");
            h.waitForText("rom true true");
            h.waitForText("id 0 true function");
            h.waitForText("error string /nothing: Not a directory");
            h.waitForText("event 7");
            h.waitForText("read written");
            h.waitForText("label box");
            h.waitForText("timer true");
            h.waitForText("clock number number number");
            h.waitForText("parallel fast,slow");
            h.waitForText("status 0");
            waitForPrompt(h);
            h.enter("craftos -s bad.lua; echo status $?");
            h.waitForText("bad.lua:1: boom");
            h.waitForText("status 1");
            waitForPrompt(h);
            // Into a pipe only the text; the working directory is shell.dir().
            h.enter("craftos -s echo.lua z | cat; echo piped $?");
            h.waitForText("xz");
            h.waitForText("piped 0");
            waitForPrompt(h);
            h.enter("cd /sub; craftos -s where.lua; cd /");
            h.waitForText("dir sub");
            waitForPrompt(h);
            h.enter("craftos -s nothing.lua; echo status $?");
            h.waitForText("No such program");
            h.waitForText("status 1");
            waitForPrompt(h);
        }
    }

    @Test
    void the_craftos_shell_runs_programs() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            h.enter("craftos; echo status $?");
            h.waitForText("CraftOS");
            h.waitFor("the CraftOS prompt", x -> x.line(x.cursorY()).equals(">"));
            h.enter("echo.lua y");
            h.waitForText("xy");
            h.enter("exit");
            h.waitForText("status 0");
            waitForPrompt(h);
        }
    }

    /**
     * With {@code console.shell} set to craftos (20.8), the first console's session of a boot is CraftOS: a reboot
     * comes into it, CC's {@code reboot} there reboots the computer back into it, {@code exit} returns to bash until
     * the next boot, and unsetting the key brings bash back.
     */
    @Test
    void the_console_starts_craftos_when_chosen() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            h.enter("config set console.shell craftos; reboot");
            waitForCraftOS(h);
            h.enter("echo.lua y");
            h.waitForText("xy");
            h.enter("reboot");
            h.waitFor("the screen cleared by the reboot", x -> !x.screen().contains("xy"));
            waitForCraftOS(h);
            h.enter("exit");
            waitForPrompt(h);
            h.enter("config get console.shell");
            h.waitForText("craftos");
            waitForPrompt(h);
            h.enter("config unset console.shell; reboot");
            h.waitFor("the screen cleared by the reboot", x -> !x.screen().contains("config unset"));
            waitForPrompt(h);
        }
    }

    private static void waitForCraftOS(TerminalHarness h) {
        h.waitForText("CraftOS");
        h.waitFor("the CraftOS prompt", x -> x.line(x.cursorY()).equals(">"));
    }

    /** CC's native terminal clips: nothing outside the screen is drawn, though the cursor moves on. */
    @Test
    void the_terminal_clips_as_cc_does() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            h.enter("craftos");
            h.waitFor("the CraftOS prompt", x -> x.line(x.cursorY()).equals(">"));
            h.enter("draw.lua");
            h.waitForText("cursor 5,100 1,7");
            h.waitFor("the CraftOS prompt", x -> x.line(x.cursorY()).equals(">"));
            assertEquals("def", h.line(2), "cut on the left");
            assertEquals("xyz", h.line(3).strip(), "cut on the right");
            assertEquals(51, h.line(3).length(), "the last three columns");
            assertEquals("  hey", h.line(4));
            assertEquals("e0b", h.colours(4).substring(2, 5));
            assertEquals("f0f", h.backgrounds(4).substring(2, 5));
            // U+009B (CSI), U+009D (OSC) and U+0090 (DCS) are C1 controls in Unicode: drawn as glyphs, they start nothing.
            assertEquals("a\u0095b?c\u009b[31m\u009dx\u0090y", h.line(5), "a byte is a glyph, ESC is not drawn");
            assertEquals("0".repeat(14), h.colours(5).substring(0, 14), "no colour from \\155[31m");
            assertEquals("b".repeat(51), h.backgrounds(12), "cleared in the background colour");
            assertFalse(h.screen().contains("lost"), "nothing drawn below the screen");
            h.enter("exit");
            waitForPrompt(h);
        }
    }

    /** CC's window and term.redirect run over CraftOS's terminal: a window clips at its edges and keeps its text. */
    @Test
    void windows_and_redirect_run_over_the_terminal() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            h.enter("craftos");
            h.waitFor("the CraftOS prompt", x -> x.line(x.cursorY()).equals(">"));
            h.enter("window.lua");
            h.waitForText("window [in window ] true true");
            assertEquals("    in window", h.line(2));
            assertEquals("eeeeeeeee", h.colours(2).substring(4, 13));
            assertEquals("    cut at the", h.line(3), "clipped at the window's edge");
            h.enter("exit");
            waitForPrompt(h);
        }
    }

    /**
     * Natives reach CC code in CC's form: failures as error strings (CC's argument wording, without the function's
     * name), "nothing to do" as {@code false, reason}, and the handles they return likewise.
     */
    @Test
    void natives_fail_and_answer_as_in_cc() {
        try (var h = TerminalHarness.boot(files(), x -> x.getEnvironment().setPeripheral(ComputerSide.LEFT, new Thing()))) {
            waitForPrompt(h);
            h.enter("craftos -s errors.lua; echo status $?");
            h.waitForText("status 0");
            var screen = h.screen();
            assertTrue(screen.contains("fail false string true"), screen);
            assertTrue(screen.contains("arg bad argument #1 (number expected, got string)"), screen);
            assertTrue(screen.contains("nothing false Nothing here"), screen);
            assertTrue(screen.contains("handle string The box is stuck"), screen);
            assertTrue(screen.contains("rs string true"), screen);
        }
    }

    /** A device whose methods fail, find nothing to do, check their arguments and return a handle. */
    public static final class Thing implements IPeripheral {
        @ScriptFunction
        public void fail() throws ScriptException {
            throw new ScriptException(ScriptError.state("ERR_THING", "It broke"));
        }

        @ScriptFunction
        public int count(int n) {
            return n;
        }

        @ScriptFunction
        public Outcome<Boolean> nothing() {
            return Outcome.nothing(false, "Nothing here");
        }

        @ScriptFunction
        public Box box() {
            return new Box();
        }

        @Override
        public String getType() {
            return "thing";
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return this == other;
        }
    }

    public static final class Box {
        @ScriptFunction
        public void open() throws ScriptException {
            throw new ScriptException("The box is stuck");
        }
    }

    /**
     * CC's redstone API: sides in any case, analog values truncated, bundled cables as bit masks, CC's errors, and
     * the redstone event without arguments.
     */
    @Test
    void redstone_is_ccs() {
        try (var h = TerminalHarness.boot(files(), 150, 30)) {
            waitForPrompt(h);
            h.enter("craftos -s redstone.lua; echo status $?");
            h.waitForText("waiting for redstone");
            var redstone = h.computer().getRedstone();
            assertEquals(15, redstone.getOutput(ComputerSide.TOP));
            assertEquals(7, redstone.getOutput(ComputerSide.LEFT));
            assertEquals(16385, redstone.getBundledOutput(ComputerSide.BACK));
            redstone.setInput(ComputerSide.BOTTOM, 9, 0b101);
            h.waitForText("status 0");
            var screen = h.screen();
            assertTrue(screen.contains("sides bottom,top,back,front,right,left"), screen);
            assertTrue(screen.contains("out true 7 16385"), screen);
            assertTrue(screen.contains(
                "errors bad argument #1 (unknown option nowhere)|bad argument #1 (string expected, got number)|Expected number in range 0-15"),
                screen);
            assertTrue(screen.contains("event 1 true 9 5 true false"), screen);
        }
    }

    /**
     * CC's peripheral API over our devices: sides and network names, a wired modem as a peripheral_hub, CC's methods
     * (and shapes) for a type CC knows, another type's methods as they are, and detach events with CC's names.
     */
    @Test
    void peripherals_are_named_and_shaped_as_in_cc() {
        var hub = new WiredHub();
        try (var h = TerminalHarness.boot(files(), 150, 30)) {
            h.computer().getEnvironment().setPeripheral(ComputerSide.LEFT, hub);
            h.computer().getEnvironment().setPeripheral(ComputerSide.TOP, new Thing());
            waitForPrompt(h);
            h.enter("craftos -s peripherals.lua; echo status $?");
            h.waitForText("waiting for a detach");
            hub.access.detachDevice("printer_7");
            h.computer().getEnvironment().setPeripheral(ComputerSide.TOP, null);
            h.waitForText("status 0");
            var screen = h.screen();
            assertTrue(screen.contains("names left,printer_7,thing_3,top"), screen);
            assertTrue(screen.contains("types modem,peripheral_hub"), screen);
            assertTrue(screen.contains(
                "printer printer_7 endPage,getCursorPos,getInkLevel,getPageSize,getPaperLevel,newPage,setCursorPos,setPageTitle,write"),
                screen);
            assertTrue(screen.contains("cursor 3,1 page 25,21"), screen);
            assertTrue(screen.contains("hidden No such method getPaperOrientation"), screen);
            assertTrue(screen.contains("thing box,count,fail,nothing 4"), screen);
            assertTrue(screen.contains("present true false"), screen);
            assertTrue(screen.contains("detached printer_7,top"), screen);
        }
    }

    /** A wired modem that reaches a printer and a device of a type CC never had. */
    public static final class WiredHub extends FakeModem {
        volatile IComputerAccess access;

        WiredHub() {
            super(false);
        }

        @Override
        public void attach(IComputerAccess computer) {
            access = computer;
            computer.attachDevice("printer_7", new Printer());
            computer.attachDevice("thing_3", new Thing());
        }
    }

    /** A printer with our shapes (records) and a method CC's printer does not have. */
    public static final class Printer implements IPeripheral {
        public record Cursor(@Index int x, @Index int y) {
        }

        public record Size(int width, int height) {
        }

        @ScriptFunction
        public Cursor getCursorPos() {
            return new Cursor(2, 0);
        }

        @ScriptFunction
        public Size getPageSize() {
            return new Size(25, 21);
        }

        @ScriptFunction
        public String getPaperOrientation() {
            return "portrait";
        }

        @Override
        public String getType() {
            return "printer";
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return this == other;
        }
    }

    /** The mouse reaches CraftOS as CC's events: the cell from 1, CC's button numbers, the wheel's direction. */
    @Test
    void the_mouse_reaches_craftos_programs() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            h.enter("craftos");
            h.waitFor("the CraftOS prompt", x -> x.line(x.cursorY()).equals(">"));
            h.enter("mouse.lua");
            h.waitForText("waiting for the mouse");
            // CraftOS's message of the day takes one line or two.
            var ready = IntStream.range(0, 19).filter(i -> h.line(i).strip().equals("waiting for the mouse")).findFirst().orElseThrow();
            h.mouseDown(1, 3, 4);
            h.mouseDrag(1, 5, 4);
            h.mouseUp(1, 5, 4);
            h.mouseDown(3, 7, 8);
            h.mouseUp(3, 7, 8);
            h.mouseScroll(1, 2, 2);
            h.waitFor("the CraftOS prompt", x -> x.line(x.cursorY()).equals(">"));
            assertEquals(
                List.of("mouse_click 1 3 4", "mouse_drag 1 5 4", "mouse_up 1 5 4", "mouse_click 3 7 8", "mouse_up 3 7 8",
                    "mouse_scroll 1 2 2"),
                IntStream.range(1, 7).mapToObj(i -> h.line(ready + i).strip()).toList());
            h.enter("exit");
            waitForPrompt(h);
        }
    }

    /** A resize of CraftOS's TTY is CC's term_resize, and getSize gives the new size. */
    @Test
    void a_resize_is_term_resize() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            h.enter("/resize.js");
            h.waitForProbe(1);
            assertEquals("true 30x12 term_resize 40x14:0", h.probe().get(0));
        }
    }

    /**
     * A palette CraftOS changes is shown, and the colours shown before come back however CraftOS ends: at its end, after
     * an error, Ctrl+C, SIGTERM (its exit listener) and SIGKILL (the craftos program).
     */
    @Test
    void the_palette_comes_back() {
        var red = 14;
        var changed = 0x123456;
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            // bash's red, which CraftOS must give back rather than CC's default.
            h.enter("/pal-before.lua; echo before $?");
            h.waitForText("before 0");
            waitForPrompt(h);
            var before = h.paletteColour(red);
            assertEquals(0x010203, before);

            h.enter("craftos -s pal-wait.lua; echo status $?");
            h.waitForText("set 123456");
            assertEquals(changed, h.paletteColour(red), "shown while CraftOS runs");
            h.type("q");
            h.waitForText("status 0");
            assertEquals(before, h.paletteColour(red), "at its end");
            waitForPrompt(h);

            h.enter("craftos -s pal-wait.lua; echo interrupted $?");
            h.waitFor("the changed colour", x -> x.paletteColour(red) == changed);
            h.ctrl('C');
            h.waitForText("interrupted 1");
            assertEquals(before, h.paletteColour(red), "after Ctrl+C");
            waitForPrompt(h);

            // An error, SIGTERM and SIGKILL: their exit codes show the script really ended that way.
            var ends = new String[][]{ { "pal-error.lua", "1" }, { "pal-term.lua", "143" }, { "pal-kill.lua", "137" } };
            for (var end : ends) {
                var script = end[0];
                h.enter("craftos -s " + script + "; echo ended $?");
                h.waitForText("ended " + end[1]);
                assertEquals(before, h.paletteColour(red), script);
                waitForPrompt(h);
            }
        }
    }

    /**
     * CraftOS reads keys through the kitty keyboard protocol, so CC programs see a modifier key alone: edit's menu
     * opens with Ctrl. Ctrl+T held for a second and Ctrl+C terminate.
     */
    @Test
    void keys_reach_craftos_programs() {
        try (var h = TerminalHarness.boot(files(), 51, 19)) {
            waitForPrompt(h);
            h.enter("craftos; echo status $?");
            h.waitFor("the CraftOS prompt", x -> x.line(x.cursorY()).equals(">"));

            h.enter("edit note.txt");
            h.waitFor("edit's menu hint", x -> x.screen().contains("Ctrl"));
            h.type("hi");
            h.key(GlfwKeys.KEY_LEFT_CONTROL);
            h.waitFor("edit's menu", x -> x.screen().contains("Exit"));
            h.type("s");
            h.waitForText("Saved to note.txt");
            h.key(GlfwKeys.KEY_LEFT_CONTROL);
            h.waitFor("edit's menu", x -> x.screen().contains("Exit"));
            h.key(GlfwKeys.KEY_RIGHT);
            h.type("e");
            h.waitFor("the CraftOS prompt", x -> x.line(x.cursorY()).equals(">"));

            h.enter("wait.lua");
            h.press(GlfwKeys.KEY_LEFT_CONTROL);
            h.press('T');
            h.ticks(30);
            h.release('T');
            h.release(GlfwKeys.KEY_LEFT_CONTROL);
            h.waitForText("Terminated");
            h.waitFor("the CraftOS prompt", x -> x.line(x.cursorY()).equals(">"));

            h.enter("wait.lua");
            h.ticks(2);
            h.ctrl('C');
            h.waitFor("a second termination", x -> x.screen().split("Terminated", -1).length == 3);
            h.waitFor("the CraftOS prompt", x -> x.line(x.cursorY()).equals(">"));

            h.enter("exit");
            h.waitForText("status 0");
            waitForPrompt(h);
            h.enter("cat note.txt");
            h.waitFor("the saved file", x -> x.line(x.cursorY() - 1).equals("hi"));
        }
    }
}

// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.machine.ExecFormatException;
import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageProvider;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.MachineException;
import dev.averagewebdev.ccpolyglot.core.machine.MachineResult;
import dev.averagewebdev.ccpolyglot.core.machine.Stdio;
import dev.averagewebdev.ccpolyglot.core.tty.Tty;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The firmware of a computer (Phase 19.6, D8): language-free, it decides what the root process runs.
 * <p>
 * It reads the boot target (the computer's {@code os}, else the server's {@code default_os}, else the first
 * {@linkplain BootTarget target}), collects the boot entries ({@code /boot.<ext>} on the computer and at the root of
 * every mounted disk, for each extension the language registry knows), and boots at once when there is only the target.
 * Otherwise it shows the boot menu on the first console: the entries, a countdown, the arrow keys and Enter, read from
 * the console's TTY in raw mode. It then makes the computer's machine with the entry's language as the main language,
 * hands the kernel over to it, and the machine starts pid 0 with the entry's program ({@link Kernel#startRoot}).
 * <p>
 * The kernel boots the firmware first, as a machine of its own; it never blocks the computer thread: the menu waits
 * for events (its timer, the TTY's input).
 */
final class Firmware implements IMachine {
    private static final Logger LOG = LoggerFactory.getLogger(Firmware.class);

    /** The internal event of input on the first console while the menu is shown. */
    static final String INPUT_EVENT = "cc:firmware-input";
    private static final int TIMEOUT_SECONDS = 5;
    private static final int TICKS_PER_SECOND = 20;
    private static final int DETAIL_WIDTH = 22;
    private static final String LOCAL_LABEL_FILE = "boot.label";
    private static final String DISK_LABEL_FILE = ".label";
    private static final String BOOT_NAME = "boot";

    private static final String ESC = "\u001b";
    private static final int WHITE = 15;
    private static final int LIGHT_GRAY = 7;
    private static final int BLACK = 0;

    /** One choice of the menu: a program and the language that runs it. */
    record Entry(String label, String detail, String program, LanguageProvider language) {
    }

    private final Computer computer;
    private final Kernel kernel;
    private final MachineEnvironment environment;
    private final IMachine.Factory factory;
    private final List<BootTarget> targets;
    private final @Nullable String chosenOs;
    private final String defaultOs;

    private @Nullable List<Entry> entries;
    private @Nullable String notice;
    private @Nullable Tty tty;
    private int selected;
    private int remaining = TIMEOUT_SECONDS;
    private int timer = -1;
    private boolean closed;

    /**
     * @param computer    The computer it boots.
     * @param environment The environment of the machine it makes.
     * @param factory     What makes the machine.
     * @param targets     The operating systems the computer can boot (at least one).
     * @param chosenOs    The id of the target the computer chose, or {@code null}.
     * @param defaultOs   The id of the server's default target.
     */
    Firmware(
        Computer computer, MachineEnvironment environment, IMachine.Factory factory, List<BootTarget> targets,
        @Nullable String chosenOs, String defaultOs
    ) {
        if (targets.isEmpty()) throw new IllegalArgumentException("no boot targets");
        this.computer = computer;
        kernel = environment.kernel();
        this.environment = environment;
        this.factory = factory;
        this.targets = List.copyOf(targets);
        this.chosenOs = chosenOs;
        this.defaultOs = defaultOs;
    }

    @Override
    public boolean ownsThreads() {
        // It takes no permit: what it runs is the machine it hands over to, which takes its own.
        return true;
    }

    @Override
    public MachineResult handleEvent(@Nullable String eventName, @Nullable Object @Nullable [] arguments) {
        if (closed) return MachineResult.OK;
        var entries = this.entries;
        if (entries == null) {
            var target = target();
            this.entries = entries = collect(target);
            if (entries.isEmpty()) return MachineResult.error("Cannot boot " + target.program());
            if (entries.size() == 1) return boot(entries.getFirst());
            showMenu();
            return MachineResult.OK;
        }

        if ("timer".equals(eventName) && arguments != null && arguments.length >= 1
            && arguments[0] instanceof Number id && id.intValue() == timer) {
            timer = -1;
            if (remaining < 0) return MachineResult.OK;
            remaining--;
            draw();
            if (remaining <= 0) return boot(entries.get(selected));
            timer = computer.getEnvironment().startTimer(TICKS_PER_SECOND);
        } else if (INPUT_EVENT.equals(eventName)) {
            return readInput();
        }
        return MachineResult.OK;
    }

    // ── The boot target and the entries ────────────────────────────────────────────

    /** The computer's choice, else the default, else the first target; an unknown name leaves a notice. */
    private BootTarget target() {
        var fallback = byId(defaultOs);
        if (fallback == null) {
            fallback = targets.getFirst();
            unknown(defaultOs, fallback);
        }
        if (chosenOs == null) return fallback;
        var chosen = byId(chosenOs);
        if (chosen != null) return chosen;
        unknown(chosenOs, fallback);
        return fallback;
    }

    private void unknown(String os, BootTarget fallback) {
        LOG.warn("Computer {}: unknown OS '{}', booting {}", computer.getID(), os, fallback.id());
        notice = "firmware: unknown OS '" + os + "', booting " + fallback.id();
    }

    private @Nullable BootTarget byId(String id) {
        for (var target : targets) {
            if (target.id().equals(id)) return target;
        }
        return null;
    }

    private List<Entry> collect(BootTarget target) {
        var entries = new ArrayList<Entry>();
        var fileSystem = computer.getFileSystem();
        var language = language(fileSystem, target.program());
        if (language != null) entries.add(new Entry(target.label(), target.program(), target.program(), language));
        if (fileSystem == null) return entries;

        var local = firstLine(fileSystem, "/" + LOCAL_LABEL_FILE);
        addEntries(entries, fileSystem, "", local != null ? local : "Local Boot");
        for (var location : fileSystem.mountLocations()) {
            var label = firstLine(fileSystem, "/" + location + "/" + DISK_LABEL_FILE);
            addEntries(entries, fileSystem, location, label != null ? label : "Disk (/" + location + ")");
        }
        return entries;
    }

    /** The {@code boot.<ext>} files directly in {@code directory}, one entry each. */
    private void addEntries(List<Entry> entries, FileSystem fileSystem, String directory, String label) {
        for (var provider : kernel.languages().providers()) {
            for (var extension : provider.extensions()) {
                var path = (directory.isEmpty() ? "" : "/" + directory) + "/" + BOOT_NAME + extension;
                if (!isFile(fileSystem, path)) continue;
                var language = language(fileSystem, path);
                if (language != null) entries.add(new Entry(label, path, path, language));
            }
        }
    }

    private @Nullable LanguageProvider language(@Nullable FileSystem fileSystem, String path) {
        try {
            return kernel.languages().resolve(path, fileSystem == null ? null : fileSystem.firstLine(path, FIRST_LINE_LIMIT));
        } catch (ExecFormatException e) {
            LOG.info("Computer {}: not booting {}: {}", computer.getID(), path, e.getMessage());
            return null;
        }
    }

    private static boolean isFile(FileSystem fileSystem, String path) {
        try {
            return fileSystem.exists(path) && !fileSystem.isDir(path);
        } catch (FileSystemException e) {
            return false;
        }
    }

    private static @Nullable String firstLine(FileSystem fileSystem, String path) {
        var line = fileSystem.firstLine(path, FIRST_LINE_LIMIT);
        if (line == null) return null;
        line = line.strip();
        return line.isEmpty() ? null : line;
    }

    // ── Booting ────────────────────────────────────────────────────────────────────

    private MachineResult boot(Entry entry) {
        if (tty != null) hideMenu();
        if (notice != null) {
            consoleTty().stdout().write(notice + "\r\n");
            notice = null;
        }

        kernel.languages().setMainLanguage(entry.language().id());
        var none = new Stdio.None();
        var init = new Kernel.Exec(entry.program(), List.of("init"), "/", Map.of(), none, none, none, Absent.INSTANCE, Map.of());
        IMachine machine;
        try {
            machine = factory.create(environment, init);
        } catch (MachineException e) {
            LOG.error("Computer {}: cannot boot {}", computer.getID(), entry.program(), e);
            return MachineResult.error(Objects.requireNonNullElse(e.getMessage(), "Cannot boot " + entry.program()));
        }
        closed = true;
        kernel.boot(machine);
        return kernel.handleEvent(null, null);
    }

    // ── The menu ───────────────────────────────────────────────────────────────────

    private Tty consoleTty() {
        return computer.getScreen().consoles().getFirst().tty();
    }

    private void showMenu() {
        var tty = this.tty = consoleTty();
        // Listen before the menu shows: a key pressed as soon as it appears must reach it, not the line editor.
        tty.setRaw(true);
        computer.getScreen().activate();
        awaitInput();
        draw();
        timer = computer.getEnvironment().startTimer(TICKS_PER_SECOND);
    }

    private void awaitInput() {
        var tty = this.tty;
        if (tty != null && !tty.stdin().await(() -> computer.queueEvent(INPUT_EVENT, null))) {
            computer.queueEvent(INPUT_EVENT, null);
        }
    }

    /** Hand the TTY on as it was: cooked, nothing typed left over, a cleared screen in the default colours. */
    private void hideMenu() {
        var tty = this.tty;
        if (tty == null) return;
        this.tty = null;
        if (timer >= 0) computer.getEnvironment().cancelTimer(timer);
        timer = -1;
        tty.setRaw(false);
        while (!tty.stdin().read().isEmpty()) {
            // Discard what was typed.
        }
        tty.stdout().write(ESC + "[0m" + ESC + "[2J" + ESC + "[H" + ESC + "[?25h");
    }

    private MachineResult readInput() {
        var tty = this.tty;
        if (tty == null) return MachineResult.OK;
        var entries = Objects.requireNonNull(this.entries);
        var read = tty.stdin().read();
        var data = read.data();
        if (data != null && !data.isEmpty()) {
            remaining = -1;
            for (var i = 0; i < data.length(); i++) {
                var ch = data.charAt(i);
                if (ch == '\r' || ch == '\n') return boot(entries.get(selected));
                if (ch == '\u001b' && i + 2 < data.length() && (data.charAt(i + 1) == '[' || data.charAt(i + 1) == 'O')) {
                    var key = data.charAt(i + 2);
                    if (key == 'A') selected = (selected - 1 + entries.size()) % entries.size();
                    if (key == 'B') selected = (selected + 1) % entries.size();
                    i += 2;
                }
            }
            draw();
        }
        awaitInput();
        return MachineResult.OK;
    }

    private void draw() {
        var tty = this.tty;
        var entries = this.entries;
        if (tty == null || entries == null) return;
        var width = tty.columns();
        var height = tty.rows();
        var colour = tty.isColour();
        var out = new StringBuilder();
        out.append(ESC).append("[?25l").append(ESC).append("[0m").append(ESC).append("[2J");

        at(out, 0, 0);
        text(out, colour, WHITE, BLACK, "  CC: Polyglot  Boot Selection");
        at(out, 0, 1);
        text(out, colour, LIGHT_GRAY, BLACK, "─".repeat(width));

        for (var i = 0; i < entries.size(); i++) {
            var isSelected = i == selected;
            var entry = entries.get(i);
            var prefix = isSelected ? " > " : "   ";
            var detail = entry.detail();
            if (detail.length() > DETAIL_WIDTH) detail = detail.substring(detail.length() - DETAIL_WIDTH);
            detail = " ".repeat(DETAIL_WIDTH - detail.length()) + detail;
            var labelWidth = Math.max(0, width - prefix.length() - DETAIL_WIDTH - 2);
            var label = entry.label();
            if (label.length() < labelWidth) label = label + " ".repeat(labelWidth - label.length());
            at(out, 0, 3 + i);
            var line = prefix + label + "  " + detail;
            if (line.length() > width) line = line.substring(0, width);
            text(out, colour, isSelected ? BLACK : WHITE, isSelected ? WHITE : BLACK, line);
        }

        at(out, 0, height - 2);
        text(out, colour, LIGHT_GRAY, BLACK, "─".repeat(width));
        at(out, 0, height - 1);
        text(out, colour, LIGHT_GRAY, BLACK, remaining > 0
            ? " Booting in " + remaining + "s...   ↑↓ select   Enter boot"
            : "                             ↑↓ select   Enter boot");
        tty.stdout().write(out.toString());
    }

    private static void at(StringBuilder out, int x, int y) {
        out.append(ESC).append('[').append(y + 1).append(';').append(x + 1).append('H');
    }

    private static void text(StringBuilder out, boolean colour, int fg, int bg, String text) {
        if (colour && (fg != WHITE || bg != BLACK)) {
            out.append(ESC).append("[38;5;").append(fg).append(";48;5;").append(bg).append('m').append(text)
                .append(ESC).append("[0m");
        } else {
            out.append(text);
        }
    }

    // ── IMachine ───────────────────────────────────────────────────────────────────

    @Override
    public void printExecutionState(StringBuilder out) {
        out.append("Firmware: ").append(tty != null ? "boot menu" : "booting").append('\n');
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        if (timer >= 0) computer.getEnvironment().cancelTimer(timer);
        timer = -1;
    }
}

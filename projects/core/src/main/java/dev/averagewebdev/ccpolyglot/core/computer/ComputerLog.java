// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/**
 * A computer's log for debugging (see {@link Computer#setLog}): plain text, one entry per line, each with the time and
 * where it came from ({@code tty0} for what console 0 showed, {@code kernel}, {@code computer}). Escape sequences and
 * other control characters are removed. Once the file grows past {@link #MAX_SIZE} it is moved to {@code <name>.1}
 * (replacing the one before) and a new one begins.
 * <p>
 * Thread-safe. A file that cannot be written is reported once and no longer tried.
 */
public final class ComputerLog implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(ComputerLog.class);

    /** The size at which the file is rotated. */
    public static final long MAX_SIZE = 1024 * 1024;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    /** CSI, OSC / DCS / APC strings, other escape sequences, and C0 controls but the tab. */
    private static final Pattern ESCAPES = Pattern.compile(
        "\u001b\\[[0-?]*[ -/]*[@-~]|\u001b[\\]PX^_].*?(?:\u0007|\u001b\\\\|$)|\u001b[ -/]*[0-~]?|[\\x00-\\x08\\x0b-\\x1f\\x7f]"
    );

    private final Path file;
    private @Nullable Writer out;
    private long size;
    private boolean failed;
    private boolean closed;

    public ComputerLog(Path file) {
        this.file = file;
    }

    public Path file() {
        return file;
    }

    /** The file a rotation moves the log to. */
    public Path previousFile() {
        return file.resolveSibling(file.getFileName() + ".1");
    }

    /** Add {@code text} from {@code source}: an entry per line of it. */
    public void write(String source, String text) {
        var time = LocalDateTime.now().format(TIME);
        var entries = new StringBuilder();
        for (var line : text.split("\r?\n", -1)) {
            entries.append(time).append(" [").append(source).append("] ").append(clean(line).stripTrailing()).append('\n');
        }
        append(entries.toString());
    }

    /** {@code text} without escape sequences and control characters. */
    public static String clean(String text) {
        return ESCAPES.matcher(text).replaceAll("");
    }

    private synchronized void append(String entries) {
        if (failed || closed) return;
        var bytes = entries.getBytes(StandardCharsets.UTF_8).length;
        try {
            var out = this.out;
            if (out == null) {
                out = open();
            } else if (size + bytes > MAX_SIZE && size > 0) {
                out.close();
                Files.move(file, previousFile(), StandardCopyOption.REPLACE_EXISTING);
                out = open();
            }
            out.write(entries);
            out.flush();
            size += bytes;
        } catch (IOException e) {
            failed = true;
            LOG.warn("Cannot write the computer log {}", file, e);
            closeQuietly();
        }
    }

    private Writer open() throws IOException {
        var parent = file.getParent();
        if (parent != null) Files.createDirectories(parent);
        var writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        size = Files.size(file);
        out = writer;
        return writer;
    }

    private void closeQuietly() {
        var out = this.out;
        this.out = null;
        if (out == null) return;
        try {
            out.close();
        } catch (IOException ignored) {
            // Nothing left to lose: the entries were flushed when written.
        }
    }

    @Override
    public synchronized void close() {
        closed = true;
        closeQuietly();
    }
}

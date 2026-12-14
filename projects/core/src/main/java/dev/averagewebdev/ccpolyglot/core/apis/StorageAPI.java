// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis;

import com.google.common.base.Splitter;
import dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.json.JsonException;
import dev.averagewebdev.ccpolyglot.core.json.JsonReader;
import dev.averagewebdev.ccpolyglot.core.metrics.Metrics;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static dev.averagewebdev.ccpolyglot.api.filesystem.MountConstants.APPEND_OPTIONS;
import static dev.averagewebdev.ccpolyglot.api.filesystem.MountConstants.WRITE_OPTIONS;

/**
 * The engine-internal {@code internal/storage} module: what every language's {@code storage} keeps in files (#95), so
 * that a restart at any moment leaves a whole state. Next to a file {@code <dir>/<base>}:
 * <ul>
 *     <li>{@code <dir>/.<base>.tmp}: a replacement being written, renamed over the file once complete;</li>
 *     <li>{@code <dir>/.<base>.lock}: {@code {"pid":…,"startTime":…}} of the process holding the lock.</li>
 * </ul>
 * Values and journal entries travel as JSON text, not as script values: the value model has no null and no empty list
 * (null and a missing value are both absent, an empty Lua table is no list), so a stored {@code {"a":null}} or
 * {@code []} would not come back as it was. Each language parses and writes the text itself; Java only checks that it
 * is JSON.
 * <p>
 * {@link #lock} tries once and never waits: the wrappers wait (blocking or in a task / promise) and run the caller's
 * function between {@link #lock} and {@link #unlock}. None of the calls blocks.
 * <p>
 * The types are hand-written in {@code types/storage.d.ts}, not generated.
 */
public class StorageAPI implements IComputerAPI {
    static final String DIR = "/var/lib";
    private static final String VALUE_EXTENSION = ".json";
    private static final String JOURNAL_EXTENSION = ".log";
    /** How long a lock is waited for by default, in milliseconds. */
    private static final int DEFAULT_LOCK_TIMEOUT = 10_000;
    /** How long a lock file without a readable owner (being written, or damaged) counts as held, in milliseconds. */
    private static final long UNOWNED_LOCK_AGE = 2_000;
    /** How far past its limit a journal grows before it is cut back (25 %). */
    private static final double JOURNAL_SLACK = 1.25;

    /** A lock tried by {@link #lock}. */
    private static final String ACQUIRED = "acquired";
    /** Held by the caller's own blocking work, which a blocking caller enters again: it must not unlock it. */
    private static final String ENTERED = "entered";
    /** Held by another process, or by the caller's promise / task work for a waiting promise / task caller. */
    private static final String BUSY = "busy";
    /** Held by the caller's own promise / task work: a blocking caller fails at once, waiting would block the holder. */
    private static final String BLOCKED = "blocked";

    private final IAPIEnvironment environment;
    private @Nullable FileSystem fileSystem;

    private record Held(int pid, boolean async) {
    }

    /** The locks held through this computer's {@link #lock}, by lock file. */
    private final Map<String, Held> held = new HashMap<>();
    /** How many entries each journal holds, as far as it has been counted. */
    private final Map<String, Integer> counts = new HashMap<>();

    public StorageAPI(IAPIEnvironment environment) {
        this.environment = environment;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "internal/storage" };
    }

    @Override
    public Map<String, ?> getConstants() {
        return Map.of("DIR", DIR, "DEFAULT_LOCK_TIMEOUT", DEFAULT_LOCK_TIMEOUT);
    }

    @Override
    public synchronized void startup() {
        fileSystem = environment.getFileSystem();
        held.clear();
        counts.clear();
    }

    @Override
    public synchronized void shutdown() {
        fileSystem = null;
        held.clear();
        counts.clear();
    }

    // ── names ─────────────────────────────────────────────────────────────────────────────────────────────────────────

    /**
     * The file of a stored value: an absolute path as it is (normalised), a relative name under {@code /var/lib} with
     * {@code .json}.
     *
     * @param name The name.
     * @return The file.
     * @throws ScriptException If the name names no file.
     */
    @ScriptFunction
    public final String valueFile(String name) throws ScriptException {
        return fileOf(name, VALUE_EXTENSION);
    }

    /**
     * The file of a journal: as {@link #valueFile}, with {@code .log}.
     *
     * @param name The name.
     * @return The file.
     * @throws ScriptException If the name names no file.
     */
    @ScriptFunction
    public final String journalFile(String name) throws ScriptException {
        return fileOf(name, JOURNAL_EXTENSION);
    }

    static String fileOf(String name, String extension) throws ScriptException {
        if (name.startsWith("/")) {
            var file = normalize(name);
            if (file.equals("/") || name.endsWith("/")) throw ArgumentError.value(ArgumentError.Position.of(0, "name"), "must name a file");
            return file;
        }
        for (var part : Splitter.on('/').split(name)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                throw ArgumentError.value(
                    ArgumentError.Position.of(0, "name"),
                    "must be an absolute path or a relative name without empty, \".\" or \"..\" parts"
                );
            }
        }
        return DIR + "/" + name + extension;
    }

    /** An absolute path with {@code .} and {@code ..} resolved, as Node's {@code path.normalize}. */
    private static String normalize(String path) {
        var parts = new ArrayList<String>();
        for (var part : Splitter.on('/').split(path)) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) {
                if (!parts.isEmpty()) parts.removeLast();
            } else {
                parts.add(part);
            }
        }
        return "/" + String.join("/", parts);
    }

    private static String sibling(String file, String suffix) {
        var dir = FileSystem.getDirectory(file);
        return "/" + (dir.isEmpty() ? "" : dir + "/") + "." + FileSystem.getName(file) + suffix;
    }

    private static String tempOf(String file) {
        return sibling(file, ".tmp");
    }

    private static String lockOf(String file) {
        return sibling(file, ".lock");
    }

    // ── values ────────────────────────────────────────────────────────────────────────────────────────────────────────

    /**
     * The stored value's JSON text: the file's, else a complete replacement left by a restart before its rename, else
     * nothing. A damaged file with nothing to fall back to is an error, so that it is not silently replaced.
     *
     * @param file The file.
     * @return The JSON text, or nothing.
     * @throws ScriptException {@code ERR_STORAGE_INVALID} for a damaged file, or a file system error.
     */
    @ScriptFunction
    public final synchronized Optional<String> get(String file) throws ScriptException {
        return run("open", file, fs -> {
            var text = read(fs, file);
            if (text != null && isJson(text)) return Optional.of(text);
            var temp = read(fs, tempOf(file));
            if (temp != null && isJson(temp)) return Optional.of(temp);
            if (text == null) return Optional.empty();
            throw storageError("ERR_STORAGE_INVALID", file + ": not valid JSON", file);
        });
    }

    /**
     * Replace the value: write the replacement completely, then rename it over the file.
     *
     * @param file The file.
     * @param text The value as JSON text, without the final newline.
     * @throws ScriptException A file system error.
     */
    @ScriptFunction
    public final synchronized void set(String file, String text) throws ScriptException {
        perform("open", file, fs -> {
            replace(fs, file, text + "\n");
        });
    }

    /**
     * Remove the value (or journal) and a left-over replacement.
     *
     * @param file The file.
     * @throws ScriptException A file system error.
     */
    @ScriptFunction
    public final synchronized void delete(String file) throws ScriptException {
        perform("unlink", file, fs -> {
            remove(fs, file);
            remove(fs, tempOf(file));
            counts.put(file, 0);
        });
    }

    // ── locks ─────────────────────────────────────────────────────────────────────────────────────────────────────────

    /**
     * What one try for a lock found.
     *
     * @param state  {@code acquired} (unlock it when done), {@code entered} (held by the caller's own blocking work:
     *               go on, do not unlock), {@code busy} (wait and try again) or {@code blocked} (held by the caller's
     *               own promise or task work: a blocking caller fails at once).
     * @param holder The process holding it, when known.
     */
    public record LockAttempt(String state, @Nullable Integer holder) {
    }

    /**
     * Try once to take the lock of a file, for the calling process. A lock file whose process has ended (or whose pid
     * was reused: another start time), that names the caller without its holding it, or that stays unreadable for a
     * while, is abandoned and taken over.
     *
     * @param file  The file whose lock to take.
     * @param async Whether promise or task work takes it (else blocking work).
     * @return What the try found.
     * @throws ScriptException A file system error.
     */
    @ScriptFunction
    public final synchronized LockAttempt lock(String file, boolean async) throws ScriptException {
        var caller = environment.callingProcess();
        var lock = lockOf(file);
        var mine = held.get(lock);
        if (mine != null && mine.pid() == caller) {
            if (async) return new LockAttempt(BUSY, caller);
            return new LockAttempt(mine.async() ? BLOCKED : ENTERED, caller);
        }
        return run("open", lock, fs -> {
            makeParent(fs, lock);
            for (;;) {
                if (!fs.exists(lock)) {
                    write(fs, lock, owner(caller), false);
                    held.put(lock, new Held(caller, async));
                    return new LockAttempt(ACQUIRED, null);
                }
                var text = read(fs, lock);
                if (text == null) continue;
                var found = ownerOf(text);
                if (isAbandoned(fs, lock, found, caller)) {
                    fs.delete(lock);
                    continue;
                }
                return new LockAttempt(BUSY, found == null ? null : (int) found.pid());
            }
        });
    }

    /**
     * Release a lock taken with {@link #lock}.
     *
     * @param file The file whose lock to release.
     * @throws ScriptException A file system error.
     */
    @ScriptFunction
    public final synchronized void unlock(String file) throws ScriptException {
        var lock = lockOf(file);
        var mine = held.get(lock);
        if (mine != null && mine.pid() == environment.callingProcess()) held.remove(lock);
        perform("unlink", lock, fs -> remove(fs, lock));
    }

    private record Owner(long pid, @Nullable Long startTime) {
    }

    private String owner(int pid) {
        var kernel = environment.kernel();
        var process = kernel == null ? null : kernel.lookup(pid);
        return "{\"pid\":" + pid + ",\"startTime\":" + (process == null ? "null" : Long.toString(process.startTime())) + "}";
    }

    private static @Nullable Owner ownerOf(String text) {
        if (!(parse(text) instanceof Map<?, ?> object)) return null;
        var pid = integral(object.get("pid"));
        return pid == null ? null : new Owner(pid, integral(object.get("startTime")));
    }

    private static @Nullable Long integral(@Nullable Object value) {
        if (value instanceof Long number) return number;
        if (value instanceof Double number && number == Math.rint(number) && !Double.isInfinite(number)) return number.longValue();
        return null;
    }

    private boolean isAbandoned(FileSystem fs, String lock, @Nullable Owner found, int caller) throws FileSystemException {
        if (found == null) {
            // Being written by its owner right now, or damaged: abandoned once it stays like that.
            var age = System.currentTimeMillis() - fs.getAttributes(lock).lastModifiedTime().toMillis();
            return age > UNOWNED_LOCK_AGE;
        }
        // Ours without our holding it is left over from a failure; a pid reused after a reboot has another start time.
        if (found.pid() == caller) return true;
        var kernel = environment.kernel();
        if (kernel == null) return false;
        var process = found.pid() > Integer.MAX_VALUE || found.pid() < 0 ? null : kernel.process((int) found.pid());
        return process == null || found.startTime() == null || found.startTime() != process.startTime();
    }

    // ── journals ──────────────────────────────────────────────────────────────────────────────────────────────────────

    /**
     * The newest {@code limit} entries of a journal, oldest first. Without the file, those of a cut that a restart
     * interrupted before its rename. With {@code json}, lines that are not JSON (cut short by a restart) are left out.
     *
     * @param file  The journal.
     * @param limit How many entries it keeps, or nothing for all.
     * @param json  Whether its entries are JSON.
     * @return The entries.
     * @throws ScriptException A file system error.
     */
    @ScriptFunction
    public final synchronized List<String> readJournal(String file, Optional<Integer> limit, boolean json) throws ScriptException {
        return run("open", file, fs -> newest(entries(fs, file, json), limit));
    }

    /**
     * Append entries to a journal; once it is 25 % over its limit, cut it back to the newest {@code limit}. The caller
     * holds the journal's lock.
     *
     * @param file    The journal.
     * @param entries The entries, one line each.
     * @param limit   How many entries it keeps, or nothing for all.
     * @param json    Whether its entries are JSON.
     * @throws ScriptException An entry of more than one line, or a file system error.
     */
    @ScriptFunction
    public final synchronized void appendJournal(String file, List<String> entries, Optional<Integer> limit, boolean json) throws ScriptException {
        var text = lines(entries);
        if (text.isEmpty()) return;
        perform("open", file, fs -> {
            // A cut that a restart interrupted before its rename: put the replacement in place first.
            var temp = tempOf(file);
            if (!fs.exists(file) && fs.exists(temp)) fs.move(temp, file);
            write(fs, file, text, true);
            if (limit.isEmpty()) return;
            var count = counts.get(file);
            count = count == null ? entries(fs, file, json).size() : count + entries.size();
            counts.put(file, count);
            if (count > limit.get() * JOURNAL_SLACK) rewrite(fs, file, entries(fs, file, json), limit);
        });
    }

    /**
     * Replace a journal's entries atomically, keeping the newest {@code limit}. The caller holds the journal's lock.
     *
     * @param file    The journal.
     * @param entries The entries, one line each.
     * @param limit   How many entries it keeps, or nothing for all.
     * @throws ScriptException An entry of more than one line, or a file system error.
     */
    @ScriptFunction
    public final synchronized void rewriteJournal(String file, List<String> entries, Optional<Integer> limit) throws ScriptException {
        lines(entries);
        perform("open", file, fs -> {
            rewrite(fs, file, entries, limit);
        });
    }

    private static String lines(List<String> entries) throws ScriptException {
        var text = new StringBuilder();
        for (var i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            if (entry.indexOf('\n') >= 0 || entry.indexOf('\r') >= 0) {
                throw ArgumentError.value(ArgumentError.Position.of(1, "entry"), "must be one line");
            }
            text.append(entry).append('\n');
        }
        return text.toString();
    }

    private void rewrite(FileSystem fs, String file, List<String> entries, Optional<Integer> limit) throws FileSystemException, IOException {
        var kept = newest(entries, limit);
        var text = new StringBuilder();
        for (var entry : kept) text.append(entry).append('\n');
        replace(fs, file, text.toString());
        counts.put(file, kept.size());
    }

    private static List<String> entries(FileSystem fs, String file, boolean json) throws FileSystemException, IOException {
        var text = read(fs, file);
        if (text == null) text = read(fs, tempOf(file));
        if (text == null) return List.of();
        var entries = new ArrayList<String>();
        for (var line : Splitter.on('\n').split(text)) {
            if (!line.isEmpty() && (!json || isJson(line))) entries.add(line);
        }
        return entries;
    }

    private static List<String> newest(List<String> entries, Optional<Integer> limit) {
        if (limit.isEmpty() || entries.size() <= limit.get()) return entries;
        return List.copyOf(entries.subList(entries.size() - Math.max(0, limit.get()), entries.size()));
    }

    // ── files ─────────────────────────────────────────────────────────────────────────────────────────────────────────

    @FunctionalInterface
    private interface Operation<T> {
        T run(FileSystem fs) throws FileSystemException, IOException, ScriptException;
    }

    @FunctionalInterface
    private interface Action {
        void run(FileSystem fs) throws FileSystemException, IOException, ScriptException;
    }

    private void perform(String syscall, String path, Action action) throws ScriptException {
        run(syscall, path, fs -> {
            action.run(fs);
            return true;
        });
    }

    private <T> T run(String syscall, String path, Operation<T> operation) throws ScriptException {
        var fs = fileSystem;
        if (fs == null) throw new IllegalStateException("File system is not mounted");
        try (var ignored = environment.time(Metrics.FS_OPS)) {
            return operation.run(fs);
        } catch (FileSystemException e) {
            throw FSAPI.translate(fs, e, syscall, path, null);
        } catch (IOException e) {
            throw new ScriptException("EIO: " + FileSystemException.getMessage(e) + ", " + syscall + " '" + path + "'", Map.of("code", "EIO", "path", path));
        }
    }

    private static ScriptException storageError(String code, String message, String file) {
        return new ScriptException(message, Map.of("code", code, "path", file));
    }

    private static @Nullable String read(FileSystem fs, String path) throws FileSystemException, IOException {
        if (!fs.exists(path)) return null;
        try (var wrapper = fs.openForRead(path)) {
            var channel = wrapper.get();
            var out = new ByteArrayOutputStream();
            var buffer = ByteBuffer.allocate(8192);
            while (channel.read(buffer) != -1) {
                buffer.flip();
                out.write(buffer.array(), 0, buffer.limit());
                buffer.clear();
            }
            return out.toString(StandardCharsets.UTF_8);
        }
    }

    private static void write(FileSystem fs, String path, String text, boolean append) throws FileSystemException, IOException {
        try (var wrapper = fs.openForWrite(path, append ? APPEND_OPTIONS : WRITE_OPTIONS)) {
            var buffer = ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
            var channel = wrapper.get();
            while (buffer.hasRemaining()) channel.write(buffer);
        }
    }

    private static void remove(FileSystem fs, String path) throws FileSystemException {
        if (fs.exists(path)) fs.delete(path);
    }

    private static void makeParent(FileSystem fs, String path) throws FileSystemException {
        var dir = FileSystem.getDirectory(path);
        if (!dir.isEmpty() && !fs.exists(dir)) fs.makeDir(dir);
    }

    /** Write the replacement completely, then rename it over the file (renaming over a file deletes it first). */
    private static void replace(FileSystem fs, String file, String text) throws FileSystemException, IOException {
        var temp = tempOf(file);
        makeParent(fs, file);
        write(fs, temp, text, false);
        remove(fs, file);
        fs.move(temp, file);
    }

    // ── JSON ──────────────────────────────────────────────────────────────────────────────────────────────────────────

    private static boolean isJson(String text) {
        return parse(text) != INVALID;
    }

    private static final Object INVALID = new Object();
    private static final Object NULL = new Object();

    /** The text as Java values (maps, lists, longs, doubles, strings, booleans, {@link #NULL}), or {@link #INVALID}. */
    private static Object parse(String text) {
        try {
            return JsonReader.parse(text.getBytes(StandardCharsets.UTF_8), VALUES);
        } catch (JsonException e) {
            return INVALID;
        }
    }

    private static final JsonReader.Builder<Object, List<Object>, Map<String, Object>> VALUES = new JsonReader.Builder<>() {
        @Override
        public Object nullValue() {
            return NULL;
        }

        @Override
        public Object bool(boolean value) {
            return value;
        }

        @Override
        public Object integer(long value) {
            return value;
        }

        @Override
        public Object number(double value) {
            return value;
        }

        @Override
        public Object string(byte[] utf8) {
            return new String(utf8, StandardCharsets.UTF_8);
        }

        @Override
        public List<Object> startArray() {
            return new ArrayList<>();
        }

        @Override
        public void add(List<Object> array, Object item) {
            array.add(item);
        }

        @Override
        public Object endArray(List<Object> array) {
            return array;
        }

        @Override
        public Map<String, Object> startObject() {
            return new HashMap<>();
        }

        @Override
        public void put(Map<String, Object> object, byte[] key, Object value) {
            object.put(new String(key, StandardCharsets.UTF_8), value);
        }

        @Override
        public Object endObject(Map<String, Object> object) {
            return object;
        }
    };
}

// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.IFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptOptions;
import dev.averagewebdev.ccpolyglot.api.scripting.Wraps;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.metrics.Metrics;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.OpenOption;
import java.nio.file.attribute.FileTime;
import java.util.*;
import java.util.regex.Pattern;

import static dev.averagewebdev.ccpolyglot.api.filesystem.MountConstants.*;

/**
 * Interact with the computer's filesystem. Modelled on — and, where the CC filesystem allows, signature-compatible
 * with — Node.js {@code fs}. Every operation is defined once, blocking (throws on error), under Node's name without
 * {@code Sync}; the engine derives the promise forms ({@code internal/fs/promises}), and the ROM's {@code fs} makes
 * Node's {@code fooSync} (this one) and callback {@code foo} (on the promise form) from them.
 *
 * <p>Errors are {@code Error}s with Node's {@code code} ({@code "ENOENT"}, {@code "EEXIST"}, {@code "ENOTDIR"},
 * {@code "EISDIR"}, {@code "ENOTEMPTY"}, {@code "EROFS"}, …), {@code errno}, {@code syscall} and {@code path}
 * (plus {@code dest} for two-path operations) properties, and messages like
 * {@code "ENOENT: no such file or directory, open '/missing.txt'"}. Paths in errors and results are absolute.
 *
 * <p>Path helpers ({@code join}, {@code basename}, …) live in the separate {@code path} module. File descriptors,
 * streams, permissions, symlinks and watchers have no CC equivalent and are not provided.
 *
 * @cc.module internal/fs
 */
public class FSAPI implements IComputerAPI {
    /** {@code fs.constants}: {@link #access} modes and {@link #copyFile} flags. */
    private static final int F_OK = 0, X_OK = 1, W_OK = 2, R_OK = 4, ACCESS_ALL = 7;
    private static final int COPYFILE_EXCL = 1, COPYFILE_FICLONE = 2, COPYFILE_FICLONE_FORCE = 4, COPYFILE_ALL = 7;

    private static final String IS_A_DIRECTORY = "Is a directory";
    /** Limit for recursive directory walks (readdir/cp), well beyond any sensible CC directory depth. */
    private static final int MAX_DEPTH = 128;

    private final IAPIEnvironment environment;
    private @Nullable FileSystem fileSystem = null;

    public FSAPI(IAPIEnvironment env) {
        environment = env;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "internal/fs" };
    }

    @Override
    public Map<String, ?> getConstants() {
        var constants = Map.of(
            "F_OK", F_OK, "R_OK", R_OK, "W_OK", W_OK, "X_OK", X_OK,
            "COPYFILE_EXCL", COPYFILE_EXCL, "COPYFILE_FICLONE", COPYFILE_FICLONE,
            "COPYFILE_FICLONE_FORCE", COPYFILE_FICLONE_FORCE
        );
        // Node also exposes the access modes directly on `fs` (deprecated there, but common in older code).
        return Map.of("constants", constants, "F_OK", F_OK, "R_OK", R_OK, "W_OK", W_OK, "X_OK", X_OK);
    }

    @Override
    public void startup() {
        fileSystem = environment.getFileSystem();
    }

    @Override
    public void shutdown() {
        fileSystem = null;
    }

    private FileSystem getFileSystem() {
        var fs = fileSystem;
        if (fs == null) throw new IllegalStateException("File system is not mounted");
        return fs;
    }

    // ── Reading and writing files ─────────────────────────────────────────────

    /**
     * Read the entire contents of a file.
     *
     * <p>{@code options} is an encoding or {@code { encoding?, flag? }}. Without an encoding the bytes are returned as
     * a {@code Uint8Array} (Node returns a {@code Buffer}). Encodings: {@code "utf8"}, {@code "latin1"} /
     * {@code "binary"} / {@code "ascii"} (one char per byte), {@code "base64"} and {@code "hex"}. {@code flag} is
     * accepted but reads always use {@code "r"}.
     *
     * @param path    The file to read.
     * @param options An encoding or the options.
     * @return The file contents.
     * @throws ScriptException If the file cannot be read ({@code ENOENT}, {@code EISDIR}, …).
     * @cc-r.overload {@code (path: string, options?: { encoding?: null; flag?: string } | null): Uint8Array}
     * @cc-r.overload {@code (path: string, options: FsEncoding | FsReadFileOptions & { encoding: FsEncoding }): string}
     * @cc-r.overload {@code (path: string, options?: FsEncoding | FsReadFileOptions | null): string | Uint8Array}
     */
    @ScriptFunction
    public final Object readFile(String path, Optional<ReadFileArg> options) throws ScriptException {
        var encoding = options.isEmpty() ? null : switch (options.get()) {
            case EncodingName name -> encoding(name.encoding(), encodingArgument(1), TextEncoding.BUFFER);
            case ReadFileOptions o -> encoding(o.encoding(), encodingOption(1), TextEncoding.BUFFER);
        };
        return doReadFile(path, encoding == null ? TextEncoding.BUFFER : encoding);
    }

    /**
     * Write data to a file, replacing it if it already exists.
     *
     * <p>{@code data} is a string (encoded with {@code encoding}, default {@code "utf8"}), binary data (a
     * {@code Uint8Array} or other typed array, {@code DataView} or {@code ArrayBuffer}, written as it is) or an array of
     * byte values.
     * {@code options} is an encoding or {@code { encoding?, flag?, mode? }}; {@code flag} is one of {@code "w"}
     * (default), {@code "a"}, optionally with {@code "x"} (fail with {@code EEXIST} if the file exists) and/or
     * {@code "+"}; {@code mode} is ignored. As in Node, the parent directory must already exist.
     *
     * @param path    The file to write.
     * @param data    The contents.
     * @param options An encoding or the options.
     * @throws ScriptException If the file cannot be written.
     * @cc-r.overload {@code (path: string, data: string | ArrayBufferView | ArrayBuffer | number[], options?: FsEncoding | FsWriteFileOptions | null): void}
     */
    @ScriptFunction
    public final void writeFile(String path, FileData data, Optional<WriteFileArg> options) throws ScriptException {
        write(path, data, options, false);
    }

    /**
     * Append data to a file, creating it if it does not exist. Takes the same arguments as {@link #writeFile}, but
     * {@code flag} defaults to {@code "a"}.
     *
     * @param path    The file to append to.
     * @param data    The contents to append.
     * @param options An encoding or the options.
     * @throws ScriptException If the file cannot be written.
     * @cc-r.overload {@code (path: string, data: string | ArrayBufferView | ArrayBuffer | number[], options?: FsEncoding | FsWriteFileOptions | null): void}
     */
    @ScriptFunction
    public final void appendFile(String path, FileData data, Optional<WriteFileArg> options) throws ScriptException {
        write(path, data, options, true);
    }

    // ── Directories ───────────────────────────────────────────────────────────

    /**
     * List the entries of a directory.
     *
     * <p>{@code options} is an encoding (ignored) or {@code { withFileTypes?, recursive?, encoding? }}. With
     * {@code withFileTypes} the result is a list of {@code Dirent}s ({@code name}, {@code parentPath},
     * {@code isFile()}, {@code isDirectory()}, …) instead of names. With {@code recursive} the contents of
     * subdirectories are included, as paths relative to {@code path}.
     *
     * @param path    The directory to list.
     * @param options An encoding or the options.
     * @return The entry names, or {@code Dirent}s.
     * @throws ScriptException If the path doesn't exist ({@code ENOENT}) or is not a directory ({@code ENOTDIR}).
     * @cc-r.overload {@code (path: string, options: FsReaddirOptions & { withFileTypes: true }): FsDirent[]}
     * @cc-r.overload {@code (path: string, options?: FsEncoding | FsReaddirOptions | null): string[]}
     */
    @ScriptFunction
    public final List<Object> readdir(String path, Optional<ReaddirArg> options) throws ScriptException {
        var withFileTypes = false;
        var recursive = false;
        if (options.isPresent()) {
            switch (options.get()) {
                case EncodingName name -> encoding(name.encoding(), encodingArgument(1), TextEncoding.UTF8);
                case ReaddirOptions o -> {
                    encoding(o.encoding(), encodingOption(1), TextEncoding.UTF8);
                    withFileTypes = isSet(o.withFileTypes());
                    recursive = isSet(o.recursive());
                }
            }
        }
        return doReaddir(path, withFileTypes, recursive);
    }

    /**
     * Create a directory.
     *
     * <p>Without {@code recursive} the parent must already exist ({@code ENOENT}) and {@code path} must not
     * ({@code EEXIST}). With {@code { recursive: true }} missing parents are created, an existing directory is not an
     * error, and the first directory created is returned (or {@code undefined} if none was). {@code options} may also
     * be a mode number, which is ignored, as is {@code mode}.
     *
     * @param path    The directory to create.
     * @param options A mode or the options.
     * @return The first directory created when {@code recursive}, otherwise {@code undefined}.
     * @throws ScriptException If the directory could not be created.
     * @cc-r.overload {@code (path: string, options?: number | FsMkdirOptions | null): string | undefined}
     */
    @ScriptFunction
    public final Optional<String> mkdir(String path, Optional<MkdirArg> options) throws ScriptException {
        var recursive = options.orElse(null) instanceof MkdirOptions o && isSet(o.recursive());
        return Optional.ofNullable(doMkdir(path, recursive));
    }

    /**
     * Remove an empty directory. Fails with {@code ENOTDIR} for files and {@code ENOTEMPTY} if the directory has
     * entries. The deprecated {@code { recursive: true }} behaves like {@link #rm} with {@code recursive}.
     *
     * @param path    The directory to remove.
     * @param options The options.
     * @throws ScriptException If the directory could not be removed.
     * @cc-r.overload {@code (path: string, options?: FsRmdirOptions | null): void}
     */
    @ScriptFunction
    public final void rmdir(String path, Optional<RmdirOptions> options) throws ScriptException {
        doRmdir(path, options.isPresent() && isSet(options.get().recursive()));
    }

    // ── Removing, renaming and copying ────────────────────────────────────────

    /**
     * Delete a file or directory.
     *
     * <p>Directories are only removed with {@code { recursive: true }} (which also deletes their contents), otherwise
     * this fails with {@code EISDIR}. {@code { force: true }} ignores a path that does not exist; other errors are
     * still reported.
     *
     * @param path    The path to delete.
     * @param options The options.
     * @throws ScriptException If the path could not be deleted.
     * @cc-r.overload {@code (path: string, options?: FsRmOptions | null): void}
     */
    @ScriptFunction
    public final void rm(String path, Optional<RmOptions> options) throws ScriptException {
        var o = options.orElse(RmOptions.DEFAULT);
        doRm(path, isSet(o.recursive()), isSet(o.force()));
    }

    /**
     * Delete a file. Fails with {@code EISDIR} for directories (use {@link #rmdir} or {@link #rm}).
     *
     * @param path The file to delete.
     * @throws ScriptException If the file could not be deleted.
     */
    @ScriptFunction
    public final void unlink(String path) throws ScriptException {
        doUnlink(path);
    }

    /**
     * Rename (move) a file or directory.
     *
     * <p>As in Node, an existing file at {@code newPath} is replaced, as is an existing <em>empty</em> directory when
     * {@code oldPath} is a directory. The parent of {@code newPath} must exist.
     *
     * @param oldPath The path to move.
     * @param newPath Where to move it.
     * @throws ScriptException If the operation fails.
     */
    @ScriptFunction
    public final void rename(String oldPath, String newPath) throws ScriptException {
        doRename(oldPath, newPath);
    }

    /**
     * Copy a single file. An existing {@code dest} file is replaced unless {@code mode} includes
     * {@code fs.constants.COPYFILE_EXCL}, in which case this fails with {@code EEXIST}. The parent of {@code dest}
     * must exist.
     *
     * @param src  Source file path.
     * @param dest Destination path.
     * @param mode Copy flags ({@code COPYFILE_EXCL}; the {@code FICLONE} flags are ignored).
     * @throws ScriptException If the copy fails ({@code EISDIR} if {@code src} is a directory).
     */
    @ScriptFunction
    public final void copyFile(
        String src, String dest, @IntegerValued @Range(min = 0, max = COPYFILE_ALL) Optional<Integer> mode
    ) throws ScriptException {
        doCopyFile(src, dest, (mode.orElse(0) & COPYFILE_EXCL) != 0);
    }

    /**
     * Copy a file or directory tree. Missing parents of {@code dest} are created.
     *
     * <p>Copying a directory requires {@code { recursive: true }} ({@code EISDIR} otherwise); its contents are merged
     * into an existing {@code dest} directory. Existing files are overwritten unless {@code force} is {@code false},
     * in which case they are skipped, or reported as {@code EEXIST} with {@code errorOnExist: true}.
     *
     * @param src     Source path.
     * @param dest    Destination path.
     * @param options The options.
     * @throws ScriptException If the copy fails.
     * @cc-r.overload {@code (src: string, dest: string, options?: FsCpOptions | null): void}
     */
    @ScriptFunction
    public final void cp(String src, String dest, Optional<CpOptions> options) throws ScriptException {
        var o = options.orElse(CpOptions.DEFAULT);
        doCp(src, dest, new Copy(isSet(o.recursive()), o.force() == null || o.force(), isSet(o.errorOnExist())));
    }

    // ── Querying ──────────────────────────────────────────────────────────────

    /**
     * Returns {@code true} if the path exists.
     *
     * @param path The path to check.
     * @return Whether the path exists.
     */
    @ScriptFunction
    public final boolean exists(String path) {
        try (var ignored = environment.time(Metrics.FS_OPS)) {
            return getFileSystem().exists(path);
        } catch (FileSystemException e) {
            return false;
        }
    }

    /**
     * Check that a path is accessible. {@code mode} is a combination of {@code fs.constants.F_OK} (exists, the
     * default), {@code R_OK}, {@code W_OK} and {@code X_OK}. Every existing path is readable and executable; it is
     * writable unless it lives on a read-only mount ({@code EROFS}).
     *
     * @param path The path to check.
     * @param mode The accessibility checks to perform.
     * @throws ScriptException If the path is missing ({@code ENOENT}) or not accessible.
     */
    @ScriptFunction
    public final void access(String path, @IntegerValued @Range(min = 0, max = ACCESS_ALL) Optional<Integer> mode)
        throws ScriptException {
        doAccess(path, mode.orElse(F_OK));
    }

    /**
     * Returns a Node-style {@code Stats} object for a path.
     *
     * <p>It has {@code size}, {@code mode}, {@code mtimeMs} / {@code atimeMs} / {@code ctimeMs} /
     * {@code birthtimeMs}, the methods {@code isFile()}, {@code isDirectory()}, {@code isSymbolicLink()} etc., and
     * the CC extension {@code readOnly}. There are no {@code Date} fields; use {@code new Date(stats.mtimeMs)}.
     *
     * <p>{@code lstat} is an alias, as CC has no symlinks. With {@code { throwIfNoEntry: false }} a missing path
     * returns {@code undefined} instead of throwing {@code ENOENT}.
     *
     * @param path    The path to stat.
     * @param options The options.
     * @return The stats object.
     * @throws ScriptException If the path does not exist.
     * @cc-r.overload {@code (path: string, options: FsStatOptions & { throwIfNoEntry: false }): FsStats | undefined}
     * @cc-r.overload {@code (path: string, options?: FsStatOptions | null): FsStats}
     */
    @ScriptFunction({ "stat", "lstat" })
    public final Optional<Stats> stat(String path, Optional<StatOptions> options) throws ScriptException {
        var throwIfNoEntry = options.map(StatOptions::throwIfNoEntry).orElse(null);
        return Optional.ofNullable(doStat(path, throwIfNoEntry == null || throwIfNoEntry));
    }

    /**
     * Resolve a path to its canonical absolute form (removing {@code .}, {@code ..} and duplicate separators).
     * CC has no symlinks, so this is purely lexical, but the path must exist ({@code ENOENT}). {@code options} is an
     * encoding or {@code { encoding? }}, which is checked and otherwise ignored.
     *
     * @param path    The path to resolve.
     * @param options An encoding or the options.
     * @return The absolute path, e.g. {@code "/rom/programs"}.
     * @throws ScriptException If the path does not exist.
     * @cc-r.overload {@code (path: string, options?: FsEncoding | { encoding?: FsEncoding | null } | null): string}
     */
    @ScriptFunction
    public final String realpath(String path, Optional<RealpathArg> options) throws ScriptException {
        if (options.isPresent()) {
            switch (options.get()) {
                case EncodingName name -> encoding(name.encoding(), encodingArgument(1), TextEncoding.UTF8);
                case RealpathOptions o -> encoding(o.encoding(), encodingOption(1), TextEncoding.UTF8);
            }
        }
        return doRealpath(path);
    }

    // ── CC-specific extensions (no Node equivalent) ───────────────────────────

    /**
     * CC extension: the name of the mount a path lives on, or {@code null} if the path does not exist.
     *
     * <p>For example {@code "hdd"} or {@code "rom"}.
     *
     * @param path The path to query.
     * @return The mount name, or {@code null}.
     * @throws ScriptException If the path cannot be resolved.
     */
    @ScriptFunction
    public final @Nullable String getDrive(String path) throws ScriptException {
        return fsOp("getDrive", path, null, fs -> fs.exists(path) ? fs.getMountLabel(path) : null);
    }

    /**
     * CC extension: the free space on the mount a path lives on, in bytes, or {@code "unlimited"}.
     *
     * @param path The path to query.
     * @return Free bytes, or {@code "unlimited"}.
     * @cc-r.return number | "unlimited"
     * @throws ScriptException If the path does not exist.
     */
    @ScriptFunction
    public final Object getFreeSpace(String path) throws ScriptException {
        return Objects.requireNonNull(fsOp("getFreeSpace", path, null, fs -> {
            var freeSpace = fs.getFreeSpace(path);
            return freeSpace >= 0 ? freeSpace : "unlimited";
        }));
    }

    /**
     * CC extension: the total capacity of the mount a path lives on, in bytes, or {@code null} for read-only mounts
     * (such as the ROM).
     *
     * @param path The path to query.
     * @return Capacity in bytes, or {@code null}.
     * @throws ScriptException If the path cannot be resolved.
     * @cc-r.return {@code number | null}
     */
    @Nullable
    @ScriptFunction
    public final Object getCapacity(String path) throws ScriptException {
        return fsOp("getCapacity", path, null, fs -> {
            var capacity = fs.getCapacity(path);
            return capacity.isPresent() ? capacity.getAsLong() : null;
        });
    }

    /**
     * CC extension: whether the path lives on a read-only mount.
     *
     * @param path The path to check.
     * @return Whether the path is read-only.
     */
    @ScriptFunction
    public final boolean isReadOnly(String path) {
        try (var ignored = environment.time(Metrics.FS_OPS)) {
            return getFileSystem().isReadOnly(path);
        } catch (FileSystemException e) {
            return false;
        }
    }

    // open / openSync (file descriptors / handles): deferred — they require a dedicated bridge phase.

    // ── Result types ──────────────────────────────────────────────────────────

    private static final IFunction TRUE = IFunction.nonYielding(args -> MethodResult.of(true));
    private static final IFunction FALSE = IFunction.nonYielding(args -> MethodResult.of(false));

    private static IFunction is(boolean value) {
        return value ? TRUE : FALSE;
    }

    /**
     * Node-style {@code fs.Stats}; times are epoch milliseconds. The {@link IFunction} components become the
     * {@code isFile()}, {@code isDirectory()}, … methods. TypeScript shape: {@code FsStats} (types/fs.d.ts).
     */
    public record Stats(
        int dev, int ino, int mode, int nlink, int uid, int gid, int rdev,
        long size, int blksize, long blocks,
        long atimeMs, long mtimeMs, long ctimeMs, long birthtimeMs,
        boolean readOnly,
        IFunction isFile, IFunction isDirectory, IFunction isSymbolicLink, IFunction isBlockDevice,
        IFunction isCharacterDevice, IFunction isFIFO, IFunction isSocket
    ) {
        static Stats of(boolean directory, boolean device, long size, long atime, long mtime, long birthtime, boolean readOnly) {
            // S_IFDIR / S_IFCHR / S_IFREG with rwxr-xr-x / rw-r--r--, minus the write bits on read-only mounts.
            var mode = directory ? 0040755 : device ? 0020644 : 0100644;
            if (readOnly) mode &= ~0222;
            return new Stats(
                0, 0, mode, 1, 0, 0, 0,
                size, 4096, (size + 511) / 512,
                atime, mtime, mtime, birthtime,
                readOnly,
                is(!directory && !device), is(directory), FALSE, FALSE, is(device), FALSE, FALSE
            );
        }
    }

    /**
     * Node-style {@code fs.Dirent} returned by {@code readdir} with {@code withFileTypes}. TypeScript shape:
     * {@code FsDirent} (types/fs.d.ts).
     */
    public record Dirent(
        String name, String parentPath, String path,
        IFunction isFile, IFunction isDirectory, IFunction isSymbolicLink, IFunction isBlockDevice,
        IFunction isCharacterDevice, IFunction isFIFO, IFunction isSocket
    ) {
        static Dirent of(String name, String parentPath, boolean directory, boolean device) {
            return new Dirent(
                name, parentPath, parentPath, is(!directory && !device), is(directory), FALSE, FALSE, is(device), FALSE, FALSE
            );
        }
    }

    // ── Node-style errors ─────────────────────────────────────────────────────

    /** The POSIX error codes fs operations report, with Linux errno values and Node's descriptions. */
    private enum ErrorCode {
        EIO(5, "i/o error"),
        ENOENT(2, "no such file or directory"),
        EACCES(13, "permission denied"),
        EEXIST(17, "file already exists"),
        ENOTDIR(20, "not a directory"),
        EISDIR(21, "illegal operation on a directory"),
        EINVAL(22, "invalid argument"),
        EMFILE(24, "too many open files"),
        ENOSPC(28, "no space left on device"),
        EROFS(30, "read-only file system"),
        ENOTEMPTY(39, "directory not empty"),
        ELOOP(40, "too many levels of nesting");

        final int errno;
        final String description;

        ErrorCode(int errno, String description) {
            this.errno = errno;
            this.description = description;
        }
    }

    /** The absolute, normalised form of a path, as used in results and error messages. */
    private static String abs(String path) {
        return "/" + FileSystem.sanitizePath(path, true);
    }

    private static ScriptException fsError(ErrorCode code, String syscall, String path, @Nullable String dest) {
        return fsError(code, code.description, syscall, path, dest);
    }

    /** A Node-style error: {@code "ENOENT: no such file or directory, open '/a'"} with code/errno/syscall/path. */
    private static ScriptException fsError(
        ErrorCode code, String description, String syscall, String path, @Nullable String dest
    ) {
        var message = new StringBuilder()
            .append(code.name()).append(": ").append(description).append(", ").append(syscall)
            .append(" '").append(abs(path)).append('\'');
        var properties = new HashMap<String, Object>();
        properties.put("code", code.name());
        properties.put("errno", -code.errno);
        properties.put("syscall", syscall);
        properties.put("path", abs(path));
        if (dest != null) {
            message.append(" -> '").append(abs(dest)).append('\'');
            properties.put("dest", abs(dest));
        }
        return new ScriptException(message.toString(), properties);
    }

    /** Translate a CC filesystem error ({@code "/path: reason"} or {@code "reason"}) into a Node-style error. */
    static ScriptException translate(
        FileSystem fs, FileSystemException e, String syscall, String path, @Nullable String dest
    ) {
        var reason = e.getMessage() != null ? e.getMessage() : ACCESS_DENIED;
        var separator = reason.indexOf(": ");
        if (reason.startsWith("/") && separator > 0) reason = reason.substring(separator + 2);

        var code = switch (reason) {
            case NO_SUCH_FILE -> ErrorCode.ENOENT;
            case FILE_EXISTS -> ErrorCode.EEXIST;
            case NOT_A_DIRECTORY -> ErrorCode.ENOTDIR;
            case NOT_A_FILE, CANNOT_WRITE_TO_DIRECTORY, IS_A_DIRECTORY -> ErrorCode.EISDIR;
            case ACCESS_DENIED -> readOnly(fs, path) || (dest != null && readOnly(fs, dest)) ? ErrorCode.EROFS : ErrorCode.EACCES;
            case OUT_OF_SPACE -> ErrorCode.ENOSPC;
            case "Too many files already open" -> ErrorCode.EMFILE;
            case "Invalid Path", "Can't move a directory inside itself", "Can't copy a directory inside itself" ->
                ErrorCode.EINVAL;
            default -> null;
        };
        return code != null
            ? fsError(code, syscall, path, dest)
            : fsError(ErrorCode.EIO, reason, syscall, path, dest);
    }

    private static boolean readOnly(FileSystem fs, String path) {
        try {
            return fs.isReadOnly(path);
        } catch (FileSystemException e) {
            return false;
        }
    }

    // ── Arguments ─────────────────────────────────────────────────────────────

    /** The {@code options} of {@link #readFile}: an encoding or an options object. */
    public sealed interface ReadFileArg permits EncodingName, ReadFileOptions {
    }

    /** The {@code options} of {@link #writeFile} and {@link #appendFile}. */
    public sealed interface WriteFileArg permits EncodingName, WriteFileOptions {
    }

    /** The {@code options} of {@link #readdir}. */
    public sealed interface ReaddirArg permits EncodingName, ReaddirOptions {
    }

    /** The {@code options} of {@link #realpath}. */
    public sealed interface RealpathArg permits EncodingName, RealpathOptions {
    }

    /** The {@code options} of {@link #mkdir}: a mode or an options object. */
    public sealed interface MkdirArg permits Mode, MkdirOptions {
    }

    /** An encoding given in place of the options. */
    @Wraps
    public record EncodingName(String encoding) implements ReadFileArg, WriteFileArg, ReaddirArg, RealpathArg {
    }

    /** A mode given in place of the options of {@link #mkdir}; ignored. */
    @Wraps
    public record Mode(double mode) implements MkdirArg {
    }

    @ScriptOptions
    public record ReadFileOptions(@Nullable String encoding, @Nullable String flag) implements ReadFileArg {
    }

    @ScriptOptions
    public record WriteFileOptions(@Nullable String encoding, @Nullable String flag, @Nullable Double mode)
        implements WriteFileArg {
    }

    @ScriptOptions
    public record ReaddirOptions(@Nullable String encoding, @Nullable Boolean withFileTypes, @Nullable Boolean recursive)
        implements ReaddirArg {
    }

    @ScriptOptions
    public record RealpathOptions(@Nullable String encoding) implements RealpathArg {
    }

    @ScriptOptions
    public record MkdirOptions(@Nullable Boolean recursive, @Nullable Double mode) implements MkdirArg {
    }

    @ScriptOptions
    public record RmdirOptions(@Nullable Boolean recursive) {
    }

    @ScriptOptions
    public record RmOptions(@Nullable Boolean recursive, @Nullable Boolean force) {
        static final RmOptions DEFAULT = new RmOptions(null, null);
    }

    @ScriptOptions
    public record CpOptions(@Nullable Boolean recursive, @Nullable Boolean force, @Nullable Boolean errorOnExist) {
        static final CpOptions DEFAULT = new CpOptions(null, null, null);
    }

    @ScriptOptions
    public record StatOptions(@Nullable Boolean throwIfNoEntry) {
    }

    /** The {@code data} of {@link #writeFile}: text, binary data or an array of byte values. */
    public sealed interface FileData permits TextData, BinaryData, ByteValues {
    }

    @Wraps
    public record TextData(String text) implements FileData {
    }

    @Wraps
    public record BinaryData(ByteBuffer bytes) implements FileData {
    }

    @Wraps
    public record ByteValues(List<?> values) implements FileData {
    }

    private static boolean isSet(@Nullable Boolean flag) {
        return flag != null && flag;
    }

    /** Where a bare encoding argument is. */
    private static ArgumentError.Position encodingArgument(int index) {
        return new ArgumentError.Position(index, "encoding", List.of());
    }

    /** Where the {@code encoding} of an options argument is (Node names it as an argument too). */
    private static ArgumentError.Position encodingOption(int index) {
        return new ArgumentError.Position(index, "encoding", List.of("encoding"));
    }

    /** A text encoding; {@code BUFFER} (only as a default for reads) returns the raw bytes. */
    private enum TextEncoding { BUFFER, UTF8, LATIN1, BASE64, HEX }

    private static TextEncoding encoding(@Nullable String name, ArgumentError.Position at, TextEncoding def)
        throws ScriptException {
        if (name == null) return def;
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "utf8", "utf-8" -> TextEncoding.UTF8;
            case "latin1", "binary", "ascii" -> TextEncoding.LATIN1;
            case "base64" -> TextEncoding.BASE64;
            case "hex" -> TextEncoding.HEX;
            default -> throw ArgumentError.value(at, "is invalid encoding");
        };
    }

    private static Object decode(byte[] bytes, TextEncoding encoding) {
        return switch (encoding) {
            case BUFFER -> bytes; // converted to a Uint8Array
            case UTF8 -> new String(bytes, StandardCharsets.UTF_8);
            case LATIN1 -> new String(bytes, StandardCharsets.ISO_8859_1);
            case BASE64 -> Base64.getEncoder().encodeToString(bytes);
            case HEX -> HexFormat.of().formatHex(bytes);
        };
    }

    private static final ArgumentError.Position DATA = ArgumentError.Position.of(1, "data");

    private static byte[] encode(FileData data, TextEncoding encoding) throws ScriptException {
        return switch (data) {
            case TextData(var text) -> {
                try {
                    yield switch (encoding) {
                        case BUFFER, UTF8 -> text.getBytes(StandardCharsets.UTF_8);
                        case LATIN1 -> text.getBytes(StandardCharsets.ISO_8859_1);
                        case BASE64 -> Base64.getMimeDecoder().decode(text);
                        case HEX -> HexFormat.of().parseHex(text);
                    };
                } catch (IllegalArgumentException e) {
                    throw ArgumentError.value(DATA, "is not valid " + encoding.name().toLowerCase(Locale.ROOT));
                }
            }
            case BinaryData(var buffer) -> {
                var bytes = new byte[buffer.remaining()];
                buffer.get(buffer.position(), bytes);
                yield bytes;
            }
            case ByteValues(var values) -> {
                var bytes = new byte[values.size()];
                for (var i = 0; i < bytes.length; i++) {
                    var item = values.get(i);
                    if (item instanceof Number number) {
                        bytes[i] = number.byteValue();
                    } else if (item != null) { // a hole is 0
                        throw ArgumentError.type(DATA.item(i), List.of(ScriptValue.Type.NUMBER), ScriptValue.typeOf(item));
                    }
                }
                yield bytes;
            }
        };
    }

    private record WriteFlag(boolean append, boolean exclusive) {
        Set<OpenOption> openOptions() {
            return append ? APPEND_OPTIONS : WRITE_OPTIONS;
        }
    }

    private static final Pattern WRITE_FLAG = Pattern.compile("(w|wx|xw|a|ax|xa|as|sa)\\+?");

    private static WriteFlag writeFlag(@Nullable String flag, boolean append) throws ScriptException {
        if (flag == null) return new WriteFlag(append, false);
        if (WRITE_FLAG.matcher(flag).matches()) return new WriteFlag(flag.indexOf('a') >= 0, flag.indexOf('x') >= 0);
        throw ArgumentError.value(new ArgumentError.Position(2, "flags", List.of("flag")), "is invalid");
    }

    private void write(String path, FileData data, Optional<WriteFileArg> options, boolean append) throws ScriptException {
        var encoding = TextEncoding.UTF8;
        String flag = null;
        if (options.isPresent()) {
            switch (options.get()) {
                case EncodingName name -> encoding = encoding(name.encoding(), encodingArgument(2), TextEncoding.UTF8);
                case WriteFileOptions o -> {
                    encoding = encoding(o.encoding(), encodingOption(2), TextEncoding.UTF8);
                    flag = o.flag();
                }
            }
        }
        doWriteFile(path, encode(data, encoding), writeFlag(flag, append));
    }

    private record Copy(boolean recursive, boolean force, boolean errorOnExist) {
    }

    // ── Operations ────────────────────────────────────────────────────────────

    @FunctionalInterface
    private interface FsOperation<T> {
        @Nullable
        T run(FileSystem fs) throws FileSystemException, IOException, ScriptException;
    }

    /** Run a filesystem operation, timing it and translating CC filesystem errors into Node-style ones. */
    private <T> @Nullable T fsOp(String syscall, String path, @Nullable String dest, FsOperation<T> operation)
        throws ScriptException {
        try (var ignored = environment.time(Metrics.FS_OPS)) {
            return operation.run(getFileSystem());
        } catch (FileSystemException e) {
            throw translate(getFileSystem(), e, syscall, path, dest);
        } catch (IOException e) {
            throw fsError(ErrorCode.EIO, FileSystemException.getMessage(e), syscall, path, dest);
        }
    }

    private static boolean samePath(String a, String b) {
        return FileSystem.sanitizePath(a, true).equals(FileSystem.sanitizePath(b, true));
    }

    private static boolean isInside(String parent, String child) {
        var p = FileSystem.sanitizePath(parent, true);
        var c = FileSystem.sanitizePath(child, true);
        return p.isEmpty() ? !c.isEmpty() : c.startsWith(p + "/");
    }

    /** Node does not create missing parents: require the parent of {@code path} to be an existing directory. */
    private static void checkParent(FileSystem fs, String syscall, String path, @Nullable String dest)
        throws FileSystemException, ScriptException {
        var target = dest != null ? dest : path;
        var parent = FileSystem.getDirectory(target);
        if (!fs.exists(parent)) throw fsError(ErrorCode.ENOENT, syscall, path, dest);
        if (!fs.isDir(parent)) throw fsError(ErrorCode.ENOTDIR, syscall, path, dest);
    }

    private Object doReadFile(String path, TextEncoding encoding) throws ScriptException {
        return Objects.requireNonNull(fsOp("open", path, null, fs -> {
            if (fs.exists(path) && fs.isDir(path)) throw fsError(ErrorCode.EISDIR, "read", path, null);
            try (var wrapper = fs.openForRead(path)) {
                var channel = wrapper.get();
                int expectedSize;
                try {
                    expectedSize = Math.max(32, (int) channel.size());
                } catch (IOException e) {
                    expectedSize = 32;
                }
                var stream = new ByteArrayOutputStream(expectedSize);
                var buf = ByteBuffer.allocate(8192);
                while (channel.read(buf) != -1) {
                    buf.flip();
                    stream.write(buf.array(), 0, buf.limit());
                    buf.clear();
                }
                return decode(stream.toByteArray(), encoding);
            }
        }));
    }

    private void doWriteFile(String path, byte[] bytes, WriteFlag flag) throws ScriptException {
        fsOp("open", path, null, fs -> {
            if (fs.exists(path)) {
                if (fs.isDir(path)) throw fsError(ErrorCode.EISDIR, "open", path, null);
                if (flag.exclusive()) throw fsError(ErrorCode.EEXIST, "open", path, null);
            } else {
                checkParent(fs, "open", path, null);
            }
            try (var wrapper = fs.openForWrite(path, flag.openOptions())) {
                var buf = ByteBuffer.wrap(bytes);
                var channel = wrapper.get();
                while (buf.hasRemaining()) channel.write(buf);
            }
            return null;
        });
    }

    private List<Object> doReaddir(String path, boolean withFileTypes, boolean recursive) throws ScriptException {
        return Objects.requireNonNull(fsOp("scandir", path, null, fs -> {
            if (!fs.exists(path)) throw fsError(ErrorCode.ENOENT, "scandir", path, null);
            if (!fs.isDir(path)) throw fsError(ErrorCode.ENOTDIR, "scandir", path, null);
            var entries = new ArrayList<Object>();
            listInto(fs, FileSystem.sanitizePath(path, true), "", withFileTypes, recursive, entries, 0);
            return entries;
        }));
    }

    private static void listInto(
        FileSystem fs, String dir, String prefix, boolean withFileTypes, boolean recursive, List<Object> out, int depth
    ) throws FileSystemException, ScriptException {
        if (depth > MAX_DEPTH) throw fsError(ErrorCode.ELOOP, "scandir", dir, null);
        for (var name : fs.list(dir)) {
            var child = fs.combine(dir, name);
            var directory = fs.isDir(child);
            // A device file (/dev) is a character device: its attributes say "other".
            out.add(withFileTypes ? Dirent.of(name, abs(dir), directory, !directory && fs.getAttributes(child).isOther()) : prefix + name);
            if (recursive && directory) listInto(fs, child, prefix + name + "/", withFileTypes, true, out, depth + 1);
        }
    }

    private @Nullable String doMkdir(String path, boolean recursive) throws ScriptException {
        return fsOp("mkdir", path, null, fs -> {
            if (fs.exists(path)) {
                if (recursive && fs.isDir(path)) return null;
                throw fsError(ErrorCode.EEXIST, "mkdir", path, null);
            }
            var first = FileSystem.sanitizePath(path, true);
            if (recursive) {
                // Find the topmost missing ancestor: that is the first directory created.
                var parent = FileSystem.getDirectory(first);
                for (var i = 0; !parent.isEmpty() && !fs.exists(parent); i++) {
                    if (i > MAX_DEPTH) throw fsError(ErrorCode.ELOOP, "mkdir", path, null);
                    first = parent;
                    parent = FileSystem.getDirectory(parent);
                }
                if (!parent.isEmpty() && !fs.isDir(parent)) throw fsError(ErrorCode.ENOTDIR, "mkdir", path, null);
            } else {
                checkParent(fs, "mkdir", path, null);
            }
            fs.makeDir(path);
            return recursive ? abs(first) : null;
        });
    }

    private void doRm(String path, boolean recursive, boolean force) throws ScriptException {
        fsOp("rm", path, null, fs -> {
            // Mounts silently ignore deleting a missing path, so "not found" has to be detected here.
            if (!fs.exists(path)) {
                if (force) return null;
                throw fsError(ErrorCode.ENOENT, "rm", path, null);
            }
            if (!recursive && fs.isDir(path)) throw fsError(ErrorCode.EISDIR, "rm", path, null);
            fs.delete(path);
            return null;
        });
    }

    private void doRmdir(String path, boolean recursive) throws ScriptException {
        fsOp("rmdir", path, null, fs -> {
            if (!fs.exists(path)) throw fsError(ErrorCode.ENOENT, "rmdir", path, null);
            if (!fs.isDir(path)) throw fsError(ErrorCode.ENOTDIR, "rmdir", path, null);
            if (!recursive && !fs.list(path).isEmpty()) throw fsError(ErrorCode.ENOTEMPTY, "rmdir", path, null);
            fs.delete(path);
            return null;
        });
    }

    private void doUnlink(String path) throws ScriptException {
        fsOp("unlink", path, null, fs -> {
            if (!fs.exists(path)) throw fsError(ErrorCode.ENOENT, "unlink", path, null);
            if (fs.isDir(path)) throw fsError(ErrorCode.EISDIR, "unlink", path, null);
            fs.delete(path);
            return null;
        });
    }

    private void doRename(String src, String dest) throws ScriptException {
        fsOp("rename", src, dest, fs -> {
            if (!fs.exists(src)) throw fsError(ErrorCode.ENOENT, "rename", src, dest);
            if (samePath(src, dest)) return null;
            if (fs.isDir(src) && isInside(src, dest)) throw fsError(ErrorCode.EINVAL, "rename", src, dest);
            if (fs.isReadOnly(src) || fs.isReadOnly(dest)) throw fsError(ErrorCode.EROFS, "rename", src, dest);
            if (fs.exists(dest)) {
                // Node replaces an existing file, or an empty directory when moving a directory.
                if (fs.isDir(dest)) {
                    if (!fs.isDir(src)) throw fsError(ErrorCode.EISDIR, "rename", src, dest);
                    if (!fs.list(dest).isEmpty()) throw fsError(ErrorCode.ENOTEMPTY, "rename", src, dest);
                } else if (fs.isDir(src)) {
                    throw fsError(ErrorCode.ENOTDIR, "rename", src, dest);
                }
                fs.delete(dest);
            } else {
                checkParent(fs, "rename", src, dest);
            }
            fs.move(src, dest);
            return null;
        });
    }

    private void doCopyFile(String src, String dest, boolean exclusive) throws ScriptException {
        fsOp("copyfile", src, dest, fs -> {
            if (!fs.exists(src)) throw fsError(ErrorCode.ENOENT, "copyfile", src, dest);
            if (fs.isDir(src)) throw fsError(ErrorCode.EISDIR, "copyfile", src, dest);
            if (samePath(src, dest)) {
                if (exclusive) throw fsError(ErrorCode.EEXIST, "copyfile", src, dest);
                return null;
            }
            if (fs.exists(dest)) {
                if (exclusive) throw fsError(ErrorCode.EEXIST, "copyfile", src, dest);
                if (fs.isDir(dest)) throw fsError(ErrorCode.EISDIR, "copyfile", src, dest);
                if (fs.isReadOnly(dest)) throw fsError(ErrorCode.EROFS, "copyfile", src, dest);
                fs.delete(dest);
            } else {
                checkParent(fs, "copyfile", src, dest);
            }
            fs.copy(src, dest);
            return null;
        });
    }

    private void doCp(String src, String dest, Copy options) throws ScriptException {
        fsOp("cp", src, dest, fs -> {
            if (!fs.exists(src)) throw fsError(ErrorCode.ENOENT, "cp", src, dest);
            var directory = fs.isDir(src);
            if (directory && !options.recursive()) throw fsError(ErrorCode.EISDIR, "cp", src, dest);
            if (samePath(src, dest) || (directory && isInside(src, dest))) {
                throw fsError(ErrorCode.EINVAL, "cp", src, dest);
            }
            // Unlike copyFile, cp creates missing parents of the destination.
            var parent = FileSystem.getDirectory(dest);
            if (!fs.exists(parent)) {
                fs.makeDir(parent);
            } else if (!fs.isDir(parent)) {
                throw fsError(ErrorCode.ENOTDIR, "cp", src, dest);
            }
            copyEntry(fs, src, dest, options, 0);
            return null;
        });
    }

    private static void copyEntry(FileSystem fs, String src, String dest, Copy options, int depth)
        throws FileSystemException, ScriptException {
        if (depth > MAX_DEPTH) throw fsError(ErrorCode.ELOOP, "cp", src, dest);
        if (fs.isDir(src)) {
            if (!fs.exists(dest)) {
                fs.makeDir(dest);
            } else if (!fs.isDir(dest)) {
                throw fsError(ErrorCode.ENOTDIR, "cp", src, dest);
            }
            for (var child : fs.list(src)) {
                copyEntry(fs, fs.combine(src, child), fs.combine(dest, child), options, depth + 1);
            }
            return;
        }

        if (fs.exists(dest)) {
            if (fs.isDir(dest)) throw fsError(ErrorCode.EISDIR, "cp", src, dest);
            if (!options.force()) {
                if (options.errorOnExist()) throw fsError(ErrorCode.EEXIST, "cp", src, dest);
                return;
            }
            fs.delete(dest);
        }
        fs.copy(src, dest);
    }

    private void doAccess(String path, int mode) throws ScriptException {
        fsOp("access", path, null, fs -> {
            if (!fs.exists(path)) throw fsError(ErrorCode.ENOENT, "access", path, null);
            if ((mode & W_OK) != 0 && fs.isReadOnly(path)) throw fsError(ErrorCode.EROFS, "access", path, null);
            return null;
        });
    }

    private @Nullable Stats doStat(String path, boolean throwIfNoEntry) throws ScriptException {
        return fsOp("stat", path, null, fs -> {
            if (!fs.exists(path)) {
                if (!throwIfNoEntry) return null;
                throw fsError(ErrorCode.ENOENT, "stat", path, null);
            }
            var attrs = fs.getAttributes(path);
            var modified = millis(attrs.lastModifiedTime());
            return Stats.of(
                attrs.isDirectory(), attrs.isOther(), attrs.isDirectory() ? 0L : attrs.size(),
                attrs.lastAccessTime() != null ? millis(attrs.lastAccessTime()) : modified,
                modified, millis(attrs.creationTime()), fs.isReadOnly(path)
            );
        });
    }

    private static long millis(@Nullable FileTime time) {
        return time == null ? 0 : time.toMillis();
    }

    private String doRealpath(String path) throws ScriptException {
        return Objects.requireNonNull(fsOp("realpath", path, null, fs -> {
            if (!fs.exists(path)) throw fsError(ErrorCode.ENOENT, "realpath", path, null);
            return abs(path);
        }));
    }
}

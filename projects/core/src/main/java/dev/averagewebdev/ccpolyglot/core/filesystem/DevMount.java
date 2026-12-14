// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.filesystem;

import dev.averagewebdev.ccpolyglot.api.filesystem.FileOperationException;
import dev.averagewebdev.ccpolyglot.api.filesystem.Mount;
import dev.averagewebdev.ccpolyglot.core.apis.handles.ArrayByteChannel;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ConcurrentSkipListMap;

import static dev.averagewebdev.ccpolyglot.api.filesystem.MountConstants.*;

/**
 * {@code /dev}: a read-only directory of device files (#61). Each file is a character device whose contents
 * describe the device ({@code {"id":"speaker_4","uuid":"…","types":["speaker"]}}); the OS names them
 * ({@code internal/peripheral.nameDevice}), which writes them. A name may be in a subdirectory ({@code by-uuid/<uuid>}), which exists
 * while it holds a file.
 */
public final class DevMount implements Mount {
    private final ConcurrentSkipListMap<String, byte[]> files = new ConcurrentSkipListMap<>();

    /**
     * Create or replace a device file.
     *
     * @param name     The file's name.
     * @param contents Its contents.
     */
    public void put(String name, String contents) {
        files.put(name, contents.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Remove a device file.
     *
     * @param name The file's name.
     * @return Whether there was such a file.
     */
    public boolean remove(String name) {
        return files.remove(name) != null;
    }

    private byte[] file(String path) throws FileOperationException {
        if (isDirectory(path)) throw new FileOperationException(path, NOT_A_FILE);
        var contents = files.get(path);
        if (contents == null) throw new FileOperationException(path, NO_SUCH_FILE);
        return contents;
    }

    @Override
    public boolean exists(String path) {
        return isDirectory(path) || files.containsKey(path);
    }

    @Override
    public boolean isDirectory(String path) {
        if (path.isEmpty()) return true;
        var prefix = path + "/";
        var next = files.ceilingKey(prefix);
        return next != null && next.startsWith(prefix);
    }

    @Override
    public void list(String path, List<String> contents) throws IOException {
        if (!isDirectory(path)) throw new FileOperationException(path, exists(path) ? NOT_A_DIRECTORY : NO_SUCH_FILE);
        var prefix = path.isEmpty() ? "" : path + "/";
        var seen = new HashSet<String>();
        for (var name : files.tailMap(prefix).keySet()) {
            if (!name.startsWith(prefix)) break;
            var rest = name.substring(prefix.length());
            var slash = rest.indexOf('/');
            var entry = slash < 0 ? rest : rest.substring(0, slash);
            if (seen.add(entry)) contents.add(entry);
        }
    }

    @Override
    public long getSize(String path) throws IOException {
        return isDirectory(path) ? 0 : file(path).length;
    }

    @Override
    public SeekableByteChannel openForRead(String path) throws IOException {
        return new ArrayByteChannel(file(path));
    }

    @Override
    public BasicFileAttributes getAttributes(String path) throws IOException {
        return isDirectory(path) ? new DeviceAttributes(true, 0) : new DeviceAttributes(false, getSize(path));
    }

    /** A directory, or a device file: {@link #isOther()} (a character device in {@code fs.Stats}). */
    private record DeviceAttributes(boolean isDirectory, long size) implements BasicFileAttributes {
        @Override
        public FileTime lastModifiedTime() {
            return EPOCH;
        }

        @Override
        public FileTime lastAccessTime() {
            return EPOCH;
        }

        @Override
        public FileTime creationTime() {
            return EPOCH;
        }

        @Override
        public boolean isRegularFile() {
            return false;
        }

        @Override
        public boolean isSymbolicLink() {
            return false;
        }

        @Override
        public boolean isOther() {
            return !isDirectory;
        }

        @Override
        public @Nullable Object fileKey() {
            return null;
        }
    }
}

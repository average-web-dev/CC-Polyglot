// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.computer.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Settings the server keeps per computer ({@code computers.json} in the world's save folder, keyed by computer id):
 * {@code { "3": { "os": "js" } }}. Today the operating system a computer boots (Phase 19.6); later also its persistent
 * {@code /dev} names. A computer without an entry uses the defaults. Settings of other kinds in the file are kept as
 * they are; the engine choice of earlier versions ({@code "engine"}) is dropped the next time the file is written.
 */
public final class ComputerSettings {
    private static final Logger LOG = LoggerFactory.getLogger(ComputerSettings.class);

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** The key of the operating system a computer boots (a boot target's id); none: the server's default. */
    private static final String OS = "os";
    /** The key of the engine choice, retired in Phase 19.6. */
    private static final String ENGINE = "engine";

    private final Path file;
    private final Path newFile;
    private @Nullable Map<Integer, JsonObject> computers;

    ComputerSettings(Path file) {
        this.file = file;
        newFile = file.resolveSibling(file.getFileName() + ".new");
    }

    /**
     * The operating system computer {@code id} boots. It is read at every boot, so a change takes effect when the
     * computer reboots; the firmware falls back to the default for an id it does not know.
     *
     * @param id The computer's id.
     * @return A boot target's id, or {@code null} for the server's default.
     */
    public synchronized @Nullable String os(int id) {
        var settings = computers().get(id);
        var value = settings == null ? null : settings.get(OS);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }

    /**
     * Choose the operating system of computer {@code id}, from its next boot on.
     *
     * @param id The computer's id.
     * @param os A boot target's id, or {@code null} for the server's default.
     */
    public synchronized void setOs(int id, @Nullable String os) {
        var computers = computers();
        if (Objects.equals(os(id), os)) return;
        var settings = computers.computeIfAbsent(id, x -> new JsonObject());
        if (os == null) {
            settings.remove(OS);
            if (settings.isEmpty()) computers.remove(id);
        } else {
            settings.addProperty(OS, os);
        }
        save(computers);
    }

    private Map<Integer, JsonObject> computers() {
        var computers = this.computers;
        if (computers == null) computers = this.computers = load();
        return computers;
    }

    private Map<Integer, JsonObject> load() {
        var result = new TreeMap<Integer, JsonObject>();
        if (!Files.isRegularFile(file)) return result;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            var root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) {
                LOG.error("Computer settings file {} is corrupted, computers use the defaults", file);
                return result;
            }
            for (var entry : root.getAsJsonObject().entrySet()) {
                if (!(parseId(entry.getKey()) instanceof Integer id) || !entry.getValue().isJsonObject()) {
                    LOG.warn("Ignoring the entry '{}' of {}: not a computer id with an object", entry.getKey(), file);
                    continue;
                }
                var settings = entry.getValue().getAsJsonObject();
                if (settings.remove(ENGINE) != null) LOG.debug("Dropping the engine choice of computer {} ({})", id, file);
                if (!settings.isEmpty()) result.put(id, settings);
            }
        } catch (Exception e) {
            LOG.error("Cannot load computer settings file '{}'", file, e);
        }
        return result;
    }

    private static @Nullable Integer parseId(String key) {
        try {
            return Integer.parseInt(key);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void save(Map<Integer, JsonObject> computers) {
        var root = new JsonObject();
        for (var entry : computers.entrySet()) root.add(Integer.toString(entry.getKey()), entry.getValue());
        // As IDAssigner: write a ".new" file, then move it over the original.
        try {
            Files.createDirectories(Objects.requireNonNull(file.getParent()));
            Files.writeString(newFile, GSON.toJson(root), StandardCharsets.UTF_8);
            try {
                Files.move(newFile, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException | UnsupportedOperationException e) {
                Files.move(newFile, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOG.error("Cannot update computer settings file '{}'", file, e);
        }
    }
}

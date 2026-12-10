// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.computer.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.averagewebdev.ccpolyglot.core.computer.MachineEngines;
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
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Settings the server keeps per computer ({@code computers.json} in the world's save folder, keyed by computer id):
 * {@code { "3": { "engine": "graaljs" } }}. Today the JavaScript engine a computer chose; later also its boot target
 * (Phase 20) and its persistent {@code /dev} names. A computer without an entry uses the defaults. Settings of
 * other kinds in the file are kept as they are.
 */
public final class ComputerSettings {
    private static final Logger LOG = LoggerFactory.getLogger(ComputerSettings.class);

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** The key of the engine a computer chose (one of {@link MachineEngines#NAMES}); none: the server's default. */
    private static final String ENGINE = "engine";

    private final Path file;
    private final Path newFile;
    private @Nullable Map<Integer, JsonObject> computers;

    ComputerSettings(Path file) {
        this.file = file;
        newFile = file.resolveSibling(file.getFileName() + ".new");
    }

    /**
     * The JavaScript engine computer {@code id} chose. It is read at every boot, so a change takes effect when the
     * computer reboots.
     *
     * @param id The computer's id.
     * @return One of {@link MachineEngines#NAMES}, or {@code null} for the server's default.
     */
    public synchronized @Nullable String engine(int id) {
        var settings = computers().get(id);
        var value = settings == null ? null : settings.get(ENGINE);
        return value != null && value.isJsonPrimitive() ? MachineEngines.canonical(value.getAsString()) : null;
    }

    /**
     * Choose the JavaScript engine of computer {@code id}, from its next boot on.
     *
     * @param id     The computer's id.
     * @param engine One of {@link MachineEngines#NAMES}, or {@code null} for the server's default.
     */
    public synchronized void setEngine(int id, @Nullable String engine) {
        var computers = computers();
        // The stored text, not engine(id): clearing must also drop an entry that is ignored (e.g. a removed engine).
        var stored = computers.get(id) instanceof JsonObject current && current.get(ENGINE) instanceof JsonElement value
            && value.isJsonPrimitive() ? value.getAsString() : null;
        if (Objects.equals(stored, engine)) return;
        var settings = computers.computeIfAbsent(id, x -> new JsonObject());
        if (engine == null) {
            settings.remove(ENGINE);
            if (settings.isEmpty()) computers.remove(id);
        } else {
            settings.addProperty(ENGINE, engine);
        }
        save(computers);
    }

    /** The engines some computer chose. */
    public synchronized Collection<String> chosenEngines() {
        var engines = new HashSet<String>();
        for (var id : computers().keySet()) {
            var engine = engine(id);
            if (engine != null) engines.add(engine);
        }
        return engines;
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
                if (settings.get(ENGINE) instanceof JsonElement engine && (!engine.isJsonPrimitive() || MachineEngines.canonical(engine.getAsString()) == null)) {
                    if (engine.isJsonPrimitive() && MachineEngines.RHINO.equalsIgnoreCase(engine.getAsString().trim())) {
                        LOG.warn("Computer {} chose Rhino, which was removed ({}); it boots with GraalJS", id, file);
                    } else {
                        LOG.warn("Computer {} chose an unknown engine {} ({}); it uses the default", id, engine, file);
                    }
                }
                result.put(id, settings);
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

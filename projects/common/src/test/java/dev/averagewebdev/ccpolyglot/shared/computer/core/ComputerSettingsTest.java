// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.computer.core;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class ComputerSettingsTest {
    @Test
    void enginesAreKeptAcrossRestarts(@TempDir Path dir) throws IOException {
        var file = dir.resolve("cc_polyglot/computers.json");
        var settings = new ComputerSettings(file);
        assertNull(settings.engine(3), "no choice: the default");
        assertFalse(Files.exists(file), "nothing written without a choice");

        settings.setEngine(3, "graaljs");
        settings.setEngine(5, "graaljs");
        settings.setEngine(5, null);
        assertEquals("graaljs", settings.engine(3));
        assertNull(settings.engine(5), "back to the default");
        assertEquals(JsonParser.parseString("{\"3\": {\"engine\": \"graaljs\"}}"), JsonParser.parseString(Files.readString(file)),
            "a computer without settings has no entry");

        var restarted = new ComputerSettings(file);
        assertEquals("graaljs", restarted.engine(3));
        assertNull(restarted.engine(5));
        assertEquals(Set.of("graaljs"), Set.copyOf(restarted.chosenEngines()));
    }

    @Test
    void otherSettingsAndUnknownEngines(@TempDir Path dir) throws IOException {
        var file = dir.resolve("computers.json");
        Files.writeString(file, """
            { "1": { "engine": "GraalJS" }, "2": { "engine": "nashorn", "boot": "craftos" }, "3": { "engine": "rhino" }, "x": {} }
            """);
        var settings = new ComputerSettings(file);
        assertEquals("graaljs", settings.engine(1), "names are canonical");
        assertNull(settings.engine(2), "an unknown engine is the default");
        assertNull(settings.engine(3), "Rhino was removed: the default");

        settings.setEngine(2, "graaljs");
        settings.setEngine(1, null);
        settings.setEngine(3, null);
        assertEquals(JsonParser.parseString("{\"2\": {\"engine\": \"graaljs\", \"boot\": \"craftos\"}}"), JsonParser.parseString(Files.readString(file)),
            "settings of other kinds stay");
    }
}

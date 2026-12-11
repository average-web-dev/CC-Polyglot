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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class ComputerSettingsTest {
    @Test
    void osIsKeptAcrossRestarts(@TempDir Path dir) throws IOException {
        var file = dir.resolve("cc_polyglot/computers.json");
        var settings = new ComputerSettings(file);
        assertNull(settings.os(3), "no choice: the default");
        assertFalse(Files.exists(file), "nothing written without a choice");

        settings.setOs(3, "js");
        settings.setOs(5, "js");
        settings.setOs(5, null);
        assertEquals("js", settings.os(3));
        assertNull(settings.os(5), "back to the default");
        assertEquals(JsonParser.parseString("{\"3\": {\"os\": \"js\"}}"), JsonParser.parseString(Files.readString(file)),
            "a computer without settings has no entry");

        var restarted = new ComputerSettings(file);
        assertEquals("js", restarted.os(3));
        assertNull(restarted.os(5));
    }

    @Test
    void engineChoicesAreDroppedAndOtherSettingsKept(@TempDir Path dir) throws IOException {
        var file = dir.resolve("computers.json");
        Files.writeString(file, """
            { "1": { "engine": "graaljs" }, "2": { "engine": "rhino", "boot": "x" }, "3": { "os": "craftos" }, "x": {} }
            """);
        var settings = new ComputerSettings(file);
        assertNull(settings.os(1));
        assertEquals("craftos", settings.os(3), "an unknown OS is kept: the firmware falls back");

        settings.setOs(4, "js");
        assertEquals(
            JsonParser.parseString("{\"2\": {\"boot\": \"x\"}, \"3\": {\"os\": \"craftos\"}, \"4\": {\"os\": \"js\"}}"),
            JsonParser.parseString(Files.readString(file)),
            "the engine choices are gone at the next write, settings of other kinds stay"
        );
    }
}
